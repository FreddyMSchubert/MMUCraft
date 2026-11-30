package uk.co.httpsmmuminecraftsociety.mainmod.fakeItems;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.CustomModelData;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import uk.co.httpsmmuminecraftsociety.mainmod.MainMod;

public final class Presents {
    private static final String PHASE = "mainmod_present_phase";
    private static final String CONTENTS = "mainmod_present_contents_v1";
    private static final String START = "mainmod_present_start";
    private static final String LAST = "mainmod_present_last";
    private static final String NEXT_DROP = "mainmod_present_next_drop";
    private static final String EJECTED = "mainmod_present_ejected";
    private static final String DEADLINE = "mainmod_present_deadline";
    private static final String DECODE_ERROR = "mainmod_present_decode_error";

    private Presents() {}

    public static boolean isPaper(ItemStack stack) {
        var item = FakeItems.getFakeItemFromStack(stack);
        return item != null && item.id().startsWith("wrapping-paper-");
    }

    public static boolean isPresent(ItemStack stack) {
        var item = FakeItems.getFakeItemFromStack(stack);
        return item != null && item.id().startsWith("present-");
    }

    public static ItemStack wrap(ItemStack paper, List<ItemStack> contents, HolderLookup.Provider registries) {
        String color = FakeItems.getFakeItemFromStack(paper).id().substring("wrapping-paper-".length());
        ItemStack present = FakeItems.createFakeItemStack("present-" + color, 1);
        CompoundTag tag = data(present);
        writeContents(tag, contents, registries);
        present.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        return present;
    }

    public static InteractionResult interact(ItemFrame frame, Player player) {
        if (!frame.entityTags().contains(DecoBlocksManager.DECO_BLOCK_FRAME_TAG)
                || !isPresent(frame.getItem())) return null;
        if (!(frame.level() instanceof ServerLevel level)) return InteractionResult.SUCCESS;
        ItemStack present = frame.getItem().copy();
        CompoundTag tag = data(present);
        if (tag.getIntOr(PHASE, -1) >= 0) return InteractionResult.SUCCESS_SERVER;
        long start = (level.getGameTime() / 8 + 1) * 8;
        tag.putInt(PHASE, 0);
        tag.putLong(START, start);
        save(frame, present, tag, 0);
        return InteractionResult.SUCCESS_SERVER;
    }

    public static void tick(ItemFrame frame) {
        if (!(frame.level() instanceof ServerLevel level) || !isPresent(frame.getItem())) return;
        ItemStack present = frame.getItem().copy();
        CompoundTag tag = data(present);
        int phase = tag.getIntOr(PHASE, -1);
        long now = level.getGameTime();
        if (phase == 0 && now >= tag.getLongOr(START, Long.MAX_VALUE)) {
            tag.putInt(PHASE, 1);
            save(frame, present, tag, 1);
        } else if (phase == 1 && now >= tag.getLongOr(START, Long.MAX_VALUE) + 8) {
            tag.putInt(PHASE, 2);
            save(frame, present, tag, 2);
            sparkle(level, frame);
        } else if (phase == 2) {
            Optional<List<ItemStack>> decoded = readContents(tag, level.registryAccess());
            if (decoded.isEmpty()) {
                if (!tag.getBooleanOr(DECODE_ERROR, false)) {
                    MainMod.LOGGER.error("Present {} has unreadable contents at {}. Keeping the present and its stored data.",
                            frame.getUUID(), frame.blockPosition());
                    tag.putBoolean(DECODE_ERROR, true);
                    save(frame, present, tag, 2);
                }
                return;
            }
            List<ItemStack> contents = decoded.get();
            Entity previous = lastDropped(level, tag);
            if (now < tag.getLongOr(NEXT_DROP, 0)
                    && !(previous instanceof ItemEntity item && item.getDeltaMovement().y <= 0)) return;
            ItemStack next = contents.getFirst();
            ItemEntity item = new ItemEntity(level, frame.getX(), frame.getY() + 0.55,
                    frame.getZ(), next);
            var random = level.getRandom();
            item.setDeltaMovement((random.nextDouble() - 0.5) * 0.16,
                    0.48 + random.nextDouble() * 0.12,
                    (random.nextDouble() - 0.5) * 0.16);
            if (!level.addFreshEntity(item)) return;
            ListTag remaining = tag.getListOrEmpty(CONTENTS).copy();
            remaining.remove(0);
            if (remaining.isEmpty()) tag.remove(CONTENTS);
            else tag.put(CONTENTS, remaining);
            tag.putLong(NEXT_DROP, now + 20);
            if (remaining.isEmpty()) {
                tag.putInt(PHASE, 3);
                tag.putLong(DEADLINE, now + 25);
            }
            int ejected = tag.getIntOr(EJECTED, 0);
            float pitch = Math.min(1.35F, 0.95F + ejected * 0.05F);
            tag.putInt(EJECTED, ejected + 1);
            tag.putString(LAST, item.getUUID().toString());
            save(frame, present, tag, 2);
            level.playSound(null, frame.getX(), frame.getY(), frame.getZ(),
                    SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.BLOCKS, 0.7F, pitch);
            sparkle(level, frame);
        } else if (phase == 3) {
            Entity last = lastDropped(level, tag);
            if (last != null && last.getDeltaMovement().y <= 0.18
                    || now >= tag.getLongOr(DEADLINE, now)) {
                beginFinish(level, frame, present, tag, now);
            }
        } else if (phase == 4 && now >= tag.getLongOr(DEADLINE, now)) {
            finish(frame);
        }
    }

    public static void resetForDrop(ItemStack present) {
        if (!isPresent(present)) return;
        CompoundTag tag = data(present);
        tag.remove(PHASE);
        tag.remove(START);
        tag.remove(LAST);
        tag.remove(NEXT_DROP);
        tag.remove(EJECTED);
        tag.remove(DEADLINE);
        tag.remove(DECODE_ERROR);
        present.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        setModel(present, 0);
    }

    private static void beginFinish(ServerLevel level, ItemFrame frame, ItemStack present, CompoundTag tag, long now) {
        sparkle(level, frame, 8);
        tag.putInt(PHASE, 4);
        tag.putLong(DEADLINE, now + 4);
        save(frame, present, tag, 2);
    }

    private static void finish(ItemFrame frame) {
        frame.setItem(ItemStack.EMPTY, false);
        frame.discard();
    }

    private static CompoundTag data(ItemStack present) {
        return present.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
    }

    private static Optional<List<ItemStack>> readContents(CompoundTag tag, HolderLookup.Provider registries) {
        if (tag.get(CONTENTS) == null) return Optional.empty();
        List<ItemStack> contents = new ArrayList<>();
        for (Tag entry : tag.getListOrEmpty(CONTENTS)) {
            if (!(entry instanceof CompoundTag saved)) return Optional.empty();
            Optional<ItemStack> item = saved.read("item", ItemStack.CODEC,
                    RegistryOps.create(NbtOps.INSTANCE, registries));
            if (item.isEmpty() || item.get().isEmpty()) return Optional.empty();
            contents.add(item.get());
        }
        return contents.isEmpty() ? Optional.empty() : Optional.of(contents);
    }

    private static void writeContents(CompoundTag tag, List<ItemStack> contents, HolderLookup.Provider registries) {
        if (contents.isEmpty()) {
            tag.remove(CONTENTS);
            return;
        }
        ListTag stored = new ListTag();
        for (ItemStack item : contents) {
            CompoundTag entry = new CompoundTag();
            entry.store("item", ItemStack.CODEC, RegistryOps.create(NbtOps.INSTANCE, registries), item);
            stored.add(entry);
        }
        tag.put(CONTENTS, stored);
    }

    private static Entity lastDropped(ServerLevel level, CompoundTag tag) {
        try {
            return level.getEntity(UUID.fromString(tag.getStringOr(LAST, "")));
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    private static void save(ItemFrame frame, ItemStack present, CompoundTag tag, int model) {
        present.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        setModel(present, model);
        frame.setItem(present, false);
    }

    private static void setModel(ItemStack present, int model) {
        CustomModelData data = present.getOrDefault(DataComponents.CUSTOM_MODEL_DATA, CustomModelData.EMPTY);
        present.set(DataComponents.CUSTOM_MODEL_DATA,
                new CustomModelData(List.of((float) model), data.flags(), data.strings(), data.colors()));
    }

    private static void sparkle(ServerLevel level, ItemFrame frame) {
        sparkle(level, frame, 4);
    }

    private static void sparkle(ServerLevel level, ItemFrame frame, int count) {
        double x = frame.getX(), y = frame.getY() + 0.65, z = frame.getZ();
        level.sendParticles(ParticleTypes.HAPPY_VILLAGER, x, y, z, count, 0.3, 0.2, 0.3, 0.05);
        level.sendParticles(ParticleTypes.WAX_ON, x, y, z, count, 0.3, 0.2, 0.3, 0.05);
        level.sendParticles(ParticleTypes.WAX_OFF, x, y, z, count, 0.3, 0.2, 0.3, 0.05);
    }
}
