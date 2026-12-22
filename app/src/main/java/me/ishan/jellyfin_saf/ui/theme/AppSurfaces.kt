// SPDX-License-Identifier: GPL-3.0-only

package me.ishan.jellyfin_saf.ui.theme

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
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

/** 一种质感在卡片/弹窗上需要的颜色与描边参数，由调色板 + 质感计算得出。 */
private data class AppSurfaceTokens(
	val cardFill: Color,
	val borderColors: List<Color>,
	val borderWidth: Dp,
	val hairlineColor: Color?,
	val glassSheenColors: List<Color>,
	val embossOverlayColors: List<Color>,
	val shadowElevation: Dp,
	val dialogFill: Color?
)

private fun appSurfaceTokens(palette: AppPalette, texture: AppTexture): AppSurfaceTokens {
	val scheme = palette.colorScheme
	val dark = palette.isDark
	return when (texture) {
		AppTexture.FLAT -> AppSurfaceTokens(
			cardFill = scheme.surfaceVariant,
			borderColors = listOf(scheme.outline.copy(alpha = 0.18f)),
			borderWidth = 1.dp,
			hairlineColor = null,
			glassSheenColors = emptyList(),
			embossOverlayColors = emptyList(),
			shadowElevation = 0.dp,
			dialogFill = null
		)
		
		AppTexture.GLASS -> AppSurfaceTokens(
			cardFill = scheme.surfaceVariant.copy(alpha = if (dark) 0.72f else 0.74f),
			borderColors = if (dark) {
				listOf(
					Color.White.copy(alpha = 0.62f),
					palette.gradient[0].copy(alpha = 0.55f),
					Color.White.copy(alpha = 0.22f)
				)
			} else {
				listOf(
					Color.White.copy(alpha = 0.95f),
					palette.gradient[0].copy(alpha = 0.50f),
					Color.White.copy(alpha = 0.55f)
				)
			},
			borderWidth = 1.25.dp,
			hairlineColor = scheme.outline.copy(alpha = if (dark) 0.22f else 0.20f),
			glassSheenColors = if (dark) {
				listOf(
					Color.White.copy(alpha = 0.16f),
					Color.White.copy(alpha = 0.04f),
					Color.Transparent
				)
			} else {
				listOf(
					Color.White.copy(alpha = 0.45f),
					Color.White.copy(alpha = 0.09f),
					Color.Transparent
				)
			},
			embossOverlayColors = emptyList(),
			shadowElevation = 1.dp,
			dialogFill = lerp(scheme.surfaceVariant, scheme.primaryContainer, 0.28f)
		)
		
		AppTexture.EMBOSS -> AppSurfaceTokens(
			cardFill = lerp(
				scheme.surfaceVariant,
				scheme.background,
				if (dark) 0.18f else 0.40f
			),
			borderColors = if (dark) {
				listOf(
					Color.White.copy(alpha = 0.55f),
					Color.White.copy(alpha = 0.05f),
					Color.Black.copy(alpha = 0.85f)
				)
			} else {
				listOf(
					Color.White.copy(alpha = 1f),
					Color.White.copy(alpha = 0.15f),
					Color.Black.copy(alpha = 0.24f)
				)
			},
			borderWidth = 1.25.dp,
			hairlineColor = null,
			glassSheenColors = emptyList(),
			embossOverlayColors = if (dark) {
				listOf(
					Color.White.copy(alpha = 0.06f),
					Color.Transparent,
					Color.Black.copy(alpha = 0.22f)
				)
			} else {
				listOf(
					Color.White.copy(alpha = 0.35f),
					Color.Transparent,
					Color.Black.copy(alpha = 0.06f)
				)
			},
			shadowElevation = if (dark) 2.dp else 6.dp,
			dialogFill = lerp(
				scheme.surfaceVariant,
				scheme.background,
				if (dark) 0.25f else 0.30f
			)
		)
	}
}

/** 页面根部背景：FLAT 纯色、GLASS 柔光色斑、EMBOSS 细腻渐变。 */
@Composable
fun AppBackdrop(
	modifier: Modifier = Modifier,
	content: @Composable BoxScope.() -> Unit
) {
	val palette = LocalAppPalette.current
	val texture = LocalAppTexture.current
	val backdrop = remember(palette, texture) {
		Modifier.drawBehind { drawAppBackdrop(palette, texture) }
	}
	Box(modifier = modifier.then(backdrop), content = content)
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
				center = Offset(size.width * 0.10f, size.height * 0.10f),
				radius = maxDim * 0.55f,
				color = palette.gradient[0],
				alpha = if (dark) 0.42f else 0.28f
			)
			drawGlow(
				center = Offset(size.width * 0.98f, size.height * 0.30f),
				radius = maxDim * 0.50f,
				color = palette.gradient[1],
				alpha = if (dark) 0.36f else 0.24f
			)
			drawGlow(
				center = Offset(size.width * 0.12f, size.height * 0.94f),
				radius = maxDim * 0.55f,
				color = scheme.primary,
				alpha = if (dark) 0.20f else 0.16f
			)
		}
		
		AppTexture.EMBOSS -> {
			val base = scheme.background
			val top = lerp(base, Color.White, if (dark) 0.04f else 0.45f)
			val bottom = lerp(base, Color.Black, if (dark) 0.20f else 0.05f)
			drawRect(
				Brush.linearGradient(
					colors = listOf(top, base, bottom),
					start = Offset.Zero,
					end = Offset(size.width, size.height)
				)
			)
			drawGlow(
				center = Offset.Zero,
				radius = maxOf(size.width, size.height) * 0.85f,
				color = Color.White,
				alpha = if (dark) 0.03f else 0.22f
			)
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

private fun DrawScope.drawCardSurface(
	tokens: AppSurfaceTokens,
	texture: AppTexture,
	fill: Color,
	cornerRadius: Dp
) {
	val corner = CornerRadius(cornerRadius.toPx(), cornerRadius.toPx())
	drawRoundRect(color = fill, cornerRadius = corner)
	if (texture == AppTexture.GLASS && tokens.glassSheenColors.isNotEmpty()) {
		drawRoundRect(
			brush = Brush.linearGradient(
				colors = tokens.glassSheenColors,
				start = Offset.Zero,
				end = Offset(size.width, size.height)
			),
			cornerRadius = corner
		)
	} else if (texture == AppTexture.EMBOSS && tokens.embossOverlayColors.isNotEmpty()) {
		drawRoundRect(
			brush = Brush.verticalGradient(colors = tokens.embossOverlayColors),
			cornerRadius = corner
		)
	}
	drawRoundedBorder(
		borderColors = tokens.borderColors,
		borderWidth = tokens.borderWidth,
		cornerRadius = cornerRadius,
		hairlineColor = tokens.hairlineColor
	)
}

private fun DrawScope.drawRoundedBorder(
	borderColors: List<Color>,
	borderWidth: Dp,
	cornerRadius: Dp,
	hairlineColor: Color? = null
) {
	if (borderColors.isEmpty()) return
	val strokePx = borderWidth.toPx()
	if (strokePx <= 0f) return
	val half = strokePx / 2f
	val topLeft = Offset(half, half)
	val innerSize = Size(
		(size.width - strokePx).coerceAtLeast(0f),
		(size.height - strokePx).coerceAtLeast(0f)
	)
	val corner = cornerRadius.toPx()
	val innerCorner = CornerRadius(
		(corner - half).coerceAtLeast(0f),
		(corner - half).coerceAtLeast(0f)
	)
	hairlineColor?.let { hairline ->
		drawRoundRect(
			color = hairline,
			topLeft = topLeft,
			size = innerSize,
			cornerRadius = innerCorner,
			style = Stroke(strokePx)
		)
	}
	if (borderColors.size > 1) {
		drawRoundRect(
			brush = Brush.linearGradient(
				colors = borderColors,
				start = Offset.Zero,
				end = Offset(size.width, size.height)
			),
			topLeft = topLeft,
			size = innerSize,
			cornerRadius = innerCorner,
			style = Stroke(strokePx)
		)
	} else {
		drawRoundRect(
			color = borderColors.first(),
			topLeft = topLeft,
			size = innerSize,
			cornerRadius = innerCorner,
			style = Stroke(strokePx)
		)
	}
}

/** 卡片表面：按当前配色与质感绘制填充、描边、高光/浮雕与投影。 */
@Composable
fun Modifier.appCardSurface(
	cornerRadius: Dp = 16.dp,
	accent: Boolean = false,
	fillOverride: Color? = null
): Modifier {
	val palette = LocalAppPalette.current
	val texture = LocalAppTexture.current
	val tokens = remember(palette, texture) { appSurfaceTokens(palette, texture) }
	val shape = remember(cornerRadius) { RoundedCornerShape(cornerRadius) }
	val scheme = palette.colorScheme
	val baseFill = fillOverride ?: if (accent) scheme.primaryContainer else tokens.cardFill
	val fill = if (texture == AppTexture.GLASS && (accent || fillOverride != null)) {
		baseFill.copy(alpha = 0.82f)
	} else {
		baseFill
	}
	var result = this
	if (tokens.shadowElevation > 0.dp) {
		result = result.shadow(elevation = tokens.shadowElevation, shape = shape, clip = false)
	}
	return result
		.clip(shape)
		.drawBehind { drawCardSurface(tokens, texture, fill, cornerRadius) }
}

/** 连接状态渐变卡的外层投影（EMBOSS 轻投影）。 */
@Composable
fun Modifier.appSurfaceShadow(cornerRadius: Dp = 24.dp): Modifier {
	val palette = LocalAppPalette.current
	val texture = LocalAppTexture.current
	if (texture != AppTexture.EMBOSS) return this
	val tokens = remember(palette, texture) { appSurfaceTokens(palette, texture) }
	val shape = remember(cornerRadius) { RoundedCornerShape(cornerRadius) }
	return if (tokens.shadowElevation > 0.dp) {
		shadow(elevation = tokens.shadowElevation, shape = shape, clip = false)
	} else {
		this
	}
}

/** 连接状态渐变卡的内层质感叠加：GLASS 斜向高光 + 亮边，EMBOSS 半透明高光/阴影 + 渐变描边。 */
@Composable
fun Modifier.appStatusSurface(cornerRadius: Dp = 24.dp): Modifier {
	val palette = LocalAppPalette.current
	val texture = LocalAppTexture.current
	if (texture == AppTexture.FLAT) return this
	val dark = palette.isDark
	return drawBehind {
		val corner = CornerRadius(cornerRadius.toPx(), cornerRadius.toPx())
		val borderColors: List<Color>
		val borderWidth: Dp
		when (texture) {
			AppTexture.GLASS -> {
				drawRoundRect(
					brush = Brush.linearGradient(
						colors = if (dark) {
							listOf(
								Color.White.copy(alpha = 0.14f),
								Color.White.copy(alpha = 0.03f),
								Color.Transparent
							)
						} else {
							listOf(
								Color.White.copy(alpha = 0.12f),
								Color.White.copy(alpha = 0.03f),
								Color.Transparent
							)
						},
						start = Offset.Zero,
						end = Offset(size.width, size.height)
					),
					cornerRadius = corner
				)
				borderColors = if (dark) {
					listOf(
						Color.White.copy(alpha = 0.78f),
						palette.gradient[0].copy(alpha = 0.35f),
						Color.White.copy(alpha = 0.32f)
					)
				} else {
					listOf(
						Color.White.copy(alpha = 0.90f),
						Color.White.copy(alpha = 0.42f),
						Color.White.copy(alpha = 0.55f)
					)
				}
				borderWidth = 1.5.dp
			}
			
			AppTexture.EMBOSS -> {
				drawRoundRect(
					brush = Brush.verticalGradient(
						colors = if (dark) {
							listOf(
								Color.White.copy(alpha = 0.08f),
								Color.Transparent,
								Color.Black.copy(alpha = 0.24f)
							)
						} else {
							listOf(
								Color.White.copy(alpha = 0.07f),
								Color.Transparent,
								Color.Black.copy(alpha = 0.20f)
							)
						}
					),
					cornerRadius = corner
				)
				borderColors = if (dark) {
					listOf(
						Color.White.copy(alpha = 0.55f),
						Color.White.copy(alpha = 0.08f),
						Color.Black.copy(alpha = 0.70f)
					)
				} else {
					listOf(
						Color.White.copy(alpha = 0.75f),
						Color.White.copy(alpha = 0.15f),
						Color.Black.copy(alpha = 0.35f)
					)
				}
				borderWidth = 1.5.dp
			}
			
			AppTexture.FLAT -> {
				borderColors = emptyList()
				borderWidth = 0.dp
			}
		}
		drawRoundedBorder(
			borderColors = borderColors,
			borderWidth = borderWidth,
			cornerRadius = cornerRadius
		)
	}
}

/** 关于弹窗里的质感小预览：在当前配色下直观显示 FLAT / GLASS / EMBOSS 的表面区别。 */
@Composable
fun AppTexturePreview(
	palette: AppPalette,
	texture: AppTexture,
	selected: Boolean,
	modifier: Modifier = Modifier
) {
	val scheme = palette.colorScheme
	val tokens = remember(palette, texture) { appSurfaceTokens(palette, texture) }
	val shape = RoundedCornerShape(12.dp)
	Box(
		modifier = modifier
			.clip(shape)
			.drawBehind { drawTexturePreview(palette, texture, tokens) }
			.border(
				width = if (selected) 2.dp else 1.dp,
				color = if (selected) scheme.primary else scheme.outline.copy(alpha = 0.35f),
				shape = shape
			)
	)
}

private fun DrawScope.drawTexturePreview(
	palette: AppPalette,
	texture: AppTexture,
	tokens: AppSurfaceTokens
) {
	val scheme = palette.colorScheme
	val dark = palette.isDark
	val outerCorner = CornerRadius(12.dp.toPx(), 12.dp.toPx())
	when (texture) {
		AppTexture.FLAT -> drawRoundRect(color = scheme.background, cornerRadius = outerCorner)
		
		AppTexture.GLASS -> drawRoundRect(
			brush = Brush.linearGradient(
				colors = listOf(
					lerp(scheme.background, palette.gradient[0], if (dark) 0.28f else 0.20f),
					lerp(scheme.background, palette.gradient[1], if (dark) 0.22f else 0.16f)
				),
				start = Offset.Zero,
				end = Offset(size.width, size.height)
			),
			cornerRadius = outerCorner
		)
		
		AppTexture.EMBOSS -> drawRoundRect(
			brush = Brush.linearGradient(
				colors = listOf(
					lerp(scheme.background, Color.White, if (dark) 0.05f else 0.45f),
					lerp(scheme.background, Color.Black, if (dark) 0.20f else 0.05f)
				),
				start = Offset.Zero,
				end = Offset(size.width, size.height)
			),
			cornerRadius = outerCorner
		)
	}
	
	val insetX = size.width * 0.15f
	val insetY = size.height * 0.20f
	val cardTopLeft = Offset(insetX, insetY)
	val cardSize = Size(
		(size.width - insetX * 2).coerceAtLeast(1f),
		(size.height - insetY * 2).coerceAtLeast(1f)
	)
	val cardCorner = CornerRadius(8.dp.toPx(), 8.dp.toPx())
	if (texture == AppTexture.EMBOSS) {
		drawRoundRect(
			color = Color.Black.copy(alpha = if (dark) 0.45f else 0.18f),
			topLeft = Offset(cardTopLeft.x + 1.5.dp.toPx(), cardTopLeft.y + 2.dp.toPx()),
			size = cardSize,
			cornerRadius = cardCorner
		)
	}
	drawRoundRect(
		color = tokens.cardFill,
		topLeft = cardTopLeft,
		size = cardSize,
		cornerRadius = cardCorner
	)
	if (texture == AppTexture.GLASS && tokens.glassSheenColors.isNotEmpty()) {
		drawRoundRect(
			brush = Brush.linearGradient(
				colors = tokens.glassSheenColors,
				start = cardTopLeft,
				end = Offset(
					cardTopLeft.x + cardSize.width,
					cardTopLeft.y + cardSize.height
				)
			),
			topLeft = cardTopLeft,
			size = cardSize,
			cornerRadius = cardCorner
		)
	} else if (texture == AppTexture.EMBOSS && tokens.embossOverlayColors.isNotEmpty()) {
		drawRoundRect(
			brush = Brush.verticalGradient(
				colors = tokens.embossOverlayColors,
				startY = cardTopLeft.y,
				endY = cardTopLeft.y + cardSize.height
			),
			topLeft = cardTopLeft,
			size = cardSize,
			cornerRadius = cardCorner
		)
	}
	val strokePx = if (texture == AppTexture.FLAT) 1.dp.toPx() else 1.5.dp.toPx()
	val half = strokePx / 2f
	val borderTopLeft = Offset(cardTopLeft.x + half, cardTopLeft.y + half)
	val borderSize = Size(
		(cardSize.width - strokePx).coerceAtLeast(0f),
		(cardSize.height - strokePx).coerceAtLeast(0f)
	)
	val borderCorner = CornerRadius(
		(cardCorner.x - half).coerceAtLeast(0f),
		(cardCorner.y - half).coerceAtLeast(0f)
	)
	if (tokens.borderColors.size > 1) {
		drawRoundRect(
			brush = Brush.linearGradient(
				colors = tokens.borderColors,
				start = borderTopLeft,
				end = Offset(
					borderTopLeft.x + borderSize.width,
					borderTopLeft.y + borderSize.height
				)
			),
			topLeft = borderTopLeft,
			size = borderSize,
			cornerRadius = borderCorner,
			style = Stroke(strokePx)
		)
	} else if (tokens.borderColors.isNotEmpty()) {
		drawRoundRect(
			color = tokens.borderColors.first(),
			topLeft = borderTopLeft,
			size = borderSize,
			cornerRadius = borderCorner,
			style = Stroke(strokePx)
		)
	}
}

/** 统一弹窗容器：FLAT 保持原有 Material 默认，GLASS/EMBOSS 使用与质感匹配的容器色。 */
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
		val tokens = remember(palette, texture) { appSurfaceTokens(palette, texture) }
		AlertDialog(
			onDismissRequest = onDismissRequest,
			confirmButton = confirmButton,
			modifier = modifier,
			dismissButton = dismissButton,
			title = title,
			text = text,
			shape = RoundedCornerShape(28.dp),
			containerColor = tokens.dialogFill ?: palette.colorScheme.surfaceVariant,
			tonalElevation = 0.dp,
			properties = properties
		)
	}
}
