package com.gtnhspeedrun.determinism.worldgen;

import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;

import net.minecraftforge.common.ChestGenHooks;

import com.gtnhspeedrun.determinism.GtnhDeterminism;

import cpw.mods.fml.common.event.FMLServerAboutToStartEvent;

/**
 * F9: loads the loot XML of TooMuchLoot 4.3.0 at the head of {@code loadAllWorlds}, so the chests of the spawn preload
 * and the chests generated later roll one table. {@code bonusChest} keeps the stock table until
 * {@link #installDeferredBonusChest()}. On TooMuchLoot 4.3.1 and later, TooMuchLoot loads the XML before
 * {@code loadAllWorlds}, and {@link #apply()} doesn't change a table.
 */
public final class EarlyLootTables {

    private static final String TML_MAIN = "dmillerw.tml.TooMuchLoot";
    private static final String TML_LOADER = "dmillerw.tml.data.chest.ChestLootLoader";

    /** Set by {@link #apply()}, consumed by the mixin on TooMuchLoot's own handler. Reset per server start. */
    private static boolean applied;

    /**
     * The same outcome as {@link #applied}, but latched rather than consumed — see {@link #isActive()}. Null until
     * {@link #apply()} has run at least once, which is the difference that matters: "not yet decided" and "decided
     * no" must not read alike to a caller choosing a loot table.
     */
    private static Boolean activeLatch;

    /** TooMuchLoot's {@code bonusChest}, held back until its own handler would have installed it. */
    private static ChestGenHooks deferredBonusChest;

    // set by apply(), true when the serverAboutToStart() handler of TooMuchLoot loaded the XML before loadAllWorlds
    private static boolean appliedByTooMuchLoot;

    private EarlyLootTables() {}

    /**
     * True exactly once per successful {@link #apply()}. Consuming resets the flag, so a later server start that
     * fails to apply early cannot accidentally suppress TooMuchLoot's own run.
     */
    public static synchronized boolean consumeApplied() {
        final boolean was = applied;
        applied = false;
        return was;
    }

    /**
     * Whether the spawn-preload split is actually closed, i.e. whether a cold boot's preload rolls the
     * post-TooMuchLoot table rather than the pre one. Read this, do not infer it.
     *
     * <p>
     * Exists for {@code WorldgenProbe}, whose warm slots replicate the spawn preload inside a live JVM and must
     * restore whichever table a real cold boot would have had. It used to decide that by
     * {@code Class.forName("…EarlyLootTables")}, which was right until {@code -Dgtnhdet.f9=false} existed: that flag
     * deliberately keeps the same jar on the classpath in both arms (see {@link #enabled()}), so class presence
     * stopped meaning F9 is on. A warm arm with the flag off would then restore the post table against a cold boot
     * that used pre — the 2.8.4 warm-slot contamination with the sign flipped, deterministic and so invisible to a
     * warm[A-&gt;A] self-test.
     *
     * <p>
     * The property alone would not be enough either. {@link #apply()} also leaves the split open when TooMuchLoot is
     * absent, reports {@code failed}, has no loot folder, or throws — every one of those is "cold preload rolls pre"
     * while the flag reads on. So this reports the measured outcome of the last {@link #apply()}, falling back to
     * the configured intent before the first one.
     *
     * <p>
     * Unlike {@link #consumeApplied()} this does not reset anything: that flag is the mixin's one-shot permission to
     * suppress TooMuchLoot's later run, and a second reader would steal it.
     */
    public static synchronized boolean isActive() {
        return activeLatch != null ? activeLatch : enabled();
    }

    /**
     * Puts the {@code bonusChest} category of TooMuchLoot from {@code deferredBonusChest} in the live table. Call in
     * the {@code FMLServerStartingEvent} handler of TooMuchLoot. In stock, {@code TooMuchLoot.serverStarting} of
     * version 4.3.0 writes the category to the live table. After that handler, {@code bonusChest} has the table of the
     * pack XML, and {@code /loot} reads that table.
     *
     * <p>
     * Consuming resets the held value, so a server start that never deferred cannot install a stale table from an
     * earlier one. A failure here leaves the pre-rewrite category in place, which is the stock-preserving
     * direction.
     */
    public static synchronized void installDeferredBonusChest() {
        final ChestGenHooks held = deferredBonusChest;
        deferredBonusChest = null;
        if (held == null) return;
        try {
            liveTable(Class.forName(TML_MAIN)).put(ChestGenHooks.BONUS_CHEST, held);
            GtnhDeterminism.LOG
                .info("bonusChest handed over to TooMuchLoot's table (rolls {}-{})", held.getMin(), held.getMax());
        } catch (Throwable t) {
            GtnhDeterminism.LOG.warn("Could not install TooMuchLoot's bonusChest: {}", t.toString());
        }
    }

    /**
     * {@code -Dgtnhdet.f9=false} restores stock ordering: nothing is applied early, {@link #consumeApplied()} stays
     * false, and TooMuchLoot's own handler runs untouched at {@code FMLServerStartingEvent}. Same jar in both arms
     * — the mixins still load and still bind at {@code require = 1}, so a binding failure is loud on both sides of
     * an A/B rather than silently turning one arm into a no-op. Same reasoning as {@code gtnhdet.orepin}.
     */
    private static boolean enabled() {
        return !"false".equalsIgnoreCase(System.getProperty("gtnhdet.f9"));
    }

    /**
     * Called from the {@code loadAllWorlds} head injectors; safe when TooMuchLoot is absent.
     *
     * <p>
     * The latch behind {@link #isActive()} is set here, in a {@code finally} over the whole body rather than at each
     * of the six exits, so the two cannot disagree about what happened however this method returns.
     */
    public static synchronized void apply() {
        try {
            applyInner();
        } finally {
            activeLatch = applied || appliedByTooMuchLoot;
        }
    }

    private static void applyInner() {
        applied = false;
        appliedByTooMuchLoot = false;
        deferredBonusChest = null;
        if (!enabled()) {
            GtnhDeterminism.LOG.info(
                "F9 disabled by -Dgtnhdet.f9=false — TooMuchLoot applies at its own time, spawn-preload "
                    + "split restored (stock behaviour)");
            return;
        }
        final Class<?> main;
        try {
            main = Class.forName(TML_MAIN);
        } catch (ClassNotFoundException notInstalled) {
            return; // no TooMuchLoot: there is no split to close
        }
        if (hasServerAboutToStartHandler(main)) {
            try {
                final Field failedField = main.getDeclaredField("failed");
                failedField.setAccessible(true);
                appliedByTooMuchLoot = !failedField.getBoolean(null);
            } catch (ReflectiveOperationException e) {
                GtnhDeterminism.LOG.warn("earlyLoot.failedFlagUnreadable error={}", e.toString());
            }
            GtnhDeterminism.LOG
                .info("earlyLoot.skipped reason=tooMuchLootAppliesBeforeWorldLoad applied={}", appliedByTooMuchLoot);
            return;
        }
        try {
            if (getStaticBoolean(main, "failed")) {
                GtnhDeterminism.LOG
                    .warn("TooMuchLoot reports failed=true; leaving its loot tables alone (spawn-region split stays)");
                return;
            }
            final File lootFolder = (File) getStatic(main, "lootFolder");
            if (lootFolder == null || !lootFolder.isDirectory()) {
                GtnhDeterminism.LOG.warn("TooMuchLoot loot folder missing — spawn-region loot split not closed");
                return;
            }
            final File[] entries = lootFolder.listFiles();
            if (entries == null || entries.length == 0) {
                // First run: TooMuchLoot writes default XML from chestGenCategories before loading. Let its own
                // handler do that; this boot keeps the stock split and the next one will not.
                GtnhDeterminism.LOG.warn(
                    "TooMuchLoot loot folder is empty (first run) — deferring to its own handler, "
                        + "spawn-region loot split stays for this boot");
                return;
            }

            final Class<?> loader = Class.forName(TML_LOADER);
            final Map<String, ChestGenHooks> live = liveTable(main);

            final ChestGenHooks bonusBefore = live.get(ChestGenHooks.BONUS_CHEST);

            final Method copy = loader.getMethod("copyLootTable", Map.class);
            final Object cache = copy.invoke(null, live);
            setStatic(main, "lootTableCache", cache);
            @SuppressWarnings("unchecked")
            final HashMap<String, ChestGenHooks> cacheMap = (HashMap<String, ChestGenHooks>) cache;
            setStatic(
                main,
                "chestGenCategories",
                cacheMap.keySet()
                    .toArray(new String[0]));

            loader.getMethod("loadFiles", File.class)
                .invoke(null, lootFolder);

            // The bonus chest is filled inside the WorldServer constructor, which is downstream of this injection
            // point but upstream of where TooMuchLoot itself applies, so stock rolls it pre-rewrite. Put the
            // pre-rewrite category back and hand TooMuchLoot's version to the mixin that runs at stock's timing.
            //
            // Prefer the original object over copyLootTable's deep copy. An OVERRIDE group putAlls a fresh
            // ChestGenHooks, leaving the one that was there untouched, so restoring it is byte-identical to stock;
            // the copy is not, because round-tripping an ItemStack's NBT through a new compound reorders its keys.
            // ADD and REMOVE mutate the live object in place instead of replacing it, and are detectable by the
            // reference being unchanged — only then is the copy the one true pre-rewrite snapshot.
            final ChestGenHooks bonusAfter = live.get(ChestGenHooks.BONUS_CHEST);
            if (bonusBefore != null && bonusAfter != null) {
                final boolean replaced = bonusAfter != bonusBefore;
                final ChestGenHooks preBonus = replaced ? bonusBefore : cacheMap.get(ChestGenHooks.BONUS_CHEST);
                if (preBonus != null) {
                    deferredBonusChest = bonusAfter;
                    live.put(ChestGenHooks.BONUS_CHEST, preBonus);
                    GtnhDeterminism.LOG.info(
                        "bonusChest held at its pre-rewrite table ({} entries rolling {}-{}, not {} rolling {}-{}) "
                            + "— stock fills the bonus chest during WorldServer construction, before TooMuchLoot "
                            + "applies{}",
                        entryCount(main, preBonus),
                        preBonus.getMin(),
                        preBonus.getMax(),
                        entryCount(main, bonusAfter),
                        bonusAfter.getMin(),
                        bonusAfter.getMax(),
                        replaced ? "" : " (via copy: TooMuchLoot mutated the category in place)");
                }
            }

            applied = true;

            final ChestGenHooks blacksmith = live.get("villageBlacksmith");
            GtnhDeterminism.LOG.info(
                "TooMuchLoot applied before world load — one loot table for the whole world "
                    + "({} categories cached; villageBlacksmith now rolls {}-{})",
                cacheMap.size(),
                blacksmith == null ? -1 : blacksmith.getMin(),
                blacksmith == null ? -1 : blacksmith.getMax());
        } catch (Throwable t) {
            applied = false;
            GtnhDeterminism.LOG
                .error("Could not apply TooMuchLoot before world load — spawn-region loot split not closed", t);
        }
    }

    private static boolean hasServerAboutToStartHandler(Class<?> main) {
        try {
            main.getMethod("serverAboutToStart", FMLServerAboutToStartEvent.class);
            return true;
        } catch (NoSuchMethodException e) {
            return false;
        }
    }

    /**
     * Entry count of one category, read through the {@code ChestGenHooks.contents} handle TooMuchLoot already made
     * accessible. For a log line only — {@code getItems} would need a {@code Random} and is not worth the risk.
     */
    private static int entryCount(Class<?> main, ChestGenHooks hooks) {
        try {
            return ((java.util.List<?>) ((Field) getStatic(main, "contents")).get(hooks)).size();
        } catch (Throwable t) {
            return -1;
        }
    }

    /**
     * Forge's own {@code ChestGenHooks.chestInfo} map, reached through the {@code Field} handle TooMuchLoot already
     * made accessible in its {@code preInit}. This is the live registry every {@code getInfo} call reads.
     */
    @SuppressWarnings("unchecked")
    private static Map<String, ChestGenHooks> liveTable(Class<?> main) throws Exception {
        final Field chestInfoF = (Field) getStatic(main, "chestInfo");
        return (Map<String, ChestGenHooks>) chestInfoF.get(ChestGenHooks.class);
    }

    private static Object getStatic(Class<?> cls, String name) throws Exception {
        final Field f = cls.getDeclaredField(name);
        f.setAccessible(true);
        return f.get(null);
    }

    private static boolean getStaticBoolean(Class<?> cls, String name) throws Exception {
        return Boolean.TRUE.equals(getStatic(cls, name));
    }

    private static void setStatic(Class<?> cls, String name, Object value) throws Exception {
        final Field f = cls.getDeclaredField(name);
        f.setAccessible(true);
        f.set(null, value);
    }
}
