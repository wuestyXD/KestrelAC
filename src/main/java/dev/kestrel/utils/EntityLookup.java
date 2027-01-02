package dev.kestrel.utils;

import java.util.Collection;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;

public final class EntityLookup {
   private static final double NEARBY_RADIUS = 12.0;

   private EntityLookup() {
   }

   /**
    * Looks up an entity by its network id. Normal combat targets are inside the nearby radius, so
    * the full world scan only runs for far-away ids (usually a reach cheat or a stale packet).
    */
   public static Entity findByEntityId(Player player, int entityId) {
      Collection<Entity> nearby = player.getNearbyEntities(NEARBY_RADIUS, NEARBY_RADIUS, NEARBY_RADIUS);
      for (Entity entity : nearby) {
         if (entity.getEntityId() == entityId) {
            return entity;
         }
      }

      if (player.getWorld() == null) {
         return null;
      }

      for (Entity entity : player.getWorld().getEntities()) {
         if (entity.getEntityId() == entityId) {
            return entity;
         }
      }

      return null;
   }
}
