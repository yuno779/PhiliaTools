package com.github.yuno779.philiatools.render;

import java.util.Locale;

import java.util.ArrayList;
import java.util.List;

import com.github.yuno779.philiatools.config.Configs;
import com.github.yuno779.philiatools.util.EnabledFeaturesCollector;
import com.github.yuno779.philiatools.util.LpcHudBridge;
import com.github.yuno779.philiatools.util.PrinterRenderBridge;
import fi.dy.masa.malilib.interfaces.IRenderer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.locale.Language;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.effect.MobEffectUtil;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.ThrownTrident;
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
    /** 取当前语言的原文后自行格式化，保留 %s / %.1f 等占位符。 */
    private static String tr(String key, Object... args)
    {
        return String.format(Locale.ROOT, Language.getInstance().getOrDefault(key), args);
    }

    @Override
    public void onRenderGameOverlayPost(GuiGraphics context)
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
                    || net.minecraft.client.Minecraft.getInstance().gameMode.getPlayerMode() == GameType.SURVIVAL))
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

        PlayerPositionRenderer.render(context, mc, player, level);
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
    private static void drawEnabledFeatures(GuiGraphics context, Minecraft mc)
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
            lines.add(tr("philiatools.hud.noEnabledFeatures"));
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
    private static void drawLpcToolsGui(GuiGraphics context, Minecraft mc, LpcHudBridge.Snapshot state)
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
        String line1 = tr("philiatools.hud.lpc.workFunction",
                state.workText(), state.shortFunction);
        String line2 = tr("philiatools.hud.lpc.scheduler", state.schedulerText());
        String line3 = tr("philiatools.hud.lpc.line3",
                state.shortFunction,
                0.0,
                state.speedPerTick,
                state.waitingForBox
                        ? tr("philiatools.hud.lpc.running")
                        : tr("philiatools.hud.lpc.sleeping"),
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

    private static void drawMiningSpeed(GuiGraphics context, Minecraft mc, LocalPlayer player,
                                        ClientLevel level, int centerX, int y)
    {
        boolean haste = player.hasEffect(MobEffects.DIG_SPEED);
        boolean fatigue = player.hasEffect(MobEffects.DIG_SLOWDOWN);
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
        // 反推「之前速度」时 percent 极小会把数值放大到 Float.MAX_VALUE 量级，
        // 因此只在 percent 合理时才计算，否则直接用当前速度。
        float rawPrevious = percent >= 1.0F ? rawCurrent / (percent / 100.0F) : rawCurrent;

        // 挖掘速度最快 20/s（每 tick 至多一个方块），所有游戏模式一律封顶，
        // 避免创造/旁观或瞬间破坏时显示天文数字。
        final float maxRate = 20.0F;
        float currentBlocksPerSecond = clampRate(rawCurrent, maxRate);
        float previousBlocksPerSecond = clampRate(rawPrevious, maxRate);

        String line1 = tr("philiatools.hud.mining.speed", percent);
        String line2 = percent > 0
                ? tr("philiatools.hud.mining.currentPrevious",
                        formatRate(currentBlocksPerSecond), formatRate(previousBlocksPerSecond))
                : tr("philiatools.hud.mining.current", formatRate(currentBlocksPerSecond));

        drawBox(context, mc, centerX, y, line1, line2);
    }

    /** 把挖掘速率限制在 [0, max]，并过滤 NaN / Infinity。 */
    private static float clampRate(float value, float max)
    {
        if (Float.isNaN(value) || value <= 0.0F)
        {
            return 0.0F;
        }
        return Math.min(value, max);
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

        if (player.hasEffect(MobEffects.DIG_SLOWDOWN))
        {
            int amplifier = player.getEffect(MobEffects.DIG_SLOWDOWN).getAmplifier();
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

    private static void drawBox(GuiGraphics context, Minecraft mc, int centerX, int y, String line1, String line2)
    {
        int width = Math.max(mc.font.width(line1), mc.font.width(line2)) + 12;
        int x = centerX - width / 2;
        context.fill(x, y, x + width, y + 27, 0x90000000);
        context.drawString(mc.font, line1, x + 6, y + 4, 0xFFFFFFFF);
        context.drawString(mc.font, line2, x + 6, y + 15, 0xFFFFA0A0);
    }

    private static void drawWaterInfo(GuiGraphics context, Minecraft mc, LocalPlayer player,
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

        String blockName = below == null
                ? tr("philiatools.hud.water.noFloor")
                : level.getBlockState(below).getBlock().getName().getString();
        float distance = below == null ? -1 : (float) (player.getY() - (below.getY() + 1));
        String line1 = tr("philiatools.hud.water.line1", blockName, Math.max(0, distance));

        int respiration = enchantmentLevel(player.getItemBySlot(EquipmentSlot.HEAD), Enchantments.RESPIRATION);
        float maxAir = (300.0F + respiration * 300.0F) / 20.0F;
        String air = player.hasEffect(MobEffects.WATER_BREATHING)
                ? "∞"
                : tr("philiatools.hud.water.seconds", player.getAirSupply() / 20.0F, maxAir);
        String line2 = tr("philiatools.hud.water.oxygen", air);

        int width = Math.max(mc.font.width(line1), mc.font.width(line2)) + 12;
        context.fill(x, y, x + width, y + 27, 0x90000000);
        context.drawString(mc.font, line1, x + 6, y + 4, 0xFFFFFFFF);
        context.drawString(mc.font, line2, x + 6, y + 15, 0xFFA0D0FF);
    }

    private static void drawTridentInfo(GuiGraphics context, Minecraft mc, LocalPlayer player,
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
            String label = tr("philiatools.hud.trident.charge", (int) (progress * 100));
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
            String text = tr("philiatools.hud.trident.return", returnTarget.distanceTo(player));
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
