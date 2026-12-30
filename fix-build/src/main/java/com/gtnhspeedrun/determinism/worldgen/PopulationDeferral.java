package com.gtnhspeedrun.determinism.worldgen;

import java.lang.reflect.Field;

import com.gtnhspeedrun.determinism.ClassShape;
import com.gtnhspeedrun.determinism.GtnhDeterminism;

/**
 * Hodgepodge populates a nested chunk at once until the first server tick, and defers the nested population after the
 * tick. The flag of the deferral is static, and is still on after a world closes. The spawn area of the next world
 * would then populate in another order than the spawn area of the first world of the session.
 */
public final class PopulationDeferral {

    private static final String SCHEDULER = "com.mitchej123.hodgepodge.mixins.hooks.ChunkGenScheduler";
    private static final String TICKING_STARTED = "tickingStarted";

    private PopulationDeferral() {}

    /** Turn the deferral off until the next server tick. */
    public static void reset() {
        // Hodgepodge of pack 2.8.4 doesn't have the class
        if (!ClassShape.hasClass(SCHEDULER)) return;
        try {
            final Field tickingStarted = Class.forName(SCHEDULER)
                .getDeclaredField(TICKING_STARTED);
            tickingStarted.setAccessible(true);
            if (tickingStarted.getBoolean(null)) GtnhDeterminism.LOG.info("populationDeferral.reset");
            tickingStarted.setBoolean(null, false);
        } catch (ReflectiveOperationException exception) {
            GtnhDeterminism.LOG.error(
                "populationDeferral.resetFailed. A second world of this session differs from the first",
                exception);
        }
    }
}
