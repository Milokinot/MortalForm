package morltal.being.tree;

import morltal.being.custom.Gender;
import morltal.being.layer.LayerCategory;
import morltal.being.layer.LayerDef;
import morltal.being.layer.LayerKey;
import morltal.being.layer.LayerTier;

import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Turns a folder tree into layer descriptors.
 *
 * <p>The tree is the data: no manifest lists what exists. Two spellings of the same tree are
 * understood, because they serve two different readers.
 *
 * <ul>
 *   <li><b>Human</b> — {@code {0} Macho/[0] Genetic/(2) Sombreamento/x.png}. Readable, and
 *       illegal as a resource path: braces, brackets, spaces and accents are not allowed in
 *       a {@code ResourceLocation}. Lives on disk, in the config folder.</li>
 *   <li><b>Normalized</b> — {@code male/000000-genetic/000002-sombreamento/x.png}. Legal
 *       everywhere, unreadable by a human, generated from the human tree. Lives in the jar.</li>
 * </ul>
 *
 * <p>Both produce the same {@link LayerDef}s, so the render path never learns which spelling
 * the pack used.
 *
 * <p><b>Shape of the tree.</b> Four roles, in this order:
 *
 * <pre>
 *   {gender}          root filter. Never drawn; selects which body sees the rest.
 *   [category]        top level. [0] is the body itself, everything else is worn on top.
 *   (sub-layer)       one texture slot. May repeat: a sub-layer may contain sub-layers,
 *                     and the deepest folder with a PNG in it is the one that draws.
 *   name.png          a variant. Several PNGs in one folder are alternatives, not layers.
 * </pre>
 *
 * <p>So {@code .../(2) Sombreamento/x.png} is one layer, and
 * {@code .../(2) Sombreamento/(4) Contorno/y.png} is a layer whose parent happens to have no
 * texture of its own. Nesting costs nothing when unused.
 *
 * <p>The rules this enforces are the ones that make a pack reproducible:
 * <ol>
 *   <li>Numbers are powers of two. {@code [3]} is rejected by name, not silently sorted.</li>
 *   <li>Siblings have unique numbers. Two {@code [128]} folders in one gender is an
 *       ambiguity: the first label wins, the files are merged, and the clash is reported.</li>
 *   <li>Every texture is 64x64. Off-size files are reported and skipped rather than
 *       resampled, because resampling hides the mistake until someone sees the skin.</li>
 *   <li>Draw order is depth-first: category ascending, then sub-layer ascending, parents
 *       before children.</li>
 * </ol>
 *
 * <p>Nothing here reads pixels. Size validation happens when the PNG is loaded; this class
 * only decides what exists and in what order it draws.
 */
public final class LayerTreeScanner {

    /** Category and sub-layer folders are padded so alphabetical order equals numeric order. */
    public static final int SEGMENT_DIGITS = 6;

    private static final Pattern NORMALIZED_SEGMENT =
            Pattern.compile("^(\\d{1,9})-([a-z0-9_-]+)$");
    private static final Pattern PNG = Pattern.compile("(?i)\\.png$");

    private LayerTreeScanner() {
    }

    /** One descriptor plus the file each variant came from. */
    public record Source(LayerDef def, Map<String, String> files) {
        public Source {
            if (def == null) {
                throw new IllegalArgumentException("def is required");
            }
            files = Map.copyOf(files);
        }
    }

    /** What a scan found, and everything it refused. Problems are for the log, never fatal. */
    public record Result(List<Source> layers, List<String> problems) {
        public Result {
            layers = List.copyOf(layers);
            problems = List.copyOf(problems);
        }

        public static Result empty() {
            return new Result(List.of(), List.of());
        }

        public List<LayerDef> defs() {
            List<LayerDef> defs = new ArrayList<>(layers.size());
            for (Source source : layers) {
                defs.add(source.def());
            }
            return defs;
        }
    }

    /** A file that survived parsing, before grouping. {@code chain} is the sub-layer path. */
    private record Parsed(Gender gender, TreeName category, List<TreeName> chain,
                          String variant, String file) {
    }

    /**
     * Scans the human spelling.
     *
     * @param relativeFiles paths relative to the pack root, {@code /}-separated, e.g.
     *                      {@code "{0} Macho/[0] Genetic/(2) Sombreamento/x.png"}
     */
    public static Result scanHuman(Collection<String> relativeFiles) {
        List<Parsed> parsed = new ArrayList<>();
        List<String> problems = new ArrayList<>();

        for (String file : relativeFiles) {
            if (file == null || !PNG.matcher(file).find()) {
                continue;
            }
            String[] parts = file.split("/");
            if (parts.length < 4) {
                problems.add("Expected {gender}/[category]/(sublayer)/file.png, got: " + file);
                continue;
            }
            if (containsFrame(parts)) {
                problems.add("Animation frames are not supported yet, skipped: " + file);
                continue;
            }
            Gender gender = genderOf(TreeName.parse(parts[0]), problems, file);
            if (gender == null) {
                continue;
            }
            TreeName category = TreeName.parse(parts[1]);
            if (!checkSegment(category, TreeName.Kind.CATEGORY, problems, file)) {
                continue;
            }
            List<TreeName> chain = subLayerChain(parts, problems, file);
            if (chain == null) {
                continue;
            }
            parsed.add(new Parsed(gender, category, chain, variantOf(last(parts)), file));
        }

        return build(parsed, problems);
    }

    /**
     * Scans the normalized spelling: {@code male/000000-genetic/000002-sombreamento/x.png}.
     *
     * @param relativeFiles paths relative to {@code assets/mortal-form/layers/}
     */
    public static Result scanNormalized(Collection<String> relativeFiles) {
        List<Parsed> parsed = new ArrayList<>();
        List<String> problems = new ArrayList<>();

        for (String file : relativeFiles) {
            if (file == null || !PNG.matcher(file).find()) {
                continue;
            }
            String[] parts = file.split("/");
            if (parts.length < 4) {
                problems.add("Expected gender/category/sublayer/file.png, got: " + file);
                continue;
            }
            Gender gender = switch (parts[0]) {
                case "male" -> Gender.MALE;
                case "female" -> Gender.FEMALE;
                default -> null;
            };
            if (gender == null) {
                problems.add("Unknown gender folder '" + parts[0] + "' in: " + file);
                continue;
            }
            TreeName category = parseNormalized(parts[1], TreeName.Kind.CATEGORY);
            if (category == null) {
                problems.add("Malformed category folder '" + parts[1] + "' in: " + file);
                continue;
            }
            List<TreeName> chain = new ArrayList<>(parts.length - 3);
            boolean malformed = false;
            for (int i = 2; i < parts.length - 1; i++) {
                TreeName sub = parseNormalized(parts[i], TreeName.Kind.SUBLAYER);
                if (sub == null) {
                    problems.add("Malformed sub-layer folder '" + parts[i] + "' in: " + file);
                    malformed = true;
                    break;
                }
                chain.add(sub);
            }
            if (malformed) {
                continue;
            }
            parsed.add(new Parsed(gender, category, List.copyOf(chain), variantOf(last(parts)), file));
        }

        return build(parsed, problems);
    }

    /** {@code 000002-acessorios} → a {@link TreeName} of the given kind. */
    private static TreeName parseNormalized(String segment, TreeName.Kind kind) {
        Matcher matcher = NORMALIZED_SEGMENT.matcher(segment);
        if (!matcher.matches()) {
            return null;
        }
        int number = Integer.parseInt(matcher.group(1));
        return new TreeName(kind, number, matcher.group(2), matcher.group(2));
    }

    /** The normalized folder name for a category or sub-layer segment. */
    public static String segment(TreeName name) {
        return String.format(Locale.ROOT, "%0" + SEGMENT_DIGITS + "d-%s", name.number(), name.slug());
    }

    private static String last(String[] parts) {
        return parts[parts.length - 1];
    }

    /**
     * Every folder between the category and the file, validated as a sub-layer.
     *
     * @return the chain, or {@code null} when one of them is not a valid sub-layer folder
     */
    private static List<TreeName> subLayerChain(String[] parts, List<String> problems, String file) {
        List<TreeName> chain = new ArrayList<>(parts.length - 3);
        for (int i = 2; i < parts.length - 1; i++) {
            TreeName sub = TreeName.parse(parts[i]);
            if (!checkSegment(sub, TreeName.Kind.SUBLAYER, problems, file)) {
                return null;
            }
            chain.add(sub);
        }
        return List.copyOf(chain);
    }

    private static boolean containsFrame(String[] parts) {
        for (String part : parts) {
            if (TreeName.parse(part).kind() == TreeName.Kind.FRAME) {
                return true;
            }
        }
        return false;
    }

    private static Gender genderOf(TreeName name, List<String> problems, String file) {
        if (name.kind() != TreeName.Kind.GENDER) {
            problems.add("Expected a {gender} folder at the root, got '" + file + "'");
            return null;
        }
        return switch (name.number()) {
            case 0 -> Gender.MALE;
            case 2 -> Gender.FEMALE;
            default -> {
                problems.add("Unknown gender number " + name.number() + " in: " + file);
                yield null;
            }
        };
    }

    private static boolean checkSegment(TreeName name, TreeName.Kind kind,
                                        List<String> problems, String file) {
        if (name.kind() != kind) {
            problems.add("Expected a " + kind.name().toLowerCase(Locale.ROOT)
                    + " folder, got '" + name.label() + "' in: " + file);
            return false;
        }
        if (!TreeName.isPowerOfTwo(name.number())) {
            problems.add("Number " + name.number() + " is not a power of two, in: " + file);
            return false;
        }
        return true;
    }

    private static String variantOf(String fileName) {
        return TreeName.variantSlug(fileName);
    }

    /**
     * Groups parsed files into descriptors: one per folder that holds a PNG, with those PNGs
     * as its variants. Folders along the way that hold no PNG are pure grouping and are not
     * emitted — they still shape the path, so a child's depth is its nesting.
     */
    private static Result build(List<Parsed> parsed, List<String> problems) {
        Map<String, Node> roots = new LinkedHashMap<>();

        for (Parsed entry : parsed) {
            Node root = roots.computeIfAbsent(entry.gender().layerTag(),
                    tag -> new Node(null, entry.gender()));
            Node leaf = root.child(entry.category(), problems, entry.file());
            for (TreeName sub : entry.chain()) {
                leaf = leaf.child(sub, problems, entry.file());
            }
            if (leaf.variants.containsKey(entry.variant())) {
                problems.add("Duplicate variant '" + entry.variant() + "' in " + entry.file()
                        + ", keeping the first");
                continue;
            }
            leaf.variants.put(entry.variant(), entry.file());
        }

        List<Source> sources = new ArrayList<>();
        for (Node root : roots.values()) {
            for (Node category : root.children.values()) {
                String prefix = root.gender.layerTag() + "/" + segment(category.name);
                LayerCategory kind = category.name.number() == 0
                        ? LayerCategory.BODY
                        : LayerCategory.CLOTHES;
                collect(category, prefix, kind, sources);
            }
        }
        return new Result(sources, problems);
    }

    /** Depth-first, ascending: a parent draws before its children. */
    private static void collect(Node parent, String prefix, LayerCategory kind, List<Source> out) {
        for (Node child : parent.children.values()) {
            String path = prefix + "/" + segment(child.name);
            if (!child.variants.isEmpty()) {
                LayerDef def = new LayerDef(
                        LayerKey.of(kind, path),
                        child.name.number(),
                        LayerTier.X64,
                        LayerTier.X64,
                        EnumSet.of(LayerTier.X64),
                        List.copyOf(child.variants.keySet()));
                out.add(new Source(def, child.variants));
            }
            collect(child, path, kind, out);
        }
    }

    /** One folder in the scanned tree, keyed by its number so iteration is numeric. */
    private static final class Node {

        /** {@code null} on the gender root, which is a tag rather than a layer folder. */
        final TreeName name;
        final Gender gender;
        final Map<Integer, Node> children = new TreeMap<>();
        final Map<String, String> variants = new LinkedHashMap<>();

        Node(TreeName name, Gender gender) {
            this.name = name;
            this.gender = gender;
        }

        /**
         * The child with this number, created if absent.
         *
         * <p>A number is the identity. Two folders sharing one are a pack bug, reported once,
         * and their contents are merged rather than dropped: a clashing label should not cost
         * the author their textures.
         */
        Node child(TreeName childName, List<String> problems, String file) {
            Node existing = children.get(childName.number());
            if (existing == null) {
                Node created = new Node(childName, gender);
                children.put(childName.number(), created);
                return created;
            }
            if (!existing.name.slug().equals(childName.slug())) {
                problems.add("Two folders share number " + childName.number() + " under '"
                        + (name == null ? "the gender root" : name.label()) + "': '"
                        + existing.name.label() + "' and '" + childName.label()
                        + "', keeping the first (" + file + ")");
            }
            return existing;
        }
    }
}
