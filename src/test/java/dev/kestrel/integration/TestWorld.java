package dev.kestrel.integration;

import be.seeseemelk.mockbukkit.ChunkMock;
import be.seeseemelk.mockbukkit.Coordinate;
import be.seeseemelk.mockbukkit.WorldMock;
import be.seeseemelk.mockbukkit.block.BlockMock;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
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

   TestWorld() {
      super(Material.STONE, 0, 128, 64);
      this.setName("kestrel_test");
   }

   @Override
   public ChunkMock getChunkAt(int x, int z) {
      return this.chunks.computeIfAbsent(((long)x << 32) ^ (z & 0xffffffffL), key -> new TestChunk(this, x, z));
   }

   @Override
   public boolean isChunkLoaded(int x, int z) {
      return x == 0 && z == 0;
   }

   @Override
   public RayTraceResult rayTraceBlocks(
      Location start, Vector direction, double maxDistance, FluidCollisionMode fluid, boolean ignorePassable
   ) {
      double length = direction.length();
      if (length < 1.0E-9 || maxDistance <= 0.0) {
         return null;
      }

      Vector step = direction.clone().multiply(1.0 / length);
      double limit = Math.min(maxDistance, length);
      for (double distance = 0.0; distance <= limit + 1.0E-6; distance += 0.05) {
         double x = start.getX() + step.getX() * distance;
         double y = start.getY() + step.getY() * distance;
         double z = start.getZ() + step.getZ() * distance;
         Block block = this.getBlockAt((int)Math.floor(x), (int)Math.floor(y), (int)Math.floor(z));
         Material type = block.getType();
         if (!type.isAir() && (type.isSolid() || type.isOccluding())) {
            return new RayTraceResult(new Vector(x, y, z), block, BlockFace.UP);
         }
      }

      return null;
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
