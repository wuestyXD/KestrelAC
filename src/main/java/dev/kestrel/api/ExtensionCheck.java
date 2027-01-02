package dev.kestrel.api;

import dev.kestrel.KestrelAC;
import dev.kestrel.checks.BaseCheck;
import dev.kestrel.data.PlayerData;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;

/**
 * Base class for external Java checks loaded from plugins/KestrelAC/modules. Providers are
 * discovered through ServiceLoader (META-INF/services/dev.kestrel.api.ExtensionCheck).
 */
public abstract class ExtensionCheck {
   private KestrelAC plugin;
   private String boundName;

   public abstract String name();

   public String type() {
      return "Extension";
   }

   public void onLoad() {
   }

   public void onUnload() {
   }

   public final void bind(KestrelAC plugin) {
      this.plugin = plugin;
      this.boundName = this.name();
      if (this instanceof Listener listener) {
         Bukkit.getPluginManager().registerEvents(listener, plugin);
      }

      this.onLoad();
   }

   public final void unbind() {
      try {
         this.onUnload();
      } finally {
         if (this instanceof Listener listener) {
            HandlerList.unregisterAll(listener);
         }

         this.plugin = null;
      }
   }

   public final String getNameKey() {
      return this.boundName == null ? this.name() : this.boundName;
   }

   public final boolean isEnabled() {
      return this.plugin != null && this.plugin.getKestrelConfig().isCheckEnabled(this.getNameKey());
   }

   protected final KestrelAC getPlugin() {
      if (this.plugin == null) {
         throw new IllegalStateException("Extension check is not bound yet");
      }

      return this.plugin;
   }

   protected final void flag(Player player, PlayerData data, String detail, int weight) {
      if (this.plugin != null && this.isEnabled()) {
         BaseCheck.report(this.plugin, this.getNameKey(), player, data, detail, weight);
      }
   }

   public void onMove(Player player, PlayerData data, Location from, Location to, boolean onGround, long packetIntervalMs) {
   }

   public void onAttack(Player player, PlayerData data, int entityId) {
   }

   public void onBlockPlace(Player player, PlayerData data, int blockX, int blockY, int blockZ, String face) {
   }

   public void onBlockBreak(Player player, PlayerData data, String digStatus) {
   }

   public void onUseItem(Player player, PlayerData data) {
   }

   public void onInventoryClick(Player player, PlayerData data, String cursorType) {
   }

   public void onCombatEnd(Player player, PlayerData data, String reason) {
   }
}
