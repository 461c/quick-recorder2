package com.propromote.app

import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class PeriodTest {
    private val now = LocalDate.of(2026,2,15)
    @Test fun strictTwoYearBoundary() {
        val start = LocalDate.of(2024,2,29)
        assertFalse(spansOverTwoYears(emptyList()))
        assertFalse(spansOverTwoYears(listOf(start.plusYears(2),start)))
        assertTrue(spansOverTwoYears(listOf(start,start.plusYears(2).plusDays(1))))
    }
    @Test fun monthsDoNotLeakAcrossPages() {
        val days = listOf("2025-08-31","2025-09-01","2025-09-01","2026-02-28","2026-03-01").map { LocalDate.parse(it) }
        assertEquals(listOf(2,0,0,0,0,1),period(days,now,false,0).counts)
        assertEquals(1,period(days,now,false,-1).counts.sum())
        assertEquals(1,period(days,now,false,1).counts.sum())
    }
    @Test fun annualTotalsAreScoped() {
        val days = listOf("2021-12-31","2022-01-01","2025-05-01","2026-12-31","2027-01-01").map { LocalDate.parse(it) }
        assertEquals(listOf(1,0,0,1,1),period(days,now,true,0).counts)
        assertEquals(1,period(days,now,true,-1).counts.sum())
        assertEquals(1,period(days,now,true,1).counts.sum())
    }
}
