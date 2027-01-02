# KestrelAC

Anticheat plugin for Paper, Purpur and compatible Bukkit forks. Checks movement, combat and player actions from packets, supports training a local model from admin-marked sessions, and can hide containers, underground caves and equipment from clients.

## Requirements

- Paper or Purpur, built against the 1.20.1 API and tested on Paper 26.3. Older 1.20.1-1.21.x builds are not covered by automated integration tests yet
- Java 17 or newer
- ProtocolLib for packet checks. Without it the plugin still loads, anti-ESP and wall visibility work, packet checks stay off.

Prebuilt jars are on [Modrinth](https://modrinth.com/plugin/kestrelac). Sources can be built with:

```bash
./gradlew build
```

Build with JDK 21 or 17. The project targets Java 17, but the bundled Gradle 8.10.2 does not support newer JDKs such as 27. The jar is written to `build/libs/KestrelAC-3.2.0.jar`. Drop it into `plugins/`, optionally add ProtocolLib, and restart the server. Files are created in `plugins/KestrelAC/`:

- `config.yml` - general plugin settings, anti-ESP, wall visibility, punishment commands
- `checks.yml` - thresholds and tuning for every check
- `algorithms.yml` - learning mode, memory limit, algorithms, model provider
- `punishments.yml` - fancy-ban animation and `{duration}` for punishment commands

## Commands

| Command | Description |
|---|---|
| `/kestrel info` | Plugin version, model and learning state |
| `/kestrel flags <player>` | Violations, total VL, watch level, last model score |
| `/kestrel whitelist <player>` | Toggle full bypass for a player |
| `/kestrel train cheat\|legit <player>` | Label the current session for training |
| `/kestrel reset learning` | Clear learned sessions |
| `/kestrel algorithms` | List registered and enabled algorithms |
| `/kestrel export csv` | Export learning data to `learning/export.csv` |
| `/kestrel model info\|provider\|test` | Model provider controls |
| `/kestrel anti-esp info\|refresh` | Anti-ESP status and refresh |
| `/kestrel debug <player> [on\|off]` | Movement packet and flag logs |
| `/kestrel scripts` | Loaded script checks and algorithms |
| `/kestrel modules` | Loaded Java modules from `plugins/KestrelAC/modules` |
| `/kestrel links` | Modrinth and Discord links |
| `/kestrel reload` | Reload configs, scripts and modules |
| `/kestrel alerts` | Toggle alerts for yourself |

`/kac` is an alias for `/kestrel`. Commands require `kestrel.admin`. Alerts use `kestrel.alerts`, full bypass uses `kestrel.bypass`, and `kestrel.exempt.<check>` exempts one check.

## Punishments

The plugin does not have its own ban or kick commands. `anticheat.punishment.type` accepts `command`, `setback` and `fancy-ban`:

- `command` runs `anticheat.punishment.commands` from the console
- `setback` teleports the player back to the last safe position
- `fancy-ban` plays the animation from `punishments.yml`, then runs the configured commands

Placeholders in commands: `{player}`, `{check}`, `{reason}`, `{duration}`. `{duration}` comes from `punishments.yml` (`sequence.duration`).

```yaml
anticheat:
  punishment:
    type: fancy-ban
    require-total-threshold: true
    commands:
      - "litebans:ban {player} {duration} {reason}"
```

A punishment needs both the check threshold and the total VL threshold (`engine.flag-threshold`, default 80) while `require-total-threshold` is true. The model never lowers thresholds and never punishes by itself.

## Checks and learning

Built-in checks cover combat (KillAura, Reach, FastBow, AntiKnockback, optional AutoArmor), movement (Speed, Flight, Elytra, Spider, Jesus, NoFall, Phase, Timer) and player actions (Scaffold, FastPlace, FastBreak, BadPackets, InventoryMove, Regen).

KillAura checks attack angle, hitbox ray misses, repeated rotation on stationary targets, rotation snaps before hits, multi-target bursts and CPS. Reach uses the item attack range component when available, fallback attribute values and a ping buffer. Speed and Flight account for sprinting, collisions, potions, ice, elytra and knockback.

`algorithms.yml` sets `engine.mode` (`CHECKS`, `LEARNING` or `HYBRID`) and `engine.memory-limit-mb`. The learning store grows as sessions are added and starts small. Session files are kept in `plugins/KestrelAC/learning/`. Local scoring uses `gaussian`, `network` and `heuristic` algorithms; `gaussian` ships with a baseline prior that fades out as real labeled sessions accumulate, and predictions stay neutral until both classes reach `engine.min-samples`. An external HTTP provider can be configured with `engine.provider: api`; it falls back to local scoring on errors.

## Anti-ESP and wall visibility

`anti-esp` replaces chest-like containers with `replacement` for viewers. With `hide-caves: true` it also hides underground non-solid blocks that are covered by solid terrain, while leaving the surface, trees, water and buildings alone. Freecam is not punished; hidden data is simply not sent. `cave-scan-columns-per-tick`, `cave-checks-per-tick` and the shared `cave-total-checks-per-tick` limit per-tick load.

`wall-visibility` keeps the player entity and nametag visible behind walls, but removes armor and held items while line of sight is blocked. Equipment is restored immediately when the target becomes visible again, including a one-tick prediction when leaving cover.

## Scripts and modules

JavaScript checks and algorithms can be dropped into `plugins/KestrelAC/scripts/checks/` and `scripts/algorithms/`. Scripts run in a bundled Rhino sandbox without Java class access, with a 25 ms limit per call. Details are written to `scripts/README.txt` on first start; examples are in `scripts/examples/`.

Java extensions implementing `DetectionAlgorithm` or extending `ExtensionCheck` are loaded from jars in `plugins/KestrelAC/modules` via `ServiceLoader`. A ready example with both an algorithm and a check is in `examples/module-example/`.

## Documentation

The documentation site is in `docs/site/`. Run it locally with:

```bash
cd docs/site
python3 -m http.server 8080
```

Open `http://127.0.0.1:8080/`. Release notes are in [`CHANGELOG.md`](CHANGELOG.md).

Config files are merged with bundled defaults on startup and reload. Missing keys are added back with their default value (check settings default to enabled) and marked with a `# добавлено` comment. A YAML file that fails to parse is saved as `<name>.broken` and recreated from defaults. Old `config.yml` files with an `anticheat.checks` section are migrated into `checks.yml` automatically.

Discord: [https://discord.gg/uzCAvUavCr](https://discord.gg/uzCAvUavCr)
