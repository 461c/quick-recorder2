package com.propromote.app

import androidx.compose.foundation.background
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

@Composable
internal fun PeriodChart(days:List<LocalDate>, today:LocalDate, yearly:Boolean) {
    val lang = LocalLanguage.current
    val colors = MaterialTheme.colorScheme
    var offset by rememberSaveable { mutableIntStateOf(0) }
    val data = remember(days,today,offset,yearly) { period(days,today,yearly,offset) }
    val first = data.starts.first()
    val last = data.starts.last()
    val range = if(yearly) first.year.toString()+" – "+last.year else {
        val pattern = DateTimeFormatter.ofPattern("yyyy.MM")
        first.format(pattern)+" – "+last.format(pattern)
    }
    val peak = maxOf(1,data.counts.maxOrNull() ?: 0)
    SectionCard(lang[if(yearly) "按年" else "按月"]+"  ·  "+lang["共 %d 次"].format(data.counts.sum())) {
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween) {
            IconButton(onClick={offset--},enabled=offset>0 || days.any { it<first }) {
                Icon(Icons.Default.ChevronLeft,lang["上一段"])
            }
            Text(range,style=MaterialTheme.typography.titleSmall,color=colors.onSurfaceVariant)
            IconButton(onClick={offset++},enabled=offset<0 || days.any { it>=data.endExclusive }) {
                Icon(Icons.Default.ChevronRight,lang["下一段"])
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment=Alignment.Bottom) {
            data.starts.forEachIndexed { i,start ->
                val n=data.counts[i]
                val current=if(yearly) start.year==today.year else start==today.withDayOfMonth(1)
                Column(Modifier.weight(1f),horizontalAlignment=Alignment.CenterHorizontally) {
                    Text(n.toString(),style=MaterialTheme.typography.labelSmall)
                    Spacer(Modifier.padding(vertical=7.dp).width(18.dp)
                        .height((5+84f*n/peak).dp)
                        .background(if(current) colors.primary else colors.primaryContainer,CircleShape))
                    Text(if(yearly) start.year.toString() else start.monthValue.toString(),
                        style=MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}
