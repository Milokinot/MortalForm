package morltal.being.client.render;

import morltal.being.custom.Gender;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.entity.model.EntityModelLayers;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.render.state.CameraRenderState;
import net.minecraft.client.util.DefaultSkinHelper;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.entity.player.PlayerSkinType;
import net.minecraft.entity.player.SkinTextures;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import java.util.UUID;

/**
 * Renders villagers as players.
 *
 * <p>Registered over {@code EntityType.VILLAGER} with Fabric's renderer registry, which
 * replaces the factory vanilla uses. The villager keeps being a villager: AI, trades, sounds,
 * hitbox and name are untouched. Only the body is borrowed.
 *
 * <p>Gender comes from the UUID and is stable for that villager forever. The base skin is a
 * vanilla default skin picked by the same UUID, so a village looks like a village of people
 * rather than twenty copies of one player. Default skins ship in both arm layouts, so
 * {@link SkinLayouts} can give the chosen gender the matching one without converting pixels.
 */
public final class VillagerPlayerRenderer
        extends LivingEntityRenderer<VillagerEntity, PlayerEntityRenderState, PlayerEntityModel> {

    private final PlayerEntityModel wideModel;
    private final PlayerEntityModel slimModel;

    public VillagerPlayerRenderer(EntityRendererFactory.Context context) {
        super(context, new PlayerEntityModel(context.getPart(EntityModelLayers.PLAYER), false), 0.5F);
        this.wideModel = getModel();
        this.slimModel = new PlayerEntityModel(context.getPart(EntityModelLayers.PLAYER_SLIM), true);

        addFeature(new ClothesFeatureRenderer(this));
        addFeature(new BreastFeatureRenderer(this));
    }

    @Override
    public PlayerEntityRenderState createRenderState() {
        return new PlayerEntityRenderState();
    }

    @Override
    public void updateRenderState(VillagerEntity entity, PlayerEntityRenderState state, float tickDelta) {
        super.updateRenderState(entity, state, tickDelta);
        net.minecraft.client.render.entity.BipedEntityRenderer.updateBipedRenderState(
                entity, state, tickDelta, this.itemModelResolver);

        state.id = entity.getId();
        state.skinTextures = skinFor(entity);
        state.spectator = false;
        state.hatVisible = true;
        state.jacketVisible = true;
        state.leftPantsLegVisible = true;
        state.rightPantsLegVisible = true;
        state.leftSleeveVisible = true;
        state.rightSleeveVisible = true;
        state.capeVisible = false;
    }

    /**
     * A villager's display name is two lines — "Villager" then the profession, or a custom
     * name. A player nameplate is one line, so only the meaningful line is kept.
     *
     * <p>This is what the label renders: {@code EntityRenderer.updateRenderState} asks this
     * method for {@code state.displayName}.
     */
    @Override
    protected Text getDisplayName(VillagerEntity entity) {
        String[] lines = entity.getDisplayName().getString().split("\n");
        return Text.literal(lines[lines.length - 1].trim());
    }

    @Override
    public void render(PlayerEntityRenderState state, MatrixStack matrices,
                       OrderedRenderCommandQueue queue, CameraRenderState cameraState) {
        this.model = state.skinTextures != null && state.skinTextures.model() == PlayerSkinType.SLIM
                ? slimModel
                : wideModel;
        super.render(state, matrices, queue, cameraState);
    }

    @Override
    public Identifier getTexture(PlayerEntityRenderState state) {
        return state.skinTextures.body().texturePath();
    }

    private static SkinTextures skinFor(VillagerEntity entity) {
        UUID uuid = entity.getUuid();
        SkinTextures base = DefaultSkinHelper.getSkinTextures(uuid);
        return SkinLayouts.forModel(base, SkinLayouts.modelFor(genderFor(uuid)));
    }

    /** Stable 50/50 split. The low bit of a random UUID is as fair as anything cheaper. */
    private static Gender genderFor(UUID uuid) {
        return (uuid.getLeastSignificantBits() & 1L) == 0L ? Gender.FEMALE : Gender.MALE;
    }
}
