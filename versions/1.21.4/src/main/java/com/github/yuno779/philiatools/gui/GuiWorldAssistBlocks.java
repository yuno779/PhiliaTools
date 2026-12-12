package com.github.yuno779.philiatools.gui;

import com.github.yuno779.philiatools.config.Configs;
import com.github.yuno779.philiatools.util.LpcBlockPicker;

import fi.dy.masa.malilib.gui.GuiBase;
import fi.dy.masa.malilib.gui.GuiListBase;
import fi.dy.masa.malilib.gui.button.ButtonGeneric;
import fi.dy.masa.malilib.util.StringUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * LPC-style block list editor. Shows the currently selected blocks as icons
 * with a remove button each, plus an "add block" button that opens LPCTools'
 * visual block grid for click-to-pick selection.
 */
public class GuiWorldAssistBlocks
        extends GuiListBase<BlockState, WidgetWorldAssistBlockEntry, WidgetListWorldAssistBlocks>
{
    private static final int DIALOG_WIDTH = 460;

    private int dialogLeft;
    private int dialogTop;
    private int dialogWidth;
    private int dialogHeight;

    public GuiWorldAssistBlocks(Screen parent)
    {
        super(0, 0);
        this.setParent(parent);
        this.setTitle(StringUtils.translate(
                "philiatools.gui.title.world_assist.blocks"));
        setWidthAndHeight();
        centerOnScreen();
        this.setListPosition(this.dialogLeft + 10, this.dialogTop + 46);
    }

    private void setWidthAndHeight()
    {
        this.dialogWidth = DIALOG_WIDTH;
        this.dialogHeight = Math.min(Minecraft.getInstance().getWindow().getGuiScaledHeight() - 80, 420);
        Screen parent = this.getParent();
        int screenW = parent != null ? parent.width
                : Minecraft.getInstance().getWindow().getGuiScaledWidth();
        int screenH = parent != null ? parent.height
                : Minecraft.getInstance().getWindow().getGuiScaledHeight();
        this.dialogLeft = (screenW - this.dialogWidth) / 2;
        this.dialogTop = (screenH - this.dialogHeight) / 2;
    }

    private void centerOnScreen()
    {
        // dialogLeft/dialogTop already computed in setWidthAndHeight().
    }

    @Override
    protected int getBrowserWidth()
    {
        return this.dialogWidth - 20;
    }

    @Override
    protected int getBrowserHeight()
    {
        return this.dialogHeight - 70;
    }

    @Override
    protected WidgetListWorldAssistBlocks createListWidget(int width, int height)
    {
        return new WidgetListWorldAssistBlocks(
                this.dialogLeft + 10, this.dialogTop + 46,
                getBrowserWidth(), getBrowserHeight());
    }

    @Override
    public void initGui()
    {
        super.initGui();

        int buttonY = this.dialogTop + 12;
        ButtonGeneric add = new ButtonGeneric(this.dialogLeft + 10, buttonY, -1, 20,
                StringUtils.translate("philiatools.gui.button.world_assist.add_block"));
        this.addButton(add, (btn, mouseButton) -> this.openPicker());

        int doneX = this.dialogLeft + this.dialogWidth - 70;
        ButtonGeneric done = new ButtonGeneric(doneX, buttonY, -1, 20,
                StringUtils.translate("philiatools.gui.button.world_assist.done"));
        this.addButton(done, (btn, mouseButton) -> this.closeGui(true));
    }

    private void openPicker()
    {
        if (!LpcBlockPicker.isAvailable())
        {
            fi.dy.masa.malilib.util.InfoUtils.showGuiOrInGameMessage(
                    fi.dy.masa.malilib.gui.Message.MessageType.WARNING,
                    "philiatools.gui.message.world_assist.lpc_missing");
            return;
        }

        LpcBlockPicker.open(block ->
        {
            if (block == null)
            {
                return;
            }
            BlockState state = block.defaultBlockState();
            java.util.List<BlockState> states = new java.util.ArrayList<>(
                    Configs.Features.WORLD_ASSIST_BLOCKS.getBlockStates());
            if (!states.contains(state))
            {
                states.add(state);
                Configs.Features.WORLD_ASSIST_BLOCKS.setBlockStates(states);
                Configs.Features.WORLD_ASSIST_BLOCKS.setModified();
                Configs.Features.WORLD_ASSIST_BLOCKS.markDirty();
            }
        });
    }

    @Override
    public void drawContents(net.minecraft.client.gui.GuiGraphics guiContext, int mouseX, int mouseY, float renderPartialTicks)
    {
        // Dialog background.
        guiContext.fill(this.dialogLeft, this.dialogTop,
                this.dialogLeft + this.dialogWidth, this.dialogTop + this.dialogHeight,
                0xE0101010);
        // Older MaLiLib has no GuiContext.renderOutline(); draw the border with fill.
        int right = this.dialogLeft + this.dialogWidth;
        int bottom = this.dialogTop + this.dialogHeight;
        int border = 0xFF707070;
        guiContext.fill(this.dialogLeft, this.dialogTop, right, this.dialogTop + 1, border);
        guiContext.fill(this.dialogLeft, bottom - 1, right, bottom, border);
        guiContext.fill(this.dialogLeft, this.dialogTop, this.dialogLeft + 1, bottom, border);
        guiContext.fill(right - 1, this.dialogTop, right, bottom, border);

        super.drawContents(guiContext, mouseX, mouseY, renderPartialTicks);
    }
}
