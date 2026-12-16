package com.propromote.app

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import kotlin.math.*

internal fun ringSweeps(counts:List<Int>):List<Float> {
    val total=counts.sum()
    return counts.map { if(total==0) 0f else 360f*it/total }
}

internal fun projectShares(rows:List<Entry>,projects:List<Project>):Map<Long,Int>? {
    val counts=rows.groupingBy { it.project }.eachCount()
    if(counts.size<2) return null
    val ids=projects.mapTo(mutableSetOf()) { it.id }
    return counts.filterKeys { it in ids }.takeIf { it.size>=2 }
}

internal fun projectColors(projects:List<Project>,colors:ColorScheme):Map<Long,Color> {
    val dark=colors.surface.luminance()<.45f
    return projects.sortedBy { it.id }.mapIndexed { i,p ->
        p.id to if(i==0) colors.primary else Color.hsl((209f+i*137.508f)%360f,.55f,if(dark) .72f else .48f)
    }.toMap()
}

@Composable
internal fun ShareCard(shares:Map<Long,Int>,projects:List<Project>) {
    val lang=LocalLanguage.current
    val colors=MaterialTheme.colorScheme
    val owners=remember(shares,projects) { projects.filter { it.id in shares } }
    if(owners.size<2) return
    val counts=owners.map { shares.getValue(it.id) }
    val sweeps=remember(counts) { ringSweeps(counts) }
    val byId=remember(projects,colors) { projectColors(projects,colors) }
    val palette=owners.map { byId.getValue(it.id) }
    Surface(shape=RoundedCornerShape(28.dp),color=colors.surfaceContainerLow) {
        Column(Modifier.fillMaxWidth().padding(16.dp),horizontalAlignment=Alignment.CenterHorizontally) {
            Canvas(Modifier.fillMaxWidth().height(196.dp).semantics { contentDescription=lang["项目占比"] }) {
                val r=size.minDimension/2
                val radius=r*.75f
                var angle=-90f
                sweeps.forEachIndexed { i,sweep ->
                    val gap=min(2f,sweep*.15f)
                    drawArc(palette[i],angle+gap/2,sweep-gap,false,
                        center-androidx.compose.ui.geometry.Offset(radius,radius),
                        androidx.compose.ui.geometry.Size(radius*2,radius*2),style=Stroke(r*.39f))
                    angle+=sweep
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
