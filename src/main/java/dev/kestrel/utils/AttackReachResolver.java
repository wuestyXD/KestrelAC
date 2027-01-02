package dev.kestrel.utils;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import org.bukkit.GameMode;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/**
 * Resolves the vanilla attack range of the item a player is holding (3.0 for normal items,
 * up to 4.5+margin for spears in 26.3, creative ranges handled separately).
 */
public final class AttackReachResolver {
   public static final double DEFAULT_SURVIVAL_RANGE = 3.0;
   public static final double DEFAULT_CREATIVE_RANGE = 5.0;
   private static final double LAG_BLOCKS_PER_SECOND = 7.5;
   private static final double MIN_LAG_MS = 50.0;
   private static final double NUMERIC_TOLERANCE = 0.05;
   private static volatile Reflection reflection;

   private AttackReachResolver() {
   }

   public record Range(double maxReach, double hitboxMargin) {
      public double effectiveMax() {
         return this.maxReach + Math.max(0.0, this.hitboxMargin);
      }
   }

   public static Range resolve(Player player) {
      boolean creative = player.getGameMode() == GameMode.CREATIVE;
      Reflection api = reflection();
      Range fromItem = resolveItemComponent(api, player.getInventory().getItemInMainHand(), creative);
      if (fromItem != null) {
         return fromItem;
      }

      double base = resolveAttributeRange(api, player);
      if (!Double.isFinite(base) || base <= 0.0) {
         base = creative ? DEFAULT_CREATIVE_RANGE : DEFAULT_SURVIVAL_RANGE;
      }

      if (creative) {
         base = Math.max(base, DEFAULT_CREATIVE_RANGE);
      }

      return new Range(base, 0.0);
   }

   public static double computeLagBuffer(int pingMs) {
      return Math.max(pingMs, MIN_LAG_MS) / 1000.0 * LAG_BLOCKS_PER_SECOND + NUMERIC_TOLERANCE;
   }

   /**
    * Pure range selection used by resolve() and unit tests. Component values win when present;
    * otherwise the entity interaction attribute or vanilla defaults are used.
    */
   public static Range resolveRange(
      boolean creative, double componentMax, double componentCreativeMax, double componentHitboxMargin, double attributeRange
   ) {
      if (Double.isFinite(componentMax) && componentMax > 0.0) {
         double max = creative ? componentCreativeMax : componentMax;
         if (!Double.isFinite(max) || max <= 0.0) {
            max = creative ? DEFAULT_CREATIVE_RANGE : DEFAULT_SURVIVAL_RANGE;
         }

         return new Range(max, Math.max(0.0, componentHitboxMargin));
      }

      double max = Double.isFinite(attributeRange) && attributeRange > 0.0
         ? attributeRange
         : (creative ? DEFAULT_CREATIVE_RANGE : DEFAULT_SURVIVAL_RANGE);
      if (creative) {
         max = Math.max(max, DEFAULT_CREATIVE_RANGE);
      }

      return new Range(max, 0.0);
   }

   public static double computeMaxReach(double configuredMax, Range range, int pingMs) {
      return Math.max(configuredMax, range == null ? 0.0 : range.effectiveMax()) + computeLagBuffer(pingMs);
   }

   private static Reflection reflection() {
      Reflection current = reflection;
      if (current != null) {
         return current;
      }

      synchronized (AttackReachResolver.class) {
         current = reflection;
         if (current == null) {
            current = new Reflection();
            reflection = current;
         }

         return current;
      }
   }

   private static Range resolveItemComponent(Reflection api, ItemStack item, boolean creative) {
      if (api.attackRangeComponent == null
         || api.getData == null
         || api.maxReach == null
         || api.maxCreativeReach == null
         || api.hitboxMargin == null) {
         return null;
      }

      try {
         Object componentType = api.attackRangeComponent.get(null);
         Object range = api.getData.invoke(item, componentType);
         if (range == null) {
            return null;
         }

         Method maxMethod = creative ? api.maxCreativeReach : api.maxReach;
         double max = ((Number)maxMethod.invoke(range)).doubleValue();
         double margin = ((Number)api.hitboxMargin.invoke(range)).doubleValue();
         if (!Double.isFinite(max) || max <= 0.0) {
            return null;
         }

         return new Range(max, margin);
      } catch (Throwable ignored) {
         return null;
      }
   }

   private static double resolveAttributeRange(Reflection api, Player player) {
      if (api.entityInteractionRange == null || api.getAttribute == null || api.attributeValue == null) {
         return -1.0;
      }

      try {
         Object attribute = api.entityInteractionRange.get(null);
         Object instance = api.getAttribute.invoke(player, attribute);
         if (instance == null) {
            return -1.0;
         }

         return ((Number)api.attributeValue.invoke(instance)).doubleValue();
      } catch (Throwable ignored) {
         return -1.0;
      }
   }

   private static Class<?> findClass(String name) {
      try {
         return Class.forName(name);
      } catch (Throwable ignored) {
         return null;
      }
   }

   private static Field findField(String className, String fieldName) {
      try {
         Class<?> type = Class.forName(className);
         return type.getField(fieldName);
      } catch (Throwable ignored) {
         return null;
      }
   }

   private static Method findMethod(Class<?> type, String name, Class<?>... parameters) {
      if (type == null) {
         return null;
      }

      try {
         return type.getMethod(name, parameters);
      } catch (Throwable ignored) {
         return null;
      }
   }

   private static final class Reflection {
      private final Field attackRangeComponent = findField("io.papermc.paper.datacomponent.DataComponentTypes", "ATTACK_RANGE");
      private final Method getData = findMethod(
         findClass("org.bukkit.inventory.ItemStack"), "getData", findClass("io.papermc.paper.datacomponent.DataComponentType$Valued")
      );
      private final Class<?> componentRangeClass = findClass("io.papermc.paper.datacomponent.item.AttackRange");
      private final Method maxReach = findMethod(this.componentRangeClass, "maxReach");
      private final Method maxCreativeReach = findMethod(this.componentRangeClass, "maxCreativeReach");
      private final Method hitboxMargin = findMethod(this.componentRangeClass, "hitboxMargin");
      private final Field entityInteractionRange = findField("org.bukkit.attribute.Attribute", "ENTITY_INTERACTION_RANGE");
      private final Method getAttribute = findMethod(
         findClass("org.bukkit.entity.LivingEntity"), "getAttribute", findClass("org.bukkit.attribute.Attribute")
      );
      private final Method attributeValue = findMethod(findClass("org.bukkit.attribute.AttributeInstance"), "getValue");
   }
}
