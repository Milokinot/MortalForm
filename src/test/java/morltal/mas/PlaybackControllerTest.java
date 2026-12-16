package morltal.mas;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PlaybackControllerTest {

    private static final float EPSILON = 0.0001f;

    private static TrackDescriptor track(String code, int length, int fadeIn, int fadeOut,
                                         float volume, boolean loop) {
        return new TrackDescriptor(MusicCode.parse(code), "Track " + code, "", length, loop,
                fadeIn, fadeOut, volume, 0, 1.0, TrackConditions.ANY, "");
    }

    private static TrackDescriptor ambient() {
        return track("MAS-AMB-0001", 100, 10, 20, 0.8f, false);
    }

    private static TrackDescriptor combat() {
        return track("MAS-CMB-0001", 100, 10, 20, 0.8f, false);
    }

    private static void assertVolume(float expected, float actual, String message) {
        assertEquals(expected, actual, EPSILON, message);
    }

    @Test
    void startsSilentAndRampsIn() {
        PlaybackController playback = new PlaybackController();
        playback.play(0, ambient());

        assertEquals(PlaybackController.State.FADING_IN, playback.state());
        assertVolume(0f, playback.volume(0), "a fade-in starts at silence");
        assertVolume(0.4f, playback.volume(5), "halfway through a 10 tick fade-in at 0.8 volume");
        assertVolume(0.8f, playback.volume(10), "fade-in complete");

        playback.update(9);
        assertEquals(PlaybackController.State.FADING_IN, playback.state());
        playback.update(10);
        assertEquals(PlaybackController.State.PLAYING, playback.state());
        assertVolume(0.8f, playback.volume(50), "full volume while playing");
    }

    @Test
    void fadesOutOverTheTailOfTheTrackAndThenIdles() {
        PlaybackController playback = new PlaybackController();
        playback.play(0, ambient());
        playback.update(10);
        assertEquals(PlaybackController.State.PLAYING, playback.state());

        playback.update(79);
        assertEquals(PlaybackController.State.PLAYING, playback.state(), "79 is before the fade-out start");
        playback.update(80);
        assertEquals(PlaybackController.State.FADING_OUT, playback.state(), "fade-out starts at length - fadeOut");

        assertVolume(0.4f, playback.volume(90), "halfway out");
        playback.update(100);
        assertEquals(PlaybackController.State.IDLE, playback.state());
        assertTrue(playback.current().isEmpty());
        assertVolume(0f, playback.volume(100), "silent once idle");
    }

    @Test
    void preemptionIsFadeOutThenGapThenFadeIn() {
        PlaybackController playback = new PlaybackController();
        playback.setGapTicks(20);

        playback.play(0, ambient());
        playback.update(10);
        assertEquals(PlaybackController.State.PLAYING, playback.state());

        playback.play(50, combat());
        assertEquals(PlaybackController.State.FADING_OUT, playback.state());
        assertVolume(0.4f, playback.volume(60), "ten ticks into a twenty tick fade-out");

        playback.update(70);
        assertEquals(PlaybackController.State.GAP, playback.state());
        assertTrue(playback.current().isEmpty(), "nothing owns the output during the gap");
        assertVolume(0f, playback.volume(75), "silence in the gap");

        playback.update(89);
        assertEquals(PlaybackController.State.GAP, playback.state(), "gap is not over yet");

        playback.update(90);
        assertEquals(PlaybackController.State.FADING_IN, playback.state());
        assertEquals("MAS-CMB-0001", playback.current().orElseThrow().code().format());
        assertVolume(0.4f, playback.volume(95), "fading in on the queued track");

        playback.update(100);
        assertEquals(PlaybackController.State.PLAYING, playback.state());
    }

    @Test
    void requestingDuringAFadeReplacesTheQueueWithoutRestartingTheFade() {
        PlaybackController playback = new PlaybackController();
        TrackDescriptor village = track("MAS-VIL-0001", 100, 10, 20, 0.8f, false);

        playback.play(0, ambient());
        playback.update(10);
        playback.play(50, combat());
        playback.play(55, village);

        assertEquals(PlaybackController.State.FADING_OUT, playback.state());
        assertVolume(0.4f, playback.volume(60),
                "the fade is still measured from tick 50, not from the second request");
        assertEquals("MAS-VIL-0001", playback.pending().orElseThrow().code().format());

        playback.update(70);
        playback.update(90);
        assertEquals("MAS-VIL-0001", playback.current().orElseThrow().code().format());
    }

    @Test
    void stopFadesOutThenGoesIdleWithoutPromotingAnything() {
        PlaybackController playback = new PlaybackController();
        playback.play(0, ambient());
        playback.update(10);

        playback.stop(20);
        assertEquals(PlaybackController.State.FADING_OUT, playback.state());
        assertVolume(0.4f, playback.volume(30), "ten ticks into the fade-out");

        playback.update(40);
        assertEquals(PlaybackController.State.IDLE, playback.state());
        assertTrue(playback.current().isEmpty());
        assertTrue(playback.pending().isEmpty());
    }

    @Test
    void loopingTracksRestartInsteadOfEnding() {
        PlaybackController playback = new PlaybackController();
        TrackDescriptor loop = track("MAS-MEN-0001", 50, 0, 20, 1.0f, true);

        playback.play(0, loop);
        playback.update(0);
        assertEquals(PlaybackController.State.PLAYING, playback.state());

        playback.update(50);
        assertEquals(PlaybackController.State.PLAYING, playback.state(), "a looping track must not fade out");
        assertEquals(0L, playback.elapsedTicks(50), "the loop counter restarted");
        assertEquals(30L, playback.elapsedTicks(80));
    }

    @Test
    void resetIsImmediateAndSilent() {
        PlaybackController playback = new PlaybackController();
        playback.play(0, ambient());
        playback.update(10);

        playback.reset();
        assertEquals(PlaybackController.State.IDLE, playback.state());
        assertTrue(playback.current().isEmpty());
        assertVolume(0f, playback.volume(10), "reset does not fade");
        assertFalse(playback.isActive());
    }

    @Test
    void isActiveTracksOutputOwnershipButNotTheGap() {
        PlaybackController playback = new PlaybackController();
        assertFalse(playback.isActive(), "idle owns nothing");

        playback.play(0, ambient());
        assertTrue(playback.isActive(), "fade-in owns the output");

        playback.update(10);
        assertTrue(playback.isActive());

        playback.play(50, combat());
        assertTrue(playback.isActive(), "fade-out still owns the output");

        playback.update(70);
        assertFalse(playback.isActive(), "the gap owns nothing");
    }

    @Test
    void negativeGapIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new PlaybackController().setGapTicks(-1));
        assertThrows(IllegalArgumentException.class, () -> new PlaybackController().play(0, null));
    }
}
