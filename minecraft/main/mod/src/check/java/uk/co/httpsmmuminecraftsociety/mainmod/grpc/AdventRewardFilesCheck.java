package uk.co.httpsmmuminecraftsociety.mainmod.grpc;

import com.google.gson.JsonParser;
import org.apache.commons.lang3.math.Fraction;
import net.minecraft.SharedConstants;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemContainerContents;
import uk.co.httpsmmuminecraftsociety.mainmod.fakeItems.charms.held.BackpackCharm;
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
        Path alternatives = Files.createTempFile("advent-options", ".txt");
        try {
            Files.writeString(alternatives, "# Test day\n{item:{id:\"minecraft:coal\",count:1}}\n"
                    + "@or\n{item:{id:\"minecraft:cookie\",count:12}}\n");
            var reward = AdventRewardFiles.read(alternatives, registries, 6);
            assert reward.items().size() == 1 && reward.items().getFirst().is(Items.COAL);
            assert reward.alternateItems().size() == 1 && reward.alternateItems().getFirst().is(Items.COOKIE);
            List<ItemStack> selected = reward.chosenItems();
            assert reward.note().contains("50% chance of")
                    && (selected == reward.items() || selected == reward.alternateItems());
        } finally {
            Files.deleteIfExists(alternatives);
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
            List<String> lines = Files.readAllLines(path);
            if (day == 6) {
                var reward = AdventRewardFiles.read(path, registries, day);
                assert lines.contains("@or") && reward.items().size() == 1
                        && reward.alternateItems().size() == 1
                        && !ItemStack.matches(reward.items().getFirst(), reward.alternateItems().getFirst())
                        : path + ": missing two distinct rewards";
            }
            for (String raw : lines) {
                String line = raw.trim();
                if (line.isEmpty() || line.startsWith("#")) continue;
                if (line.equals("@or")) continue;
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
                    if (day == 9) assertDay9(path, item, registries);
                    var model = item.get(DataComponents.CUSTOM_MODEL_DATA);
                    if (model != null && !model.strings().isEmpty()
                            && model.strings().getFirst().startsWith("present-")) {
                        var contents = item.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY)
                                .copyTag().getListOrEmpty("mainmod_present_contents_v1");
                        assert !contents.isEmpty() : path + ": empty present";
                        if (day == 3) {
                            assert model.strings().getFirst().equals("present-yellow") : path;
                            assert item.getHoverName().getString().equals("Deco Pack") : path;
                            List<String> giftBoxes = List.of(
                                    "christmas_gift_box_red", "christmas_gift_box_green",
                                    "christmas_gift_box_blue", "christmas_gift_box_gold",
                                    "christmas_gift_box_pink", "christmas_gift_box_purple");
                            List<String> patternedBaubles = List.of(
                                    "christmas_bauble_candy_cane", "christmas_bauble_gold_snowflake",
                                    "christmas_bauble_blue_snowflake", "christmas_bauble_striped");
                            List<String> baubleColors = List.of(
                                    "white", "orange", "magenta", "light_blue",
                                    "yellow", "lime", "pink", "gray",
                                    "light_gray", "cyan", "purple", "blue",
                                    "brown", "green", "red", "black");
                            assert contents.size() == 6 : path + ": expected three bundles and three food stacks";
                            List<ItemStack> decodedItems = new ArrayList<>();
                            for (var entry : contents) {
                                assert entry instanceof CompoundTag : path + ": invalid present entry";
                                var decoded = ((CompoundTag) entry).read("item", ItemStack.CODEC,
                                        RegistryOps.create(NbtOps.INSTANCE, registries));
                                assert decoded.isPresent() && !decoded.get().isEmpty()
                                        : path + ": invalid present content";
                                decodedItems.add(decoded.get());
                            }
                            assertBundle(path, decodedItems.get(0), "minecraft:yellow_bundle",
                                    "Coloured Bauble Deco Pack",
                                    baubleColors.stream().map(color -> "christmas_bauble_" + color).toList());
                            assertBundle(path, decodedItems.get(1), "minecraft:light_blue_bundle",
                                    "Patterned Bauble Deco Pack", patternedBaubles);
                            assertBundle(path, decodedItems.get(2), "minecraft:red_bundle",
                                    "Gift Box Deco Pack", giftBoxes);
                            assert ItemStack.matches(decodedItems.get(3), new ItemStack(Items.COOKIE, 8))
                                    : path + ": missing cookies";
                            assert ItemStack.matches(decodedItems.get(4), new ItemStack(Items.MILK_BUCKET))
                                    : path + ": missing milk";
                            assert ItemStack.matches(decodedItems.get(5), new ItemStack(Items.SWEET_BERRIES, 16))
                                    : path + ": missing sweet berries";
                            assert ItemStack.matches(item,
                                    AdventRewardFiles.parse(AdventRewardFiles.serialize(item, registries), registries))
                                    : path + ": present bundles failed round trip";
                        }
                    }
                }
            }
            assert stacks > 0 && stacks <= 27 : path + " has " + stacks + " stacks";
            if (day == 3) assert stacks == 1 : path + " must deliver one Deco Pack";
            if (day == 9) assert stacks == 1 : path + " must deliver one nested present";
        }
        System.out.println("Advent reward round trip and 24 seed files passed.");
    }

    private static void assertDay9(Path path, ItemStack gift, HolderLookup.Provider registries) throws Exception {
        List<String> colors = List.of("red", "orange", "yellow", "lime", "green", "cyan",
                "light-blue", "blue", "purple", "magenta", "pink", "brown", "white",
                "light-gray", "gray", "black");
        assert ItemStack.matches(gift, AdventRewardFiles.parse(AdventRewardFiles.serialize(gift, registries), registries))
                : path + ": nested reward failed round trip";
        for (String color : colors) {
            var model = gift.get(DataComponents.CUSTOM_MODEL_DATA);
            assert gift.is(Items.REPEATING_COMMAND_BLOCK) && model != null
                    && model.strings().equals(List.of("present-" + color)) : path + ": missing " + color + " present";
            var entries = gift.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY)
                    .copyTag().getListOrEmpty("mainmod_present_contents_v1");
            assert entries.size() == 1 && entries.getFirst() instanceof CompoundTag
                    : path + ": invalid " + color + " present contents";
            gift = ((CompoundTag) entries.getFirst()).read("item", ItemStack.CODEC,
                    RegistryOps.create(NbtOps.INSTANCE, registries)).orElseThrow();
        }
        assert gift.is(Items.SHULKER_BOX) : path + ": missing shulker box";
        var contents = gift.get(DataComponents.CONTAINER);
        assert contents != null && contents.nonEmptyItemCopyStream().count() == 1
                : path + ": shulker box must contain one backpack";
        gift = contents.nonEmptyItemCopyStream().findFirst().orElseThrow();
        assert BackpackCharm.isTier(gift, BackpackCharm.Tier.LEATHER)
                : path + ": missing leather backpack";
        contents = gift.get(DataComponents.CONTAINER);
        assert contents != null && contents.nonEmptyItemCopyStream().count() == 1
                : path + ": backpack must contain one bundle";
        gift = contents.nonEmptyItemCopyStream().findFirst().orElseThrow();
        BundleContents outerBundle = gift.get(DataComponents.BUNDLE_CONTENTS);
        assert outerBundle != null : path + ": missing outer bundle";
        Fraction weight = outerBundle.weight().getOrThrow();
        assert weight.compareTo(Fraction.ONE) <= 0
                && weight.add(Fraction.getFraction(1, 16)).compareTo(Fraction.ONE) > 0
                : path + ": bundle chain is not the maximum legal depth";
        for (int i = 0; i < 15; i++) {
            String color = colors.get(i).replace('-', '_');
            Item expected = BuiltInRegistries.ITEM.getValue(Identifier.parse("minecraft:" + color + "_bundle"));
            assert gift.is(expected) : path + ": missing " + color + " bundle";
            BundleContents bundle = gift.get(DataComponents.BUNDLE_CONTENTS);
            assert bundle != null : path + ": empty bundle " + (i + 1);
            List<ItemStack> nested = bundle.itemCopies().toList();
            if (i < 14) {
                assert nested.size() == 1 : path + ": bundle " + (i + 1) + " must contain one bundle";
                gift = nested.getFirst();
            } else {
                assert nested.size() == 2 && nested.stream().anyMatch(stack -> stack.is(Items.BEETROOT_SEEDS)
                        && stack.getCount() == 1) : path + ": missing beetroot seeds";
                ItemStack book = nested.stream().filter(stack -> stack.is(Items.WRITTEN_BOOK))
                        .findFirst().orElseThrow();
                var written = book.get(DataComponents.WRITTEN_BOOK_CONTENT);
                assert written != null && written.author().equals("MMU_Admin")
                        && written.title().raw().equals("README")
                        && written.pages().size() == 1
                        && written.pages().getFirst().raw().getString().equals("BLINK AND YOU'RE A NOOB!")
                        : path + ": incorrect signed book";
            }
        }
    }

    private static void assertBundle(Path path, ItemStack actual, String itemId, String name, List<String> ids) {
        Item type = BuiltInRegistries.ITEM.getValue(Identifier.parse(itemId));
        assert actual.is(type) && actual.getHoverName().getString().equals(name)
                : path + ": missing " + name;
        BundleContents bundle = actual.get(DataComponents.BUNDLE_CONTENTS);
        assert bundle != null : path + ": empty " + name;
        List<ItemStack> contents = bundle.itemCopies().toList();
        assert contents.size() == ids.size() : path + ": wrong number of items in " + name;
        for (int i = 0; i < ids.size(); i++) {
            ItemStack expected = MiniBlockCatalog.find(ids.get(i)).orElseThrow().createOutput();
            expected.setCount(4);
            assert ItemStack.matches(contents.get(i), expected)
                    : path + ": wrong " + ids.get(i) + " in " + name;
        }
    }
}
