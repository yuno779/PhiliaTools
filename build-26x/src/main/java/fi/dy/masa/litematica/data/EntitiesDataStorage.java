package fi.dy.masa.litematica.data;

import java.lang.reflect.Method;

import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;

import com.github.yuno779.philiatools.config.Configs;

/**
 * Compatibility bridge for TechnicalUtilities' schematic verification.
 *
 * <p>TechnicalUtilities 0.6.x was compiled against an older Litematica that
 * exposed its entity-data store as {@code fi.dy.masa.litematica.data.EntitiesDataStorage}.
 * Newer Litematica (0.26.11 and up) renamed that class to {@code EntityDataManager}
 * while keeping the same API. TU hard-codes references to the old name inside the
 * bytecode of its verifier mixin, so on newer Litematica the call throws
 * {@code NoClassDefFoundError} in {@code SchematicVerifier.clearData()}. That error is
 * swallowed by the GUI event handler, which makes the "Start verification" button
 * look like it does nothing at all.
 *
 * <p>This class only takes effect when the "Fix TechnicalUtilities schematic
 * verification" option is enabled. In that state it restores the old class name
 * and forwards every method that TU actually calls to the real {@code EntityDataManager},
 * so Servux / backup entity-data queries, chunk completion tracking and resets all
 * run exactly as TU intended — no logic is bypassed or stubbed out.
 *
 * <p>While the option is disabled, every entry point throws the very same
 * {@code NoClassDefFoundError} an unmodified client would get with this class absent.
 * That keeps the default behaviour identical to not having PhiliaTools installed at
 * all: the option changes nothing until the user explicitly turns it on.
 *
 * <p>All lookups are done reflectively so PhiliaTools keeps no hard compile-time
 * dependency on Litematica and stays safe when Litematica (or TU) is absent — in
 * that case this class is never referenced and never loaded.
 */
public final class EntitiesDataStorage
{
    private static final String EDM_CLASS = "fi.dy.masa.litematica.data.EntityDataManager";
    private static final String OLD_CLASS_NAME = "fi/dy/masa/litematica/data/EntitiesDataStorage";
    private static final EntitiesDataStorage INSTANCE = new EntitiesDataStorage();

    private volatile boolean resolved;
    private Object manager;
    private Method reset;
    private Method hasServuxServer;
    private Method getIfReceivedBackupPackets;
    private Method getWorld;
    private Method hasCompletedChunk;
    private Method hasPendingChunk;
    private Method requestServuxBulkEntityData;
    private Method requestBackupBulkEntityData;

    public static EntitiesDataStorage getInstance()
    {
        // Disabled: reproduce the original missing-class failure exactly, so the
        // default state is indistinguishable from not having this bridge at all.
        ensureEnabled();
        return INSTANCE;
    }

    /** Only delegate once the fix has been explicitly enabled by the user. */
    private static boolean isEnabled()
    {
        try
        {
            return Configs.Features.VERIFY_COMPAT.getBooleanValue();
        }
        catch (Throwable ignored)
        {
            return false;
        }
    }

    private static void ensureEnabled()
    {
        if (!isEnabled())
        {
            throw new NoClassDefFoundError(OLD_CLASS_NAME);
        }
    }

    private synchronized void resolve()
    {
        if (this.resolved)
        {
            return;
        }
        try
        {
            Class<?> clazz = Class.forName(EDM_CLASS);
            this.manager = clazz.getMethod("getInstance").invoke(null);
            this.reset = clazz.getMethod("reset", boolean.class);
            this.hasServuxServer = clazz.getMethod("hasServuxServer");
            this.getIfReceivedBackupPackets = clazz.getMethod("getIfReceivedBackupPackets");
            // Newer Litematica renamed getWorld() to getBestWorld(); accept either.
            try
            {
                this.getWorld = clazz.getMethod("getBestWorld");
            }
            catch (NoSuchMethodException ignored)
            {
                this.getWorld = clazz.getMethod("getWorld");
            }
            this.hasCompletedChunk = clazz.getMethod("hasCompletedChunk", ChunkPos.class);
            this.hasPendingChunk = clazz.getMethod("hasPendingChunk", ChunkPos.class);
            this.requestServuxBulkEntityData =
                    clazz.getMethod("requestServuxBulkEntityData", ChunkPos.class, int.class, int.class);
            this.requestBackupBulkEntityData =
                    clazz.getMethod("requestBackupBulkEntityData", ChunkPos.class, int.class, int.class);
        }
        catch (Throwable ignored)
        {
            // EntityDataManager unavailable — leave methods null.
            // This class is only ever reached from TU, which itself requires Litematica.
        }
        this.resolved = true;
    }

    public void reset(boolean resetTimings)
    {
        ensureEnabled();
        this.resolve();
        if (this.reset != null)
        {
            try
            {
                this.reset.invoke(this.manager, resetTimings);
            }
            catch (Throwable ignored)
            {
            }
        }
    }

    public boolean hasServuxServer()
    {
        ensureEnabled();
        this.resolve();
        if (this.hasServuxServer != null)
        {
            try
            {
                return (Boolean) this.hasServuxServer.invoke(this.manager);
            }
            catch (Throwable ignored)
            {
            }
        }
        return false;
    }

    public boolean getIfReceivedBackupPackets()
    {
        ensureEnabled();
        this.resolve();
        if (this.getIfReceivedBackupPackets != null)
        {
            try
            {
                return (Boolean) this.getIfReceivedBackupPackets.invoke(this.manager);
            }
            catch (Throwable ignored)
            {
            }
        }
        return false;
    }

    public Level getWorld()
    {
        ensureEnabled();
        this.resolve();
        if (this.getWorld != null)
        {
            try
            {
                return (Level) this.getWorld.invoke(this.manager);
            }
            catch (Throwable ignored)
            {
            }
        }
        return null;
    }

    public boolean hasCompletedChunk(ChunkPos pos)
    {
        ensureEnabled();
        this.resolve();
        if (this.hasCompletedChunk != null)
        {
            try
            {
                return (Boolean) this.hasCompletedChunk.invoke(this.manager, pos);
            }
            catch (Throwable ignored)
            {
            }
        }
        return false;
    }

    public boolean hasPendingChunk(ChunkPos pos)
    {
        ensureEnabled();
        this.resolve();
        if (this.hasPendingChunk != null)
        {
            try
            {
                return (Boolean) this.hasPendingChunk.invoke(this.manager, pos);
            }
            catch (Throwable ignored)
            {
            }
        }
        return false;
    }

    public void requestServuxBulkEntityData(ChunkPos pos, int minY, int maxY)
    {
        ensureEnabled();
        this.resolve();
        if (this.requestServuxBulkEntityData != null)
        {
            try
            {
                this.requestServuxBulkEntityData.invoke(this.manager, pos, minY, maxY);
            }
            catch (Throwable ignored)
            {
            }
        }
    }

    public void requestBackupBulkEntityData(ChunkPos pos, int minY, int maxY)
    {
        ensureEnabled();
        this.resolve();
        if (this.requestBackupBulkEntityData != null)
        {
            try
            {
                this.requestBackupBulkEntityData.invoke(this.manager, pos, minY, maxY);
            }
            catch (Throwable ignored)
            {
            }
        }
    }
}
