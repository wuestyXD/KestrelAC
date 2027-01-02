package dev.kestrel.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import be.seeseemelk.mockbukkit.MockBukkit;
import be.seeseemelk.mockbukkit.ServerMock;
import dev.kestrel.KestrelAC;
import dev.kestrel.data.PlayerData;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.event.block.BlockExplodeEvent;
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

   private long takeSnapshot(PlayerData data) throws Exception {
      data.updateBlockSnapshot(this.player.getLocation());
      long bucket = this.bucket(data);
      assertNotEquals(-1L, bucket);
      return bucket;
   }

   @Test
   void singleChangesUseExactThreeBlockRadiusAndLargeBatchesUseChunkIndexedExactChecks() throws Exception {
      PlayerData data = this.plugin.getPlayerDataManager().get(this.player);
      this.world.getBlockAt(10, 65, 8).setType(Material.STONE);
      this.world.getBlockAt(18, 65, 8).setType(Material.STONE);
      this.world.getBlockAt(20, 65, 8).setType(Material.STONE);
      this.player.teleport(new Location(this.world, 8.5, 65.0, 8.5));

      long first = this.takeSnapshot(data);
      BlockFromToEvent farLiquid = new BlockFromToEvent(
         this.world.getBlockAt(18, 65, 8), this.world.getBlockAt(18, 65, 9)
      );
      this.server.getPluginManager().callEvent(farLiquid);
      assertEquals(first, this.bucket(data));

      BlockFromToEvent nearLiquid = new BlockFromToEvent(
         this.world.getBlockAt(9, 65, 8), this.world.getBlockAt(10, 65, 8)
      );
      this.server.getPluginManager().callEvent(nearLiquid);
      assertEquals(-1L, this.bucket(data));

      long second = this.takeSnapshot(data);
      List<Block> farExplosion = new ArrayList<>();
      for (int i = 0; i < 17; i++) {
         farExplosion.add(this.world.getBlockAt(20 + i % 8, 65, 8 + i / 8));
      }

      this.server.getPluginManager().callEvent(
         new BlockExplodeEvent(this.world.getBlockAt(20, 65, 8), farExplosion, 1.0F)
      );
      assertEquals(second, this.bucket(data));

      List<Block> closeExplosion = new ArrayList<>(farExplosion);
      closeExplosion.add(this.world.getBlockAt(10, 65, 8));
      this.server.getPluginManager().callEvent(
         new BlockExplodeEvent(this.world.getBlockAt(20, 65, 8), closeExplosion, 1.0F)
      );
      assertEquals(-1L, this.bucket(data));
   }
}
