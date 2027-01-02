package dev.kestrel.checks.movement;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.HashMap;
import java.util.Map;
import org.bukkit.util.BoundingBox;
import org.junit.jupiter.api.Test;

class PhaseCheckTest {
   private static PhaseBlockProbe probe(Map<String, PhaseBlockSample> blocks) {
      return (x, y, z) -> blocks.getOrDefault(x + "," + y + "," + z, PhaseBlockSample.passThroughBlock());
   }

   @Test
   void detectsOccludingWallsFloorsAndCeilings() {
      Map<String, PhaseBlockSample> blocks = new HashMap<>();
      blocks.put("10,63,10", PhaseBlockSample.occluding("STONE"));
      assertNull(PhaseCheck.solidBlockInHitbox(10.5, 64.0, 10.5, 0.299, 1.8, probe(blocks)));

      blocks.clear();
      blocks.put("10,64,10", PhaseBlockSample.occluding("STONE"));
      assertEquals("STONE", PhaseCheck.solidBlockInHitbox(10.5, 64.0, 10.5, 0.299, 1.8, probe(blocks)));

      blocks.clear();
      blocks.put("10,65,10", PhaseBlockSample.occluding("STONE"));
      assertEquals("STONE", PhaseCheck.solidBlockInHitbox(10.5, 64.0, 10.5, 0.299, 1.8, probe(blocks)));
      assertNull(PhaseCheck.solidBlockInHitbox(10.5, 64.0, 10.5, 0.299, 0.6, probe(blocks)));
   }

   @Test
   void respectsPlayerWidthAndDoesNotTestBlocksOutsideTheHitbox() {
      Map<String, PhaseBlockSample> blocks = new HashMap<>();
      blocks.put("11,64,10", PhaseBlockSample.occluding("STONE"));
      assertEquals("STONE", PhaseCheck.solidBlockInHitbox(10.8, 64.0, 10.5, 0.299, 1.8, probe(blocks)));
      assertNull(PhaseCheck.solidBlockInHitbox(10.5, 64.0, 10.5, 0.299, 1.8, probe(blocks)));
      assertNull(PhaseCheck.solidBlockInHitbox(10.2, 64.0, 10.5, 0.299, 1.8, probe(blocks)));
   }

   @Test
   void checksShiftedPartialCollisionShapesForSlabsAndFences() {
      BoundingBox bottomSlab = new BoundingBox(0.0, 0.0, 0.0, 1.0, 0.5, 1.0);
      assertEquals("SLAB", PhaseCheck.solidBlockInHitbox(
         10.5, 64.3, 10.5, 0.299, 1.8,
         probe(Map.of("10,64,10", PhaseBlockSample.shaped("SLAB", bottomSlab)))
      ));
      assertNull(PhaseCheck.solidBlockInHitbox(
         10.5, 64.5, 10.5, 0.299, 1.8,
         probe(Map.of("10,64,10", PhaseBlockSample.shaped("SLAB", bottomSlab)))
      ));

      BoundingBox fencePost = new BoundingBox(0.375, 0.0, 0.375, 0.625, 1.5, 0.625);
      BoundingBox cornerPost = new BoundingBox(0.0, 0.0, 0.0, 0.125, 1.0, 1.0);
      assertEquals("CHEST", PhaseCheck.solidBlockInHitbox(
         11.4, 64.0, 10.5, 0.299, 1.8,
         probe(Map.of("11,64,10", PhaseBlockSample.shaped("CHEST", fencePost)))
      ));
      assertNull(PhaseCheck.solidBlockInHitbox(
         11.5, 64.0, 10.5, 0.299, 1.8,
         probe(Map.of("11,64,10", PhaseBlockSample.shaped("CHEST", cornerPost)))
      ));
      assertEquals("CHEST", PhaseCheck.solidBlockInHitbox(
         11.05, 64.0, 10.5, 0.299, 1.8,
         probe(Map.of("11,64,10", PhaseBlockSample.shaped("CHEST", cornerPost)))
      ));
   }

   @Test
   void ignoresPassThroughBlocks() {
      assertNull(PhaseCheck.solidBlockInHitbox(
         10.5, 64.0, 10.5, 0.299, 1.8,
         probe(Map.of("10,64,10", PhaseBlockSample.passThroughBlock()))
      ));
   }
}
