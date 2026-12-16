package com.propromote.app

import java.time.*
import org.junit.Assert.*
import org.junit.Test

class CalendarTest {
    @Test fun stopAtFirstMonthEvenAcrossYearBoundary() {
        val first=YearMonth.of(2025,12)
        val days=listOf(first.atDay(1),first.plusMonths(3).atDay(2))
        assertFalse(hasEarlierMonth(emptyList(),first))
        assertFalse(hasEarlierMonth(days,first))
        assertTrue(hasEarlierMonth(days,first.plusMonths(1)))
        assertTrue(hasEarlierMonth(days,first.plusMonths(3)))
    }
    @Test fun swipeRespectsBoundsAndThreshold() {
        assertEquals(0,rangeStep(100f,40f,false,true))
        assertEquals(0,rangeStep(-100f,40f,true,false))
        assertEquals(0,rangeStep(15f,40f,true,true))
        assertEquals(-1,rangeStep(65f,40f,true,true))
        assertEquals(1,rangeStep(-65f,40f,true,true))
    }

    @Test fun leapMonthExcludesAdjacentDates() {
        val month=YearMonth.of(2024,2)
        val last=month.atEndOfMonth()
        val result=monthCounts(listOf(month.atDay(1).minusDays(1),month.atDay(1),last,last,last.plusDays(1)),month)
        assertEquals(29,result.size)
        assertEquals(1,result.first())
        assertEquals(2,result.last())
        assertEquals(3,result.sum())
        assertEquals(List(28){0},monthCounts(emptyList(),YearMonth.of(2025,2)))
    }

    @Test fun dayUsesLocalTimeAndSortsEarliestFirst() {
        val day=LocalDate.of(2026,1,1)
        val midnight=day.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        fun row(id:Long,time:Long)=Entry(id,1,time,emptyMap())
        val next=day.plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val rows=listOf(row(1,next),row(2,next-1),row(4,midnight),row(3,midnight),row(5,midnight-1))
        assertEquals(listOf(3L,4L,2L),entriesOn(day,rows).map { it.id })
        assertTrue(entriesOn(day.plusDays(2),rows).isEmpty())
    }
}
