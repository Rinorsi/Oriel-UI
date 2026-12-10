package dev.oriel.mod.internal.client;

import dev.oriel.engine.diag.PageOpenTiming;
import dev.oriel.engine.dom.Document;
import dev.oriel.engine.host.FontMetrics;
import dev.oriel.engine.host.Host;
import dev.oriel.engine.script.ScriptRuntime;
import dev.oriel.engine.script.Scripting;
import dev.oriel.mod.internal.Constants;
import dev.oriel.mod.internal.client.render.Layers;
import dev.oriel.mod.internal.client.render.SdfRenderState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;

import java.lang.ref.WeakReference;
import java.util.concurrent.CompletableFuture;

/** Starts independent engine warm-up off-thread and staggers GPU work on idle client ticks. */
final class ClientWarmup {
    private static final int WAIT_TICKS = 30;
    private static final int SCRIPT_WAIT_TICKS = 60;
    private static final boolean ENABLED = Boolean.parseBoolean(System.getProperty("oriel.prewarm", "true"));
    private static WeakReference<ClientLevel> level = new WeakReference<>(null);
    private static boolean joinedWorld;
    private static CompletableFuture<Void> engineWarmup;
    private static boolean shapesDone;
    private static boolean layersDone;
    private static int idleTicks;

    private ClientWarmup() {}

    static void reload() {
        idleTicks = 0;
        shapesDone = false;
        layersDone = false;
        ClientScriptWarmup.invalidate();
    }

    static void tick(Minecraft minecraft) {
        if (!ENABLED) return;
        ClientLevel current = minecraft.level;
        if (joinedWorld != (current != null) || level.get() != current) {
            joinedWorld = current != null;
            level = new WeakReference<>(current);
            reload();
        }
        if (current == null || minecraft.player == null || McClient.screen() != null || McClient.loadingOverlay()) {
            idleTicks = 0;
            return;
        }
        if (idleTicks < SCRIPT_WAIT_TICKS) idleTicks++;
        if (idleTicks < WAIT_TICKS) return;
        if (engineWarmup == null) {
            engineWarmup = CompletableFuture.runAsync(ClientWarmup::engine).exceptionally(error -> {
                Constants.LOG.debug("Oriel could not prewarm the page engine", error);
                return null;
            });
        }
        if (!shapesDone) {
            SdfRenderState.available();
            shapesDone = true;
        } else if (!layersDone) {
            layersDone = Layers.warmNext();
        }
        if (idleTicks >= SCRIPT_WAIT_TICKS && engineWarmup.isDone()) ClientScriptWarmup.tick();
    }

    private static void engine() {
        long start = PageOpenTiming.start();
        // No Minecraft resources, player, world or real page controller may be used by the worker.
        Host host = new Host() {
            private final FontMetrics fonts = (text, font) -> text.length() * font.size();

            @Override public FontMetrics fonts() { return fonts; }
            @Override public String loadText(String url) { return null; }
            @Override public ScriptRuntime createScriptRuntime(Document doc) { return Scripting.rhino().apply(doc); }
        };
        Document document = Document.parse(host, "oriel:warmup", """
                <style>body { color: white }</style><p>Oriel</p><script>void 0;</script>
                """);
        try {
            document.frame(0);
        } finally {
            document.close();
            PageOpenTiming.end(start, "engine-prewarm", "oriel");
        }
    }
}
