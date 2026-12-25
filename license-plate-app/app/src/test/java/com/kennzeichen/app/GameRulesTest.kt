package com.kennzeichen.app

import com.kennzeichen.app.data.database.PlayerEntity
import com.kennzeichen.app.data.database.ScannedKennzeichenEntity
import com.kennzeichen.app.ui.PlayerColors
import com.kennzeichen.app.ui.Rarity
import com.kennzeichen.app.ui.assignColors
import com.kennzeichen.app.ui.buildStandings
import com.kennzeichen.app.ui.formatFoundAt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class GameRulesTest {

    @Test
    fun rarityBoundaries() {
        assertEquals(Rarity.NORMAL, Rarity.of(4))
        assertEquals(Rarity.SELTEN, Rarity.of(5))
        assertEquals(Rarity.SELTEN, Rarity.of(8))
        assertEquals(Rarity.SUPER_SELTEN, Rarity.of(9))
        assertEquals(Rarity.SUPER_SELTEN, Rarity.of(14))
        assertEquals(Rarity.EPISCH, Rarity.of(15))
        assertEquals(Rarity.EPISCH, Rarity.of(49))
        assertEquals(Rarity.LEGENDAER, Rarity.of(50))
    }

    @Test
    fun sixIdsGetSixDistinctColors() {
        val colors = assignColors((1L..6L).toList())
        assertEquals(6, colors.values.toSet().size)
    }

    @Test
    fun colorsStayWhenAnotherPlayerIsRemoved() {
        val before = assignColors(listOf(1L, 2L, 3L, 4L, 5L, 6L))
        val after = assignColors(listOf(1L, 3L, 4L, 5L, 6L))
        listOf(1L, 3L, 4L, 5L, 6L).forEach { assertEquals(before[it], after[it]) }
    }

    @Test
    fun clashBetweenId1AndId7IsResolved() {
        val colors = assignColors(listOf(1L, 7L))
        assertEquals(0, colors[1L])
        assertEquals(1, colors[7L])
        assertEquals(PlayerColors.size, PlayerColors.toSet().size)
    }

    @Test
    fun standingsSortByPointsAndShareRanks() {
        val players = listOf(
            PlayerEntity(id = 1, name = "A", punktzahl = 5),
            PlayerEntity(id = 2, name = "B", punktzahl = 10),
            PlayerEntity(id = 3, name = "C", punktzahl = 10),
            PlayerEntity(id = 4, name = "D", punktzahl = 0)
        )
        val scans = listOf(
            ScannedKennzeichenEntity(kennzeichen = "B", playerId = 2, punkte = 1, timestamp = 0),
            ScannedKennzeichenEntity(kennzeichen = "HH", playerId = 2, punkte = 1, timestamp = 0),
            ScannedKennzeichenEntity(kennzeichen = "M", playerId = 1, punkte = 1, timestamp = 0)
        )
        val standings = buildStandings(players, scans)

        assertEquals(listOf("B", "C", "A", "D"), standings.map { it.name })
        assertEquals(listOf(1, 1, 3, 4), standings.map { it.rang })
        assertEquals(listOf(2, 0, 1, 0), standings.map { it.funde })
    }

    @Test
    fun nobodyLeadsAtZeroPoints() {
        val players = listOf(
            PlayerEntity(id = 1, name = "A", punktzahl = 0),
            PlayerEntity(id = 2, name = "B", punktzahl = 0)
        )
        val standings = buildStandings(players, emptyList())
        assertTrue(standings.none { it.istErster })
    }

    @Test
    fun leaderIsFirstWithPoints() {
        val players = listOf(
            PlayerEntity(id = 1, name = "A", punktzahl = 3),
            PlayerEntity(id = 2, name = "B", punktzahl = 0)
        )
        val standings = buildStandings(players, emptyList())
        assertTrue(standings[0].istErster)
        assertFalse(standings[1].istErster)
    }

    @Test
    fun formatFoundAtSameDayAndOtherDay() {
        val now = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 24, 16, 30, 0); set(Calendar.MILLISECOND, 0) }
        val sameDay = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 24, 14, 5, 0); set(Calendar.MILLISECOND, 0) }
        val otherDay = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 23, 14, 5, 0); set(Calendar.MILLISECOND, 0) }

        assertEquals("um 14:05", formatFoundAt(sameDay.timeInMillis, now.timeInMillis))
        assertEquals("am 23.12. um 14:05", formatFoundAt(otherDay.timeInMillis, now.timeInMillis))
    }
}
