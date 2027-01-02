package dev.kestrel.checks.player;

import dev.kestrel.KestrelAC;
import dev.kestrel.checks.BaseCheck;
import dev.kestrel.checks.CheckRules;
import dev.kestrel.data.PlayerData;
import dev.kestrel.utils.PotionEffects;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.GameMode;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityRegainHealthEvent;
import org.bukkit.event.player.PlayerQuitEvent;

public final class RegenCheck extends BaseCheck implements Listener {
   private final Map<UUID, Long> lastRegenTime = new ConcurrentHashMap<>();
   private final Map<UUID, Long> lastMagicRegenTime = new ConcurrentHashMap<>();

   public RegenCheck(KestrelAC plugin) {
      super(plugin, "Regen", "Player");
      plugin.getServer().getPluginManager().registerEvents(this, plugin);
   }

   @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
   public void onRegain(EntityRegainHealthEvent event) {
      if (!this.isEnabled("regen")) {
         return;
      }

      Entity entity = event.getEntity();
      if (!(entity instanceof Player player)) {
         return;
      }

      if (player.getGameMode() == GameMode.CREATIVE || player.getGameMode() == GameMode.SPECTATOR) {
         return;
      }

      if (player.hasPermission("kestrel.bypass")) {
         return;
      }

      PlayerData data = this.plugin.getPlayerDataManager().get(player.getUniqueId());
      if (data == null || data.isWhitelisted() || this.isLagging(data)) {
         return;
      }

      EntityRegainHealthEvent.RegainReason reason = event.getRegainReason();
      boolean magic = reason == EntityRegainHealthEvent.RegainReason.MAGIC
         || reason == EntityRegainHealthEvent.RegainReason.MAGIC_REGEN;
      boolean natural = reason == EntityRegainHealthEvent.RegainReason.REGEN
         || reason == EntityRegainHealthEvent.RegainReason.SATIATED;
      if (!magic && !natural) {
         return;
      }

      long now = System.currentTimeMillis();
      Map<UUID, Long> times = magic ? this.lastMagicRegenTime : this.lastRegenTime;
      Long previous = times.get(player.getUniqueId());
      times.put(player.getUniqueId(), now);
      long interval = previous == null ? Long.MAX_VALUE : now - previous;
      double amount = event.getAmount();

      boolean suspicious = false;
      String detail;
      if (magic) {
         double maxMagic = this.plugin.getKestrelConfig().getDouble("anticheat.checks.regen.max-magic-amount", 9.0);
         long minMagicInterval = this.plugin.getKestrelConfig().getLong("anticheat.checks.regen.min-magic-interval-ms", 350L);
         int regenerationAmplifier = -1;
         if (PotionEffects.REGENERATION != null) {
            var regeneration = player.getPotionEffect(PotionEffects.REGENERATION);
            if (regeneration != null) {
               regenerationAmplifier = regeneration.getAmplifier();
            }
         }

         minMagicInterval = CheckRules.regenMinIntervalMs(minMagicInterval, regenerationAmplifier);

         suspicious = amount > maxMagic || (interval < minMagicInterval && amount > 0.0);
         detail = String.format(Locale.ROOT, "magic amount=%.2f interval=%dms", amount, interval);
      } else {
         double maxNatural = this.plugin.getKestrelConfig().getDouble("anticheat.checks.regen.max-natural-amount", 2.0);
         long minNaturalInterval = this.plugin.getKestrelConfig().getLong("anticheat.checks.regen.min-natural-interval-ms", 350L);
         suspicious = amount > maxNatural || (interval < minNaturalInterval && amount > 0.0);
         detail = String.format(Locale.ROOT, "natural amount=%.2f interval=%dms", amount, interval);
      }

      if (suspicious) {
         this.flag(player, data, detail, 2);
      }
   }

   @EventHandler
   public void onQuit(PlayerQuitEvent event) {
      UUID uuid = event.getPlayer().getUniqueId();
      this.lastRegenTime.remove(uuid);
      this.lastMagicRegenTime.remove(uuid);
   }
}