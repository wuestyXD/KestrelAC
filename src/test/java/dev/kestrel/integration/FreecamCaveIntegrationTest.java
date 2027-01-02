package dev.kestrel.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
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

   private void carveLine(Location eye, Location target) {
      int minX = (int)Math.floor(Math.min(eye.getX(), target.getX()));
      int maxX = (int)Math.floor(Math.max(eye.getX(), target.getX()));
      int minY = (int)Math.floor(Math.min(eye.getY(), target.getY()));
      int maxY = (int)Math.floor(Math.max(eye.getY(), target.getY()));
      int minZ = (int)Math.floor(Math.min(eye.getZ(), target.getZ()));
      int maxZ = (int)Math.floor(Math.max(eye.getZ(), target.getZ()));
      for (int x = minX; x <= maxX; x++) {
         for (int y = minY; y <= maxY; y++) {
            for (int z = minZ; z <= maxZ; z++) {
               if (this.segmentIntersectsBlock(
                  eye.getX(), eye.getY(), eye.getZ(), target.getX(), target.getY(), target.getZ(), x, y, z
               )) {
                  this.world.getBlockAt(x, y, z).setType(Material.AIR);
               }
            }
         }
      }
   }

   private boolean segmentIntersectsBlock(
      double ex, double ey, double ez, double tx, double ty, double tz, int bx, int by, int bz
   ) {
      double dx = tx - ex;
      double dy = ty - ey;
      double dz = tz - ez;
      double tMin = 0.0;
      double tMax = 1.0;
      double[][] axes = new double[][]{{ex, dx, bx, bx + 1}, {ey, dy, by, by + 1}, {ez, dz, bz, bz + 1}};
      for (double[] axis : axes) {
         double origin = axis[0];
         double delta = axis[1];
         double min = axis[2];
         double max = axis[3];
         if (Math.abs(delta) < 1.0E-12) {
            if (origin < min || origin > max) {
               return false;
            }
         } else {
            double t1 = (min - origin) / delta;
            double t2 = (max - origin) / delta;
            if (t1 > t2) {
               double swap = t1;
               t1 = t2;
               t2 = swap;
            }

            tMin = Math.max(tMin, t1);
            tMax = Math.min(tMax, t2);
            if (tMin > tMax) {
               return false;
            }
         }
      }

      return true;
   }

   @AfterEach
   void tearDown() {
      MockBukkit.unmock();
   }

   @Test
   void disablingRestoresVisibleBlocksAndClearsQueuesForReenable() throws Exception {
      this.tick(40);
      int hidden = this.manager.hiddenBlockCount();
      assertTrue(hidden > 0);

      File configFile = new File(this.plugin.getDataFolder(), "config.yml");
      YamlConfiguration yaml = YamlConfiguration.loadConfiguration(configFile);
      yaml.set("anticheat.anti-esp.hide-caves", false);
      yaml.save(configFile);
      this.plugin.getKestrelConfig().reload();
      this.tick(5);
      assertEquals(0, this.manager.hiddenBlockCount());
      assertEquals(0, this.manager.queuedBlockCount());
      assertEquals(0, this.manager.pendingOcclusionChangeCount());

      yaml.set("anticheat.anti-esp.hide-caves", true);
      yaml.save(configFile);
      this.plugin.getKestrelConfig().reload();
      this.tick(40);
      assertTrue(this.manager.hiddenBlockCount() > 0);
   }

   @Test
   void respectsGlobalCaveRayBudgetPerTickAcrossViewers() throws Exception {
      TestPlayer second = new TestPlayer(this.server, "second");
      this.server.addPlayer(second);
      second.teleport(new Location(this.world, 8.5, 65.0, 8.5));
      File configFile = new File(this.plugin.getDataFolder(), "config.yml");
      YamlConfiguration yaml = YamlConfiguration.loadConfiguration(configFile);
      yaml.set("anticheat.anti-esp.cave-max-distance", 16);
      yaml.set("anticheat.anti-esp.cave-scan-columns-per-tick", 256);
      yaml.set("anticheat.anti-esp.cave-checks-per-tick", 80);
      yaml.set("anticheat.anti-esp.cave-total-checks-per-tick", 20);
      yaml.set("anticheat.anti-esp.hide-chests", false);
      yaml.set("anticheat.anti-esp.hide-other-containers", false);
      yaml.set("anticheat.wall-visibility.enabled", false);
      yaml.save(configFile);
      this.plugin.getKestrelConfig().reload();

      int totalBefore = this.world.rayTraceCount();
      this.tick(1);
      int firstTick = this.world.rayTraceCount() - totalBefore;
      assertTrue(firstTick > 0 && firstTick <= 20, "first tick rays=" + firstTick);
      int secondBefore = this.world.rayTraceCount();
      this.tick(1);
      int secondTick = this.world.rayTraceCount() - secondBefore;
      assertTrue(secondTick <= 20, "second tick rays=" + secondTick);
   }

   @Test
   void scansCaveAndHidesUndergroundBlocksFromViewer() {
      this.tick(40);
      assertTrue(this.manager.hiddenBlockCount() > 0, "expected underground cave blocks to be hidden");
   }

   @Test
   void placingWallNearViewerAlsoRechecksDistantCaveChunksBehindIt() throws Exception {
      this.world.markChunkLoaded(6, 0);
      this.player.teleport(new Location(this.world, 0.5, 65.0, 0.5));
      for (int y = 45; y <= 46; y++) {
         this.world.getBlockAt(100, y, 0).setType(Material.AIR);
      }

      Location eye = this.player.getEyeLocation();
      Location cave = new Location(this.world, 100.5, 45.5, 0.5);
      this.carveLine(eye, cave);

      File configFile = new File(this.plugin.getDataFolder(), "config.yml");
      YamlConfiguration yaml = YamlConfiguration.loadConfiguration(configFile);
      yaml.set("anticheat.anti-esp.cave-max-distance", 128);
      yaml.set("anticheat.anti-esp.cave-total-checks-per-tick", 400);
      yaml.save(configFile);
      this.plugin.getKestrelConfig().reload();

      this.tick(60);
      int before = this.manager.hiddenBlockCount();
      Block wall = this.world.getBlockAt(2, 66, 0);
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

      this.tick(20);
      assertTrue(this.manager.hiddenBlockCount() > before, "far cave blocks behind a nearby wall should be hidden");
   }

   @Test
   void placingWallOnSightLineHidesPreviouslyVisibleCaveBlock() {
      this.player.teleport(new Location(this.world, 0.5, 65.0, 8.5));
      Location eye = this.player.getEyeLocation();
      Location cave = new Location(this.world, 8.5, 45.5, 8.5);
      this.carveLine(eye, cave);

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
