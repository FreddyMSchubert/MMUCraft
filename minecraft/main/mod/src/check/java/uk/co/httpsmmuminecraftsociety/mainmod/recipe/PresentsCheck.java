package uk.co.httpsmmuminecraftsociety.mainmod.recipe;

import net.minecraft.SharedConstants;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.item.crafting.CraftingInput;
import uk.co.httpsmmuminecraftsociety.mainmod.MainMod;
import uk.co.httpsmmuminecraftsociety.mainmod.fakeItems.FakeItems;
import uk.co.httpsmmuminecraftsociety.mainmod.fakeItems.fakeItemDefs.FakeItem;
import uk.co.httpsmmuminecraftsociety.mainmod.grpc.FeatureToggle;
import uk.co.httpsmmuminecraftsociety.mainmod.grpc.FeatureTogglesSnapshot;
import uk.co.httpsmmuminecraftsociety.mainmod.toggles.FeatureToggles;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class PresentsCheck {
    private PresentsCheck() {}

    public static void main(String[] args) {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        HolderLookup.Provider registries = VanillaRegistries.createWorldLookup();
        BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(registries)
                .forEach(components -> components.apply());
        try {
            Field field = MainMod.class.getDeclaredField("registries");
            field.setAccessible(true);
            field.set(null, registries);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }

        FakeItem paper = new FakeItem("Red Wrapping Paper", "wrapping-paper-red", Rarity.COMMON,
                "common", 64, false, false, "", List.of(), Items.HEART_OF_THE_SEA, List.of(), null);
        FakeItem present = new FakeItem("Red Present", "present-red", Rarity.COMMON,
                "common", 1, false, false, "", List.of(), Items.REPEATING_COMMAND_BLOCK, List.of(), null);
        FakeItems.ID_MAP = Map.of(paper.id(), paper, present.id(), present);

        ItemStack wrapper = paper.createItemStack();

        ItemStack named = new ItemStack(Items.DIAMOND_SWORD);
        named.set(DataComponents.CUSTOM_NAME, Component.literal("Gift sword"));
        List<ItemStack> grid = new ArrayList<>();
        grid.add(wrapper);
        grid.add(named);
        for (int i = 0; i < 7; i++) grid.add(new ItemStack(Items.APPLE));
        PresentRecipe presentRecipe = new PresentRecipe();
        CraftingInput input = CraftingInput.of(3, 3, grid);
        assert !presentRecipe.matches(input, null);
        FeatureToggles.apply(FeatureTogglesSnapshot.newBuilder()
                .addToggles(FeatureToggle.newBuilder().setKey("unreleased").setEnabled(true)).build());
        assert presentRecipe.matches(input, null);
        ItemStack gift = presentRecipe.assemble(input);
        assert FakeItems.isSpecificFakeItem(gift, present.id());
        assert !gift.has(DataComponents.CONTAINER);
        List<ItemStack> contents = contents(gift, registries);
        assert contents.size() == 8;
        assert contents.getFirst().getHoverName().getString().equals("Gift sword");
        assert contents.stream().allMatch(stack -> stack.getCount() == 1);
        CraftingInput small = CraftingInput.of(2, 2,
                List.of(named, ItemStack.EMPTY, ItemStack.EMPTY, wrapper));
        assert presentRecipe.matches(small, null);
        assert contents(presentRecipe.assemble(small), registries).getFirst().getHoverName().getString().equals("Gift sword");
        CraftingInput ordered = CraftingInput.of(3, 3, List.of(
                new ItemStack(Items.APPLE), ItemStack.EMPTY, named,
                ItemStack.EMPTY, wrapper, ItemStack.EMPTY,
                new ItemStack(Items.DIAMOND), ItemStack.EMPTY, new ItemStack(Items.EMERALD)));
        List<ItemStack> orderedContents = contents(presentRecipe.assemble(ordered), registries);
        assert orderedContents.size() == 4;
        assert orderedContents.get(0).is(Items.APPLE);
        assert orderedContents.get(1).getHoverName().getString().equals("Gift sword");
        assert orderedContents.get(2).is(Items.DIAMOND);
        assert orderedContents.get(3).is(Items.EMERALD);

        ItemStack cookieStack = new ItemStack(Items.COOKIE, 5);
        ItemStack disc = new ItemStack(Items.HEART_OF_THE_SEA);
        disc.set(DataComponents.CUSTOM_MODEL_DATA,
                new CustomModelData(List.of(), List.of(), List.of("disc-christmas-just-a-week-away"), List.of()));
        disc.set(DataComponents.JUKEBOX_PLAYABLE,
                new ItemStack(Items.MUSIC_DISC_13).get(DataComponents.JUKEBOX_PLAYABLE));
        CraftingInput mixed = CraftingInput.of(3, 3, List.of(
                wrapper, disc, cookieStack,
                ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY,
                ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY));
        for (int i = 0; i < 30; i++) {
            List<ItemStack> packed = contents(presentRecipe.assemble(mixed), registries);
            assert packed.size() == 2;
            assert packed.get(0).get(DataComponents.JUKEBOX_PLAYABLE) != null;
            assert packed.get(0).get(DataComponents.CUSTOM_MODEL_DATA).strings()
                    .contains("disc-christmas-just-a-week-away");
            assert packed.get(1).is(Items.COOKIE);
            assert packed.get(1).getCount() == 5;
            assert disc.getCount() == 1;
            assert cookieStack.getCount() == 5;
        }
        CraftingInput containerItem = CraftingInput.of(2, 2,
                List.of(wrapper, new ItemStack(Items.WATER_BUCKET), ItemStack.EMPTY, ItemStack.EMPTY));
        assert contents(presentRecipe.assemble(containerItem), registries).getFirst().is(Items.WATER_BUCKET);
        assert presentRecipe.getRemainingItems(containerItem).stream().allMatch(ItemStack::isEmpty);
        System.out.println("Present crafting and contents checks passed.");
    }

    private static List<ItemStack> contents(ItemStack present, HolderLookup.Provider registries) {
        List<ItemStack> items = new ArrayList<>();
        CompoundTag tag = present.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        for (Tag entry : tag.getListOrEmpty("mainmod_present_contents_v1")) {
            if (entry instanceof CompoundTag saved) saved.read("item", ItemStack.CODEC,
                    RegistryOps.create(NbtOps.INSTANCE, registries)).ifPresent(items::add);
        }
        return items;
    }
}
