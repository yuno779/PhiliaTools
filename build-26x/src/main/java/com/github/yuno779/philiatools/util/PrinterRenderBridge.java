/*
 * Code adapted from Render2DUtils.java of Litematica Printer
 * (Litematica-Printer-Hana), licensed under the GNU Affero General
 * Public License v3.0 (AGPL-3.0).
 * Original authors: aleksilassila, zhaixianyu, BlinkWhite, bunnyi116
 * Source: https://github.com/Yur1Ca/litematica-printer
 *
 * Modifications by PhiliaTools, 2026-12-06:
 *   - Re-implemented against Mojang-mapped Minecraft 1.21.11 API
 *     (GuiGraphics.fill / drawString / pose stack).
 *   - Bundled as an in-project utility; no runtime dependency on the printer mod.
 *
 * This program is free software: you can redistribute it and/or modify it
 * under the terms of the GNU Affero General Public License as published by
 * the Free Software Foundation, version 3.
 * See LICENSE in the project root for the full license text.
 */
package com.github.yuno779.philiatools.util;

import fi.dy.masa.malilib.render.GuiContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * 直接照搬 Litematica-Printer-Hana 的 Render2DUtils 渲染实现(AGPL-3.0):
 * 把 GuiGraphics 的 fill / drawString / 缩放 pose 操作封装成面板渲染原语。
 *
 * <p>这是项目自带的代码,编译期与运行期都不依赖打印机 Mod,
 * 也不需要检查打印机是否安装。布局与状态显示参考
 * Litematica-Printer-Hana(AGPL-3.0)。</p>
 */
public final class PrinterRenderBridge
{
    private static GuiGraphicsExtractor guiGraphics;

    private PrinterRenderBridge()
    {
    }

    /** 对应 Render2DUtils.initGuiGraphics(GuiGraphics)。 */
    public static void prepare(GuiContext context)
    {
        // MaLiLib 的 GuiContext 继承 GuiGraphics(class_332)。
        guiGraphics = (GuiGraphicsExtractor) (Object) context;
    }

    private static void ensureInitialized()
    {
        if (guiGraphics == null)
        {
            throw new IllegalStateException("GuiGraphics is null! Call prepare first.");
        }
    }

    /** 对应 Render2DUtils.fill(x1,y1,x2,y2,Color)，用 argb 代替 Color.getRGB()。 */
    public static void fill(int x1, int y1, int x2, int y2, int argb)
    {
        ensureInitialized();
        guiGraphics.fill(x1, y1, x2, y2, argb);
    }

    /** 对应 Render2DUtils.drawString(String,int,int,Color,boolean)。 */
    private static void drawString(String value, int x, int y, int argb, boolean shadow)
    {
        ensureInitialized();
        guiGraphics.text(Minecraft.getInstance().font, value, x, y, argb, shadow);
    }

    /** 对应 Render2DUtils.drawStringScaled(String,int,int,Color,boolean,float)。 */
    public static void text(String value, int x, int y, int argb, float scale)
    {
        ensureInitialized();

        if (Math.abs(scale - 1.0f) < 0.001f)
        {
            drawString(value, x, y, argb, true);
            return;
        }

        guiGraphics.pose().pushMatrix();
        guiGraphics.pose().translate((float) x, (float) y);
        guiGraphics.pose().scale(scale, scale);
        drawString(value, 0, 0, argb, true);
        guiGraphics.pose().popMatrix();
    }
}
