package dev.kestrel.checks.player;

import dev.kestrel.KestrelAC;
import dev.kestrel.checks.BaseCheck;
import dev.kestrel.data.PlayerData;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;

public class FastBreakCheck extends BaseCheck implements Listener {
   public FastBreakCheck(KestrelAC plugin) {
      super(plugin, "FastBreak", "Player");
      plugin.getServer().getPluginManager().registerEvents(this, plugin);
   }

   @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
   public void onBlockBreak(BlockBreakEvent event) {
      if (!this.isEnabled("fastbreak")) {
         return;
      }

      Player player = event.getPlayer();
      if (player.hasPermission("kestrel.bypass")
         || player.getGameMode() == org.bukkit.GameMode.CREATIVE
         || player.getGameMode() == org.bukkit.GameMode.SPECTATOR) {
         return;
      }

      PlayerData data = this.plugin.getPlayerDataManager().get(player.getUniqueId());
      if (data == null || data.isWhitelisted() || this.isLagging(data)) {
         return;
      }

      data.registerBlockBreak();
      int maxPerSec = this.plugin.getKestrelConfig().getInt("anticheat.checks.fastbreak.max-break-per-second", 20);
      long now = System.currentTimeMillis();
      if (now - data.getBreakSecondStart() > 1000L) {
         data.setBreakSecondStart(now);
         data.setBreaksThisSecond(0);
      }

      data.setBreaksThisSecond(data.getBreaksThisSecond() + 1);
      if (data.getBreaksThisSecond() > maxPerSec) {
         this.flag(player, data, String.format("breaks/s=%d (max=%d)", data.getBreaksThisSecond(), maxPerSec), 2);
      }
   }
}
