package com.github.yuno779.philiatools.util;

import java.lang.reflect.Method;

import com.github.yuno779.philiatools.config.Configs;

/**
 * Guard for the Litematica toggle mixin. Mirrors {@link MiniHudToggleGuard}:
 * never forces a toggle, only suppresses Litematica's own forced-off call
 * while the "投影同步修复" feature is enabled. With all features off the game
 * behaves exactly like vanilla Litematica.
 */
public final class LitematicaToggleGuard
{
    private LitematicaToggleGuard()
    {
    }

    public static boolean shouldBlockAutoDisable()
    {
        try
        {
            return Configs.Features.LITEMATICA_SYNC_FIX.getBooleanValue();
        }
        catch (Throwable t)
        {
            return false;
        }
    }

    public static void setBooleanValue(Object toggle, boolean value)
    {
        if (toggle == null)
        {
            return;
        }
        try
        {
            Method method = toggle.getClass().getMethod("setBooleanValue", boolean.class);
            method.invoke(toggle, value);
        }
        catch (Throwable ignored)
        {
            // Litematica API changed - nothing we can safely do.
        }
    }
}
