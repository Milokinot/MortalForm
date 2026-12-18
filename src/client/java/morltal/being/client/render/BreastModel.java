package morltal.being.client.render;

import morltal.being.breast.BreastGeometry;
import morltal.being.uv.UvFace;
import morltal.being.uv.UvQuad;
import net.minecraft.client.model.ModelData;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.model.ModelPartBuilder;
import net.minecraft.client.model.ModelPartData;
import net.minecraft.client.model.ModelTransform;
import net.minecraft.client.model.TexturedModelData;
import net.minecraft.client.render.entity.model.EntityModel;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import org.joml.Vector3fc;

import java.util.EnumMap;
import java.util.Map;

/**
 * Two boxes on the chest, parameterised by {@link BreastGeometry}.
 *
 * <p>The cuboids are built once at a fixed base size and resized every frame with the part's
 * scale. Rebuilding geometry per frame would leak vertex buffers and cost more than the whole
 * feature; scaling a unit box costs three multiplications and gives the same pixels.
 *
 * <p>Both boxes share the same UV rectangle, so one atlas patch feeds both. That is what makes
 * {@link ChestAtlas} cheap: it bakes a single 10x4 patch, not one per side.
 *
 * <p>{@link #targets()} asks the model where its own faces ended up instead of hardcoding the
 * atlas layout. If the box is ever rebuilt at a different size, the atlas follows without a
 * second constant to keep in sync.
 */
public final class BreastModel extends EntityModel<PlayerEntityRenderState> {

    /** Size the cuboids are built at; every rendered size is a scale of this. */
    public static final float BASE_WIDTH = 4.0F;
    public static final float BASE_HEIGHT = 3.0F;
    public static final float BASE_DEPTH = 3.0F;

    /** UV origin of the shared patch. */
    private static final int UV_U = 0;
    private static final int UV_V = 0;

    /** Side of the atlas texture. Only the patch at the UV origin is ever written. */
    public static final int ATLAS = 64;

    private final ModelPart chest;
    private final ModelPart left;
    private final ModelPart right;

    private Map<UvFace, UvQuad> targets;

    public BreastModel() {
        super(buildRoot());
        this.chest = this.root.getChild("chest");
        this.left = this.chest.getChild("left");
        this.right = this.chest.getChild("right");
    }

    private static ModelPart buildRoot() {
        ModelData data = new ModelData();
        ModelPartData root = data.getRoot();

        ModelPartData chest = root.addChild("chest", ModelPartBuilder.create(),
                ModelTransform.origin(0.0F, 0.0F, 0.0F));

        // The right box grows toward -x, so both boxes can keep a positive scale. A negative
        // scale would mirror the winding and get the faces culled.
        chest.addChild("left", ModelPartBuilder.create()
                        .uv(UV_U, UV_V)
                        .cuboid(0.0F, 0.0F, 0.0F, BASE_WIDTH, BASE_HEIGHT, BASE_DEPTH),
                ModelTransform.origin(0.0F, 0.0F, 0.0F));
        chest.addChild("right", ModelPartBuilder.create()
                        .uv(UV_U, UV_V)
                        .cuboid(-BASE_WIDTH, 0.0F, 0.0F, BASE_WIDTH, BASE_HEIGHT, BASE_DEPTH),
                ModelTransform.origin(0.0F, 0.0F, 0.0F));

        return TexturedModelData.of(data, ATLAS, ATLAS).createModel();
    }

    /**
     * Mirrors the torso's pose so the chest turns and leans with the body, then places both
     * boxes according to the shape and the physics offset.
     */
    public void apply(ModelPart torso, BreastGeometry.Pair pair) {
        followTorso(torso);
        place(left, pair.left());
        place(right, pair.right());
    }

    private void followTorso(ModelPart torso) {
        this.chest.originX = torso.originX;
        this.chest.originY = torso.originY;
        this.chest.originZ = torso.originZ;
        this.chest.pitch = torso.pitch;
        this.chest.yaw = torso.yaw;
        this.chest.roll = torso.roll;
        this.chest.xScale = torso.xScale;
        this.chest.yScale = torso.yScale;
        this.chest.zScale = torso.zScale;
        this.chest.visible = true;
    }

    private static void place(ModelPart part, BreastGeometry.Box box) {
        part.originX = box.x();
        part.originY = box.y();
        part.originZ = box.z();
        part.xScale = box.width() / BASE_WIDTH;
        part.yScale = box.height() / BASE_HEIGHT;
        part.zScale = box.depth() / BASE_DEPTH;
        part.yaw = box.yawRadians();
        part.pitch = box.pitchRadians();
        part.roll = 0.0F;
        part.visible = true;
    }

    /** The model's own UV rectangles, one per face, in atlas pixels.
     *
     * <p>Read from the built cuboid rather than recomputed: the box UV layout is Minecraft's
     * business, and hardcoding it would break silently on a version bump.
     */
    public Map<UvFace, UvQuad> targets() {
        Map<UvFace, UvQuad> cached = this.targets;
        if (cached != null) {
            return cached;
        }
        EnumMap<UvFace, UvQuad> found = new EnumMap<>(UvFace.class);
        try {
            this.left.forEachCuboid(new MatrixStack(), (entry, name, index, cuboid) -> {
                for (ModelPart.Quad quad : cuboid.sides) {
                    Vector3fc direction = quad.direction();
                    UvFace face = UvFace.ofDirection(direction.x(), direction.y(), direction.z());
                    if (found.containsKey(face)) {
                        continue;
                    }
                    UvQuad rect = rectOf(quad);
                    if (rect != null) {
                        found.put(face, rect);
                    }
                }
            });
        } catch (RuntimeException e) {
            // A future model change should degrade to "no chest", not crash the renderer.
            found.clear();
        }
        this.targets = Map.copyOf(found);
        return this.targets;
    }

    private static UvQuad rectOf(ModelPart.Quad quad) {
        float minU = Float.MAX_VALUE;
        float minV = Float.MAX_VALUE;
        float maxU = -Float.MAX_VALUE;
        float maxV = -Float.MAX_VALUE;
        for (ModelPart.Vertex vertex : quad.vertices()) {
            minU = Math.min(minU, vertex.u());
            minV = Math.min(minV, vertex.v());
            maxU = Math.max(maxU, vertex.u());
            maxV = Math.max(maxV, vertex.v());
        }
        if (minU > maxU || minV > maxV) {
            return null;
        }
        // Vertex UVs are normalized on some versions and in atlas pixels on others. Detect
        // rather than guess: a rect that fits inside 0..1 is normalized.
        float scale = maxU <= 1.0001F && maxV <= 1.0001F ? ATLAS : 1.0F;
        int x1 = Math.round(minU * scale);
        int y1 = Math.round(minV * scale);
        int x2 = Math.round(maxU * scale);
        int y2 = Math.round(maxV * scale);
        if (x2 <= x1 || y2 <= y1) {
            return null;
        }
        return UvQuad.of(
                Math.max(0, Math.min(UvQuad.ATLAS - 1, x1)),
                Math.max(0, Math.min(UvQuad.ATLAS - 1, y1)),
                Math.max(1, Math.min(UvQuad.ATLAS, x2)),
                Math.max(1, Math.min(UvQuad.ATLAS, y2)));
    }
}
