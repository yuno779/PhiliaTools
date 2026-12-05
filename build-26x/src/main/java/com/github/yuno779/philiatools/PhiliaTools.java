package com.github.yuno779.philiatools;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import net.fabricmc.api.ModInitializer;

import fi.dy.masa.malilib.event.InitializationHandler;

public class PhiliaTools implements ModInitializer
{
    public static final Logger LOGGER = LoggerFactory.getLogger(Reference.MOD_ID);

    @Override
    public void onInitialize()
    {
        InitializationHandler.getInstance().registerInitializationHandler(new InitHandler());
        LOGGER.info("[{}] Initialized", Reference.MOD_NAME);
    }
}
