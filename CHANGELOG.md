# Changelog

## 3.2.0

### World updates
- Anti-ESP and cave hiding now refresh tracked blocks after TNT/creeper explosions, falling blocks, pistons, buckets, liquid flow, block growth, structure growth and ice/snow fading.
- Cave index now creates a chunk entry when a changed block becomes a new underground candidate.

### Performance
- Block snapshot reads are cached per tick and block position instead of reading seven blocks for every movement packet.
- Flight skips expensive foot collision scans when the block below is a full occluding block.
- Cave index drops chunks farther than the configured radius from all players and clears their queued visibility checks.
- Cave chunk requests and visibility queues are capped by the server view distance, so very large `cave-max-distance` values do not loop over unloaded chunk rings.
- Cave visibility queues refresh after 2.5 blocks of eye movement, about 10 degrees of rotation or 5 seconds instead of every 1.5 blocks, 5 degrees or 1 second.
- Anti-ESP caches per-viewer eye state and an index version, skipping container occlusion scans while the viewer and container index have not changed.

### Physics
- Flight prediction now clamps the expected vertical move against block collision shapes when an offset looks suspicious, so slabs, ceilings and partial blocks do not require flagging to get collision compensation.
- Phase checks the full player hitbox against actual block collision shapes instead of only material names, so open doors, trapdoors, fences and partial blocks use their real shapes.

### Review fixes 2
- Phase now uses the player's current pose width/height (crawling/swimming included), skips swimming and fall-flying poses, and checks the box bounds before reading block collision shapes.
- Added `CheckRules.phaseHeight` test coverage for normal, crouched, swimming and invalid heights.
- NetworkAlgorithm readiness and `CombatEngine.predict` now use the same trusted check that requires processed samples from both classes.
- Auto-training legit sessions is capped relative to labeled cheat sessions (`legit <= cheat * 2 + 20`) so legit data cannot swamp the training set; added `LearningBalanceTest`.
- Fresh `algorithms.yml` uses `min-samples: 20`; config version 6 lowers the old default 100 to 20 while keeping custom values.
- Anti-ESP cache invalidation is now targeted to viewers near the changed block instead of bumping one global index for every block change.
- Cave hiding clears visibility queues only for viewers near changed blocks/chunks, so breaking a wall updates hidden blocks behind it without waiting for a global refill.
- Config version readers no longer hardcode old defaults for missing files; legacy `config.yml` + legacy checks migration now applies version 1 checks migration when `checks.yml` is absent.

### Review fixes 4
- Freecam cave scanning now enqueues newly scanned chunk candidates directly for nearby viewers, so new caves and new chunks are hidden while older queue entries are still processing.
- Viewer queues track their queued positions in a set, removing quadratic duplicate checks. Explosion/block batches invalidate affected viewers once per batch instead of once per block.
- Anti-ESP forced refreshes from block changes are throttled to at most once per second per viewer, so dense building does not trigger a full container recheck every 5 ticks.
- Anti-ESP chunk invalidation uses horizontal distance and pending per-viewer invalidation.
- Pending prediction flags are cleared on plugin disable.
- Added `LearningEngine.baselineWeight` decay test; ML baseline weight drops from 100 to 20 at 20/20 real sessions and below 5 at 100/100.

### Review fixes 3
- Freecam cave visibility no longer clears all viewer queues on every scanned chunk. Chunk scan completion leaves queues alone; structural block changes mark affected viewers for a later refill and push currently hidden blocks back to the front of their queue.
- Fluid flow, block spread, fading, growth and buckets refresh only the block index without invalidating occlusion queues; placement, breaking, explosions, entity changes and pistons use the scoped invalidation.
- Anti-ESP explosions, pistons and entity changes now invalidate only nearby viewers and only when the changed block can affect occlusion; chunk-load invalidation uses horizontal distance, and the empty `if (changed)` block was removed.
- `LearningEngine` baseline weight now fades with real sessions (`100 / (1 + min(cheat, legit) / 5)`), with a test.
- Auto-train balancing also applies in `CHECKS` mode via `CombatEngine` real sample counts; those counters are now atomic and exposed with getters.
- Phase uses the player's current width/height, skips swimming/fall-flying poses and checks box overlap before block collision shapes. Added pose-height tests.
- Prediction jobs in `BaseCheck` are limited to one in-flight task per player so flags with VL % 5 do not queue unbounded async work.

### Review fixes
- Fixed legacy config migration order: `checks.yml` is no longer pre-created before `KestrelConfig`, and old config versions are read before defaults are merged so versioned migrations actually run.
- Added migration tests for copying old `anticheat.checks` values into fresh and existing `checks.yml` and for reading legacy config versions.
- Scaffold now flags fast underfoot placement only when the look direction is far from the clicked block (`max-angle`, default 45 degrees), covering spoofed placements without flagging normal bridging by pitch alone.
- KillAura rotation snap and multi-target burst checks are switchable and disabled by default (`snap-enabled`, `multi-target-enabled`).
- AutoArmor is disabled by default and uses a short change window to catch staged armor swaps; checks.yml comments now match.
- FastPlace counts real `BlockPlaceEvent` placements; FastBreak ignores creative and spectator players.
- Anti-ESP default container distance is 64 blocks instead of unlimited.
- CombatEngine feature extraction is synchronized and `lastPrediction` is volatile; code fallback defaults were aligned with checks.yml values.
- Removed the duplicate unused AntiKnockbackCheck from PacketManager.
- Fixed Phase block collision boxes missing the block coordinate shift; added a regression test for shifted boxes.
- Added config migrations for checks version 2 (disable AutoArmor for old configs), config version 9 (64 block anti-ESP distance for old zero values), and preserved the real-session auto-train default.
- CombatEngine trust now requires processed samples from both classes; model format version 4 persists both counts and has a unit test.
- Anti-ESP increments its view cache version on wall placements, breaks, explosions, entity changes and pistons.
- PacketManager uses PacketValidator instead of duplicate local bounds/rotation checks.
- models keep auto-train-legit enabled by default again so real legit sessions can accumulate.

### Checks
- AntiKnockback now has configurable check delay, max ping, required streak and streak reset time; high-ping victims are skipped and old streaks expire.
- Violation tracking moved to a synchronized ledger with isolated snapshots and clamped decay totals.

### Learning
- The baseline priors no longer make the learning model trusted on their own. Real labeled sessions are required before predictions are used.
- The neural model also requires real samples before it is shown as trusted; synthetic pretraining was removed and the saved model stores the real sample count.

### Protocol
- BadPackets also flags negative attack entity ids.

### Tests
- Updated learning engine tests for real-session trust semantics.
- Extracted algorithm config validation into `ConfigValidator` and added unit tests for all warning branches.

## 3.1.0

### Checks

- Packet checks for combat, movement and player actions with per-check thresholds, total VL threshold and violation decay.
- KillAura: hitbox angle, ray misses, aim rotation, rotation snaps, multi-target bursts and CPS.
- Reach: item attack range component, attribute fallback and ping compensation.
- Speed: sliding movement window, sprint bounds, potion, jump boost, Soul Speed and ice handling; sustained soft speed above the base limit accumulates advantage and flags separately from the hard tolerance.
- Flight, Elytra, Spider, Jesus, NoFall, Phase and Timer checks with collision, ping and state handling.
- Scaffold, FastPlace, FastBreak, BadPackets, InventoryMove, Regen, FastBow, AntiKnockback and optional AutoArmor.
- Nearby entity lookup for combat checks with a world fallback for distant targets.

### Anti-ESP and visibility

- Container replacement behind occluding blocks or everywhere with `mode: always`.
- Underground cave hiding for freecam: only blocks below the surface with enough solid cover are replaced and restored when visible again.
- Wall visibility: player and nametag stay visible, armor and held items are hidden until line of sight returns.

### Learning and extensions

- Session learning with `CHECKS`, `LEARNING` and `HYBRID` modes and a memory-bounded session store.
- Local algorithms (`gaussian`, `network`, `heuristic`) and optional HTTP provider with local fallback.
- Sandboxed Rhino scripts for checks and algorithms, plus `AuraBait` decoy check.
- Java extension API with `ServiceLoader` modules from `plugins/KestrelAC/modules`.
- `watch` level in `/kestrel flags`, model training commands and CSV export.

### Config and punishments

- Punishments run commands configured in `anticheat.punishment.commands` with `{player}`, `{check}`, `{reason}` and `{duration}` placeholders.
- `command`, `setback` and `fancy-ban` punishment types; `punishments.yml` controls the animation and its settings.
- Automatic config migrations, validation warnings and command messages with a consistent format.
- Plugin loads without ProtocolLib; packet checks are disabled in that case.

### Fixes

- Script trigger `inventory_click` now receives window click packets regardless of the AutoArmor setting and on modern protocol versions.
- `/kestrel alerts` actually stops alerts for the player; receivers are tracked on join/quit instead of falling back to the permission check on every broadcast.
- NoFall counts each fall once: landing waits briefly for the fall damage event, cancelled damage counts as protected, and only a missing event records a suspicious fall.
- AutoArmor and FastBreak listeners are registered without ProtocolLib; AutoArmor is enabled by default now that it uses armor change events.
- `use_item_on` parsing uses ProtocolLib's moving block position wrapper first, with NMS reflection only as a fallback.
- Removed the old multi-target ratio flag that double-counted the same burst as the new target burst check; aim snap and target burst thresholds are more conservative.
- Phase checks all hitbox corners at feet and head height instead of only two center blocks.
- Dropped packet bursts trigger the teleport grace to avoid movement false positives after main-thread backlog.
- Startup check count reports all 19 built-in checks.
- README states the required JDK 21/17 for the bundled Gradle; JDK 27 is not supported by Gradle 8.10.2.
- NoFall accumulates descent distance across packets instead of checking a single movement packet.
- FastPlace ignores non-block items and clicks on interactable blocks unless sneaking.
- FastBreak counts actual block breaks from `BlockBreakEvent` instead of dig stop packets.
- AutoArmor uses `PlayerArmorChangeEvent` to detect multiple armor changes within one tick.
- Scaffold only treats placing blocks under feet while looking up as suspicious; Spider requires low horizontal speed and ignores ladders and vines.
- Regen accounts for the active regeneration effect level interval.
- Removed the stationary-target aim rotation heuristic that flagged normal mouse movement.
- Remote model provider is cached and queried asynchronously on the main thread; violation decay runs on the main thread and session feature extraction takes a synchronized snapshot.
- Safer defaults: setback punishment with no commands, occluded container hiding and lower cave scanning budgets.
- Config split: `checks.yml` now holds all check settings; old `anticheat.checks` sections are migrated automatically.
- Config files self-heal on startup and reload: missing keys are re-added with defaults and a `# добавлено` comment, broken YAML is backed up to `.broken` and regenerated.

### Other

- Static documentation site in `docs/site/` with Russian quick-start tutorial.
- Gradle build, GitHub Actions CI and JUnit tests, including tests for config merging, alert subscriptions, check rules and NoFall fall tracking.

## 3.0.0

- Initial public release: packet checks, local learning model, anti-ESP, wall visibility, scripts, Java extension API and configurable punishment commands.
