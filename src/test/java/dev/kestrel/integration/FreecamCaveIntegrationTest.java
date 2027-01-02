package dev.kestrel.integration;

import static org.junit.jupiter.api.Assertions.assertTrue;

import be.seeseemelk.mockbukkit.MockBukkit;
import be.seeseemelk.mockbukkit.ServerMock;
import dev.kestrel.KestrelAC;
import dev.kestrel.network.FreecamCaveManager;
import java.io.File;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class FreecamCaveIntegrationTest {
   private ServerMock server;
   private TestWorld world;
   private KestrelAC plugin;
   private FreecamCaveManager manager;
   private TestPlayer player;

   private void tick(long count) {
      try {
         this.server.getScheduler().performTicks(count);
      } catch (Throwable throwable) {
         throwable.printStackTrace();
         throw new AssertionError(throwable);
      }
   }

   @BeforeEach
   void setUp() throws Exception {
      this.server = MockBukkit.mock();
      this.world = new TestWorld();
      this.server.addWorld(this.world);
      this.plugin = MockBukkit.load(KestrelAC.class);
      this.manager = this.plugin.getFreecamCaveManager();
      this.world.getChunkAt(0, 0);
      for (int x = 7; x <= 9; x++) {
         for (int y = 45; y <= 46; y++) {
            for (int z = 7; z <= 9; z++) {
               this.world.getBlockAt(x, y, z).setType(Material.AIR);
            }
         }
      }

      this.player = new TestPlayer(this.server, "tester");
      this.server.addPlayer(this.player);
      this.player.teleport(new Location(this.world, 8.5, 65.0, 8.5));
      File configFile = new File(this.plugin.getDataFolder(), "config.yml");
      YamlConfiguration yaml = YamlConfiguration.loadConfiguration(configFile);
      yaml.set("anticheat.anti-esp.cave-max-distance", 16);
      yaml.set("anticheat.anti-esp.cave-scan-columns-per-tick", 256);
      yaml.set("anticheat.anti-esp.cave-checks-per-tick", 80);
      yaml.save(configFile);
      this.plugin.getKestrelConfig().reload();
   }

   @AfterEach
   void tearDown() {
      MockBukkit.unmock();
   }

   @Test
   void scansCaveAndHidesUndergroundBlocksFromViewer() {
      this.tick(40);
      assertTrue(this.manager.hiddenBlockCount() > 0, "expected underground cave blocks to be hidden");
   }

   @Test
   void placingWallOnSightLineHidesPreviouslyVisibleCaveBlock() {
      this.player.teleport(new Location(this.world, 0.5, 65.0, 8.5));
      Location eye = this.player.getEyeLocation();
      Location cave = new Location(this.world, 8.5, 45.5, 8.5);
      for (double t = 0.0; t <= 1.0; t += 0.001) {
         double x = eye.getX() + (cave.getX() - eye.getX()) * t;
         double y = eye.getY() + (cave.getY() - eye.getY()) * t;
         double z = eye.getZ() + (cave.getZ() - eye.getZ()) * t;
         this.world.getBlockAt((int)Math.floor(x), (int)Math.floor(y), (int)Math.floor(z)).setType(Material.AIR);
      }

      this.tick(70);
      int before = this.manager.hiddenBlockCount();
      Location wallLocation = new Location(this.world, eye.getX() + (cave.getX() - eye.getX()) * 0.5, eye.getY() + (cave.getY() - eye.getY()) * 0.5, 8.5);
      Block wall = this.world.getBlockAt((int)Math.floor(wallLocation.getX()), (int)Math.floor(wallLocation.getY()), (int)Math.floor(wallLocation.getZ()));
      wall.setType(Material.AIR);
      BlockState replaced = wall.getState();
      wall.setType(Material.STONE);
      try {
         BlockPlaceEvent event = new BlockPlaceEvent(
            wall,
            replaced,
            wall.getRelative(0, -1, 0),
            new ItemStack(Material.STONE),
            this.player,
            true,
            EquipmentSlot.HAND
         );
         this.server.getPluginManager().callEvent(event);
      } catch (Throwable throwable) {
         throwable.printStackTrace();
         throw new AssertionError(throwable);
      }

      this.tick(10);
      assertTrue(this.manager.hiddenBlockCount() > before, "wall placement should hide the cave block behind it");
   }
}
