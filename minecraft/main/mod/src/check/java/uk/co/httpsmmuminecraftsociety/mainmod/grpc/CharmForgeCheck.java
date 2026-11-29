package uk.co.httpsmmuminecraftsociety.mainmod.grpc;

import net.minecraft.SharedConstants;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.CustomModelData;
import uk.co.httpsmmuminecraftsociety.mainmod.dataget.stackDefs.FakeStackDef;
import uk.co.httpsmmuminecraftsociety.mainmod.dataget.stackDefs.StackDef;
import uk.co.httpsmmuminecraftsociety.mainmod.fakeItems.charms.CharmStackData;
import uk.co.httpsmmuminecraftsociety.mainmod.fakeItems.charms.StoredCharmData;
import uk.co.httpsmmuminecraftsociety.mainmod.fakeItems.fakeItemDefs.FakeItem;

import java.util.Arrays;
import java.util.List;

public final class CharmForgeCheck {
    public static void main(String[] args) {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(VanillaRegistries.createWorldLookup())
                .forEach(components -> components.apply());

        FakeItem charm = new FakeItem("Test Charm", "charm-test", Rarity.UNCOMMON,
                "uncommon", 1, false, false, "", List.of(), Items.HEART_OF_THE_SEA, List.of(), null);
        ItemStack heldCharm = fakeStack("charm-test", 1);
        CharmStackData.setStoredCharms(heldCharm, List.of(new StoredCharmData(9000, 1)));
        assert GameplayCharmOperations.isStandaloneCharm(heldCharm, charm);

        ItemStack armor = new ItemStack(Items.NETHERITE_BOOTS);
        CharmStackData.setStoredCharms(armor, List.of(new StoredCharmData(9000, 1)));
        assert !GameplayCharmOperations.isStandaloneCharm(armor, charm);

        SimpleContainer inventory = new SimpleContainer(3);
        inventory.setItem(0, heldCharm);
        inventory.setItem(1, fakeStack("enderite-ingot", 2));
        inventory.setItem(2, fakeStack("enderite-ingot", 1));
        StackDef ingot = new FakeStackDef("mainmod:enderite-ingot", "enderite-ingot", "", "");
        assert Arrays.equals(GameplayCharmOperations.findIngredientAssignment(
                inventory, 0, List.of(ingot, ingot, ingot)), new int[]{0, 2, 1});
        assert GameplayCharmOperations.findIngredientAssignment(
                inventory, 0, List.of(ingot, ingot, ingot, ingot)) == null;
        assert inventory.getItem(1).getCount() == 2;
        assert inventory.getItem(2).getCount() == 1;
        System.out.println("Charm forge checks passed.");
    }

    private static ItemStack fakeStack(String id, int count) {
        ItemStack stack = new ItemStack(Items.HEART_OF_THE_SEA, count);
        stack.set(DataComponents.CUSTOM_MODEL_DATA,
                new CustomModelData(List.of(), List.of(), List.of(id), List.of()));
        return stack;
    }
}
