package morltal.being.client.render;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.AbstractTexture;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.resource.Resource;
import net.minecraft.util.Identifier;

import java.io.IOException;
import java.io.InputStream;
import java.util.Optional;

/**
 * Reads the pixels of a skin texture, whichever way it happens to be stored.
 *
 * <p>Uploaded skins live in the texture manager as {@link NativeImageBackedTexture}. Default
 * skins and pack skins are {@code ResourceTexture}, which exposes no pixels, but their PNG
 * is still on the client's resource manager. Both end up here so callers do not care.
 *
 * <p>Pixels are ARGB, row-major, 64 wide. A 64x32 legacy skin reports height 32 and its
 * lower rows are transparent.
 */
final class SkinPixels {

    static final int WIDTH = 64;
    static final int HEIGHT = 64;

    private SkinPixels() {
    }

    static Pixels read(MinecraftClient client, Identifier id) {
        AbstractTexture texture = client.getTextureManager().getTexture(id);
        if (texture instanceof NativeImageBackedTexture backed) {
            NativeImage image = backed.getImage();
            if (image != null) {
                return copy(image);
            }
        }
        Optional<Resource> resource = client.getResourceManager().getResource(id);
        if (resource.isEmpty()) {
            return null;
        }
        try (InputStream stream = resource.get().getInputStream();
             NativeImage image = NativeImage.read(stream)) {
            return copy(image);
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    private static Pixels copy(NativeImage image) {
        int width = image.getWidth();
        int height = image.getHeight();
        if (width < WIDTH || height < 16) {
            return null;
        }
        // Vanilla skins are 64x64 and legacy ones 64x32. HD sets are 128 or 256 square, where
        // every texture region sits at double or quadruple the classic coordinates — so the
        // scale is a whole number and sampling every Nth pixel is exact, not an approximation.
        // Reading an HD skin as if it were 64x64 would copy the head into the torso slot and
        // leave the chest transparent, which looks exactly like "the feature does nothing".
        int scale = Math.max(1, width / WIDTH);
        int rows = Math.min(height / scale, HEIGHT);
        int[] argb = new int[WIDTH * HEIGHT];
        for (int y = 0; y < rows; y++) {
            int sourceY = Math.min(height - 1, y * scale);
            for (int x = 0; x < WIDTH; x++) {
                int sourceX = Math.min(width - 1, x * scale);
                argb[y * WIDTH + x] = image.getColorArgb(sourceX, sourceY);
            }
        }
        return new Pixels(argb, rows);
    }

    record Pixels(int[] argb, int height) {

        int at(int x, int y) {
            return argb[y * WIDTH + x];
        }
    }
}
