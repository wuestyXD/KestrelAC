package dev.kestrel.checks.player;

import dev.kestrel.KestrelAC;
import dev.kestrel.checks.BaseCheck;
import dev.kestrel.data.PlayerData;
import dev.kestrel.utils.PacketValidator;
import org.bukkit.entity.Player;

public final class BadPacketsCheck extends BaseCheck {
   public BadPacketsCheck(KestrelAC plugin) {
      super(plugin, "BadPackets", "Player");
   }

   public void check(Player player, PlayerData data, double x, double y, double z, float yaw, float pitch) {
      if (!this.isEnabled("badpackets")) {
         return;
      }

      String violation = PacketValidator.movementViolation(x, y, z, yaw, pitch);
      if (violation != null) {
         this.flag(player, data, violation, 5);
      }
   }

   public void checkAttackEntityId(Player player, PlayerData data, int entityId) {
      if (!this.isEnabled("badpackets")) {
         return;
      }

      String violation = PacketValidator.entityIdViolation(entityId);
      if (violation != null) {
         this.flag(player, data, violation, 3);
      }
   }
}
