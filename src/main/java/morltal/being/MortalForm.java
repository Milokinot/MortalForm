package morltal.being;

import morltal.being.layer.LayerCategory;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.loader.api.FabricLoader;

import net.minecraft.util.Identifier;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Arrays;

/**
 * Mortal Form entrypoint.
 *
 * <p>This is the MF side. MAS boots separately from
 * {@code morltal.being.client.MortalFormClient} and is gated by MFK; a failed gate must
 * leave MF running, so nothing here touches MAS.
 */
public class MortalForm implements ModInitializer {

	public static final String MOD_ID = "mortal-form";

	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitialize() {
		String version = FabricLoader.getInstance().getModContainer(MOD_ID)
				.map(container -> container.getMetadata().getVersion().getFriendlyString())
				.orElse("dev");

		LOGGER.info("Mortal Form {} initialising", version);
		LOGGER.info("Layer categories: {}", Arrays.toString(LayerCategory.values()));
	}

	public static Identifier id(String path) {
		return Identifier.of(MOD_ID, path);
	}
}
