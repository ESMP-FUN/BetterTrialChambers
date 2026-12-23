package com.esmpfun.bettertrialchambers.managers

import kotlin.coroutines.resume
import com.esmpfun.bettertrialchambers.BetterTrialChambers
import com.esmpfun.bettertrialchambers.api.events.ChamberResetCompleteEvent
import com.esmpfun.bettertrialchambers.api.events.ChamberResetEvent
import com.esmpfun.bettertrialchambers.models.Chamber
import com.esmpfun.bettertrialchambers.utils.BlockRestorer
import com.esmpfun.bettertrialchambers.utils.MessageUtil
import com.esmpfun.bettertrialchambers.utils.PresetCooldownPolicy
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.entity.Item
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Player
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume

/**
 * Manages automatic chamber resets with warnings, player teleportation, and snapshot restoration.
 */
class ResetManager(private val plugin: BetterTrialChambers) {

    private val resetScope = CoroutineScope(Dispatchers.Default + SupervisorJob())
    private val scheduledResets = ConcurrentHashMap<Int, Job>()
    private val warningJobs = ConcurrentHashMap<Int, MutableList<Job>>()

    // Chambers with a reset currently running/queued, guards against the same
    // chamber being reset twice concurrently (e.g. the 60s scheduler re-firing).
    private val inProgress = ConcurrentHashMap.newKeySet<Int>()

    // Chambers that are due for reset but awaiting operator confirmation
    // (when global.reset-require-confirmation is on). Confirmed via /trial reset confirm.
    private val pendingResets = ConcurrentHashMap.newKeySet<Int>()

    // Throttles concurrent resets so a wave of due chambers can't all restore at
    // once and crater TPS. Permit count is read once (config reload needs a restart).
    private val resetGate by lazy {
        Semaphore(plugin.config.getInt("global.max-concurrent-resets", 1).coerceAtLeast(1))
    }
    private val resetStaggerMs: Long
        get() = plugin.config.getLong("global.reset-stagger-seconds", 5L).coerceAtLeast(0L) * 1000L

    // Which blocks are safe to stand on, and which will hurt you the moment you
    // land, now come from TeleportSafety. On 26.3 that reads the game's own
    // #dangerous_for_teleportation and #entities_can_teleport_to block tags; on
    // older servers it falls back to the hand-written list this replaced.

    /**
     * Starts monitoring and scheduling resets for all chambers.
     */
    fun startResetScheduler() {
        resetScope.launch {
            while (isActive) {
                try {
                    val before = pendingResets.size
                    val chambers = plugin.chamberManager.getAllChambers()
                    chambers.forEach { chamber ->
                        // Guarded per chamber. Without this, one chamber that
                        // throws took the rest of the round with it, and because
                        // the list always comes back in the same order, every
                        // chamber after it was never scheduled again. Silently,
                        // apart from a single console line a minute.
                        try {
                            scheduleResetIfNeeded(chamber)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            plugin.logger.severe(
                                "Could not work out when '${chamber.name}' should next reset: " +
                                    "${e.message}. Every other chamber is unaffected."
                            )
                        }
                    }
                    val newlyPending = pendingResets.size - before
                    if (newlyPending > 0) {
                        plugin.logger.info(
                            "$newlyPending chamber(s) due for reset, ${pendingResets.size} total awaiting confirmation. " +
                                "Use /trial reset pending to list, /trial reset confirm all to release."
                        )
                    }
                } catch (e: CancellationException) {
                    // The plugin is shutting down. Passed on rather than logged,
                    // so stopping the server does not report an error.
                    throw e
                } catch (e: Exception) {
                    plugin.logger.severe("Error in reset scheduler: ${e.message}")
                }

                // Check every minute
                delay(60000)
            }
        }

        plugin.logger.info("Reset scheduler started")
    }

    /**
     * Schedules a reset for a chamber if it's due.
     * If resetInterval is <= 0, automatic resets are disabled for this chamber.
     */
    private suspend fun scheduleResetIfNeeded(chamber: Chamber) {
        // Skip if already scheduled, currently resetting, or awaiting confirmation
        if (scheduledResets.containsKey(chamber.id)) return
        if (chamber.id in inProgress) return
        if (chamber.id in pendingResets) return

        // Skip paused chambers, they have no active behavior including auto-resets
        if (chamber.isPaused) return

        // Skip if automatic resets are disabled (resetInterval <= 0)
        if (chamber.resetInterval <= 0) {
            plugin.logger.fine("Automatic resets disabled for chamber ${chamber.name} (interval: ${chamber.resetInterval})")
            return
        }

        // With reset-after-first-loot, an untouched chamber never resets, and the
        // clock runs from its first loot rather than its last reset.
        val afterLoot = plugin.config.getBoolean("global.reset-after-first-loot", false)
        if (afterLoot && chamber.firstLootedAt == null) return
        val lastReset = (if (afterLoot) chamber.firstLootedAt else null) ?: chamber.lastReset ?: chamber.createdAt
        val resetIntervalMs = chamber.resetInterval * 1000
        val nextResetTime = lastReset + resetIntervalMs
        val now = System.currentTimeMillis()

        if (now >= nextResetTime) {
            // Due now, enqueue for confirmation or launch through the throttle.
            triggerScheduledReset(chamber)
        } else {
            // Schedule future reset
            val delayMs = nextResetTime - now
            val resetJob = resetScope.launch {
                // Schedule warnings
                scheduleWarnings(chamber, delayMs)

                delay(delayMs)
                // Remove ourselves BEFORE resetting so resetChamber's "cancel any
                // pending reset" can never cancel the coroutine we're running in.
                scheduledResets.remove(chamber.id)
                triggerScheduledReset(chamber)
            }

            scheduledResets[chamber.id] = resetJob
        }
    }

    /** Starts a chamber's reset clock the first time it is looted after a reset. */
    fun markLooted(chamberId: Int) {
        if (!plugin.config.getBoolean("global.reset-after-first-loot", false)) return
        resetScope.launch { plugin.chamberManager.setFirstLooted(chamberId, System.currentTimeMillis()) }
    }

    /**
     * Fire (or queue) a scheduled reset. When operator confirmation is required
     * the chamber is parked in [pendingResets] and admins are notified; otherwise
     * it's launched immediately through the concurrency/stagger throttle.
     */
    private fun triggerScheduledReset(chamber: Chamber) {
        if (plugin.config.getBoolean("global.reset-require-confirmation", false)) {
            if (pendingResets.add(chamber.id)) {
                notifyAdminsPending(chamber)
            }
        } else {
            resetScope.launch { resetChamber(chamber, reason = ChamberResetEvent.Reason.SCHEDULED) }
        }
    }

    private fun notifyAdminsPending(chamber: Chamber) {
        plugin.scheduler.runTask(Runnable {
            Bukkit.getOnlinePlayers()
                .filter { it.hasPermission("btc.admin.reset") }
                .forEach { p ->
                    p.sendMessage(plugin.getMessageComponent("reset-ready-notify", "chamber" to chamber.name))
                }
        })
    }

    /**
     * v1.7.2: cancels any scheduled reset, pending warnings, and pending
     * confirmation for a chamber. Called when a chamber is paused or deleted,
     * previously the queued warning messages ("resets in 30 seconds!") kept
     * firing for paused/deleted chambers, and a parked pending-confirmation
     * entry survived deletion.
     */
    fun cancelScheduledFor(chamberId: Int) {
        scheduledResets.remove(chamberId)?.cancel()
        warningJobs.remove(chamberId)?.forEach { it.cancel() }
        pendingResets.remove(chamberId)
    }

    /** Names of chambers currently awaiting reset confirmation. */
    fun pendingResetNames(): List<String> =
        pendingResets.mapNotNull { id -> plugin.chamberManager.getCachedChamberById(id)?.name }.sorted()

    /** Confirm a single pending reset; returns false if the chamber wasn't pending. */
    fun confirmReset(chamber: Chamber): Boolean {
        if (!pendingResets.remove(chamber.id)) return false
        resetScope.launch { resetChamber(chamber, reason = ChamberResetEvent.Reason.SCHEDULED) }
        return true
    }

    /** Confirm every pending reset; they queue through the throttle (staggered). Returns the count. */
    fun confirmAllResets(): Int {
        var n = 0
        pendingResets.toList().forEach { id ->
            if (pendingResets.remove(id)) {
                val chamber = plugin.chamberManager.getCachedChamberById(id) ?: return@forEach
                resetScope.launch { resetChamber(chamber, reason = ChamberResetEvent.Reason.SCHEDULED) }
                n++
            }
        }
        return n
    }

    /**
     * Schedules warning messages before reset.
     */
    private fun scheduleWarnings(chamber: Chamber, delayMs: Long) {
        val warningTimes = plugin.config.getIntegerList("global.reset-warning-times")
            .map { it * 1000L } // Convert to milliseconds

        val warnings = mutableListOf<Job>()

        warningTimes.forEach { warningTimeMs ->
            if (warningTimeMs < delayMs) {
                val warningDelay = delayMs - warningTimeMs
                val warningJob = resetScope.launch {
                    delay(warningDelay)
                    sendResetWarning(chamber, warningTimeMs / 1000)
                }
                warnings.add(warningJob)
            }
        }

        warningJobs[chamber.id] = warnings
    }

    /**
     * Sends a reset warning to all players in the chamber.
     */
    private fun sendResetWarning(chamber: Chamber, secondsRemaining: Long) {
        val timeString = MessageUtil.formatTimeSeconds(plugin, secondsRemaining)
        val message = plugin.getMessageComponent("chamber-reset-warning",
            "chamber" to chamber.label(),
            "time" to timeString
        )

        currentOf(chamber)?.getPlayersInside()?.forEach { player ->
            player.sendMessage(message)
        }
    }

    /**
     * The chamber as it is now. A countdown can run for days, and the exit, snapshot,
     * bounds or name may have been changed since it started.
     */
    private fun currentOf(chamber: Chamber): Chamber? = plugin.chamberManager.getCachedChamberById(chamber.id)

    /**
     * Resets a chamber completely.
     *
     * @param chamber The chamber to reset
     * @param initiatingPlayer Optional player who initiated the reset (for WorldEdit undo support)
     */
    suspend fun resetChamber(
        chamber: Chamber,
        initiatingPlayer: Player? = null,
        reason: ChamberResetEvent.Reason = ChamberResetEvent.Reason.MANUAL
    ): Boolean {
        if (!inProgress.add(chamber.id)) {
            // Visible (not fine) so admins running /trial reset see WHY it failed when the
            // previous attempt is still mid-restore (or got stuck and never released the slot).
            plugin.logger.warning(
                "Reset already in progress for chamber '${chamber.name}'; ignoring duplicate request. " +
                    "If this persists after a minute or two, restart the server to clear stuck state."
            )
            return false
        }
        return try {
            resetGate.withPermit {
                // Looked up only now: the chamber may have been edited, paused or deleted
                // during its countdown or while it waited its turn.
                val current = currentOf(chamber) ?: plugin.chamberManager.getChamberById(chamber.id)
                if (current == null) {
                    plugin.logger.info("Skipping the reset of '${chamber.name}', the chamber no longer exists.")
                    return@withPermit false
                }
                // An admin resetting a paused chamber by hand is deliberate, so only scheduled resets stop here.
                if (reason == ChamberResetEvent.Reason.SCHEDULED && current.isPaused) {
                    plugin.logger.info("Skipping scheduled reset for '${chamber.name}', the chamber is paused.")
                    return@withPermit false
                }
                doReset(current, initiatingPlayer, reason).also {
                    // Space resets out so a backlog drains gradually instead of all at once.
                    if (resetStaggerMs > 0L) delay(resetStaggerMs)
                }
            }
        } finally {
            inProgress.remove(chamber.id)
        }
    }

    private suspend fun doReset(
        chamber: Chamber,
        initiatingPlayer: Player?,
        reason: ChamberResetEvent.Reason
    ): Boolean = withContext(Dispatchers.IO) {
        plugin.logger.info("Resetting chamber: ${chamber.name}")

        // Fire pre-reset event; listeners may abort.
        val preEvent = ChamberResetEvent(chamber, reason, initiatingPlayer)
        plugin.server.pluginManager.callEvent(preEvent)
        if (preEvent.isCancelled) {
            plugin.logger.info("Chamber reset cancelled by listener: ${chamber.name}")
            return@withContext false
        }

        val resetStart = System.currentTimeMillis()
        var blocksRestored = 0

        try {
            // Cancel any OTHER pending reset/warnings for this chamber. A scheduled
            // job removes itself from the map before calling us (see scheduleResetIfNeeded),
            // so this can never cancel the coroutine we're currently running in.
            scheduledResets.remove(chamber.id)?.cancel()
            warningJobs.remove(chamber.id)?.forEach { it.cancel() }
            pendingResets.remove(chamber.id)

            // Captured BEFORE Step 1 empties the chamber, by the time the completion
            // message fires at the end of this method, everyone has been teleported out
            // and getPlayersInside() returns nothing.
            val resetAudience = captureResetAudience(chamber)

            // Step 0: Strip Trial/Bad Omen from players inside so it doesn't carry into the next
            // cycle. Independent of teleport, works even when players stay in the chamber.
            if (plugin.config.getBoolean("reset.clear-trial-omen-effect", true)) {
                clearTrialOmen(chamber)
            }

            // Step 1: Teleport players out
            if (plugin.config.getBoolean("global.teleport-players-on-reset", true)) {
                teleportPlayersOut(chamber)
            }

            // Step 2: Clear entities
            clearEntities(chamber)

            // Step 2b: Clear any active spawner waves (removes lingering boss bars)
            plugin.spawnerWaveManager.clearWavesInChamber(chamber)

            // Step 3: Restore from snapshot
            // v1.4.0: ChamberResetEvent.snapshotOverride lets listeners substitute
            // a different snapshot for this reset cycle (premium / schematic
            // injection use case). Falls back to the on-disk snapshot if the
            // override fails to load.
            val overrideBytes = preEvent.snapshotOverride
            if (overrideBytes != null) {
                val overrideBlocks = plugin.snapshotManager.loadSnapshotFromBytes(overrideBytes, chamber.name)
                if (overrideBlocks != null) {
                    restoreFromSnapshotBlocks(chamber, overrideBlocks, initiatingPlayer)
                    blocksRestored = overrideBlocks.size
                } else {
                    plugin.logger.warning(
                        "Snapshot override for chamber ${chamber.name} failed to load, falling back to on-disk snapshot"
                    )
                    val snapshotFile = chamber.getSnapshotFile()
                    if (snapshotFile != null && snapshotFile.exists()) {
                        blocksRestored = restoreFromSnapshot(chamber, snapshotFile, initiatingPlayer)
                    } else {
                        plugin.logger.warning("No on-disk snapshot found for chamber ${chamber.name}, skipping block restoration")
                    }
                }
            } else {
                val snapshotFile = chamber.getSnapshotFile()
                if (snapshotFile != null && snapshotFile.exists()) {
                    // restoreFromSnapshot now suspends until every region-thread batch
                    // finishes, so spawner reset (Step 4) and vault cooldown clear
                    // (Step 6) are guaranteed to act on the restored blocks.
                    // v1.7.2: report the real restored count (was chamber.getVolume(),
                    // which inflated ChamberResetCompleteEvent.blocksRestored).
                    blocksRestored = restoreFromSnapshot(chamber, snapshotFile, initiatingPlayer)
                } else {
                    plugin.logger.warning("No snapshot found for chamber ${chamber.name}, skipping block restoration")
                }
            }

            // Step 4: Reset trial spawners (clear tracked players so they drop keys again)
            // This runs AFTER block restoration completes to apply config-based cooldown
            if (plugin.config.getBoolean("reset.reset-trial-spawners", true)) {
                resetTrialSpawners(chamber)
            }

            // Step 5: Update last reset time and clear the auto-pause destruction counter
            // so a reset chamber starts counting from zero again.
            val now = System.currentTimeMillis()
            plugin.chamberManager.updateLastReset(chamber.id, now)
            plugin.chamberManager.setFirstLooted(chamber.id, null)
            plugin.chamberManager.resetDestructionCounter(chamber.id)

            // Step 6: Optionally reset vault cooldowns (defaults to true for vanilla behavior)
            if (plugin.config.getBoolean("reset.reset-vault-cooldowns", true)) {
                val vaults = plugin.vaultManager.getVaultsForChamber(chamber.id)
                vaults.forEach { vault ->
                    plugin.vaultManager.resetAllCooldowns(vault.id)
                }
            }

            // v1.5.7: per-player container-loot copies reset with the chamber,
            // everyone gets fresh chest loot next cycle. No-op when unused.
            // Untouched containers then roll the vanilla loot table fresh on next
            // open (each player independently); OP overrides persist. No reset-time
            // re-roll needed, freshness is inherent to the per-player model (v1.6.3).
            plugin.containerLootManager.clearChamber(chamber.id)

            // Send completion message if broadcasts are enabled globally and for this chamber.
            //
            // v2.0.4: this used to go to every online player on the server. The message
            // carries no chamber name, so for anyone who wasn't in the chamber it was an
            // unidentifiable line of chat, and on servers with many auto-discovered
            // chambers the staggered resets turned that into a steady drip of noise.
            // It now defaults to the players who were actually in the chamber.
            val globalAlerts = plugin.config.getBoolean("global.reset-complete-alert", true)
            if (globalAlerts && chamber.broadcastResetComplete) {
                val serverWide = plugin.config
                    .getString("global.reset-complete-audience", "chamber")
                    .equals("server", ignoreCase = true)
                val requiredPermission = plugin.config
                    .getString("global.reset-complete-permission", "")
                    ?.takeIf { it.isNotBlank() }

                plugin.scheduler.runTask(Runnable {
                    // {chamber} is offered even though the shipped default text doesn't use
                    // it, existing messages.yml files keep their wording, and anyone who
                    // wants the name (particularly in server-wide mode) can add it.
                    val message = plugin.getMessageComponent(
                        "chamber-reset-complete",
                        "chamber" to chamber.label()
                    )
                    Bukkit.getOnlinePlayers()
                        .filter { serverWide || it.uniqueId in resetAudience }
                        .filter { requiredPermission == null || it.hasPermission(requiredPermission) }
                        .forEach { it.sendMessage(message) }
                })
            }

            plugin.logger.info("Chamber ${chamber.name} reset successfully")

            // Rewriting every block in the chamber pulls that whole part of the map into
            // memory, and on a chamber nobody is standing in the server would otherwise
            // keep it there. Now that the spawner and vault work above is finished with
            // those blocks, hand them back. Chunks still in use are left alone.
            chamber.getWorld()?.let { world ->
                com.esmpfun.bettertrialchambers.utils.RegionUtil.releaseChunks(
                    plugin, world, chamber.minX, chamber.minZ, chamber.maxX, chamber.maxZ
                )
            }

            // Fire post-reset event for downstream consumers.
            val durationMs = System.currentTimeMillis() - resetStart
            plugin.server.pluginManager.callEvent(
                ChamberResetCompleteEvent(chamber, durationMs, blocksRestored)
            )
            true

        } catch (e: CancellationException) {
            // Don't swallow coroutine cancellation (e.g. plugin disable) as a "failure".
            plugin.logger.warning("Chamber reset for ${chamber.name} was cancelled before completing (likely shutdown or a pre-empting reset).")
            throw e
        } catch (e: Throwable) {
            // Throwable, not Exception: a soft-dependency class compiled for a newer
            // Java than the runtime throws LinkageError (UnsupportedClassVersionError),
            // which an Exception catch misses, the reset would then die silently with
            // no success/failure feedback. Report it and return false so callers can
            // tell the operator. CancellationException is rethrown above.
            plugin.logger.severe("Failed to reset chamber ${chamber.name}: ${e.javaClass.simpleName}: ${e.message}")
            e.printStackTrace()
            com.esmpfun.bettertrialchambers.integrations.MetricsService.reportHandled(
                e, "chamber-reset",
                "volume" to chamber.getVolume(),
                "reason" to reason.name,
                "manual" to (initiatingPlayer != null),
            )
            false
        }
    }

    /**
     * Removes Trial Omen and Bad Omen from players currently inside [chamber]. Fire-and-forget,
     * Folia-correct (per-entity scheduling). Uses the registry lookup so it degrades cleanly on
     * server versions without the effect rather than referencing a constant by name.
     */
    private fun clearTrialOmen(chamber: Chamber) {
        val trialOmen = com.esmpfun.bettertrialchambers.utils.Registries.potionEffect("trial_omen")
        val badOmen = com.esmpfun.bettertrialchambers.utils.Registries.potionEffect("bad_omen")
        if (trialOmen == null && badOmen == null) return
        plugin.scheduler.runTask(Runnable {
            chamber.getPlayersInside().forEach { player ->
                plugin.scheduler.runAtEntity(player, Runnable {
                    trialOmen?.let { player.removePotionEffect(it) }
                    badOmen?.let { player.removePotionEffect(it) }
                })
            }
        })
    }

    /**
     * Snapshots who is inside the chamber, as UUIDs, for the completion message.
     *
     * Read on the scheduler thread (same as [clearTrialOmen]) rather than straight off
     * the IO dispatcher this reset runs on, `World.getPlayers()` is Bukkit state and
     * isn't safe to touch from an arbitrary thread on Folia. UUIDs rather than Player
     * references, so a player who disconnects mid-reset can't be messaged through a
     * stale handle.
     */
    private suspend fun captureResetAudience(chamber: Chamber): Set<java.util.UUID> =
        suspendCancellableCoroutine { continuation ->
            plugin.scheduler.runTask(Runnable {
                val ids = try {
                    chamber.getPlayersInside().map { it.uniqueId }.toSet()
                } catch (e: Exception) {
                    plugin.logger.warning("Could not capture reset audience for '${chamber.name}': ${e.message}")
                    emptySet()
                }
                continuation.resume(ids)
            })
        }

    /**
     * Teleports all players out of the chamber.
     * Folia compatible: Uses entity-based scheduling for player teleportation.
     * CRITICAL FIX: Added timeout to prevent hanging coroutines.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    private suspend fun teleportPlayersOut(chamber: Chamber) {
        withTimeout(5000) {  // 5 second timeout
            // Get players list on global/main thread first
            suspendCancellableCoroutine<Unit> { continuation ->
                plugin.scheduler.runTask(Runnable {
                    try {
                        val players = chamber.getPlayersInside()
                        if (players.isEmpty()) {
                            continuation.resume(Unit)
                            return@Runnable
                        }

                        val teleportMode = plugin.config.getString("global.teleport-location", "EXIT_POINT")
                        var remaining = players.size

                        // Teleport each player on their own region thread (Folia compatible)
                        players.forEach { player ->
                            plugin.scheduler.runAtEntity(player, Runnable {
                                val destination = when (teleportMode) {
                                    "EXIT_POINT" -> chamber.getExitLocation() ?: getOutsideLocation(chamber, player.location)
                                    "OUTSIDE_BOUNDS" -> getOutsideLocation(chamber, player.location)
                                    "WORLD_SPAWN" -> player.world.spawnLocation
                                    else -> chamber.getExitLocation() ?: player.world.spawnLocation
                                }

                                // teleportAsync is required on Folia/Luminol; sync teleport throws in region threads.
                                // Use whenComplete (not thenRun) so a failed/cancelled teleport still decrements
                                // remaining instead of stalling until the 5s timeout aborts the whole reset.
                                player.teleportAsync(destination).whenComplete { ok, err ->
                                    if (err == null && ok == true) {
                                        player.sendMessage(plugin.getMessageComponent("teleported-to-exit", "chamber" to chamber.label()))
                                    }
                                    synchronized(this) {
                                        remaining--
                                        if (remaining == 0 && continuation.isActive) {
                                            continuation.resume(Unit)
                                        }
                                    }
                                }
                            }, Runnable {
                                // Player retired/removed - still count as done
                                synchronized(this) {
                                    remaining--
                                    if (remaining == 0) {
                                        continuation.resume(Unit)
                                    }
                                }
                            })
                        }
                    } catch (e: Exception) {
                        continuation.resumeWith(Result.failure(e))
                    }
                })
            }
        }
    }

    /**
     * Finds a safe standing location just OUTSIDE the chamber's horizontal bounds.
     *
     * The old version scanned the chamber's CENTRE column (inside the structure)
     * and returned `y+2` above the first solid block without checking the
     * destination was actually open, so players were teleported into the
     * ceiling/walls and suffocated. This scans columns a couple of blocks beyond
     * each edge and requires solid ground with two passable, non-liquid cells
     * above it before accepting a spot.
     */
    private fun getOutsideLocation(chamber: Chamber, currentLocation: Location): Location {
        val world = chamber.getWorld() ?: return currentLocation
        val midX = (chamber.minX + chamber.maxX) / 2
        val midZ = (chamber.minZ + chamber.maxZ) / 2
        val startY = (chamber.maxY + 6).coerceAtMost(world.maxHeight - 2)

        val columns = listOf(
            chamber.maxX + 2 to midZ,
            chamber.minX - 2 to midZ,
            midX to chamber.maxZ + 2,
            midX to chamber.minZ - 2,
        )
        for ((x, z) in columns) {
            val feetY = findSafeStandY(world, x, z, startY)
            if (feetY != null) return Location(world, x + 0.5, feetY.toDouble(), z + 0.5)
        }

        plugin.logger.warning("No safe ground found outside chamber ${chamber.name}, using world spawn")
        return world.spawnLocation
    }

    /** Scan column (x,z) downward for solid ground with two passable cells above; returns the feet Y, or null. */
    private fun findSafeStandY(world: org.bukkit.World, x: Int, z: Int, startY: Int): Int? {
        var y = startY
        while (y > world.minHeight + 1) {
            val below = world.getBlockAt(x, y - 1, z)
            val feet = world.getBlockAt(x, y, z)
            val head = world.getBlockAt(x, y + 1, z)
            if (com.esmpfun.bettertrialchambers.utils.TeleportSafety.isSafeStandingSpot(
                    below = below.type,
                    feetPassable = feet.isPassable, feetLiquid = feet.isLiquid,
                    headPassable = head.isPassable, headLiquid = head.isLiquid,
                )
            ) {
                return y
            }
            y--
        }
        return null
    }

    /**
     * Clears entities from the chamber.
     * Folia compatible: Uses location-based scheduling for entity removal.
     * CRITICAL FIX: Added timeout to prevent hanging coroutines.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    private suspend fun clearEntities(chamber: Chamber) {
        withTimeout(5000) {  // 5 second timeout
            // Use a representative location in the chamber for region scheduling
            val chamberCenter = Location(
                chamber.getWorld(),
                (chamber.minX + chamber.maxX) / 2.0,
                (chamber.minY + chamber.maxY) / 2.0,
                (chamber.minZ + chamber.maxZ) / 2.0
            )

            suspendCancellableCoroutine<Unit> { continuation ->
                plugin.scheduler.runAtLocation(chamberCenter, Runnable {
                    try {
                        val entities = chamber.getEntitiesInside()

                        entities.forEach { entity ->
                            when {
                                // Armour stands and displays count as living things to
                                // the server, so without this they were swept away with
                                // the mobs on every reset and never came back.
                                // Decorations are handled by the restore instead.
                                com.esmpfun.bettertrialchambers.utils.DecorationEntities.isDecoration(entity) -> {
                                    // left alone here
                                }
                                entity is Item && plugin.config.getBoolean("reset.clear-ground-items", true) -> {
                                    entity.remove()
                                }
                                entity is LivingEntity && entity !is Player -> {
                                    val removeSpawnerMobs = plugin.config.getBoolean("reset.remove-spawner-mobs", true)
                                    val removeNonChamberMobs = plugin.config.getBoolean("reset.remove-non-chamber-mobs", false)
                                    val isChamberHostile = plugin.spawnerWaveManager.isWaveMob(entity) ||
                                        (entity is org.bukkit.entity.Enemy && (entity !is org.bukkit.entity.Tameable || !entity.isTamed))
                                    val shouldRemove = removeNonChamberMobs || (removeSpawnerMobs && isChamberHostile)

                                    if (shouldRemove) {
                                        entity.remove()
                                    }
                                }
                            }
                        }
                        continuation.resume(Unit)
                    } catch (e: Exception) {
                        continuation.resumeWith(Result.failure(e))
                    }
                })
            }
        }
    }

    /**
     * Resets all trial spawners in a chamber.
     * CRITICAL: This clears tracked players so spawners can be reactivated
     * and will drop trial keys again (50% chance per player per vanilla behavior).
     *
     * Folia compatible: Uses location-based scheduling.
     *
     * @param chamber The chamber to reset spawners in
     * @param cooldownMinutesOverride Optional per-chamber cooldown override (null = use global config)
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    private suspend fun resetTrialSpawners(chamber: Chamber, cooldownMinutesOverride: Int? = null) {
        val world = chamber.getWorld() ?: return

        val resetOminous = plugin.config.getBoolean("reset.reset-ominous-spawners", true)

        // Get cooldown setting: per-chamber override > global config > vanilla default (-1)
        // Sentinel -2 = "match chamber reset interval" (clamped to >= 0 minutes).
        val rawCooldown = cooldownMinutesOverride
            ?: chamber.spawnerCooldownMinutes
            ?: plugin.config.getInt("reset.spawner-cooldown-minutes", -1)
        val cooldownMinutes = if (rawCooldown == -2) {
            (chamber.resetInterval / 60L).toInt().coerceAtLeast(0)
        } else rawCooldown

        val verboseLogging = plugin.config.getBoolean("debug.verbose-logging", false)
        if (verboseLogging) {
            plugin.logger.info("[SpawnerReset] Chamber: ${chamber.name}, cooldownMinutes: $cooldownMinutes " +
                "(override: $cooldownMinutesOverride, perChamber: ${chamber.spawnerCooldownMinutes}, " +
                "config: ${plugin.config.getInt("reset.spawner-cooldown-minutes", -1)})")
        }

        // v1.7.0: scan in X-slice batches (one scheduled task each, 10s timeout PER BATCH)
        // so a multi-million-block chamber can't freeze a tick or trip the old whole-scan
        // timeout. Small chambers still complete in a single batch, as before.
        val sizeY = chamber.maxY - chamber.minY + 1
        val sizeZ = chamber.maxZ - chamber.minZ + 1
        val sliceBlocks = maxOf(1, sizeY * sizeZ)
        val slicesPerBatch = maxOf(1, ChamberManager.VOLUME_SCAN_BLOCKS_PER_BATCH / sliceBlocks)
        val midY = (chamber.minY + chamber.maxY) / 2.0
        val midZ = (chamber.minZ + chamber.maxZ) / 2.0

        var resetCount = 0
        var xStart = chamber.minX
        while (xStart <= chamber.maxX) {
            val xEnd = minOf(xStart + slicesPerBatch - 1, chamber.maxX)
            val batchStartX = xStart
            val batchCount = try {
                withTimeout(10000) {
                    suspendCancellableCoroutine<Int> { continuation ->
                        plugin.scheduler.runAtLocation(Location(world, (batchStartX + xEnd) / 2.0, midY, midZ), Runnable {
                            try {
                                var batchResets = 0
                                // Scan this slice for trial spawners
                                for (x in batchStartX..xEnd) {
                                    for (y in chamber.minY..chamber.maxY) {
                                        for (z in chamber.minZ..chamber.maxZ) {
                                            val block = world.getBlockAt(x, y, z)
                                    if (block.type == Material.TRIAL_SPAWNER) {
                                        // Put it back in the spawner index while we are
                                        // here. The index is kept up to date by watching
                                        // players break and place blocks, and a reset does
                                        // neither: it writes the blocks straight into the
                                        // world. So a spawner that had been broken and was
                                        // just restored was missing from the index, and
                                        // the boss bar and wave tracking stayed dead for it
                                        // until something happened to reload the chunk.
                                        // This scan already visits every spawner in the
                                        // chamber, on the right thread, so it costs nothing
                                        // to say so here.
                                        plugin.trialSpawnerIndex.add(world, block.x, block.y, block.z)

                                        val state = block.state
                                        if (state is org.bukkit.block.TrialSpawner) {
                                            val oldCooldown = state.cooldownLength

                                            // A preset that declares its own `target-cooldown-length` keeps it;
                                            // one that omits it follows this chamber/global setting. Turning on
                                            // `reset.spawner-cooldown-overrides-presets` forces every spawner onto
                                            // the global setting. Same rule as the wild-spawner cooldown paths.
                                            // Tracking/state clearing below still applies either way, only the
                                            // cooldown LENGTH override is skipped.
                                            val isPresetSpawner = PresetCooldownPolicy.keepsOwnCooldown(plugin, state)

                                            // Clear tracked players - KEY fix for trial key drops!
                                            state.trackedPlayers.forEach { player ->
                                                state.stopTrackingPlayer(player)
                                            }

                                            // Clear tracked entities (spawned mobs)
                                            state.trackedEntities.forEach { entity ->
                                                state.stopTrackingEntity(entity)
                                            }

                                            // Optionally reset ominous spawners back to normal
                                            if (resetOminous && state.isOminous) {
                                                state.isOminous = false
                                            }

                                            // Apply custom cooldown LENGTH (duration of future cooldowns) if configured
                                            // -1 = vanilla default (don't change)
                                            // 0 = no cooldown (immediate reactivation)
                                            // >0 = custom cooldown in minutes
                                            if (cooldownMinutes >= 0 && !isPresetSpawner) {
                                                val cooldownTicks = cooldownMinutes * 60 * 20 // minutes to ticks
                                                state.cooldownLength = cooldownTicks

                                                if (verboseLogging) {
                                                    plugin.logger.info("[SpawnerReset] Spawner at ${block.x},${block.y},${block.z}: " +
                                                        "cooldown $oldCooldown -> $cooldownTicks ticks (${cooldownMinutes}m)")
                                                }
                                            } else if (isPresetSpawner && verboseLogging && cooldownMinutes >= 0) {
                                                plugin.logger.info("[SpawnerReset] Spawner at ${block.x},${block.y},${block.z}: " +
                                                    "preset-sourced, keeping its target-cooldown-length ($oldCooldown ticks)")
                                            }

                                            // Clear the LEFTOVER active cooldown + pending spawn timer so the spawner
                                            // is actually READY immediately after the reset. `cooldownLength` (set above)
                                            // controls how long it rests AFTER players defeat the next wave.
                                            // Guarded: setCooldownEnd/setNextSpawnAttempt are newer TrialSpawner API, so a
                                            // Paper 1.21.1 server degrades to the tracked-player clear rather than aborting.
                                            runCatching {
                                                state.nextSpawnAttempt = 0L
                                                state.cooldownEnd = 0L
                                            }

                                            // Commit changes
                                            state.update(true, false)

                                            // Verify the change was applied (debug)
                                            if (verboseLogging && cooldownMinutes >= 0 && !isPresetSpawner) {
                                                val newState = block.state as? org.bukkit.block.TrialSpawner
                                                val actualCooldown = newState?.cooldownLength ?: -1
                                                val cooldownTicks = cooldownMinutes * 60 * 20
                                                if (actualCooldown != cooldownTicks) {
                                                    plugin.logger.warning("[SpawnerReset] MISMATCH! Expected $cooldownTicks but got $actualCooldown")
                                                }
                                            }

                                            batchResets++
                                        }
                                    }
                                }
                            }
                        }
                                continuation.resume(batchResets)
                            } catch (e: Exception) {
                                plugin.logger.warning("Error resetting trial spawners: ${e.message}")
                                continuation.resume(0)  // Don't fail the whole reset
                            }
                        })
                    }
                }
            } catch (_: kotlinx.coroutines.TimeoutCancellationException) {
                plugin.logger.warning("Trial-spawner reset batch timed out in chamber ${chamber.name} (x $batchStartX..$xEnd), continuing")
                0
            }
            resetCount += batchCount
            xStart = xEnd + 1
        }

        if (resetCount > 0) {
            val cooldownInfo = when {
                cooldownMinutes < 0 -> "vanilla default"
                cooldownMinutes == 0 -> "no cooldown (0 ticks)"
                else -> "${cooldownMinutes}m cooldown (${cooldownMinutes * 60 * 20} ticks)"
            }
            plugin.logger.info("Reset $resetCount trial spawners in chamber ${chamber.name} ($cooldownInfo)")
        }
    }

    /**
     * Restores the chamber from a snapshot.
     *
     * @param chamber The chamber being restored
     * @param snapshotFile The snapshot file to restore from
     * @param initiatingPlayer Optional player who initiated the restoration (for WorldEdit undo support)
     */
    /** @return the number of blocks actually restored (0 when the snapshot failed to load). */
    /**
     * Builds the console progress reporter used while a chamber's blocks are put back.
     *
     * Reports at every 10% of the way through, so a reset is always about nine lines
     * whatever the chamber's size. It used to report once per batch of blocks, which on
     * a million-block chamber meant well over a thousand near-identical lines scrolling
     * past, server owners reasonably read that as the reset being stuck in a loop.
     *
     * That old rule was unreliable too: it only reported when a batch happened to finish
     * on an exact multiple of 1000 blocks, so changing `global.blocks-per-tick` could
     * silence progress reporting almost entirely.
     *
     * A reset that genuinely restarts is still easy to spot, the "Restoring chamber
     * <name> from snapshot" line above appears once per attempt.
     */
    private fun restoreProgressLogger(chamberName: String): (Int, Int) -> Unit {
        // onProgress is invoked from region threads, so the last-reported milestone is
        // held atomically: whichever thread first reaches a new 10% mark reports it once.
        val lastTenth = java.util.concurrent.atomic.AtomicInteger(0)
        return { processed, total ->
            if (total > 0) {
                val tenth = (processed.toLong() * 10 / total).toInt()
                if (tenth in 1..9 && tenth > lastTenth.getAndAccumulate(tenth, ::maxOf)) {
                    plugin.logger.info("Restoring $chamberName: ${tenth * 10}% ($processed/$total blocks)")
                }
            }
        }
    }

    private suspend fun restoreFromSnapshot(chamber: Chamber, snapshotFile: File, initiatingPlayer: Player? = null): Int {
        plugin.logger.info("Restoring chamber ${chamber.name} from snapshot")

        // Pass 1: migrate legacy-format files in place, then collect just the
        // snapshot's coverage (packed positions + bounds), the whole snapshot
        // is never held in memory; blocks stream off disk in pass 2.
        val scan = plugin.snapshotManager.prepareAndScan(snapshotFile)
        if (scan == null || scan.blockCount == 0) {
            plugin.logger.severe("Failed to load snapshot for chamber ${chamber.name}")
            return 0
        }

        val blockRestorer = BlockRestorer(plugin)

        // Snapshots skip air on capture, so restoring alone can't revert blocks
        // a player ADDED into formerly-empty cells (lava, cobble, etc.). Clear
        // those first; disable via reset.clear-added-blocks if a server
        // intentionally lets players build inside chambers.
        //
        // SAFETY: the clear region is the INTERSECTION of the chamber bounds and
        // the region the snapshot was taken from. If the chamber AABB grew after
        // capture (e.g. a discovery merge), clearing the full chamber bounds would
        // wipe everything in the annexed volume that the snapshot can't put back,
        // terrain, builds, the lot. Never clear ground the snapshot doesn't cover.
        //
        // A file written before the format recorded that region falls back to the
        // box its blocks sit in, which is all it can say. That understates the
        // capture wherever the chamber has air along an edge, so it clears less
        // than it could - never more - and says nothing about it.
        if (plugin.config.getBoolean("reset.clear-added-blocks", true)) {
            val world = chamber.getWorld()
            if (world != null) {
                val captured = scan.captured
                val snapMinX = captured?.minX ?: scan.minX
                val snapMinY = captured?.minY ?: scan.minY
                val snapMinZ = captured?.minZ ?: scan.minZ
                val snapMaxX = captured?.maxX ?: scan.maxX
                val snapMaxY = captured?.maxY ?: scan.maxY
                val snapMaxZ = captured?.maxZ ?: scan.maxZ
                if (captured != null && (
                        snapMinX > chamber.minX || snapMinY > chamber.minY || snapMinZ > chamber.minZ ||
                            snapMaxX < chamber.maxX || snapMaxY < chamber.maxY || snapMaxZ < chamber.maxZ
                        )
                ) {
                    plugin.logger.warning(
                        "Snapshot for chamber ${chamber.name} covers a smaller region than the chamber " +
                            "bounds (chamber likely grew after capture). Clearing only the snapshot-covered " +
                            "region; run /trial snapshot create ${chamber.name} to recapture the full bounds."
                    )
                }
                val clrMinX = maxOf(chamber.minX, snapMinX)
                val clrMinY = maxOf(chamber.minY, snapMinY)
                val clrMinZ = maxOf(chamber.minZ, snapMinZ)
                val clrMaxX = minOf(chamber.maxX, snapMaxX)
                val clrMaxY = minOf(chamber.maxY, snapMaxY)
                val clrMaxZ = minOf(chamber.maxZ, snapMaxZ)
                if (clrMinX <= clrMaxX && clrMinY <= clrMaxY && clrMinZ <= clrMaxZ) {
                    blockRestorer.clearAddedBlocks(
                        world,
                        clrMinX, clrMinY, clrMinZ,
                        clrMaxX, clrMaxY, clrMaxZ,
                        scan.sortedPositions,
                    )
                }
            }
        }

        val batchSize = plugin.config.getInt("global.blocks-per-tick", 500)

        // Fast path: FastAsyncWorldEdit for scheduled (no-player) resets, to smooth out
        // the lag of large restores. Paper-only; manual resets keep the BlockRestorer
        // path so //undo still works. Falls back to BlockRestorer on any failure.
        if (initiatingPlayer == null &&
            plugin.config.getBoolean("global.use-fawe", false) &&
            com.esmpfun.bettertrialchambers.utils.FaweResetPlacer.isAvailable(plugin)
        ) {
            val faweSession = com.esmpfun.bettertrialchambers.utils.FaweResetPlacer(plugin).Session()
            val faweDecorations = mutableListOf<com.esmpfun.bettertrialchambers.utils.DecorationEntities.Captured>()
            try {
                val streamed = plugin.snapshotManager.streamSnapshotBlocks(
                    snapshotFile, batchSize, onEntity = { faweDecorations.add(it) },
                ) { batch ->
                    faweSession.placeBatch(batch)
                }
                if (streamed != null) {
                    faweSession.finish()
                    restoreDecorations(chamber, faweDecorations)
                    plugin.logger.info("Restored $streamed blocks for chamber ${chamber.name} (FAWE)")
                    return streamed
                }
                faweSession.discard()
            } catch (e: Exception) {
                faweSession.discard()
                plugin.logger.warning("FAWE reset failed for ${chamber.name}, falling back to batched restore: ${e.message}")
            }
        }

        // Pass 2: stream blocks off disk straight onto region threads.
        val session = blockRestorer.StreamingSession(
            expectedTotal = scan.blockCount,
            onProgress = restoreProgressLogger(chamber.name),
            initiatingPlayer = initiatingPlayer
        )
        val decorations = mutableListOf<com.esmpfun.bettertrialchambers.utils.DecorationEntities.Captured>()
        val streamed = plugin.snapshotManager.streamSnapshotBlocks(
            snapshotFile, batchSize, onEntity = { decorations.add(it) },
        ) { batch ->
            session.submitBatch(batch)
        }
        val restored = session.finish()
        restoreDecorations(chamber, decorations)
        if (streamed == null) {
            plugin.logger.severe("Snapshot stream for chamber ${chamber.name} failed after $restored blocks")
            return restored
        }
        plugin.logger.info("Restored $restored blocks for chamber ${chamber.name}")
        return restored
    }

    /**
     * Puts the chamber's decorations back: item frames, paintings, armour
     * stands, displays and cushions.
     *
     * Runs after the blocks are down, because an item frame needs the block it
     * hangs on to exist first. Anything of that kind still standing in the
     * chamber is cleared before the saved ones go in, so repeated resets cannot
     * stack up copies.
     *
     * A snapshot taken before decorations were recorded has none, and this then
     * does nothing at all rather than clearing what is there. That matters:
     * otherwise upgrading would delete the decorations out of every chamber
     * whose snapshot predates the change.
     */
    private suspend fun restoreDecorations(
        chamber: Chamber,
        saved: List<com.esmpfun.bettertrialchambers.utils.DecorationEntities.Captured>,
    ) {
        if (saved.isEmpty()) return
        val world = chamber.getWorld() ?: return
        val centre = Location(
            world,
            (chamber.minX + chamber.maxX) / 2.0,
            (chamber.minY + chamber.maxY) / 2.0,
            (chamber.minZ + chamber.maxZ) / 2.0,
        )
        val placed = suspendCancellableCoroutine<Int> { continuation ->
            plugin.scheduler.runAtLocation(centre, Runnable {
                continuation.resume(
                    runCatching {
                        com.esmpfun.bettertrialchambers.utils.DecorationEntities.restore(
                            plugin.server, world, chamber.getEntitiesInside(), saved, plugin.logger,
                        )
                    }.getOrElse {
                        plugin.logger.warning(
                            "Could not put the decorations back in ${chamber.name}: ${it.message}"
                        )
                        0
                    }
                )
            })
        }
        if (placed > 0) plugin.logger.info("Put back $placed decoration(s) in ${chamber.name}")
    }

    /**
     * Shared block-restoration tail used by both the on-disk path and the
     * v1.4.0 [ChamberResetEvent.snapshotOverride] path. Suspends until every
     * region-thread batch completes.
     */
    private suspend fun restoreFromSnapshotBlocks(
        chamber: Chamber,
        snapshot: Map<org.bukkit.Location, com.esmpfun.bettertrialchambers.models.BlockSnapshot>,
        initiatingPlayer: Player? = null
    ) {
        val blockRestorer = BlockRestorer(plugin)

        // Snapshots skip air on capture, so restoreBlocks alone can't revert
        // blocks a player ADDED into formerly-empty cells (lava, cobble, etc.).
        // Clear those first; disable via reset.clear-added-blocks if a server
        // intentionally lets players build inside chambers.
        //
        // SAFETY: the clear region is the INTERSECTION of the chamber bounds and
        // the snapshot's own coverage. If the chamber AABB grew after capture
        // (e.g. a discovery merge), clearing the full chamber bounds would wipe
        // everything in the annexed volume that the snapshot can't put back,
        // terrain, builds, the lot. Never clear ground the snapshot doesn't cover.
        if (plugin.config.getBoolean("reset.clear-added-blocks", true) && snapshot.isNotEmpty()) {
            val world = chamber.getWorld()
            if (world != null) {
                var snapMinX = Int.MAX_VALUE; var snapMinY = Int.MAX_VALUE; var snapMinZ = Int.MAX_VALUE
                var snapMaxX = Int.MIN_VALUE; var snapMaxY = Int.MIN_VALUE; var snapMaxZ = Int.MIN_VALUE
                for (loc in snapshot.keys) {
                    if (loc.blockX < snapMinX) snapMinX = loc.blockX
                    if (loc.blockY < snapMinY) snapMinY = loc.blockY
                    if (loc.blockZ < snapMinZ) snapMinZ = loc.blockZ
                    if (loc.blockX > snapMaxX) snapMaxX = loc.blockX
                    if (loc.blockY > snapMaxY) snapMaxY = loc.blockY
                    if (loc.blockZ > snapMaxZ) snapMaxZ = loc.blockZ
                }
                val clrMinX = maxOf(chamber.minX, snapMinX)
                val clrMinY = maxOf(chamber.minY, snapMinY)
                val clrMinZ = maxOf(chamber.minZ, snapMinZ)
                val clrMaxX = minOf(chamber.maxX, snapMaxX)
                val clrMaxY = minOf(chamber.maxY, snapMaxY)
                val clrMaxZ = minOf(chamber.maxZ, snapMaxZ)
                if (clrMinX <= clrMaxX && clrMinY <= clrMaxY && clrMinZ <= clrMaxZ) {
                    val occupied = LongArray(snapshot.size)
                    var i = 0
                    for (loc in snapshot.keys) {
                        occupied[i++] = com.esmpfun.bettertrialchambers.utils.BlockRestorer.pack(loc.blockX, loc.blockY, loc.blockZ)
                    }
                    occupied.sort()
                    blockRestorer.clearAddedBlocks(
                        world,
                        clrMinX, clrMinY, clrMinZ,
                        clrMaxX, clrMaxY, clrMaxZ,
                        occupied,
                    )
                }
            }
        }

        // Fast path: FastAsyncWorldEdit for scheduled (no-player) resets, to smooth out
        // the lag of large restores. Paper-only; manual resets keep the BlockRestorer
        // path so //undo still works. Falls back to BlockRestorer on any failure.
        if (initiatingPlayer == null &&
            plugin.config.getBoolean("global.use-fawe", false) &&
            com.esmpfun.bettertrialchambers.utils.FaweResetPlacer.isAvailable(plugin)
        ) {
            try {
                com.esmpfun.bettertrialchambers.utils.FaweResetPlacer(plugin).place(snapshot)
                plugin.logger.info("Restored ${snapshot.size} blocks for chamber ${chamber.name} (FAWE)")
                return
            } catch (e: Exception) {
                plugin.logger.warning("FAWE reset failed for ${chamber.name}, falling back to batched restore: ${e.message}")
            }
        }

        blockRestorer.restoreBlocks(
            snapshot,
            onProgress = restoreProgressLogger(chamber.name),
            onComplete = {
                plugin.logger.info("Restored ${snapshot.size} blocks for chamber ${chamber.name}")
            },
            initiatingPlayer = initiatingPlayer
        )
    }

    /**
     * Forces an immediate reset of a chamber.
     *
     * @param chamberName The name of the chamber to reset
     * @param initiatingPlayer Optional player who initiated the reset (for WorldEdit undo support)
     */
    suspend fun forceReset(chamberName: String, initiatingPlayer: Player? = null): Boolean {
        val chamber = plugin.chamberManager.getChamber(chamberName) ?: return false
        return resetChamber(chamber, initiatingPlayer)
    }

    /**
     * Cancels a scheduled reset.
     */
    fun cancelScheduledReset(chamberId: Int) {
        scheduledResets.remove(chamberId)?.cancel()
        warningJobs.remove(chamberId)?.forEach { it.cancel() }
    }

    /**
     * Gets the time until the next reset for a chamber.
     */
    fun getTimeUntilReset(chamber: Chamber): Long {
        val afterLoot = plugin.config.getBoolean("global.reset-after-first-loot", false)
        if (afterLoot && chamber.firstLootedAt == null) return Long.MAX_VALUE
        val lastReset = (if (afterLoot) chamber.firstLootedAt else null) ?: chamber.lastReset ?: chamber.createdAt
        val resetIntervalMs = chamber.resetInterval * 1000
        val nextResetTime = lastReset + resetIntervalMs
        val now = System.currentTimeMillis()

        return maxOf(0, nextResetTime - now)
    }

    /**
     * Stops the reset scheduler.
     */
    fun shutdown() {
        resetScope.cancel()
        plugin.logger.info("Reset scheduler stopped")
    }
}
