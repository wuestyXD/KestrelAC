package dev.kestrel.ml;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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
   void baselineDoesNotMarkModelTrustedWithoutRealSessions(@TempDir Path dir) {
      LearningEngine engine = new LearningEngine(null, new File(dir.toFile(), "sessions.dat"), 1000, true);
      assertTrue(engine.isBaselineActive());
      assertFalse(engine.isTrusted());
      assertEquals(0, engine.cheatSessions());
      assertEquals(0, engine.legitSessions());

      double[] legitLike = new double[]{
         0.22, 0.08, 0.07, 0.52, 0.08, 0.38, 0.50, 0.12, 0.28, 0.28, 0.22, 0.12, 0.10, 0.08, 0.20, 0.03
      };
      double[] cheatLike = new double[]{
         0.58, 0.12, 0.28, 0.78, 0.42, 0.72, 0.78, 0.22, 0.48, 0.52, 0.42, 0.45, 0.15, 0.35, 0.20, 0.45
      };
      assertEquals(0.5, engine.predictFeatures(legitLike), 1.0E-9);

      for (int i = 0; i < 20; i++) {
         engine.learnFeatures(legitLike, false);
         engine.learnFeatures(cheatLike, true);
      }

      assertTrue(engine.isTrusted());
      assertTrue(engine.predictFeatures(legitLike) < 0.2);
      assertTrue(engine.predictFeatures(cheatLike) > 0.8);

      engine.clear();
      assertFalse(engine.isTrusted());
      assertEquals(0.5, engine.predictFeatures(legitLike), 1.0E-9);
   }

   @Test
   void realSessionsDominantWhenBaselineWeightReachesZero(@TempDir Path dir) {
      LearningEngine engine = new LearningEngine(null, new File(dir.toFile(), "sessions.dat"), 1000, true);
      double[] legitLike = new double[]{
         0.22, 0.08, 0.07, 0.52, 0.08, 0.38, 0.50, 0.12, 0.28, 0.28, 0.22, 0.12, 0.10, 0.08, 0.20, 0.03
      };
      double[] cheatLike = new double[]{
         0.58, 0.12, 0.28, 0.78, 0.42, 0.72, 0.78, 0.22, 0.48, 0.52, 0.42, 0.45, 0.15, 0.35, 0.20, 0.45
      };
      for (int i = 0; i < 10; i++) {
         engine.learnFeatures(legitLike, false);
         engine.learnFeatures(cheatLike, true);
      }

      assertFalse(engine.isTrusted());
      for (int i = 0; i < 10; i++) {
         engine.learnFeatures(legitLike, false);
         engine.learnFeatures(cheatLike, true);
      }

      assertTrue(engine.isTrusted());
      assertTrue(engine.predictFeatures(cheatLike) > 0.8);
      assertTrue(engine.predictFeatures(legitLike) < 0.2);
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

   @Test
   void classImbalanceDoesNotShiftScoresWhenPriorsAreEqual(@TempDir Path dir) {
      LearningEngine engine = new LearningEngine(null, new File(dir.toFile(), "sessions.dat"), 1000);
      double[] cheatLike = new double[]{
         0.58, 0.12, 0.28, 0.78, 0.42, 0.72, 0.78, 0.22, 0.48, 0.52, 0.42, 0.45, 0.15, 0.35, 0.20, 0.45
      };
      double[] legitLike = new double[]{
         0.22, 0.08, 0.07, 0.52, 0.08, 0.38, 0.50, 0.12, 0.28, 0.28, 0.22, 0.12, 0.10, 0.08, 0.20, 0.03
      };
      for (int i = 0; i < 20; i++) {
         engine.learnFeatures(cheatLike, true);
         engine.learnFeatures(legitLike, false);
      }

      double before = engine.predictFeatures(cheatLike);
      for (int i = 0; i < 100; i++) {
         engine.learnFeatures(legitLike, false);
      }

      double after = engine.predictFeatures(cheatLike);
      assertEquals(before, after, 1.0E-9);
   }

   @Test
   void baselineWeightFadesAsRealSessionsGrow() {
      assertEquals(100.0, LearningEngine.baselineWeight(0, 0), 1.0E-9);
      assertEquals(50.0, LearningEngine.baselineWeight(10, 10), 1.0E-9);
      assertEquals(0.0, LearningEngine.baselineWeight(20, 20), 1.0E-9);
      assertEquals(100.0, LearningEngine.baselineWeight(100, 0), 1.0E-9);
      assertEquals(0.0, LearningEngine.baselineWeight(100, 100), 1.0E-9);
      assertEquals(0.0, LearningEngine.baselineWeight(5, 5, 0), 1.0E-9);
      assertEquals(75.0, LearningEngine.baselineWeight(5, 5, 20), 1.0E-9);
   }
}
