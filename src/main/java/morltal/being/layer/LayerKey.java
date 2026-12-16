package morltal.being.layer;

import java.util.regex.Pattern;

/**
 * Stable identity of a layer: its category plus its path inside that category.
 *
 * <p>The path is what encodes nesting. {@code "chest/upper"} is a layer {@code upper}
 * inside layer {@code chest}. Segments are lowercase, digits, underscore or dash.
 */
public record LayerKey(LayerCategory category, String path) implements Comparable<LayerKey> {

    private static final Pattern PATH = Pattern.compile("[a-z0-9_-]+(/[a-z0-9_-]+)*");
    private static final Pattern SEGMENT = Pattern.compile("[a-z0-9_-]+");

    public LayerKey {
        if (category == null) {
            throw new IllegalArgumentException("category is required");
        }
        if (path == null || path.isEmpty()) {
            throw new IllegalArgumentException("path is required");
        }
        if (!PATH.matcher(path).matches()) {
            throw new IllegalArgumentException(
                    "Invalid layer path '" + path + "': expected lowercase segments separated by '/', "
                            + "each matching [a-z0-9_-]+");
        }
    }

    public static LayerKey of(LayerCategory category, String path) {
        return new LayerKey(category, path);
    }

    /** Number of path segments. {@code "chest"} is depth 1, {@code "chest/upper"} is depth 2. */
    public int depth() {
        int depth = 1;
        for (int i = 0; i < path.length(); i++) {
            if (path.charAt(i) == '/') {
                depth++;
            }
        }
        return depth;
    }

    /** The last path segment. */
    public String segment() {
        int slash = path.lastIndexOf('/');
        return slash < 0 ? path : path.substring(slash + 1);
    }

    /** Parent path, or {@code null} at the root of a category. */
    public String parentPath() {
        int slash = path.lastIndexOf('/');
        return slash < 0 ? null : path.substring(0, slash);
    }

    /** The direct parent key, or {@code null} at the root of a category. */
    public LayerKey parent() {
        String parentPath = parentPath();
        return parentPath == null ? null : new LayerKey(category, parentPath);
    }

    public String segmentAt(int index) {
        String[] parts = path.split("/");
        return parts[index];
    }

    @Override
    public int compareTo(LayerKey other) {
        int byCategory = Integer.compare(category.rank(), other.category.rank());
        return byCategory != 0 ? byCategory : path.compareTo(other.path);
    }

    @Override
    public String toString() {
        return category.name().toLowerCase(java.util.Locale.ROOT) + "/" + path;
    }
}
