package uk.co.httpsmmuminecraftsociety.mainmod.fakeItems.charms.equippable;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import uk.co.httpsmmuminecraftsociety.mainmod.datagen.ModItemTagProvider;
import uk.co.httpsmmuminecraftsociety.mainmod.fakeItems.FakeItems;
import uk.co.httpsmmuminecraftsociety.mainmod.fakeItems.charms.CharmStackData;
import uk.co.httpsmmuminecraftsociety.mainmod.fakeItems.charms.def.BaseItemChangeCallbackCharm;
import uk.co.httpsmmuminecraftsociety.mainmod.fakeItems.charms.def.Charm;

public final class WingsCharm implements Charm, BaseItemChangeCallbackCharm {
    public static final int CHARM_ID = 58;

    public static boolean hasElytra(ItemStack stack) {
        return hasLevel(stack, 1);
    }

    public static boolean hasUpdraft(ItemStack stack) {
        return hasLevel(stack, 2);
    }

    private static boolean hasLevel(ItemStack stack, int level) {
        return stack.has(DataComponents.GLIDER) && CharmStackData.getStoredCharms(stack).stream()
                .anyMatch(charm -> charm.charmId() == CHARM_ID && charm.level() >= level);
    }

    @Override
    public void enableEffectForItem(ItemStack stack, int charmLevel) {
        if (stack.is(ModItemTagProvider.CHARM_COMBINABLE_ARMOR_ITEMS)
                || FakeItems.isSpecificFakeItem(stack, "charm-wings")) {
            stack.set(DataComponents.GLIDER, Items.ELYTRA.components().get(DataComponents.GLIDER));
        }
    }

    @Override
    public void disableEffectForItem(ItemStack stack, int charmLevel) {
        if (stack.is(ModItemTagProvider.CHARM_COMBINABLE_ARMOR_ITEMS)
                || FakeItems.isSpecificFakeItem(stack, "charm-wings")) {
            stack.remove(DataComponents.GLIDER);
        }
    }
}
