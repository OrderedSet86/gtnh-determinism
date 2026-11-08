package com.gtnhspeedrun.determinism.mixins.worldgen;

import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.event.terraingen.PopulateChunkEvent;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.gtnhspeedrun.determinism.worldgen.GenTrace;
import com.gtnhspeedrun.determinism.worldgen.OilPin;
import com.gtnhspeedrun.determinism.worldgen.PendingSlices;
import com.gtnhspeedrun.determinism.worldgen.TerrainOracle;
import com.gtnhspeedrun.determinism.worldgen.WorldPosition;

/**
 * Make GT New Horizons core mod oil deposits and spouts a function of the world seed. {@link OilPin} has the defect and
 * the switch.
 *
 * <ul>
 * <li>The candidate position comes from a {@code Random} seeded from world seed and chunk. The two stock draws are
 * still made, and {@code shouldSpawnOil} still reseeds the populate {@code Random} from the candidate position.</li>
 * <li>The sphere's neighbour checks and the spout's ground search read virgin terrain.</li>
 * <li>Sphere and spout writes go through {@link PendingSlices#routeSetBlock}. A write into a chunk that has not
 * finished generating is applied at the end of that chunk's generation, so the oil replaces that chunk's decoration in
 * every chunk order.</li>
 * </ul>
 */
@Mixin(targets = "com.dreammaster.modfixes.oilgen.OilGeneratorFix", remap = false)
public class OilGenPinMixin {

    @Unique
    private Random gtnhdet$candidateRandom; // noqa: NAR130

    /** Seed the candidate {@code Random} for the chunk. */
    @Inject(method = "populate", at = @At("HEAD"), require = 1)
    private void gtnhdet$forkCandidate( // noqa: NAR130
        PopulateChunkEvent.Post event, CallbackInfo ci) {
        gtnhdet$candidateRandom = OilPin.createCandidateRandom(event.world, event.chunkX, event.chunkZ);
    }

    /** Make the stock draw, and with the switch on return a draw from the candidate {@code Random}. */
    @Redirect(method = "populate", at = @At(value = "INVOKE", target = "Ljava/util/Random;nextInt(I)I"), require = 1)
    private int gtnhdet$drawCandidate( // noqa: NAR130
        Random populateRandom, int bound) {
        final int stockDraw = populateRandom.nextInt(bound);
        return OilPin.ON ? gtnhdet$candidateRandom.nextInt(bound) : stockDraw;
    }

    /** Give {@code getTopBlock} the virgin chunk of the spout column. */
    @Redirect(
        method = "getTopBlock",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/World;func_72938_d(II)Lnet/minecraft/world/chunk/Chunk;"),
        require = 1)
    private Chunk gtnhdet$groundChunk( // noqa: NAR130
        World world, int x, int z) {
        return OilPin.SHAPE_ON ? TerrainOracle.virginChunk(world, x >> 4, z >> 4) : world.getChunkFromBlockCoords(x, z);
    }

    /** Read a sphere neighbour for the air and liquid check. */
    @Redirect(
        method = "checkBlock",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/World;func_147439_a(III)Lnet/minecraft/block/Block;"),
        require = 1)
    private Block gtnhdet$readNeighbour( // noqa: NAR130, NAR131
        World world, int x, int y, int z) {
        return OilPin.readBlock(new WorldPosition(world, x, y, z));
    }

    /** Read the block above a sphere block for the sand and gravel check. */
    @Redirect(
        method = "checkBlockAbove",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/World;func_147439_a(III)Lnet/minecraft/block/Block;"),
        require = 1)
    private static Block gtnhdet$readAbove( // noqa: NAR130, NAR131
        World world, int x, int y, int z) {
        return OilPin.readBlock(new WorldPosition(world, x, y, z));
    }

    /** Route a sphere or spout write, and count the write for {@code -Dgtnhdet.oiltrace}. */
    @Redirect(
        method = "buildOilStructure",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/World;func_147465_d(IIILnet/minecraft/block/Block;II)Z"),
        require = 1)
    private boolean gtnhdet$routeWrite( // noqa: NAR130, NAR131
        World world, int x, int y, int z, Block block, int meta, int flags) {
        final boolean written = OilPin.SHAPE_ON ? PendingSlices.routeSetBlock(world, x, y, z, block, meta, flags)
            : world.setBlock(x, y, z, block, meta, flags);
        if (written && GenTrace.OIL) GenTrace.countOilWrite();
        return written;
    }
}
