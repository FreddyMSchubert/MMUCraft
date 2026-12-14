package uk.co.httpsmmuminecraftsociety.mainmod.fakeItems.charms.equippable;

import net.minecraft.SharedConstants;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;

public final class WingedShoesFlightCheck {
    public static void main(String[] args) {
        var input = new WingedShoesJumpInput();
        assert !input.clientTickEnded();
        assert !input.releaseIsTap();

        // A press/release pair can reach the server in the same batch.
        input.press();
        assert input.releaseIsTap();
        assert !input.clientTickEnded();

        input.press();
        for (int i = 0; i < 5; i++) assert !input.clientTickEnded();
        assert input.releaseIsTap();
        assert !input.clientTickEnded();

        input.press();
        for (int i = 0; i < 5; i++) assert !input.clientTickEnded();
        assert input.clientTickEnded();
        assert !input.releaseIsTap();
        assert !input.clientTickEnded();

        input.press();
        input.clientTickEnded();
        input.clear();
        assert !input.releaseIsTap();

        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        var registries = VanillaRegistries.createWorldLookup();
        BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(registries).forEach(components -> components.apply());

        ItemStack elytra = new ItemStack(Items.ELYTRA);
        elytra.setDamageValue(123);
        checkItemRoundTrip(elytra);
        CustomData.update(DataComponents.CUSTOM_DATA, elytra, tag -> tag.putString("example", "preserve this"));
        checkItemRoundTrip(elytra);
    }

    private static void checkItemRoundTrip(ItemStack elytra) {
        ItemStack clientView = WingedShoesFlightPackets.withoutGlider(elytra);
        assert LivingEntity.canGlideUsing(elytra, EquipmentSlot.CHEST);
        assert !LivingEntity.canGlideUsing(clientView, EquipmentSlot.CHEST);
        assert ItemStack.matches(elytra, WingedShoesFlightPackets.restoreCreativeStack(clientView));
        assert WingedShoesFlightPackets.restoreCreativeStack(elytra) == elytra;
    }
}
