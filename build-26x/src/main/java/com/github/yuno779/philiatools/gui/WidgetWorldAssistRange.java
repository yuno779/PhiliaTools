package com.github.yuno779.philiatools.gui;

import com.github.yuno779.philiatools.config.Configs;
import com.github.yuno779.philiatools.util.LitematicaSelectionBridge;
import com.github.yuno779.philiatools.util.WorldAssistantRange;

import fi.dy.masa.malilib.gui.GuiConfigsBase.ConfigOptionWrapper;
import fi.dy.masa.malilib.gui.button.ButtonBase;
import fi.dy.masa.malilib.gui.button.ButtonGeneric;
import fi.dy.masa.malilib.gui.interfaces.IKeybindConfigGui;
import fi.dy.masa.malilib.gui.widgets.WidgetBase;
import fi.dy.masa.malilib.gui.widgets.WidgetConfigOption;
import fi.dy.masa.malilib.gui.widgets.WidgetListConfigOptionsBase;
import fi.dy.masa.malilib.util.InfoUtils;
import fi.dy.masa.malilib.gui.Message.MessageType;

/**
 * The range row with an inline "同步投影选区" button placed after the existing
 * controls on the same row. The button reads Litematica's current selection
 * corners and fills the coordinate field; it never writes to Litematica.
 */
public class WidgetWorldAssistRange extends WidgetConfigOption
{
    private final String syncLabel;

    public WidgetWorldAssistRange(int x, int y, int width, int height, int labelWidth,
                                  int configWidth, ConfigOptionWrapper wrapper, int listIndex,
                                  IKeybindConfigGui host, WidgetListConfigOptionsBase<?, ?> parent)
    {
        super(x, y, width, height, labelWidth, configWidth, wrapper, listIndex, host, parent);

        this.syncLabel = fi.dy.masa.malilib.util.StringUtils.translate(
                "philiatools.gui.button.world_assist.sync_selection");

        // Locate the rightmost control already added by WidgetConfigOption (the
        // config field and its auto-sized reset button), then place our button
        // just after it on the same row so the two never overlap.
        int rightEdge = x + labelWidth + 10 + configWidth;
        for (WidgetBase widget : this.subWidgets)
        {
            if (widget instanceof ButtonBase)
            {
                rightEdge = Math.max(rightEdge, widget.getX() + widget.getWidth());
            }
        }

        ButtonGeneric button = new ButtonGeneric(rightEdge + 6, y, -1, 20, this.syncLabel);
//#if MC>=260400
//$$     this.addButton(button, (btn, mouseButton) -> { this.syncFromSelection(); return true; });
//#else
        this.addButton(button, (btn, mouseButton) -> this.syncFromSelection());
//#endif
    }

    private void syncFromSelection()
    {
        LitematicaSelectionBridge.Corners corners = LitematicaSelectionBridge.readCurrentSelection();
        if (corners == null)
        {
            InfoUtils.showGuiOrInGameMessage(MessageType.WARNING,
                    "philiatools.gui.message.world_assist.no_selection");
            return;
        }

        String value = WorldAssistantRange.format(
                corners.x1, corners.y1, corners.z1,
                corners.x2, corners.y2, corners.z2);

        Configs.Features.WORLD_ASSIST_RANGE.setStringValue(value);

        if (this.textField != null)
        {
            this.textField.textField().setValue(value);
        }
        this.parent.markConfigsModified();

        InfoUtils.showGuiOrInGameMessage(MessageType.SUCCESS,
                "philiatools.gui.message.world_assist.synced");
    }
}
