package dev.kestrel.checks.combat;

import dev.kestrel.KestrelAC;
import dev.kestrel.checks.BaseCheck;
import dev.kestrel.data.PlayerData;
import dev.kestrel.utils.AttackReachResolver;
import dev.kestrel.utils.EntityLookup;
import dev.kestrel.utils.HitboxGeometry;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.BoundingBox;

public class ReachCheck extends BaseCheck {
   public ReachCheck(KestrelAC plugin) {
      super(plugin, "Reach", "Combat");
   }

   public void checkAttack(Player player, PlayerData data, int entityId) {
      if (!this.isEnabled("reach") || this.isLagging(data) || !player.isOnline()) {
         return;
      }

      Location clientPos = data.getLastLocation() != null ? data.getLastLocation().clone() : player.getLocation().clone();
      AttackReachResolver.Range weaponRange = AttackReachResolver.resolve(player);
      double configuredMax = this.plugin.getKestrelConfig().getMaxReach("reach");
      double baseMax = Math.max(configuredMax, weaponRange.effectiveMax());
      double pingBuffer = AttackReachResolver.computeLagBuffer(data.getPing());
      double maxReach = baseMax + pingBuffer;
      Entity target = EntityLookup.findByEntityId(player, entityId);

      if (target instanceof LivingEntity living && !living.isDead()) {
         double eyeX = clientPos.getX();
         double eyeY = clientPos.getY() + player.getEyeHeight();
         double eyeZ = clientPos.getZ();
         BoundingBox box = living.getBoundingBox();
         double reach = HitboxGeometry.distanceToBox(eyeX, eyeY, eyeZ, box.getMinX(), box.getMinY(), box.getMinZ(), box.getMaxX(), box.getMaxY(), box.getMaxZ());
         if (reach > maxReach && target instanceof Player victim) {
            PlayerData victimData = this.plugin.getPlayerDataManager().get(victim);
            if (victimData != null) {
               double halfWidth = (box.getMaxX() - box.getMinX()) * 0.5;
               double height = box.getMaxY() - box.getMinY();
               for (Location past : victimData.getPositionHistorySnapshot()) {
                  if (past.getWorld() != null && player.getWorld() != past.getWorld()) {
                     continue;
                  }

                  double pastReach = HitboxGeometry.distanceToBox(
                     eyeX, eyeY, eyeZ,
                     past.getX() - halfWidth, past.getY(), past.getZ() - halfWidth,
                     past.getX() + halfWidth, past.getY() + height, past.getZ() + halfWidth
                  );
                  if (pastReach < reach) {
                     reach = pastReach;
                  }
               }
            }
         }

         // Compensate for moving mobs/players between the client and server positions.
         if (reach > maxReach) {
            org.bukkit.util.Vector velocity = living.getVelocity();
            double lagTicks = Math.min(4.0, Math.max(0.0, (data.getPing() - 50) / 50.0));
            if (lagTicks > 0.0 && velocity.lengthSquared() > 1.0E-6) {
               double pastReach = HitboxGeometry.distanceToBox(
                  eyeX, eyeY, eyeZ,
                  box.getMinX() - velocity.getX() * lagTicks,
                  box.getMinY() - velocity.getY() * lagTicks,
                  box.getMinZ() - velocity.getZ() * lagTicks,
                  box.getMaxX() - velocity.getX() * lagTicks,
                  box.getMaxY() - velocity.getY() * lagTicks,
                  box.getMaxZ() - velocity.getZ() * lagTicks
               );
               if (pastReach < reach) {
                  reach = pastReach;
               }
            }
         }

         if (reach > maxReach) {
            this.flag(
               player,
               data,
               String.format("reach=%.2f (max=%.2f+%.2fping)", reach, baseMax, pingBuffer),
               4
            );
         }
      }
   }
}
