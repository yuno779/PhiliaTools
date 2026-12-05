package com.github.yuno779.philiatools.feature;

import com.github.yuno779.philiatools.config.Configs;
import com.github.yuno779.philiatools.config.Hotkeys;
import fi.dy.masa.malilib.gui.Message;
import fi.dy.masa.malilib.util.InfoUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.equipment.Equippable;

/**
 * One shared hotkey:
 *   water -> toggle swimming
 *   lava  -> swap chestplate / elytra and open or close the elytra
 */
public final class MovementFeature
{
    private static boolean swimmingActive;
    private static int forcedJumpTicks;

    private MovementFeature()
    {
    }

    public static boolean isSwimmingActive()
    {
        return swimmingActive;
    }

    /** Called once per client input tick from the KeyboardInput mixin. */
    public static boolean consumeForcedJump()
    {
        if (forcedJumpTicks > 0)
        {
            forcedJumpTicks--;
            return true;
        }

        return false;
    }

    public static void toggle()
    {
        // Requirement: without a bound hotkey this feature must do nothing.
        if (!Hotkeys.MOVE_MODE.getKeybind().isValid() || Hotkeys.MOVE_MODE.getKeybind().getKeys().isEmpty())
        {
            return;
        }

        if (!Configs.Features.MOVE_MODE.getBooleanValue())
        {
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;

        if (player == null)
        {
            return;
        }

        if (player.isInWater())
        {
            swimmingActive = !swimmingActive;
            player.setSwimming(swimmingActive);
            player.setSprinting(swimmingActive);
            forcedJumpTicks = 0;
            InfoUtils.showGuiOrInGameMessage(Message.MessageType.INFO, swimmingActive ? "已开启游泳" : "已取消游泳");
        }
        else if (player.isInLava())
        {
            toggleElytra(player);
        }
        else
        {
            InfoUtils.showGuiOrInGameMessage(Message.MessageType.WARNING, "该热键仅在水中或岩浆中生效。");
        }
    }

    public static void tick()
    {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;

        if (player == null || !Configs.Features.MOVE_MODE.getBooleanValue())
        {
            swimmingActive = false;
            return;
        }

        if (swimmingActive && (!player.isInWater() || player.getAbilities().flying))
        {
            swimmingActive = false;
            player.setSwimming(false);
            return;
        }

        if (swimmingActive)
        {
            // Keep the client-side prediction and the sprint input in sync.
            player.setSwimming(true);
            player.setSprinting(true);
        }
    }

    private static void toggleElytra(LocalPlayer player)
    {
        ItemStack chest = player.getItemBySlot(EquipmentSlot.CHEST);

        if (chest.getItem() == Items.ELYTRA)
        {
            int slot = findSlot(player, stack -> isChestArmor(stack) && stack.getItem() != Items.ELYTRA);

            if (slot < 0)
            {
                InfoUtils.showGuiOrInGameMessage(Message.MessageType.WARNING, "背包里没有可替换的胸甲。");
                return;
            }

            swapIntoChestSlot(player, slot);
            player.stopFallFlying();
            forcedJumpTicks = 0;
            InfoUtils.showGuiOrInGameMessage(Message.MessageType.INFO, "已收起鞘翅并换回胸甲");
        }
        else
        {
            int slot = findSlot(player, stack -> stack.getItem() == Items.ELYTRA
                    && stack.getDamageValue() < stack.getMaxDamage() - 10);

            if (slot < 0)
            {
                InfoUtils.showGuiOrInGameMessage(Message.MessageType.WARNING, "背包里没有可用的鞘翅。");
                return;
            }

            swapIntoChestSlot(player, slot);
            player.startFallFlying();
            forcedJumpTicks = 20;
            InfoUtils.showGuiOrInGameMessage(Message.MessageType.INFO, "已穿上鞘翅并展开");
        }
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
                // Inventory menu slots: 9..35 = main inventory, 36..44 = hotbar.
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
        mc.gameMode.handleInventoryMouseClick(containerId, sourceSlot, button, ClickType.SWAP, player);
        mc.gameMode.handleInventoryMouseClick(containerId, targetSlot, button, ClickType.SWAP, player);
        mc.gameMode.handleInventoryMouseClick(containerId, sourceSlot, button, ClickType.SWAP, player);
    }
}
