package dev.kestrel.packet;

import dev.kestrel.KestrelAC;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerAnimationEvent;

public class SwingTracker implements Listener {
   private final KestrelAC plugin;

   public SwingTracker(KestrelAC plugin) {
      this.plugin = plugin;
   }

   @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
   public void onSwing(PlayerAnimationEvent event) {
      Player player = event.getPlayer();
      if (player.isOnline()) {
         dev.kestrel.data.PlayerData data = this.plugin.getPlayerDataManager().get(player.getUniqueId());
         if (data != null) {
            data.registerClick();
         }
      }
   }
}