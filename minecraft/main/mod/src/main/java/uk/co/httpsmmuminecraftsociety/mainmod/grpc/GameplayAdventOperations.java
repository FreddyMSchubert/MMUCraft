package uk.co.httpsmmuminecraftsociety.mainmod.grpc;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import uk.co.httpsmmuminecraftsociety.mainmod.MainMod;
import uk.co.httpsmmuminecraftsociety.mainmod.fakeItems.FakeItems;
import uk.co.httpsmmuminecraftsociety.mainmod.money.DabloonInteractionLog;
import uk.co.httpsmmuminecraftsociety.mainmod.money.MoneyHelper;

import java.util.HashMap;
import java.util.Map;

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
                || (request.getPreview() && request.getAmountDabloons() != 0))
            return rejected("The Advent request is invalid.");

        Data data = server.overworld().getDataStorage().computeIfAbsent(Data.TYPE);
        String receipt = player.getUUID() + ":" + request.getClaimId();
        Integer previousBalance = request.getPreview() ? null : data.delivered.get(receipt);
        if (previousBalance != null) return GrantAdventRewardResponse.newBuilder()
                .setAlreadyGranted(true).setBalanceDabloons(previousBalance)
                .setMessage("This present was already delivered.").build();

        AdventRewardFiles.Reward gift = AdventRewardFiles.load(server, request.getDay());
        if (!deliver(player, request.getDay(), gift))
            return rejected("The present could not be placed in your inventory or nearby.");

        int amount = request.getAmountDabloons();
        if (amount > 0) {
            if (!MoneyHelper.GainMoney(player, amount))
                throw new IllegalStateException("Advent gift delivered, but Dabloon payment failed");
            MoneyHelper.SendBalanceMessage(player, amount, "Advent streak");
        }
        int balance = MoneyHelper.GetBalance(player);
        if (!request.getPreview()) {
            data.delivered.put(receipt, balance);
            data.setDirty();
        }
        return GrantAdventRewardResponse.newBuilder().setGranted(true).setBalanceDabloons(balance)
                .setMessage("Advent Day " + request.getDay() + ": " + gift.title() + " was delivered.")
                .build();
    }

    static int previewFile(ServerPlayer player, int day) {
        AdventRewardFiles.Reward reward = AdventRewardFiles.load(player.level().getServer(), day);
        if (!deliver(player, day, reward)) {
            player.sendSystemMessage(Component.literal("The preview could not be placed in your inventory or nearby."));
            return 0;
        }
        player.sendSystemMessage(Component.literal("Previewed Advent Day " + day + ": " + reward.title()));
        return 1;
    }

    private static boolean deliver(ServerPlayer player, int day, AdventRewardFiles.Reward gift) {
        ItemStack backpack = FakeItems.createFakeItemStack("charm-leather-backpack", 1);
        backpack.set(DataComponents.CUSTOM_NAME, Component.literal("Advent Day " + day));
        backpack.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(gift.items()));
        player.getInventory().add(backpack);
        if (!backpack.isEmpty() && DabloonInteractionLog.drop(player, backpack) == null)
            return false;
        player.getInventory().setChanged();
        player.containerMenu.broadcastChanges();
        return true;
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
