package com.github.yuno779.philiatools.util;

import java.lang.reflect.Method;
import java.util.function.Consumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.level.block.Block;

/**
 * Opens LPCTools' visual block grid ({@code ChooseItemScreen}) so players can
 * pick a block by clicking its icon instead of typing a block id.
 *
 * <p>LPC is an optional dependency, so the class and method are resolved
 * reflectively. Only the callback's {@link Block} type is compiled directly;
 * Fabric Loom remaps it correctly at build time. If LPC is not installed the
 * caller is told via {@link #isAvailable()} and no class is loaded.
 */
public final class LpcBlockPicker
{
    private static final String CHOOSE_SCREEN = "lpctools.lpcfymasaapi.screen.ChooseItemScreen";

    private static volatile boolean resolved = false;
    private static volatile Method ofAllBlocks;

    private LpcBlockPicker()
    {
    }

    public static boolean isAvailable()
    {
        try
        {
            Class.forName(CHOOSE_SCREEN);
            return true;
        }
        catch (Throwable t)
        {
            return false;
        }
    }

    @SuppressWarnings("unchecked")
    public static void open(Consumer<Block> consumer)
    {
        resolve();
        if (ofAllBlocks == null)
        {
            return;
        }
        try
        {
            // ofAllBlocks(int columns, int rows, Consumer<Block>)
            Object screen = ofAllBlocks.invoke(null, 9, 6, consumer);
            if (screen instanceof Screen)
            {
                Minecraft.getInstance().setScreenAndShow((Screen) screen);
            }
        }
        catch (Throwable t)
        {
            // LPC version mismatch - silently no-op; the list stays unchanged.
        }
    }

    private static void resolve()
    {
        if (resolved)
        {
            return;
        }
        synchronized (LpcBlockPicker.class)
        {
            if (resolved)
            {
                return;
            }
            try
            {
                Class<?> cls = Class.forName(CHOOSE_SCREEN);
                ofAllBlocks = cls.getMethod("ofAllBlocks",
                        int.class, int.class, Consumer.class);
            }
            catch (Throwable t)
            {
                ofAllBlocks = null;
            }
            resolved = true;
        }
    }
}
