package dev.kestrel.checks.combat;

import dev.kestrel.KestrelAC;
import dev.kestrel.checks.BaseCheck;
import dev.kestrel.data.PlayerData;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;

public class AntiKnockbackCheck extends BaseCheck implements Listener {
   public AntiKnockbackCheck(KestrelAC plugin) {
      super(plugin, "AntiKnockback", "Combat");
   }

   @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
   public void onDamage(EntityDamageByEntityEvent e) {
      if (e.getEntity() instanceof Player victim) {
         if (e.getDamager() instanceof Player) {
            if (this.isEnabled("antiknockback")) {
               PlayerData data = this.plugin.getPlayerDataManager().get(victim.getUniqueId());
               if (data != null) {
                  if (!this.isLagging(data)
                     && data.isLastOnGround()
                     && !victim.isInsideVehicle()
                     && !victim.isGliding()
                     && !victim.isRiptiding()
                     && !victim.isClimbing()
                     && !victim.isBlocking()
                     && !this.isAgainstWall(victim, (Player)e.getDamager())) {
                     data.setLastHitTime(System.currentTimeMillis());
                     data.setAwaitingKnockback(true);
                     this.plugin
                        .getServer()
                        .getScheduler()
                        .runTaskLater(
                           this.plugin,
                           () -> {
                              if (victim.isOnline()) {
                                 if (data.isAwaitingKnockback()) {
                                    data.setAwaitingKnockback(false);
                                    if (!victim.isOnGround()) {
                                       if (!victim.isInWater() && !victim.isInLava() && !victim.isClimbing() && !this.isInSlowBlock(victim)) {
                                          double velX = victim.getVelocity().getX();
                                          double velZ = victim.getVelocity().getZ();
                                          double horizVel = Math.sqrt(velX * velX + velZ * velZ);
                                          double minVel = this.plugin.getKestrelConfig().getDouble("anticheat.checks.antiknockback.min-velocity", 0.005);
                                          if (horizVel < minVel) {
                                             data.setNoKbStreak(data.getNoKbStreak() + 1);
                                             if (data.getNoKbStreak() >= 3) {
                                                this.flag(
                                                   victim, data, String.format("horizVel=%.4f (min=%.3f) streak=%d", horizVel, minVel, data.getNoKbStreak()), 3
                                                );
                                             }
                                          } else {
                                             data.setNoKbStreak(0);
                                          }
                                       }
                                    }
                                 }
                              }
                           },
                           2L
                        );
                  }
               }
            }
         }
      }
   }

   private boolean isInSlowBlock(Player player) {
      String feet = player.getLocation().getBlock().getType().name();
      String below = player.getLocation().subtract(0.0, 0.2, 0.0).getBlock().getType().name();
      for (String name : new String[]{feet, below}) {
         if (name.contains("COBWEB") || name.contains("POWDER_SNOW") || name.contains("SWEET_BERRY") || name.contains("SCAFFOLD") || name.contains("HONEY")) {
            return true;
         }
      }

      return false;
   }

   private boolean isAgainstWall(Player victim, Player attacker) {
      double dx = victim.getX() - attacker.getX();
      double dz = victim.getZ() - attacker.getZ();
      double length = Math.sqrt(dx * dx + dz * dz);
      if (length < 1.0E-4) {
         return true;
      }

      dx /= length;
      dz /= length;
      Location base = victim.getLocation();
      double[][] offsets = new double[][]{{dx, dz}, {dx * 0.9, 0.0}, {0.0, dz * 0.9}};
      for (double[] offset : offsets) {
         if (Math.abs(offset[0]) < 0.2 && Math.abs(offset[1]) < 0.2) {
            continue;
         }

         Location feet = base.clone().add(offset[0] * 0.7, 0.1, offset[1] * 0.7);
         if (feet.getBlock().getType().isSolid()) {
            return true;
         }

         Location chest = feet.clone().add(0.0, 1.0, 0.0);
         if (chest.getBlock().getType().isSolid()) {
            return true;
         }
      }

      return false;
   }
}