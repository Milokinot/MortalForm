package morltal.mas;

/** Inclusive integer range used by track conditions. */
public record IntRange(int min, int max) {

    public IntRange {
        if (max < min) {
            throw new IllegalArgumentException("Invalid range " + min + ".." + max + ": max is below min");
        }
    }

    public static IntRange of(int value) {
        return new IntRange(value, value);
    }

    public static IntRange atMost(int max) {
        return new IntRange(Integer.MIN_VALUE, max);
    }

    public static IntRange atLeast(int min) {
        return new IntRange(min, Integer.MAX_VALUE);
    }

    public static IntRange between(int min, int max) {
        return new IntRange(min, max);
    }

    public boolean contains(long value) {
        return value >= min && value <= max;
    }

    public boolean isUnbounded() {
        return min == Integer.MIN_VALUE && max == Integer.MAX_VALUE;
    }

    @Override
    public String toString() {
        if (isUnbounded()) {
            return "any";
        }
        if (min == Integer.MIN_VALUE) {
            return "<=" + max;
        }
        if (max == Integer.MAX_VALUE) {
            return ">=" + min;
        }
        return min + ".." + max;
    }
}
