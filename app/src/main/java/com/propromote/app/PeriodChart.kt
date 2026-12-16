package com.propromote.app

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import java.time.YearMonth
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.format.DateTimeFormatter

internal fun spansOverTwoYears(days:List<LocalDate>):Boolean {
    val first = days.minOrNull() ?: return false
    return first.plusYears(2).isBefore(days.maxOrNull()!!)
}

internal data class Period(val starts:List<LocalDate>, val counts:List<Int>, val endExclusive:LocalDate)

internal fun period(days:List<LocalDate>,today:LocalDate,yearly:Boolean,offset:Int):Period {
    val size = if(yearly) 5 else 6
    val step = if(yearly) 12L else 1L
    val anchor = if(yearly) today.withDayOfYear(1) else today.withDayOfMonth(1)
    val end = anchor.plusMonths((1L+offset.toLong()*size)*step)
    val starts = List(size) { end.minusMonths((size-it)*step) }
    val counts = days.groupingBy { if(yearly) it.withDayOfYear(1) else it.withDayOfMonth(1) }.eachCount()
    return Period(starts,starts.map { counts[it] ?: 0 },end)
}


internal fun monthCounts(days:List<LocalDate>,month:YearMonth):List<Int> {
    val counts=IntArray(month.lengthOfMonth())
    days.forEach { if(it.year==month.year && it.monthValue==month.monthValue) counts[it.dayOfMonth-1]++ }
    return counts.toList()
}

internal fun hasEarlierMonth(days:List<LocalDate>,month:YearMonth):Boolean {
    val start=month.atDay(1)
    return days.any { it<start }
}

internal fun rangeStep(distance:Float,threshold:Float,previous:Boolean,next:Boolean):Int = when {
    previous && distance>=threshold -> -1
    next && distance<=-threshold -> 1
    else -> 0
}

@Composable
internal fun WindowCard(offset:Int,previous:Boolean,next:Boolean,
                       move:(Int)->Unit,body:@Composable (Int)->Unit) {
    val lang=LocalLanguage.current
    Surface(Modifier.fillMaxWidth(),shape=RoundedCornerShape(28.dp),color=MaterialTheme.colorScheme.surfaceContainerLow) {
        Box(Modifier.fillMaxWidth().pointerInput(offset,previous,next) {
            val threshold=40.dp.toPx()
            var distance=0f
            detectHorizontalDragGestures(
                onDragStart={distance=0f},
                onDragEnd={
                    val step=rangeStep(distance,threshold,previous,next)
                    if(step!=0) move(offset+step)
                },
                onHorizontalDrag={change,delta -> change.consume(); distance+=delta}
            )
        }) {
            Box(Modifier.fillMaxWidth().height(52.dp).background(LocalCardHeaderColor.current))
            AnimatedContent(targetState=offset,modifier=Modifier.fillMaxWidth().clipToBounds(),
                transitionSpec={
                    val sign=if(targetState>initialState) 1 else -1
                    val curve=CubicBezierEasing(.2f,0f,0f,1f)
                    val enter=slideInHorizontally(tween(255,easing=curve)){sign*it/5}+fadeIn(tween(175,55))
                    val exit=slideOutHorizontally(tween(225,easing=curve)){-sign*it/5}+fadeOut(tween(120))
                    (enter togetherWith exit).using(SizeTransform { _,_ -> tween(245,easing=curve) })
                },label="统计范围") { index -> body(index) }
            IconButton(onClick={move(offset-1)},enabled=previous,modifier=Modifier.padding(horizontal=6.dp,vertical=2.dp).align(Alignment.TopStart)) {
                Icon(Icons.Default.ChevronLeft,lang["上一段"])
            }
            IconButton(onClick={move(offset+1)},enabled=next,modifier=Modifier.padding(horizontal=6.dp,vertical=2.dp).align(Alignment.TopEnd)) {
                Icon(Icons.Default.ChevronRight,lang["下一段"])
            }
        }
    }
}

@Composable
internal fun RangeTitle(label:String) {
    Box(Modifier.fillMaxWidth().height(52.dp).padding(horizontal=44.dp),contentAlignment=Alignment.Center) {
        Text(label,style=MaterialTheme.typography.titleMedium,color=MaterialTheme.colorScheme.onPrimaryContainer,maxLines=1)
    }
}

@Composable
internal fun PeriodChart(days:List<LocalDate>,today:LocalDate,yearly:Boolean,open:(LocalDate)->Unit) {
    val lang=LocalLanguage.current
    val colors=MaterialTheme.colorScheme
    var offset by rememberSaveable { mutableIntStateOf(0) }
    val current=remember(days,today,offset,yearly){period(days,today,yearly,offset)}
    WindowCard(offset,
        offset>0 || days.any { it<current.starts.first() },offset<0 || days.any { it>=current.endExclusive },{offset=it}) { page ->
        val data=remember(days,today,page,yearly){period(days,today,yearly,page)}
        val pattern=DateTimeFormatter.ofPattern(if(yearly) "yyyy" else "yyyy.MM")
        val peak=maxOf(1,data.counts.maxOrNull() ?: 0)
        Column(Modifier.fillMaxWidth().padding(bottom=10.dp)) {
            RangeTitle(data.starts.first().format(pattern)+" – "+data.starts.last().format(pattern))
            Spacer(Modifier.height(8.dp))
            Row(Modifier.padding(horizontal=14.dp,vertical=8.dp),verticalAlignment=Alignment.Bottom) {
                data.starts.forEachIndexed { i,start ->
                    val n=data.counts[i]
                    val active=if(yearly) start.year==today.year else start==today.withDayOfMonth(1)
                    Column(Modifier.weight(1f).clickable(enabled=n>0) { open(start) },horizontalAlignment=Alignment.CenterHorizontally) {
                        Text(n.toString(),style=MaterialTheme.typography.labelSmall)
                        Spacer(Modifier.padding(vertical=7.dp).width(18.dp)
                            .height((5+84f*n/peak).dp)
                            .background(if(active) colors.primary else colors.primaryContainer,CircleShape))
                        Text(if(yearly) start.year.toString() else start.monthValue.toString(),style=MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}

@Composable
internal fun ActivityCalendar(days:List<LocalDate>,today:LocalDate,open:(LocalDate)->Unit) {
    val lang=LocalLanguage.current
    val colors=MaterialTheme.colorScheme
    var offset by rememberSaveable { mutableIntStateOf(0) }
    val anchor=YearMonth.from(today)
    val month=anchor.plusMonths(offset.toLong())
    val palette=listOf(colors.surfaceContainerHighest,lerp(colors.surfaceContainerLow,colors.primary,.64f),
        lerp(colors.surfaceContainerLow,colors.primary,.77f),lerp(colors.surfaceContainerLow,colors.primary,.89f),colors.primary)
    WindowCard(offset,offset>0 || hasEarlierMonth(days,month),offset<0 || days.any { it>month.atEndOfMonth() },{offset=it}) { page ->
        val target=anchor.plusMonths(page.toLong())
        val counts=remember(days,target){monthCounts(days,target)}
        val padding=target.atDay(1).dayOfWeek.value-1
        val formatter=DateTimeFormatter.ofPattern("yyyy.MM")
        val labels=if(lang==UiLanguage.ENGLISH) "MTWTFSS" else "一二三四五六日"
        Column(Modifier.fillMaxWidth().padding(start=21.dp,end=21.dp,bottom=10.dp)) {
            RangeTitle(target.format(formatter))
            Spacer(Modifier.height(5.dp))
            Row(Modifier.fillMaxWidth()) {
                labels.forEach { label ->
                    Box(Modifier.weight(1f).height(24.dp),contentAlignment=Alignment.Center) {
                        Text(label.toString(),style=MaterialTheme.typography.labelSmall,color=colors.onSurfaceVariant)
                    }
                }
            }
            repeat((padding+counts.size+6)/7) { week ->
                Row(Modifier.fillMaxWidth()) {
                    repeat(7) { weekday ->
                        val index=week*7+weekday-padding
                        Box(Modifier.weight(1f).aspectRatio(1f).padding(3.dp)) {
                            if(index in counts.indices) {
                                val day=target.atDay(index+1)
                                val n=counts[index]
                                val level=when(n) { 0->0; 1->1; 2->2; in 3..5->3; else->4 }
                                val description=day.toString()+" · "+lang["共 %d 次"].format(n)
                                Surface(enabled=n>0,onClick={if(n>0) open(day)},modifier=Modifier.fillMaxSize().semantics { contentDescription=description },
                                    color=palette[level],shape=RoundedCornerShape(8.dp),
                                    border=if(day==today) BorderStroke(1.5.dp,colors.primary) else null) {
                                    Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center) {
                                        if(n>1) Text(n.toString(),color=if(palette[level].luminance()>.179f) Color.Black else Color.White,
                                            fontSize=if(n>=100) 10.sp else 12.sp,maxLines=1,overflow=TextOverflow.Clip)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}
