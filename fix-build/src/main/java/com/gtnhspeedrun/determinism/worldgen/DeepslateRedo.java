package com.gtnhspeedrun.determinism.worldgen;

import com.gtnhspeedrun.determinism.GtnhDeterminism;

import ganymedes01.etfuturum.world.EtFuturumLateWorldGenerator;

/** Contains the reference to Et Futurum, an optional mod. Call only when {@code etfuturum} is loaded. */
public final class DeepslateRedo {

    private DeepslateRedo() {}

    /**
     * Drop the deepslate positions that the previous save of the session left in the cache. Et Futurum keys the cache
     * by dimension id, so the first {@code generate()} of the next save would load the chunks of those positions, and
     * the early chunk loads change the population order.
     */
    public static void clearCache() {
        final int dimensions = EtFuturumLateWorldGenerator.deepslateRedoCache.size();
        EtFuturumLateWorldGenerator.deepslateRedoCache.clear();
        if (dimensions > 0) GtnhDeterminism.LOG.info("deepslateRedo.cleared dimensions={}", dimensions);
    }
}
