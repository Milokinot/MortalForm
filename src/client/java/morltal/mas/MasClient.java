package morltal.mas;

import morltal.being.MortalForm;
import morltal.mas.audio.MasSoundInstance;
import morltal.mas.context.ContextSampler;
import morltal.mas.seed.LocationRule;
import morltal.mas.seed.LocationState;
import morltal.mas.seed.MasSeedStore;
import morltal.mas.seed.MusicPermissions;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.sound.SoundManager;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Predicate;

/**
 * The MAS runtime: sample, select, play.
 *
 * <p>Sampling runs once per second, not per tick. Playback state is ticked every tick
 * because fades need that resolution, but that is a handful of arithmetic on one object —
 * it does not touch the world.
 *
 * <p>Each sample also resolves the active location from {@code mas-seeds.json}: the first
 * matching {@link LocationRule}'s seed becomes the permission gate for this moment. The
 * title screen is a location too, so it uses a small synthetic context (biome and
 * dimension {@code mas:menu}, situation {@code MENU}) that no world-restricted track
 * matches by accident.
 */
public final class MasClient {

    /** Context is resampled at this cadence. One second. */
    private static final int SAMPLE_INTERVAL_TICKS = 20;

    /** Placeholder biome/dimension for the title screen context. */
    private static final String MENU_MARKER = "mas:menu";

    private final Selector selector = new Selector();
    private final PlaybackController playback = new PlaybackController();
    private final ContextSampler sampler = new ContextSampler();
    private final MasSeedStore seeds = new MasSeedStore();
    private final List<TrackDescriptor> tracks = new ArrayList<>();

    private MusicPermissions permissions = MusicPermissions.allowAll();

    private long ticks;
    private long worldTicks;
    private boolean inWorld;
    private String activeLocationName;
    private MusicCode recordedCode;
    private MasSoundInstance activeSound;
    private boolean enabled = true;

    /** Replaces the registry and reloads the permission seeds. Safe to call on reload. */
    public void setTracks(List<TrackDescriptor> loaded) {
        tracks.clear();
        if (loaded != null) {
            tracks.addAll(loaded);
        }
        MortalForm.LOGGER.info("MAS registry loaded: {} track(s)", tracks.size());
        permissions = seeds.load(tracks);
    }

    public int trackCount() {
        return tracks.size();
    }

    /** The MFK gate lands here. Disabling MAS stops the music and forgets history. */
    public void setEnabled(boolean enabled) {
        if (this.enabled == enabled) {
            return;
        }
        this.enabled = enabled;
        if (!enabled) {
            playback.reset();
            selector.history().clear();
            recordedCode = null;
            activeLocationName = null;
        }
        MortalForm.LOGGER.info("MAS {}", enabled ? "enabled" : "disabled");
    }

    public boolean isEnabled() {
        return enabled;
    }

    public Selector selector() {
        return selector;
    }

    public PlaybackController playback() {
        return playback;
    }

    public MasSeedStore seeds() {
        return seeds;
    }

    public MusicPermissions permissions() {
        return permissions;
    }

    public void onEndTick(MinecraftClient client) {
        ticks++;
        if (!enabled) {
            stopActive(client.getSoundManager());
            return;
        }

        boolean nowInWorld = client.world != null && client.player != null;
        if (nowInWorld != inWorld) {
            // Crossing the world boundary fades whatever was playing; the next sample
            // queues the other side's track instead of letting menu music bleed into
            // gameplay or the reverse.
            if (inWorld) {
                sampler.reset();
            }
            playback.stop(ticks);
        }
        inWorld = nowInWorld;
        worldTicks = nowInWorld ? worldTicks + 1L : 0L;

        if (ticks % SAMPLE_INTERVAL_TICKS == 0L) {
            sampleAndSelect(client);
        }
        playback.update(ticks);
        syncAudio(client.getSoundManager());
        recordStartedTrack();
    }

    /**
     * Pushes the controller's state at the sound engine: start, retarget, retune volume, stop.
     *
     * <p>The handle is replaced whenever the track identity changes. Volume is written every
     * tick because that is the resolution fades need.
     */
    private void syncAudio(SoundManager soundManager) {
        if (soundManager == null) {
            return;
        }
        TrackDescriptor current = playback.current().orElse(null);
        boolean audible = current != null
                && playback.state() != PlaybackController.State.IDLE
                && playback.state() != PlaybackController.State.GAP;

        if (!audible) {
            stopActive(soundManager);
            return;
        }

        if (activeSound == null || !activeSound.track().code().equals(current.code())) {
            stopActive(soundManager);
            Identifier soundId = soundIdFor(current);
            activeSound = new MasSoundInstance(soundId, current);
            soundManager.play(activeSound);
        }

        activeSound.setVolume(playback.volume(ticks));
    }

    private static Identifier soundIdFor(TrackDescriptor track) {
        return MortalForm.id("mas/tracks/" + track.code().format().toLowerCase(Locale.ROOT));
    }

    private void stopActive(SoundManager soundManager) {
        if (activeSound == null) {
            return;
        }
        if (soundManager != null) {
            soundManager.stop(activeSound);
        }
        activeSound = null;
    }

    private void sampleAndSelect(MinecraftClient client) {
        Optional<MasContext> sampled = sampler.sample(client, ticks);
        MasContext ctx = sampled.orElseGet(() -> menuContext(ticks));
        Predicate<String> biomeTags = sampler.biomeTagResolver(client);

        LocationState location = new LocationState(sampled.isPresent(),
                client.currentScreen != null, worldTicks, sampled.orElse(null));
        Optional<LocationRule> active = permissions.active(location, biomeTags);
        logLocation(active);

        Predicate<MusicCode> allowed = code -> active.isEmpty() || permissions.allows(active.get(), code);
        Optional<TrackDescriptor> picked = selector.select(tracks, ctx, biomeTags, allowed);

        TrackDescriptor playing = playback.current().orElse(null);
        boolean playingAllowed = playing == null || allowed.test(playing.code());

        if (picked.isEmpty()) {
            if (playing != null && !playingAllowed) {
                // The current track is forbidden here and nothing can replace it: fade out
                // rather than keep playing something the seed switched off.
                playback.stop(ticks);
            }
            return;
        }

        TrackDescriptor candidate = picked.get();
        if (playback.state() == PlaybackController.State.IDLE
                || shouldHandOver(playing, candidate, playingAllowed)) {
            playback.play(ticks, candidate);
        }
    }

    /**
     * A synthetic context for the title screen, where there is no world to sample. Biome
     * and dimension are markers no real id or condition matches, so only tracks without
     * world requirements can be selected there.
     */
    private static MasContext menuContext(long tick) {
        return new MasContext(tick, 0L, 0L, false, false, MENU_MARKER, MENU_MARKER,
                0, 0, 0.0D, false, false, MasSituation.MENU, 1.0F);
    }

    private void logLocation(Optional<LocationRule> active) {
        String name = active.map(LocationRule::name).orElse("(no rule matched)");
        if (name.equals(activeLocationName)) {
            return;
        }
        activeLocationName = name;
        if (active.isEmpty()) {
            MortalForm.LOGGER.info("MAS location: no rule matched - every track allowed");
            return;
        }
        LocationRule rule = active.get();
        int allowedTracks = 0;
        for (TrackDescriptor track : tracks) {
            if (permissions.allows(rule, track.code())) {
                allowedTracks++;
            }
        }
        MortalForm.LOGGER.info("MAS location: {} - seed \"{}\" allows {} of {} track(s)",
                rule.name(), rule.seed(), allowedTracks, tracks.size());
    }

    /**
     * Should the currently playing track give way?
     *
     * <p>Yes when the location's seed no longer allows it, when the candidate clearly
     * outranks it, or when the current track is already fading out with nothing queued.
     */
    private boolean shouldHandOver(TrackDescriptor playing, TrackDescriptor candidate,
                                   boolean playingAllowed) {
        if (!playingAllowed) {
            return true;
        }
        if (Selector.shouldPreempt(playing, candidate)) {
            return true;
        }
        if (playing == null || !playback.pending().isEmpty()) {
            return false;
        }
        if (playback.state() == PlaybackController.State.FADING_OUT
                || playback.state() == PlaybackController.State.GAP) {
            return true;
        }
        return playback.elapsedTicks(ticks) >= playing.fadeOutStartTick();
    }

    private void recordStartedTrack() {
        TrackDescriptor current = playback.current().orElse(null);
        if (current == null) {
            recordedCode = null;
            return;
        }
        if (!current.code().equals(recordedCode)) {
            recordedCode = current.code();
            selector.onPlayed(recordedCode, ticks);
        }
    }
}
