package dev.kestrel.ml;

import dev.kestrel.KestrelAC;
import dev.kestrel.data.PlayerData;
import java.io.File;
import java.util.Arrays;

public class LearningEngine {
   private static final double EPSILON = 0.0001;
   private static final int BASELINE_WEIGHT = 100;
   // Naive Bayes treats 16 correlated features as independent and overflows to 0/1.
   // Temperature scaling keeps the same ranking but gives readable intermediate probabilities.
   private static final double LOGIT_TEMPERATURE = 8.0;

   // Out-of-the-box priors in normalized SessionFeatures space.
   private static final double[] BASELINE_LEGIT_MEAN = new double[]{
      0.22, 0.08, 0.07, 0.52, 0.08, 0.38, 0.50, 0.12, 0.28, 0.28, 0.22, 0.12, 0.10, 0.08, 0.20, 0.03
   };
   private static final double[] BASELINE_LEGIT_VARIANCE = new double[]{
      0.0064, 0.0036, 0.0025, 0.0144, 0.0049, 0.0196, 0.0196, 0.0064,
      0.0144, 0.0196, 0.0144, 0.0064, 0.0100, 0.0064, 0.0225, 0.0016
   };
   private static final double[] BASELINE_CHEAT_MEAN = new double[]{
      0.58, 0.12, 0.28, 0.78, 0.42, 0.72, 0.78, 0.22, 0.48, 0.52, 0.42, 0.45, 0.15, 0.35, 0.20, 0.45
   };
   private static final double[] BASELINE_CHEAT_VARIANCE = new double[]{
      0.0144, 0.0100, 0.0324, 0.0144, 0.0400, 0.0324, 0.0225, 0.0225,
      0.0400, 0.0484, 0.0400, 0.0484, 0.0225, 0.0625, 0.0225, 0.0625
   };

   private final KestrelAC plugin;
   private final Boolean baselineOverride;
   private final SessionStore store;
   private final double[] cheatMean;
   private final double[] cheatVariance;
   private final double[] legitMean;
   private final double[] legitVariance;
   private int cheatCount;
   private int legitCount;
   private int realCheatCount;
   private int realLegitCount;
   private boolean trained;

   public LearningEngine(KestrelAC plugin, File file, int maxSamples) {
      this(plugin, file, maxSamples, null);
   }

   LearningEngine(KestrelAC plugin, File file, int maxSamples, Boolean baselineOverride) {
      this.plugin = plugin;
      this.baselineOverride = baselineOverride;
      this.store = new SessionStore(maxSamples, SessionFeatures.FEATURE_COUNT);
      this.cheatMean = new double[SessionFeatures.FEATURE_COUNT];
      this.cheatVariance = new double[SessionFeatures.FEATURE_COUNT];
      this.legitMean = new double[SessionFeatures.FEATURE_COUNT];
      this.legitVariance = new double[SessionFeatures.FEATURE_COUNT];
      Arrays.fill(this.cheatVariance, 1.0);
      Arrays.fill(this.legitVariance, 1.0);
      try {
         this.store.load(file);
      } catch (Exception exception) {
         if (this.plugin != null) {
            this.plugin.getLogger().warning("Learning model not loaded: " + exception.getMessage());
         }
      }

      this.retrain();
   }

   public int memoryBytes() {
      return (int)Math.min(Integer.MAX_VALUE, this.store.estimatedBytes());
   }

   public long memoryMb() {
      return (this.store.estimatedBytes() + 1048575L) / 1048576L;
   }

   public long memoryLimitMb() {
      return (this.store.memoryLimitBytes() + 1048575L) / 1048576L;
   }

   public int cheatSessions() {
      return this.store.cheatCount();
   }

   public int legitSessions() {
      return this.store.legitCount();
   }

   public int totalSessions() {
      return this.store.size();
   }

   public int totalSeen() {
      return this.store.totalSeen();
   }

   public LearningEngine(File file, int maxSamples) {
      this(null, file, maxSamples, null);
   }

   public synchronized boolean isTrusted() {
      int minimum = 20;
      if (this.plugin != null) {
         minimum = this.plugin.getKestrelConfig().getLearningMinSamples();
      }

      return this.realCheatCount >= minimum && this.realLegitCount >= minimum;
   }

   public boolean isBaselineActive() {
      return this.baselineActive();
   }

   private boolean baselineActive() {
      if (this.baselineOverride != null) {
         return this.baselineOverride;
      }

      return this.plugin != null && this.plugin.getKestrelConfig().isModelBaselineEnabled();
   }

   public synchronized boolean isTrained() {
      return this.trained;
   }

   public boolean getTrained() {
      return this.isTrained();
   }

   public long getMemoryUsage() {
      return this.memoryBytes();
   }

   public long getMemoryLimitMb() {
      return this.memoryLimitMb();
   }

   public long memoryUsage() {
      return this.memoryBytes();
   }

   public synchronized double predict(PlayerData data) {
      if (!this.isTrusted()) {
         return 0.5;
      }

      return this.predictFeatures(SessionFeatures.extract(data));
   }

   synchronized double predictFeatures(double[] features) {
      if (!this.isTrusted() || features == null || features.length != SessionFeatures.FEATURE_COUNT) {
         return 0.5;
      }

      // Equal class priors: session counts are unbalanced by design (one clean session per quit),
      // so raw class frequencies would bias predictions toward the majority class.
      double cheatLog = 0.0;
      double legitLog = 0.0;
      for (int i = 0; i < SessionFeatures.FEATURE_COUNT; i++) {
         cheatLog += gaussianLogLikelihood(features[i], this.cheatMean[i], this.cheatVariance[i]);
         legitLog += gaussianLogLikelihood(features[i], this.legitMean[i], this.legitVariance[i]);
      }

      double logit = (cheatLog - legitLog) / LOGIT_TEMPERATURE;
      double cheatProbability;
      if (logit >= 0.0) {
         cheatProbability = 1.0 / (1.0 + Math.exp(-logit));
      } else {
         double exp = Math.exp(logit);
         cheatProbability = exp / (1.0 + exp);
      }

      if (!Double.isFinite(cheatProbability)) {
         return 0.5;
      }

      return cheatProbability;
   }

   public synchronized void learn(PlayerData data, boolean cheat) {
      this.learnFeatures(SessionFeatures.extract(data), cheat);
   }

   public void learnSnapshot(double[] features, boolean cheat) {
      this.learnFeatures(features, cheat);
   }

   synchronized void learnFeatures(double[] features, boolean cheat) {
      if (features == null || features.length != SessionFeatures.FEATURE_COUNT) {
         return;
      }

      this.store.add(features, cheat);
      this.retrain();
   }

   public synchronized void clear() {
      this.store.clear();
      this.retrain();
   }

   public synchronized void reset() {
      this.clear();
   }

   private synchronized void retrain() {
      double[] cheatSum = this.store.classSum(true);
      double[] cheatSq = this.store.classSquareSum(true);
      double[] legitSum = this.store.classSum(false);
      double[] legitSq = this.store.classSquareSum(false);
      double realCheat = (double)this.store.cheatCount();
      double realLegit = (double)this.store.legitCount();
      this.realCheatCount = this.store.cheatCount();
      this.realLegitCount = this.store.legitCount();
      boolean baseline = this.baselineActive();
      int minSamples = this.plugin != null ? this.plugin.getKestrelConfig().getLearningMinSamples() : 20;
      double baselineWeight = baseline ? baselineWeight(this.realCheatCount, this.realLegitCount, minSamples) : 0.0;
      double cheatTotal = realCheat + baselineWeight;
      double legitTotal = realLegit + baselineWeight;
      this.cheatCount = (int)Math.round(cheatTotal);
      this.legitCount = (int)Math.round(legitTotal);
      if (cheatTotal <= 0.0 || legitTotal <= 0.0) {
         this.trained = false;
         return;
      }

      for (int i = 0; i < SessionFeatures.FEATURE_COUNT; i++) {
         double cSum = cheatSum[i];
         double cSq = cheatSq[i];
         double lSum = legitSum[i];
         double lSq = legitSq[i];
         if (baselineWeight > 0.0) {
            cSum += BASELINE_CHEAT_MEAN[i] * baselineWeight;
            cSq += (BASELINE_CHEAT_VARIANCE[i] + BASELINE_CHEAT_MEAN[i] * BASELINE_CHEAT_MEAN[i]) * baselineWeight;
            lSum += BASELINE_LEGIT_MEAN[i] * baselineWeight;
            lSq += (BASELINE_LEGIT_VARIANCE[i] + BASELINE_LEGIT_MEAN[i] * BASELINE_LEGIT_MEAN[i]) * baselineWeight;
         }

         this.cheatMean[i] = cSum / cheatTotal;
         this.legitMean[i] = lSum / legitTotal;
         this.cheatVariance[i] = Math.max(EPSILON, cSq / cheatTotal - this.cheatMean[i] * this.cheatMean[i]);
         this.legitVariance[i] = Math.max(EPSILON, lSq / legitTotal - this.legitMean[i] * this.legitMean[i]);
      }

      this.trained = true;
   }

   static double baselineWeight(int realCheatSessions, int realLegitSessions) {
      return baselineWeight(realCheatSessions, realLegitSessions, 20);
   }

   static double baselineWeight(int realCheatSessions, int realLegitSessions, int minSamples) {
      if (minSamples <= 0) {
         return 0.0;
      }

      int smaller = Math.max(0, Math.min(realCheatSessions, realLegitSessions));
      double progress = (double)smaller / (double)minSamples;
      return Math.max(0.0, (double)BASELINE_WEIGHT * (1.0 - progress));
   }

   private double gaussianLogLikelihood(double value, double mean, double variance) {
      return -0.5 * Math.log(2.0 * Math.PI * variance) - (value - mean) * (value - mean) / (2.0 * variance);
   }

   public int getTotalSessions() {
      return this.totalSessions();
   }

   public int getTotalSeen() {
      return this.totalSeen();
   }

   public int getCheatSessions() {
      return this.cheatSessions();
   }

   public int getLegitSessions() {
      return this.legitSessions();
   }

   public long getMemoryBytes() {
      return this.memoryBytes();
   }

   public void train(PlayerData data, boolean cheat) {
      this.learn(data, cheat);
   }

   public double predictCheatProbability(PlayerData data) {
      return this.predict(data);
   }

   public void exportCsv(File file) throws Exception {
      this.store.exportCsv(file);
   }

   public void save(File file) throws Exception {
      this.store.save(file);
   }
}
