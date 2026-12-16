package morltal.mas;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class SelectorTest {

    private static MasContext ctx(long tick, MasSituation situation) {
        return new MasContext(tick, 6000L, 1L, false, false, "minecraft:plains", "minecraft:overworld",
                70, 15, 0.0, true, false, situation, 1f);
    }

    private static MasContext idle(long tick) {
        return ctx(tick, MasSituation.IDLE);
    }

    private static TrackDescriptor track(String code, int priority, double weight, TrackConditions conditions) {
        return new TrackDescriptor(MusicCode.parse(code), "Track " + code, "", 1200, false, 20, 40,
                0.7f, priority, weight, conditions, "");
    }

    private static TrackDescriptor track(String code, int priority, double weight) {
        return track(code, priority, weight, TrackConditions.ANY);
    }

    @Test
    void highestPriorityWins() {
        Selector selector = new Selector();
        List<TrackDescriptor> tracks = List.of(
                track("MAS-AMB-0001", 0, 1.0),
                track("MAS-CMB-0001", 50, 1.0),
                track("MAS-VIL-0002", 10, 1.0)
        );
        Optional<TrackDescriptor> picked = selector.select(tracks, idle(0));

        assertTrue(picked.isPresent());
        assertEquals("MAS-CMB-0001", picked.get().code().format());
    }

    @Test
    void weightBreaksPriorityTies() {
        Selector selector = new Selector();
        List<TrackDescriptor> tracks = List.of(
                track("MAS-AMB-0001", 5, 0.2),
                track("MAS-AMB-0002", 5, 0.9)
        );
        assertEquals("MAS-AMB-0002", selector.select(tracks, idle(0)).orElseThrow().code().format());
    }

    @Test
    void fullDeterminismWhenEverythingTies() {
        Selector selector = new Selector();
        List<TrackDescriptor> tracks = new ArrayList<>(List.of(
                track("MAS-AMB-0003", 5, 1.0),
                track("MAS-AMB-0001", 5, 1.0),
                track("MAS-AMB-0002", 5, 1.0)
        ));

        assertEquals("MAS-AMB-0001", selector.select(tracks, idle(0)).orElseThrow().code().format());

        Random random = new Random(7);
        for (int i = 0; i < 10; i++) {
            Collections.shuffle(tracks, random);
            assertEquals("MAS-AMB-0001", selector.select(tracks, idle(0)).orElseThrow().code().format(),
                    "candidate order must not influence the pick");
        }
    }

    @Test
    void recentlyPlayedTracksAreSkippedWhileAFreshOneExists() {
        Selector selector = new Selector(8, 0);
        List<TrackDescriptor> tracks = List.of(
                track("MAS-AMB-0001", 5, 1.0),
                track("MAS-AMB-0002", 5, 1.0)
        );

        TrackDescriptor first = selector.select(tracks, idle(0)).orElseThrow();
        selector.onPlayed(first.code(), 0);

        TrackDescriptor second = selector.select(tracks, idle(1)).orElseThrow();
        assertEquals("MAS-AMB-0002", second.code().format());
    }

    @Test
    void everythingOnCooldownFallsBackToReplayInsteadOfSilence() {
        Selector selector = new Selector(8, 6000);
        List<TrackDescriptor> tracks = List.of(track("MAS-AMB-0001", 5, 1.0));

        TrackDescriptor only = selector.select(tracks, idle(0)).orElseThrow();
        selector.onPlayed(only.code(), 0);

        Optional<TrackDescriptor> again = selector.select(tracks, idle(10));
        assertTrue(again.isPresent(), "silence is worse than a repeat");
        assertEquals("MAS-AMB-0001", again.get().code().format());
    }

    @Test
    void cooldownOutlivesTheRecentWindowAndThenExpires() {
        Selector selector = new Selector(1, 100);
        List<TrackDescriptor> tracks = List.of(
                track("MAS-AMB-0001", 5, 1.0),
                track("MAS-AMB-0002", 1, 1.0),
                track("MAS-AMB-0003", 1, 1.0)
        );

        selector.onPlayed(MusicCode.parse("MAS-AMB-0001"), 0);
        selector.onPlayed(MusicCode.parse("MAS-AMB-0002"), 10);

        // capacity is 1, so 0001 has fallen out of `recent` but is still cooling down
        assertEquals(List.of(MusicCode.parse("MAS-AMB-0002")), selector.history().recent());
        assertTrue(selector.history().isCoolingDown(MusicCode.parse("MAS-AMB-0001"), 50, 100));
        assertFalse(selector.history().isCoolingDown(MusicCode.parse("MAS-AMB-0001"), 110, 100));

        // 0001 has the highest priority but is cooling down; 0002 is recent; 0003 is fresh
        assertEquals("MAS-AMB-0003", selector.select(tracks, idle(50)).orElseThrow().code().format());

        // once the cooldown expires, priority wins again
        assertEquals("MAS-AMB-0001", selector.select(tracks, idle(110)).orElseThrow().code().format());
    }

    @Test
    void nothingEligibleReturnsEmpty() {
        Selector selector = new Selector();
        TrackConditions needsCombat = new TrackConditions(null, null, null, null, null, null,
                List.of(MasSituation.COMBAT), null, null);
        List<TrackDescriptor> tracks = List.of(track("MAS-CMB-0001", 50, 1.0, needsCombat));

        assertTrue(selector.select(tracks, idle(0)).isEmpty());
        assertTrue(selector.select(List.of(), idle(0)).isEmpty());
        assertTrue(selector.select(null, idle(0)).isEmpty());
    }

    @Test
    void conditionsGateCandidatesBeforeTheyCanWinOnPriority() {
        Selector selector = new Selector();
        TrackConditions underground = new TrackConditions(null, null,
                IntRange.atMost(40), null, null, null, null, null, null);
        List<TrackDescriptor> tracks = List.of(
                track("MAS-AMB-0001", 0, 1.0),
                track("MAS-CAV-0001", 90, 1.0, underground)
        );

        assertEquals("MAS-AMB-0001", selector.select(tracks, idle(0)).orElseThrow().code().format(),
                "high priority does not override an unsatisfied condition");

        MasContext deep = new MasContext(0L, 6000L, 1L, false, false, "minecraft:plains",
                "minecraft:overworld", 12, 2, 0.0, true, false, MasSituation.IDLE, 1f);
        assertEquals("MAS-CAV-0001", selector.select(tracks, deep).orElseThrow().code().format());
    }

    @Test
    void preemptionNeedsAClearPriorityJump() {
        TrackDescriptor ambient = track("MAS-AMB-0001", 0, 1.0);
        TrackDescriptor village = track("MAS-VIL-0001", 19, 1.0);
        TrackDescriptor combat = track("MAS-CMB-0001", 20, 1.0);
        TrackDescriptor boss = track("MAS-BOS-0001", 75, 1.0);

        assertFalse(Selector.shouldPreempt(ambient, village), "19 is below the jump threshold");
        assertTrue(Selector.shouldPreempt(ambient, combat), "exactly 20 preempts");
        assertTrue(Selector.shouldPreempt(ambient, boss));
        assertFalse(Selector.shouldPreempt(combat, combat));
        assertTrue(Selector.shouldPreempt(null, ambient), "nothing playing means anything can start");
    }

    @Test
    void negativePrioritiesWorkToo() {
        Selector selector = new Selector();
        List<TrackDescriptor> tracks = List.of(
                track("MAS-AMB-0001", -10, 1.0),
                track("MAS-AMB-0002", -5, 1.0)
        );
        assertEquals("MAS-AMB-0002", selector.select(tracks, idle(0)).orElseThrow().code().format());
    }

    @Test
    void permissionGateExcludesTracksBeforeRanking() {
        Selector selector = new Selector();
        List<TrackDescriptor> tracks = List.of(
                track("MAS-AMB-0001", 0, 1.0),
                track("MAS-CMB-0001", 50, 1.0)
        );

        Optional<TrackDescriptor> withoutCombat = selector.select(tracks, idle(0), null,
                code -> !code.equals(MusicCode.parse("MAS-CMB-0001")));
        assertEquals("MAS-AMB-0001", withoutCombat.orElseThrow().code().format(),
                "a denied track is disqualified even when it has the higher priority");

        assertTrue(selector.select(tracks, idle(0), null, code -> false).isEmpty(),
                "when the seed denies everything, nothing is picked");
    }
}
