package uk.co.httpsmmuminecraftsociety.mainmod.sled;

import com.mojang.math.Transformation;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.equine.Horse;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.equipment.Equippable;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.DamageTypeTags;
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
    private static final String SLEIGH_TAG = "mainmod_sled";
    private static final String DISPLAY_TAG = "mainmod_sled_display";
    private static final String DISPLAY_CONFIGURED_TAG = "mainmod_sled_display_positioned";
    private static final Set<Horse> SLEIGHS = new HashSet<>();
    private static final Set<Display.ItemDisplay> DISPLAYS = new HashSet<>();
    private static final Map<UUID, Display.ItemDisplay> DETACHED = new HashMap<>();
    private static final Map<Display.ItemDisplay, Integer> ORPHAN_TICKS = new HashMap<>();
    private static final Map<UUID, MotionState> MOTION = new HashMap<>();
    private static final double WALK_SPEED = 0.215D;
    private static final double TRAVEL_SPEED = 0.35D;
    private static final double MAX_SPEED = 0.6D;
    // A horse's speed attribute is acceleration; ground friction makes its settled speed higher.
    private static final double SPEED_ATTRIBUTE_FACTOR = 1.0D - 0.6D * 0.91D;
    private static final double SCALE = 0.7D;
    private static final int TRAVEL_TICKS = 400;
    private static final int SNOW_EDGE_TICKS = 6;

    private static final class MotionState {
        Vec3 lastPosition;
        double speed = WALK_SPEED;
        double rampRise;
        double rampRun;
        double recentDrop;
        int rampSteps;
        boolean snowFlight;
        int snowEdgeTicks;
        int rampAge;
        int launchCooldown;
        int travelTicks;
    }

    private Sleds() {}

    public static boolean isSled(Entity entity) {
        return entity instanceof Horse && entity.entityTags().contains(SLEIGH_TAG);
    }

    public static boolean isDisplay(Entity entity) {
        return entity instanceof Display.ItemDisplay && entity.entityTags().contains(DISPLAY_TAG);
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
        Horse horse = EntityTypes.HORSE.create(level, EntitySpawnReason.SPAWN_ITEM_USE);
        if (horse == null) return InteractionResult.FAIL;
        horse.addTag(SLEIGH_TAG);
        horse.setPos(pos.x, pos.y, pos.z);
        horse.setYRot(player.getYRot());
        configure(horse);
        if (!level.noCollision(horse, horse.getBoundingBox())) return InteractionResult.FAIL;
        if (!level.addFreshEntity(horse)) return InteractionResult.FAIL;
        attachDisplay(level, horse);
        player.getItemInHand(hand).consume(1, player);
        return InteractionResult.SUCCESS;
    }

    public static InteractionResult onUseEntity(Player player, Level level, InteractionHand hand,
                                                 Entity entity, @Nullable EntityHitResult hit) {
        if (!(level instanceof ServerLevel)) return InteractionResult.PASS;
        Horse horse = sleighFor(entity);
        if (horse == null) return InteractionResult.PASS;
        if (horse.getPassengers().stream().anyMatch(Player.class::isInstance)) return InteractionResult.FAIL;
        Display.ItemDisplay display = attachedDisplay(horse);
        if (display != null) {
            display.stopRiding();
            DETACHED.put(horse.getUUID(), display);
        }
        horse.setNoAi(false);
        return player.startRiding(horse) ? InteractionResult.SUCCESS_SERVER : InteractionResult.FAIL;
    }

    public static InteractionResult onAttackEntity(Player player, Level level, InteractionHand hand,
                                                    Entity entity, @Nullable EntityHitResult hit) {
        if (!(level instanceof ServerLevel serverLevel)) return InteractionResult.PASS;
        Horse horse = sleighFor(entity);
        if (horse == null) return InteractionResult.PASS;
        destroy(horse, serverLevel);
        return InteractionResult.SUCCESS_SERVER;
    }

    public static boolean onDamage(LivingEntity entity, DamageSource source, float amount) {
        if (!isSled(entity) || !(entity.level() instanceof ServerLevel level)) return true;
        Horse horse = (Horse) entity;
        if (source.getEntity() instanceof Player) {
            destroy(horse, level);
        } else if (source.getEntity() instanceof Mob && !source.is(DamageTypeTags.IS_EXPLOSION)) {
            for (Entity passenger : horse.getPassengers())
                if (passenger instanceof ServerPlayer rider) rider.hurtServer(level, source, amount);
        }
        return false;
    }

    private static Horse sleighFor(Entity entity) {
        if (isSled(entity)) return (Horse) entity;
        return isDisplay(entity) && isSled(entity.getVehicle()) ? (Horse) entity.getVehicle() : null;
    }

    private static void configure(Horse horse) {
        horse.setTamed(true);
        horse.setPersistenceRequired();
        horse.setSilent(true);
        horse.setNoAi(true);
        horse.setInvisible(true);
        horse.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, MobEffectInstance.INFINITE_DURATION,
                0, false, false, false));
        horse.getAttribute(Attributes.SCALE).setBaseValue(SCALE);
        horse.getAttribute(Attributes.STEP_HEIGHT).setBaseValue(1.2D);
        horse.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(WALK_SPEED * SPEED_ATTRIBUTE_FACTOR);
        ItemStack saddle = new ItemStack(Items.SADDLE);
        saddle.set(DataComponents.EQUIPPABLE, Equippable.builder(EquipmentSlot.SADDLE)
                .setSwappable(false).setCanBeSheared(false).build());
        horse.setItemSlot(EquipmentSlot.SADDLE, saddle);
        horse.setDropChance(EquipmentSlot.SADDLE, 0.0F);
    }

    public static void onEntityLoad(Entity entity, ServerLevel level) {
        if (isSled(entity)) {
            Horse horse = (Horse) entity;
            horse.setInvisible(true);
            SLEIGHS.add(horse);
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
        Horse horse = (Horse) entity;
        SLEIGHS.remove(horse);
        MOTION.remove(horse.getUUID());
        if (entity.getRemovalReason() != null && entity.getRemovalReason().shouldDestroy())
            discardDisplay(horse);
        else DETACHED.remove(horse.getUUID());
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
        for (Horse horse : SLEIGHS) {
            if (horse.level() != level || horse.isRemoved()) continue;
            if (attachedDisplay(horse) == null) attachDisplay(level, horse);
            Display.ItemDisplay display = attachedDisplay(horse);
            if (display != null) {
                updateDisplayOffset(display);
                display.setYRot(horse.getYRot());
            }
            boolean ridden = horse.getControllingPassenger() instanceof ServerPlayer;
            if (horse.isNoAi() == ridden) horse.setNoAi(!ridden);
            if (!horse.hasEffect(MobEffects.INVISIBILITY))
                horse.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY,
                        MobEffectInstance.INFINITE_DURATION, 0, false, false, false));

            MotionState state = MOTION.computeIfAbsent(horse.getUUID(), id -> new MotionState());
            Vec3 previous = state.lastPosition;
            state.lastPosition = horse.position();
            if (state.launchCooldown > 0) state.launchCooldown--;
            if (state.travelTicks > 0) state.travelTicks--;
            boolean snow = onSnow(level, horse);
            if (snow) {
                state.snowFlight = true;
                state.snowEdgeTicks = SNOW_EDGE_TICKS;
            } else if (horse.onGround()) {
                state.snowFlight = false;
                state.snowEdgeTicks = 0;
            } else if (state.snowEdgeTicks > 0) state.snowEdgeTicks--;
            if (previous == null) continue;

            Vec3 movement = horse.position().subtract(previous);
            Vec3 horizontal = new Vec3(movement.x, 0.0D, movement.z);
            double rise = Math.max(0.0D, movement.y);
            double drop = Math.max(0.0D, -movement.y);
            if (drop > 0.04D && state.snowFlight && ridden) {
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

            double speed = ridden && (snow || !horse.onGround() && state.snowFlight)
                    ? state.speed : WALK_SPEED;
            double attributeSpeed = speed * SPEED_ATTRIBUTE_FACTOR;
            if (horse.getAttribute(Attributes.MOVEMENT_SPEED).getBaseValue() != attributeSpeed)
                horse.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(attributeSpeed);
            if (!(horse.getControllingPassenger() instanceof ServerPlayer rider)) continue;

            boolean airborne = !horse.onGround();
            double grade = state.rampRise / Math.max(state.rampRun, 0.01D);
            if (airborne && !snow && drop > 0.02D && state.snowEdgeTicks > 0
                    && state.launchCooldown == 0 && rider.zza > 0.0F
                    && horizontal.length() > 0.12D && state.rampSteps >= 3
                    && state.rampRise >= 1.25D && state.rampRun >= 2.0D && grade <= 0.9D) {
                double launchVelocity = Math.min(0.18D, 0.10D + state.speed * grade * 0.08D);
                Vec3 velocity = horse.getDeltaMovement();
                horse.setDeltaMovement(velocity.x, Math.max(velocity.y, launchVelocity), velocity.z);
                rider.connection.send(new ClientboundSetEntityMotionPacket(horse));
                state.speed = Math.max(WALK_SPEED, state.speed - 0.04D);
                state.rampRise = 0.0D;
                state.rampRun = 0.0D;
                state.rampSteps = 0;
                state.launchCooldown = 40;
            }
        }
    }

    static double approachSpeed(double speed, double target) {
        return Math.min(MAX_SPEED, speed > target
                ? Math.max(target, speed - 0.004D)
                : Math.min(target, speed + 0.006D));
    }

    static double dropGain(double drop) {
        return drop * 0.09D;
    }

    static double climbCost(double rise) {
        return rise * (0.02D + 0.08D * Math.min(1.0D, rise / 1.2D));
    }

    private static boolean onSnow(ServerLevel level, Horse horse) {
        AABB box = horse.getBoundingBox();
        double[] xs = {horse.getX(), box.minX + 0.1D, box.maxX - 0.1D};
        double[] zs = {horse.getZ(), box.minZ + 0.1D, box.maxZ - 0.1D};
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

    private static Display.ItemDisplay attachedDisplay(Horse horse) {
        for (Entity passenger : horse.getPassengers()) {
            if (passenger instanceof Display.ItemDisplay display && display.entityTags().contains(DISPLAY_TAG))
                return display;
        }
        return null;
    }

    private static void attachDisplay(ServerLevel level, Horse horse) {
        Display.ItemDisplay display = DETACHED.remove(horse.getUUID());
        if (display == null || display.isRemoved()) {
            display = new Display.ItemDisplay(EntityTypes.ITEM_DISPLAY, level);
            display.addTag(DISPLAY_TAG);
            display.setNoGravity(true);
            display.setSilent(true);
            display.setPermanentlyInvulnerable(true);
            display.setPosRotInterpolationDuration(2);
            display.setPos(horse.position());
            ((ItemDisplayEntityAccessor) display).mainmod$setItemStack(FakeItems.createFakeItemStack(ITEM_ID, 1));
            ((ItemDisplayEntityAccessor) display).mainmod$setItemTransform(ItemDisplayContext.FIXED);
            ((DisplayEntityAccessor) display).mainmod$setShadowRadius(0.0F);
            ((DisplayEntityAccessor) display).mainmod$setShadowStrength(0.0F);
            if (!level.addFreshEntity(display)) return;
        }
        if (!display.startRiding(horse, false, false)) display.discard();
        else {
            horse.positionRider(display);
            updateDisplayOffset(display);
        }
    }

    private static void updateDisplayOffset(Display.ItemDisplay display) {
        if (display.entityTags().contains(DISPLAY_CONFIGURED_TAG)) return;
        display.addTag(DISPLAY_CONFIGURED_TAG);
        ((DisplayEntityAccessor) display).mainmod$setTransformation(new Transformation(
                new Vector3f(0.0F, -0.1F, 0.0F), new Quaternionf(),
                new Vector3f(1.45F, 1.0F, 1.45F), new Quaternionf()));
    }

    public static void discardDisplay(Horse horse) {
        Display.ItemDisplay display = attachedDisplay(horse);
        if (display != null) display.discard();
        display = DETACHED.remove(horse.getUUID());
        if (display != null) display.discard();
    }

    public static void destroy(Horse horse, ServerLevel level) {
        if (horse.isRemoved()) return;
        discardDisplay(horse);
        if (level.getGameRules().get(net.minecraft.world.level.gamerules.GameRules.ENTITY_DROPS))
            horse.spawnAtLocation(level, FakeItems.createFakeItemStack(ITEM_ID, 1));
        horse.discard();
    }

    public static void clear() {
        SLEIGHS.clear();
        DISPLAYS.clear();
        DETACHED.clear();
        ORPHAN_TICKS.clear();
        MOTION.clear();
    }
}
