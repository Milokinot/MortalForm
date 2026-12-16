package morltal.mas.audio;

import morltal.mas.TrackDescriptor;
import net.minecraft.client.sound.AbstractSoundInstance;
import net.minecraft.client.sound.Sound;
import net.minecraft.client.sound.SoundInstance;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.floatprovider.ConstantFloatProvider;

/**
 * The audio handle for one playing MAS track.
 *
 * <p>Volume is driven externally every tick from {@code PlaybackController.volume(now)} — the
 * sound engine is a dumb pipe, all the fade logic lives in the controller where it can be
 * tested without a speaker.
 *
 * <p>Tracks are streamed rather than preloaded: a music file is minutes long, and holding
 * every one of them decoded in memory is not a trade worth making.
 *
 * <p>The sound id is {@code mortal-form:mas/tracks/<code>} (lowercase — identifiers reject
 * uppercase), which vanilla's sound finder resolves to
 * {@code assets/mortal-form/sounds/mas/tracks/<code>.ogg}.
 */
public final class MasSoundInstance extends AbstractSoundInstance {

    private final TrackDescriptor track;

    public MasSoundInstance(Identifier soundId, TrackDescriptor track) {
        super(soundId, SoundCategory.MUSIC, SoundInstance.createRandom());
        this.track = track;
        this.volume = 0f;
        this.attenuationType = AttenuationType.NONE;
        this.relative = true;
        this.repeat = track.loop();
        this.repeatDelay = 0;
    }

    @Override
    public Sound getSound() {
        return new Sound(
                getId(),
                ConstantFloatProvider.create(1f),
                ConstantFloatProvider.create(1f),
                1,
                Sound.RegistrationType.FILE,
                true,   // stream
                false,  // preload
                0
        );
    }

    public TrackDescriptor track() {
        return track;
    }

    /** Set by the playback controller every tick. Clamped because a bad fade must not clip. */
    public void setVolume(float volume) {
        this.volume = Math.max(0f, Math.min(1f, volume));
    }
}
