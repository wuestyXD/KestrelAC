package dev.kestrel.checks.movement;

import dev.kestrel.KestrelAC;
import dev.kestrel.checks.BaseCheck;
import dev.kestrel.data.PlayerData;
import dev.kestrel.prediction.TimerTracker;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

public class TimerCheck extends BaseCheck implements Listener {
   private final Map<UUID, TimerTracker> trackers = new ConcurrentHashMap<>();

   public TimerCheck(KestrelAC plugin) {
      super(plugin, "Timer", "Movement");
      plugin.getServer().getPluginManager().registerEvents(this, plugin);
   }

   public void check(Player player, PlayerData data, Location to, boolean onGround, long packetIntervalMs) {
      if (!this.isEnabled("timer")) {
         return;
      }

      UUID uuid = player.getUniqueId();
      if (player.getGameMode() == GameMode.CREATIVE || player.getGameMode() == GameMode.SPECTATOR) {
         this.trackers.remove(uuid);
         return;
      }

      if (player.isFlying()
         || player.isGliding()
         || player.isInsideVehicle()
         || player.isClimbing()
         || player.isInWater()
         || player.isInLava()) {
         this.trackers.remove(uuid);
         return;
      }

      long now = System.currentTimeMillis();
      if (data.isTeleportGrace(now, this.plugin.getKestrelConfig().getTeleportGraceMs())
         || data.isVelocityGrace(now, this.plugin.getKestrelConfig().getVelocityGraceMs())) {
         this.trackers.remove(uuid);
         return;
      }

      long graceMs = this.plugin.getKestrelConfig().getLong("anticheat.checks.timer.join-grace-ms", 8000L);
      if (now - data.getJoinTime() < graceMs || packetIntervalMs < 0L) {
         return;
      }

      int windowSize = Math.max(5, this.plugin.getKestrelConfig().getInt("anticheat.checks.timer.window-size", 20));
      TimerTracker tracker = this.trackers.computeIfAbsent(uuid, key -> new TimerTracker(windowSize));
      double maxDev = this.plugin.getKestrelConfig().getTimerMaxDeviation();
      int requiredStreak = Math.max(1, this.plugin.getKestrelConfig().getInt("anticheat.checks.timer.required-streak", 10));
      long cooldownMs = this.plugin.getKestrelConfig().getLong("anticheat.checks.timer.flag-cooldown-ms", 1000L);
      TimerTracker.Result result = tracker.add(packetIntervalMs, now, maxDev, requiredStreak, cooldownMs);
      if (result != null && result.violation()) {
         this.flag(
            player,
            data,
            String.format("avgInterval=%.2fms deviation=%.3f max=%.3f", result.averageMs(), result.deviation(), maxDev),
            8
         );
      }
   }

   @EventHandler
   public void onQuit(PlayerQuitEvent event) {
      this.trackers.remove(event.getPlayer().getUniqueId());
   }
}
