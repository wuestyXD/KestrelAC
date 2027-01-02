# Changelog

## 3.2.0

### Checks and packet handling
- Phase checks the current player width/height, skips swimming and fall-flying poses, and tests actual shifted block collision shapes against the player box. Partial block shapes are cached per position and block data so ordinary movement does not query shapes every packet.
- Scaffold flags fast underfoot placement when the look direction is far from the clicked block (`max-angle`, default 45 degrees) instead of using pitch alone.
- KillAura rotation snap and multi-target burst checks are opt-in and disabled by default.
- AutoArmor is disabled by default and uses armor change events with a short change window.
- FastPlace counts real block placements and FastBreak ignores creative/spectator players.
- AntiKnockback has configurable delay, max ping, required streak and streak reset time.
- BadPackets flags negative attack entity ids; packet validation lives in `PacketValidator`.
- Violation tracking moved to a synchronized ledger with isolated snapshots and clamped decay.
- Prediction work is limited to one in-flight task per player, and pending flags are cleared on disable.

### Prediction and physics
- Flight clamps expected vertical movement against real collision shapes before flagging, with a fast foot-support path for full blocks.
- Unexpected collision shifts are checked against shifted block shapes, so partial blocks and slabs behave correctly.
- Cave and container visibility updates triggered by TNT/creeper explosions, falling blocks, pistons, buckets, liquids, growth, structure growth and ice/snow changes.

### Anti-ESP and freecam caves
- Disabling Anti-ESP or cave hiding restores visible blocks and clears viewer caches, eye state, pending queues and in-flight scans, so re-enabling after a reload recomputes visibility even for stationary players. While Anti-ESP is disabled, block and explosion events are ignored and pending block changes are cleared every update, preventing memory buildup on long-running servers.
- Anti-ESP caches per-viewer state grouped by chunk with a conservative chunk-sphere cone prefilter, and queues block changes for the next update tick, coalescing building bursts into one geometry pass. A viewer is invalidated only when a changed block intersects a sight segment from the eye to the container center or any box corner sample used by `OcclusionUtil`. A conservative cone/sphere prefilter skips unrelated containers and nearby container boxes are cached per viewer until the container index, mode, distance or viewer position changes. Inventory container changes and chunk loads use targeted invalidation; forced refresh is throttled to once per second per viewer.
- Cave visibility queues track membership alongside ordering, clean both on chunk unload, prune and chunk rescans, and never clear unrelated viewers' progress.
- Newly scanned cave candidates are enqueued immediately for nearby viewers instead of waiting for the current queue to drain.
- Occlusion changes select cave candidate chunks with a conservative shadow cone from the eye through the changed block sphere, then recheck candidates with an exact segment/AABB test. A wall next to the viewer therefore updates caves dozens of blocks behind it, while unrelated candidate chunks are skipped; pending changes are coalesced and throttled to once per second.
- Cave checks respect both a per-viewer budget and a global per-tick budget (`cave-total-checks-per-tick`, default 400) shared across viewers. Default scan speed is 64 columns per tick and `cave-checks-per-tick` is 80; config version 11 lowers old default scan speed and adds the global budget, while version 10 lowered the old default 200 checks budget.
- Fluid flow, spread, growth, buckets, piston moves and explosions update the cave index without forcing redundant scans.

### Learning
- Both the Gaussian session model and the neural model require real labeled sessions from both classes before reporting predictions; synthetic baselines or pretraining no longer make a model trusted.
- The Gaussian baseline prior fades linearly with real sessions and reaches zero at `engine.min-samples` (default 20), so predictions are not permanently dominated by hardcoded priors. `algorithms.yml` version 6 updates the old default 100 to 20.
- Neural sample counters are atomic and persisted separately in format 4. Training features are captured on the main thread before async training.
- The Gaussian model uses equal class priors, so an uneven number of auto-trained legit sessions does not bias scores toward the majority class.
- Auto-training keeps a 100-session initial legit buffer and limits further legit sessions relative to confirmed cheat sessions; the limit also applies in `CHECKS` mode through the neural engine counters.

### Config and tests
- Config is split into `config.yml`, `checks.yml`, `algorithms.yml` and `punishments.yml`; missing keys are restored with comments, broken YAML is backed up, and legacy `anticheat.checks` values migrate into `checks.yml`.
- Versioned migrations cover config versions up to 11, checks version 2 and algorithms version 6; legacy version readers preserve old values before defaults are merged.
- Tests cover Phase hitbox collision shapes, cave queue cleanup and refresh throttling, exact sightline geometry, baseline decay, class-prior balance, learning balance, config migrations/validation, collision math, prediction trackers, packet validation and scripts.
- MockBukkit integration tests load the real plugin, dispatch block events through the plugin manager, run scheduler ticks for Anti-ESP, cave scanning, Phase hitbox checks, block snapshot invalidation and async training paths, and verify real listener/queue/visibility behavior. A global cave ray budget test confirms per-tick raycasts stay under the configured total. CI runs the build and tests on `main`, pull requests and `dev/**` branches.
- Block snapshot invalidation uses an exact 3-block radius for single block, liquid, growth and bucket changes. Large batches such as explosions and large structure growth are grouped by chunk once, then each player checks only blocks in their 3×3 neighboring chunks against the same exact radius; listeners cover buckets, liquid flow, growth, fading, block forms and structure growth.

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
