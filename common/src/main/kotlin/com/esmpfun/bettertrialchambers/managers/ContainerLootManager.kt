package com.esmpfun.bettertrialchambers.managers

import com.esmpfun.bettertrialchambers.BetterTrialChambers
import com.esmpfun.bettertrialchambers.database.DatabaseManager
import com.esmpfun.bettertrialchambers.listeners.ContainerLootListener
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.bukkit.inventory.ItemStack
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.util.Base64
import java.util.UUID

/**
 * Per-player chamber container loot (v1.5.7, Lootr-style).
 *
 * Backs the opt-in `chests.per-player-loot` feature: every player gets a
 * private copy of a chamber container's contents, stored one row per
 * (container position, player) in `player_container_loot`. The real block's
 * inventory is never modified, it stays the pristine template every new
 * player's copy is cloned from.
 *
 * Lifecycle: rows are cleared per chamber on reset ([clearChamber], called
 * from ResetManager) and cascade-deleted with the chamber row.
 *
 * Contents encoding: base64 of a length-prefixed sequence of
 * `ItemStack.serializeAsBytes()` blobs (slot-faithful; -1 marks an empty
 * slot). Deliberately NOT Java serialization.
 */
class ContainerLootManager(private val plugin: BetterTrialChambers) {

    /** Prefixed table names (`database.table-prefix`, v1.7.0). */
    private val tables get() = plugin.databaseManager.tables

    data class ContainerPos(val x: Int, val y: Int, val z: Int)

    /**
     * One lock per player, so a copy is never read while the contents from the
     * last time they closed one are still being written.
     *
     * Closing a container saves in the background. Without this, re-opening
     * before that write landed read the older contents back, and anything taken
     * out in between existed twice. Locking per player rather than per container
     * keeps one small entry per player instead of one per container they ever
     * opened, and only that player's own copies are involved either way.
     */
    private val copyLocks = java.util.concurrent.ConcurrentHashMap<UUID, kotlinx.coroutines.sync.Mutex>()

    private fun copyLock(player: UUID) =
        copyLocks.computeIfAbsent(player) { kotlinx.coroutines.sync.Mutex() }

    /** The database could not say what a player has in a container, so nothing may be handed out. */
    class LootUnavailableException(cause: Throwable) : Exception(cause)

    private data class CopyKey(val chamberId: Int, val pos: ContainerPos, val player: UUID)

    private val copies = CopyRounds<CopyKey, Array<ItemStack?>> { it.chamberId }

    /** Goes up each time a chamber's copies are cleared. A copy belongs to the round it was opened in. */
    fun round(chamberId: Int): Int = copies.round(chamberId)

    /**
     * Loads a player's private contents for a container, or null when they
     * have no copy yet (first open).
     *
     * @throws LootUnavailableException when the database could not be read
     */
    suspend fun loadContents(
        chamberId: Int,
        pos: ContainerPos,
        player: UUID
    ): Array<ItemStack?>? = copyLock(player).withLock { withContext(Dispatchers.IO) {
        copies.unsaved(CopyKey(chamberId, pos, player))?.let { left ->
            return@withContext left.map { it?.clone() }.toTypedArray()
        }
        try {
            plugin.databaseManager.connection.use { conn ->
                conn.prepareStatement(
                    "SELECT contents FROM ${tables.playerContainerLoot} WHERE chamber_id = ? AND x = ? AND y = ? AND z = ? AND player_uuid = ?"
                ).use { stmt ->
                    stmt.setInt(1, chamberId)
                    stmt.setInt(2, pos.x)
                    stmt.setInt(3, pos.y)
                    stmt.setInt(4, pos.z)
                    stmt.setString(5, player.toString())
                    stmt.executeQuery().use { rs ->
                        if (rs.next()) decodeContents(rs.getString("contents")) else null
                    }
                }
            }
        } catch (e: Exception) {
            plugin.logger.warning("[ContainerLoot] Load failed (${pos.x},${pos.y},${pos.z}/$player): ${e.message}")
            throw LootUnavailableException(e)
        }
    } }

    /**
     * Persists a player's private contents for a container (upsert). Does nothing when the
     * chamber's copies were cleared after [round], or old loot would come back after a reset.
     */
    suspend fun saveContents(
        chamberId: Int,
        pos: ContainerPos,
        player: UUID,
        contents: Array<ItemStack?>,
        round: Int
    ) = copyLock(player).withLock { withContext(Dispatchers.IO) {
        val encoded = encodeContents(contents)
        val sql = if (plugin.databaseManager.databaseType == DatabaseManager.DatabaseType.MYSQL) {
            """
            INSERT INTO ${tables.playerContainerLoot} (chamber_id, x, y, z, player_uuid, contents, updated_at)
            VALUES (?, ?, ?, ?, ?, ?, ?)
            ON DUPLICATE KEY UPDATE contents = VALUES(contents), updated_at = VALUES(updated_at)
            """.trimIndent()
        } else {
            """
            INSERT INTO ${tables.playerContainerLoot} (chamber_id, x, y, z, player_uuid, contents, updated_at)
            VALUES (?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT(chamber_id, x, y, z, player_uuid)
            DO UPDATE SET contents = excluded.contents, updated_at = excluded.updated_at
            """.trimIndent()
        }
        try {
            copies.save(CopyKey(chamberId, pos, player), contents, round) {
                plugin.databaseManager.connection.use { conn ->
                    conn.prepareStatement(sql).use { stmt ->
                        stmt.setInt(1, chamberId)
                        stmt.setInt(2, pos.x)
                        stmt.setInt(3, pos.y)
                        stmt.setInt(4, pos.z)
                        stmt.setString(5, player.toString())
                        stmt.setString(6, encoded)
                        stmt.setLong(7, System.currentTimeMillis())
                        stmt.executeUpdate()
                    }
                }
            }
        } catch (e: Exception) {
            plugin.logger.warning("[ContainerLoot] Save failed (${pos.x},${pos.y},${pos.z}/$player): ${e.message}")
        }
    } }

    /**
     * Loads the shared template (the canonical contents every first-open copy
     * is cloned from) for a container, or null when none has been materialized
     * yet. v1.5.9.
     */
    suspend fun loadTemplate(
        chamberId: Int,
        pos: ContainerPos
    ): Array<ItemStack?>? = withContext(Dispatchers.IO) {
        try {
            plugin.databaseManager.connection.use { conn ->
                conn.prepareStatement(
                    "SELECT contents FROM ${tables.containerTemplate} WHERE chamber_id = ? AND x = ? AND y = ? AND z = ?"
                ).use { stmt ->
                    stmt.setInt(1, chamberId)
                    stmt.setInt(2, pos.x)
                    stmt.setInt(3, pos.y)
                    stmt.setInt(4, pos.z)
                    stmt.executeQuery().use { rs ->
                        if (rs.next()) decodeContents(rs.getString("contents")) else null
                    }
                }
            }
        } catch (e: Exception) {
            plugin.logger.warning("[ContainerLoot] Template load failed (${pos.x},${pos.y},${pos.z}): ${e.message}")
            null
        }
    }

    /**
     * Loads an OP OVERRIDE for a container (a template with `op_edited = 1`), or
     * null when none exists. Unlike [loadTemplate] this ignores auto-registry
     * rows (`op_edited = 0`), which are GUI listing entries only and must NOT
     * freeze loot, untouched containers always roll fresh per player. v1.6.3.
     *
     * @throws LootUnavailableException when the database could not be read
     */
    suspend fun loadOverride(
        chamberId: Int,
        pos: ContainerPos
    ): Array<ItemStack?>? = withContext(Dispatchers.IO) {
        try {
            plugin.databaseManager.connection.use { conn ->
                conn.prepareStatement(
                    "SELECT contents FROM ${tables.containerTemplate} WHERE chamber_id = ? AND x = ? AND y = ? AND z = ? AND op_edited = 1"
                ).use { stmt ->
                    stmt.setInt(1, chamberId)
                    stmt.setInt(2, pos.x)
                    stmt.setInt(3, pos.y)
                    stmt.setInt(4, pos.z)
                    stmt.executeQuery().use { rs ->
                        if (rs.next()) decodeContents(rs.getString("contents")) else null
                    }
                }
            }
        } catch (e: Exception) {
            plugin.logger.warning("[ContainerLoot] Override load failed (${pos.x},${pos.y},${pos.z}): ${e.message}")
            throw LootUnavailableException(e)
        }
    }

    /**
     * Reverts a container to vanilla: clears its override flag (`op_edited = 0`)
     * so it rolls fresh loot per player again, while keeping the registry row so
     * the container still appears in the management GUI. Returns true if a row
     * was updated. v1.6.3.
     */
    suspend fun markVanilla(chamberId: Int, pos: ContainerPos): Boolean = withContext(Dispatchers.IO) {
        try {
            plugin.databaseManager.connection.use { conn ->
                conn.prepareStatement(
                    "UPDATE ${tables.containerTemplate} SET op_edited = 0, updated_at = ? WHERE chamber_id = ? AND x = ? AND y = ? AND z = ?"
                ).use { stmt ->
                    stmt.setLong(1, System.currentTimeMillis())
                    stmt.setInt(2, chamberId)
                    stmt.setInt(3, pos.x)
                    stmt.setInt(4, pos.y)
                    stmt.setInt(5, pos.z)
                    stmt.executeUpdate() > 0
                }
            }
        } catch (e: Exception) {
            plugin.logger.warning("[ContainerLoot] markVanilla failed (${pos.x},${pos.y},${pos.z}): ${e.message}")
            false
        }
    }

    /**
     * Lists a container by adding its row, leaving one that exists alone. [material] is the
     * container's block type, stored so the management GUI can show each
     * template as its real container icon (v1.5.11). v1.5.9.
     */
    suspend fun saveTemplate(
        chamberId: Int,
        pos: ContainerPos,
        contents: Array<ItemStack?>,
        material: org.bukkit.Material
    ) = withContext(Dispatchers.IO) {
        val encoded = encodeContents(contents)
        // A scan/registry save marks the row as NOT op-edited (op_edited = 0): it
        // lists the container in the management GUI but never freezes loot,
        // untouched containers roll fresh per player. An op edit goes through
        // updateTemplateContents, which flips the flag to 1 (an override).
        val sql = if (plugin.databaseManager.databaseType == DatabaseManager.DatabaseType.MYSQL) {
            """
            INSERT INTO ${tables.containerTemplate} (chamber_id, x, y, z, contents, material, op_edited, updated_at)
            VALUES (?, ?, ?, ?, ?, ?, 0, ?)
            ON DUPLICATE KEY UPDATE chamber_id = chamber_id
            """.trimIndent()
        } else {
            """
            INSERT INTO ${tables.containerTemplate} (chamber_id, x, y, z, contents, material, op_edited, updated_at)
            VALUES (?, ?, ?, ?, ?, ?, 0, ?)
            ON CONFLICT(chamber_id, x, y, z) DO NOTHING
            """.trimIndent()
        }
        try {
            plugin.databaseManager.connection.use { conn ->
                conn.prepareStatement(sql).use { stmt ->
                    stmt.setInt(1, chamberId)
                    stmt.setInt(2, pos.x)
                    stmt.setInt(3, pos.y)
                    stmt.setInt(4, pos.z)
                    stmt.setString(5, encoded)
                    stmt.setString(6, material.name)
                    stmt.setLong(7, System.currentTimeMillis())
                    stmt.executeUpdate()
                }
            }
        } catch (e: Exception) {
            plugin.logger.warning("[ContainerLoot] Template save failed (${pos.x},${pos.y},${pos.z}): ${e.message}")
        }
    }

    /**
     * Updates only the CONTENTS of an existing template (op edit), preserving
     * its stored [material] icon. Used by the close handler when an op finishes
     * editing a template. v1.5.11.
     */
    suspend fun updateTemplateContents(
        chamberId: Int,
        pos: ContainerPos,
        contents: Array<ItemStack?>
    ) = withContext(Dispatchers.IO) {
        val encoded = encodeContents(contents)
        try {
            plugin.databaseManager.connection.use { conn ->
                conn.prepareStatement(
                    // Flip op_edited = 1: this row is now an OP override, cloned to
                    // players (loadOverride) and preserved across resets.
                    "UPDATE ${tables.containerTemplate} SET contents = ?, op_edited = 1, updated_at = ? WHERE chamber_id = ? AND x = ? AND y = ? AND z = ?"
                ).use { stmt ->
                    stmt.setString(1, encoded)
                    stmt.setLong(2, System.currentTimeMillis())
                    stmt.setInt(3, chamberId)
                    stmt.setInt(4, pos.x)
                    stmt.setInt(5, pos.y)
                    stmt.setInt(6, pos.z)
                    stmt.executeUpdate()
                }
            }
        } catch (e: Exception) {
            plugin.logger.warning("[ContainerLoot] Template content update failed (${pos.x},${pos.y},${pos.z}): ${e.message}")
        }
    }

    /**
     * One stored template: its position, decoded contents, container icon, and
     * whether an op has edited it ([opEdited], edited templates persist across
     * resets; auto-rolled ones re-roll).
     */
    data class TemplateRow(
        val pos: ContainerPos,
        val contents: Array<ItemStack?>,
        val material: org.bukkit.Material,
        val opEdited: Boolean
    )

    /** Lists every materialized template for a chamber (for the GUI/command). */
    suspend fun listTemplates(chamberId: Int): List<TemplateRow> = withContext(Dispatchers.IO) {
        val out = mutableListOf<TemplateRow>()
        try {
            plugin.databaseManager.connection.use { conn ->
                conn.prepareStatement(
                    "SELECT x, y, z, contents, material, op_edited FROM ${tables.containerTemplate} WHERE chamber_id = ? ORDER BY x, y, z"
                ).use { stmt ->
                    stmt.setInt(1, chamberId)
                    stmt.executeQuery().use { rs ->
                        while (rs.next()) {
                            val pos = ContainerPos(rs.getInt("x"), rs.getInt("y"), rs.getInt("z"))
                            val contents = decodeContents(rs.getString("contents")) ?: arrayOfNulls(0)
                            val material = runCatching { org.bukkit.Material.valueOf(rs.getString("material")) }
                                .getOrDefault(org.bukkit.Material.CHEST)
                            out.add(TemplateRow(pos, contents, material, rs.getBoolean("op_edited")))
                        }
                    }
                }
            }
        } catch (e: Exception) {
            plugin.logger.warning("[ContainerLoot] listTemplates failed for chamber $chamberId: ${e.message}")
        }
        out
    }

    /** Whether a template already exists for a container position. */
    suspend fun hasTemplate(chamberId: Int, pos: ContainerPos): Boolean = withContext(Dispatchers.IO) {
        try {
            plugin.databaseManager.connection.use { conn ->
                conn.prepareStatement(
                    "SELECT 1 FROM ${tables.containerTemplate} WHERE chamber_id = ? AND x = ? AND y = ? AND z = ?"
                ).use { stmt ->
                    stmt.setInt(1, chamberId)
                    stmt.setInt(2, pos.x)
                    stmt.setInt(3, pos.y)
                    stmt.setInt(4, pos.z)
                    stmt.executeQuery().use { rs -> rs.next() }
                }
            }
        } catch (e: Exception) {
            plugin.logger.warning("[ContainerLoot] hasTemplate failed: ${e.message}")
            false
        }
    }

    /** Counts a chamber's per-player container copies. */
    suspend fun countPlayerCopies(chamberId: Int): Int = withContext(Dispatchers.IO) {
        try {
            plugin.databaseManager.connection.use { conn ->
                conn.prepareStatement(
                    "SELECT COUNT(*) FROM ${tables.playerContainerLoot} WHERE chamber_id = ?"
                ).use { stmt ->
                    stmt.setInt(1, chamberId)
                    stmt.executeQuery().use { rs -> if (rs.next()) rs.getInt(1) else 0 }
                }
            }
        } catch (e: Exception) {
            plugin.logger.warning("[ContainerLoot] countPlayerCopies failed: ${e.message}")
            0
        }
    }

    /** Deletes every shared template for a chamber (they re-materialize on next access). Returns rows removed. */
    suspend fun clearTemplates(chamberId: Int): Int = withContext(Dispatchers.IO) {
        try {
            plugin.databaseManager.connection.use { conn ->
                conn.prepareStatement("DELETE FROM ${tables.containerTemplate} WHERE chamber_id = ?").use { stmt ->
                    stmt.setInt(1, chamberId)
                    stmt.executeUpdate()
                }
            }
        } catch (e: Exception) {
            plugin.logger.warning("[ContainerLoot] clearTemplates failed for chamber $chamberId: ${e.message}")
            0
        }
    }

    /** Deletes a single container's template. */
    suspend fun deleteTemplate(chamberId: Int, pos: ContainerPos): Boolean = withContext(Dispatchers.IO) {
        try {
            plugin.databaseManager.connection.use { conn ->
                conn.prepareStatement(
                    "DELETE FROM ${tables.containerTemplate} WHERE chamber_id = ? AND x = ? AND y = ? AND z = ?"
                ).use { stmt ->
                    stmt.setInt(1, chamberId)
                    stmt.setInt(2, pos.x)
                    stmt.setInt(3, pos.y)
                    stmt.setInt(4, pos.z)
                    stmt.executeUpdate() > 0
                }
            }
        } catch (e: Exception) {
            plugin.logger.warning("[ContainerLoot] deleteTemplate failed: ${e.message}")
            false
        }
    }

    /**
     * Drops every player's container copies for a chamber, fresh loot for
     * everyone after a reset. Shared templates are intentionally KEPT (op edits
     * persist across resets). Cheap no-op when the feature is unused. Returns
     * the number of copies removed.
     */
    suspend fun clearChamber(chamberId: Int): Int = withContext(Dispatchers.IO) {
        try {
            copies.clear(chamberId) {
                plugin.databaseManager.connection.use { conn ->
                    conn.prepareStatement("DELETE FROM ${tables.playerContainerLoot} WHERE chamber_id = ?").use { stmt ->
                        stmt.setInt(1, chamberId)
                        val n = stmt.executeUpdate()
                        if (n > 0 && plugin.config.getBoolean("debug.verbose-logging", false)) {
                            plugin.logger.info("[ContainerLoot] Cleared $n per-player container copies for chamber $chamberId")
                        }
                        n
                    }
                }
            }
        } catch (e: Exception) {
            plugin.logger.warning("[ContainerLoot] Clear failed for chamber $chamberId: ${e.message}")
            0
        } finally {
            closeOpenCopies(chamberId)
        }
    }

    /** Closes copies still open from before a clear, since what is left in them is no longer kept. */
    private fun closeOpenCopies(chamberId: Int) {
        if (!plugin.isEnabled) return
        for (player in plugin.server.onlinePlayers) {
            plugin.scheduler.runAtEntity(player, Runnable {
                val open = player.openInventory.topInventory.holder as? ContainerLootListener.CopyHolder
                if (open != null && open.chamberId == chamberId && open.round != round(chamberId)) player.closeInventory()
            })
        }
    }

    // ==== Encoding ====

    /**
     * Contents to and from text. Both live in [ItemArrayCodec], which the
     * chamber snapshots share, so the two cannot drift apart.
     */
    fun encodeContents(contents: Array<ItemStack?>): String =
        com.esmpfun.bettertrialchambers.utils.ItemArrayCodec.encode(contents)

    fun decodeContents(encoded: String): Array<ItemStack?>? =
        com.esmpfun.bettertrialchambers.utils.ItemArrayCodec.decode(encoded) { problem ->
            plugin.logger.warning("[ContainerLoot] $problem")
        }
}
