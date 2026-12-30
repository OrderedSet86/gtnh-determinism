package com.gtnhspeedrun.worldgenprobe;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.StringJoiner;

import javax.annotation.Nullable;

/**
 * Measured value of each prefilter gate of one seed.
 *
 * <p>
 * A gate compares one value of the seed with the limit of the gate, such as the distance to the nearest village. A kill
 * row has the value of the gate that killed the seed. With {@code -Dprobe.prefilter.measure=true}, a gate doesn't kill
 * the seed, and the row has the value of each gate of the run in {@code gates}:
 *
 * <pre>
 *     {"seed": 2701063110423807796, "kill": "village", "value": 49}
 *     {"seed": -5090009733490601899, ..., "gates": {"village": 17, "villagepiece": 361.3488619049464, "tower": null}}
 * </pre>
 *
 * A value is {@code null} when the scan of the gate doesn't have a candidate. When the stage of a gate fails or doesn't
 * run, {@code gates} doesn't have the gate.
 */
final class GateValues {

    static final boolean IS_MEASURING = Boolean.getBoolean("probe.prefilter.measure");

    private final long seed;
    private final Map<Gate, String> valueJsonByGate = new LinkedHashMap<>();

    GateValues(long seed) {
        this.seed = seed;
    }

    @Nullable
    String createKillRow(Gate gate, boolean isPassed, String valueJson) {
        return createKillRow(gate, isPassed, valueJson, "");
    }

    /**
     * In measure mode, record the value and return null.
     *
     * @param extraFieldsJson further fields of the kill row, such as {@code , "islands": 3}
     * @return null when the prefilter goes on to the next stage
     */
    @Nullable
    String createKillRow(Gate gate, boolean isPassed, String valueJson, String extraFieldsJson) {
        if (IS_MEASURING) {
            valueJsonByGate.put(gate, valueJson);
            return null;
        }
        if (isPassed) return null;
        return "{\"seed\": " + seed
            + ", \"kill\": \""
            + gate.jsonName()
            + "\", \"value\": "
            + valueJson
            + extraFieldsJson
            + "}";
    }

    boolean isMeasured(Gate gate) {
        return valueJsonByGate.containsKey(gate);
    }

    String toJson() {
        final StringJoiner gates = new StringJoiner(", ", "{", "}");
        valueJsonByGate.forEach((gate, valueJson) -> gates.add("\"" + gate.jsonName() + "\": " + valueJson));
        return gates.toString();
    }

    static String formatBlocks(double blocks) {
        return Double.isInfinite(blocks) ? "null" : Double.toString(blocks);
    }

    static String formatChunks(int chunks) {
        return chunks == Integer.MAX_VALUE ? "null" : Integer.toString(chunks);
    }

    /** Returns a Chebyshev distance in chunks, or {@link Integer#MAX_VALUE} when the list is empty. */
    static int computeNearestToOrigin(Iterable<int[]> chunkPositions) {
        int nearest = Integer.MAX_VALUE;
        for (final int[] position : chunkPositions) {
            nearest = Math.min(nearest, Math.max(Math.abs(position[0]), Math.abs(position[1])));
        }
        return nearest;
    }

    /** The {@code kill} field of the stored sweeps has the name in lower case. */
    enum Gate {

        MINESHAFTTRIG,
        ROGUETRIG,
        VILLAGE,
        PIECES,
        SLIMEBAND,
        SLIMEHOUSE,
        METEORVOL,
        CLIFFHOUSE,
        WATER,
        VILLAGEPIECE,
        STEEL,
        WITCHERYCIRCLE,
        DUNGEON,
        ENCHANT,
        TOWER,
        TOOLLOOT,
        BIOMEREGION;

        String jsonName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }
}
