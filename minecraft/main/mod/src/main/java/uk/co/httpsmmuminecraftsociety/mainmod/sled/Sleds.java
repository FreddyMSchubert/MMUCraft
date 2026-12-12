package uk.co.httpsmmuminecraftsociety.mainmod.sled;

import com.mojang.math.Transformation;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundMoveVehiclePacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.boat.ChestBoat;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import uk.co.httpsmmuminecraftsociety.mainmod.fakeItems.FakeItems;
import uk.co.httpsmmuminecraftsociety.mainmod.mixin.fishing.DisplayEntityAccessor;
import uk.co.httpsmmuminecraftsociety.mainmod.mixin.fishing.ItemDisplayEntityAccessor;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class Sleds {
    private static final String ITEM_ID = "sled";
    private static final String BOAT_TAG = "mainmod_sled";
    private static final String DISPLAY_TAG = "mainmod_sled_display";
    private static final String DISPLAY_CONFIGURED_TAG = "mainmod_sled_display_positioned";
    private static final String DISPLAY_OFFSET_TAG = "mainmod_sled_second_seat";
    private static final Set<ChestBoat> BOATS = new HashSet<>();
    private static final Set<Display.ItemDisplay> DISPLAYS = new HashSet<>();
    private static final Map<UUID, Display.ItemDisplay> DETACHED = new HashMap<>();
    private static final Map<Display.ItemDisplay, Integer> ORPHAN_TICKS = new HashMap<>();
    private static final Map<UUID, MotionState> MOTION = new HashMap<>();
    private static final double WALK_SPEED = 0.24D;
    private static final double TRAVEL_SPEED = 0.42D;
    private static final double MAX_SPEED = 0.85D;
    private static final int TRAVEL_TICKS = 400;
    private static final int SNOW_EDGE_TICKS = 6;

    private static final class MotionState {
        Vec3 lastPosition;
        Vec3 heading;
        double speed = WALK_SPEED;
        double rampRise;
        double rampRun;
        double launchVertical;
        double recentDrop;
        int rampSteps;
        float lastYaw;
        boolean snowFlight;
        int snowEdgeTicks;
        int rampAge;
        int launchCooldown;
        int stepCooldown;
        int travelTicks;
    }

    private Sleds() {}

    public static boolean isSled(Entity entity) {
        return entity instanceof ChestBoat && entity.entityTags().contains(BOAT_TAG);
    }

    public static InteractionResult onUse(Level level, Player player, InteractionHand hand) {
        if (!FakeItems.isSpecificFakeItem(player.getItemInHand(hand), ITEM_ID)) return null;
        if (!(level instanceof ServerLevel serverLevel) || !(player instanceof ServerPlayer serverPlayer)) return null;
        HitResult hit = player.pick(5.0D, 1.0F, false);
        return hit.getType() == HitResult.Type.BLOCK
                ? place(serverLevel, serverPlayer, hand, hit.getLocation()) : InteractionResult.PASS;
    }

    public static InteractionResult onUseOn(UseOnContext context) {
        Player player = context.getPlayer();
        if (player == null || !FakeItems.isSpecificFakeItem(player.getItemInHand(context.getHand()), ITEM_ID)) return null;
        if (!(context.getLevel() instanceof ServerLevel level) || !(player instanceof ServerPlayer serverPlayer)) return null;
        return place(level, serverPlayer, context.getHand(), context.getClickLocation());
    }

    private static InteractionResult place(ServerLevel level, ServerPlayer player, InteractionHand hand, Vec3 pos) {
        if (player.isPassenger()) return InteractionResult.FAIL;
        ChestBoat boat = EntityTypes.ACACIA_CHEST_BOAT.create(level, EntitySpawnReason.SPAWN_ITEM_USE);
        if (boat == null) return InteractionResult.FAIL;
        boat.setInitialPos(pos.x, pos.y, pos.z);
        boat.setYRot(player.getYRot());
        boat.setInvisible(true);
        if (!level.noCollision(boat, boat.getBoundingBox())) return InteractionResult.FAIL;
        boat.addTag(BOAT_TAG);
        if (!level.addFreshEntity(boat)) return InteractionResult.FAIL;
        attachDisplay(level, boat);
        player.getItemInHand(hand).consume(1, player);
        return InteractionResult.SUCCESS;
    }

    public static InteractionResult onUseEntity(Player player, Level level, InteractionHand hand,
                                                 Entity entity, @Nullable EntityHitResult hit) {
        if (!(level instanceof ServerLevel) || !isSled(entity)) return InteractionResult.PASS;
        ChestBoat boat = (ChestBoat) entity;
        if (boat.getPassengers().stream().anyMatch(Player.class::isInstance)) return InteractionResult.FAIL;
        Display.ItemDisplay display = attachedDisplay(boat);
        if (display != null) {
            display.stopRiding();
            DETACHED.put(boat.getUUID(), display);
        }
        return player.startRiding(boat) ? InteractionResult.SUCCESS_SERVER : InteractionResult.FAIL;
    }

    public static void onEntityLoad(Entity entity, ServerLevel level) {
        if (isSled(entity)) {
            entity.setInvisible(true);
            BOATS.add((ChestBoat) entity);
        }
        if (entity instanceof Display.ItemDisplay display && display.entityTags().contains(DISPLAY_TAG))
            DISPLAYS.add(display);
    }

    public static void onEntityUnload(Entity entity, ServerLevel level) {
        if (entity instanceof Display.ItemDisplay display) {
            DISPLAYS.remove(display);
            ORPHAN_TICKS.remove(display);
        }
        if (!isSled(entity)) return;
        ChestBoat boat = (ChestBoat) entity;
        BOATS.remove(boat);
        MOTION.remove(boat.getUUID());
        if (entity.getRemovalReason() != null && entity.getRemovalReason().shouldDestroy())
            discardDisplay(boat);
        else DETACHED.remove(boat.getUUID());
    }

    public static void tick(ServerLevel level) {
        for (Display.ItemDisplay display : Set.copyOf(DISPLAYS)) {
            if (display.level() != level || display.isRemoved()) continue;
            if (isSled(display.getVehicle()) || DETACHED.containsValue(display)) {
                ORPHAN_TICKS.remove(display);
            } else if (ORPHAN_TICKS.merge(display, 1, Integer::sum) >= 5) {
                display.discard();
            }
        }
        for (ChestBoat boat : BOATS) {
            if (boat.level() != level || boat.isRemoved()) continue;
            if (attachedDisplay(boat) == null) attachDisplay(level, boat);
            Display.ItemDisplay display = attachedDisplay(boat);
            if (display != null) {
                updateDisplayOffset(boat, display);
                display.setYRot(boat.getYRot());
            }

            MotionState state = MOTION.computeIfAbsent(boat.getUUID(), id -> new MotionState());
            Vec3 previous = state.lastPosition;
            state.lastPosition = boat.position();
            float previousYaw = state.lastYaw;
            state.lastYaw = boat.getYRot();
            boolean recentlyStepped = state.stepCooldown > 0;
            if (recentlyStepped) state.stepCooldown--;
            if (state.launchCooldown > 0) state.launchCooldown--;
            if (state.travelTicks > 0) state.travelTicks--;
            if (boat.onGround()) state.launchVertical = 0.0D;
            boolean snow = onSnow(level, boat);
            if (snow) {
                state.snowFlight = true;
                state.snowEdgeTicks = SNOW_EDGE_TICKS;
            } else if (boat.onGround()) {
                state.snowFlight = false;
                state.snowEdgeTicks = 0;
            } else if (state.snowEdgeTicks > 0) state.snowEdgeTicks--;
            if (previous == null) continue;

            Vec3 movement = boat.position().subtract(previous);
            Vec3 horizontal = new Vec3(movement.x, 0.0D, movement.z);
            double rise = Math.max(0.0D, movement.y);
            double drop = Math.max(0.0D, -movement.y);
            if (drop > 0.04D && state.snowFlight && !recentlyStepped) {
                state.speed = Math.min(MAX_SPEED, state.speed + dropGain(drop));
                state.recentDrop += drop;
                if (state.recentDrop >= 0.4D) state.travelTicks = TRAVEL_TICKS;
            }
            state.recentDrop = Math.max(0.0D, state.recentDrop - 0.02D);
            if (rise > 0.04D && snow) {
                state.speed = Math.max(WALK_SPEED, state.speed - climbCost(rise));
                state.rampRise += rise;
                state.rampSteps++;
                state.rampAge = 0;
            } else if ((state.rampRise > 0.0D && ++state.rampAge > 16)
                    || (drop > 0.35D && state.snowEdgeTicks == 0)) {
                state.rampRise = 0.0D;
                state.rampRun = 0.0D;
                state.rampSteps = 0;
            }
            if (state.rampRise > 0.0D) state.rampRun += horizontal.length();
            double target = state.travelTicks > 0 ? TRAVEL_SPEED : WALK_SPEED;
            state.speed = approachSpeed(state.speed, target);

            if (!(boat.getControllingPassenger() instanceof ServerPlayer rider)) continue;
            boolean forwardInput = boat.getPaddleState(0) && boat.getPaddleState(1);
            double yaw = Math.toRadians(boat.getYRot());
            Vec3 forward = new Vec3(-Math.sin(yaw), 0.0D, Math.cos(yaw));
            boolean stepped = forwardInput && rise < 0.05D
                    && stepUp(level, boat, rider, forward, horizontal.length(), state);
            boolean airborne = !boat.onGround();
            boolean active = snow || airborne && state.snowFlight || stepped;
            if (!active || !forwardInput && !airborne) continue;
            double turn = 0.0D;
            if (forwardInput) {
                turn = Math.max(-7.0D, Math.min(7.0D,
                        Mth.wrapDegrees(boat.getYRot() - previousYaw) * 1.5D));
                double headingYaw = Math.toRadians(boat.getYRot() + turn);
                state.heading = new Vec3(-Math.sin(headingYaw), 0.0D, Math.cos(headingYaw));
            } else if (state.heading == null) {
                state.heading = horizontal.lengthSqr() > 0.0025D ? horizontal.normalize() : forward;
            }

            double launchVelocity = Double.NaN;
            double grade = state.rampRise / Math.max(state.rampRun, 0.01D);
            if (airborne && !snow && drop > 0.02D && state.snowEdgeTicks > 0
                    && state.launchCooldown == 0 && forwardInput
                    && horizontal.length() > 0.12D && state.rampSteps >= 2
                    && state.rampRise >= 0.75D && state.rampRun >= 1.5D && grade <= 1.0D) {
                launchVelocity = Math.min(0.36D, 0.28D + state.speed * grade * 0.12D);
                state.launchVertical = launchVelocity;
                state.speed = Math.max(WALK_SPEED, state.speed - 0.04D);
                state.rampRise = 0.0D;
                state.rampRun = 0.0D;
                state.rampSteps = 0;
                state.launchCooldown = 40;
            }

            double friction = airborne ? 0.9D : boat.getGroundFriction();
            if (!Double.isFinite(friction) || friction < 0.3D) friction = 0.6D;
            double packetSpeed = Math.min(1.5D, (state.speed - (forwardInput ? 0.04D : 0.0D)) / friction);
            Vec3 velocity = horizontal.scale(0.1D).add(state.heading.scale(packetSpeed * 0.9D));
            if (stepped || airborne || Math.abs(turn) > 0.25D
                    || Math.abs(horizontal.length() - state.speed) > 0.015D
                    || horizontal.normalize().dot(state.heading) < 0.99D) {
                double vertical = Double.isNaN(launchVelocity)
                        ? stepped ? 0.0D : airborne ? movement.y - 0.04D : boat.getDeltaMovement().y
                        : launchVelocity;
                if (airborne && state.launchVertical > 0.0D) {
                    vertical = Math.max(vertical, state.launchVertical);
                    state.launchVertical = Math.max(0.0D, state.launchVertical - 0.07D);
                }
                boat.setDeltaMovement(velocity.x, vertical, velocity.z);
                rider.connection.send(new ClientboundSetEntityMotionPacket(boat));
            }
        }
    }

    static double approachSpeed(double speed, double target) {
        return Math.min(MAX_SPEED, speed > target
                ? Math.max(target, speed - 0.004D)
                : Math.min(target, speed + 0.006D));
    }

    static double dropGain(double drop) {
        return drop * 0.10D;
    }

    static double climbCost(double rise) {
        return rise * (0.02D + 0.08D * Math.min(1.0D, rise / 1.2D));
    }

    private static boolean onSnow(ServerLevel level, ChestBoat boat) {
        AABB box = boat.getBoundingBox();
        double[] xs = {boat.getX(), box.minX + 0.1D, box.maxX - 0.1D};
        double[] zs = {boat.getZ(), box.minZ + 0.1D, box.maxZ - 0.1D};
        for (double x : xs) for (double z : zs) {
            BlockPos below = BlockPos.containing(x, box.minY - 0.05D, z);
            if (snowy(level.getBlockState(below)) || snowy(level.getBlockState(below.above()))) return true;
        }
        return false;
    }

    private static boolean snowy(BlockState state) {
        return state.is(BlockTags.SNOW) || state.hasProperty(BlockStateProperties.SNOWY)
                && state.getValue(BlockStateProperties.SNOWY);
    }

    private static boolean stepUp(ServerLevel level, ChestBoat boat, ServerPlayer rider, Vec3 forward,
                                  double horizontalSpeed, MotionState state) {
        AABB box = boat.getBoundingBox();
        if (level.noBlockCollision(boat, box.move(0.0D, -0.1D, 0.0D))) return false;
        Vec3 probe = forward.scale(Math.min(0.6D, Math.max(0.35D, horizontalSpeed)));
        if (level.noBlockCollision(boat, box.move(probe))) return false;

        Vec3 before = boat.position();
        // A ridden boat uses client movement, so its normal server tick does not run this collision step.
        boat.move(MoverType.SELF, probe.add(0.0D, -0.1D, 0.0D));
        if (boat.getY() < before.y + 0.05D
                || boat.position().subtract(before).horizontalDistanceSqr() < 0.0025D) return false;
        double rise = boat.getY() - before.y;
        state.lastPosition = boat.position();
        state.speed = Math.max(WALK_SPEED, state.speed - climbCost(rise));
        state.rampRise += rise;
        state.rampRun += boat.position().subtract(before).horizontalDistance();
        state.rampSteps++;
        state.rampAge = 0;
        state.stepCooldown = 2;
        rider.connection.send(ClientboundMoveVehiclePacket.fromEntity(boat));
        return true;
    }

    private static Display.ItemDisplay attachedDisplay(ChestBoat boat) {
        for (Entity passenger : boat.getPassengers()) {
            if (passenger instanceof Display.ItemDisplay display && display.entityTags().contains(DISPLAY_TAG))
                return display;
        }
        return null;
    }

    private static void attachDisplay(ServerLevel level, ChestBoat boat) {
        Display.ItemDisplay display = DETACHED.remove(boat.getUUID());
        if (display == null || display.isRemoved()) {
            display = new Display.ItemDisplay(EntityTypes.ITEM_DISPLAY, level);
            display.addTag(DISPLAY_TAG);
            display.setNoGravity(true);
            display.setSilent(true);
            display.setPermanentlyInvulnerable(true);
            display.setPosRotInterpolationDuration(2);
            display.setPos(boat.position());
            ((ItemDisplayEntityAccessor) display).mainmod$setItemStack(FakeItems.createFakeItemStack(ITEM_ID, 1));
            ((ItemDisplayEntityAccessor) display).mainmod$setItemTransform(ItemDisplayContext.FIXED);
            ((DisplayEntityAccessor) display).mainmod$setShadowRadius(0.0F);
            ((DisplayEntityAccessor) display).mainmod$setShadowStrength(0.0F);
            if (!level.addFreshEntity(display)) return;
        }
        if (!display.startRiding(boat, true, false)) display.discard();
        else {
            boat.positionRider(display);
            updateDisplayOffset(boat, display);
        }
    }

    private static void updateDisplayOffset(ChestBoat boat, Display.ItemDisplay display) {
        boolean secondSeat = boat.getPassengers().indexOf(display) == 1;
        if (display.entityTags().contains(DISPLAY_CONFIGURED_TAG)
                && secondSeat == display.entityTags().contains(DISPLAY_OFFSET_TAG)) return;
        display.addTag(DISPLAY_CONFIGURED_TAG);
        if (secondSeat) display.addTag(DISPLAY_OFFSET_TAG);
        else display.removeTag(DISPLAY_OFFSET_TAG);
        ((DisplayEntityAccessor) display).mainmod$setTransformation(new Transformation(
                new Vector3f(0.0F, 0.5F, secondSeat ? 0.6F : 0.0F), new Quaternionf(),
                new Vector3f(1.45F, 1.0F, 1.45F), new Quaternionf()));
    }

    public static void discardDisplay(ChestBoat boat) {
        Display.ItemDisplay display = attachedDisplay(boat);
        if (display != null) display.discard();
        display = DETACHED.remove(boat.getUUID());
        if (display != null) display.discard();
    }

    public static void destroy(ChestBoat boat, ServerLevel level) {
        discardDisplay(boat);
        boat.kill(level);
        if (level.getGameRules().get(net.minecraft.world.level.gamerules.GameRules.ENTITY_DROPS))
            boat.spawnAtLocation(level, FakeItems.createFakeItemStack(ITEM_ID, 1));
    }

    public static void clear() {
        BOATS.clear();
        DISPLAYS.clear();
        DETACHED.clear();
        ORPHAN_TICKS.clear();
        MOTION.clear();
    }
}
