package dev.kestrel.checks.player;

import dev.kestrel.KestrelAC;
import dev.kestrel.checks.BaseCheck;
import dev.kestrel.checks.CheckRules;
import org.bukkit.util.Vector;
import dev.kestrel.data.PlayerData;
import org.bukkit.Location;
import org.bukkit.entity.Player;

public class ScaffoldCheck extends BaseCheck {
   private static final int MIN_WINDOW = 10;
   private static final double MOVING_SPEED = 3.0;
   private static final double UNDER_FEET_RADIUS_SQ = 1.0;

   public ScaffoldCheck(KestrelAC plugin) {
      super(plugin, "Scaffold", "Player");
   }

   private double angleToClickedBlock(Location location, Player player, int blockX, int blockY, int blockZ) {
      double eyeX = location.getX();
      double eyeY = location.getY() + player.getEyeHeight();
      double eyeZ = location.getZ();
      double tx = Math.max(blockX, Math.min(blockX + 1.0, eyeX));
      double ty = Math.max(blockY, Math.min(blockY + 1.0, eyeY));
      double tz = Math.max(blockZ, Math.min(blockZ + 1.0, eyeZ));
      Vector toBlock = new Vector(tx - eyeX, ty - eyeY, tz - eyeZ);
      if (toBlock.lengthSquared() < 1.0E-8) {
         return 0.0;
      }

      Vector look = location.getDirection();
      if (look.lengthSquared() < 1.0E-8) {
         return 0.0;
      }

      double dot = Math.max(-1.0, Math.min(1.0, look.normalize().dot(toBlock.normalize())));
      return Math.toDegrees(Math.acos(dot));
   }

   public void checkPlace(Player player, PlayerData data, int blockX, int blockY, int blockZ, String face) {
      if (!this.isEnabled("scaffold")) {
         return;
      }

      if (this.isLagging(data) || player.isFlying() || player.isGliding() || player.isInsideVehicle()) {
         return;
      }

      boolean suspicious = false;
      if (blockX != Integer.MIN_VALUE && face != null) {
         int dx = 0;
         int dy = 0;
         int dz = 0;
         switch (face.toUpperCase(java.util.Locale.ROOT)) {
            case "DOWN" -> dy = -1;
            case "UP" -> dy = 1;
            case "NORTH" -> dz = -1;
            case "SOUTH" -> dz = 1;
            case "WEST" -> dx = -1;
            case "EAST" -> dx = 1;
            default -> {
            }
         }

         int placedX = blockX + dx;
         int placedY = blockY + dy;
         int placedZ = blockZ + dz;
         Location location = data.getLastLocation() != null ? data.getLastLocation() : player.getLocation();
         double feetY = location.getY();
         boolean underFeet = placedY < feetY - 0.1 && placedY >= feetY - 2.1;
         double centerX = placedX + 0.5;
         double centerZ = placedZ + 0.5;
         double hx = centerX - location.getX();
         double hz = centerZ - location.getZ();
         boolean close = hx * hx + hz * hz <= UNDER_FEET_RADIUS_SQ;
         boolean movingFast = data.getHorizontalSpeed() > MOVING_SPEED;
         double angleToClicked = this.angleToClickedBlock(location, player, blockX, blockY, blockZ);
         suspicious = CheckRules.isScaffoldSuspicious(
            underFeet, close, movingFast, angleToClicked, this.plugin.getKestrelConfig().getScaffoldMaxAngle()
         );
      }

      data.registerBlockPlace(suspicious);
      data.trimScaffoldWindow(this.plugin.getKestrelConfig().getScaffoldWindowPlacements());
      if (data.getScaffoldWindowSize() >= MIN_WINDOW && data.getScaffoldRatio() > this.plugin.getKestrelConfig().getMinScaffoldRatio()) {
         this.flag(player, data, String.format("scaffoldRatio=%.0f%%", data.getScaffoldRatio() * 100.0), 3);
      }
   }
}
