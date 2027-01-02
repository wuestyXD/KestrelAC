package dev.kestrel.network;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Selects cave candidates whose sight line to the block center is intersected by a changed block.
 * The same test handles blocks placed in front of a cave and blocks removed from an opening.
 */
final class CaveOcclusionDelta {
   private CaveOcclusionDelta() {
   }

   static boolean touches(List<BlockPoint> changedBlocks, Point eye, Point candidate) {
      for (BlockPoint block : changedBlocks) {
         if (VisibilityChange.segmentIntersectsBlock(
            eye.x(), eye.y(), eye.z(),
            candidate.x(), candidate.y(), candidate.z(),
            block.x(), block.y(), block.z()
         )) {
            return true;
         }
      }

      return false;
   }

   static Set<Long> chunkKeysAround(int blockX, int blockZ, int radius) {
      int centerX = blockX >> 4;
      int centerZ = blockZ >> 4;
      Set<Long> keys = new HashSet<>();
      for (int dx = -radius; dx <= radius; dx++) {
         for (int dz = -radius; dz <= radius; dz++) {
            int chunkX = centerX + dx;
            int chunkZ = centerZ + dz;
            keys.add(((long)chunkX << 32) ^ (chunkZ & 0xffffffffL));
         }
      }

      return keys;
   }

   record Point(double x, double y, double z) {
   }

   record BlockPoint(int x, int y, int z) {
   }
}
