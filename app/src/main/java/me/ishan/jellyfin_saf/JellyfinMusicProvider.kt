// SPDX-License-Identifier: GPL-3.0-only

package me.ishan.jellyfin_saf

import android.content.res.AssetFileDescriptor
import android.database.Cursor
import android.database.MatrixCursor
import android.graphics.Point
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.CancellationSignal
import android.os.Handler
import android.os.HandlerThread
import android.os.OperationCanceledException
import android.os.ParcelFileDescriptor
import android.os.ProxyFileDescriptorCallback
import android.os.StrictMode
import android.os.storage.StorageManager
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.provider.DocumentsContract.Root
import android.provider.DocumentsProvider
import android.provider.MediaStore
import android.util.Log
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import me.ishan.jellyfin_saf.DocumentId.CACHE_ROOT_ID
import me.ishan.jellyfin_saf.DocumentId.ROOT_ID
import me.ishan.jellyfin_saf.db.TrackEntity
import me.ishan.jellyfin_saf.db.TrackLyricsEntity
import me.ishan.jellyfin_saf.db.TrackStateEntity
import java.io.FileNotFoundException
import java.io.IOException


// TODO: Add FLAG_SUPPORTS_METADATA
class JellyfinMusicProvider : DocumentsProvider() {
	
	private lateinit var jellyfinClient: JellyfinClientManager
	private lateinit var playbackManager: TrackPlaybackManager
	
	private val proxyThreads = mutableListOf<HandlerThread>()
	private val proxyHandlers = mutableListOf<Handler>()
	private val nextHandlerIndex = java.util.concurrent.atomic.AtomicInteger(0)
	
	companion object {
		private const val TAG = "JellyfinMusicProvider"
		
		private val DEFAULT_ROOT_PROJECTION = arrayOf(
			Root.COLUMN_ROOT_ID,
			Root.COLUMN_MIME_TYPES,
			Root.COLUMN_FLAGS,
			Root.COLUMN_ICON,
			Root.COLUMN_TITLE,
			Root.COLUMN_SUMMARY,
			Root.COLUMN_AVAILABLE_BYTES,
			Root.COLUMN_DOCUMENT_ID
		)
		
		private val DEFAULT_DOCUMENT_PROJECTION = arrayOf(
			Document.COLUMN_DOCUMENT_ID,
			Document.COLUMN_MIME_TYPE,
			Document.COLUMN_DISPLAY_NAME,
			Document.COLUMN_LAST_MODIFIED,
			Document.COLUMN_FLAGS,
			Document.COLUMN_SIZE,
			Document.COLUMN_SUMMARY,
			
			// Poweramp metadata
			MediaStore.Audio.Media.TITLE,
			MediaStore.Audio.Media.ARTIST,
			MediaStore.Audio.Media.ALBUM,
			MediaStore.Audio.Media.DURATION,
			MediaStore.Audio.Media.YEAR,
			MediaStore.Audio.Media.TRACK,
			MediaStore.Audio.Media.DISC_NUMBER,
			MediaStore.Audio.Media.IS_MUSIC,
			MediaStore.Audio.Media.DATE_ADDED,
			MediaStore.Audio.Media.IS_FAVORITE,
			MediaStore.Audio.Media.ALBUM_ARTIST,
			MediaStore.Audio.Media.GENRE,
			
			// Lyrics
			"lyrics",
			"lyrics_synced",
			
			// Poweramp flags
			"com.maxmpz.poweramp.provider.COLUMN_FLAGS"
		)
		
		private const val COLUMN_TRACK_LYRICS = "lyrics"
		private const val COLUMN_TRACK_LYRICS_SYNCED = "lyrics_synced"
		private const val COLUMN_POWERAMP_FLAGS = "com.maxmpz.poweramp.provider.COLUMN_FLAGS"
	}
	
	override fun onCreate(): Boolean {
		// TODO: remove later?
		StrictMode.setVmPolicy(
			StrictMode.VmPolicy.Builder().detectLeakedClosableObjects().penaltyLog()
				.penaltyDropBox().build()
		)
		
		context?.let { ctx ->
			jellyfinClient = JellyfinClientManager(
				context = ctx,
			)
			
			playbackManager = TrackPlaybackManagerSingleton.getInstance(context = ctx)
			// 后台认领没有索引的缓存文件（老版本级联删除留下的）
			playbackManager.recoverCacheIndexAsync()
			
			// Initialize proxy thread pool
			synchronized(proxyThreads) {
				if (proxyThreads.isEmpty()) {
					for (i in 0 until 4) {
						val thread = HandlerThread("JellyfinProxy-$i")
						thread.start()
						proxyThreads.add(thread)
						proxyHandlers.add(Handler(thread.looper))
					}
				}
			}
			
			Log.i(TAG, "JellyfinMusicProvider initialized with server: ${jellyfinClient.getUrl()}")
			
			return true
		}
		return false
	}
	
	// ---------------------------------------------------------------- roots --
	
	override fun queryRoots(projection: Array<out String>?): Cursor {
		val requested = projection ?: DEFAULT_ROOT_PROJECTION
		val cols = requested.toSet()
		val result = MatrixCursor(requested)
		
		// 1) 在线库：边下边播
		result.newRow().apply {
			putIf(cols, Root.COLUMN_ROOT_ID, ROOT_ID)
			putIf(cols, Root.COLUMN_MIME_TYPES, "audio/*")
			putIf(cols, Root.COLUMN_FLAGS, Root.FLAG_SUPPORTS_IS_CHILD)
			putIf(cols, Root.COLUMN_TITLE, "Jellyfin Music")
			putIf(cols, Root.COLUMN_SUMMARY, "Stream from your Jellyfin server")
			putIf(cols, Root.COLUMN_DOCUMENT_ID, ROOT_ID)
		}
		
		// 2) 物理目录：按服务器上的文件路径还原，绕过标签聚合
		result.newRow().apply {
			putIf(cols, Root.COLUMN_ROOT_ID, DocumentId.FOLDERS_ROOT_ID)
			putIf(cols, Root.COLUMN_MIME_TYPES, "audio/*")
			putIf(cols, Root.COLUMN_FLAGS, Root.FLAG_SUPPORTS_IS_CHILD)
			putIf(cols, Root.COLUMN_TITLE, "Jellyfin Folders")
			putIf(cols, Root.COLUMN_SUMMARY, "Original folder structure from file paths")
			putIf(cols, Root.COLUMN_DOCUMENT_ID, DocumentId.FOLDERS_ROOT_ID)
		}
		
		// 3) 离线缓存：只列已完整下载的曲目，完全走本地数据库
		val usableBytes = context?.filesDir?.usableSpace ?: 0L
		result.newRow().apply {
			putIf(cols, Root.COLUMN_ROOT_ID, CACHE_ROOT_ID)
			putIf(cols, Root.COLUMN_MIME_TYPES, "audio/*")
			putIf(cols, Root.COLUMN_FLAGS, Root.FLAG_SUPPORTS_IS_CHILD or Root.FLAG_LOCAL_ONLY)
			putIf(cols, Root.COLUMN_TITLE, "Jellyfin Cache")
			putIf(cols, Root.COLUMN_SUMMARY, "Downloaded tracks, playable offline")
			putIf(cols, Root.COLUMN_AVAILABLE_BYTES, usableBytes)
			putIf(cols, Root.COLUMN_DOCUMENT_ID, CACHE_ROOT_ID)
		}
		
		return result
	}
	
	// ------------------------------------------------------------ documents --
	
	override fun queryDocument(docId: String, projection: Array<out String>?): MatrixCursor {
		val documentId = DocumentId.parse(docId)
			?: throw FileNotFoundException("Unknown document id: $docId")
		val requested = projection ?: DEFAULT_DOCUMENT_PROJECTION
		val cols = requested.toSet()
		val result = MatrixCursor(requested)
		Log.d(TAG, "queryDocument $documentId")
		
		when (documentId) {
			is DocumentId.Type.Root -> addDirectory(
				result, cols, ROOT_ID, "Jellyfin Music", Document.FLAG_DIR_PREFERS_GRID
			)
			
			is DocumentId.Type.FoldersRoot -> addDirectory(
				result, cols, DocumentId.FOLDERS_ROOT_ID, "Jellyfin Folders",
				Document.FLAG_DIR_PREFERS_GRID
			)
			
			is DocumentId.Type.Folder -> {
				val name = documentId.path.substringAfterLast('/')
					.ifBlank { "Jellyfin Folders" }
				addDirectory(
					result, cols, docId, name, Document.FLAG_DIR_PREFERS_GRID
				)
			}
			
			is DocumentId.Type.Artist -> {
				val name = FolderLibrary.get(context ?: return result)
					?.artist(documentId.key)?.name ?: documentId.key
				addDirectory(
					result, cols, docId, name, Document.FLAG_DIR_PREFERS_GRID
				)
			}
			
			is DocumentId.Type.FolderAlbum -> {
				val name = FolderLibrary.get(context ?: return result)
					?.album(documentId.artistKey, documentId.albumKey)?.name
					?: documentId.albumKey
				addDirectory(
					result, cols, docId, name, Document.FLAG_DIR_PREFERS_GRID
				)
			}
			
			is DocumentId.Type.CacheRoot -> addDirectory(
				result, cols, CACHE_ROOT_ID, "Jellyfin Cache",
				Document.FLAG_DIR_PREFERS_GRID or Document.FLAG_SUPPORTS_THUMBNAIL
			)
			
			is DocumentId.Type.Album -> throw IOException("queryDocument called on type album? $documentId")
			
			is DocumentId.Type.CacheAlbum -> {
				val name = playbackManager.getCachedEntries()
					.firstOrNull { (it.first.albumId ?: DocumentId.UNKNOWN_ALBUM_ID) == documentId.albumId }
					?.first?.album ?: "Unknown Album"
				addDirectory(
					result, cols, docId, name,
					Document.FLAG_DIR_PREFERS_GRID or Document.FLAG_SUPPORTS_THUMBNAIL
				)
			}
			
			is DocumentId.Type.Track -> {
				try {
					val (meta, lyrics) = runBlocking {
						val p1 = async { jellyfinClient.getTrackMetadata(documentId.trackId) }
						
						// Fetch lyrics only when the caller actually asked for them
						val p2 = if (requested.contains(COLUMN_TRACK_LYRICS) ||
							requested.contains(COLUMN_TRACK_LYRICS_SYNCED)
						) {
							async { jellyfinClient.getLyrics(documentId.trackId) }
						} else {
							async { null }
						}
						
						p1.await() to p2.await()
					}
					val metadata = meta ?: return result
					val cached = playbackManager.getCachedTrackInfo(documentId.trackId)
					val reportedSize = cached?.sizeBytes
						?: if (jellyfinClient.getQuality() != AudioQuality.LOSSLESS) {
							playbackManager.estimateTranscodedSize(
								documentId.durationMs, jellyfinClient.getQuality()
							)
						} else null
					addTrackRow(
						result, cols, docId, metadata,
						size = reportedSize ?: metadata.size ?: documentId.sizeBytes,
						lastModified = metadata.lastFetched,
						lyrics = lyrics,
						mime = playbackMime(metadata)
					)
				} catch (e: Exception) {
					Log.e(TAG, "Error querying track", e)
				}
			}
			
			is DocumentId.Type.CacheTrack -> {
				val entry = playbackManager.getCachedEntry(documentId.trackId)
					?: throw FileNotFoundException("Track not cached: $docId")
				val (metadata, state) = entry
				if (state.state != ContentState.COMPLETE) {
					throw FileNotFoundException("Track not fully cached: $docId")
				}
				// 离线层次：只读本地数据库，不碰网络
				addTrackRow(
					result, cols, docId, metadata,
					size = state.sizeBytes,
					lastModified = metadata.lastFetched,
					lyrics = playbackManager.getCachedLyrics(documentId.trackId),
					mime = cachedMime(metadata)
				)
			}
			
			is DocumentId.Type.Thumb -> throw IOException("queryDocument called on thumb")
			
			is DocumentId.Type.Lyric -> throw IOException("queryDocument called on lyrics")
		}
		
		return result
	}
	
	override fun queryChildDocuments(
		parentDocumentId: String, projection: Array<out String>?, sortOrder: String?
	): Cursor {
		val parentId = DocumentId.parse(parentDocumentId)
			?: throw FileNotFoundException("Unknown parent id: $parentDocumentId")
		val requested = projection ?: DEFAULT_DOCUMENT_PROJECTION
		val cols = requested.toSet()
		val result = MatrixCursor(requested)
		Log.d(TAG, "queryChildDocument $parentId (sort=$sortOrder)")
		
		try {
			when (parentId) {
				is DocumentId.Type.Root -> {
					// 与 Folders 根共用 Room 快照，不再在浏览时请求服务器
					LocalLibrary.albums(context ?: return result).forEach { album ->
						result.newRow().apply {
							putIf(cols, Document.COLUMN_DOCUMENT_ID, DocumentId.forAlbum(album.id))
							putIf(cols, Document.COLUMN_MIME_TYPE, Document.MIME_TYPE_DIR)
							putIf(cols, Document.COLUMN_DISPLAY_NAME, album.name)
							putIf(cols, Document.COLUMN_SUMMARY, "${album.tracks.size} Songs")
							putIf(
								cols, Document.COLUMN_FLAGS,
								Document.FLAG_SUPPORTS_THUMBNAIL or Document.FLAG_SUPPORTS_METADATA
							)
						}
					}
				}
				
				is DocumentId.Type.FoldersRoot -> addArtists(result, cols)
				
				is DocumentId.Type.Artist -> addAlbums(result, cols, parentId.key)
				
				is DocumentId.Type.FolderAlbum -> addAlbumTracks(
					result, cols, parentId.artistKey, parentId.albumKey
				)
				
				is DocumentId.Type.Folder -> addFolderChildren(result, cols, parentId.path)
				
				is DocumentId.Type.Album -> {
					val album = LocalLibrary.album(context ?: return result, parentId.albumId)
					album?.tracks?.forEach { track ->
						val docId = DocumentId.forTrack(
							parentId.albumId, track.id, track.size ?: 0L, track.duration ?: 0L
						)
						addTrackRow(
							result, cols, docId, track,
							size = track.size, lastModified = track.lastFetched, lyrics = null,
							mime = playbackMime(track)
						)
					}
				}
				
				is DocumentId.Type.CacheRoot -> {
					// 虚拟专辑：只包含完整缓存的曲目，元数据全部来自本地库
					val cached = playbackManager.getCachedEntries()
						.filter { it.second.state == ContentState.COMPLETE }
					
					cached
						.groupBy { it.first.albumId ?: DocumentId.UNKNOWN_ALBUM_ID }
						.entries
						.sortedBy { (it.value.first().first.album ?: "").lowercase() }
						.forEach { (albumId, tracks) ->
							val albumName = tracks.first().first.album ?: "Unknown Album"
							val albumArtist = tracks.first().first.albumArtist.orEmpty()
							val bytes = tracks.sumOf { it.second.sizeBytes }
							result.newRow().apply {
								putIf(
									cols, Document.COLUMN_DOCUMENT_ID,
									DocumentId.forCacheAlbum(albumId)
								)
								putIf(cols, Document.COLUMN_MIME_TYPE, Document.MIME_TYPE_DIR)
								putIf(cols, Document.COLUMN_DISPLAY_NAME, albumName)
								putIf(
									cols, Document.COLUMN_SUMMARY,
									buildString {
										append("${tracks.size} cached songs · ${formatBytes(bytes)}")
										if (albumArtist.isNotBlank()) append(" · $albumArtist")
									})
								putIf(
									cols, Document.COLUMN_FLAGS,
									Document.FLAG_SUPPORTS_THUMBNAIL or Document.FLAG_SUPPORTS_METADATA
								)
							}
						}
				}
				
				is DocumentId.Type.CacheAlbum -> {
					playbackManager.getCachedEntries()
						.filter {
							it.second.state == ContentState.COMPLETE &&
								(it.first.albumId ?: DocumentId.UNKNOWN_ALBUM_ID) == parentId.albumId
						}
						.sortedWith(
							compareBy<Pair<TrackEntity, TrackStateEntity>> {
								it.first.trackNumber ?: Int.MAX_VALUE
							}.thenBy { it.first.title.orEmpty().lowercase() }
						)
						.forEach { (metadata, state) ->
							val sizeBytes = state.sizeBytes.takeIf { it > 0L }
								?: metadata.size ?: 0L
							val durationMs = state.durationMs.takeIf { it > 0L }
								?: metadata.duration ?: 0L
							val docId = DocumentId.forCacheTrack(
								parentId.albumId, metadata.id, sizeBytes, durationMs
							)
							addTrackRow(
								result, cols, docId, metadata,
								size = state.sizeBytes,
								lastModified = metadata.lastFetched,
								lyrics = playbackManager.getCachedLyrics(metadata.id),
								mime = cachedMime(metadata)
							)
						}
				}
				
				is DocumentId.Type.Track -> throw IOException("Tracks have no children")
				is DocumentId.Type.CacheTrack -> throw IOException("Tracks have no children")
				is DocumentId.Type.Lyric -> throw IOException("Lyrics have no children")
				is DocumentId.Type.Thumb -> throw IOException("Thumbs have no children")
				else -> throw IOException("Unknown branch in queryChildDocuments")
			}
		} catch (e: Exception) {
			Log.e(TAG, "Error querying children of $parentId", e)
		}
		
		return result
	}
	
	/*
	openDocument is only ever used for audio content
	 */
	override fun openDocument(
		docId: String, mode: String, signal: CancellationSignal?
	): ParcelFileDescriptor {
		val documentId = DocumentId.parse(docId)
			?: throw FileNotFoundException("Unknown document id: $docId")
		
		when (documentId) {
			is DocumentId.Type.Track -> {
				val quality = jellyfinClient.getQuality()
				val cached = playbackManager.getCachedTrackInfo(documentId.trackId)
				DiagLog.i(
					"OPEN",
					"track=${documentId.trackId} quality=$quality " +
						"cached=${cached?.quality} cachedSize=${cached?.file?.length()}"
				)
				
				// 1) 缓存档位不低于请求，直接播缓存
				if (cached != null && cached.quality.rank >= quality.rank) {
					Log.d(
						TAG,
						"[${documentId.trackId}] Cache hit at ${cached.quality} (requested $quality)"
					)
					return ParcelFileDescriptor.open(cached.file, ParcelFileDescriptor.MODE_READ_ONLY)
				}
				
				// 2) 需要转码档：立刻返回 ProxyFD，后台边下边写，绝不阻塞 openDocument
				if (quality != AudioQuality.LOSSLESS) {
					val stream = playbackManager.openTranscodedStream(
						documentId.trackId, quality, documentId.durationMs, jellyfinClient
					)
					if (stream != null) {
						Log.d(TAG, "[${documentId.trackId}] Streaming transcode $quality")
						signal?.setOnCancelListener { stream.close() }
						if (signal?.isCanceled == true) {
							stream.close()
							throw OperationCanceledException("received cancellation signal")
						}
						return openViaProxyFdForTranscode(stream)
					}
					// 无法开始转码：有旧缓存就先播旧缓存
					cached?.let {
						Log.w(TAG, "[${documentId.trackId}] Transcode unavailable, using cache")
						return ParcelFileDescriptor.open(it.file, ParcelFileDescriptor.MODE_READ_ONLY)
					}
				}
				
				Log.d(TAG, "[${documentId.trackId}] Opening document for streaming")
				val trackStream = playbackManager.openTrackForStreaming(
					documentId.trackId,
					documentId.sizeBytes,
					documentId.durationMs,
					jellyfinClient
				)
				signal?.setOnCancelListener {
					Log.d(TAG, "[${documentId.trackId}] Cancellation fired during openDocument")
					trackStream.close()
				}
				
				if (signal?.isCanceled == true) {
					trackStream.close()
					throw OperationCanceledException("received cancellation signal")
				}
				
				return openViaProxyFd(documentId, trackStream)
			}
			
			is DocumentId.Type.CacheTrack -> {
				// 离线层次绝不允许回落成流式：没缓存就是没有。
				val file = playbackManager.getCachedTrack(documentId.trackId)
					?: throw FileNotFoundException("Track not cached: $docId")
				Log.d(TAG, "[${documentId.trackId}] Opening cached document ${file.length()} bytes")
				return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
			}
			
			else -> throw IOException(
				"openDocument is not supported for this type! type=$documentId"
			)
		}
	}
	
	private fun openViaProxyFd(
		documentId: DocumentId.Type.Track, trackStream: TrackStream
	): ParcelFileDescriptor {
		val storageManager = context?.getSystemService(android.content.Context.STORAGE_SERVICE) as StorageManager
		
		val index = nextHandlerIndex.getAndIncrement() % proxyHandlers.size
		val handler = proxyHandlers[index]
		Log.d(TAG, "[${documentId.trackId}] ProxyFD opened on thread $index")
		
		return storageManager.openProxyFileDescriptor(
			ParcelFileDescriptor.MODE_READ_ONLY, object : ProxyFileDescriptorCallback() {
				override fun onGetSize(): Long = documentId.sizeBytes
				
				override fun onRead(offset: Long, size: Int, data: ByteArray): Int =
					trackStream.read(data, offset, size)
				
				override fun onRelease() {
					Log.d(TAG, "[${documentId.trackId}] ProxyFD released")
					trackStream.close()
				}
			}, handler
		)
	}
	
	private fun openViaProxyFdForTranscode(stream: TranscodeStream): ParcelFileDescriptor {
		val storageManager =
			context?.getSystemService(android.content.Context.STORAGE_SERVICE) as StorageManager
		val index = nextHandlerIndex.getAndIncrement() % proxyHandlers.size
		val handler = proxyHandlers[index]
		
		return storageManager.openProxyFileDescriptor(
			ParcelFileDescriptor.MODE_READ_ONLY, object : ProxyFileDescriptorCallback() {
				override fun onGetSize(): Long = stream.totalSize
				
				override fun onRead(offset: Long, size: Int, data: ByteArray): Int =
					stream.read(data, offset, size)
				
				override fun onRelease() {
					Log.d(TAG, "[${stream.trackId}] Transcode FD released")
					stream.close()
				}
			}, handler
		)
	}
	
	override fun openDocumentThumbnail(
		documentId: String, sizeHint: Point?, signal: CancellationSignal?
	): AssetFileDescriptor {
		val albumId = when (val docId = DocumentId.parse(documentId)) {
			is DocumentId.Type.Album -> docId.albumId
			is DocumentId.Type.CacheAlbum -> docId.albumId
			is DocumentId.Type.FolderAlbum -> {
				val tree = FolderLibrary.get(context ?: throw FileNotFoundException("no context"))
				val album = tree?.album(docId.artistKey, docId.albumKey)
				val firstTrack = album?.tracks?.firstOrNull()?.trackId
				val fromMeta = firstTrack?.let { playbackManager.getTrackInfo(it)?.albumId }
				val fromKey = runCatching { org.jellyfin.sdk.model.UUID.fromString(docId.albumKey) }
					.getOrNull()
				fromMeta ?: fromKey
					?: throw FileNotFoundException("No album for ${docId.albumKey}")
			}
			is DocumentId.Type.Track -> docId.albumId
			is DocumentId.Type.CacheTrack -> docId.albumId
			else -> throw IOException(
				"openDocumentThumbnail is only supported for albums & tracks. Got $docId"
			)
		}
		
		var thumbFile = playbackManager.getCachedThumbnail(albumId)
		
		if (thumbFile == null) {
			// 离线时不要为了封面去阻塞 binder 线程做一次注定失败的网络请求
			if (!hasNetwork()) {
				throw FileNotFoundException("No cached thumbnail for $albumId and no network")
			}
			Log.d(TAG, "[$albumId] Downloading thumbnail")
			thumbFile = runBlocking {
				playbackManager.downloadThumbnail(albumId, jellyfinClient, sizeHint)
			} ?: throw FileNotFoundException("Thumbnail not available")
		}
		return AssetFileDescriptor(
			ParcelFileDescriptor.open(thumbFile, ParcelFileDescriptor.MODE_READ_ONLY),
			0,
			AssetFileDescriptor.UNKNOWN_LENGTH
		)
	}
	
	override fun isChildDocument(parentDocumentId: String, documentId: String): Boolean {
		if (parentDocumentId == documentId) return true
		
		val parentId = DocumentId.parse(parentDocumentId) ?: return false
		val docId = DocumentId.parse(documentId) ?: return false
		
		return when (parentId) {
			is DocumentId.Type.Root -> true
			// 目录根下面既有子目录，也可能直接有曲目（库根目录的文件）
			// Android 会用树根校验树里每一个文档，所以根节点必须接受所有后代
			is DocumentId.Type.FoldersRoot ->
				docId is DocumentId.Type.Artist ||
					docId is DocumentId.Type.FolderAlbum ||
					docId is DocumentId.Type.Track
			is DocumentId.Type.Artist ->
				docId is DocumentId.Type.FolderAlbum || docId is DocumentId.Type.Track
			is DocumentId.Type.FolderAlbum -> docId is DocumentId.Type.Track
			is DocumentId.Type.Folder ->
				docId is DocumentId.Type.Folder || docId is DocumentId.Type.Track
			is DocumentId.Type.Album -> docId is DocumentId.Type.Track
			is DocumentId.Type.CacheRoot -> docId is DocumentId.Type.CacheAlbum ||
				docId is DocumentId.Type.CacheTrack
			
			is DocumentId.Type.CacheAlbum -> docId is DocumentId.Type.CacheTrack
			else -> false
		}
	}
	
	override fun shutdown() {
		playbackManager.shutdown()
		synchronized(proxyThreads) {
			proxyThreads.forEach { it.quitSafely() }
			proxyThreads.clear()
			proxyHandlers.clear()
		}
		super.shutdown()
	}
	
	// -------------------------------------------------------------- helpers --
	
	private fun addArtists(cursor: MatrixCursor, cols: Set<String>) {
		val tree = FolderLibrary.get(context ?: return) ?: return
		tree.artists.forEach { artist ->
			cursor.newRow().apply {
				putIf(cols, Document.COLUMN_DOCUMENT_ID, DocumentId.forArtist(artist.key))
				putIf(cols, Document.COLUMN_MIME_TYPE, Document.MIME_TYPE_DIR)
				putIf(cols, Document.COLUMN_DISPLAY_NAME, artist.name)
				putIf(cols, Document.COLUMN_SUMMARY, "${artist.albums.size} albums")
				putIf(cols, Document.COLUMN_FLAGS, 0)
			}
		}
	}
	
	private fun addAlbums(cursor: MatrixCursor, cols: Set<String>, artistKey: String) {
		val tree = FolderLibrary.get(context ?: return) ?: return
		val artist = tree.artist(artistKey) ?: return
		artist.albums.forEach { album ->
			cursor.newRow().apply {
				putIf(
					cols, Document.COLUMN_DOCUMENT_ID,
					DocumentId.forFolderAlbum(artist.key, album.key)
				)
				putIf(cols, Document.COLUMN_MIME_TYPE, Document.MIME_TYPE_DIR)
				putIf(cols, Document.COLUMN_DISPLAY_NAME, album.name)
				putIf(cols, Document.COLUMN_SUMMARY, "${album.tracks.size} songs")
				putIf(cols, Document.COLUMN_FLAGS, Document.FLAG_SUPPORTS_THUMBNAIL)
			}
		}
	}
	
	private fun addAlbumTracks(
		cursor: MatrixCursor,
		cols: Set<String>,
		artistKey: String,
		albumKey: String
	) {
		val tree = FolderLibrary.get(context ?: return) ?: return
		val album = tree.album(artistKey, albumKey) ?: return
		album.tracks.forEach { ref ->
			val metadata = playbackManager.getTrackInfo(ref.trackId)
				?: runBlocking { jellyfinClient.getTrackMetadata(ref.trackId) }
				?: return@forEach
			val albumId = metadata.albumId ?: DocumentId.UNKNOWN_ALBUM_ID
			val docId = DocumentId.forTrack(
				albumId, metadata.id, metadata.size ?: 0L, metadata.duration ?: 0L
			)
			addTrackRow(
				cursor, cols, docId, metadata,
				size = metadata.size,
				lastModified = metadata.lastFetched,
				lyrics = null,
				displayName = ref.title,
				mime = playbackMime(metadata)
			)
		}
	}
	
	/** 旧版目录树的兼容入口，新树不再产生 dir; 文档。 */
	private fun addFolderChildren(cursor: MatrixCursor, cols: Set<String>, path: String) {
		// no-op：旧树已被 artist/album 结构取代
	}
	
	private fun addDirectory(
		cursor: MatrixCursor,
		cols: Set<String>,
		docId: String,
		displayName: String,
		flags: Int
	) {
		cursor.newRow().apply {
			putIf(cols, Document.COLUMN_DOCUMENT_ID, docId)
			putIf(cols, Document.COLUMN_MIME_TYPE, Document.MIME_TYPE_DIR)
			putIf(cols, Document.COLUMN_DISPLAY_NAME, displayName)
			putIf(cols, Document.COLUMN_FLAGS, flags)
		}
	}
	
	/**
	 * 播放器会按 MIME 选解码器：转码档实际输出是 AAC（ADTS），
	 * 但数据库里存的是原始文件的 MIME（flac/mp3）。不修正的话，
	 * 部分播放器（例如某些 Poweramp 构建）会拿 FLAC 解码器去解 AAC，直接失败。
	 */
	private fun playbackMime(track: TrackEntity): String {
		if (jellyfinClient.getQuality() == AudioQuality.LOSSLESS) {
			return track.mimeType ?: "audio/*"
		}
		return "audio/aac"
	}
	
	/** 已缓存文件按真实后缀判断，避免报告错的类型。 */
	private fun cachedMime(track: TrackEntity): String {
		val file = playbackManager.getCachedTrack(track.id)
		return when {
			file == null -> track.mimeType ?: "audio/*"
			file.name.contains(".aac") -> "audio/aac"
			else -> track.mimeType ?: "audio/*"
		}
	}
	
	private fun addTrackRow(
		cursor: MatrixCursor,
		cols: Set<String>,
		docId: String,
		track: TrackEntity,
		size: Long?,
		lastModified: Long?,
		lyrics: TrackLyricsEntity?,
		displayName: String? = null,
		mime: String? = null
	) {
		cursor.newRow().apply {
			putIf(cols, Document.COLUMN_DOCUMENT_ID, docId)
			putIf(cols, Document.COLUMN_MIME_TYPE, mime ?: track.mimeType ?: "audio/*")
			putIf(cols, Document.COLUMN_DISPLAY_NAME, displayName ?: track.title)
			putIf(cols, Document.COLUMN_SIZE, size)
			putIf(cols, Document.COLUMN_LAST_MODIFIED, lastModified)
			putIf(cols, Document.COLUMN_FLAGS, Document.FLAG_SUPPORTS_THUMBNAIL)
			
			// Poweramp metadata — the whole point of the cache root is that these
			// are present offline too.
			putIf(cols, MediaStore.Audio.Media.TITLE, track.title)
			putIf(cols, MediaStore.Audio.Media.ARTIST, track.artist)
			putIf(cols, MediaStore.Audio.Media.ALBUM, track.album)
			putIf(cols, MediaStore.Audio.Media.DURATION, track.duration)
			putIf(cols, MediaStore.Audio.Media.YEAR, track.year)
			putIf(cols, MediaStore.Audio.Media.TRACK, track.trackNumber)
			putIf(cols, MediaStore.Audio.AudioColumns.TRACK, track.trackNumber)
			putIf(cols, MediaStore.Audio.Media.DISC_NUMBER, track.discNumber)
			putIf(cols, MediaStore.Audio.Media.DATE_ADDED, track.dateCreated)
			putIf(cols, MediaStore.Audio.Media.IS_FAVORITE, track.isFavourite)
			putIf(cols, MediaStore.Audio.Media.ALBUM_ARTIST, track.albumArtist)
			putIf(cols, MediaStore.Audio.Media.GENRE, track.genres)
			putIf(cols, MediaStore.Audio.Media.IS_MUSIC, 1)
			
			lyrics?.let { lyric ->
				putIf(cols, COLUMN_TRACK_LYRICS, lyric.content)
				if (lyric.isSynced) putIf(cols, COLUMN_TRACK_LYRICS_SYNCED, lyric.content)
			}
			
			// Poweramp flags (0x1 = FLAG_SUPPORTS_THUMBNAIL)
			putIf(cols, COLUMN_POWERAMP_FLAGS, 0x1)
		}
	}
	
	private fun hasNetwork(): Boolean {
		val cm = context?.getSystemService(android.content.Context.CONNECTIVITY_SERVICE)
			as? ConnectivityManager ?: return false
		val network = cm.activeNetwork ?: return false
		val caps = cm.getNetworkCapabilities(network) ?: return false
		return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
	}
}

private fun MatrixCursor.RowBuilder.putIf(cols: Set<String>, column: String, value: Any?) {
	if (column in cols) add(column, value)
}

private fun formatBytes(bytes: Long): String {
	if (bytes <= 0) return "0 MB"
	val mb = bytes / (1024.0 * 1024.0)
	return if (mb >= 1024) String.format("%.2f GB", mb / 1024) else String.format("%.1f MB", mb)
}
