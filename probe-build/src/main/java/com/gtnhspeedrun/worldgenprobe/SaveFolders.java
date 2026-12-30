package com.gtnhspeedrun.worldgenprobe;

import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.List;

import javax.annotation.Nullable;

import net.minecraft.server.MinecraftServer;

/**
 * Save folders of a warm run, which deletes the world of a seed before the next seed.
 *
 * <p>
 * Windows can't delete a file while a mod has the file open or mapped. AE2 maps the compass file of a world, and the
 * mapping lasts until the garbage collector frees the buffer. When a delete fails, {@link #replace} sets a new save
 * folder on the server, and deletes the earlier folders at a later call.
 */
final class SaveFolders {

    private final List<Path> undeletedFolders = new ArrayList<>();
    @Nullable
    private String bootFolderName;

    /** Delete the save folder of the server. The save folder of the server doesn't exist after this call. */
    void replace(MinecraftServer server) throws IOException {
        if (bootFolderName == null) bootFolderName = server.getFolderName();
        for (final Path folder : new ArrayList<>(undeletedFolders)) {
            deleteAndCollectFailures(folder);
            if (!Files.exists(folder)) undeletedFolders.remove(folder);
        }

        final Path current = Paths.get(server.getFolderName());
        final List<IOException> failures = deleteAndCollectFailures(current);
        if (!Files.exists(current)) return;
        undeletedFolders.add(current);
        server.setFolderName(chooseFolderName());
        WorldgenProbe.LOG.warn(
            "savefolder.undeleted folder={} files={} next={} first={}",
            current,
            failures.size(),
            server.getFolderName(),
            failures.isEmpty() ? "none"
                : failures.get(0)
                    .toString());
    }

    private static List<IOException> deleteAndCollectFailures(Path folder) throws IOException {
        final List<IOException> failures = new ArrayList<>();
        if (!Files.exists(folder)) return failures;
        Files.walkFileTree(folder, new SimpleFileVisitor<Path>() {

            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) {
                return delete(file);
            }

            @Override
            public FileVisitResult postVisitDirectory(Path directory, IOException listingFailure) {
                return delete(directory);
            }

            private FileVisitResult delete(Path path) {
                try {
                    Files.delete(path);
                } catch (IOException exception) {
                    WorldgenProbe.LOG.debug("savefolder.file.undeleted path={}", path, exception);
                    failures.add(exception);
                }
                return FileVisitResult.CONTINUE;
            }
        });
        return failures;
    }

    /** Reuse the name of a folder from an earlier run when the delete of the folder succeeds. */
    private String chooseFolderName() throws IOException {
        int number = 1;
        while (true) {
            final String name = bootFolderName + "-probe" + number;
            deleteAndCollectFailures(Paths.get(name));
            if (!Files.exists(Paths.get(name))) return name;
            number++;
        }
    }
}
