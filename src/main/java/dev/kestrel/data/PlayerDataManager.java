package dev.kestrel.data;

import dev.kestrel.KestrelAC;
import dev.kestrel.ml.LearningBalance;
import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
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
         this.plugin.getServer().getScheduler().runTaskAsynchronously(this.plugin, () -> {
               this.plugin.getCombatEngine().trainOnCheat(data);
               if (this.plugin.getLearningEngine() != null) {
                  this.plugin.getLearningEngine().learn(data, true);
               }
            });
      } else if (data.isMarkedLegit()) {
         this.plugin.getServer().getScheduler().runTaskAsynchronously(this.plugin, () -> {
               this.plugin.getCombatEngine().trainOnLegit(data);
               if (this.plugin.getLearningEngine() != null) {
                  this.plugin.getLearningEngine().learn(data, false);
               }
            });
      } else if (
         this.plugin.getKestrelConfig().isAutoTrainLegit()
            && this.plugin.getKestrelConfig().isLearnFromMistakes()
            && (this.plugin.getLearningEngine() == null
               || LearningBalance.shouldAutoTrainLegit(
                  this.plugin.getLearningEngine().legitSessions(), this.plugin.getLearningEngine().cheatSessions()
               ))
            && !data.isFlagged()
            && data.getTotalViolations() <= 2
            && System.currentTimeMillis() - data.getJoinTime() >= 120000L
      ) {
         this.plugin.getServer().getScheduler().runTaskAsynchronously(this.plugin, () -> {
               this.plugin.getCombatEngine().trainOnLegit(data);
               if (this.plugin.getLearningEngine() != null) {
                  this.plugin.getLearningEngine().learn(data, false);
               }
            });
      }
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
