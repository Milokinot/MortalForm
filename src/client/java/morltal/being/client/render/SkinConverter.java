package morltal.being.client.render;

import morltal.being.MortalForm;
import morltal.being.skin.SkinLayoutRemap;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.client.texture.TextureManager;
import net.minecraft.entity.player.PlayerSkinType;
import net.minecraft.util.Identifier;

import java.util.Locale;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Produces a texture whose arm layout matches the requested body shape.
 *
 * <p>The pixel work lives in {@link SkinLayoutRemap}; this is the client half: when to run
 * it, where the pixels come from, and how the result is registered.
 *
 * <p>Conversion costs a texture upload, so it never happens while a frame is drawn. The
 * render path asks {@link #cached} and keeps the unmodified skin for a frame or two while
 * {@link #tick} catches up — a brief wide arm beats a garbled one.
 *
 * <p>Default skins never reach this class: they exist in both layouts in the vanilla jar and
 * are handled by a texture path swap in {@link SkinLayouts}.
 */
public final class SkinConverter {

    /** Bounded so a server full of unseen skins cannot stall a tick. */
    private static final int MAX_PER_TICK = 4;

    private static final Map<Request, Identifier> CACHE = new ConcurrentHashMap<>();
    private static final Set<Request> FAILED = ConcurrentHashMap.newKeySet();
    private static final Queue<Request> PENDING = new ConcurrentLinkedQueue<>();
    private static final Set<Request> QUEUED = ConcurrentHashMap.newKeySet();

    private SkinConverter() {
    }

    /** One source texture going to one target layout. */
    private record Request(Identifier source, PlayerSkinType target) {
    }

    /** The converted texture, or {@code null} if it is not ready (or cannot be made). */
    public static Identifier cached(Identifier source, PlayerSkinType target) {
        return CACHE.get(new Request(source, target));
    }

    /** Asks for a conversion. Cheap and idempotent; safe to call from the render path. */
    public static void request(Identifier source, PlayerSkinType target) {
        Request request = new Request(source, target);
        if (CACHE.containsKey(request) || FAILED.contains(request)) {
            return;
        }
        if (QUEUED.add(request)) {
            PENDING.add(request);
        }
    }

    /** Performs at most {@value #MAX_PER_TICK} conversions. Runs on the client tick. */
    public static void tick(MinecraftClient client) {
        if (PENDING.isEmpty()) {
            return;
        }
        TextureManager textureManager = client.getTextureManager();
        for (int i = 0; i < MAX_PER_TICK; i++) {
            Request request = PENDING.poll();
            if (request == null) {
                return;
            }
            QUEUED.remove(request);
            Identifier result = convert(client, textureManager, request);
            if (result == null) {
                FAILED.add(request);
            } else {
                CACHE.put(request, result);
            }
        }
    }

    /** Drops every conversion. Called on resource reload, when skins may be replaced. */
    public static void invalidate() {
        CACHE.clear();
        FAILED.clear();
        PENDING.clear();
        QUEUED.clear();
    }

    private static Identifier convert(MinecraftClient client, TextureManager textureManager, Request request) {
        SkinPixels.Pixels source = SkinPixels.read(client, request.source());
        if (source == null || source.height() < SkinLayoutRemap.HEIGHT) {
            // A 64x32 legacy skin has no left arm or overlay of its own; leave it alone
            // rather than inventing pixels.
            return null;
        }

        int[] remapped = SkinLayoutRemap.remap(source.argb(), request.target() == PlayerSkinType.SLIM);

        NativeImage image = new NativeImage(SkinLayoutRemap.WIDTH, SkinLayoutRemap.HEIGHT, false);
        for (int y = 0; y < SkinLayoutRemap.HEIGHT; y++) {
            for (int x = 0; x < SkinLayoutRemap.WIDTH; x++) {
                image.setColorArgb(x, y, remapped[y * SkinLayoutRemap.WIDTH + x]);
            }
        }
        Identifier id = Identifier.of(MortalForm.MOD_ID,
                "dynamic/skin/" + request.target().asString() + "/" + sanitize(request.source()));
        textureManager.registerTexture(id, new NativeImageBackedTexture(
                () -> "mortal-form converted skin", image));
        return id;
    }

    private static String sanitize(Identifier id) {
        String raw = (id.getNamespace() + "_" + id.getPath()).toLowerCase(Locale.ROOT);
        StringBuilder out = new StringBuilder(raw.length());
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            boolean ok = (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9')
                    || c == '/' || c == '.' || c == '_' || c == '-';
            out.append(ok ? c : '_');
        }
        return out.toString();
    }
}
