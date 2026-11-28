package uk.co.httpsmmuminecraftsociety.mainmod.fakeItems;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import org.jspecify.annotations.Nullable;
import uk.co.httpsmmuminecraftsociety.mainmod.fakeItems.fakeItemDefs.DecoBlockItemFeature;
import uk.co.httpsmmuminecraftsociety.mainmod.fakeItems.fakeItemDefs.DyeableItemFeature;
import uk.co.httpsmmuminecraftsociety.mainmod.fakeItems.fakeItemDefs.FakeItem;
import uk.co.httpsmmuminecraftsociety.mainmod.advancements.MasteryAdvancements;
import uk.co.httpsmmuminecraftsociety.mainmod.fishing.FishingPlaques;

public final class DecoBlocksManager {
    private DecoBlocksManager() {}

    public static final String DECO_BLOCK_FRAME_TAG = "mainmod_deco_block";
    public static final String DECO_BLOCK_LIGHT_TAG = "mainmod_deco_block_light";
    private static final String DECO_BLOCK_STASHED_CUSTOM_NAME_TAG = "mainmod_deco_block_custom_name";

    public static @Nullable InteractionResult onUseItemOn(UseOnContext context) {
        Player player = context.getPlayer();
        if (player == null) {
            return null;
        }

        BlockHitResult hitResult = new BlockHitResult(
                context.getClickLocation(),
                context.getClickedFace(),
                context.getClickedPos(),
                context.isInside()
        );
        InteractionResult result = onUseBlock(player, context.getLevel(), context.getHand(), hitResult);
        return result == InteractionResult.PASS ? null : result;
    }

    public static @Nullable InteractionResult onPlaceBlock(BlockPlaceContext context) {
        Player player = context.getPlayer();
        if (player == null) {
            return null;
        }

        Direction face = context.getClickedFace();
        BlockHitResult hitResult = new BlockHitResult(
                context.getClickLocation(),
                face,
                context.getClickedPos().relative(face.getOpposite()),
                context.isInside()
        );
        InteractionResult result = onUseBlock(player, context.getLevel(), context.getHand(), hitResult);
        return result == InteractionResult.PASS ? null : result;
    }

    public static InteractionResult onUseBlock(Player player, Level level, InteractionHand hand, BlockHitResult hitResult)
    {
        ItemStack stack = player.getItemInHand(hand);
        FakeItem fakeItem = FakeItems.getFakeItemFromStack(stack);
        if (fakeItem == null) {
            return InteractionResult.PASS;
        }

        DecoBlockItemFeature decoBlock = fakeItem.getFeature(DecoBlockItemFeature.class);
        if (decoBlock == null) {
            return InteractionResult.PASS;
        }

        BlockPos clickedPos = hitResult.getBlockPos();
        BlockState clickedState = level.getBlockState(clickedPos);
        if (clickedState.is(Blocks.WATER_CAULDRON) && stack.has(DataComponents.DYED_COLOR)
                && fakeItem.getFeature(DyeableItemFeature.class) != null) {
            ItemStack washed = stack.copy();
            washed.remove(DataComponents.DYED_COLOR);
            player.setItemInHand(hand, washed);
            LayeredCauldronBlock.lowerFillLevel(clickedState, level, clickedPos);
            level.playSound(null, clickedPos, SoundEvents.GENERIC_SPLASH, SoundSource.BLOCKS, 1.0F, 1.0F);
            return InteractionResult.SUCCESS;
        }

        if (level.isClientSide()) {
            return InteractionResult.SUCCESS;
        }

        Direction face = hitResult.getDirection();
        if (!decoBlock.canPlaceOn(face)) {
            return rejectPlacement(player, hand);
        }

        BlockPos placePos = hitResult.getBlockPos().relative(face);
        if (!level.isInsideBuildHeight(placePos) || !player.mayUseItemAt(placePos, face, stack)) {
            return rejectPlacement(player, hand);
        }

        boolean hasLight = decoBlock.lightLevel() > 0;
        if (hasLight && !level.isEmptyBlock(placePos)) {
            return rejectPlacement(player, hand);
        }

        ItemFrame frame = new ItemFrame(level, placePos, face);
        frame.setInvisible(true);
        frame.addTag(DECO_BLOCK_FRAME_TAG);
        if (Presents.isPresent(stack) && face == Direction.UP) {
            frame.setRotation(player.getDirection().getOpposite().get2DDataValue() * 2);
        }
        if (hasLight) {
            frame.addTag(DECO_BLOCK_LIGHT_TAG);
        }
        frame.setItem(hideCustomNameForFrame(stack.copyWithCount(1)), false);

        if (!frame.survives()) {
            return rejectPlacement(player, hand);
        }

        if (hasLight && !level.setBlock(
                placePos,
                Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, decoBlock.lightLevel()),
                Block.UPDATE_ALL
        )) {
            return rejectPlacement(player, hand);
        }

        if (!frame.survives() || !level.addFreshEntity(frame)) {
            removeOwnedLight(frame);
            return rejectPlacement(player, hand);
        }

        FishingPlaques.placed(frame);

        frame.playPlacementSound();
        level.gameEvent(player, GameEvent.ENTITY_PLACE, frame.position());
        stack.shrink(1);
        if (player instanceof ServerPlayer serverPlayer) MasteryAdvancements.grant(serverPlayer, "utility/decoblock");
        return InteractionResult.SUCCESS_SERVER;
    }

    public static void removeOwnedLight(ItemFrame frame) {
        if (!frame.removeTag(DECO_BLOCK_LIGHT_TAG)) {
            return;
        }

        Level level = frame.level();
        BlockPos pos = frame.blockPosition();
        if (!level.isClientSide() && level.getBlockState(pos).is(Blocks.LIGHT)) {
            level.removeBlock(pos, false);
        }
    }

    public static void breakFrameAfterLightRemoval(Level level, BlockPos pos) {
        if (!(level instanceof net.minecraft.server.level.ServerLevel serverLevel)) {
            return;
        }

        level.getEntities((Entity) null, new AABB(pos), entity ->
                        entity instanceof ItemFrame frame
                                && frame.blockPosition().equals(pos)
                                && frame.entityTags().contains(DECO_BLOCK_LIGHT_TAG))
                .forEach(entity -> {
                    ItemFrame frame = (ItemFrame) entity;
                    frame.removeTag(DECO_BLOCK_LIGHT_TAG);
                    frame.kill(serverLevel);
                    frame.dropItem(serverLevel, null);
                });
    }

    public static ItemStack restoreCustomNameFromFrame(ItemStack stack) {
        CompoundTag tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        tag.read(DECO_BLOCK_STASHED_CUSTOM_NAME_TAG, ComponentSerialization.CODEC)
                .ifPresent(customName -> {
                    stack.set(DataComponents.CUSTOM_NAME, customName);
                    tag.remove(DECO_BLOCK_STASHED_CUSTOM_NAME_TAG);

                    if (tag.isEmpty()) {
                        stack.remove(DataComponents.CUSTOM_DATA);
                    } else {
                        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
                    }
                });

        return stack;
    }

    public static ItemStack hideCustomNameForFrame(ItemStack stack) {
        Component customName = stack.get(DataComponents.CUSTOM_NAME);
        if (customName == null) {
            return stack;
        }

        CompoundTag tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        tag.store(DECO_BLOCK_STASHED_CUSTOM_NAME_TAG, ComponentSerialization.CODEC, customName);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        stack.remove(DataComponents.CUSTOM_NAME);
        return stack;
    }

    private static InteractionResult rejectPlacement(Player player, InteractionHand hand) {
        syncHeldSlot(player, hand);
        return InteractionResult.FAIL;
    }

    static void syncHeldSlot(Player player, InteractionHand hand) {
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return;
        }

        int slot = hand == InteractionHand.MAIN_HAND
                ? serverPlayer.getInventory().getSelectedSlot()
                : Inventory.SLOT_OFFHAND;

        serverPlayer.connection.send(serverPlayer.getInventory().createInventoryUpdatePacket(slot));
    }
}
