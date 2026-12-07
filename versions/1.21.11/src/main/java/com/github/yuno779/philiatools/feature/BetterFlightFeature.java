package com.github.yuno779.philiatools.feature;

import com.github.yuno779.philiatools.config.Configs;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.equipment.Equippable;
import net.minecraft.world.phys.Vec3;

/**
 * Better Flight: right-click a firework rocket while looking at AIR to take
 * off with the elytra in one action.
 *
 * <p>The takeoff uses the vanilla authority path rather than faking flight
 * purely client-side:
 * <ol>
 *   <li>Swap an unequipped elytra into the chest slot through the normal
 *       inventory protocol.</li>
 *   <li>Send {@code START_FALL_FLYING} so the SERVER enters the fall-flying
 *       state — this makes vanilla landing, fall damage and elytra retract
 *       behave exactly as usual.</li>
 *   <li>Set the flag locally as prediction, then leave the ground with a
 *       vanilla-sized jump. Starting fall-flying while still grounded makes
 *       vanilla cancel it on the next tick, which looks like an instant
 *       landing even though the firework was consumed.</li>
 *   <li>Let vanilla {@code FireworkRocketItem.use()} spawn the real rocket,
 *       which provides all thrust along the look vector.</li>
 * </ol>
 */
public final class BetterFlightFeature
{
    private BetterFlightFeature()
    {
    }

    public static boolean isFirework(ItemStack stack)
    {
        return !stack.isEmpty() && stack.getItem() == Items.FIREWORK_ROCKET;
    }

    /** @return true when the vanilla firework use should be allowed to continue. */
    public static boolean prepareTakeoff(LocalPlayer player, InteractionHand hand)
    {
        if (!Configs.Features.BETTER_FLIGHT.getBooleanValue())
        {
            return false;
        }

        if (player == null || player.isFallFlying())
        {
            return false;
        }

        ItemStack rocket = player.getItemInHand(hand);
        if (!isFirework(rocket))
        {
            return false;
        }

        // Swap an unequipped elytra into the chest slot before taking off.
        boolean elytraReady = isElytraEquipped(player);
        if (!elytraReady)
        {
            int slot = findSlot(player, stack -> stack.getItem() == Items.ELYTRA
                    && stack.getDamageValue() < stack.getMaxDamage() - 10);
            if (slot >= 0)
            {
                swapIntoChestSlot(player, slot);
                elytraReady = true;
            }
        }

        // Without an elytra the server would reject START_FALL_FLYING, leaving
        // client and server states out of sync. Leave the rocket to vanilla.
        if (!elytraReady)
        {
            return false;
        }

        // Server-authoritative fall-flying state.
        player.connection.send(new ServerboundPlayerCommandPacket(
                player, ServerboundPlayerCommandPacket.Action.START_FALL_FLYING));

        // Local prediction so vanilla use() spawns the real rocket that boosts.
        player.startFallFlying();

        // A ground-level launch is cancelled by the next tick's ground check.
        // Use the vanilla jump speed only to get airborne; the firework rocket
        // still supplies all forward thrust.
        if (player.onGround())
        {
            Vec3 motion = player.getDeltaMovement();
            player.setDeltaMovement(motion.x, Math.max(motion.y, 0.42D), motion.z);
        }

        return true;
    }

    private static boolean isElytraEquipped(LocalPlayer player)
    {
        ItemStack chest = player.getItemBySlot(EquipmentSlot.CHEST);
        return chest.getItem() == Items.ELYTRA;
    }

    private static boolean isChestArmor(ItemStack stack)
    {
        Equippable equippable = stack.get(DataComponents.EQUIPPABLE);
        return equippable != null && equippable.slot() == EquipmentSlot.CHEST
                && equippable.canBeEquippedBy(EntityType.PLAYER);
    }

    private static int findSlot(LocalPlayer player, java.util.function.Predicate<ItemStack> filter)
    {
        var items = player.getInventory().getNonEquipmentItems();

        for (int i = 0; i < items.size() && i < 36; i++)
        {
            ItemStack stack = items.get(i);
            if (!stack.isEmpty() && filter.test(stack))
            {
                return i < 9 ? i + 36 : i;
            }
        }

        return -1;
    }

    /** Vanilla shift-click-style slot swap, sent through the normal inventory protocol. */
    private static void swapIntoChestSlot(LocalPlayer player, int sourceSlot)
    {
        if (player.containerMenu != player.inventoryMenu)
        {
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        int targetSlot = 6; // player.inventoryMenu CHEST slot
        int button = 0;

        while (button == sourceSlot || button == targetSlot)
        {
            button++;
        }

        int containerId = player.containerMenu.containerId;
        mc.gameMode.handleInventoryMouseClick(containerId, sourceSlot, button,
                net.minecraft.world.inventory.ClickType.SWAP, player);
        mc.gameMode.handleInventoryMouseClick(containerId, targetSlot, button,
                net.minecraft.world.inventory.ClickType.SWAP, player);
        mc.gameMode.handleInventoryMouseClick(containerId, sourceSlot, button,
                net.minecraft.world.inventory.ClickType.SWAP, player);
    }
}
