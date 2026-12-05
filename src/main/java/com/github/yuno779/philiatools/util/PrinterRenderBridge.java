package com.github.yuno779.philiatools.util;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;

import fi.dy.masa.malilib.render.GuiContext;

/**
 * 反射适配 Litematica-Printer-Hana 的 Render2DUtils,让 LPCTools 面板使用与
 * 打印机 HUD 完全相同的渲染原语(背景、缩放字体、配色)。编译期不链接任何
 * 打印机类,打印机缺失时全部调用静默失效。
 *
 * 布局与状态显示参考 Litematica-Printer-Hana(AGPL-3.0)。
 */
public final class PrinterRenderBridge
{
    private static final String UTILS_CLASS =
            "me.aleksilassila.litematica.printer.utils.render.Render2DUtils";

    private static boolean resolved;
    private static boolean available;
    private static Constructor<?> colorConstructor;
    private static Method initMethod;
    private static Method fillMethod;
    private static Method scaledTextMethod;

    private PrinterRenderBridge()
    {
    }

    public static boolean isAvailable()
    {
        resolve();
        return available;
    }

    private static void resolve()
    {
        if (resolved)
        {
            return;
        }
        resolved = true;

        try
        {
            Class<?> utils = Class.forName(UTILS_CLASS);
            Class<?> colorClass = Class.forName("java.awt.Color");
            colorConstructor = colorClass.getConstructor(
                    int.class, int.class, int.class, int.class);

            // GuiContext 继承 class_332(GuiGraphics),正是 initGuiGraphics 的参数类型。
            Class<?> guiGraphics = GuiContext.class.getSuperclass();
            initMethod = utils.getMethod("initGuiGraphics", guiGraphics);
            fillMethod = utils.getMethod("fill",
                    int.class, int.class, int.class, int.class, colorClass);
            scaledTextMethod = utils.getMethod("drawStringScaled",
                    String.class, int.class, int.class, colorClass,
                    boolean.class, float.class);
            available = true;
        }
        catch (Throwable ignored)
        {
            available = false;
        }
    }

    /** 每帧先绑定渲染上下文,与打印机 MixinGui 使用同一个 GuiGraphics。 */
    public static void prepare(GuiContext context)
    {
        if (!isAvailable())
        {
            return;
        }
        try
        {
            initMethod.invoke(null, context);
        }
        catch (Throwable ignored)
        {
        }
    }

    public static void fill(int x1, int y1, int x2, int y2, int argb)
    {
        if (!isAvailable())
        {
            return;
        }
        try
        {
            fillMethod.invoke(null, x1, y1, x2, y2, color(argb));
        }
        catch (Throwable ignored)
        {
        }
    }

    public static void text(String value, int x, int y, int argb, float scale)
    {
        if (!isAvailable())
        {
            return;
        }
        try
        {
            scaledTextMethod.invoke(null, value, x, y, color(argb), true, scale);
        }
        catch (Throwable ignored)
        {
        }
    }

    private static Object color(int argb) throws Exception
    {
        return colorConstructor.newInstance(
                (argb >>> 16) & 0xFF,
                (argb >>> 8) & 0xFF,
                argb & 0xFF,
                (argb >>> 24) & 0xFF);
    }
}
