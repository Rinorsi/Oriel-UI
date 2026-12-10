package dev.oriel.engine.script;

import dev.oriel.engine.Limits;
import dev.oriel.engine.dom.Document;
import dev.oriel.engine.testing.TestHost;
import org.junit.jupiter.api.Test;

import java.lang.ref.Reference;
import java.lang.ref.WeakReference;
import java.util.Map;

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
