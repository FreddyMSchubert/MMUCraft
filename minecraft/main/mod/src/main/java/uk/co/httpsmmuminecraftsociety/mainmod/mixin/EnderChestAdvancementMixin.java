package uk.co.httpsmmuminecraftsociety.mainmod.mixin;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import uk.co.httpsmmuminecraftsociety.mainmod.advancements.MasteryAdvancements;

@Mixin(AbstractContainerMenu.class)
public abstract class EnderChestAdvancementMixin {
    @Inject(method = "clicked", at = @At("RETURN"))
    private void mainmod$checkEnderChest(int slotId, int button, ContainerInput input, Player player, CallbackInfo ci) {
        if (player instanceof ServerPlayer serverPlayer
                && (Object) this instanceof ChestMenu chestMenu
                && chestMenu.getContainer() == serverPlayer.getEnderChestInventory()) {
            MasteryAdvancements.checkEnderChest(serverPlayer);
        }
    }
}
