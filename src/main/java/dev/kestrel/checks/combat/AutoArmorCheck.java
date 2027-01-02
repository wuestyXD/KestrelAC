package dev.kestrel.checks.combat;

import com.destroystokyo.paper.event.player.PlayerArmorChangeEvent;
import dev.kestrel.KestrelAC;
import dev.kestrel.checks.BaseCheck;
import dev.kestrel.data.PlayerData;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

public class AutoArmorCheck extends BaseCheck implements Listener {
   public AutoArmorCheck(KestrelAC plugin) {
      super(plugin, "AutoArmor", "Combat");
      plugin.getServer().getPluginManager().registerEvents(this, plugin);
   }

   @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
   public void onArmorChange(PlayerArmorChangeEvent event) {
      if (!this.isEnabled("autoarmor")) {
         return;
      }

      Player player = event.getPlayer();
      if (player.hasPermission("kestrel.bypass")) {
         return;
      }

      PlayerData data = this.plugin.getPlayerDataManager().get(player.getUniqueId());
      if (data == null || data.isWhitelisted() || this.isLagging(data)) {
         return;
      }

      long currentTick = this.plugin.getServer().getCurrentTick();
      long lastEquip = data.getLastArmorEquipTick();
      int minTicks = Math.max(1, this.plugin.getKestrelConfig().getInt("anticheat.checks.autoarmor.min-equip-ticks", 1));
      if (lastEquip > 0L && currentTick - lastEquip < minTicks) {
         this.flag(player, data, String.format("equip=%dtick (min=%d)", currentTick - lastEquip, minTicks), 3);
      }

      data.setLastArmorEquipTick(currentTick);
   }
}
