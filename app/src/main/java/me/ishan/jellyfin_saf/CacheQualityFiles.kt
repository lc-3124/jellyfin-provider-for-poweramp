// SPDX-License-Identifier: GPL-3.0-only

package me.ishan.jellyfin_saf

import org.jellyfin.sdk.model.UUID
import java.io.File

/**
 * 按音质筛选缓存文件的纯文件层逻辑，不依赖 Android / Room，便于单测。
 *
 * 缓存文件名：<trackId>.cache / <trackId>.aac128.cache / <trackId>.aac64.cache。
 */
internal object CacheQualityFiles {
	data class Entry(
		val trackId: UUID,
		val quality: AudioQuality,
		val file: File,
		val sizeBytes: Long
	)
	
	data class Selection(
		val deletable: List<Entry>,
		val skippedFavourites: Int,
		val skippedActive: Int
	)
	
	/** 列出目录内严格属于 [quality] 的缓存文件；忽略临时文件、目录和非法文件名。 */
	fun listForQuality(tracksDir: File, quality: AudioQuality): List<Entry> {
		val files = tracksDir.listFiles() ?: return emptyList()
		return files.mapNotNull { file ->
			if (!file.isFile) return@mapNotNull null
			val name = file.name
			if (!name.endsWith(".cache")) return@mapNotNull null
			if (AudioQuality.fromName(name) != quality) return@mapNotNull null
			val trackId = try {
				UUID.fromString(AudioQuality.trackIdPart(name))
			} catch (_: Exception) {
				null
			} ?: return@mapNotNull null
			Entry(trackId, quality, file, file.length())
		}.sortedBy { it.trackId.toString() }
	}
	
	/** 是否还有任意档位的非空缓存文件（与 findCacheFile 的非空判定一致）。 */
	fun hasAnyCacheFile(tracksDir: File, trackId: UUID): Boolean =
		AudioQuality.entries.any { quality ->
			val file = File(tracksDir, "$trackId${quality.fileNameSuffix}")
			file.isFile && file.length() > 0L
		}
	
	/** 按收藏/正在使用集合筛选可删文件；收藏优先计数，避免重复统计。 */
	fun select(
		entries: List<Entry>,
		favouriteIds: Set<UUID>,
		protectedIds: Set<UUID>
	): Selection {
		val deletable = ArrayList<Entry>(entries.size)
		var skippedFavourites = 0
		var skippedActive = 0
		entries.forEach { entry ->
			when {
				entry.trackId in favouriteIds -> skippedFavourites++
				entry.trackId in protectedIds -> skippedActive++
				else -> deletable += entry
			}
		}
		return Selection(deletable, skippedFavourites, skippedActive)
	}
}
