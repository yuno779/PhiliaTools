package com.github.yuno779.philiatools;

import fi.dy.masa.malilib.util.StringUtils;

public final class Reference
{
    public static final String MOD_ID = "philiatools";
    public static final String MOD_NAME = "PhiliaTools";
    public static final String MOD_VERSION = StringUtils.getModVersionString(MOD_ID);
    public static final String CONFIG_FILE = MOD_ID + ".json";

    // Masa 系通用规范：按配置分类使用独立前缀，malilib 0.27+ 会自动生成
    // <prefix>.name.<配置名> / <prefix>.comment.<配置名> 语言键。
    public static final String CONFIG_PREFIX_GENERIC = MOD_ID + ".config.generic";
    public static final String CONFIG_PREFIX_HOTKEY = MOD_ID + ".config.hotkey";

    private Reference()
    {
    }
}
