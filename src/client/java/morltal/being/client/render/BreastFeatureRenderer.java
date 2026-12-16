package morltal.being.client.render;

import morltal.being.breast.BreastGeometry;
import morltal.being.breast.BreastMotion;
import morltal.being.breast.BreastShape;
import morltal.being.client.MortalFormClient;
import morltal.being.client.custom.Customization;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import net.minecraft.client.render.entity.feature.FeatureRendererContext;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.player.PlayerSkinType;
import net.minecraft.util.Identifier;

/**
 * Draws {@link BreastModel} on female bodies, textured by {@link ChestAtlas}.
 *
 * <p>Female is read from the skin model, not from a table: the customization forces the slim
 * model for female players, so by the time this runs the model already says which body this
 * is.
 *
 * <p>Which shape applies: the local player's saved shape for the local player, and
 * {@link BreastShape#DEFAULT} for everyone else. That is a deliberate client-only compromise —
 * per-player shape sync is a packet and a server-side model that does not exist yet — but it
 * is already better than the old global toggle, which drew the same chest on every female in
 * the world.
 */
public final class BreastFeatureRenderer extends FeatureRenderer<PlayerEntityRenderState, PlayerEntityModel> {

    private final BreastModel model = new BreastModel();

    public BreastFeatureRenderer(FeatureRendererContext<PlayerEntityRenderState, PlayerEntityModel> context) {
        super(context);
        ChestAtlas.setTargets(model.targets());
    }

    @Override
    public void render(MatrixStack matrices, OrderedRenderCommandQueue queue, int light,
                       PlayerEntityRenderState state, float limbAngle, float limbDistance) {
        MortalFormClient holder = MortalFormClient.get();
        if (holder == null) {
            ChestDebug.skip(state.id, ChestDebug.Skip.NO_HOLDER, "client not initialised");
            return;
        }
        if (state.skinTextures == null) {
            ChestDebug.skip(state.id, ChestDebug.Skip.NO_SKIN_STATE, "no skin textures on the render state");
            return;
        }
        if (state.skinTextures.model() != PlayerSkinType.SLIM) {
            ChestDebug.skip(state.id, ChestDebug.Skip.NOT_SLIM,
                    "model=" + state.skinTextures.model()
                            + " skin=" + state.skinTextures.body().texturePath());
            return;
        }

        Customization customization = holder.customization().get();
        if (!customization.breastEnabled()) {
            ChestDebug.skip(state.id, ChestDebug.Skip.DISABLED, "chest layer off in the panel");
            return;
        }

        BreastShape shape = holder.shapeFor(state.id);
        if (shape.isFlat()) {
            ChestDebug.skip(state.id, ChestDebug.Skip.FLAT, "shape=" + shape);
            return;
        }

        Identifier texture = ChestAtlas.textureFor(
                state.skinTextures.body().texturePath(), customization.uvPreset());
        if (texture == null) {
            ChestDebug.skip(state.id, ChestDebug.Skip.NO_TEXTURE,
                    "skin=" + state.skinTextures.body().texturePath()
                            + " preset=" + customization.uvPreset().id()
                            + " targets=" + ChestAtlas.targetCount()
                            + " " + ChestAtlas.describe(
                                    state.skinTextures.body().texturePath(), customization.uvPreset()));
            return;
        }

        BreastMotion.State motion = customization.physics()
                ? holder.motionFor(state.id)
                : BreastMotion.State.REST;
        BreastGeometry.Pair pair = BreastGeometry.of(shape, motion.offsetY(), motion.offsetZ());

        PlayerEntityModel body = getContextModel();
        if (body == null) {
            ChestDebug.skip(state.id, ChestDebug.Skip.NO_MODEL, "no context model");
            return;
        }
        model.apply(body.body, pair);
        // The shape is part of the line on purpose: if the panel says 1.00 and this says
        // 0.45, the problem is the shape lookup, not the geometry or the texture.
        ChestDebug.drawn(state.id, pair.left() + " shape=" + shape);
        render(model, texture, matrices, queue, light, state, 0xFFFFFFFF, 0);
    }
}
