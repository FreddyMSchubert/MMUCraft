package uk.co.httpsmmuminecraftsociety.mainmod.grpc;

import com.google.gson.JsonParser;
import net.minecraft.SharedConstants;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;

import java.nio.file.Files;
import java.nio.file.Path;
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
                } else {
                    assert !AdventRewardFiles.parse(line, registries).isEmpty() : path;
                }
            }
            assert stacks > 0 && stacks <= 27 : path + " has " + stacks + " stacks";
        }
        System.out.println("Advent reward round trip and 24 seed files passed.");
    }
}
