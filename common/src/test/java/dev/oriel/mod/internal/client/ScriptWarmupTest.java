package dev.oriel.mod.internal.client;

import dev.oriel.engine.html.HtmlParser;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ScriptWarmupTest {
    @Test
    void onlyExecutableStaticScriptReferencesAreDiscovered() {
        assertEquals(List.of("first.js", "second.js"), HtmlParser.externalScripts("""
                <!-- <script src="comment.js"></script> -->
                <template><script src="inert.js"></script></template>
                <script type="application/json" src="data.js"></script>
                <script>var ignored = '<script src="inline.js">';</script>
                <script src="first.js"></script>
                <textarea><script src="text.js"></script></textarea>
                <script type="module" src="second&#46;js"></script>
                <script src="first.js"></script>
                """));
    }

    @Test
    void generationOrAnEditedSourceRejectsTheWriteBeforeWatcherNotification() {
        var snapshot = new ClientScriptWarmup.Snapshot(5, "test:page.html", "original page", "test:source.js", "original script");
        var writes = new AtomicInteger();
        var before = Map.of("test:page.html", "original page", "test:source.js", "original script");
        snapshot.publish(writes::incrementAndGet, 6, before::get);
        snapshot.publish(writes::incrementAndGet, 5, Map.of("test:page.html", "original page", "test:source.js", "edited script")::get);
        snapshot.publish(writes::incrementAndGet, 5, Map.of("test:page.html", "edited page", "test:source.js", "original script")::get);
        assertEquals(0, writes.get());
        snapshot.publish(writes::incrementAndGet, 5, before::get);
        assertEquals(1, writes.get());
    }
}
