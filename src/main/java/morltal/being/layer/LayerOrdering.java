package morltal.being.layer;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Turns a bag of layer descriptors into a deterministic draw order.
 *
 * <p>Two rules, in priority order:
 * <ol>
 *   <li><b>Depth-first, ascending.</b> A parent draws before its children; a child
 *       always covers its parent.</li>
 *   <li><b>Explicit {@code order}.</b> Siblings with an {@code order} draw by it,
 *       ascending. Ties break on the path segment, alphabetically.</li>
 * </ol>
 *
 * <p>Nothing else decides order — not filenames, not filesystem iteration, not load
 * timing, not insertion order. A pack that renders differently on two machines is a
 * pack bug, and this class exists to make that impossible.
 */
public final class LayerOrdering {

    private LayerOrdering() {
    }

    /** Siblings: by {@code order}, then by segment name. Nodes without a def sort as order 0. */
    private static final Comparator<Node> SIBLING_ORDER =
            Comparator.comparingInt((Node node) -> node.def == null ? 0 : node.def.order())
                    .thenComparing(node -> node.segment);

    private static final class Node {
        final String segment;
        final Map<String, Node> children = new LinkedHashMap<>();
        LayerDef def;

        Node(String segment) {
            this.segment = segment;
        }

        Node child(String segment) {
            return children.computeIfAbsent(segment, Node::new);
        }
    }

    /**
     * Returns the descriptors in draw order, bottom to top.
     *
     * <p>Grouping nodes — path segments with no descriptor of their own — are traversed
     * but not emitted.
     */
    public static List<LayerDef> order(Collection<LayerDef> defs) {
        List<LayerDef> ordered = new ArrayList<>(defs.size());
        if (defs.isEmpty()) {
            return ordered;
        }

        Map<LayerCategory, Node> roots = new LinkedHashMap<>();
        List<LayerCategory> present = new ArrayList<>();

        for (LayerDef def : defs) {
            LayerCategory category = def.key().category();
            if (!roots.containsKey(category)) {
                roots.put(category, new Node(""));
                present.add(category);
            }
            Node node = roots.get(category);
            for (String segment : def.key().path().split("/")) {
                node = node.child(segment);
            }
            if (node.def != null && !node.def.equals(def)) {
                throw new IllegalStateException("Two different layer descriptors for " + def.key()
                        + ": " + node.def + " and " + def);
            }
            node.def = def;
        }

        present.sort(Comparator.comparingInt(LayerCategory::rank));
        for (LayerCategory category : present) {
            emit(roots.get(category), ordered);
        }
        return ordered;
    }

    private static void emit(Node node, List<LayerDef> out) {
        if (node.def != null) {
            out.add(node.def);
        }
        if (node.children.isEmpty()) {
            return;
        }
        List<Node> children = new ArrayList<>(node.children.values());
        children.sort(SIBLING_ORDER);
        for (Node child : children) {
            emit(child, out);
        }
    }
}
