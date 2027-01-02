package dev.kestrel.network;

import dev.kestrel.KestrelAC;
import io.papermc.paper.event.packet.PlayerChunkLoadEvent;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.ChunkSnapshot;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockFadeEvent;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.BlockGrowEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.BlockSpreadEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.world.StructureGrowEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

/**
 * Anti-freecam underground cave hiding. Only non-solid blocks that are genuinely underground
 * (below the terrain surface with enough solid cover above them) are indexed. Surface blocks,
 * trees, water surfaces and buildings are never modified. Indexed underground blocks are shown as
 * the configured solid replacement while the viewer has no line of sight and restored when a real
 * opening or cave passage makes them visible.
 */
public final class FreecamCaveManager implements Listener {
   private final KestrelAC plugin;
   private final Map<UUID, Map<Long, Set<BlockPos>>> candidatesByWorld = new HashMap<>();
   private final Map<UUID, Map<Long, CandidateBox>> candidateBoxes = new HashMap<>();
   private final Map<UUID, Set<BlockPos>> hiddenByViewer = new HashMap<>();
   private final Map<UUID, CaveBlockQueue<BlockPos>> viewerQueues = new HashMap<>();
   private final Map<UUID, Long> viewerChunk = new HashMap<>();
   private final Map<UUID, EyeState> viewerEyeState = new HashMap<>();
   private final Set<UUID> pendingRefills = ConcurrentHashMap.newKeySet();
   private final DelayedRefreshSet<UUID> occlusionRefreshes = new DelayedRefreshSet<>();
   private final Map<UUID, Set<BlockPos>> pendingOcclusionChanges = new HashMap<>();
   private final Set<UUID> pendingFullRefills = new HashSet<>();
   private final ArrayDeque<ChunkRequest> chunkQueue = new ArrayDeque<>();
   private final Set<ChunkKey> queuedChunks = new HashSet<>();
   private ScanJob scanJob;
   private BukkitTask task;
   private Material replacementMaterial;
   private BlockData replacementData;
   private long ticks;

   public FreecamCaveManager(KestrelAC plugin) {
      this.plugin = plugin;
      this.replacementMaterial = plugin.getKestrelConfig().getAntiEspCaveReplacement();
      this.replacementData = this.replacementMaterial.createBlockData();
   }

   public void start() {
      Bukkit.getPluginManager().registerEvents(this, this.plugin);
      this.task = Bukkit.getScheduler().runTaskTimer(this.plugin, this::tick, 1L, 1L);
   }

   public void stop() {
      if (this.task != null) {
         this.task.cancel();
         this.task = null;
      }

      this.restoreAll();
      this.candidatesByWorld.clear();
      this.candidateBoxes.clear();
      this.hiddenByViewer.clear();
      this.viewerQueues.clear();
      this.viewerChunk.clear();
      this.viewerEyeState.clear();
      this.pendingRefills.clear();
      this.occlusionRefreshes.clear();
      this.pendingOcclusionChanges.clear();
      this.pendingFullRefills.clear();
      this.chunkQueue.clear();
      this.queuedChunks.clear();
      this.scanJob = null;
   }

   private boolean enabled() {
      return this.plugin.getKestrelConfig().isAntiEspEnabled() && this.plugin.getKestrelConfig().isAntiEspHideCaves();
   }

   private void tick() {
      if (!this.enabled()) {
         if (!this.hiddenByViewer.isEmpty()) {
            this.restoreAll();
         }

         this.candidatesByWorld.clear();
         this.candidateBoxes.clear();
         this.viewerQueues.clear();
         this.viewerChunk.clear();
         this.viewerEyeState.clear();
         this.pendingRefills.clear();
         this.occlusionRefreshes.clear();
         this.pendingOcclusionChanges.clear();
         this.pendingFullRefills.clear();
         this.chunkQueue.clear();
         this.queuedChunks.clear();
         this.scanJob = null;
         return;
      }

      if (Bukkit.getOnlinePlayers().isEmpty()) {
         this.chunkQueue.clear();
         this.queuedChunks.clear();
         this.scanJob = null;
         this.viewerQueues.clear();
         this.viewerEyeState.clear();
         this.pendingRefills.clear();
         this.occlusionRefreshes.clear();
         this.pendingOcclusionChanges.clear();
         this.pendingFullRefills.clear();
         return;
      }

      this.ticks++;
      Material configured = this.plugin.getKestrelConfig().getAntiEspCaveReplacement();
      if (configured != this.replacementMaterial) {
         this.restoreAll();
         this.replacementMaterial = configured;
         this.replacementData = configured.createBlockData();
      }

      if (this.ticks % 10L == 0L) {
         for (Player player : Bukkit.getOnlinePlayers()) {
            this.requestChunks(player, player.getLocation(), false);
         }
      }

      if (this.ticks % 200L == 0L) {
         this.pruneFarCandidates();
      }

      this.processScan(this.plugin.getKestrelConfig().getAntiEspCaveScanColumnsPerTick());
      int activeViewers = 0;
      for (Player viewer : Bukkit.getOnlinePlayers()) {
         if (!viewer.hasPermission("kestrel.bypass")) {
            activeViewers++;
         }
      }

      int budget = CaveBudget.perViewer(
         this.plugin.getKestrelConfig().getAntiEspCaveChecksPerTick(),
         this.plugin.getKestrelConfig().getAntiEspCaveTotalChecksPerTick(),
         activeViewers
      );
      for (Player viewer : Bukkit.getOnlinePlayers()) {
         if (viewer.hasPermission("kestrel.bypass")) {
            this.restoreViewer(viewer);
            continue;
         }

         this.processViewer(viewer, budget);
      }
   }

   private void pruneFarCandidates() {
      if (this.candidatesByWorld.isEmpty()) {
         return;
      }

      double maxDistance = this.plugin.getKestrelConfig().getAntiEspCaveMaxDistance() + 48.0;
      double maxDistanceSq = maxDistance * maxDistance;
      List<Player> players = new ArrayList<>(Bukkit.getOnlinePlayers());
      for (Map.Entry<UUID, Map<Long, Set<BlockPos>>> worldEntry : new ArrayList<>(this.candidatesByWorld.entrySet())) {
         UUID worldId = worldEntry.getKey();
         World world = Bukkit.getWorld(worldId);
         if (world == null) {
            continue;
         }

         Set<BlockPos> removed = new HashSet<>();
         for (Map.Entry<Long, Set<BlockPos>> chunkEntry : new ArrayList<>(worldEntry.getValue().entrySet())) {
            long key = chunkEntry.getKey();
            int chunkX = (int)(key >> 32);
            int chunkZ = (int)key;
            double centerX = (chunkX << 4) + 8.0;
            double centerZ = (chunkZ << 4) + 8.0;
            boolean near = false;
            for (Player player : players) {
               if (player.getWorld() == null || !player.getWorld().getUID().equals(worldId)) {
                  continue;
               }

               double dx = player.getLocation().getX() - centerX;
               double dz = player.getLocation().getZ() - centerZ;
               if (dx * dx + dz * dz <= maxDistanceSq) {
                  near = true;
                  break;
               }
            }

            if (!near) {
               removed.addAll(chunkEntry.getValue());
               worldEntry.getValue().remove(key);
               Map<Long, CandidateBox> boxes = this.candidateBoxes.get(worldId);
               if (boxes != null) {
                  boxes.remove(key);
               }
            }
         }

         if (!removed.isEmpty()) {
            this.restoreRemovedCandidates(worldId, removed);
            for (CaveBlockQueue<BlockPos> queue : this.viewerQueues.values()) {
               queue.removeAll(removed);
            }
         }

         if (worldEntry.getValue().isEmpty()) {
            this.candidatesByWorld.remove(worldId);
            this.candidateBoxes.remove(worldId);
         }
      }
   }

   private void requestChunks(Player player, Location location, boolean force) {
      if (location == null || location.getWorld() == null) {
         return;
      }

      if (force) {
         this.chunkQueue.clear();
         this.queuedChunks.clear();
         this.scanJob = null;
      }

      World world = location.getWorld();
      int maxDistance = (int)Math.ceil(this.plugin.getKestrelConfig().getAntiEspCaveMaxDistance());
      int radius = Math.max(1, Math.min(maxDistance / 16, Math.max(1, Bukkit.getViewDistance())));
      int centerX = location.getBlockX() >> 4;
      int centerZ = location.getBlockZ() >> 4;
      for (int ring = 0; ring <= radius; ring++) {
         for (int dx = -ring; dx <= ring; dx++) {
            for (int dz = -ring; dz <= ring; dz++) {
               if (Math.max(Math.abs(dx), Math.abs(dz)) != ring) {
                  continue;
               }

               int cx = centerX + dx;
               int cz = centerZ + dz;
               if (!world.isChunkLoaded(cx, cz)) {
                  continue;
               }

               this.enqueueChunk(world.getUID(), cx, cz, force);
            }
         }
      }
   }

   private void enqueueChunk(UUID worldId, int chunkX, int chunkZ) {
      this.enqueueChunk(worldId, chunkX, chunkZ, false);
   }

   private void enqueueChunk(UUID worldId, int chunkX, int chunkZ, boolean force) {
      Map<Long, Set<BlockPos>> worldCandidates = this.candidatesByWorld.get(worldId);
      if (!force && worldCandidates != null && worldCandidates.containsKey(chunkKey(chunkX, chunkZ))) {
         return;
      }

      ChunkKey key = new ChunkKey(worldId, chunkX, chunkZ);
      if (this.queuedChunks.add(key)) {
         this.chunkQueue.add(new ChunkRequest(worldId, chunkX, chunkZ));
      }
   }

   private void processScan(int columnsPerTick) {
      int columnsLeft = Math.max(1, columnsPerTick);
      while (columnsLeft > 0) {
         if (this.scanJob == null) {
            ChunkRequest request = this.chunkQueue.poll();
            if (request == null) {
               return;
            }

            this.queuedChunks.remove(new ChunkKey(request.worldId, request.chunkX, request.chunkZ));
            World world = Bukkit.getWorld(request.worldId);
            if (world == null || !world.isChunkLoaded(request.chunkX, request.chunkZ)) {
               continue;
            }

            this.scanJob = new ScanJob(request, world);
         }

         int steps = Math.min(columnsLeft, 256 - this.scanJob.column);
         for (int i = 0; i < steps; i++) {
            int column = this.scanJob.column++;
            int localX = column & 15;
            int localZ = column >> 4;
            int worldX = (this.scanJob.request.chunkX << 4) + localX;
            int worldZ = (this.scanJob.request.chunkZ << 4) + localZ;
            this.scanColumn(this.scanJob, localX, localZ, worldX, worldZ);
         }

         columnsLeft -= steps;
         if (this.scanJob.column >= 256) {
            ChunkRequest finished = this.scanJob.request;
            Set<BlockPos> newKeys = this.scanJob.keys;
            long finishedChunkKey = chunkKey(finished.chunkX, finished.chunkZ);
            Set<BlockPos> previous = this.candidatesByWorld
               .computeIfAbsent(finished.worldId, key -> new HashMap<>())
               .put(finishedChunkKey, newKeys);
            Map<Long, CandidateBox> worldBoxes = this.candidateBoxes.computeIfAbsent(finished.worldId, key -> new HashMap<>());
            CandidateBox finishedBox = CandidateBox.from(newKeys);
            if (finishedBox == null) {
               worldBoxes.remove(finishedChunkKey);
            } else {
               worldBoxes.put(finishedChunkKey, finishedBox);
            }

            Set<BlockPos> added = new HashSet<>(newKeys);
            if (previous != null && !previous.isEmpty()) {
               added.removeAll(previous);
               Set<BlockPos> removed = new HashSet<>(previous);
               removed.removeAll(newKeys);
               if (!removed.isEmpty()) {
                  this.restoreRemovedCandidates(finished.worldId, removed);
                  for (CaveBlockQueue<BlockPos> queue : this.viewerQueues.values()) {
                     queue.removeAll(removed);
                  }
               }
            }

            if (!added.isEmpty() && this.scanJob.world != null) {
               double maxDistance = this.plugin.getKestrelConfig().getAntiEspCaveMaxDistance();
               double maxSq = maxDistance * maxDistance;
               double centerX = (finished.chunkX << 4) + 8.0;
               double centerZ = (finished.chunkZ << 4) + 8.0;
               for (Player viewer : this.scanJob.world.getPlayers()) {
                  double dx = viewer.getLocation().getX() - centerX;
                  double dz = viewer.getLocation().getZ() - centerZ;
                  if (dx * dx + dz * dz <= maxSq) {
                     this.enqueueViewerBlocks(viewer.getUniqueId(), added, true);
                  }
               }
            }

            this.scanJob = null;
         }
      }
   }

   private void scanColumn(ScanJob job, int localX, int localZ, int worldX, int worldZ) {
      World world = job.world;
      int maxY = Math.min(world.getMaxHeight() - 1, job.snapshot.getHighestBlockYAt(localX, localZ));
      int minWorldY = world.getMinHeight();
      int groundY = Integer.MIN_VALUE;
      for (int y = maxY; y >= minWorldY; y--) {
         Material type = job.snapshot.getBlockType(localX, y, localZ);
         if (type.isAir() || isSurfaceCover(type) || !type.isSolid()) {
            continue;
         }

         groundY = y;
         break;
      }

      if (groundY == Integer.MIN_VALUE) {
         return;
      }

      int minDepth = this.plugin.getKestrelConfig().getAntiEspCaveMinDepth();
      int maxDepth = this.plugin.getKestrelConfig().getAntiEspCaveMaxDepth();
      int minCover = this.plugin.getKestrelConfig().getAntiEspCaveMinCover();
      int minY = Math.max(minWorldY, groundY - maxDepth);
      int startY = groundY - minDepth;
      if (startY < minY) {
         return;
      }

      int solidCover = 1; // groundY itself is the first solid block of cover
      for (int y = groundY - 1; y >= minY; y--) {
         Material type = job.snapshot.getBlockType(localX, y, localZ);
         if (y <= startY && !type.isSolid() && solidCover >= minCover) {
            job.keys.add(new BlockPos(job.request.worldId, worldX, y, worldZ));
         }

         if (type.isSolid()) {
            solidCover++;
         }
      }
   }

   private boolean isSurfaceCover(Material type) {
      if (type == null || type.isAir()) {
         return true;
      }

      String name = type.name();
      return name.contains("LEAVES")
         || name.endsWith("_LOG")
         || name.endsWith("_WOOD")
         || name.endsWith("_STEM")
         || name.endsWith("_HYPHAE")
         || name.contains("BAMBOO")
         || name.contains("CACTUS")
         || name.contains("SUGAR_CANE")
         || name.contains("MUSHROOM")
         || name.contains("VINE")
         || name.contains("SCAFFOLD")
         || name.contains("SNOW")
         || name.contains("CARPET")
         || name.contains("FLOWER")
         || name.contains("LILY_PAD")
         || name.contains("KELP")
         || name.contains("SEAGRASS")
         || name.contains("GRASS") && !name.equals("GRASS_BLOCK");
   }

   private void processViewer(Player viewer, int budget) {
      UUID viewerId = viewer.getUniqueId();
      CaveBlockQueue<BlockPos> queue = this.viewerQueues.computeIfAbsent(viewerId, key -> new CaveBlockQueue<>());
      if (this.occlusionRefreshes.isDue(viewerId, System.currentTimeMillis(), 1000L)) {
         if (this.pendingFullRefills.remove(viewerId)) {
            queue.clear();
            this.pendingRefills.add(viewerId);
         } else {
            Set<BlockPos> changes = this.pendingOcclusionChanges.remove(viewerId);
            if (changes != null && !changes.isEmpty()) {
               this.enqueueCandidatesTouchingChanges(viewer, queue, changes);
            }
         }

         this.pendingOcclusionChanges.remove(viewerId);
      }

      if (queue.isEmpty() && !this.shouldRefillQueue(viewer)) {
         return;
      }

      if (queue.isEmpty()) {
         this.fillViewerQueue(viewer, queue);
         if (queue.isEmpty()) {
            return;
         }
      }

      Set<BlockPos> hidden = this.hiddenByViewer.computeIfAbsent(viewerId, key -> new HashSet<>());
      Location eye = viewer.getEyeLocation();
      World eyeWorld = eye.getWorld();
      if (eyeWorld == null) {
         return;
      }

      UUID eyeWorldId = eyeWorld.getUID();
      int processed = 0;
      while (processed < budget && !queue.isEmpty()) {
         BlockPos pos = queue.poll();
         processed++;
         if (!pos.worldId.equals(eyeWorldId)) {
            continue;
         }

         Map<Long, Set<BlockPos>> worldCandidates = this.candidatesByWorld.get(pos.worldId);
         Set<BlockPos> chunkSet = worldCandidates == null ? null : worldCandidates.get(chunkKey(pos.x >> 4, pos.z >> 4));
         if (chunkSet == null || !chunkSet.contains(pos)) {
            if (hidden.remove(pos) && eyeWorld.isChunkLoaded(pos.x >> 4, pos.z >> 4)) {
               viewer.sendBlockChange(new Location(eyeWorld, pos.x, pos.y, pos.z), eyeWorld.getBlockAt(pos.x, pos.y, pos.z).getBlockData());
            }
            continue;
         }

         Location center = new Location(eyeWorld, pos.x + 0.5, pos.y + 0.5, pos.z + 0.5);
         boolean visible = this.isVisible(eye, center);
         if (!visible) {
            if (hidden.add(pos)) {
               viewer.sendBlockChange(new Location(eyeWorld, pos.x, pos.y, pos.z), this.replacementData);
            }
         } else if (hidden.remove(pos)) {
            viewer.sendBlockChange(new Location(eyeWorld, pos.x, pos.y, pos.z), eyeWorld.getBlockAt(pos.x, pos.y, pos.z).getBlockData());
         }
      }
   }

   private boolean shouldRefillQueue(Player viewer) {
      Location eye = viewer.getEyeLocation();
      EyeState previous = this.viewerEyeState.get(viewer.getUniqueId());
      long now = System.currentTimeMillis();
      if (this.pendingRefills.remove(viewer.getUniqueId())) {
         this.viewerEyeState.put(viewer.getUniqueId(), new EyeState(eye, now));
         return true;
      }

      if (previous == null) {
         this.viewerEyeState.put(viewer.getUniqueId(), new EyeState(eye, now));
         return true;
      }

      UUID worldId = eye.getWorld() != null ? eye.getWorld().getUID() : new UUID(0L, 0L);
      boolean changed = !previous.worldId.equals(worldId);
      if (!changed) {
         double dx = eye.getX() - previous.x;
         double dy = eye.getY() - previous.y;
         double dz = eye.getZ() - previous.z;
         changed = dx * dx + dy * dy + dz * dz > 6.25;
      }
      if (!changed) {
         Vector oldDir = previous.direction();
         Vector newDir = eye.getDirection();
         double dot = oldDir.dot(newDir);
         changed = dot < 0.985;
      }
      if (!changed && now - previous.timeMs >= 5000L) {
         changed = true;
      }
      if (changed) {
         this.viewerEyeState.put(viewer.getUniqueId(), new EyeState(eye, now));
      }

      return changed;
   }

   private void enqueueViewerBlocks(UUID viewerId, Iterable<BlockPos> blocks, boolean front) {
      CaveBlockQueue<BlockPos> queue = this.viewerQueues.computeIfAbsent(viewerId, key -> new CaveBlockQueue<>());
      for (BlockPos pos : blocks) {
         queue.enqueue(pos, front);
      }
   }

   private void enqueueCandidatesTouchingChanges(Player viewer, CaveBlockQueue<BlockPos> queue, Set<BlockPos> changed) {
      World world = viewer.getWorld();
      Location eye = viewer.getEyeLocation();
      Map<Long, Set<BlockPos>> worldCandidates = this.candidatesByWorld.get(world.getUID());
      if (worldCandidates == null) {
         return;
      }

      UUID worldId = world.getUID();
      List<CaveOcclusionDelta.BlockPoint> changedBlocks = new ArrayList<>(changed.size());
      for (BlockPos pos : changed) {
         if (pos.worldId.equals(worldId)) {
            changedBlocks.add(new CaveOcclusionDelta.BlockPoint(pos.x, pos.y, pos.z));
         }
      }

      if (changedBlocks.isEmpty()) {
         return;
      }

      CaveOcclusionDelta.Point eyePoint = new CaveOcclusionDelta.Point(eye.getX(), eye.getY(), eye.getZ());
      boolean fullShadow = false;
      List<CaveOcclusionDelta.ShadowCone> cones = new ArrayList<>(changedBlocks.size());
      for (CaveOcclusionDelta.BlockPoint block : changedBlocks) {
         if (CaveOcclusionDelta.createsFullShadow(eyePoint, block)) {
            fullShadow = true;
            break;
         }

         cones.add(CaveOcclusionDelta.shadowCone(eyePoint, block));
      }

      Map<Long, CandidateBox> worldBoxes = this.candidateBoxes.computeIfAbsent(worldId, key -> new HashMap<>());
      int maxDistance = (int)Math.ceil(this.plugin.getKestrelConfig().getAntiEspCaveMaxDistance());
      int radius = Math.max(1, Math.min(maxDistance / 16, Math.max(1, Bukkit.getViewDistance())));
      int centerX = viewer.getLocation().getBlockX() >> 4;
      int centerZ = viewer.getLocation().getBlockZ() >> 4;
      for (int ring = 0; ring <= radius; ring++) {
         for (int dx = -ring; dx <= ring; dx++) {
            for (int dz = -ring; dz <= ring; dz++) {
               if (Math.max(Math.abs(dx), Math.abs(dz)) != ring) {
                  continue;
               }

               long key = chunkKey(centerX + dx, centerZ + dz);
               Set<BlockPos> chunkSet = worldCandidates.get(key);
               if (chunkSet == null || chunkSet.isEmpty()) {
                  continue;
               }

               CandidateBox box = worldBoxes.get(key);
               if (box == null) {
                  box = CandidateBox.from(chunkSet);
                  if (box != null) {
                     worldBoxes.put(key, box);
                  }
               }

               if (box == null || (!fullShadow && !CaveOcclusionDelta.boxSphereInShadow(
                  eyePoint, cones, box.centerX(), box.centerY(), box.centerZ(), box.radius()
               ))) {
                  continue;
               }

               for (BlockPos pos : chunkSet) {
                  CaveOcclusionDelta.Point candidate = new CaveOcclusionDelta.Point(pos.x + 0.5, pos.y + 0.5, pos.z + 0.5);
                  if (CaveOcclusionDelta.touches(changedBlocks, eyePoint, candidate)) {
                     queue.enqueue(pos, true);
                  }
               }
            }
         }
      }
   }

   private void fillViewerQueue(Player viewer, CaveBlockQueue<BlockPos> queue) {
      World world = viewer.getWorld();
      Map<Long, Set<BlockPos>> worldCandidates = this.candidatesByWorld.get(world.getUID());
      if (worldCandidates == null) {
         return;
      }

      int maxDistance = (int)Math.ceil(this.plugin.getKestrelConfig().getAntiEspCaveMaxDistance());
      int radius = Math.max(1, Math.min(maxDistance / 16, Math.max(1, Bukkit.getViewDistance())));
      int centerX = viewer.getLocation().getBlockX() >> 4;
      int centerZ = viewer.getLocation().getBlockZ() >> 4;
      for (int ring = 0; ring <= radius; ring++) {
         for (int dx = -ring; dx <= ring; dx++) {
            for (int dz = -ring; dz <= ring; dz++) {
               if (Math.max(Math.abs(dx), Math.abs(dz)) != ring) {
                  continue;
               }

               Set<BlockPos> chunkSet = worldCandidates.get(chunkKey(centerX + dx, centerZ + dz));
               if (chunkSet != null) {
                  this.enqueueViewerBlocks(viewer.getUniqueId(), chunkSet, false);
               }
            }
         }
      }
   }

   private boolean isVisible(Location eye, Location center) {
      World world = eye.getWorld();
      if (world == null || center.getWorld() == null || !world.equals(center.getWorld())) {
         return false;
      }

      Vector direction = center.toVector().subtract(eye.toVector());
      double distance = direction.length();
      if (distance < 1.0E-4) {
         return true;
      }

      RayTraceResult result = world.rayTraceBlocks(eye, direction, distance, FluidCollisionMode.NEVER, true);
      return result == null || result.getHitBlock() == null;
   }

   @EventHandler
   public void onJoin(PlayerJoinEvent event) {
      if (this.enabled()) {
         this.requestChunks(event.getPlayer(), event.getPlayer().getLocation(), true);
      }
   }

   @EventHandler
   public void onTeleport(PlayerTeleportEvent event) {
      if (this.enabled()) {
         this.requestChunks(event.getPlayer(), event.getTo(), true);
      }
   }

   @EventHandler
   public void onRespawn(PlayerRespawnEvent event) {
      if (this.enabled()) {
         this.requestChunks(event.getPlayer(), event.getRespawnLocation(), true);
      }
   }

   @EventHandler
   public void onMove(PlayerMoveEvent event) {
      if (!this.enabled()) {
         return;
      }

      Location location = event.getTo();
      if (location == null) {
         return;
      }

      long key = ((long)(location.getBlockX() >> 4) << 32) ^ ((location.getBlockZ() >> 4) & 0xffffffffL);
      Long previous = this.viewerChunk.put(event.getPlayer().getUniqueId(), key);
      if (previous == null || previous != key) {
         this.requestChunks(event.getPlayer(), location, false);
      }
   }

   @EventHandler
   public void onPlayerChunkLoad(PlayerChunkLoadEvent event) {
      if (!this.enabled()) {
         return;
      }

      Player viewer = event.getPlayer();
      UUID worldId = event.getChunk().getWorld().getUID();
      int chunkX = event.getChunk().getX();
      int chunkZ = event.getChunk().getZ();
      Bukkit.getScheduler().runTaskLater(this.plugin, () -> this.resendHiddenInChunk(viewer, worldId, chunkX, chunkZ), 2L);
   }

   private void resendHiddenInChunk(Player viewer, UUID worldId, int chunkX, int chunkZ) {
      if (!viewer.isOnline()) {
         return;
      }

      Set<BlockPos> hidden = this.hiddenByViewer.get(viewer.getUniqueId());
      if (hidden == null || hidden.isEmpty()) {
         return;
      }

      World world = Bukkit.getWorld(worldId);
      if (world == null || !world.isChunkLoaded(chunkX, chunkZ)) {
         return;
      }

      for (BlockPos pos : hidden) {
         if (pos.worldId.equals(worldId) && (pos.x >> 4) == chunkX && (pos.z >> 4) == chunkZ) {
            viewer.sendBlockChange(new Location(world, pos.x, pos.y, pos.z), this.replacementData);
         }
      }
   }

   @EventHandler
   public void onChunkLoad(ChunkLoadEvent event) {
      if (!this.enabled()) {
         return;
      }

      Chunk chunk = event.getChunk();
      double maxDistance = this.plugin.getKestrelConfig().getAntiEspCaveMaxDistance() + 16.0;
      double maxDistanceSq = maxDistance * maxDistance;
      for (Player player : Bukkit.getOnlinePlayers()) {
         if (!player.getWorld().equals(chunk.getWorld())) {
            continue;
         }

         double dx = player.getLocation().getX() - ((chunk.getX() << 4) + 8);
         double dz = player.getLocation().getZ() - ((chunk.getZ() << 4) + 8);
         if (dx * dx + dz * dz <= maxDistanceSq) {
            this.enqueueChunk(chunk.getWorld().getUID(), chunk.getX(), chunk.getZ());
            break;
         }
      }
   }

   @EventHandler
   public void onChunkUnload(ChunkUnloadEvent event) {
      Chunk chunk = event.getChunk();
      UUID worldId = chunk.getWorld().getUID();
      long key = chunkKey(chunk.getX(), chunk.getZ());
      Map<Long, Set<BlockPos>> worldCandidates = this.candidatesByWorld.get(worldId);
      Set<BlockPos> removed = worldCandidates == null ? null : worldCandidates.remove(key);
      Map<Long, CandidateBox> worldBoxes = this.candidateBoxes.get(worldId);
      if (worldBoxes != null) {
         worldBoxes.remove(key);
      }

      if (removed != null && !removed.isEmpty()) {
         for (Set<BlockPos> hidden : this.hiddenByViewer.values()) {
            hidden.removeAll(removed);
         }

         for (CaveBlockQueue<BlockPos> queue : this.viewerQueues.values()) {
            queue.removeAll(removed);
         }
      }

      if (this.scanJob != null
         && this.scanJob.request.worldId.equals(worldId)
         && this.scanJob.request.chunkX == chunk.getX()
         && this.scanJob.request.chunkZ == chunk.getZ()) {
         this.scanJob = null;
      }
   }

   @EventHandler
   public void onBlockPlace(BlockPlaceEvent event) {
      if (this.enabled()) {
         this.scheduleBlockRefresh(event.getBlock().getLocation(), true);
      }
   }

   @EventHandler
   public void onBlockBreak(BlockBreakEvent event) {
      if (this.enabled()) {
         this.scheduleBlockRefresh(event.getBlock().getLocation(), true);
      }
   }

   @EventHandler
   public void onBlockExplode(BlockExplodeEvent event) {
      if (this.enabled()) {
         this.scheduleRefresh(event.blockList(), true);
      }
   }

   @EventHandler
   public void onEntityExplode(EntityExplodeEvent event) {
      if (this.enabled()) {
         this.scheduleRefresh(event.blockList(), true);
      }
   }

   @EventHandler
   public void onEntityChangeBlock(EntityChangeBlockEvent event) {
      if (this.enabled()) {
         this.scheduleBlockRefresh(event.getBlock().getLocation(), true);
      }
   }

   @EventHandler
   public void onPistonExtend(BlockPistonExtendEvent event) {
      if (this.enabled()) {
         this.scheduleBlockRefresh(event.getBlock().getLocation(), true);
         for (Block block : event.getBlocks()) {
            this.scheduleBlockRefresh(block.getLocation(), true);
            this.scheduleBlockRefresh(block.getRelative(event.getDirection()).getLocation(), true);
         }
      }
   }

   @EventHandler
   public void onPistonRetract(BlockPistonRetractEvent event) {
      if (this.enabled()) {
         this.scheduleBlockRefresh(event.getBlock().getLocation(), true);
         for (Block block : event.getBlocks()) {
            this.scheduleBlockRefresh(block.getLocation(), true);
            this.scheduleBlockRefresh(block.getRelative(event.getDirection()).getLocation(), true);
         }
      }
   }

   @EventHandler
   public void onBucketEmpty(PlayerBucketEmptyEvent event) {
      if (this.enabled()) {
         this.scheduleBlockRefresh(event.getBlock().getLocation(), false);
      }
   }

   @EventHandler
   public void onBucketFill(PlayerBucketFillEvent event) {
      if (this.enabled()) {
         this.scheduleBlockRefresh(event.getBlock().getLocation(), false);
      }
   }

   @EventHandler
   public void onBlockSpread(BlockSpreadEvent event) {
      if (this.enabled()) {
         this.scheduleBlockRefresh(event.getBlock().getLocation(), false);
      }
   }

   @EventHandler
   public void onBlockFromTo(BlockFromToEvent event) {
      if (this.enabled()) {
         this.scheduleBlockRefresh(event.getToBlock().getLocation(), false);
      }
   }

   @EventHandler
   public void onBlockFade(BlockFadeEvent event) {
      if (this.enabled()) {
         this.scheduleBlockRefresh(event.getBlock().getLocation(), false);
      }
   }

   @EventHandler
   public void onBlockGrow(BlockGrowEvent event) {
      if (this.enabled()) {
         this.scheduleBlockRefresh(event.getBlock().getLocation(), false);
      }
   }

   @EventHandler
   public void onStructureGrow(StructureGrowEvent event) {
      if (!this.enabled()) {
         return;
      }

      List<Location> locations = new ArrayList<>();
      for (BlockState state : event.getBlocks()) {
         locations.add(state.getLocation());
      }

      Bukkit.getScheduler().runTask(this.plugin, () -> {
         for (Location location : locations) {
            this.refreshBlockState(location, false);
         }
      });
   }

   private void scheduleRefresh(List<Block> blocks, boolean occlusionChange) {
      List<Location> locations = new ArrayList<>();
      for (Block block : blocks) {
         locations.add(block.getLocation());
      }

      Bukkit.getScheduler().runTask(this.plugin, () -> {
         for (Location location : locations) {
            this.refreshBlockState(location, false);
         }

         if (occlusionChange) {
            this.invalidateViewersNearLocations(locations);
         }
      });
   }

   private void invalidateViewersNearLocations(List<Location> locations) {
      if (locations.isEmpty()) {
         return;
      }

      World world = null;
      List<BlockPos> changed = new ArrayList<>(locations.size());
      for (Location location : locations) {
         World locationWorld = location.getWorld();
         if (locationWorld == null) {
            continue;
         }

         if (world == null) {
            world = locationWorld;
         }

         if (!world.getUID().equals(locationWorld.getUID())) {
            continue;
         }

         changed.add(new BlockPos(world.getUID(), location.getBlockX(), location.getBlockY(), location.getBlockZ()));
      }

      if (world == null || changed.isEmpty()) {
         return;
      }

      boolean fullRefresh = changed.size() > 64;
      double maxDistance = this.plugin.getKestrelConfig().getAntiEspCaveMaxDistance();
      double maxSq = maxDistance * maxDistance;
      for (Player viewer : world.getPlayers()) {
         boolean near = false;
         for (BlockPos pos : changed) {
            double dx = viewer.getLocation().getX() - pos.x;
            double dz = viewer.getLocation().getZ() - pos.z;
            if (dx * dx + dz * dz <= maxSq) {
               near = true;
               break;
            }
         }

         if (!near) {
            continue;
         }

         UUID viewerId = viewer.getUniqueId();
         if (fullRefresh) {
            this.pendingFullRefills.add(viewerId);
            this.pendingOcclusionChanges.remove(viewerId);
         } else {
            Set<BlockPos> pending = this.pendingOcclusionChanges.computeIfAbsent(viewerId, key -> new HashSet<>());
            if (pending.size() + changed.size() > 64) {
               this.pendingFullRefills.add(viewerId);
               pending.clear();
            } else {
               pending.addAll(changed);
            }
         }

         this.occlusionRefreshes.request(viewerId);
      }
   }

   private void scheduleBlockRefresh(Location location, boolean occlusionChange) {
      Location copy = location.clone();
      Bukkit.getScheduler().runTask(this.plugin, () -> this.refreshBlockState(copy, occlusionChange));
   }

   private void restoreRemovedCandidates(UUID worldId, Set<BlockPos> removed) {
      World world = Bukkit.getWorld(worldId);
      for (Map.Entry<UUID, Set<BlockPos>> entry : this.hiddenByViewer.entrySet()) {
         Set<BlockPos> hidden = entry.getValue();
         Set<BlockPos> toRestore = new HashSet<>(hidden);
         toRestore.retainAll(removed);
         if (toRestore.isEmpty()) {
            continue;
         }

         hidden.removeAll(toRestore);
         Player viewer = Bukkit.getPlayer(entry.getKey());
         if (viewer == null || !viewer.isOnline() || world == null) {
            continue;
         }

         for (BlockPos pos : toRestore) {
            if (world.isChunkLoaded(pos.x >> 4, pos.z >> 4)) {
               Location location = new Location(world, pos.x, pos.y, pos.z);
               viewer.sendBlockChange(location, world.getBlockAt(location).getBlockData());
            }
         }
      }
   }

   private void refreshBlockState(Location location, boolean occlusionChange) {
      World world = location.getWorld();
      if (world == null) {
         return;
      }

      int x = location.getBlockX();
      int y = location.getBlockY();
      int z = location.getBlockZ();
      BlockPos pos = new BlockPos(world.getUID(), x, y, z);
      Block block = location.getBlock();
      boolean candidate = !block.getType().isSolid() && this.isUndergroundCandidate(world, x, y, z);
      Map<Long, Set<BlockPos>> worldCandidates = this.candidatesByWorld.get(world.getUID());
      long key = chunkKey(x >> 4, z >> 4);
      Set<BlockPos> chunkSet = worldCandidates == null ? null : worldCandidates.get(key);
      if (candidate) {
         if (worldCandidates == null) {
            worldCandidates = new HashMap<>();
            this.candidatesByWorld.put(world.getUID(), worldCandidates);
         }

         if (chunkSet == null) {
            chunkSet = new HashSet<>();
            worldCandidates.put(key, chunkSet);
         }

         if (chunkSet.add(pos)) {
            Map<Long, CandidateBox> worldBoxes = this.candidateBoxes.computeIfAbsent(world.getUID(), ignored -> new HashMap<>());
            CandidateBox box = worldBoxes.get(key);
            if (box == null) {
               worldBoxes.put(key, CandidateBox.of(pos));
            } else {
               box.include(pos);
            }
         }
      } else if (chunkSet != null && chunkSet.remove(pos)) {
         Map<Long, CandidateBox> worldBoxes = this.candidateBoxes.get(world.getUID());
         if (worldBoxes != null) {
            if (chunkSet.isEmpty()) {
               worldBoxes.remove(key);
            } else {
               CandidateBox box = worldBoxes.get(key);
               if (box != null && box.touchesBoundary(pos)) {
                  worldBoxes.put(key, CandidateBox.from(chunkSet));
               }
            }
         }
         for (Map.Entry<UUID, Set<BlockPos>> entry : this.hiddenByViewer.entrySet()) {
            if (entry.getValue().remove(pos)) {
               Player viewer = Bukkit.getPlayer(entry.getKey());
               if (viewer != null && viewer.isOnline()) {
                  viewer.sendBlockChange(location, block.getBlockData());
               }
            }
         }
      }

      if (occlusionChange) {
         this.invalidateViewersNear(world, x, y, z);
      }
   }

   private void invalidateViewersNear(World world, int blockX, int blockY, int blockZ) {
      if (world == null) {
         return;
      }

      this.invalidateViewersNearLocations(List.of(new Location(world, blockX, blockY, blockZ)));
   }

   private boolean isUndergroundCandidate(World world, int x, int y, int z) {
      int maxY = Math.min(world.getMaxHeight() - 1, world.getHighestBlockYAt(x, z));
      int minWorldY = world.getMinHeight();
      int groundY = Integer.MIN_VALUE;
      for (int scanY = maxY; scanY >= minWorldY; scanY--) {
         Material type = world.getBlockAt(x, scanY, z).getType();
         if (type.isAir() || this.isSurfaceCover(type) || !type.isSolid()) {
            continue;
         }

         groundY = scanY;
         break;
      }

      if (groundY == Integer.MIN_VALUE) {
         return false;
      }

      int minDepth = this.plugin.getKestrelConfig().getAntiEspCaveMinDepth();
      int maxDepth = this.plugin.getKestrelConfig().getAntiEspCaveMaxDepth();
      int minCover = this.plugin.getKestrelConfig().getAntiEspCaveMinCover();
      if (y > groundY - minDepth || y < groundY - maxDepth) {
         return false;
      }

      int cover = 1;
      for (int scanY = groundY - 1; scanY > y; scanY--) {
         if (world.getBlockAt(x, scanY, z).getType().isSolid()) {
            cover++;
         }
      }

      return cover >= minCover;
   }

   private void restoreViewer(Player viewer) {
      Set<BlockPos> hidden = this.hiddenByViewer.remove(viewer.getUniqueId());
      this.viewerQueues.remove(viewer.getUniqueId());
      this.viewerEyeState.remove(viewer.getUniqueId());
      this.pendingRefills.remove(viewer.getUniqueId());
      this.occlusionRefreshes.remove(viewer.getUniqueId());
      this.pendingOcclusionChanges.remove(viewer.getUniqueId());
      this.pendingFullRefills.remove(viewer.getUniqueId());
      if (hidden == null || hidden.isEmpty()) {
         return;
      }

      for (BlockPos pos : hidden) {
         World world = Bukkit.getWorld(pos.worldId);
         if (world != null && world.isChunkLoaded(pos.x >> 4, pos.z >> 4)) {
            Location location = new Location(world, pos.x, pos.y, pos.z);
            viewer.sendBlockChange(location, world.getBlockAt(location).getBlockData());
         }
      }
   }

   private void restoreAll() {
      for (UUID viewerId : new ArrayList<>(this.hiddenByViewer.keySet())) {
         Player viewer = Bukkit.getPlayer(viewerId);
         if (viewer != null && viewer.isOnline()) {
            this.restoreViewer(viewer);
         }
      }

      this.hiddenByViewer.clear();
   }

   @EventHandler
   public void onQuit(PlayerQuitEvent event) {
      UUID uuid = event.getPlayer().getUniqueId();
      this.hiddenByViewer.remove(uuid);
      this.viewerQueues.remove(uuid);
      this.viewerChunk.remove(uuid);
      this.viewerEyeState.remove(uuid);
      this.pendingRefills.remove(uuid);
      this.occlusionRefreshes.remove(uuid);
      this.pendingOcclusionChanges.remove(uuid);
      this.pendingFullRefills.remove(uuid);
   }

   public int hiddenBlockCount() {
      int total = 0;
      for (Set<BlockPos> hidden : this.hiddenByViewer.values()) {
         total += hidden.size();
      }

      return total;
   }

   public int queuedBlockCount() {
      int total = 0;
      for (CaveBlockQueue<BlockPos> queue : this.viewerQueues.values()) {
         total += queue.size();
      }

      return total;
   }

   public int pendingOcclusionChangeCount() {
      int total = 0;
      for (Set<BlockPos> changes : this.pendingOcclusionChanges.values()) {
         total += changes.size();
      }

      return total;
   }

   private static long chunkKey(int x, int z) {
      return ((long)x << 32) ^ (z & 0xffffffffL);
   }

   private record BlockPos(UUID worldId, int x, int y, int z) {
   }

   private static final class CandidateBox {
      private int minX;
      private int minY;
      private int minZ;
      private int maxX;
      private int maxY;
      private int maxZ;

      private CandidateBox(int x, int y, int z) {
         this.minX = x;
         this.maxX = x;
         this.minY = y;
         this.maxY = y;
         this.minZ = z;
         this.maxZ = z;
      }

      static CandidateBox from(Iterable<BlockPos> positions) {
         CandidateBox box = null;
         for (BlockPos pos : positions) {
            if (box == null) {
               box = new CandidateBox(pos.x, pos.y, pos.z);
            } else {
               box.include(pos);
            }
         }

         return box;
      }

      static CandidateBox of(BlockPos pos) {
         return new CandidateBox(pos.x, pos.y, pos.z);
      }

      void include(BlockPos pos) {
         this.minX = Math.min(this.minX, pos.x);
         this.minY = Math.min(this.minY, pos.y);
         this.minZ = Math.min(this.minZ, pos.z);
         this.maxX = Math.max(this.maxX, pos.x);
         this.maxY = Math.max(this.maxY, pos.y);
         this.maxZ = Math.max(this.maxZ, pos.z);
      }

      boolean touchesBoundary(BlockPos pos) {
         return pos.x == this.minX || pos.x == this.maxX
            || pos.y == this.minY || pos.y == this.maxY
            || pos.z == this.minZ || pos.z == this.maxZ;
      }

      double centerX() {
         return (this.minX + this.maxX + 1) * 0.5;
      }

      double centerY() {
         return (this.minY + this.maxY + 1) * 0.5;
      }

      double centerZ() {
         return (this.minZ + this.maxZ + 1) * 0.5;
      }

      double radius() {
         double dx = this.maxX - this.minX + 1.0;
         double dy = this.maxY - this.minY + 1.0;
         double dz = this.maxZ - this.minZ + 1.0;
         return 0.5 * Math.sqrt(dx * dx + dy * dy + dz * dz);
      }
   }

   private record ChunkRequest(UUID worldId, int chunkX, int chunkZ) {
   }

   private record ChunkKey(UUID worldId, int chunkX, int chunkZ) {
   }

   private record EyeState(UUID worldId, double x, double y, double z, double dirX, double dirY, double dirZ, long timeMs) {
      EyeState(Location eye, long timeMs) {
         this(
            eye.getWorld() != null ? eye.getWorld().getUID() : new UUID(0L, 0L),
            eye.getX(), eye.getY(), eye.getZ(),
            eye.getDirection().getX(), eye.getDirection().getY(), eye.getDirection().getZ(),
            timeMs
         );
      }

      Vector direction() {
         return new Vector(this.dirX, this.dirY, this.dirZ);
      }
   }

   private static final class ScanJob {
      final ChunkRequest request;
      final World world;
      final ChunkSnapshot snapshot;
      final Set<BlockPos> keys = new HashSet<>();
      int column;

      ScanJob(ChunkRequest request, World world) {
         this.request = request;
         this.world = world;
         this.snapshot = world.getChunkAt(request.chunkX, request.chunkZ).getChunkSnapshot(true, false, false);
      }
   }
}
