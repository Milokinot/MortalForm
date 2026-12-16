package morltal.being.client.render;

import morltal.being.client.MortalFormClient;
import morltal.being.custom.Gender;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import net.minecraft.client.render.entity.feature.FeatureRendererContext;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.player.PlayerSkinType;
import net.minecraft.util.Identifier;

/**
 * Draws the player's clothes as a second model pass over the skin.
 *
 * <p>Why an overlay instead of a replacement skin: replacing {@code SkinTextures.body} would
 * require a complete skin texture, and we do not have the player's base pixels — skins are
 * downloaded textures, not resource-pack files. An overlay leaves the vanilla skin intact
 * and simply covers the parts it paints.
 *
 * <p>Gender comes from the skin model, not from a lookup table: {@code SLIM} is the female
 * body, {@code WIDE} the male one. That is also what made the model switch free — MF forces
 * the model through {@code getSkin()}, and this reads the result.
 */
public final class ClothesFeatureRenderer extends FeatureRenderer<PlayerEntityRenderState, PlayerEntityModel> {

    /**
     * Slightly larger than the body. Without it the overlay and the skin are coplanar and
     * z-fight; with it the clothes sit a hair outside, like a real second layer.
     */
    private static final float OVERLAY_SCALE = 1.01F;

    public ClothesFeatureRenderer(FeatureRendererContext<PlayerEntityRenderState, PlayerEntityModel> context) {
        super(context);
    }

    @Override
    public void render(MatrixStack matrices, OrderedRenderCommandQueue queue, int light,
                       PlayerEntityRenderState state, float limbAngle, float limbDistance) {
        MortalFormClient holder = MortalFormClient.get();
        if (holder == null || state.skinTextures == null) {
            return;
        }
        Gender gender = state.skinTextures.model() == PlayerSkinType.SLIM ? Gender.FEMALE : Gender.MALE;
        Identifier clothes = holder.clothesTexture(gender);
        if (clothes == null) {
            return;
        }

        matrices.push();
        matrices.scale(OVERLAY_SCALE, OVERLAY_SCALE, OVERLAY_SCALE);
        render(getContextModel(), clothes, matrices, queue, light, state, 0xFFFFFFFF, 0);
        matrices.pop();
    }
}
