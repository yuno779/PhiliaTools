package com.github.yuno779.philiatools.util;

import com.github.yuno779.philiatools.config.Configs;

public final class ServerListRefresh
{
    private static boolean pending;

    private ServerListRefresh()
    {
    }

    public static void mark()
    {
        if (Configs.Features.SERVER_LIST_REFRESH.getBooleanValue())
        {
            pending = true;
        }
    }

    public static boolean consume()
    {
        if (!pending)
        {
            return false;
        }

        pending = false;
        return true;
    }
}
