package dev.kestrel.utils;

public final class EntityFlags {
   public static final byte FLAG_ON_FIRE = 0x01;
   public static final byte FLAG_SNEAKING = 0x02;
   public static final byte FLAG_SPRINTING = 0x04;
   public static final byte FLAG_SWIMMING = 0x08;
   public static final byte FLAG_INVISIBLE = 0x10;
   public static final byte FLAG_GLOWING = 0x20;
   public static final byte FLAG_FALL_FLYING = 0x40;

   private EntityFlags() {
   }

   public static byte setInvisible(byte flags, boolean invisible) {
      return invisible ? (byte)(flags | FLAG_INVISIBLE) : (byte)(flags & ~FLAG_INVISIBLE);
   }

   public static boolean isInvisible(byte flags) {
      return (flags & FLAG_INVISIBLE) != 0;
   }
}