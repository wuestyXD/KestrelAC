package dev.kestrel.data;

import dev.kestrel.KestrelAC;
import dev.kestrel.ml.CombatEngine;
import dev.kestrel.ml.LearningBalance;
import dev.kestrel.ml.LearningEngine;
import dev.kestrel.ml.SessionFeatures;
import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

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

   private void invalidateSnapshotNear(Location location, double radius) {
      if (location == null || location.getWorld() == null) {
         return;
      }

      double radiusSq = radius * radius;
      World world = location.getWorld();
      for (Player player : world.getPlayers()) {
         if (player.getLocation().distanceSquared(location) <= radiusSq) {
            PlayerData data = this.playerDataMap.get(player.getUniqueId());
            if (data != null) {
               data.invalidateBlockSnapshot();
            }
         }
      }
   }

   private void invalidateSnapshotsForBlocks(Iterable<Block> blocks) {
      for (Block block : blocks) {
         this.invalidateSnapshotNear(block.getLocation(), 3.0);
      }
   }

   @EventHandler
   public void onBlockPlace(BlockPlaceEvent event) {
      this.invalidateSnapshotNear(event.getBlockPlaced().getLocation(), 3.0);
   }

   @EventHandler
   public void onBlockBreak(BlockBreakEvent event) {
      this.invalidateSnapshotNear(event.getBlock().getLocation(), 3.0);
   }

   @EventHandler
   public void onBlockExplode(BlockExplodeEvent event) {
      this.invalidateSnapshotsForBlocks(event.blockList());
   }

   @EventHandler
   public void onEntityExplode(EntityExplodeEvent event) {
      this.invalidateSnapshotsForBlocks(event.blockList());
   }

   @EventHandler
   public void onEntityChangeBlock(EntityChangeBlockEvent event) {
      this.invalidateSnapshotNear(event.getBlock().getLocation(), 3.0);
   }

   @EventHandler
   public void onPistonExtend(BlockPistonExtendEvent event) {
      this.invalidateSnapshotsForBlocks(event.getBlocks());
   }

   @EventHandler
   public void onPistonRetract(BlockPistonRetractEvent event) {
      this.invalidateSnapshotsForBlocks(event.getBlocks());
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
