// SPDX-License-Identifier: GPL-3.0-only
//
// gtnhdet$hasWater() is adapted from RWG2, https://github.com/GTNewHorizons/Realistic-World-Gen-2
package com.gtnhspeedrun.determinism.mixins.worldgen;

import net.minecraft.block.material.Material;
import net.minecraft.world.World;
import net.minecraft.world.gen.structure.StructureBoundingBox;
import net.minecraft.world.gen.structure.StructureComponent;
import net.minecraft.world.gen.structure.StructureVillagePieces;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.gtnhspeedrun.determinism.GtnhDeterminism;
import com.gtnhspeedrun.determinism.worldgen.TerrainOracle;

import cpw.mods.fml.common.Loader;

/**
 * RWG2's {@code MixinStructureVillagePiecesVillage} skips a village piece when the top block of a column under the
 * piece is water or ice. RWG2 reads the live world inside the population window of each chunk. Eight RWG2 biomes add
 * surface ponds during population, and a pond can reach into the population window of the next chunk, so whether RWG2
 * builds the piece depends on which chunk was populated first.
 *
 * <p>
 * {@link #gtnhdet$virginWaterRule} returns -1 for a piece with water or ice anywhere in the virgin terrain under the
 * footprint of the piece. For every other piece, {@link #gtnhdet$virginWaterRule} returns the vanilla average ground
 * level, and RWG2's live check doesn't run. {@code -Dgtnhdet.rwg2villagewater=false} restores RWG2's check.
 */
@Mixin(value = StructureVillagePieces.Village.class, priority = 900)
public abstract class Rwg2VillageWaterMixin extends StructureComponent {

    private static final boolean gtnhdet$ON = Loader.isModLoaded("rwg2")
        && !"false".equals(System.getProperty("gtnhdet.rwg2villagewater"));

    // RWG2's callback is at the head of the same method, and RWG2's mixin has the default priority. Mixins with a lower
    // priority are applied earlier, and the HEAD callback from the earlier mixin runs first. So this callback returns
    // before RWG2's live read
    @Inject(method = "getAverageGroundLevel", at = @At("HEAD"), cancellable = true)
    private void gtnhdet$virginWaterRule(World world, StructureBoundingBox generationBounds,
        CallbackInfoReturnable<Integer> callback) {
        if (!gtnhdet$ON) return;
        final boolean virginWindowWet = gtnhdet$hasWater(world, this.boundingBox, generationBounds, false);
        final boolean liveWindowWet = gtnhdet$hasWater(world, this.boundingBox, generationBounds, true);
        if (virginWindowWet != liveWindowWet) {
            GtnhDeterminism.LOG.debug(
                "rwg2villagewater.differs piece={} box={} window={} virginWet={} liveWet={}",
                getClass().getSimpleName(),
                this.boundingBox,
                generationBounds,
                virginWindowWet,
                liveWindowWet);
        }
        final boolean wet = gtnhdet$hasWater(world, this.boundingBox, null, false);
        callback.setReturnValue(wet ? -1 : gtnhdet$averageGroundLevel(world, generationBounds));
    }

    /**
     * Return true when the top block of a column of the footprint is water or ice. RWG2's test reads the same block.
     * The test reads the columns inside {@code window}, or the whole footprint when {@code window} is null.
     * {@code live} selects the live world, and otherwise the test reads virgin terrain.
     */
    private static boolean gtnhdet$hasWater(World world, StructureBoundingBox footprint, StructureBoundingBox window,
        boolean live) {
        for (int z = footprint.minZ; z <= footprint.maxZ; z++) {
            for (int x = footprint.minX; x <= footprint.maxX; x++) {
                if (window != null && !window.isVecInside(x, 64, z)) continue;
                final Material material = (live ? world.getBlock(x, world.getPrecipitationHeight(x, z) - 1, z)
                    : TerrainOracle.precipitationSurfaceBlock(world, x, z)).getMaterial();
                if (material == Material.water || material == Material.ice) return true;
            }
        }
        return false;
    }

    /** The body of vanilla {@code getAverageGroundLevel}, which the cancelled callback skips. */
    private int gtnhdet$averageGroundLevel(World world, StructureBoundingBox window) {
        int sum = 0;
        int count = 0;
        for (int z = this.boundingBox.minZ; z <= this.boundingBox.maxZ; z++) {
            for (int x = this.boundingBox.minX; x <= this.boundingBox.maxX; x++) {
                if (!window.isVecInside(x, 64, z)) continue;
                sum += Math.max(world.getTopSolidOrLiquidBlock(x, z), world.provider.getAverageGroundLevel());
                count++;
            }
        }
        return count == 0 ? -1 : sum / count;
    }
}
