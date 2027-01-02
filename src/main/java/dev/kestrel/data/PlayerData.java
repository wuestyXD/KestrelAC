package dev.kestrel.data;

import dev.kestrel.ml.PredictionResult;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;

public class PlayerData {
   private final UUID uuid;
   private final String name;
   private int ping = 0;
   private long pingSum = 0L;
   private int pingSamples = 0;
   private int movementSamples = 0;
   private double horizontalSpeedSum = 0.0;
   private double horizontalSpeedMax = 0.0;
   private double verticalSpeedSum = 0.0;
   private double verticalSpeedAbsMax = 0.0;
   private double yawDeltaSum = 0.0;
   private double yawDeltaMax = 0.0;
   private double pitchDeltaSum = 0.0;
   private double timerDeviationSum = 0.0;
   private double timerDeviationMax = 0.0;
   private int cpsSamples = 0;
   private double cpsSum = 0.0;
   private double cpsMax = 0.0;
   private double cpsVarianceSum = 0.0;
   private int attackCount = 0;
   private double attackAngleSum = 0.0;
   private int blocksBroken = 0;
   private final AtomicInteger movementDrops = new AtomicInteger();
   private long lastTeleport = 0L;
   private long lastMovementPacketTime = 0L;
   private long lastPositionPacketTime = 0L;
   private long lastVelocity = 0L;
   private long lastSpeedTickNano = 0L;
   private long lastSprintSeenMs = 0L;
   private double watchLevel = 0.0;
   private long lastElytraBoostMs = 0L;
   private int elytraTicks = 0;
   private int elytraAscendStreak = 0;
   private int elytraHoverStreak = 0;
   private long lastSlipperyTimeMs = 0L;
   private long lastSoulBlockMs = 0L;
   private long lastGlidingTimeMs = 0L;
   private long lastSpecialMoveTimeMs = 0L;
   private int aimTargetId = -1;
   private double aimTargetX;
   private double aimTargetY;
   private double aimTargetZ;
   private double aimLookX;
   private double aimLookY;
   private double aimLookZ;
   private long aimLastAttackMs;
   private long aimWindowStartMs;
   private int aimWindowHits;
   private double aimWindowRotation;
   private boolean aimWindowFlagged;
   private final LinkedList<RotationSample> rotationSamples = new LinkedList<>();
   private final LinkedList<TargetAttack> targetAttacks = new LinkedList<>();
   private long snapWindowStartMs = 0L;
   private int snapAttempts = 0;
   private boolean snapFlagged = false;
   private long lastTargetBurstFlagMs = 0L;
   private int hitboxMissStreak = 0;
   private long fallFlyingWindowStartMs = 0L;
   private int fallFlyingCount = 0;
   private final List<Long> clickTimes = new ArrayList<>();
   private double cps = 0.0;
   private double cpsVariance = 0.0;
   private Location lastLocation;
   private double horizontalSpeed;
   private double verticalSpeed;
   private float lastYaw;
   private float lastPitch;
   private double yawDelta;
   private double pitchDelta;
   private final LinkedList<Location> positionHistory = new LinkedList<>();
   private static final int HISTORY_SIZE = 10;
   private final LinkedList<Long> moveTimes = new LinkedList<>();
   private double timerDeviation = 0.0;
   private long lastMoveTime = 0L;
   private long joinTime = System.currentTimeMillis();
   private int airTicks = 0;
   private double lastVelY = 0.0;
   private double lastVelX = 0.0;
   private double lastVelZ = 0.0;
   private boolean lastOnGround = true;
   private boolean wasOnGround = true;
   private int expectedFalls = 0;
   private int actualFalls = 0;
   private double fallDamageRatio = 1.0;
   private double noFallDistance = 0.0;
   private final LinkedList<Integer> fallWindow = new LinkedList<>();
   private int waterTicks = 0;
   private int wallTicks = 0;
   private double avgAttackAngle = 0.0;
   private double maxReach = 0.0;
   private final LinkedList<Double> reachHistory = new LinkedList<>();
   private final LinkedList<Double> angleHistory = new LinkedList<>();
   private int multiTargetHits = 0;
   private int totalHits = 0;
   private final LinkedList<UUID> targetWindow = new LinkedList<>();
   private UUID lastTarget;
   private long lastArmorEquipTick = 0L;
   private long bowDrawTick = 0L;
   private int blocksPlaced = 0;
   private int scaffoldSuspicious = 0;
   private double scaffoldRatio = 0.0;
   private int scaffoldStreak = 0;
   private final LinkedList<Integer> scaffoldWindow = new LinkedList<>();
   private long lastPlaceTick = 0L;
   private long lastBreakTick = 0L;
   private int breaksThisSecond = 0;
   private long breakSecondStart = 0L;
   private int placesThisSecond = 0;
   private long placeSecondStart = 0L;
   private boolean inventoryOpen = false;
   private int inventoryMoveStreak = 0;
   private boolean movingWithInventory = false;
   private long lastHitTime = 0L;
   private boolean awaitingKnockback = false;
   private int noKbStreak = 0;
   private long noKbLastTimeMs = 0L;
   private int flightOffsetStreak = 0;
   private int groundSpoofStreak = 0;
   private int speedStreak = 0;
   private int phaseTicks = 0;
   private double lastExpectedVelX = 0.0;
   private double lastExpectedVelZ = 0.0;
   private boolean expectingKnockback = false;
   private final ViolationLedger violations = new ViolationLedger();
   private boolean flagged = false;
   private boolean whitelisted = false;
   private volatile PredictionResult lastPrediction = null;
   private boolean predictionPending = false;
   private boolean movementDebug = false;
   private boolean frozen = false;
   private boolean markedCheat = false;
   private boolean markedLegit = false;
   private Location safeLocation;
   private long lastSetback = 0L;
   private Material feetBlock;
   private Material headBlock;
   private Material belowBlock;
   private Material northBlock;
   private Material southBlock;
   private Material eastBlock;
   private Material westBlock;
   private UUID blockSnapshotWorld;
   private int blockSnapshotX;
   private int blockSnapshotY;
   private int blockSnapshotZ;
   private long blockSnapshotBucket = -1L;

   public PlayerData(Player player) {
      this.uuid = player.getUniqueId();
      this.name = player.getName();
      this.lastLocation = player.getLocation();
      this.joinTime = System.currentTimeMillis();
   }

   public PlayerData(UUID uuid, String name) {
      this.uuid = uuid;
      this.name = name;
      this.joinTime = System.currentTimeMillis();
   }

   public synchronized void registerClick() {
      long now = System.currentTimeMillis();
      this.clickTimes.add(now);
      this.clickTimes.removeIf(t -> now - t > 1000L);
      this.cps = this.clickTimes.size();
      if (this.clickTimes.size() > 3) {
         List<Long> intervals = new ArrayList<>();

         for (int i = 1; i < this.clickTimes.size(); i++) {
            intervals.add(this.clickTimes.get(i) - this.clickTimes.get(i - 1));
         }

         double mean = intervals.stream().mapToLong(Long::longValue).average().orElse(0.0);
         this.cpsVariance = Math.sqrt(intervals.stream().mapToDouble(v -> Math.pow(v.longValue() - mean, 2.0)).average().orElse(0.0));
      }

      this.cpsSamples++;
      this.cpsSum += this.cps;
      this.cpsVarianceSum += this.cpsVariance;
      this.cpsMax = Math.max(this.cpsMax, this.cps);
   }

   public synchronized void updateRotation(float yaw, float pitch) {
      this.lastYaw = yaw;
      this.lastPitch = pitch;
      if (this.lastLocation != null) {
         this.lastLocation.setYaw(yaw);
         this.lastLocation.setPitch(pitch);
      }
   }

   public synchronized java.util.List<Location> getPositionHistorySnapshot() {
      java.util.List<Location> copy = new ArrayList<>(this.positionHistory.size());
      for (Location location : this.positionHistory) {
         copy.add(location.clone());
      }

      return copy;
   }

   public synchronized void updateMovement(Location to, float yaw, float pitch) {
      if (this.lastLocation == null) {
         this.lastLocation = to;
      } else {
         double dx = to.getX() - this.lastLocation.getX();
         double dz = to.getZ() - this.lastLocation.getZ();
         this.horizontalSpeed = Math.sqrt(dx * dx + dz * dz) * 20.0;
         this.verticalSpeed = (to.getY() - this.lastLocation.getY()) * 20.0;
         this.yawDelta = Math.abs(wrapYawDelta(this.lastYaw, yaw));
         this.pitchDelta = Math.abs(pitch - this.lastPitch);
         this.positionHistory.addLast(to.clone());
         if (this.positionHistory.size() > 10) {
            this.positionHistory.removeFirst();
         }

         long now = System.currentTimeMillis();
         if ((this.yawDelta >= 0.01 || this.pitchDelta >= 0.01) && (this.lastTeleport == 0L || now - this.lastTeleport > 1000L)) {
            this.recordRotation(now, this.yawDelta, this.pitchDelta);
         }

         if (this.lastMoveTime > 0L) {
            this.moveTimes.addLast(now - this.lastMoveTime);
            if (this.moveTimes.size() > 20) {
               this.moveTimes.removeFirst();
            }

            if (this.moveTimes.size() >= 10) {
               double avg = this.moveTimes.stream().mapToLong(Long::longValue).average().orElse(50.0);
               this.timerDeviation = Math.abs(avg - 50.0) / 50.0;
            }
         }

         this.movementSamples++;
         this.horizontalSpeedSum += this.horizontalSpeed;
         this.horizontalSpeedMax = Math.max(this.horizontalSpeedMax, this.horizontalSpeed);
         this.verticalSpeedSum += this.verticalSpeed;
         this.verticalSpeedAbsMax = Math.max(this.verticalSpeedAbsMax, Math.abs(this.verticalSpeed));
         this.yawDeltaSum += this.yawDelta;
         this.yawDeltaMax = Math.max(this.yawDeltaMax, this.yawDelta);
         this.pitchDeltaSum += this.pitchDelta;
         this.timerDeviationSum += this.timerDeviation;
         this.timerDeviationMax = Math.max(this.timerDeviationMax, this.timerDeviation);

         this.lastMoveTime = now;
         this.lastLocation = to;
         this.lastYaw = yaw;
         this.lastPitch = pitch;
      }
   }

   public synchronized void registerHit(double reach, double angle, UUID targetId) {
      this.reachHistory.addLast(reach);
      if (this.reachHistory.size() > 20) {
         this.reachHistory.removeFirst();
      }

      this.maxReach = this.reachHistory.stream().mapToDouble(Double::doubleValue).max().orElse(0.0);
      this.angleHistory.addLast(angle);
      if (this.angleHistory.size() > 20) {
         this.angleHistory.removeFirst();
      }

      this.avgAttackAngle = this.angleHistory.stream().mapToDouble(Double::doubleValue).average().orElse(0.0);
      this.totalHits++;
      this.attackCount++;
      this.attackAngleSum += angle;
      if (this.lastTarget != null && !this.lastTarget.equals(targetId)) {
         this.multiTargetHits++;
      }

      this.lastTarget = targetId;
      this.targetWindow.addLast(targetId);
      if (this.targetWindow.size() > 20) {
         this.targetWindow.removeFirst();
      }
   }

   public double getRecentMultiTargetRatio() {
      if (this.targetWindow.size() < 2) {
         return 0.0;
      }

      int switches = 0;
      UUID previous = null;
      for (UUID target : this.targetWindow) {
         if (previous != null && !previous.equals(target)) {
            switches++;
         }

         previous = target;
      }

      return (double)switches / (double)(this.targetWindow.size() - 1);
   }

   public double getMultiTargetRatio() {
      return this.totalHits == 0 ? 0.0 : (double)this.multiTargetHits / this.totalHits;
   }

   public synchronized void registerFallDamage(boolean took, double dist) {
      if (dist < 3.0) {
         return;
      }

      this.fallWindow.addLast(took ? 1 : 0);
      this.recalculateFallWindow();
   }

   public synchronized double getNoFallDistance() {
      return this.noFallDistance;
   }

   public synchronized void setNoFallDistance(double value) {
      this.noFallDistance = Math.max(0.0, value);
   }

   public synchronized void trimFallWindow(int size) {
      while (this.fallWindow.size() > size) {
         this.fallWindow.removeFirst();
      }

      this.recalculateFallWindow();
   }

   private void recalculateFallWindow() {
      this.expectedFalls = this.fallWindow.size();
      this.actualFalls = 0;

      for (Integer value : this.fallWindow) {
         this.actualFalls += value;
      }

      this.fallDamageRatio = this.expectedFalls > 0 ? (double)this.actualFalls / (double)this.expectedFalls : 1.0;
   }

   public synchronized void registerBlockPlace(boolean suspicious) {
      this.blocksPlaced++;
      this.scaffoldWindow.addLast(suspicious ? 1 : 0);
      this.recalculateScaffoldWindow();
   }

   public synchronized void trimScaffoldWindow(int size) {
      while (this.scaffoldWindow.size() > size) {
         this.scaffoldWindow.removeFirst();
      }

      this.recalculateScaffoldWindow();
   }

   private void recalculateScaffoldWindow() {
      this.scaffoldSuspicious = 0;

      for (Integer value : this.scaffoldWindow) {
         this.scaffoldSuspicious += value;
      }

      this.scaffoldRatio = this.scaffoldWindow.isEmpty() ? 0.0 : (double)this.scaffoldSuspicious / (double)this.scaffoldWindow.size();
   }

   public int getFallWindowSize() {
      return this.fallWindow.size();
   }

   public int getScaffoldWindowSize() {
      return this.scaffoldWindow.size();
   }

   public void addViolation(String check, double weight) {
      this.violations.add(check, weight);
   }

   public void decayViolation(String check, double amount) {
      this.violations.decay(check, amount);
   }

   public void clearViolations(String check) {
      this.violations.clear(check);
   }

   public double getViolationLevel(String check) {
      return this.violations.level(check);
   }

   public int getViolations(String check) {
      return this.violations.floorLevel(check);
   }

   public Location predictNextPosition() {
      if (this.positionHistory.size() < 3) {
         return this.lastLocation;
      }

      Location[] locs = this.positionHistory.toArray(new Location[0]);
      int n = locs.length;
      double px = locs[n - 1].getX() + (locs[n - 1].getX() - locs[n - 2].getX());
      double py = locs[n - 1].getY() + (locs[n - 1].getY() - locs[n - 2].getY());
      double pz = locs[n - 1].getZ() + (locs[n - 1].getZ() - locs[n - 2].getZ());
      return new Location(locs[n - 1].getWorld(), px, py, pz);
   }

   public UUID getUuid() {
      return this.uuid;
   }

   public String getName() {
      return this.name;
   }

   public int getPing() {
      return this.ping;
   }

   public synchronized void setPing(int ping) {
      this.ping = ping;
      this.pingSum += ping;
      this.pingSamples++;
   }

   public double getCps() {
      return this.cps;
   }

   public double getCpsVariance() {
      return this.cpsVariance;
   }

   public double getAvgAttackAngle() {
      return this.avgAttackAngle;
   }

   public double getMaxReach() {
      return this.maxReach;
   }

   public double getHorizontalSpeed() {
      return this.horizontalSpeed;
   }

   public double getVerticalSpeed() {
      return this.verticalSpeed;
   }

   public double getYawDelta() {
      return this.yawDelta;
   }

   public double getPitchDelta() {
      return this.pitchDelta;
   }

   public float getLastPitch() {
      return this.lastPitch;
   }

   public double getFallDamageRatio() {
      return this.fallDamageRatio;
   }

   public double getTimerDeviation() {
      return this.timerDeviation;
   }

   public double getScaffoldRatio() {
      return this.scaffoldRatio;
   }

   public int getAirTicks() {
      return this.airTicks;
   }

   public void setAirTicks(int t) {
      this.airTicks = t;
   }

   public int getWaterTicks() {
      return this.waterTicks;
   }

   public void setWaterTicks(int t) {
      this.waterTicks = t;
   }

   public int getWallTicks() {
      return this.wallTicks;
   }

   public void setWallTicks(int t) {
      this.wallTicks = t;
   }

   public int getPhaseTicks() {
      return this.phaseTicks;
   }

   public void setPhaseTicks(int t) {
      this.phaseTicks = t;
   }

   public int getFlightOffsetStreak() {
      return this.flightOffsetStreak;
   }

   public void setFlightOffsetStreak(int value) {
      this.flightOffsetStreak = Math.max(0, value);
   }
   
   public int getSpeedStreak() {
      return this.speedStreak;
   }

   public void setSpeedStreak(int value) {
      this.speedStreak = Math.max(0, value);
   }

   public int getGroundSpoofStreak() {
      return this.groundSpoofStreak;
   }

   public void setGroundSpoofStreak(int value) {
      this.groundSpoofStreak = Math.max(0, value);
   }

   public long getLastArmorEquipTick() {
      return this.lastArmorEquipTick;
   }

   public void setLastArmorEquipTick(long t) {
      this.lastArmorEquipTick = t;
   }

   public long getBowDrawTick() {
      return this.bowDrawTick;
   }

   public void setBowDrawTick(long t) {
      this.bowDrawTick = t;
   }

   public long getLastPlaceTick() {
      return this.lastPlaceTick;
   }

   public void setLastPlaceTick(long t) {
      this.lastPlaceTick = t;
   }

   public long getLastBreakTick() {
      return this.lastBreakTick;
   }

   public void setLastBreakTick(long t) {
      this.lastBreakTick = t;
   }

   public synchronized int getBreaksThisSecond() {
      return this.breaksThisSecond;
   }

   public synchronized void setBreaksThisSecond(int b) {
      this.breaksThisSecond = b;
   }

   public synchronized long getBreakSecondStart() {
      return this.breakSecondStart;
   }

   public synchronized void setBreakSecondStart(long t) {
      this.breakSecondStart = t;
   }

   public boolean isInventoryOpen() {
      return this.inventoryOpen;
   }

   public synchronized int getInventoryMoveStreak() {
      return this.inventoryMoveStreak;
   }

   public synchronized void setInventoryMoveStreak(int v) {
      this.inventoryMoveStreak = v;
   }

   public void setInventoryOpen(boolean b) {
      this.inventoryOpen = b;
   }

   public boolean isMovingWithInventory() {
      return this.movingWithInventory;
   }

   public void setMovingWithInventory(boolean b) {
      this.movingWithInventory = b;
   }

   public boolean isExpectingKnockback() {
      return this.expectingKnockback;
   }

   public void setExpectingKnockback(boolean b) {
      this.expectingKnockback = b;
   }

   public double getLastExpectedVelX() {
      return this.lastExpectedVelX;
   }

   public void setLastExpectedVelX(double v) {
      this.lastExpectedVelX = v;
   }

   public double getLastExpectedVelZ() {
      return this.lastExpectedVelZ;
   }

   public void setLastExpectedVelZ(double v) {
      this.lastExpectedVelZ = v;
   }

   public long getJoinTime() {
      return this.joinTime;
   }

   public double getTotalViolations() {
      return this.violations.total();
   }

   public synchronized boolean isFlagged() {
      return this.flagged;
   }

   public synchronized void setFlagged(boolean b) {
      this.flagged = b;
   }

   public void invalidateBlockSnapshot() {
      this.blockSnapshotBucket = -1L;
   }

   public void updateBlockSnapshot(Location location) {
      World world = location.getWorld();
      if (world == null) {
         return;
      }

      int x = location.getBlockX();
      int y = location.getBlockY();
      int z = location.getBlockZ();
      long bucket = System.currentTimeMillis() / 50L;
      if (bucket == this.blockSnapshotBucket
         && world.getUID().equals(this.blockSnapshotWorld)
         && x == this.blockSnapshotX
         && y == this.blockSnapshotY
         && z == this.blockSnapshotZ) {
         return;
      }

      Block feet = world.getBlockAt(x, y, z);
      this.feetBlock = feet.getType();
      this.headBlock = world.getBlockAt(x, y + 1, z).getType();
      this.belowBlock = world.getBlockAt(x, y - 1, z).getType();
      this.northBlock = world.getBlockAt(x, y, z - 1).getType();
      this.southBlock = world.getBlockAt(x, y, z + 1).getType();
      this.eastBlock = world.getBlockAt(x + 1, y, z).getType();
      this.westBlock = world.getBlockAt(x - 1, y, z).getType();
      this.blockSnapshotWorld = world.getUID();
      this.blockSnapshotX = x;
      this.blockSnapshotY = y;
      this.blockSnapshotZ = z;
      this.blockSnapshotBucket = bucket;
   }

   public Material getFeetBlock() {
      return this.feetBlock;
   }

   public Material getHeadBlock() {
      return this.headBlock;
   }

   public Material getBelowBlock() {
      return this.belowBlock;
   }

   public Material getNorthBlock() {
      return this.northBlock;
   }

   public Material getSouthBlock() {
      return this.southBlock;
   }

   public Material getEastBlock() {
      return this.eastBlock;
   }

   public Material getWestBlock() {
      return this.westBlock;
   }

   public Location getSafeLocation() {
      return this.safeLocation == null ? null : this.safeLocation.clone();
   }

   public void setSafeLocation(Location location) {
      this.safeLocation = location == null ? null : location.clone();
   }

   public long getLastSetback() {
      return this.lastSetback;
   }

   public void setLastSetback(long time) {
      this.lastSetback = time;
   }

   public boolean isWhitelisted() {
      return this.whitelisted;
   }

   public void setWhitelisted(boolean b) {
      this.whitelisted = b;
   }

   public synchronized PredictionResult getLastPrediction() {
      return this.lastPrediction;
   }

   public synchronized void setLastPrediction(PredictionResult p) {
      this.lastPrediction = p;
   }

   public synchronized boolean tryStartPrediction() {
      if (this.predictionPending) {
         return false;
      }

      this.predictionPending = true;
      return true;
   }

   public synchronized void finishPrediction() {
      this.predictionPending = false;
   }
   
   public boolean isFrozen() {
      return this.frozen;
   }

   public void setFrozen(boolean value) {
      this.frozen = value;
   }

   public boolean isMovementDebug() {
      return this.movementDebug;
   }

   public void setMovementDebug(boolean value) {
      this.movementDebug = value;
   }

   public boolean isMarkedCheat() {
      return this.markedCheat;
   }

   public void setMarkedCheat(boolean b) {
      this.markedCheat = b;
   }

   public boolean isMarkedLegit() {
      return this.markedLegit;
   }

   public void setMarkedLegit(boolean b) {
      this.markedLegit = b;
   }

   public Location getLastLocation() {
      return this.lastLocation;
   }

   public Map<String, Double> getAllViolations() {
      return this.violations.snapshot();
   }

   public LinkedList<Location> getPositionHistory() {
      return this.positionHistory;
   }

   public double getLastVelY() {
      return this.lastVelY;
   }

   public void setLastVelY(double v) {
      this.lastVelY = v;
   }

   public double getLastVelX() {
      return this.lastVelX;
   }

   public void setLastVelX(double v) {
      this.lastVelX = v;
   }

   public double getLastVelZ() {
      return this.lastVelZ;
   }

   public void setLastVelZ(double v) {
      this.lastVelZ = v;
   }

   public boolean isLastOnGround() {
      return this.lastOnGround;
   }

   public void setLastOnGround(boolean b) {
      this.wasOnGround = this.lastOnGround;
      this.lastOnGround = b;
   }

   public boolean isWasOnGround() {
      return this.wasOnGround;
   }

   public synchronized int getPlacesThisSecond() {
      return this.placesThisSecond;
   }

   public synchronized void setPlacesThisSecond(int v) {
      this.placesThisSecond = v;
   }

   public long getPlaceSecondStart() {
      return this.placeSecondStart;
   }

   public void setPlaceSecondStart(long v) {
      this.placeSecondStart = v;
   }

   public long getLastHitTime() {
      return this.lastHitTime;
   }

   public void setLastHitTime(long v) {
      this.lastHitTime = v;
   }

   public boolean isAwaitingKnockback() {
      return this.awaitingKnockback;
   }

   public void setAwaitingKnockback(boolean b) {
      this.awaitingKnockback = b;
   }

   public int getNoKbStreak() {
      return this.noKbStreak;
   }

   public void setNoKbStreak(int v) {
      this.noKbStreak = v;
   }

   public synchronized long getNoKbLastTimeMs() {
      return this.noKbLastTimeMs;
   }

   public synchronized void setNoKbLastTimeMs(long value) {
      this.noKbLastTimeMs = value;
   }

   public synchronized void registerBlockBreak() {
      this.blocksBroken++;
   }

   public synchronized int getMovementSamples() {
      return this.movementSamples;
   }

   public synchronized double getHorizontalSpeedAverage() {
      return this.movementSamples == 0 ? 0.0 : this.horizontalSpeedSum / this.movementSamples;
   }

   public synchronized double getHorizontalSpeedMax() {
      return this.horizontalSpeedMax;
   }

   public synchronized double getVerticalSpeedAverage() {
      return this.movementSamples == 0 ? 0.0 : this.verticalSpeedSum / this.movementSamples;
   }

   public synchronized double getVerticalSpeedAbsMax() {
      return this.verticalSpeedAbsMax;
   }

   public synchronized double getYawDeltaAverage() {
      return this.movementSamples == 0 ? 0.0 : this.yawDeltaSum / this.movementSamples;
   }

   public synchronized double getYawDeltaMax() {
      return this.yawDeltaMax;
   }

   public synchronized double getPitchDeltaAverage() {
      return this.movementSamples == 0 ? 0.0 : this.pitchDeltaSum / this.movementSamples;
   }

   public synchronized double getTimerDeviationAverage() {
      return this.movementSamples == 0 ? 0.0 : this.timerDeviationSum / this.movementSamples;
   }

   public synchronized double getTimerDeviationMax() {
      return this.timerDeviationMax;
   }

   public synchronized int getCpsSamples() {
      return this.cpsSamples;
   }

   public synchronized double getAverageCps() {
      return this.cpsSamples == 0 ? 0.0 : this.cpsSum / this.cpsSamples;
   }

   public synchronized double getMaxCps() {
      return this.cpsMax;
   }

   public synchronized double getAverageCpsVariance() {
      return this.cpsSamples == 0 ? 0.0 : this.cpsVarianceSum / this.cpsSamples;
   }

   public synchronized int getAttackCount() {
      return this.attackCount;
   }

   public synchronized double getAverageAttackAngle() {
      return this.attackCount == 0 ? 0.0 : this.attackAngleSum / this.attackCount;
   }

   public synchronized int getBlocksPlaced() {
      return this.blocksPlaced;
   }

   public synchronized int getBlocksBroken() {
      return this.blocksBroken;
   }

   public synchronized double getAveragePing() {
      return this.pingSamples == 0 ? 0.0 : (double)this.pingSum / (double)this.pingSamples;
   }

   public int getMovementDrops() {
      return this.movementDrops.get();
   }

   public void addMovementDrops(int count) {
      if (count > 0) {
         this.movementDrops.addAndGet(count);
      }
   }

   public void incrementMovementDrops() {
      this.movementDrops.incrementAndGet();
   }

   public void resetMovementDrops() {
      this.movementDrops.set(0);
   }

   public synchronized long getLastSlipperyTimeMs() {
      return this.lastSlipperyTimeMs;
   }

   public synchronized void markSlippery(long timeMs) {
      this.lastSlipperyTimeMs = timeMs;
   }

   public synchronized long getLastSoulBlockMs() {
      return this.lastSoulBlockMs;
   }

   public synchronized void markSoulBlock(long timeMs) {
      this.lastSoulBlockMs = timeMs;
   }

   /**
    * Tracks rotation between consecutive hits on the same stationary target. Returns a detail
    * string when the player keeps rotating the camera while hitting an unmoving target.
    */
   public synchronized String registerAimAttack(
      int targetId, double targetX, double targetY, double targetZ, double lookX, double lookY, double lookZ, double angleToTarget, long nowMs
   ) {
      double length = Math.sqrt(lookX * lookX + lookY * lookY + lookZ * lookZ);
      if (length < 1.0E-6) {
         return null;
      }

      lookX /= length;
      lookY /= length;
      lookZ /= length;
      double moved = Math.sqrt(
         (targetX - this.aimTargetX) * (targetX - this.aimTargetX)
            + (targetY - this.aimTargetY) * (targetY - this.aimTargetY)
            + (targetZ - this.aimTargetZ) * (targetZ - this.aimTargetZ)
      );
      boolean sameWindow = targetId == this.aimTargetId
         && nowMs - this.aimLastAttackMs <= 1500L
         && nowMs - this.aimWindowStartMs <= 2500L
         && moved <= 0.25
         && angleToTarget <= 35.0;
      if (!sameWindow) {
         this.aimTargetId = targetId;
         this.aimTargetX = targetX;
         this.aimTargetY = targetY;
         this.aimTargetZ = targetZ;
         this.aimLookX = lookX;
         this.aimLookY = lookY;
         this.aimLookZ = lookZ;
         this.aimLastAttackMs = nowMs;
         this.aimWindowStartMs = nowMs;
         this.aimWindowHits = 1;
         this.aimWindowRotation = 0.0;
         this.aimWindowFlagged = false;
         return null;
      }

      double dot = Math.max(-1.0, Math.min(1.0, this.aimLookX * lookX + this.aimLookY * lookY + this.aimLookZ * lookZ));
      double delta = Math.toDegrees(Math.acos(dot));
      this.aimWindowHits++;
      this.aimWindowRotation += delta;
      this.aimLookX = lookX;
      this.aimLookY = lookY;
      this.aimLookZ = lookZ;
      this.aimLastAttackMs = nowMs;
      this.aimTargetX = targetX;
      this.aimTargetY = targetY;
      this.aimTargetZ = targetZ;
      if (!this.aimWindowFlagged && this.aimWindowHits >= 4 && this.aimWindowRotation >= 12.0) {
         this.aimWindowFlagged = true;
         double average = this.aimWindowRotation / (double)(this.aimWindowHits - 1);
         return String.format("aimRotation=%.1f\u00b0 over %d stationary hits (avg %.1f\u00b0)", this.aimWindowRotation, this.aimWindowHits, average);
      }

      return null;
   }

   /**
    * Difference between two yaw angles in degrees, normalized to [-180, 180] so crossing the
    * -180/180 wrap does not look like a huge rotation.
    */
   public static double wrapYawDelta(float from, float to) {
      double delta = ((double)to - (double)from) % 360.0;
      if (delta > 180.0) {
         delta -= 360.0;
      } else if (delta < -180.0) {
         delta += 360.0;
      }

      return delta;
   }

   public synchronized void recordRotation(long nowMs, double yawDelta, double pitchDelta) {
      if (!Double.isFinite(yawDelta) || !Double.isFinite(pitchDelta)) {
         return;
      }

      double yaw = Math.abs(yawDelta);
      double pitch = Math.abs(pitchDelta);
      if (yaw < 0.01 && pitch < 0.01) {
         return;
      }

      this.rotationSamples.addLast(new RotationSample(nowMs, yaw, pitch));
      if (this.rotationSamples.size() > 24) {
         this.rotationSamples.removeFirst();
      }
   }

   /**
    * Counts attacks that immediately follow a large rotation within the snap window. Returns a
    * detail string once enough snap attacks happen inside one reset window.
    */
   public synchronized String registerSnapAttack(long nowMs, double minAngle, long windowMs, int required, long resetMs) {
      if (minAngle <= 0.0 || windowMs <= 0L || required <= 1 || resetMs <= 0L) {
         return null;
      }

      double maxDelta = 0.0;
      for (RotationSample sample : this.rotationSamples) {
         long age = nowMs - sample.timeMs();
         if (age >= 0L && age <= windowMs) {
            maxDelta = Math.max(maxDelta, Math.max(sample.yawDelta(), sample.pitchDelta()));
         }
      }

      if (maxDelta < minAngle) {
         return null;
      }

      if (this.snapWindowStartMs == 0L || nowMs < this.snapWindowStartMs || nowMs - this.snapWindowStartMs > resetMs) {
         this.snapWindowStartMs = nowMs;
         this.snapAttempts = 0;
         this.snapFlagged = false;
      }

      this.snapAttempts++;
      if (!this.snapFlagged && this.snapAttempts >= required) {
         this.snapFlagged = true;
         return String.format(
            Locale.ROOT,
            "aimSnap hits=%d maxSnap=%.1f° (>=%.1f°) in %dms",
            this.snapAttempts,
            maxDelta,
            minAngle,
            nowMs - this.snapWindowStartMs
         );
      }

      return null;
   }

   /**
    * Detects several different attack targets inside one short window. Repeats on the same target
    * never count, and results are rate limited so one burst does not spam flags every hit.
    */
   public synchronized String registerTargetBurst(UUID targetId, long nowMs, int requiredDistinct, long windowMs) {
      if (targetId == null || requiredDistinct <= 1 || windowMs <= 0L) {
         return null;
      }

      this.targetAttacks.addLast(new TargetAttack(targetId, nowMs));
      if (this.targetAttacks.size() > 32) {
         this.targetAttacks.removeFirst();
      }

      while (!this.targetAttacks.isEmpty() && nowMs - this.targetAttacks.getFirst().timeMs() > windowMs) {
         this.targetAttacks.removeFirst();
      }

      if (this.targetAttacks.isEmpty()
         || (this.lastTargetBurstFlagMs > 0L && nowMs >= this.lastTargetBurstFlagMs && nowMs - this.lastTargetBurstFlagMs < 1000L)) {
         return null;
      }

      Set<UUID> distinct = new HashSet<>();
      for (TargetAttack attack : this.targetAttacks) {
         distinct.add(attack.targetId());
      }

      if (distinct.size() < requiredDistinct) {
         return null;
      }

      this.lastTargetBurstFlagMs = nowMs;
      long span = nowMs - this.targetAttacks.getFirst().timeMs();
      return String.format(Locale.ROOT, "multiTarget distinct=%d in %dms", distinct.size(), span);
   }

   public synchronized long getLastGlidingTimeMs() {
      return this.lastGlidingTimeMs;
   }

   public synchronized void markGliding(long timeMs) {
      this.lastGlidingTimeMs = timeMs;
   }

   public synchronized long getLastSpecialMoveTimeMs() {
      return this.lastSpecialMoveTimeMs;
   }

   public synchronized void markSpecialMove(long timeMs) {
      this.lastSpecialMoveTimeMs = timeMs;
   }

   public synchronized long getLastElytraBoostMs() {
      return this.lastElytraBoostMs;
   }

   public synchronized void markElytraBoost(long timeMs) {
      this.lastElytraBoostMs = timeMs;
   }

   public synchronized int getElytraTicks() {
      return this.elytraTicks;
   }

   public synchronized void setElytraTicks(int value) {
      this.elytraTicks = value;
   }

   public synchronized int getElytraAscendStreak() {
      return this.elytraAscendStreak;
   }

   public synchronized void setElytraAscendStreak(int value) {
      this.elytraAscendStreak = value;
   }

   public synchronized int getElytraHoverStreak() {
      return this.elytraHoverStreak;
   }

   public synchronized void setElytraHoverStreak(int value) {
      this.elytraHoverStreak = value;
   }

   public synchronized int registerHitboxResult(boolean hit) {
      if (hit) {
         this.hitboxMissStreak = 0;
      } else {
         this.hitboxMissStreak++;
      }

      return this.hitboxMissStreak;
   }

   public synchronized void resetHitboxMissStreak() {
      this.hitboxMissStreak = 0;
   }

   public synchronized boolean isRecentlyGliding(long nowMs, long windowMs) {
      return this.lastGlidingTimeMs > 0L && nowMs - this.lastGlidingTimeMs <= windowMs;
   }

   public synchronized int registerFallFlying(long nowMs, long windowMs) {
      if (this.fallFlyingWindowStartMs == 0L
         || nowMs < this.fallFlyingWindowStartMs
         || nowMs - this.fallFlyingWindowStartMs > windowMs) {
         this.fallFlyingWindowStartMs = nowMs;
         this.fallFlyingCount = 0;
      }

      return ++this.fallFlyingCount;
   }

   public synchronized void resetFallFlyingCount() {
      this.fallFlyingWindowStartMs = 0L;
      this.fallFlyingCount = 0;
   }

   public synchronized double getWatchLevel() {
      return this.watchLevel;
   }

   public synchronized double addWatch(double amount) {
      if (Double.isFinite(amount) && amount > 0.0) {
         this.watchLevel = Math.min(100.0, this.watchLevel + amount);
      }

      return this.watchLevel;
   }

   public synchronized void decayWatch(double amount) {
      if (Double.isFinite(amount) && amount > 0.0 && this.watchLevel > 0.0) {
         this.watchLevel = Math.max(0.0, this.watchLevel - amount);
      }
   }

   public synchronized long getLastSprintSeenMs() {
      return this.lastSprintSeenMs;
   }

   public synchronized void markSprintSeen(long timeMs) {
      this.lastSprintSeenMs = timeMs;
   }

   public synchronized long getLastSpeedTickNano() {
      return this.lastSpeedTickNano;
   }

   public synchronized void setLastSpeedTickNano(long value) {
      this.lastSpeedTickNano = value;
   }

   public synchronized long getLastMovementPacketTime() {
      return this.lastMovementPacketTime;
   }

   public synchronized long getLastPositionPacketTime() {
      return this.lastPositionPacketTime;
   }

   public synchronized void setLastPositionPacketTime(long value) {
      this.lastPositionPacketTime = value;
   }

   public synchronized void setLastMovementPacketTime(long value) {
      this.lastMovementPacketTime = value;
   }

   public void markTeleport() {
      this.lastTeleport = System.currentTimeMillis();
   }

   public boolean isTeleportGrace(long now, long graceMs) {
      return this.lastTeleport > 0L && now - this.lastTeleport <= graceMs;
   }

   public void markVelocity() {
      this.lastVelocity = System.currentTimeMillis();
   }

   public boolean isVelocityGrace(long now, long graceMs) {
      return this.lastVelocity > 0L && now - this.lastVelocity <= graceMs;
   }

   public synchronized long getSessionMinutes() {
      return Math.max(1L, (System.currentTimeMillis() - this.joinTime) / 60000L);
   }

   public synchronized void resetSessionAggregates() {
      this.pingSum = 0L;
      this.pingSamples = 0;
      this.movementSamples = 0;
      this.horizontalSpeedSum = 0.0;
      this.horizontalSpeedMax = 0.0;
      this.verticalSpeedSum = 0.0;
      this.verticalSpeedAbsMax = 0.0;
      this.yawDeltaSum = 0.0;
      this.yawDeltaMax = 0.0;
      this.pitchDeltaSum = 0.0;
      this.timerDeviationSum = 0.0;
      this.timerDeviationMax = 0.0;
      this.cpsSamples = 0;
      this.cpsSum = 0.0;
      this.cpsMax = 0.0;
      this.cpsVarianceSum = 0.0;
      this.attackCount = 0;
      this.attackAngleSum = 0.0;
      this.blocksBroken = 0;
      this.clickTimes.clear();
      this.moveTimes.clear();
      this.positionHistory.clear();
      this.lastMoveTime = 0L;
      this.lastSpeedTickNano = 0L;
      this.lastSprintSeenMs = 0L;
      this.watchLevel = 0.0;
      this.lastSlipperyTimeMs = 0L;
      this.lastSoulBlockMs = 0L;
      this.lastGlidingTimeMs = 0L;
      this.lastSpecialMoveTimeMs = 0L;
      this.lastElytraBoostMs = 0L;
      this.elytraTicks = 0;
      this.elytraAscendStreak = 0;
      this.elytraHoverStreak = 0;
      this.aimTargetId = -1;
      this.aimWindowHits = 0;
      this.aimWindowRotation = 0.0;
      this.aimWindowFlagged = false;
      this.rotationSamples.clear();
      this.targetAttacks.clear();
      this.snapWindowStartMs = 0L;
      this.snapAttempts = 0;
      this.snapFlagged = false;
      this.lastTargetBurstFlagMs = 0L;
      this.hitboxMissStreak = 0;
      this.fallFlyingWindowStartMs = 0L;
      this.fallFlyingCount = 0;
      this.noFallDistance = 0.0;
      this.noKbStreak = 0;
      this.noKbLastTimeMs = 0L;
      this.lastMovementPacketTime = 0L;
      this.lastPositionPacketTime = 0L;
      this.predictionPending = false;
      this.blockSnapshotWorld = null;
      this.blockSnapshotBucket = -1L;
   }

   public synchronized void startSession() {
      this.joinTime = System.currentTimeMillis();
      this.resetSessionAggregates();
   }

   private record RotationSample(long timeMs, double yawDelta, double pitchDelta) {
   }

   private record TargetAttack(UUID targetId, long timeMs) {
   }
}
