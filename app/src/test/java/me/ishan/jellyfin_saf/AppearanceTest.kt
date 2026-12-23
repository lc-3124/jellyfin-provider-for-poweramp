// SPDX-License-Identifier: GPL-3.0-only

package me.ishan.jellyfin_saf

import me.ishan.jellyfin_saf.ui.theme.AppPalette
import me.ishan.jellyfin_saf.ui.theme.AppTexture
import me.ishan.jellyfin_saf.ui.theme.resolvePalette
import me.ishan.jellyfin_saf.ui.theme.resolveTexture
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AppearanceTest {
	@Test
	fun paletteIdsMatchStoredValues() {
		assertEquals(listOf("dark_blue", "dark_green", "light_blue", "light_green"), AppPalette.entries.map { it.id })
		assertEquals(AppPalette.DARK_BLUE, AppPalette.fromId("dark_blue"))
		assertEquals(AppPalette.LIGHT_GREEN, AppPalette.fromId("light_green"))
		assertNull(AppPalette.fromId("unknown"))
	}
	
	@Test
	fun newPaletteKeyTakesPriority() {
		assertEquals(
			AppPalette.DARK_GREEN,
			resolvePalette(
				storedPalette = "dark_green",
				legacyStyle = "light_blue",
				systemDark = false
			)
		)
	}
	
	@Test
	fun oldStyleKeyIsUsedAsFallback() {
		assertEquals(
			AppPalette.DARK_GREEN,
			resolvePalette(
				storedPalette = null,
				legacyStyle = "dark_green",
				systemDark = false
			)
		)
	}
	
	@Test
	fun invalidPaletteFallsBackToLegacyThenDefault() {
		assertEquals(
			AppPalette.LIGHT_GREEN,
			resolvePalette(
				storedPalette = "garbage",
				legacyStyle = "light_green",
				systemDark = true
			)
		)
	}
	
	@Test
	fun defaultPaletteFollowsSystemTheme() {
		assertEquals(
			AppPalette.DARK_BLUE,
			resolvePalette(storedPalette = null, legacyStyle = null, systemDark = true)
		)
		assertEquals(
			AppPalette.LIGHT_BLUE,
			resolvePalette(storedPalette = null, legacyStyle = null, systemDark = false)
		)
	}
	
	@Test
	fun textureIdsAndLabels() {
		assertEquals(listOf("flat", "emboss", "paper"), AppTexture.entries.map { it.id })
		assertEquals(AppTexture.FLAT, AppTexture.fromId("flat"))
		assertEquals(AppTexture.EMBOSS, AppTexture.fromId("emboss"))
		assertEquals(AppTexture.PAPER, AppTexture.fromId("paper"))
		assertNull(AppTexture.fromId("glass"))
		assertNull(AppTexture.fromId("mist"))
		assertNull(AppTexture.fromId("unknown"))
	}
	
	@Test
	fun textureDefaultsToFlatWhenMissingOrInvalid() {
		assertEquals(AppTexture.FLAT, resolveTexture(null))
		assertEquals(AppTexture.FLAT, resolveTexture(""))
		assertEquals(AppTexture.FLAT, resolveTexture("something-old"))
		assertEquals(AppTexture.FLAT, resolveTexture("flat"))
		assertEquals(AppTexture.EMBOSS, resolveTexture("glass"))
		assertEquals(AppTexture.PAPER, resolveTexture("paper"))
	}

	@Test
	fun legacyTexturesMigrate() {
		assertEquals(AppTexture.EMBOSS, resolveTexture("emboss"))
		assertEquals(AppTexture.EMBOSS, resolveTexture("glass"))
		assertEquals(AppTexture.PAPER, resolveTexture("mist"))
	}
	
	@Test
	fun localizedPaletteAndTextureNamesAreComplete() {
		val en = AppLanguage.strings(AppLanguage.ENGLISH)
		val zh = AppLanguage.strings(AppLanguage.CHINESE)
		val ja = AppLanguage.strings(AppLanguage.JAPANESE)
		
		assertEquals("Color palette", en.paletteLabel)
		assertEquals("Deep blue", en.paletteName(AppPalette.DARK_BLUE))
		assertEquals("Texture", en.textureLabel)
		assertEquals("Clean", en.textureName(AppTexture.FLAT))
		assertEquals("Embossed", en.textureName(AppTexture.EMBOSS))
		assertEquals("Paper", en.textureName(AppTexture.PAPER))
		
		assertEquals("配色", zh.paletteLabel)
		assertEquals("深海蓝", zh.paletteName(AppPalette.DARK_BLUE))
		assertEquals("质感", zh.textureLabel)
		assertEquals("纯净", zh.textureName(AppTexture.FLAT))
		assertEquals("浮雕", zh.textureName(AppTexture.EMBOSS))
		assertEquals("纸感", zh.textureName(AppTexture.PAPER))
		
		assertEquals("配色", ja.paletteLabel)
		assertEquals("ディープブルー", ja.paletteName(AppPalette.DARK_BLUE))
		assertEquals("質感", ja.textureLabel)
		assertEquals("クリーン", ja.textureName(AppTexture.FLAT))
		assertEquals("エンボス", ja.textureName(AppTexture.EMBOSS))
		assertEquals("ペーパー", ja.textureName(AppTexture.PAPER))
	}
}
