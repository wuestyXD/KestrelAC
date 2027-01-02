package dev.kestrel.config;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

public final class ConfigMerger {
   private ConfigMerger() {
   }

   public static boolean mergeMissing(ConfigurationSection user, ConfigurationSection defaults, String prefix, List<String> added) {
      boolean changed = false;
      for (String key : defaults.getKeys(false)) {
         String path = prefix.isEmpty() ? key : prefix + "." + key;
         Object defaultValue = defaults.get(key);
         if (defaultValue instanceof ConfigurationSection defaultSection) {
            ConfigurationSection userSection;
            if (user.isConfigurationSection(key)) {
               userSection = user.getConfigurationSection(key);
            } else {
               if (user.contains(key)) {
                  user.set(key, null);
               }

               userSection = user.createSection(key);
               addAddedComment(user, defaults, key);
               added.add(path);
               changed = true;
            }

            if (mergeMissing(userSection, defaultSection, path, added)) {
               changed = true;
            }
         } else if (!user.contains(key)) {
            user.set(key, defaultValue);
            addAddedComment(user, defaults, key);
            added.add(path);
            changed = true;
         }
      }

      return changed;
   }

   private static void addAddedComment(ConfigurationSection user, ConfigurationSection defaults, String key) {
      List<String> comments = new ArrayList<>();
      comments.add("добавлено (значение по умолчанию)");
      List<String> original = defaults.getComments(key);
      if (original != null) {
         comments.addAll(original);
      }

      user.setComments(key, comments);
   }

   public static boolean copyMissing(ConfigurationSection from, ConfigurationSection to) {
      boolean changed = false;
      for (String key : from.getKeys(false)) {
         Object value = from.get(key);
         if (value instanceof ConfigurationSection section) {
            ConfigurationSection target;
            if (to.isConfigurationSection(key)) {
               target = to.getConfigurationSection(key);
            } else {
               target = to.createSection(key);
               changed = true;
            }

            if (copyMissing(section, target)) {
               changed = true;
            }
         } else if (!to.contains(key)) {
            to.set(key, value);
            changed = true;
         }
      }

      return changed;
   }

   public static void copyOverwrite(ConfigurationSection from, ConfigurationSection to) {
      for (String key : from.getKeys(false)) {
         Object value = from.get(key);
         if (value instanceof ConfigurationSection section) {
            ConfigurationSection target = to.isConfigurationSection(key) ? to.getConfigurationSection(key) : to.createSection(key);
            copyOverwrite(section, target);
         } else {
            to.set(key, value);
         }
      }
   }

   public static boolean migrateChecksSection(ConfigurationSection legacy, ConfigurationSection target, boolean targetExisted) {
      if (legacy == null || target == null) {
         return false;
      }

      if (targetExisted) {
         return copyMissing(legacy, target);
      }

      copyOverwrite(legacy, target);
      return true;
   }

   public static int readConfigVersion(File file) {
      if (file == null || !file.isFile()) {
         return 11;
      }

      try {
         YamlConfiguration raw = new YamlConfiguration();
         raw.options().parseComments(true);
         raw.load(file);
         return raw.getInt("anticheat.config-version", 1);
      } catch (Exception exception) {
         return 1;
      }
   }

   public static int readChecksVersion(File file) {
      if (file == null || !file.isFile()) {
         return 1;
      }

      try {
         YamlConfiguration raw = new YamlConfiguration();
         raw.options().parseComments(true);
         raw.load(file);
         return raw.getInt("config-version", 1);
      } catch (Exception exception) {
         return 1;
      }
   }

   public static boolean migrateChecksConfig(ConfigurationSection root, int legacyVersion) {
      if (legacyVersion >= 2) {
         return false;
      }

      root.set("checks.autoarmor.enabled", false);
      root.set("config-version", 2);
      return true;
   }

   public static int readAlgorithmsVersion(File file) {
      if (file == null || !file.isFile()) {
         return 6;
      }

      try {
         YamlConfiguration raw = new YamlConfiguration();
         raw.options().parseComments(true);
         raw.load(file);
         return raw.getInt("engine.config-version", 1);
      } catch (Exception exception) {
         return 1;
      }
   }
}
