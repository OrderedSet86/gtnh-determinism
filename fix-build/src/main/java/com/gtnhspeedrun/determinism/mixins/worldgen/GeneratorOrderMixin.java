package com.gtnhspeedrun.determinism.mixins.worldgen;

import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Redirect;

import com.gtnhspeedrun.determinism.worldgen.PendingSlices;

import cpw.mods.fml.common.IWorldGenerator;
import cpw.mods.fml.common.registry.GameRegistry;

/**
 * Forge sorts the world generators by weight alone. The order within one weight comes from a {@code HashSet} of objects
 * without a {@code hashCode()}, and differs between launches. In pack 2.9.2, 19 of 30 generators have weight 0.
 *
 * <p>
 * Generators of one weight sort by (is {@link PendingSlices.SliceApplier}, class name, registration order).
 */
@Mixin(value = GameRegistry.class, remap = false)
public class GeneratorOrderMixin {

    // Fether registers three generators of one class, so the class name leaves a tie
    @Redirect(
        method = "<clinit>",
        at = @At(value = "INVOKE", target = "Lcom/google/common/collect/Sets;newHashSet()Ljava/util/HashSet;"),
        require = 1)
    private static HashSet<IWorldGenerator> gtnhdet$keepRegistrationOrder() {
        return new LinkedHashSet<>();
    }

    @ModifyArg(
        method = "computeSortedGeneratorList",
        at = @At(value = "INVOKE", target = "Ljava/util/Collections;sort(Ljava/util/List;Ljava/util/Comparator;)V"),
        require = 1)
    private static Comparator<IWorldGenerator> gtnhdet$breakTies(Comparator<IWorldGenerator> byWeight) {
        // the deepslate pass of Et Futurum has the weight of SliceApplier, and would replace the stone of a dungeon
        // slice placed before the pass
        return byWeight.thenComparing(generator -> generator instanceof PendingSlices.SliceApplier)
            .thenComparing(
                generator -> generator.getClass()
                    .getName());
    }
}
