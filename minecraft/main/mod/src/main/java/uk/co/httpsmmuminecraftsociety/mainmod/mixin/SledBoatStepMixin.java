package uk.co.httpsmmuminecraftsociety.mainmod.mixin;

import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import uk.co.httpsmmuminecraftsociety.mainmod.sled.Sleds;

@Mixin(Entity.class)
public abstract class SledBoatStepMixin {
    @Inject(method = "maxUpStep", at = @At("HEAD"), cancellable = true)
    private void mainmod$sleighStepHeight(CallbackInfoReturnable<Float> cir) {
        if (Sleds.isSled((Entity) (Object) this)) cir.setReturnValue(1.2F);
    }
}
