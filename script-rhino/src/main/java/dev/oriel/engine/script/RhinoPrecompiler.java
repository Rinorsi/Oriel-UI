package dev.oriel.engine.script;

import java.util.function.Supplier;

/** Internal host bridge for compiling an immutable resource snapshot without creating a script scope. */
public final class RhinoPrecompiler {
    private RhinoPrecompiler() {}

    /** Returns background work, or null when ineligible. Its result is a cache write for a still-current snapshot. */
    public static Supplier<Runnable> prepare(String page, String name, String source) {
        return RhinoScriptRuntime.preparePrecompile(page, name, source);
    }

    /** Clears speculative entries and rejects their outstanding writes after host resource or world changes. */
    public static void invalidate() {
        RhinoScriptRuntime.invalidatePrecompilations();
    }
}
