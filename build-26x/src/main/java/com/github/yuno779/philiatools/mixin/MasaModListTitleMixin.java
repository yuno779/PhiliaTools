package com.github.yuno779.philiatools.mixin;

import java.util.List;

import com.github.yuno779.philiatools.config.Configs;
import com.github.yuno779.philiatools.util.MasaModListCollector;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.TitleScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Title-screen overlay listing the loaded masa-suite mods and their authors,
 * mirroring Meteor Client's "Mods by ..." corner list.
 *
 * Enabled by default; the toggle lives in the Features page. Rendering is
 * read-only and has no gameplay effect.
 */
@Mixin(TitleScreen.class)
public abstract class MasaModListTitleMixin
{
    private static final int[] ROW_COLORS = {
            0xFF9BD0FF, 0xFFFF9B9B, 0xFFFFD27F, 0xFF9BFFB0,
            0xFFD3A0FF, 0xFF7FE3E3, 0xFFFFA8D0
    };
    private static final int LINE_HEIGHT = 12;
    private static final int RIGHT_MARGIN = 8;
    private static final int AUTHOR_COLOR = 0xFFFFFFFF;

    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void philiaTools$renderMasaModList(GuiGraphicsExtractor graphics, int mouseX, int mouseY,
                                               float partialTicks, CallbackInfo ci)
    {
        if (!Configs.Features.MASA_MOD_LIST.getBooleanValue())
        {
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        List<MasaModListCollector.ModEntry> mods = MasaModListCollector.collect();
        if (mods.isEmpty())
        {
            return;
        }

        int screenWidth = mc.getWindow().getGuiScaledWidth();
        int y = 4;

        for (int i = 0; i < mods.size(); i++)
        {
            MasaModListCollector.ModEntry mod = mods.get(i);
            String name = mod.name();
            String author = " by " + mod.authors();
            int color = ROW_COLORS[i % ROW_COLORS.length];
            int nameWidth = mc.font.width(name);
            int width = nameWidth + mc.font.width(author);
            int x = Math.max(0, screenWidth - width - RIGHT_MARGIN);

            // Subtle dark backdrop so the text stays readable over any panorama.
            graphics.fill(x - 2, y - 1, screenWidth - 2, y + LINE_HEIGHT - 1, 0x50000000);
            graphics.text(mc.font, name, x, y, color, true);
            graphics.text(mc.font, author, x + nameWidth, y, AUTHOR_COLOR, true);
            y += LINE_HEIGHT;
        }
    }
}
