package com.garden.weather.particle.system;

import com.garden.weather.client.debug.profiling.TimingSection;
import com.garden.weather.config.WeatherSettings;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/**
 * Runs one particle step at a time on a dedicated thread.
 *
 * The step is launched at the end of the weather tick and awaited before
 * anything on the main thread touches the particles again: the renderer,
 * the next tick (which may process chunk packets) or a reset. In between
 * the main thread renders the world, which only reads chunks, so the step
 * may read them too. With {@code asyncParticles} off, or after a step
 * failed, steps run inline on the caller.
 */
@SideOnly(Side.CLIENT)
public final class ParticleWorker {

    private static final Logger LOG = LogManager.getLogger("ExtraWeather/Particles");
    private static final String THREAD_NAME = "ExtraWeather particles";

    private final WeatherSettings settings;
    private final TimingSection stepTiming;
    private final TimingSection waitTiming;
    private final ExecutorService executor;
    private volatile Thread thread;
    /** Duration of the last asynchronous step, handed to the profiler on the main thread. */
    private volatile long lastStepNs = -1L;
    private Future<?> running;
    private boolean failed;

    /**
     * @param stepTiming duration of a step, wherever it ran
     * @param waitTiming time the main thread spent blocked on an unfinished step
     */
    public ParticleWorker(WeatherSettings settings, TimingSection stepTiming, TimingSection waitTiming) {
        this.settings = settings;
        this.stepTiming = stepTiming;
        this.waitTiming = waitTiming;
        this.executor = Executors.newSingleThreadExecutor(task -> {
            Thread worker = new Thread(task, THREAD_NAME);
            worker.setDaemon(true);
            thread = worker;
            return worker;
        });
    }

    /** True on the worker thread: code inside a step must not wait for the step. */
    public boolean isWorkerThread() {
        return Thread.currentThread() == thread;
    }

    /** Main thread: awaits the previous step, then starts {@code step}. */
    void launch(Runnable step) {
        await();
        if (!settings.asyncParticles() || failed) {
            stepTiming.begin();
            try {
                step.run();
            } finally {
                stepTiming.end();
            }
            return;
        }
        running = executor.submit(() -> {
            long start = System.nanoTime();
            step.run();
            lastStepNs = System.nanoTime() - start;
        });
    }

    /** Main thread: returns once no step is running. Cheap when there is none. */
    public void await() {
        Future<?> step = running;
        if (step == null) return;
        running = null;
        waitTiming.begin();
        try {
            step.get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (ExecutionException e) {
            // Keep the game alive: log once, continue on the main thread.
            failed = true;
            LOG.error("particle step failed, simulation continues on the main thread", e.getCause());
        } finally {
            waitTiming.end();
        }
        long elapsed = lastStepNs;
        if (elapsed >= 0L) {
            stepTiming.record(elapsed);
            lastStepNs = -1L;
        }
    }
}
