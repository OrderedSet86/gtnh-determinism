package com.gtnhspeedrun.determinism.mixins.worldgen;

import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.world.World;
import net.minecraft.world.chunk.IChunkProvider;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.gtnhspeedrun.determinism.worldgen.StonePin;
import com.gtnhspeedrun.determinism.worldgen.TerrainOracle;
import com.gtnhspeedrun.determinism.worldgen.WorldPosition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;

/**
 * Make the GregTech stone blobs a function of the world seed. {@link StonePin} has the defect and the switch.
 *
 * <ul>
 * <li>The air probe reads the virgin terrain in every requester column of the seed, through
 * {@link StonePin#readProbeBlock}. The probe result is then the same for every requester chunk of a seed.</li>
 * <li>The decision cache is cleared when the world seed changes.</li>
 * <li>In the replacement test, a pocket block on virgin stone is taken as stone. {@link StonePin#resolveTarget} has the
 * reason.</li>
 * </ul>
 */
@Mixin(targets = "gregtech.common.WorldgenStone", remap = false)
public class GtStonePinMixin {

    private static final String GET_BLOCK = "Lnet/minecraft/world/World;func_147439_a(III)Lnet/minecraft/block/Block;";

    @Shadow
    public Long2ObjectOpenHashMap<?> validStoneSeeds; // noqa: NAR140

    @Unique
    private boolean gtnhdet$hasCacheSeed; // noqa: NAR130

    @Unique
    private long gtnhdet$cacheSeed; // noqa: NAR130

    /** Clear the decision cache when the world seed differs from the seed of the cached decisions. */
    @Inject(method = "executeWorldgen", at = @At("HEAD"), require = 1)
    private void gtnhdet$resetForWorld( // noqa: NAR130, NAR131
        World world, Random rand, String biome, int blockX, int blockZ, IChunkProvider generator,
        IChunkProvider provider, CallbackInfoReturnable<Boolean> cir) {
        if (!StonePin.ON || (gtnhdet$hasCacheSeed && world.getSeed() == gtnhdet$cacheSeed)) return;

        validStoneSeeds.clear();
        gtnhdet$cacheSeed = world.getSeed();
        gtnhdet$hasCacheSeed = true;
    }

    /** Answer the air probe, ordinal 0 of the {@code getBlock} calls, from virgin terrain. */
    @WrapOperation(method = "executeWorldgen", at = @At(value = "INVOKE", target = GET_BLOCK, ordinal = 0), require = 1)
    private Block gtnhdet$probeRequesterColumns( // noqa: NAR130, NAR131
        World world, int x, int y, int z, Operation<Block> original, @Local(name = "seedChunkX") int seedChunkX,
        @Local(name = "seedChunkZ") int seedChunkZ, @Local(name = "windowWidth") int windowWidth,
        @Local(name = "tX") int blobX, @Local(name = "tZ") int blobZ) {
        if (!StonePin.ON) return original.call(world, x, y, z);
        if (StonePin.CENTRE_PROBE) return TerrainOracle.block(world, blobX, y, blobZ);

        return StonePin.readProbeBlock(
            new WorldPosition(world, x, y, z),
            new StonePin.SeedWindow(seedChunkX, seedChunkZ, windowWidth));
    }

    /** Answer the read of the block a blob replaces, ordinal 1 of the {@code getBlock} calls. */
    @WrapOperation(method = "executeWorldgen", at = @At(value = "INVOKE", target = GET_BLOCK, ordinal = 1), require = 1)
    private Block gtnhdet$readTarget( // noqa: NAR130, NAR131
        World world, int x, int y, int z, Operation<Block> original) {
        final Block live = original.call(world, x, y, z);
        return StonePin.ON && StonePin.POCKETS_ON ? StonePin.resolveTarget(new WorldPosition(world, x, y, z), live)
            : live;
    }
}
