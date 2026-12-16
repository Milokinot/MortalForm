package morltal.being.client.render;

import morltal.being.custom.Gender;
import net.minecraft.entity.player.PlayerSkinType;
import net.minecraft.entity.player.SkinTextures;
import net.minecraft.util.AssetInfo;
import net.minecraft.util.Identifier;

import java.util.Optional;

/**
 * Turns a skin into the layout its body shape needs.
 *
 * <p>Gender picks the model — wide (4-pixel arms) or slim (3-pixel arms) — but the model is
 * only half of it. The texture must be laid out for that model too, or the arms sample
 * rectangles that belong to other faces.
 *
 * <p>Two cases, in order:
 *
 * <ol>
 *   <li><b>Default skins</b> — Mojang ships every one of them in both layouts under
 *       {@code entity/player/wide/} and {@code entity/player/slim/}. Swapping the path is
 *       exact, free, and needs no pixel work. This covers every villager and any player
 *       without a custom skin.</li>
 *   <li><b>Everything else</b> — the skin was uploaded as one layout only. {@link SkinConverter}
 *       rewrites the arm faces. Until that finishes, the skin is returned untouched so the
 *       game keeps using its own model rather than showing a garbled arm.</li>
 * </ol>
 */
public final class SkinLayouts {

    private SkinLayouts() {
    }

    public static PlayerSkinType modelFor(Gender gender) {
        return gender == Gender.FEMALE ? PlayerSkinType.SLIM : PlayerSkinType.WIDE;
    }

    /** True for the default skins that exist in both layouts inside the vanilla jar. */
    public static boolean isDefaultSkin(Identifier assetId) {
        String path = assetId.getPath();
        return path.contains("entity/player/wide/") || path.contains("entity/player/slim/");
    }

    /**
     * Returns {@code base} rendered on {@code wanted}, with a matching texture layout.
     *
     * <p>Never throws and never returns a mismatched pair: when no matching texture can be
     * produced yet, the original skin is returned unchanged.
     */
    public static SkinTextures forModel(SkinTextures base, PlayerSkinType wanted) {
        if (base == null || wanted == null || base.model() == wanted) {
            return base;
        }
        Identifier bodyId = base.body().id();
        if (isDefaultSkin(bodyId)) {
            Identifier swapped = swapDefault(bodyId, wanted);
            if (swapped != null) {
                return withBody(base, swapped, wanted);
            }
        }
        Identifier converted = SkinConverter.cached(base.body().texturePath(), wanted);
        if (converted == null) {
            SkinConverter.request(base.body().texturePath(), wanted);
            return base;
        }
        return withBody(base, converted, wanted);
    }

    /** {@code entity/player/wide/x} becomes {@code .../slim/x} and the other way round. */
    static Identifier swapDefault(Identifier bodyId, PlayerSkinType wanted) {
        String path = bodyId.getPath();
        String from = wanted == PlayerSkinType.SLIM ? "entity/player/wide/" : "entity/player/slim/";
        String to = wanted == PlayerSkinType.SLIM ? "entity/player/slim/" : "entity/player/wide/";
        if (!path.contains(from)) {
            return null;
        }
        return Identifier.of(bodyId.getNamespace(), path.replace(from, to));
    }

    private static SkinTextures withBody(SkinTextures base, Identifier bodyId, PlayerSkinType wanted) {
        // The one-argument constructor derives texturePath from the asset id, which is how
        // DefaultSkinHelper builds its skins: id "entity/player/wide/steve" is served from
        // "textures/entity/player/wide/steve.png". The converted textures are registered
        // under their own full path, so this only changes the default-skin case; for those
        // the derived path is exactly the file we want.
        AssetInfo.TextureAssetInfo body = isDefaultSkin(bodyId)
                ? new AssetInfo.TextureAssetInfo(bodyId)
                : new AssetInfo.TextureAssetInfo(bodyId, bodyId);
        return base.withOverride(SkinTextures.SkinOverride.create(
                Optional.of(body), Optional.empty(), Optional.empty(), Optional.of(wanted)));
    }
}
