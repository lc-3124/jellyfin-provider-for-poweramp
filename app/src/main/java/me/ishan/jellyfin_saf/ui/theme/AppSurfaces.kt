// SPDX-License-Identifier: GPL-3.0-only

package me.ishan.jellyfin_saf.ui.theme

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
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
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource

private val MistBorderWidth = 1.dp
private val FlatBorderWidth = 1.dp
private val GlassBorderWidth = 1.dp
private val PreviewBorderWidth = 1.dp

/** MIST 的不透明 tonal 卡片填充：浅色向背景略微提亮，暗色略微压深，保持明度分层。 */
private fun mistCardFill(palette: AppPalette): Color {
	val scheme = palette.colorScheme
	return lerp(
		scheme.surfaceVariant,
		scheme.background,
		if (palette.isDark) 0.12f else 0.35f
	)
}

/** GLASS 在无 Haze/低版本时的实色 tonal 降级填充。 */
private fun glassFallbackFill(palette: AppPalette): Color {
	val scheme = palette.colorScheme
	return lerp(
		scheme.surfaceVariant,
		scheme.background,
		if (palette.isDark) 0.10f else 0.25f
	)
}

/** GLASS 在 Haze 模糊层之上的轻 tint，保留足够对比又不至于变成不透明实心卡。 */
private fun glassTint(palette: AppPalette): Color {
	val scheme = palette.colorScheme
	return scheme.surfaceVariant.copy(alpha = if (palette.isDark) 0.68f else 0.60f)
}

private fun flatBorderColor(palette: AppPalette): Color =
	palette.colorScheme.outline.copy(alpha = 0.18f)

private fun glassBorderColor(palette: AppPalette): Color =
	palette.colorScheme.outline.copy(alpha = if (palette.isDark) 0.50f else 0.28f)

private fun mistBorderColor(palette: AppPalette): Color =
	palette.colorScheme.outline.copy(alpha = if (palette.isDark) 0.40f else 0.22f)

/** MIST 极轻的垂直明暗变化：暗色只用很轻的底部压暗，不用白色高光。 */
private fun mistOverlay(palette: AppPalette): List<Color> =
	if (palette.isDark) {
		listOf(
			Color.Transparent,
			Color.Black.copy(alpha = 0.10f)
		)
	} else {
		listOf(
			Color.White.copy(alpha = 0.12f),
			Color.Transparent,
			Color.Black.copy(alpha = 0.03f)
		)
	}

/** 背景独立层：FLAT 纯色、GLASS 很淡的配色 wash、MIST 细腻 tonal 渐变；GLASS 同时作为 Haze source。 */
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
	Box(modifier = modifier.then(source)) {
		Box(modifier = Modifier.matchParentSize().then(backdrop))
	}
}

private fun DrawScope.drawAppBackdrop(palette: AppPalette, texture: AppTexture) {
	val scheme = palette.colorScheme
	val dark = palette.isDark
	when (texture) {
		AppTexture.FLAT -> drawRect(scheme.background)
		
		AppTexture.MIST -> {
			val base = scheme.background
			val top = lerp(base, scheme.surfaceVariant, 0.35f)
			drawRect(
				Brush.verticalGradient(
					colors = listOf(top, base),
					startY = 0f,
					endY = size.height
				)
			)
		}
		
		AppTexture.GLASS -> {
			// 克制的配色 wash：去掉彩色大色斑/光斑，只保留很淡的斜向色温变化。
			val base = scheme.background
			val top = lerp(base, palette.gradient[0], if (dark) 0.10f else 0.05f)
			val bottom = lerp(base, palette.gradient[1], if (dark) 0.08f else 0.04f)
			drawRect(
				Brush.linearGradient(
					colors = listOf(top, base, bottom),
					start = Offset.Zero,
					end = Offset(size.width, size.height)
				)
			)
		}
	}
}

private fun DrawScope.drawTonalSurface(
	fill: Color,
	borderColor: Color,
	borderWidth: Dp,
	cornerRadius: Dp,
	overlay: List<Color> = emptyList()
) {
	val corner = CornerRadius(cornerRadius.toPx(), cornerRadius.toPx())
	drawRoundRect(color = fill, cornerRadius = corner)
	if (overlay.isNotEmpty()) {
		drawRoundRect(
			brush = Brush.verticalGradient(colors = overlay),
			cornerRadius = corner
		)
	}
	drawRoundedBorder(borderColor, borderWidth, cornerRadius)
}

private fun DrawScope.drawRoundedBorder(
	borderColor: Color,
	borderWidth: Dp,
	cornerRadius: Dp
) {
	val strokePx = borderWidth.toPx()
	if (strokePx <= 0f) return
	val half = strokePx / 2f
	val corner = (cornerRadius.toPx() - half).coerceAtLeast(0f)
	drawRoundRect(
		color = borderColor,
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
 * 卡片表面：
 * - FLAT：原扁平 surfaceVariant + 1dp 细描边。
 * - MIST：实色 tonal 表面 + 极轻垂直明暗 + 低对比轮廓 + 轻投影（暗色仅靠明度分层/微描边）。
 * - GLASS：API 31+ 用 Haze 对页面底层背景做真实模糊 + 克制 tint + 1dp 中性描边；
 *   低版本或 Haze 不可用时自动降级为实色 tonal 卡片。关于弹窗内的 accent 卡不用 Haze。
 */
@Composable
fun Modifier.appCardSurface(
	cornerRadius: Dp = 16.dp,
	accent: Boolean = false,
	fillOverride: Color? = null
): Modifier {
	val palette = LocalAppPalette.current
	val texture = LocalAppTexture.current
	val hazeState = LocalHazeState.current
	val blurActive = LocalHazeBlurSupported.current
	val scheme = palette.colorScheme
	val shape = remember(cornerRadius) { RoundedCornerShape(cornerRadius) }

	if (texture == AppTexture.GLASS && !accent && fillOverride == null) {
		val fallbackFill = glassFallbackFill(palette)
		val borderColor = glassBorderColor(palette)
		if (blurActive && hazeState != null) {
			val tint = glassTint(palette)
			return this
				.clip(shape)
				// 兜底实色层：Haze 尚未捕获 source 或设备不支持时也能保持可读。
				.drawBehind {
					val corner = CornerRadius(cornerRadius.toPx(), cornerRadius.toPx())
					drawRoundRect(color = fallbackFill, cornerRadius = corner)
				}
				.hazeEffect(state = hazeState) {
					blurRadius = 18.dp
					noiseFactor = 0.06f
					backgroundColor = scheme.surface
					tints = listOf(HazeTint(tint))
					fallbackTint = HazeTint(fallbackFill)
				}
				.border(width = GlassBorderWidth, color = borderColor, shape = shape)
		}
		return this
			.clip(shape)
			.drawBehind {
				drawTonalSurface(
					fill = fallbackFill,
					borderColor = borderColor,
					borderWidth = GlassBorderWidth,
					cornerRadius = cornerRadius
				)
			}
	}

	val fill = fillOverride ?: when {
		accent -> scheme.primaryContainer
		texture == AppTexture.MIST -> mistCardFill(palette)
		else -> scheme.surfaceVariant
	}
	val borderColor = when (texture) {
		AppTexture.FLAT -> flatBorderColor(palette)
		AppTexture.GLASS -> glassBorderColor(palette)
		AppTexture.MIST -> mistBorderColor(palette)
	}
	val borderWidth = when (texture) {
		AppTexture.FLAT -> FlatBorderWidth
		AppTexture.GLASS -> GlassBorderWidth
		AppTexture.MIST -> MistBorderWidth
	}
	val overlay = if (texture == AppTexture.MIST) mistOverlay(palette) else emptyList()
	var result = this
	if (texture == AppTexture.MIST) {
		result = result.shadow(
			elevation = if (palette.isDark) 2.dp else 3.dp,
			shape = shape,
			clip = false
		)
	}
	return result
		.clip(shape)
		.drawBehind {
			drawTonalSurface(
				fill = fill,
				borderColor = borderColor,
				borderWidth = borderWidth,
				cornerRadius = cornerRadius,
				overlay = overlay
			)
		}
}

/** 连接状态渐变卡的外层柔和投影：仅 MIST 使用（暗色更轻，主要靠描边与明度分层）。 */
@Composable
fun Modifier.appSurfaceShadow(cornerRadius: Dp = 24.dp): Modifier {
	val palette = LocalAppPalette.current
	val texture = LocalAppTexture.current
	if (texture != AppTexture.MIST) return this
	val shape = remember(cornerRadius) { RoundedCornerShape(cornerRadius) }
	return shadow(
		elevation = if (palette.isDark) 2.dp else 4.dp,
		shape = shape,
		clip = false
	)
}

/** 连接状态渐变卡：保留渐变与白色文字，GLASS/MIST 仅加低对比中性描边，不再叠加白色高光或斜向 sheen。 */
@Composable
fun Modifier.appStatusSurface(cornerRadius: Dp = 24.dp): Modifier {
	val palette = LocalAppPalette.current
	val texture = LocalAppTexture.current
	if (texture == AppTexture.FLAT) return this
	val borderColor = palette.colorScheme.outline.copy(
		alpha = if (palette.isDark) 0.42f else 0.22f
	)
	return drawBehind {
		drawRoundedBorder(borderColor, 1.dp, cornerRadius)
	}
}

/** 关于弹窗里的质感小预览：FLAT 扁平 / GLASS 半透明磨砂 / MIST 实色 tonal 柔和投影。 */
@Composable
fun AppTexturePreview(
	palette: AppPalette,
	texture: AppTexture,
	selected: Boolean,
	modifier: Modifier = Modifier
) {
	val scheme = palette.colorScheme
	val shape = RoundedCornerShape(12.dp)
	Box(
		modifier = modifier
			.clip(shape)
			.drawBehind { drawTexturePreview(palette, texture) }
			.border(
				width = if (selected) 2.dp else 1.dp,
				color = if (selected) scheme.primary else scheme.outline.copy(alpha = 0.35f),
				shape = shape
			)
	)
}

private fun DrawScope.drawTexturePreview(palette: AppPalette, texture: AppTexture) {
	val scheme = palette.colorScheme
	val dark = palette.isDark
	val outerCorner = CornerRadius(12.dp.toPx(), 12.dp.toPx())
	if (texture == AppTexture.GLASS) {
		val top = lerp(
			scheme.background,
			palette.gradient[0],
			if (dark) 0.16f else 0.10f
		)
		val bottom = lerp(
			scheme.background,
			palette.gradient[1],
			if (dark) 0.12f else 0.08f
		)
		drawRoundRect(
			brush = Brush.linearGradient(
				colors = listOf(top, scheme.background, bottom),
				start = Offset.Zero,
				end = Offset(size.width, size.height)
			),
			cornerRadius = outerCorner
		)
	} else if (texture == AppTexture.MIST) {
		val top = lerp(scheme.background, scheme.surfaceVariant, 0.35f)
		drawRoundRect(
			brush = Brush.verticalGradient(
				colors = listOf(top, scheme.background),
				startY = 0f,
				endY = size.height
			),
			cornerRadius = outerCorner
		)
	} else {
		drawRoundRect(color = scheme.background, cornerRadius = outerCorner)
	}
	
	val insetX = size.width * 0.15f
	val insetY = size.height * 0.20f
	val cardTopLeft = Offset(insetX, insetY)
	val cardSize = Size(
		(size.width - insetX * 2).coerceAtLeast(1f),
		(size.height - insetY * 2).coerceAtLeast(1f)
	)
	val cardCorner = CornerRadius(8.dp.toPx(), 8.dp.toPx())

	when (texture) {
		AppTexture.FLAT -> {
			drawRoundRect(
				color = scheme.surfaceVariant,
				topLeft = cardTopLeft,
				size = cardSize,
				cornerRadius = cardCorner
			)
			drawPreviewBorder(flatBorderColor(palette), cardTopLeft, cardSize, cardCorner)
		}

		AppTexture.GLASS -> {
			// 以半透明 tint 让 wash 透出，并用极轻颗粒暗示磨砂；不使用白色斜向高光。
			drawRoundRect(
				color = glassTint(palette),
				topLeft = cardTopLeft,
				size = cardSize,
				cornerRadius = cardCorner
			)
			val grain = if (dark) {
				Color.White.copy(alpha = 0.10f)
			} else {
				Color.Black.copy(alpha = 0.07f)
			}
			for (i in 0 until 7) {
				val fx = 0.22f + ((i * 37) % 60) / 100f
				val fy = 0.28f + ((i * 53) % 44) / 100f
				drawCircle(
					color = grain,
					radius = 0.7.dp.toPx(),
					center = Offset(
						cardTopLeft.x + cardSize.width * fx,
						cardTopLeft.y + cardSize.height * fy
					)
				)
			}
			drawPreviewBorder(glassBorderColor(palette), cardTopLeft, cardSize, cardCorner)
		}

		AppTexture.MIST -> {
			// 两层极轻柔和投影，避免暗色白色高光/浮雕感。
			val shadowColor = Color.Black.copy(alpha = if (dark) 0.28f else 0.10f)
			drawRoundRect(
				color = shadowColor,
				topLeft = Offset(cardTopLeft.x, cardTopLeft.y + 2.dp.toPx()),
				size = cardSize,
				cornerRadius = cardCorner
			)
			drawRoundRect(
				color = shadowColor.copy(alpha = shadowColor.alpha * 0.6f),
				topLeft = Offset(cardTopLeft.x, cardTopLeft.y + 3.5.dp.toPx()),
				size = cardSize,
				cornerRadius = cardCorner
			)
			drawRoundRect(
				color = mistCardFill(palette),
				topLeft = cardTopLeft,
				size = cardSize,
				cornerRadius = cardCorner
			)
			// 轻微垂直明暗变化，限制在卡片范围内。
			drawRoundRect(
				brush = Brush.verticalGradient(
					colors = mistOverlay(palette),
					startY = cardTopLeft.y,
					endY = cardTopLeft.y + cardSize.height
				),
				topLeft = cardTopLeft,
				size = cardSize,
				cornerRadius = cardCorner
			)
			drawPreviewBorder(mistBorderColor(palette), cardTopLeft, cardSize, cardCorner)
		}
	}
}

private fun DrawScope.drawPreviewBorder(
	borderColor: Color,
	topLeft: Offset,
	size: Size,
	corner: CornerRadius
) {
	val strokePx = PreviewBorderWidth.toPx()
	val half = strokePx / 2f
	val innerCorner = (corner.x - half).coerceAtLeast(0f)
	drawRoundRect(
		color = borderColor,
		topLeft = Offset(topLeft.x + half, topLeft.y + half),
		size = Size(
			(size.width - strokePx).coerceAtLeast(0f),
			(size.height - strokePx).coerceAtLeast(0f)
		),
		cornerRadius = CornerRadius(innerCorner, innerCorner),
		style = Stroke(strokePx)
	)
}

/**
 * 统一弹窗容器：
 * - FLAT 保持 Material 默认；
 * - GLASS / MIST 使用基于当前配色的实色 tonal 容器（surfaceVariant），不混 primaryContainer，
 *   也不在独立 window 里强行做 Haze 模糊，保证文字对比与稳定。
 */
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
	if (texture == AppTexture.FLAT) {
		AlertDialog(
			onDismissRequest = onDismissRequest,
			confirmButton = confirmButton,
			modifier = modifier,
			dismissButton = dismissButton,
			title = title,
			text = text,
			properties = properties
		)
	} else {
		AlertDialog(
			onDismissRequest = onDismissRequest,
			confirmButton = confirmButton,
			modifier = modifier,
			dismissButton = dismissButton,
			title = title,
			text = text,
			shape = RoundedCornerShape(28.dp),
			containerColor = palette.colorScheme.surfaceVariant,
			tonalElevation = 0.dp,
			properties = properties
		)
	}
}
