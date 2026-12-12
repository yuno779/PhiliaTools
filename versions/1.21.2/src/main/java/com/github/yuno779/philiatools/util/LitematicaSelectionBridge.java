package com.github.yuno779.philiatools.util;

import java.lang.reflect.Method;

import net.minecraft.core.BlockPos;

/**
 * Read-only bridge to Litematica's current area selection.
 *
 * <p>Used by the "同步投影选区" button: it reads the two corners of the
 * currently selected sub-region and writes them into the range field. The mod
 * never modifies Litematica's selection - it only reads it. Reflection keeps
 * PhiliaTools loadable when Litematica is not installed.
 *
 * <p>Only Litematica's own classes are accessed reflectively (soft dependency).
 * Minecraft types such as {@link BlockPos} are compiled against directly so
 * that Fabric Loom remaps them correctly - resolving their names via
 * {@code Class.forName("net.minecraft.core.BlockPos")} would break at runtime,
 * because the mapping is not applied to string literals.
 */
public final class LitematicaSelectionBridge
{
    private static final String DATA_MANAGER = "fi.dy.masa.litematica.data.DataManager";
    private static final String SELECTION_MANAGER = "fi.dy.masa.litematica.selection.SelectionManager";
    private static final String AREA_SELECTION = "fi.dy.masa.litematica.selection.AreaSelection";
    private static final String BOX = "fi.dy.masa.litematica.selection.Box";

    private static volatile boolean resolved = false;
    private static volatile Method getSelectionManager;
    private static volatile Method getCurrentSelection;
    private static volatile Method getSelectedBox;
    private static volatile Method getBoxes;
    private static volatile Method getPos1;
    private static volatile Method getPos2;

    private LitematicaSelectionBridge()
    {
    }

    /** Result of a read: the two opposite corners of the active sub-region. */
    public static final class Corners
    {
        public final int x1;
        public final int y1;
        public final int z1;
        public final int x2;
        public final int y2;
        public final int z2;

        Corners(int x1, int y1, int z1, int x2, int y2, int z2)
        {
            this.x1 = x1;
            this.y1 = y1;
            this.z1 = z1;
            this.x2 = x2;
            this.y2 = y2;
            this.z2 = z2;
        }
    }

    public static boolean isLitematicaLoaded()
    {
        try
        {
            Class.forName(DATA_MANAGER);
            return true;
        }
        catch (Throwable t)
        {
            return false;
        }
    }

    private static void resolve()
    {
        if (resolved)
        {
            return;
        }
        synchronized (LitematicaSelectionBridge.class)
        {
            if (resolved)
            {
                return;
            }
            try
            {
                Class<?> managerClass = Class.forName(SELECTION_MANAGER);
                Class<?> dataManager = Class.forName(DATA_MANAGER);

                getSelectionManager = dataManager.getMethod("getSelectionManager");
                getCurrentSelection = managerClass.getMethod("getCurrentSelection");

                Class<?> areaSelection = Class.forName(AREA_SELECTION);
                getSelectedBox = findMethod(areaSelection, "getSelectedSubRegionBox");
                getBoxes = findMethod(areaSelection, "getAllSubRegionBoxes");

                Class<?> box = Class.forName(BOX);
                getPos1 = box.getMethod("getPos1");
                getPos2 = box.getMethod("getPos2");
            }
            catch (Throwable t)
            {
                getSelectionManager = null;
            }
            resolved = true;
        }
    }

    /**
     * @return the two corners of the selected sub-region, or {@code null} when
     *         Litematica is absent, has no active selection, or the API changed.
     */
    public static Corners readCurrentSelection()
    {
        resolve();
        if (getSelectionManager == null)
        {
            return null;
        }

        try
        {
            Object dataManagerSingleton = getSelectionManager.invoke(null);
            if (dataManagerSingleton == null)
            {
                return null;
            }
            Object selection = getCurrentSelection.invoke(dataManagerSingleton);
            if (selection == null)
            {
                return null;
            }

            Object box = null;
            if (getSelectedBox != null)
            {
                box = getSelectedBox.invoke(selection);
            }
            if (box == null && getBoxes != null)
            {
                Object boxes = getBoxes.invoke(selection);
                if (boxes instanceof Iterable<?> iterable)
                {
                    for (Object candidate : iterable)
                    {
                        if (candidate != null)
                        {
                            box = candidate;
                            break;
                        }
                    }
                }
            }
            if (box == null)
            {
                return null;
            }

            Object p1 = getPos1.invoke(box);
            Object p2 = getPos2.invoke(box);
            if (!(p1 instanceof BlockPos) || !(p2 instanceof BlockPos))
            {
                return null;
            }

            BlockPos pos1 = (BlockPos) p1;
            BlockPos pos2 = (BlockPos) p2;
            return new Corners(
                    pos1.getX(), pos1.getY(), pos1.getZ(),
                    pos2.getX(), pos2.getY(), pos2.getZ());
        }
        catch (Throwable t)
        {
            return null;
        }
    }

    private static Method findMethod(Class<?> cls, String name)
    {
        try
        {
            return cls.getMethod(name);
        }
        catch (Throwable t)
        {
            return null;
        }
    }
}
