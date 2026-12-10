package com.esmpfun.bettertrialchambers.listeners

import com.esmpfun.bettertrialchambers.BetterTrialChambers
import org.bukkit.Material
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.block.BlockBreakEvent
import org.bukkit.event.entity.CreatureSpawnEvent
import org.bukkit.event.entity.EntityDeathEvent
import org.bukkit.event.player.PlayerChangedWorldEvent
import org.bukkit.event.player.PlayerMoveEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.event.player.PlayerRespawnEvent
import org.bukkit.event.player.PlayerTeleportEvent

/**
 * Listens for trial spawner events and updates wave tracking.
 *
 * Tracks:
 * - Mob spawns from trial spawners
 * - Mob deaths (for wave progress)
 * - Player proximity for boss bar display
 */
class SpawnerWaveListener(private val plugin: BetterTrialChambers) : Listener {

    // Detection radius for nearby trial spawners (read live so /trial reload applies immediately)
    private val detectionRadius: Int
        get() = plugin.config.getInt("spawner-waves.detection-radius", 20)

    // Distance at which a player is removed from an existing boss bar (hysteresis > detectionRadius)
    private val removeDistance: Double
        get() = plugin.config.getDouble(
            "spawner-waves.remove-distance",
            (detectionRadius * 1.6).coerceAtLeast(32.0)
        )

    /**
     * Handles mob spawns from trial spawners.
     * Tracks spawns from both registered chambers and wild spawners.
     */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onCreatureSpawn(event: CreatureSpawnEvent) {
        // Only track spawner spawns
        if (event.spawnReason != CreatureSpawnEvent.SpawnReason.TRIAL_SPAWNER) {
            return
        }

        if (!plugin.isReady) return
        if (!plugin.config.getBoolean("spawner-waves.enabled", true)) return
        if (plugin.isWorldExcluded(event.location.world)) return

        val entity = event.entity
        val location = event.location

        // Query a 16-block radius (vanilla spawn range is 4-5, but custom presets/datapacks
        // can configure larger spawnRange values) and pick the closest indexed spawner.
        val spawnerLocation = plugin.trialSpawnerIndex.query(location, 16)
            .minByOrNull { it.distanceSquared(location) } ?: return

        // Determine if ominous from spawner block state
        val world = spawnerLocation.world ?: return
        val block = world.getBlockAt(spawnerLocation)
        val isOminous = isTrialSpawnerOminous(block)

        // Check if spawner is within a registered, non-paused chamber
        val chamber = plugin.chamberManager.getCachedChamberAt(spawnerLocation)
            ?.takeIf { !it.isPaused }

        if (chamber == null) {
            // Wild spawner - configure cooldown if setting is enabled
            configureWildSpawnerCooldown(block, isOminous)
        }

        // A spawner placed from a resolver preset (WildSpawners) spawns that preset's mobs,
        // inside a chamber too, so one room can hold spawners with different mobs. Spawners
        // without a preset fall through to the chamber's own mob list below.
        if (tryWildSpawnerReplacement(entity, spawnerLocation, isOminous, block, chamber)) {
            return
        }

        // v1.3.0: Replace-after-spawn for chambers with a non-vanilla mob provider.
        //
        // The vanilla trial spawner has already produced `entity` and credited it internally
        // (tracked UUID, wave counter, etc.). The provider's own mob is spawned at the same
        // spot, and only then is the vanilla one taken away and the custom one recorded as
        // the tracked wave mob. The vanilla spawner's state machine stays intact, we've just
        // swapped the creature under its feet.
        if (chamber != null && chamber.hasCustomMobProvider(isOminous)) {
            val providerId = chamber.customMobProvider
            val provider = plugin.trialMobProviderRegistry.get(providerId)
            val mobId = chamber.pickMobId(isOminous)

            if (provider != null && provider.id != "vanilla" && mobId != null && provider.isAvailable()) {
                val replaceLoc = entity.location.clone()
                try {
                    // Spawn the replacement BEFORE taking the vanilla mob away. The other
                    // way round, a provider that could not spawn (its plugin updated and
                    // moved its API, its mob id was renamed) left the wave one mob short
                    // with nothing to make it up, so the spawner never finished, the
                    // chamber never cleared and no key ever dropped.
                    val custom = provider.spawnMob(mobId, replaceLoc, isOminous)
                    if (custom != null) {
                        entity.remove()
                        plugin.spawnerWaveManager.recordMobSpawn(spawnerLocation, custom, isOminous)
                        location.getNearbyPlayers(detectionRadius.toDouble()).forEach { player ->
                            plugin.spawnerWaveManager.addPlayerToWave(player, spawnerLocation)
                        }
                        // v1.3.3: notify third-party plugins with chamber + wave context
                        plugin.server.pluginManager.callEvent(
                            com.esmpfun.bettertrialchambers.api.events.ChamberMobSpawnedEvent(
                                entity = custom,
                                spawnerLocation = spawnerLocation,
                                chamber = chamber,
                                isOminous = isOminous,
                                providerId = provider.id
                            )
                        )
                        if (plugin.config.getBoolean("debug.verbose-logging", false)) {
                            plugin.logger.info("[CustomProvider] Replaced vanilla spawn with ${provider.id}:$mobId at ${spawnerLocation.blockX},${spawnerLocation.blockY},${spawnerLocation.blockZ}")
                        }
                        return
                    } else {
                        plugin.logger.warning(
                            "[CustomProvider] ${provider.id} could not spawn '$mobId'; the ordinary mob is " +
                                "left in its place so the wave can still be finished"
                        )
                        // fall through to vanilla tracking
                    }
                } catch (e: Throwable) {
                    // The vanilla mob is only removed once a replacement exists, so
                    // whatever went wrong, there is still a mob to track.
                    plugin.logger.warning("[CustomProvider] Replace-after-spawn failed (${provider.id}:$mobId): ${e.message}, falling back to vanilla")
                    if (!entity.isValid) return // replacement went in, then something else failed
                    // fall through to vanilla tracking
                }
            }
        }

        // Record the spawn (for both chamber and wild spawners)
        plugin.spawnerWaveManager.recordMobSpawn(spawnerLocation, entity, isOminous)

        // Add nearby players to the wave tracking
        location.getNearbyPlayers(detectionRadius.toDouble()).forEach { player ->
            plugin.spawnerWaveManager.addPlayerToWave(player, spawnerLocation)
        }

        // v1.3.3: notify third-party plugins with chamber + wave context.
        // Fires for both chamber and wild spawners; chamber is null for the latter.
        plugin.server.pluginManager.callEvent(
            com.esmpfun.bettertrialchambers.api.events.ChamberMobSpawnedEvent(
                entity = entity,
                spawnerLocation = spawnerLocation,
                chamber = chamber,
                isOminous = isOminous,
                providerId = "vanilla"
            )
        )
    }

    /**
     * v1.4.0 wild-spawner replacement seam. If a [com.esmpfun.bettertrialchambers.api.WildSpawnerResolver]
     * is registered as a Bukkit service AND it returns a config for this
     * spawner, the vanilla spawn is removed and replaced with a custom-
     * provider mob (same flow as chamber spawners with custom mob providers).
     *
     * Reads the `tcp:preset_id` PDC tag off the spawner block (written at
     * place-time by `SpawnerPresetPlaceListener`) so the resolver knows
     * which TCP preset the spawner was placed from. Spawners placed by
     * other means (vanilla `/give`, schematic) carry no tag -> presetId
     * passes as null.
     *
     * @return `true` if the spawn was replaced and the caller should `return`
     *         from `onCreatureSpawn` without recording the original entity;
     *         `false` to fall through to the vanilla recording path.
     */
    private fun tryWildSpawnerReplacement(
        originalEntity: org.bukkit.entity.Entity,
        spawnerLocation: org.bukkit.Location,
        isOminous: Boolean,
        spawnerBlock: org.bukkit.block.Block,
        chamber: com.esmpfun.bettertrialchambers.models.Chamber?
    ): Boolean {
        val resolver = plugin.server.servicesManager
            .load(com.esmpfun.bettertrialchambers.api.WildSpawnerResolver::class.java)
            ?: return false

        val presetId = readPresetIdTag(spawnerBlock)
        val config = resolver.resolve(spawnerLocation, presetId) ?: return false
        val mobId = config.pickMobId(isOminous) ?: return false
        val provider = plugin.trialMobProviderRegistry.get(config.providerId) ?: return false
        if (provider.id == "vanilla" || !provider.isAvailable()) return false

        val replaceLoc = originalEntity.location.clone()
        return try {
            // Replacement first, removal second: see the same ordering in the chamber
            // path above. A provider that cannot spawn must not cost the wave a mob.
            val custom = provider.spawnMob(mobId, replaceLoc, isOminous)
            if (custom == null) {
                plugin.logger.warning(
                    "[WildSpawnerResolver] ${provider.id} could not spawn '$mobId' at " +
                        "${spawnerLocation.blockX},${spawnerLocation.blockY},${spawnerLocation.blockZ}; the " +
                        "ordinary mob is left in its place so the wave can still be finished"
                )
                return false  // keep the vanilla mob, caller records it
            }
            originalEntity.remove()
            plugin.spawnerWaveManager.recordMobSpawn(spawnerLocation, custom, isOminous)
            plugin.spawnerWaveManager.markProviderDriven(spawnerLocation)
            originalEntity.location.getNearbyPlayers(detectionRadius.toDouble()).forEach { p ->
                plugin.spawnerWaveManager.addPlayerToWave(p, spawnerLocation)
            }
            plugin.server.pluginManager.callEvent(
                com.esmpfun.bettertrialchambers.api.events.ChamberMobSpawnedEvent(
                    entity = custom,
                    spawnerLocation = spawnerLocation,
                    chamber = chamber,
                    isOminous = isOminous,
                    providerId = provider.id
                )
            )
            if (plugin.config.getBoolean("debug.verbose-logging", false)) {
                plugin.logger.info(
                    "[WildSpawnerResolver] Replaced vanilla spawn with ${provider.id}:$mobId at " +
                        "${spawnerLocation.blockX},${spawnerLocation.blockY},${spawnerLocation.blockZ}" +
                        if (presetId != null) " (preset=$presetId)" else ""
                )
            }
            true
        } catch (e: Throwable) {
            plugin.logger.warning(
                "[WildSpawnerResolver] Replacement failed (${provider.id}:$mobId): ${e.message}, " +
                    "falling back to the ordinary mob"
            )
            // The vanilla mob is only removed once a replacement exists. If it is
            // still there the caller records it; if it is gone the replacement went
            // in and was recorded already.
            !originalEntity.isValid
        }
    }

    private fun readPresetIdTag(block: org.bukkit.block.Block): String? {
        val state = block.state as? org.bukkit.block.TileState ?: return null
        val key = org.bukkit.NamespacedKey("trialchamberpro",
            com.esmpfun.bettertrialchambers.managers.SpawnerPresetManager.PRESET_ID_KEY_NAME
        )
        return state.persistentDataContainer.get(key, org.bukkit.persistence.PersistentDataType.STRING)
    }

    /**
     * Configures cooldown for wild spawners (outside registered chambers).
     * Only modifies cooldown if reset.wild-spawner-cooldown-minutes is configured (not -1).
     * Called once per wave start (checks if wave already exists).
     */
    private fun configureWildSpawnerCooldown(block: org.bukkit.block.Block, isOminous: Boolean) {
        val wildCooldownMinutes = plugin.config.getInt("reset.wild-spawner-cooldown-minutes", -1)
        if (wildCooldownMinutes == -1) return // Use vanilla default

        // A preset that declares its own `target-cooldown-length` keeps it; one that
        // omits it follows this server-wide wild cooldown. See PresetCooldownPolicy.
        val presetState = block.state as? org.bukkit.block.TileState
        if (presetState != null &&
            com.esmpfun.bettertrialchambers.utils.PresetCooldownPolicy.keepsOwnCooldown(plugin, presetState)) {
            if (plugin.config.getBoolean("debug.verbose-logging", false)) {
                plugin.logger.info("[WildSpawner] Skipping cooldown override - spawner at " +
                    "${block.location.blockX},${block.location.blockY},${block.location.blockZ} " +
                    "is preset-sourced (uses its preset's target-cooldown-length)")
            }
            return
        }

        // Check if we've already configured this spawner in this wave
        // Only configure once per wave start to avoid repeated state.update() calls
        val existingWave = plugin.spawnerWaveManager.getWaveAt(block.location)
        if (existingWave != null) {
            return // Already tracking this spawner, cooldown already configured
        }

        try {
            val state = block.state
            if (state is org.bukkit.block.TrialSpawner) {
                val cooldownTicks = if (wildCooldownMinutes == 0) {
                    1 // Minimum 1 tick to avoid potential issues
                } else {
                    wildCooldownMinutes * 60 * 20 // Convert minutes to ticks
                }

                state.cooldownLength = cooldownTicks
                state.update()

                if (plugin.config.getBoolean("debug.verbose-logging", false)) {
                    val typeStr = if (isOminous) "ominous" else "normal"
                    plugin.logger.info("[WildSpawner] Configured $typeStr spawner at " +
                        "${block.location.blockX},${block.location.blockY},${block.location.blockZ} " +
                        "with cooldown: ${wildCooldownMinutes}min (${cooldownTicks} ticks)")
                }
            }
        } catch (e: Exception) {
            if (plugin.config.getBoolean("debug.verbose-logging", false)) {
                plugin.logger.warning("[WildSpawner] Failed to configure cooldown: ${e.message}")
            }
        }
    }

    /**
     * Handles mob deaths for wave progress tracking.
     */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onEntityDeath(event: EntityDeathEvent) {
        if (!plugin.isReady) return
        if (!plugin.config.getBoolean("spawner-waves.enabled", true)) return

        val entity = event.entity

        // Check if this mob was tracked by a wave
        val killer = entity.killer
        plugin.spawnerWaveManager.recordMobDeath(entity, killer)
    }

    /**
     * Adds players to boss bar when they approach trial spawners.
     * Works for both registered chambers and wild spawners.
     */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onPlayerMove(event: PlayerMoveEvent) {
        if (!plugin.isReady) return
        if (!plugin.config.getBoolean("spawner-waves.enabled", true)) return
        if (!plugin.config.getBoolean("spawner-waves.show-boss-bar", true)) return

        // Only check on block changes to reduce overhead
        val from = event.from
        val to = event.to
        if (from.blockX == to.blockX && from.blockY == to.blockY && from.blockZ == to.blockZ) {
            return
        }

        if (plugin.isWorldExcluded(to.world)) return

        val player = event.player
        val location = to

        // Find nearby trial spawners and add player to their waves
        // Works for both chamber spawners and wild spawners.
        //
        // v1.5.0: was an O(r³) raw block scan (~33,500 getBlockAt().type calls
        // per move at radius=20, ~1ms/call in Spark). Now an O(spawners-near-
        // player) chunk-keyed query against TrialSpawnerIndex, populated by
        // chunk-load tile-entity scans + block break/place tracking.
        plugin.trialSpawnerIndex.query(location, detectionRadius).forEach { spawnerLocation ->
            plugin.spawnerWaveManager.addPlayerToWave(player, spawnerLocation)
        }

        // Drop any boss bars for spawners the player has walked away from.
        plugin.spawnerWaveManager.removePlayerFromDistantWaves(player, removeDistance)
    }

    /**
     * Tears down any active wave when its trial spawner is broken, otherwise the boss bar
     * lingers (its tracked mobs may still be alive elsewhere, so it never satisfies the
     * normal completion conditions).
     */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onBlockBreak(event: BlockBreakEvent) {
        if (!plugin.isReady) return
        if (event.block.type != Material.TRIAL_SPAWNER) return
        val loc = event.block.location
        plugin.spawnerWaveManager.cancelWaveAt(loc)
        // A non-active spawner may carry a chamber-remaining standalone glow.
        plugin.spawnerWaveManager.removeStandaloneGlowAt(loc)
        // The chamber's spawner count just changed, drop the cached count so
        // ChamberClearedEvent's all-spawners threshold re-scans.
        plugin.chamberManager.getCachedChamberAt(loc)?.let {
            plugin.spawnerWaveManager.invalidateChamberSpawnerCaches(it.id)
        }
    }

    /** Keeps ChamberClearedEvent's spawner count fresh when a trial spawner is placed inside a chamber. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onBlockPlace(event: org.bukkit.event.block.BlockPlaceEvent) {
        if (!plugin.isReady) return
        if (event.block.type != Material.TRIAL_SPAWNER) return
        plugin.chamberManager.getCachedChamberAt(event.block.location)?.let {
            plugin.spawnerWaveManager.invalidateChamberSpawnerCaches(it.id)
        }
    }

    /**
     * Cleans up player data on disconnect.
     */
    @EventHandler(priority = EventPriority.MONITOR)
    fun onPlayerQuit(event: PlayerQuitEvent) {
        if (!plugin.isReady) return

        plugin.spawnerWaveManager.removePlayer(event.player)
    }

    /**
     * v1.5.0: catch chamber exits that aren't a walking move.
     *
     * [onPlayerMove] above is the only call site of `removePlayerFromDistantWaves`,
     * and it only fires when the player's block coordinates change, `PlayerMoveEvent`
     * does NOT fire for teleports, respawns, or world changes. Without these three
     * extra hooks the boss bar attaches forever when a player leaves a chamber by
     * any non-walking exit (die-and-respawn, `/spawn`, `/home`, plugin teleports,
     * end portals, etc.). Reported in v1.4.7 against a die-inside, respawn-elsewhere
     * scenario.
     *
     * Each handler runs `removePlayerFromDistantWaves` one tick later, at the time
     * the event fires, `player.location` may still be the source position, so we wait
     * a tick for the destination to settle. The cleanup itself cross-world-checks and
     * distance-checks every tracked wave; bars attached to spawners that are no
     * longer near the player are dropped.
     */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onPlayerTeleport(event: PlayerTeleportEvent) {
        if (!plugin.isReady) return
        if (!plugin.config.getBoolean("spawner-waves.enabled", true)) return
        if (!plugin.config.getBoolean("spawner-waves.show-boss-bar", true)) return
        val player = event.player
        plugin.scheduler.runAtEntityLater(player, Runnable {
            if (!player.isOnline) return@Runnable
            plugin.spawnerWaveManager.removePlayerFromDistantWaves(player, removeDistance)
        }, 1L)
    }

    @EventHandler(priority = EventPriority.MONITOR)
    fun onPlayerRespawn(event: PlayerRespawnEvent) {
        if (!plugin.isReady) return
        if (!plugin.config.getBoolean("spawner-waves.enabled", true)) return
        if (!plugin.config.getBoolean("spawner-waves.show-boss-bar", true)) return
        val player = event.player
        plugin.scheduler.runAtEntityLater(player, Runnable {
            if (!player.isOnline) return@Runnable
            plugin.spawnerWaveManager.removePlayerFromDistantWaves(player, removeDistance)
        }, 1L)
    }

    @EventHandler(priority = EventPriority.MONITOR)
    fun onPlayerChangedWorld(event: PlayerChangedWorldEvent) {
        if (!plugin.isReady) return
        if (!plugin.config.getBoolean("spawner-waves.enabled", true)) return
        if (!plugin.config.getBoolean("spawner-waves.show-boss-bar", true)) return
        val player = event.player
        plugin.scheduler.runAtEntityLater(player, Runnable {
            if (!player.isOnline) return@Runnable
            plugin.spawnerWaveManager.removePlayerFromDistantWaves(player, removeDistance)
        }, 1L)
    }

    /**
     * Checks if a trial spawner block is in ominous mode.
     * Uses Paper's native TrialSpawner.isOminous property.
     */
    private fun isTrialSpawnerOminous(block: org.bukkit.block.Block): Boolean {
        if (block.type != Material.TRIAL_SPAWNER) return false

        return try {
            val state = block.state
            if (state is org.bukkit.block.TrialSpawner) {
                state.isOminous
            } else {
                false
            }
        } catch (_: Exception) {
            false
        }
    }
}
