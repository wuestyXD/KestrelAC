package dev.kestrel.checks;

import dev.kestrel.KestrelAC;
import dev.kestrel.data.PlayerData;
import dev.kestrel.ml.LearningEngine;
import dev.kestrel.ml.ModelGateway;
import dev.kestrel.ml.PredictionResult;
import java.util.Map.Entry;
import org.bukkit.Location;
import org.bukkit.entity.Player;

public abstract class BaseCheck {
   protected final KestrelAC plugin;
   protected final String checkName;
   protected final String checkType;

   public BaseCheck(KestrelAC plugin, String checkName, String checkType) {
      this.plugin = plugin;
      this.checkName = checkName;
      this.checkType = checkType;
   }

   public static void report(KestrelAC plugin, String checkName, Player player, PlayerData data, String detail, int baseWeight) {
      new BaseCheck(plugin, checkName, "Extension") {
         void reportInternal() {
            this.flag(player, data, detail, baseWeight);
         }
      }.reportInternal();
   }

   protected void flag(Player player, PlayerData data, String detail, int baseWeight) {
      if (!player.hasPermission("kestrel.bypass")
         && !data.isWhitelisted()
         && !player.hasPermission("kestrel.exempt." + this.checkName.toLowerCase())) {
         int weight = baseWeight;
         if (this.plugin.getKestrelConfig().isScaleByPing()) {
            int ping = data.getPing();
            if (ping > 200) {
               weight = Math.max(1, weight - 1);
            }

            if (ping > this.plugin.getKestrelConfig().getMaxPing()) {
               return;
            }
         }

         data.addViolation(this.checkName, weight);
         double vl = data.getViolationLevel(this.checkName);
         if (((int)Math.floor(vl)) % 5 == 0 && data.tryStartPrediction()) {
            this.plugin.getServer().getScheduler().runTaskAsynchronously(this.plugin, () -> {
               try {
                  PredictionResult predx = this.plugin.getCombatEngine().predict(data);
                  data.setLastPrediction(predx);
               } finally {
                  data.finishPrediction();
               }
            });
         }

         if (data.isMovementDebug() && this.plugin.getKestrelConfig().isDebug()) {
            this.plugin.getLogger().info("[Flag] " + player.getName() + " | " + this.checkName + " | VL " + String.format("%.2f", vl) + " | " + detail);
         }

         this.plugin.getAlertManager().sendAlert(player, this.checkName, detail, (int)Math.floor(vl), data.getLastPrediction());
         if (!data.isFlagged()) {
            double checkThreshold = this.getCheckThreshold();
            ModelGateway modelGateway = this.plugin.getModelGateway();
            if (modelGateway != null) {
               double cheatProbability = modelGateway.predictCheatProbability(data);
               if (cheatProbability <= 0.2) {
                  checkThreshold += 2.0;
               }
            }

            boolean overCheck = vl >= checkThreshold;
            boolean overTotal = data.getTotalViolations() >= this.plugin.getKestrelConfig().getFlagThreshold();
            if (overCheck && (!this.plugin.getKestrelConfig().isRequireTotalThreshold() || overTotal)) {
               this.plugin.getCombatEngine().trainOnCheat(data);
               data.setMarkedCheat(true);
               data.setMarkedLegit(false);
               if (this.shouldPunish(data)) {
                  this.markPunished(data);
                  this.plugin.getServer().getScheduler().runTask(this.plugin, () -> this.punish(player, data));
               }
            }
         }
      }
   }

   protected double getCheckThreshold() {
      return this.plugin.getKestrelConfig().getCheckFlagThreshold(this.checkName);
   }

   private boolean shouldPunish(PlayerData data) {
      if (!this.plugin.getKestrelConfig().isSetbackPunishment()) {
         return !data.isFlagged();
      }

      long now = System.currentTimeMillis();
      long cooldown = this.plugin.getKestrelConfig().getSetbackCooldownSeconds() * 1000L;
      if (now - data.getLastSetback() < cooldown) {
         return false;
      }

      data.setLastSetback(now);
      return true;
   }

   private void markPunished(PlayerData data) {
      if (!this.plugin.getKestrelConfig().isSetbackPunishment()) {
         data.setFlagged(true);
      }
   }

   private void punish(Player player, PlayerData data) {
      if (player.isOnline()) {
         if (this.plugin.getKestrelConfig().isPunishmentEnabled()) {
            String topCheck = data.getAllViolations().entrySet().stream().max(Entry.comparingByValue()).map(Entry::getKey).orElse("Unknown");
            this.plugin
               .getLogger()
               .warning(
                  "[Kestrel] Punishing "
                     + player.getName()
                     + " | Check: "
                     + topCheck
                     + " | VL: "
                     + data.getTotalViolations()
                     + " | Kestrel: "
                     + (data.getLastPrediction() != null ? String.format("%.4f", data.getLastPrediction().getConfidence()) : "n/a")
               );
            String punishmentType = this.plugin.getKestrelConfig().getPunishmentType().toLowerCase();
            switch (punishmentType) {
               case "fancy-ban", "fancyban", "fancy" -> this.plugin.getPunishmentManager().applyPunishment(player, topCheck);
               case "command", "commands" -> this.plugin.getPunishmentManager().executeCommands(player, topCheck);
               case "setback" -> {
                  Location safe = data.getSafeLocation();
                  if (safe != null && safe.getWorld() != null) {
                     player.teleport(safe);
                  }

                  player.sendMessage(this.plugin.getKestrelConfig().getSetbackMessage());
               }
               default -> this.plugin.getLogger().warning("[Punishment] Unknown type '" + punishmentType + "'. Use command, setback or fancy-ban.");
            }
         }
      }
   }

   protected boolean isEnabled(String key) {
      return this.plugin.getKestrelConfig().isCheckEnabled(key);
   }

   protected boolean isLagging(PlayerData data) {
      return data.getPing() > this.plugin.getKestrelConfig().getMaxPing();
   }

   public String getCheckName() {
      return this.checkName;
   }

   public String getCheckType() {
      return this.checkType;
   }
}
