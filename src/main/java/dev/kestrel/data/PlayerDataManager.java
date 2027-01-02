package dev.kestrel.data;

import dev.kestrel.KestrelAC;
import dev.kestrel.ml.CombatEngine;
import dev.kestrel.ml.LearningBalance;
import dev.kestrel.ml.LearningEngine;
import dev.kestrel.ml.SessionFeatures;
import java.util.Collection;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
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

   private void invalidateSnapshotChunk(World world, int chunkX, int chunkZ) {
      if (world == null) {
         return;
      }

      for (Player player : world.getPlayers()) {
         Location location = player.getLocation();
         int playerChunkX = location.getBlockX() >> 4;
         int playerChunkZ = location.getBlockZ() >> 4;
         if (Math.abs(playerChunkX - chunkX) <= 1 && Math.abs(playerChunkZ - chunkZ) <= 1) {
            this.invalidateSnapshot(player);
         }
      }
   }

   private void invalidateSnapshotChunks(World world, Set<Long> changedChunks) {
      if (world == null || changedChunks.isEmpty()) {
         return;
      }

      for (Player player : world.getPlayers()) {
         Location location = player.getLocation();
         int playerChunkX = location.getBlockX() >> 4;
         int playerChunkZ = location.getBlockZ() >> 4;
         boolean affected = false;
         for (int dx = -1; dx <= 1 && !affected; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
               if (changedChunks.contains(chunkKey(playerChunkX + dx, playerChunkZ + dz))) {
                  affected = true;
                  break;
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

   private static void addBlockChunk(Set<Long> chunks, Block block) {
      if (block != null && block.getWorld() != null) {
         chunks.add(chunkKey(block.getX() >> 4, block.getZ() >> 4));
      }
   }

   private static long chunkKey(int x, int z) {
      return ((long)x << 32) ^ (z & 0xffffffffL);
   }

   @EventHandler
   public void onBlockPlace(BlockPlaceEvent event) {
      Block block = event.getBlockPlaced();
      this.invalidateSnapshotChunk(block.getWorld(), block.getX() >> 4, block.getZ() >> 4);
   }

   @EventHandler
   public void onBlockBreak(BlockBreakEvent event) {
      Block block = event.getBlock();
      this.invalidateSnapshotChunk(block.getWorld(), block.getX() >> 4, block.getZ() >> 4);
   }

   @EventHandler
   public void onBlockExplode(BlockExplodeEvent event) {
      Set<Long> chunks = new HashSet<>();
      for (Block block : event.blockList()) {
         addBlockChunk(chunks, block);
      }

      if (chunks.isEmpty()) {
         addBlockChunk(chunks, event.getBlock());
      }

      this.invalidateSnapshotChunks(event.getBlock().getWorld(), chunks);
   }

   @EventHandler
   public void onEntityExplode(EntityExplodeEvent event) {
      Set<Long> chunks = new HashSet<>();
      for (Block block : event.blockList()) {
         addBlockChunk(chunks, block);
      }

      World world = event.getLocation().getWorld();
      if (chunks.isEmpty() && world != null) {
         chunks.add(chunkKey(event.getLocation().getBlockX() >> 4, event.getLocation().getBlockZ() >> 4));
      }

      this.invalidateSnapshotChunks(world, chunks);
   }

   @EventHandler
   public void onEntityChangeBlock(EntityChangeBlockEvent event) {
      Block block = event.getBlock();
      this.invalidateSnapshotChunk(block.getWorld(), block.getX() >> 4, block.getZ() >> 4);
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

      Set<Long> chunks = new HashSet<>();
      addBlockChunk(chunks, piston);
      for (Block block : moved) {
         addBlockChunk(chunks, block);
         addBlockChunk(chunks, block.getRelative(direction));
      }

      this.invalidateSnapshotChunks(piston.getWorld(), chunks);
   }

   @EventHandler
   public void onBlockFromTo(BlockFromToEvent event) {
      Block target = event.getToBlock();
      this.invalidateSnapshotChunk(target.getWorld(), target.getX() >> 4, target.getZ() >> 4);
   }

   @EventHandler
   public void onBlockSpread(BlockSpreadEvent event) {
      Block block = event.getBlock();
      this.invalidateSnapshotChunk(block.getWorld(), block.getX() >> 4, block.getZ() >> 4);
   }

   @EventHandler
   public void onBlockGrow(BlockGrowEvent event) {
      Block block = event.getBlock();
      this.invalidateSnapshotChunk(block.getWorld(), block.getX() >> 4, block.getZ() >> 4);
   }

   @EventHandler
   public void onBlockForm(BlockFormEvent event) {
      Block block = event.getBlock();
      this.invalidateSnapshotChunk(block.getWorld(), block.getX() >> 4, block.getZ() >> 4);
   }

   @EventHandler
   public void onBlockFade(BlockFadeEvent event) {
      Block block = event.getBlock();
      this.invalidateSnapshotChunk(block.getWorld(), block.getX() >> 4, block.getZ() >> 4);
   }

   @EventHandler
   public void onBucketEmpty(PlayerBucketEmptyEvent event) {
      Block block = event.getBlock();
      this.invalidateSnapshotChunk(block.getWorld(), block.getX() >> 4, block.getZ() >> 4);
   }

   @EventHandler
   public void onBucketFill(PlayerBucketFillEvent event) {
      Block block = event.getBlock();
      this.invalidateSnapshotChunk(block.getWorld(), block.getX() >> 4, block.getZ() >> 4);
   }

   @EventHandler
   public void onStructureGrow(StructureGrowEvent event) {
      Set<Long> chunks = new HashSet<>();
      for (BlockState state : event.getBlocks()) {
         addBlockChunk(chunks, state.getBlock());
      }

      this.invalidateSnapshotChunks(event.getWorld(), chunks);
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
