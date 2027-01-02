package dev.kestrel.integration;

import be.seeseemelk.mockbukkit.ChunkMock;
import be.seeseemelk.mockbukkit.Coordinate;
import be.seeseemelk.mockbukkit.WorldMock;
import be.seeseemelk.mockbukkit.block.BlockMock;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import org.bukkit.ChunkSnapshot;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

/**
 * MockBukkit world with the parts the visibility managers need implemented: block ray tracing
 * and one loadable chunk whose snapshot supports highest-block lookup.
 */
final class TestWorld extends WorldMock {
   private final Map<Long, TestChunk> chunks = new HashMap<>();
   private final Set<Long> loadedChunks = new HashSet<>();
   private final AtomicInteger rayTraces = new AtomicInteger();

   TestWorld() {
      super(Material.STONE, 0, 128, 64);
      this.setName("kestrel_test");
      this.loadedChunks.add(chunkKey(0, 0));
   }

   void markChunkLoaded(int x, int z) {
      long key = chunkKey(x, z);
      this.loadedChunks.add(key);
      this.getChunkAt(x, z);
   }

   @Override
   public ChunkMock getChunkAt(int x, int z) {
      return this.chunks.computeIfAbsent(chunkKey(x, z), key -> new TestChunk(this, x, z));
   }

   @Override
   public boolean isChunkLoaded(int x, int z) {
      return this.loadedChunks.contains(chunkKey(x, z));
   }

   int rayTraceCount() {
      return this.rayTraces.get();
   }

   private static long chunkKey(int x, int z) {
      return ((long)x << 32) ^ (z & 0xffffffffL);
   }

   @Override
   public RayTraceResult rayTraceBlocks(
      Location start, Vector direction, double maxDistance, FluidCollisionMode fluid, boolean ignorePassable
   ) {
      double length = direction.length();
      if (length < 1.0E-9 || maxDistance <= 0.0) {
         return null;
      }

      this.rayTraces.incrementAndGet();
      double dirX = direction.getX() / length;
      double dirY = direction.getY() / length;
      double dirZ = direction.getZ() / length;
      double limit = Math.min(maxDistance, length);
      int blockX = (int)Math.floor(start.getX());
      int blockY = (int)Math.floor(start.getY());
      int blockZ = (int)Math.floor(start.getZ());
      int stepX = dirX > 0.0 ? 1 : (dirX < 0.0 ? -1 : 0);
      int stepY = dirY > 0.0 ? 1 : (dirY < 0.0 ? -1 : 0);
      int stepZ = dirZ > 0.0 ? 1 : (dirZ < 0.0 ? -1 : 0);
      double tDeltaX = stepX == 0 ? Double.POSITIVE_INFINITY : Math.abs(1.0 / dirX);
      double tDeltaY = stepY == 0 ? Double.POSITIVE_INFINITY : Math.abs(1.0 / dirY);
      double tDeltaZ = stepZ == 0 ? Double.POSITIVE_INFINITY : Math.abs(1.0 / dirZ);
      double tMaxX = stepX == 0 ? Double.POSITIVE_INFINITY : this.firstBoundary(start.getX(), dirX, blockX, stepX);
      double tMaxY = stepY == 0 ? Double.POSITIVE_INFINITY : this.firstBoundary(start.getY(), dirY, blockY, stepY);
      double tMaxZ = stepZ == 0 ? Double.POSITIVE_INFINITY : this.firstBoundary(start.getZ(), dirZ, blockZ, stepZ);
      double distance = 0.0;
      for (int guard = 0; guard < 4096 && distance <= limit; guard++) {
         Block block = this.getBlockAt(blockX, blockY, blockZ);
         Material type = block.getType();
         if (!type.isAir() && (type.isSolid() || type.isOccluding())) {
            Vector hit = new Vector(
               start.getX() + dirX * Math.max(0.0, distance),
               start.getY() + dirY * Math.max(0.0, distance),
               start.getZ() + dirZ * Math.max(0.0, distance)
            );
            return new RayTraceResult(hit, block, BlockFace.UP);
         }

         if (tMaxX <= tMaxY && tMaxX <= tMaxZ) {
            distance = tMaxX;
            tMaxX += tDeltaX;
            blockX += stepX;
         } else if (tMaxY <= tMaxZ) {
            distance = tMaxY;
            tMaxY += tDeltaY;
            blockY += stepY;
         } else {
            distance = tMaxZ;
            tMaxZ += tDeltaZ;
            blockZ += stepZ;
         }
      }

      return null;
   }

   private double firstBoundary(double origin, double dir, int block, int step) {
      return (step > 0 ? block + 1.0 - origin : block - origin) / dir;
   }

   private static final class TestChunk extends ChunkMock {
      private final TestWorld testWorld;

      TestChunk(TestWorld world, int x, int z) {
         super(world, x, z);
         this.testWorld = world;
      }

      @Override
      public ChunkSnapshot getChunkSnapshot(boolean includeMaxBlockY, boolean includeBiome, boolean includeBiomeTempRain) {
         return (ChunkSnapshot)Proxy.newProxyInstance(
            ChunkSnapshot.class.getClassLoader(),
            new Class<?>[]{ChunkSnapshot.class},
            (proxy, method, args) -> {
               switch (method.getName()) {
                  case "getX":
                     return this.getX();
                  case "getZ":
                     return this.getZ();
                  case "getWorldName":
                     return this.testWorld.getName();
                  case "getHighestBlockYAt":
                     return this.highestBlockY((Integer)args[0], (Integer)args[1]);
                  case "getBlockType":
                     return this.testWorld
                        .getBlockAt((this.getX() << 4) + (Integer)args[0], (Integer)args[1], (this.getZ() << 4) + (Integer)args[2])
                        .getType();
                  case "getBlockData":
                     return this.testWorld
                        .getBlockAt((this.getX() << 4) + (Integer)args[0], (Integer)args[1], (this.getZ() << 4) + (Integer)args[2])
                        .getBlockData();
                  case "toString":
                     return "TestChunkSnapshot(" + this.getX() + "," + this.getZ() + ")";
                  case "hashCode":
                     return System.identityHashCode(proxy);
                  case "equals":
                     return proxy == args[0];
                  default:
                     Class<?> type = method.getReturnType();
                     if (!type.isPrimitive()) {
                        return null;
                     }

                     if (type == boolean.class) {
                        return false;
                     }

                     if (type == int.class) {
                        return 0;
                     }

                     if (type == long.class) {
                        return 0L;
                     }

                     if (type == double.class) {
                        return 0.0;
                     }

                     if (type == float.class) {
                        return 0.0F;
                     }

                     if (type == short.class) {
                        return (short)0;
                     }

                     if (type == byte.class) {
                        return (byte)0;
                     }

                     return '\0';
               }
            }
         );
      }

      private int highestBlockY(int localX, int localZ) {
         int worldX = (this.getX() << 4) + localX;
         int worldZ = (this.getZ() << 4) + localZ;
         for (int y = this.testWorld.getMaxHeight() - 1; y >= this.testWorld.getMinHeight(); y--) {
            if (!this.testWorld.getBlockAt(worldX, y, worldZ).getType().isAir()) {
               return y;
            }
         }

         return this.testWorld.getMinHeight();
      }
   }
}
