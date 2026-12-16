package com.propromote.app

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.compose.ui.zIndex
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.isActive
import kotlin.math.*

internal fun orderedProjects(items:List<Project>,from:Int,to:Int):List<Project> =
    if(from==to) items else items.toMutableList().apply { add(to,removeAt(from)) }

@Composable
internal fun HomeGrid(items:List<Project>,list:LazyListState,open:(Project)->Unit,
                      reorder:(List<Project>)->Unit,record:(Project,()->Unit)->Unit) {
    if(items.isEmpty()) return
    val density=LocalDensity.current
    val haptic=LocalHapticFeedback.current
    val colors=MaterialTheme.colorScheme
    val lang=LocalLanguage.current
    val rowHeight=with(density) {
        46.dp+maxOf(48.dp,MaterialTheme.typography.headlineMedium.lineHeight.toDp())+
            MaterialTheme.typography.titleMedium.lineHeight.toDp()
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val width=(maxWidth-12.dp)/2
        val dx=with(density) { (width+12.dp).toPx() }
        val dy=with(density) { (rowHeight+16.dp).toPx() }
        fun cell(i:Int)=Offset(i%2*dx,i/2*dy)
        var order by remember(items) { mutableStateOf(items) }
        var moving by remember(items) { mutableStateOf<Long?>(null) }
        var point by remember(items) { mutableStateOf(Offset.Zero) }
        var origin by remember(items) { mutableStateOf(Offset.Zero) }
        val commit by rememberUpdatedState(reorder)
        fun move(delta:Offset) {
            val from=order.indexOfFirst { it.id==moving }
            if(from<0) return
            point+=delta
            val pos=point-origin
            val column=(pos.x/dx).roundToInt().coerceIn(0,1)
            val row=(pos.y/dy).roundToInt().coerceIn(0,items.lastIndex/2)
            order=orderedProjects(order,from,(row*2+column).coerceAtMost(items.lastIndex))
        }
        LaunchedEffect(moving) {
            if(moving==null) return@LaunchedEffect
            while(isActive) {
                withFrameNanos { }
                val layout=list.layoutInfo
                val grid=layout.visibleItemsInfo.firstOrNull { it.key=="project-grid" } ?: break
                val y=grid.offset+point.y
                val speed=with(density) { when {
                    y<layout.viewportStartOffset+80.dp.toPx() -> -10.dp.toPx()
                    y>layout.viewportEndOffset-108.dp.toPx() -> 10.dp.toPx()
                    else -> 0f
                } }
                if(speed!=0f) move(Offset(0f,list.scrollBy(speed)))
            }
        }
        val rows=(items.size+1)/2
        Box(Modifier.fillMaxWidth().height((rowHeight+16.dp)*rows-16.dp)
            .pointerInput(items,dx,dy) {
                detectDragGesturesAfterLongPress(
                    onDragStart={ start ->
                        val i=floor(start.y/dy).toInt()*2+floor(start.x/dx).toInt()
                        if(i in items.indices && start.x%dx<=width.toPx() && start.y%dy<=rowHeight.toPx()) {
                            moving=order[i].id
                            point=start
                            origin=start-cell(i)
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                    },
                    onDrag={ change,delta -> change.consume(); move(delta) },
                    onDragCancel={ moving=null; order=items },
                    onDragEnd={ moving=null; if(order!=items) commit(order) }
                )
            }) {
            order.forEachIndexed { i,p ->
                key(p.id) {
                    val active=p.id==moving
                    val slot=cell(i)
                    val position=remember { Animatable(slot,Offset.VectorConverter) }
                    LaunchedEffect(slot,active) {
                        if(active) snapshotFlow { point-origin }.collect { position.snapTo(it) }
                        else position.animateTo(slot,tween(225,easing=FastOutSlowInEasing))
                    }
                    val lift by animateFloatAsState(if(active) 1.045f else 1f,tween(170),label="拖动项目")
                    val tint by animateColorAsState(if(active) colors.primaryContainer else colors.surfaceContainerLow,tween(185),label="项目高亮")
                    Surface(onClick={open(p)},modifier=Modifier.size(width,rowHeight).zIndex(if(active) 1f else 0f)
                        .offset { val pos=if(active) point-origin else position.value
                            IntOffset(pos.x.roundToInt(),pos.y.roundToInt()) }
                        .graphicsLayer { scaleX=lift; scaleY=lift },
                        shape=RoundedCornerShape(28.dp),color=tint) {
                        Column(Modifier.padding(16.dp)) {
                            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                                Text(p.emoji,Modifier.weight(1f),style=MaterialTheme.typography.headlineMedium,maxLines=1)
                                RecordButton(lang["记录一次"]) { success -> record(p,success) }
                            }
                            Spacer(Modifier.height(14.dp))
                            Text(p.name,style=MaterialTheme.typography.titleMedium,maxLines=1,overflow=TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RecordButton(label:String,record:(()->Unit)->Unit) {
    val view=LocalView.current
    var sequence by remember { mutableIntStateOf(0) }
    val progress=remember { Animatable(0f) }
    LaunchedEffect(sequence) {
        if(sequence==0) return@LaunchedEffect
        progress.animateTo(1f,tween(155))
        kotlinx.coroutines.delay(115)
        progress.animateTo(0f,tween(145))
    }
    FilledTonalIconButton(onClick={
        record {
            sequence++
            view.performHapticFeedback(android.view.HapticFeedbackConstants.CONFIRM)
        }
    }) {
        Box(contentAlignment=Alignment.Center) {
            Icon(Icons.Default.Add,label,Modifier.graphicsLayer {
                val t=progress.value
                alpha=1f-t; rotationZ=65f*t; scaleX=1f-.45f*t; scaleY=scaleX
            })
            Icon(Icons.Default.Check,null,Modifier.graphicsLayer {
                val t=progress.value
                alpha=t; rotationZ=-30f*(1f-t); scaleX=.65f+.35f*t; scaleY=scaleX
            })
        }
    }
}
