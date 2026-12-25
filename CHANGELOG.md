# Changelog

All notable changes to Better Trial Chambers are documented in this file.
The format follows [Common Changelog](https://common-changelog.org/) (with an Unreleased section) and [Semantic Versioning](https://semver.org/).

## [Unreleased]

## [2.5.4] - 2026-12-24

### Fixed
- Stop old loot from coming back when a player has a chest open while the chamber resets.
- Ask players to try again when their chest cannot be read, instead of handing out fresh loot.
- Keep loot you set up yourself when the database fails to answer as a player opens that chest.

## [2.5.3] - 2026-12-23

### Changed
- Support Minecraft 26.4.1; the same file keeps working from 1.21.1 upwards.

### Fixed
- Reset a chamber with its current exit, snapshot and settings instead of the ones from when the wait began.
- Clear a chamber from `/trial reset pending` when you reset it by hand.
- Keep chambers protected while `/trial reload` runs.
- Keep opened vaults shut after a reset when `reset-vault-cooldowns` is off.
- Find snapshots again after the server moves to another folder.
- Use up one-time loot only when the player really gets it.
- Keep noticing trial spawners after another plugin stops a world from unloading.

## [2.5.2] - 2026-12-13

### Changed
- Support Minecraft 26.4, with menu text that keeps its lines and protection for brittle ice in chambers.

## [2.5.1] - 2026-12-12

### Fixed
- Keep the rest time you gave a WildSpawners preset, inside and outside chambers.

## [2.5.0] - 2026-12-10

### Changed
- Prepare for Minecraft 26.4, including chambers that generate inside the new ice caves.
- Shrink the download from 10.6 MB to 6.1 MB by using the database drivers your server already has.

### Added
- Let WildSpawners spawners keep their own mobs inside a chamber.

## [2.4.3] - 2026-11-22

### Changed
- Load Vault Management without freezing the server, with pages for chambers that have more than 36 vaults.
- Stop looking up the database for every step a player takes outside a chamber.

### Added
- Add `/trial setup chat` for the setup tour in chat, which also opens by itself when the normal screen cannot.
- Protect chambers from dyed cushions, Frost Walker, ice-forming mobs, and shots at brittle ice and decorated pots.

### Fixed
- Make vaults, Luck and resets work on Minecraft 1.21.1 to 1.21.3 with the same file.
- Close ways to get vault loot, commands or money without paying the key.
- Close protection gaps around dispensers, pistons, buckets, hoppers, off-hand clicks and vehicles.
- Restore spawners, vaults, chests and decorations cleanly on a reset, also with WorldEdit and FastAsyncWorldEdit.
- Return your items when you disconnect with the loot editor's Bulk Add chest open.
- Show all 10 ranks on the leaderboard screen.
- Keep death messages and spectate offers working with statistics off, and keep spectators inside the chamber.
- Fix database stalls, Folia problems, and Citizens mobs that stayed in saved data.

## [2.4.2] - 2026-11-19

### Changed
- Use one download for every Minecraft version from 1.21.1; replace any jar ending in `-mc26` or `-mc263` with it.

### Fixed
- Stop wave mobs from turning into other mobs, which left waves unfinished.
- Keep clickable signs and the blank sides of decorated pots intact after a reset on 26.3.
- Protect cushions inside chambers on 26.3.
- Count every vault once in the menus.
- Show "Last Reset: Never" for chambers that never reset, and show display names in the chamber lists.
- Stop suggesting `//undo` after registering a chamber, which never changes blocks.
- Fit long menu titles and buttons on the screen, and make the whole loot editor translatable.
- Stop the setup tour from assuming that Luck is on.

## [2.4.1] - 2026-10-31

### Changed
- Show players the chamber's display name instead of its internal name.
- List only the commands each player may use in `/trial help`.

### Added
- Give every chamber a name automatically (`naming.make-up-names`).
- Tell players when a used vault opens again.
- Add buttons to watch or respawn after dying in a chamber.

## [2.4.0] - 2026-10-31

### Changed
- Let `prevent-block-place` also decide whether players can empty buckets in a chamber.

### Added
- Set protection for each chamber on its own, from the chamber's settings.

### Fixed
- Stop registering chambers in the temporary worlds that `//regen` builds.

## [2.3.1] - 2026-10-14

### Fixed
- Let Wild Spawners handle its own spawners, so they keep their type when mined.

## [2.3.0] - 2026-10-07

### Added
- Start a chamber's reset clock only once it is looted, with `reset-after-first-loot`.

## [2.2.3] - 2026-09-23

### Fixed
- Stop update checker errors when the server is stopped, and offer the download for your Minecraft version.
- Stop players from placing item frames, paintings, armor stands and cushions in protected chambers.
- Stop the "could not save messages.yml" warnings on every restart.
- Show the real number of items per loot table in the console.

## [2.2.2] - 2026-09-23

### Fixed
- Fix the remaining errors when chunks are checked for trial spawners, and load chunks faster.

## [2.2.1] - 2026-09-20

### Fixed
- Find trial spawners in chunks that another plugin is changing, and load chunks faster on busy worlds.
- Send a repeating error only once, and leave your server's folder out of error reports.

## [2.2.0] - 2026-09-17

*Servers with an existing `messages.yml` need to add the new `exit-wrong-world` line, or let the plugin create a fresh file.*

### Added
- Offer a separate download for Minecraft 26.3, ending in `-mc263`.

### Removed
- Remove `update.allow-hot-reload` and `/trial update apply`; updates install at the next restart.

### Fixed
- Stop items from being duplicated out of personal containers on busy servers.
- Drop vault loot at the vault when a player disconnects while it opens.
- Keep hoppers from collecting loot that is held for a player.
- Require the right permission for every menu screen and for the reload button.
- Add pages to the loot table list, and stop the editor from wiping the server's default loot.
- Give the full amount for loot items that do not stack far.
- Fix custom items from Nexo, ItemsAdder, Oraxen, CraftEngine and MythicCrucible, and mob plugins that start later.
- Keep a wave going when a custom mob fails to spawn.
- Protect chambers from claims in Residence, Lands and GriefPrevention again.
- Protect shelves, lecterns, jukeboxes and pots like chests, count portals as teleports, and let staff remove decorations.
- Apply a changed reset time right away, and show "Disabled" for chambers that never reset.
- Accept a chamber exit only in the chamber's own world, and refuse names that cannot be saved.
- Load chambers and dungeon rooms saved by TrialChamberPro again.
- Return spectators to normal after a restart or reload, and stop losing statistics.
- Make every answer in `/trial setup` count, and correct wrong defaults for mistyped settings.
- Use your own colors for glowing spawners.
- Keep doorways in generated dungeons open after a reset, and say when a chamber is too big to measure.
- Speed up placeholders, vault clicks and chamber checks on servers with many chambers.
- Fix update checks, tab completion and clickable text hidden in display names.

## [2.1.0] - 2026-07-31

*Servers with an existing `messages.yml` need to add the new loot button lines, or let the plugin create a fresh file.*

### Added
- Limit how often each player can win an item: every reset, once per chamber, or only once ever.

## [2.0.12] - 2026-07-31

### Fixed
- Save and import dungeon rooms again on Minecraft 1.21 to 1.21.4.

## [2.0.11] - 2026-07-26

### Fixed
- Free memory again after a chamber resets.
- Stop resets from flooding the console, and keep progress lines working for every speed setting.

## [2.0.10] - 2026-07-26

### Fixed
- Free all memory when the plugin is reloaded with a plugin manager.
- Close open menus when the plugin stops, and return items left in a loot deposit chest.

## [2.0.9] - 2026-07-24

### Changed
- Convert existing snapshot files to the new format at each chamber's first reset.

### Fixed
- Register one large datapack chamber as a single chamber instead of several.
- Free memory after a chamber is found, and use far less while making a snapshot.

## [2.0.8] - 2026-07-21

### Changed
- Replace `vaults.per-player-loot` with `vaults.loot-mode`; the old setting still works.
- Warn when you switch vaults back to normal Minecraft loot, and explain how to finish the switch.
- Let spawner presets follow the server's rest time when `target-cooldown-length` is left out.
- Shrink the download from 12 MB to 9.5 MB, and explain vaults, rest times and databases more plainly in `config.yml`.

### Added
- Add shared vaults that give one reward for the whole server.
- Add `/trial vault unlockall` to open every vault in a chamber again for everyone.
- Force one rest time on every trial spawner with `reset.spawner-cooldown-overrides-presets`.

### Fixed
- Load again on recent Paper builds.
- Include the MySQL driver that `config.yml` always offered.
- Stop staff who test vaults from locking themselves out.

## [2.0.7] - 2026-07-19

### Changed
- Collect anonymous usage numbers with FastStats instead of bStats, and send nothing until the second start.

### Added
- Add optional error reports, off by default (`metrics.error-reporting`).

## [2.0.4] - 2026-07-19

### Changed
- Show the reset message only to players who were in that chamber (`global.reset-complete-audience`).

### Added
- Limit the reset message to players with a permission of your choice (`global.reset-complete-permission`).

## [2.0.3] - 2026-07-19

### Changed
- Tell you on the loot buttons when a chamber shares its loot table with others.

### Fixed
- Open the loot table you picked for a chamber, instead of one that nothing uses.

## [2.0.2] - 2026-07-17

### Changed
- Show the weight or chance of every enabled item in the loot editor.
- Explain `vaults.per-player-loot` better in `config.yml`.

### Added
- Give every loot item its own 0 to 100% chance with `mode: independent`, with an optional limit per opening.

## [2.0.1] - 2026-07-17

### Fixed
- Add pages to the loot editor for tables with more than 36 items.

## [2.0.0] - 2026-07-15

*TrialChamberPro is now Better Trial Chambers; your data, permissions and placeholders move along automatically.*

### Changed
- **Breaking:** Move the code to `com.esmpfun.bettertrialchambers`, so plugins that build on it need an update.
- Rename the plugin to Better Trial Chambers and the main command to `/trial`; `/tcp` still works.
- Rename permissions to `btc.*` and placeholders to `%btc_*%`; the old names keep working.

### Added
- Copy everything over from TrialChamberPro on the first start, and keep the old folder as a backup.

### Fixed
- Apply the mob counts, spawn speed and range from spawner presets, which were ignored.
- Keep a preset's own rest time in the wild and after chamber resets.
- Restore trial spawners with all their settings when a reset has to rebuild them.

## [1.8.1] - 2026-07-10

### Changed
- Update the built-in updater.

### Added
- Leave whole worlds alone with `global.excluded-worlds`.

## [1.8.0] - 2026-07-05

### Changed
- Spread update checks out and remember them over restarts.

### Added
- Download and install updates with `/trial update`, checked on Modrinth first and GitHub second.
- Install updates without a restart if you want (`update.allow-hot-reload`).

## [1.7.3] - 2026-07-04

### Fixed
- Keep waves from getting stuck when a mob plugin fails halfway through replacing a mob.

## [1.7.2] - 2026-07-03

### Fixed
- Restore signs, heads, banners, books and other decorations fully on a reset.
- Take the key itself when a vault opens, never another item from your hotbar.
- Bring spectators back to normal after a logout or a crash.
- Stop two servers on one MySQL database from losing each other's statistics.
- Check the loot table before taking keys to reopen a vault.
- Protect chambers from explosions that start outside them.
- Cancel a running countdown when a chamber is paused or deleted.
- Save personal containers that are open when the server stops.
- Count teleports as entering or leaving a chamber.
- Hide chamber names in tab completion from players without permission.
- Clean up boss bars and wave progress when a chamber is deleted, and fix vault drops on Folia.

## [1.7.1] - 2026-07-03

### Changed
- Remove settings and messages that did nothing, and support more text styles in menu titles.

### Fixed
- Give real ominous bottles as loot instead of renamed potions.
- Keep advanced settings in `loot.yml` when you edit loot in the menu.
- Correct reversed ranges and report mistyped enchantments instead of giving the player nothing.
- Never drop items with a weight of 0.
- Fix the length of splash potions and the missing effect on Turtle Master potions.
- Support colors and MiniMessage tags in loot item names and descriptions.
- Let normal players use `/trial stats` and `/trial leaderboard`.
- Play the ominous vault sound you set.
- Make all remaining command messages and time notations translatable.

## [1.7.0] - 2026-07-02

### Changed
- Spread chamber scans, snapshots and spawner resets out, so large chambers no longer freeze the server.
- Give the database tables their own prefix, so they cannot clash with other plugins.

### Added
- Let players mine their way into a walled chamber without being able to farm it.
- Import datapack rooms with `/trial dungeon import`.
- Recognise the full size of chambers enlarged by datapacks.

## [1.6.3] - 2026-06-30

### Changed
- Roll fresh container loot for every player and after every reset.
- Call the personal container screen "Personal Loot".

### Added
- Add `/trial scan add` to extend a chamber with parts that were missed.
- Extend newly found chambers automatically, and optionally load unvisited chunks to do so.
- Add a menu button to visit and extend a chamber whose size is not confirmed yet.
- Switch personal container loot on or off in the menu.
- Show a chamber's display name as the title of its page.

### Fixed
- Report the real number of spawners when a chamber is found.
- Make resets work without WorldEdit.

## [1.6.2] - 2026-06-29

### Fixed
- Stop raw color codes and extra prefixes from showing in several messages.

## [1.6.1] - 2026-06-29

### Added
- Give chambers a display name with `/trial rename` or the Rename button.
- Announce who cleared a chamber, off by default.

### Fixed
- Clear the rest time of trial spawners on a chamber reset.
- Fix the Reset Broadcast button text and the Minimum buttons in the loot amount screen.
- Stop wave mobs from fighting each other.

## [1.6.0] - 2026-06-26

### Added
- Add `/trial setup`, a guided tour of the most useful settings.

## [1.5.22] - 2026-06-22

### Added
- Make snapshots for every chamber that lacks one with `/trial snapshot create all`, and list them with `/trial snapshot missing`.

## [1.5.21] - 2026-06-22

### Added
- Explain protection decisions in the console with `debug.verbose-logging`.

### Fixed
- Stop AdvancedEnchantments from breaking into a chamber from outside.

## [1.5.20] - 2026-06-21

### Added
- Block teleporting into chambers, or let only players with a permission walk in; both are off by default.

### Fixed
- Show colors correctly in `/trial info`.

## [1.5.19] - 2026-06-21

### Added
- Add new options and messages to your existing `config.yml` and `messages.yml` on startup.
- Make `protection.allow-pvp` and `reset.clear-trial-omen-effect` work.
- Make the vault and spawner type names translatable.

### Removed
- Remove three `trial-keys` settings that never did anything.

## [1.5.18] - 2026-06-21

### Added
- Stop AdvancedEnchantments effects from breaking blocks in protected chambers.

### Fixed
- Show the "you can't do that here" message once instead of once per block.

## [1.5.17] - 2026-06-20

### Fixed
- Stop 1.5.16 from renaming another plugin's statistics table.

## [1.5.16] - 2026-06-20

### Added
- Check the database tables on startup, and show them with `/trial debug schema`.

### Fixed
- Fix the statistics menu on databases shared with another statistics plugin.

## [1.5.15] - 2026-06-19

### Added
- Stop players from claiming chambers with Residence, Lands or GriefPrevention.
- Find existing claims that overlap a chamber with `/trial claims scan`.

## [1.5.14] - 2026-06-19

### Fixed
- Show vault messages once instead of twice.

## [1.5.13] - 2026-06-19

### Fixed
- Save vaults correctly on MySQL and MariaDB.
- Show a proper message when a player is not found.

## [1.5.12] - 2026-06-17

### Added
- Pay out money as vault loot with `economy-rewards`.
- Open vaults again after a number of hours, with `vaults.normal-cooldown-hours` and `ominous-cooldown-hours`.

### Removed
- Remove three settings that never did anything.

### Fixed
- Count completed chambers in statistics, leaderboards and placeholders.
- Keep money rewards when you edit an older loot table in the menu.
- Include the loot, container and mob permissions in the full admin permission.
- Check the reset time and block speed for mistakes on startup.

## [1.5.11] - 2026-06-17

### Changed
- Show each container as its own block in the Container Loot menu, and return there after editing.

### Fixed
- Keep the loot inside decorated pots after a reset.
- Show colors correctly in the Container Loot menu.

## [1.5.10] - 2026-06-16

### Added
- Add placeholders for kill/death ratio, the current chamber's reset, chamber count and more leaderboards.

### Fixed
- Rank the vault leaderboard by normal and ominous vaults together.

## [1.5.9] - 2026-06-16

### Added
- Give personal loot from dispensers and droppers too.
- Manage container loot in the menu or with `/trial container`.
- Follow WorldGuard build rights inside chambers.

### Fixed
- Fill personal containers in naturally generated chambers, which stayed empty.
- Let staff edit the shared container loot by sneaking, and keep those edits after a reset.

## [1.5.8] - 2026-06-14

### Added
- Show vault results as a floating check mark or cross instead of chat lines (`vaults.feedback.mode`).

## [1.5.7] - 2026-06-10

### Added
- Give each player their own loot from chamber chests and barrels (`chests.per-player-loot`).
- Block placing vaults outside chambers.
- Let players pay trial keys to open a used vault again (`vaults.reopen-cost-keys`).
- Use Minecraft or datapack loot tables inside `loot.yml`.
- Click a chamber in `/trial list` to copy its name or open its menu.
- Collect anonymous usage numbers, which you can switch off.

## [1.5.6] - 2026-06-10

### Fixed
- Stop resets from clearing ground that the chamber's snapshot does not cover.
- Link automatic snapshots to their chamber, and renew them when a chamber grows.
- Keep players from hitting, killing or farming the invisible glow marker.
- Remove a freeze when the first wave ends in a large chamber.
- Keep spawner counts right when a chamber changes, and remove the glow of a broken spawner.
- Give staff with the full admin permission access to `/trial delete` and `/trial setexit`.

## [1.5.5] - 2026-06-09

### Changed
- Leave out the chamber name in snapshot commands when you stand inside the chamber.

### Fixed
- Draw the spawner glow around the spawner instead of one block above it.

## [1.5.4] - 2026-06-09

### Added
- Let other plugins see when players enter or leave a chamber.
- Light up every spawner that is still left in a chamber with `spawner-waves.glow-mode`.

### Fixed
- Make the spawner glow visible again.
- Read version numbers ending in `-mc26` correctly in the update checker.

## [1.5.2] - 2026-05-27

### Added
- Tell staff about new versions in chat, with a download link.

### Fixed
- Explain why `/trial reset` does nothing when a reset is already running.
- Report a failed snapshot instead of calling it a success.
- Suggest `/trial loot audit` in tab completion.

## [1.5.1] - 2026-05-27

### Changed
- Combine waiting-reset messages in the console into one line.
- Lock vaults until the chamber resets by default.

### Added
- Match a chamber's spawner rest time to its reset time.
- Find old loot entries that lost their enchantments with `/trial loot audit`.
- Remind staff about chambers without a snapshot.

## [1.5.0] - 2026-05-26

### Changed
- Rebuild the admin menus on a new, more reliable base.

### Added
- Keep enchantments, potions, names and custom data on loot items, and add many at once by dragging them in.
- Add pages to `/trial list`, and find the nearest chamber with `/trial list current`.
- Update a chamber's snapshot with `/trial snapshot update`.
- Use FastAsyncWorldEdit for smoother resets (`global.use-fawe`).
- Wait for staff to approve resets with `global.reset-require-confirmation`.
- Spread resets out so they do not all run at once.
- Hide the game's trial spawner messages in the console.
- Build dungeons from your own rooms with `/trial dungeon`.
- Let other plugins see when a chamber is cleared.

### Fixed
- Give your own loot instead of Minecraft's on servers with 100 or more chambers.
- Fix a server crash when closing the bulk-add chest.
- Remove blocks and lava that players added when a chamber resets (`reset.clear-added-blocks`).
- Finish automatic resets that stopped halfway.
- Move players to open ground on a reset instead of into walls.
- Reduce lag from checking for spawners around moving players.
- Hide the wave boss bar after a teleport, death or world change, and fix the pause button's text.

## [1.4.7] - 2026-05-19

### Added
- Turn the reset message off for one chamber in its settings, or for all with `global.reset-complete-alert`.

## [1.4.6] - 2026-05-14

### Fixed
- Fix crashes on Folia when a reset, menu button or spectator mode teleports a player.

## [1.4.5] - 2026-05-13

### Fixed
- Pick up preset spawners outside chambers with Silk Touch.

## [1.4.4] - 2026-05-12

### Added
- Include ready-to-use copies of Minecraft's own trial chamber loot in `loot.yml`.

## [1.4.3] - 2026-05-05

### Added
- Pause a chamber with `/trial pause` or the menu, without losing any of its data.
- Pause a chamber automatically when too many of its vaults and spawners are destroyed (off by default).

## [1.4.2] - 2026-05-02

### Fixed
- Let WorldEdit's `//undo` work normally after you generate a chamber.

## [1.4.1] - 2026-04-29

### Changed
- Open the global settings directly from the main menu.
- Show the real drop chance per item in the loot editor.
- List every command on the help screen.

### Added
- Warn on startup when your `messages.yml` misses lines.

### Fixed
- Register chamber parts that lie close together as one chamber (`discovery.merge-distance-blocks`).

## [1.4.0] - 2026-04-26

### Changed
- Let other plugins supply the snapshot for a reset.

### Added
- Use MiniMessage in every message and menu for gradients, hover text and clickable text; old color codes still work.
- Add more ways for other plugins to build on this one, including custom mobs for spawners outside chambers.
- Remember which preset a placed spawner came from.

### Fixed
- Count the right number of mobs per wave for the number of players.

## [1.3.3] - 2026-04-26

### Added
- Let other plugins add modules, change vault loot and see which mobs spawn in a chamber.

## [1.3.2] - 2026-04-26

### Fixed
- Read the wave size from the spawner's own settings.
- Finish a wave when one of its mobs disappears without being killed.
- Remove the boss bar when a trial spawner is broken.

## [1.3.1] - 2026-04-26

### Added
- Define your own trial spawners in `spawner_presets.yml`, and hand them out with `/trial give`.

## [1.3.0] - 2026-04-23

*Custom mobs from other plugins, and fully translatable menus.*

### Added
- Fill waves with mobs from MythicMobs, EliteMobs, EcoMobs, LevelledMobs, InfernalMobs or Citizens.
- Choose the mobs per chamber in the menu or with `/trial mobs`.
- Drop trial keys for these waves, and let only the player who earned them pick them up.
- Translate every menu text in `messages.yml`, and show a note when a list is empty.
- Correct unsafe numbers in `config.yml` on startup, with a warning.
- Let other plugins react to resets, vaults, waves and other chamber events.

## [1.2.29] - 2026-04-22

### Added
- Use CraftEngine and MythicCrucible items as vault loot.

## [1.2.28] - 2026-04-20

### Added
- Drop loot out of the vault like Minecraft does (`vaults.drop-loot-at-vault`), reserved for the opener for 30 seconds.

### Fixed
- Unlock vaults after a reset in large chambers.

## [1.2.27] - 2026-04-20

### Added
- Show a colored outline around active trial spawners, visible through walls (off by default).

## [1.2.26] - 2026-04-19

### Added
- Edit the server's default loot tables straight from the Loot Tables menu.
- Hide the wave boss bar when a player walks away or the chamber resets.

## [1.2.25] - 2026-04-19

### Added
- Register naturally generated trial chambers automatically (off by default, `discovery.enabled`).

## [1.2.24] - 2026-04-15

### Added
- Use Nexo, ItemsAdder and Oraxen items as vault loot.
- Set custom model data on normal items in `loot.yml`.

## [1.2.23] - 2026-02-14

### Changed
- Load messages faster, and save the time players spent in chambers when the server stops.

### Fixed
- Leave vaults outside registered chambers working as normal.
- Show the custom death message.
- Fix unsafe saving, database leaks and slowly growing memory use.

## [1.2.22] - 2026-01-10

### Fixed
- Tell left and right clicks apart on the menu's teleport button.

## [1.2.21] - 2026-01-10

### Changed
- Clear Minecraft's own record of opened vaults when you reset vaults.

### Fixed
- Keep opened vaults locked after the first five seconds.

## [1.2.20] - 2026-01-10

### Fixed
- Stop players from opening a vault several times by clicking quickly.
- Fix misplaced menu icons.

## [1.2.19] - 2026-01-09

### Added
- Show plugin details with `/trial info`.

### Fixed
- Stop players from dragging items out of menus.
- Stop fast clicking on vaults from giving extra loot.
- Keep the player's key when a vault has no loot to give.

## [1.2.18] - 2026-01-07

### Fixed
- Apply the rest time to spawners outside chambers, also to ones copied from a chamber.

## [1.2.17] - 2026-01-07

### Added
- Set the rest time of trial spawners outside chambers.

## [1.2.16] - 2026-01-06

### Changed
- Make the remaining messages translatable.

### Fixed
- Fix several timing problems and a memory leak.

## [1.2.15] - 2026-01-06

### Fixed
- Make the `spawner-cooldown-minutes` setting work.

## [1.2.14] - 2026-01-06

### Added
- Turn automatic resets off with `default-reset-interval: 0`.

## [1.2.13] - 2026-01-06

### Changed
- Make all messages to players translatable.

### Added
- Set how long trial spawners rest after a wave.
- Undo a chamber reset with WorldEdit.

## [1.2.12] - 2025-12-14

### Fixed
- Stop giving the trial chamber advancement to players in spectator or creative mode.
- Stop duplicate boss bars when a new wave starts right away.

## [1.2.11] - 2025-12-14

### Fixed
- Let trial spawners drop keys again after a chamber reset.

## [1.2.10] - 2025-12-10

### Added
- Give Minecraft's trial chamber advancements in chambers made with the plugin.

## [1.2.9] - 2025-12-07

### Changed
- Show update messages in color in the console.

## [1.2.8] - 2025-12-04

### Changed
- Open the new main menu with `/trial menu`.

### Added
- Rebuild the admin menu with 14 screens, pages, and a way back to where you were.
- Change 13 settings directly in the menu.

### Fixed
- Fix MySQL errors, and problems with menus and boss bars on Folia.

## [1.2.7] - 2025-12-04

### Added
- Give each chamber its own loot tables with `/trial loot`.

## [1.2.6] - 2025-12-04

### Changed
- Make `reset.reset-ominous-spawners` work.

### Added
- Choose whether a reset also restarts trial spawners (`reset.reset-trial-spawners`).

### Fixed
- Let trial spawners drop keys again after a reset.

## [1.2.5] - 2025-11-30

### Added
- Support PlaceholderAPI.
- Show the progress of each trial spawner wave in a boss bar.
- Let players watch a chamber after they die in it.

## [1.2.4] - 2025-11-30

### Added
- Support Folia.

### Fixed
- Show the right duration on tipped arrows from vaults.

## [1.2.3] - 2025-11-24

### Added
- Set how long potion and tipped arrow effects last with `effect-duration`.

## [1.2.2] - 2025-11-23

### Fixed
- Give real ominous bottles instead of uncraftable potions.

## [1.2.1] - 2025-11-22

### Added
- Add Bad Omen potions as vault loot.

### Fixed
- Stop potions and tipped arrows with a custom level from getting their effect twice.

## [1.2.0] - 2025-11-22

### Added
- Run console commands as vault rewards, for example to give money or ranks.

### Fixed
- Explain the mistake when a command reward is written the wrong way.

## [1.1.9] - 2025-11-22

*This version needs a new database: delete the old one before you update.*

### Changed
- **Breaking:** Store normal and ominous vaults separately, which needs a new database.

### Added
- Add potions, tipped arrows, enchantment ranges and worn items to the loot options.
- Show a notice on startup when debug mode is on.

### Fixed
- Give normal and ominous vaults their own cooldown and their own loot.
- Stop vaults from being saved twice, and show the right counts after a reload.

## [1.1.8] - 2025-11-21

*Run `/trial scan <name>` for existing chambers to correct their vault types.*

### Fixed
- Recognise ominous vaults correctly.
- Keep chambers in the menu after `/trial reload`.

## [1.1.7] - 2025-11-21

### Changed
- Allow chambers of up to 750,000 blocks.

### Added
- Split loot into common, rare and unique groups, each with its own number of rolls.
- Give lucky players bonus loot (optional).

### Fixed
- Recognise ominous vaults by their real state.

## [1.1.6] - 2025-11-20

*Vaults opened before this update stay locked until you run `/trial reset <chamber>`.*

### Changed
- **Breaking:** Lock opened vaults until the chamber resets, instead of for 24 or 48 hours.
- Use `/trial generate wand` in place of `/trial add`.

### Added
- Show how many vaults are locked for you in the menu.

### Fixed
- Fix errors and long waits when opening vaults.
- Count opened vaults in the statistics.
- Stop fast clicking from opening a vault more than once.

## [1.1.5] - 2025-10-31

### Changed
- Show the outline of a chamber with particles, and ask for confirmation before pasting it.

### Added
- Check GitHub for new versions.

### Fixed
- Paste chambers correctly with `/trial paste`, and let WorldEdit undo them.

## [1.1.4] - 2025-10-28

### Added
- Paste ready-made trial chambers with `/trial paste`, and list them with `/trial schematics` (needs WorldEdit).

### Fixed
- Show new chambers and changed exits in the menu right away.

## [1.1.3] - 2025-10-28

### Changed
- Replace the back arrow in the loot editor with a Discard button.

### Fixed
- Show every button in the loot editor at once, and react to the first click.

## [1.1.2] - 2025-10-28

### Changed
- Load vault counts in the menu without slowing the server down.

## [1.1.1] - 2025-10-27

### Changed
- Improve small texts in the menu.

### Added
- Show vault counts, players inside and reset times in the chamber overview.

### Fixed
- Show the right times, and stop items from being dragged in the menu.

## [1.1.0] - 2025-10-27

### Added
- Add an admin menu with `/trial menu`.
- Switch single loot items off in `loot.yml` with `enabled`.

### Fixed
- Stop an error when `/trial menu` is used while the plugin is still starting.

## [1.0.9] - 2025-10-26

### Changed
- Prepare for the upcoming admin menu.

## [1.0.8] - 2025-10-26

### Added
- Add the `tcp.admin.generate` permission for registering chambers.

## [1.0.7] - 2025-10-25

### Added
- Undo a generated chamber with WorldEdit's `//undo`, after confirming in chat.
- Generate chambers anywhere, also in empty air.

### Fixed
- Tell you when a chamber name is already in use.

## [1.0.6] - 2025-10-25

### Added
- Add more ways to choose the area for `/trial generate`.

## [1.0.5] - 2025-10-25

### Changed
- Raise the smallest chamber size to 31 by 15 by 31 blocks.

### Added
- Add more options and tab completion to `/trial generate`.

## [1.0.4] - 2025-10-25

### Fixed
- Fix a database error on startup.

## [1.0.3] - 2025-10-25

### Fixed
- Include everything the plugin needs in the download.

## [1.0.2] - 2025-10-25

### Fixed
- Make `/trial`, `/trial help` and `/trial list` work right after startup.

## [1.0.1] - 2025-10-24

### Fixed
- Fix the plugin failing to start.

## [1.0.0] - 2025-10-24

*First release.*

### Added
- Save chambers as snapshots, and reset them on a schedule with warnings.
- Give each player their own vault loot from loot tables you control.
- Protect chambers, with WorldGuard, WorldEdit and PlaceholderAPI support.
- Track statistics and show leaderboards.

[2.5.4]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v2.5.3...v2.5.4
[2.5.3]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v2.5.2...v2.5.3
[2.5.2]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v2.5.1...v2.5.2
[2.5.1]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v2.5.0...v2.5.1
[2.5.0]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v2.4.3...v2.5.0
[2.4.3]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v2.4.2...v2.4.3
[2.4.2]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v2.4.1...v2.4.2
[2.4.1]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v2.4.0...v2.4.1
[2.4.0]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v2.3.1...v2.4.0
[2.3.1]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v2.3.0...v2.3.1
[2.3.0]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v2.2.3...v2.3.0
[2.2.3]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v2.2.2...v2.2.3
[2.2.2]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v2.2.1...v2.2.2
[2.2.1]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v2.2.0...v2.2.1
[2.2.0]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v2.1.0...v2.2.0
[2.1.0]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v2.0.12...v2.1.0
[2.0.12]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v2.0.11...v2.0.12
[2.0.11]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v2.0.10...v2.0.11
[2.0.10]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v2.0.9...v2.0.10
[2.0.9]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v2.0.8...v2.0.9
[2.0.8]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v2.0.7...v2.0.8
[2.0.7]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v2.0.4...v2.0.7
[2.0.4]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v2.0.1...v2.0.4
[2.0.1]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v2.0.0...v2.0.1
[2.0.0]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.8.1...v2.0.0
[1.8.1]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.8.0...v1.8.1
[1.8.0]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.7.3...v1.8.0
[1.7.3]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.7.2...v1.7.3
[1.7.2]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.7.1...v1.7.2
[1.7.1]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.7.0...v1.7.1
[1.7.0]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.6.3...v1.7.0
[1.6.3]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.6.2...v1.6.3
[1.6.2]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.6.1...v1.6.2
[1.6.1]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.6.0...v1.6.1
[1.6.0]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.5.22...v1.6.0
[1.5.22]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.5.21...v1.5.22
[1.5.21]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.5.20...v1.5.21
[1.5.20]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.5.19...v1.5.20
[1.5.19]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.5.18...v1.5.19
[1.5.18]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.5.17...v1.5.18
[1.5.17]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.5.16...v1.5.17
[1.5.16]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.5.15...v1.5.16
[1.5.15]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.5.14...v1.5.15
[1.5.14]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.5.13...v1.5.14
[1.5.13]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.5.12...v1.5.13
[1.5.12]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.5.11...v1.5.12
[1.5.11]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.5.10...v1.5.11
[1.5.10]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.5.9...v1.5.10
[1.5.9]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.5.8...v1.5.9
[1.5.8]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.5.7...v1.5.8
[1.5.7]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.5.6...v1.5.7
[1.5.6]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.5.5...v1.5.6
[1.5.5]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.5.4...v1.5.5
[1.5.4]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.5.2...v1.5.4
[1.5.2]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.5.1...v1.5.2
[1.5.1]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.5.0...v1.5.1
[1.5.0]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.4.7...v1.5.0
[1.4.7]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.4.6...v1.4.7
[1.4.6]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.4.5...v1.4.6
[1.4.5]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.4.4...v1.4.5
[1.4.4]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.4.3...v1.4.4
[1.4.3]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.4.2...v1.4.3
[1.4.2]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.4.1...v1.4.2
[1.4.1]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.4.0...v1.4.1
[1.4.0]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.3.3...v1.4.0
[1.3.3]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.3.2...v1.3.3
[1.3.2]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.3.1...v1.3.2
[1.3.1]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.3.0...v1.3.1
[1.3.0]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.2.29...v1.3.0
[1.2.29]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.2.28...v1.2.29
[1.2.28]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.2.27...v1.2.28
[1.2.27]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.2.26...v1.2.27
[1.2.26]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.2.25...v1.2.26
[1.2.25]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.2.24...v1.2.25
[1.2.24]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.2.23...v1.2.24
[1.2.23]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.2.22...v1.2.23
[1.2.22]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.2.21...v1.2.22
[1.2.21]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.2.20...v1.2.21
[1.2.20]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.2.19...v1.2.20
[1.2.19]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.2.18...v1.2.19
[1.2.18]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.2.17...v1.2.18
[1.2.17]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.2.16...v1.2.17
[1.2.16]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.2.15...v1.2.16
[1.2.15]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.2.14...v1.2.15
[1.2.14]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.2.13...v1.2.14
[1.2.13]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.2.12...v1.2.13
[1.2.12]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.2.11...v1.2.12
[1.2.11]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.2.10...v1.2.11
[1.2.10]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.2.9...v1.2.10
[1.2.9]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.2.8...v1.2.9
[1.2.8]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.2.7...v1.2.8
[1.2.7]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.2.6...v1.2.7
[1.2.6]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.2.5...v1.2.6
[1.2.5]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.2.4...v1.2.5
[1.2.4]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.2.3...v1.2.4
[1.2.3]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.2.2...v1.2.3
[1.2.2]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.2.1...v1.2.2
[1.2.1]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.2.0...v1.2.1
[1.2.0]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.1.9...v1.2.0
[1.1.9]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.1.8...v1.1.9
[1.1.8]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.1.7...v1.1.8
[1.1.7]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.1.6...v1.1.7
[1.1.6]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.1.5...v1.1.6
[1.1.5]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.1.4...v1.1.5
[1.1.4]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.1.3...v1.1.4
[1.1.3]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.1.2...v1.1.3
[1.1.2]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.1.1...v1.1.2
[1.1.1]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.1.0...v1.1.1
[1.1.0]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.0.9...v1.1.0
[1.0.9]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.0.8...v1.0.9
[1.0.8]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.0.7...v1.0.8
[1.0.7]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.0.6...v1.0.7
[1.0.6]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.0.5...v1.0.6
[1.0.5]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.0.4...v1.0.5
[1.0.4]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.0.3...v1.0.4
[1.0.3]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.0.2...v1.0.3
[1.0.2]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.0.1...v1.0.2
[1.0.1]: https://github.com/ESMP-FUN/BetterTrialChambers/compare/v1.0.0...v1.0.1
