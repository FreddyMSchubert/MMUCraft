package uk.co.httpsmmuminecraftsociety.mainmod.fakeItems.charms.glider;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.Map;
import java.util.WeakHashMap;
import uk.co.httpsmmuminecraftsociety.mainmod.advancements.MasteryAdvancements;
import uk.co.httpsmmuminecraftsociety.mainmod.claims.ClaimsManager;
import uk.co.httpsmmuminecraftsociety.mainmod.fakeItems.charms.equippable.WingsCharm;
import uk.co.httpsmmuminecraftsociety.mainmod.performance.PerformanceSettings;

public final class GliderFlight {
    public static final double GLIDER_SPEED_BPS = 14.2;
    public static final double ELYTRA_SPEED_BPS = 20.0;
    public static final double BOOST_SPEED_BPS = 20.0;
    public static final double SPEED_DECAY_BPS_PER_TICK = 0.02;
    public static final double GRAVITY_STEP_DISTANCE = 16.0;
    public static final double GRAVITY_PER_STEP = 0.0001;
    public static final double UPWARD_DAMPING = 0.95;
    public static final int ASCENT_GRACE_TICKS = 50;

    private static final Map<ServerPlayer, FlightState> STATES = new WeakHashMap<>();

    static final class FlightState {
        double speedLimit = GLIDER_SPEED_BPS;
        int ascentGraceUntil;
        int impulseTick = Integer.MIN_VALUE;
        Vec3 previousPosition;
        Vec3 flightStart;
        double distanceSinceUpdraft;
        ResourceKey<Level> dimension;
        Updrafts.Updraft updraft;
    }

    public static void init() {
        ServerTickEvents.END_SERVER_TICK.register(server -> server.getPlayerList().getPlayers().forEach(GliderFlight::tick));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> STATES.clear());
    }

    public static void allowImpulseAscent(ServerPlayer player) {
        var chest = player.getItemBySlot(EquipmentSlot.CHEST);
        if (!GliderCharm.isGlider(chest) && !WingsCharm.hasUpdraft(chest)) return;
        FlightState state = STATES.computeIfAbsent(player, ignored -> new FlightState());
        state.ascentGraceUntil = player.tickCount + ASCENT_GRACE_TICKS;
        state.impulseTick = player.tickCount;
        state.distanceSinceUpdraft = 0;
    }

    public static boolean isWet(LivingEntity entity) {
        var box = entity.getBoundingBox().deflate(0.001);
        var level = entity.level();
        if (level.isRainingAt(entity.blockPosition())) return true;
        for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(box.minX, box.minY, box.minZ),
                BlockPos.containing(box.maxX, box.maxY, box.maxZ))) {
            var fluid = level.getFluidState(pos);
            if (!fluid.isEmpty() && pos.getY() + fluid.getHeight(level, pos) > box.minY) return true;
        }
        return false;
    }

    private static void tick(ServerPlayer player) {
        var chest = player.getItemBySlot(EquipmentSlot.CHEST);
        boolean glider = GliderCharm.isGlider(chest);
        boolean wings = WingsCharm.hasElytra(chest);
        boolean updraft = glider || WingsCharm.hasUpdraft(chest);
        if (!player.isAlive() || player.isSpectator() || player.getAbilities().flying
                || (!chest.is(Items.ELYTRA) && !wings) || !chest.has(DataComponents.GLIDER)) {
            STATES.remove(player);
            return;
        }

        FlightState state = STATES.computeIfAbsent(player, ignored -> new FlightState());
        Vec3 position = player.getBoundingBox().getCenter();
        if (!updraft) state.updraft = null;
        if (state.dimension != player.level().dimension()) {
            state.updraft = null;
            state.speedLimit = GLIDER_SPEED_BPS;
            state.distanceSinceUpdraft = 0;
            state.previousPosition = null;
            state.flightStart = null;
            state.dimension = player.level().dimension();
        }
        if (!player.isFallFlying()) {
            state.flightStart = null;
            state.updraft = null;
            state.speedLimit = GLIDER_SPEED_BPS;
            state.distanceSinceUpdraft = 0;
            state.previousPosition = position;
            if (player.tickCount >= state.ascentGraceUntil) STATES.remove(player);
            return;
        }
        if (!ClaimsManager.canPerform(player, player.level(), player.blockPosition(), ClaimsManager.GLIDING)) {
            player.stopFallFlying();
            STATES.remove(player);
            return;
        }
        if (glider) MasteryAdvancements.grant(player, "glider/fly");
        if (glider && !player.onGround()) {
            if (state.flightStart == null) state.flightStart = position;
            if (Math.hypot(position.x - state.flightStart.x, position.z - state.flightStart.z) >= 500) {
                MasteryAdvancements.grant(player, "glider/breath_of_the_wild");
            }
        } else state.flightStart = null;
        if (glider && isWet(player)) {
            player.stopFallFlying();
            STATES.remove(player);
            return;
        }

        // Use the server velocity for two ticks after an impulse.
        Vec3 velocity = player.tickCount <= state.impulseTick + 1
                ? player.getDeltaMovement() : player.getKnownMovement();
        Vec3 previous = state.previousPosition == null ? position.subtract(velocity) : state.previousPosition;
        state.previousPosition = position;
        if (glider) state.speedLimit = decaySpeedLimit(state.speedLimit);

        Vec3 original = velocity;
        Vec3 frameNormal = updraft ? BoostFrames.crossedFrame(player.level(), previous, position) : null;
        if (frameNormal != null) {
            if (glider) MasteryAdvancements.grant(player, "glider/amethyst_ring");
            double extra = BOOST_SPEED_BPS / 20.0 - velocity.dot(frameNormal);
            if (extra > 0) velocity = velocity.add(frameNormal.scale(extra));
            state.speedLimit = BOOST_SPEED_BPS;
            state.distanceSinceUpdraft = 0;
            state.ascentGraceUntil = player.tickCount + ASCENT_GRACE_TICKS;
        }

        if (updraft) {
            Updrafts.Updraft caught = Updrafts.findAt(player);
            if (caught != null) {
                state.distanceSinceUpdraft = 0;
                if (glider) MasteryAdvancements.grant(player, "glider/updraft");
            }
            else if (glider) state.distanceSinceUpdraft += Math.hypot(position.x - previous.x, position.z - previous.z);
            velocity = applyUpdraft(state, caught, velocity, player.getBoundingBox().minY, player.tickCount, glider);
            if (glider) velocity = velocity.add(0, -extraGravity(state.distanceSinceUpdraft), 0);
        }

        velocity = glider ? clampSpeed(velocity, state.speedLimit)
                : clampElytraSpeed(velocity, PerformanceSettings.elytraSpeedBps());
        if (velocity.distanceToSqr(original) > 1.0E-10) {
            player.setDeltaMovement(velocity);
            player.connection.send(new ClientboundSetEntityMotionPacket(player));
        }
    }

    static Vec3 applyUpdraft(FlightState state, Updrafts.Updraft caught, Vec3 velocity, double feetY, int tick,
                             boolean glider) {
        if (caught != null) state.updraft = caught;
        double lift = state.updraft == null ? 0 : state.updraft.liftAt(feetY, tick);
        double upwardSpeed = velocity.y;
        if (lift > 0) {
            upwardSpeed = Math.min(state.updraft.heatSource().maxUpwardSpeed(), upwardSpeed + lift);
            if (!glider) upwardSpeed = Math.max(velocity.y, upwardSpeed);
        }
        if (glider && state.updraft != null && tick >= state.ascentGraceUntil) {
            // Stop heat-driven ascent at the source ceiling. Other boosts can pass it.
            upwardSpeed = Math.min(upwardSpeed, Math.max(0, state.updraft.ceilingY() - feetY));
        }
        if (lift == 0) {
            state.updraft = null;
            if (glider && tick >= state.ascentGraceUntil && upwardSpeed > 0) upwardSpeed *= UPWARD_DAMPING;
        }
        return new Vec3(velocity.x, upwardSpeed, velocity.z);
    }

    public static double decaySpeedLimit(double speedLimit) {
        return Math.max(GLIDER_SPEED_BPS, speedLimit - SPEED_DECAY_BPS_PER_TICK);
    }

    static double extraGravity(double distanceSinceUpdraft) {
        return Math.floor(distanceSinceUpdraft / GRAVITY_STEP_DISTANCE) * GRAVITY_PER_STEP;
    }

    public static Vec3 clampSpeed(Vec3 velocity, double speedBps) {
        double limit = speedBps / 20.0;
        return velocity.lengthSqr() > limit * limit ? velocity.normalize().scale(limit) : velocity;
    }

    static Vec3 clampElytraSpeed(Vec3 velocity, double speedBps) {
        double limit = speedBps / 20.0;
        if (velocity.lengthSqr() <= limit * limit) return velocity;
        double y = Math.clamp(velocity.y, -limit, limit);
        double horizontal = Math.hypot(velocity.x, velocity.z);
        double horizontalLimit = Math.sqrt(Math.max(0, limit * limit - y * y));
        double scale = horizontal > 0 ? Math.min(1, horizontalLimit / horizontal) : 0;
        return new Vec3(velocity.x * scale, y, velocity.z * scale);
    }
}
