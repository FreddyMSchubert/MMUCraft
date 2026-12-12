package uk.co.httpsmmuminecraftsociety.mainmod.mixin;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.boat.AbstractChestBoat;
import net.minecraft.world.entity.vehicle.boat.ChestBoat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import uk.co.httpsmmuminecraftsociety.mainmod.sled.Sleds;

@Mixin(AbstractChestBoat.class)
public abstract class SledBoatInventoryMixin {
    @Inject(method = "openCustomInventoryScreen", at = @At("HEAD"), cancellable = true)
    private void mainmod$hideSleighInventory(Player player, CallbackInfo ci) {
        if ((Object) this instanceof ChestBoat boat && Sleds.isSled(boat)) ci.cancel();
    }
}
