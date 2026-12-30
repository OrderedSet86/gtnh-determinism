package com.gtnhspeedrun.worldgenprobe;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Timer;
import java.util.TimerTask;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Writes the counts to the file of {@code -Dprobe.progress=<file>}.
 *
 * <p>
 * The prefilter counts seeds. A walk counts chunk loads, and the chunk loads of the spawn preload are part of the
 * count:
 *
 * <pre>
 *     {"done": 80, "total": 80}
 *     {"seed": 7777777, "done": 328, "total": 986}
 * </pre>
 */
final class ProgressFile implements Progress {

    private final Path path;
    private final String seedJson;
    private final int totalCount;
    private final AtomicInteger doneCount = new AtomicInteger();
    private final Timer timer = new Timer("probe progress", true);
    private boolean isClosed;

    ProgressFile(Path path, String seedJson, int totalCount) {
        final int WRITE_INTERVAL_MILLIS = 1000;
        this.path = path;
        this.seedJson = seedJson;
        this.totalCount = totalCount;
        timer.schedule(new TimerTask() {

            @Override
            public void run() {
                write();
            }
        }, 0, WRITE_INTERVAL_MILLIS);
    }

    @Override
    public void increment() {
        doneCount.incrementAndGet();
    }

    @Override
    public synchronized void close() {
        timer.cancel();
        write();
        isClosed = true;
    }

    private synchronized void write() {
        // Timer.cancel() doesn't stop a task that has started, and the file can belong to the next seed by then
        if (isClosed) return;
        final String json = "{" + seedJson + "\"done\": " + doneCount.get() + ", \"total\": " + totalCount + "}\n";
        final Path partPath = path.resolveSibling(path.getFileName() + ".part");
        try {
            Files.write(partPath, json.getBytes(StandardCharsets.UTF_8));
            Files.move(partPath, path, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException exception) {
            // Windows can't replace a file that another program has open. The next write has the newer count
            WorldgenProbe.LOG.debug("progress.unwritten path={}", path, exception);
        }
    }
}
