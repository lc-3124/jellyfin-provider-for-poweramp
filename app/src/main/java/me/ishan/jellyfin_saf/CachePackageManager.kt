// SPDX-License-Identifier: GPL-3.0-only

package me.ishan.jellyfin_saf

import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import java.io.File
import java.io.InputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import me.ishan.jellyfin_saf.db.AppDatabase
import org.jellyfin.sdk.model.UUID

/**
 * 缓存包导入导出的 Android 层：通过 SAF Uri 读写 zip，并把条目合并进本地缓存/Room。
 * 纯 zip 格式、校验和合并决策在 CachePackageZip 中，这里只做文件/数据库对接。
 */
class CachePackageManager(
	private val context: Context,
	private val playback: TrackPlaybackManager
) {
	private val db: AppDatabase = AppDatabase.getDatabase(context)
	private val tracksDir: File = File(context.filesDir, "jellyfin_tracks").apply { mkdirs() }
	private val thumbDir: File = File(context.cacheDir, "jellyfin_thumbs").apply { mkdirs() }

	data class ExportResult(
		val tracks: Int,
		val thumbs: Int,
		val bytes: Long
	)

	data class ImportResult(
		val stats: CachePackageZip.ImportStats,
		val settings: CachePackageSettings?
	)

	/**
	 * 导出完整缓存曲目、对应封面和可选设置到 [uri]。
	 * 失败或取消时删除残缺的目标文件。
	 */
	suspend fun exportTo(
		uri: Uri,
		settings: CachePackageSettings?,
		onProgress: (done: Int, total: Int, bytes: Long) -> Unit,
		isCancelled: () -> Boolean
	): ExportResult = withContext(Dispatchers.IO) {
		val exports = playback.getExportTracks()
		if (exports.isEmpty()) throw CachePackageZip.EmptyCacheException()

		val thumbs = exports.mapNotNull { it.track.albumId?.toString() }
			.distinct()
			.filter { albumId ->
				val file = File(thumbDir, "$albumId.jpg")
				file.isFile && file.length() > 0L
			}
		val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
		@Suppress("DEPRECATION")
		val versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
			packageInfo.longVersionCode.toInt()
		} else {
			packageInfo.versionCode
		}
		val manifest = CachePackageManifest(
			formatVersion = CachePackageZip.FORMAT_VERSION,
			appVersionName = packageInfo.versionName ?: "",
			appVersionCode = versionCode,
			dbVersion = CachePackageZip.DB_VERSION,
			exportedAt = System.currentTimeMillis(),
			tracks = exports.map { entry ->
				entry.track.toPackageTrack(
					quality = entry.quality,
					sizeBytes = entry.file.length(),
					durationMs = entry.durationMs,
					lyrics = entry.lyrics
				)
			},
			thumbs = thumbs,
			settings = settings
		)
		val filesById = exports.associateBy { it.track.id.toString() }
		val resolver = context.contentResolver
		val stream = resolver.openOutputStream(uri, "wt")
			?: resolver.openOutputStream(uri)
			?: throw CachePackageZip.InvalidPackageException("Cannot open output file")
		try {
			val stats = stream.use { out ->
				CachePackageZip.write(
					out = out,
					manifest = manifest,
					openTrack = { pkg ->
						filesById[pkg.id]?.file?.inputStream()
					},
					openThumb = { albumId ->
						File(thumbDir, "$albumId.jpg")
							.takeIf { it.isFile && it.length() > 0L }
							?.inputStream()
					},
					onProgress = onProgress,
					isCancelled = isCancelled
				)
			}
			ExportResult(tracks = stats.tracks, thumbs = stats.thumbs, bytes = stats.bytes)
		} catch (e: Exception) {
			deletePartialOutput(resolver, uri)
			throw e
		}
	}
	
	/** 取消或失败时删掉 SAF 目标上写了一半的文件。 */
	private fun deletePartialOutput(
		resolver: android.content.ContentResolver,
		uri: Uri
	) {
		val deletedByDocument = runCatching {
			DocumentsContract.deleteDocument(resolver, uri)
		}.getOrDefault(false)
		if (!deletedByDocument) {
			runCatching { resolver.delete(uri, null, null) }
		}
	}

	/**
	 * 读取缓存包并合并进本机缓存（不自动淘汰、不动登录凭据）。
	 * 先读 manifest 校验格式，再逐条流式恢复；单条损坏只计失败。
	 */
	suspend fun importFrom(
		uri: Uri,
		onProgress: (done: Int, total: Int) -> Unit,
		isCancelled: () -> Boolean,
		onSettings: (CachePackageSettings?) -> Unit = {}
	): ImportResult = withContext(Dispatchers.IO) {
		val openInput: () -> InputStream = {
			context.contentResolver.openInputStream(uri)
				?: throw CachePackageZip.InvalidPackageException("Cannot open input file")
		}
		val manifest = CachePackageZip.readManifest(openInput)
		onSettings(manifest.settings)
		val stats = CachePackageZip.importZip(
			openInput = openInput,
			manifest = manifest,
			sink = Sink(),
			onProgress = onProgress,
			isCancelled = isCancelled
		)
		ImportResult(stats = stats, settings = manifest.settings)
	}

	private inner class Sink : CachePackageZip.ImportSink {
		override fun skipReason(track: CachePackageTrack, quality: AudioQuality): String? {
			val trackId = UUID.fromString(track.id)
			if (playback.isTrackActive(trackId)) return "active"
			val cached = playback.findCacheFile(trackId)
			val state = db.trackDao().getTrackStateById(trackId)
			if (cached != null && state?.state == ContentState.COMPLETE &&
				cached.quality.rank >= quality.rank
			) {
				return "existing"
			}
			return null
		}

		override fun newTrackTempFile(track: CachePackageTrack): File =
			File(tracksDir, "${track.id}.import-${System.nanoTime()}.tmp")

		override fun commitTrack(
			track: CachePackageTrack,
			quality: AudioQuality,
			tempFile: File,
			actualSize: Long
		): Boolean = playback.restoreImportedTrack(track, quality, tempFile)

		override fun needsThumb(albumId: String): Boolean {
			val target = File(thumbDir, "$albumId.jpg")
			return !(target.isFile && target.length() > 0L)
		}

		override fun newThumbTempFile(albumId: String): File =
			File(thumbDir, "$albumId.import-${System.nanoTime()}.tmp")

		override fun commitThumb(albumId: String, tempFile: File): Boolean {
			val target = File(thumbDir, "$albumId.jpg")
			if (target.isFile && target.length() > 0L) return false
			target.delete()
			return tempFile.renameTo(target)
		}
	}
}
