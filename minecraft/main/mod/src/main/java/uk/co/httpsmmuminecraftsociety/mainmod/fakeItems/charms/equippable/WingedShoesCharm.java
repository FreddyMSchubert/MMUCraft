package uk.co.httpsmmuminecraftsociety.mainmod.fakeItems.charms.equippable;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import uk.co.httpsmmuminecraftsociety.mainmod.fakeItems.charms.CharmsManager;
import uk.co.httpsmmuminecraftsociety.mainmod.fakeItems.charms.def.Charm;
import uk.co.httpsmmuminecraftsociety.mainmod.fakeItems.charms.def.EquippedTickCallbackCharm;
import uk.co.httpsmmuminecraftsociety.mainmod.fakeItems.charms.def.TickCallbackCharm;
import uk.co.httpsmmuminecraftsociety.mainmod.fakeItems.charms.glider.GliderCharm;
import uk.co.httpsmmuminecraftsociety.mainmod.mixin.EntitySharedFlagsAccessor;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

public final class WingedShoesCharm implements Charm, EquippedTickCallbackCharm, TickCallbackCharm
{
    public static final int CHARM_ID = 22;
    public static final double EXTRA_JUMP_VELOCITY = LivingEntity.BASE_JUMP_POWER;
    private static final double HORIZONTAL_BOOST = 0.15D;
    private static final double SPRINT_HORIZONTAL_BOOST = 0.28D;
    // Keep this tag until a jump reset so swapping gear or reconnecting cannot grant more jumps.
    private static final String AIRBORNE_TAG = "mainmod.winged_shoes_jump";

    // How long a second jump press stays buffered.
    public static final int JUMP_BUFFER_TICKS = 5;

    public static final int MIN_AIR_TICKS_BEFORE_EXTRA_JUMP = 3;
    private static final Map<ServerPlayer, JumpState> jumpStates = new WeakHashMap<>();

    private static final class JumpState {
        int usedJumps;
        boolean releasedSinceJump;
        int jumpBuffer;
        int airTicks;
        int tapBuffer;
        boolean suppressingFlightPrediction;
        final WingedShoesJumpInput tapHold = new WingedShoesJumpInput();

        void clearTapHold() {
            tapBuffer = 0;
            tapHold.clear();
        }
    }

    private static int getExtraJumpsForLevel(int level) {
        return level >= 10 ? level + 6 : level;
    }

    public static boolean hasActiveJump(ServerPlayer player) {
        return player.entityTags().contains(AIRBORNE_TAG);
    }

    public static void resetJumps(ServerPlayer player) {
        player.removeTag(AIRBORNE_TAG);
        JumpState state = jumpStates.get(player);
        if (state != null) {
            state.usedJumps = 0;
            state.releasedSinceJump = false;
            state.jumpBuffer = 0;
            state.airTicks = 0;
            state.clearTapHold();
        }
    }

    @Override
    public void onTick(ServerPlayer player, ServerLevel level) {
        JumpState state = jumpStates.get(player);
        if (state != null && state.suppressingFlightPrediction && !usesTapHold(player)) {
            state.suppressingFlightPrediction = false;
            WingedShoesFlightPackets.refreshChestSlot(player);
        }
        if (player.onGround() || player.isInWater() || player.onClimbable()) {
            resetJumps(player);
            return;
        }
        if (state != null && (state.tapHold.isPending() || state.tapBuffer > 0)
                && (!canUseTapHold(player) || tapHoldLevel(player) == 0)) {
            state.clearTapHold();
        }
    }

    public static boolean usesTapHold(ServerPlayer player) {
        return tapHoldLevel(player) > 0;
    }

    private static int tapHoldLevel(ServerPlayer player) {
        if (!hasFlightGear(player)) return 0;
        return CharmsManager.getCharmInstances(player.getItemBySlot(EquipmentSlot.FEET)).stream()
                .filter(charm -> charm.charmId() == CHARM_ID && !charm.isBroken())
                .mapToInt(CharmsManager.CharmInstance::level)
                .findFirst().orElse(0);
    }

    private static boolean hasFlightGear(ServerPlayer player) {
        return isFlightGear(player.getItemBySlot(EquipmentSlot.CHEST));
    }

    static boolean isFlightGear(ItemStack chest) {
        return LivingEntity.canGlideUsing(chest, EquipmentSlot.CHEST)
                && (GliderCharm.isRealElytra(chest) || WingsCharm.hasElytra(chest));
    }

    private static boolean canUseTapHold(ServerPlayer player) {
        return !player.onGround() && !player.isInLiquid() && !player.onClimbable()
                && !player.isPassenger() && !player.getAbilities().flying;
    }

    public static void onJumpInput(ServerPlayer player, boolean pressed) {
        int charmLevel = tapHoldLevel(player);
        if (charmLevel == 0 || !canUseTapHold(player)) return;

        JumpState state = getJumpState(player, charmLevel);
        if (pressed) {
            state.tapHold.press();
        } else if (state.tapHold.releaseIsTap()) {
            if (state.usedJumps >= getExtraJumpsForLevel(charmLevel)) return;
            if (state.airTicks >= MIN_AIR_TICKS_BEFORE_EXTRA_JUMP) {
                extraJump(player, player.level(), state);
            } else {
                state.tapBuffer = JUMP_BUFFER_TICKS;
            }
        }
    }

    public static void onClientTickEnd(ServerPlayer player) {
        JumpState state = jumpStates.get(player);
        if (state == null || !state.tapHold.clientTickEnded()) return;
        if (!canUseTapHold(player) || !usesTapHold(player) || player.isFallFlying()) {
            state.tapHold.clear();
        } else if (player.tryToStartFallFlying()) {
            state.clearTapHold();
            player.connection.send(flightFlags(player));
        }
    }

    private static ClientboundSetEntityDataPacket flightFlags(ServerPlayer player) {
        var flags = EntitySharedFlagsAccessor.mainmod$getSharedFlags();
        return new ClientboundSetEntityDataPacket(player.getId(),
                List.of(SynchedEntityData.DataValue.create(flags, player.getEntityData().get(flags))));
    }

    private static JumpState getJumpState(ServerPlayer player, int charmLevel) {
        JumpState state = jumpStates.get(player);
        if (state == null) {
            state = new JumpState();
            // A reconnect in midair must not grant another set of extra jumps.
            if (hasActiveJump(player)) state.usedJumps = getExtraJumpsForLevel(charmLevel);
            jumpStates.put(player, state);
        }
        return state;
    }

    @Override
    public void equippedTick(ItemStack stack, ServerPlayer player, ServerLevel level, int charmLevel)
    {
        JumpState state = getJumpState(player, charmLevel);
        boolean combined = hasFlightGear(player);
        if (combined && !state.suppressingFlightPrediction) {
            state.suppressingFlightPrediction = true;
            WingedShoesFlightPackets.refreshChestSlot(player);
        }
        if (player.onGround() || player.isInWater() || player.onClimbable()) return;

        state.airTicks++;
        boolean jumpHeld = player.getLastClientInput().jump();
        boolean jumpRequested;
        if (combined) {
            state.releasedSinceJump = false;
            state.jumpBuffer = 0;
            if (!canUseTapHold(player)) return;
            jumpRequested = state.tapBuffer > 0;
            if (jumpRequested) state.tapBuffer--;
        } else if (player.getItemBySlot(EquipmentSlot.CHEST).is(Items.ELYTRA)) {
            state.releasedSinceJump = false;
            state.jumpBuffer = 0;
            return;
        } else {
            if (!jumpHeld) state.releasedSinceJump = true;
            if (jumpHeld && state.releasedSinceJump) state.jumpBuffer = JUMP_BUFFER_TICKS;
            else if (state.jumpBuffer > 0) state.jumpBuffer--;
            jumpRequested = state.jumpBuffer > 0;
        }

        if (jumpRequested && state.usedJumps < getExtraJumpsForLevel(charmLevel)
                && state.airTicks >= MIN_AIR_TICKS_BEFORE_EXTRA_JUMP) {
            extraJump(player, level, state);
        }
    }

    private static void extraJump(ServerPlayer player, ServerLevel level, JumpState state) {
        if (!hasActiveJump(player) && !player.addTag(AIRBORNE_TAG)) return;
        boolean wasGliding = player.isFallFlying();
        if (wasGliding) player.stopFallFlying();

        Vec3 v = player.getDeltaMovement();
        double newY = Math.max(v.y, EXTRA_JUMP_VELOCITY);
        var input = player.getLastClientInput();
        int forward = Boolean.compare(input.forward(), input.backward());
        int left = Boolean.compare(input.left(), input.right());
        double length = Math.hypot(forward, left);
        double boost = length == 0.0D ? 0.0D
                : (player.isSprinting() ? SPRINT_HORIZONTAL_BOOST : HORIZONTAL_BOOST) / length;
        double yaw = Math.toRadians(player.getYRot());
        player.setDeltaMovement(v.x + (left * Math.cos(yaw) - forward * Math.sin(yaw)) * boost, newY,
                v.z + (forward * Math.cos(yaw) + left * Math.sin(yaw)) * boost);
        player.setOnGround(false);
        player.resetFallDistance();
        player.syncVelocity = true;
        var motion = new ClientboundSetEntityMotionPacket(player);
        if (wasGliding) {
            player.connection.send(new ClientboundBundlePacket(List.of(flightFlags(player), motion)));
        } else {
            player.connection.send(motion);
        }

        for (int i = 0; i < 10; i++) {
            double x = (level.getRandom().nextDouble() - 0.5) * 0.7;
            double z = (level.getRandom().nextDouble() - 0.5) * 0.7;
            level.sendParticles(ParticleTypes.POOF, player.getX() + x, player.getY() + 0.1,
                    player.getZ() + z, 0, x * 0.25, -0.12, z * 0.25, 1);
        }

        state.usedJumps++;
        state.releasedSinceJump = false;
        state.jumpBuffer = 0;
        state.tapBuffer = 0;
        state.airTicks = 0;
    }
}
