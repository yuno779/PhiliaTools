package com.github.yuno779.philiatools;

import com.github.yuno779.philiatools.config.Callbacks;
import com.github.yuno779.philiatools.config.Configs;
import com.github.yuno779.philiatools.event.ClientTicks;
import com.github.yuno779.philiatools.event.InputHandler;
import com.github.yuno779.philiatools.gui.GuiConfigs;
import com.github.yuno779.philiatools.render.HudRenderer;
import com.github.yuno779.philiatools.render.WorldAssistantRenderer;
import fi.dy.masa.malilib.config.ConfigManager;
import fi.dy.masa.malilib.event.InputEventHandler;
import fi.dy.masa.malilib.event.RenderEventHandler;
import fi.dy.masa.malilib.event.TickHandler;
import fi.dy.masa.malilib.interfaces.IInitializationHandler;
import fi.dy.masa.malilib.registry.Registry;
import fi.dy.masa.malilib.util.data.ModInfo;

public class InitHandler implements IInitializationHandler
{
    @Override
    public void registerModHandlers()
    {
        ConfigManager.getInstance().registerConfigHandler(Reference.MOD_ID, Configs.INSTANCE);

        Registry.CONFIG_SCREEN.registerConfigScreenFactory(
                new ModInfo(Reference.MOD_ID, Reference.MOD_NAME, GuiConfigs::new));

        InputEventHandler.getKeybindManager().registerKeybindProvider(InputHandler.INSTANCE);
        RenderEventHandler.getInstance().registerGameOverlayRenderer(new HudRenderer());
        // 线框模式走 world-last（穿墙无深度）。方块模式改由 WorldAssistantFinalPassMixin
        // 注入主渲染透明几何之前触发：墙已写深度挡框、水未绘制不挡框，无额外开销。
        RenderEventHandler.getInstance().registerWorldLastRenderer(new WorldAssistantRenderer());
        TickHandler.getInstance().registerClientTickHandler(new ClientTicks());

        Callbacks.init();
    }
}
