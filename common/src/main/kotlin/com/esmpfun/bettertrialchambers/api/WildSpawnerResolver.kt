package com.esmpfun.bettertrialchambers.api

import org.bukkit.Location

/**
 * Pluggable lookup for "should this trial spawner spawn custom-plugin
 * mobs, and if so, which provider + mob ids?".
 *
 * Consulted for every trial-spawner spawn, inside registered chambers as
 * well as outside them. A non-null answer wins over the chamber's own mob
 * list, so one chamber can hold spawners with different mobs. The free
 * plugin only ships this seam; the premium WildSpawners module registers
 * the resolver.
 *
 * **How a premium / third-party module integrates:**
 * 1. Implement [resolve] to return a [Config] (or null) for a given
 *    spawner location + optional preset id (`tcp:preset_id` PDC tag,
 *    written by `SpawnerPresetManager` v1.4.0+).
 * 2. Register the implementation as a Bukkit service in your plugin's
 *    `onEnable`:
 *    ```kotlin
 *    Bukkit.getServicesManager().register(
 *        WildSpawnerResolver::class.java,
 *        MyResolver(),
 *        myPlugin,
 *        ServicePriority.Normal
 *    )
 *    ```
 * 3. From now on, every trial-spawner spawn TCP observes will pass
 *    through your resolver. Returning a non-null [Config] triggers TCP's
 *    standard replace-after-spawn logic (vanilla mob removed same tick,
 *    custom provider mob spawned at the same location, wave tracking
 *    preserved). Returning `null` leaves the vanilla spawn intact.
 *
 * Only one resolver is active at a time (the one with the highest service
 * priority). To compose multiple sources, the active resolver itself
 * dispatches between them.
 *
 * @since v1.4.0
 */
interface WildSpawnerResolver {

    /**
     * Configuration for a custom-mob substitution at a wild spawner.
     *
     * @property providerId Id of a registered [com.esmpfun.bettertrialchambers.providers.TrialMobProvider]
     *                      (e.g. `mythicmobs`, `elitemobs`). Must match a
     *                      provider currently in `plugin.trialMobProviderRegistry`,
     *                      otherwise the spawn falls back to vanilla.
     * @property normalIds  Mob ids to choose from on normal waves. May be
     *                      empty.
     * @property ominousIds Mob ids to choose from on ominous waves. If
     *                      empty, ominous waves fall back to [normalIds]
     *                      (matching the chamber-mode behavior).
     */
    data class Config(
        val providerId: String,
        val normalIds: List<String>,
        val ominousIds: List<String>
    ) {
        /**
         * Returns a single mob id to spawn for this wave, or null if no
         * mob id is available (caller falls back to the vanilla spawn).
         * Picks at random from the appropriate list.
         */
        fun pickMobId(isOminous: Boolean): String? {
            val list = if (isOminous && ominousIds.isNotEmpty()) ominousIds else normalIds
            return list.takeIf { it.isNotEmpty() }?.random()
        }
    }

    /**
     * Decide whether this spawner should spawn custom mobs. Called on
     * every trial-spawner spawn observation, so implementations should be
     * fast and side-effect-free (a hashmap lookup against config, ideally).
     *
     * @param spawnerLocation The trial spawner block location.
     * @param presetId If the spawner was placed from a TCP preset item
     *                 (via `/trial give`), the preset's id. `null` for
     *                 spawners placed by other means (vanilla `/give`,
     *                 schematic paste, etc.).
     * @return A [Config] to apply, or `null` to leave the vanilla spawn
     *         intact.
     */
    fun resolve(spawnerLocation: Location, presetId: String?): Config?

    /**
     * True when the spawner at [spawnerLocation] has a rest time of its own, which the
     * chamber and server-wide spawner cooldown settings then leave alone.
     *
     * @since v2.5.1
     */
    fun keepsOwnCooldown(spawnerLocation: Location, presetId: String): Boolean = false
}
