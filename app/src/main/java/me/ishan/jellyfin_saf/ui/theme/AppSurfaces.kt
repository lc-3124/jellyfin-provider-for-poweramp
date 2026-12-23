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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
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

/** 浮雕（OpenCode Soft）：卡片用 tonal 填充，用左上高光 + 右下柔和阴影塑形。 */
private fun embossCardFill(palette: AppPalette): Color =
	palette.colorScheme.surfaceVariant

private fun embossAccentFill(palette: AppPalette): Color =
	lerp(palette.colorScheme.primaryContainer, embossCardFill(palette), 0.25f)

private fun embossLightShadow(palette: AppPalette): Color =
	if (palette.isDark) Color.White.copy(alpha = 0.10f) else Color.White.copy(alpha = 0.90f)

private fun embossDarkShadow(palette: AppPalette): Color =
	if (palette.isDark) Color.Black.copy(alpha = 0.70f) else Color.Black.copy(alpha = 0.24f)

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

/** 页面根部背景：纯净纯色、浮雕轻微上下渐变、纸感暖纸底 + 网点。 */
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

/** 用原生 shadowLayer 画一组软阴影并在最上层补卡片填充。 */
private fun DrawScope.drawSoftEmboss(
	fill: Color,
	cornerRadius: Dp,
	lightShadow: Color,
	darkShadow: Color,
	blurDark: Float = 16f,
	blurLight: Float = 10f
) {
	val cornerPx = cornerRadius.toPx()
	if (cornerPx <= 0f) return
	drawIntoCanvas { canvas ->
		val native = canvas.nativeCanvas
		val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
		fun layer(color: Color, dxDp: Float, dyDp: Float, blurDp: Float) {
			paint.color = fill.toArgb()
			paint.setShadowLayer(blurDp, dxDp, dyDp, color.toArgb())
			native.drawRoundRect(0f, 0f, size.width, size.height, cornerPx, cornerPx, paint)
		}
		layer(lightShadow, -3f, -3f, blurLight)
		layer(darkShadow, 5f, 5f, blurDark)
		paint.clearShadowLayer()
		paint.color = fill.toArgb()
		native.drawRoundRect(0f, 0f, size.width, size.height, cornerPx, cornerPx, paint)
	}
}

/** 浮雕的“凸起”：柔和配对阴影 + 很轻的左上高光/右下暗边，作为卡片与按钮的统一基底。 */
private fun DrawScope.drawRaisedEmboss(
	fill: Color,
	cornerRadius: Dp,
	palette: AppPalette
) {
	val dark = palette.isDark
	val scheme = palette.colorScheme
	drawSoftEmboss(
		fill = fill,
		cornerRadius = cornerRadius,
		lightShadow = embossLightShadow(palette),
		darkShadow = embossDarkShadow(palette)
	)
	val cornerPx = cornerRadius.toPx()
	drawRoundRect(
		brush = Brush.verticalGradient(
			listOf(
				Color.White.copy(alpha = if (dark) 0.07f else 0.18f),
				Color.Transparent,
				Color.Black.copy(alpha = if (dark) 0.12f else 0.04f)
			)
		),
		cornerRadius = CornerRadius(cornerPx, cornerPx)
	)
	val stroke = 1.2.dp.toPx()
	val half = stroke / 2f
	drawRoundRect(
		brush = Brush.linearGradient(
			listOf(
				Color.White.copy(alpha = if (dark) 0.26f else 0.90f),
				scheme.outline.copy(alpha = if (dark) 0.18f else 0.15f),
				Color.Black.copy(alpha = if (dark) 0.58f else 0.22f)
			)
		),
		topLeft = Offset(half, half),
		size = Size(
			(size.width - stroke).coerceAtLeast(0f),
			(size.height - stroke).coerceAtLeast(0f)
		),
		cornerRadius = CornerRadius((cornerPx - half).coerceAtLeast(0f), (cornerPx - half).coerceAtLeast(0f)),
		style = Stroke(stroke)
	)
}

/** 通用凸起表面（用于浮雕模式的选中项、按钮等）。 */
@Composable
fun Modifier.appRaisedSurface(
	fill: Color,
	cornerRadius: Dp = 14.dp,
	elevated: Boolean = true
): Modifier {
	val palette = LocalAppPalette.current
	val shape = RoundedCornerShape(cornerRadius)
	var result = this
	if (elevated) {
		result = result.shadow(
			elevation = if (palette.isDark) 3.dp else 5.dp,
			shape = shape,
			clip = false
		)
	}
	return result
		.clip(shape)
		.drawBehind { drawRaisedEmboss(fill, cornerRadius, palette) }
}

/**
 * 下沉凹槽（用于浮雕模式的音质选择轨道、输入框等）：
 * 内阴影左上暗、右下亮，填充比页面底色更深，像嵌在页面里。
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
		lerp(scheme.background, Color.Black, 0.34f)
	} else {
		lerp(scheme.background, Color.Black, 0.065f)
	}
	val darkInset = Color.Black.copy(alpha = if (dark) 0.58f else 0.22f)
	val lightInset = Color.White.copy(alpha = if (dark) 0.10f else 0.85f)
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
			// 内阴影：左上暗、右下亮
			drawRoundRect(
				brush = Brush.linearGradient(
					0f to darkInset,
					0.34f to Color.Transparent,
					0.68f to Color.Transparent,
					1f to lightInset,
					start = Offset.Zero,
					end = Offset(size.width, size.height)
				),
				cornerRadius = corner
			)
			val stroke = 1.4.dp.toPx()
			val half = stroke / 2f
			drawRoundRect(
				brush = Brush.linearGradient(
					listOf(darkInset, Color.Transparent, lightInset),
					start = Offset.Zero,
					end = Offset(size.width, size.height)
				),
				topLeft = Offset(half, half),
				size = Size(
					(size.width - stroke).coerceAtLeast(0f),
					(size.height - stroke).coerceAtLeast(0f)
				),
				cornerRadius = CornerRadius((cornerPx - half).coerceAtLeast(0f), (cornerPx - half).coerceAtLeast(0f)),
				style = Stroke(stroke)
			)
		}
}

/**
 * 卡片表面（三种质感差异明显）：
 * - 纯净：暖中性底上的实色圆角卡片 + 细描边，无投影；
 * - 浮雕：OpenCode Soft 风格——贴近底色的卡片 + 左上高光/右下柔和阴影（无描边）；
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
			this
				.shadow(
					elevation = if (dark) 5.dp else 7.dp,
					shape = shape,
					clip = false
				)
				.clip(shape)
				.drawBehind { drawRaisedEmboss(fill, corner, palette) }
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

/** 旧布局渐变连接卡的外层投影（浮雕=柔和投影，纸感=轻投影，纯净=无）。 */
@Composable
fun Modifier.appSurfaceShadow(cornerRadius: Dp = 24.dp): Modifier {
	val palette = LocalAppPalette.current
	val texture = LocalAppTexture.current
	if (texture == AppTexture.FLAT) return this
	val shape = RoundedCornerShape(mappedCorner(texture, cornerRadius))
	return when (texture) {
		AppTexture.EMBOSS -> shadow(
			elevation = if (palette.isDark) 6.dp else 8.dp,
			shape = shape,
			clip = false
		)
		AppTexture.PAPER -> if (palette.isDark) this else shadow(
			elevation = 3.dp,
			shape = shape,
			clip = false
		)
		else -> this
	}
}

/** 旧布局渐变连接卡的内层描边（浮雕=细高光边，纸感=墨色粗边，纯净=无）。 */
@Composable
fun Modifier.appStatusSurface(cornerRadius: Dp = 24.dp): Modifier {
	val palette = LocalAppPalette.current
	val texture = LocalAppTexture.current
	if (texture == AppTexture.FLAT) return this
	val shape = RoundedCornerShape(mappedCorner(texture, cornerRadius))
	return when (texture) {
		AppTexture.EMBOSS -> border(
			1.dp,
			Color.White.copy(alpha = if (palette.isDark) 0.18f else 0.45f),
			shape
		)
		AppTexture.PAPER -> border(
			1.6.dp,
			paperInk(palette).copy(alpha = if (palette.isDark) 0.62f else 0.84f),
			shape
		)
		else -> this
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
		AppTexture.EMBOSS -> drawRoundRect(
			brush = Brush.verticalGradient(
				colors = listOf(
					lerp(scheme.background, scheme.surfaceVariant, if (dark) 0.22f else 0.45f),
					scheme.background
				),
				startY = 0f,
				endY = size.height
			),
			cornerRadius = outerCorner
		)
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
			drawIntoCanvas { canvas ->
				val native = canvas.nativeCanvas
				val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
				val fill = embossCardFill(palette)
				fun layer(color: Color, dx: Float, dy: Float, blur: Float) {
					paint.color = fill.toArgb()
					paint.setShadowLayer(blur, dx, dy, color.toArgb())
					native.drawRoundRect(
						cardTopLeft.x, cardTopLeft.y,
						cardTopLeft.x + cardW, cardTopLeft.y + cardH,
						cardCorner.x, cardCorner.y, paint
					)
				}
				layer(embossLightShadow(palette), -1.5f, -1.5f, 4f)
				layer(embossDarkShadow(palette), 2.5f, 2.5f, 6f)
				paint.clearShadowLayer()
				paint.color = fill.toArgb()
				native.drawRoundRect(
					cardTopLeft.x, cardTopLeft.y,
					cardTopLeft.x + cardW, cardTopLeft.y + cardH,
					cardCorner.x, cardCorner.y, paint
				)
			}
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

/** 统一弹窗容器：纯净用调色板 tonal 默认；浮雕用同底色 tonal + 柔和阴影；纸感用纸卡 + 墨边。 */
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
