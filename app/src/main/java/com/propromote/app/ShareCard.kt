package com.propromote.app

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import kotlin.math.*

internal fun ringIndex(counts:List<Int>,angle:Double):Int {
    val n=(angle%360+360)%360/360*counts.sum()
    var end=0
    return counts.indexOfFirst { end+=it; n<end }
}

@Composable
internal fun ShareCard(rows:List<Entry>,projects:List<Project>) {
    val lang=LocalLanguage.current
    val colors=MaterialTheme.colorScheme
    val totals=remember(rows) { rows.groupingBy { it.project }.eachCount() }
    val owners=remember(totals,projects) { projects.filter { it.id in totals } }
    if(owners.isEmpty()) return
    val counts=owners.map { totals.getValue(it.id) }
    val total=counts.sum()
    val dark=colors.surface.luminance()<.45f
    val palette=owners.map { p ->
        val i=projects.indexOfFirst { it.id==p.id }
        if(i==0) colors.primary else Color.hsl((209f+i*137.508f)%360f,.55f,if(dark) .72f else .48f)
    }
    var hit by remember(owners,counts) { mutableStateOf<Pair<Int,Offset>?>(null) }
    var bounds by remember { mutableStateOf(IntSize.Zero) }
    val weights=owners.mapIndexed { i,p ->
        key(p.id) {
            animateFloatAsState(if(hit?.first==i) .465f else .39f,tween(235),label="环图扇区")
        }
    }
    LaunchedEffect(hit) { if(hit!=null) { kotlinx.coroutines.delay(3200); hit=null } }
    Surface(shape=RoundedCornerShape(28.dp),color=colors.surfaceContainerLow) {
        Column(Modifier.fillMaxWidth().padding(16.dp),horizontalAlignment=Alignment.CenterHorizontally) {
            Box(Modifier.fillMaxWidth().height(196.dp).onSizeChanged { bounds=it }) {
                Canvas(Modifier.fillMaxSize().semantics { contentDescription=lang["项目占比"] }
                    .pointerInput(counts) {
                        detectTapGestures { point ->
                            val d=point-Offset(size.width/2f,size.height/2f)
                            val r=min(size.width,size.height)*.5f
                            val index=ringIndex(counts,Math.toDegrees(atan2(d.y.toDouble(),d.x.toDouble()))+90)
                            hit=if(d.getDistance() in r*.51f..r && index>=0) index to point else null
                        }
                    }) {
                    val r=size.minDimension/2
                    val radius=r*.75f
                    var angle=-90f
                    counts.forEachIndexed { i,count ->
                        val sweep=360f*count/total
                        val gap=if(counts.size==1) 0f else min(2f,sweep*.15f)
                        drawArc(palette[i],angle+gap/2,sweep-gap,false,center-Offset(radius,radius),
                            androidx.compose.ui.geometry.Size(radius*2,radius*2),
                            style=Stroke(r*weights[i].value))
                        angle+=sweep
                    }
                }
                key(owners,counts) {
                    Crossfade(targetState=hit,modifier=Modifier.fillMaxSize(),animationSpec=tween(195),label="占比提示") { selection ->
                        if(selection!=null) {
                            val (i,tap)=selection
                            var bubble by remember { mutableStateOf(IntSize.Zero) }
                            val percent=100.0*counts[i]/total
                            val label=if(percent<.1) "<0.1%" else "%.1f%%".format(percent)
                            Surface(Modifier.offset {
                                IntOffset((tap.x.toInt()-bubble.width/2).coerceIn(0,max(0,bounds.width-bubble.width)),
                                    (tap.y.toInt()-bubble.height-6.dp.roundToPx()).coerceAtLeast(0))
                            }.onSizeChanged { bubble=it },shape=RoundedCornerShape(14.dp),color=colors.inverseSurface) {
                                Column(Modifier.padding(horizontal=14.dp,vertical=9.dp)) {
                                    Text(owners[i].name,maxLines=1,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.labelMedium)
                                    Text(label+"   ·   "+lang["%d 次"].format(counts[i]),style=MaterialTheme.typography.titleSmall)
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(16.dp)) {
                owners.forEachIndexed { i,p ->
                    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                        Spacer(Modifier.size(9.dp).background(palette[i],CircleShape))
                        Text(p.name,style=MaterialTheme.typography.bodySmall,maxLines=1)
                    }
                }
            }
        }
    }
}
