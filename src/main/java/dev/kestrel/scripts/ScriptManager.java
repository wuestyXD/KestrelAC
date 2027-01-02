package dev.kestrel.scripts;

import dev.kestrel.KestrelAC;
import dev.kestrel.data.PlayerData;
import dev.kestrel.ml.algorithms.AlgorithmEnsemble;
import dev.kestrel.utils.HitboxGeometry;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

public final class ScriptManager implements Listener {
   private static final Set<String> RESERVED_CHECKS = Set.of(
      "flight",
      "speed",
      "jesus",
      "spider",
      "nofall",
      "phase",
      "timer",
      "killaura",
      "reach",
      "autoarmor",
      "fastbow",
      "antiknockback",
      "fastplace",
      "fastbreak",
      "scaffold",
      "inventorymove",
      "regen",
      "badpackets",
      "elytra"
   );
   private static final Set<String> RESERVED_ALGORITHMS = Set.of("gaussian", "network", "heuristic");
   private static final double ESCAPE_DISTANCE = 6.0;
   private static final long COMBAT_TIMEOUT_MS = 8000L;
   private final KestrelAC plugin;
   private final File checksDir;
   private final File algorithmsDir;
   private final DecoyManager decoyManager;
   private final Map<UUID, ActiveCombat> activeCombats = new HashMap<>();
   private final Map<String, ScriptCheck> checksByName = new HashMap<>();
   private final Map<String, List<ScriptCheckDefinition>> definitionsByTrigger = new HashMap<>();
   private final Map<String, Map<UUID, Long>> cooldowns = new HashMap<>();
   private final List<String> registeredAlgorithmIds = new ArrayList<>();
   private final BukkitTask combatTask;
   private ScriptRuntime runtime;

   public ScriptManager(KestrelAC plugin) {
      this.plugin = plugin;
      File scriptsDir = new File(plugin.getDataFolder(), "scripts");
      this.checksDir = new File(scriptsDir, "checks");
      this.algorithmsDir = new File(scriptsDir, "algorithms");
      this.prepareDirectories();
      this.decoyManager = new DecoyManager(plugin);
      this.runtime = new ScriptRuntime(this::warn, RESERVED_CHECKS, RESERVED_ALGORITHMS);
      plugin.getServer().getPluginManager().registerEvents(this, plugin);
      this.combatTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tickCombats, 5L, 5L);
   }

   private void prepareDirectories() {
      this.checksDir.mkdirs();
      this.algorithmsDir.mkdirs();
      this.saveDefault("scripts/README.txt");
      this.saveDefault("scripts/examples/custom_check.js.example");
      this.saveDefault("scripts/examples/custom_algorithm.js.example");
      this.saveDefault("scripts/checks/aura_bait.js");
   }

   private void saveDefault(String resource) {
      File target = new File(this.plugin.getDataFolder(), resource);
      if (!target.exists()) {
         try {
            this.plugin.saveResource(resource, false);
         } catch (Throwable error) {
            this.warn("Could not save default " + resource + ": " + error.getMessage());
         }
      }
   }

   public void reload() {
      AlgorithmEnsemble ensemble = this.plugin.getModelGateway() == null ? null : this.plugin.getModelGateway().getAlgorithms();
      if (ensemble != null) {
         for (String id : this.registeredAlgorithmIds) {
            ensemble.unregister(id);
         }
      }

      this.registeredAlgorithmIds.clear();
      this.checksByName.clear();
      this.definitionsByTrigger.clear();
      this.cooldowns.clear();
      this.activeCombats.clear();
      this.decoyManager.removeAll();
      this.runtime = new ScriptRuntime(this::warn, RESERVED_CHECKS, RESERVED_ALGORITHMS);
      this.loadScripts(this.checksDir, true);
      this.loadScripts(this.algorithmsDir, false);
      for (ScriptCheckDefinition definition : this.runtime.checks()) {
         ScriptCheck check = new ScriptCheck(this.plugin, definition);
         this.checksByName.put(definition.name.toLowerCase(Locale.ROOT), check);
         for (String trigger : definition.triggers) {
            this.definitionsByTrigger.computeIfAbsent(trigger, key -> new ArrayList<>()).add(definition);
         }
      }

      if (ensemble != null) {
         for (ScriptAlgorithmDefinition definition : this.runtime.algorithms()) {
            ScriptAlgorithm algorithm = new ScriptAlgorithm(this.runtime, definition);
            if (ensemble.register(algorithm)) {
               this.registeredAlgorithmIds.add(definition.id);
            } else {
               this.warn("Algorithm '" + definition.id + "' conflicts with a registered algorithm");
            }
         }

         Set<String> registered = new HashSet<>(ensemble.registeredIds());
         for (String enabled : ensemble.enabledIds()) {
            if (!registered.contains(enabled.toLowerCase(Locale.ROOT))) {
               this.warn("algorithms.yml enables unknown algorithm '" + enabled + "'");
            }
         }
      }

      this.plugin.getLogger().info("[Scripts] Loaded " + this.checksByName.size() + " check(s) and " + this.registeredAlgorithmIds.size() + " algorithm(s)");
   }

   private void loadScripts(File directory, boolean checkMode) {
      if (!directory.isDirectory()) {
         return;
      }

      File[] files = directory.listFiles((dir, name) -> name.endsWith(".js"));
      if (files == null || files.length == 0) {
         return;
      }

      List<File> sorted = new ArrayList<>();
      for (File file : files) {
         sorted.add(file);
      }

      sorted.sort(Comparator.comparing(File::getName));
      for (File file : sorted) {
         try {
            String source = Files.readString(file.toPath(), StandardCharsets.UTF_8);
            if (checkMode) {
               this.runtime.loadCheckScript(source, file.getName());
            } else {
               this.runtime.loadAlgorithmScript(source, file.getName());
            }
         } catch (IOException error) {
            this.warn("Cannot read " + file.getName() + ": " + error.getMessage());
         }
      }
   }

   public void onMove(Player player, PlayerData data, Location from, Location to, boolean onGround, long packetIntervalMs) {
      this.dispatch("move", player, data, vars -> {
         double dx = to.getX() - from.getX();
         double dy = to.getY() - from.getY();
         double dz = to.getZ() - from.getZ();
         double horizontal = Math.hypot(dx, dz);
         vars.put("x", to.getX());
         vars.put("y", to.getY());
         vars.put("z", to.getZ());
         vars.put("yaw", (double)to.getYaw());
         vars.put("pitch", (double)to.getPitch());
         vars.put("dx", dx);
         vars.put("dy", dy);
         vars.put("dz", dz);
         vars.put("horizontalDistance", horizontal);
         vars.put("onGround", onGround);
         vars.put("packetIntervalMs", (double)packetIntervalMs);
         vars.put("speed", packetIntervalMs > 0L ? horizontal / ((double)packetIntervalMs / 1000.0) : 0.0);
      });
   }

   public void onAttack(Player player, PlayerData data, int entityId) {
      if (player == null || data == null || !player.isOnline()) {
         return;
      }

      Entity target = this.findEntity(player, entityId);
      boolean decoy = target != null && this.decoyManager.isDecoy(target);
      String decoyId = decoy ? this.decoyManager.decoyId(target) : "";
      if (target instanceof Player victim && !decoy && !victim.equals(player)
         && !player.hasPermission("kestrel.bypass") && !data.isWhitelisted()) {
         this.activeCombats.put(player.getUniqueId(), new ActiveCombat(victim.getUniqueId(), System.currentTimeMillis()));
         this.decoyManager.removeByOwner(player.getUniqueId());
      }

      this.dispatch("attack", player, data, vars -> {
         vars.put("entityId", entityId);
         vars.put("targetIsDecoy", decoy);
         vars.put("targetDecoyId", decoyId);
         if (target == null) {
            vars.put("targetFound", false);
            return;
         }

         vars.put("targetFound", true);
         vars.put("targetType", target.getType().name());
         vars.put("targetName", target instanceof Player targetPlayer ? targetPlayer.getName() : target.getType().name());
         if (!(target instanceof LivingEntity living)) {
            return;
         }

         vars.put("targetHealth", (double)living.getHealth());
         Location eye = data.getLastLocation() != null ? data.getLastLocation() : player.getLocation();
         double eyeX = eye.getX();
         double eyeY = eye.getY() + (double)player.getEyeHeight();
         double eyeZ = eye.getZ();
         BoundingBox box = living.getBoundingBox();
         double closestX = HitboxGeometry.clamp(eyeX, box.getMinX(), box.getMaxX());
         double closestY = HitboxGeometry.clamp(eyeY, box.getMinY(), box.getMaxY());
         double closestZ = HitboxGeometry.clamp(eyeZ, box.getMinZ(), box.getMaxZ());
         double reach = HitboxGeometry.distanceToBox(
            eyeX, eyeY, eyeZ, box.getMinX(), box.getMinY(), box.getMinZ(), box.getMaxX(), box.getMaxY(), box.getMaxZ()
         );
         vars.put("targetReach", reach);
         Vector toTarget = new Vector(closestX - eyeX, closestY - eyeY, closestZ - eyeZ);
         double angle = 0.0;
         if (toTarget.lengthSquared() >= 1.0E-8) {
            Vector look = eye.getDirection().normalize();
            double dot = HitboxGeometry.clamp(look.dot(toTarget.normalize()), -1.0, 1.0);
            angle = Math.toDegrees(Math.acos(dot));
         }

         vars.put("targetAngle", angle);
      });
   }

   public void onBlockPlace(Player player, PlayerData data, int blockX, int blockY, int blockZ, String face) {
      this.dispatch("block_place", player, data, vars -> {
         if (blockX == Integer.MIN_VALUE || face == null) {
            vars.put("blockPlaceValid", false);
            return;
         }

         int dx = 0;
         int dy = 0;
         int dz = 0;
         switch (face.toUpperCase(java.util.Locale.ROOT)) {
            case "DOWN" -> dy = -1;
            case "UP" -> dy = 1;
            case "NORTH" -> dz = -1;
            case "SOUTH" -> dz = 1;
            case "WEST" -> dx = -1;
            case "EAST" -> dx = 1;
            default -> {
            }
         }

         Location loc = data.getLastLocation() != null ? data.getLastLocation() : player.getLocation();
         vars.put("blockPlaceValid", true);
         vars.put("clickedX", blockX);
         vars.put("clickedY", blockY);
         vars.put("clickedZ", blockZ);
         vars.put("placedX", blockX + dx);
         vars.put("placedY", blockY + dy);
         vars.put("placedZ", blockZ + dz);
         vars.put("face", face.toUpperCase(java.util.Locale.ROOT));
         double hx = (blockX + dx + 0.5) - loc.getX();
         double hz = (blockZ + dz + 0.5) - loc.getZ();
         vars.put("placedHorizontalDistance", Math.hypot(hx, hz));
         vars.put("placedBelowFeet", (double)(blockY + dy) < loc.getY() - 0.1);
      });
   }

   public void onBlockPlace(Player player, PlayerData data) {
      this.onBlockPlace(player, data, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, null);
   }

   public void onBlockBreak(Player player, PlayerData data, String action) {
      this.dispatch("block_break", player, data, vars -> vars.put("action", action == null ? "" : action));
   }

   public void onUseItem(Player player, PlayerData data) {
      this.dispatch("use_item", player, data, vars -> {
      });
   }

   public void onInventoryClick(Player player, PlayerData data, String cursorItem) {
      this.dispatch("inventory_click", player, data, vars -> vars.put("cursorItem", cursorItem == null ? "" : cursorItem));
   }

   @EventHandler
   public void onEntityDeath(EntityDeathEvent event) {
      if (!(event.getEntity() instanceof Player victim)) {
         return;
      }

      Player killer = victim.getKiller();
      if (killer == null || killer.equals(victim)) {
         return;
      }

      this.activeCombats.remove(killer.getUniqueId());
      this.activeCombats.entrySet().removeIf(entry -> entry.getValue().target.equals(victim.getUniqueId()));
      PlayerData data = this.plugin.getPlayerDataManager().get(killer.getUniqueId());
      if (data == null) {
         return;
      }

      this.dispatch("combat_end", killer, data, vars -> {
         vars.put("reason", "kill");
         vars.put("victim", victim.getName());
      });
      if (this.plugin.getExtensionManager() != null) {
         this.plugin.getExtensionManager().onCombatEnd(killer, data, "kill");
      }
   }

   private void tickCombats() {
      if (this.activeCombats.isEmpty()) {
         return;
      }

      long now = System.currentTimeMillis();
      Iterator<Map.Entry<UUID, ActiveCombat>> iterator = this.activeCombats.entrySet().iterator();
      while (iterator.hasNext()) {
         Map.Entry<UUID, ActiveCombat> entry = iterator.next();
         Player attacker = Bukkit.getPlayer(entry.getKey());
         ActiveCombat combat = entry.getValue();
         Player victim = Bukkit.getPlayer(combat.target);
         if (attacker == null || !attacker.isOnline() || victim == null || !victim.isOnline() || victim.isDead()) {
            iterator.remove();
            continue;
         }

         if (now - combat.lastAttackMs > COMBAT_TIMEOUT_MS) {
            iterator.remove();
            continue;
         }

         double distanceSquared = attacker.getWorld().equals(victim.getWorld())
            ? attacker.getLocation().distanceSquared(victim.getLocation())
            : Double.MAX_VALUE;
         if (distanceSquared > ESCAPE_DISTANCE * ESCAPE_DISTANCE) {
            iterator.remove();
            PlayerData data = this.plugin.getPlayerDataManager().get(attacker.getUniqueId());
            if (data == null) {
               continue;
            }

            this.dispatch("combat_end", attacker, data, vars -> {
               vars.put("reason", "escaped");
               vars.put("victim", victim.getName());
            });
            if (this.plugin.getExtensionManager() != null) {
               this.plugin.getExtensionManager().onCombatEnd(attacker, data, "escaped");
            }
         }
      }
   }

   private void dispatch(String trigger, Player player, PlayerData data, Consumer<Map<String, Object>> extra) {
      List<ScriptCheckDefinition> definitions = this.definitionsByTrigger.get(trigger);
      if (definitions == null || definitions.isEmpty() || player == null || data == null || !player.isOnline()) {
         return;
      }

      if (player.hasPermission("kestrel.bypass") || data.isWhitelisted()) {
         return;
      }

      Map<String, Object> base = null;
      Map<String, ScriptRuntime.HostFunction> hostFunctions = null;
      long now = System.currentTimeMillis();
      UUID uuid = player.getUniqueId();
      for (ScriptCheckDefinition definition : definitions) {
         if (!definition.enabled) {
            continue;
         }

         String key = definition.name.toLowerCase(Locale.ROOT);
         ScriptCheck check = this.checksByName.get(key);
         if (check == null || !this.plugin.getKestrelConfig().isCheckEnabled(key)) {
            continue;
         }

         if (definition.cooldownMs > 0.0) {
            Map<UUID, Long> times = this.cooldowns.computeIfAbsent(key, ignored -> new HashMap<>());
            Long last = times.get(uuid);
            if (last != null && (double)(now - last) < definition.cooldownMs) {
               continue;
            }

            times.put(uuid, now);
         }

         if (base == null) {
            base = this.baseContext(player, data, trigger);
            extra.accept(base);
            hostFunctions = this.createHostFunctions(player, data);
         }

         ScriptRuntime.FlagResult result = this.runtime.evaluateCheck(definition, uuid, base, hostFunctions);
         if (result != null) {
            check.report(player, data, result.detail(), result.weight());
         }
      }
   }

   private Map<String, ScriptRuntime.HostFunction> createHostFunctions(Player player, PlayerData data) {
      Map<String, ScriptRuntime.HostFunction> functions = new HashMap<>();
      functions.put("spawnDecoy", args -> {
         org.mozilla.javascript.Scriptable options = ScriptRuntime.objectArg(args, 0);
         double distance = options == null ? 2.7 : ScriptRuntime.numberProperty(options, "distance", 2.7);
         double angle = options == null ? Double.NaN : ScriptRuntime.numberProperty(options, "angle", Double.NaN);
         long durationMs = Math.round(options == null ? 5000.0 : ScriptRuntime.numberProperty(options, "durationMs", 5000.0));
         boolean despawnOnLook = options == null || ScriptRuntime.booleanProperty(options, "despawnOnLook", true);
         return this.decoyManager.spawn(player, distance, angle, Math.max(500L, Math.min(30000L, durationMs)), despawnOnLook);
      });
      functions.put("despawnDecoy", args -> {
         String id = ScriptRuntime.stringArg(args, 0);
         return this.decoyManager.despawn(id, player.getUniqueId());
      });
      functions.put("watch", args -> data.addWatch(ScriptRuntime.numberArg(args, 0, 0.0)));
      functions.put("distanceToEntity", args -> {
         int entityId = (int)Math.round(ScriptRuntime.numberArg(args, 0, -1.0));
         Entity target = this.findEntity(player, entityId);
         return target == null ? -1.0 : player.getLocation().distance(target.getLocation());
      });
      return functions;
   }

   private Map<String, Object> baseContext(Player player, PlayerData data, String trigger) {
      Map<String, Object> vars = new LinkedHashMap<>();
      Location location = data.getLastLocation() != null ? data.getLastLocation() : player.getLocation();
      vars.put("player", player.getName());
      vars.put("uuid", player.getUniqueId().toString());
      vars.put("trigger", trigger);
      vars.put("gameMode", player.getGameMode().name());
      vars.put("sprinting", player.isSprinting());
      vars.put("sneaking", player.isSneaking());
      vars.put("swimming", player.isSwimming());
      vars.put("gliding", player.isGliding());
      vars.put("inVehicle", player.isInsideVehicle());
      vars.put("ping", data.getPing());
      vars.put("cps", data.getCps());
      vars.put("cpsVariance", data.getCpsVariance());
      vars.put("totalViolations", data.getTotalViolations());
      vars.put("watchLevel", data.getWatchLevel());
      vars.put("world", player.getWorld().getName());
      vars.put("x", location.getX());
      vars.put("y", location.getY());
      vars.put("z", location.getZ());
      vars.put("yaw", (double)location.getYaw());
      vars.put("pitch", (double)location.getPitch());
      return vars;
   }

   private Entity findEntity(Player player, int entityId) {
      for (Entity entity : player.getWorld().getEntities()) {
         if (entity.getEntityId() == entityId) {
            return entity;
         }
      }

      return null;
   }

   public void clearPlayer(UUID uuid) {
      if (uuid == null) {
         return;
      }

      this.runtime.clearPlayer(uuid);
      this.decoyManager.removeByOwner(uuid);
      this.activeCombats.remove(uuid);
      this.activeCombats.entrySet().removeIf(entry -> entry.getValue().target.equals(uuid));
      for (Map<UUID, Long> times : this.cooldowns.values()) {
         times.remove(uuid);
      }
   }

   public void shutdown() {
      this.combatTask.cancel();
      this.decoyManager.shutdown();
      AlgorithmEnsemble ensemble = this.plugin.getModelGateway() == null ? null : this.plugin.getModelGateway().getAlgorithms();
      if (ensemble != null) {
         for (String id : this.registeredAlgorithmIds) {
            ensemble.unregister(id);
         }
      }

      this.registeredAlgorithmIds.clear();
      this.runtime.clear();
   }

   public List<String> scriptCheckNames() {
      List<String> names = new ArrayList<>();
      for (ScriptCheckDefinition definition : this.runtime.checks()) {
         names.add(definition.name);
      }

      return names;
   }

   public List<String> scriptAlgorithmIds() {
      return new ArrayList<>(this.registeredAlgorithmIds);
   }

   public int scriptCheckCount() {
      return this.checksByName.size();
   }

   public int scriptAlgorithmCount() {
      return this.registeredAlgorithmIds.size();
   }

   private void warn(String message) {
      this.plugin.getLogger().warning("[Scripts] " + message);
   }

   private static final class ActiveCombat {
      final UUID target;
      final long lastAttackMs;

      ActiveCombat(UUID target, long lastAttackMs) {
         this.target = target;
         this.lastAttackMs = lastAttackMs;
      }
   }
}
