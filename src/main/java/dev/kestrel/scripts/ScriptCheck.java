package dev.kestrel.scripts;

import dev.kestrel.KestrelAC;
import dev.kestrel.checks.BaseCheck;
import dev.kestrel.data.PlayerData;
import org.bukkit.entity.Player;

public final class ScriptCheck extends BaseCheck {
   private final double scriptThreshold;

   public ScriptCheck(KestrelAC plugin, ScriptCheckDefinition definition) {
      super(plugin, definition.name, definition.type);
      this.scriptThreshold = definition.threshold;
   }

   public void report(Player player, PlayerData data, String detail, int weight) {
      this.flag(player, data, detail, weight);
   }

   @Override
   protected double getCheckThreshold() {
      if (this.plugin.getKestrelConfig().hasCheckFlagThreshold(this.checkName)) {
         return super.getCheckThreshold();
      }

      return Double.isFinite(this.scriptThreshold) && this.scriptThreshold > 0.0 ? this.scriptThreshold : super.getCheckThreshold();
   }
}
