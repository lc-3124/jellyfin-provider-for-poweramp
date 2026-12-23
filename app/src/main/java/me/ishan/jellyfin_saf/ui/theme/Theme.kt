// SPDX-License-Identifier: GPL-3.0-only

package me.ishan.jellyfin_saf.ui.theme

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier

val LocalAppPalette = staticCompositionLocalOf { AppPalette.LIGHT_BLUE }
val LocalAppTexture = staticCompositionLocalOf { AppTexture.FLAT }

@Composable
fun JellyfinSaf(
	palette: AppPalette,
	texture: AppTexture,
	content: @Composable () -> Unit
) {
	CompositionLocalProvider(
		LocalAppPalette provides palette,
		LocalAppTexture provides texture
	) {
		MaterialTheme(
			colorScheme = palette.colorScheme,
			typography = Typography
		) {
			Box(modifier = Modifier.fillMaxSize()) {
				AppBackdrop(modifier = Modifier.matchParentSize())
				content()
			}
		}
	}
}
