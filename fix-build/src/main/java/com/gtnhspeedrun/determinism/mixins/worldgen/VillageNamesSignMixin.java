package com.gtnhspeedrun.determinism.mixins.worldgen;

import java.util.Objects;
import java.util.Random;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * In VillageNames' new village generator, {@code StructureVillageVN.generateSignContents} draws the top line of a
 * village name sign from a {@code new Random()}. The top line is a phrase such as "Welcome to", "Village of", or
 * "Town:". The JVM seeds that {@code Random} from the clock, so one village gets a different sign on each launch. This
 * mixin seeds the {@code Random} from the three parts of the village name. The name is drawn from a {@code Random}
 * seeded with the world seed and the position of the village.
 */
@Mixin(targets = "astrotibs.villagenames.village.StructureVillageVN", remap = false)
public class VillageNamesSignMixin {

    @Redirect(method = "generateSignContents", at = @At(value = "NEW", target = "java/util/Random"), require = 1)
    private static Random gtnhdet$nameSeededRandom(String namePrefix, String nameRoot, String nameSuffix) {
        return new Random(Objects.hash(namePrefix, nameRoot, nameSuffix));
    }
}
