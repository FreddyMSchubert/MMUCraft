package uk.co.httpsmmuminecraftsociety.mainmod.grpc;

import com.google.gson.JsonParser;
import net.minecraft.SharedConstants;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemContainerContents;
import uk.co.httpsmmuminecraftsociety.mainmod.miniblocks.MiniBlockCatalog;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class AdventRewardFilesCheck {
    public static void main(String[] args) throws Exception {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        var registries = VanillaRegistries.createWorldLookup();
        BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(registries)
                .forEach(components -> components.apply());

        ItemStack gift = new ItemStack(Items.BUNDLE);
        gift.set(DataComponents.CUSTOM_NAME, Component.literal("Gift with contents"));
        gift.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(
                List.of(new ItemStack(Items.COOKIE, 10))));
        String data = AdventRewardFiles.serialize(gift, registries);
        assert ItemStack.matches(gift, AdventRewardFiles.parse(data, registries));
        try {
            AdventRewardFiles.parse("{item:{id:\"minecraft:missing_item\",count:1}}", registries);
            throw new AssertionError("Invalid item was accepted");
        } catch (IllegalArgumentException expected) {
            // An invalid line triggers the cookie fallback when a day file is loaded.
        }
        List<ItemStack> slots = new ArrayList<>();
        for (int i = 0; i < 36; i++) slots.add(new ItemStack(Items.STONE, 64));
        slots.set(0, new ItemStack(Items.COOKIE, 62));
        slots.set(1, ItemStack.EMPTY);
        slots.set(2, ItemStack.EMPTY);
        List<ItemStack> planned = GameplayAdventOperations.planItems(slots,
                List.of(new ItemStack(Items.COOKIE, 5), new ItemStack(Items.DIAMOND)),
                ItemStack::getMaxStackSize);
        assert planned != null;
        assert planned.get(0).getCount() == 64;
        assert planned.get(1).is(Items.COOKIE) && planned.get(1).getCount() == 3;
        assert planned.get(2).is(Items.DIAMOND);
        assert slots.get(0).getCount() == 62 && slots.get(1).isEmpty();
        slots.set(2, new ItemStack(Items.STONE, 64));
        assert GameplayAdventOperations.planItems(slots,
                List.of(new ItemStack(Items.COOKIE, 5), new ItemStack(Items.DIAMOND)),
                ItemStack::getMaxStackSize) == null;
        assert slots.get(1).isEmpty();
        Map<String, Integer> fakeItemMaxStacks = new HashMap<>();
        try (var paths = Files.walk(Path.of(args[1]))) {
            for (Path path : paths.filter(p -> p.getFileName().toString().equals("item.json")).toList()) {
                try (var reader = Files.newBufferedReader(path)) {
                    var json = JsonParser.parseReader(reader).getAsJsonObject();
                    fakeItemMaxStacks.put(json.get("id").getAsString(), json.get("maxStackSize").getAsInt());
                }
            }
        }
        for (int day = 1; day <= 24; day++) {
            Path path = Path.of(args[0], String.format("%02d.txt", day));
            int stacks = 0;
            for (String raw : Files.readAllLines(path)) {
                String line = raw.trim();
                if (line.isEmpty() || line.startsWith("#")) continue;
                stacks++;
                if (line.startsWith("@fake ")) {
                    String[] parts = line.split("\\s+");
                    assert parts.length == 3;
                    assert fakeItemMaxStacks.containsKey(parts[1]) : path + ": " + parts[1];
                    assert Integer.parseInt(parts[2]) >= 1;
                    assert Integer.parseInt(parts[2]) <= fakeItemMaxStacks.get(parts[1]);
                    assert !parts[1].startsWith("present-") : path + ": blank present";
                } else {
                    ItemStack item = AdventRewardFiles.parse(line, registries);
                    assert !item.isEmpty() : path;
                    var model = item.get(DataComponents.CUSTOM_MODEL_DATA);
                    if (model != null && !model.strings().isEmpty()
                            && model.strings().getFirst().startsWith("present-")) {
                        var contents = item.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY)
                                .copyTag().getListOrEmpty("mainmod_present_contents_v1");
                        assert !contents.isEmpty() : path + ": empty present";
                        if (day == 3) {
                            assert model.strings().getFirst().equals("present-yellow") : path;
                            assert item.getHoverName().getString().equals("Deco Pack") : path;
                            List<String> expected = List.of(
                                    "christmas_gift_box_red", "christmas_gift_box_green",
                                    "christmas_gift_box_blue", "christmas_gift_box_gold",
                                    "christmas_gift_box_pink", "christmas_gift_box_purple",
                                    "christmas_bauble_candy_cane", "christmas_bauble_gold_snowflake",
                                    "christmas_bauble_blue_snowflake", "christmas_bauble_striped");
                            List<String> baubleColors = List.of(
                                    "white", "orange", "magenta", "light_blue",
                                    "yellow", "lime", "pink", "gray",
                                    "light_gray", "cyan", "purple", "blue",
                                    "brown", "green", "red", "black");
                            assert contents.size() == expected.size() + 1 : path + ": missing decoration";
                            List<ItemStack> decodedItems = new ArrayList<>();
                            for (var entry : contents) {
                                assert entry instanceof CompoundTag : path + ": invalid present entry";
                                var decoded = ((CompoundTag) entry).read("item", ItemStack.CODEC,
                                        RegistryOps.create(NbtOps.INSTANCE, registries));
                                assert decoded.isPresent() && !decoded.get().isEmpty()
                                        : path + ": invalid present content";
                                decodedItems.add(decoded.get());
                            }
                            for (int i = 0; i < expected.size(); i++) {
                                ItemStack catalogItem = MiniBlockCatalog.find(expected.get(i))
                                        .orElseThrow().createOutput();
                                catalogItem.setCount(4);
                                assert ItemStack.matches(decodedItems.get(i), catalogItem)
                                        : path + ": wrong " + expected.get(i);
                            }
                            ItemStack bundleItem = decodedItems.getLast();
                            assert bundleItem.is(Items.BUNDLE)
                                    && bundleItem.getHoverName().getString().equals("Bauble Deco Pack")
                                    : path + ": missing Bauble Deco Pack";
                            BundleContents bundle = bundleItem.get(DataComponents.BUNDLE_CONTENTS);
                            assert bundle != null : path + ": empty bauble bundle";
                            List<ItemStack> bundledItems = bundle.itemCopies().toList();
                            assert bundledItems.size() == baubleColors.size() : path + ": missing bauble color";
                            assert bundledItems.stream().mapToInt(ItemStack::getCount).sum() == 64
                                    : path + ": bauble bundle should be full";
                            for (int i = 0; i < baubleColors.size(); i++) {
                                String id = "christmas_bauble_" + baubleColors.get(i);
                                ItemStack catalogItem = MiniBlockCatalog.find(id).orElseThrow().createOutput();
                                catalogItem.setCount(4);
                                assert ItemStack.matches(bundledItems.get(i), catalogItem)
                                        : path + ": wrong " + id;
                            }
                            assert ItemStack.matches(item,
                                    AdventRewardFiles.parse(AdventRewardFiles.serialize(item, registries), registries))
                                    : path + ": present bundle failed round trip";
                        }
                    }
                }
            }
            assert stacks > 0 && stacks <= 27 : path + " has " + stacks + " stacks";
            if (day == 3) assert stacks == 1 : path + " must deliver one Deco Pack";
        }
        System.out.println("Advent reward round trip and 24 seed files passed.");
    }
}
