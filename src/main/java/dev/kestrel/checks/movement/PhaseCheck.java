package dev.kestrel.checks.movement;

import dev.kestrel.KestrelAC;
import dev.kestrel.checks.BaseCheck;
import dev.kestrel.checks.CheckRules;
import dev.kestrel.data.PlayerData;
import dev.kestrel.prediction.CollisionPredictor;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;
import org.bukkit.entity.Pose;
import org.bukkit.util.BoundingBox;

public class PhaseCheck extends BaseCheck {
   private static final double HALF_WIDTH = 0.299;
   private static final int MAX_SHAPE_CACHE = 512;
   private static final long SHAPE_CACHE_MS = 1000L;
   private final Map<ShapeKey, CachedShape> shapeCache = new HashMap<>();

   public PhaseCheck(KestrelAC plugin) {
      super(plugin, "Phase", "Movement");
   }

   public void check(Player player, PlayerData data, Location to, boolean onGround) {
      if (!this.isEnabled("phase")) {
         return;
      }

      if (player.getGameMode() == GameMode.CREATIVE || player.getGameMode() == GameMode.SPECTATOR) {
         return;
      }

      long now = System.currentTimeMillis();
      if (this.isLagging(data)
         || player.isFlying()
         || player.isGliding()
         || player.isInsideVehicle()
         || data.isTeleportGrace(now, this.plugin.getKestrelConfig().getTeleportGraceMs())
         || data.isVelocityGrace(now, this.plugin.getKestrelConfig().getVelocityGraceMs())) {
         data.setPhaseTicks(0);
         return;
      }

      if (player.isInWater()
         || player.isInLava()
         || player.isClimbing()
         || player.isSwimming()
         || player.getPose() == Pose.SWIMMING
         || player.getPose() == Pose.FALL_FLYING) {
         data.setPhaseTicks(0);
         return;
      }

      String inside = this.solidBlockInHitbox(player, to);
      if (inside == null) {
         data.setPhaseTicks(0);
         return;
      }

      data.setPhaseTicks(data.getPhaseTicks() + 1);
      int minTicks = this.plugin.getKestrelConfig().getMinPhaseTicks();
      if (data.getPhaseTicks() > minTicks) {
         this.flag(player, data, "inside=" + inside, 5);
         data.setPhaseTicks(0);
      }
   }

   private String solidBlockInHitbox(Player player, Location location) {
      World world = location.getWorld();
      if (world == null) {
         return null;
      }

      double height = CheckRules.phaseHeight(player.getHeight(), player.isSwimming() || player.getPose() == Pose.SWIMMING);
      double halfWidth = Math.max(0.1, (player.getWidth() > 0.0 ? player.getWidth() * 0.5 : 0.3) - 0.001);
      return solidBlockInHitbox(
         location.getX(), location.getY(), location.getZ(), halfWidth, height,
         (blockX, blockY, blockZ) -> this.sampleBlock(world, blockX, blockY, blockZ)
      );
   }

   static String solidBlockInHitbox(double x, double y, double z, double halfWidth, double height, PhaseBlockProbe probe) {
      if (probe == null) {
         return null;
      }

      double minY = y + 0.001;
      double maxY = y + Math.max(0.2, height - 0.001);
      BoundingBox playerBox = new BoundingBox(x - halfWidth, minY, z - halfWidth, x + halfWidth, maxY, z + halfWidth);
      int minX = (int)Math.floor(playerBox.getMinX());
      int maxX = (int)Math.floor(playerBox.getMaxX());
      int minBlockY = (int)Math.floor(minY);
      int maxBlockY = (int)Math.floor(maxY);
      int minZ = (int)Math.floor(playerBox.getMinZ());
      int maxZ = (int)Math.floor(playerBox.getMaxZ());
      for (int blockX = minX; blockX <= maxX; blockX++) {
         for (int blockY = minBlockY; blockY <= maxBlockY; blockY++) {
            for (int blockZ = minZ; blockZ <= maxZ; blockZ++) {
               if (!playerBox.overlaps(new BoundingBox(blockX, blockY, blockZ, blockX + 1, blockY + 1, blockZ + 1))) {
                  continue;
               }

               PhaseBlockSample sample = probe.sample(blockX, blockY, blockZ);
               if (sample == null || sample.passThrough()) {
                  continue;
               }

               if (sample.occluding()) {
                  return sample.name();
               }

               if (CollisionPredictor.overlapsShiftedAny(playerBox, sample.collisionBoxes(), blockX, blockY, blockZ)) {
                  return sample.name();
               }
            }
         }
      }

      return null;
   }

   private PhaseBlockSample sampleBlock(World world, int x, int y, int z) {
      Block block = world.getBlockAt(x, y, z);
      Material material = block.getType();
      if (material.isAir() || isSoftPassable(material)) {
         return PhaseBlockSample.passThroughBlock();
      }

      if (material.isOccluding()) {
         return PhaseBlockSample.occluding(material.name());
      }

      return new PhaseBlockSample(material.name(), false, false, this.collisionBoxes(block));
   }

   private List<BoundingBox> collisionBoxes(Block block) {
      if (block.getWorld() == null) {
         return List.of();
      }

      BlockData data = block.getBlockData();
      ShapeKey key = new ShapeKey(block.getWorld().getUID(), block.getX(), block.getY(), block.getZ());
      long now = System.currentTimeMillis();
      CachedShape cached = this.shapeCache.get(key);
      if (cached != null && cached.data().equals(data) && now - cached.timeMs() <= SHAPE_CACHE_MS) {
         return cached.boxes();
      }

      List<BoundingBox> boxes = new ArrayList<>();
      for (BoundingBox box : block.getCollisionShape().getBoundingBoxes()) {
         boxes.add(box.clone());
      }

      List<BoundingBox> immutable = List.copyOf(boxes);
      if (this.shapeCache.size() >= MAX_SHAPE_CACHE) {
         this.shapeCache.clear();
      }

      this.shapeCache.put(key, new CachedShape(data, immutable, now));
      return immutable;
   }

   private record ShapeKey(UUID worldId, int x, int y, int z) {
   }

   private record CachedShape(BlockData data, List<BoundingBox> boxes, long timeMs) {
   }

   private static boolean isSoftPassable(Material material) {
      return material == Material.WATER
         || material == Material.LAVA
         || material == Material.COBWEB
         || material == Material.SNOW
         || material == Material.POWDER_SNOW
         || material == Material.SWEET_BERRY_BUSH
         || material == Material.BUBBLE_COLUMN
         || material.name().contains("SCAFFOLD");
   }

}
