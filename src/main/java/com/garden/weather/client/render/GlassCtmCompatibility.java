package com.garden.weather.client.render;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.IResourcePack;
import net.minecraft.client.resources.ResourcePackRepository;
import net.minecraft.util.ResourceLocation;

/** Keeps Angelica's built-in glass tiles from replacing the active pack's glass artwork. */
public final class GlassCtmCompatibility {
    private static final String GLASS_DIRECTORY = "mcpatcher/ctm/glass/";
    private static final String STAINED_DIRECTORY = "mcpatcher/ctm/stained_glass/glass_";

    private GlassCtmCompatibility() {
    }

    public static boolean skipBundledRule(ResourceLocation rule) {
        if (!"minecraft".equals(rule.getResourceDomain())) return false;
        String path = rule.getResourcePath();
        String texture = baseTexture(path);
        if (texture == null) return false;
        Minecraft mc = Minecraft.getMinecraft();
        ResourcePackRepository repository = mc == null ? null : mc.getResourcePackRepository();
        if (repository == null) return false;

        ResourceLocation base = new ResourceLocation("textures/blocks/" + texture + ".png");
        String directory = path.substring(0, path.lastIndexOf('/') + 1);
        boolean overridesGlass = false;
        for (Object value : repository.getRepositoryEntries()) {
            IResourcePack pack = ((ResourcePackRepository.Entry) value).getResourcePack();
            if (pack.resourceExists(rule)) return false;
            for (int tile = 0; tile < 5; tile++) {
                if (pack.resourceExists(new ResourceLocation(directory + tile + ".png"))) return false;
            }
            overridesGlass |= pack.resourceExists(base);
        }
        return overridesGlass;
    }

    static String baseTexture(String path) {
        if (path.equals(GLASS_DIRECTORY + "glass.properties")
                || path.equals(GLASS_DIRECTORY + "glasspane.properties")) return "glass";
        if (!path.startsWith(STAINED_DIRECTORY)) return null;
        int separator = path.indexOf('/', STAINED_DIRECTORY.length());
        if (separator <= STAINED_DIRECTORY.length()) return null;
        String color = path.substring(STAINED_DIRECTORY.length(), separator);
        String name = path.substring(separator + 1);
        return name.equals(color + "_stained_glass.properties") || name.equals(color + "_stained_glasspane.properties")
                ? "glass_" + color : null;
    }
}
