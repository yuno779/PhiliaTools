package com.github.yuno779.philiatools.util;

import java.lang.reflect.Method;

import com.github.yuno779.philiatools.config.Configs;

/**
 * Shared guard used by the MiniHUD toggle mixins.
 *
 * <p>PhiliaTools never decides what a toggle should be. It only suppresses
 * MiniHUD's own forced "switch it off" calls while the seed-fix feature is on,
 * so the value the user set manually is kept as-is.
 */
public final class MiniHudToggleGuard
{
    private MiniHudToggleGuard()
    {
    }

    /**
     * Only meddle when the user has explicitly enabled the MiniHUD seed fix.
     * With all PhiliaTools features off, MiniHUD keeps its native behaviour.
     */
    public static boolean shouldBlockAutoDisable()
    {
        try
        {
            return Configs.Features.MINIHUD_SEED_FIX.getBooleanValue();
        }
        catch (Throwable t)
        {
            return false;
        }
    }

    /**
     * Reflectively forward a legitimate setBooleanValue call. Reflection keeps
     * this class independent of MiniHUD's own types at compile time.
     */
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
            // MiniHUD API changed - nothing we can safely do.
        }
    }
}
