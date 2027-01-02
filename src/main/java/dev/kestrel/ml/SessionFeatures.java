package dev.kestrel.ml;

import dev.kestrel.data.PlayerData;
import java.util.UUID;

public final class SessionFeatures {
   public static final int FEATURE_COUNT = 16;
   public static final String[] FEATURE_NAMES = new String[]{
      "cps",
      "cps_variance",
      "attack_angle",
      "reach",
      "multi_target",
      "horizontal_speed_avg",
      "horizontal_speed_max",
      "vertical_speed_avg",
      "vertical_speed_abs_max",
      "yaw_delta_avg",
      "pitch_delta_avg",
      "timer_deviation_avg",
      "fall_damage_ratio",
      "scaffold_ratio",
      "ping",
      "violation_ratio"
   };
   public static final double MAX_CPS = 30.0;
   public static final double MAX_REACH = 6.0;
   public static final double MAX_HORIZONTAL_SPEED = 16.0;
   public static final double MAX_VERTICAL_SPEED = 8.0;
   public static final double MAX_YAW_DELTA = 180.0;
   public static final double MAX_PITCH_DELTA = 90.0;
   public static final double MAX_TIMER_DEVIATION = 1.0;
   public static final double MAX_PING = 300.0;
   public static final double MAX_VIOLATIONS_PER_MINUTE = 20.0;

   private SessionFeatures() {
   }

   public static double[] extract(PlayerData data) {
      synchronized (data) {
         return extractLocked(data);
      }
   }

   private static double[] extractLocked(PlayerData data) {
      double minutes = data.getSessionMinutes();
      double combatRate = (data.getViolations("KillAura") + data.getViolations("Reach") + data.getViolations("AutoArmor") + data.getViolations("FastBow") + data.getViolations("AntiKnockback")) / (minutes * MAX_VIOLATIONS_PER_MINUTE);
      double movementRate = (data.getViolations("Flight") + data.getViolations("Speed") + data.getViolations("Jesus") + data.getViolations("Spider") + data.getViolations("NoFall") + data.getViolations("Phase") + data.getViolations("Timer")) / (minutes * MAX_VIOLATIONS_PER_MINUTE);
      double playerRate = (data.getViolations("FastPlace") + data.getViolations("FastBreak") + data.getViolations("Scaffold") + data.getViolations("InventoryMove")) / (minutes * MAX_VIOLATIONS_PER_MINUTE);
      double placeRate = Math.min(1.0, data.getBlocksPlaced() / (minutes * 600.0));
      double breakRate = Math.min(1.0, data.getBlocksBroken() / (minutes * 800.0));
      double violence = Math.min(1.0, combatRate + movementRate + playerRate);

      return new double[] {
         Math.min(1.0, data.getAverageCps() / MAX_CPS),
         Math.min(1.0, data.getAverageCpsVariance() / 100.0),
         Math.min(1.0, data.getAverageAttackAngle() / 180.0),
         Math.min(1.0, data.getMaxReach() / MAX_REACH),
         Math.min(1.0, data.getRecentMultiTargetRatio()),
         Math.min(1.0, data.getHorizontalSpeedAverage() / 12.0),
         Math.min(1.0, data.getHorizontalSpeedMax() / MAX_HORIZONTAL_SPEED),
         Math.min(1.0, data.getVerticalSpeedAverage() / 6.0),
         Math.min(1.0, data.getVerticalSpeedAbsMax() / MAX_VERTICAL_SPEED),
         Math.min(1.0, data.getYawDeltaAverage() / 90.0),
         Math.min(1.0, data.getPitchDeltaAverage() / 45.0),
         Math.min(1.0, data.getTimerDeviationAverage() / MAX_TIMER_DEVIATION),
         Math.min(1.0, data.getFallDamageRatio()),
         Math.min(1.0, data.getScaffoldRatio()),
         Math.min(1.0, data.getAveragePing() / MAX_PING),
         Math.min(1.0, violence)
      };
   }

   public static double bytesPerSample() {
      return FEATURE_COUNT * 8.0 + 1.0;
   }
}