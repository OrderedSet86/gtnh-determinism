package com.gtnhspeedrun.worldgenprobe;

import java.lang.reflect.Field;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.SortedMap;
import java.util.TreeMap;

import net.minecraft.block.Block;
import net.minecraft.world.NextTickListEntry;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Report and run world work that worldgen schedules for later: block ticks, GregTech's worldgen queue and the Et
 * Futurum deepslate redo cache.
 *
 * <p>
 * In a played world this work runs after generation. A probe saves before the work runs, so a probed world can differ
 * from a played one. {@code -Dprobe.settleticks=N} advances the world time N ticks and runs
 * {@link WorldServer#tickUpdates} after each, before the hashes and the save. A pass runs at most 1000 ticks, and a
 * scheduled tick runs only when the chunks within 8 blocks of the tick's position are loaded.
 *
 * <pre>
 * [probe][deferred] pending block ticks=69319 by block={BiomesOPlenty:colorizedLeaves2=3, BuildCraft|Energy:blockOil=18979, ...}
 * [probe][deferred] gregtech PENDING_TASKS=0
 * [probe][deferred] etfuturum deepslateRedoCache positions=68
 * </pre>
 */
public final class DeferredWorldWork {

    private static final Logger LOG = LogManager.getLogger("worldgenprobe");

    private DeferredWorldWork() {}

    /** Log the deferred work in the window, run {@code probe.settleticks} tick passes, then log the work again. */
    public static void reportAndSettle(WorldServer world, Window window) {
        logPending(world, window);
        final int passes = Integer.getInteger("probe.settleticks", 0);
        if (passes <= 0) return;

        // tickUpdates() runs only the ticks due by the world time, and the world time stays fixed during the walk.
        // Advance the time by one tick per pass
        for (int pass = 0; pass < passes; pass++) {
            world.getWorldInfo()
                .incrementTotalWorldTime(world.getTotalWorldTime() + 1);
            world.tickUpdates(false);
        }
        LOG.info("[probe][deferred] ran {} block tick passes", passes);
        logPending(world, window);
    }

    /** Log the pending block ticks in the window by block, the GT queue length and the deepslate redo positions. */
    private static void logPending(WorldServer world, Window window) {
        int total = 0;
        final SortedMap<String, Integer> byBlock = new TreeMap<>();
        final int radius = window.radius();
        for (int chunkX = window.centreChunkX() - radius; chunkX <= window.centreChunkX() + radius; chunkX++) {
            for (int chunkZ = window.centreChunkZ() - radius; chunkZ <= window.centreChunkZ() + radius; chunkZ++) {
                final Chunk chunk = world.getChunkFromChunkCoords(chunkX, chunkZ);
                final List<?> entries = world.getPendingBlockUpdates(chunk, false);
                if (entries == null) continue;

                for (Object entry : entries) {
                    total++;
                    final Block block = ((NextTickListEntry) entry).func_151351_a();
                    byBlock.merge(Block.blockRegistry.getNameForObject(block), 1, Integer::sum);
                }
            }
        }
        LOG.info("[probe][deferred] pending block ticks={} by block={}", total, byBlock);
        LOG.info(
            "[probe][deferred] gregtech PENDING_TASKS={}",
            countStatic("gregtech.common.GTWorldgenerator", "PENDING_TASKS"));
        LOG.info(
            "[probe][deferred] etfuturum deepslateRedoCache positions={}",
            countRedoPositions("ganymedes01.etfuturum.world.EtFuturumLateWorldGenerator"));
    }

    // -1 when the mod is absent or the field has another shape
    private static int countStatic(String className, String fieldName) {
        final Object value = readStatic(className, fieldName);
        return value instanceof Collection<?>collection ? collection.size() : -1;
    }

    // the cache maps dimension -> packed chunk -> list of packed positions
    private static int countRedoPositions(String className) {
        if (!(readStatic(className, "deepslateRedoCache") instanceof Map<?, ?>byDimension)) return -1;

        int positions = 0;
        for (Object byChunk : byDimension.values()) {
            if (!(byChunk instanceof Map<?, ?>chunkMap)) continue;

            for (Object list : chunkMap.values()) {
                if (list instanceof Collection<?>collection) positions += collection.size();
            }
        }
        return positions;
    }

    private static Object readStatic(String className, String fieldName) {
        try {
            final Field field = Class.forName(className)
                .getDeclaredField(fieldName);
            field.setAccessible(true);
            return field.get(null);
        } catch (ClassNotFoundException | NoSuchFieldException | IllegalAccessException exception) {
            LOG.debug("[probe][deferred] cannot read {}.{}: {}", className, fieldName, exception.toString());
            return null;
        }
    }

    /** The walked chunks: every chunk at most {@code radius} chunks from the centre chunk on each axis. */
    public record Window(int centreChunkX, int centreChunkZ, int radius) {}
}
