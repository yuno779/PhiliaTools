package com.github.yuno779.philiatools.util;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

import net.fabricmc.loader.api.FabricLoader;

/**
 * 反射读取 Tweakeroo 的「永久疾跑」（TWEAK_PERMANENT_SPRINT）开关，仅用于
 * 御风而行水面表面行走时补设疾跑。
 *
 * <p>背景：Tweakeroo 的永久疾跑判定含 {@code !isInWater()}，御风而行时身体在水里，
 * 于是它拒绝自动疾跑；而原版双击 W 的疾跑路径已被我们的浅水注入放行。
 * 为避免全局改 isInWater()（会破坏御风自身和游泳等功能），改为在 aiStep 末尾
 * 仅当「Tweakeroo 永久疾跑开启 + 表面行走 + 有前进输入」时补一刀 setSprinting(true)。
 *
 * <p>Tweakeroo 的类一律反射访问：未安装时静默 no-op，换版本导致 API 变化时也不崩。
 */
public final class TweakerooSprintBridge
{
    private static final String TOGGLE_CLASS = "fi.dy.masa.tweakeroo.config.FeatureToggle";
    private static final String TOGGLE_FIELD = "TWEAK_PERMANENT_SPRINT";

    private static boolean resolved = false;
    private static Object permanentSprintToggle = null;
    private static Method getBooleanValue = null;

    private TweakerooSprintBridge()
    {
    }

    /** Tweakeroo 是否安装且「永久疾跑」开启；任何异常都按未开启处理。 */
    public static boolean isPermanentSprintEnabled()
    {
        if (!FabricLoader.getInstance().isModLoaded("tweakeroo"))
        {
            return false;
        }
        if (!resolved)
        {
            resolved = true;
            try
            {
                Class<?> toggleClass = Class.forName(TOGGLE_CLASS);
                Field field = toggleClass.getField(TOGGLE_FIELD);
                permanentSprintToggle = field.get(null);
                getBooleanValue = toggleClass.getMethod("getBooleanValue");
            }
            catch (Throwable ignored)
            {
                permanentSprintToggle = null;
                getBooleanValue = null;
            }
        }
        if (permanentSprintToggle == null || getBooleanValue == null)
        {
            return false;
        }
        try
        {
            Object result = getBooleanValue.invoke(permanentSprintToggle);
            return result instanceof Boolean && (Boolean) result;
        }
        catch (Throwable ignored)
        {
            return false;
        }
    }
}
