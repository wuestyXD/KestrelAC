package dev.kestrel.checks.player;

import dev.kestrel.KestrelAC;
import dev.kestrel.checks.BaseCheck;
import dev.kestrel.data.PlayerData;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

public class FastPlaceCheck extends BaseCheck {
   public FastPlaceCheck(KestrelAC plugin) {
      super(plugin, "FastPlace", "Player");
   }

   public void checkPlace(Player player, PlayerData data, int blockX, int blockY, int blockZ) {
      if (!this.isEnabled("fastplace") || this.isLagging(data) || blockX == Integer.MIN_VALUE) {
         return;
      }

      Material clicked = player.getWorld().getBlockAt(blockX, blockY, blockZ).getType();
      if (!player.isSneaking() && clicked.isInteractable()) {
         return;
      }

      if (!isBlockItem(player.getInventory().getItemInMainHand()) && !isBlockItem(player.getInventory().getItemInOffHand())) {
         return;
      }

      int maxPerSec = this.plugin.getKestrelConfig().getInt("anticheat.checks.fastplace.max-place-per-second", 16);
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

   private static boolean isBlockItem(ItemStack item) {
      return item != null && item.getType() != Material.AIR && item.getType().isBlock();
   }
}
