// SPDX-License-Identifier: GPL-3.0-only

package me.ishan.jellyfin_saf.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

/**
 * 四套固定配色（页面「配色」维度）。
 * 暗色采用暖中性底 + 浅色强调，浅色采用暖纸底 + 白色卡片；表面层级用 surfaceContainer 系列区分。
 */
enum class AppPalette(
	val id: String,
	val isDark: Boolean,
	val gradient: List<Color>
) {
	DARK_BLUE(
		id = "dark_blue",
		isDark = true,
		gradient = listOf(Color(0xFF3F55D6), Color(0xFF8EA2FF))
	),
	DARK_GREEN(
		id = "dark_green",
		isDark = true,
		gradient = listOf(Color(0xFF2F7D4F), Color(0xFF8FD4A4))
	),
	LIGHT_BLUE(
		id = "light_blue",
		isDark = false,
		gradient = listOf(Color(0xFF3F55D6), Color(0xFF8EA2FF))
	),
	LIGHT_GREEN(
		id = "light_green",
		isDark = false,
		gradient = listOf(Color(0xFF2F7D4F), Color(0xFF8FD4A4))
	);
	
	val colorScheme: ColorScheme
		get() = when (this) {
			DARK_BLUE -> darkBlueScheme
			DARK_GREEN -> darkGreenScheme
			LIGHT_BLUE -> lightBlueScheme
			LIGHT_GREEN -> lightGreenScheme
		}
	
	companion object {
		fun fromId(id: String?): AppPalette? = entries.firstOrNull { it.id == id }
	}
}

private val darkBlueScheme = darkColorScheme(
	primary = Color(0xFF8FA2FF),
	onPrimary = Color(0xFF10152E),
	primaryContainer = Color(0xFF2C3358),
	onPrimaryContainer = Color(0xFFDCE3FF),
	secondary = Color(0xFFC9B8FF),
	onSecondary = Color(0xFF221C3A),
	secondaryContainer = Color(0xFF373252),
	onSecondaryContainer = Color(0xFFECE6FF),
	tertiary = Color(0xFFF2B58C),
	onTertiary = Color(0xFF3B1B00),
	tertiaryContainer = Color(0xFF5C2C08),
	onTertiaryContainer = Color(0xFFFFDCC6),
	background = Color(0xFF1B1B1F),
	onBackground = Color(0xFFF2F1EC),
	surface = Color(0xFF1B1B1F),
	onSurface = Color(0xFFF2F1EC),
	surfaceVariant = Color(0xFF27272D),
	onSurfaceVariant = Color(0xFFB4B3BE),
	outline = Color(0xFF4A4A55),
	error = Color(0xFFFFB4AB),
	onError = Color(0xFF5F1410),
	errorContainer = Color(0xFF7A1F1A),
	onErrorContainer = Color(0xFFFFDAD6),
	surfaceDim = Color(0xFF151519),
	surfaceBright = Color(0xFF3A3A44),
	surfaceContainerLowest = Color(0xFF151519),
	surfaceContainerLow = Color(0xFF202024),
	surfaceContainer = Color(0xFF24242A),
	surfaceContainerHigh = Color(0xFF2B2B32),
	surfaceContainerHighest = Color(0xFF34343C)
)

private val darkGreenScheme = darkColorScheme(
	primary = Color(0xFF8FD4A4),
	onPrimary = Color(0xFF0B2A16),
	primaryContainer = Color(0xFF244A32),
	onPrimaryContainer = Color(0xFFCFF3DB),
	secondary = Color(0xFFEAC97A),
	onSecondary = Color(0xFF3A2A00),
	secondaryContainer = Color(0xFF4A3A10),
	onSecondaryContainer = Color(0xFFFBEDB4),
	tertiary = Color(0xFFFFB68A),
	onTertiary = Color(0xFF3F1E00),
	tertiaryContainer = Color(0xFF5C2E0A),
	onTertiaryContainer = Color(0xFFFFDCC6),
	background = Color(0xFF1A1D19),
	onBackground = Color(0xFFF1F2EC),
	surface = Color(0xFF1A1D19),
	onSurface = Color(0xFFF1F2EC),
	surfaceVariant = Color(0xFF252A24),
	onSurfaceVariant = Color(0xFFB0B8AC),
	outline = Color(0xFF4A5347),
	error = Color(0xFFFFB4AB),
	onError = Color(0xFF5F1410),
	errorContainer = Color(0xFF7A1F1A),
	onErrorContainer = Color(0xFFFFDAD6),
	surfaceDim = Color(0xFF141713),
	surfaceBright = Color(0xFF353A33),
	surfaceContainerLowest = Color(0xFF141713),
	surfaceContainerLow = Color(0xFF1E211D),
	surfaceContainer = Color(0xFF222620),
	surfaceContainerHigh = Color(0xFF2A2F28),
	surfaceContainerHighest = Color(0xFF333831)
)

private val lightBlueScheme = lightColorScheme(
	primary = Color(0xFF3F55D6),
	onPrimary = Color(0xFFFFFFFF),
	primaryContainer = Color(0xFFDDE2FF),
	onPrimaryContainer = Color(0xFF101A5E),
	secondary = Color(0xFF7B3FA0),
	onSecondary = Color(0xFFFFFFFF),
	secondaryContainer = Color(0xFFF0DBFF),
	onSecondaryContainer = Color(0xFF331148),
	tertiary = Color(0xFFB3261E),
	onTertiary = Color(0xFFFFFFFF),
	tertiaryContainer = Color(0xFFF9DEDC),
	onTertiaryContainer = Color(0xFF410E0B),
	background = Color(0xFFF3F1EC),
	onBackground = Color(0xFF1E1D1B),
	surface = Color(0xFFF3F1EC),
	onSurface = Color(0xFF1E1D1B),
	surfaceVariant = Color(0xFFFFFFFF),
	onSurfaceVariant = Color(0xFF6E6C66),
	outline = Color(0xFF8D8880),
	error = Color(0xFFB3261E),
	onError = Color(0xFFFFFFFF),
	errorContainer = Color(0xFFF9DEDC),
	onErrorContainer = Color(0xFF410E0B),
	surfaceDim = Color(0xFFE0DDD6),
	surfaceBright = Color(0xFFFFFFFF),
	surfaceContainerLowest = Color(0xFFFFFFFF),
	surfaceContainerLow = Color(0xFFFAF8F4),
	surfaceContainer = Color(0xFFF6F4EF),
	surfaceContainerHigh = Color(0xFFEFECE5),
	surfaceContainerHighest = Color(0xFFE8E4DC)
)

private val lightGreenScheme = lightColorScheme(
	primary = Color(0xFF236B41),
	onPrimary = Color(0xFFFFFFFF),
	primaryContainer = Color(0xFFD0F0DC),
	onPrimaryContainer = Color(0xFF062E16),
	secondary = Color(0xFF7A5400),
	onSecondary = Color(0xFFFFFFFF),
	secondaryContainer = Color(0xFFFBE7A6),
	onSecondaryContainer = Color(0xFF2F2100),
	tertiary = Color(0xFFB54A12),
	onTertiary = Color(0xFFFFFFFF),
	tertiaryContainer = Color(0xFFFFDCC6),
	onTertiaryContainer = Color(0xFF3D1400),
	background = Color(0xFFF2F5EF),
	onBackground = Color(0xFF1B211B),
	surface = Color(0xFFF2F5EF),
	onSurface = Color(0xFF1B211B),
	surfaceVariant = Color(0xFFFFFFFF),
	onSurfaceVariant = Color(0xFF5F685E),
	outline = Color(0xFF858E82),
	error = Color(0xFFB3261E),
	onError = Color(0xFFFFFFFF),
	errorContainer = Color(0xFFF9DEDC),
	onErrorContainer = Color(0xFF410E0B),
	surfaceDim = Color(0xFFDDE3D8),
	surfaceBright = Color(0xFFFFFFFF),
	surfaceContainerLowest = Color(0xFFFFFFFF),
	surfaceContainerLow = Color(0xFFF8FBF5),
	surfaceContainer = Color(0xFFF4F8F0),
	surfaceContainerHigh = Color(0xFFEDF2E8),
	surfaceContainerHighest = Color(0xFFE5EBDF)
)
