// SPDX-License-Identifier: GPL-3.0-only

package me.ishan.jellyfin_saf.ui.theme

/** 页面「质感」维度：纯净（Solid）/ 玻璃（Glass）/ 纸感（Paper）。 */
enum class AppTexture(val id: String) {
	FLAT("flat"),
	GLASS("glass"),
	PAPER("paper");

	companion object {
		val DEFAULT = FLAT
		fun fromId(id: String?): AppTexture? = entries.firstOrNull { it.id == id }
	}
}

/** SharedPreferences 键名；配色从旧的 "style" 迁移到 "palette"，旧键继续作为 fallback。 */
object AppearanceKeys {
	const val PALETTE = "palette"
	const val LEGACY_STYLE = "style"
	const val TEXTURE = "texture"

	/** 旧版质感 id：emboss（浮雕）与 v2 的 mist（雾面）都迁移到 paper（纸感）。 */
	const val LEGACY_TEXTURE_EMBOSS = "emboss"
	const val LEGACY_TEXTURE_MIST = "mist"
}

/**
 * 解析配色：新键 "palette" 优先，其次兼容旧键 "style"；都没有或无效时按系统明暗给默认配色。
 * 纯逻辑，供 Activity 读取偏好与单元测试共用。
 */
fun resolvePalette(
	storedPalette: String?,
	legacyStyle: String?,
	systemDark: Boolean
): AppPalette =
	AppPalette.fromId(storedPalette)
		?: AppPalette.fromId(legacyStyle)
		?: if (systemDark) AppPalette.DARK_BLUE else AppPalette.LIGHT_BLUE

/**
 * 解析质感：旧版本没有 "texture" 或值无效时默认 FLAT（纯净）。
 * 旧值 "emboss" / "mist" 自动迁移到 PAPER（纸感）。
 */
fun resolveTexture(storedTexture: String?): AppTexture = when (storedTexture) {
	AppearanceKeys.LEGACY_TEXTURE_EMBOSS,
	AppearanceKeys.LEGACY_TEXTURE_MIST -> AppTexture.PAPER
	else -> AppTexture.fromId(storedTexture) ?: AppTexture.DEFAULT
}
