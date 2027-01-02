package dev.kestrel.checks.movement;

@FunctionalInterface
interface PhaseBlockProbe {
   PhaseBlockSample sample(int blockX, int blockY, int blockZ);
}
