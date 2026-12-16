package com.propromote.app

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.unit.*
import androidx.compose.material3.MaterialTheme

@Composable
internal fun Modifier.navigationFade(enabled:Boolean):Modifier {
    val content=rememberGraphicsLayer()
    val strip=rememberGraphicsLayer()
    val surface=MaterialTheme.colorScheme.surface
    if(!enabled) return this
    return drawWithContent {
        if(size.isEmpty()) return@drawWithContent
        content.record { this@drawWithContent.drawContent() }
        drawLayer(content)
        val height=minOf(size.height.toInt(),144.dp.roundToPx())
        val y=size.height-height
        val radius=22.dp.toPx()
        strip.renderEffect=BlurEffect(radius,radius,TileMode.Clamp)
        strip.record(size=IntSize(size.width.toInt(),height)) {
            translate(top=-y) { drawLayer(content) }
        }
        translate(top=y) {
            val rect=Rect(0f,0f,size.width,height.toFloat())
            drawContext.canvas.saveLayer(rect,Paint())
            drawLayer(strip)
            drawRect(Brush.verticalGradient(0f to Color.Transparent,.21f to Color.Transparent,
                .58f to Color.Black.copy(alpha=.72f),1f to Color.Black,endY=rect.height),
                size=rect.size,blendMode=BlendMode.DstIn)
            drawContext.canvas.restore()
            drawRect(Brush.verticalGradient(0f to Color.Transparent,.55f to Color.Transparent,
                1f to surface.copy(alpha=.48f),endY=rect.height),size=rect.size)
        }
    }
}
