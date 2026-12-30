package com.gtnhspeedrun.worldgenprobe;

import java.nio.file.Paths;

/** Count of finished seeds or chunk loads, for a program that runs the server. */
interface Progress extends AutoCloseable {

    Progress OFF = new Progress() {

        @Override
        public void increment() {}

        @Override
        public void close() {}
    };

    static Progress openForSeeds(int seedCount) {
        return open("", seedCount);
    }

    static Progress openForChunkLoads(long seed, int chunkLoadCount) {
        return open("\"seed\": " + seed + ", ", chunkLoadCount);
    }

    private static Progress open(String seedJson, int totalCount) {
        final String rawPath = System.getProperty("probe.progress");
        return rawPath == null ? OFF : new ProgressFile(Paths.get(rawPath), seedJson, totalCount);
    }

    void increment();

    @Override
    void close();
}
