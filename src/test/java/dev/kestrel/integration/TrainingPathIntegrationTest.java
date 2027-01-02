package dev.kestrel.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import be.seeseemelk.mockbukkit.MockBukkit;
import be.seeseemelk.mockbukkit.ServerMock;
import dev.kestrel.KestrelAC;
import dev.kestrel.data.PlayerData;
import org.bukkit.event.player.PlayerQuitEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class TrainingPathIntegrationTest {
   private ServerMock server;
   private TestWorld world;
   private KestrelAC plugin;
   private TestPlayer player;

   @BeforeEach
   void setUp() {
      this.server = MockBukkit.mock();
      this.world = new TestWorld();
      this.server.addWorld(this.world);
      this.plugin = MockBukkit.load(KestrelAC.class);
      this.player = new TestPlayer(this.server, "trainee");
      this.server.addPlayer(this.player);
   }

   @AfterEach
   void tearDown() {
      MockBukkit.unmock();
   }

   @Test
   void quitTrainingSnapshotsFeaturesAndUpdatesBothModels() {
      PlayerData data = this.plugin.getPlayerDataManager().get(this.player);
      data.setMarkedCheat(true);
      this.server.getPluginManager().callEvent(new PlayerQuitEvent(this.player, "quit"));
      this.server.getScheduler().waitAsyncTasksFinished();
      assertEquals(1, this.plugin.getCombatEngine().getRealCheatSamples());
      assertTrue(this.plugin.getLearningEngine().cheatSessions() >= 1);
   }
}
