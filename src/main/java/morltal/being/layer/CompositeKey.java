package morltal.being.layer;

/**
 * Cache identity for a composited texture: the layer stack's content hash plus the tier
 * ceiling it was resolved against.
 *
 * <p>Both parts are required. The same stack at 32x and at 64x produces different pixels;
 * the same ceiling with a different stack is a different image. Conversely, two entities
 * with identical stacks at the same ceiling share one composite — which is the whole point.
 */
public record CompositeKey(long layerHash, LayerTier ceiling) {

    public CompositeKey {
        if (ceiling == null || ceiling.isOff()) {
            throw new IllegalArgumentException("CompositeKey needs a real tier ceiling");
        }
    }

    public static CompositeKey of(LayerStack stack, LayerTier ceiling) {
        return new CompositeKey(stack.hash(), ceiling);
    }
}
