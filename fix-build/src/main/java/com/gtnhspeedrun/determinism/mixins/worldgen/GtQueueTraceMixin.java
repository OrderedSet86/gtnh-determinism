package com.gtnhspeedrun.determinism.mixins.worldgen;

import java.util.List;
import java.util.Random;

import net.minecraft.world.World;
import net.minecraft.world.chunk.IChunkProvider;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.gtnhspeedrun.determinism.worldgen.GenTrace;

/**
 * Diagnostic for GregTech's worldgen queue: log each chunk that {@code GTWorldgenerator.generate} adds to
 * {@code PENDING_TASKS}, with the queue length. Registered only with {@code -Dgtnhdet.stonetrace=true}.
 */
@Mixin(targets = "gregtech.common.GTWorldgenerator", remap = false)
public class GtQueueTraceMixin {

    // a @Shadow of the target's static final field. javac rejects final without an initializer
    @Shadow
    @Final
    private static List<?> PENDING_TASKS; // noqa: NAR130

    /** Log the chunk and the queue length before the chunk is added. */
    @Inject(method = "generate", at = @At("HEAD"), require = 1)
    private void gtnhdet$traceEnqueue( // noqa: NAR130, NAR131
        Random rand, int chunkX, int chunkZ, World world, IChunkProvider generator, IChunkProvider provider,
        CallbackInfo ci) {
        GenTrace.gtEnqueue(chunkX, chunkZ, PENDING_TASKS.size());
    }
}
