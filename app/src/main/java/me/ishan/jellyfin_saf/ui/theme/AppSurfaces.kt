// SPDX-License-Identifier: GPL-3.0-only

package me.ishan.jellyfin_saf.ui.theme

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.shadow.Shadow as ComposeShadow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties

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

private fun paperAccentFill(palette: AppPalette): Color =
	lerp(palette.colorScheme.primaryContainer, paperCardFill(palette), 0.35f)

private fun paperInk(palette: AppPalette): Color =
	if (palette.isDark) Color(0xFFE9E4D8) else Color(0xFF1D1B17)

private fun paperShadow(palette: AppPalette): Color =
	if (palette.isDark) Color.Black.copy(alpha = 0.72f) else Color(0xFF1D1B17).copy(alpha = 0.30f)

// ---------------------------------------------------------------------------
// 浮雕 Embossed = OpenCode Mobile 的 Soft 风格
//
// 规则（对应 SoftSpec）：默认没有描边；凸起 = 底色（暗色加 5% 白）+ 左上浅阴影 + 右下深阴影；
// 下沉 = 更深的底色 + 内圈渐变阴影（左上暗 → 透明 → 右下亮）。
// ---------------------------------------------------------------------------

private const val SOFT_LIFT_DARK = 0.055f

private fun softRaisedFill(palette: AppPalette): Color {
	val scheme = palette.colorScheme
	return if (palette.isDark) {
		lerp(scheme.background, Color.White, SOFT_LIFT_DARK)
	} else {
		scheme.background
	}
}

private fun embossCardFill(palette: AppPalette): Color = softRaisedFill(palette)

private fun embossAccentFill(palette: AppPalette): Color =
	lerp(palette.colorScheme.primaryContainer, softRaisedFill(palette), 0.15f)

private fun softLightShadow(palette: AppPalette, onColor: Boolean = false): Color =
	if (palette.isDark) {
		Color.White.copy(alpha = if (onColor) 0.045f else 0.06f)
	} else {
		Color.White.copy(alpha = 0.50f)
	}

private fun softDarkShadow(palette: AppPalette): Color =
	if (palette.isDark) {
		Color.Black.copy(alpha = 0.62f)
	} else {
		palette.colorScheme.onSurface.copy(alpha = 0.22f)
	}

/**
 * 浮雕模式的配色派生：
 * - 次要操作键帽（如“退出登录”）：比页面底色更饱和的对应色（蓝色系→紫红，绿色系→砖红/暖陶）；
 * - 音质选中键帽：比底色稍饱和的亮灰（带一点当前色系的色偏）。
 */
fun embossSecondaryFill(palette: AppPalette): Color = when (palette) {
	AppPalette.DARK_BLUE -> Color(0xFF7A47B3)
	AppPalette.DARK_GREEN -> Color(0xFF2A7D5B)
	AppPalette.LIGHT_BLUE -> Color(0xFFB4BEF2)
	AppPalette.LIGHT_GREEN -> Color(0xFFA6D9BB)
}

fun embossSelectionFill(palette: AppPalette): Color = when (palette) {
	AppPalette.DARK_BLUE -> Color(0xFFAEB2C4)
	AppPalette.DARK_GREEN -> Color(0xFFB4BFAD)
	AppPalette.LIGHT_BLUE -> Color(0xFFAEB2C0)
	AppPalette.LIGHT_GREEN -> Color(0xFFAEBBA5)
}

fun embossSelectionContent(palette: AppPalette): Color =
	if (palette.isDark) Color(0xFF15161C) else Color(0xFF191B18)

/** 纸感/浮雕/实色的统一圆角：纸感更方，其他保持原圆角。 */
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

/** 页面根部背景：纯净纯色、浮雕纯色、纸感暖纸底 + 网点。 */
@Composable
fun AppBackdrop(modifier: Modifier = Modifier) {
	val palette = LocalAppPalette.current
	val texture = LocalAppTexture.current
	val backdrop = remember(palette, texture) {
		Modifier.drawBehind { drawAppBackdrop(palette, texture) }
	}
	Box(modifier = modifier.then(backdrop))
}

private fun DrawScope.drawAppBackdrop(palette: AppPalette, texture: AppTexture) {
	val scheme = palette.colorScheme
	val dark = palette.isDark
	when (texture) {
		AppTexture.FLAT -> drawRect(scheme.background)

		AppTexture.EMBOSS -> drawRect(scheme.background)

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

/** OpenCode Soft 的凸起：左上浅阴影 (-d,-d) + 右下深阴影 (+d,+d)，真实高斯模糊，无光晕、无描边。 */
private fun Modifier.softRaised(
	palette: AppPalette,
	shape: Shape,
	fill: Color,
	cornerRadius: Dp,
	large: Boolean,
	onColor: Boolean = false
): Modifier {
	val distance = if (large) 4.dp else 2.5.dp
	val blur = if (large) 12.dp else 7.dp
	val light = softLightShadow(palette, onColor)
	val dark = softDarkShadow(palette)
	val isDark = palette.isDark
	return this
		.dropShadow(
			shape = shape,
			shadow = ComposeShadow(
				radius = blur,
				spread = 0.dp,
				offset = DpOffset(-distance, -distance),
				color = light
			)
		)
		.dropShadow(
			shape = shape,
			shadow = ComposeShadow(
				radius = blur,
				spread = 0.dp,
				offset = DpOffset(distance, distance),
				color = dark
			)
		)
		.drawBehind {
			val px = cornerRadius.toPx()
			val corner = CornerRadius(px, px)
			// 无描边的轻微曲面明暗：左上略亮、右下略暗，让凸起更像从底面鼓起。
			val top = lerp(fill, Color.White, if (isDark) 0.035f else 0.12f)
			val bottom = lerp(fill, Color.Black, if (isDark) 0.03f else 0.02f)
			drawRoundRect(
				brush = Brush.linearGradient(
					colors = listOf(top, fill, bottom),
					start = Offset.Zero,
					end = Offset(size.width, size.height)
				),
				cornerRadius = corner
			)
		}
}

/** 通用凸起表面（用于浮雕模式的选中项、按钮等）：填色 + 一对 Soft 阴影。 */
@Composable
fun Modifier.appRaisedSurface(
	fill: Color,
	cornerRadius: Dp = 14.dp,
	elevated: Boolean = true
): Modifier {
	val palette = LocalAppPalette.current
	val shape = RoundedCornerShape(cornerRadius)
	return this
		.then(softRaised(palette, shape, fill, cornerRadius = cornerRadius, large = false))
		.clip(shape)
}

/**
 * 下沉凹槽（用于浮雕模式的音质选择轨道、输入框等）：
 * 填充变深，内圈用左上暗 → 透明 → 右下亮的渐变阴影压出凹陷，无外发光、无描边。
 */
@Composable
fun Modifier.appWellSurface(
	cornerRadius: Dp = 18.dp,
	fillColor: Color? = null,
	fillBrush: Brush? = null
): Modifier {
	val palette = LocalAppPalette.current
	val scheme = palette.colorScheme
	val dark = palette.isDark
	val shape = RoundedCornerShape(cornerRadius)
	val wellFill = fillColor ?: if (dark) {
		lerp(scheme.background, Color.Black, 0.16f)
	} else {
		lerp(scheme.background, Color.Black, 0.025f)
	}
	val insetDark = if (dark) Color.Black.copy(alpha = 0.55f)
	else scheme.onSurface.copy(alpha = 0.18f)
	val insetLight = if (dark) Color.White.copy(alpha = 0.05f)
	else Color.White.copy(alpha = 0.38f)
	return this
		.clip(shape)
		.drawBehind {
			val cornerPx = cornerRadius.toPx()
			val corner = CornerRadius(cornerPx, cornerPx)
			if (fillBrush != null) {
				drawRoundRect(brush = fillBrush, cornerRadius = corner)
			} else {
				drawRoundRect(color = wellFill, cornerRadius = corner)
			}
			// SoftSpec 按下态：内圈渐变阴影（左上深 → 透明 → 右下浅），宽度 distance（2.5dp）
			val stroke = 2.dp.toPx()
			val half = stroke / 2f
			drawRoundRect(
				brush = Brush.linearGradient(
					listOf(insetDark, Color.Transparent, insetLight),
					start = Offset.Zero,
					end = Offset(size.width, size.height)
				),
				topLeft = Offset(half, half),
				size = Size(
					(size.width - stroke).coerceAtLeast(0f),
					(size.height - stroke).coerceAtLeast(0f)
				),
				cornerRadius = CornerRadius(
					(cornerPx - half).coerceAtLeast(0f),
					(cornerPx - half).coerceAtLeast(0f)
				),
				style = Stroke(stroke)
			)
		}
}

/**
 * 卡片表面（三种质感差异明显）：
 * - 纯净：暖中性底上的实色圆角卡片 + 细描边，无投影；
 * - 浮雕：OpenCode Soft——无描边，左上浅阴影 + 右下深阴影，像从页面里浮起来；
 * - 纸感：小圆角、深墨色粗描边、实心硬阴影偏移、暖纸底色。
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

		AppTexture.EMBOSS -> {
			val fill = fillOverride ?: if (accent) embossAccentFill(palette) else embossCardFill(palette)
			softRaised(palette, shape, fill, cornerRadius = corner, large = true).clip(shape)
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

/** 旧布局渐变连接卡的外层投影：纯净=无，浮雕=无（连接卡本身是下沉井），纸感=浅色轻投影。 */
@Composable
fun Modifier.appSurfaceShadow(cornerRadius: Dp = 24.dp): Modifier {
	val palette = LocalAppPalette.current
	val texture = LocalAppTexture.current
	if (texture != AppTexture.PAPER) return this
	val shape = RoundedCornerShape(mappedCorner(texture, cornerRadius))
	return if (palette.isDark) this else shadow(elevation = 3.dp, shape = shape, clip = false)
}

/** 旧布局渐变连接卡的内层描边：纯净/浮雕=无，纸感=墨色粗边。 */
@Composable
fun Modifier.appStatusSurface(cornerRadius: Dp = 24.dp): Modifier {
	val palette = LocalAppPalette.current
	val texture = LocalAppTexture.current
	if (texture != AppTexture.PAPER) return this
	val shape = RoundedCornerShape(mappedCorner(texture, cornerRadius))
	return border(
		1.6.dp,
		paperInk(palette).copy(alpha = if (palette.isDark) 0.62f else 0.84f),
		shape
	)
}

/** 质感小预览：三种质感的卡片差别。 */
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
		AppTexture.EMBOSS -> drawRoundRect(color = scheme.background, cornerRadius = outerCorner)
		AppTexture.PAPER -> drawRoundRect(color = paperGround(palette), cornerRadius = outerCorner)
	}

	val insetX = size.width * 0.15f
	val insetY = size.height * 0.20f
	val cardW = (size.width - insetX * 2).coerceAtLeast(1f)
	val cardH = (size.height - insetY * 2).coerceAtLeast(1f)
	val cardTopLeft = Offset(insetX, insetY)
	val cardCornerDp = if (texture == AppTexture.PAPER) 4.dp else 9.dp
	val cardCorner = CornerRadius(cardCornerDp.toPx(), cardCornerDp.toPx())

	when (texture) {
		AppTexture.PAPER -> {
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
		}
		AppTexture.EMBOSS -> {
			val fill = embossCardFill(palette)
			// 预览里用柔和的偏移色块近似左上浅影 + 右下深影
			drawRoundRect(
				color = softLightShadow(palette),
				topLeft = Offset(cardTopLeft.x - 1.5.dp.toPx(), cardTopLeft.y - 1.5.dp.toPx()),
				size = Size(cardW, cardH),
				cornerRadius = cardCorner
			)
			drawRoundRect(
				color = softDarkShadow(palette),
				topLeft = Offset(cardTopLeft.x + 2.5.dp.toPx(), cardTopLeft.y + 2.5.dp.toPx()),
				size = Size(cardW, cardH),
				cornerRadius = cardCorner
			)
			drawRoundRect(color = fill, topLeft = cardTopLeft, size = Size(cardW, cardH), cornerRadius = cardCorner)
		}
		AppTexture.FLAT -> {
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
}

/** 统一弹窗容器：纯净用调色板 tonal 默认；浮雕用 Soft 填充；纸感用纸卡 + 墨边。 */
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

		AppTexture.EMBOSS -> {
			val shape = RoundedCornerShape(24.dp)
			AlertDialog(
				onDismissRequest = onDismissRequest,
				confirmButton = confirmButton,
				modifier = modifier,
				dismissButton = dismissButton,
				title = title,
				text = text,
				shape = shape,
				containerColor = embossCardFill(palette),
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
