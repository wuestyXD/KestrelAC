package dev.kestrel.network;

import dev.kestrel.KestrelAC;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.Chest;
import org.bukkit.block.Container;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.scheduler.BukkitTask;

public final class AntiEspManager implements Listener {
   private final KestrelAC plugin;
   private final Map<UUID, Set<BlockLocation>> hidden = new ConcurrentHashMap<>();
   private final Map<UUID, Map<Long, Set<BlockLocation>>> containersByWorld = new ConcurrentHashMap<>();
   private final Map<UUID, Long> lastResend = new ConcurrentHashMap<>();
   private final Map<UUID, Long> lastViewerChunk = new ConcurrentHashMap<>();
   private final Map<UUID, ViewerState> viewerStates = new ConcurrentHashMap<>();
   private final Map<UUID, Long> lastForcedRefresh = new ConcurrentHashMap<>();
   private final Set<UUID> pendingInvalidation = ConcurrentHashMap.newKeySet();
   private final Map<UUID, Set<BlockLocation>> pendingBlockChanges = new HashMap<>();
   private final Map<UUID, CachedViewerContainers> viewerContainersCache = new ConcurrentHashMap<>();
   private long containerVersion = 0L;
   private boolean disabledReset = false;
   private volatile Material replacement;
   private volatile BlockData replacementData;
   private volatile boolean hideChests;
   private volatile boolean hideOther;
   private BukkitTask task;

   public AntiEspManager(KestrelAC plugin) {
      this.plugin = plugin;
      this.replacement = plugin.getKestrelConfig().getAntiEspReplacement();
      this.replacementData = this.replacement.createBlockData();
      this.hideChests = plugin.getKestrelConfig().isAntiEspHideChests();
      this.hideOther = plugin.getKestrelConfig().isAntiEspHideOtherContainers();
   }

   public void start() {
      this.indexLoadedChunks();
      Bukkit.getPluginManager().registerEvents(this, this.plugin);
      long interval = Math.max(1, this.plugin.getKestrelConfig().getAntiEspIntervalTicks());
      this.task = Bukkit.getScheduler().runTaskTimer(this.plugin, this::update, 0L, interval);
   }

   public void stop() {
      if (this.task != null) {
         this.task.cancel();
         this.task = null;
      }

      this.restoreAll();
      this.hidden.clear();
      this.containersByWorld.clear();
      this.lastResend.clear();
      this.lastViewerChunk.clear();
      this.viewerStates.clear();
      this.pendingBlockChanges.clear();
      this.viewerContainersCache.clear();
   }

   private void indexLoadedChunks() {
      for (World world : Bukkit.getWorlds()) {
         for (Chunk chunk : world.getLoadedChunks()) {
            this.indexChunk(chunk);
         }
      }
   }

   private void indexChunk(Chunk chunk) {
      if (chunk == null || chunk.getWorld() == null) {
         return;
      }

      Map<Long, Set<BlockLocation>> worldIndex = this.containersByWorld.computeIfAbsent(chunk.getWorld().getUID(), key -> new ConcurrentHashMap<>());
      long chunkKey = chunkKey(chunk.getX(), chunk.getZ());
      Set<BlockLocation> keys = null;
      boolean added = false;
      for (BlockState state : chunk.getTileEntities()) {
         Block block = state.getBlock();
         if (!this.isTrackedContainer(block, state)) {
            continue;
         }

         if (keys == null) {
            keys = worldIndex.computeIfAbsent(chunkKey, key -> new HashSet<>());
         }

         if (keys.add(BlockLocation.from(block))) {
            added = true;
         }
      }

      if (added) {
         this.containerVersion++;
      }
   }

   private void unindexChunk(Chunk chunk) {
      if (chunk == null || chunk.getWorld() == null) {
         return;
      }

      Map<Long, Set<BlockLocation>> worldIndex = this.containersByWorld.get(chunk.getWorld().getUID());
      if (worldIndex == null) {
         return;
      }

      Set<BlockLocation> removed = worldIndex.remove(chunkKey(chunk.getX(), chunk.getZ()));
      if (removed != null && !removed.isEmpty()) {
         this.containerVersion++;
         for (Set<BlockLocation> viewerHidden : this.hidden.values()) {
            viewerHidden.removeAll(removed);
         }
      }
   }

   @EventHandler
   public void onChunkLoad(ChunkLoadEvent event) {
      if (this.plugin.getKestrelConfig().isAntiEspEnabled()) {
         this.indexChunk(event.getChunk());
         this.invalidateNearChunk(event.getChunk());
      }
   }

   @EventHandler
   public void onChunkUnload(ChunkUnloadEvent event) {
      this.unindexChunk(event.getChunk());
   }

   @EventHandler
   public void onBlockPlace(BlockPlaceEvent event) {
      if (this.plugin.getKestrelConfig().isAntiEspEnabled()) {
         Block placed = event.getBlockPlaced();
         this.addIndexed(placed);
         if (this.canAffectOcclusion(placed.getType())) {
            this.queueBlockChange(placed.getLocation());
         }
      }
   }

   private void addIndexed(Block block) {
      if (block == null) {
         return;
      }

      BlockState state = block.getState();
      if (!this.isTrackedContainer(block, state)) {
         return;
      }

      Map<Long, Set<BlockLocation>> worldIndex = this.containersByWorld.computeIfAbsent(block.getWorld().getUID(), key -> new ConcurrentHashMap<>());
      long chunkKey = chunkKey(block.getX() >> 4, block.getZ() >> 4);
      if (worldIndex.computeIfAbsent(chunkKey, key -> new HashSet<>()).add(BlockLocation.from(block))) {
         this.containerVersion++;
      }
   }

   @EventHandler
   public void onBlockBreak(BlockBreakEvent event) {
      if (!this.plugin.getKestrelConfig().isAntiEspEnabled()) {
         return;
      }

      Block block = event.getBlock();
      boolean removedContainer = this.removeIndexed(block);
      if (removedContainer) {
         this.invalidateNear(block.getLocation());
      }

      this.queueBlockChange(block.getLocation());
   }

   @EventHandler
   public void onBlockExplode(BlockExplodeEvent event) {
      this.handleExplosion(event.blockList());
   }

   @EventHandler
   public void onEntityExplode(EntityExplodeEvent event) {
      this.handleExplosion(event.blockList());
   }

   private void handleExplosion(Collection<Block> blocks) {
      if (!this.plugin.getKestrelConfig().isAntiEspEnabled() || blocks.isEmpty()) {
         return;
      }

      for (Block block : blocks) {
         if (this.removeIndexed(block)) {
            this.invalidateNear(block.getLocation());
         }

         if (this.canAffectOcclusion(block.getType())) {
            this.queueBlockChange(block.getLocation());
         }
      }
   }

   @EventHandler
   public void onEntityChangeBlock(EntityChangeBlockEvent event) {
      if (this.plugin.getKestrelConfig().isAntiEspEnabled()) {
         this.scheduleContainerRefresh(event.getBlock().getLocation());
      }
   }

   @EventHandler
   public void onPistonExtend(BlockPistonExtendEvent event) {
      if (!this.plugin.getKestrelConfig().isAntiEspEnabled()) {
         return;
      }

      this.queueBlockChange(event.getBlock().getLocation());
      for (Block block : event.getBlocks()) {
         this.queueBlockChange(block.getLocation());
         this.queueBlockChange(block.getRelative(event.getDirection()).getLocation());
         this.scheduleContainerRefresh(block.getLocation());
         this.scheduleContainerRefresh(block.getRelative(event.getDirection()).getLocation());
      }
   }

   @EventHandler
   public void onPistonRetract(BlockPistonRetractEvent event) {
      if (!this.plugin.getKestrelConfig().isAntiEspEnabled()) {
         return;
      }

      this.queueBlockChange(event.getBlock().getLocation());
      for (Block block : event.getBlocks()) {
         this.queueBlockChange(block.getLocation());
         this.queueBlockChange(block.getRelative(event.getDirection()).getLocation());
         this.scheduleContainerRefresh(block.getLocation());
         this.scheduleContainerRefresh(block.getRelative(event.getDirection()).getLocation());
      }
   }

   private boolean canAffectOcclusion(Material material) {
      return material != null && !material.isAir();
   }

   private void queueBlockChange(Location location) {
      if (location == null || location.getWorld() == null || !this.plugin.getKestrelConfig().isAntiEspEnabled()) {
         return;
      }

      BlockLocation key = BlockLocation.from(location);
      this.pendingBlockChanges.computeIfAbsent(key.worldId(), id -> new HashSet<>()).add(key);
   }

   private void processPendingBlockChanges() {
      if (this.pendingBlockChanges.isEmpty()) {
         return;
      }

      Map<UUID, Set<BlockLocation>> batch = new HashMap<>(this.pendingBlockChanges);
      this.pendingBlockChanges.clear();
      for (Map.Entry<UUID, Set<BlockLocation>> entry : batch.entrySet()) {
         if (entry.getValue().isEmpty()) {
            continue;
         }

         World world = Bukkit.getWorld(entry.getKey());
         if (world != null) {
            this.processWorldBlockChanges(world, entry.getValue());
         }
      }
   }

   private void processWorldBlockChanges(World world, Set<BlockLocation> changedBlocks) {
      Map<Long, Set<BlockLocation>> worldIndex = this.containersByWorld.get(world.getUID());
      if (worldIndex == null || worldIndex.isEmpty()) {
         return;
      }

      boolean hideEverywhere = this.plugin.getKestrelConfig().isAntiEspHideAll();
      double maxDistance = this.plugin.getKestrelConfig().getAntiEspMaxDistance();
      double maxDistanceSq = maxDistance * maxDistance;
      double range = hideEverywhere || maxDistance <= 0.0 ? Double.MAX_VALUE : maxDistance + 2.0;
      double rangeSq = range == Double.MAX_VALUE ? Double.MAX_VALUE : range * range;
      int chunkRadius = hideEverywhere || maxDistance <= 0.0
         ? Math.max(1, Bukkit.getViewDistance())
         : Math.max(1, (int)Math.ceil(maxDistance / 16.0));
      boolean large = changedBlocks.size() > 64;
      for (Player viewer : world.getPlayers()) {
         UUID viewerId = viewer.getUniqueId();
         if (this.pendingInvalidation.contains(viewerId)) {
            continue;
         }

         Location viewerLocation = viewer.getLocation();
         List<AntiEspInvalidation.BlockPoint> relevant = null;
         if (large) {
            boolean near = false;
            for (BlockLocation key : changedBlocks) {
               if (this.withinRange(viewerLocation, key, rangeSq)) {
                  near = true;
                  break;
               }
            }

            if (near) {
               this.pendingInvalidation.add(viewerId);
            }

            continue;
         }

         relevant = new ArrayList<>();
         for (BlockLocation key : changedBlocks) {
            if (this.withinRange(viewerLocation, key, rangeSq)) {
               relevant.add(new AntiEspInvalidation.BlockPoint(key.x(), key.y(), key.z()));
            }
         }

         if (relevant.isEmpty()) {
            continue;
         }

         Location eye = viewer.getEyeLocation();
         AntiEspInvalidation.Point eyePoint = new AntiEspInvalidation.Point(eye.getX(), eye.getY(), eye.getZ());
         CachedViewerContainers cached = this.viewerContainersCache.get(viewerId);
         List<AntiEspInvalidation.Group> groups;
         if (cached != null && cached.matches(
            world.getUID(), viewerLocation.getX(), viewerLocation.getY(), viewerLocation.getZ(),
            this.containerVersion, hideEverywhere, maxDistance
         )) {
            groups = cached.groups();
         } else {
            int chunkX = viewerLocation.getBlockX() >> 4;
            int chunkZ = viewerLocation.getBlockZ() >> 4;
            List<AntiEspInvalidation.Group> built = new ArrayList<>();
            for (int dx = -chunkRadius; dx <= chunkRadius; dx++) {
               for (int dz = -chunkRadius; dz <= chunkRadius; dz++) {
                  Set<BlockLocation> chunkContainers = worldIndex.get(chunkKey(chunkX + dx, chunkZ + dz));
                  if (chunkContainers == null || chunkContainers.isEmpty()) {
                     continue;
                  }

                  List<AntiEspInvalidation.Box> chunkBoxes = new ArrayList<>();
                  for (BlockLocation key : chunkContainers) {
                     if (!hideEverywhere) {
                        double distX = key.x() + 0.5 - viewerLocation.getX();
                        double distY = key.y() + 0.5 - viewerLocation.getY();
                        double distZ = key.z() + 0.5 - viewerLocation.getZ();
                        if (distX * distX + distY * distY + distZ * distZ > maxDistanceSq) {
                           continue;
                        }
                     }

                     chunkBoxes.add(AntiEspInvalidation.Box.ofBlock(key.x(), key.y(), key.z()));
                  }

                  if (!chunkBoxes.isEmpty()) {
                     built.add(AntiEspInvalidation.Group.of(chunkBoxes));
                  }
               }
            }

            groups = List.copyOf(built);
            this.viewerContainersCache.put(
               viewerId,
               new CachedViewerContainers(
                  world.getUID(), viewerLocation.getX(), viewerLocation.getY(), viewerLocation.getZ(),
                  this.containerVersion, hideEverywhere, maxDistance, groups
               )
            );
         }

         if (!groups.isEmpty() && AntiEspInvalidation.affectsAnyGroup(eyePoint, groups, relevant)) {
            this.pendingInvalidation.add(viewerId);
         }
      }
   }

   private boolean withinRange(Location viewerLocation, BlockLocation block, double rangeSq) {
      if (rangeSq == Double.MAX_VALUE) {
         return true;
      }

      double dx = block.x() + 0.5 - viewerLocation.getX();
      double dy = block.y() + 0.5 - viewerLocation.getY();
      double dz = block.z() + 0.5 - viewerLocation.getZ();
      return dx * dx + dy * dy + dz * dz <= rangeSq;
   }

   private void invalidateNearChunk(Chunk chunk) {
      World world = chunk.getWorld();
      if (world == null) {
         return;
      }

      double maxDistance = this.plugin.getKestrelConfig().getAntiEspMaxDistance();
      double range = maxDistance <= 0.0 ? Double.MAX_VALUE : maxDistance + 16.0;
      double rangeSq = range == Double.MAX_VALUE ? Double.MAX_VALUE : range * range;
      double centerX = (chunk.getX() << 4) + 8.0;
      double centerZ = (chunk.getZ() << 4) + 8.0;
      for (Player player : world.getPlayers()) {
         double dx = player.getLocation().getX() - centerX;
         double dz = player.getLocation().getZ() - centerZ;
         if (rangeSq == Double.MAX_VALUE || dx * dx + dz * dz <= rangeSq) {
            this.pendingInvalidation.add(player.getUniqueId());
         }
      }
   }

   private void invalidateNear(Location location) {
      if (location == null || location.getWorld() == null) {
         return;
      }

      double maxDistance = this.plugin.getKestrelConfig().getAntiEspMaxDistance();
      double range = maxDistance <= 0.0 ? Double.MAX_VALUE : maxDistance + 16.0;
      double rangeSq = range == Double.MAX_VALUE ? Double.MAX_VALUE : range * range;
      for (Player player : location.getWorld().getPlayers()) {
         if (rangeSq == Double.MAX_VALUE || player.getLocation().distanceSquared(location) <= rangeSq) {
            this.pendingInvalidation.add(player.getUniqueId());
         }
      }
   }

   private void scheduleContainerRefresh(Location location) {
      Location copy = location.clone();
      Bukkit.getScheduler().runTask(this.plugin, () -> {
         World world = copy.getWorld();
         if (world == null) {
            return;
         }

         Block block = world.getBlockAt(copy);
         if (this.isTrackedContainer(block, block.getState())) {
            this.addIndexed(block);
         } else if (this.removeIndexed(block)) {
            this.invalidateNear(copy);
         }

         this.queueBlockChange(copy);
      });
   }

   private boolean removeIndexed(Block block) {
      BlockLocation key = BlockLocation.from(block);
      boolean changed = false;
      Map<Long, Set<BlockLocation>> worldIndex = this.containersByWorld.get(block.getWorld().getUID());
      if (worldIndex != null) {
         long chunkKey = chunkKey(block.getX() >> 4, block.getZ() >> 4);
         Set<BlockLocation> keys = worldIndex.get(chunkKey);
         if (keys != null) {
            changed = keys.remove(key);
            if (keys.isEmpty()) {
               worldIndex.remove(chunkKey);
            }
         }
      }

      for (Set<BlockLocation> viewerHidden : this.hidden.values()) {
         if (viewerHidden.remove(key)) {
            changed = true;
         }
      }

      if (changed) {
         this.containerVersion++;
      }

      return changed;
   }

   private void update() {
      Material current = this.plugin.getKestrelConfig().getAntiEspReplacement();
      boolean currentHideChests = this.plugin.getKestrelConfig().isAntiEspHideChests();
      boolean currentHideOther = this.plugin.getKestrelConfig().isAntiEspHideOtherContainers();
      if (this.replacement != current || this.hideChests != currentHideChests || this.hideOther != currentHideOther) {
         this.replacement = current;
         this.replacementData = current.createBlockData();
         this.hideChests = currentHideChests;
         this.hideOther = currentHideOther;
         this.restoreAll();
         this.containersByWorld.clear();
         this.viewerStates.clear();
         this.pendingInvalidation.clear();
         this.lastForcedRefresh.clear();
         this.pendingBlockChanges.clear();
         this.viewerContainersCache.clear();
         this.indexLoadedChunks();
      }

      if (!this.plugin.getKestrelConfig().isAntiEspEnabled()) {
         this.pendingBlockChanges.clear();
         if (!this.disabledReset) {
            if (!this.hidden.isEmpty()) {
               this.restoreAll();
            }

            this.containersByWorld.clear();
            this.viewerStates.clear();
            this.pendingInvalidation.clear();
            this.lastForcedRefresh.clear();
            this.lastResend.clear();
            this.lastViewerChunk.clear();
            this.pendingBlockChanges.clear();
            this.viewerContainersCache.clear();
            this.disabledReset = true;
         }

         return;
      }

      if (this.disabledReset) {
         this.containersByWorld.clear();
         this.viewerStates.clear();
         this.pendingInvalidation.clear();
         this.lastForcedRefresh.clear();
         this.lastResend.clear();
         this.lastViewerChunk.clear();
         this.pendingBlockChanges.clear();
         this.viewerContainersCache.clear();
         this.indexLoadedChunks();
         this.disabledReset = false;
      }

      this.processPendingBlockChanges();
      for (Player viewer : Bukkit.getOnlinePlayers()) {
         if (!viewer.isOnline()) {
            continue;
         }

         if (viewer.hasPermission("kestrel.bypass")) {
            this.restoreViewer(viewer);
            continue;
         }

         this.updateViewer(viewer);
      }
   }

   private void updateViewer(Player viewer) {
      boolean hideEverywhere = this.plugin.getKestrelConfig().isAntiEspHideAll();
      double maxDistance = this.plugin.getKestrelConfig().getAntiEspMaxDistance();
      double maxDistanceSquared = maxDistance * maxDistance;
      Location viewerLocation = viewer.getLocation();
      World world = viewerLocation.getWorld();
      if (world == null) {
         return;
      }

      UUID viewerId = viewer.getUniqueId();
      int chunkX = viewerLocation.getBlockX() >> 4;
      int chunkZ = viewerLocation.getBlockZ() >> 4;
      Location eye = viewer.getEyeLocation();
      org.bukkit.util.Vector direction = eye.getDirection();
      ViewerState previous = this.viewerStates.get(viewerId);
      long nowMs = System.currentTimeMillis();
      boolean pending = this.pendingInvalidation.contains(viewerId);
      boolean forced = false;
      if (pending) {
         Long last = this.lastForcedRefresh.get(viewerId);
         if (last == null || nowMs - last >= 1000L) {
            this.pendingInvalidation.remove(viewerId);
            this.lastForcedRefresh.put(viewerId, nowMs);
            forced = true;
         }
      }

      boolean needsRecompute = forced || previous == null || !previous.worldId().equals(world.getUID());
      if (!needsRecompute) {
         double dx = eye.getX() - previous.x();
         double dy = eye.getY() - previous.y();
         double dz = eye.getZ() - previous.z();
         double dot = direction.getX() * previous.dirX() + direction.getY() * previous.dirY() + direction.getZ() * previous.dirZ();
         needsRecompute = dx * dx + dy * dy + dz * dz > 0.09 || dot < 0.999;
      }

      Set<BlockLocation> viewerHidden = this.hidden.get(viewerId);
      if (needsRecompute) {
         Map<Long, Set<BlockLocation>> worldIndex = this.containersByWorld.get(world.getUID());
         if (worldIndex == null || worldIndex.isEmpty()) {
            this.restoreViewer(viewer);
            return;
         }

         viewerHidden = this.hidden.computeIfAbsent(viewerId, key -> new HashSet<>());
         Set<BlockLocation> candidates = new HashSet<>();
         int chunkRadius = hideEverywhere || maxDistance <= 0.0
            ? Math.max(1, Bukkit.getViewDistance())
            : Math.max(1, (int)Math.ceil(maxDistance / 16.0));
         for (int dx = -chunkRadius; dx <= chunkRadius; dx++) {
            for (int dz = -chunkRadius; dz <= chunkRadius; dz++) {
               Set<BlockLocation> chunkContainers = worldIndex.get(chunkKey(chunkX + dx, chunkZ + dz));
               if (chunkContainers == null || chunkContainers.isEmpty()) {
                  continue;
               }

               for (BlockLocation key : chunkContainers) {
                  if (!hideEverywhere) {
                     double distX = key.x() + 0.5 - viewerLocation.getX();
                     double distY = key.y() + 0.5 - viewerLocation.getY();
                     double distZ = key.z() + 0.5 - viewerLocation.getZ();
                     if (distX * distX + distY * distY + distZ * distZ > maxDistanceSquared) {
                        continue;
                     }
                  }

                  candidates.add(key);
                  Location location = new Location(world, key.x(), key.y(), key.z());
                  boolean hide = hideEverywhere;
                  if (!hide) {
                     boolean visible = this.plugin.getKestrelConfig().isAntiEspEdgeSafe()
                        ? OcclusionUtil.isBlockBoxVisible(viewer, location, maxDistance, this.plugin.getKestrelConfig().isAntiEspOccludeGlass())
                        : LineOfSight.isVisiblePoint(viewer, location.clone().add(0.5, 0.5, 0.5), maxDistance, location, this.plugin.getKestrelConfig().isAntiEspOccludeGlass());
                     hide = !visible;
                  }

                  if (hide) {
                     if (viewerHidden.add(key)) {
                        viewer.sendBlockChange(location, this.replacementData);
                     }
                  } else if (viewerHidden.remove(key)) {
                     Block block = world.getBlockAt(key.x(), key.y(), key.z());
                     viewer.sendBlockChange(location, block.getBlockData());
                  }
               }
            }
         }

         for (BlockLocation key : new ArrayList<>(viewerHidden)) {
            if (!candidates.contains(key)) {
               this.restore(key);
            }
         }

         this.pendingInvalidation.remove(viewerId);
         this.viewerStates.put(viewerId, new ViewerState(world.getUID(), eye.getX(), eye.getY(), eye.getZ(), direction.getX(), direction.getY(), direction.getZ()));
      }

      if (viewerHidden == null || viewerHidden.isEmpty()) {
         return;
      }

      long viewerChunkKey = chunkKey(chunkX, chunkZ);
      Long previousChunk = this.lastViewerChunk.put(viewerId, viewerChunkKey);
      long now = System.currentTimeMillis();
      long resendInterval = Math.max(0, this.plugin.getKestrelConfig().getAntiEspResendTicks()) * 50L;
      long previousResend = this.lastResend.getOrDefault(viewerId, 0L);
      boolean chunkChanged = previousChunk == null || previousChunk != viewerChunkKey;
      if (chunkChanged || (resendInterval > 0L && now - previousResend >= resendInterval)) {
         this.lastResend.put(viewerId, now);
         for (BlockLocation key : viewerHidden) {
            World keyWorld = Bukkit.getWorld(key.worldId());
            if (keyWorld != null) {
               viewer.sendBlockChange(new Location(keyWorld, key.x(), key.y(), key.z()), this.replacementData);
            }
         }
      }
   }

   private void restoreViewer(Player viewer) {
      Set<BlockLocation> keys = this.hidden.remove(viewer.getUniqueId());
      this.lastViewerChunk.remove(viewer.getUniqueId());
      this.lastResend.remove(viewer.getUniqueId());
      this.viewerStates.remove(viewer.getUniqueId());
      if (keys == null) {
         return;
      }

      for (BlockLocation key : new ArrayList<>(keys)) {
         World world = Bukkit.getWorld(key.worldId());
         if (world == null) {
            continue;
         }

         Block block = world.getBlockAt(key.x(), key.y(), key.z());
         viewer.sendBlockChange(block.getLocation(), block.getBlockData());
      }
   }

   @EventHandler
   public void onQuit(PlayerQuitEvent event) {
      this.hidden.remove(event.getPlayer().getUniqueId());
      this.lastResend.remove(event.getPlayer().getUniqueId());
      this.lastViewerChunk.remove(event.getPlayer().getUniqueId());
      this.viewerStates.remove(event.getPlayer().getUniqueId());
      this.pendingInvalidation.remove(event.getPlayer().getUniqueId());
      this.lastForcedRefresh.remove(event.getPlayer().getUniqueId());
      this.viewerContainersCache.remove(event.getPlayer().getUniqueId());
   }

   private void restore(BlockLocation key) {
      World world = Bukkit.getWorld(key.worldId());
      if (world == null) {
         return;
      }

      Block block = world.getBlockAt(key.x(), key.y(), key.z());
      for (Player viewer : Bukkit.getOnlinePlayers()) {
         Set<BlockLocation> viewerHidden = this.hidden.get(viewer.getUniqueId());
         if (viewerHidden != null && viewerHidden.remove(key)) {
            viewer.sendBlockChange(block.getLocation(), block.getBlockData());
         }
      }
   }

   public int cachedViewerStateCount() {
      return this.viewerStates.size();
   }

   public int pendingInvalidationCount() {
      return this.pendingInvalidation.size();
   }

   public int pendingBlockChangeCount() {
      int total = 0;
      for (Set<BlockLocation> changes : this.pendingBlockChanges.values()) {
         total += changes.size();
      }

      return total;
   }

   public int hiddenBlockCount() {
      int total = 0;
      for (Set<BlockLocation> keys : this.hidden.values()) {
         total += keys.size();
      }

      return total;
   }

   public int trackedViewerCount() {
      return this.hidden.size();
   }

   public int indexedContainerCount() {
      int total = 0;
      for (Map<Long, Set<BlockLocation>> worldIndex : this.containersByWorld.values()) {
         for (Set<BlockLocation> keys : worldIndex.values()) {
            total += keys.size();
         }
      }

      return total;
   }

   public void refresh() {
      this.containersByWorld.clear();
      this.viewerStates.clear();
      this.pendingInvalidation.clear();
      this.lastForcedRefresh.clear();
      this.pendingBlockChanges.clear();
      this.viewerContainersCache.clear();
      this.indexLoadedChunks();
      this.restoreAll();
   }

   private void restoreAll() {
      for (UUID viewerId : new ArrayList<>(this.hidden.keySet())) {
         Set<BlockLocation> keys = this.hidden.get(viewerId);
         if (keys != null) {
            for (BlockLocation key : new ArrayList<>(keys)) {
               this.restore(key);
            }
         }
      }

      this.hidden.clear();
   }

   private boolean isTrackedContainer(Block block, BlockState state) {
      if (block == null || state == null) {
         return false;
      }

      Material material = block.getType();
      if (this.plugin.getKestrelConfig().isAntiEspHideChests()) {
         if (state instanceof Chest
            || material == Material.CHEST
            || material == Material.TRAPPED_CHEST
            || material == Material.BARREL
            || material == Material.ENDER_CHEST
            || material.name().endsWith("SHULKER_BOX")) {
            return true;
         }
      }

      return this.plugin.getKestrelConfig().isAntiEspHideOtherContainers() && state instanceof Container;
   }

   private static long chunkKey(int x, int z) {
      return ((long)x << 32) ^ (z & 0xffffffffL);
   }

   private record ViewerState(UUID worldId, double x, double y, double z, double dirX, double dirY, double dirZ) {
   }

   private record CachedViewerContainers(
      UUID worldId,
      double x,
      double y,
      double z,
      long version,
      boolean hideEverywhere,
      double maxDistance,
      List<AntiEspInvalidation.Group> groups
   ) {
      boolean matches(UUID worldId, double x, double y, double z, long version, boolean hideEverywhere, double maxDistance) {
         if (!this.worldId.equals(worldId)
            || this.version != version
            || this.hideEverywhere != hideEverywhere
            || this.maxDistance != maxDistance) {
            return false;
         }

         double dx = x - this.x;
         double dy = y - this.y;
         double dz = z - this.z;
         return dx * dx + dy * dy + dz * dz <= 0.04;
      }
   }

   private record BlockLocation(UUID worldId, int x, int y, int z) {
      private static BlockLocation from(Location location) {
         return new BlockLocation(location.getWorld().getUID(), location.getBlockX(), location.getBlockY(), location.getBlockZ());
      }

      private static BlockLocation from(Block block) {
         return new BlockLocation(block.getWorld().getUID(), block.getX(), block.getY(), block.getZ());
      }
   }
}