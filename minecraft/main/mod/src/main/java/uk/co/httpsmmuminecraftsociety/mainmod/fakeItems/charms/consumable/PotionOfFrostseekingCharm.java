package uk.co.httpsmmuminecraftsociety.mainmod.fakeItems.charms.consumable;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import uk.co.httpsmmuminecraftsociety.mainmod.fakeItems.charms.def.Charm;
import uk.co.httpsmmuminecraftsociety.mainmod.fakeItems.charms.def.ConsumableCallbacksCharm;
import uk.co.httpsmmuminecraftsociety.mainmod.toggles.FeatureToggles;
import uk.co.httpsmmuminecraftsociety.mainmod.utils.TeleportPotionUtils;

public final class PotionOfFrostseekingCharm implements Charm, ConsumableCallbacksCharm {
    public static final int CHARM_ID = 65;
    static final AttachmentType<BlockPos> LAST_CAVE = AttachmentRegistry.create(
            Identifier.fromNamespaceAndPath("mainmod", "last_frostseeking_cave"),
            builder -> builder.persistent(BlockPos.CODEC).copyOnDeath());
    private static final String DROP = "cold";
    private static IceCaveDestinations pool;

    public static void tickPool(ServerLevel level) {
        if (!level.dimension().equals(Level.OVERWORLD)) return;
        if (!FeatureToggles.isEnabled(DROP)) {
            clearPool();
            return;
        }
        if (pool == null) pool = new IceCaveDestinations(level);
        pool.tick();
    }

    public static void clearPool() {
        if (pool == null) return;
        pool.close();
        pool = null;
    }

    @Override
    public void onConsumeTick(ItemStack stack, ServerPlayer player, ServerLevel level, int elapsedTicks, int charmLevel) {
        if (elapsedTicks <= 1 && !canTeleport(player, level)) player.stopUsingItem();
    }

    @Override
    public boolean onConsumeFinished(ItemStack stack, ServerPlayer player, ServerLevel level, int elapsedTicks, int charmLevel) {
        if (!canTeleport(player, level)) return false;
        if (pool == null || !pool.teleport(player)) {
            player.sendSystemMessage(Component.literal("No safe path to another Ice Cave is ready. Keep your potion and try again shortly."));
            return false;
        }
        player.fallDistance = 0.0F;
        stack.consume(1, player);
        return true;
    }

    private static boolean canTeleport(ServerPlayer player, ServerLevel level) {
        if (!FeatureToggles.isEnabled(DROP) || !PotionOfDisplacementCharm.isDimensionEnabled(level)) return false;

        String failure = TeleportPotionUtils.checkTeleportable(player, level, 20, 16);
        if (failure.isEmpty()) return true;
        player.sendSystemMessage(Component.literal(failure));
        return false;
    }
}
