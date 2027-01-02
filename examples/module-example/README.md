# KestrelAC Java module example

This folder shows how to extend KestrelAC with external Java code without rebuilding the plugin.

## What is included

- `ExampleAlgorithm` implements `dev.kestrel.ml.algorithms.DetectionAlgorithm` (id `example`).
- `ExampleClickBurstCheck` extends `dev.kestrel.api.ExtensionCheck` (check name `ExampleClickBurst`).
- Service files in `resources/META-INF/services/` register both through `java.util.ServiceLoader`.

## Build

```bash
./build.sh
```

The script invokes the Gradle wrapper task `exampleModuleJar` from the plugin project, so the example is compiled against the same Paper API and KestrelAC classes. Pass `GRADLE_ARGS=""` if you do not want offline mode.

## Install

Copy `build/KestrelAC-ExampleModule.jar` into `plugins/KestrelAC/modules/`, then restart the server or run `/kestrel reload`.

Check loaded modules:

```text
/kestrel modules
/kestrel algorithms
```

Enable the example algorithm in `algorithms.yml`:

```yaml
engine:
  algorithms: [gaussian, example]
```

## ExtensionCheck hooks

Override any of these methods in your check:

- `onMove(player, data, from, to, onGround, packetIntervalMs)`
- `onAttack(player, data, entityId)`
- `onBlockPlace(player, data, blockX, blockY, blockZ, face)`
- `onBlockBreak(player, data, digStatus)`
- `onUseItem(player, data)`
- `onInventoryClick(player, data, cursorType)`
- `onCombatEnd(player, data, reason)`

A check can also implement Bukkit `Listener`; it is registered automatically on bind and unregistered on unload. Use `flag(player, data, detail, weight)` to report through the normal KestrelAC threshold and punishment pipeline.
