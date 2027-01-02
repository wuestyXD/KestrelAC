package dev.kestrel.checks.combat;

import com.destroystokyo.paper.event.player.PlayerArmorChangeEvent;
import dev.kestrel.KestrelAC;
import dev.kestrel.checks.ArmorChangeWindow;
import dev.kestrel.checks.BaseCheck;
import dev.kestrel.data.PlayerData;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

public class AutoArmorCheck extends BaseCheck implements Listener {
   private final Map<UUID, ArmorChangeWindow> windows = new ConcurrentHashMap<>();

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
      if (player.hasPermission("kestrel.bypass") || player.getGameMode() == org.bukkit.GameMode.CREATIVE || player.getGameMode() == org.bukkit.GameMode.SPECTATOR) {
         return;
      }

      PlayerData data = this.plugin.getPlayerDataManager().get(player.getUniqueId());
      if (data == null || data.isWhitelisted() || this.isLagging(data)) {
         return;
      }

      long currentTick = this.plugin.getServer().getCurrentTick();
      int minTicks = Math.max(1, this.plugin.getKestrelConfig().getInt("anticheat.checks.autoarmor.min-equip-ticks", 2));
      int windowTicks = Math.max(1, this.plugin.getKestrelConfig().getInt("anticheat.checks.autoarmor.window-ticks", 4));
      int requiredChanges = Math.max(2, this.plugin.getKestrelConfig().getInt("anticheat.checks.autoarmor.required-changes", 3));
      ArmorChangeWindow window = this.windows.computeIfAbsent(player.getUniqueId(), key -> new ArmorChangeWindow());
      boolean tooFast = window.tooFast(currentTick, minTicks);
      int changes = window.record(currentTick, windowTicks);
      if (tooFast) {
         this.flag(player, data, String.format("equip=0tick (min=%d)", minTicks), 3);
         window.clear();
      } else if (changes >= requiredChanges) {
         this.flag(player, data, String.format("armorChanges=%d in %d ticks", changes, windowTicks), 3);
         window.clear();
      }
   }

   @EventHandler
   public void onQuit(PlayerQuitEvent event) {
      this.windows.remove(event.getPlayer().getUniqueId());
   }
}
