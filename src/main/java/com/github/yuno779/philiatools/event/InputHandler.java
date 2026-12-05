package com.github.yuno779.philiatools.event;

import com.github.yuno779.philiatools.Reference;
import com.github.yuno779.philiatools.config.Hotkeys;
import fi.dy.masa.malilib.hotkeys.IHotkey;
import fi.dy.masa.malilib.hotkeys.IKeybindManager;
import fi.dy.masa.malilib.hotkeys.IKeybindProvider;

public final class InputHandler implements IKeybindProvider
{
    public static final InputHandler INSTANCE = new InputHandler();

    private InputHandler()
    {
    }

    @Override
    public void addKeysToMap(IKeybindManager manager)
    {
        for (IHotkey hotkey : Hotkeys.HOTKEY_LIST)
        {
            manager.addKeybindToMap(hotkey.getKeybind());
        }
    }

    @Override
    public void addHotkeys(IKeybindManager manager)
    {
        manager.addHotkeysForCategory(Reference.MOD_NAME,
                "philiatools.hotkeys.category.tweaks", Hotkeys.HOTKEY_LIST);
    }
}
