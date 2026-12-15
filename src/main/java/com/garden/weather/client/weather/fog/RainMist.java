package com.garden.weather.client.weather.fog;

/** Client-local rain history. World time controls lighting phases, never elapsed ticks. */
final class RainMist {
    private boolean raining;
    private float onset;
    private float moisture;
    private float spread;

    void reset() {
        raining = false;
        onset = moisture = spread = 0f;
    }

    float spread() {
        return spread;
    }

    float tick(long worldTime, float rain, String season) {
        int t = (int) Math.floorMod(worldTime, 24000L);
        float current = daily(t);
        if (rain > 0f && !raining) {
            onset = current;
        }
        raining = rain > 0f;

        // Keep the character of the shower while following changes in daylight.
        float retention = persistence(season);
        float potential = (0.6f * onset + 0.4f * current) * retention;
        float target = rain * potential;
        if (target > moisture) {
            moisture += (target - moisture) / (100f - 55f * onset);
        } else if (moisture > 0f) {
            moisture = Math.max(target, moisture - 1f / (600f * retention));
        }

        float dawn = Math.max(0f, 1f - Math.min(t, 24000 - t) / 2400f);
        float density = Math.max(moisture, dawn * retention);
        spread += (Math.min(1f, density) - spread) * 0.04f;
        return density;
    }

    // Interpolate between dawn, noon, dusk, midnight and the next dawn.
    private static float daily(int t) {
        if (t < 6000) return 1f - 0.75f * t / 6000f;
        if (t < 12000) return 0.25f + 0.4f * (t - 6000) / 6000f;
        if (t < 18000) return 0.65f + 0.2f * (t - 12000) / 6000f;
        return 0.85f + 0.15f * (t - 18000) / 6000f;
    }

    private static float persistence(String season) {
        switch (season) {
            case "SPRING": return 1.05f;
            case "SUMMER": return 0.65f;
            case "AUTUMN": return 1.25f;
            case "WINTER": return 0.8f;
            default: return 1f;
        }
    }
}
