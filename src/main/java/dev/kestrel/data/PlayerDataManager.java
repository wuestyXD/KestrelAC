package dev.kestrel.data;

import dev.kestrel.KestrelAC;
import dev.kestrel.ml.CombatEngine;
import dev.kestrel.ml.LearningBalance;
import dev.kestrel.ml.LearningEngine;
import dev.kestrel.ml.SessionFeatures;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockState;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockFadeEvent;
import org.bukkit.event.block.BlockFormEvent;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.BlockGrowEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.BlockSpreadEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.world.StructureGrowEvent;

public class PlayerDataManager implements Listener {
   private final KestrelAC plugin;
   private final Map<UUID, PlayerData> playerDataMap = new ConcurrentHashMap<>();

   public PlayerDataManager(KestrelAC plugin) {
      this.plugin = plugin;
      plugin.getServer().getPluginManager().registerEvents(this, plugin);

      for (Player player : plugin.getServer().getOnlinePlayers()) {
         this.playerDataMap.put(player.getUniqueId(), new PlayerData(player));
      }
   }

   @EventHandler
   public void onJoin(PlayerJoinEvent event) {
      this.playerDataMap.put(event.getPlayer().getUniqueId(), new PlayerData(event.getPlayer()));
   }

   @EventHandler
   public void onQuit(PlayerQuitEvent event) {
      UUID uuid = event.getPlayer().getUniqueId();
      if (this.plugin.getPacketManager() != null) {
         this.plugin.getPacketManager().removePlayer(uuid);
      }

      PlayerData data = this.playerDataMap.remove(uuid);
      if (data == null) {
         return;
      }

      if (data.isMarkedCheat()) {
         this.scheduleTraining(data, true);
      } else if (data.isMarkedLegit()) {
         this.scheduleTraining(data, false);
      } else if (
         this.plugin.getKestrelConfig().isAutoTrainLegit()
            && this.plugin.getKestrelConfig().isLearnFromMistakes()
            && this.canAutoTrainLegit()
            && !data.isFlagged()
            && data.getTotalViolations() <= 2
            && System.currentTimeMillis() - data.getJoinTime() >= 120000L
      ) {
         this.scheduleTraining(data, false);
      }
   }

   private void scheduleTraining(PlayerData data, boolean cheat) {
      CombatEngine combat = this.plugin.getCombatEngine();
      LearningEngine learning = this.plugin.getLearningEngine();
      double[] combatFeatures = combat == null ? null : combat.snapshotFeatures(data);
      double[] sessionFeatures = learning == null ? null : SessionFeatures.extract(data);
      this.plugin.getServer().getScheduler().runTaskAsynchronously(this.plugin, () -> {
         if (combatFeatures != null) {
            if (cheat) {
               combat.trainOnCheat(combatFeatures);
            } else {
               combat.trainOnLegit(combatFeatures);
            }
         }

         if (sessionFeatures != null) {
            learning.learnSnapshot(sessionFeatures, cheat);
         }
      });
   }

   private void invalidateSnapshotNear(Location location) {
      if (location == null || location.getWorld() == null) {
         return;
      }

      double radiusSq = 9.0;
      for (Player player : location.getWorld().getPlayers()) {
         if (player.getLocation().distanceSquared(location) <= radiusSq) {
            this.invalidateSnapshot(player);
         }
      }
   }

   private void invalidateSnapshotBlock(Block block) {
      if (block == null || block.getWorld() == null) {
         return;
      }

      double blockX = block.getX() + 0.5;
      double blockY = block.getY() + 0.5;
      double blockZ = block.getZ() + 0.5;
      for (Player player : block.getWorld().getPlayers()) {
         Location location = player.getLocation();
         double dx = location.getX() - blockX;
         double dy = location.getY() - blockY;
         double dz = location.getZ() - blockZ;
         if (dx * dx + dy * dy + dz * dz <= 9.0) {
            this.invalidateSnapshot(player);
         }
      }
   }

   private void invalidateSnapshotBlocks(World world, List<Block> blocks) {
      if (world == null || blocks.isEmpty()) {
         return;
      }

      if (blocks.size() <= 16) {
         for (Block block : blocks) {
            this.invalidateSnapshotBlock(block);
         }

         return;
      }

      Map<Long, List<Block>> byChunk = new HashMap<>();
      for (Block block : blocks) {
         if (block == null || block.getWorld() == null || !block.getWorld().getUID().equals(world.getUID())) {
            continue;
         }

         long key = chunkKey(block.getX() >> 4, block.getZ() >> 4);
         byChunk.computeIfAbsent(key, ignored -> new ArrayList<>()).add(block);
      }

      if (byChunk.isEmpty()) {
         return;
      }

      for (Player player : world.getPlayers()) {
         Location location = player.getLocation();
         int playerChunkX = location.getBlockX() >> 4;
         int playerChunkZ = location.getBlockZ() >> 4;
         boolean affected = false;
         for (int dx = -1; dx <= 1 && !affected; dx++) {
            for (int dz = -1; dz <= 1 && !affected; dz++) {
               List<Block> chunkBlocks = byChunk.get(chunkKey(playerChunkX + dx, playerChunkZ + dz));
               if (chunkBlocks == null) {
                  continue;
               }

               for (Block block : chunkBlocks) {
                  double bx = block.getX() + 0.5 - location.getX();
                  double by = block.getY() + 0.5 - location.getY();
                  double bz = block.getZ() + 0.5 - location.getZ();
                  if (bx * bx + by * by + bz * bz <= 9.0) {
                     affected = true;
                     break;
                  }
               }
            }
         }

         if (affected) {
            this.invalidateSnapshot(player);
         }
      }
   }

   private void invalidateSnapshot(Player player) {
      PlayerData data = this.playerDataMap.get(player.getUniqueId());
      if (data != null) {
         data.invalidateBlockSnapshot();
      }
   }

   private static long chunkKey(int x, int z) {
      return ((long)x << 32) ^ (z & 0xffffffffL);
   }

   @EventHandler
   public void onBlockPlace(BlockPlaceEvent event) {
      this.invalidateSnapshotBlock(event.getBlockPlaced());
   }

   @EventHandler
   public void onBlockBreak(BlockBreakEvent event) {
      this.invalidateSnapshotBlock(event.getBlock());
   }

   @EventHandler
   public void onBlockExplode(BlockExplodeEvent event) {
      List<Block> blocks = new ArrayList<>(event.blockList());
      if (blocks.isEmpty()) {
         this.invalidateSnapshotBlock(event.getBlock());
      } else {
         this.invalidateSnapshotBlocks(event.getBlock().getWorld(), blocks);
      }
   }

   @EventHandler
   public void onEntityExplode(EntityExplodeEvent event) {
      if (!event.blockList().isEmpty()) {
         this.invalidateSnapshotBlocks(event.getLocation().getWorld(), new ArrayList<>(event.blockList()));
      } else if (event.getLocation().getWorld() != null) {
         this.invalidateSnapshotNear(event.getLocation());
      }
   }

   @EventHandler
   public void onEntityChangeBlock(EntityChangeBlockEvent event) {
      this.invalidateSnapshotBlock(event.getBlock());
   }

   @EventHandler
   public void onPistonExtend(BlockPistonExtendEvent event) {
      this.invalidatePiston(event.getBlock(), event.getBlocks(), event.getDirection());
   }

   @EventHandler
   public void onPistonRetract(BlockPistonRetractEvent event) {
      this.invalidatePiston(event.getBlock(), event.getBlocks(), event.getDirection());
   }

   private void invalidatePiston(Block piston, Iterable<Block> moved, BlockFace direction) {
      if (piston == null || piston.getWorld() == null) {
         return;
      }

      List<Block> blocks = new ArrayList<>();
      blocks.add(piston);
      for (Block block : moved) {
         blocks.add(block);
         blocks.add(block.getRelative(direction));
      }

      this.invalidateSnapshotBlocks(piston.getWorld(), blocks);
   }

   @EventHandler
   public void onBlockFromTo(BlockFromToEvent event) {
      this.invalidateSnapshotBlock(event.getToBlock());
   }

   @EventHandler
   public void onBlockSpread(BlockSpreadEvent event) {
      this.invalidateSnapshotBlock(event.getBlock());
   }

   @EventHandler
   public void onBlockGrow(BlockGrowEvent event) {
      this.invalidateSnapshotBlock(event.getBlock());
   }

   @EventHandler
   public void onBlockForm(BlockFormEvent event) {
      this.invalidateSnapshotBlock(event.getBlock());
   }

   @EventHandler
   public void onBlockFade(BlockFadeEvent event) {
      this.invalidateSnapshotBlock(event.getBlock());
   }

   @EventHandler
   public void onBucketEmpty(PlayerBucketEmptyEvent event) {
      this.invalidateSnapshotBlock(event.getBlock());
   }

   @EventHandler
   public void onBucketFill(PlayerBucketFillEvent event) {
      this.invalidateSnapshotBlock(event.getBlock());
   }

   @EventHandler
   public void onStructureGrow(StructureGrowEvent event) {
      List<Block> blocks = new ArrayList<>();
      for (BlockState state : event.getBlocks()) {
         blocks.add(state.getBlock());
      }

      this.invalidateSnapshotBlocks(event.getWorld(), blocks);
   }

   private boolean canAutoTrainLegit() {
      var learning = this.plugin.getLearningEngine();
      if (learning != null) {
         return LearningBalance.shouldAutoTrainLegit(learning.legitSessions(), learning.cheatSessions());
      }

      var combat = this.plugin.getCombatEngine();
      return combat == null || LearningBalance.shouldAutoTrainLegit(combat.getRealLegitSamples(), combat.getRealCheatSamples());
   }

   public PlayerData get(Player player) {
      return this.playerDataMap.computeIfAbsent(player.getUniqueId(), k -> new PlayerData(player));
   }

   public PlayerData get(UUID uuid) {
      return this.playerDataMap.get(uuid);
   }

   public Collection<PlayerData> getAll() {
      return this.playerDataMap.values();
   }

   public void saveAll() {
      this.plugin.getLogger().info("Saved data for " + this.playerDataMap.size() + " players.");
   }
}
