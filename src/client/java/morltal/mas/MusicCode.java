package morltal.mas;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A track's identity: {@code MAS-<CTX>-<NNNN>}.
 *
 * <p>Codes are the identity — not the filename, not the file hash, not the load order.
 * They are assigned once and <b>never reused</b>, even when a track is deleted, because
 * reuse turns saved playlists and logs into lies.
 *
 * <p>Comparing two codes compares their formatted string, so sorting is byte-stable and
 * locale-independent.
 */
public record MusicCode(MusicContext context, int sequence) implements Comparable<MusicCode> {

    public static final String NAMESPACE = "MAS";
    public static final int MIN_SEQUENCE = 1;
    public static final int MAX_SEQUENCE = 9999;

    private static final Pattern PATTERN = Pattern.compile("^MAS-([A-Z]{3})-([0-9]{4})$");

    public MusicCode {
        if (context == null) {
            throw new IllegalArgumentException("context is required");
        }
        if (sequence < MIN_SEQUENCE || sequence > MAX_SEQUENCE) {
            throw new IllegalArgumentException("Code sequence out of range: " + sequence
                    + " (expected " + MIN_SEQUENCE + ".." + MAX_SEQUENCE + ")");
        }
    }

    public static MusicCode of(MusicContext context, int sequence) {
        return new MusicCode(context, sequence);
    }

    /**
     * @throws IllegalArgumentException if {@code raw} is not a well-formed code
     */
    public static MusicCode parse(String raw) {
        if (raw == null) {
            throw new IllegalArgumentException("Music code is required");
        }
        Matcher matcher = PATTERN.matcher(raw);
        if (!matcher.matches()) {
            throw new IllegalArgumentException("Malformed music code '" + raw
                    + "': expected MAS-<CTX>-<NNNN>, e.g. MAS-CAV-0012");
        }
        MusicContext context = MusicContext.fromTag(matcher.group(1));
        int sequence = Integer.parseInt(matcher.group(2));
        if (sequence < MIN_SEQUENCE) {
            throw new IllegalArgumentException("Music code '" + raw + "' uses sequence 0000, "
                    + "which is reserved for 'unassigned'");
        }
        return new MusicCode(context, sequence);
    }

    public static boolean isValid(String raw) {
        try {
            parse(raw);
            return true;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    public String format() {
        return NAMESPACE + "-" + context.name() + "-" + String.format(java.util.Locale.ROOT, "%04d", sequence);
    }

    @Override
    public int compareTo(MusicCode other) {
        return format().compareTo(other.format());
    }

    @Override
    public String toString() {
        return format();
    }
}
