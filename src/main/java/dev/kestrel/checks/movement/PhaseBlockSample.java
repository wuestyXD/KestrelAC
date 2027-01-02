package dev.kestrel.checks.movement;

import java.util.List;
import org.bukkit.util.BoundingBox;

record PhaseBlockSample(String name, boolean passThrough, boolean occluding, List<BoundingBox> collisionBoxes) {
   PhaseBlockSample {
      collisionBoxes = collisionBoxes == null ? List.of() : List.copyOf(collisionBoxes);
   }

   static PhaseBlockSample passThroughBlock() {
      return new PhaseBlockSample("PASS", true, false, List.of());
   }

   static PhaseBlockSample occluding(String name) {
      return new PhaseBlockSample(name, false, true, List.of());
   }

   static PhaseBlockSample shaped(String name, BoundingBox... boxes) {
      return new PhaseBlockSample(name, false, false, List.of(boxes));
   }
}
