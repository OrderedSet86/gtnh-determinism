package com.gtnhspeedrun.determinism.mixins.worldgen;

import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.world.World;
import net.minecraft.world.chunk.IChunkProvider;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.gtnhspeedrun.determinism.worldgen.GenTrace;
import com.llamalad7.mixinextras.sugar.Local;

/**
 * Diagnostic for GregTech stone blobs: log each change to {@code WorldgenStone.validStoneSeeds} with the requesting
 * chunk, with no change to the world. Registered only with {@code -Dgtnhdet.stonetrace=true}.
 *
 * <p>
 * {@code executeWorldgen} has three {@code put} calls in GT 5.09.54.265: a new seed that exists, a new seed that does
 * not, and a seed killed by the air probe. The key is the local {@code hash} in scope at each call.
 */
@Mixin(targets = "gregtech.common.WorldgenStone", remap = false)
public class GtStoneTraceMixin {

    private static final String PUT = "Lit/unimi/dsi/fastutil/longs/Long2ObjectOpenHashMap;put(JLjava/lang/Object;)Ljava/lang/Object;";

    @Shadow
    @Final
    public int mBlockMeta;

    @Shadow
    @Final
    public Block mBlock;

    /** Log a new seed that exists. */
    @Inject(method = "executeWorldgen", at = @At(value = "INVOKE", target = PUT, ordinal = 0), require = 1)
    private void gtnhdet$traceLive( // noqa: NAR130, NAR131
        World world, Random rand, String biome, int blockX, int blockZ, IChunkProvider generator,
        IChunkProvider provider, CallbackInfoReturnable<Boolean> cir, @Local(name = "hash") long key) {
        gtnhdet$trace(new GenTrace.Column(blockX >> 4, blockZ >> 4), key, "live");
    }

    /** Log a new seed that does not exist. */
    @Inject(method = "executeWorldgen", at = @At(value = "INVOKE", target = PUT, ordinal = 1), require = 1)
    private void gtnhdet$traceAbsent( // noqa: NAR130, NAR131
        World world, Random rand, String biome, int blockX, int blockZ, IChunkProvider generator,
        IChunkProvider provider, CallbackInfoReturnable<Boolean> cir, @Local(name = "hash") long key) {
        gtnhdet$trace(new GenTrace.Column(blockX >> 4, blockZ >> 4), key, "absent");
    }

    /** Log a seed that the air probe kills. */
    @Inject(method = "executeWorldgen", at = @At(value = "INVOKE", target = PUT, ordinal = 2), require = 1)
    private void gtnhdet$traceKilled( // noqa: NAR130, NAR131
        World world, Random rand, String biome, int blockX, int blockZ, IChunkProvider generator,
        IChunkProvider provider, CallbackInfoReturnable<Boolean> cir, @Local(name = "hash") long key) {
        gtnhdet$trace(new GenTrace.Column(blockX >> 4, blockZ >> 4), key, "killed");
    }

    private void gtnhdet$trace(GenTrace.Column requester, long key, String label) { // noqa: NAR130
        GenTrace.stoneDecision(new GenTrace.StoneDecision(requester, mBlock, mBlockMeta, key, label));
    }
}
