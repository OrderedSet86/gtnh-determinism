package com.gtnhspeedrun.determinism.worldgen;

import java.util.List;
import java.util.Map;

import net.minecraft.block.Block;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Log lines for the oil, GT stone and deepslate trace mixins, one line per decision, so the logs of two walks diff line
 * by line after a sort.
 *
 * <pre>
 * [oiltrace] candidate=198,-180
 * [oiltrace] verdict candidate=167,-377 spawn=true centre=177,28,-368
 * [oiltrace] ground column=177,-368 y=69 above=minecraft:grass top=minecraft:dirt
 * [oiltrace] build centre=177,28,-368 radius=13 ground=69
 * [oiltrace] built centre=177,28,-368 writes=5341
 * [stonetrace] requester=11,-13 stone=gregtech:gt.blockgranites:0 seed=11,-14 dim=0 decision=killed
 * [gtqueue] enqueue chunk=11,-13 pending=0
 * [redotrace] generate chunk=18,-12 dim=0 replay=91: 12,-11=3 13,-11=9 12,-12=79
 * </pre>
 */
public final class GenTrace {

    public static final boolean OIL = Boolean.getBoolean("gtnhdet.oiltrace");
    public static final boolean STONE = Boolean.getBoolean("gtnhdet.stonetrace");
    public static final boolean DEEPSLATE = Boolean.getBoolean("gtnhdet.deepslatetrace");

    private static final Logger LOG = LogManager.getLogger("gtnhdeterminism");

    private static int oilWrites; // worldgen runs on the server thread only

    private GenTrace() {}

    public static void oilCandidate(int x, int z) {
        LOG.info("[oiltrace] candidate={},{}", x, z);
    }

    public static void oilVerdict(Column candidate, boolean spawn, Vec3 centre) {
        LOG.info(
            "[oiltrace] verdict candidate={},{} spawn={} centre={},{},{}",
            candidate.x(),
            candidate.z(),
            spawn,
            (int) centre.xCoord,
            (int) centre.yCoord,
            (int) centre.zCoord);
    }

    // getTopBlock() returns the y below the first solid block, or the y of the first fluid block
    public static void oilGround(World world, Column column, int groundY) {
        LOG.info(
            "[oiltrace] ground column={},{} y={} above={} top={}",
            column.x(),
            column.z(),
            groundY,
            nameBlock(world.getBlock(column.x(), groundY + 1, column.z())),
            nameBlock(world.getBlock(column.x(), groundY, column.z())));
    }

    public static void oilBuild(OilSphere sphere) {
        oilWrites = 0;
        LOG.info(
            "[oiltrace] build centre={},{},{} radius={} ground={}",
            sphere.x(),
            sphere.y(),
            sphere.z(),
            sphere.radius(),
            sphere.groundY());
    }

    public static void countOilWrite() {
        oilWrites++;
    }

    public static void oilBuilt(int x, int y, int z) {
        LOG.info("[oiltrace] built centre={},{},{} writes={}", x, y, z, oilWrites);
    }

    public static void stoneDecision(StoneDecision decision) {
        final long key = decision.key();
        LOG.info(
            "[stonetrace] requester={},{} stone={}:{} seed={},{} dim={} decision={}",
            decision.requester()
                .x(),
            decision.requester()
                .z(),
            nameBlock(decision.stone()),
            decision.meta(),
            signExtend28(key >> 28),
            signExtend28(key),
            (int) (key >>> 56),
            decision.label());
    }

    public static void gtEnqueue(int chunkX, int chunkZ, int pending) {
        LOG.info("[gtqueue] enqueue chunk={},{} pending={}", chunkX, chunkZ, pending);
    }

    /**
     * Log the deepslate redo positions of one dimension. The next call of {@code EtFuturumLateWorldGenerator.generate}
     * in the dimension replays the positions.
     *
     * @param redoByChunk the {@code deepslateRedoCache} entry of one dimension, from packed chunk to a list of packed
     *                    positions, or {@code null}
     */
    public static void deepslateRedo(World world, Column chunk, Map<?, ?> redoByChunk) {
        final StringBuilder replay = new StringBuilder();
        int total = 0;
        if (redoByChunk != null) {
            for (Map.Entry<?, ?> entry : redoByChunk.entrySet()) {
                final long packed = (Long) entry.getKey();
                final int count = entry.getValue() instanceof List<?>positions ? positions.size() : 0;
                total += count;
                replay.append(' ')
                    .append((int) packed)
                    .append(',')
                    .append((int) (packed >> 32))
                    .append('=')
                    .append(count);
            }
        }
        LOG.info(
            "[redotrace] generate chunk={},{} dim={} replay={}:{}",
            chunk.x(),
            chunk.z(),
            world.provider.dimensionId,
            total,
            replay);
    }

    // the key has the seed chunk's x and z in two 28-bit fields, and the dimension in bits 56 to 63
    private static int signExtend28(long field) {
        return (int) (field << 36 >> 36);
    }

    private static String nameBlock(Block block) {
        return Block.blockRegistry.getNameForObject(block);
    }

    /** A block column or a chunk, by x and z. */
    public record Column(int x, int z) {}

    /** The oil sphere that {@code buildOilStructure} places. */
    public record OilSphere(int x, int y, int z, int radius, int groundY) {}

    /** One change to {@code WorldgenStone.validStoneSeeds}, with the requester chunk. */
    public record StoneDecision(Column requester, Block stone, int meta, long key, String label) {}
}
