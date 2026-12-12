package uk.co.httpsmmuminecraftsociety.mainmod.mixin;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.vehicle.boat.AbstractChestBoat;
import net.minecraft.world.entity.vehicle.boat.ChestBoat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import uk.co.httpsmmuminecraftsociety.mainmod.sled.Sleds;

@Mixin(AbstractChestBoat.class)
public abstract class SledBoatDropMixin {
    @Inject(method = "destroy", at = @At("HEAD"), cancellable = true)
    private void mainmod$dropSleigh(ServerLevel level, DamageSource source, CallbackInfo ci) {
        if (!((Object) this instanceof ChestBoat boat) || !Sleds.isSled(boat)) return;
        Sleds.destroy(boat, level);
        ci.cancel();
    }
}
