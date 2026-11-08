package com.gtnhspeedrun.determinism.worldgen;

import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.world.World;

/**
 * Switch and helpers for {@code OilGenPinMixin}, which makes GT New Horizons core mod oil deposits a function of the
 * world seed and the chunk.
 *
 * <p>
 * {@code OilGeneratorFix.populate} draws the deposit's candidate position from the populate {@code Random} after every
 * other {@code PopulateChunkEvent.Post} listener, and seeds the deposit roll from that position.
 * {@code OilGeneratorFix} then reads the live world for the sphere's neighbours and the spout's ground, and writes into
 * up to 4x4 chunks. Rows against spiral at radius 16 on 2.9.0, four seeds: 7 deposits on one walk only, each with a
 * different candidate position on the two walks, and deposits at one centre with up to 583 different sphere writes.
 *
 * <p>
 * {@code -Dgtnhdet.oilpin=false} restores stock. {@code -Dgtnhdet.oilshape=false} keeps the candidate position and
 * restores the live reads and the direct writes, for measuring the sphere change alone. The mixin always loads and
 * branches on {@link #ON} and {@link #SHAPE_ON}.
 */
public final class OilPin {

    public static final boolean ON = !"false".equalsIgnoreCase(System.getProperty("gtnhdet.oilpin", "true"));
    /** The virgin-terrain reads and the routed writes. Off whenever {@link #ON} is off. */
    public static final boolean SHAPE_ON = ON
        && !"false".equalsIgnoreCase(System.getProperty("gtnhdet.oilshape", "true"));

    // ASCII OILG
    private static final long CANDIDATE_SALT = 0x4F494C47L;

    private OilPin() {}

    /** The {@code Random} for the two candidate-position draws of one chunk. */
    public static Random createCandidateRandom(World world, int chunkX, int chunkZ) {
        return TcForkUtil.fork(world, chunkX, chunkZ, CANDIDATE_SALT);
    }

    /** The virgin terrain block when {@link #SHAPE_ON}, otherwise the live block. */
    public static Block readBlock(WorldPosition position) {
        final World world = position.world();
        return SHAPE_ON ? TerrainOracle.block(world, position.x(), position.y(), position.z())
            : world.getBlock(position.x(), position.y(), position.z());
    }
}
