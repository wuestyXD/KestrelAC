package dev.kestrel.ml;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Random;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LearningEngineTest {
   private static double[] vector(double center, double noise, Random random) {
      double[] values = new double[SessionFeatures.FEATURE_COUNT];
      for (int i = 0; i < values.length; i++) {
         values[i] = Math.max(0.0, Math.min(1.0, center + random.nextGaussian() * noise));
      }

      return values;
   }

   @Test
   void untrustedUntilBothClassesReachMinimum(@TempDir Path dir) {
      LearningEngine engine = new LearningEngine(null, new File(dir.toFile(), "sessions.dat"), 1000);
      Random random = new Random(1L);
      assertEquals(0.5, engine.predictFeatures(vector(0.5, 0.05, random)), 1.0E-9);

      for (int i = 0; i < 19; i++) {
         engine.learnFeatures(vector(0.8, 0.02, random), true);
      }

      engine.learnFeatures(vector(0.2, 0.02, random), false);
      assertEquals(0.5, engine.predictFeatures(vector(0.8, 0.02, random)), 1.0E-9);

      for (int i = 0; i < 19; i++) {
         engine.learnFeatures(vector(0.2, 0.02, random), false);
      }

      engine.learnFeatures(vector(0.8, 0.02, random), true);
      assertTrue(engine.isTrusted());
   }

   @Test
   void separatesCheatAndLegitClusters(@TempDir Path dir) {
      LearningEngine engine = new LearningEngine(null, new File(dir.toFile(), "sessions.dat"), 1000);
      Random random = new Random(42L);
      for (int i = 0; i < 120; i++) {
         engine.learnFeatures(vector(0.8, 0.03, random), true);
         engine.learnFeatures(vector(0.2, 0.03, random), false);
      }

      assertTrue(engine.isTrusted());
      double cheatScore = engine.predictFeatures(vector(0.8, 0.03, random));
      double legitScore = engine.predictFeatures(vector(0.2, 0.03, random));
      assertTrue(cheatScore > 0.9, "cheat score was " + cheatScore);
      assertTrue(legitScore < 0.1, "legit score was " + legitScore);
      assertEquals(0.5, engine.predictFeatures(new double[3]), 1.0E-9);
   }

   @Test
   void baselineGivesUsableModelWithoutRealSessions(@TempDir Path dir) {
      LearningEngine engine = new LearningEngine(null, new File(dir.toFile(), "sessions.dat"), 1000, true);
      assertTrue(engine.isBaselineActive());
      assertTrue(engine.isTrusted());
      assertEquals(0, engine.cheatSessions());
      assertEquals(0, engine.legitSessions());

      double[] legitLike = new double[]{
         0.22, 0.08, 0.07, 0.52, 0.08, 0.38, 0.50, 0.12, 0.28, 0.28, 0.22, 0.12, 0.10, 0.08, 0.20, 0.03
      };
      double[] cheatLike = new double[]{
         0.58, 0.12, 0.28, 0.78, 0.42, 0.72, 0.78, 0.22, 0.48, 0.52, 0.42, 0.45, 0.15, 0.35, 0.20, 0.45
      };
      assertTrue(engine.predictFeatures(legitLike) < 0.2, "legit expected, got " + engine.predictFeatures(legitLike));
      assertTrue(engine.predictFeatures(cheatLike) > 0.8, "cheat expected, got " + engine.predictFeatures(cheatLike));
      double[] hiddenCheat = new double[]{
         0.40, 0.06, 0.222, 0.583, 0.25, 0.333, 0.425, 0.117, 0.30, 0.45, 0.30, 0.10, 0.08, 0.06, 0.20, 0.08
      };
      assertTrue(engine.predictFeatures(hiddenCheat) > 0.2, "hidden cheat should not look definitely legit: " + engine.predictFeatures(hiddenCheat));
      assertTrue(engine.predictFeatures(hiddenCheat) < 0.8, "hidden cheat should stay uncertain: " + engine.predictFeatures(hiddenCheat));
      double legitProb = engine.predictFeatures(legitLike);
      double cheatProb = engine.predictFeatures(cheatLike);
      assertTrue(legitProb > 0.0 && legitProb < 0.2, "probabilities should not collapse to exact zero: " + legitProb);
      assertTrue(cheatProb > 0.8 && cheatProb < 1.0, "probabilities should not collapse to exact one: " + cheatProb);

      engine.clear();
      assertTrue(engine.isTrusted());
      assertTrue(engine.predictFeatures(legitLike) < 0.2);
   }

   @Test
   void realSessionsShiftBaseline(@TempDir Path dir) {
      LearningEngine engine = new LearningEngine(null, new File(dir.toFile(), "sessions.dat"), 1000, true);
      double[] legitLike = new double[]{
         0.22, 0.08, 0.07, 0.52, 0.08, 0.38, 0.50, 0.12, 0.28, 0.28, 0.22, 0.12, 0.10, 0.08, 0.20, 0.03
      };
      double before = engine.predictFeatures(legitLike);
      for (int i = 0; i < 400; i++) {
         engine.learnFeatures(legitLike, true);
      }

      double after = engine.predictFeatures(legitLike);
      assertTrue(after > before + 0.01, "real cheat sessions should shift a baseline-legit sample: " + before + " -> " + after);
   }

   @Test
   void survivesSaveAndReload(@TempDir Path dir) throws Exception {
      File file = new File(dir.toFile(), "sessions.dat");
      LearningEngine engine = new LearningEngine(null, file, 1000);
      Random random = new Random(7L);
      for (int i = 0; i < 100; i++) {
         engine.learnFeatures(vector(0.75, 0.03, random), true);
         engine.learnFeatures(vector(0.25, 0.03, random), false);
      }

      engine.save(file);
      LearningEngine loaded = new LearningEngine(null, file, 1000);
      assertTrue(loaded.isTrusted());
      assertTrue(loaded.predictFeatures(vector(0.75, 0.03, random)) > 0.8);
      assertTrue(loaded.predictFeatures(vector(0.25, 0.03, random)) < 0.2);
   }
}
