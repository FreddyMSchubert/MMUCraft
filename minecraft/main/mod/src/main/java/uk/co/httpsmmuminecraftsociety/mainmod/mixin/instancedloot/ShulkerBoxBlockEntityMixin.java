package uk.co.httpsmmuminecraftsociety.mainmod.mixin.instancedloot;

import uk.co.httpsmmuminecraftsociety.mainmod.instancedloot.InstancedLootData;
import uk.co.httpsmmuminecraftsociety.mainmod.instancedloot.InstancedLootNbt;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ShulkerBoxBlockEntity.class)
public abstract class ShulkerBoxBlockEntityMixin {
    @Inject(method = "loadAdditional", at = @At("TAIL"))
    private void pil$loadInstancedLoot(ValueInput input, CallbackInfo ci) {
        ShulkerBoxBlockEntity shulker = (ShulkerBoxBlockEntity) (Object) this;
        InstancedLootNbt.load(input, (InstancedLootData) this, shulker.getContainerSize());
        if (((InstancedLootData) this).pil$isInstancedLoot()) {
            shulker.setLootTable(null);
            shulker.setLootTableSeed(0L);
            shulker.clearContent();
        }
    }

    @Inject(method = "saveAdditional", at = @At("TAIL"))
    private void pil$saveInstancedLoot(ValueOutput output, CallbackInfo ci) {
        InstancedLootNbt.save(output, (InstancedLootData) this);
    }
}
