package dev.oriel.mod.internal.client;

import dev.oriel.engine.host.Urls;
import dev.oriel.engine.html.HtmlParser;
import dev.oriel.engine.script.RhinoPrecompiler;
import dev.oriel.mod.internal.Constants;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

import java.util.Arrays;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.function.Function;
import java.util.function.Supplier;

/** Captures and validates snapshots on the client thread. Only the compiler work reaches the worker. */
public final class ClientScriptWarmup {
    private static final LinkedHashMap<String, List<String>> PAGES = new LinkedHashMap<>();
    private static final Executor WORKER = Executors.newSingleThreadExecutor(work -> {
        var thread = new Thread(work, "Oriel script precompiler");
        thread.setDaemon(true);
        thread.setPriority(Thread.MIN_PRIORITY);
        return thread;
    });

    private static long reloadGeneration;
    private static Iterator<String> pages = Collections.emptyIterator();
    private static Iterator<String> sources = Collections.emptyIterator();
    private static boolean restart = true;
    private static String pageUrl;
    private static String markup;
    private static @Nullable InFlight active;

    private ClientScriptWarmup() {}

    public static void register(String url, String... extraScripts) {
        if (!isResource(url)) throw new IllegalArgumentException("Not a local page resource ID: " + url);
        var extras = Arrays.stream(extraScripts).map(extra -> {
            String resolved = Urls.resolve(url, extra);
            if (extra.isEmpty() || !isResource(resolved))
                throw new IllegalArgumentException("Not a local script resource ID: " + extra);
            return resolved;
        }).toList();
        var merged = new LinkedHashSet<>(PAGES.getOrDefault(url, List.of()));
        merged.addAll(extras);
        var scripts = List.copyOf(merged);
        if (!Objects.equals(PAGES.put(url, scripts), scripts)) restart = true;
    }

    static void invalidate() {
        if (PAGES.isEmpty()) return;
        reloadGeneration++;
        RhinoPrecompiler.invalidate();
        restart = true;
        markup = null;
        sources = Collections.emptyIterator();
        if (active != null && active.snapshot() != null) {
            // Wait for the occupied worker without retaining a discarded text snapshot or compiler result.
            active = new InFlight(null, active.result().thenApply(result -> null));
        }
    }

    static void tick() {
        if (active != null) {
            if (!active.result().isDone()) return;
            InFlight done = active;
            active = null;
            if (done.snapshot() != null) {
                done.snapshot().publish(done.result().join(), reloadGeneration, OrielResources::snapshotText);
            }
            return;
        }
        if (restart) {
            restart = false;
            pages = List.copyOf(PAGES.keySet()).iterator();
            sources = Collections.emptyIterator();
        }
        if (!sources.hasNext()) {
            markup = null;
            if (pages.hasNext()) startPage(pages.next());
            return;
        }
        String name = sources.next();
        String source = OrielResources.snapshotText(name);
        if (source == null) return;
        Supplier<Runnable> work = RhinoPrecompiler.prepare(pageUrl, name, source);
        if (work == null) return;
        var snapshot = new Snapshot(reloadGeneration, pageUrl, markup, name, source);
        var result = CompletableFuture.supplyAsync(work, WORKER).exceptionally(error -> {
            Constants.LOG.debug("Oriel could not precompile {}", name, error);
            return null;
        });
        active = new InFlight(snapshot, result);
    }

    private static void startPage(String url) {
        pageUrl = url;
        markup = OrielResources.snapshotText(url);
        if (markup == null) return;
        var scripts = new LinkedHashSet<String>();
        for (String src : HtmlParser.externalScripts(markup)) {
            String resolved = Urls.resolve(url, src);
            if (isResource(resolved)) scripts.add(resolved);
        }
        scripts.addAll(PAGES.get(url));
        sources = scripts.iterator();
    }

    private static boolean isResource(String url) {
        Identifier id = Identifier.tryParse(url);
        if (id == null || !id.toString().equals(url) || id.getNamespace().isEmpty()) return false;
        return Arrays.stream(id.getPath().split("/", -1)).noneMatch(part -> part.isEmpty() || part.equals(".") || part.equals(".."));
    }

    record Snapshot(long generation, String page, String markup, String name, String source) {
        void publish(@Nullable Runnable write, long currentGeneration, Function<String, @Nullable String> read) {
            // An exact text comparison also covers edits before the source watcher has noticed them.
            if (write != null && generation == currentGeneration && source.equals(read.apply(name)) && markup.equals(read.apply(page)))
                write.run();
        }
    }

    private record InFlight(@Nullable Snapshot snapshot, CompletableFuture<Runnable> result) {}
}
