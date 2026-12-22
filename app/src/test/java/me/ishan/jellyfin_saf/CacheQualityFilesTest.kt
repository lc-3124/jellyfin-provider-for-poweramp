// SPDX-License-Identifier: GPL-3.0-only

package me.ishan.jellyfin_saf

import org.jellyfin.sdk.model.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class CacheQualityFilesTest {
	@get:Rule
	val temp = TemporaryFolder()
	
	private val trackA = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa")
	private val trackB = UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb")
	private val trackC = UUID.fromString("cccccccc-cccc-cccc-cccc-cccccccccccc")
	private val trackD = UUID.fromString("dddddddd-dddd-dddd-dddd-dddddddddddd")
	
	private fun File.bytes(vararg values: Byte): File = apply {
		parentFile?.mkdirs()
		writeBytes(values)
	}
	
	@Test
	fun listsOnlyExactQualitySuffixWithValidUuid() {
		val dir = temp.newFolder()
		File(dir, "$trackA.cache").bytes(1, 2, 3)
		File(dir, "$trackA.aac128.cache").bytes(*ByteArray(8))
		File(dir, "$trackB.aac64.cache").bytes(*ByteArray(5))
		// 临时文件、未知后缀、非法 UUID、目录都不应命中
		File(dir, "$trackA.cache.part").bytes(1)
		File(dir, "$trackA.cache.tmp").bytes(1)
		File(dir, "$trackA.aac128.cache.part").bytes(1)
		File(dir, "not-a-uuid.cache").bytes(1)
		File(dir, "not-a-uuid.aac128.cache").bytes(1)
		File(dir, "$trackA.mp3").bytes(1)
		File(dir, "$trackB.cache").mkdirs()
		
		val lossless = CacheQualityFiles.listForQuality(dir, AudioQuality.LOSSLESS)
		assertEquals(listOf(trackA), lossless.map { it.trackId })
		assertEquals(3L, lossless.single().sizeBytes)
		assertEquals(AudioQuality.LOSSLESS, lossless.single().quality)
		
		val medium = CacheQualityFiles.listForQuality(dir, AudioQuality.MEDIUM)
		assertEquals(listOf(trackA), medium.map { it.trackId })
		assertEquals(8L, medium.single().sizeBytes)
		
		val low = CacheQualityFiles.listForQuality(dir, AudioQuality.LOW)
		assertEquals(listOf(trackB), low.map { it.trackId })
		assertEquals(5L, low.single().sizeBytes)
	}
	
	@Test
	fun listIsSortedByTrackIdAndToleratesMissingDirectory() {
		val dir = temp.newFolder()
		File(dir, "$trackD.cache").bytes(1)
		File(dir, "$trackB.cache").bytes(1)
		File(dir, "$trackA.cache").bytes(1)
		assertEquals(
			listOf(trackA, trackB, trackD),
			CacheQualityFiles.listForQuality(dir, AudioQuality.LOSSLESS).map { it.trackId }
		)
		
		val missing = File(dir, "does-not-exist")
		assertTrue(CacheQualityFiles.listForQuality(missing, AudioQuality.LOSSLESS).isEmpty())
	}
	
	@Test
	fun residualOtherQualitiesKeepTrackIndexable() {
		val dir = temp.newFolder()
		val lossless = File(dir, "$trackA.cache").bytes(1, 2, 3)
		val medium = File(dir, "$trackA.aac128.cache").bytes(*ByteArray(4))
		
		assertTrue(CacheQualityFiles.hasAnyCacheFile(dir, trackA))
		
		// 删除 64k（不存在）不影响其它档位
		assertTrue(CacheQualityFiles.hasAnyCacheFile(dir, trackA))
		
		// 删除 128k 后仍有 无损 文件，state 应保留
		assertTrue(medium.delete())
		assertTrue(CacheQualityFiles.hasAnyCacheFile(dir, trackA))
		
		// 删除最后一档后才允许清理 track_state
		assertTrue(lossless.delete())
		assertFalse(CacheQualityFiles.hasAnyCacheFile(dir, trackA))
	}
	
	@Test
	fun zeroByteOrMissingFilesDoNotCountAsRemainingCache() {
		val dir = temp.newFolder()
		File(dir, "$trackB.cache").bytes(1)
		val emptyMedium = File(dir, "$trackB.aac128.cache").bytes()
		assertTrue(emptyMedium.exists())
		assertEquals(0L, emptyMedium.length())
		assertTrue(CacheQualityFiles.hasAnyCacheFile(dir, trackB))
		
		assertTrue(File(dir, "$trackB.cache").delete())
		assertFalse(CacheQualityFiles.hasAnyCacheFile(dir, trackB))
	}
	
	@Test
	fun selectionSkipsFavouritesAndProtectedTracksWithoutDoubleCounting() {
		val dir = temp.newFolder()
		File(dir, "$trackA.aac128.cache").bytes(1)
		File(dir, "$trackB.aac128.cache").bytes(1)
		File(dir, "$trackC.aac128.cache").bytes(1)
		File(dir, "$trackD.aac128.cache").bytes(1)
		val entries = CacheQualityFiles.listForQuality(dir, AudioQuality.MEDIUM)
		val selection = CacheQualityFiles.select(
			entries = entries,
			favouriteIds = setOf(trackB),
			protectedIds = setOf(trackB, trackC)
		)
		assertEquals(listOf(trackA, trackD), selection.deletable.map { it.trackId })
		assertEquals(1, selection.skippedFavourites)
		assertEquals(1, selection.skippedActive)
		assertEquals(entries.size, selection.deletable.size + selection.skippedFavourites + selection.skippedActive)
	}
}
