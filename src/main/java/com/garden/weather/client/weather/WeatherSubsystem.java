package com.garden.weather.client.weather;

/**
 * One part of the client weather: wind, particles, spawning, sounds...
 * {@link WeatherClient} ticks every subsystem in order while the world is
 * ready and resets all of them when it stops being ready.
 */
public interface WeatherSubsystem {

    /** Short stable name, used for profiling and logs. */
    String name();

    /** Called once per unpaused client tick while weather is active. */
    void tick(TickContext ctx);

    /** Drop all state: world left, still loading or seasons not synced yet. */
    void reset();
}
