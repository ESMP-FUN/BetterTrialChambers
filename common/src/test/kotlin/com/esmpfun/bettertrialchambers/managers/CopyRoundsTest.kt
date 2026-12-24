package com.esmpfun.bettertrialchambers.managers

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class CopyRoundsTest {

    private val rounds = CopyRounds<Pair<Int, String>, String> { it.first }
    private val stored = mutableMapOf<Pair<Int, String>, String>()

    private fun save(key: Pair<Int, String>, value: String, round: Int) = rounds.save(key, value, round) { stored[key] = value }

    @Test
    fun `a copy left open during a reset does not bring its old loot back`() {
        val chest = 1 to "steve"
        val opened = rounds.round(1)
        assertTrue(save(chest, "diamonds", opened))
        rounds.clear(1) { stored.keys.removeIf { it.first == 1 } }

        assertFalse(save(chest, "diamonds", opened))
        assertTrue(stored.isEmpty())
        assertTrue(save(chest, "new loot", rounds.round(1)))
    }

    @Test
    fun `a reset leaves other chambers alone`() {
        val opened = rounds.round(2)
        rounds.clear(1) {}
        assertTrue(save(2 to "steve", "bread", opened))
    }

    @Test
    fun `contents that could not be saved are remembered until they are`() {
        val chest = 1 to "steve"
        assertThrows(IllegalStateException::class.java) {
            rounds.save(chest, "half empty", 0) { throw IllegalStateException("database is away") }
        }
        assertEquals("half empty", rounds.unsaved(chest))
        assertTrue(save(chest, "empty", 0))
        assertNull(rounds.unsaved(chest))

        assertThrows(IllegalStateException::class.java) {
            rounds.save(chest, "x", 0) { throw IllegalStateException() }
        }
        rounds.clear(1) {}
        assertNull(rounds.unsaved(chest))
    }
}
