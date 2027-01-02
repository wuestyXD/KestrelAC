package dev.kestrel.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

class ConfigMergerTest {
   private static YamlConfiguration yaml(String text) throws Exception {
      YamlConfiguration config = new YamlConfiguration();
      config.options().parseComments(true);
      config.loadFromString(text);
      return config;
   }

   @Test
   void addsMissingKeysWithDefaultValueAndAddedComment() throws Exception {
      YamlConfiguration defaults = yaml("checks:\n  speed:\n    enabled: true\n    flag-threshold: 15\n");
      YamlConfiguration user = yaml("checks:\n  speed:\n    enabled: false\n");
      List<String> added = new ArrayList<>();
      assertTrue(ConfigMerger.mergeMissing(user, defaults, "", added));
      assertFalse(user.getBoolean("checks.speed.enabled"));
      assertEquals(15, user.getInt("checks.speed.flag-threshold"));
      assertTrue(added.contains("checks.speed.flag-threshold"));
      List<String> comments = user.getComments("checks.speed.flag-threshold");
      assertNotNull(comments);
      assertTrue(comments.get(0).contains("добавлено"));
      assertTrue(user.saveToString().contains("добавлено"));
      assertFalse(ConfigMerger.mergeMissing(user, defaults, "", new ArrayList<>()));
   }

   @Test
   void restoresMissingSectionAndReplacesWrongType() throws Exception {
      YamlConfiguration defaults = yaml("checks:\n  killaura:\n    enabled: true\n    max-cps: 30\n");
      YamlConfiguration user = yaml("checks:\n  killaura: broken\n");
      List<String> added = new ArrayList<>();
      assertTrue(ConfigMerger.mergeMissing(user, defaults, "", added));
      assertTrue(user.isConfigurationSection("checks.killaura"));
      assertTrue(user.getBoolean("checks.killaura.enabled"));
      assertEquals(30, user.getInt("checks.killaura.max-cps"));
      assertTrue(added.contains("checks.killaura"));
      List<String> comments = user.getComments("checks.killaura.enabled");
      assertNotNull(comments);
      assertTrue(comments.get(0).contains("добавлено"));
   }

   @Test
   void copyOverwriteMigratesLegacyValuesAndCopyMissingKeepsExisting() throws Exception {
      YamlConfiguration legacy = yaml("speed:\n  enabled: true\n  flag-threshold: 42\n");
      YamlConfiguration target = yaml("speed:\n  enabled: false\n  multiplier: 1.1\n");
      ConfigMerger.copyOverwrite(legacy, target);
      assertTrue(target.getBoolean("speed.enabled"));
      assertEquals(42, target.getInt("speed.flag-threshold"));
      assertEquals(1.1, target.getDouble("speed.multiplier"), 1.0E-9);

      YamlConfiguration existing = yaml("speed:\n  enabled: false\n");
      assertTrue(ConfigMerger.copyMissing(legacy, existing));
      assertFalse(existing.getBoolean("speed.enabled"));
      assertEquals(42, existing.getInt("speed.flag-threshold"));
      assertFalse(ConfigMerger.copyMissing(legacy, existing));
   }
}
