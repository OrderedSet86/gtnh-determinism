package com.gtnhspeedrun.determinism.mixins.worldgen;

import java.util.Map;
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
 * Diagnostic for the Et Futurum deepslate redo cache: log the positions each {@code generate} call replays, with no
 * change to the world. Registered only with {@code -Dgtnhdet.deepslatetrace=true}.
 */
@Mixin(targets = "ganymedes01.etfuturum.world.EtFuturumLateWorldGenerator", remap = false)
public class EtFuturumRedoTraceMixin {

    // a @Shadow of the target's static final field. javac rejects final without an initializer. Keys are dimension ids
    @Shadow
    @Final
    public static Map<Integer, Map<?, ?>> deepslateRedoCache;

    /** Log the redo positions of the chunk's dimension before {@code generate} replays them. */
    @Inject(method = "generate", at = @At("HEAD"), require = 1)
    private void gtnhdet$traceReplay( // noqa: NAR130, NAR131
        Random rand, int chunkX, int chunkZ, World world, IChunkProvider generator, IChunkProvider provider,
        CallbackInfo ci) {
        final Map<?, ?> redoByChunk = deepslateRedoCache.get(world.provider.dimensionId);
        GenTrace.deepslateRedo(world, new GenTrace.Column(chunkX, chunkZ), redoByChunk);
    }
}
