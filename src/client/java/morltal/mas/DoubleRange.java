package morltal.mas;

/** Inclusive floating-point range used by track conditions. */
public record DoubleRange(double min, double max) {

    public DoubleRange {
        if (Double.isNaN(min) || Double.isNaN(max)) {
            throw new IllegalArgumentException("Range bounds must not be NaN");
        }
        if (max < min) {
            throw new IllegalArgumentException("Invalid range " + min + ".." + max + ": max is below min");
        }
    }

    public static DoubleRange of(double value) {
        return new DoubleRange(value, value);
    }

    public static DoubleRange atMost(double max) {
        return new DoubleRange(Double.NEGATIVE_INFINITY, max);
    }

    public static DoubleRange atLeast(double min) {
        return new DoubleRange(min, Double.POSITIVE_INFINITY);
    }

    public static DoubleRange between(double min, double max) {
        return new DoubleRange(min, max);
    }

    public boolean contains(double value) {
        return value >= min && value <= max;
    }

    @Override
    public String toString() {
        if (min == Double.NEGATIVE_INFINITY && max == Double.POSITIVE_INFINITY) {
            return "any";
        }
        if (min == Double.NEGATIVE_INFINITY) {
            return "<=" + max;
        }
        if (max == Double.POSITIVE_INFINITY) {
            return ">=" + min;
        }
        return min + ".." + max;
    }
}
