// SPDX-License-Identifier: GPL-3.0-only

package me.ishan.jellyfin_saf

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import me.ishan.jellyfin_saf.db.TrackEntity
import me.ishan.jellyfin_saf.db.TrackLyricsEntity
import org.jellyfin.sdk.model.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CachePackageTest {
	@get:Rule
	val temp = TemporaryFolder()

	private val trackA = "00000000-0000-4000-8000-000000000001"
	private val trackB = "00000000-0000-4000-8000-000000000002"
	private val trackC = "00000000-0000-4000-8000-000000000003"
	private val albumA = "11111111-1111-4111-8111-111111111111"
	private val albumB = "22222222-2222-4222-8222-222222222222"

	private fun pkgTrack(
		id: String = trackA,
		quality: AudioQuality = AudioQuality.LOSSLESS,
		size: Long = 64L,
		albumId: String? = albumA,
		lyrics: CachePackageLyrics? = null
	): CachePackageTrack = CachePackageTrack(
		id = id,
		title = "Title ${id.takeLast(1)}",
		artist = "Artist",
		album = "Album",
		albumId = albumId,
		duration = 180_000L,
		size = size,
		mimeType = "audio/flac",
		trackNumber = 2,
		discNumber = 1,
		albumArtist = "Album Artist",
		dateModified = "2025-01-01T00:00:00Z",
		dateCreated = "2025-01-01T00:00:00Z",
		isFavourite = true,
		numTracks = 10,
		year = 2024,
		genres = "Rock",
		lastFetched = 1234L,
		path = "/music/track.flac",
		quality = quality.name,
		sizeBytes = size,
		durationMs = 180_000L,
		lyrics = lyrics
	)

	private fun manifest(
		tracks: List<CachePackageTrack>,
		thumbs: List<String> = emptyList(),
		settings: CachePackageSettings? = null
	): CachePackageManifest = CachePackageManifest(
		formatVersion = CachePackageZip.FORMAT_VERSION,
		appVersionName = "1.1.0",
		appVersionCode = 68,
		exportedAt = 1_700_000_000_000L,
		tracks = tracks,
		thumbs = thumbs,
		settings = settings
	)

	private fun zipOf(
		manifest: CachePackageManifest,
		files: Map<String, ByteArray>
	): ByteArray {
		val out = ByteArrayOutputStream()
		ZipOutputStream(out).use { zip ->
			zip.putNextEntry(ZipEntry(CachePackageZip.MANIFEST_NAME))
			zip.write(CachePackageZip.json.encodeToString(CachePackageManifest.serializer(), manifest).toByteArray())
			zip.closeEntry()
			files.forEach { (name, bytes) ->
				zip.putNextEntry(ZipEntry(name))
				zip.write(bytes)
				zip.closeEntry()
			}
		}
		return out.toByteArray()
	}

	private class FakeSink(private val root: File) : CachePackageZip.ImportSink {
		val tracks = mutableMapOf<String, Pair<AudioQuality, File>>()
		val thumbs = mutableSetOf<String>()
		var seq = 0

		override fun skipReason(track: CachePackageTrack, quality: AudioQuality): String? {
			val existing = tracks[track.id]
			if (existing != null && existing.first.rank >= quality.rank) return "existing"
			return null
		}

		override fun newTrackTempFile(track: CachePackageTrack): File =
			File(root, "${track.id}.tmp-${seq++}")

		override fun commitTrack(
			track: CachePackageTrack,
			quality: AudioQuality,
			tempFile: File,
			actualSize: Long
		): Boolean {
			val existing = tracks[track.id]
			if (existing != null && existing.first.rank >= quality.rank) return false
			val target = File(root, "${track.id}${quality.fileNameSuffix}")
			assertTrue(tempFile.renameTo(target))
			tracks[track.id] = quality to target
			return true
		}

		override fun needsThumb(albumId: String): Boolean = albumId !in thumbs

		override fun newThumbTempFile(albumId: String): File =
			File(root, "$albumId.tmp-${seq++}")

		override fun commitThumb(albumId: String, tempFile: File): Boolean {
			val target = File(root, "$albumId.jpg")
			assertTrue(tempFile.renameTo(target))
			thumbs.add(albumId)
			return true
		}
	}

	@Test
	fun metadataAndLyricsRoundTripThroughPackageTypes() {
		val entity = TrackEntity(
			id = UUID.fromString(trackA),
			title = "Song",
			artist = "Artist",
			album = "Album",
			albumId = UUID.fromString(albumA),
			duration = 200_000L,
			size = 12_345_678L,
			mimeType = "audio/flac",
			trackNumber = 3,
			discNumber = 2,
			albumArtist = "Album Artist",
			dateModified = "2025-01-01T00:00:00Z",
			dateCreated = "2024-01-01T00:00:00Z",
			isFavourite = true,
			numTracks = 12,
			year = 2024,
			genres = "Rock;Pop",
			lastFetched = 999L,
			path = "/music/a.flac"
		)
		val lyrics = TrackLyricsEntity(
			id = entity.id,
			content = "[00:01.00]hello",
			isSynced = true,
			lastFetched = 555L
		)
		val pkg = entity.toPackageTrack(AudioQuality.MEDIUM, 4_000_000L, 200_000L, lyrics)
		assertEquals(entity, pkg.toTrackEntity())
		val restoredLyrics = pkg.lyrics!!.toEntity(entity.id)
		assertEquals(lyrics, restoredLyrics)
		assertEquals(AudioQuality.MEDIUM, pkg.quality.let { AudioQuality.valueOf(it) })

		// 经 JSON 往返仍保持全部字段
		val json = CachePackageZip.json.encodeToString(CachePackageTrack.serializer(), pkg)
		val decoded = CachePackageZip.json.decodeFromString(CachePackageTrack.serializer(), json)
		assertEquals(pkg, decoded)
		assertEquals(entity, decoded.toTrackEntity())
	}

	@Test
	fun exportThenImportRestoresTracksThumbsAndSettings() {
		val source = temp.newFolder("source")
		val target = temp.newFolder("target")
		val bytesA = ByteArray(64) { it.toByte() }
		val bytesB = ByteArray(128) { (it * 3).toByte() }
		val thumb = byteArrayOf(1, 2, 3, 4)
		File(source, "a").writeBytes(bytesA)
		File(source, "b").writeBytes(bytesB)
		File(source, "thumb").writeBytes(thumb)

		val settings = CachePackageSettings(
			serverUrl = "https://music.example",
			username = "user",
			quality = AudioQuality.MEDIUM.name,
			maxCacheSizeMB = 4096L,
			language = "zh",
			palette = "dark_blue",
			texture = "emboss"
		)
		val tracks = listOf(
			pkgTrack(trackA, AudioQuality.LOSSLESS, bytesA.size.toLong(), albumA,
				CachePackageLyrics("lyrics", true, 42L)),
			pkgTrack(trackB, AudioQuality.MEDIUM, bytesB.size.toLong(), albumB)
		)
		val m = manifest(tracks, listOf(albumA, albumB), settings)
		val out = ByteArrayOutputStream()
		val writeStats = CachePackageZip.write(
			out = out,
			manifest = m,
			openTrack = { pkg ->
				when (pkg.id) {
					trackA -> ByteArrayInputStream(bytesA)
					trackB -> ByteArrayInputStream(bytesB)
					else -> null
				}
			},
			openThumb = { albumId ->
				if (albumId == albumA) ByteArrayInputStream(thumb) else null
			}
		)
		val zipBytes = out.toByteArray()
		assertEquals(2, writeStats.tracks)
		assertEquals(1, writeStats.thumbs)
		assertEquals((bytesA.size + bytesB.size + thumb.size).toLong(), writeStats.bytes)

		val readBack = CachePackageZip.readManifest { ByteArrayInputStream(zipBytes) }
		assertEquals(m.exportedAt, readBack.exportedAt)
		assertEquals(tracks.map { it.id }, readBack.tracks.map { it.id })
		assertEquals(m.settings, readBack.settings)

		val sink = FakeSink(target)
		val stats = CachePackageZip.importZip(
			openInput = { ByteArrayInputStream(zipBytes) },
			manifest = readBack,
			sink = sink
		)
		assertEquals(
			CachePackageZip.ImportStats(imported = 2, skipped = 0, failed = 0, thumbsRestored = 1, tracksTotal = 2),
			stats
		)
		assertEquals(AudioQuality.LOSSLESS, sink.tracks[trackA]!!.first)
		assertEquals(AudioQuality.MEDIUM, sink.tracks[trackB]!!.first)
		assertTrue(bytesA.contentEquals(sink.tracks[trackA]!!.second.readBytes()))
		assertTrue(bytesB.contentEquals(sink.tracks[trackB]!!.second.readBytes()))
		assertTrue(thumb.contentEquals(File(target, "$albumA.jpg").readBytes()))

		// 第二次导入：已有同档/更高档，全部跳过
		val again = CachePackageZip.importZip(
			openInput = { ByteArrayInputStream(zipBytes) },
			manifest = readBack,
			sink = sink
		)
		assertEquals(0, again.imported)
		assertEquals(2, again.skipped)
		assertEquals(0, again.failed)
	}

	@Test
	fun importSkipsLowerQualityWhenHigherQualityAlreadyExists() {
		val target = temp.newFolder("target")
		val sink = FakeSink(target)
		sink.tracks[trackA] = AudioQuality.LOSSLESS to File(target, "$trackA.cache").apply {
			writeBytes(ByteArray(10))
		}
		val bad = pkgTrack(trackA, AudioQuality.MEDIUM, 40)
		val m = manifest(listOf(bad))
		val zip = zipOf(
			m,
			mapOf(CachePackageZip.trackEntryName(trackA, AudioQuality.MEDIUM) to ByteArray(40))
		)
		val read = CachePackageZip.readManifest { ByteArrayInputStream(zip) }
		val stats = CachePackageZip.importZip({ ByteArrayInputStream(zip) }, read, sink)
		assertEquals(0, stats.imported)
		assertEquals(1, stats.skipped)
		assertEquals(0, stats.failed)
		assertEquals(10, sink.tracks[trackA]!!.second.length().toInt())
	}

	@Test
	fun importCountsSizeMismatchAndMissingEntriesAsFailedButContinues() {
		val target = temp.newFolder("target")
		val sink = FakeSink(target)
		val good = pkgTrack(trackA, AudioQuality.LOSSLESS, 64)
		val mismatch = pkgTrack(trackB, AudioQuality.LOSSLESS, 64)
		val missing = pkgTrack(trackC, AudioQuality.MEDIUM, 32)
		val m = manifest(listOf(good, mismatch, missing))
		val payload = ByteArray(64) { 7 }
		val zip = zipOf(
			m,
			mapOf(
				CachePackageZip.trackEntryName(trackA, AudioQuality.LOSSLESS) to payload,
				CachePackageZip.trackEntryName(trackB, AudioQuality.LOSSLESS) to ByteArray(10)
			)
		)
		val read = CachePackageZip.readManifest { ByteArrayInputStream(zip) }
		val progress = mutableListOf<Pair<Int, Int>>()
		val stats = CachePackageZip.importZip(
			openInput = { ByteArrayInputStream(zip) },
			manifest = read,
			sink = sink,
			onProgress = { done, total -> progress.add(done to total) }
		)
		assertEquals(1, stats.imported)
		assertEquals(0, stats.skipped)
		assertEquals(2, stats.failed)
		assertEquals(3, stats.tracksTotal)
		assertTrue(sink.tracks.containsKey(trackA))
		assertFalse(sink.tracks.containsKey(trackB))
		assertFalse(sink.tracks.containsKey(trackC))
		assertEquals(listOf(1 to 3, 2 to 3, 3 to 3), progress)
	}

	@Test
	fun importIgnoresUndeclaredAndDuplicateTrackEntries() {
		val target = temp.newFolder("target")
		val sink = FakeSink(target)
		val m = manifest(listOf(pkgTrack(trackA, AudioQuality.LOSSLESS, 8)))
		val zip = zipOf(
			m,
			mapOf(
				CachePackageZip.trackEntryName(trackA, AudioQuality.LOSSLESS) to ByteArray(8) { 1 },
				"tracks/$trackB.cache" to ByteArray(8) { 2 },
				// 合法但档位与 manifest 声明不一致 -> 忽略
				CachePackageZip.trackEntryName(trackA, AudioQuality.MEDIUM) to ByteArray(8) { 3 }
			)
		)
		val read = CachePackageZip.readManifest { ByteArrayInputStream(zip) }
		val stats = CachePackageZip.importZip({ ByteArrayInputStream(zip) }, read, sink)
		assertEquals(1, stats.imported)
		assertEquals(0, stats.skipped)
		assertEquals(0, stats.failed)
		assertEquals(1, sink.tracks.size)
		assertEquals(1, sink.tracks[trackA]!!.second.readBytes()[0].toInt())
	}

	@Test
	fun classifyEntryNameAcceptsOnlyCanonicalWhitelist() {
		assertEquals(CachePackageZip.EntryKind.Manifest, CachePackageZip.classifyEntryName("manifest.json"))
		assertEquals(
			CachePackageZip.EntryKind.Track(trackA, AudioQuality.LOSSLESS),
			CachePackageZip.classifyEntryName("tracks/$trackA.cache")
		)
		assertEquals(
			CachePackageZip.EntryKind.Track(trackA, AudioQuality.MEDIUM),
			CachePackageZip.classifyEntryName("tracks/$trackA.aac128.cache")
		)
		assertEquals(
			CachePackageZip.EntryKind.Track(trackA, AudioQuality.LOW),
			CachePackageZip.classifyEntryName("tracks/$trackA.aac64.cache")
		)
		assertEquals(
			CachePackageZip.EntryKind.Track(trackA, AudioQuality.LOSSLESS),
			CachePackageZip.classifyEntryName("tracks/${trackA.uppercase()}.cache")
		)
		assertEquals(
			CachePackageZip.EntryKind.Thumb(albumA),
			CachePackageZip.classifyEntryName("thumbs/$albumA.jpg")
		)
		listOf(
			"",
			"../evil",
			"/tracks/$trackA.cache",
			"tracks/../$trackA.cache",
			"tracks/$trackA.cache/extra",
			"tracks\\$trackA.cache",
			"tracks/not-a-uuid.cache",
			"tracks/$trackA.exe",
			"tracks/$trackA.tmp",
			"thumbs/$albumA.png",
			"thumbs/not-a-uuid.jpg",
			"other/whatever",
			"__MACOSX/manifest.json"
		).forEach { name ->
			assertTrue(
				"expected invalid: $name",
				CachePackageZip.classifyEntryName(name) is CachePackageZip.EntryKind.Invalid
			)
		}
	}

	@Test
	fun readManifestRejectsUnsafeEntriesAndBadManifests() {
		val m = manifest(listOf(pkgTrack(trackA)))
		val unsafeZip = zipOf(m, mapOf("../evil" to byteArrayOf(1)))
		// manifest 在前时 readManifest 可以提前返回；完整遍历在 importZip 第二遍里拒绝非法条目
		val unsafeManifest = CachePackageZip.readManifest { ByteArrayInputStream(unsafeZip) }
		try {
			CachePackageZip.importZip(
				openInput = { ByteArrayInputStream(unsafeZip) },
				manifest = unsafeManifest,
				sink = FakeSink(temp.newFolder())
			)
			throw AssertionError("expected InvalidPackageException")
		} catch (_: CachePackageZip.InvalidPackageException) {
		}

		val noManifest = ByteArrayOutputStream().also { out ->
			ZipOutputStream(out).use { zip ->
				zip.putNextEntry(ZipEntry("tracks/$trackA.cache"))
				zip.write(ByteArray(3))
				zip.closeEntry()
			}
		}.toByteArray()
		try {
			CachePackageZip.readManifest { ByteArrayInputStream(noManifest) }
			throw AssertionError("expected InvalidPackageException")
		} catch (_: CachePackageZip.InvalidPackageException) {
		}

		fun expectInvalid(raw: CachePackageManifest) {
			try {
				CachePackageZip.validateManifest(raw)
				throw AssertionError("expected invalid manifest")
			} catch (_: CachePackageZip.InvalidPackageException) {
			}
		}
		expectInvalid(m.copy(formatVersion = 2))
		expectInvalid(m.copy(tracks = listOf(pkgTrack("bad-id"))))
		expectInvalid(m.copy(tracks = listOf(pkgTrack(trackA), pkgTrack(trackA))))
		expectInvalid(m.copy(tracks = listOf(pkgTrack(trackA).copy(quality = "ULTRA"))))
		expectInvalid(m.copy(tracks = listOf(pkgTrack(trackA, size = 0))))
		expectInvalid(m.copy(tracks = listOf(pkgTrack(trackA).copy(sizeBytes = CachePackageZip.MAX_TRACK_BYTES + 1))))
		expectInvalid(m.copy(tracks = listOf(pkgTrack(trackA).copy(durationMs = -1))))
		expectInvalid(m.copy(tracks = listOf(pkgTrack(trackA, albumId = "nope"))))
		expectInvalid(m.copy(thumbs = listOf("nope")))
	}

	@Test
	fun validateManifestNormalizesIdsAndSanitizesSettings() {
		val upper = trackA.uppercase()
		val raw = manifest(
			tracks = listOf(pkgTrack(upper, albumId = albumA.uppercase())),
			thumbs = listOf(albumA.uppercase(), albumA),
			settings = CachePackageSettings(
				quality = "ULTRA",
				maxCacheSizeMB = -5
			)
		)
		val valid = CachePackageZip.validateManifest(raw)
		assertEquals(trackA, valid.tracks.single().id)
		assertEquals(albumA, valid.tracks.single().albumId)
		assertEquals(listOf(albumA), valid.thumbs)
		assertNotNull(valid.settings)
		assertNull(valid.settings?.quality)
		assertNull(valid.settings?.maxCacheSizeMB)
	}

	@Test
	fun exportRejectsFileSizeChangeAndCancellation() {
		val pkg = pkgTrack(trackA, size = 64)
		val m = manifest(listOf(pkg))
		try {
			CachePackageZip.write(
				out = ByteArrayOutputStream(),
				manifest = m,
				openTrack = { ByteArrayInputStream(ByteArray(10)) },
				openThumb = { null }
			)
			throw AssertionError("expected IOException")
		} catch (_: IOException) {
		}

		try {
			CachePackageZip.write(
				out = ByteArrayOutputStream(),
				manifest = m,
				openTrack = { ByteArrayInputStream(ByteArray(64)) },
				openThumb = { null },
				isCancelled = { true }
			)
			throw AssertionError("expected CancelledException")
		} catch (_: CachePackageZip.CancelledException) {
		}

		try {
			CachePackageZip.write(
				out = ByteArrayOutputStream(),
				manifest = m,
				openTrack = { null },
				openThumb = { null }
			)
			throw AssertionError("expected IOException")
		} catch (_: IOException) {
		}
	}

	@Test
	fun importCancellationStopsAndThrows() {
		val target = temp.newFolder("target")
		val sink = FakeSink(target)
		val m = manifest(listOf(pkgTrack(trackA, size = 8)))
		val zip = zipOf(
			m,
			mapOf(CachePackageZip.trackEntryName(trackA, AudioQuality.LOSSLESS) to ByteArray(8))
		)
		val read = CachePackageZip.readManifest { ByteArrayInputStream(zip) }
		try {
			CachePackageZip.importZip(
				openInput = { ByteArrayInputStream(zip) },
				manifest = read,
				sink = sink,
				isCancelled = { true }
			)
			throw AssertionError("expected CancelledException")
		} catch (_: CachePackageZip.CancelledException) {
		}
		assertTrue(sink.tracks.isEmpty())
	}

	@Test
	fun emptyManifestExportsAndImportsCleanly() {
		val m = manifest(emptyList())
		val out = ByteArrayOutputStream()
		val write = CachePackageZip.write(
			out = out,
			manifest = m,
			openTrack = { null },
			openThumb = { null }
		)
		assertEquals(0, write.tracks)
		assertEquals(0, write.thumbs)
		val zip = out.toByteArray()
		val read = CachePackageZip.readManifest { ByteArrayInputStream(zip) }
		val sink = FakeSink(temp.newFolder("target"))
		val stats = CachePackageZip.importZip({ ByteArrayInputStream(zip) }, read, sink)
		assertEquals(0, stats.imported)
		assertEquals(0, stats.skipped)
		assertEquals(0, stats.failed)
		assertEquals(0, stats.tracksTotal)
	}
}
