package com.propromote.app
import org.junit.Test
import org.junit.Assert.assertEquals
import java.time.LocalDate

class WeekTest {
    @Test fun countsAcrossYears() {
        val d = LocalDate.of(2026,1,2)
        assertEquals(listOf(1,0,0,0,0,0,2),week(listOf(d,d,d.minusDays(6),d.minusDays(7),d.plusDays(1)),d))
        assertEquals(List(7){0},week(emptyList(),d))
    }
}
