package dev.kestrel.scripts;

import dev.kestrel.KestrelAC;
import dev.kestrel.utils.PotionEffects;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

/**
 * Temporary invisible no-AI entities spawned by scripts as aura bait. They are removed as soon as
 * the owner looks at them, moves too far away, the duration expires or the owner logs out.
 */
public final class DecoyManager implements Listener {
   private static final double[] DEFAULT_ANGLES = new double[]{180.0, 90.0, -90.0};
   private static final double MAX_LOOK_ANGLE_DEGREES = 35.0;
   private static final double MAX_OWNER_DISTANCE = 8.0;
   private final KestrelAC plugin;
   private final Map<String, Decoy> byId = new HashMap<>();
   private final Map<UUID, String> byOwner = new HashMap<>();
   private final Map<UUID, String> byEntity = new HashMap<>();
   private final Map<UUID, Long> cooldownUntil = new HashMap<>();
   private final BukkitTask task;
   private long nextId = 1L;

   public DecoyManager(KestrelAC plugin) {
      this.plugin = plugin;
      plugin.getServer().getPluginManager().registerEvents(this, plugin);
      this.task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 5L, 5L);
   }

   public String spawn(Player owner, double distance, double angleDegrees, long durationMs, boolean despawnOnLook) {
      if (owner == null || !owner.isOnline()) {
         return null;
      }

      UUID ownerId = owner.getUniqueId();
      long now = System.currentTimeMillis();
      Long cooldown = this.cooldownUntil.get(ownerId);
      if (cooldown != null && now < cooldown) {
         return null;
      }

      String existing = this.byOwner.get(ownerId);
      if (existing != null) {
         this.removeDecoy(existing, false);
      }

      double dist = Math.max(2.0, Math.min(3.1, distance));
      Location base = owner.getLocation();
      World world = base.getWorld();
      if (world == null) {
         return null;
      }

      double offset = Double.isFinite(angleDegrees)
         ? angleDegrees
         : DEFAULT_ANGLES[ThreadLocalRandom.current().nextInt(DEFAULT_ANGLES.length)];
      double yawRad = Math.toRadians(base.getYaw() + offset);
      double targetX = base.getX() - Math.sin(yawRad) * dist;
      double targetZ = base.getZ() + Math.cos(yawRad) * dist;
      Location spawnLocation = this.findSpawnLocation(world, targetX, base.getY(), targetZ, base.getYaw());
      if (spawnLocation == null) {
         return null;
      }

      Entity spawned;
      try {
         spawned = world.spawnEntity(spawnLocation, EntityType.VILLAGER);
      } catch (Throwable error) {
         return null;
      }

      if (!(spawned instanceof LivingEntity living)) {
         spawned.remove();
         return null;
      }

      this.configure(living);
      String id = "decoy-" + this.nextId++;
      Decoy decoy = new Decoy(id, ownerId, living.getUniqueId(), now + Math.max(500L, durationMs), despawnOnLook);
      this.byId.put(id, decoy);
      this.byOwner.put(ownerId, id);
      this.byEntity.put(living.getUniqueId(), id);
      this.cooldownUntil.put(ownerId, now + 2500L);
      return id;
   }

   private void configure(LivingEntity entity) {
      entity.setAI(false);
      entity.setSilent(true);
      entity.setInvulnerable(true);
      entity.setGravity(false);
      entity.setPersistent(false);
      entity.setRemoveWhenFarAway(true);
      entity.setCanPickupItems(false);
      if (PotionEffects.INVISIBILITY != null) {
         entity.addPotionEffect(new PotionEffect(PotionEffects.INVISIBILITY, 20 * 60 * 10, 0, false, false));
      }

      if (PotionEffects.FIRE_RESISTANCE != null) {
         entity.addPotionEffect(new PotionEffect(PotionEffects.FIRE_RESISTANCE, 20 * 60 * 10, 0, false, false));
      }
   }

   private Location findSpawnLocation(World world, double x, double y, double z, float yaw) {
      double[] verticalOffsets = new double[]{0.0, 1.0, -1.0};
      for (double offset : verticalOffsets) {
         Location candidate = new Location(world, x, y + offset, z, yaw, 0.0F);
         if (this.isSpawnable(candidate)) {
            return candidate;
         }
      }

      return null;
   }

   private boolean isSpawnable(Location location) {
      World world = location.getWorld();
      if (world == null || !world.isChunkLoaded(location.getBlockX() >> 4, location.getBlockZ() >> 4)) {
         return false;
      }

      Block feet = world.getBlockAt(location);
      Block head = world.getBlockAt(location.clone().add(0.0, 1.0, 0.0));
      Block below = world.getBlockAt(location.clone().add(0.0, -1.0, 0.0));
      return feet.isPassable() && head.isPassable() && !below.isPassable() && below.getType().isSolid();
   }

   public boolean isDecoy(Entity entity) {
      return entity != null && this.byEntity.containsKey(entity.getUniqueId());
   }

   public String decoyId(Entity entity) {
      return entity == null ? null : this.byEntity.get(entity.getUniqueId());
   }

   public boolean despawn(String id, UUID ownerId) {
      if (id == null) {
         return false;
      }

      Decoy decoy = this.byId.get(id);
      if (decoy == null) {
         return false;
      }

      if (ownerId != null && !decoy.owner.equals(ownerId)) {
         return false;
      }

      return this.removeDecoy(id, true);
   }

   public void removeByOwner(UUID ownerId) {
      if (ownerId == null) {
         return;
      }

      String id = this.byOwner.get(ownerId);
      if (id != null) {
         this.removeDecoy(id, false);
      }

      this.cooldownUntil.remove(ownerId);
   }

   public void removeAll() {
      for (String id : new ArrayList<>(this.byId.keySet())) {
         this.removeDecoy(id, false);
      }

      this.cooldownUntil.clear();
   }

   private boolean removeDecoy(String id, boolean cooldown) {
      Decoy decoy = this.byId.remove(id);
      if (decoy == null) {
         return false;
      }

      this.byOwner.remove(decoy.owner, id);
      this.byEntity.remove(decoy.entityUuid);
      Entity entity = Bukkit.getEntity(decoy.entityUuid);
      if (entity != null) {
         entity.remove();
      }

      if (cooldown) {
         this.cooldownUntil.put(decoy.owner, System.currentTimeMillis() + 2500L);
      }

      return true;
   }

   private void tick() {
      long now = System.currentTimeMillis();
      if (!this.cooldownUntil.isEmpty()) {
         this.cooldownUntil.values().removeIf(until -> until <= now);
      }

      if (this.byId.isEmpty()) {
         return;
      }

      List<String> toRemove = new ArrayList<>();
      for (Decoy decoy : this.byId.values()) {
         Entity entity = Bukkit.getEntity(decoy.entityUuid);
         Player owner = Bukkit.getPlayer(decoy.owner);
         if (entity == null || !entity.isValid() || owner == null || !owner.isOnline()) {
            toRemove.add(decoy.id);
            continue;
         }

         if (now >= decoy.expireAt || !owner.getWorld().equals(entity.getWorld())) {
            toRemove.add(decoy.id);
            continue;
         }

         Location ownerLocation = owner.getLocation();
         Location entityLocation = entity.getLocation();
         if (ownerLocation.distanceSquared(entityLocation) > MAX_OWNER_DISTANCE * MAX_OWNER_DISTANCE) {
            toRemove.add(decoy.id);
            continue;
         }

         if (decoy.despawnOnLook && this.isLookingAt(owner, entityLocation.clone().add(0.0, 1.2, 0.0))) {
            toRemove.add(decoy.id);
         }
      }

      for (String id : toRemove) {
         this.removeDecoy(id, true);
      }
   }

   private boolean isLookingAt(Player player, Location target) {
      Location eye = player.getEyeLocation();
      Vector toTarget = target.toVector().subtract(eye.toVector());
      if (toTarget.lengthSquared() < 1.0E-6) {
         return true;
      }

      Vector look = eye.getDirection();
      double angle = Math.toDegrees(look.angle(toTarget));
      return angle <= MAX_LOOK_ANGLE_DEGREES;
   }

   @EventHandler(priority = EventPriority.LOWEST)
   public void onDamage(EntityDamageEvent event) {
      if (this.byEntity.containsKey(event.getEntity().getUniqueId())) {
         event.setCancelled(true);
      }
   }

   public void shutdown() {
      this.task.cancel();
      this.removeAll();
   }

   private static final class Decoy {
      final String id;
      final UUID owner;
      final UUID entityUuid;
      final long expireAt;
      final boolean despawnOnLook;

      Decoy(String id, UUID owner, UUID entityUuid, long expireAt, boolean despawnOnLook) {
         this.id = id;
         this.owner = owner;
         this.entityUuid = entityUuid;
         this.expireAt = expireAt;
         this.despawnOnLook = despawnOnLook;
      }
   }
}
