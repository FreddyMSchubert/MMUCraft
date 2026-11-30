package uk.co.httpsmmuminecraftsociety.mainmod.recipe;

import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;
import uk.co.httpsmmuminecraftsociety.mainmod.MainMod;
import uk.co.httpsmmuminecraftsociety.mainmod.fakeItems.Presents;
import uk.co.httpsmmuminecraftsociety.mainmod.toggles.FeatureToggles;

import java.util.ArrayList;
import java.util.List;

public final class PresentRecipe extends CustomRecipe {
    @Override
    public boolean matches(CraftingInput input, Level level) {
        if (!FeatureToggles.isEnabled("unreleased")) return false;
        if (input.ingredientCount() < 2) return false;
        return input.items().stream().anyMatch(Presents::isPaper);
    }

    @Override
    public ItemStack assemble(CraftingInput input) {
        if (!matches(input, null)) return ItemStack.EMPTY;
        ItemStack paper = ItemStack.EMPTY;
        List<ItemStack> contents = new ArrayList<>();
        for (ItemStack stack : input.items()) {
            if (stack.isEmpty()) continue;
            if (paper.isEmpty() && Presents.isPaper(stack)) paper = stack;
            else contents.add(stack.copy());
        }
        try {
            return Presents.wrap(paper, contents, MainMod.getRegistries());
        } catch (RuntimeException error) {
            MainMod.LOGGER.error("Could not preview present crafting result; inputs were not consumed", error);
            return ItemStack.EMPTY;
        }
    }

    @Override
    public NonNullList<ItemStack> getRemainingItems(CraftingInput input) {
        return NonNullList.withSize(input.size(), ItemStack.EMPTY);
    }

    @Override
    public RecipeSerializer<? extends CustomRecipe> getSerializer() {
        return MainModRecipes.PRESENT_SERIALIZER;
    }
}
