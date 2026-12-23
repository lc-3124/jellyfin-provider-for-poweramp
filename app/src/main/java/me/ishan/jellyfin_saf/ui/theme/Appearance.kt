// SPDX-License-Identifier: GPL-3.0-only

package me.ishan.jellyfin_saf.ui.theme

/** 页面「质感」维度：同一套配色可以直接换用不同的表面处理。 */
enum class AppTexture(val id: String) {
	FLAT("flat"),
	GLASS("glass"),
	MIST("mist");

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

/** Legacy texture id from the earlier embossed texture; migrated to MIST on read. */
const val LEGACY_TEXTURE_EMBOSS = "emboss"

/**
 * 解析质感：旧版本没有 "texture" 或值无效时默认 FLAT（保持原来的扁平观感）。
 * 旧值 emboss 自动迁移为 MIST（雾面），flat/glass 保持。
 */
fun resolveTexture(storedTexture: String?): AppTexture =
	if (storedTexture == LEGACY_TEXTURE_EMBOSS) {
		AppTexture.MIST
	} else {
		AppTexture.fromId(storedTexture) ?: AppTexture.DEFAULT
	}
