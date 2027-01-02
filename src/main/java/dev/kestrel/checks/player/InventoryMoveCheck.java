package dev.kestrel.checks.player;

import dev.kestrel.KestrelAC;
import dev.kestrel.checks.BaseCheck;
import dev.kestrel.data.PlayerData;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;

public class InventoryMoveCheck extends BaseCheck implements Listener {
   public InventoryMoveCheck(KestrelAC plugin) {
      super(plugin, "InventoryMove", "Player");
      plugin.getServer().getPluginManager().registerEvents(this, plugin);
   }

   @EventHandler
   public void onOpen(InventoryOpenEvent event) {
      if (event.getPlayer() instanceof Player player) {
         PlayerData data = this.plugin.getPlayerDataManager().get(player.getUniqueId());
         if (data != null) {
            data.setInventoryOpen(true);
            data.setInventoryMoveStreak(0);
         }
      }
   }

   @EventHandler
   public void onClose(InventoryCloseEvent event) {
      if (event.getPlayer() instanceof Player player) {
         PlayerData data = this.plugin.getPlayerDataManager().get(player.getUniqueId());
         if (data != null) {
            data.setInventoryOpen(false);
            data.setInventoryMoveStreak(0);
         }
      }
   }

   public void check(Player player, PlayerData data) {
      if (this.isEnabled("inventorymove")) {
         double speed = data.getHorizontalSpeed();
         double minSpeed = this.plugin.getKestrelConfig().getInventoryMoveMinSpeed();
         if (speed <= minSpeed) {
            data.setInventoryMoveStreak(0);
            return;
         }

         int streak = data.getInventoryMoveStreak() + 1;
         data.setInventoryMoveStreak(streak);
         if (streak >= this.plugin.getKestrelConfig().getInventoryMoveSustainedTicks()) {
            this.flag(player, data, String.format("speed=%.2f sustained %d ticks with inventory open", speed, streak), 3);
         }
      }
   }
}
