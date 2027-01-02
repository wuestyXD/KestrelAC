package dev.kestrel.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import be.seeseemelk.mockbukkit.MockBukkit;
import be.seeseemelk.mockbukkit.ServerMock;
import dev.kestrel.KestrelAC;
import java.io.File;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class KestrelPluginMockTest {
   private ServerMock server;
   private TestWorld world;
   private KestrelAC plugin;

   @BeforeEach
   void setUp() {
      this.server = MockBukkit.mock();
      this.world = new TestWorld();
      this.server.addWorld(this.world);
      this.plugin = MockBukkit.load(KestrelAC.class);
   }

   @AfterEach
   void tearDown() {
      MockBukkit.unmock();
   }

   @Test
   void pluginEnablesWithMockServerAndWritesDefaultConfigs() throws Exception {
      assertTrue(this.plugin.isEnabled());
      assertNotNull(this.plugin.getKestrelConfig());
      assertNotNull(this.plugin.getAntiEspManager());
      assertNotNull(this.plugin.getFreecamCaveManager());
      assertNotNull(this.plugin.getCombatEngine());
      File configFile = new File(this.plugin.getDataFolder(), "config.yml");
      YamlConfiguration config = YamlConfiguration.loadConfiguration(configFile);
      assertEquals(11, config.getInt("anticheat.config-version"));
      assertEquals(64, config.getInt("anticheat.anti-esp.cave-scan-columns-per-tick"));
      assertEquals(400, config.getInt("anticheat.anti-esp.cave-total-checks-per-tick"));
      assertTrue(new File(this.plugin.getDataFolder(), "algorithms.yml").isFile());
      assertTrue(new File(this.plugin.getDataFolder(), "punishments.yml").isFile());
   }
}
