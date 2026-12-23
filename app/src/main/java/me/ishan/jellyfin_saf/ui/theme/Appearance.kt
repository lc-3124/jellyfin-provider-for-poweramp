// SPDX-License-Identifier: GPL-3.0-only

package me.ishan.jellyfin_saf.ui.theme

/** 页面「质感」维度：纯净（Solid）/ 浮雕（Embossed，参考 OpenCode Mobile 的 Soft）/ 纸感（Paper）。 */
enum class AppTexture(val id: String) {
	FLAT("flat"),
	EMBOSS("emboss"),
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

	/** 旧版玻璃质感 id：移除玻璃后迁移到浮雕。 */
	const val LEGACY_TEXTURE_GLASS = "glass"

	/** 旧版雾面质感 id：迁移到纸感。 */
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
 * 解析质感：缺失或无效时默认 FLAT（纯净）。
 * 旧值 "glass"（玻璃）迁移到 EMBOSS（浮雕），"mist"（雾面）迁移到 PAPER（纸感）。
 */
fun resolveTexture(storedTexture: String?): AppTexture = when (storedTexture) {
	AppearanceKeys.LEGACY_TEXTURE_GLASS -> AppTexture.EMBOSS
	AppearanceKeys.LEGACY_TEXTURE_MIST -> AppTexture.PAPER
	else -> AppTexture.fromId(storedTexture) ?: AppTexture.DEFAULT
}
