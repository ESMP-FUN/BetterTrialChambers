package com.esmpfun.bettertrialchambers.managers

import java.util.concurrent.ConcurrentHashMap

/**
 * Keeps saves of players' container copies in order with clears of a whole chamber.
 * Each clear starts a new round, and a copy opened in an earlier round is never saved.
 * Contents that could not be saved are remembered, so the older saved ones aren't handed out again.
 */
class CopyRounds<K : Any, V : Any>(private val chamberOf: (K) -> Int) {

    private val rounds = ConcurrentHashMap<Int, Int>()
    private val locks = ConcurrentHashMap<Int, Any>()
    private val unsaved = ConcurrentHashMap<K, V>()

    fun round(chamberId: Int): Int = rounds[chamberId] ?: 0

    fun unsaved(key: K): V? = unsaved[key]

    /** Runs [write] and returns true, unless the chamber was cleared after [round]. */
    fun save(key: K, value: V, round: Int, write: () -> Unit): Boolean = synchronized(lock(chamberOf(key))) {
        if (round != round(chamberOf(key))) return@synchronized false
        unsaved[key] = value
        write()
        unsaved.remove(key)
        true
    }

    fun <R> clear(chamberId: Int, delete: () -> R): R = synchronized(lock(chamberId)) {
        rounds.merge(chamberId, 1, Int::plus)
        unsaved.keys.removeIf { chamberOf(it) == chamberId }
        delete()
    }

    private fun lock(chamberId: Int): Any = locks.computeIfAbsent(chamberId) { Any() }
}
