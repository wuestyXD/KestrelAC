package dev.kestrel.config;

import dev.kestrel.KestrelAC;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

public class KestrelConfig {
   private final KestrelAC plugin;
   private FileConfiguration cfg;
   private FileConfiguration checks;
   private FileConfiguration algorithms;
   private FileConfiguration punishments;

   public KestrelConfig(KestrelAC plugin) {
      this.plugin = plugin;
      this.loadAll();
   }

   private void loadAll() {
      File folder = this.plugin.getDataFolder();
      if (!folder.exists() && !folder.mkdirs()) {
         this.plugin.getLogger().warning("[Config] Cannot create " + folder.getPath());
      }

      File configFile = new File(folder, "config.yml");
      File checksFile = new File(folder, "checks.yml");
      File algorithmsFile = new File(folder, "algorithms.yml");
      File punishmentsFile = new File(folder, "punishments.yml");
      boolean hadChecksFile = checksFile.exists();
      int legacyConfigVersion = ConfigMerger.readConfigVersion(configFile);
      int legacyChecksVersion = ConfigMerger.readChecksVersion(checksFile);
      int legacyAlgorithmsVersion = ConfigMerger.readAlgorithmsVersion(algorithmsFile);

      YamlConfiguration defaultConfig = this.loadDefaults("config.yml");
      YamlConfiguration defaultChecks = this.loadDefaults("checks.yml");
      YamlConfiguration defaultAlgorithms = this.loadDefaults("algorithms.yml");
      YamlConfiguration defaultPunishments = this.loadDefaults("punishments.yml");

      this.cfg = this.loadUser("config.yml", configFile, defaultConfig);
      if (legacyConfigVersion < 11) {
         this.cfg.set("anticheat.config-version", legacyConfigVersion);
      }

      this.checks = this.loadUser("checks.yml", checksFile, defaultChecks);
      this.algorithms = this.loadUser("algorithms.yml", algorithmsFile, defaultAlgorithms);
      if (legacyAlgorithmsVersion < 6) {
         this.algorithms.set("engine.config-version", legacyAlgorithmsVersion);
      }

      this.punishments = this.loadUser("punishments.yml", punishmentsFile, defaultPunishments);

      boolean configChanged = false;
      boolean checksChanged = ConfigMerger.migrateChecksConfig(this.checks, legacyChecksVersion);
      if (this.cfg.isConfigurationSection("anticheat.checks")) {
         ConfigurationSection legacyChecks = this.cfg.getConfigurationSection("anticheat.checks");
         ConfigurationSection target = this.checks.getConfigurationSection("checks");
         if (target == null) {
            target = this.checks.createSection("checks");
            checksChanged = true;
         }

         checksChanged |= ConfigMerger.migrateChecksSection(legacyChecks, target, hadChecksFile);
         this.cfg.set("anticheat.checks", null);
         configChanged = true;
      }

      if (configChanged) {
         this.saveYaml(configFile, this.cfg, "config.yml");
      }

      if (checksChanged) {
         this.saveYaml(checksFile, this.checks, "checks.yml");
      }

      this.migrateDefaults();
   }

   private YamlConfiguration loadDefaults(String name) {
      YamlConfiguration defaults = new YamlConfiguration();
      defaults.options().parseComments(true);
      try (InputStream stream = this.plugin.getResource(name)) {
         if (stream == null) {
            this.plugin.getLogger().warning("[Config] Missing bundled resource " + name);
            return defaults;
         }

         defaults.loadFromString(new String(stream.readAllBytes(), StandardCharsets.UTF_8));
      } catch (Exception exception) {
         this.plugin.getLogger().warning("[Config] Cannot read bundled " + name + ": " + exception.getMessage());
      }

      return defaults;
   }

   private YamlConfiguration loadUser(String name, File file, YamlConfiguration defaults) {
      if (!file.exists()) {
         try {
            this.plugin.saveResource(name, false);
         } catch (RuntimeException exception) {
            try (InputStream stream = this.plugin.getResource(name)) {
               if (stream != null) {
                  Files.write(file.toPath(), stream.readAllBytes());
               }
            } catch (IOException writeError) {
               this.plugin.getLogger().severe("[Config] Cannot create " + name + ": " + writeError.getMessage());
            }
         }
      }

      YamlConfiguration user = new YamlConfiguration();
      user.options().parseComments(true);
      try {
         user.load(file);
      } catch (Exception exception) {
         File backup = new File(file.getParentFile(), name + ".broken");
         try {
            Files.copy(file.toPath(), backup.toPath(), StandardCopyOption.REPLACE_EXISTING);
         } catch (IOException ignored) {
         }

         this.plugin
            .getLogger()
            .warning("[Config] " + name + " is damaged, backup saved to " + backup.getName() + " (" + exception.getMessage() + ")");
         try (InputStream stream = this.plugin.getResource(name)) {
            if (stream != null) {
               Files.write(file.toPath(), stream.readAllBytes());
            }

            user = new YamlConfiguration();
            user.options().parseComments(true);
            user.load(file);
         } catch (Exception fallbackError) {
            this.plugin.getLogger().severe("[Config] Cannot restore " + name + ": " + fallbackError.getMessage());
            user = new YamlConfiguration();
            user.options().parseComments(true);
         }
      }

      List<String> added = new ArrayList<>();
      if (ConfigMerger.mergeMissing(user, defaults, "", added)) {
         this.saveYaml(file, user, name);
         this.plugin.getLogger().info("[Config] " + name + ": added missing settings (" + added.size() + ")");
      }

      return user;
   }

   private void saveYaml(File file, FileConfiguration config, String name) {
      try {
         config.save(file);
      } catch (IOException exception) {
         this.plugin.getLogger().warning("[Config] Cannot save " + name + ": " + exception.getMessage());
      }
   }

   private void migrateDefaults() {
      int configVersion = this.cfg.getInt("anticheat.config-version", 1);
      boolean configChanged = false;
      boolean checksChanged = false;
      if (configVersion < 2) {
         Map<String, Double> floors = new java.util.LinkedHashMap<>();
         floors.put("killaura", 20.0);
         floors.put("reach", 15.0);
         floors.put("autoarmor", 10.0);
         floors.put("fastbow", 10.0);
         floors.put("antiknockback", 15.0);
         floors.put("flight", 20.0);
         floors.put("speed", 15.0);
         floors.put("jesus", 15.0);
         floors.put("spider", 15.0);
         floors.put("nofall", 12.0);
         floors.put("phase", 12.0);
         floors.put("fastplace", 15.0);
         floors.put("fastbreak", 12.0);
         floors.put("scaffold", 15.0);
         floors.put("inventorymove", 10.0);
         floors.put("regen", 12.0);
         floors.put("timer", 15.0);
         for (Map.Entry<String, Double> entry : floors.entrySet()) {
            String path = "checks." + entry.getKey() + ".flag-threshold";
            if (this.checks.contains(path) && this.checks.getDouble(path) < entry.getValue()) {
               this.checks.set(path, entry.getValue());
               checksChanged = true;
            }
         }
      }

      if (configVersion < 3) {
         String[] valueFloors = new String[]{
            "checks.movement.velocity-grace-ms",
            "checks.fastbow.min-draw-ticks",
            "checks.fastplace.max-place-per-second",
            "checks.scaffold.min-scaffold-ratio"
         };
         double[] floors = new double[]{800.0, 5.0, 20.0, 0.80};
         for (int i = 0; i < valueFloors.length; i++) {
            if (this.checks.contains(valueFloors[i]) && this.checks.getDouble(valueFloors[i]) < floors[i]) {
               this.checks.set(valueFloors[i], floors[i]);
               checksChanged = true;
            }
         }

         if (this.checks.contains("checks.reach.flag-threshold") && this.checks.getDouble("checks.reach.flag-threshold") < 20.0) {
            this.checks.set("checks.reach.flag-threshold", 20.0);
         }

         if (this.checks.contains("checks.phase.flag-threshold") && this.checks.getDouble("checks.phase.flag-threshold") < 20.0) {
            this.checks.set("checks.phase.flag-threshold", 20.0);
         }

         checksChanged = true;
      }

      if (configVersion < 5) {
         String speedMultiplierPath = "checks.speed.multiplier";
         if (this.checks.getDouble(speedMultiplierPath, 1.10) < 1.10) {
            this.checks.set(speedMultiplierPath, 1.10);
         }

         checksChanged = true;
      }

      if (configVersion < 6) {
         if (this.cfg.getInt("anticheat.anti-esp.cave-max-depth", 128) <= 48) {
            this.cfg.set("anticheat.anti-esp.cave-max-depth", 128);
         }

         if (this.cfg.getInt("anticheat.anti-esp.cave-max-distance", 128) <= 48) {
            this.cfg.set("anticheat.anti-esp.cave-max-distance", 128);
         }

         if (this.cfg.getInt("anticheat.anti-esp.cave-scan-columns-per-tick", 128) <= 48) {
            this.cfg.set("anticheat.anti-esp.cave-scan-columns-per-tick", 128);
         }

         if (!this.cfg.contains("anticheat.anti-esp.cave-min-depth")) {
            this.cfg.set("anticheat.anti-esp.cave-min-depth", 3);
         }

         if (!this.cfg.contains("anticheat.anti-esp.cave-min-cover")) {
            this.cfg.set("anticheat.anti-esp.cave-min-cover", 2);
         }

         if (this.checks.getLong("checks.elytra.boost-grace-ms", 4000L) < 4000L) {
            this.checks.set("checks.elytra.boost-grace-ms", 4000);
            checksChanged = true;
         }

         if (this.checks.getLong("checks.elytra.fly-grace-ms", 1000L) < 1000L) {
            this.checks.set("checks.elytra.fly-grace-ms", 1000);
            checksChanged = true;
         }

         if (this.checks.getLong("checks.elytra.fly-window-ms", 3000L) < 3000L) {
            this.checks.set("checks.elytra.fly-window-ms", 3000);
            checksChanged = true;
         }

         if (this.checks.getInt("checks.elytra.min-window-ticks", 30) < 30) {
            this.checks.set("checks.elytra.min-window-ticks", 30);
            checksChanged = true;
         }

         if (this.checks.getDouble("checks.elytra.max-window-dy", -0.5) > -0.5) {
            this.checks.set("checks.elytra.max-window-dy", -0.5);
            checksChanged = true;
         }

         if (!this.checks.contains("checks.elytra.max-window-horizontal")) {
            this.checks.set("checks.elytra.max-window-horizontal", 1.0);
            checksChanged = true;
         }

         if (this.checks.getDouble("checks.elytra.boost-acceleration", 2.5) < 2.5) {
            this.checks.set("checks.elytra.boost-acceleration", 2.5);
            checksChanged = true;
         }

         if (this.checks.getDouble("checks.elytra.boost-speed", 10.0) < 10.0) {
            this.checks.set("checks.elytra.boost-speed", 10.0);
            checksChanged = true;
         }

         if (this.checks.getDouble("checks.elytra.hard-speed-cap", 12.0) < 12.0) {
            this.checks.set("checks.elytra.hard-speed-cap", 12.0);
            checksChanged = true;
         }

         if (this.checks.getInt("checks.elytra.toggle-count", 12) < 12) {
            this.checks.set("checks.elytra.toggle-count", 12);
            checksChanged = true;
         }

         if (!this.checks.contains("checks.speed.flag-cooldown-ms")) {
            this.checks.set("checks.speed.flag-cooldown-ms", 150);
            checksChanged = true;
         }

         configChanged = true;
      }

      if (configVersion < 7) {
         String punishmentType = this.cfg.getString("anticheat.punishment.type", "command").toLowerCase(java.util.Locale.ROOT);
         if (punishmentType.equals("kick") || punishmentType.equals("ban")) {
            this.cfg.set("anticheat.punishment.type", "command");
            if (this.cfg.getStringList("anticheat.punishment.commands").isEmpty()) {
               List<String> defaultCommands = new ArrayList<>();
               defaultCommands.add(punishmentType + " {player} KestrelAC: {check}");
               this.cfg.set("anticheat.punishment.commands", defaultCommands);
            }
         } else if ((punishmentType.equals("fancy-ban") || punishmentType.equals("fancyban"))
            && this.cfg.getStringList("anticheat.punishment.commands").isEmpty()) {
            List<String> defaultCommands = new ArrayList<>();
            defaultCommands.add("kick {player} KestrelAC: {check}");
            this.cfg.set("anticheat.punishment.commands", defaultCommands);
         }

         this.cfg.set("anticheat.punishment.kick-message", null);
         this.cfg.set("anticheat.punishment.ban-duration", null);
         configChanged = true;
      }

      if (configVersion < 9) {
         if (this.cfg.getInt("anticheat.anti-esp.max-distance", 0) == 0) {
            this.cfg.set("anticheat.anti-esp.max-distance", 64);
         }

         this.cfg.set("anticheat.config-version", 9);
         configChanged = true;
      }

      if (configVersion < 10) {
         if (this.cfg.getInt("anticheat.anti-esp.cave-checks-per-tick", 80) == 200) {
            this.cfg.set("anticheat.anti-esp.cave-checks-per-tick", 80);
         }

         this.cfg.set("anticheat.config-version", 10);
         configChanged = true;
      }

      if (configVersion < 11) {
         if (this.cfg.getInt("anticheat.anti-esp.cave-scan-columns-per-tick", 64) == 128) {
            this.cfg.set("anticheat.anti-esp.cave-scan-columns-per-tick", 64);
         }

         if (!this.cfg.contains("anticheat.anti-esp.cave-total-checks-per-tick")) {
            this.cfg.set("anticheat.anti-esp.cave-total-checks-per-tick", 400);
         }

         this.cfg.set("anticheat.config-version", 11);
         configChanged = true;
      }

      if (configChanged) {
         this.saveYaml(new File(this.plugin.getDataFolder(), "config.yml"), this.cfg, "config.yml");
      }

      if (checksChanged) {
         this.saveYaml(new File(this.plugin.getDataFolder(), "checks.yml"), this.checks, "checks.yml");
      }

      int engineConfigVersion = this.algorithms.getInt("engine.config-version", 1);
      boolean algorithmsChanged = false;
      if (engineConfigVersion < 2) {
         if (this.algorithms.getInt("engine.flag-threshold", 80) < 80) {
            this.algorithms.set("engine.flag-threshold", 80);
         }

         algorithmsChanged = true;
      }

      if (engineConfigVersion < 3) {
         if (!this.algorithms.contains("engine.baseline")) {
            this.algorithms.set("engine.baseline", true);
         }

         algorithmsChanged = true;
      }

      if (engineConfigVersion == 4 && this.algorithms.getInt("engine.flag-threshold", 80) == 35) {
         this.algorithms.set("engine.flag-threshold", 80);
         algorithmsChanged = true;
      }

      if (engineConfigVersion < 5) {
         algorithmsChanged = true;
      }

      if (engineConfigVersion < 6) {
         if (this.algorithms.getInt("engine.min-samples", 20) == 100) {
            this.algorithms.set("engine.min-samples", 20);
         }

         this.algorithms.set("engine.config-version", 6);
         algorithmsChanged = true;
      }

      if (algorithmsChanged) {
         this.saveYaml(new File(this.plugin.getDataFolder(), "algorithms.yml"), this.algorithms, "algorithms.yml");
      }
   }

   public void reload() {
      this.loadAll();
   }

   public void setModelProvider(String value) {
      this.algorithms.set("engine.provider", value);
      this.saveYaml(new File(this.plugin.getDataFolder(), "algorithms.yml"), this.algorithms, "algorithms.yml");
   }

   public FileConfiguration getAlgorithmsConfig() {
      return this.algorithms;
   }

   public FileConfiguration getPunishmentsConfig() {
      return this.punishments;
   }

   public boolean isDebug() {
      return this.cfg.getBoolean("anticheat.debug", false);
   }

   public boolean isLogViolations() {
      return this.cfg.getBoolean("anticheat.log-violations", true);
   }

   public String getAlertPrefix() {
      return this.cfg.getString("anticheat.alert-prefix", "&8[&cKestrel&8] &7").replace("&", "§");
   }

   public int getFlagThreshold() {
      return this.algorithms.getInt("engine.flag-threshold", 80);
   }

   public double getMinConfidence() {
      return this.algorithms.getDouble("engine.min-confidence", 0.75);
   }

   public int getEngineSaveInterval() {
      return this.algorithms.getInt("engine.save-interval", 10);
   }

   public boolean isLearnFromMistakes() {
      return this.algorithms.getBoolean("engine.learn-from-mistakes", true);
   }

   public boolean isAutoTrainLegit() {
      return this.algorithms.getBoolean("engine.auto-train-legit", true);
   }

   public String getAnticheatMode() {
      return this.algorithms.getString("engine.mode", "HYBRID").toUpperCase();
   }

   public boolean isLearningEnabled() {
      String mode = this.getAnticheatMode();
      return !(mode.equals("CHECKS") || mode.equals("SIMPLE") || mode.equals("BASIC") || mode.equals("OFF"));
   }

   public int getLearningMemoryLimitMb() {
      return this.algorithms.getInt("engine.memory-limit-mb", 1024);
   }

   public int getLearningMinSamples() {
      return this.algorithms.getInt("engine.min-samples", 20);
   }

   public List<String> getEngineAlgorithms() {
      List<String> values = this.algorithms.getStringList("engine.algorithms");
      return values == null || values.isEmpty() ? List.of("gaussian") : values;
   }

   public String getModelProvider() {
      return this.algorithms.getString("engine.provider", "local").toLowerCase();
   }

   public boolean isModelBaselineEnabled() {
      return this.algorithms.getBoolean("engine.baseline", true);
   }

   public String getModelApiUrl() {
      return this.algorithms.getString("engine.api.url", "");
   }

   public String getModelApiKey() {
      return this.algorithms.getString("engine.api.key", "");
   }

   public String getModelApiName() {
      return this.algorithms.getString("engine.api.model", "");
   }

   public int getModelApiTimeoutMs() {
      return this.algorithms.getInt("engine.api.timeout-ms", 2000);
   }

   public String message(String path, String fallback, VariableReplacer... replacers) {
      String value = this.algorithms.getString(path, fallback);
      return color(apply(value, replacers));
   }

   public String punishmentMessage(String path, String fallback, VariableReplacer... replacers) {
      String value = this.punishments.getString(path, fallback);
      return color(apply(value, replacers));
   }

   private static String apply(String template, VariableReplacer... replacers) {
      String result = template;
      for (VariableReplacer replacer : replacers) {
         result = replacer.replace(result);
      }

      return result;
   }

   public static String color(String input) {
      if (input == null) {
         return "";
      }

      return LegacyComponentSerializer.legacySection().serialize(LegacyComponentSerializer.legacyAmpersand().deserialize(input));
   }

   public Component punishmentComponent(String path, String fallback, VariableReplacer... replacers) {
      return LegacyComponentSerializer.legacyAmpersand().deserialize(apply(this.punishments.getString(path, fallback), replacers));
   }

   public interface VariableReplacer {
      String replace(String input);
   }

   public List<String> validate() {
      return ConfigValidator.validateAlgorithms(
         this.getAnticheatMode(),
         this.getLearningMemoryLimitMb(),
         this.getLearningMinSamples(),
         this.getModelApiTimeoutMs(),
         this.getModelProvider(),
         this.getModelApiUrl(),
         this.getFlagThreshold(),
         this.getEngineAlgorithms()
      );
   }

   public boolean isAntiEspOccludeGlass() {
      return this.cfg.getBoolean("anticheat.anti-esp.occlude-glass", true);
   }

   public boolean isAntiEspEdgeSafe() {
      return this.cfg.getBoolean("anticheat.anti-esp.edge-safe", true);
   }

   public boolean isWallVisibilityOccludeGlass() {
      return this.cfg.getBoolean("anticheat.wall-visibility.occlude-glass", false);
   }

   public boolean isAntiEspEnabled() {
      return this.cfg.getBoolean("anticheat.anti-esp.enabled", false);
   }

   public int getAntiEspIntervalTicks() {
      return this.cfg.getInt("anticheat.anti-esp.interval-ticks", 4);
   }

   public int getAntiEspResendTicks() {
      return this.cfg.getInt("anticheat.anti-esp.resend-ticks", 40);
   }

   public double getAntiEspMaxDistance() {
      return this.cfg.getDouble("anticheat.anti-esp.max-distance", 64.0);
   }

   public Material getAntiEspReplacement() {
      String value = this.cfg.getString("anticheat.anti-esp.replacement", "STONE");
      Material material = Material.matchMaterial(value == null ? "STONE" : value);
      return material == null || !material.isBlock() ? Material.STONE : material;
   }

   public boolean isAntiEspHideCaves() {
      return this.cfg.getBoolean("anticheat.anti-esp.hide-caves", true);
   }

   public double getAntiEspCaveMaxDistance() {
      return Math.max(16.0, Math.min(512.0, this.cfg.getDouble("anticheat.anti-esp.cave-max-distance", 128.0)));
   }

   public int getAntiEspCaveMaxDepth() {
      return Math.max(8, Math.min(256, this.cfg.getInt("anticheat.anti-esp.cave-max-depth", 128)));
   }

   public int getAntiEspCaveMinDepth() {
      return Math.max(1, Math.min(32, this.cfg.getInt("anticheat.anti-esp.cave-min-depth", 3)));
   }

   public int getAntiEspCaveMinCover() {
      return Math.max(1, Math.min(16, this.cfg.getInt("anticheat.anti-esp.cave-min-cover", 2)));
   }

   public int getAntiEspCaveScanColumnsPerTick() {
      return Math.max(1, Math.min(512, this.cfg.getInt("anticheat.anti-esp.cave-scan-columns-per-tick", 64)));
   }

   public int getAntiEspCaveChecksPerTick() {
      return Math.max(20, this.cfg.getInt("anticheat.anti-esp.cave-checks-per-tick", 80));
   }

   public int getAntiEspCaveTotalChecksPerTick() {
      return Math.max(20, this.cfg.getInt("anticheat.anti-esp.cave-total-checks-per-tick", 400));
   }

   public Material getAntiEspCaveReplacement() {
      String value = this.cfg.getString("anticheat.anti-esp.cave-replacement", "STONE");
      Material material = Material.matchMaterial(value == null ? "STONE" : value);
      return material == null || !material.isBlock() ? Material.STONE : material;
   }

   public boolean isAntiEspHideAll() {
      String mode = this.cfg.getString("anticheat.anti-esp.mode", "occluded").toLowerCase();
      return mode.equals("always") || mode.equals("all") || mode.equals("aggressive");
   }

   public String getAntiEspMode() {
      return this.cfg.getString("anticheat.anti-esp.mode", "occluded").toLowerCase();
   }

   public boolean isAntiEspHideChests() {
      return this.cfg.getBoolean("anticheat.anti-esp.hide-chests", true);
   }

   public boolean isAntiEspHideOtherContainers() {
      return this.cfg.getBoolean("anticheat.anti-esp.hide-other-containers", false);
   }

   public boolean isWallVisibilityEnabled() {
      return this.cfg.getBoolean("anticheat.wall-visibility.enabled", false);
   }

   public int getWallVisibilityIntervalTicks() {
      return this.cfg.getInt("anticheat.wall-visibility.interval-ticks", 4);
   }

   public double getWallVisibilityMaxDistance() {
      return this.cfg.getDouble("anticheat.wall-visibility.max-distance", 48.0);
   }

   public boolean isViolationDecayEnabled() {
      return this.cfg.getBoolean("anticheat.violation-decay.enabled", true);
   }

   public int getViolationDecayIntervalSeconds() {
      return this.cfg.getInt("anticheat.violation-decay.interval-seconds", 5);
   }

   public double getViolationDecayAmount() {
      return this.cfg.getDouble("anticheat.violation-decay.amount", 1.0);
   }

   public int getMaxPing() {
      return this.cfg.getInt("anticheat.lag-compensation.max-ping", 300);
   }

   public boolean isScaleByPing() {
      return this.cfg.getBoolean("anticheat.lag-compensation.scale-by-ping", true);
   }

   public boolean isRequireTotalThreshold() {
      return this.cfg.getBoolean("anticheat.punishment.require-total-threshold", true);
   }

   public boolean isPunishmentEnabled() {
      return this.cfg.getBoolean("anticheat.punishment.enabled", true);
   }

   public String getPunishmentType() {
      return this.cfg.getString("anticheat.punishment.type", "setback");
   }

   public List<String> getPunishCommands() {
      return this.cfg.getStringList("anticheat.punishment.commands");
   }

   public String getSetbackMessage() {
      return this.cfg.getString("anticheat.punishment.setback-message", "&cMovement blocked by KestrelAC").replace("&", "§");
   }

   public int getSetbackCooldownSeconds() {
      return this.cfg.getInt("anticheat.punishment.setback-cooldown-seconds", 10);
   }

   public boolean isSetbackPunishment() {
      return this.getPunishmentType().equalsIgnoreCase("setback");
   }

   public boolean isCheckEnabled(String check) {
      return this.checks.getBoolean("checks." + check + ".enabled", true);
   }

   public double getMaxCps(String check) {
      return this.checks.getDouble("checks." + check + ".max-cps", 30.0);
   }

   public double getMaxReach(String check) {
      return this.checks.getDouble("checks." + check + ".max-reach", 3.05);
   }

   public double getAngleThreshold() {
      return this.checks.getDouble("checks.killaura.angle-threshold", 75.0);
   }

   public double getKillAuraHitboxMargin() {
      return Math.max(0.0, Math.min(0.5, this.checks.getDouble("checks.killaura.hitbox-margin", 0.15)));
   }

   public int getKillAuraHitboxStreak() {
      return Math.max(1, this.checks.getInt("checks.killaura.hitbox-streak", 3));
   }

   public double getKillAuraSnapAngle() {
      return Math.max(15.0, Math.min(180.0, this.checks.getDouble("checks.killaura.snap-angle", 70.0)));
   }

   public long getKillAuraSnapWindowMs() {
      return Math.max(20L, Math.min(500L, this.checks.getLong("checks.killaura.snap-window-ms", 100L)));
   }

   public int getKillAuraSnapRequired() {
      return Math.max(2, Math.min(10, this.checks.getInt("checks.killaura.snap-required", 6)));
   }

   public long getKillAuraSnapResetMs() {
      return Math.max(250L, Math.min(15000L, this.checks.getLong("checks.killaura.snap-reset-ms", 2000L)));
   }

   public int getKillAuraMultiTargetCount() {
      return Math.max(2, Math.min(8, this.checks.getInt("checks.killaura.multi-target-count", 4)));
   }

   public long getKillAuraMultiTargetWindowMs() {
      return Math.max(100L, Math.min(3000L, this.checks.getLong("checks.killaura.multi-target-window-ms", 500L)));
   }

   public boolean isKillAuraSnapEnabled() {
      return this.checks.getBoolean("checks.killaura.snap-enabled", false);
   }

   public boolean isKillAuraMultiTargetEnabled() {
      return this.checks.getBoolean("checks.killaura.multi-target-enabled", false);
   }

   public double getMaxSpeedMultiplier() {
      return this.checks.getDouble("checks.speed.max-speed-multiplier", 1.25);
   }

   public double getTimerMaxDeviation() {
      return this.checks.getDouble("checks.timer.max-deviation", 0.10);
   }

   public double getMinScaffoldRatio() {
      return this.checks.getDouble("checks.scaffold.min-scaffold-ratio", 0.8);
   }

   public double getScaffoldMaxAngle() {
      return Math.max(10.0, Math.min(120.0, this.checks.getDouble("checks.scaffold.max-angle", 45.0)));
   }

   public double getInventoryMoveMinSpeed() {
      return this.checks.getDouble("checks.inventorymove.min-speed", 0.5);
   }

   public int getInventoryMoveSustainedTicks() {
      return this.checks.getInt("checks.inventorymove.sustained-ticks", 20);
   }

   public boolean hasCheckFlagThreshold(String check) {
      return this.checks.contains("checks." + check.toLowerCase() + ".flag-threshold");
   }

   public double getCheckFlagThreshold(String check) {
      return this.checks.getDouble("checks." + check.toLowerCase() + ".flag-threshold", 15.0);
   }

   public double getCheckDecay(String check) {
      return this.checks.getDouble("checks." + check.toLowerCase() + ".decay", -1.0);
   }

   public double getFlightOffsetThreshold() {
      return this.checks.getDouble("checks.flight.offset-threshold", 0.05);
   }

   public int getFlightRequiredStreak() {
      return this.checks.getInt("checks.flight.required-streak", 3);
   }

   public long getTeleportGraceMs() {
      return this.checks.getLong("checks.movement.teleport-grace-ms", 750L);
   }

   public boolean isCollisionAware() {
      return this.checks.getBoolean("checks.movement.collision-aware", true);
   }

   public long getVelocityGraceMs() {
      return this.checks.getLong("checks.movement.velocity-grace-ms", 800L);
   }

   public double getSpeedMultiplier() {
      return this.checks.getDouble("checks.speed.multiplier", 1.10);
   }

   public double getSpeedAdvantageBlocks() {
      return Math.max(0.0, Math.min(20.0, this.checks.getDouble("checks.speed.soft-speed-advantage-blocks", 1.5)));
   }

   public double getSpeedAdvantageDecay() {
      return Math.max(0.0, Math.min(5.0, this.checks.getDouble("checks.speed.soft-speed-advantage-decay", 0.10)));
   }

   public int getNoFallWindowFalls() {
      return this.checks.getInt("checks.nofall.window-falls", 8);
   }

   public int getScaffoldWindowPlacements() {
      return this.checks.getInt("checks.scaffold.window-placements", 20);
   }

   

   public int getMinWaterTicks() {
      return this.checks.getInt("checks.jesus.min-water-ticks", 8);
   }

   public int getMinWallTicks() {
      return this.checks.getInt("checks.spider.min-wall-ticks", 10);
   }

   public int getMinPhaseTicks() {
      return this.checks.getInt("checks.phase.min-phase-ticks", 3);
   }

   private static String checksPath(String path) {
      if (path.startsWith("anticheat.checks.")) {
         return "checks." + path.substring("anticheat.checks.".length());
      }

      return path.startsWith("checks.") ? path : null;
   }

   public boolean getBoolean(String path, boolean def) {
      String checkPath = checksPath(path);
      return checkPath != null ? this.checks.getBoolean(checkPath, def) : this.cfg.getBoolean(path, def);
   }

   public int getInt(String path, int def) {
      String checkPath = checksPath(path);
      return checkPath != null ? this.checks.getInt(checkPath, def) : this.cfg.getInt(path, def);
   }

   public double getDouble(String path, double def) {
      String checkPath = checksPath(path);
      return checkPath != null ? this.checks.getDouble(checkPath, def) : this.cfg.getDouble(path, def);
   }

   public long getLong(String path, long def) {
      String checkPath = checksPath(path);
      return checkPath != null ? this.checks.getLong(checkPath, def) : this.cfg.getLong(path, def);
   }
}
