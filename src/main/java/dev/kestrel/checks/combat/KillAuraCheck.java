package dev.kestrel.checks.combat;

import dev.kestrel.KestrelAC;
import dev.kestrel.checks.BaseCheck;
import dev.kestrel.data.PlayerData;
import dev.kestrel.utils.AttackReachResolver;
import dev.kestrel.utils.EntityLookup;
import dev.kestrel.utils.HitboxGeometry;
import java.util.Locale;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

public class KillAuraCheck extends BaseCheck {
   public KillAuraCheck(KestrelAC plugin) {
      super(plugin, "KillAura", "Combat");
   }

   public void checkAttack(Player player, PlayerData data, int entityId) {
      if (!this.isEnabled("killaura") || this.isLagging(data) || !player.isOnline()) {
         return;
      }

      Location clientPos = data.getLastLocation() != null ? data.getLastLocation().clone() : player.getLocation().clone();
      Entity target = EntityLookup.findByEntityId(player, entityId);

      if (target instanceof LivingEntity living && !living.isDead()) {
         BoundingBox box = living.getBoundingBox();
         AimSample aim = this.measureAim(player, data, clientPos, living, box);
         double reach = aim.reach();
         double angle = aim.angle();

         long nowMs = System.currentTimeMillis();
         // Reach itself is enforced by ReachCheck; here the value is kept for the ML feature vector.
         data.registerHit(reach, angle, target.getUniqueId());
         double maxAngle = this.plugin.getKestrelConfig().getAngleThreshold();
         if (angle > maxAngle) {
            this.flag(player, data, String.format(Locale.ROOT, "angle=%.1f° (max=%.1f°)", angle, maxAngle), 4);
         }

         if (this.plugin.getKestrelConfig().isKillAuraMultiTargetEnabled()) {
            String targetBurst = data.registerTargetBurst(
               target.getUniqueId(),
               nowMs,
               this.plugin.getKestrelConfig().getKillAuraMultiTargetCount(),
               this.plugin.getKestrelConfig().getKillAuraMultiTargetWindowMs()
            );
            if (targetBurst != null) {
               this.flag(player, data, targetBurst, 2);
            }
         }

         if (this.plugin.getKestrelConfig().isKillAuraSnapEnabled()) {
            String snapDetail = data.registerSnapAttack(
               nowMs,
               this.plugin.getKestrelConfig().getKillAuraSnapAngle(),
               this.plugin.getKestrelConfig().getKillAuraSnapWindowMs(),
               this.plugin.getKestrelConfig().getKillAuraSnapRequired(),
               this.plugin.getKestrelConfig().getKillAuraSnapResetMs()
            );
            if (snapDetail != null) {
               this.flag(player, data, snapDetail, 1);
            }
         }

         double margin = Math.max(0.0, this.plugin.getKestrelConfig().getKillAuraHitboxMargin())
            + Math.min(0.25, (double)Math.max(0, data.getPing()) / 1000.0 * 1.5);
         double rayDistance = Math.max(6.0, AttackReachResolver.resolve(player).effectiveMax() + 2.0);
         boolean hitRealBox = this.rayHitsTarget(player, clientPos, living, box, margin, rayDistance);
         int missStreak = data.registerHitboxResult(hitRealBox);
         int requiredMisses = Math.max(1, this.plugin.getKestrelConfig().getKillAuraHitboxStreak());
         if (!hitRealBox && missStreak >= requiredMisses) {
            this.flag(player, data, String.format(Locale.ROOT, "hitboxMiss streak=%d margin=%.2f", missStreak, margin), 8);
         }

         double maxCps = this.plugin.getKestrelConfig().getMaxCps("killaura");
         if (data.getCps() > maxCps) {
            this.flag(player, data, String.format(Locale.ROOT, "cps=%.1f (max=%.1f)", data.getCps(), maxCps), 2);
         }
      }
   }

   private AimSample measureAim(Player player, PlayerData data, Location clientPos, LivingEntity target, BoundingBox box) {
      double eyeX = clientPos.getX();
      double eyeY = clientPos.getY() + player.getEyeHeight();
      double eyeZ = clientPos.getZ();
      Vector look = clientPos.getDirection();
      AimSample current = sampleBox(eyeX, eyeY, eyeZ, look, box);
      double bestReach = current.reach();
      double bestAngle = current.angle();
      if (!(target instanceof Player victim)) {
         return current;
      }

      PlayerData victimData = this.plugin.getPlayerDataManager().get(victim.getUniqueId());
      if (victimData == null) {
         return current;
      }

      double halfWidth = (box.getMaxX() - box.getMinX()) * 0.5;
      double height = box.getMaxY() - box.getMinY();
      for (Location past : victimData.getPositionHistorySnapshot()) {
         if (past.getWorld() != null && clientPos.getWorld() != null && !past.getWorld().equals(clientPos.getWorld())) {
            continue;
         }

         BoundingBox pastBox = new BoundingBox(
            past.getX() - halfWidth, past.getY(), past.getZ() - halfWidth,
            past.getX() + halfWidth, past.getY() + height, past.getZ() + halfWidth
         );
         AimSample sample = sampleBox(eyeX, eyeY, eyeZ, look, pastBox);
         bestReach = Math.min(bestReach, sample.reach());
         bestAngle = Math.min(bestAngle, sample.angle());
      }

      return new AimSample(bestReach, bestAngle);
   }

   private static AimSample sampleBox(double eyeX, double eyeY, double eyeZ, Vector look, BoundingBox box) {
      double cx = HitboxGeometry.clamp(eyeX, box.getMinX(), box.getMaxX());
      double cy = HitboxGeometry.clamp(eyeY, box.getMinY(), box.getMaxY());
      double cz = HitboxGeometry.clamp(eyeZ, box.getMinZ(), box.getMaxZ());
      double dx = cx - eyeX;
      double dy = cy - eyeY;
      double dz = cz - eyeZ;
      double reach = Math.sqrt(dx * dx + dy * dy + dz * dz);
      double angle = 0.0;
      double lengthSquared = dx * dx + dy * dy + dz * dz;
      if (lengthSquared >= 1.0E-8) {
         Vector toTarget = new Vector(dx, dy, dz).normalize();
         Vector direction = look.clone();
         if (direction.lengthSquared() >= 1.0E-8) {
            direction.normalize();
            double dot = HitboxGeometry.clamp(direction.dot(toTarget), -1.0, 1.0);
            angle = Math.toDegrees(Math.acos(dot));
         }
      }

      return new AimSample(reach, angle);
   }

   private boolean rayHitsTarget(Player player, Location clientPos, LivingEntity target, BoundingBox box, double margin, double maxDistance) {
      double eyeX = clientPos.getX();
      double eyeY = clientPos.getY() + player.getEyeHeight();
      double eyeZ = clientPos.getZ();
      Vector look = clientPos.getDirection();
      if (look.lengthSquared() < 1.0E-8) {
         return false;
      }

      look.normalize();
      if (HitboxGeometry.rayIntersectsBox(
         eyeX, eyeY, eyeZ, look.getX(), look.getY(), look.getZ(), maxDistance,
         box.getMinX() - margin, box.getMinY() - margin, box.getMinZ() - margin,
         box.getMaxX() + margin, box.getMaxY() + margin, box.getMaxZ() + margin
      )) {
         return true;
      }

      if (target instanceof Player victim) {
         PlayerData victimData = this.plugin.getPlayerDataManager().get(victim.getUniqueId());
         if (victimData != null) {
            double half = (box.getMaxX() - box.getMinX()) * 0.5;
            double height = box.getMaxY() - box.getMinY();
            for (Location past : victimData.getPositionHistorySnapshot()) {
               if (past.getWorld() != null && clientPos.getWorld() != null && !past.getWorld().equals(clientPos.getWorld())) {
                  continue;
               }

               if (HitboxGeometry.rayIntersectsBox(
                  eyeX, eyeY, eyeZ, look.getX(), look.getY(), look.getZ(), maxDistance,
                  past.getX() - half - margin, past.getY() - margin, past.getZ() - half - margin,
                  past.getX() + half + margin, past.getY() + height + margin, past.getZ() + half + margin
               )) {
                  return true;
               }
            }
         }
      }

      return false;
   }

   private record AimSample(double reach, double angle) {
   }
}
