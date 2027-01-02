package dev.kestrel.example;

import dev.kestrel.api.ExtensionCheck;
import dev.kestrel.data.PlayerData;
import java.util.ArrayDeque;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

/**
 * Demo check: flags when a player sends more than max-cps attacks inside one second.
 * Config keys (optional):
 *   checks.exampleclickburst.enabled: true
 *   checks.exampleclickburst.flag-threshold: 15
 *   checks.exampleclickburst.max-cps: 22
 */
public final class ExampleClickBurstCheck extends ExtensionCheck implements Listener {
   private final Map<UUID, ArrayDeque<Long>> attacks = new ConcurrentHashMap<>();
   private final Map<UUID, Long> lastFlagMs = new ConcurrentHashMap<>();

   @Override
   public String name() {
      return "ExampleClickBurst";
   }

   @Override
   public String type() {
      return "Combat";
   }

   @Override
   public void onAttack(Player player, PlayerData data, int entityId) {
      long now = System.currentTimeMillis();
      ArrayDeque<Long> times = this.attacks.computeIfAbsent(player.getUniqueId(), key -> new ArrayDeque<>());
      int count;
      synchronized (times) {
         times.addLast(now);
         while (!times.isEmpty() && now - times.peekFirst() > 1000L) {
            times.removeFirst();
         }
         count = times.size();
      }

      int maxCps = this.getPlugin().getKestrelConfig().getInt("checks.exampleclickburst.max-cps", 22);
      long last = this.lastFlagMs.getOrDefault(player.getUniqueId(), 0L);
      if (count >= maxCps && now - last >= 1000L) {
         this.lastFlagMs.put(player.getUniqueId(), now);
         this.flag(player, data, "cps=" + count + " (example module)", 1);
      }
   }

   @EventHandler
   public void onQuit(PlayerQuitEvent event) {
      UUID uuid = event.getPlayer().getUniqueId();
      this.attacks.remove(uuid);
      this.lastFlagMs.remove(uuid);
   }
}
