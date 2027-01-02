package dev.kestrel.ml.algorithms;

import dev.kestrel.data.PlayerData;

public interface DetectionAlgorithm {
   String id();

   boolean isReady(PlayerData data);

   double score(PlayerData data);
}
