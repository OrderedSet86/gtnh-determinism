package com.gtnhspeedrun.worldgenprobe;

import net.minecraft.block.material.Material;
import net.minecraft.world.World;
import net.minecraft.world.gen.structure.StructureBoundingBox;
import net.minecraft.world.gen.structure.StructureVillagePieces;

import cpw.mods.fml.common.Loader;

/**
 * Predicts from virgin terrain which village pieces RWG2's water rule stops from building.
 *
 * <p>
 * The fix jar's {@code Rwg2VillageWaterMixin} skips a {@link StructureVillagePieces.Village} piece when the top block
 * of a column under the piece is water or ice in virgin terrain. The mixin reads the whole footprint of the piece, and
 * this class reads the same columns of the prefilter's virgin world.
 */
final class VillageWaterVeto {

    private static final boolean RULE_LOADED = Loader.isModLoaded("rwg2");

    private VillageWaterVeto() {}

    static boolean isVetoed(World world, Object piece, StructureBoundingBox box) {
        if (!(RULE_LOADED && piece instanceof StructureVillagePieces.Village)) return false;
        for (int z = box.minZ; z <= box.maxZ; z++) {
            for (int x = box.minX; x <= box.maxX; x++) {
                final int surfaceY = world.getPrecipitationHeight(x, z) - 1;
                final Material material = world.getBlock(x, surfaceY, z)
                    .getMaterial();
                if (material == Material.water || material == Material.ice) return true;
            }
        }
        return false;
    }
}
