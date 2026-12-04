package uk.co.httpsmmuminecraftsociety.mainmod.mixin.toggles;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.EnderEyeItem;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import uk.co.httpsmmuminecraftsociety.mainmod.claims.ClaimsManager;
import uk.co.httpsmmuminecraftsociety.mainmod.toggles.FeatureToggles;

@Mixin(EnderEyeItem.class)
abstract class EnderEyePortalMixin {
    @WrapMethod(method = "useOn")
    private InteractionResult mainmod$allowPortalFormation(UseOnContext context, Operation<InteractionResult> original) {
        boolean active = ClaimsManager.beginEndPortalActivation(
                context.getPlayer(), context.getLevel(), context.getClickedPos());
        try {
            return original.call(context);
        } finally {
            if (active) ClaimsManager.endControlActivation();
        }
    }

    @Inject(method = "useOn", at = @At("HEAD"), cancellable = true)
    private void mainmod$blockDisabledEndPortal(
            UseOnContext context,
            CallbackInfoReturnable<InteractionResult> callback
    ) {
        if (context.getLevel().isClientSide()
                || FeatureToggles.isEnabled(FeatureToggles.VOID)
                || !context.getLevel().getBlockState(context.getClickedPos()).is(Blocks.END_PORTAL_FRAME)) return;
        if (context.getPlayer() != null) {
            context.getPlayer().sendOverlayMessage(Component.literal("The End is currently disabled."));
        }
        callback.setReturnValue(InteractionResult.FAIL);
    }
}
