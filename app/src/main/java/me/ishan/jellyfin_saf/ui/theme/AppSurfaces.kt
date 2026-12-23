// SPDX-License-Identifier: GPL-3.0-only

package me.ishan.jellyfin_saf.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.HazeTint

/** OpenCode Mobile 风格：纸感卡片的硬阴影偏移。 */
private val PaperOffset = 4.dp

private fun paperGround(palette: AppPalette): Color {
	val scheme = palette.colorScheme
	return if (palette.isDark) {
		lerp(scheme.background, Color(0xFF12110E), 0.55f)
	} else {
		lerp(scheme.background, Color(0xFFEFE7D6), 0.55f)
	}
}

private fun paperCardFill(palette: AppPalette): Color {
	val scheme = palette.colorScheme
	return if (palette.isDark) {
		lerp(scheme.surfaceVariant, Color(0xFF12110E), 0.24f)
	} else {
		lerp(scheme.surfaceVariant, Color(0xFFF9F3E6), 0.55f)
	}
}

private fun paperAccentFill(palette: AppPalette): Color {
	val scheme = palette.colorScheme
	return if (palette.isDark) {
		lerp(scheme.primaryContainer, paperCardFill(palette), 0.35f)
	} else {
		lerp(scheme.primaryContainer, paperCardFill(palette), 0.35f)
	}
}

private fun paperInk(palette: AppPalette): Color =
	if (palette.isDark) Color(0xFFE9E4D8) else Color(0xFF1D1B17)

private fun paperShadow(palette: AppPalette): Color =
	if (palette.isDark) Color.Black.copy(alpha = 0.72f) else Color(0xFF1D1B17).copy(alpha = 0.30f)

private fun glassFallbackFill(palette: AppPalette): Color {
	val scheme = palette.colorScheme
	return lerp(
		scheme.surfaceVariant,
		scheme.background,
		if (palette.isDark) 0.12f else 0.16f
	)
}

private fun glassTint(palette: AppPalette): Color =
	palette.colorScheme.surfaceVariant.copy(alpha = if (palette.isDark) 0.66f else 0.58f)

private fun glassRimBrush(palette: AppPalette): Brush {
	val scheme = palette.colorScheme
	val dark = palette.isDark
	return Brush.linearGradient(
		0f to Color.White.copy(alpha = if (dark) 0.36f else 0.78f),
		0.42f to scheme.outline.copy(alpha = if (dark) 0.30f else 0.30f),
		0.78f to scheme.outline.copy(alpha = if (dark) 0.22f else 0.22f),
		1f to Color.White.copy(alpha = if (dark) 0.16f else 0.36f)
	)
}

/** 纸感/玻璃/实色的统一圆角：纸感更方，其他保持原圆角。 */
private fun mappedCorner(texture: AppTexture, requested: Dp): Dp =
	if (texture == AppTexture.PAPER) (requested * 0.38f).coerceAtLeast(4.dp) else requested

@Composable
fun appCornerShape(radius: Dp = 20.dp): RoundedCornerShape {
	val texture = LocalAppTexture.current
	return remember(texture, radius) { RoundedCornerShape(mappedCorner(texture, radius)) }
}

/** 胶囊/圆形控件的形状：纸感用小圆角方框，其余为全圆角胶囊。 */
@Composable
fun appPillShape(): RoundedCornerShape {
	val texture = LocalAppTexture.current
	return remember(texture) {
		if (texture == AppTexture.PAPER) RoundedCornerShape(8.dp) else RoundedCornerShape(50)
	}
}

/** 页面根部背景：纯净纯色、玻璃柔和配色 wash（Haze source）、纸感暖纸底 + 网点。 */
@Composable
fun AppBackdrop(modifier: Modifier = Modifier) {
	val palette = LocalAppPalette.current
	val texture = LocalAppTexture.current
	val hazeState = LocalHazeState.current
	val blurActive = LocalHazeBlurSupported.current
	val backdrop = remember(palette, texture) {
		Modifier.drawBehind { drawAppBackdrop(palette, texture) }
	}
	val source = remember(texture, blurActive, hazeState) {
		if (texture == AppTexture.GLASS && blurActive && hazeState != null) {
			Modifier.hazeSource(hazeState)
		} else {
			Modifier
		}
	}
	Box(modifier = modifier.then(source).then(backdrop))
}

private fun DrawScope.drawAppBackdrop(palette: AppPalette, texture: AppTexture) {
	val scheme = palette.colorScheme
	val dark = palette.isDark
	when (texture) {
		AppTexture.FLAT -> drawRect(scheme.background)

		AppTexture.GLASS -> {
			drawRect(
				Brush.linearGradient(
					colors = listOf(
						lerp(scheme.background, palette.gradient[0], if (dark) 0.20f else 0.12f),
						scheme.background,
						lerp(scheme.background, palette.gradient[1], if (dark) 0.16f else 0.10f)
					),
					start = Offset.Zero,
					end = Offset(size.width, size.height)
				)
			)
			val maxDim = maxOf(size.width, size.height)
			drawGlow(
				center = Offset(size.width * 0.08f, size.height * 0.10f),
				radius = maxDim * 0.60f,
				color = palette.gradient[0],
				alpha = if (dark) 0.26f else 0.18f
			)
			drawGlow(
				center = Offset(size.width * 0.95f, size.height * 0.32f),
				radius = maxDim * 0.55f,
				color = palette.gradient[1],
				alpha = if (dark) 0.22f else 0.15f
			)
			drawGlow(
				center = Offset(size.width * 0.15f, size.height * 0.92f),
				radius = maxDim * 0.55f,
				color = scheme.primary,
				alpha = if (dark) 0.10f else 0.08f
			)
		}

		AppTexture.PAPER -> {
			val base = paperGround(palette)
			val top = lerp(base, paperInk(palette), if (dark) 0.03f else 0.02f)
			val bottom = lerp(base, Color.Black, if (dark) 0.16f else 0.05f)
			drawRect(
				Brush.verticalGradient(
					colors = listOf(top, base, bottom),
					startY = 0f,
					endY = size.height
				)
			)
			// 左上角一点点网点（screentone），只做点缀。
			val ink = paperInk(palette).copy(alpha = if (dark) 0.10f else 0.07f)
			val step = 10.dp.toPx()
			val radius = 1.1.dp.toPx()
			var y = step
			while (y < 150.dp.toPx() && y < size.height) {
				var x = step
				while (x < 150.dp.toPx() && x < size.width) {
					drawCircle(color = ink, radius = radius, center = Offset(x, y))
					x += step
				}
				y += step
			}
		}
	}
}

private fun DrawScope.drawGlow(center: Offset, radius: Float, color: Color, alpha: Float) {
	if (radius <= 0f) return
	drawCircle(
		brush = Brush.radialGradient(
			colors = listOf(color.copy(alpha = alpha), Color.Transparent),
			center = center,
			radius = radius
		),
		radius = radius,
		center = center
	)
}

private fun DrawScope.drawRoundedBorder(
	color: Color,
	borderWidth: Dp,
	cornerRadius: Dp
) {
	val strokePx = borderWidth.toPx()
	if (strokePx <= 0f) return
	val half = strokePx / 2f
	val corner = (cornerRadius.toPx() - half).coerceAtLeast(0f)
	drawRoundRect(
		color = color,
		topLeft = Offset(half, half),
		size = Size(
			(size.width - strokePx).coerceAtLeast(0f),
			(size.height - strokePx).coerceAtLeast(0f)
		),
		cornerRadius = CornerRadius(corner, corner),
		style = Stroke(strokePx)
	)
}

/**
 * 卡片表面（三种质感差异明显）：
 * - 纯净：暖中性底上的实色圆角卡片 + 细描边，无模糊无投影；
 * - 玻璃：Haze 真实背景模糊 + 半透明 tint + 渐变亮边（顶部/底部弧光）；
 * - 纸感：小圆角、深墨色粗描边、实心硬阴影偏移、暖纸底色（无模糊）。
 */
@Composable
fun Modifier.appCardSurface(
	cornerRadius: Dp = 20.dp,
	accent: Boolean = false,
	fillOverride: Color? = null
): Modifier {
	val palette = LocalAppPalette.current
	val texture = LocalAppTexture.current
	val scheme = palette.colorScheme
	val dark = palette.isDark
	val shape = appCornerShape(cornerRadius)
	val corner = mappedCorner(texture, cornerRadius)

	return when (texture) {
		AppTexture.PAPER -> {
			val fill = fillOverride ?: if (accent) paperAccentFill(palette) else paperCardFill(palette)
			val ink = paperInk(palette).copy(alpha = if (dark) 0.62f else 0.84f)
			val shadow = paperShadow(palette)
			val offset = PaperOffset
			this
				.drawBehind {
					val px = offset.toPx()
					val r = CornerRadius(corner.toPx(), corner.toPx())
					drawRoundRect(
						color = shadow,
						topLeft = Offset(px, px),
						size = Size(
							(size.width - px).coerceAtLeast(0f),
							(size.height - px).coerceAtLeast(0f)
						),
						cornerRadius = r
					)
				}
				.padding(end = offset, bottom = offset)
				.clip(shape)
				.drawBehind {
					val r = CornerRadius(corner.toPx(), corner.toPx())
					drawRoundRect(color = fill, cornerRadius = r)
					drawRoundedBorder(ink, 1.6.dp, corner)
				}
		}

		AppTexture.GLASS -> {
			val blurActive = LocalHazeBlurSupported.current
			val hazeState = LocalHazeState.current
			val fillOverrideOrAccent = fillOverride ?: if (accent) scheme.primaryContainer else null
			if (fillOverrideOrAccent != null) {
				val accentFill = lerp(fillOverrideOrAccent, scheme.surfaceVariant, 0.18f)
				return this
					.clip(shape)
					.drawBehind {
						drawRoundRect(color = accentFill, cornerRadius = CornerRadius(corner.toPx(), corner.toPx()))
					}
					.border(1.dp, glassRimBrush(palette), shape)
			}
			if (blurActive && hazeState != null) {
				val tint = glassTint(palette)
				val fallback = glassFallbackFill(palette)
				this
					.clip(shape)
					.drawBehind {
						drawRoundRect(color = fallback, cornerRadius = CornerRadius(corner.toPx(), corner.toPx()))
					}
					.hazeEffect(state = hazeState) {
						blurRadius = 20.dp
						noiseFactor = 0.04f
						backgroundColor = scheme.background
						tints = listOf(HazeTint(tint))
						fallbackTint = HazeTint(fallback)
					}
					.border(1.dp, glassRimBrush(palette), shape)
			} else {
				val fallback = glassFallbackFill(palette)
				this
					.clip(shape)
					.drawBehind {
						drawRoundRect(color = fallback, cornerRadius = CornerRadius(corner.toPx(), corner.toPx()))
					}
					.border(1.dp, glassRimBrush(palette), shape)
			}
		}

		AppTexture.FLAT -> {
			val fill = fillOverride ?: if (accent) scheme.primaryContainer else scheme.surfaceVariant
			val borderColor = scheme.outline.copy(alpha = if (dark) 0.28f else 0.18f)
			this
				.clip(shape)
				.drawBehind {
					drawRoundRect(color = fill, cornerRadius = CornerRadius(corner.toPx(), corner.toPx()))
					drawRoundedBorder(borderColor, 1.dp, corner)
				}
		}
	}
}

/** 连接状态渐变卡的外层投影（旧布局兼容）：纯净无投影，玻璃/纸感给轻投影。 */
@Composable
fun Modifier.appSurfaceShadow(cornerRadius: Dp = 24.dp): Modifier {
	val texture = LocalAppTexture.current
	if (texture == AppTexture.FLAT) return this
	val shape = RoundedCornerShape(mappedCorner(texture, cornerRadius))
	return if (LocalAppPalette.current.isDark) {
		this
	} else {
		this.shadow(elevation = if (texture == AppTexture.PAPER) 3.dp else 1.dp, shape = shape, clip = false)
	}
}

/** 连接状态渐变卡的内层描边（旧布局兼容）：玻璃=渐变亮边，纸感=墨色粗边，纯净=无。 */
@Composable
fun Modifier.appStatusSurface(cornerRadius: Dp = 24.dp): Modifier {
	val palette = LocalAppPalette.current
	val texture = LocalAppTexture.current
	if (texture == AppTexture.FLAT) return this
	val shape = RoundedCornerShape(mappedCorner(texture, cornerRadius))
	return when (texture) {
		AppTexture.GLASS -> this.border(1.dp, glassRimBrush(palette), shape)
		AppTexture.PAPER -> this.border(
			1.6.dp,
			paperInk(palette).copy(alpha = if (palette.isDark) 0.62f else 0.84f),
			shape
		)
		AppTexture.FLAT -> this
	}
}

/** 质感小预览：直接画出三种质感的卡片差别，供「关于」弹窗选择。 */
@Composable
fun AppTexturePreview(
	palette: AppPalette,
	texture: AppTexture,
	selected: Boolean,
	modifier: Modifier = Modifier
) {
	val scheme = palette.colorScheme
	val shape = RoundedCornerShape(if (texture == AppTexture.PAPER) 5.dp else 12.dp)
	Box(
		modifier = modifier
			.clip(shape)
			.drawBehind { drawTexturePreview(palette, texture) }
			.border(
				width = if (selected) 2.dp else 1.dp,
				brush = if (selected) Brush.linearGradient(listOf(scheme.primary, scheme.primary))
				else Brush.linearGradient(listOf(scheme.outline.copy(alpha = 0.35f), scheme.outline.copy(alpha = 0.35f))),
				shape = shape
			)
	)
}

private fun DrawScope.drawTexturePreview(palette: AppPalette, texture: AppTexture) {
	val scheme = palette.colorScheme
	val dark = palette.isDark
	val outerCorner = CornerRadius(
		(if (texture == AppTexture.PAPER) 5.dp else 12.dp).toPx(),
		(if (texture == AppTexture.PAPER) 5.dp else 12.dp).toPx()
	)
	when (texture) {
		AppTexture.FLAT -> drawRoundRect(color = scheme.background, cornerRadius = outerCorner)
		AppTexture.GLASS -> {
			drawRoundRect(
				brush = Brush.linearGradient(
					colors = listOf(
						lerp(scheme.background, palette.gradient[0], if (dark) 0.30f else 0.18f),
						scheme.background,
						lerp(scheme.background, palette.gradient[1], if (dark) 0.24f else 0.14f)
					),
					start = Offset.Zero,
					end = Offset(size.width, size.height)
				),
				cornerRadius = outerCorner
			)
		}
		AppTexture.PAPER -> drawRoundRect(color = paperGround(palette), cornerRadius = outerCorner)
	}

	val insetX = size.width * 0.15f
	val insetY = size.height * 0.20f
	val cardW = (size.width - insetX * 2).coerceAtLeast(1f)
	val cardH = (size.height - insetY * 2).coerceAtLeast(1f)
	val cardTopLeft = Offset(insetX, insetY)
	val cardCornerDp = if (texture == AppTexture.PAPER) 4.dp else 9.dp
	val cardCorner = CornerRadius(cardCornerDp.toPx(), cardCornerDp.toPx())

	if (texture == AppTexture.PAPER) {
		val px = 2.dp.toPx()
		drawRoundRect(
			color = paperShadow(palette),
			topLeft = Offset(cardTopLeft.x + px, cardTopLeft.y + px),
			size = Size(cardW - px, cardH - px),
			cornerRadius = cardCorner
		)
		drawRoundRect(color = paperCardFill(palette), topLeft = cardTopLeft, size = Size(cardW, cardH), cornerRadius = cardCorner)
		val stroke = 1.4.dp.toPx()
		drawRoundRect(
			color = paperInk(palette).copy(alpha = if (dark) 0.65f else 0.84f),
			topLeft = Offset(cardTopLeft.x + stroke / 2, cardTopLeft.y + stroke / 2),
			size = Size((cardW - stroke).coerceAtLeast(0f), (cardH - stroke).coerceAtLeast(0f)),
			cornerRadius = cardCorner,
			style = Stroke(stroke)
		)
	} else if (texture == AppTexture.GLASS) {
		drawRoundRect(
			color = glassTint(palette),
			topLeft = cardTopLeft,
			size = Size(cardW, cardH),
			cornerRadius = cardCorner
		)
		val stroke = 1.dp.toPx()
		drawRoundRect(
			brush = Brush.linearGradient(
				colors = listOf(
					Color.White.copy(alpha = if (dark) 0.42f else 0.85f),
					scheme.outline.copy(alpha = 0.32f),
					Color.White.copy(alpha = if (dark) 0.18f else 0.40f)
				),
				start = cardTopLeft,
				end = Offset(cardTopLeft.x + cardW, cardTopLeft.y + cardH)
			),
			topLeft = Offset(cardTopLeft.x + stroke / 2, cardTopLeft.y + stroke / 2),
			size = Size((cardW - stroke).coerceAtLeast(0f), (cardH - stroke).coerceAtLeast(0f)),
			cornerRadius = cardCorner,
			style = Stroke(stroke)
		)
	} else {
		drawRoundRect(color = scheme.surfaceVariant, topLeft = cardTopLeft, size = Size(cardW, cardH), cornerRadius = cardCorner)
		val stroke = 1.dp.toPx()
		drawRoundRect(
			color = scheme.outline.copy(alpha = if (dark) 0.28f else 0.18f),
			topLeft = Offset(cardTopLeft.x + stroke / 2, cardTopLeft.y + stroke / 2),
			size = Size((cardW - stroke).coerceAtLeast(0f), (cardH - stroke).coerceAtLeast(0f)),
			cornerRadius = cardCorner,
			style = Stroke(stroke)
		)
	}
}

/** 统一弹窗容器：纯净用调色板 tonal 默认；玻璃用实色 tonal + 亮边；纸感用纸卡 + 墨边。 */
@Composable
fun AppAlertDialog(
	onDismissRequest: () -> Unit,
	confirmButton: @Composable () -> Unit,
	modifier: Modifier = Modifier,
	dismissButton: (@Composable () -> Unit)? = null,
	title: (@Composable () -> Unit)? = null,
	text: (@Composable () -> Unit)? = null,
	properties: DialogProperties = DialogProperties()
) {
	val palette = LocalAppPalette.current
	val texture = LocalAppTexture.current
	CompositionLocalProvider(LocalHazeState provides null) {
		when (texture) {
			AppTexture.FLAT -> {
				AlertDialog(
					onDismissRequest = onDismissRequest,
					confirmButton = confirmButton,
					modifier = modifier,
					dismissButton = dismissButton,
					title = title,
					text = text,
					properties = properties
				)
			}

			AppTexture.GLASS -> {
				val shape = RoundedCornerShape(24.dp)
				AlertDialog(
					onDismissRequest = onDismissRequest,
					confirmButton = confirmButton,
					modifier = modifier.border(1.dp, glassRimBrush(palette), shape),
					dismissButton = dismissButton,
					title = title,
					text = text,
					shape = shape,
					containerColor = palette.colorScheme.surfaceContainerHigh,
					tonalElevation = 0.dp,
					properties = properties
				)
			}

			AppTexture.PAPER -> {
				val shape = RoundedCornerShape(10.dp)
				val ink = paperInk(palette).copy(alpha = if (palette.isDark) 0.65f else 0.84f)
				AlertDialog(
					onDismissRequest = onDismissRequest,
					confirmButton = confirmButton,
					modifier = modifier.border(1.6.dp, ink, shape),
					dismissButton = dismissButton,
					title = title,
					text = text,
					shape = shape,
					containerColor = paperCardFill(palette),
					tonalElevation = 0.dp,
					properties = properties
				)
			}
		}
	}
}
