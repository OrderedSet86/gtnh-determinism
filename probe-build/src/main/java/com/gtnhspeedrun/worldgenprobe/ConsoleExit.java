package com.gtnhspeedrun.worldgenprobe;

import cpw.mods.fml.common.FMLCommonHandler;

/**
 * Exit of the server when the program that started the server closes stdin or dies.
 *
 * <p>
 * {@code -Dprobe.exitOnStdinEof=true} turns the exit on. The exit doesn't save the world. A server whose stdin is
 * {@code /dev/null} exits during the boot.
 */
final class ConsoleExit {

    private ConsoleExit() {}

    /** @throws IllegalStateException when the server doesn't have a console thread */
    static void exitWhenStdinCloses() {
        if (!Boolean.getBoolean("probe.exitOnStdinEof")) return;
        final Thread console = findConsoleThread();
        final Thread watcher = new Thread(() -> {
            try {
                // DedicatedServer's console thread ends at the end of stdin. A second reader of System.in would take
                // console commands from the console thread
                console.join();
            } catch (InterruptedException exception) {
                return;
            }
            WorldgenProbe.LOG.info("console.closed action=exit");
            // the server thread doesn't check for a shutdown request during a batch
            FMLCommonHandler.instance()
                .exitJava(0, true);
        }, "probe console exit");
        watcher.setDaemon(true);
        watcher.start();
    }

    private static Thread findConsoleThread() {
        // DedicatedServer.startServer() names the thread
        final String CONSOLE_THREAD_NAME = "Server console handler";
        for (final Thread thread : Thread.getAllStackTraces()
            .keySet()) {
            if (CONSOLE_THREAD_NAME.equals(thread.getName())) return thread;
        }
        throw new IllegalStateException(
            "-Dprobe.exitOnStdinEof=true needs the console thread of a dedicated server, and this JVM doesn't have one");
    }
}
