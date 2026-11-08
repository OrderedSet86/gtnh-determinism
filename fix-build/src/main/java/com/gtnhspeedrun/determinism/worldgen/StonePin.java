package com.gtnhspeedrun.determinism.worldgen;

import java.util.Set;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;

import cpw.mods.fml.common.registry.GameRegistry;

/**
 * Switches and rules for {@code GtStonePinMixin}, which makes the GregTech stone blobs a function of the world seed.
 *
 * <p>
 * {@code WorldgenStone.executeWorldgen} kills a stone seed when the block at the bottom of the blob's height range is
 * air in the column at the centre of the requesting chunk's populate window. The probe runs for every chunk within
 * reach of the blob, each time at a different column. After a kill, no part of the blob is placed in the windows of
 * chunks populated after the kill, but the parts placed before the kill stay, so the extent of the blob depends on
 * chunk order. The decision cache {@code validStoneSeeds} has no world seed in the key and is never cleared. A second
 * world in one JVM is generated with the decisions of the first world. Where a blob and a dirt, gravel or tuff pocket
 * overlap, the block written first stays. Rows against spiral at radius 16 on 2.9.0, five seeds: 6,815 to 26,941
 * differing GT stone blocks per seed.
 *
 * <p>
 * {@code -Dgtnhdet.stonepin=false} restores stock. With {@code -Dgtnhdet.stoneprobe=centre}, the air probe reads only
 * the blob's centre column. {@code -Dgtnhdet.stonepockets=false} turns off {@link #resolveTarget}, and the pocket
 * blocks in a blob then depend on chunk order again. Both switches are for balance measurements. The mixin always loads
 * and branches on the switches.
 */
public final class StonePin {

    public static final boolean ON = !"false".equalsIgnoreCase(System.getProperty("gtnhdet.stonepin", "true"));
    public static final boolean CENTRE_PROBE = "centre".equalsIgnoreCase(System.getProperty("gtnhdet.stoneprobe"));
    public static final boolean POCKETS_ON = !"false"
        .equalsIgnoreCase(System.getProperty("gtnhdet.stonepockets", "true"));

    // filled on the first worldgen call, after block registration
    private static Set<Block> pocketBlocks;

    private StonePin() {}

    /**
     * The block for the air probe of a blob: the virgin block at the probe height in the first requester column where
     * that block is air, or the virgin block at {@code probe} when no requester column has air there.
     *
     * <p>
     * The requester chunks of a seed are the chunks at most {@link SeedWindow#width} chunks from the seed chunk, and a
     * requester column is the centre column of a requester's populate window. Stock {@code executeWorldgen} reads one
     * requester column for each requester, and the requesters populated after a kill skip the blob. Here the probe of
     * each requester reads every requester column, so the blob is placed whole or not at all, in any chunk order.
     */
    public static Block readProbeBlock(WorldPosition probe, SeedWindow window) {
        final int WINDOW_CENTRE = 8;
        for (int chunkX = window.seedChunkX() - window.width(); chunkX
            <= window.seedChunkX() + window.width(); chunkX++) {
            for (int chunkZ = window.seedChunkZ() - window.width(); chunkZ
                <= window.seedChunkZ() + window.width(); chunkZ++) {
                final int x = chunkX * 16 + WINDOW_CENTRE;
                final int z = chunkZ * 16 + WINDOW_CENTRE;
                final Block virgin = TerrainOracle.block(probe.world(), x, probe.y(), z);
                if (virgin.isAir(probe.world(), x, probe.y(), z)) return virgin;
            }
        }
        return TerrainOracle.block(probe.world(), probe.x(), probe.y(), probe.z());
    }

    /**
     * The block for the replacement test of a blob: the virgin block when the live block is a pocket block on virgin
     * stone, the live block otherwise.
     *
     * <p>
     * A blob replaces only stone-like blocks, and dirt, gravel and tuff pockets replace only stone and deepslate. A
     * pocket block written before the blob stays inside the blob, and a pocket block written after the blob cannot
     * replace a blob block. Read as stone, a pocket block on virgin stone is replaced by the blob in both orders. A
     * blob still never replaces an ore.
     */
    public static Block resolveTarget(WorldPosition position, Block live) {
        if (!pocketBlocks().contains(live)) return live;

        final Block virgin = TerrainOracle.block(position.world(), position.x(), position.y(), position.z());
        return virgin == Blocks.stone ? virgin : live;
    }

    private static Set<Block> pocketBlocks() {
        if (pocketBlocks == null) {
            final Block tuff = GameRegistry.findBlock("etfuturum", "tuff");
            pocketBlocks = tuff == null ? Set.of(Blocks.dirt, Blocks.gravel) : Set.of(Blocks.dirt, Blocks.gravel, tuff);
        }
        return pocketBlocks;
    }

    /** The chunks within {@code width} chunks of a stone seed's chunk, in chunk coordinates. */
    public record SeedWindow(int seedChunkX, int seedChunkZ, int width) {}
}
