package morltal.being.client.render;

import morltal.being.MortalForm;
import morltal.being.layer.PixelData;
import morltal.being.uv.UvAtlas;
import morltal.being.uv.UvFace;
import morltal.being.uv.UvPreset;
import morltal.being.uv.UvQuad;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;

import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Bakes the chest atlas: the player's own pixels, rearranged into the model's UV rectangles.
 *
 * <p>One texture per (skin, preset). Twenty players with the same skin share one upload, and
 * the render path is a map lookup plus a texture bind.
 *
 * <p>Textures are only created during the client tick, never inside a draw pass — the same
 * rule {@link SkinConverter} and {@link SkinToneCache} follow, for the same reason: uploading
 * inside a draw pass re-enters the texture manager mid-frame.
 *
 * <p>Until a bake lands, {@link #textureFor} returns {@code null} and the renderer skips the
 * chest for that frame. Popping in one tick late is better than drawing a white box.
 *
 * <p>A failed bake is <em>not</em> permanent. Skins are a network download: for the first few
 * frames after joining, the texture genuinely is not there yet, and treating that as final
 * disabled the chest for the rest of the session. Attempts are now counted instead, so a
 * transient miss recovers on the next tick and a genuinely broken skin gives up quietly after
 * {@value #MAX_ATTEMPTS} tries rather than retrying forever.
 */
public final class ChestAtlas {

    private static final int MAX_PER_TICK = 4;

    /** Roughly two seconds of ticks: long enough for a skin download, short enough to stop. */
    private static final int MAX_ATTEMPTS = 40;

    private record Key(Identifier skin, UvPreset preset) {
    }

    private static final Map<Key, Identifier> READY = new ConcurrentHashMap<>();
    private static final Map<Key, Integer> ATTEMPTS = new ConcurrentHashMap<>();
    private static final Queue<Key> PENDING = new ConcurrentLinkedQueue<>();
    private static final Set<Key> QUEUED = ConcurrentHashMap.newKeySet();

    private static volatile Map<UvFace, UvQuad> targets = Map.of();

    private ChestAtlas() {
    }

    /** Called once by the renderer with the model's own UV rectangles. */
    public static void setTargets(Map<UvFace, UvQuad> modelTargets) {
        if (modelTargets == null || modelTargets.isEmpty()) {
            MortalForm.LOGGER.warn("Chest model reported no UV rectangles - the chest layer cannot bake");
            return;
        }
        if (modelTargets.equals(targets)) {
            return;
        }
        targets = Map.copyOf(modelTargets);
        MortalForm.LOGGER.info("Chest atlas targets: {}", targets);
        invalidate();
    }

    /** How many faces the model reports. Zero means every bake would be blank. */
    public static int targetCount() {
        return targets.size();
    }

    /** The baked atlas for this skin and preset, or {@code null} while it is being prepared. */
    public static Identifier textureFor(Identifier skinId, UvPreset preset) {
        if (skinId == null || preset == null || targets.isEmpty()) {
            return null;
        }
        Key key = new Key(skinId, preset);
        Identifier ready = READY.get(key);
        if (ready != null) {
            return ready;
        }
        request(key);
        return null;
    }

    /**
     * Why this key has no texture yet, for the log line the renderer prints on a skip.
     *
     * <p>Written for a human reading one line: "3/40 attempts" means wait, "gave up" means the
     * skin is unusable and no amount of waiting will help.
     */
    public static String describe(Identifier skinId, UvPreset preset) {
        if (skinId == null || preset == null) {
            return "no skin or preset";
        }
        int attempts = ATTEMPTS.getOrDefault(new Key(skinId, preset), 0);
        if (attempts >= MAX_ATTEMPTS) {
            return "gave up after " + attempts + " bake attempts";
        }
        return "attempt " + attempts + "/" + MAX_ATTEMPTS;
    }

    private static void request(Key key) {
        if (READY.containsKey(key)) {
            return;
        }
        if (ATTEMPTS.getOrDefault(key, 0) >= MAX_ATTEMPTS) {
            return;
        }
        if (QUEUED.add(key)) {
            PENDING.add(key);
        }
    }

    /** Bakes up to {@value #MAX_PER_TICK} atlases. Runs on the client tick. */
    public static void tick(MinecraftClient client) {
        if (PENDING.isEmpty() || targets.isEmpty()) {
            return;
        }
        for (int i = 0; i < MAX_PER_TICK; i++) {
            Key key = PENDING.poll();
            if (key == null) {
                return;
            }
            QUEUED.remove(key);
            Identifier texture = bake(client, key);
            if (texture != null) {
                READY.put(key, texture);
                ATTEMPTS.remove(key);
                continue;
            }
            int attempts = ATTEMPTS.merge(key, 1, Integer::sum);
            if (attempts >= MAX_ATTEMPTS) {
                MortalForm.LOGGER.warn("Chest atlas gave up on {} ({}) after {} attempts - "
                        + "the skin is missing or not a readable image", key.skin(), key.preset().id(), attempts);
            }
        }
    }

    public static void invalidate() {
        READY.clear();
        ATTEMPTS.clear();
        PENDING.clear();
        QUEUED.clear();
        // The previous "drew / paused" verdicts described the old textures; say them again.
        ChestDebug.reset();
    }

    private static Identifier bake(MinecraftClient client, Key key) {
        SkinPixels.Pixels pixels = SkinPixels.read(client, key.skin());
        if (pixels == null) {
            return null;
        }
        PixelData skin = toPixelData(pixels);
        PixelData atlas = UvAtlas.bake(BreastModel.ATLAS, skin, key.preset().layout(), targets);

        Identifier id = MortalForm.id("dynamic/chest/" + Integer.toHexString(keyHash(key)));
        NativeImage image = new NativeImage(atlas.width(), atlas.height(), false);
        for (int y = 0; y < atlas.height(); y++) {
            for (int x = 0; x < atlas.width(); x++) {
                image.setColorArgb(x, y, atlas.pixel(x, y));
            }
        }
        client.getTextureManager().registerTexture(id, new NativeImageBackedTexture(
                () -> "mortal-form chest " + key.preset().id(), image));
        return id;
    }

    private static PixelData toPixelData(SkinPixels.Pixels pixels) {
        int[] argb = new int[64 * 64];
        int height = Math.min(64, Math.max(1, pixels.height()));
        System.arraycopy(pixels.argb(), 0, argb, 0, Math.min(argb.length, height * 64));
        return PixelData.of(64, 64, argb);
    }

    private static int keyHash(Key key) {
        int hash = key.skin().hashCode();
        hash = 31 * hash + key.preset().ordinal();
        hash = 31 * hash + targets.hashCode();
        return hash;
    }
}
