package com.github.yuno779.philiatools.util;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * Read-only bridge that locates the Litematica Printer HUD panel.
 *
 * <p>The LPCTools overlay is anchored just below that panel, so moving the
 * printer HUD in its own settings moves this overlay as well. Missing printer
 * or an incompatible API simply falls back to the printer's default position.</p>
 */
public final class PrinterHudBridge
{
    private static final String RENDER_2D = "me.aleksilassila.litematica.printer.render.Render2D";
    private static final String CORE_CONFIG = "me.aleksilassila.litematica.printer.config.Configs$Core";

    private PrinterHudBridge()
    {
    }

    /** Returns {x, y} for the top-left corner of the overlay. */
    public static int[] getAnchor(int guiWidth, int guiHeight)
    {
        int[] fallback = getConfiguredPosition();

        try
        {
            Class<?> render2d = Class.forName(RENDER_2D);
            Object instance = render2d.getField("INSTANCE").get(null);
            Method getBounds = render2d.getMethod("getHudBounds", float.class, float.class);
            Object bounds = getBounds.invoke(instance, (float) guiWidth, (float) guiHeight);

            if (bounds == null)
            {
                return fallback;
            }

            int x = number(bounds, "x");
            int y = number(bounds, "y");
            int height = number(bounds, "height");
            return new int[] { x, y + height + 6 };
        }
        catch (Throwable ignored)
        {
            return fallback;
        }
    }

    private static int[] getConfiguredPosition()
    {
        try
        {
            Class<?> core = Class.forName(CORE_CONFIG);
            int x = configInt(core, "RENDER_HUD_X", 10);
            int y = configInt(core, "RENDER_HUD_Y", 10);
            return new int[] { x, y };
        }
        catch (Throwable ignored)
        {
            return new int[] { 10, 10 };
        }
    }

    private static int configInt(Class<?> owner, String fieldName, int defaultValue)
    {
        try
        {
            Field field = owner.getField(fieldName);
            Object option = field.get(null);
            Object value = option.getClass().getMethod("getIntegerValue").invoke(option);
            return value instanceof Integer number ? number : defaultValue;
        }
        catch (Throwable ignored)
        {
            return defaultValue;
        }
    }

    private static int number(Object record, String accessor)
    {
        try
        {
            Object value = record.getClass().getMethod(accessor).invoke(record);
            return value instanceof Number number ? number.intValue() : 0;
        }
        catch (Throwable ignored)
        {
            return 0;
        }
    }
}
