package com.github.yuno779.philiatools.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.github.yuno779.philiatools.util.LpcQuickShulkerBridge;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.world.item.ItemStack;

/**
 * 只观察服务端下发的容器包,用来确认快捷盒 SWAP 是否真正落地。
 * 参考 Litematica-Printer-Hana 的 MixinClientPacketListener:
 * 本地预测不算证据,必须是服务端回复的槽/内容才算数。
 */
@Mixin(ClientPacketListener.class)
public class LpcContainerPacketMixin
{
    @Inject(method = "handleContainerSetSlot", at = @At("TAIL"))
    private void philiaTools$onContainerSetSlot(ClientboundContainerSetSlotPacket packet, CallbackInfo ci)
    {
        if ((Object) this != Minecraft.getInstance().getConnection())
        {
            return;
        }
        LpcQuickShulkerBridge.onContainerSlot(packet.getContainerId(), packet.getSlot(), packet.getItem());
    }

    @Inject(method = "handleContainerContent", at = @At("TAIL"))
    private void philiaTools$onContainerContent(ClientboundContainerSetContentPacket packet, CallbackInfo ci)
    {
        if ((Object) this != Minecraft.getInstance().getConnection())
        {
            return;
        }
        java.util.List<ItemStack> items = packet.getItems();
        LpcQuickShulkerBridge.onContainerContent(packet.getContainerId(), items);
    }
}
