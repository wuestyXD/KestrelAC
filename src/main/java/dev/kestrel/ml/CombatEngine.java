package dev.kestrel.ml;

import dev.kestrel.KestrelAC;
import dev.kestrel.data.PlayerData;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public class CombatEngine {
   public static final int INPUT_FEATURES = 16;
   private static final int H1 = 32;
   private static final int H2 = 16;
   private static final int OUTPUT = 2;
   private double[][] w1;
   private double[][] w2;
   private double[][] w3;
   private double[] b1;
   private double[] b2;
   private double[] b3;
   private double[][] mw1;
   private double[][] mw2;
   private double[][] mw3;
   private double[] mb1;
   private double[] mb2;
   private double[] mb3;
   private static final double LR = 0.005;
   private static final double MOMENTUM = 0.9;
   private final List<double[]> bufferX = new ArrayList<>();
   private final List<Integer> bufferY = new ArrayList<>();
   private int totalSamples = 0;
   private int realSamples = 0;
   private volatile double accuracy = -1.0;
   private static final int MAGIC = 0x4E41434D;
   private static final int FORMAT_VERSION = 2;
   private static final int MIN_TRUST = 30;
   private static final int BATCH_SIZE = 16;
   private static final int EPOCHS_BATCH = 10;
   private final KestrelAC plugin;
   private final File modelFile;

   public CombatEngine(KestrelAC plugin, File modelDir) {
      this.plugin = plugin;
      this.modelFile = new File(modelDir, "model.dat");
   }

   public void initialize() throws Exception {
      if (this.modelFile.exists()) {
         try {
            this.plugin.getLogger().info("[Kestrel] Loading saved model");
            this.loadModel();
            this.plugin.getLogger().info("[Kestrel] Model loaded. Samples seen: " + this.totalSamples);
         } catch (Exception e) {
            this.plugin.getLogger().warning("[Kestrel] Model incompatible (" + e.getMessage() + "); training a new model");
            this.totalSamples = 0;
            this.accuracy = -1.0;
            this.initWeights();
            this.pretrain();
            this.plugin.getLogger().info("[Kestrel] Re-trained. Architecture: 16->32->16->2, samples: " + this.totalSamples);
         }
      } else {
         this.plugin.getLogger().info("[Kestrel] Initializing model");
         this.initWeights();
         this.plugin.getLogger().info("[Kestrel] Loading initial training data");
         this.pretrain();
         this.plugin.getLogger().info("[Kestrel] Network ready. Architecture: 16->32->16->2");
         this.plugin.getLogger().info("[Kestrel] Pre-training done. Samples: " + this.totalSamples + ". Predictions active");
      }
   }

   private void pretrain() {
      Random rng = new Random(1337L);

      for (int i = 0; i < 400; i++) {
         double[] legit = new double[]{
            this.norm(rng.nextGaussian() * 2.0 + 8.0, 0.0, 30.0),
            this.norm(rng.nextGaussian() * 1.0 + 3.0, 0.0, 10.0),
            this.norm(rng.nextGaussian() * 8.0 + 15.0, 0.0, 360.0),
            this.norm(rng.nextGaussian() * 0.1 + 2.8, 0.0, 10.0),
            this.norm(rng.nextGaussian() * 0.5 + 4.0, 0.0, 20.0),
            this.norm(rng.nextGaussian() * 1.0, -20.0, 20.0),
            this.norm(Math.abs(rng.nextGaussian() * 15.0 + 20.0), 0.0, 720.0),
            this.norm(Math.abs(rng.nextGaussian() * 5.0 + 5.0), 0.0, 180.0),
            this.norm(0.9 + rng.nextDouble() * 0.1, 0.0, 1.0),
            this.norm(rng.nextDouble() * 0.05, 0.0, 5.0),
            this.norm(rng.nextDouble() * 0.1, 0.0, 1.0),
            this.norm(rng.nextDouble() * 0.1, 0.0, 1.0)
         };
         double[] legit16 = new double[16];
         System.arraycopy(legit, 0, legit16, 0, 12);
         legit16[12] = this.norm(rng.nextDouble() * 3.0, 0.0, 50.0);
         legit16[13] = this.norm(rng.nextDouble() * 3.0, 0.0, 50.0);
         legit16[14] = this.norm(rng.nextDouble() * 2.0, 0.0, 30.0);
         legit16[15] = this.norm(rng.nextDouble() * 200.0, 0.0, 500.0);
         this.trainRaw(this.clamp(legit16), 0);
      }

      for (int i = 0; i < 400; i++) {
         double type = rng.nextDouble();
         double[] cheat;
         if (type < 0.25) {
            cheat = new double[]{
               this.norm(rng.nextGaussian() * 1.0 + 16.0, 0.0, 30.0),
               this.norm(rng.nextDouble() * 0.3, 0.0, 10.0),
               this.norm(rng.nextGaussian() * 5.0 + 120.0, 0.0, 360.0),
               this.norm(rng.nextGaussian() * 0.1 + 4.5, 0.0, 10.0),
               this.norm(rng.nextGaussian() * 0.5 + 4.0, 0.0, 20.0),
               this.norm(rng.nextGaussian(), -20.0, 20.0),
               this.norm(Math.abs(rng.nextGaussian() * 30.0 + 60.0), 0.0, 720.0),
               this.norm(Math.abs(rng.nextGaussian() * 10.0 + 20.0), 0.0, 180.0),
               this.norm(0.8 + rng.nextDouble() * 0.2, 0.0, 1.0),
               this.norm(rng.nextDouble() * 0.08, 0.0, 5.0),
               this.norm(rng.nextDouble() * 0.15, 0.0, 1.0),
               this.norm(0.5 + rng.nextDouble() * 0.5, 0.0, 1.0)
            };
         } else if (type < 0.5) {
            cheat = new double[]{
               this.norm(rng.nextGaussian() * 2.0 + 9.0, 0.0, 30.0),
               this.norm(rng.nextGaussian() * 1.0 + 3.0, 0.0, 10.0),
               this.norm(rng.nextGaussian() * 8.0 + 12.0, 0.0, 360.0),
               this.norm(rng.nextGaussian() * 0.1 + 2.9, 0.0, 10.0),
               this.norm(rng.nextGaussian() * 1.0 + 12.0, 0.0, 20.0),
               this.norm(rng.nextGaussian() * 2.0 + 5.0, -20.0, 20.0),
               this.norm(Math.abs(rng.nextGaussian() * 20.0 + 40.0), 0.0, 720.0),
               this.norm(Math.abs(rng.nextGaussian() * 5.0 + 8.0), 0.0, 180.0),
               this.norm(0.85 + rng.nextDouble() * 0.15, 0.0, 1.0),
               this.norm(rng.nextDouble() * 0.06, 0.0, 5.0),
               this.norm(rng.nextDouble() * 0.1, 0.0, 1.0),
               this.norm(rng.nextDouble() * 0.1, 0.0, 1.0)
            };
         } else if (type < 0.75) {
            cheat = new double[]{
               this.norm(rng.nextGaussian() * 1.0 + 18.0, 0.0, 30.0),
               this.norm(rng.nextDouble() * 0.2, 0.0, 10.0),
               this.norm(rng.nextGaussian() * 5.0 + 12.0, 0.0, 360.0),
               this.norm(rng.nextGaussian() * 0.1 + 2.9, 0.0, 10.0),
               this.norm(rng.nextGaussian() * 0.5 + 4.0, 0.0, 20.0),
               this.norm(rng.nextGaussian(), -20.0, 20.0),
               this.norm(Math.abs(rng.nextGaussian() * 15.0 + 25.0), 0.0, 720.0),
               this.norm(Math.abs(rng.nextGaussian() * 5.0 + 6.0), 0.0, 180.0),
               this.norm(0.9 + rng.nextDouble() * 0.1, 0.0, 1.0),
               this.norm(rng.nextDouble() * 0.07, 0.0, 5.0),
               this.norm(rng.nextDouble() * 0.1, 0.0, 1.0),
               this.norm(rng.nextDouble() * 0.15, 0.0, 1.0)
            };
         } else {
            cheat = new double[]{
               this.norm(rng.nextGaussian() * 2.0 + 9.0, 0.0, 30.0),
               this.norm(rng.nextGaussian() * 1.0 + 3.0, 0.0, 10.0),
               this.norm(rng.nextGaussian() * 8.0 + 14.0, 0.0, 360.0),
               this.norm(rng.nextGaussian() * 0.1 + 2.85, 0.0, 10.0),
               this.norm(rng.nextGaussian() * 0.5 + 4.0, 0.0, 20.0),
               this.norm(rng.nextGaussian(), -20.0, 20.0),
               this.norm(Math.abs(rng.nextGaussian() * 15.0 + 25.0), 0.0, 720.0),
               this.norm(Math.abs(rng.nextGaussian() * 5.0 + 6.0), 0.0, 180.0),
               this.norm(rng.nextDouble() * 0.15, 0.0, 1.0),
               this.norm(0.3 + rng.nextDouble() * 0.7, 0.0, 5.0),
               this.norm(rng.nextDouble() * 0.2, 0.0, 1.0),
               this.norm(rng.nextDouble() * 0.2, 0.0, 1.0)
            };
         }

         double[] cheat16 = new double[16];
         System.arraycopy(cheat, 0, cheat16, 0, 12);
         cheat16[12] = this.norm(rng.nextDouble() * 40.0 + 10.0, 0.0, 50.0);
         cheat16[13] = this.norm(rng.nextDouble() * 40.0 + 10.0, 0.0, 50.0);
         cheat16[14] = this.norm(rng.nextDouble() * 20.0 + 5.0, 0.0, 30.0);
         cheat16[15] = this.norm(rng.nextDouble() * 100.0, 0.0, 500.0);
         this.trainRaw(this.clamp(cheat16), 1);
      }

      this.flushBuffer();
   }

   private double[] clamp(double[] arr) {
      double[] r = new double[arr.length];

      for (int i = 0; i < arr.length; i++) {
         r[i] = Math.max(0.0, Math.min(1.0, arr[i]));
      }

      return r;
   }

   public PredictionResult predict(PlayerData data) {
      if (this.totalSamples < 30) {
         return new PredictionResult(false, 0.5, "Training (" + this.totalSamples + "/30)");
      }

      double[] probs;
      synchronized (this.bufferX) {
         probs = this.forward(this.extractFeatures(data));
      }

      if (!Double.isFinite(probs[0]) || !Double.isFinite(probs[1])) {
         return new PredictionResult(false, 0.5, "Model unstable");
      }

      double cheatProb = probs[1];
      boolean cheating = cheatProb > this.plugin.getKestrelConfig().getMinConfidence();
      return new PredictionResult(cheating, 1.0 - cheatProb, String.format("%.4f", 1.0 - cheatProb));
   }

   public void trainOnCheat(PlayerData data) {
      this.realSamples++;
      this.addSample(this.extractFeatures(data), 1);
   }

   public void trainOnLegit(PlayerData data) {
      this.realSamples++;
      this.addSample(this.extractFeatures(data), 0);
   }

   private void trainRaw(double[] features, int label) {
      this.bufferX.add(features);
      this.bufferY.add(label);
   }

   private void addSample(double[] features, int label) {
      synchronized (this.bufferX) {
         this.bufferX.add(features);
         this.bufferY.add(label);
         if (this.bufferX.size() >= 16) {
            this.flushBuffer();
         }
      }
   }

   private void flushBuffer() {
      synchronized (this.bufferX) {
         if (this.bufferX.isEmpty()) {
            return;
         }

         double[][] xs = this.bufferX.toArray(new double[0][]);
         int[] ys = this.bufferY.stream().mapToInt(Integer::intValue).toArray();
         int n = xs.length;
         this.bufferX.clear();
         this.bufferY.clear();

         for (int ep = 0; ep < EPOCHS_BATCH; ep++) {
            for (int i = 0; i < n; i++) {
               this.backprop(xs[i], ys[i]);
            }
         }

         this.totalSamples += n;
         int correct = 0;

         for (int i = 0; i < n; i++) {
            double[] p = this.forward(xs[i]);
            boolean predictedCheat = p[1] > p[0];
            if (predictedCheat == (ys[i] == 1)) {
               correct++;
            }
         }

         double batchAccuracy = (double)correct / (double)n;
         this.accuracy = this.accuracy < 0.0 ? batchAccuracy : 0.8 * this.accuracy + 0.2 * batchAccuracy;
         if (this.plugin.getKestrelConfig().isDebug()) {
            this.plugin
               .getLogger()
               .info("[Kestrel] Trained on " + n + " samples. Total: " + this.totalSamples + String.format(" | batch acc: %.1f%%", batchAccuracy * 100.0));
         }
      }
   }

   private double[] forward(double[] x) {
      double[] a1 = this.relu(this.addV(this.matVec(this.w1, x, 16, 32), this.b1));
      double[] a2 = this.relu(this.addV(this.matVec(this.w2, a1, 32, 16), this.b2));
      return this.softmax(this.addV(this.matVec(this.w3, a2, 16, 2), this.b3));
   }

   private double[][] forwardAll(double[] x) {
      double[] z1 = this.addV(this.matVec(this.w1, x, 16, 32), this.b1);
      double[] a1 = this.relu(z1);
      double[] z2 = this.addV(this.matVec(this.w2, a1, 32, 16), this.b2);
      double[] a2 = this.relu(z2);
      double[] z3 = this.addV(this.matVec(this.w3, a2, 16, 2), this.b3);
      double[] out = this.softmax(z3);
      return new double[][]{z1, a1, z2, a2, z3, out};
   }

   private void backprop(double[] x, int label) {
      double[][] f = this.forwardAll(x);
      double[] a1 = f[1];
      double[] a2 = f[3];
      double[] out = f[5];
      double[] dout = (double[])out.clone();
      dout[label]--;
      double[][] dw3 = this.outer(a2, dout, 16, 2);
      double[] da2 = this.matVecT(this.w3, dout, 16, 2);
      double[] dz2 = this.reluG(f[2], da2);
      double[][] dw2 = this.outer(a1, dz2, 32, 16);
      double[] da1 = this.matVecT(this.w2, dz2, 32, 16);
      double[] dz1 = this.reluG(f[0], da1);
      double[][] dw1 = this.outer(x, dz1, 16, 32);
      this.sgd2D(this.w1, dw1, this.mw1, 16, 32);
      this.sgd1D(this.b1, dz1, this.mb1, 32);
      this.sgd2D(this.w2, dw2, this.mw2, 32, 16);
      this.sgd1D(this.b2, dz2, this.mb2, 16);
      this.sgd2D(this.w3, dw3, this.mw3, 16, 2);
      this.sgd1D(this.b3, dout, this.mb3, 2);
   }

   private void sgd2D(double[][] w, double[][] g, double[][] m, int r, int c) {
      for (int i = 0; i < r; i++) {
         for (int j = 0; j < c; j++) {
            m[i][j] = 0.9 * m[i][j] - 0.005 * g[i][j];
            w[i][j] = w[i][j] + m[i][j];
         }
      }
   }

   private void sgd1D(double[] w, double[] g, double[] m, int n) {
      for (int i = 0; i < n; i++) {
         m[i] = 0.9 * m[i] - 0.005 * g[i];
         w[i] += m[i];
      }
   }

   private double[] matVec(double[][] w, double[] x, int rows, int cols) {
      double[] o = new double[cols];

      for (int j = 0; j < cols; j++) {
         for (int i = 0; i < rows; i++) {
            o[j] += w[i][j] * x[i];
         }
      }

      return o;
   }

   private double[] matVecT(double[][] w, double[] d, int outN, int inN) {
      double[] r = new double[outN];

      for (int i = 0; i < outN; i++) {
         for (int j = 0; j < inN; j++) {
            r[i] += w[i][j] * d[j];
         }
      }

      return r;
   }

   private double[][] outer(double[] a, double[] b, int n, int m) {
      double[][] r = new double[n][m];

      for (int i = 0; i < n; i++) {
         for (int j = 0; j < m; j++) {
            r[i][j] = a[i] * b[j];
         }
      }

      return r;
   }

   private double[] addV(double[] a, double[] b) {
      double[] r = new double[a.length];

      for (int i = 0; i < a.length; i++) {
         r[i] = a[i] + b[i];
      }

      return r;
   }

   private double[] relu(double[] x) {
      double[] r = new double[x.length];

      for (int i = 0; i < x.length; i++) {
         r[i] = Math.max(0.0, x[i]);
      }

      return r;
   }

   private double[] reluG(double[] z, double[] up) {
      double[] r = new double[z.length];

      for (int i = 0; i < z.length; i++) {
         r[i] = z[i] > 0.0 ? up[i] : 0.0;
      }

      return r;
   }

   private double[] softmax(double[] x) {
      double max = x[0];

      for (double v : x) {
         if (v > max) {
            max = v;
         }
      }

      double sum = 0.0;
      double[] o = new double[x.length];

      for (int i = 0; i < x.length; i++) {
         o[i] = Math.exp(x[i] - max);
         sum += o[i];
      }

      for (int i = 0; i < x.length; i++) {
         o[i] /= sum;
      }

      return o;
   }

   private double[] extractFeatures(PlayerData data) {
      int combatVL = (int)Math.floor(data.getViolationLevel("KillAura")
         + data.getViolationLevel("Reach")
         + data.getViolationLevel("AutoArmor")
         + data.getViolationLevel("FastBow")
         + data.getViolationLevel("AntiKnockback"));
      int movementVL = (int)Math.floor(data.getViolationLevel("Flight")
         + data.getViolationLevel("Speed")
         + data.getViolationLevel("Jesus")
         + data.getViolationLevel("Spider")
         + data.getViolationLevel("NoFall")
         + data.getViolationLevel("Phase")
         + data.getViolationLevel("Timer"));
      int playerVL = (int)Math.floor(data.getViolationLevel("FastPlace")
         + data.getViolationLevel("FastBreak")
         + data.getViolationLevel("Scaffold")
         + data.getViolationLevel("InventoryMove"));
      return this.clamp(
         new double[]{
            this.norm(data.getCps(), 0.0, 30.0),
            this.norm(data.getCpsVariance(), 0.0, 10.0),
            this.norm(data.getAvgAttackAngle(), 0.0, 360.0),
            this.norm(data.getMaxReach(), 0.0, 10.0),
            this.norm(data.getHorizontalSpeed(), 0.0, 20.0),
            this.norm(data.getVerticalSpeed(), -20.0, 20.0),
            this.norm(data.getYawDelta(), 0.0, 720.0),
            this.norm(data.getPitchDelta(), 0.0, 180.0),
            this.norm(data.getFallDamageRatio(), 0.0, 1.0),
            this.norm(data.getTimerDeviation(), 0.0, 5.0),
            this.norm(data.getScaffoldRatio(), 0.0, 1.0),
            this.norm(data.getMultiTargetRatio(), 0.0, 1.0),
            this.norm(combatVL, 0.0, 50.0),
            this.norm(movementVL, 0.0, 50.0),
            this.norm(playerVL, 0.0, 30.0),
            this.norm(data.getPing(), 0.0, 500.0)
         }
      );
   }

   private double norm(double v, double min, double max) {
      return max == min ? 0.0 : (v - min) / (max - min);
   }

   private void initWeights() {
      Random rng = new Random(42L);
      this.w1 = this.xavier(rng, 16, 32);
      this.b1 = new double[32];
      this.w2 = this.xavier(rng, 32, 16);
      this.b2 = new double[16];
      this.w3 = this.xavier(rng, 16, 2);
      this.b3 = new double[2];
      this.initMomentum();
   }

   private double[][] xavier(Random rng, int in, int out) {
      double s = Math.sqrt(2.0 / in);
      double[][] w = new double[in][out];

      for (int i = 0; i < in; i++) {
         for (int j = 0; j < out; j++) {
            w[i][j] = rng.nextGaussian() * s;
         }
      }

      return w;
   }

   private void initMomentum() {
      this.mw1 = new double[16][32];
      this.mw2 = new double[32][16];
      this.mw3 = new double[16][2];
      this.mb1 = new double[32];
      this.mb2 = new double[16];
      this.mb3 = new double[2];
   }

   public void saveModel() throws Exception {
      synchronized (this.bufferX) {
         this.flushBuffer();
         ensureParentDirectory(this.modelFile);
         File parent = this.modelFile.getParentFile();
         File temp = parent == null
            ? new File(this.modelFile.getName() + ".tmp")
            : new File(parent, this.modelFile.getName() + ".tmp");
         try (DataOutputStream d = new DataOutputStream(new BufferedOutputStream(new FileOutputStream(temp)))) {
            d.writeInt(MAGIC);
            d.writeInt(FORMAT_VERSION);
            d.writeInt(INPUT_FEATURES);
            d.writeInt(H1);
            d.writeInt(H2);
            d.writeInt(OUTPUT);
            d.writeInt(this.totalSamples);
            this.s2d(d, this.w1, 16, 32);
            this.s1d(d, this.b1, 32);
            this.s2d(d, this.w2, 32, 16);
            this.s1d(d, this.b2, 16);
            this.s2d(d, this.w3, 16, 2);
            this.s1d(d, this.b3, 2);
         }

         try {
            Files.move(temp.toPath(), this.modelFile.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
         } catch (AtomicMoveNotSupportedException ignored) {
            Files.move(temp.toPath(), this.modelFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
         }
      }
   }

   static void ensureParentDirectory(File file) throws IOException {
      File parent = file.getParentFile();
      if (parent != null && !parent.isDirectory() && !parent.mkdirs() && !parent.isDirectory()) {
         throw new IOException("Cannot create directory " + parent.getPath());
      }
   }

   private void loadModel() throws Exception {
      try (DataInputStream d = new DataInputStream(new BufferedInputStream(new FileInputStream(this.modelFile)))) {
         if (d.readInt() != MAGIC) {
            throw new IOException("no header; model written by an old plugin version");
         }

         if (d.readInt() != FORMAT_VERSION) {
            throw new IOException("format version mismatch");
         }

         if (d.readInt() != INPUT_FEATURES || d.readInt() != H1 || d.readInt() != H2 || d.readInt() != OUTPUT) {
            throw new IOException("architecture mismatch");
         }

         this.totalSamples = d.readInt();
         this.w1 = this.l2d(d, 16, 32);
         this.b1 = this.l1d(d, 32);
         this.w2 = this.l2d(d, 32, 16);
         this.b2 = this.l1d(d, 16);
         this.w3 = this.l2d(d, 16, 2);
         this.b3 = this.l1d(d, 2);
         this.initMomentum();
         this.validateWeights();
      }
   }

   private void validateWeights() throws IOException {
      for (double[][] matrix : new double[][][]{this.w1, this.w2, this.w3}) {
         for (double[] row : matrix) {
            for (double v : row) {
               if (!Double.isFinite(v)) {
                  throw new IOException("corrupted weights (NaN/Inf)");
               }
            }
         }
      }

      for (double[] bias : new double[][]{this.b1, this.b2, this.b3}) {
         for (double v : bias) {
            if (!Double.isFinite(v)) {
               throw new IOException("corrupted biases (NaN/Inf)");
            }
         }
      }
   }

   private void s2d(DataOutputStream d, double[][] w, int r, int c) throws IOException {
      for (int i = 0; i < r; i++) {
         for (int j = 0; j < c; j++) {
            d.writeDouble(w[i][j]);
         }
      }
   }

   private void s1d(DataOutputStream d, double[] w, int n) throws IOException {
      for (double v : w) {
         d.writeDouble(v);
      }
   }

   private double[][] l2d(DataInputStream d, int r, int c) throws IOException {
      double[][] w = new double[r][c];

      for (int i = 0; i < r; i++) {
         for (int j = 0; j < c; j++) {
            w[i][j] = d.readDouble();
         }
      }

      return w;
   }

   private double[] l1d(DataInputStream d, int n) throws IOException {
      double[] w = new double[n];

      for (int i = 0; i < n; i++) {
         w[i] = d.readDouble();
      }

      return w;
   }

   public int getTotalSamples() {
      return this.totalSamples;
   }

   public boolean isTrusted() {
      return this.realSamples >= 30;
   }

   public double getAccuracy() {
      return this.accuracy;
   }

   public int getPendingSamples() {
      synchronized (this.bufferX) {
         return this.bufferX.size();
      }
   }

   public boolean isModelSaved() {
      return this.modelFile.exists();
   }
}
