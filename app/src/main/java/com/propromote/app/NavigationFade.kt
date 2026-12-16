package com.propromote.app

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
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
internal fun Modifier.statusBarBlur():Modifier {
    val content=rememberGraphicsLayer()
    val strip=rememberGraphicsLayer()
    val surface=MaterialTheme.colorScheme.surface
    val bars=WindowInsets.statusBars
    return drawWithContent {
        val top=bars.getTop(this)
        if(top==0 || size.isEmpty()) {
            drawContent()
            return@drawWithContent
        }
        content.record { this@drawWithContent.drawContent() }
        drawLayer(content)
        val height=minOf(size.height,top+8.dp.toPx())
        val radius=32.dp.toPx()
        strip.renderEffect=BlurEffect(radius,radius,TileMode.Clamp)
        strip.record(size=IntSize(size.width.toInt(),minOf(size.height,height+radius*2).toInt())) {
            drawLayer(content)
        }
        val rect=Rect(0f,0f,size.width,height)
        drawContext.canvas.saveLayer(rect,Paint())
        clipRect(bottom=height) {
            drawLayer(strip)
            drawRect(Brush.verticalGradient(0f to Color.Black,.73f to Color.Black,
                1f to Color.Transparent,endY=height),size=rect.size,blendMode=BlendMode.DstIn)
        }
        drawContext.canvas.restore()
        drawRect(Brush.verticalGradient(0f to surface.copy(alpha=.84f),.70f to surface.copy(alpha=.64f),
            1f to Color.Transparent,endY=height),size=rect.size)
    }
}
