package com.github.yuno779.philiatools.util;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * Runtime bridge to Litematica's "Entity Data Sync" state.
 *
 * <p>Design rule (user requirement): the ENTITY_DATA_SYNC toggle is 100% under
 * the user's manual control. PhiliaTools NEVER writes this toggle - not to
 * force it on, not to force it off, and not to "remember" a previous intent.
 *
 * <p>All this bridge does is make sure Litematica's internal, non-user-facing
 * failure flag ({@code hasInValidServux}) does not get stuck:
 * <ul>
 *   <li>On a server with no ServUX (or a protocol mismatch), Litematica sets
 *       this flag and its own tick guard stops sending packets. That is kept
 *       intact - no spamming an unresponsive server.</li>
 *   <li>When the player joins a server that really has ServUX, Litematica's
 *       handshake already clears the flag itself. As an extra safety net we
 *       clear a stale flag here so the user never has to click the toggle
 *       again. The toggle value itself is never touched.</li>
 * </ul>
 *
 * <p>Reflection is used so PhiliaTools loads fine without Litematica and does
 * not pin itself to one Litematica/Minecraft mapping.
 */
public final class LitematicaBridge
{
    private static final String CONFIGS_GENERIC = "fi.dy.masa.litematica.config.Configs$Generic";
    private static final String DATA_MANAGER = "fi.dy.masa.litematica.data.EntityDataManager";
    private static final String FIELD_SYNC = "ENTITY_DATA_SYNC";
    private static final String FIELD_HAS_INVALID_SERVUX = "hasInValidServux";

    private static Object syncConfig;
    private static Object dataManager;
    private static Method hasServuxServer;
    private static Field invalidServuxField;
    private static boolean unavailable;

    private LitematicaBridge()
    {
    }

    public static boolean isLitematicaLoaded()
    {
        try
        {
            Class.forName(CONFIGS_GENERIC);
            Class.forName(DATA_MANAGER);
            return true;
        }
        catch (Throwable t)
        {
            return false;
        }
    }

    private static boolean ensureInstalled()
    {
        if (unavailable)
        {
            return false;
        }

        if (dataManager != null && hasServuxServer != null)
        {
            return true;
        }

        try
        {
            Class<?> generic = Class.forName(CONFIGS_GENERIC);
            syncConfig = generic.getField(FIELD_SYNC).get(null);

            Class<?> managerClass = Class.forName(DATA_MANAGER);
            dataManager = managerClass.getMethod("getInstance").invoke(null);
            hasServuxServer = managerClass.getMethod("hasServuxServer");

            try
            {
                invalidServuxField = managerClass.getDeclaredField(FIELD_HAS_INVALID_SERVUX);
                invalidServuxField.setAccessible(true);
            }
            catch (Throwable ignored)
            {
                invalidServuxField = null;
            }
            return true;
        }
        catch (Throwable t)
        {
            unavailable = true;
            return false;
        }
    }

    private static boolean hasServux()
    {
        try
        {
            return Boolean.TRUE.equals(hasServuxServer.invoke(dataManager));
        }
        catch (Throwable t)
        {
            return false;
        }
    }

    /**
     * Clear Litematica's stale "invalid ServUX" flag after a real handshake,
     * so sync resumes without the user having to toggle anything. Never writes
     * the ENTITY_DATA_SYNC config value.
     */
    private static void clearInvalidServux()
    {
        if (invalidServuxField == null)
        {
            return;
        }
        try
        {
            if (Boolean.TRUE.equals(invalidServuxField.get(dataManager)))
            {
                invalidServuxField.setBoolean(dataManager, false);
            }
        }
        catch (Throwable ignored)
        {
            // ignore
        }
    }

    /** Called each client tick while the "投影同步修复" option is enabled. */
    public static void tick()
    {
        if (!ensureInstalled())
        {
            return;
        }

        // Only interacts with Litematica's internal ServUX state while a real
        // ServUX server is present. On other servers Litematica is left alone
        // and its own guard stops the packet spam.
        if (hasServux())
        {
            clearInvalidServux();
        }
    }

    public static boolean isSyncActive()
    {
        return ensureInstalled() && hasServux();
    }
}
