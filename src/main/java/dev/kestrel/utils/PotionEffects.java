package dev.kestrel.utils;

import org.bukkit.potion.PotionEffectType;

public final class PotionEffects {
   public static final PotionEffectType SPEED = resolve("SPEED");
   public static final PotionEffectType SLOWNESS = resolve("SLOWNESS", "SLOW");
   public static final PotionEffectType JUMP_BOOST = resolve("JUMP_BOOST", "JUMP");
   public static final PotionEffectType REGENERATION = resolve("REGENERATION", "REGEN");
   public static final PotionEffectType LEVITATION = resolve("LEVITATION");
   public static final PotionEffectType SLOW_FALLING = resolve("SLOW_FALLING");
   public static final PotionEffectType INVISIBILITY = resolve("INVISIBILITY");
   public static final PotionEffectType FIRE_RESISTANCE = resolve("FIRE_RESISTANCE");

   private PotionEffects() {
   }

   private static PotionEffectType resolve(String... names) {
      for (String name : names) {
         PotionEffectType type = PotionEffectType.getByName(name);
         if (type != null) {
            return type;
         }
      }

      return null;
   }
}