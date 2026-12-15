package com.garden.weather.client.weather.fog;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class RainMistTest {
    private static RainMist shower(int start, String season) {
        RainMist mist = new RainMist();
        mist.tick(start, 0.01f, season);
        for (int i = 0; i < 1000; i++) mist.tick(6000, 1f, season);
        return mist;
    }

    @Test
    public void startTimeStillMattersAtNoonWithoutSeasons() {
        float noon = shower(6000, "").spread();
        float dusk = shower(12000, "").spread();
        float night = shower(18000, "").spread();
        float dawn = shower(0, "").spread();
        assertTrue(noon < dusk && dusk < night && night < dawn);
        assertEquals(0.25f, noon, 0.001f);
        assertEquals(0.7f, dawn, 0.001f);
    }

    @Test
    public void autumnMistOutlastsSummerButClears() {
        RainMist summer = shower(12000, "SUMMER");
        RainMist autumn = shower(12000, "AUTUMN");
        assertTrue(autumn.spread() > summer.spread());
        for (int i = 0; i < 200; i++) {
            summer.tick(6000, 0f, "SUMMER");
            autumn.tick(6000, 0f, "AUTUMN");
        }
        assertEquals(0f, summer.tick(6000, 0f, "SUMMER"), 0f);
        assertTrue(autumn.tick(6000, 0f, "AUTUMN") > 0f);
        for (int i = 0; i < 800; i++) autumn.tick(6000, 0f, "AUTUMN");
        assertEquals(0f, autumn.tick(6000, 0f, "AUTUMN"), 0f);
    }

    @Test
    public void resetClearsRainAndDryDawnWraps() {
        RainMist mist = shower(0, "AUTUMN");
        mist.reset();
        assertEquals(0f, mist.spread(), 0f);
        assertEquals(0f, mist.tick(12000, 0f, ""), 0f);
        assertEquals(mist.tick(23999, 0f, ""), mist.tick(1, 0f, ""), 0f);
        assertEquals(1f, mist.tick(24000, 0f, ""), 0f);
    }
}
