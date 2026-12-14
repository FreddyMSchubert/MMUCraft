package uk.co.httpsmmuminecraftsociety.mainmod.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.network.protocol.game.ServerboundClientTickEndPacket;
import net.minecraft.network.protocol.game.ServerboundSetCreativeModeSlotPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import uk.co.httpsmmuminecraftsociety.mainmod.fakeItems.charms.equippable.WingedShoesCharm;
import uk.co.httpsmmuminecraftsociety.mainmod.fakeItems.charms.equippable.WingedShoesFlightPackets;

@Mixin(ServerGamePacketListenerImpl.class)
public abstract class WingedShoesFlightMixin {
    @Shadow public ServerPlayer player;

    @WrapOperation(method = "handlePlayerInput", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerPlayer;setLastClientInput(Lnet/minecraft/world/entity/player/Input;)V"))
    private void mainmod$recordJumpInput(ServerPlayer player, Input input, Operation<Void> original) {
        boolean wasHeld = player.getLastClientInput().jump();
        original.call(player, input);
        if (wasHeld != input.jump()) {
            WingedShoesCharm.onJumpInput(player, input.jump());
        }
    }

    @Inject(method = "handleClientTickEnd", at = @At("TAIL"))
    private void mainmod$countHeldJumpTicks(ServerboundClientTickEndPacket packet, CallbackInfo ci) {
        WingedShoesCharm.onClientTickEnd(player);
    }

    @WrapOperation(method = "handleSetCreativeModeSlot", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/network/protocol/game/ServerboundSetCreativeModeSlotPacket;itemStack()Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack mainmod$restoreCreativeGlider(ServerboundSetCreativeModeSlotPacket packet, Operation<ItemStack> original) {
        return WingedShoesFlightPackets.restoreCreativeStack(original.call(packet));
    }

    @WrapOperation(method = "handlePlayerCommand", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerPlayer;tryToStartFallFlying()Z"))
    private boolean mainmod$requireHeldJump(ServerPlayer player, Operation<Boolean> original) {
        if (WingedShoesCharm.usesTapHold(player)) {
            // Vanilla corrects the client's predicted flight when this returns false.
            return player.isFallFlying();
        }
        return original.call(player);
    }
}
