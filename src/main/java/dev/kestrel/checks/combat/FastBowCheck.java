package dev.kestrel.checks.combat;

import dev.kestrel.KestrelAC;
import dev.kestrel.checks.BaseCheck;
import dev.kestrel.data.PlayerData;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityShootBowEvent;

public class FastBowCheck extends BaseCheck implements Listener {
   public FastBowCheck(KestrelAC plugin) {
      super(plugin, "FastBow", "Combat");
      plugin.getServer().getPluginManager().registerEvents(this, plugin);
   }

   @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
   public void onShoot(EntityShootBowEvent event) {
      if (this.isEnabled("fastbow")) {
         if (event.getEntity() instanceof Player player) {
            PlayerData data = this.plugin.getPlayerDataManager().get(player.getUniqueId());
            if (data == null) {
               return;
            }

            long drawTick = data.getBowDrawTick();
            long now = this.plugin.getServer().getCurrentTick();
            long minTicks = this.plugin.getKestrelConfig().getInt("anticheat.checks.fastbow.min-draw-ticks", 10);
            if (drawTick > 0L && now - drawTick < minTicks) {
               this.flag(player, data, String.format("drawTime=%dtick (min=%d)", now - drawTick, minTicks), 3);
            }
         }
      }
   }
}
