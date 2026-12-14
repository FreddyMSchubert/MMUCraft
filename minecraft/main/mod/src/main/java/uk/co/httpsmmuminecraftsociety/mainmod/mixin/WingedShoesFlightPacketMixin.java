package uk.co.httpsmmuminecraftsociety.mainmod.mixin;

import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import uk.co.httpsmmuminecraftsociety.mainmod.fakeItems.charms.equippable.WingedShoesFlightPackets;

@Mixin(ServerCommonPacketListenerImpl.class)
abstract class WingedShoesFlightPacketMixin {
    @ModifyVariable(method = "send(Lnet/minecraft/network/protocol/Packet;Lio/netty/channel/ChannelFutureListener;)V",
            at = @At("HEAD"), argsOnly = true)
    private Packet<?> mainmod$disablePredictedGliding(Packet<?> packet) {
        if ((Object) this instanceof ServerGamePacketListenerImpl connection) {
            @SuppressWarnings("unchecked")
            var gamePacket = (Packet<? super ClientGamePacketListener>) packet;
            return WingedShoesFlightPackets.forWearer(connection.player, gamePacket);
        }
        return packet;
    }
}
