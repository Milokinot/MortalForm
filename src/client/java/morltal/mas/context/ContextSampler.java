package morltal.mas.context;

import morltal.mas.MasContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.biome.Biome;

import java.util.Optional;
import java.util.function.Predicate;

/**
 * Reads the world and produces a {@link MasContext}.
 *
 * <p>Every field comes from state the client already holds. Nothing here sends or waits on
 * a packet, which is the whole reason MAS can claim zero network cost.
 */
public final class ContextSampler {

    private final SituationTracker situations = new SituationTracker();

    /**
     * @return the snapshot, or empty when no player or world is loaded (main menu, loading,
     *         disconnecting). Callers must treat empty as "do nothing", not as an error.
     */
    public Optional<MasContext> sample(MinecraftClient client, long tick) {
        ClientPlayerEntity player = client.player;
        ClientWorld world = client.world;
        if (player == null || world == null) {
            return Optional.empty();
        }

        BlockPos pos = player.getBlockPos();
        Vec3d velocity = player.getVelocity();
        double horizontalSpeed = Math.sqrt(velocity.x * velocity.x + velocity.z * velocity.z);

        float maxHealth = player.getMaxHealth();
        float healthFraction = maxHealth <= 0f ? 1f : Math.min(1f, player.getHealth() / maxHealth);

        return Optional.of(new MasContext(
                tick,
                world.getTimeOfDay(),
                world.getTime() / 24000L,
                world.isRaining(),
                world.isThundering(),
                biomeId(world, pos),
                world.getRegistryKey().getValue().toString(),
                pos.getY(),
                world.getLightLevel(pos),
                horizontalSpeed,
                player.isOnGround(),
                player.isTouchingWater(),
                situations.sample(client, tick),
                healthFraction
        ));
    }

    private static String biomeId(ClientWorld world, BlockPos pos) {
        RegistryEntry<Biome> entry = world.getBiome(pos);
        return entry.getKey()
                .map(key -> key.getValue().toString())
                .orElse("minecraft:plains");
    }

    /**
     * Builds a resolver for {@code #tag} entries in track conditions.
     *
     * <p>A malformed tag id in a pack resolves to "no match" rather than throwing — one bad
     * descriptor must not take down music for the session.
     */
    public Predicate<String> biomeTagResolver(ClientWorld world, BlockPos pos) {
        RegistryEntry<Biome> entry = world.getBiome(pos);
        return rawTag -> {
            try {
                TagKey<Biome> tag = TagKey.of(RegistryKeys.BIOME, Identifier.of(rawTag));
                return entry.isIn(tag);
            } catch (RuntimeException e) {
                return false;
            }
        };
    }

    /** Convenience for callers that already have a context: resolver for the current player. */
    public Predicate<String> biomeTagResolver(MinecraftClient client) {
        ClientPlayerEntity player = client.player;
        ClientWorld world = client.world;
        if (player == null || world == null) {
            return tag -> false;
        }
        return biomeTagResolver(world, player.getBlockPos());
    }

    public void reset() {
        situations.reset();
    }
}
