package com.gtnhspeedrun.determinism.mixins.worldgen;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.gtnhspeedrun.determinism.GtnhDeterminism;
import com.gtnhspeedrun.determinism.worldgen.EarlyLootTables;

import cpw.mods.fml.common.event.FMLServerStartingEvent;

/**
 * F9 second half: suppress TooMuchLoot's own application once {@link EarlyLootTables} has already run it.
 *
 * <p>
 * This is required for correctness, not tidiness. {@code ChestLootLoader.loadFiles} applies three loading modes.
 * {@code OVERRIDE} is idempotent — it {@code putAll}s freshly built {@code ChestGenHooks} objects into the static
 * registry, so a second pass produces the same table. {@code ADD} is not: it calls
 * {@code ChestGenHooks.getInfo(category).addItem(...)} against the live table, so a second pass duplicates every
 * added entry and silently doubles those items' weights. GTNH daily-707 ships 16 groups, all {@code OVERRIDE}, but
 * a pack or user XML using {@code ADD} would be corrupted by a double application.
 *
 * <p>
 * {@code gtnhdet$skipDuplicateApply} registers the {@code /loot} command through
 * {@code FMLServerStartingEvent.registerServerCommand}. {@link EarlyLootTables#consumeApplied()} returns false when
 * {@link EarlyLootTables#apply()} didn't load the XML, and then the stock handler runs.
 *
 * <p>
 * On TooMuchLoot 4.3.1 and later, {@link EarlyLootTables} doesn't apply the XML, and the stock handler runs.
 *
 * <p>
 * This is also where the deferred {@code bonusChest} changes over. {@link EarlyLootTables} holds TooMuchLoot's
 * version back so the bonus chest — filled inside the {@code WorldServer} constructor, which stock reaches before
 * this event — rolls the pre-rewrite table it has always rolled. Installing it here rather than never means the
 * category is exactly as stock leaves it from this moment on.
 */
@Mixin(targets = "dmillerw.tml.TooMuchLoot", remap = false)
public class TooMuchLootServerStartingMixin {

    @Inject(method = "serverStarting", at = @At("HEAD"), cancellable = true, require = 1)
    private void gtnhdet$skipDuplicateApply(FMLServerStartingEvent event, CallbackInfo ci) {
        if (!EarlyLootTables.consumeApplied()) return;
        EarlyLootTables.installDeferredBonusChest();
        try {
            event.registerServerCommand(
                (net.minecraft.command.ICommand) Class.forName("dmillerw.tml.command.CommandChestLoot")
                    .getConstructor()
                    .newInstance());
        } catch (Throwable t) {
            GtnhDeterminism.LOG.warn("Could not register TooMuchLoot's /loot command: {}", t.toString());
        }
        GtnhDeterminism.LOG.info("TooMuchLoot already applied before world load — skipping its duplicate run");
        ci.cancel();
    }
}
