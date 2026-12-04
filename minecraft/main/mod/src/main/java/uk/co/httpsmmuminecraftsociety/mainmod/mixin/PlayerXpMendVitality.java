package uk.co.httpsmmuminecraftsociety.mainmod.mixin;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import uk.co.httpsmmuminecraftsociety.mainmod.fakeItems.charms.equippable.VitalityMendingCharm;

@Mixin(Player.class)
public abstract class PlayerXpMendVitality {
    @ModifyVariable(method = "giveExperiencePoints", at = @At("HEAD"), argsOnly = true, require = 1)
    private int mainmod$healFromDirectXp(int xp) {
        return (Object) this instanceof ServerPlayer player
                ? VitalityMendingCharm.healIfVitalityMending(player, xp)
                : xp;
    }
}
