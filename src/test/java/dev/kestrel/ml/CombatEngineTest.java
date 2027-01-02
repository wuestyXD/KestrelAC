package dev.kestrel.ml;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.lang.reflect.Method;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CombatEngineTest {
   @Test
   void ensureParentDirectoryCreatesMissingFolders(@TempDir Path tempDir) throws Exception {
      File model = new File(tempDir.toFile(), "plugins/KestrelAC/engine/model.dat");
      CombatEngine.ensureParentDirectory(model);

      assertTrue(model.getParentFile().isDirectory());
   }

   @Test
   void saveModelCreatesMissingDirectoryAndWritesFile(@TempDir Path tempDir) throws Exception {
      File modelDir = new File(tempDir.toFile(), "plugins/KestrelAC/engine");
      CombatEngine engine = new CombatEngine(null, modelDir);
      Method initWeights = CombatEngine.class.getDeclaredMethod("initWeights");
      initWeights.setAccessible(true);
      initWeights.invoke(engine);

      engine.saveModel();

      File model = new File(modelDir, "model.dat");
      assertTrue(model.isFile());
      assertTrue(model.length() > 0L);
      assertTrue(engine.isModelSaved());
   }

   @Test
   void ensureParentDirectoryAcceptsExistingFolder(@TempDir Path tempDir) throws Exception {
      File model = new File(tempDir.toFile(), "engine/model.dat");
      assertTrue(model.getParentFile().mkdirs());
      CombatEngine.ensureParentDirectory(model);

      assertTrue(model.getParentFile().isDirectory());
   }

   @Test
   void trustRequiresBothClassesAndFlushedSamples() {
      assertFalse(CombatEngine.isTrustworthy(30, 30, 0));
      assertFalse(CombatEngine.isTrustworthy(16, 16, 16));
      assertFalse(CombatEngine.isTrustworthy(29, 15, 14));
      assertTrue(CombatEngine.isTrustworthy(30, 15, 15));
      assertTrue(CombatEngine.isTrustworthy(40, 20, 20));
   }
}
