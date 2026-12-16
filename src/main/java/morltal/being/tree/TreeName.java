package morltal.being.tree;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * One folder name of a layer pack, split into the three things it encodes.
 *
 * <p>The bracket tells you <em>what kind</em> of segment it is; the number tells you
 * <em>where it sorts</em>; the label is free text for humans and becomes a slug for the
 * resource path.
 *
 * <pre>
 *   {0} Macho              → GENDER   number 0     label "Macho"        slug "macho"
 *   [1024] Chapéus         → CATEGORY number 1024  label "Chapéus"      slug "chapeus"
 *   (1024) sobrancelha     → SUBLAYER number 1024  label "sobrancelha"  slug "sobrancelha"
 *   $0$                    → FRAME    number 0     label ""             slug "0"
 * </pre>
 *
 * <p>Parsing is deliberately strict about the number and forgiving about the label. A folder
 * named {@code [3] Hats} is a pack bug (3 is not a power of two) and says so; a folder named
 * {@code [8]} with no label is fine and gets the label {@code "8"}.
 *
 * <p>Names are normalized for {@code ResourceLocation}: accents stripped, spaces and
 * punctuation collapsed to single dashes, everything lowercased. {@code "Roupas superiores"}
 * becomes {@code "roupas-superiores"}, which is legal in a resource path; the original text
 * is kept in {@link #label()} for the UI.
 */
public record TreeName(Kind kind, int number, String label, String slug) {

    /** Which bracket opened the segment. */
    public enum Kind {
        /** {@code {N}} — the gender root. Filters, never stacks. */
        GENDER('{', '}'),
        /** {@code [N]} — a primary layer, the top-level tab once gender is resolved. */
        CATEGORY('[', ']'),
        /** {@code (N)} — a sub-layer, one texture slot inside a category. */
        SUBLAYER('(', ')'),
        /** {@code $N$} — an animation frame of the sub-layer above it. */
        FRAME('$', '$'),
        /** No bracket at all: a plain group folder. Never a layer. */
        PLAIN('\0', '\0');

        private final char open;
        private final char close;

        Kind(char open, char close) {
            this.open = open;
            this.close = close;
        }

        public char open() {
            return open;
        }

        public char close() {
            return close;
        }
    }

    private static final Pattern SLUG_INVALID = Pattern.compile("[^a-z0-9]+");
    private static final Pattern DIGITS = Pattern.compile("[0-9]+");
    private static final Pattern VARIANT_NAME = Pattern.compile("[a-z0-9_-]+");

    public TreeName {
        if (kind == null) {
            throw new IllegalArgumentException("kind is required");
        }
        if (number < 0) {
            throw new IllegalArgumentException("number must not be negative: " + number);
        }
        if (slug == null || slug.isEmpty()) {
            throw new IllegalArgumentException("slug is required");
        }
    }

    /**
     * Splits a folder name. Never throws: a malformed name comes back as {@link Kind#PLAIN}
     * with number {@code 0}, so one odd folder cannot abort a pack scan.
     */
    public static TreeName parse(String folderName) {
        if (folderName == null) {
            return plain("");
        }
        String name = folderName.trim();
        if (name.isEmpty()) {
            return plain("");
        }
        char first = name.charAt(0);
        for (Kind kind : Kind.values()) {
            if (kind == Kind.PLAIN || kind.open != first) {
                continue;
            }
            int close = kind == Kind.FRAME ? name.indexOf('$', 1) : name.indexOf(kind.close, 1);
            if (close < 0) {
                return plain(name);
            }
            String digits = name.substring(1, close).trim();
            if (!DIGITS.matcher(digits).matches()) {
                return plain(name);
            }
            int number;
            try {
                number = Integer.parseInt(digits);
            } catch (NumberFormatException e) {
                return plain(name);
            }
            String label = name.substring(close + 1).trim();
            if (label.isEmpty()) {
                label = String.valueOf(number);
            }
            String slug = kind == Kind.FRAME ? String.valueOf(number) : slugify(label);
            return new TreeName(kind, number, label, slug);
        }
        return plain(name);
    }

    /** {@code 0} is allowed and means "lowest", not "off". Everything else is a power of two. */
    public static boolean isPowerOfTwo(int number) {
        return number == 0 || (number > 0 && (number & (number - 1)) == 0);
    }

    /**
     * Lowercase ASCII slug for resource paths: accents stripped, runs of anything that is not
     * {@code [a-z0-9]} collapsed to a single dash, leading and trailing dashes removed.
     */
    public static String slugify(String label) {
        if (label == null) {
            return "layer";
        }
        String ascii = Normalizer.normalize(label, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .toLowerCase(Locale.ROOT);
        String slug = SLUG_INVALID.matcher(ascii).replaceAll("-");
        while (slug.startsWith("-")) {
            slug = slug.substring(1);
        }
        while (slug.endsWith("-")) {
            slug = slug.substring(0, slug.length() - 1);
        }
        return slug.isEmpty() ? "layer" : slug;
    }

    /**
     * A file name's usable variant name.
     *
     * <p>Unlike a folder label, a file stem is usually already a legal resource name and its
     * underscores are meaningful ({@code camiseta_1}, not {@code camiseta-1}). Only a stem that
     * is not legal gets slugified, so authors who name files correctly keep their names.
     */
    public static String variantSlug(String fileName) {
        if (fileName == null || fileName.isEmpty()) {
            return "layer";
        }
        int dot = fileName.lastIndexOf('.');
        String stem = dot < 0 ? fileName : fileName.substring(0, dot);
        String lower = stem.toLowerCase(Locale.ROOT);
        if (VARIANT_NAME.matcher(lower).matches()) {
            return lower;
        }
        return slugify(stem);
    }

    private static TreeName plain(String name) {
        String label = name == null ? "" : name.trim();
        return new TreeName(Kind.PLAIN, 0, label, slugify(label));
    }

    /** True when this segment can be part of a layer path at all. */
    public boolean isLayerSegment() {
        return kind == Kind.CATEGORY || kind == Kind.SUBLAYER || kind == Kind.GENDER;
    }
}
