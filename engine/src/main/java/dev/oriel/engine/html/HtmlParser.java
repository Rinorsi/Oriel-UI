package dev.oriel.engine.html;

import dev.oriel.engine.diag.Diagnostic;
import dev.oriel.engine.dom.Document;
import dev.oriel.engine.dom.Node;
import dev.oriel.engine.parse.ParserAudit;
import dev.oriel.engine.parse.SourceLocation;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BiConsumer;

/** Parses HTML documents and inert fragments with the Oriel tokenizer and tree builder. */
public final class HtmlParser {
    static final Set<String> VOID = Set.of("area", "base", "br", "col", "embed", "hr", "img", "input", "link", "meta", "param", "source", "track", "wbr");
    static final Set<String> RAW_TEXT = Set.of("script", "style");
    private HtmlParser() {}

    public static void parseInto(Document document, String markup) {
        ParserAudit.mode(); String source = markup == null ? "" : markup;
        HtmlTreeBuilder.document(document, source, issues(document, source));
    }

    public static List<Node> parseFragment(Document document, String markup) {
        ParserAudit.mode(); String source = markup == null ? "" : markup;
        return HtmlTreeBuilder.fragment(document, source, issues(document, source));
    }

    /** Reads static script references without building a document or running script code. */
    public static List<String> externalScripts(String markup) {
        var input = new HtmlInput(markup, (offset, message) -> {});
        var sources = new LinkedHashSet<String>();
        int templates = 0;
        for (var token = input.next(); token.kind() != HtmlInput.Kind.EOF; token = input.next()) {
            String tag = token.name();
            if (token.kind() == HtmlInput.Kind.END && tag.equals("template") && templates > 0) templates--;
            if (token.kind() != HtmlInput.Kind.START) continue;
            if (tag.equals("template") && !token.closed()) templates++;
            if (templates == 0 && tag.equals("script") && isScriptType(token.attributes().get("type"))) {
                String src = token.attributes().get("src");
                if (src != null && !src.isEmpty()) sources.add(src);
            }
            boolean rcdata = tag.equals("textarea") || tag.equals("title");
            if (!token.closed() && (RAW_TEXT.contains(tag) || rcdata)) input.raw(tag, rcdata);
        }
        return List.copyOf(sources);
    }

    /** The script types Oriel executes, including module-shaped classic scripts. */
    public static boolean isScriptType(String type) {
        return type == null || type.isBlank() || type.equals("text/javascript") || type.equals("module")
                || type.equals("application/javascript");
    }

    private static BiConsumer<Integer, String> issues(Document document, String source) {
        SourceLocation.Index positions = new SourceLocation.Index(source);
        return (offset, message) -> {
            SourceLocation location = positions.at(offset);
            document.diagnostics().report(new Diagnostic(Diagnostic.Severity.WARNING, "html-syntax", document.url(),
                    location.line(), location.column(), message, "fix the markup at the reported position"));
        };
    }
}
