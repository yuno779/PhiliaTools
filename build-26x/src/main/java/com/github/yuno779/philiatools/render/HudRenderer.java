package com.github.yuno779.philiatools.render;

import java.util.Locale;

import java.util.ArrayList;
import java.util.List;

import com.github.yuno779.philiatools.config.Configs;
import com.github.yuno779.philiatools.util.EnabledFeaturesCollector;
import com.github.yuno779.philiatools.util.LpcHudBridge;
import com.github.yuno779.philiatools.util.PrinterRenderBridge;
import fi.dy.masa.malilib.interfaces.IRenderer;
import fi.dy.masa.malilib.render.GuiContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.effect.MobEffectUtil;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.arrow.ThrownTrident;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/** All HUD overlays are drawn through MaLiLib's game-overlay render hook. */
public class HudRenderer implements IRenderer
{
    @Override
    public void onExtractGuiOverlayPost(GuiContext context, float partialTicks,
                                         net.minecraft.util.profiling.ProfilerFiller profiler)
    {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        ClientLevel level = mc.level;

        if (player == null || level == null)
        {
            return;
        }

        int centerX = context.guiWidth() / 2;
        int centerY = context.guiHeight() / 2;

        if (Configs.Features.MINING_SPEED.getBooleanValue()
                && (Configs.Features.MINING_SPEED_ANY_GAME_MODE.getBooleanValue()
                    || player.gameMode() == GameType.SURVIVAL))
        {
            drawMiningSpeed(context, mc, player, level, centerX, centerY - 44);
        }

        if (Configs.Features.WATER_INFO.getBooleanValue() && player.isInWater())
        {
            drawWaterInfo(context, mc, player, level, 12, context.guiHeight() - 76);
        }

        if (Configs.Features.TRIDENT_INFO.getBooleanValue())
        {
            drawTridentInfo(context, mc, player, level, centerX, centerY + 24);
        }

        if (Configs.Features.LPC_TOOLS_GUI.getBooleanValue())
        {
            drawLpcToolsGui(context, mc, LpcHudBridge.getSnapshot());
        }

        if (Configs.Features.SHOW_ENABLED_FEATURES.getBooleanValue())
        {
            drawEnabledFeatures(context, mc);
        }
    }

    // ---- 显示已开启功能 -------------------------------------------------
    private static final int EF_PADDING = 5;
    private static final int EF_LINE_HEIGHT = 11;
    private static final int EF_BG = 0x6E000000;
    private static final int EF_REFRESH_TICKS = 20;

    private static List<EnabledFeaturesCollector.Entry> efEntries = new ArrayList<>();
    private static long efLastRefresh = -1;

    /**
     * Masa 全家桶「已开启功能」面板：列出所有已开启的布尔开关，按 mod 分组。
     * 反射收集较贵，按 tick 节流；开关关闭或切出世界时不刷新。
     */
    private static void drawEnabledFeatures(GuiContext context, Minecraft mc)
    {
        long tick = mc.level == null ? 0 : mc.level.getGameTime();
        if (efLastRefresh < 0 || tick - efLastRefresh >= EF_REFRESH_TICKS)
        {
            efEntries = EnabledFeaturesCollector.collect();
            efLastRefresh = tick;
        }

        PrinterRenderBridge.prepare(context);

        List<String> lines = new ArrayList<>();
        String currentMod = null;
        for (EnabledFeaturesCollector.Entry entry : efEntries)
        {
            if (!entry.modName().equals(currentMod))
            {
                currentMod = entry.modName();
                lines.add("== " + currentMod + " ==");
            }

            lines.add("  " + entry.name());
        }

        if (lines.isEmpty())
        {
            lines.add("无已开启的功能");
        }

        int width = 0;
        for (String line : lines)
        {
            width = Math.max(width, mc.font.width(line));
        }
        width += EF_PADDING * 2;
        int height = lines.size() * EF_LINE_HEIGHT + EF_PADDING * 2;

        // 固定在右上角，留出 6 像素边距。
        int x = Math.max(0, context.guiWidth() - width - 6);
        int y = 6;

        PrinterRenderBridge.fill(x, y, x + width, y + height, EF_BG);

        int textY = y + EF_PADDING;
        for (String line : lines)
        {
            int color = line.startsWith("==") ? 0xFFFFD27F : 0xFFFFFFFF;
            PrinterRenderBridge.text(line, x + EF_PADDING, textY, color, 1.0f);
            textY += EF_LINE_HEIGHT;
        }
    }

    // 打印机 HUD 的配色与排版常量(见 Render2D):背景 alpha 110、行高 12、内边距 6。
    private static final int LPC_HUD_PADDING = 6;
    private static final int LPC_HUD_LINE_HEIGHT = 12;
    private static final int LPC_HUD_BG = 0x6E000000;

    /**
     * LPCTools 状态面板:使用照搬自打印机 Render2DUtils 的渲染原语绘制,
     * 位置和大小由「通用」页的滑块控制。渲染代码已内置,
     * 不依赖投影打印机是否安装。
     */
    private static void drawLpcToolsGui(GuiContext context, Minecraft mc, LpcHudBridge.Snapshot state)
    {
        // 只在至少一个 LPC 工具开启时显示；没有开启任何 LPC 工具时整块面板隐藏。
        // 渲染实现已内置,不再依赖投影打印机是否安装。
        if (!state.available || !state.active)
        {
            return;
        }
        PrinterRenderBridge.prepare(context);

        float scale = (float) clamp(
                Configs.Features.LPC_GUI_SCALE.getIntegerValue() / 100.0, 0.5, 2.0);
        int x = Configs.Features.LPC_GUI_X.getIntegerValue();
        int y = Configs.Features.LPC_GUI_Y.getIntegerValue();

        String label = "LPCTOOLS";
        String line1 = String.format(Locale.ROOT, "工作：%s | 功能：%s",
                state.workText(), state.shortFunction);
        String line2 = String.format(Locale.ROOT, "调度：%s", state.schedulerText());
        String line3 = String.format(Locale.ROOT,
                "[%s] 放置 %.1f/s | 设置 %.0f/t 间隔0 | 扫描 %s | 状态 %s",
                state.shortFunction,
                0.0,
                state.speedPerTick,
                state.waitingForBox ? "运行" : "休眠",
                state.statusText());

        // 与打印机一致:每行一个颜色,背景铺满整块面板。
        List<String> lines = new ArrayList<>();
        List<Integer> colors = new ArrayList<>();
        lines.add(label);
        colors.add(0xFFFFD27F);
        lines.add(line1);
        colors.add(0xFFFFFFFF);
        lines.add(line2);
        colors.add(state.active ? 0xFFB4FFB4 : 0xFFFFCC66);
        lines.add(line3);
        colors.add(state.isWarning() ? 0xFFFF7070 : 0xFF78DCFF);

        int padding = Math.max(1, Math.round(LPC_HUD_PADDING * scale));
        int lineStep = Math.max(1, Math.round(LPC_HUD_LINE_HEIGHT * scale));
        int maxWidth = 0;
        for (String line : lines)
        {
            maxWidth = Math.max(maxWidth, mc.font.width(line));
        }
        int baseWidth = maxWidth + LPC_HUD_PADDING * 2;
        int baseHeight = lines.size() * LPC_HUD_LINE_HEIGHT + LPC_HUD_PADDING * 2;
        int drawWidth = Math.max(1, Math.round(baseWidth * scale));
        int drawHeight = Math.max(1, Math.round(baseHeight * scale));

        int drawX = Math.max(0, Math.min(x, context.guiWidth() - drawWidth));
        int drawY = Math.max(0, Math.min(y, context.guiHeight() - drawHeight));

        PrinterRenderBridge.fill(drawX, drawY, drawX + drawWidth, drawY + drawHeight, LPC_HUD_BG);

        int textX = drawX + padding;
        int lineY = drawY + padding;
        for (int i = 0; i < lines.size(); i++)
        {
            PrinterRenderBridge.text(lines.get(i), textX, lineY, colors.get(i), scale);
            lineY += lineStep;
        }
    }

    private static double clamp(double value, double min, double max)
    {
        return Math.max(min, Math.min(max, value));
    }

    private static void drawMiningSpeed(GuiContext context, Minecraft mc, LocalPlayer player,
                                        ClientLevel level, int centerX, int y)
    {
        boolean haste = player.hasEffect(MobEffects.HASTE);
        boolean fatigue = player.hasEffect(MobEffects.MINING_FATIGUE);
        boolean wet = player.isEyeInFluid(FluidTags.WATER);
        boolean floating = !player.onGround();

        if (!haste && !fatigue && !wet && !floating)
        {
            return;
        }

        if (mc.hitResult == null || mc.hitResult.getType() != HitResult.Type.BLOCK)
        {
            return;
        }

        BlockPos pos = ((BlockHitResult) mc.hitResult).getBlockPos();
        BlockState state = level.getBlockState(pos);

        if (state.isAir())
        {
            return;
        }

        float progress = state.getDestroyProgress(player, level, pos);
        float percent = relativeMiningPercent(player);
        float rawCurrent = progress * 20.0F;
        float rawPrevious = percent > 0 ? rawCurrent / (percent / 100.0F) : rawCurrent;

        // Survival can never break more than one block per game tick without an
        // auto-clicker. Cap the displayed rate instead of showing the raw
        // "instant break" number (which can be dozens of blocks per second).
        boolean capForSurvival = player.gameMode() == GameType.SURVIVAL;
        float maxRate = capForSurvival ? 20.0F : Float.MAX_VALUE;
        float currentBlocksPerSecond = Math.min(rawCurrent, maxRate);
        float previousBlocksPerSecond = Math.min(rawPrevious, maxRate);

        String line1 = String.format(Locale.ROOT, "挖掘速度 %.0f%%", percent);
        String line2 = percent > 0
                ? String.format(Locale.ROOT, "当前 %s / 之前 %s",
                        formatRate(currentBlocksPerSecond), formatRate(previousBlocksPerSecond))
                : String.format(Locale.ROOT, "当前 %s", formatRate(currentBlocksPerSecond));

        drawBox(context, mc, centerX, y, line1, line2);
    }

    private static String formatRate(float blocksPerSecond)
    {
        return Math.abs(blocksPerSecond - 20.0F) < 0.005F
                ? "20/s"
                : String.format(Locale.ROOT, "%.2f/s", blocksPerSecond);
    }

    /**
     * Speed relative to the same situation with no haste/fatigue/water/floating
     * penalty, i.e. "what percentage of the previous speed".
     */
    private static float relativeMiningPercent(LocalPlayer player)
    {
        float factor = 1.0F;

        if (MobEffectUtil.hasDigSpeed(player))
        {
            factor *= 1.0F + 0.2F * (MobEffectUtil.getDigSpeedAmplification(player) + 1);
        }

        if (player.hasEffect(MobEffects.MINING_FATIGUE))
        {
            int amplifier = player.getEffect(MobEffects.MINING_FATIGUE).getAmplifier();
            factor *= switch (amplifier)
            {
                case 0 -> 0.3F;
                case 1 -> 0.09F;
                case 2 -> 0.0027F;
                default -> 0.00081F;
            };
        }

        if (player.isEyeInFluid(FluidTags.WATER))
        {
            factor *= (float) player.getAttributeValue(Attributes.SUBMERGED_MINING_SPEED);
        }

        if (!player.onGround())
        {
            factor *= 0.2F;
        }

        return factor * 100.0F;
    }

    private static void drawBox(GuiContext context, Minecraft mc, int centerX, int y, String line1, String line2)
    {
        int width = Math.max(mc.font.width(line1), mc.font.width(line2)) + 12;
        int x = centerX - width / 2;
        context.fill(x, y, x + width, y + 27, 0x90000000);
        context.drawString(mc.font, line1, x + 6, y + 4, 0xFFFFFFFF);
        context.drawString(mc.font, line2, x + 6, y + 15, 0xFFFFA0A0);
    }

    private static void drawWaterInfo(GuiContext context, Minecraft mc, LocalPlayer player,
                                      ClientLevel level, int x, int y)
    {
        BlockPos below = null;
        BlockPos feet = player.blockPosition();

        for (int i = 0; i < 64; i++)
        {
            BlockPos pos = feet.below(i + 1);
            BlockState state = level.getBlockState(pos);

            if (!state.isAir() && !state.getFluidState().isSource())
            {
                below = pos;
                break;
            }
        }

        String blockName = below == null ? "未找到池底" : level.getBlockState(below).getBlock().getName().getString();
        float distance = below == null ? -1 : (float) (player.getY() - (below.getY() + 1));
        String line1 = String.format(Locale.ROOT, "脚下方块: %s  距离: %.1f 格", blockName, Math.max(0, distance));

        int respiration = enchantmentLevel(player.getItemBySlot(EquipmentSlot.HEAD), Enchantments.RESPIRATION);
        float maxAir = (300.0F + respiration * 300.0F) / 20.0F;
        String air = player.hasEffect(MobEffects.WATER_BREATHING)
                ? "∞"
                : String.format(Locale.ROOT, "%.1f / %.1f 秒", player.getAirSupply() / 20.0F, maxAir);
        String line2 = "氧气: " + air;

        int width = Math.max(mc.font.width(line1), mc.font.width(line2)) + 12;
        context.fill(x, y, x + width, y + 27, 0x90000000);
        context.drawString(mc.font, line1, x + 6, y + 4, 0xFFFFFFFF);
        context.drawString(mc.font, line2, x + 6, y + 15, 0xFFA0D0FF);
    }

    private static void drawTridentInfo(GuiContext context, Minecraft mc, LocalPlayer player,
                                        ClientLevel level, int centerX, int y)
    {
        if (player.isUsingItem() && player.getUseItem().getItem() instanceof TridentItem)
        {
            ItemStack useItem = player.getUseItem();
            // Vanilla uses a 72000-tick use duration and throws once
            // (72000 - remaining) reaches THROW_THRESHOLD_TIME. The old code compared
            // the raw remaining ticks against the threshold, so the bar stayed empty.
            int duration = useItem.getUseDuration(player);
            int elapsed = Math.max(0, duration - player.getUseItemRemainingTicks());
            int threshold = TridentItem.THROW_THRESHOLD_TIME;
            float progress = threshold > 0 ? Math.min(1.0F, elapsed / (float) threshold) : 0.0F;

            int barWidth = 80;
            int x = centerX - barWidth / 2;
            context.fill(x, y, x + barWidth, y + 6, 0x90000000);
            context.fill(x, y, x + (int) (barWidth * progress), y + 6, 0xFF70D0FF);
            String label = String.format(Locale.ROOT, "三叉戟蓄力 %d%%", (int) (progress * 100));
            context.drawCenteredString(mc.font, label, centerX, y - 11, 0xFFFFFFFF);
            y += 12;
        }

        Entity returnTarget = null;

        for (Entity entity : level.entitiesForRendering())
        {
            if (entity instanceof ThrownTrident trident
                    && trident.getOwner() == player
                    && trident.clientSideReturnTridentTickCount > 0)
            {
                returnTarget = trident;
                break;
            }
        }

        if (returnTarget != null)
        {
            String text = String.format(Locale.ROOT, "忠诚三叉戟返回: %.1f 格", returnTarget.distanceTo(player));
            int width = mc.font.width(text) + 12;
            context.fill(centerX - width / 2, y, centerX + width / 2, y + 14, 0x90000000);
            context.drawCenteredString(mc.font, text, centerX, y + 2, 0xFFA0FFB0);
        }
    }

    private static int enchantmentLevel(ItemStack stack, ResourceKey<Enchantment> key)
    {
        if (stack.isEmpty())
        {
            return 0;
        }

        for (var entry : stack.getEnchantments().entrySet())
        {
            if (entry.getKey().unwrapKey().filter(key::equals).isPresent())
            {
                return entry.getIntValue();
            }
        }

        return 0;
    }
}
