package uk.co.httpsmmuminecraftsociety.mainmod.fakeItems.charms.glider;

import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.component.DataComponents;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.phys.Vec3;
import uk.co.httpsmmuminecraftsociety.mainmod.fakeItems.charms.CharmStackData;
import uk.co.httpsmmuminecraftsociety.mainmod.fakeItems.charms.StoredCharmData;
import uk.co.httpsmmuminecraftsociety.mainmod.fakeItems.charms.equippable.WingsCharm;

import java.util.List;

public final class GliderFlightCheck {
    public static void main(String[] args) {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        var registries = VanillaRegistries.createWorldLookup();
        BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(registries).forEach(components -> components.apply());

        WingsCharm wings = new WingsCharm();
        ItemStack standalone = new ItemStack(Items.HEART_OF_THE_SEA);
        standalone.set(DataComponents.CUSTOM_MODEL_DATA,
                new CustomModelData(List.of(), List.of(), List.of("charm-wings"), List.of()));
        CharmStackData.setStoredCharms(standalone, List.of(new StoredCharmData(WingsCharm.CHARM_ID, 1)));
        wings.enableEffectForItem(standalone, 1);
        assert standalone.has(DataComponents.GLIDER);
        assert WingsCharm.hasElytra(standalone);
        assert !WingsCharm.hasUpdraft(standalone);
        CharmStackData.setStoredCharms(standalone, List.of(new StoredCharmData(WingsCharm.CHARM_ID, 2)));
        assert WingsCharm.hasUpdraft(standalone);
        wings.disableEffectForItem(standalone, 2);
        assert !standalone.has(DataComponents.GLIDER);

        ItemStack plainElytra = new ItemStack(Items.ELYTRA);
        assert !GliderCharm.isGlider(plainElytra);
        assert !WingsCharm.hasUpdraft(plainElytra);
        ItemStack glider = plainElytra.copy();
        CharmStackData.setStoredCharms(glider, List.of(new StoredCharmData(GliderCharm.CHARM_ID, 1)));
        assert GliderCharm.isGlider(glider);

        ItemStack armoredWings = new ItemStack(Items.DIAMOND_CHESTPLATE);
        armoredWings.set(DataComponents.GLIDER, plainElytra.get(DataComponents.GLIDER));
        CharmStackData.setStoredCharms(armoredWings, List.of(new StoredCharmData(WingsCharm.CHARM_ID, 1)));
        assert WingsCharm.hasElytra(armoredWings);
        assert !WingsCharm.hasUpdraft(armoredWings);
        CharmStackData.setStoredCharms(armoredWings, List.of(new StoredCharmData(WingsCharm.CHARM_ID, 2)));
        assert WingsCharm.hasUpdraft(armoredWings);

        Vec3 climb = new Vec3(1, 0.5, 0);
        Vec3 capped = GliderFlight.clampElytraSpeed(climb, GliderFlight.ELYTRA_SPEED_BPS);
        assert capped.y == climb.y;
        assert capped.x < climb.x;
        assert Math.abs(capped.length() - GliderFlight.ELYTRA_SPEED_BPS / 20.0) < 1.0E-10;
        assert GliderFlight.clampElytraSpeed(climb, 30).equals(climb);
        assert GliderFlight.clampSpeed(climb, GliderFlight.ELYTRA_SPEED_BPS).y < climb.y;

        GliderFlight.FlightState state = new GliderFlight.FlightState();
        Updrafts.Updraft campfire = new Updrafts.Updraft(64, 82, 100, Updrafts.CAMPFIRE);
        Vec3 lifted = GliderFlight.applyUpdraft(state, campfire, new Vec3(0, 0.5, 0), 66, 1, false);
        assert lifted.y > 0.5;
        Vec3 fastClimb = GliderFlight.applyUpdraft(state, campfire, new Vec3(0, 0.9, 0), 66, 2, false);
        assert fastClimb.y == 0.9;
        assert GliderFlight.applyUpdraft(new GliderFlight.FlightState(), null,
                new Vec3(0, 0.3, 0), 66, 100, false).y == 0.3;
        assert GliderFlight.applyUpdraft(new GliderFlight.FlightState(), null,
                new Vec3(0, 0.3, 0), 66, 100, true).y < 0.3;
    }
}
