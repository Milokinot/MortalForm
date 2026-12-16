package morltal.mas;

/**
 * Primary context tag of a track. Appears in the music code, so it is a closed set:
 * adding a context is a code change, not a data change. That keeps codes self-checking.
 */
public enum MusicContext {
    /** Overworld ambient, daytime. */
    AMB("ambient day"),
    /** Overworld ambient, night. */
    NGT("night"),
    /** Underground, low light, depth. */
    CAV("cave"),
    /** Rain. */
    RAI("rain"),
    /** Thunderstorm. */
    STO("storm"),
    /** Ocean and large water. */
    OCN("ocean"),
    /** Village of people. */
    VIL("village"),
    /** Combat. */
    CMB("combat"),
    /** Boss encounter. */
    BOS("boss"),
    /** Menu, loading, pause. */
    MEN("menu"),
    /** Rest and sleep. */
    SLE("sleep");

    private final String display;

    MusicContext(String display) {
        this.display = display;
    }

    public String display() {
        return display;
    }

    /**
     * @throws IllegalArgumentException if no context has that tag
     */
    public static MusicContext fromTag(String tag) {
        for (MusicContext context : values()) {
            if (context.name().equals(tag)) {
                return context;
            }
        }
        throw new IllegalArgumentException("Unknown music context tag '" + tag + "'");
    }
}
