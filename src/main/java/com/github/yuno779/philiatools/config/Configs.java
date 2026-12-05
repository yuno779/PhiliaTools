package com.github.yuno779.philiatools.config;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import com.google.common.collect.ImmutableList;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import com.github.yuno779.philiatools.Reference;
import com.github.yuno779.philiatools.PhiliaTools;
import fi.dy.masa.malilib.config.ConfigUtils;
import fi.dy.masa.malilib.config.IConfigBase;
import fi.dy.masa.malilib.config.IConfigHandler;
import fi.dy.masa.malilib.config.options.ConfigBoolean;
import fi.dy.masa.malilib.util.FileUtils;

public class Configs implements IConfigHandler
{
    public static final Configs INSTANCE = new Configs();

    public static final class Features
    {
        public static final ConfigBoolean FLIGHT = bool("flightEnabled", true);
        public static final ConfigBoolean MINING_SPEED = bool("miningSpeedEnabled", true);
        public static final ConfigBoolean PATH_PLACE = bool("pathPlaceEnabled", false);
        public static final ConfigBoolean PATH_PLACE_PREDICT = bool("pathPlacePredict", true);
        public static final ConfigBoolean MOVE_MODE = bool("moveModeEnabled", true);
        public static final ConfigBoolean WATER_INFO = bool("waterInfoEnabled", true);
        public static final ConfigBoolean TRIDENT_INFO = bool("tridentInfoEnabled", true);
        public static final ConfigBoolean SERVER_LIST_REFRESH = bool("serverListRefreshEnabled", true);

        public static final List<ConfigBoolean> OPTIONS = ImmutableList.of(
                FLIGHT, MINING_SPEED, PATH_PLACE, PATH_PLACE_PREDICT,
                MOVE_MODE, WATER_INFO, TRIDENT_INFO, SERVER_LIST_REFRESH);

        private Features()
        {
        }
    }

    public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.<IConfigBase>builder()
            .addAll(Features.OPTIONS)
            .addAll(Hotkeys.HOTKEY_LIST)
            .build();

    private static ConfigBoolean bool(String name, boolean defaultValue)
    {
        return new ConfigBoolean(name, defaultValue).apply(Reference.CONFIG_PREFIX);
    }

    @Override
    public void load()
    {
        Path configFile = FileUtils.getConfigDirectoryAsPath().resolve(Reference.CONFIG_FILE);

        if (!Files.exists(configFile) || !Files.isRegularFile(configFile))
        {
            return;
        }

        try (Reader reader = Files.newBufferedReader(configFile))
        {
            JsonElement element = JsonParser.parseReader(reader);

            if (element != null && element.isJsonObject())
            {
                JsonObject root = element.getAsJsonObject();
                ConfigUtils.readConfigBase(root, "Features", Features.OPTIONS);
                ConfigUtils.readConfigBase(root, "Hotkeys", Hotkeys.HOTKEY_LIST);
            }
        }
        catch (Exception e)
        {
            PhiliaTools.LOGGER.error("Failed to load configs from '{}'", configFile, e);
        }
    }

    @Override
    public void save()
    {
        Path dir = FileUtils.getConfigDirectoryAsPath();

        try
        {
            Files.createDirectories(dir);
            JsonObject root = new JsonObject();
            ConfigUtils.writeConfigBase(root, "Features", Features.OPTIONS);
            ConfigUtils.writeConfigBase(root, "Hotkeys", Hotkeys.HOTKEY_LIST);

            Gson gson = new GsonBuilder().setPrettyPrinting().create();
            try (Writer writer = Files.newBufferedWriter(dir.resolve(Reference.CONFIG_FILE)))
            {
                gson.toJson(root, writer);
            }
        }
        catch (Exception e)
        {
            PhiliaTools.LOGGER.error("Failed to save configs to '{}'", dir, e);
        }
    }
}
