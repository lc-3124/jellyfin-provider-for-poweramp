// SPDX-License-Identifier: GPL-3.0-only

package me.ishan.jellyfin_saf.ui.theme

import android.os.Build
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.rememberHazeState

val LocalAppPalette = staticCompositionLocalOf { AppPalette.LIGHT_BLUE }
val LocalAppTexture = staticCompositionLocalOf { AppTexture.FLAT }
val LocalHazeState = staticCompositionLocalOf<HazeState?> { null }
val LocalHazeBlurSupported = staticCompositionLocalOf { false }

@Composable
fun JellyfinSaf(
	palette: AppPalette,
	texture: AppTexture,
	content: @Composable () -> Unit
) {
	// Haze 的真实背景模糊依赖 Android 12 (API 31) 的 RenderEffect。低版本不启用 Haze，
	// 由 AppSurfaces 自动退回不透明 tonal 卡片，避免在旧系统上调用不存在的 API。
	val blurSupportedByOs = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
	val hazeState = rememberHazeState(blurEnabled = blurSupportedByOs)
	val glassBlurActive = texture == AppTexture.GLASS && blurSupportedByOs
	CompositionLocalProvider(
		LocalAppPalette provides palette,
		LocalAppTexture provides texture,
		LocalHazeState provides hazeState,
		LocalHazeBlurSupported provides glassBlurActive
	) {
		MaterialTheme(
			colorScheme = palette.colorScheme,
			typography = Typography
		) {
			Box(modifier = Modifier.fillMaxSize()) {
				// 背景独立成层并作为 Haze source，卡片通过 hazeEffect 对其做真实模糊。
				AppBackdrop(modifier = Modifier.matchParentSize())
				content()
			}
		}
	}
}
