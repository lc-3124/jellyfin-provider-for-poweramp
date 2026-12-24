// SPDX-License-Identifier: GPL-3.0-only

package me.ishan.jellyfin_saf

import android.content.Context
import android.graphics.Point
import android.system.Os
import android.util.Log
import me.ishan.jellyfin_saf.db.TrackEntity
import me.ishan.jellyfin_saf.db.TrackLyricsEntity
import me.ishan.jellyfin_saf.db.TrackStateEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import me.ishan.jellyfin_saf.db.AppDatabase
import org.jellyfin.sdk.model.UUID
import java.io.File
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.file.StandardOpenOption
import java.util.BitSet
import java.util.concurrent.ConcurrentHashMap
import kotlin.io.path.exists

class SharedTrackState(val entry: TrackStateEntity) {
	@Volatile
	var waitLock = Object()
	
	@Volatile
	private var inFlightChunks = BitSet()
	
	@Volatile
	var activeReaders: Int = 0
		private set
	
	@Synchronized
	fun addReader() {
		activeReaders += 1
	}
	
	/** @return how many readers are still alive after this one goes away. */
	@Synchronized
	fun releaseReader(): Int {
		if (activeReaders > 0) activeReaders -= 1
		return activeReaders
	}
	
	fun nextClearBitDisk(chunk: Int): Int = synchronized(entry.chunks) {
		entry.chunks.nextClearBit(chunk)
	}
	
	fun isChunkInFlight(chunk: Int): Boolean = synchronized(inFlightChunks) {
		inFlightChunks.get(chunk)
	}
	
	fun claimChunks(start: Int, end: Int) = synchronized(inFlightChunks) {
		inFlightChunks.set(start, end)
	}
	
	fun releaseChunks(start: Int, end: Int) = synchronized(inFlightChunks) {
		inFlightChunks.clear(start, end)
	}
	
	fun nextClearBitAny(startChunk: Int): Int {
		var current = startChunk
		while (true) {
			val nextDiskGap = synchronized(entry.chunks) {
				entry.chunks.nextClearBit(current)
			}
			val inFlight = synchronized(inFlightChunks) {
				inFlightChunks.get(nextDiskGap)
			}
			if (!inFlight) return nextDiskGap
			current = nextDiskGap + 1
		}
	}
	
	fun nextSetBitAny(startChunk: Int): Int {
		val nextDiskFilled = synchronized(entry.chunks) {
			entry.chunks.nextSetBit(startChunk)
		}
		val nextInFlight = synchronized(inFlightChunks) {
			inFlightChunks.nextSetBit(startChunk)
		}
		
		if (nextDiskFilled == -1) return nextInFlight
		if (nextInFlight == -1) return nextDiskFilled
		return minOf(nextDiskFilled, nextInFlight)
	}
}


class TrackStream(
	val trackId: UUID,
	val sharedState: SharedTrackState,
	private val channel: FileChannel,
	private val db: AppDatabase,
	private val jellyfinClient: JellyfinClientManager,
	private val onTrackCompleted: () -> Unit = {},
	private val onCloseCallback: () -> Unit
) {
	private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
	
	private val waitLock get() = sharedState.waitLock
	
	private val entry get() = sharedState.entry
	
	private data class ActiveDownload(
		val job: Job, val startChunk: Int, val endChunkInclusive: Int
	)
	
	@Volatile
	private var activeDownload: ActiveDownload? = null
	
	@Volatile
	private var isClosed: Boolean = false
	
	init {
		// Wait until coroutines are shut down to close the file
		scope.coroutineContext[Job]?.invokeOnCompletion { channel.close() }
	}
	
	fun bitrateInBps(): Long {
		if (entry.durationMs <= 0L) return 320_000 // Default to 320Kbps
		return (entry.sizeBytes * 8000) / entry.durationMs
	}
	
	fun bytesInSeconds(seconds: Int): Long {
		return (bitrateInBps() / 8 * seconds)
	}
	
	fun secondsInBytes(bytes: Long): Int {
		val bitrate = bitrateInBps()
		if (bitrate <= 0L) return Int.MAX_VALUE
		return (bytes * 8 / bitrate).toInt()
	}
	
	// Must be called before discarding TrackStream
	// Idempotent - safe to call multiple times
	private fun updateState(id: UUID, newChunks: BitSet) {
		val entity = db.trackDao().getTrackStateById(id) ?: return
		val bitset = entity.chunks
		val totalChunks =
			(entity.sizeBytes + TrackStateEntity.CHUNK_SIZE - 1) / TrackStateEntity.CHUNK_SIZE
		
		bitset.or(newChunks)
		val newState =
			if (bitset.cardinality() >= totalChunks) ContentState.COMPLETE else ContentState.PARTIAL
		
		if (newState == ContentState.COMPLETE) {
			Log.i(TAG, "[$id] Download complete (${bitset.cardinality()}/$totalChunks)")
			onTrackCompleted()
		}
		
		val updatedEntity = entity.copy(chunks = bitset, state = newState)
		db.trackDao().updateTrackState(updatedEntity)
	}
	
	fun close() {
		if (isClosed) return
		isClosed = true
		Log.d(TAG, "[$trackId] Closing track stream ${this.hashCode()}. Waking up readers.")
		
		synchronized(waitLock) {
			waitLock.notifyAll()
		}
		activeDownload?.job?.cancel()
		
		// 3. Save state in the background without blocking this thread
		val remainingReaders = sharedState.releaseReader()
		if (remainingReaders == 0) {
			try {
				updateState(trackId, entry.chunks)
			} catch (e: Exception) {
				Log.w(TAG, "[$trackId] Failed to save state: ${e.message}")
			}
		}
		channel.close()
		scope.cancel()
		onCloseCallback()
	}
	
	fun read(data: ByteArray, offset: Long, size: Int): Int {
		if (isClosed || offset >= entry.sizeBytes) return 0
		
		val startChunk = (offset / TrackStateEntity.CHUNK_SIZE).toInt()
		val endChunk = ((offset + size - 1) / TrackStateEntity.CHUNK_SIZE).toInt()
		val totalChunks =
			((entry.sizeBytes + TrackStateEntity.CHUNK_SIZE - 1) / TrackStateEntity.CHUNK_SIZE).toInt()
		
		// When to trigger downloads ?
		// 1. If we don't have the data to serve the current request
		// 2. If the buffer is running low, < LOW_BUFFER_SECONDS seconds left
		val nextMissingAny = sharedState.nextClearBitAny(startChunk)
		val bufferedSecondsAny =
			secondsInBytes((nextMissingAny - startChunk).toLong() * TrackStateEntity.CHUNK_SIZE)
		val prefetchChunks =
			(bytesInSeconds(PREFETCH_SECONDS) / TrackStateEntity.CHUNK_SIZE).toInt()
		val targetEndChunk = minOf(totalChunks - 1, nextMissingAny + prefetchChunks - 1)
		
		// Trigger a download if,
		// 1. The chunk to serve this request is not on disk, nor in-flight
		// 2. The buffer on disk or in flight is running lower than NUM_BUFFER_SECONDS
		//    AND the new request will request additional data than what is in flight AND there is
		//    no other request in progress
		val activeDl = activeDownload
		val urgentlyNeeded = nextMissingAny <= endChunk
		val prefetchNeeded =
			bufferedSecondsAny <= LOW_BUFFER_SECONDS && nextMissingAny <= targetEndChunk
		val isFetchingUrgent =
			activeDl != null && activeDl.startChunk <= nextMissingAny && activeDl.endChunkInclusive >= nextMissingAny
		val shouldTriggerDownload = if (urgentlyNeeded) {
			!isFetchingUrgent
		} else {
			prefetchNeeded && activeDl == null
		}
		
		if (shouldTriggerDownload) {
			activeDl?.job?.cancel()
			if (activeDl != null) {
				sharedState.releaseChunks(
					activeDl.startChunk, activeDl.endChunkInclusive + 1
				)
				activeDownload = null
			}
			Log.d(
				TAG,
				"Triggering Download: start=$nextMissingAny end=$targetEndChunk buffer=$bufferedSecondsAny requested_start=$startChunk requested_end=$endChunk"
			)
			downloadRange(nextMissingAny, targetEndChunk)
		}
		
		// Block the handlerThread looper only if we need the data that's missing
		if (sharedState.nextClearBitDisk(startChunk) <= endChunk) synchronized(waitLock) {
			val deadline = System.currentTimeMillis() + 15_000
			while (!isClosed && sharedState.nextClearBitDisk(startChunk) <= endChunk) {
				val remaining = deadline - System.currentTimeMillis()
				if (remaining <= 0) break
				try {
					waitLock.wait(remaining)
				} catch (e: InterruptedException) {
					Log.d(
						TAG,
						"[$trackId] Interrupt read() at $offset, size=$size range=$startChunk-$endChunk: ${e.message}"
					)
				}
			}
		}
		
		// Final check: did we get the data or was it closed?
		if (isClosed || sharedState.nextClearBitDisk(startChunk) <= endChunk) return 0
		
		val read = channel.readAt(data, offset, 0, size)
		return if (read < 0) 0 else read
	}
	
	/**
	 * Downloads a specific range of chunks. Range Inclusive.
	 */
	private fun downloadRange(alignedStartChunk: Int, alignedEndChunk: Int) {
		val alignedStartOffset = alignedStartChunk.toLong() * TrackStateEntity.CHUNK_SIZE
		val alignedEndOffset =
			minOf(entry.sizeBytes, (alignedEndChunk.toLong() + 1) * TrackStateEntity.CHUNK_SIZE)
		
		// Skip if we have this whole range
		if (sharedState.nextClearBitDisk(alignedStartChunk) > alignedEndChunk) return
		
		Log.i(
			TAG,
			"[$trackId] obj=${this.hashCode()} Download: asChunks=$alignedStartChunk aeChunk=$alignedEndChunk asOffset=$alignedStartOffset aeOffset=$alignedEndOffset"
		)
		
		// Claim the chunks synchronously before yielding to the coroutine
		sharedState.claimChunks(alignedStartChunk, alignedEndChunk + 1)
		
		val job = scope.launch {
			val currentJob = coroutineContext[Job]
			try {
				jellyfinClient.downloadTrack(
					trackId = trackId,
					outputFile = channel,
					byteOffset = alignedStartOffset,
					byteLength = alignedEndOffset - alignedStartOffset,
					onProgress = { absolutePosition ->
						val endChunk = if (absolutePosition >= entry.sizeBytes) {
							((entry.sizeBytes + TrackStateEntity.CHUNK_SIZE - 1) / TrackStateEntity.CHUNK_SIZE).toInt() - 1
						} else {
							val bytesDownloaded = absolutePosition - alignedStartOffset
							val completeChunks =
								(bytesDownloaded / TrackStateEntity.CHUNK_SIZE).toInt()
							alignedStartChunk + completeChunks - 1
						}
						if (endChunk >= alignedStartChunk) {
							synchronized(entry.chunks) {
								entry.chunks.set(alignedStartChunk, endChunk + 1)
							}
							sharedState.releaseChunks(alignedStartChunk, endChunk + 1)
							synchronized(waitLock) {
								waitLock.notifyAll()
							}
						}
					})
			} catch (e: Exception) {
				Log.w(
					TAG,
					"[$trackId] $this downloadRange $alignedStartOffset-$alignedEndOffset interrupted: ${e.message}"
				)
			} finally {
				// Only release if we weren't superseded by a newer job cancelling us
				if (activeDownload?.job == currentJob) {
					sharedState.releaseChunks(alignedStartChunk, alignedEndChunk + 1)
					activeDownload = null
				}
				// Wake up anyone waiting for the final state
				synchronized(waitLock) {
					waitLock.notifyAll()
				}
				
			}
		}
		
		activeDownload = ActiveDownload(job, alignedStartChunk, alignedEndChunk)
	}
	
	companion object {
		const val TAG = "TrackStream"
		
		const val PREFETCH_SECONDS: Int = 45
		
		const val LOW_BUFFER_SECONDS: Int = 10
	}
}

class TrackPlaybackManager(
	private val tracksDir: File,
	private val thumbDir: File,
	private val db: AppDatabase,
	private val dbPath: File,
	private var maxCacheSizeMB: Long = 2048
) {
	private val activeTracks = ConcurrentHashMap<UUID, SharedTrackState>()
	private val downloadMutexes = ConcurrentHashMap<UUID, Mutex>()
	private val transcodeStreams = ConcurrentHashMap<UUID, TranscodeStream>()
	private val downloadingTracks: MutableSet<UUID> = ConcurrentHashMap.newKeySet()
	// 分片锁：只在打开流/开始转码/下载登记/删除的关键段短暂持有，不跨网络 I/O。
	private val cacheLocks = Array(64) { Any() }
	
	private fun cacheLock(trackId: UUID): Any =
		cacheLocks[(trackId.hashCode() and Int.MAX_VALUE) % cacheLocks.size]
	
	private fun isTrackInUseLocked(trackId: UUID): Boolean =
		activeTracks.containsKey(trackId) ||
			transcodeStreams.containsKey(trackId) ||
			downloadingTracks.contains(trackId)
	
	fun setMaxCacheSizeMB(sizeMB: Long) {
		maxCacheSizeMB = sizeMB
		Log.d(TAG, "Max cache size updated to $maxCacheSizeMB MB")
	}
	
	private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
	private var evictionJob: Job? = null
	
	fun performEviction(onComplete: (Int) -> Unit) {
		if (evictionJob?.isActive == true) return
		evictionJob = scope.launch {
			var evictedCount = 0
			try {
				val limitBytes = maxCacheSizeMB * 1024 * 1024
				var currentSize = getCacheSizeBreakdown().totalSize
				if (currentSize <= limitBytes) return@launch
				
				// 按缓存文件的最后访问时间排序（打开文件时会 touch mtime），跳过正在播放的曲目。
				// 原来的 SQL 名为 "oldest" 却没有 ORDER BY，实际是按 rowid 随机顺序删。
				val candidates = db.trackDao().getOldestAccessedTrackStatesExcludingFav()
					.filter { !activeTracks.containsKey(it.id) }
					.map { it to (findCacheFile(it.id)?.file ?: it.getFile(tracksDir)) }
					.sortedBy { it.second.lastModified() }
				
				for ((record, file) in candidates) {
					if (currentSize <= limitBytes * 9 / 10) break
					val fileSize = if (record.state == ContentState.COMPLETE) {
						file.length()
					} else {
						minOf(
							record.sizeBytes,
							record.chunks.cardinality() * TrackStateEntity.CHUNK_SIZE
						)
					}
					if (file.exists() && file.delete()) {
						evictedCount++
						currentSize -= fileSize
					}
					// 只删缓存状态，保留元数据：离线索引和标签还在，下次播放会重新建状态。
					db.trackDao().deleteTrackStateById(record.id)
				}
			} catch (e: Exception) {
				Log.e(TAG, "Cache eviction failed", e)
			} finally {
				withContext(Dispatchers.Main) { onComplete(evictedCount) }
			}
		}
	}
	
	fun openTrackForStreaming(
		trackId: UUID, sizeBytes: Long, durationMs: Long, jellyfinClient: JellyfinClientManager
	): TrackStream {
		// 数据库被清空时补齐元数据可能走网络，必须在锁外完成。
		if (db.trackDao().getTrackById(trackId) == null) {
			runBlocking { jellyfinClient.getTrackMetadata(trackId) }
		}
		
		val lock = cacheLock(trackId)
		val (channel, sharedState) = synchronized(lock) {
			val previousQuality = findCacheFile(trackId)?.quality
			val previousState = db.trackDao().getTrackStateById(trackId)
			// 之前缓存的是别的档位（或大小对不上），位图不能复用，重建一条 PARTIAL
			if (previousState != null &&
				(previousState.sizeBytes != sizeBytes ||
					(previousQuality != null && previousQuality != AudioQuality.LOSSLESS))
			) {
				db.trackDao().deleteTrackStateById(trackId)
			}
			
			val cacheFile = File(tracksDir, "$trackId.cache")
			val openedChannel = FileChannel.open(
				cacheFile.toPath(),
				StandardOpenOption.READ,
				StandardOpenOption.WRITE,
				StandardOpenOption.CREATE,
				StandardOpenOption.SPARSE
			).also { channel ->
				if (sizeBytes > 0) {
					val buffer = ByteBuffer.wrap(byteArrayOf(0))
					channel.write(buffer, sizeBytes - 1)
				}
				// 记录访问时间，供缓存淘汰使用
				cacheFile.setLastModified(System.currentTimeMillis())
			}
			
			val existingState = activeTracks[trackId]
			val state = if (existingState != null) {
				existingState.addReader()
				existingState
			} else {
				var entry = db.trackDao().getTrackStateById(trackId)
				if (entry == null) {
					entry = TrackStateEntity(
						id = trackId,
						sizeBytes = sizeBytes,
						durationMs = durationMs,
						state = ContentState.PARTIAL,
						chunks = BitSet()
					)
					db.trackDao().insertTrackState(entry)
				}
				SharedTrackState(entry).apply { addReader() }.also { created ->
					activeTracks[trackId] = created
				}
			}
			openedChannel to state
		}
		
		val stream = TrackStream(
			trackId, sharedState, channel, db, jellyfinClient,
			onTrackCompleted = {
				scope.launch {
					// 无损下载完成后，低档缓存就没必要留了
					AudioQuality.entries
						.filter { it != AudioQuality.LOSSLESS }
						.forEach { cacheFile(trackId, it).delete() }
					prefetchAlbumArt(trackId, jellyfinClient)
					scheduleEviction()
				}
			}
		) {
			// Reader count is already decremented in TrackStream.close(); just drop
			// the shared state once nobody is left.
			activeTracks.computeIfPresent(trackId) { _, state ->
				if (state.activeReaders <= 0) null else state
			}
		}
		Log.i(TAG, "[$trackId] Stream opened")
		return stream
	}
	
	data class CachedTrack(val file: File, val quality: AudioQuality, val sizeBytes: Long)
	
	fun cacheFile(trackId: UUID, quality: AudioQuality): File =
		File(tracksDir, "$trackId${quality.fileNameSuffix}")
	
	/** 找出这首歌当前缓存的文件（每首歌只保留一份，优先高质量）。 */
	fun findCacheFile(trackId: UUID): CachedTrack? {
		AudioQuality.entries.sortedByDescending { it.rank }.forEach { quality ->
			val file = cacheFile(trackId, quality)
			if (file.exists() && file.length() > 0L) {
				return CachedTrack(file, quality, file.length())
			}
		}
		return null
	}
	
	fun getCachedTrackInfo(trackId: UUID): CachedTrack? {
		val state = db.trackDao().getTrackStateById(trackId) ?: return null
		if (state.state != ContentState.COMPLETE) return null
		val cached = findCacheFile(trackId) ?: return null
		// LRU 依据：真正播放过才算“访问”
		cached.file.setLastModified(System.currentTimeMillis())
		return cached
	}
	
	fun getCachedTrack(trackId: UUID): File? = getCachedTrackInfo(trackId)?.file
	
	fun getTrackInfo(trackId: UUID): TrackEntity? = db.trackDao().getTrackById(trackId)
	
	private fun deleteCacheFiles(trackId: UUID) {
		AudioQuality.entries.forEach { cacheFile(trackId, it).delete() }
	}

	/** 估算转码后的字节数，用于 ProxyFD 的总长度。 */
	fun estimateTranscodedSize(durationMs: Long, quality: AudioQuality): Long? {
		val bitrate = quality.bitrate ?: return null
		if (durationMs <= 0L) return null
		val bytes = bitrate.toLong() * durationMs / 8000L
		// 实测 Jellyfin 的 AAC 输出比理论值大 1.2%~3.7%（ADTS 头 + 编码开销），
		// 留 5% + 16KB，宁可略大，读到真实 EOF 自然结束
		return bytes + bytes / 20 + 16 * 1024
	}
	
	/**
	 * 转码档的边下边播：立刻返回句柄，后台下载写入 .part，
	 * 播放器读到哪里就阻塞到哪里的数据落盘。
	 */
	fun openTranscodedStream(
		trackId: UUID,
		quality: AudioQuality,
		durationMs: Long,
		client: JellyfinClientManager
	): TranscodeStream? {
		if (quality == AudioQuality.LOSSLESS) return null
		val totalSize = estimateTranscodedSize(durationMs, quality) ?: return null
		
		val target = cacheFile(trackId, quality)
		val tmp = File(target.parentFile, target.name + ".part")
		var writer: FileChannel? = null
		var stream: TranscodeStream? = null
		synchronized(cacheLock(trackId)) {
			transcodeStreams[trackId]?.let { existing ->
				if (!existing.isClosed()) return existing
			}
			tmp.delete()
			writer = try {
				FileChannel.open(
					tmp.toPath(),
					StandardOpenOption.WRITE,
					StandardOpenOption.CREATE,
					StandardOpenOption.TRUNCATE_EXISTING
				)
			} catch (e: Exception) {
				Log.w(TAG, "[$trackId] Cannot create transcode temp file", e)
				return null
			}
			val createdStream = TranscodeStream(trackId, tmp, totalSize)
			stream = createdStream
			transcodeStreams[trackId] = createdStream
		}
		val activeWriter = writer ?: return null
		val activeStream = stream ?: return null
		
		scope.launch(Dispatchers.IO) {
			try {
				val ok = client.downloadTrack(
					trackId = trackId,
					outputFile = activeWriter,
					byteOffset = 0L,
					byteLength = null,
					quality = quality,
					expectedBytes = totalSize,
					onProgress = { position -> activeStream.onProgress(position) }
				)
				try {
					activeWriter.close()
				} catch (_: Exception) {
				}
				
				val size = if (tmp.exists()) tmp.length() else 0L
				if (ok && size > 0L) {
					target.delete()
					if (tmp.renameTo(target)) {
						val totalChunks =
							((size + TrackStateEntity.CHUNK_SIZE - 1) / TrackStateEntity.CHUNK_SIZE).toInt()
						db.trackDao().insertTrackState(
							TrackStateEntity(
								id = trackId,
								state = ContentState.COMPLETE,
								chunks = BitSet().apply { set(0, totalChunks) },
								sizeBytes = size,
								durationMs = durationMs
							)
						)
						target.setLastModified(System.currentTimeMillis())
						AudioQuality.entries.filter { it != quality }
							.forEach { cacheFile(trackId, it).delete() }
						prefetchAlbumArt(trackId, client)
						scheduleEviction()
						Log.i(TAG, "[$trackId] Transcoded $quality cached ($size bytes)")
						activeStream.onFinished(true)
					} else {
						tmp.delete()
						activeStream.onFinished(false)
					}
				} else {
					tmp.delete()
					activeStream.onFinished(false)
				}
			} finally {
				transcodeStreams.remove(trackId, activeStream)
			}
		}
		
		return activeStream
	}
	
	/** 完整下载一首歌（任意档位）到缓存，成功则原子替换同曲目的其它档位。 */
	suspend fun downloadWholeTrack(
		trackId: UUID,
		quality: AudioQuality,
		durationMs: Long,
		client: JellyfinClientManager
	): Boolean = withContext(Dispatchers.IO) {
		val lock = cacheLock(trackId)
		val registered = synchronized(lock) { downloadingTracks.add(trackId) }
		if (!registered) {
			Log.w(TAG, "[$trackId] Download ($quality) already in progress, skipping")
			return@withContext false
		}
		try {
			val target = cacheFile(trackId, quality)
			val tmp = File(target.parentFile, target.name + ".tmp")
			tmp.delete()
			
			val ok = try {
				FileChannel.open(
					tmp.toPath(),
					StandardOpenOption.WRITE,
					StandardOpenOption.CREATE,
					StandardOpenOption.TRUNCATE_EXISTING
				).use { channel ->
					client.downloadTrack(
						trackId = trackId,
						outputFile = channel,
						byteOffset = 0L,
						byteLength = null,
						quality = quality
					)
				}
			} catch (e: Exception) {
				Log.w(TAG, "[$trackId] Download ($quality) failed: ${e.message}")
				false
			}
			
			if (!ok || !tmp.exists() || tmp.length() <= 0L) {
				tmp.delete()
				return@withContext false
			}
			
			val size = tmp.length()
			target.delete()
			if (!tmp.renameTo(target)) {
				tmp.delete()
				return@withContext false
			}
			
			val totalChunks =
				((size + TrackStateEntity.CHUNK_SIZE - 1) / TrackStateEntity.CHUNK_SIZE).toInt()
			db.trackDao().insertTrackState(
				TrackStateEntity(
					id = trackId,
					state = ContentState.COMPLETE,
					chunks = BitSet().apply { set(0, totalChunks) },
					sizeBytes = size,
					durationMs = durationMs
				)
			)
			target.setLastModified(System.currentTimeMillis())
			// 单档策略：替换掉其它档位的文件
			AudioQuality.entries.filter { it != quality }.forEach { cacheFile(trackId, it).delete() }
			Log.i(TAG, "[$trackId] Cached at $quality ($size bytes)")
			true
		} finally {
			synchronized(lock) { downloadingTracks.remove(trackId) }
		}
	}
	
	/**
	 * 离线索引：所有有缓存状态的曲目，附带元数据。
	 * 只读两遍数据库（全部元数据 + 全部状态），在内存里 join。
	 */
	fun getCachedEntries(): List<Pair<TrackEntity, TrackStateEntity>> {
		val metadata = db.trackDao().getAllTracks().associateBy { it.id }
		return db.trackDao().getAllTrackStates().mapNotNull { state ->
			metadata[state.id]?.let { it to state }
		}
	}
	
	fun getCachedEntry(trackId: UUID): Pair<TrackEntity, TrackStateEntity>? {
		val metadata = db.trackDao().getTrackById(trackId) ?: return null
		val state = db.trackDao().getTrackStateById(trackId) ?: return null
		return metadata to state
	}
	
	data class ExportTrack(
		val track: TrackEntity,
		val quality: AudioQuality,
		val file: File,
		val lyrics: TrackLyricsEntity?,
		val durationMs: Long
	)
	
	/** 所有可导出的完整缓存曲目（state == COMPLETE 且实际缓存文件非空）。 */
	fun getExportTracks(): List<ExportTrack> {
		val dao = db.trackDao()
		val metadata = dao.getAllTracks().associateBy { it.id }
		val lyrics = dao.getAllLyrics().associateBy { it.id }
		return dao.getAllTrackStates().mapNotNull { state ->
			if (state.state != ContentState.COMPLETE) return@mapNotNull null
			val cached = findCacheFile(state.id) ?: return@mapNotNull null
			val meta = metadata[state.id] ?: TrackEntity(id = state.id, lastFetched = 0L)
			ExportTrack(
				track = meta,
				quality = cached.quality,
				file = cached.file,
				lyrics = lyrics[state.id],
				durationMs = state.durationMs
			)
		}.sortedWith(
			compareBy<ExportTrack> { it.track.album.orEmpty().lowercase() }
				.thenBy { it.track.discNumber ?: Int.MAX_VALUE }
				.thenBy { it.track.trackNumber ?: Int.MAX_VALUE }
				.thenBy { it.track.title.orEmpty().lowercase() }
		)
	}
	
	fun isTrackActive(trackId: UUID): Boolean = isTrackInUseLocked(trackId)
	
	/**
	 * 从缓存包恢复一首曲目（由缓存包导入器在临时文件写完后调用）：
	 *  - 已有同档/更高档完整缓存或正在使用 -> 返回 false（跳过）
	 *  - 否则替换缓存文件、合并元数据（保留本机收藏状态）、写入 COMPLETE 状态与歌词
	 */
	fun restoreImportedTrack(pkg: CachePackageTrack, quality: AudioQuality, tempFile: File): Boolean {
		val trackId = UUID.fromString(pkg.id)
		val lock = cacheLock(trackId)
		synchronized(lock) {
			if (isTrackInUseLocked(trackId)) return false
			val existing = findCacheFile(trackId)
			val existingState = db.trackDao().getTrackStateById(trackId)
			if (existing != null && existingState?.state == ContentState.COMPLETE &&
				existing.quality.rank >= quality.rank
			) {
				return false
			}
			if (!tempFile.isFile || tempFile.length() <= 0L) return false
			
			val target = cacheFile(trackId, quality)
			AudioQuality.entries.filter { it != quality }.forEach { cacheFile(trackId, it).delete() }
			if (target.exists() && !target.delete()) return false
			if (!tempFile.renameTo(target)) {
				try {
					tempFile.inputStream().use { input ->
						target.outputStream().use { output -> input.copyTo(output) }
					}
					tempFile.delete()
				} catch (e: Exception) {
					target.delete()
					throw e
				}
			}
			try {
				val dao = db.trackDao()
				val incoming = pkg.toTrackEntity()
				val existingMeta = dao.getTrackById(trackId)
				val merged = if (existingMeta != null) {
					existingMeta.copy(isFavourite = existingMeta.isFavourite || incoming.isFavourite)
				} else {
					incoming
				}
				dao.insertTrack(merged)
				val size = target.length()
				val totalChunks =
					((size + TrackStateEntity.CHUNK_SIZE - 1) / TrackStateEntity.CHUNK_SIZE).toInt()
				dao.insertTrackState(
					TrackStateEntity(
						id = trackId,
						state = ContentState.COMPLETE,
						chunks = BitSet().apply { set(0, totalChunks) },
						sizeBytes = size,
						durationMs = if (pkg.durationMs > 0L) pkg.durationMs else (merged.duration ?: 0L)
					)
				)
				pkg.lyrics?.let { pkgLyrics ->
					val existingLyrics = dao.getTrackLyricsById(trackId)
					if (existingLyrics == null || existingLyrics.lastFetched < pkgLyrics.lastFetched) {
						dao.insertTrackLyrics(pkgLyrics.toEntity(trackId))
					}
				}
				target.setLastModified(System.currentTimeMillis())
			} catch (e: Exception) {
				target.delete()
				throw e
			}
			return true
		}
	}
	
	/**
	 * 修复历史脏数据：旧版本用 INSERT OR REPLACE 写元数据时会级联删掉
	 * track_state，留下没有索引的 .cache 文件。这里按实际磁盘占用把它们认领回来：
	 *  - 块占用覆盖整个文件 -> 视为 COMPLETE
	 *  - 否则 -> 建一条空位图的 PARTIAL，让“Complete Partial Downloads”接手
	 */
	fun recoverCacheIndexAsync() {
		scope.launch {
			recoverOrphanedCacheFiles()
			cleanupTruncatedTranscodes()
		}
	}
	
	/** 老版本可能把被掐断的转码流标成 COMPLETE，启动时按估算大小清理掉。 */
	private fun cleanupTruncatedTranscodes() {
		try {
			db.trackDao().getAllTrackStates().forEach { state ->
				if (state.state != ContentState.COMPLETE) return@forEach
				val cached = findCacheFile(state.id) ?: return@forEach
				if (cached.quality == AudioQuality.LOSSLESS) return@forEach
				val expected = estimateTranscodedSize(state.durationMs, cached.quality)
					?: return@forEach
				if (cached.sizeBytes < expected * 70 / 100) {
					Log.w(
						TAG,
						"[${state.id}] Dropping truncated cache: ${cached.sizeBytes} < $expected"
					)
					cached.file.delete()
					db.trackDao().deleteTrackStateById(state.id)
				}
			}
		} catch (e: Exception) {
			Log.e(TAG, "Truncated cache cleanup failed", e)
		}
	}
	
	private fun recoverOrphanedCacheFiles(): Int {
		return try {
			val known = db.trackDao().getAllTrackStates().map { it.id }.toSet()
			var recovered = 0
			tracksDir.listFiles()?.forEach { file ->
				if (!file.isFile || !file.name.endsWith(".cache")) return@forEach
				val id = try {
					UUID.fromString(AudioQuality.trackIdPart(file.name))
				} catch (e: Exception) {
					null
				} ?: return@forEach
				
				if (id in known) return@forEach
				val size = file.length()
				if (size <= 0L) {
					file.delete()
					return@forEach
				}
				// 元数据都没了就没法重建索引，交给用户重新扫描
				if (db.trackDao().getTrackById(id) == null) return@forEach
				
				val allocatedBytes = try {
					Os.stat(file.absolutePath).st_blocks * 512L
				} catch (e: Exception) {
					0L
				}
				val totalChunks =
					((size + TrackStateEntity.CHUNK_SIZE - 1) / TrackStateEntity.CHUNK_SIZE).toInt()
				val complete = allocatedBytes >= size * 98 / 100
				val chunks = BitSet().apply { if (complete) set(0, totalChunks) }
				
				db.trackDao().insertTrackState(
					TrackStateEntity(
						id = id,
						state = if (complete) ContentState.COMPLETE else ContentState.PARTIAL,
						chunks = chunks,
						sizeBytes = size,
						durationMs = 0L
					)
				)
				recovered++
			}
			if (recovered > 0) Log.i(TAG, "Recovered $recovered orphaned cache entries")
			recovered
		} catch (e: Exception) {
			Log.e(TAG, "Cache index recovery failed", e)
			0
		}
	}
	
	/** 只读本地库，离线层次不用联网取歌词。 */
	fun getCachedLyrics(trackId: UUID): TrackLyricsEntity? =
		db.trackDao().getTrackLyricsById(trackId)

	// ------------------------------------------------- cache maintenance --
	
	@Volatile
	private var lastEvictionCheck = 0L
	
	/** 一首歌刚下完时触发一次限流后的淘汰检查（README 里“不会自动清理”的问题）。 */
	private fun scheduleEviction() {
		val now = System.currentTimeMillis()
		if (now - lastEvictionCheck < 60_000) return
		lastEvictionCheck = now
		performEviction { }
	}
	
	/** 缓存完一首就把专辑封面拉下来，保证离线库也有图。 */
	private suspend fun prefetchAlbumArt(trackId: UUID, client: JellyfinClientManager) {
		try {
			val albumId = db.trackDao().getTrackById(trackId)?.albumId ?: return
			if (getCachedThumbnail(albumId) != null) return
			if (!client.isAuthenticated()) return
			downloadThumbnail(albumId, client, null)
		} catch (e: Exception) {
			Log.w(TAG, "Album art prefetch failed for $trackId: ${e.message}")
		}
	}
	
	data class CompleteResult(val completed: Int, val failed: Int, val skipped: Int)
	
	/**
	 * 把“只缓存了一半”的曲目补下完整。逐个补齐缺失的 chunk 区间，
	 * 失败也会保存已拿到的进度，下次继续。
	 */
	suspend fun completePartialTracks(
		client: JellyfinClientManager,
		onProgress: suspend (done: Int, total: Int, title: String) -> Unit
	): CompleteResult = withContext(Dispatchers.IO) {
		val partialIds = db.trackDao().getTrackIdsByState(ContentState.PARTIAL)
		var completed = 0
		var failed = 0
		var skipped = 0
		
		partialIds.forEachIndexed { index, trackId ->
			val state = db.trackDao().getTrackStateById(trackId)
			val metadata = db.trackDao().getTrackById(trackId)
			val title = metadata?.title ?: trackId.toString()
			onProgress(index, partialIds.size, title)
			
			if (state == null || metadata == null) {
				skipped++
				return@forEachIndexed
			}
			val lock = cacheLock(trackId)
			val registered = synchronized(lock) {
				if (activeTracks.containsKey(trackId)) false else downloadingTracks.add(trackId)
			}
			if (!registered) {
				skipped++
				return@forEachIndexed
			}
			try {
				val file = state.getFile(tracksDir)
				if (!file.exists() || state.sizeBytes <= 0L) {
					// 状态记录还在但文件没了：直接清掉脏数据
					db.trackDao().deleteTrackStateById(trackId)
					skipped++
					return@forEachIndexed
				}
				
				val albumId = metadata.albumId
				when {
					downloadMissingChunks(trackId, state, file, client) -> {
						completed++
						if (albumId != null && getCachedThumbnail(albumId) == null) {
							try {
								downloadThumbnail(albumId, client, null)
							} catch (_: Exception) {
							}
						}
					}
					
					else -> failed++
				}
			} finally {
				synchronized(lock) { downloadingTracks.remove(trackId) }
			}
		}
		
		onProgress(partialIds.size, partialIds.size, "")
		if (completed > 0) scheduleEviction()
		CompleteResult(completed, failed, skipped)
	}
	
	private suspend fun downloadMissingChunks(
		trackId: UUID,
		state: TrackStateEntity,
		file: File,
		client: JellyfinClientManager
	): Boolean {
		val chunkSize = TrackStateEntity.CHUNK_SIZE
		val totalChunks = (state.sizeBytes + chunkSize - 1) / chunkSize
		var success = true
		
		FileChannel.open(file.toPath(), StandardOpenOption.READ, StandardOpenOption.WRITE)
			.use { channel ->
				var chunk = state.chunks.nextClearBit(0).toLong()
				while (chunk < totalChunks) {
					val nextFilled = state.chunks.nextSetBit(chunk.toInt())
					val endExclusive = if (nextFilled == -1) totalChunks else nextFilled.toLong()
					val startOffset = chunk * chunkSize
					val endOffset = minOf(state.sizeBytes, endExclusive * chunkSize)
					
					val ok = client.downloadTrack(
						trackId = trackId,
						outputFile = channel,
						byteOffset = startOffset,
						byteLength = endOffset - startOffset
					)
					if (!ok) {
						success = false
						break
					}
					synchronized(state.chunks) {
						state.chunks.set(chunk.toInt(), endExclusive.toInt())
					}
					chunk = state.chunks.nextClearBit(endExclusive.toInt()).toLong()
				}
			}
		
		// 不管成功与否都落盘已经拿到的块，下次可以续传
		val fresh = db.trackDao().getTrackStateById(trackId) ?: return false
		val merged = fresh.chunks
		synchronized(state.chunks) { merged.or(state.chunks) }
		val complete = merged.cardinality().toLong() >= totalChunks
		db.trackDao().updateTrackState(
			fresh.copy(
				chunks = merged,
				state = if (complete) ContentState.COMPLETE else ContentState.PARTIAL
			)
		)
		if (complete) file.setLastModified(System.currentTimeMillis())
		return success && complete
	}
	
	data class FavouriteDownloadResult(
		val downloaded: Int, val skipped: Int, val failed: Int
	)
	
	/**
	 * 把收藏的曲目主动下载完整（不再指望用户从头听到尾）。
	 */
	suspend fun downloadFavouriteTracks(
		client: JellyfinClientManager,
		quality: AudioQuality,
		onProgress: suspend (done: Int, total: Int, title: String) -> Unit
	): FavouriteDownloadResult = withContext(Dispatchers.IO) {
		val ids = db.trackDao().getFavouriteTrackIds()
		var downloaded = 0
		var skipped = 0
		var failed = 0
		
		ids.forEachIndexed { index, trackId ->
			val metadata = db.trackDao().getTrackById(trackId)
			val title = metadata?.title ?: trackId.toString()
			onProgress(index, ids.size, title)
			
			if (metadata == null) {
				skipped++
				return@forEachIndexed
			}
			
			val cached = getCachedTrackInfo(trackId)
			if (cached != null && cached.quality.rank >= quality.rank &&
				db.trackDao().getTrackStateById(trackId)?.state == ContentState.COMPLETE
			) {
				skipped++
				return@forEachIndexed
			}
			if (activeTracks.containsKey(trackId)) {
				skipped++
				return@forEachIndexed
			}
			
			val duration = metadata.duration ?: 0L
			val mutex = downloadMutexes.getOrPut(trackId) { Mutex() }
			val ok = mutex.withLock {
				val again = getCachedTrackInfo(trackId)
				if (again != null && again.quality.rank >= quality.rank) {
					true
				} else {
					downloadWholeTrack(trackId, quality, duration, client)
				}
			}
			
			if (ok) {
				downloaded++
				metadata.albumId?.let { albumId ->
					if (getCachedThumbnail(albumId) == null) {
						try {
							downloadThumbnail(albumId, client, null)
						} catch (_: Exception) {
						}
					}
				}
			} else {
				failed++
			}
		}
		
		onProgress(ids.size, ids.size, "")
		if (downloaded > 0) scheduleEviction()
		FavouriteDownloadResult(downloaded, skipped, failed)
	}
	
	fun getCachedThumbnail(albumId: UUID): File? =
		File(thumbDir, "$albumId.jpg").takeIf { it.exists() }
	
	suspend fun downloadThumbnail(
		itemId: UUID, client: JellyfinClientManager, size: Point?
	): File? = withContext(Dispatchers.IO) {
		val file = File(thumbDir, "$itemId.jpg")
		if (file.exists()) return@withContext file
		if (client.downloadAlbumArt(itemId, file, size)) file else null
	}
	
	fun deletePartialFiles(excludeFavourites: Boolean = true) {
		val partialTracks = if (excludeFavourites) db.trackDao()
			.getTrackIdsByStateExcludingFav(ContentState.PARTIAL) else db.trackDao()
			.getTrackIdsByState(ContentState.PARTIAL)
		partialTracks.forEach { deleteCacheFiles(it) }
		if (excludeFavourites) db.trackDao()
			.deleteTracksByStateExcludingFav(ContentState.PARTIAL) else db.trackDao()
			.deleteTracksByState(ContentState.PARTIAL)
	}
	
	fun deleteAllAlbumArts(): Int {
		val files = thumbDir.listFiles() ?: return 0
		var count = 0
		files.forEach { if (it.delete()) count++ }
		return count
	}
	
	fun deleteAllTracks(excludeFavourites: Boolean = true) {
		val allTracks =
			if (excludeFavourites) db.trackDao().getTrackIdsExcludingFav() else db.trackDao()
				.getAllTrackIds()
		allTracks.forEach { deleteCacheFiles(it) }
		if (excludeFavourites) db.trackDao().deleteTracksExcludingFav() else db.trackDao()
			.deleteAllMetadata()
	}
	
	fun deleteFavouriteTracks() {
		db.trackDao().getFavouriteTrackIds().forEach { deleteCacheFiles(it) }
		db.trackDao().deleteFavouriteTracks()
	}
	
	data class QualityDeleteResult(
		val quality: AudioQuality,
		val deletedFiles: Int,
		val freedBytes: Long,
		val skippedFavourites: Int,
		val skippedActive: Int
	) {
		val skippedTotal: Int get() = skippedFavourites + skippedActive
	}
	
	/**
	 * 按音质删除缓存：只删选中后缀的文件；删除后若该曲目还有其它档位缓存，
	 * 保留 track_state 让剩余文件继续可索引；否则清理 track_state。
	 * 收藏、正在流式播放/转码/下载中的曲目会跳过；元数据、歌词、封面不动。
	 */
	fun deleteTracksByQuality(
		quality: AudioQuality,
		excludeFavourites: Boolean = true
	): QualityDeleteResult {
		val entries = CacheQualityFiles.listForQuality(tracksDir, quality)
		val favouriteIds = if (excludeFavourites) {
			db.trackDao().getFavouriteTrackIds().toSet()
		} else {
			emptySet()
		}
		val protectedSnapshot = HashSet<UUID>()
		protectedSnapshot.addAll(activeTracks.keys)
		protectedSnapshot.addAll(transcodeStreams.keys)
		protectedSnapshot.addAll(downloadingTracks)
		val selection = CacheQualityFiles.select(entries, favouriteIds, protectedSnapshot)
		
		var deletedFiles = 0
		var freedBytes = 0L
		var skippedActive = selection.skippedActive
		selection.deletable.forEach { entry ->
			val lock = cacheLock(entry.trackId)
			synchronized(lock) {
				// 快照后状态可能变化，删除前在分片锁内复查。
				if (isTrackInUseLocked(entry.trackId)) {
					skippedActive++
					return@synchronized
				}
				val file = entry.file
				if (!file.isFile) return@synchronized
				val size = file.length()
				if (file.delete()) {
					deletedFiles++
					freedBytes += size
					if (!CacheQualityFiles.hasAnyCacheFile(tracksDir, entry.trackId)) {
						db.trackDao().deleteTrackStateById(entry.trackId)
					}
				} else {
					Log.w(TAG, "Failed to delete ${quality.shortLabel} cache for ${entry.trackId}")
				}
			}
		}
		
		Log.i(
			TAG,
			"Quality delete ${quality.shortLabel}: deleted=$deletedFiles freed=$freedBytes " +
				"skippedFavourites=${selection.skippedFavourites} skippedActive=$skippedActive"
		)
		return QualityDeleteResult(
			quality = quality,
			deletedFiles = deletedFiles,
			freedBytes = freedBytes,
			skippedFavourites = selection.skippedFavourites,
			skippedActive = skippedActive
		)
	}
	
	data class CacheSizeBreakdown(
		val partialFilesSize: Long,
		val partialSongsNum: Int,
		val favouriteFilesSize: Long,
		val favouriteSongsNum: Int,
		val completeFilesSize: Long,
		val completeSongsNum: Int,
		val albumArtsSize: Long,
		val databaseSize: Long,
		val qualityCounts: Map<AudioQuality, Int> = emptyMap()
	) {
		val totalSize: Long get() = partialFilesSize + completeFilesSize + albumArtsSize + databaseSize
	}
	
	fun getCacheSizeBreakdown(): CacheSizeBreakdown {
		var partialSize = 0L
		var partialNum = 0
		var completeSize = 0L
		var completeNum = 0
		var favouritesSize = 0L
		var favouriteNum = 0
		val partialTracks = db.trackDao().getTrackIdsByState(ContentState.PARTIAL).toSet()
		val favouriteTracks = db.trackDao().getFavouriteTrackIds().toSet()
		val qualityCounts = mutableMapOf<AudioQuality, Int>()
		tracksDir.listFiles()?.forEach { file ->
			if (!file.isFile || !file.name.endsWith(".cache")) return@forEach
			val trackId = try {
				UUID.fromString(AudioQuality.trackIdPart(file.name))
			} catch (_: Exception) {
				return@forEach
			} ?: return@forEach
			val quality = AudioQuality.fromName(file.name)
			qualityCounts[quality] = (qualityCounts[quality] ?: 0) + 1
			if (partialTracks.contains(trackId)) {
				partialNum++
				val size = db.trackDao().getTrackStateById(trackId)?.chunks?.cardinality()
					?.times(TrackStateEntity.CHUNK_SIZE) ?: 0L
				if (favouriteTracks.contains(trackId)) {
					favouriteNum++; favouritesSize += size
				}
				partialSize += size
			} else {
				completeNum++
				val l = file.length()
				completeSize += l
				if (favouriteTracks.contains(trackId)) {
					favouriteNum++; favouritesSize += l
				}
			}
		}
		val dbSize = if (dbPath.exists()) dbPath.length() else 0L
		return CacheSizeBreakdown(
			partialSize,
			partialNum,
			favouritesSize,
			favouriteNum,
			completeSize,
			completeNum,
			(thumbDir.listFiles()?.sumOf { it.length() } ?: 0L),
			dbSize,
			qualityCounts)
	}
	
	fun shutdown() {
		scope.cancel()
	}
	
	companion object {
		private const val TAG = "TrackPlaybackManager"
	}
}

object TrackPlaybackManagerSingleton {
	private var INSTANCE: TrackPlaybackManager? = null
	fun getInstance(context: Context): TrackPlaybackManager = INSTANCE ?: synchronized(this) {
		INSTANCE ?: run {
			val appContext = context.applicationContext
			val client = JellyfinClientManager(appContext)
			TrackPlaybackManager(
				File(
				appContext.filesDir, "jellyfin_tracks"
			).apply { mkdirs() },
				File(appContext.cacheDir, "jellyfin_thumbs").apply { mkdirs() },
				AppDatabase.getDatabase(appContext),
				appContext.getDatabasePath(AppDatabase.DB_NAME),
				client.getMaxCacheSize()
			).also { INSTANCE = it }
		}
	}
}