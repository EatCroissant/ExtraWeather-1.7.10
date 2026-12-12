package com.garden.weather.client.weather.fog;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.settings.GameSettings;

/**
 * Hides vanilla clouds during a sandstorm and restores the player's own
 * setting afterwards, without ever saving the storm value as theirs.
 */
@SideOnly(Side.CLIENT)
final class CloudSuppressor {

    private boolean suppressed;
    private boolean saved;

    void suppress(GameSettings settings) {
        if (!suppressed) {
            saved = settings.clouds;
            suppressed = true;
        }
        settings.clouds = false;
    }

    void restore(GameSettings settings) {
        if (!suppressed) return;
        settings.clouds = saved;
        suppressed = false;
    }
}
