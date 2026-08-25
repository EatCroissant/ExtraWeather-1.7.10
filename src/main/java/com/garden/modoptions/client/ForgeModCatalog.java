package com.garden.modoptions.client;

import com.garden.modoptions.OptionRegistry;
import cpw.mods.fml.client.FMLClientHandler;
import cpw.mods.fml.client.IModGuiFactory;
import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.ModContainer;
import java.lang.reflect.Constructor;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.GuiScreen;

/**
 * Bridge between the compact ModOptions shell and FML's installed-mod catalog.
 * Configurable mods are sorted first; mods without any settings UI stay visible
 * afterwards as disabled navigation rows.
 */
public final class ForgeModCatalog {
    public static List<Entry> entries() {
        LinkedHashMap<String, Entry> byId = new LinkedHashMap<String, Entry>();

        ArrayList<ModContainer> containers = new ArrayList<ModContainer>();
        try {
            FMLClientHandler.instance().addSpecialModEntries(containers);
        } catch (Throwable ignored) {
            // Special entries (for example OptiFine) are optional.
        }
        try {
            containers.addAll(Loader.instance().getModList());
        } catch (Throwable ignored) {
            // Keep library-only registrations usable in stripped test environments.
        }

        for (ModContainer container : containers) {
            if (container == null) continue;
            String modId = safe(container.getModId());
            if (modId.length() == 0 || byId.containsKey(modId)) continue;
            boolean libraryConfig = OptionRegistry.hasOptions(modId);
            boolean forgeConfig = hasForgeConfig(container);
            byId.put(modId, new Entry(modId, safeName(container, modId),
                    container, libraryConfig, forgeConfig));
        }

        // A mod can register options before/without having a normal FML container.
        for (String modId : OptionRegistry.mods().keySet()) {
            if (byId.containsKey(modId)) continue;
            byId.put(modId, new Entry(modId, ModOptionsText.mod(modId),
                    null, true, false));
        }

        ArrayList<Entry> result = new ArrayList<Entry>(byId.values());
        Collections.sort(result, new Comparator<Entry>() {
            @Override
            public int compare(Entry a, Entry b) {
                if (a.isConfigurable() != b.isConfigurable()) {
                    return a.isConfigurable() ? -1 : 1;
                }
                int name = a.name.compareToIgnoreCase(b.name);
                if (name != 0) return name;
                return a.modId.compareToIgnoreCase(b.modId);
            }
        });
        return result;
    }

    private static boolean hasForgeConfig(ModContainer container) {
        try {
            IModGuiFactory factory = FMLClientHandler.instance().getGuiFactoryFor(container);
            return factory != null && factory.mainConfigGuiClass() != null;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static GuiScreen createForgeConfig(Entry entry, GuiScreen parent) throws Exception {
        if (entry == null || entry.container == null || !entry.forgeConfig) return null;
        IModGuiFactory factory = FMLClientHandler.instance().getGuiFactoryFor(entry.container);
        if (factory == null || factory.mainConfigGuiClass() == null) return null;
        Constructor<? extends GuiScreen> constructor =
                factory.mainConfigGuiClass().getConstructor(GuiScreen.class);
        return constructor.newInstance(parent);
    }

    private static String safeName(ModContainer container, String fallback) {
        try {
            String name = safe(container.getName());
            return name.length() == 0 ? fallback : name;
        } catch (Throwable ignored) {
            return fallback;
        }
    }

    private static String safe(String text) {
        return text == null ? "" : text;
    }

    public static final class Entry {
        public final String modId;
        public final String name;
        public final ModContainer container;
        public final boolean libraryConfig;
        public final boolean forgeConfig;

        Entry(String modId, String name, ModContainer container,
                boolean libraryConfig, boolean forgeConfig) {
            this.modId = modId;
            this.name = name;
            this.container = container;
            this.libraryConfig = libraryConfig;
            this.forgeConfig = forgeConfig;
        }

        public boolean isConfigurable() {
            return libraryConfig || forgeConfig;
        }
    }

    private ForgeModCatalog() {}
}
