package dev.pomforge.prune;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Attribute;
import org.jsoup.nodes.Comment;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.nodes.Node;
import org.jsoup.nodes.TextNode;
import org.jsoup.select.NodeTraversor;
import org.jsoup.select.NodeVisitor;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;

/** Shrinks raw HTML to the parts that matter for locators, and masks sensitive values. */
public final class DomPruner {

    private static final Set<String> DROP_TAGS = Set.of("script", "style", "svg", "noscript", "template", "link", "meta", "canvas", "path", "head");
    private static final Set<String> KEEP_ATTRS = Set.of("id", "name", "type", "role", "for", "href", "placeholder", "title", "alt",
            "aria-label", "aria-labelledby", "aria-expanded", "aria-controls", "data-testid", "data-test", "data-test-id", "data-qa", "data-cy", "class");
    public static final int MAX_TEXT = 80;

    private DomPruner() {
    }

    public static String prune(String html) {
        Document doc = Jsoup.parse(html == null ? "" : html);
        doc.outputSettings().prettyPrint(false);
        for (String tag : DROP_TAGS) {
            if (!"head".equals(tag)) doc.select(tag).remove();
        }
        // Comments
        List<Node> comments = new ArrayList<>();
        NodeTraversor.traverse(new NodeVisitor() {
            @Override
            public void head(Node node, int depth) {
                if (node instanceof Comment) comments.add(node);
            }

            @Override
            public void tail(Node node, int depth) {
            }
        }, doc);
        comments.forEach(Node::remove);

        // Hidden nodes
        doc.select("[hidden], [aria-hidden=true], [style~=(?i)display\\s*:\\s*none], [style~=(?i)visibility\\s*:\\s*hidden], input[type=hidden]").remove();

        for (Element el : doc.body().getAllElements()) {
            List<String> drop = new ArrayList<>();
            for (Attribute a : el.attributes()) {
                if (!KEEP_ATTRS.contains(a.getKey())) drop.add(a.getKey());
            }
            drop.forEach(el::removeAttr);
            if (el.hasAttr("value")) el.attr("value", "[MASKED]");
            for (Attribute a : el.attributes()) {
                a.setValue(Masker.mask(a.getValue()));
            }
        }
        // Long text runs and personal data in text
        NodeTraversor.traverse(new NodeVisitor() {
            @Override
            public void head(Node node, int depth) {
                if (node instanceof TextNode t) {
                    String s = t.text().replaceAll("\\s+", " ");
                    if (s.length() > MAX_TEXT) s = s.substring(0, MAX_TEXT) + "...";
                    t.text(Masker.mask(s));
                }
            }

            @Override
            public void tail(Node node, int depth) {
            }
        }, doc.body());
        // Textarea content is user input
        doc.select("textarea").forEach(e -> e.text("[MASKED]"));
        return doc.body().html();
    }

    /** Stable hash of the pruned DOM, used to skip AI calls when a page has not changed. */
    public static String hash(String prunedHtml) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(prunedHtml.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
