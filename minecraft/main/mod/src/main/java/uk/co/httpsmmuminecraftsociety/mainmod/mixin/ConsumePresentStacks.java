package uk.co.httpsmmuminecraftsociety.mainmod.mixin;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import uk.co.httpsmmuminecraftsociety.mainmod.fakeItems.Presents;

@Mixin(ResultSlot.class)
public class ConsumePresentStacks {
    @Shadow @Final private CraftingContainer craftSlots;

    @Unique private int mainmod$presentPaperSlot = -1;

    @Inject(method = "onTake", at = @At("HEAD"))
    private void mainmod$capturePresentPaper(Player player, ItemStack craftedStack, CallbackInfo ci) {
        mainmod$presentPaperSlot = -1;
        if (!(player instanceof ServerPlayer) || !Presents.isPresent(craftedStack)) return;
        for (int i = 0; i < craftSlots.getContainerSize(); i++) {
            if (Presents.isPaper(craftSlots.getItem(i))) {
                mainmod$presentPaperSlot = i;
                return;
            }
        }
    }

    @Inject(method = "onTake", at = @At("TAIL"))
    private void mainmod$consumePresentStacks(Player player, ItemStack craftedStack, CallbackInfo ci) {
        if (mainmod$presentPaperSlot < 0) return;
        int paperSlot = mainmod$presentPaperSlot;
        mainmod$presentPaperSlot = -1;
        boolean changed = false;
        for (int i = 0; i < craftSlots.getContainerSize(); i++) {
            if (i == paperSlot || craftSlots.getItem(i).isEmpty()) continue;
            craftSlots.setItem(i, ItemStack.EMPTY);
            changed = true;
        }
        if (changed) {
            player.containerMenu.slotsChanged(craftSlots);
            player.containerMenu.broadcastChanges();
        }
    }
}
