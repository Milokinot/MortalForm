package morltal.being.client.mixin;

import morltal.being.client.MortalFormClient;
import morltal.being.client.render.SkinLayouts;
import morltal.being.custom.Gender;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.entity.player.SkinTextures;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Makes the local player's skin report the body model their gender calls for.
 *
 * <p>This is the whole arm-width feature. {@code EntityRenderManager} keeps one player
 * renderer per skin model and picks between them from {@code player.getSkin().model()};
 * overriding that value means the game itself selects the slim or wide renderer. No custom
 * renderer, no model surgery, no half-swapped limbs.
 *
 * <p>The model and the texture layout have to change together, so the work goes through
 * {@link SkinLayouts}: default skins are pointed at the matching vanilla variant, uploaded
 * skins are rewritten one arm face at a time.
 *
 * <p>Only the local player is touched. Other players keep their own skin's model, which is
 * also how the clothes renderer infers their gender.
 */
@Mixin(AbstractClientPlayerEntity.class)
public abstract class AbstractClientPlayerEntityMixin {

    @Inject(method = "getSkin", at = @At("RETURN"), cancellable = true)
    private void mortalform$forceConfiguredModel(CallbackInfoReturnable<SkinTextures> cir) {
        MinecraftClient client = MinecraftClient.getInstance();
        MortalFormClient holder = MortalFormClient.get();
        if (client == null || holder == null || client.player == null) {
            return;
        }
        if ((Object) this != client.player) {
            return;
        }

        SkinTextures original = cir.getReturnValue();
        if (original == null) {
            return;
        }

        Gender gender = holder.customization().get().gender();
        SkinTextures adjusted = SkinLayouts.forModel(original, SkinLayouts.modelFor(gender));
        if (adjusted != original) {
            cir.setReturnValue(adjusted);
        }
    }
}
