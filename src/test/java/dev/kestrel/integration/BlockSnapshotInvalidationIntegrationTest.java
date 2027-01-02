package dev.kestrel.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import be.seeseemelk.mockbukkit.MockBukkit;
import be.seeseemelk.mockbukkit.ServerMock;
import dev.kestrel.KestrelAC;
import dev.kestrel.data.PlayerData;
import java.lang.reflect.Field;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.event.block.BlockFromToEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class BlockSnapshotInvalidationIntegrationTest {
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
      this.player = new TestPlayer(this.server, "builder");
      this.server.addPlayer(this.player);
      this.player.teleport(new Location(this.world, 8.5, 65.0, 8.5));
   }

   @AfterEach
   void tearDown() {
      MockBukkit.unmock();
   }

   private long bucket(PlayerData data) throws Exception {
      Field field = PlayerData.class.getDeclaredField("blockSnapshotBucket");
      field.setAccessible(true);
      return field.getLong(data);
   }

   @Test
   void blockChangeInNearbyOrAdjacentChunkInvalidatesSnapshotButFarChunkDoesNot() throws Exception {
      PlayerData data = this.plugin.getPlayerDataManager().get(this.player);
      this.world.getBlockAt(10, 65, 8).setType(Material.STONE);
      this.world.getBlockAt(40, 65, 8).setType(Material.STONE);
      this.player.teleport(new Location(this.world, 8.5, 65.0, 8.5));

      data.updateBlockSnapshot(this.player.getLocation());
      long first = bucket(data);
      BlockFromToEvent adjacent = new BlockFromToEvent(
         this.world.getBlockAt(10, 65, 8), this.world.getBlockAt(18, 65, 8)
      );
      this.server.getPluginManager().callEvent(adjacent);
      assertEquals(-1L, bucket(data));

      data.updateBlockSnapshot(this.player.getLocation());
      long second = bucket(data);
      assertNotEquals(-1L, second);
      BlockFromToEvent far = new BlockFromToEvent(
         this.world.getBlockAt(40, 65, 8), this.world.getBlockAt(42, 65, 8)
      );
      this.server.getPluginManager().callEvent(far);
      assertEquals(second, bucket(data));
      assertEquals(second, first);
   }
}
