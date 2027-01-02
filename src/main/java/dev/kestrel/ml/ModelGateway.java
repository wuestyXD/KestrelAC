package dev.kestrel.ml;

import dev.kestrel.KestrelAC;
import dev.kestrel.data.PlayerData;
import dev.kestrel.ml.algorithms.AlgorithmEnsemble;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Bukkit;

public final class ModelGateway {
   private static final long REMOTE_CACHE_MS = 5000L;
   private final KestrelAC plugin;
   private final AlgorithmEnsemble algorithms;
   private final Map<UUID, RemoteSnapshot> remoteCache = new ConcurrentHashMap<>();
   private final java.util.Set<UUID> remotePending = ConcurrentHashMap.newKeySet();
   private volatile RemoteModelProvider remoteProvider;

   public ModelGateway(KestrelAC plugin) {
      this.plugin = plugin;
      this.algorithms = new AlgorithmEnsemble(plugin);
   }

   public double predictCheatProbability(PlayerData data) {
      if (!this.isRemoteProvider()) {
         return this.applyWatch(data, this.algorithms.score(data));
      }

      if (!Bukkit.isPrimaryThread()) {
         try {
            return this.applyWatch(data, this.remoteProvider().predictCheatProbability(data));
         } catch (RuntimeException exception) {
            this.logRemoteFailure(exception);
            return this.applyWatch(data, this.algorithms.score(data));
         }
      }

      UUID uuid = data.getUuid();
      double[] features = SessionFeatures.extract(data);
      long now = System.currentTimeMillis();
      RemoteSnapshot cached = this.remoteCache.get(uuid);
      if (cached != null && now - cached.timeMs() <= REMOTE_CACHE_MS) {
         return this.applyWatch(data, cached.probability());
      }

      if (this.remotePending.add(uuid)) {
         RemoteModelProvider provider = this.remoteProvider();
         Bukkit.getScheduler().runTaskAsynchronously(this.plugin, () -> {
            try {
               double probability = provider.predictCheatProbability(features);
               this.remoteCache.put(uuid, new RemoteSnapshot(probability, System.currentTimeMillis()));
            } catch (RuntimeException exception) {
               this.logRemoteFailure(exception);
            } finally {
               this.remotePending.remove(uuid);
            }
         });
      }

      double fallback = this.algorithms.score(data);
      return this.applyWatch(data, cached == null ? fallback : cached.probability());
   }

   private RemoteModelProvider remoteProvider() {
      RemoteModelProvider provider = this.remoteProvider;
      if (provider == null) {
         synchronized (this) {
            provider = this.remoteProvider;
            if (provider == null) {
               provider = new RemoteModelProvider(this.plugin);
               this.remoteProvider = provider;
            }
         }
      }

      return provider;
   }

   private void logRemoteFailure(RuntimeException exception) {
      if (this.plugin.getKestrelConfig().isDebug()) {
         this.plugin.getLogger().warning("[Model] Remote provider failed: " + exception.getMessage());
      }
   }

   private double applyWatch(PlayerData data, double probability) {
      double watch = data.getWatchLevel();
      if (watch <= 0.0) {
         return probability;
      }

      double boost = Math.min(0.35, watch / 100.0 * 0.35);
      return Math.min(1.0, probability + boost);
   }

   public String providerName() {
      return this.plugin.getKestrelConfig().getModelProvider();
   }

   public AlgorithmEnsemble getAlgorithms() {
      return this.algorithms;
   }

   public List<String> registeredAlgorithmIds() {
      return this.algorithms.registeredIds();
   }

   public List<String> enabledAlgorithmIds() {
      return this.algorithms.enabledIds();
   }

   public boolean isRemoteProvider() {
      String provider = this.providerName();
      return provider.equals("api") || provider.equals("remote") || provider.equals("http");
   }

   private record RemoteSnapshot(double probability, long timeMs) {
   }
}
