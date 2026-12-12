package uk.co.httpsmmuminecraftsociety.mainmod.enchantment;

import net.fabricmc.fabric.api.item.v1.EnchantingContext;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import uk.co.httpsmmuminecraftsociety.mainmod.enchantment.vanilla.EnchantmentSettingsManager;
import uk.co.httpsmmuminecraftsociety.mainmod.fakeItems.CosmeticsManager;
import uk.co.httpsmmuminecraftsociety.mainmod.fakeItems.charms.CharmorManager;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

public final class GearEnchantmentSanitizer {
    private GearEnchantmentSanitizer() {}

    public static boolean sanitizeLoot(ItemStack stack) {
        return sanitize(stack, true);
    }

    public static boolean sanitize(ItemStack stack) {
        return sanitize(stack, false);
    }

    private static boolean sanitize(ItemStack stack, boolean capLevels) {
        if (stack.isEmpty()) return false;
        if (stack.is(Items.ENCHANTED_BOOK)) {
            boolean changed = false;
            for (var component : List.of(DataComponents.STORED_ENCHANTMENTS, DataComponents.ENCHANTMENTS)) {
                ItemEnchantments current = stack.getOrDefault(component, ItemEnchantments.EMPTY);
                if (!DisabledDnTEnchantments.containsAny(current)) continue;
                ItemEnchantments.Mutable corrected = new ItemEnchantments.Mutable(current);
                corrected.removeIf(DisabledDnTEnchantments::contains);
                stack.set(component, corrected.toImmutable());
                changed = true;
            }
            return changed;
        }
        ItemEnchantments current = stack.getEnchantments();
        if (current.isEmpty()) return false;

        ItemStack gear = CosmeticsManager.determineCosmeticType(stack).isHelmet()
                ? CosmeticsManager.pumpkinReplicaToHelmet(stack) : stack;
        if (gear.isEmpty()) gear = stack;
        boolean enderite = CharmorManager.isEnderite(gear);
        ItemEnchantments.Mutable corrected = new ItemEnchantments.Mutable(current);
        boolean changed = false;
        for (var entry : current.entrySet()) {
            Holder<Enchantment> enchantment = entry.getKey();
            if (DisabledDnTEnchantments.contains(enchantment)) {
                corrected.removeIf(existing -> existing.equals(enchantment));
                changed = true;
                continue;
            }
            int limit = maxAllowedLevel(enchantment, enderite);
            if (!gear.canBeEnchantedWith(enchantment, EnchantingContext.ACCEPTABLE)
                    || limit <= 0) {
                corrected.removeIf(existing -> existing.equals(enchantment));
                changed = true;
            } else if (capLevels && entry.getIntValue() > limit) {
                corrected.set(enchantment, limit);
                changed = true;
            }
        }
        if (changed) stack.set(DataComponents.ENCHANTMENTS, corrected.toImmutable());
        return changed;
    }

    static int maxAllowedLevel(Holder<Enchantment> enchantment, boolean enderite) {
        return EnchantmentSettingsManager.getSettingsForEnch(enchantment)
                .map(settings -> enderite ? settings.maxEnderiteLevel : settings.maxNormalGearLevel)
                .orElseGet(() -> enchantment.value().getMaxLevel());
    }

    public static void sanitizePlayer(ServerPlayer player) {
        sanitizeContainer(player.getInventory());
        sanitizeContainer(player.getEnderChestInventory());
    }

    public static void sanitizeMenu(AbstractContainerMenu menu) {
        Set<Container> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        for (Slot slot : menu.slots) {
            if (seen.add(slot.container)) sanitizeContainer(slot.container);
        }
        ItemStack carried = menu.getCarried();
        if (sanitize(carried) && isEmptyBook(carried)) menu.setCarried(ItemStack.EMPTY);
    }

    static void sanitizeContainer(Container container) {
        boolean changed = false;
        for (int slot = 0; slot < container.getContainerSize(); slot++) {
            ItemStack stack = container.getItem(slot);
            if (!sanitize(stack)) continue;
            if (isEmptyBook(stack)) container.setItem(slot, ItemStack.EMPTY);
            changed = true;
        }
        if (changed) container.setChanged();
    }

    private static boolean isEmptyBook(ItemStack stack) {
        return stack.is(Items.ENCHANTED_BOOK)
                && stack.getOrDefault(DataComponents.STORED_ENCHANTMENTS, ItemEnchantments.EMPTY).isEmpty()
                && stack.getEnchantments().isEmpty();
    }
}
