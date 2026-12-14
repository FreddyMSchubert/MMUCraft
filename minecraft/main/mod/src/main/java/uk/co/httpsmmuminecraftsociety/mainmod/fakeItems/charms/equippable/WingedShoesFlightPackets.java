package uk.co.httpsmmuminecraftsociety.mainmod.fakeItems.charms.equippable;

import com.mojang.datafixers.util.Pair;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.network.protocol.game.ClientboundSetEquipmentPacket;
import net.minecraft.network.protocol.game.ClientboundSetPlayerInventoryPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Unit;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

import java.util.ArrayList;

public final class WingedShoesFlightPackets {
    private static final int CHEST_INVENTORY_SLOT = Inventory.INVENTORY_SIZE + EquipmentSlot.CHEST.getIndex();
    private static final int CHEST_MENU_SLOT = InventoryMenu.ARMOR_SLOT_END - EquipmentSlot.CHEST.getIndex() - 1;
    private static final String SUPPRESSED_GLIDER = "mainmod:winged_shoes_suppressed_glider";

    private WingedShoesFlightPackets() {}

    static void refreshChestSlot(ServerPlayer player) {
        if (player.connection != null) {
            player.connection.send(player.getInventory().createInventoryUpdatePacket(CHEST_INVENTORY_SLOT));
        }
    }

    public static Packet<? super ClientGamePacketListener> forWearer(
            ServerPlayer player, Packet<? super ClientGamePacketListener> packet) {
        if (packet instanceof ClientboundSetPlayerInventoryPacket inventory && inventory.slot() == CHEST_INVENTORY_SLOT) {
            ItemStack view = chestView(player, inventory.contents());
            return view == inventory.contents() ? packet : new ClientboundSetPlayerInventoryPacket(inventory.slot(), view);
        }
        if (packet instanceof ClientboundContainerSetSlotPacket slot
                && slot.getContainerId() == InventoryMenu.CONTAINER_ID && slot.getSlot() == CHEST_MENU_SLOT) {
            ItemStack view = chestView(player, slot.getItem());
            return view == slot.getItem() ? packet
                    : new ClientboundContainerSetSlotPacket(slot.getContainerId(), slot.getStateId(), slot.getSlot(), view);
        }
        if (packet instanceof ClientboundContainerSetContentPacket content
                && content.containerId() == InventoryMenu.CONTAINER_ID && content.items().size() > CHEST_MENU_SLOT) {
            ItemStack chest = content.items().get(CHEST_MENU_SLOT);
            ItemStack view = chestView(player, chest);
            if (view == chest) return packet;
            var items = new ArrayList<>(content.items());
            items.set(CHEST_MENU_SLOT, view);
            return new ClientboundContainerSetContentPacket(content.containerId(), content.stateId(), items, content.carriedItem());
        }
        if (packet instanceof ClientboundSetEquipmentPacket equipment && equipment.getEntity() == player.getId()) {
            var slots = equipment.getSlots();
            for (int i = 0; i < slots.size(); i++) {
                var entry = slots.get(i);
                if (entry.getFirst() != EquipmentSlot.CHEST) continue;
                ItemStack view = chestView(player, entry.getSecond());
                if (view == entry.getSecond()) return packet;
                var updated = new ArrayList<>(slots);
                updated.set(i, Pair.of(EquipmentSlot.CHEST, view));
                return new ClientboundSetEquipmentPacket(equipment.getEntity(), updated);
            }
        }
        if (packet instanceof ClientboundBundlePacket bundle) {
            var packets = new ArrayList<Packet<? super ClientGamePacketListener>>();
            boolean changed = false;
            for (var child : bundle.subPackets()) {
                var view = forWearer(player, child);
                packets.add(view);
                changed |= view != child;
            }
            if (changed) return new ClientboundBundlePacket(packets);
        }
        return packet;
    }

    private static ItemStack chestView(ServerPlayer player, ItemStack chest) {
        if (!WingedShoesCharm.isFlightGear(chest) || !WingedShoesCharm.usesTapHold(player)) return chest;
        return withoutGlider(chest);
    }

    static ItemStack withoutGlider(ItemStack chest) {
        // Keep the model and other equipment data. The server still uses the real chest item for flight.
        ItemStack copy = chest.copy();
        copy.remove(DataComponents.GLIDER);
        CustomData.update(DataComponents.CUSTOM_DATA, copy, tag -> tag.putBoolean(SUPPRESSED_GLIDER, true));
        return copy;
    }

    public static ItemStack restoreCreativeStack(ItemStack stack) {
        // Creative mode sends full item copies back when moving or dropping equipment.
        var data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) return stack;
        var tag = data.copyTag();
        if (!tag.getBooleanOr(SUPPRESSED_GLIDER, false)) return stack;
        tag.remove(SUPPRESSED_GLIDER);
        ItemStack copy = stack.copy();
        CustomData.set(DataComponents.CUSTOM_DATA, copy, tag);
        copy.set(DataComponents.GLIDER, Unit.INSTANCE);
        return copy;
    }
}
