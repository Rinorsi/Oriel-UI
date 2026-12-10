package dev.oriel.engine.script;

import dev.oriel.engine.Limits;
import dev.oriel.engine.diag.PageOpenTiming;
import dev.oriel.engine.dom.Document;
import dev.oriel.engine.dom.Element;
import dev.oriel.engine.event.Event;
import dev.oriel.shadow.rhino.Callable;
import dev.oriel.shadow.rhino.Context;
import dev.oriel.shadow.rhino.EvaluatorException;
import dev.oriel.shadow.rhino.JavaScriptException;
import dev.oriel.shadow.rhino.RhinoException;
import dev.oriel.shadow.rhino.Script;
import dev.oriel.shadow.rhino.Scriptable;
import dev.oriel.shadow.rhino.ScriptableObject;
import dev.oriel.shadow.rhino.Undefined;

import java.lang.ref.SoftReference;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * The Rhino-backed {@link ScriptRuntime}: one sandboxed global scope per document holding the DOM bindings, the
 * {@code oriel} API and the template engine.
 *
 * <p>Every call from Java into scripts is an <em>entry</em> ({@link #enter}): scripts, inline handlers, listeners,
 * timers, animation frames, host messages and template events. An entry runs inside the {@link Sandbox} budget,
 * reports errors to the document instead of throwing them, and when the outermost entry finishes it drains
 * microtasks (promise jobs, {@code queueMicrotask}). Each outermost entry marks the templates for re-rendering,
 * which happens once per frame in {@link #beforeRestyle}: the DOM reflects state changes at the next frame, as with
 * Vue's {@code nextTick} ({@code oriel.nextTick(fn)} runs {@code fn} after that update).
 *
 * <p>An entry that runs out of budget, or overflows the Java stack, is reported and the page keeps going; after
 * {@link Limits#maxBudgetOverruns} such entries the document is stopped, so a page whose timers keep running out of
 * budget cannot hold the game at one frame a second. An entry that finds the heap nearly full stops the document at
 * once, which lets go of what the page built.
 */
final class RhinoScriptRuntime implements ScriptRuntime {
    private static final int INLINE_HANDLER_CACHE = 256;
    private static final boolean CACHE_ENABLED = Boolean.parseBoolean(System.getProperty("oriel.scriptCache", "true"));
    private static final int SCRIPT_CACHE_ENTRIES = 96;
    private static final int SCRIPT_CACHE_CHARS = 3 * 1024 * 1024;
    private static final int SCRIPT_CACHE_MAX_SOURCE = 1024 * 1024;
    private static final int SCRIPT_CACHE_MAX_HEAP_PERCENT = 70;
    // Only scope-free scripts are shared. Functions created in a global must stay per document.
    private static final LinkedHashMap<ScriptSource, CachedScript> SCRIPTS = new LinkedHashMap<>(16, 0.75f, true);
    private static CachePage cachedPage;
    private static int cachedChars;

    private record CachePage(String url) {}
    private record ScriptSource(String name, String digest, int length) {}
    private record CachedScript(SoftReference<Script> script, int length) {}

    final Document document;
    final boolean ecosystem;
    final Limits limits;
    final ScriptableObject global;
    final Js js;
    final EventBindings events;
    final DomBindings dom;
    final StyleBindings styles;
    final AnimationBindings animations;
    final Templates templates;
    final OrielApi oriel;
    /** Compiled inline handlers by source; bounded because scripts can generate handler code. */
    private final Map<String, Callable> inlineHandlers = new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Callable> eldest) {
            return size() > INLINE_HANDLER_CACHE;
        }
    };
    private int depth;
    private int overruns;
    private boolean memoryOverrun;
    private boolean disposed;

    static RhinoScriptRuntime create(Document document) {
        return Sandbox.run(document.limits(), true, cx -> new RhinoScriptRuntime(document, cx));
    }

    private RhinoScriptRuntime(Document document, Context cx) {
        this.document = document;
        this.limits = document.limits();
        String mode = System.getProperty("oriel.ecosystem", "new");
        ecosystem = switch (mode) {
            case "old" -> false;
            case "new" -> true;
            default -> throw new IllegalArgumentException("Unknown oriel.ecosystem mode: " + mode + "; use old or new");
        };
        global = ecosystem ? (dev.oriel.shadow.rhino.ScriptableObject) cx.initSafeStandardObjects(new EcosystemScope(this))
                : cx.initSafeStandardObjects();
        Builtins.install(global, document);
        js = new Js(this);
        events = new EventBindings(this);
        dom = new DomBindings(this);
        new CanvasBindings(this);
        styles = new StyleBindings(this);
        animations = new AnimationBindings(this);
        templates = new Templates(this);
        oriel = new OrielApi(this);
        WindowBindings.install(this);
        if (document.host().inspection() != null) InspectorBindings.install(this, document.host().inspection());
    }

    // ---- ScriptRuntime ----

    @Override
    public void evaluate(String source, String sourceName) {
        run(source, sourceName, false);
    }

    @Override
    public String evaluateToJson(String source, String sourceName) {
        return run(source, sourceName, true) instanceof String json ? json : null;
    }

    /** Runs a script as an entry; its completion value, as JSON when {@code json}. */
    private Object run(String source, String sourceName, boolean json) {
        Supplier<String> what = () -> "Error in script " + sourceName;
        return enter(what, cx -> {
            long compile = PageOpenTiming.start();
            Script script = compile(what.get(), source, () -> {
                String page = document.url();
                // Rhino 1.9.1 stores a scope-bound template array in the compiled script on its first tagged call.
                // The temporary client warmup document must also leave the last real page's cache alone.
                if (!CACHE_ENABLED || json || source.length() > SCRIPT_CACHE_MAX_SOURCE || source.indexOf('`') >= 0
                        || "oriel:warmup".equals(page)) {
                    return cx.compileString(source, sourceName, 1, null);
                }
                return compiledScript(cx, sourceName, source, page, limits.heapLimitPercent());
            });
            PageOpenTiming.end(compile, "rhino-compile", sourceName);
            if (script == null) return null;
            long execute = PageOpenTiming.start();
            Object value = script.exec(cx, global, global);
            PageOpenTiming.end(execute, "rhino-execute", sourceName);
            return json ? js.stringify(value) : value;
        });
    }

    private static Script compiledScript(Context cx, String name, String source, String url, int heapLimitPercent) {
        int cacheHeapLimit = Math.min(SCRIPT_CACHE_MAX_HEAP_PERCENT, heapLimitPercent - 10);
        CachePage page = prepareCache(url, cacheHeapLimit);
        if (page == null) return cx.compileString(source, name, 1, null);
        ScriptSource key = new ScriptSource(name, digest(source), source.length());
        synchronized (SCRIPTS) {
            CachedScript entry = page == cachedPage ? SCRIPTS.get(key) : null;
            Script cached = entry == null ? null : entry.script().get();
            if (cached != null) return cached;
        }
        Script compiled = cx.compileString(source, name, 1, null);
        synchronized (SCRIPTS) {
            if (page != cachedPage) return compiled;
            CachedScript entry = SCRIPTS.get(key);
            Script cached = entry == null ? null : entry.script().get();
            if (cached != null) return cached;
            SCRIPTS.put(key, new CachedScript(new SoftReference<>(compiled), source.length()));
            if (entry == null) cachedChars += source.length();
            while (SCRIPTS.size() > SCRIPT_CACHE_ENTRIES || cachedChars > SCRIPT_CACHE_CHARS) {
                cachedChars -= SCRIPTS.pollFirstEntry().getValue().length();
            }
        }
        return compiled;
    }

    private static CachePage prepareCache(String url, int heapLimitPercent) {
        // Account for allocation between collections as well as the sandbox's post-collection measurement.
        Runtime runtime = Runtime.getRuntime();
        long used = runtime.totalMemory() - runtime.freeMemory();
        boolean available = used * 100 < runtime.maxMemory() * heapLimitPercent;
        synchronized (SCRIPTS) {
            if (!available) {
                clearCache();
            } else if (cachedPage == null || !url.equals(cachedPage.url())) {
                clearCache();
                // A fresh identity also prevents an in-flight compilation from repopulating a cleared cache.
                cachedPage = new CachePage(url);
            }
            return cachedPage;
        }
    }

    /** Requires the {@code SCRIPTS} monitor. */
    private static void clearCache() {
        SCRIPTS.clear();
        cachedChars = 0;
        cachedPage = null;
    }

    private static String digest(String source) {
        // Hash UTF-16 code units exactly, including lone surrogates supplied by a Java host.
        byte[] bytes = new byte[source.length() * 2];
        for (int i = 0; i < source.length(); i++) {
            char c = source.charAt(i);
            bytes[i * 2] = (byte) (c >>> 8);
            bytes[i * 2 + 1] = (byte) c;
        }
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    @Override
    public void runInlineHandler(Element element, String code, Event event) {
        Supplier<String> what = () -> "Error in on" + event.type + " handler";
        enter(what, cx -> {
            Callable handler = inlineHandlers.get(code);
            if (handler == null) {
                handler = compile(what.get(), code, () -> cx.compileFunction(global, "function (event) {\n" + code + "\n}",
                        document.url() + "#on" + event.type, 0, null));
                if (handler == null) return null;
                inlineHandlers.put(code, handler);
            }
            Object result = handler.call(cx, global, dom.wrap(element), new Object[] {events.wrap(event)});
            if (Boolean.FALSE.equals(result)) event.preventDefault(); // "return false" cancels, as in browsers
            return result;
        });
    }

    @Override
    public void receive(String channel, String json) {
        oriel.receive(channel, json);
    }

    @Override
    public void patch(String key, String json) {
        oriel.patch(key, json);
    }

    /** Templates bind once scripts have run (so their {@code oriel.state()} calls are in). */
    @Override
    public void documentLoaded() {
        enter(() -> "Error in templates", cx -> {
            templates.install(cx);
            return null;
        });
    }

    @Override
    public void beforeRestyle() {
        if (!templates.needsDigest()) return;
        enter(() -> "Error in templates", cx -> {
            templates.digest(cx);
            return null;
        });
    }

    @Override
    public boolean needsFrame() {
        return templates.needsDigest();
    }

    @Override
    public void dispose() {
        disposed = true;
    }

    // ---- Entries ----

    /** Calls a script function as an entry, converting {@code args} to script values. */
    Object call(Supplier<String> what, Callable fn, Scriptable thisObj, Object... args) {
        return enter(what, cx -> fn.call(cx, global, thisObj, js.toJsArgs(args)));
    }

    /**
     * Runs script work on behalf of the host. Errors are reported with {@code what} as the prefix and never thrown;
     * {@code what} is only built when there is something to report.
     * A nested entry (a listener run by a script's {@code el.click()}) shares the outer budget, and running out of
     * budget unwinds to the outermost entry, which reports it and skips settling: the page's state is unknown.
     * Entries while the document loads (its scripts, the first template render, {@code DOMContentLoaded}) get the
     * load's wall-clock budget.
     */
    Object enter(Supplier<String> what, Function<Context, Object> action) {
        if (disposed) return Undefined.instance;
        boolean loading = !document.readyState().equals("complete");
        return Sandbox.run(limits, loading, cx -> {
            if (depth > 0) return attempt(what, cx, action);
            depth++;
            templates.invalidate(); // any entry may change what templates show
            try {
                Object result = attempt(what, cx, action);
                attempt(what, cx, this::settle);
                Sandbox.checkMemory();
                return result;
            } catch (Sandbox.BudgetExceeded e) {
                overrun(what, e, e.memory);
                return Undefined.instance;
            } catch (StackOverflowError e) {
                // Recursion through host calls (a listener that clicks its own element, toString calling String())
                // grows the Java stack, which the interpreter's depth limit does not see.
                overrun(what, new IllegalStateException("too much recursion", e), false);
                return Undefined.instance;
            } catch (Sandbox.HeapExhausted e) {
                synchronized (SCRIPTS) {
                    clearCache();
                }
                document.stop(what.get() + ": " + e.getMessage(), new OutOfMemoryError(e.getMessage()));
                return Undefined.instance;
            } finally {
                depth--;
            }
        });
    }

    /**
     * Reports an entry stopped by its budget, and stops the document once that has happened too often. When the
     * memory budget was among the overruns, the stop lets go of the page's memory, as running out of it would.
     */
    private void overrun(Supplier<String> what, Throwable error, boolean memory) {
        report(what.get(), error);
        memoryOverrun |= memory;
        if (++overruns >= limits.maxBudgetOverruns()) {
            String message = "The page stopped: its scripts ran out of budget " + overruns + " times";
            document.stop(message, memoryOverrun ? new OutOfMemoryError(message) : error);
        }
    }

    private Object attempt(Supplier<String> what, Context cx, Function<Context, Object> action) {
        try {
            return action.apply(cx);
        } catch (RuntimeException e) {
            report(what.get(), e);
            return Undefined.instance;
        }
    }

    /** The end of an outermost entry: microtasks, then unhandled promise rejections. */
    private Object settle(Context cx) {
        cx.processMicrotasks();
        cx.getUnhandledPromiseTracker().process(reason ->
                report("Uncaught (in promise)", new JavaScriptException(reason, null, 0)));
        return null;
    }

    /**
     * Runs a compiler of {@code source} in the sandbox ({@link Sandbox#compile}: off the clock, charged by length); a
     * syntax error is reported with its location and yields null.
     */
    <T> T compile(String what, String source, Supplier<T> compiler) {
        try {
            return Sandbox.compile(source, compiler);
        } catch (EvaluatorException e) {
            document.reportError(what + ": SyntaxError: " + describe(e), e);
            return null;
        }
    }

    void report(String what, Throwable error) {
        document.reportError(what + ": " + describe(error), error);
    }

    private static String describe(Throwable error) {
        if (error instanceof RhinoException e) {
            return e.sourceName() == null ? e.details() : e.details() + " (" + e.sourceName() + ":" + e.lineNumber() + ")";
        }
        return error.getMessage() != null ? error.getMessage() : error.toString();
    }
}
