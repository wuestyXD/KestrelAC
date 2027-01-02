package dev.kestrel.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertTrue;

import be.seeseemelk.mockbukkit.MockBukkit;
import be.seeseemelk.mockbukkit.ServerMock;
import dev.kestrel.KestrelAC;
import dev.kestrel.network.AntiEspManager;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.block.Block;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class AntiEspIntegrationTest {
   private ServerMock server;
   private TestWorld world;
   private KestrelAC plugin;
   private AntiEspManager manager;
   private TestPlayer player;

   @BeforeEach
   void setUp() throws Exception {
      this.server = MockBukkit.mock();
      this.world = new TestWorld();
      this.server.addWorld(this.world);
      this.plugin = MockBukkit.load(KestrelAC.class);
      this.manager = this.plugin.getAntiEspManager();
      this.player = new TestPlayer(this.server, "tester");
      this.server.addPlayer(this.player);
      this.player.teleport(new Location(this.world, 0.5, 65.0, 0.5));
      File configFile = new File(this.plugin.getDataFolder(), "config.yml");
      YamlConfiguration yaml = YamlConfiguration.loadConfiguration(configFile);
      yaml.set("anticheat.anti-esp.mode", "always");
      yaml.set("anticheat.anti-esp.interval-ticks", 1);
      yaml.save(configFile);
      this.plugin.getKestrelConfig().reload();
   }

   private void tick(long count) {
      try {
         this.server.getScheduler().performTicks(count);
      } catch (Throwable throwable) {
         throwable.printStackTrace();
         throw new AssertionError(throwable);
      }
   }

   @AfterEach
   void tearDown() {
      MockBukkit.unmock();
   }

   private void placeBlock(int x, int y, int z, Material material) {
      Block block = this.world.getBlockAt(x, y, z);
      BlockState replaced = block.getState();
      block.setType(material);
      try {
         BlockPlaceEvent event = new BlockPlaceEvent(
            block,
            replaced,
            this.world.getBlockAt(x, y - 1, z),
            new ItemStack(material),
            this.player,
            true,
            EquipmentSlot.HAND
         );
         this.server.getPluginManager().callEvent(event);
      } catch (Throwable throwable) {
         throwable.printStackTrace();
         throw new AssertionError(throwable);
      }
   }

   @Test
   void pluginPlacesChestAndUpdateHidesItThenInvalidatesOnBlockingWall() {
      this.placeBlock(5, 65, 0, Material.CHEST);
      assertEquals(1, this.manager.indexedContainerCount());
      assertEquals(1, this.manager.pendingBlockChangeCount());

      this.tick(5);
      assertEquals(0, this.manager.pendingBlockChangeCount());
      assertEquals(1, this.manager.hiddenBlockCount());
      assertEquals(0, this.manager.pendingInvalidationCount());

      this.placeBlock(1, 66, 0, Material.STONE);
      assertEquals(1, this.manager.pendingBlockChangeCount());
      this.tick(5);
      assertEquals(0, this.manager.pendingBlockChangeCount());
      assertEquals(1, this.manager.pendingInvalidationCount());
   }

   @Test
   void unrelatedBlockPlacementDoesNotInvalidateViewerCache() {
      this.placeBlock(5, 65, 0, Material.CHEST);
      this.tick(5);
      assertEquals(1, this.manager.hiddenBlockCount());
      assertEquals(0, this.manager.pendingInvalidationCount());

      this.placeBlock(7, 80, 7, Material.STONE);
      this.tick(5);
      assertEquals(0, this.manager.pendingBlockChangeCount());
      assertEquals(0, this.manager.pendingInvalidationCount());
   }

   @Test
   void disablingClearsViewerStateSoReenableHidesWithoutPlayerMovement() throws Exception {
      this.placeBlock(5, 65, 0, Material.CHEST);
      this.tick(5);
      assertEquals(1, this.manager.hiddenBlockCount());
      assertTrue(this.manager.cachedViewerStateCount() > 0);

      File configFile = new File(this.plugin.getDataFolder(), "config.yml");
      YamlConfiguration yaml = YamlConfiguration.loadConfiguration(configFile);
      yaml.set("anticheat.anti-esp.enabled", false);
      yaml.save(configFile);
      this.plugin.getKestrelConfig().reload();
      this.tick(5);
      assertEquals(0, this.manager.hiddenBlockCount());
      assertEquals(0, this.manager.cachedViewerStateCount());
      assertEquals(0, this.manager.pendingInvalidationCount());

      yaml.set("anticheat.anti-esp.enabled", true);
      yaml.save(configFile);
      this.plugin.getKestrelConfig().reload();
      this.tick(5);
      assertEquals(0, this.manager.cachedViewerStateCount());
      this.placeBlock(5, 65, 0, Material.CHEST);
      this.tick(5);
      assertEquals(1, this.manager.hiddenBlockCount());
   }

   @Test
   void disabledAntiEspIgnoresBlockEventsAndDoesNotLeakPendingChanges() throws Exception {
      File configFile = new File(this.plugin.getDataFolder(), "config.yml");
      YamlConfiguration yaml = YamlConfiguration.loadConfiguration(configFile);
      yaml.set("anticheat.anti-esp.enabled", false);
      yaml.save(configFile);
      this.plugin.getKestrelConfig().reload();
      this.tick(5);
      assertEquals(0, this.manager.pendingBlockChangeCount());

      Block broken = this.world.getBlockAt(10, 65, 10);
      broken.setType(Material.STONE);
      this.server.getPluginManager().callEvent(new BlockBreakEvent(broken, this.player));
      Block brokenContainer = this.world.getBlockAt(12, 65, 10);
      brokenContainer.setType(Material.CHEST);
      this.server.getPluginManager().callEvent(new BlockBreakEvent(brokenContainer, this.player));

      List<Block> explosion = new ArrayList<>();
      for (int i = 0; i < 20; i++) {
         Block block = this.world.getBlockAt(20 + i % 5, 65, 10 + i / 5);
         block.setType(Material.STONE);
         explosion.add(block);
      }

      this.server.getPluginManager().callEvent(new BlockExplodeEvent(this.world.getBlockAt(20, 65, 10), explosion, 1.0F));
      assertEquals(0, this.manager.pendingBlockChangeCount());
      this.tick(5);
      assertEquals(0, this.manager.pendingBlockChangeCount());
      assertEquals(0, this.manager.indexedContainerCount());
      assertEquals(0, this.manager.hiddenBlockCount());
   }

   @Test
   void multipleChangesAreCoalescedIntoOneBatch() {
      this.placeBlock(5, 65, 0, Material.CHEST);
      this.tick(5);
      this.placeBlock(1, 66, 0, Material.STONE);
      this.placeBlock(1, 66, 1, Material.STONE);
      this.placeBlock(7, 80, 7, Material.STONE);
      assertEquals(3, this.manager.pendingBlockChangeCount());
      this.tick(5);
      assertEquals(0, this.manager.pendingBlockChangeCount());
   }
}
