package morltal.mas.seed;

import java.util.Arrays;

/**
 * A permission seed: a string of {@code 1} and {@code 0} where {@code 1} means
 * "this track may play here" and {@code 0} means "it may not".
 *
 * <p>The leftmost character is bit 0. What bit 0 refers to is decided by
 * {@link MusicPermissions}, which maps bit positions to track codes — a seed on its own
 * only knows the bits.
 *
 * <p>Whitespace inside the string is ignored, so {@code "1010 1010"} and
 * {@code "10101010"} are the same seed. Every other character is an error; a seed with a
 * typo is rejected whole rather than interpreted around the mistake.
 */
public final class PlaySeed {

    private static final PlaySeed EMPTY = new PlaySeed(new boolean[0]);

    private final boolean[] bits;

    private PlaySeed(boolean[] bits) {
        this.bits = bits;
    }

    /** A seed with no characters. Missing bits are treated as allowed by the caller. */
    public static PlaySeed empty() {
        return EMPTY;
    }

    /** {@code length} bits, all {@code 1}. */
    public static PlaySeed allAllowed(int length) {
        if (length < 0) {
            throw new IllegalArgumentException("length cannot be negative: " + length);
        }
        boolean[] bits = new boolean[length];
        Arrays.fill(bits, true);
        return new PlaySeed(bits);
    }

    public static PlaySeed of(boolean... bits) {
        return new PlaySeed(bits == null ? new boolean[0] : bits.clone());
    }

    /**
     * @throws IllegalArgumentException if {@code raw} is null or contains anything other
     *                                  than {@code 0}, {@code 1} or whitespace
     */
    public static PlaySeed parse(String raw) {
        if (raw == null) {
            throw new IllegalArgumentException("seed is required");
        }
        int count = 0;
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c == '1' || c == '0') {
                count++;
            } else if (!Character.isWhitespace(c)) {
                throw new IllegalArgumentException("Invalid seed character '" + c
                        + "' at position " + (i + 1) + " (only 1, 0 and whitespace are allowed)");
            }
        }
        boolean[] bits = new boolean[count];
        int index = 0;
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c == '1') {
                bits[index++] = true;
            } else if (c == '0') {
                bits[index++] = false;
            }
        }
        return new PlaySeed(bits);
    }

    public int length() {
        return bits.length;
    }

    /**
     * Bit at {@code index}: {@code true} for {@code 1} (allowed), {@code false} for
     * {@code 0} (not allowed).
     *
     * @throws IndexOutOfBoundsException if index is outside {@code 0..length()-1}
     */
    public boolean allowed(int index) {
        if (index < 0 || index >= bits.length) {
            throw new IndexOutOfBoundsException("Bit " + index + " is outside a seed of length " + bits.length);
        }
        return bits[index];
    }

    /** How many bits are {@code 1}. */
    public int allowedCount() {
        int count = 0;
        for (boolean bit : bits) {
            if (bit) {
                count++;
            }
        }
        return count;
    }

    /** Canonical spelling: no whitespace, one character per bit, left to right. */
    @Override
    public String toString() {
        StringBuilder out = new StringBuilder(bits.length);
        for (boolean bit : bits) {
            out.append(bit ? '1' : '0');
        }
        return out.toString();
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof PlaySeed seed && Arrays.equals(bits, seed.bits);
    }

    @Override
    public int hashCode() {
        return Arrays.hashCode(bits);
    }
}
