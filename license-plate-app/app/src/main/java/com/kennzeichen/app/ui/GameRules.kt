package com.kennzeichen.app.ui

import androidx.compose.ui.graphics.Color
import com.kennzeichen.app.data.database.PlayerEntity
import com.kennzeichen.app.data.database.ScannedKennzeichenEntity
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

const val MAX_PLAYERS = 6

/** Tier of a plate, derived from its points. Controls vibration and whether there is confetti. */
enum class Rarity(val confetti: Int) {
    NORMAL(0),
    SELTEN(0),
    SUPER_SELTEN(0),
    EPISCH(140),
    LEGENDAER(260);

    companion object {
        fun of(punkte: Int): Rarity = when {
            punkte >= 50 -> LEGENDAER
            punkte >= 15 -> EPISCH
            punkte >= 9 -> SUPER_SELTEN
            punkte >= 5 -> SELTEN
            else -> NORMAL
        }
    }
}

val PlayerColors = listOf(
    Color(0xFFE8645A),
    Color(0xFF6DB6E3),
    Color(0xFF7DBB62),
    Color(0xFFF08A2C),
    Color(0xFFB79AD6),
    Color(0xFFF0A3BE)
)

/**
 * Gives every player a color index that stays the same when others are deleted:
 * the id decides, and only if that color is taken the next free one is used.
 */
fun assignColors(playerIds: List<Long>): Map<Long, Int> {
    val used = mutableSetOf<Int>()
    return playerIds.sorted().associateWith { id ->
        val preferred = Math.floorMod(id - 1, PlayerColors.size.toLong()).toInt()
        val index = PlayerColors.indices
            .map { (preferred + it) % PlayerColors.size }
            .firstOrNull { it !in used } ?: preferred
        used += index
        index
    }
}

data class PlayerStanding(
    val id: Long,
    val name: String,
    val punkte: Int,
    val funde: Int,
    val rang: Int,
    val color: Color
) {
    /** Nobody leads as long as nobody has points. */
    val istErster: Boolean get() = rang == 1 && punkte > 0
}

/** Ranking by points; players with equal points share a rank. */
fun buildStandings(
    players: List<PlayerEntity>,
    scans: List<ScannedKennzeichenEntity>
): List<PlayerStanding> {
    val colors = assignColors(players.map { it.id })
    val counts = scans.groupingBy { it.playerId }.eachCount()
    return players.sortedByDescending { it.punktzahl }.map { player ->
        PlayerStanding(
            id = player.id,
            name = player.name,
            punkte = player.punktzahl,
            funde = counts[player.id] ?: 0,
            rang = 1 + players.count { it.punktzahl > player.punktzahl },
            color = PlayerColors[colors.getValue(player.id)]
        )
    }
}

/** "um 14:05" for today, otherwise "am 24.12. um 14:05". */
fun formatFoundAt(timestamp: Long, now: Long = System.currentTimeMillis()): String {
    val then = Calendar.getInstance().apply { timeInMillis = timestamp }
    val today = Calendar.getInstance().apply { timeInMillis = now }
    val sameDay = then.get(Calendar.YEAR) == today.get(Calendar.YEAR) &&
        then.get(Calendar.DAY_OF_YEAR) == today.get(Calendar.DAY_OF_YEAR)
    val pattern = if (sameDay) "'um' HH:mm" else "'am' dd.MM. 'um' HH:mm"
    return SimpleDateFormat(pattern, Locale.GERMANY).format(Date(timestamp))
}
