package morltal.being.layer;

/**
 * Layer categories, in draw order.
 *
 * <p>A layer belongs to exactly one category. Categories are ordered and that order is
 * the outermost sorting rule: body is always the bottom of the stack, clothes always the
 * top. They also exist so the hub can present and toggle a whole category without
 * walking the tree.
 */
public enum LayerCategory {
    /** Base form. Always present, always underneath everything. */
    BODY(0),
    /** Gendered features. Above body, below clothes. */
    GENDER(1),
    /** Garments and gear. Above everything. */
    CLOTHES(2);

    private final int rank;

    LayerCategory(int rank) {
        this.rank = rank;
    }

    /** Draw rank, ascending. Lower draws first. */
    public int rank() {
        return rank;
    }

    public static LayerCategory byRank(int rank) {
        for (LayerCategory category : values()) {
            if (category.rank == rank) {
                return category;
            }
        }
        throw new IllegalArgumentException("No layer category at rank " + rank);
    }
}
