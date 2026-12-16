package morltal.being.client;

import morltal.being.MortalForm;
import morltal.being.breast.BreastMotion;
import morltal.being.breast.BreastShape;
import morltal.being.client.custom.CustomizationStore;
import morltal.being.client.hub.CustomizationScreen;
import morltal.being.client.render.BreastFeatureRenderer;
import morltal.being.client.render.ChestAtlas;
import morltal.being.client.render.ClothesFeatureRenderer;
import morltal.being.client.render.LayerPack;
import morltal.being.client.render.LayerPackLoader;
import morltal.being.client.render.LayerTextureService;
import morltal.being.client.render.ResourcePixelSource;
import morltal.being.client.render.SkinConverter;
import morltal.being.client.render.SkinToneCache;
import morltal.being.client.render.VillagerPlayerRenderer;
import morltal.being.custom.Gender;
import morltal.being.custom.GenderFilter;
import morltal.being.layer.DrawOp;
import morltal.being.layer.LayerDef;
import morltal.being.layer.LayerRegistry;
import morltal.being.layer.LayerStack;
import morltal.being.layer.LayerTier;
import morltal.being.layer.VariantPicker;
import morltal.mas.MasClient;
import morltal.mas.registry.TrackRegistryLoader;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.entity.feature.FeatureRendererContext;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.resource.ResourceType;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Client entrypoint.
 *
 * <p>Owns both client runtimes and both resource-reload listeners:
 *
 * <ul>
 *   <li><b>MF</b> — layer descriptors load into a {@link LayerRegistry}; pixels come from
 *       {@link ResourcePixelSource}; {@link LayerTextureService} composites and registers
 *       one texture per distinct stack. The clothes overlay and the J panel sit on top.</li>
 *   <li><b>MAS</b> — track descriptors load into {@link MasClient}; the tick loop samples,
 *       selects and plays.</li>
 * </ul>
 *
 * <p>Reload order does not matter between them: MF invalidates its own composite cache when
 * its layers change, MAS replaces its track list wholesale.
 */
public class MortalFormClient implements ClientModInitializer {

    /** Clothes overlays are authored at the full player-skin resolution. */
    private static final LayerTier CLOTHES_TIER = LayerTier.X64;

    private static volatile MortalFormClient instance;

    private final MasClient mas = new MasClient();
    private final CustomizationStore customization = new CustomizationStore();

    /** Per-entity chest spring state. Client-only and pruned to the players currently loaded. */
    private final Map<Integer, BreastMotion.State> motions = new ConcurrentHashMap<>();

    /** One line per session recording which ids the world actually uses. See {@link #logIdentities}. */
    private boolean identityLogged;

    private ResourcePixelSource pixels;
    private LayerTextureService textures;
    private volatile LayerPack pack = LayerPack.empty();

    private final Identifier[] clothesTextures = new Identifier[Gender.values().length];
    private final boolean[] clothesResolved = new boolean[Gender.values().length];

    /** Set on reload; the next tick rebuilds both overlays outside any draw pass. */
    private boolean rebuildClothes = true;

    private KeyBinding customizeKey;

    public static MortalFormClient get() {
        return instance;
    }

    @Override
    public void onInitializeClient() {
        instance = this;
        MinecraftClient client = MinecraftClient.getInstance();

        pixels = new ResourcePixelSource(client);
        textures = new LayerTextureService(client, pixels);

        ResourceManagerHelper.get(ResourceType.CLIENT_RESOURCES).registerReloadListener(
                new LayerPackLoader(this::onLayersLoaded));
        ResourceManagerHelper.get(ResourceType.CLIENT_RESOURCES)
                .registerReloadListener(new TrackRegistryLoader(mas::setTracks));

        ClientTickEvents.END_CLIENT_TICK.register(mas::onEndTick);
        ClientTickEvents.END_CLIENT_TICK.register(this::onEndTick);

        customizeKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.mortal-form.customize",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_J,
                KeyBinding.Category.create(MortalForm.id("customize"))));

        LivingEntityFeatureRendererRegistrationCallback.EVENT.register(MortalFormClient::registerFeatures);
        EntityRendererRegistry.register(EntityType.VILLAGER, VillagerPlayerRenderer::new);

        MortalForm.LOGGER.info("Mortal Form client ready - MAS {} - {}",
                mas.isEnabled() ? "on" : "off",
                customization.get().gender().displayName().toLowerCase(java.util.Locale.ROOT));
    }

    /**
     * Adds the clothes and chest layers to the vanilla player renderers.
     *
     * <p>Fabric invokes this for the two player renderers (wide and slim) as well as every
     * mob, so the type check matters: without it, every living entity would try to wear a
     * player-shaped overlay.
     */
    private static void registerFeatures(EntityType<? extends LivingEntity> entityType,
                                         LivingEntityRenderer<?, ?, ?> renderer,
                                         LivingEntityFeatureRendererRegistrationCallback.RegistrationHelper helper,
                                         EntityRendererFactory.Context context) {
        if (entityType != EntityType.PLAYER) {
            return;
        }
        @SuppressWarnings("unchecked")
        FeatureRendererContext<PlayerEntityRenderState, PlayerEntityModel> model =
                (FeatureRendererContext<PlayerEntityRenderState, PlayerEntityModel>) renderer;
        helper.register(new ClothesFeatureRenderer(model));
        helper.register(new BreastFeatureRenderer(model));
    }

    private void onEndTick(MinecraftClient client) {
        // Skins that need a different arm layout, and skin tones for the chest layer, are
        // prepared here: both upload textures, and a texture upload must not happen inside a
        // draw pass.
        SkinConverter.tick(client);
        SkinToneCache.tick(client);
        ChestAtlas.tick(client);
        tickMotions(client);
        logIdentities(client);

        if (rebuildClothes) {
            rebuildClothes = false;
            // Build here rather than in the reload listener: this uploads a texture, and a
            // texture upload belongs outside a draw pass.
            for (Gender gender : Gender.values()) {
                clothesTexture(gender);
            }
        }
        while (customizeKey.wasPressed()) {
            if (client.currentScreen == null) {
                client.setScreen(new CustomizationScreen(customization));
            }
        }

        // Pending config changes are only persisted once no screen is open, so dragging a
        // slider costs one write at the end instead of one per tick. The in-memory value is
        // always live, which is what the renderer reads.
        if (client.currentScreen == null) {
            customization.flush();
        }
    }

    private void onLayersLoaded(LayerPack loaded) {
        this.pack = loaded;
        pixels.setPack(loaded);
        pixels.invalidate();
        textures.invalidate();
        SkinConverter.invalidate();
        SkinToneCache.invalidate();
        ChestAtlas.invalidate();
        Arrays.fill(clothesResolved, false);
        Arrays.fill(clothesTextures, null);
        rebuildClothes = true;
        MortalForm.LOGGER.info("MF layer pack loaded: {} layer(s)", loaded.registry().size());
    }

    /**
     * The composited clothes texture for a gender, or {@code null} when the pack has none.
     *
     * <p>Resolved once per gender and pack reload, not per frame. The composite itself is
     * cached by {@link LayerTextureService}; this only remembers the identifier so the
     * render path is a field read.
     */
    public Identifier clothesTexture(Gender gender) {
        int index = gender.ordinal();
        if (clothesResolved[index]) {
            return clothesTextures[index];
        }
        clothesResolved[index] = true;

        List<LayerDef> defs = texturedClothes(gender);
        if (defs.isEmpty()) {
            return null;
        }
        LayerStack stack = LayerStack.build(defs, VariantPicker.first());
        clothesTextures[index] = textures.textureFor(stack, CLOTHES_TIER).orElse(null);
        return clothesTextures[index];
    }

    /** Garment names for the panel, limited to layers that actually have a texture on disk. */
    public List<String> clothesNames(Gender gender) {
        List<String> names = new ArrayList<>();
        for (LayerDef def : texturedClothes(gender)) {
            names.add(GenderFilter.garmentName(def));
        }
        return names;
    }

    private List<LayerDef> texturedClothes(Gender gender) {
        List<LayerDef> usable = new ArrayList<>();
        // Garments only: a body layer is drawn with the skin, never composited into the
        // clothes overlay, or the shading would double up on every player.
        for (LayerDef def : GenderFilter.clothesFor(pack.registry(), gender)) {
            LayerTier tier = def.resolveTier(CLOTHES_TIER);
            if (tier.isOff()) {
                continue;
            }
            String variant = def.variants().get(0);
            DrawOp op = new DrawOp(def.key(), tier, variant, def.key().depth());
            if (pixels.load(op) != null) {
                usable.add(def);
            }
        }
        return usable;
    }

    public MasClient mas() {
        return mas;
    }

    public CustomizationStore customization() {
        return customization;
    }

    /**
     * The shape that applies to an entity.
     *
     * <p>The local player gets the saved shape; everyone else gets the default. This is the
     * honest limit of a client-only feature: there is no per-player shape on the wire yet, so
     * pretending to know a stranger's settings would be a lie the renderer tells every frame.
     */
    public BreastShape shapeFor(int entityId) {
        return isLocalBody(entityId) ? customization.get().shape() : BreastShape.DEFAULT;
    }

    /**
     * Whether a render-state id belongs to the local player.
     *
     * <p>Id equality is the precise answer and is tried first. It is not sufficient: the render
     * state's id and {@code ClientPlayerEntity#getId()} have been observed to disagree (70
     * against 104 in the same session). When they disagree the old code silently handed the
     * local player {@link BreastShape#DEFAULT}, so the panel looked broken while writing the
     * config perfectly.
     *
     * <p>In singleplayer there is exactly one player, so any player body <em>is</em> the local
     * one — that is the definition, not a guess, and it removes the dependency on an id that is
     * evidently unreliable in the render path. Multiplayer keeps strict id matching, because
     * there the id is the only thing separating you from everyone else.
     */
    private static boolean isLocalBody(int entityId) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null) {
            return false;
        }
        if (client.player.getId() == entityId) {
            return true;
        }
        return client.isInSingleplayer();
    }

    /** Current spring state for an entity, or rest when it has not moved. */
    public BreastMotion.State motionFor(int entityId) {
        BreastMotion.State exact = motions.get(entityId);
        if (exact != null) {
            return exact;
        }
        // Same identity problem as shapeFor: the spring is stepped under the real player id,
        // so a mismatched render id reads REST forever and the chest never moves.
        if (MinecraftClient.getInstance().isInSingleplayer() && motions.size() == 1) {
            return motions.values().iterator().next();
        }
        return BreastMotion.State.REST;
    }

    /**
     * Advances the chest springs at the tick rate, not the frame rate.
     *
     * <p>Driving the physics also has to happen at a fixed step or the spring behaves
     * differently at 30 and 240 fps. Vertical velocity is the main input: jump up and the
     * chest lags down, land and it overshoots. Walking adds a small bob on top.
     */
    private void tickMotions(MinecraftClient client) {
        if (client.world == null) {
            motions.clear();
            return;
        }
        Set<Integer> present = new HashSet<>();
        for (PlayerEntity player : client.world.getPlayers()) {
            int id = player.getId();
            present.add(id);

            net.minecraft.util.math.Vec3d velocity = player.getVelocity();
            float horizontal = (float) Math.sqrt(velocity.x * velocity.x + velocity.z * velocity.z);
            float drive = (float) (velocity.y * 2.5)
                    + (float) Math.sin(player.age * 0.55) * horizontal * 2.0F;
            drive = Math.max(-2.0F, Math.min(2.0F, drive));

            BreastMotion.State state = motions.getOrDefault(id, BreastMotion.State.REST);
            BreastMotion.State next = BreastMotion.step(state, drive, 0.55F, 0.4F, 1.0F / 20.0F);
            if (next.isResting()) {
                motions.remove(id);
            } else {
                motions.put(id, next);
            }
        }
        motions.keySet().removeIf(id -> !present.contains(id));
    }

    /**
     * Records, once per session, the id the client calls the local player and the ids that
     * actually exist in the world.
     *
     * <p>Those two were not the same number and nothing said so; the chest simply used the
     * default shape for everyone and the panel looked broken. One line at join time turns a
     * silent identity mismatch into a fact, for the price of one log line.
     */
    private void logIdentities(MinecraftClient client) {
        if (identityLogged || client.world == null || client.player == null) {
            return;
        }
        identityLogged = true;
        List<Integer> ids = new ArrayList<>();
        for (PlayerEntity player : client.world.getPlayers()) {
            ids.add(player.getId());
        }
        MortalForm.LOGGER.info("Chest identity: local player id {} - player ids in world {}",
                client.player.getId(), ids);
    }

    public LayerRegistry layers() {
        return pack.registry();
    }

    public ResourcePixelSource pixels() {
        return pixels;
    }

    public LayerTextureService textures() {
        return textures;
    }
}
