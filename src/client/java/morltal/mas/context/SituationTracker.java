package morltal.mas.context;

import morltal.mas.MasSituation;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;

/**
 * Derives {@link MasSituation} from what the client already knows.
 *
 * <p>Priority order matters: a player who is being hit while their inventory is open is in
 * combat, not in a menu. Combat also has a short memory, so music does not flip back to
 * ambient the instant a sword swing ends.
 *
 * <p><b>Not implemented on purpose:</b> {@code VILLAGE} and {@code BOSS}. Both look cheap
 * and are not — detecting a village needs a structure or POI lookup, and boss detection
 * needs the boss bar HUD, which is client-rendered state rather than game state. Rather
 * than fake them with a distance guess that fires at the wrong times, they stay unreachable
 * until they get a real signal. Tracks that require them simply never match, which is the
 * honest failure.
 */
public final class SituationTracker {

    /** How long after the last hit a player is still considered to be fighting. */
    private static final int COMBAT_MEMORY_TICKS = 100;

    private long lastCombatTick = Long.MIN_VALUE;

    public MasSituation sample(MinecraftClient client, long tick) {
        ClientPlayerEntity player = client.player;
        if (player == null) {
            return MasSituation.IDLE;
        }

        if (player.isSleeping()) {
            return MasSituation.SLEEPING;
        }

        // hurtTime is authoritative on the client; getAttacking() is mostly server-side and
        // is only a bonus signal when it happens to be populated.
        if (player.hurtTime > 0 || player.getAttacking() != null) {
            lastCombatTick = tick;
        }
        if (lastCombatTick != Long.MIN_VALUE && tick - lastCombatTick <= COMBAT_MEMORY_TICKS) {
            return MasSituation.COMBAT;
        }

        if (client.currentScreen != null) {
            return MasSituation.MENU;
        }

        if (client.interactionManager != null && client.interactionManager.isBreakingBlock()) {
            return MasSituation.MINING;
        }

        return MasSituation.IDLE;
    }

    public void reset() {
        lastCombatTick = Long.MIN_VALUE;
    }
}
