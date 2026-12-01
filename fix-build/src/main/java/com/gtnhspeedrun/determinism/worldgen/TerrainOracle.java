package com.gtnhspeedrun.determinism.worldgen;

import java.util.LinkedHashMap;
import java.util.Map;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.init.Blocks;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.IChunkProvider;

/**
 * Order-independent terrain reads: regenerates a chunk's VIRGIN (terrain-stage, pre-population) blocks straight
 * from the world's chunk generator. Terrain generation is a pure function of (seed, chunk), so unlike live world
 * reads these never depend on which neighboring chunks have been populated — the key to making structure validity
 * tests route-independent (Roguelike dungeon placement, eldritch ring siting).
 *
 * The regenerated chunk is DETACHED — never registered with the world, so no populate cascade. Structure map-gens
 * invoked inside provideChunk (villages etc.) are idempotent for already-known chunks (structureMap key check).
 * Cost is one terrain-noise pass per uncached chunk (~ms); a small LRU keeps repeat probes cheap.
 */
public final class TerrainOracle {

    private static final int CACHE_MAX = 256;
    private static final LinkedHashMap<Long, Chunk> CACHE = new LinkedHashMap<Long, Chunk>(64, 0.75f, true) {

        @Override
        protected boolean removeEldestEntry(Map.Entry<Long, Chunk> eldest) {
            return size() > CACHE_MAX;
        }
    };
    private static World cacheWorld;

    private TerrainOracle() {}

    public static synchronized Chunk virginChunk(World world, int cx, int cz) {
        if (cacheWorld != world) { // world switched (dimension/reload) — stale entries would alias coords
            CACHE.clear();
            cacheWorld = world;
        }
        final long key = ((long) cx << 32) ^ (cz & 0xFFFFFFFFL);
        Chunk c = CACHE.get(key);
        if (c == null) {
            final IChunkProvider generator = ((WorldServer) world).theChunkProviderServer.currentChunkProvider;
            // Through OracleRngGuard, never generator.provideChunk directly: this is the LIVE generator, and
            // its provideChunk re-seeds and then consumes the generator's own Random. Where populate does not
            // re-seed that field - ChunkProviderHell does not - a call here permanently reroutes the
            // dimension's decoration stream, and the number of calls depends on this cache, i.e. on the route.
            c = OracleRngGuard.provideChunkIsolated(world, generator, cx, cz);
            CACHE.put(key, c);
        }
        return c;
    }

    /** Virgin (pre-population) block at world coords; air outside the build height. */
    public static Block block(World world, int x, int y, int z) {
        if (y < 0 || y > 255) return Blocks.air;
        if (!(world instanceof WorldServer)) return world.getBlock(x, y, z); // client fallback: not expected in
                                                                             // worldgen
        return virginChunk(world, x >> 4, z >> 4).getBlock(x & 15, y, z & 15);
    }

    /**
     * Virgin (pre-population) block metadata at world coords; 0 outside the build height. Callers that need to
     * identify a block variant — GT's stone types, for one — must read this from the same virgin chunk as
     * {@link #block}, or the pair can straddle a cache eviction and describe two different worlds.
     */
    public static int meta(World world, int x, int y, int z) {
        if (y < 0 || y > 255) return 0;
        if (!(world instanceof WorldServer)) return world.getBlockMetadata(x, y, z);
        return virginChunk(world, x >> 4, z >> 4).getBlockMetadata(x & 15, y, z & 15);
    }

    /**
     * Return the virgin block under {@code World.getPrecipitationHeight}, the top block that blocks movement or is
     * liquid.
     */
    public static Block precipitationSurfaceBlock(World world, int x, int z) {
        final int height = world instanceof WorldServer
            ? virginChunk(world, x >> 4, z >> 4).getPrecipitationHeight(x & 15, z & 15)
            : world.getPrecipitationHeight(x, z);
        return block(world, x, height - 1, z);
    }

    /**
     * {@code World.getTopSolidOrLiquidBlock} on the virgin chunk: one above the highest block that blocks movement and
     * is neither leaves nor foliage, or -1 for an empty column.
     */
    public static int getTopSolidOrLiquidBlock(World world, int x, int z) {
        if (!(world instanceof WorldServer)) return world.getTopSolidOrLiquidBlock(x, z);
        final Chunk chunk = virginChunk(world, x >> 4, z >> 4);
        final int localX = x & 15, localZ = z & 15;
        for (int y = chunk.getTopFilledSegment() + 15; y > 0; y--) {
            final Block block = chunk.getBlock(localX, y, localZ);
            // vanilla passes the chunk-local x and z to isFoliage. Pass the same
            if (block.getMaterial()
                .blocksMovement() && block.getMaterial() != Material.leaves
                && !block.isFoliage(world, localX, y, localZ)) {
                return y + 1;
            }
        }
        return -1;
    }
}
