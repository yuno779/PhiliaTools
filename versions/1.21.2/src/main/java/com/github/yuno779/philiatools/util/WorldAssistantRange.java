package com.github.yuno779.philiatools.util;

/**
 * Parsed representation of the range box used by the 世吞运维助手 feature.
 *
 * <p>The range is stored as a single string "x1,y1,z1;x2,y2,z2" so that the
 * two opposite corners can be edited on one row in the config GUI. The two
 * corners are normalised into min/max here, so callers never have to care
 * about the order in which the player typed them.
 */
public final class WorldAssistantRange
{
    public final int minX;
    public final int minY;
    public final int minZ;
    public final int maxX;
    public final int maxY;
    public final int maxZ;

    /** True when the string described a usable (non-degenerate) box. */
    public final boolean valid;

    private WorldAssistantRange(int x1, int y1, int z1, int x2, int y2, int z2, boolean valid)
    {
        this.minX = Math.min(x1, x2);
        this.minY = Math.min(y1, y2);
        this.minZ = Math.min(z1, z2);
        this.maxX = Math.max(x1, x2);
        this.maxY = Math.max(y1, y2);
        this.maxZ = Math.max(z1, z2);
        this.valid = valid;
    }

    /**
     * Parse "x1,y1,z1;x2,y2,z2". Whitespace is tolerated. Any malformed input
     * returns an invalid box so the renderer simply draws nothing.
     */
    public static WorldAssistantRange parse(String text)
    {
        if (text == null)
        {
            return invalid();
        }

        String[] halves = text.split(";", -1);
        if (halves.length != 2)
        {
            return invalid();
        }

        int[] a = parseCorner(halves[0]);
        int[] b = parseCorner(halves[1]);
        if (a == null || b == null)
        {
            return invalid();
        }

        boolean valid = !(a[0] == b[0] && a[1] == b[1] && a[2] == b[2]);
        return new WorldAssistantRange(a[0], a[1], a[2], b[0], b[1], b[2], valid);
    }

    private static int[] parseCorner(String corner)
    {
        if (corner == null)
        {
            return null;
        }
        String[] parts = corner.split(",", -1);
        if (parts.length != 3)
        {
            return null;
        }
        try
        {
            return new int[] {
                    Integer.parseInt(parts[0].trim()),
                    Integer.parseInt(parts[1].trim()),
                    Integer.parseInt(parts[2].trim())
            };
        }
        catch (NumberFormatException e)
        {
            return null;
        }
    }

    private static WorldAssistantRange invalid()
    {
        return new WorldAssistantRange(0, 0, 0, 0, 0, 0, false);
    }

    /** Format two corners back into the persisted representation. */
    public static String format(int x1, int y1, int z1, int x2, int y2, int z2)
    {
        return x1 + "," + y1 + "," + z1 + ";" + x2 + "," + y2 + "," + z2;
    }

    public boolean contains(int x, int y, int z)
    {
        return x >= minX && x <= maxX && y >= minY && y <= maxY && z >= minZ && z <= maxZ;
    }
}
