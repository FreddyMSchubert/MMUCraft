package uk.co.httpsmmuminecraftsociety.mainmod.grpc;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import uk.co.httpsmmuminecraftsociety.mainmod.MainMod;
import uk.co.httpsmmuminecraftsociety.mainmod.money.MoneyHelper;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.ToIntFunction;

final class GameplayAdventOperations {
    private GameplayAdventOperations() {}

    static GetAdventRewardsResponse getRewardsOnMainThread() {
        var response = GetAdventRewardsResponse.newBuilder();
        for (int day = 1; day <= 24; day++) {
            AdventRewardFiles.Reward reward = AdventRewardFiles.load(GrpcBridge.minecraftServer(), day);
            response.addRewards(AdventRewardPreview.newBuilder().setDay(day)
                    .setTitle(reward.title()).setNote(reward.note()));
        }
        return response.build();
    }

    static GrantAdventRewardResponse grantOnMainThread(GrantAdventRewardRequest request) {
        MinecraftServer server = GrpcBridge.minecraftServer();
        if (server == null) throw new IllegalStateException("Minecraft server is not available");
        ServerPlayer player = server.getPlayerList().getPlayerByName(request.getMinecraftUsername());
        if (player == null || player.hasDisconnected()) return rejected("Join the Minecraft server to open this present.");
        if (request.getDay() < 1 || request.getDay() > 24 || request.getClaimId().isBlank()
                || request.getAmountDabloons() < 0 || request.getAmountDabloons() > 400
                || (request.getStreakOnly() && request.getAmountDabloons() == 0))
            return rejected("The Advent request is invalid.");

        Data data = server.overworld().getDataStorage().computeIfAbsent(Data.TYPE);
        String receipt = player.getUUID() + ":" + request.getClaimId()
                + (request.getStreakOnly() ? ":streak" : ":gift");
        Integer previousBalance = request.getPreview() ? null : data.delivered.get(receipt);
        if (previousBalance != null) return GrantAdventRewardResponse.newBuilder()
                .setAlreadyGranted(true).setBalanceDabloons(previousBalance)
                .setMessage("This present was already delivered.").build();

        String message;
        if (request.getStreakOnly()) {
            if (!MoneyHelper.GainMoney(player, request.getAmountDabloons()))
                return rejected("The Christmas streak could not be paid. Try again.");
            MoneyHelper.SendBalanceMessage(player, request.getAmountDabloons(), "Advent streak");
            message = request.getAmountDabloons() + " Dabloons were paid for your Christmas streak.";
        } else {
            AdventRewardFiles.Reward gift = AdventRewardFiles.load(server, request.getDay());
            List<ItemStack> planned = planDelivery(player, gift);
            if (planned == null)
                return rejected("Make enough room in your inventory for every gift stack, then try again.");
            if (request.getAmountDabloons() > 0) {
                if (!MoneyHelper.GainMoney(player, request.getAmountDabloons()))
                    return rejected("The Christmas streak could not be paid. Try again.");
                MoneyHelper.SendBalanceMessage(player, request.getAmountDabloons(), "Advent streak");
            }
            applyDelivery(player, planned);
            message = "Advent Day " + request.getDay() + ": " + gift.title() + " was delivered.";
        }
        int balance = MoneyHelper.GetBalance(player);
        if (!request.getPreview()) {
            data.delivered.put(receipt, balance);
            data.setDirty();
        }
        return GrantAdventRewardResponse.newBuilder().setGranted(true).setBalanceDabloons(balance)
                .setMessage(message)
                .build();
    }

    static int previewFile(ServerPlayer player, int day) {
        AdventRewardFiles.Reward reward = AdventRewardFiles.load(player.level().getServer(), day);
        List<ItemStack> planned = planDelivery(player, reward);
        if (planned == null) {
            player.sendSystemMessage(Component.literal("Make enough room in your inventory for every gift stack."));
            return 0;
        }
        applyDelivery(player, planned);
        player.sendSystemMessage(Component.literal("Previewed Advent Day " + day + ": " + reward.title()));
        return 1;
    }

    private static List<ItemStack> planDelivery(ServerPlayer player, AdventRewardFiles.Reward gift) {
        Inventory inventory = player.getInventory();
        List<ItemStack> slots = new ArrayList<>(Inventory.INVENTORY_SIZE);
        for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++)
            slots.add(inventory.getItem(slot));
        return planItems(slots, gift.chosenItems(),
                stack -> Math.min(stack.getMaxStackSize(), inventory.getMaxStackSize(stack)));
    }

    static List<ItemStack> planItems(List<ItemStack> slots, List<ItemStack> gifts,
                                      ToIntFunction<ItemStack> slotLimit) {
        List<ItemStack> planned = new ArrayList<>(slots.size());
        for (ItemStack slot : slots) planned.add(slot.copy());
        for (ItemStack giftStack : gifts) {
            int remaining = giftStack.getCount();
            int max = slotLimit.applyAsInt(giftStack);
            if (giftStack.isStackable()) {
                for (int slot = 0; slot < planned.size() && remaining > 0; slot++) {
                    ItemStack current = planned.get(slot);
                    if (current.isEmpty() || !ItemStack.isSameItemSameComponents(current, giftStack)) continue;
                    int moved = Math.min(remaining, max - current.getCount());
                    if (moved > 0) {
                        current.grow(moved);
                        remaining -= moved;
                    }
                }
            }
            for (int slot = 0; slot < planned.size() && remaining > 0; slot++) {
                if (!planned.get(slot).isEmpty()) continue;
                int moved = Math.min(remaining, max);
                planned.set(slot, giftStack.copyWithCount(moved));
                remaining -= moved;
            }
            if (remaining > 0) return null;
        }
        return planned;
    }

    private static void applyDelivery(ServerPlayer player, List<ItemStack> planned) {
        Inventory inventory = player.getInventory();
        for (int slot = 0; slot < planned.size(); slot++) {
            ItemStack before = inventory.getItem(slot);
            ItemStack after = planned.get(slot);
            if (before.getCount() != after.getCount() || !ItemStack.isSameItemSameComponents(before, after))
                inventory.setItem(slot, after);
        }
        inventory.setChanged();
        player.containerMenu.broadcastChanges();
    }

    private static GrantAdventRewardResponse rejected(String message) {
        return GrantAdventRewardResponse.newBuilder().setMessage(message).build();
    }

    static GrantAdventRewardResponse grantSecretOnMainThread(GrantAdventSecretRequest request) {
        MinecraftServer server = GrpcBridge.minecraftServer();
        if (server == null) throw new IllegalStateException("Minecraft server is not available");
        ServerPlayer player = server.getPlayerList().getPlayerByName(request.getMinecraftUsername());
        if (player == null || player.hasDisconnected()) return rejected("Join the Minecraft server to open this present.");
        if (request.getClaimId().isBlank() || request.getAmountDabloons() < 8 || request.getAmountDabloons() > 24)
            return rejected("The secret Advent request is invalid.");
        Data data = server.overworld().getDataStorage().computeIfAbsent(Data.TYPE);
        String receipt = player.getUUID() + ":secret:" + request.getClaimId();
        Integer previousBalance = data.delivered.get(receipt);
        if (previousBalance != null) return GrantAdventRewardResponse.newBuilder()
                .setAlreadyGranted(true).setBalanceDabloons(previousBalance)
                .setMessage("This secret was already delivered.").build();
        if (!MoneyHelper.GainMoney(player, request.getAmountDabloons()))
            return rejected("The secret reward could not be paid.");
        int balance = MoneyHelper.GetBalance(player);
        data.delivered.put(receipt, balance);
        data.setDirty();
        MoneyHelper.SendBalanceMessage(player, request.getAmountDabloons(), "Hidden Advent present");
        return GrantAdventRewardResponse.newBuilder().setGranted(true).setBalanceDabloons(balance)
                .setMessage("You found the hidden present: " + request.getAmountDabloons() + " Dabloons!")
                .build();
    }

    static PenalizeAdventCheaterResponse penalizeCheaterOnMainThread(PenalizeAdventCheaterRequest request) {
        MinecraftServer server = GrpcBridge.minecraftServer();
        if (server == null) throw new IllegalStateException("Minecraft server is not available");
        ServerPlayer player = server.getPlayerList().getPlayerByName(request.getMinecraftUsername());
        if (player == null || player.hasDisconnected() || MoneyHelper.GetBalance(player) < 1
                || !MoneyHelper.ReduceMoney(player, 1)) return PenalizeAdventCheaterResponse.newBuilder().build();
        return PenalizeAdventCheaterResponse.newBuilder().setPenalized(true)
                .setBalanceDabloons(MoneyHelper.GetBalance(player)).build();
    }

    private static final class Data extends SavedData {
        private static final Codec<Data> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.unboundedMap(Codec.STRING, Codec.INT).fieldOf("delivered").forGetter(data -> data.delivered)
        ).apply(instance, Data::new));
        private static final SavedDataType<Data> TYPE = new SavedDataType<>(
                Identifier.fromNamespaceAndPath(MainMod.MOD_ID, "advent_deliveries"), Data::new, CODEC, null);
        private final Map<String, Integer> delivered;

        private Data() { this(Map.of()); }
        private Data(Map<String, Integer> delivered) { this.delivered = new HashMap<>(delivered); }
    }
}
