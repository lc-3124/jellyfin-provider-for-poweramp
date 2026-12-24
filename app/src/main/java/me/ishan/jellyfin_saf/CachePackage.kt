// SPDX-License-Identifier: GPL-3.0-only

package me.ishan.jellyfin_saf

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import me.ishan.jellyfin_saf.db.TrackEntity
import me.ishan.jellyfin_saf.db.TrackLyricsEntity

/**
 * 缓存包格式（用户自带迁移工具）：
 *
 * ```
 * manifest.json                    格式版本、曲目元数据、可选的界面/音质设置
 * tracks/<trackId><suffix>         完整缓存的音频（后缀同本地缓存：.cache / .aac128.cache / .aac64.cache）
 * thumbs/<albumId>.jpg             曲目用到的专辑封面
 * ```
 *
 * 包里不含密码、access token 或 Android Keystore 密钥；设置只在导入端尚未配置服务器时应用。
 * 这里只放纯 JVM 逻辑（zip 读写、校验、合并决策），方便单测；Android 文件/DB 由 CachePackageManager 对接。
 */
@Serializable
data class CachePackageLyrics(
	val content: String,
	val isSynced: Boolean,
	val lastFetched: Long
)

@Serializable
data class CachePackageTrack(
	val id: String,
	val title: String? = null,
	val artist: String? = null,
	val album: String? = null,
	val albumId: String? = null,
	val duration: Long? = null,
	val size: Long? = null,
	val mimeType: String? = null,
	val trackNumber: Int? = null,
	val discNumber: Int? = null,
	val albumArtist: String? = null,
	val dateModified: String? = null,
	val dateCreated: String? = null,
	val isFavourite: Boolean = false,
	val numTracks: Int = 0,
	val year: Int? = null,
	val genres: String? = null,
	val lastFetched: Long = 0L,
	val path: String? = null,
	val quality: String,
	val sizeBytes: Long,
	val durationMs: Long,
	val lyrics: CachePackageLyrics? = null
)

@Serializable
data class CachePackageSettings(
	val serverUrl: String? = null,
	val username: String? = null,
	val quality: String? = null,
	val maxCacheSizeMB: Long? = null,
	val language: String? = null,
	val palette: String? = null,
	val texture: String? = null
)

@Serializable
data class CachePackageManifest(
	val formatVersion: Int = CachePackageZip.FORMAT_VERSION,
	val appVersionName: String = "",
	val appVersionCode: Int = 0,
	val dbVersion: Int = CachePackageZip.DB_VERSION,
	val exportedAt: Long = 0L,
	val tracks: List<CachePackageTrack> = emptyList(),
	val thumbs: List<String> = emptyList(),
	val settings: CachePackageSettings? = null
)

fun TrackEntity.toPackageTrack(
	quality: AudioQuality,
	sizeBytes: Long,
	durationMs: Long,
	lyrics: TrackLyricsEntity?
): CachePackageTrack = CachePackageTrack(
	id = id.toString(),
	title = title,
	artist = artist,
	album = album,
	albumId = albumId?.toString(),
	duration = duration,
	size = size,
	mimeType = mimeType,
	trackNumber = trackNumber,
	discNumber = discNumber,
	albumArtist = albumArtist,
	dateModified = dateModified,
	dateCreated = dateCreated,
	isFavourite = isFavourite,
	numTracks = numTracks,
	year = year,
	genres = genres,
	lastFetched = lastFetched,
	path = path,
	quality = quality.name,
	sizeBytes = sizeBytes,
	durationMs = durationMs,
	lyrics = lyrics?.let {
		CachePackageLyrics(it.content, it.isSynced, it.lastFetched)
	}
)

fun CachePackageTrack.toTrackEntity(): TrackEntity = TrackEntity(
	id = UUID.fromString(id),
	title = title,
	artist = artist,
	album = album,
	albumId = albumId?.let { UUID.fromString(it) },
	duration = duration,
	size = size,
	mimeType = mimeType,
	trackNumber = trackNumber,
	discNumber = discNumber,
	albumArtist = albumArtist,
	dateModified = dateModified,
	dateCreated = dateCreated,
	isFavourite = isFavourite,
	numTracks = numTracks,
	year = year,
	genres = genres,
	lastFetched = lastFetched,
	path = path
)

fun CachePackageLyrics.toEntity(trackId: UUID): TrackLyricsEntity = TrackLyricsEntity(
	id = trackId,
	content = content,
	isSynced = isSynced,
	lastFetched = lastFetched
)

/**
 * 缓存包 zip 的读写与校验。写/读都用流式 I/O（不把音频读入内存）。
 */
object CachePackageZip {
	const val FORMAT_VERSION = 1
	const val DB_VERSION = 3
	const val MANIFEST_NAME = "manifest.json"
	const val TRACKS_DIR = "tracks/"
	const val THUMBS_DIR = "thumbs/"
	const val MAX_MANIFEST_BYTES = 8L * 1024 * 1024
	const val MAX_TRACK_BYTES = 512L * 1024 * 1024
	const val MAX_THUMB_BYTES = 16L * 1024 * 1024
	const val MAX_ENTRIES = 100_000
	private const val COPY_BUFFER = 64 * 1024

	val json = Json {
		ignoreUnknownKeys = true
		encodeDefaults = true
	}

	class InvalidPackageException(message: String) : Exception(message)
	class EmptyCacheException : Exception("No complete cached tracks")
	class CancelledException : Exception("Cache package operation cancelled")

	sealed interface EntryKind {
		data object Manifest : EntryKind
		data class Track(val id: String, val quality: AudioQuality) : EntryKind
		data class Thumb(val albumId: String) : EntryKind
		data class Invalid(val name: String) : EntryKind
	}

	private val UUID_RE = Regex(
		"^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$"
	)

	private fun canonicalUuid(raw: String): String? {
		if (!UUID_RE.matches(raw)) return null
		return try {
			UUID.fromString(raw).toString()
		} catch (_: Exception) {
			null
		}
	}

	fun trackEntryName(trackId: String, quality: AudioQuality): String =
		"$TRACKS_DIR$trackId${quality.fileNameSuffix}"

	fun thumbEntryName(albumId: String): String = "$THUMBS_DIR$albumId.jpg"

	/** 只接受白名单内的条目名；绝对路径、..、反斜杠、未知目录都判为非法。 */
	fun classifyEntryName(name: String): EntryKind {
		if (name == MANIFEST_NAME) return EntryKind.Manifest
		if (name.isEmpty() || name.contains('\\') || name.startsWith("/") ||
			name.contains('\u0000') || name.split('/').any { it == ".." || it == "." }
		) {
			return EntryKind.Invalid(name)
		}
		if (name.startsWith(TRACKS_DIR)) {
			val rest = name.removePrefix(TRACKS_DIR)
			if (rest.isEmpty() || rest.contains('/')) return EntryKind.Invalid(name)
			val quality = AudioQuality.entries
				.sortedByDescending { it.fileNameSuffix.length }
				.firstOrNull { rest.endsWith(it.fileNameSuffix) && rest.length > it.fileNameSuffix.length }
				?: return EntryKind.Invalid(name)
			val id = canonicalUuid(rest.removeSuffix(quality.fileNameSuffix))
				?: return EntryKind.Invalid(name)
			return EntryKind.Track(id, quality)
		}
		if (name.startsWith(THUMBS_DIR)) {
			val rest = name.removePrefix(THUMBS_DIR)
			if (!rest.endsWith(".jpg")) return EntryKind.Invalid(name)
			val id = canonicalUuid(rest.removeSuffix(".jpg")) ?: return EntryKind.Invalid(name)
			return EntryKind.Thumb(id)
		}
		return EntryKind.Invalid(name)
	}

	fun validateManifest(raw: CachePackageManifest): CachePackageManifest {
		if (raw.formatVersion != FORMAT_VERSION) {
			throw InvalidPackageException("Unsupported format version: ${raw.formatVersion}")
		}
		if (raw.tracks.size > MAX_ENTRIES || raw.thumbs.size > MAX_ENTRIES) {
			throw InvalidPackageException("Too many entries")
		}
		val seen = HashSet<String>()
		val tracks = raw.tracks.map { track ->
			val id = canonicalUuid(track.id)
				?: throw InvalidPackageException("Invalid track id: ${track.id}")
			if (!seen.add(id)) throw InvalidPackageException("Duplicate track id: $id")
			val quality = AudioQuality.entries.firstOrNull { it.name == track.quality }
				?: throw InvalidPackageException("Invalid quality: ${track.quality}")
			if (track.sizeBytes <= 0L || track.sizeBytes > MAX_TRACK_BYTES) {
				throw InvalidPackageException("Invalid size for $id")
			}
			if (track.durationMs < 0L) {
				throw InvalidPackageException("Invalid duration for $id")
			}
			val albumId = track.albumId?.let { rawAlbumId ->
				canonicalUuid(rawAlbumId)
					?: throw InvalidPackageException("Invalid album id for $id")
			}
			track.copy(
				id = id,
				albumId = albumId,
				quality = quality.name
			)
		}
		val thumbs = raw.thumbs.map { rawId ->
			canonicalUuid(rawId) ?: throw InvalidPackageException("Invalid thumb id: $rawId")
		}.distinct()
		val settings = raw.settings?.let { s ->
			s.copy(
				quality = s.quality?.takeIf { q -> AudioQuality.entries.any { it.name == q } },
				maxCacheSizeMB = s.maxCacheSizeMB?.takeIf { it in 1L..(1024L * 1024L) }
			)
		}
		return raw.copy(tracks = tracks, thumbs = thumbs, settings = settings)
	}

	data class WriteStats(val tracks: Int, val thumbs: Int, val bytes: Long)

	/**
	 * 按 manifest 顺序写 zip。manifest 必须已包含实际存在的条目（由调用方扫描）；
	 * 若文件在导出过程中缩短/变长会抛 IOException，交由上层删除残缺输出。
	 */
	fun write(
		out: OutputStream,
		manifest: CachePackageManifest,
		openTrack: (CachePackageTrack) -> InputStream?,
		openThumb: (String) -> InputStream?,
		onProgress: (done: Int, total: Int, bytes: Long) -> Unit = { _, _, _ -> },
		isCancelled: () -> Boolean = { false }
	): WriteStats {
		val validated = validateManifest(manifest)
		val zip = ZipOutputStream(BufferedOutputStream(out))
		zip.setLevel(Deflater.BEST_SPEED)
		val buffer = ByteArray(COPY_BUFFER)
		var bytes = 0L

		fun checkCancelledInternal() {
			if (isCancelled()) throw CancelledException()
		}

		fun copyEntry(name: String, expectedBytes: Long?, input: InputStream): Long {
			zip.putNextEntry(ZipEntry(name))
			var written = 0L
			input.use { source ->
				while (true) {
					checkCancelledInternal()
					val n = source.read(buffer)
					if (n < 0) break
					if (n == 0) continue
					written += n
					if (expectedBytes != null && written > expectedBytes) {
						throw IOException("Cache file changed while exporting: $name")
					}
					zip.write(buffer, 0, n)
				}
			}
			if (expectedBytes != null && written != expectedBytes) {
				throw IOException("Cache file changed while exporting: $name")
			}
			zip.closeEntry()
			return written
		}

		try {
			zip.putNextEntry(ZipEntry(MANIFEST_NAME))
			zip.write(json.encodeToString(CachePackageManifest.serializer(), validated).toByteArray(Charsets.UTF_8))
			zip.closeEntry()

			validated.tracks.forEachIndexed { index, track ->
				checkCancelledInternal()
				val quality = AudioQuality.valueOf(track.quality)
				val input = openTrack(track) ?: throw IOException("Missing cache file for ${track.id}")
				bytes += copyEntry(trackEntryName(track.id, quality), track.sizeBytes, input)
				onProgress(index + 1, validated.tracks.size, bytes)
			}

			var thumbsDone = 0
			validated.thumbs.forEach { albumId ->
				checkCancelledInternal()
				val input = openThumb(albumId) ?: return@forEach
				bytes += copyEntry(thumbEntryName(albumId), null, input)
				thumbsDone++
			}

			zip.finish()
			zip.flush()
			return WriteStats(tracks = validated.tracks.size, thumbs = thumbsDone, bytes = bytes)
		} finally {
			runCatching { zip.close() }
		}
	}

	private fun readAtMost(input: InputStream, limit: Long, what: String): ByteArray {
		val out = ByteArrayOutputStream()
		val buf = ByteArray(8192)
		var total = 0L
		while (true) {
			val n = input.read(buf)
			if (n < 0) break
			if (n == 0) continue
			total += n
			if (total > limit) throw InvalidPackageException("$what exceeds size limit")
			out.write(buf, 0, n)
		}
		return out.toByteArray()
	}

	/** 第一遍只找 manifest.json，并顺便拒绝任何非法条目名。 */
	fun readManifest(openInput: () -> InputStream): CachePackageManifest {
		try {
			openInput().use { raw ->
				ZipInputStream(BufferedInputStream(raw)).use { zin ->
					var count = 0
					while (true) {
						val entry = zin.nextEntry ?: break
						count++
						if (count > MAX_ENTRIES) throw InvalidPackageException("Too many entries")
						when (classifyEntryName(entry.name)) {
							EntryKind.Manifest -> {
								val bytes = readAtMost(zin, MAX_MANIFEST_BYTES, MANIFEST_NAME)
								val parsed = try {
									json.decodeFromString(
										CachePackageManifest.serializer(),
										bytes.toString(Charsets.UTF_8)
									)
								} catch (e: Exception) {
									throw InvalidPackageException("Invalid manifest.json: ${e.message}")
								}
								return validateManifest(parsed)
							}

							is EntryKind.Invalid ->
								throw InvalidPackageException("Unexpected entry: ${entry.name}")

							else -> Unit
						}
					}
					throw InvalidPackageException("manifest.json not found")
				}
			}
		} catch (e: InvalidPackageException) {
			throw e
		} catch (e: java.util.zip.ZipException) {
			throw InvalidPackageException("Invalid zip: ${e.message}")
		} catch (e: IOException) {
			throw InvalidPackageException("Cannot read package: ${e.message}")
		}
	}

	interface ImportSink {
		/** 返回非 null 表示跳过该曲目（已有同档/更高档缓存、曲目正在使用等）。 */
		fun skipReason(track: CachePackageTrack, quality: AudioQuality): String?
		fun newTrackTempFile(track: CachePackageTrack): File

		/** 提交导入：返回 true 计入已导入，false 计入跳过；抛异常计入失败。 */
		fun commitTrack(track: CachePackageTrack, quality: AudioQuality, tempFile: File, actualSize: Long): Boolean
		fun needsThumb(albumId: String): Boolean
		fun newThumbTempFile(albumId: String): File
		fun commitThumb(albumId: String, tempFile: File): Boolean
	}

	data class ImportStats(
		val imported: Int,
		val skipped: Int,
		val failed: Int,
		val thumbsRestored: Int,
		val tracksTotal: Int
	)

	/**
	 * 第二遍：逐条流式恢复。单条曲目损坏/尺寸不符只计失败，不影响其它条目；
	 * 非法条目名/损坏的 zip 目录则整体拒绝。
	 */
	fun importZip(
		openInput: () -> InputStream,
		manifest: CachePackageManifest,
		sink: ImportSink,
		onProgress: (done: Int, total: Int) -> Unit = { _, _ -> },
		isCancelled: () -> Boolean = { false }
	): ImportStats {
		val validated = validateManifest(manifest)
		val tracksById = validated.tracks.associateBy { it.id }
		val thumbs = validated.thumbs.toSet()
		val seenTracks = HashSet<String>()
		val seenThumbs = HashSet<String>()
		val total = validated.tracks.size
		val buffer = ByteArray(COPY_BUFFER)
		var imported = 0
		var skipped = 0
		var failed = 0
		var thumbsRestored = 0
		var done = 0

		fun checkCancelledInternal() {
			if (isCancelled()) throw CancelledException()
		}

		fun reportProgress() {
			done++
			onProgress(done, total)
		}

		openInput().use { raw ->
			ZipInputStream(BufferedInputStream(raw)).use { zin ->
				var count = 0
				while (true) {
					checkCancelledInternal()
					val entry = zin.nextEntry ?: break
					count++
					if (count > MAX_ENTRIES) throw InvalidPackageException("Too many entries")
					when (val kind = classifyEntryName(entry.name)) {
						EntryKind.Manifest -> Unit
						is EntryKind.Invalid ->
							throw InvalidPackageException("Unexpected entry: ${entry.name}")

						is EntryKind.Track -> {
							val track = tracksById[kind.id]
							if (track == null || track.quality != kind.quality.name ||
								!seenTracks.add(kind.id)
							) {
								// 未声明的曲目或重复条目：跳过（nextEntry 会丢弃剩余内容）
								continue
							}
							val quality = kind.quality
							try {
								if (sink.skipReason(track, quality) != null) {
									skipped++
								} else {
									val temp = sink.newTrackTempFile(track)
									try {
										var written = 0L
										var tooBig = false
										FileOutputStream(temp).use { fos ->
											while (true) {
												checkCancelledInternal()
												val n = zin.read(buffer)
												if (n < 0) break
												if (n == 0) continue
												written += n
												if (written > track.sizeBytes || written > MAX_TRACK_BYTES) {
													tooBig = true
													break
												}
												fos.write(buffer, 0, n)
											}
										}
										if (tooBig) {
											throw InvalidPackageException("Track ${track.id} exceeds declared size")
										}
										if (written != track.sizeBytes) {
											throw InvalidPackageException("Track ${track.id} size mismatch")
										}
										if (sink.commitTrack(track, quality, temp, written)) {
											imported++
										} else {
											skipped++
										}
									} finally {
										if (temp.exists()) temp.delete()
									}
								}
							} catch (e: CancelledException) {
								throw e
							} catch (_: Exception) {
								failed++
							}
							reportProgress()
						}

						is EntryKind.Thumb -> {
							if (kind.albumId in thumbs && seenThumbs.add(kind.albumId)) {
								try {
									if (sink.needsThumb(kind.albumId)) {
										val temp = sink.newThumbTempFile(kind.albumId)
										try {
											var written = 0L
											var tooBig = false
											FileOutputStream(temp).use { fos ->
												while (true) {
													checkCancelledInternal()
													val n = zin.read(buffer)
													if (n < 0) break
													if (n == 0) continue
													written += n
													if (written > MAX_THUMB_BYTES) {
														tooBig = true
														break
													}
													fos.write(buffer, 0, n)
												}
											}
											if (tooBig) {
												throw InvalidPackageException("Thumb ${kind.albumId} too large")
											}
											if (written > 0L && sink.commitThumb(kind.albumId, temp)) {
												thumbsRestored++
											}
										} finally {
											if (temp.exists()) temp.delete()
										}
									}
								} catch (e: CancelledException) {
									throw e
								} catch (_: Exception) {
									// 封面失败不影响曲目导入
								}
							}
						}
					}
				}
			}
		}

		// manifest 声明了但 zip 里没有对应条目的曲目
		validated.tracks.forEach { track ->
			checkCancelledInternal()
			if (seenTracks.add(track.id)) {
				failed++
				reportProgress()
			}
		}

		return ImportStats(
			imported = imported,
			skipped = skipped,
			failed = failed,
			thumbsRestored = thumbsRestored,
			tracksTotal = total
		)
	}
}
