package com.github.yuno779.philiatools.util;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.concurrent.CompletableFuture;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;

import com.github.yuno779.philiatools.PhiliaTools;
import com.github.yuno779.philiatools.config.Configs;
import fi.dy.masa.malilib.gui.Message.MessageType;
import fi.dy.masa.malilib.util.FileUtils;
import fi.dy.masa.malilib.util.InfoUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;

/**
 * Handles the client-side /dlsk command.
 *
 * <p>The skin URL is read from the target player's GameProfile "textures"
 * property, which is exactly the texture the server told the client to display.
 * This also works for offline/cracked skin servers that push their own skin
 * URLs through that property, where NameMC has no data at all.
 */
public final class SkinDownloadFeature
{
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss");

    private SkinDownloadFeature()
    {
    }

    /**
     * @return true when the command was consumed and must not be sent to the server.
     */
    public static boolean handleCommand(String rawCommand)
    {
        if (!Configs.Features.SKIN_DOWNLOAD.getBooleanValue())
        {
            return false;
        }

        String cmd = rawCommand.trim();

        if (cmd.startsWith("/"))
        {
            cmd = cmd.substring(1);
        }

        if (!cmd.regionMatches(true, 0, "dlsk", 0, 4))
        {
            return false;
        }

        String rest = cmd.substring(4).trim();

        if (rest.isEmpty())
        {
            InfoUtils.showGuiOrInGameMessage(MessageType.WARNING, "philiatools.msg.dlsk.usage");
            return true;
        }

        downloadSkin(rest.split("\\s+")[0]);
        return true;
    }

    private static void downloadSkin(String name)
    {
        Minecraft mc = Minecraft.getInstance();
        ClientPacketListener connection = mc.getConnection();

        if (connection == null)
        {
            InfoUtils.showGuiOrInGameMessage(MessageType.ERROR, "philiatools.msg.dlsk.noServer");
            return;
        }

        PlayerInfo info = connection.getPlayerInfoIgnoreCase(name);

        if (info == null)
        {
            InfoUtils.showGuiOrInGameMessage(MessageType.ERROR, "philiatools.msg.dlsk.notFound", name);
            return;
        }

        GameProfile profile = info.getProfile();
        String url = findSkinUrl(profile);
        String data = findSkinData(profile);

        if (url == null && data == null)
        {
            InfoUtils.showGuiOrInGameMessage(MessageType.WARNING, "philiatools.msg.dlsk.defaultSkin", name);
            return;
        }

        final String skinUrl = url;
        final String skinData = data;

        CompletableFuture.runAsync(() ->
        {
            try
            {
                Path dir = FileUtils.getMinecraftDirectoryAsPath().resolve("screenshots");
                Files.createDirectories(dir);

                String safe = name.replaceAll("[^A-Za-z0-9_.-]", "_");
                Path out = dir.resolve("skin_" + safe + "_" + TIME_FMT.format(LocalDateTime.now()) + ".png");

                if (skinData != null)
                {
                    Files.write(out, Base64.getDecoder().decode(skinData));
                }
                else
                {
                    HttpURLConnection conn = (HttpURLConnection) new URL(skinUrl).openConnection();
                    conn.setRequestProperty("User-Agent", "Mozilla/5.0 (PhiliaTools)");
                    conn.setConnectTimeout(10000);
                    conn.setReadTimeout(10000);

                    try (InputStream in = conn.getInputStream())
                    {
                        Files.copy(in, out, StandardCopyOption.REPLACE_EXISTING);
                    }
                }

                Path saved = out;
                mc.execute(() -> InfoUtils.showGuiOrInGameMessage(
                        MessageType.SUCCESS, "philiatools.msg.dlsk.saved", saved.toString()));
            }
            catch (Exception e)
            {
                PhiliaTools.LOGGER.error("Failed to download skin for player '{}'", name, e);
                mc.execute(() -> InfoUtils.showGuiOrInGameMessage(
                        MessageType.ERROR, "philiatools.msg.dlsk.failed", name));
            }
        });
    }

    private static String findSkinUrl(GameProfile profile)
    {
        JsonObject skin = parseSkinObject(profile);

        if (skin == null)
        {
            return null;
        }

        JsonElement url = skin.get("url");
        return url != null && url.isJsonPrimitive() && !url.getAsString().isEmpty() ? url.getAsString() : null;
    }

    private static String findSkinData(GameProfile profile)
    {
        JsonObject skin = parseSkinObject(profile);

        if (skin == null)
        {
            return null;
        }

        JsonElement data = skin.get("data");
        return data != null && data.isJsonPrimitive() && !data.getAsString().isEmpty() ? data.getAsString() : null;
    }

    private static JsonObject parseSkinObject(GameProfile profile)
    {
        for (Property property : profile.properties().get("textures"))
        {
            try
            {
                String json = new String(Base64.getDecoder().decode(property.value()), StandardCharsets.UTF_8);
                JsonObject root = JsonParser.parseString(json).getAsJsonObject();
                JsonObject textures = root.getAsJsonObject("textures");

                if (textures != null)
                {
                    JsonObject skin = textures.getAsJsonObject("SKIN");

                    if (skin != null)
                    {
                        return skin;
                    }
                }
            }
            catch (Exception ignored)
            {
                // Ignore malformed / unrelated textures properties
            }
        }

        return null;
    }
}
