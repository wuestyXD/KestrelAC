package dev.kestrel.ml;

import java.io.BufferedWriter;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.FileWriter;
import java.io.IOException;
import java.io.PrintWriter;
import java.util.concurrent.locks.ReentrantLock;

public final class SessionStore {
   private static final int MAGIC = 0x53455344;
   private static final int VERSION = 1;
   private static final int INITIAL_CAPACITY = 16;
   private final int featureCount;
   private final int maxCapacity;
   private int allocatedCapacity;
   private final ReentrantLock lock = new ReentrantLock();
   private double[] features;
   private byte[] labels;
   private final double[] cheatSum;
   private final double[] cheatSq;
   private final double[] legitSum;
   private final double[] legitSq;
   private int count;
   private int cheatCount;
   private int legitCount;
   private int writeIndex;
   private int totalSeen;

   public SessionStore(int capacity, int featureCount) {
      if (capacity < 1) {
         throw new IllegalArgumentException("capacity");
      }

      if (featureCount < 1) {
         throw new IllegalArgumentException("featureCount");
      }

      this.maxCapacity = capacity;
      this.featureCount = featureCount;
      this.allocatedCapacity = Math.min(capacity, INITIAL_CAPACITY);
      this.features = new double[this.allocatedCapacity * featureCount];
      this.labels = new byte[this.allocatedCapacity];
      this.cheatSum = new double[featureCount];
      this.cheatSq = new double[featureCount];
      this.legitSum = new double[featureCount];
      this.legitSq = new double[featureCount];
   }

   public synchronized int size() {
      return this.count;
   }

   public synchronized int cheatCount() {
      return this.cheatCount;
   }

   public synchronized int legitCount() {
      return this.legitCount;
   }

   public synchronized int totalSeen() {
      return this.totalSeen;
   }

   public synchronized int getCapacity() {
      return this.maxCapacity;
   }

   public synchronized int getAllocatedCapacity() {
      return this.allocatedCapacity;
   }

   public synchronized long getEstimatedBytes() {
      return this.estimatedBytes();
   }

   public synchronized void addSample(double[] feature, boolean cheat) {
      this.add(feature, cheat);
   }

   public synchronized long estimatedBytes() {
      return (long)(this.allocatedCapacity * SessionFeatures.bytesPerSample());
   }

   public synchronized long memoryLimitBytes() {
      return (long)(this.maxCapacity * SessionFeatures.bytesPerSample());
   }

   public synchronized void add(double[] feature, boolean cheat) {
      if (feature == null || feature.length != this.featureCount) {
         return;
      }

      if (this.count == this.allocatedCapacity && this.allocatedCapacity < this.maxCapacity) {
         this.grow();
      }

      int index = this.writeIndex;
      if (this.count == this.maxCapacity) {
         byte old = this.labels[index];
         int oldOffset = index * this.featureCount;
         if (old == 1) {
            this.cheatCount--;
            this.removeSums(this.cheatSum, this.cheatSq, oldOffset);
         } else {
            this.legitCount--;
            this.removeSums(this.legitSum, this.legitSq, oldOffset);
         }
      }

      int offset = index * this.featureCount;
      for (int i = 0; i < this.featureCount; i++) {
         this.features[offset + i] = feature[i];
      }

      this.addSums(cheat, offset);
      this.labels[index] = cheat ? (byte)1 : (byte)0;
      this.totalSeen++;
      if (this.count < this.maxCapacity) {
         this.count++;
      }

      if (cheat) {
         this.cheatCount++;
      } else {
         this.legitCount++;
      }

      this.writeIndex = (this.writeIndex + 1) % this.allocatedCapacity;
   }

   private void grow() {
      int newCapacity = Math.min(this.maxCapacity, this.allocatedCapacity * 2);
      double[] newFeatures = new double[newCapacity * this.featureCount];
      byte[] newLabels = new byte[newCapacity];
      System.arraycopy(this.features, 0, newFeatures, 0, this.count * this.featureCount);
      System.arraycopy(this.labels, 0, newLabels, 0, this.count);
      this.features = newFeatures;
      this.labels = newLabels;
      this.allocatedCapacity = newCapacity;
   }

   public synchronized void clear() {
      this.count = 0;
      this.cheatCount = 0;
      this.legitCount = 0;
      this.writeIndex = 0;
      this.totalSeen = 0;
      java.util.Arrays.fill(this.cheatSum, 0.0);
      java.util.Arrays.fill(this.cheatSq, 0.0);
      java.util.Arrays.fill(this.legitSum, 0.0);
      java.util.Arrays.fill(this.legitSq, 0.0);
      this.allocatedCapacity = Math.min(this.maxCapacity, INITIAL_CAPACITY);
      this.features = new double[this.allocatedCapacity * this.featureCount];
      this.labels = new byte[this.allocatedCapacity];
   }

   public synchronized double[] classSum(boolean cheat) {
      return (cheat ? this.cheatSum : this.legitSum).clone();
   }

   public synchronized double[] classSquareSum(boolean cheat) {
      return (cheat ? this.cheatSq : this.legitSq).clone();
   }

   private void addSums(boolean cheat, int offset) {
      double[] sum = cheat ? this.cheatSum : this.legitSum;
      double[] square = cheat ? this.cheatSq : this.legitSq;
      for (int i = 0; i < this.featureCount; i++) {
         double value = this.features[offset + i];
         sum[i] += value;
         square[i] += value * value;
      }
   }

   private void removeSums(double[] sum, double[] square, int offset) {
      for (int i = 0; i < this.featureCount; i++) {
         double value = this.features[offset + i];
         sum[i] -= value;
         square[i] -= value * value;
      }
   }

   public synchronized void forEach(SessionVisitor visitor) {
      int start = this.count == this.maxCapacity && this.totalSeen > this.maxCapacity ? this.writeIndex : 0;
      for (int n = 0; n < this.count; n++) {
         int i = (start + n) % this.allocatedCapacity;
         int offset = i * this.featureCount;
         double[] values = new double[this.featureCount];
         System.arraycopy(this.features, offset, values, 0, this.featureCount);
         visitor.visit(values, this.labels[i] == 1);
      }
   }

   public synchronized void save(File file) throws IOException {
      File parent = file.getParentFile();
      if (parent != null) {
         parent.mkdirs();
      }

      File temp = parent == null
         ? new File(file.getName() + ".tmp")
         : new File(parent, file.getName() + ".tmp");
      try (DataOutputStream out = new DataOutputStream(new java.io.BufferedOutputStream(new FileOutputStream(temp)))) {
         out.writeInt(MAGIC);
         out.writeInt(VERSION);
         out.writeInt(this.featureCount);
         out.writeInt(this.count);
         out.writeInt(this.totalSeen);
         int saveStart = this.count == this.maxCapacity && this.totalSeen > this.maxCapacity ? this.writeIndex : 0;
         for (int n = 0; n < this.count; n++) {
            int i = (saveStart + n) % this.allocatedCapacity;
            int offset = i * this.featureCount;
            for (int j = 0; j < this.featureCount; j++) {
               out.writeDouble(this.features[offset + j]);
            }

            out.writeByte(this.labels[i]);
         }
      }

      if (file.exists()) {
         file.delete();
      }

      if (!temp.renameTo(file)) {
         throw new IOException("rename failed");
      }
   }

   public synchronized void exportCsv(File file) throws IOException {
      File parent = file.getParentFile();
      if (parent != null) {
         parent.mkdirs();
      }

      try (PrintWriter out = new PrintWriter(new BufferedWriter(new FileWriter(file)))) {
         StringBuilder header = new StringBuilder("cheat");
         for (String name : SessionFeatures.FEATURE_NAMES) {
            header.append(',').append(name);
         }

         out.println(header);
         this.forEach((features, cheat) -> {
            StringBuilder line = new StringBuilder(cheat ? "1" : "0");
            for (double value : features) {
               line.append(',').append(value);
            }

            out.println(line);
         });
      }
   }

   public synchronized void load(File file) throws IOException {
      if (!file.exists()) {
         return;
      }

      try (DataInputStream in = new DataInputStream(new java.io.BufferedInputStream(new FileInputStream(file)))) {
         if (in.readInt() != MAGIC) {
            throw new IOException("invalid magic");
         }

         if (in.readInt() != VERSION) {
            throw new IOException("format version mismatch");
         }

         int featureCount = in.readInt();
         int count = in.readInt();
         int totalSeen = in.readInt();
         if (featureCount != this.featureCount || count < 0 || count > this.maxCapacity) {
            throw new IOException("incompatible store");
         }

         this.clear();
         for (int i = 0; i < count; i++) {
            double[] values = new double[this.featureCount];
            for (int j = 0; j < this.featureCount; j++) {
               values[j] = in.readDouble();
            }

            boolean cheat = in.readByte() == 1;
            this.add(values, cheat);
         }

         this.totalSeen = Math.max(this.totalSeen, totalSeen);
      }
   }

   public interface SessionVisitor {
      void visit(double[] features, boolean cheat);
   }
}