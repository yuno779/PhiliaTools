package com.github.yuno779.philiatools.gui;

import com.github.yuno779.philiatools.config.Configs;

import fi.dy.masa.malilib.gui.button.ButtonGeneric;
import fi.dy.masa.malilib.gui.widgets.WidgetListEntryBase;
import fi.dy.masa.malilib.render.GuiContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * One row in the block list: renders the block icon and name, with a button
 * to remove the block from the selection.
 */
public class WidgetWorldAssistBlockEntry extends WidgetListEntryBase<BlockState>
{
    private static final int ICON_SIZE = 18;
    private static final int ROW_HEIGHT = 22;

    private final BlockState state;
    private final String displayName;
    private final ItemStack iconStack;
    private final WidgetListWorldAssistBlocks listWidget;

    public WidgetWorldAssistBlockEntry(int x, int y, int width, int listIndex,
                                       BlockState state, WidgetListWorldAssistBlocks listWidget)
    {
        super(x, y, width, ROW_HEIGHT, state, listIndex);
        this.state = state;
        this.listWidget = listWidget;

        Block block = state.getBlock();
        this.iconStack = new ItemStack(block);
        this.displayName = block.getName().getString();

        int buttonX = x + width - 62;
        ButtonGeneric remove = new ButtonGeneric(buttonX, y + 1, -1, 20,
                fi.dy.masa.malilib.util.StringUtils.translate(
                        "philiatools.gui.button.world_assist.remove"));
//#if MC>=260400
//$$     this.addButton(remove, (btn, mouseButton) -> { this.removeEntry(); return true; });
//#else
        this.addButton(remove, (btn, mouseButton) -> this.removeEntry());
//#endif
    }

    private void removeEntry()
    {
        java.util.List<BlockState> states = new java.util.ArrayList<>(
                Configs.Features.WORLD_ASSIST_BLOCKS.getBlockStates());
        states.remove(this.state);
        Configs.Features.WORLD_ASSIST_BLOCKS.setBlockStates(states);
        Configs.Features.WORLD_ASSIST_BLOCKS.setModified();
        Configs.Features.WORLD_ASSIST_BLOCKS.markDirty();
        this.listWidget.refreshEntries();
    }

//#if MC>=260400
//$$    @Override
//$$    public void render(GuiContext context, boolean selected)
//$$    {
//$$        super.render(context, selected);
//#else
    @Override
    public void render(GuiContext context, int mouseX, int mouseY, boolean selected)
    {
        super.render(context, mouseX, mouseY, selected);
//#endif

        int iconX = this.getX() + 4;
        int iconY = this.getY() + 2;
        context.renderItem(this.iconStack, iconX, iconY);

        // drawString is relative to this widget's own origin.
        this.drawString(context, ICON_SIZE + 10, 6, 0xFFFFFF, this.displayName);
    }
}
