package com.gtnhspeedrun.determinism.mixins.worldgen;

import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.gtnhspeedrun.determinism.worldgen.GenTrace;

/**
 * Diagnostic for GT New Horizons core mod oil: log each decision of {@code OilGeneratorFix} with no change to the
 * world. Registered only with {@code -Dgtnhdet.oiltrace=true}. {@code OilGenPinMixin} counts the sphere writes.
 */
@Mixin(targets = "com.dreammaster.modfixes.oilgen.OilGeneratorFix", remap = false)
public class OilGenTraceMixin {

    /** Log the candidate position. */
    @Inject(method = "generateOil", at = @At("HEAD"), require = 1)
    private void gtnhdet$traceCandidate( // noqa: NAR130, NAR131
        World world, Random rand, int x, int z, boolean testFirst, CallbackInfo ci) {
        GenTrace.oilCandidate(x, z);
    }

    /** Log whether the candidate spawns a deposit, and the sphere centre. */
    @Inject(method = "shouldSpawnOil", at = @At("RETURN"), require = 1)
    private void gtnhdet$traceVerdict( // noqa: NAR130, NAR131
        World world, Random rand, int x, int z, Vec3 centre, CallbackInfoReturnable<Boolean> cir) {
        GenTrace.oilVerdict(new GenTrace.Column(x, z), cir.getReturnValue(), centre);
    }

    /** Log the ground level of the spout column. */
    @Inject(method = "getTopBlock", at = @At("RETURN"), require = 1)
    private void gtnhdet$traceGround( // noqa: NAR130, NAR131
        World world, int x, int z, CallbackInfoReturnable<Integer> cir) {
        GenTrace.oilGround(world, new GenTrace.Column(x, z), cir.getReturnValue());
    }

    /** Log the sphere about to be placed, and reset the write count. */
    @Inject(method = "buildOilStructure", at = @At("HEAD"), require = 1)
    private void gtnhdet$traceBuild( // noqa: NAR130, NAR131
        World world, Random rand, int x, int y, int z, int radius, int groundY, Block oil, boolean checkLocation,
        CallbackInfo ci) {
        GenTrace.oilBuild(new GenTrace.OilSphere(x, y, z, radius, groundY));
    }

    /** Log the number of sphere and spout writes. */
    @Inject(method = "buildOilStructure", at = @At("RETURN"), require = 1)
    private void gtnhdet$traceBuilt( // noqa: NAR130, NAR131
        World world, Random rand, int x, int y, int z, int radius, int groundY, Block oil, boolean checkLocation,
        CallbackInfo ci) {
        GenTrace.oilBuilt(x, y, z);
    }
}
