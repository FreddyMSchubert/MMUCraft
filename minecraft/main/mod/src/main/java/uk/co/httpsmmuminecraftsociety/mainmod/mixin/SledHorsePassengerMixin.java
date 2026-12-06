package uk.co.httpsmmuminecraftsociety.mainmod.mixin;

import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import uk.co.httpsmmuminecraftsociety.mainmod.sled.Sleds;

@Mixin(Entity.class)
public abstract class SledHorsePassengerMixin {
    @Inject(method = "canAddPassenger", at = @At("HEAD"), cancellable = true)
    private void mainmod$allowSleighDisplay(Entity passenger, CallbackInfoReturnable<Boolean> cir) {
        Entity horse = (Entity) (Object) this;
        if (Sleds.isSled(horse) && passenger instanceof Display.ItemDisplay && Sleds.isDisplay(passenger)
                && horse.getPassengers().size() == 1) cir.setReturnValue(true);
    }
}
