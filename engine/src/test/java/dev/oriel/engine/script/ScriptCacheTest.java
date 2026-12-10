package dev.oriel.engine.script;

import dev.oriel.engine.Limits;
import dev.oriel.engine.dom.Document;
import dev.oriel.engine.testing.TestHost;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.AfterEach;

import java.lang.ref.Reference;
import java.lang.ref.WeakReference;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ScriptCacheTest {
    private static final String TAGGED_PAGE = """
            <script>
                function tag(parts) { return parts; }
                const parts = tag`hello`;
            </script>
            """;

    @AfterEach
    void discardPrecompiledScripts() {
        RhinoPrecompiler.invalidate();
    }

    @Test
    void precompiledStaticAndLazyScriptsHitOnFirstOpen() throws ReflectiveOperationException {
        String page = "test:precompiled/index.html";
        String initial = "var history = ['main'];";
        String lazy = "history.push('details');";
        try (var worker = Executors.newSingleThreadExecutor()) {
            var staticWork = RhinoPrecompiler.prepare(page, "test:precompiled/main.js", initial);
            var lazyWork = RhinoPrecompiler.prepare(page, "test:precompiled/details.js", lazy);
            CompletableFuture.supplyAsync(staticWork, worker).join().run();
            // This cannot execute on the worker: the global declared by main.js does not exist yet.
            CompletableFuture.supplyAsync(lazyWork, worker).join().run();
        }
        closeAfterLoad("test:other.html", "<script>void 0;</script>");
        var entries = Map.copyOf(cache());
        var host = new TestHost().resource("test:precompiled/main.js", initial).resource("test:precompiled/details.js", lazy);
        var document = Document.parse(host, page, "<script src='main.js'></script>");
        try {
            assertEquals("[\"main\"]", document.scripts().evaluateToJson("history", "test:inspect.js"));
            document.scripts().evaluateToJson("""
                    const script = document.createElement('script');
                    script.setAttribute('src', './details.js');
                    document.head.appendChild(script);
                    """, "test:inspect.js");
            assertEquals("[\"main\",\"details\"]", document.scripts().evaluateToJson("history", "test:inspect.js"));
            assertEquals(2, cache().size());
            cache().forEach((key, value) -> assertSame(entries.get(key), value, "execution must reuse the precompiled cache entry"));
        } finally {
            document.close();
        }
    }

    @Test
    void invalidationRejectsOutstandingPrecompilationAndCompilesNewSource() throws ReflectiveOperationException {
        String page = "test:edited.html";
        String name = "test:edited.js";
        var stale = RhinoPrecompiler.prepare(page, name, "var version = 1;").get();
        RhinoPrecompiler.invalidate();
        var before = Map.copyOf(cache());
        stale.run();
        assertEquals(before, cache());
        var document = Document.parse(new TestHost().resource(name, "var version = 2;"), page, "<script src='edited.js'></script>");
        try {
            assertEquals("2", document.scripts().evaluateToJson("version", "test:inspect.js"));
        } finally {
            document.close();
        }
    }

    @Test
    void backticksStayIneligibleForBackgroundCompilation() {
        assertNull(RhinoPrecompiler.prepare("test:literal.html", "test:literal.js", "tag`test`"));
    }

    @Test
    void precompiledResultsYieldAtTheHeapWatermark() throws ReflectiveOperationException {
        String page = "test:pressure.html";
        String name = "test:pressure.js";
        var write = RhinoPrecompiler.prepare(page, name, "void 0;").get();
        var limits = Limits.current();
        try {
            Limits.setCurrent(limits.with("heapLimitPercent", 1));
            write.run();
            assertTrue(cache().isEmpty(), "publication drops the result under pressure");
            assertNull(RhinoPrecompiler.prepare(page, name, "void 0;"));
        } finally {
            Limits.setCurrent(limits);
        }
    }

    @Test
    void taggedTemplateCallSitesBelongToEachDocument() {
        var first = new TestHost().load(TAGGED_PAGE);
        try {
            first.eval("Array.prototype.owner = 'first'");
            var second = new TestHost().load(TAGGED_PAGE);
            try {
                assertEquals("true", second.eval("Object.getPrototypeOf(parts) === Array.prototype"));
                assertEquals("undefined", second.eval("parts.owner"));
                assertEquals("first", first.eval("parts.owner"));
            } finally {
                second.doc.close();
            }
        } finally {
            first.doc.close();
        }
    }

    @Test
    void taggedTemplateCacheDoesNotRetainAClosedDocument() throws InterruptedException {
        var closed = closedTaggedDocument();
        var reopened = new TestHost().load(TAGGED_PAGE);
        try {
            for (int attempt = 0; attempt < 20 && !closed.refersTo(null); attempt++) {
                System.gc();
                Thread.sleep(25);
            }
            assertTrue(closed.refersTo(null), "the closed document should be collected while its URL is still open");
            Reference.reachabilityFence(reopened);
        } finally {
            reopened.doc.close();
        }
    }

    @Test
    void warmupPreservesTheCachedPlayerPage() throws ReflectiveOperationException {
        String pageUrl = "test:reopen.html";
        String html = "<script>var value = 17;</script>";
        closeAfterLoad(pageUrl, html);
        var cached = Map.copyOf(cache());
        Object owner = cacheField("cachedPage");
        assertEquals(1, cached.size());

        closeAfterLoad("oriel:warmup", "<script>void 0;</script>");
        assertSame(owner, cacheField("cachedPage"));
        closeAfterLoad(pageUrl, html);
        assertEquals(cached, cache(), "the same compiled script should survive warmup and be reused on reopen");
    }

    @Test
    void heapExhaustionClearsAllCacheState() throws ReflectiveOperationException {
        closeAfterLoad("test:cached.html", "<script>void 0;</script>");
        assertEquals(1, cache().size());
        assertTrue((int) cacheField("cachedChars") > 0);
        var compiledBeforePressure = RhinoPrecompiler.prepare("test:idle.html", "test:idle.js", "void 1;").get();

        var constrained = new TestHost().recordErrors().load("");
        try {
            System.gc();
            // A JSON evaluation never accesses the cache, so it can only be cleared by the heap guard.
            Sandbox.run(Limits.DEFAULTS.with("heapLimitPercent", 1), false,
                    cx -> constrained.doc.scripts().evaluateToJson("1", "test:heap.js"));
            assertInstanceOf(OutOfMemoryError.class, constrained.doc.error());
            assertTrue(cache().isEmpty());
            assertEquals(0, cacheField("cachedChars"));
            assertNull(cacheField("cachedPage"));
            compiledBeforePressure.run();
            assertTrue(cache().isEmpty(), "outstanding work must not repopulate the cache after a heap stop");
        } finally {
            constrained.doc.close();
        }
    }

    private static WeakReference<Document> closedTaggedDocument() {
        var first = new TestHost().load(TAGGED_PAGE);
        first.doc.close();
        return new WeakReference<>(first.doc);
    }

    private static void closeAfterLoad(String url, String html) {
        var document = Document.parse(new TestHost(), url, html);
        document.close();
    }

    private static Map<?, ?> cache() throws ReflectiveOperationException {
        return (Map<?, ?>) cacheField("SCRIPTS");
    }

    private static Object cacheField(String name) throws ReflectiveOperationException {
        var field = RhinoScriptRuntime.class.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(null);
    }
}
