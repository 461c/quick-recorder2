package com.propromote.app

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import java.time.LocalDate

internal fun pixelWeeks(year:Int):List<List<LocalDate?>> {
    val first=LocalDate.of(year,1,1)
    val pad=first.dayOfWeek.value-1
    return List((first.lengthOfYear()+pad+6)/7) { w ->
        List(7) { d -> first.plusDays((w*7+d-pad).toLong()).takeIf { it.year==year } }
    }
}

@Composable
internal fun YearPixels(rows:List<Entry>,projects:List<Project>,today:LocalDate,open:(LocalDate)->Unit) {
    val lang=LocalLanguage.current
    val colors=MaterialTheme.colorScheme
    val palette=remember(projects,colors) { projectColors(projects,colors) }
    val dates=remember(rows) {
        rows.groupBy { it.local().toLocalDate() }.mapValues { (_,items) ->
            items.groupingBy { it.project }.eachCount().toSortedMap()
        }
    }
    val years=remember(dates,today.year) { (dates.keys.map { it.year }+today.year).distinct().sorted() }
    var year by rememberSaveable { mutableIntStateOf(today.year) }
    val index=years.indexOf(year).takeIf { it>=0 } ?: years.indexOf(today.year)
    WindowCard(index,index>0,index<years.lastIndex,{ years.getOrNull(it)?.let { y -> year=y } }) { page ->
        val target=years.getOrNull(page) ?: return@WindowCard
        val weeks=remember(target) { pixelWeeks(target) }
        Column(Modifier.fillMaxWidth().padding(bottom=20.dp)) {
            RangeTitle(target.toString())
            key(target) {
                val last=weeks.indexOfLast { week -> week.any { it!=null && it in dates } }
                val scroll=rememberLazyListState((last-8).coerceAtLeast(0))
                val labels=if(lang==UiLanguage.ENGLISH) "MTWTFSS" else "一二三四五六日"
                Row(Modifier.padding(horizontal=16.dp).semantics { contentDescription=lang["年度像素图"] }) {
                    Column(Modifier.padding(top=34.dp)) {
                        repeat(7) { day ->
                            Box(Modifier.size(22.dp,18.dp),contentAlignment=Alignment.CenterStart) {
                                if(day%2==0) Text(labels[day].toString(),style=MaterialTheme.typography.labelSmall,color=colors.onSurfaceVariant)
                            }
                        }
                    }
                    LazyRow(Modifier.weight(1f),state=scroll) {
                        items(weeks.size) { i ->
                            val week=weeks[i]
                            Column(Modifier.width(18.dp)) {
                                Box(Modifier.height(34.dp).wrapContentWidth(Alignment.Start,unbounded=true),contentAlignment=Alignment.CenterStart) {
                                    week.firstOrNull { it?.dayOfMonth==1 }?.let { first ->
                                        Text(first.monthValue.toString().padStart(2,'0'),style=MaterialTheme.typography.labelSmall,color=colors.onSurfaceVariant)
                                    }
                                }
                                week.forEach { date ->
                                    val portions=date?.let { dates[it] }
                                    if(date==null) Spacer(Modifier.size(18.dp))
                                    else if(portions==null) Box(Modifier.size(18.dp).padding(1.5.dp)
                                        .background(colors.surfaceContainerHighest,RoundedCornerShape(4.dp)))
                                    else {
                                        val total=portions.values.sum()
                                        val tap=rememberUpdatedState(open)
                                        Row(Modifier.size(18.dp).pointerInput(date) {
                                            detectTapGestures { tap.value(date) }
                                        }.semantics {
                                            contentDescription=date.toString()+" · "+lang["共 %d 次"].format(total)
                                            onClick { open(date); true }
                                        }.padding(1.5.dp).clip(RoundedCornerShape(4.dp))) {
                                            portions.forEach { (id,n) ->
                                                val ink=palette[id] ?: colors.primary
                                                val shade=lerp(colors.surfaceContainerLow,ink,minOf(1f,.62f+.12f*total))
                                                Spacer(Modifier.weight(n.toFloat()).fillMaxHeight().background(shade))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
