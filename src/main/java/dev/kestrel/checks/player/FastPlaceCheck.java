package dev.kestrel.checks.player;

import dev.kestrel.KestrelAC;
import dev.kestrel.checks.BaseCheck;
import dev.kestrel.data.PlayerData;
import org.bukkit.GameMode;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockPlaceEvent;

public class FastPlaceCheck extends BaseCheck implements Listener {
   public FastPlaceCheck(KestrelAC plugin) {
      super(plugin, "FastPlace", "Player");
      plugin.getServer().getPluginManager().registerEvents(this, plugin);
   }

   @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
   public void onBlockPlace(BlockPlaceEvent event) {
      if (!this.isEnabled("fastplace")) {
         return;
      }

      Player player = event.getPlayer();
      if (player.hasPermission("kestrel.bypass")
         || player.getGameMode() == GameMode.CREATIVE
         || player.getGameMode() == GameMode.SPECTATOR) {
         return;
      }

      PlayerData data = this.plugin.getPlayerDataManager().get(player.getUniqueId());
      if (data == null || data.isWhitelisted() || this.isLagging(data)) {
         return;
      }

      int maxPerSec = this.plugin.getKestrelConfig().getInt("anticheat.checks.fastplace.max-place-per-second", 20);
      long now = System.currentTimeMillis();
      if (now - data.getPlaceSecondStart() > 1000L) {
         data.setPlaceSecondStart(now);
         data.setPlacesThisSecond(0);
      }

      data.setPlacesThisSecond(data.getPlacesThisSecond() + 1);
      if (data.getPlacesThisSecond() > maxPerSec) {
         this.flag(player, data, String.format("places/s=%d (max=%d)", data.getPlacesThisSecond(), maxPerSec), 2);
      }

      data.setLastPlaceTick(this.plugin.getServer().getCurrentTick());
   }
}
