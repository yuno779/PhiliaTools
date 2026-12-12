package com.github.yuno779.philiatools.gui;

import com.github.yuno779.philiatools.config.Configs;

import fi.dy.masa.malilib.gui.GuiBase;
import fi.dy.masa.malilib.gui.GuiConfigsBase.ConfigOptionWrapper;
import fi.dy.masa.malilib.gui.button.ButtonGeneric;
import fi.dy.masa.malilib.gui.interfaces.IKeybindConfigGui;
import fi.dy.masa.malilib.gui.widgets.WidgetBase;
import fi.dy.masa.malilib.gui.widgets.WidgetConfigOption;
import fi.dy.masa.malilib.gui.widgets.WidgetListConfigOptionsBase;
import fi.dy.masa.malilib.util.GuiUtils;
import fi.dy.masa.malilib.util.StringUtils;

/**
 * Replace MaLiLib's default text-input widget for the block-list config with a
 * single button that opens {@link GuiWorldAssistBlocks}. The label stays the
 * standard one rendered by WidgetConfigOption; only the value control changes.
 */
public class WidgetWorldAssistBlocksRow extends WidgetConfigOption
{
    private final String buttonLabel;

    public WidgetWorldAssistBlocksRow(int x, int y, int width, int height, int labelWidth,
                                      int configWidth, ConfigOptionWrapper wrapper, int listIndex,
                                      IKeybindConfigGui host, WidgetListConfigOptionsBase<?, ?> parent)
    {
        super(x, y, width, height, labelWidth, configWidth, wrapper, listIndex, host, parent);

        this.buttonLabel = StringUtils.translate("philiatools.gui.button.world_assist.edit_blocks");

        // Remove the default block-id input button/reset button from MaLiLib.
        this.subWidgets.clear();
        this.textField = null;

        int buttonX = x + labelWidth + 10;
        ButtonGeneric button = new ButtonGeneric(buttonX, y, -1, 20, this.buttonLabel);
//#if MC>=260400
//$$     this.addButton(button, (btn, mouseButton) -> {
//$$         GuiBase.openGui(new GuiWorldAssistBlocks(GuiUtils.getCurrentScreen()));
//$$         return true;
//$$     });
//#else
        this.addButton(button, (btn, mouseButton) ->
                GuiBase.openGui(new GuiWorldAssistBlocks(GuiUtils.getCurrentScreen())));
//#endif
    }

    @Override
    public boolean wasConfigModified()
    {
        return false;
    }

    @Override
    public void applyNewValueToConfig()
    {
        // The list is edited in the dedicated GUI; nothing to apply from a field.
    }

//#if MC>=260400
//$$    @Override
//$$    public void render(fi.dy.masa.malilib.render.GuiContext context, boolean selected)
//$$    {
//$$        super.render(context, selected);
//#else
    @Override
    public void render(fi.dy.masa.malilib.render.GuiContext context,
                       int mouseX, int mouseY, boolean selected)
    {
        super.render(context, mouseX, mouseY, selected);
//#endif
    }
}
