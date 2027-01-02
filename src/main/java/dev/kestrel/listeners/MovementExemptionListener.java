package dev.kestrel.listeners;

import dev.kestrel.KestrelAC;
import dev.kestrel.data.PlayerData;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerVelocityEvent;

public final class MovementExemptionListener implements Listener {
   private final KestrelAC plugin;

   public MovementExemptionListener(KestrelAC plugin) {
      this.plugin = plugin;
   }

   @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
   public void onTeleport(PlayerTeleportEvent event) {
      this.markTeleport(event.getPlayer());
   }

   @EventHandler(priority = EventPriority.MONITOR)
   public void onRespawn(PlayerRespawnEvent event) {
      this.markTeleport(event.getPlayer());
   }

   @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
   public void onDamage(EntityDamageEvent event) {
      if (event.getEntity() instanceof Player player && event.getCause() != EntityDamageEvent.DamageCause.FALL) {
         PlayerData data = this.plugin.getPlayerDataManager().get(player.getUniqueId());
         if (data != null) {
            data.markVelocity();
            if (player.isGliding()) {
               data.markElytraBoost(System.currentTimeMillis());
            }
         }
      }
   }

   @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
   public void onVelocity(PlayerVelocityEvent event) {
      if (event.getPlayer() != null) {
         PlayerData data = this.plugin.getPlayerDataManager().get(event.getPlayer().getUniqueId());
         if (data != null) {
            data.markVelocity();
            if (event.getPlayer().isGliding()) {
               data.markElytraBoost(System.currentTimeMillis());
            }
         }
      }
   }

   private void markTeleport(Player player) {
      if (player == null) {
         return;
      }

      PlayerData data = this.plugin.getPlayerDataManager().get(player.getUniqueId());
      if (data != null) {
         data.markTeleport();
      }
   }
}
