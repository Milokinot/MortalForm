package morltal.being.client.render;

import morltal.being.MortalForm;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;

import java.util.Locale;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Average skin colour per skin, as a texture.
 *
 * <p>The chest layer used to sample the player's own skin at the torso UVs. That is where
 * the shirt is painted, not where the skin is, so the result was two dark boxes on top of
 * the clothes. Reading the face instead and baking one flat colour fixes the actual problem
 * — the layer is skin, so it should be the colour of the person's skin, whatever their skin
 * file happens to wear.
 *
 * <p>Like {@link SkinConverter}, textures are only created during the client tick. The
 * render path reads a cache and falls back to a neutral tone until the real one exists.
 */
public final class SkinToneCache {

    /** Used only until a real sample lands, and for skins we cannot read. */
    private static final int FALLBACK_TONE = 0xFFC69C7B;

    private static final int MAX_PER_TICK = 4;

    private static final Map<Identifier, Integer> TONES = new ConcurrentHashMap<>();
    private static final Map<Integer, Identifier> TEXTURES = new ConcurrentHashMap<>();
    private static final Set<Identifier> FAILED = ConcurrentHashMap.newKeySet();
    private static final Queue<Identifier> PENDING = new ConcurrentLinkedQueue<>();
    private static final Set<Identifier> QUEUED = ConcurrentHashMap.newKeySet();

    private static volatile Identifier fallbackTexture;

    private SkinToneCache() {
    }

    /** The tone texture for a skin, or the neutral fallback while it is being prepared. */
    public static Identifier toneFor(Identifier skinId) {
        if (skinId == null) {
            return fallbackTexture;
        }
        Integer tone = TONES.get(skinId);
        if (tone == null) {
            request(skinId);
            return fallbackTexture;
        }
        Identifier texture = TEXTURES.get(tone);
        return texture != null ? texture : fallbackTexture;
    }

    public static void request(Identifier skinId) {
        if (TONES.containsKey(skinId) || FAILED.contains(skinId)) {
            return;
        }
        if (QUEUED.add(skinId)) {
            PENDING.add(skinId);
        }
    }

    /** Samples up to {@value #MAX_PER_TICK} new skins. Runs on the client tick. */
    public static void tick(MinecraftClient client) {
        if (fallbackTexture == null) {
            register(client, FALLBACK_TONE);
        }
        if (PENDING.isEmpty()) {
            return;
        }
        for (int i = 0; i < MAX_PER_TICK; i++) {
            Identifier skinId = PENDING.poll();
            if (skinId == null) {
                return;
            }
            QUEUED.remove(skinId);
            Integer tone = sample(client, skinId);
            if (tone == null) {
                FAILED.add(skinId);
                continue;
            }
            TONES.put(skinId, tone);
            register(client, tone);
        }
    }

    public static void invalidate() {
        TONES.clear();
        TEXTURES.clear();
        FAILED.clear();
        PENDING.clear();
        QUEUED.clear();
        fallbackTexture = null;
    }

    /**
     * Averages the lower half of the face: cheeks and chin, below the hair line, skipping
     * the eyes and mouth. Missing or unreadable skins simply have no tone.
     */
    private static Integer sample(MinecraftClient client, Identifier skinId) {
        SkinPixels.Pixels pixels = SkinPixels.read(client, skinId);
        if (pixels == null) {
            return null;
        }
        long red = 0;
        long green = 0;
        long blue = 0;
        int count = 0;
        for (int y = 11; y <= 15 && y < pixels.height(); y++) {
            for (int x = 8; x <= 15; x++) {
                int argb = pixels.at(x, y);
                if (((argb >>> 24) & 0xFF) < 64) {
                    continue;
                }
                int r = (argb >> 16) & 0xFF;
                int g = (argb >> 8) & 0xFF;
                int b = argb & 0xFF;
                if (r + g + b < 90) {
                    continue; // eyes, mouth, heavy shadow
                }
                red += r;
                green += g;
                blue += b;
                count++;
            }
        }
        if (count == 0) {
            return null;
        }
        return 0xFF000000
                | ((int) (red / count) << 16)
                | ((int) (green / count) << 8)
                | (int) (blue / count);
    }

    private static void register(MinecraftClient client, int argb) {
        if (TEXTURES.containsKey(argb)) {
            return;
        }
        String hex = String.format(Locale.ROOT, "%08x", argb);
        Identifier id = Identifier.of(MortalForm.MOD_ID, "dynamic/tone/" + hex);
        NativeImage image = new NativeImage(16, 16, false);
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                image.setColorArgb(x, y, argb);
            }
        }
        client.getTextureManager().registerTexture(id,
                new NativeImageBackedTexture(() -> "mortal-form skin tone", image));
        TEXTURES.put(argb, id);
        if (argb == FALLBACK_TONE) {
            fallbackTexture = id;
        }
    }
}
