package uk.co.httpsmmuminecraftsociety.mainmod.grpc;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.TagParser;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import uk.co.httpsmmuminecraftsociety.mainmod.MainMod;
import uk.co.httpsmmuminecraftsociety.mainmod.fakeItems.FakeItems;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

public final class AdventRewardFiles {
    private AdventRewardFiles() {}

    public record Reward(String title, String note, List<ItemStack> items, List<ItemStack> alternateItems) {
        public List<ItemStack> chosenItems() {
            return !alternateItems.isEmpty() && ThreadLocalRandom.current().nextBoolean()
                    ? alternateItems : items;
        }
    }

    public static void init() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) -> dispatcher.register(
                Commands.literal("adventitem")
                        .requires(source -> source.permissions().hasPermission(Permissions.COMMANDS_ADMIN)
                                && source.getPlayer() != null)
                        .then(Commands.literal("copy")
                                .executes(context -> copy(context.getSource().getPlayerOrException())))
                        .then(Commands.literal("preview")
                                .then(Commands.argument("day", IntegerArgumentType.integer(1, 24))
                                        .executes(context -> GameplayAdventOperations.previewFile(
                                                context.getSource().getPlayerOrException(),
                                                IntegerArgumentType.getInteger(context, "day")))))
        ));
    }

    private static int copy(ServerPlayer player) {
        ItemStack stack = player.getMainHandItem();
        if (stack.isEmpty()) {
            player.sendSystemMessage(Component.literal("Hold the item stack in your main hand.").withStyle(ChatFormatting.RED));
            return 0;
        }
        String data = serialize(stack, player.registryAccess());
        if (data.length() > 32_000) {
            player.sendSystemMessage(Component.literal("This item is too large for a chat copy message.").withStyle(ChatFormatting.RED));
            return 0;
        }
        player.sendSystemMessage(Component.literal("Click the item data below to copy it. Paste it as one line into your chosen advent-rewards/NN.txt file. Run the command again for each stack."));
        player.sendSystemMessage(Component.literal(data).withStyle(style -> style
                .withColor(ChatFormatting.AQUA)
                .withUnderlined(true)
                .withClickEvent(new ClickEvent.CopyToClipboard(data))));
        return 1;
    }

    public static Reward load(MinecraftServer server, int day) {
        try {
            return read(server, day);
        } catch (IOException error) {
            MainMod.LOGGER.error("Could not load Advent day {} reward file", day, error);
            return cookies("Advent Day " + day);
        }
    }

    private static Reward read(MinecraftServer server, int day) throws IOException {
        Path path = server.getServerDirectory().resolve("advent-rewards")
                .resolve(String.format("%02d.txt", day));
        return read(path, server.registryAccess(), day);
    }

    static Reward read(Path path, HolderLookup.Provider registries, int day) throws IOException {
        String title = "Advent Day " + day;
        if (!Files.exists(path)) return cookies(title);
        if (Files.size(path) > 1_048_576) throw new IOException(path + " is too large");
        List<ItemStack> items = new ArrayList<>();
        List<ItemStack> alternateItems = null;
        List<ItemStack> currentItems = items;
        boolean titleSeen = false;
        int lineNumber = 0;
        for (String raw : Files.readAllLines(path, StandardCharsets.UTF_8)) {
            lineNumber++;
            String line = raw.trim();
            if (line.isEmpty()) continue;
            if (line.startsWith("#")) {
                if (!titleSeen && line.length() > 2) title = line.substring(1).trim();
                titleSeen = true;
                continue;
            }
            if (line.equals("@or")) {
                if (alternateItems != null || items.isEmpty())
                    throw new IOException("Invalid Advent reward option in " + path + " at line " + lineNumber);
                alternateItems = new ArrayList<>();
                currentItems = alternateItems;
                continue;
            }
            try {
                if (line.startsWith("@fake ")) {
                    String[] parts = line.split("\\s+");
                    if (parts.length != 3 || !FakeItems.isKnownFakeItem(parts[1]))
                        throw new IllegalArgumentException("invalid fake item reference");
                    int count = Integer.parseInt(parts[2]);
                    ItemStack item = FakeItems.createFakeItemStack(parts[1], count);
                    if (count < 1 || count > item.getMaxStackSize())
                        throw new IllegalArgumentException("invalid fake item count");
                    currentItems.add(item);
                } else {
                    currentItems.add(parse(line, registries));
                }
            } catch (Exception error) {
                throw new IOException("Invalid Advent reward in " + path + " at line " + lineNumber, error);
            }
            if (currentItems.size() > 27) throw new IOException(path + " has more than 27 stacks");
        }
        if (items.isEmpty()) return cookies(title);
        if (alternateItems != null && alternateItems.isEmpty())
            throw new IOException(path + " has an empty alternate reward");
        String note = alternateItems == null
                ? describe(items) + "."
                : "50% chance of " + describe(items) + " or 50% chance of " + describe(alternateItems) + ".";
        return new Reward(title, note, List.copyOf(items),
                alternateItems == null ? List.of() : List.copyOf(alternateItems));
    }

    private static String describe(List<ItemStack> items) {
        return String.join(", ", items.stream()
                .map(item -> item.getCount() + " × " + item.getHoverName().getString()).toList());
    }

    private static Reward cookies(String title) {
        return new Reward(title, "10 cookies (fallback).", List.of(new ItemStack(Items.COOKIE, 10)), List.of());
    }

    static String serialize(ItemStack stack, HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        tag.store("item", ItemStack.CODEC, RegistryOps.create(NbtOps.INSTANCE, registries), stack.copy());
        return tag.toString();
    }

    static ItemStack parse(String data, HolderLookup.Provider registries) throws CommandSyntaxException {
        CompoundTag tag = TagParser.parseCompoundFully(data);
        ItemStack item = tag.read("item", ItemStack.CODEC,
                RegistryOps.create(NbtOps.INSTANCE, registries)).orElse(ItemStack.EMPTY);
        if (item.isEmpty()) throw new IllegalArgumentException("empty or invalid item");
        return item;
    }
}
