package com.github.yuno779.philiatools.render;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.github.yuno779.philiatools.config.Configs;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.locale.Language;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.world.phys.Vec3;

/**
 * 屏幕边缘玩家指示器：把世界中的其他玩家投影到屏幕边缘的椭圆轨道上，
 * 显示皮肤头像（不规则像素轮廓 + 描边）、">" 字形箭头和距离。
 *
 * <p>绘制走 MaLiLib 的 game-overlay 回调（见 HudRenderer），只读取客户端
 * 玩家实体，不改任何游戏状态。头像纹理取自身份的 PlayerSkin，若尚未加载
 * 完成则暂时降级为默认皮肤，避免 blit 到不存在的纹理导致崩溃。</p>
 */
public final class PlayerPositionRenderer
{
    private static final java.util.function.Function<net.minecraft.resources.ResourceLocation, net.minecraft.client.renderer.RenderType> PIPELINE = net.minecraft.client.renderer.RenderType::guiTextured;

    // 轨道：距屏幕边缘的留白，椭圆半径按屏幕尺寸计算。
    // 留白要容得下头像 + 外侧箭头 + 下方距离文字；数值在「通用」页可调。

    // 头像：皮肤 8x8 的脸放大到 8x8，描边偏移 1 像素。
    private static final int FACE_SIZE = 8;
    private static final int OUTLINE = 1;
    private static final int OUTLINE_COLOR = 0xFF000000;

    // 皮肤纹理是 64x64：脸 (u=8,v=8)、帽层 (u=40,v=8)，各采样 8x8。
    private static final int SKIN_TEX_SIZE = 64;
    private static final int FACE_PIXELS = 8;

    // 箭头：直接用字体 ">" 字形（本身是干净的尖角），按玩家方向旋转，绿色。
    // 字形宽约 ARROW_GLYPH 像素，用于计算它和头像之间的间隙。
    private static final String ARROW_GLYPH = ">";
    private static final int ARROW_GLYPH_W = 7;
    private static final int ARROW_GAP = 2;
    private static final int ARROW_COLOR = 0xFF4CE04C;
    private static final int LABEL_GAP = 2;

    private PlayerPositionRenderer()
    {
    }

    private static String tr(String key, Object... args)
    {
        return String.format(Locale.ROOT, Language.getInstance().getOrDefault(key), args);
    }

    /** 单个待绘制的标记。 */
    private record Marker(AbstractClientPlayer player, double screenX, double screenY,
                          double nx, double ny, float distance)
    {
    }

    public static void render(GuiGraphics gui, Minecraft mc, LocalPlayer self, ClientLevel level)
    {
        if (!Configs.Features.SHOW_PLAYER_POSITIONS.getBooleanValue())
        {
            return;
        }

        int sw = gui.guiWidth();
        int sh = gui.guiHeight();
        int cx = sw / 2;
        int cy = sh / 2;

        // 轨道椭圆半径，至少留 1 像素防止 Math.min 归零。
        int edgeMargin = Configs.Features.SHOW_PLAYER_POSITIONS_EDGE_DISTANCE.getIntegerValue();
        double rx = Math.max(1.0, cx - edgeMargin - FACE_SIZE / 2.0 - ARROW_GLYPH_W);
        double ry = Math.max(1.0, cy - edgeMargin - FACE_SIZE / 2.0 - ARROW_GLYPH_W);

        float partial = 1.0F;
        Vec3 eye = self.getEyePosition(partial);
        float yawRad = (float) Math.toRadians(self.getYRot(partial));
        float pitchRad = (float) Math.toRadians(self.getXRot(partial));

        // 相机基向量：forward 是视线方向，right 是屏幕右，up 是屏幕上。
        double cyaw = Math.cos(yawRad);
        double syaw = Math.sin(yawRad);
        double cpitch = Math.cos(pitchRad);
        double spitch = Math.sin(pitchRad);

        double fx = -syaw * cpitch;
        double fy = -spitch;
        double fz = cyaw * cpitch;
        // 屏幕右 = forward × worldUp：面向 +Z(南) 时右手是 -X(西)，
        // 所以是 (-cosYaw, 0, -sinYaw)。此前写成正号，导致左右镜像。
        double rxv = -cyaw;
        double rzv = -syaw;
        // 屏幕上 = right × forward：此前整体取反，斜向方位会跟着偏。
        double ux = -syaw * spitch;
        double uy = cpitch;
        double uz = cyaw * spitch;

        List<Marker> markers = new ArrayList<>();
        // 遍历客户端已加载的全部玩家，不设硬编码距离上限——远距离只影响
        // 距离文字，方位仍能正确投影到屏幕边缘。
        for (AbstractClientPlayer target : level.players())
        {
            if (target == self || !target.isAlive())
            {
                continue;
            }

            Vec3 pos = target.getEyePosition(partial);
            double dx = pos.x - eye.x;
            double dy = pos.y - eye.y;
            double dz = pos.z - eye.z;
            double distSq = dx * dx + dy * dy + dz * dz;

            double forward = dx * fx + dy * fy + dz * fz;
            double right = dx * rxv + dz * rzv;
            double up = dx * ux + dy * uy + dz * uz;

            // 屏幕方位用玩家相对「当前视线」的透视投影方向，而不是水平方位角。
            // 这样前下方的玩家标记落在屏幕下方（提示低头），前上方落在上方，
            // 左右也对应屏幕左右——和拖动鼠标看到的方向一致。
            double halfFov = Math.toRadians(70.0) / 2.0;
            double tanHalf = Math.tan(halfFov);
            double aspect = (double) sw / Math.max(1, sh);

            double sx;
            double sy;
            double markNx;
            double markNy;
            if (forward > 0.0)
            {
                double ndcX = (right / forward) / (tanHalf * aspect);
                double ndcY = (up / forward) / tanHalf;
                // 屏幕内本体可见，不画标记以免遮挡。
                if (Math.abs(ndcX) <= 1.0 && Math.abs(ndcY) <= 1.0)
                {
                    continue;
                }
                // 投影方向归一化后映射到屏幕边缘椭圆。
                double len = Math.sqrt(ndcX * ndcX + ndcY * ndcY);
                double dirX = len > 0.0001 ? ndcX / len : 0.0;
                double dirY = len > 0.0001 ? ndcY / len : 1.0;
                sx = cx + dirX * rx;
                sy = cy - dirY * ry;
                markNx = dirX;
                markNy = -dirY;
            }
            else
            {
                // 背后目标统一显示在屏幕最底边（而不是两侧），
                // x 按水平方位沿底边展开，箭头指向下方提示转身。
                double backSin = Math.sin(Math.atan2(right, -forward));
                sx = cx + backSin * rx;
                sy = cy + ry;
                markNx = backSin;
                markNy = 1.0;
            }

            markers.add(new Marker(target, sx, sy, markNx, markNy, (float) Math.sqrt(distSq)));
        }

        for (Marker marker : markers)
        {
            drawMarker(gui, mc, marker);
        }
    }

    private static void drawMarker(GuiGraphics gui, Minecraft mc, Marker marker)
    {
        int ax = (int) Math.round(marker.screenX()) - FACE_SIZE / 2;
        int ay = (int) Math.round(marker.screenY()) - FACE_SIZE / 2;

        ResourceLocation skin = resolveSkin(mc, marker.player());
        drawOutlinedFace(gui, skin, ax, ay);

        // 箭头放在头像朝向屏幕中心的反方向（即指向玩家所在的外侧），
        // 与头像留出间隙，避免叠在一起糊成一团。
        double len = Math.sqrt(marker.nx() * marker.nx() + marker.ny() * marker.ny());
        double dirX = len > 0.0001 ? marker.nx() / len : 0.0;
        double dirY = len > 0.0001 ? marker.ny() / len : -1.0;
        float arrowRotation = (float) Math.atan2(dirY, dirX);
        int arrowX = (int) Math.round(marker.screenX()
                + dirX * (FACE_SIZE / 2.0 + ARROW_GAP + ARROW_GLYPH_W / 2.0));
        int arrowY = (int) Math.round(marker.screenY()
                + dirY * (FACE_SIZE / 2.0 + ARROW_GAP + ARROW_GLYPH_W / 2.0));
        drawArrow(gui, mc, arrowX, arrowY, arrowRotation);

        String distance = tr("philiatools.hud.player.distance", Math.round(marker.distance()));
        int labelY = ay + FACE_SIZE + LABEL_GAP;
        gui.drawCenteredString(mc.font, distance, ax + FACE_SIZE / 2, labelY, 0xFFFFFFFF);
    }

    /** 取玩家皮肤纹理；未注册时退回默认皮肤，绝不 blit 不存在的纹理。 */
    private static ResourceLocation resolveSkin(Minecraft mc, AbstractClientPlayer player)
    {
        PlayerSkin skin = player.getSkin();
        ResourceLocation path = skin != null ? skin.texture() : null;
        if (path != null && mc.getTextureManager().getTexture(path) != null)
        {
            return path;
        }
        return DefaultPlayerSkin.getDefaultTexture();
    }

    /**
     * 皮肤头部是 8x8 像素的不规则图形（脸 + 帽层），透明处直接透出背景。
     * 先向 8 个方向各偏移一份描边色，再画本体，得到跟随像素轮廓的黑边。
     *
     * <p>关键：必须用 13 参数的 blit，把「采样尺寸」明确设为 8x8。11 参数
     * 重载会把绘制尺寸当成采样尺寸，用 12x12 去采样会截到脸下面的身体，
     * 看起来像皮肤展开图。</p>
     */
    private static void drawOutlinedFace(GuiGraphics gui, ResourceLocation skin, int x, int y)
    {
        for (int ox = -OUTLINE; ox <= OUTLINE; ox++)
        {
            for (int oy = -OUTLINE; oy <= OUTLINE; oy++)
            {
                if (ox == 0 && oy == 0)
                {
                    continue;
                }
                drawFacePixels(gui, skin, x + ox, y + oy, OUTLINE_COLOR);
            }
        }
        drawFacePixels(gui, skin, x, y, 0xFFFFFFFF);
    }

    /** 64x64 皮肤：脸 (8,8)、帽层 (40,8)，各采样 8x8 放大到 FACE_SIZE。 */
    private static void drawFacePixels(GuiGraphics gui, ResourceLocation skin, int x, int y, int tint)
    {
        gui.blit(PIPELINE, skin, x, y, 8.0F, 8.0F,
                FACE_SIZE, FACE_SIZE, FACE_PIXELS, FACE_PIXELS,
                SKIN_TEX_SIZE, SKIN_TEX_SIZE, tint);
        gui.blit(PIPELINE, skin, x, y, 40.0F, 8.0F,
                FACE_SIZE, FACE_SIZE, FACE_PIXELS, FACE_PIXELS,
                SKIN_TEX_SIZE, SKIN_TEX_SIZE, tint);
    }

    /**
     * 箭头：直接用字体的 ">" 字形（MC 自带字形本身就是干净的尖角，边缘平滑），
     * 旋转到玩家方向即可。字形默认尖端朝 +x，正好对应「本地 +x 指向玩家」，
     * 所以 rotation 直接传方向角。y 方向偏置半个行高，让字形中心落在旋转原点。
     */
    private static void drawArrow(GuiGraphics gui, Minecraft mc, int x, int y, float rotation)
    {
        gui.pose().pushPose();
        try
        {
            gui.pose().translate(x, y, 0.0F);
            gui.pose().mulPose(new org.joml.Quaternionf().fromAxisAngleDeg(
                    new org.joml.Vector3f(0.0F, 0.0F, 1.0F), (float) Math.toDegrees(rotation)));
            gui.drawCenteredString(mc.font, ARROW_GLYPH, 0, -mc.font.lineHeight / 2, ARROW_COLOR);
        }
        finally
        {
            gui.pose().popPose();
        }
    }
}
