package dev.kestrel.api;

import dev.kestrel.KestrelAC;
import dev.kestrel.data.PlayerData;
import dev.kestrel.ml.algorithms.DetectionAlgorithm;
import java.io.File;
import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.ServiceLoader;
import java.util.logging.Level;
import org.bukkit.Location;
import org.bukkit.entity.Player;

/**
 * Loads external Java extension jars from plugins/KestrelAC/modules.
 * Algorithms implement dev.kestrel.ml.algorithms.DetectionAlgorithm, checks extend
 * dev.kestrel.api.ExtensionCheck. Both are discovered through ServiceLoader.
 */
public final class ExtensionManager {
   private final KestrelAC plugin;
   private final File modulesDir;
   private final List<LoadedModule> modules = new ArrayList<>();
   private final List<DetectionAlgorithm> algorithms = new ArrayList<>();
   private final List<ExtensionCheck> checks = new ArrayList<>();
   private final Map<String, List<String>> contents = new LinkedHashMap<>();

   public ExtensionManager(KestrelAC plugin) {
      this.plugin = plugin;
      this.modulesDir = new File(plugin.getDataFolder(), "modules");
   }

   public void load() {
      this.unload();
      if (!this.modulesDir.isDirectory() && !this.modulesDir.mkdirs() && !this.modulesDir.isDirectory()) {
         this.plugin.getLogger().warning("[Modules] Cannot create " + this.modulesDir.getPath());
         return;
      }

      File[] files = this.modulesDir.listFiles((dir, name) -> name.toLowerCase(Locale.ROOT).endsWith(".jar"));
      if (files == null || files.length == 0) {
         return;
      }

      Arrays.sort(files, Comparator.comparing(File::getName, String.CASE_INSENSITIVE_ORDER));
      for (File file : files) {
         this.loadJar(file);
      }

      if (!this.modules.isEmpty()) {
         this.plugin.getLogger().info("[Modules] Loaded " + this.modules.size() + " module(s) | algorithms " + this.algorithms.size() + " | checks " + this.checks.size());
      }
   }

   private void loadJar(File file) {
      URLClassLoader loader = null;
      try {
         loader = new URLClassLoader(new URL[]{file.toURI().toURL()}, ExtensionManager.class.getClassLoader());
         List<String> loaded = new ArrayList<>();
         boolean any = false;
         ServiceLoader<DetectionAlgorithm> algorithmLoader = ServiceLoader.load(DetectionAlgorithm.class, loader);
         for (DetectionAlgorithm algorithm : algorithmLoader) {
            try {
               String id = algorithm.id();
               if (id == null || !id.matches("[A-Za-z0-9_-]{1,32}")) {
                  this.plugin.getLogger().warning("[Modules] Invalid algorithm id in " + file.getName() + ": " + id);
                  continue;
               }

               if (this.plugin.getModelGateway().getAlgorithms().register(algorithm)) {
                  this.algorithms.add(algorithm);
                  loaded.add("algorithm:" + id.toLowerCase(Locale.ROOT));
                  any = true;
               } else {
                  this.plugin.getLogger().warning("[Modules] Duplicate algorithm id '" + id + "' in " + file.getName());
               }
            } catch (Throwable throwable) {
               this.plugin.getLogger().log(Level.WARNING, "[Modules] Failed to load algorithm from " + file.getName(), throwable);
            }
         }

         ServiceLoader<ExtensionCheck> checkLoader = ServiceLoader.load(ExtensionCheck.class, loader);
         for (ExtensionCheck check : checkLoader) {
            try {
               String name = check.name();
               if (name == null || !name.matches("[A-Za-z0-9_-]{1,32}")) {
                  this.plugin.getLogger().warning("[Modules] Invalid check name in " + file.getName() + ": " + name);
                  continue;
               }

               if (this.findCheck(name) != null) {
                  this.plugin.getLogger().warning("[Modules] Duplicate check name '" + name + "' in " + file.getName());
                  continue;
               }

               check.bind(this.plugin);
               this.checks.add(check);
               loaded.add("check:" + name.toLowerCase(Locale.ROOT));
               any = true;
            } catch (Throwable throwable) {
               this.plugin.getLogger().log(Level.WARNING, "[Modules] Failed to load check from " + file.getName(), throwable);
            }
         }

         if (any) {
            this.modules.add(new LoadedModule(file.getName(), loader));
            this.contents.put(file.getName(), loaded);
            this.plugin.getLogger().info("[Modules] " + file.getName() + ": " + String.join(", ", loaded));
            loader = null;
         }
      } catch (Throwable throwable) {
         this.plugin.getLogger().log(Level.WARNING, "[Modules] Failed to load " + file.getName(), throwable);
      } finally {
         if (loader != null) {
            try {
               loader.close();
            } catch (IOException ignored) {
            }
         }
      }
   }

   public void unload() {
      for (ExtensionCheck check : this.checks) {
         try {
            check.unbind();
         } catch (Throwable throwable) {
            this.plugin.getLogger().log(Level.WARNING, "[Modules] Failed to unload check " + check.getNameKey(), throwable);
         }
      }

      this.checks.clear();
      for (DetectionAlgorithm algorithm : this.algorithms) {
         try {
            this.plugin.getModelGateway().getAlgorithms().unregister(algorithm.id());
         } catch (Throwable ignored) {
         }
      }

      this.algorithms.clear();
      for (LoadedModule module : this.modules) {
         try {
            module.loader.close();
         } catch (IOException ignored) {
         }
      }

      this.modules.clear();
      this.contents.clear();
   }

   public void reload() {
      this.load();
   }

   public List<String> moduleNames() {
      return new ArrayList<>(this.contents.keySet());
   }

   public List<String> loadedAlgorithmIds() {
      List<String> ids = new ArrayList<>();
      for (DetectionAlgorithm algorithm : this.algorithms) {
         ids.add(algorithm.id().toLowerCase(Locale.ROOT));
      }

      return ids;
   }

   public List<String> loadedCheckNames() {
      List<String> names = new ArrayList<>();
      for (ExtensionCheck check : this.checks) {
         names.add(check.getNameKey().toLowerCase(Locale.ROOT));
      }

      return names;
   }

   public Map<String, List<String>> contents() {
      Map<String, List<String>> copy = new LinkedHashMap<>();
      for (Map.Entry<String, List<String>> entry : this.contents.entrySet()) {
         copy.put(entry.getKey(), List.copyOf(entry.getValue()));
      }

      return copy;
   }

   public void onMove(Player player, PlayerData data, Location from, Location to, boolean onGround, long packetIntervalMs) {
      for (ExtensionCheck check : this.checks) {
         if (check.isEnabled()) {
            check.onMove(player, data, from, to, onGround, packetIntervalMs);
         }
      }
   }

   public void onAttack(Player player, PlayerData data, int entityId) {
      for (ExtensionCheck check : this.checks) {
         if (check.isEnabled()) {
            check.onAttack(player, data, entityId);
         }
      }
   }

   public void onBlockPlace(Player player, PlayerData data, int blockX, int blockY, int blockZ, String face) {
      for (ExtensionCheck check : this.checks) {
         if (check.isEnabled()) {
            check.onBlockPlace(player, data, blockX, blockY, blockZ, face);
         }
      }
   }

   public void onBlockBreak(Player player, PlayerData data, String digStatus) {
      for (ExtensionCheck check : this.checks) {
         if (check.isEnabled()) {
            check.onBlockBreak(player, data, digStatus);
         }
      }
   }

   public void onUseItem(Player player, PlayerData data) {
      for (ExtensionCheck check : this.checks) {
         if (check.isEnabled()) {
            check.onUseItem(player, data);
         }
      }
   }

   public void onInventoryClick(Player player, PlayerData data, String cursorType) {
      for (ExtensionCheck check : this.checks) {
         if (check.isEnabled()) {
            check.onInventoryClick(player, data, cursorType);
         }
      }
   }

   public void onCombatEnd(Player player, PlayerData data, String reason) {
      for (ExtensionCheck check : this.checks) {
         if (check.isEnabled()) {
            check.onCombatEnd(player, data, reason);
         }
      }
   }

   private ExtensionCheck findCheck(String name) {
      for (ExtensionCheck check : this.checks) {
         if (check.getNameKey().equalsIgnoreCase(name)) {
            return check;
         }
      }

      return null;
   }

   private record LoadedModule(String name, URLClassLoader loader) {
   }
}
