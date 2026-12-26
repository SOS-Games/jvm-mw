package io.github.jvmmw.audio;

import com.badlogic.gdx.Gdx;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Properties;
import java.util.Random;
import java.util.Set;

/**
 * Owns region music and ambient loops for the viewer. The app only says
 * where the player is: call {@link #update(String, boolean, boolean, float)}
 * every frame with the exterior region name (or {@code null} outdoors with
 * no region), whether the player is indoors, and whether underwater.
 *
 * <p>One music voice plays tracks from the region set (see
 * {@link MusicSets}). When a track ends the next one starts after a short
 * gap. Crossing into a region with a different set crossfades over about
 * three seconds. Going indoors, or turning music off, fades the music out
 * and keeps it quiet. One ambient voice loops under the music; underwater
 * it swaps to the underwater loop when the data has one, and both gains
 * drop for a muffled feel.
 *
 * <p>Playback sits behind {@link AudioBackend} and file discovery behind
 * {@link AudioFileLister}, so tests drive this class with fakes and no
 * sound device. Missing or corrupt files are skipped silently and never
 * throw into the caller. Loading happens only when a track changes, and
 * the steady-state update path does no allocation beyond tiny state
 * checks: the region set is recomputed only when the region or the
 * indoor flag changes.
 *
 * <p>Keyed actor loops ({@link #updateLoop}) sit beside the music and
 * ambient voices: one looping voice per caller key (the werewolf run
 * loop, character.cpp:1509-1515 @ f4bec41, is the first user). The
 * caller drives the lifecycle every frame — a non-empty path while the
 * loop should sound, empty (or {@link #stopLoop}) when it should not —
 * and this class owns the voice: start once, no restart while playing,
 * restart if the voice ends under a still-true want, gain/pan updates
 * in place, silence when the file or backend is missing.
 */
public final class AudioBox {

    /** Region-change crossfade length in seconds. */
    public static final float FADE_SECONDS = 3f;
    /** Fade-in from silence in seconds. */
    public static final float FADE_IN_SECONDS = 1f;
    /** Fade-out to silence (indoors, music off) in seconds. */
    public static final float FADE_OUT_SECONDS = 1.5f;
    /** Quiet gap between one track ending and the next starting, in seconds. */
    public static final float GAP_SECONDS = 2f;
    /** Music gain multiplier while underwater. */
    public static final float UNDERWATER_MUSIC_GAIN = 0.6f;
    /** Ambient gain multiplier while underwater. */
    public static final float UNDERWATER_AMBIENT_GAIN = 0.35f;
    /** Defaults are 30% of the old 0.8 and 0.4. Keep in sync with DebugVars. */
    public static final float DEFAULT_MUSIC_VOLUME = 0.24f;
    public static final float DEFAULT_AMBIENT_VOLUME = 0.12f;

    private final AudioBackend backend;
    private final AudioFileLister lister;
    private final Random rng;

    private boolean enabled = true;
    private float musicVolume = DEFAULT_MUSIC_VOLUME;
    private float ambientVolume = DEFAULT_AMBIENT_VOLUME;
    /** Legacy keyword wind loop; off once weather loops drive ambient (Batch AJ). */
    private boolean legacyAmbient = true;
    private boolean disposed;

    private Set<String> pathsCache;
    private String lastRegion;
    private boolean lastInterior;
    private boolean hasLastState;
    private String desiredSetKey;
    private List<String> desiredSet = List.of();
    private String ambientDry;
    private String ambientWet;

    private String activeSetKey;
    private AudioBackend.Voice currentVoice;
    private String currentPath;
    private String lastPickedPath;
    private boolean currentSawPlaying;
    private float currentAge;
    private float currentGain;
    private final Set<String> failedPaths = new HashSet<>();
    private float gapTimer = 0f;

    private AudioBackend.Voice outgoingVoice;
    private String outgoingPath;
    private float outgoingStartGain;
    private float fadeT;
    private float fadeDur;

    private AudioBackend.Voice ambientVoice;
    private String ambientPath;
    private String lastAmbientAttempt;
    private float ambientGainApplied = -1f;

    /** Retained one-shot voices (trap/lock sounds); pruned in update once finished. */
    private final List<AudioBackend.Voice> oneShots = new ArrayList<>();
    /** One-shot voices observed playing at least once (libGDX start latency guard). */
    private final Set<AudioBackend.Voice> oneShotsSeenPlaying =
        Collections.newSetFromMap(new IdentityHashMap<>());

    /** One keyed actor loop: the voice (null after a failed load) plus last applied gain/pan. */
    private static final class LoopVoice {
        final String path;
        final AudioBackend.Voice voice;
        float gain = Float.NaN;
        float pan = Float.NaN;

        LoopVoice(String path, AudioBackend.Voice voice) {
            this.path = path;
            this.voice = voice;
        }
    }

    /** Keyed actor loops (werewolf run); a null voice is a remembered failed load for that path. */
    private final Map<String, LoopVoice> loops = new HashMap<>();

    public AudioBox(AudioBackend backend, AudioFileLister lister) {
        this(backend, lister, new Random());
    }

    public AudioBox(AudioBackend backend, AudioFileLister lister, Random rng) {
        this.backend = backend;
        this.lister = lister;
        this.rng = rng == null ? new Random() : rng;
    }

    /** Production box: libGDX playback, VFS discovery, debug properties applied. */
    public static AudioBox createDefault() {
        AudioBox box = new AudioBox(new GdxAudioBackend(), new VfsFileLister());
        box.applySystemProperties();
        return box;
    }

    /**
     * Reads {@code jvmmw.debug.music}, {@code jvmmw.debug.musicVolume} and
     * {@code jvmmw.debug.ambientVolume} the same way the other debug vars
     * resolve (env var, then system property, then local.properties).
     * Invalid values leave the current setting alone.
     */
    public void applySystemProperties() {
        String music = debugValue("music");
        if (music != null) {
            enabled = music.equals("1") || music.equalsIgnoreCase("true")
                || music.equalsIgnoreCase("yes") || music.equalsIgnoreCase("on");
        }
        Float mv = debugFloat("musicVolume");
        if (mv != null) {
            setMusicVolume(mv);
        }
        Float av = debugFloat("ambientVolume");
        if (av != null) {
            setAmbientVolume(av);
        }
    }

    public void setMusicEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public boolean isMusicEnabled() {
        return enabled;
    }

    public void setMusicVolume(float volume) {
        this.musicVolume = clamp01(volume);
    }

    public float musicVolume() {
        return musicVolume;
    }

    public void setAmbientVolume(float volume) {
        this.ambientVolume = clamp01(volume);
    }

    public float ambientVolume() {
        return ambientVolume;
    }

    public void setLegacyAmbient(boolean v) {
        legacyAmbient = v;
    }

    /** Track name for the F3 dump, or {@code -} when no music should be audible. */
    public String currentTrack() {
        if (currentPath != null) {
            return MusicSets.displayName(currentPath);
        }
        return MusicSets.displayName(outgoingVoice == null ? null : outgoingPath);
    }

    /** Ambient loop name for the F3 dump, or {@code -} when there is none. */
    public String currentAmbience() {
        return MusicSets.displayName(ambientPath);
    }

    /**
     * Frame update using the libGDX frame time. Prefer the four-argument
     * form when the caller already has a delta time.
     */
    /** Stream one music file now (Lua ambient.streamMusic, soundbindings @ f4bec41). */
    public void streamMusic(String path) {
        if (disposed || path == null || path.isEmpty()) {
            return;
        }
        desiredSet = List.of(path);
        desiredSetKey = "lua-stream:" + path;
        activeSetKey = null;
    }

    /** Stop streamed/region music (Lua ambient.stopMusic @ f4bec41). */
    public void stopMusic() {
        desiredSet = List.of();
        desiredSetKey = null;
        activeSetKey = null;
    }

    public boolean isMusicPlaying() {
        return currentVoice != null;
    }

    public void update(String regionName, boolean interior, boolean underwater) {
        float dt = 0f;
        try {
            if (Gdx.graphics != null) {
                dt = Gdx.graphics.getDeltaTime();
            }
        } catch (RuntimeException ignored) {
            dt = 0f;
        }
        update(regionName, interior, underwater, dt);
    }

    /**
     * One frame of audio state. {@code regionName} is the exterior region
     * or {@code null} when unknown or indoors. Loading happens here only on
     * a track change, never per frame in steady state.
     */
    public void update(String regionName, boolean interior, boolean underwater, float dtSeconds) {
        if (disposed || backend == null) {
            return;
        }
        float dt = Float.isFinite(dtSeconds) && dtSeconds > 0f ? dtSeconds : 0f;
        pruneOneShots();

        if (!hasLastState || interior != lastInterior || !Objects.equals(regionName, lastRegion)) {
            recomputeDesired(regionName, interior);
            lastRegion = regionName;
            lastInterior = interior;
            hasLastState = true;
        }

        String wantKey = interior || !enabled || musicVolume <= 0f ? null : desiredSetKey;
        float musicGain = effectiveMusicGain(underwater);

        if (!Objects.equals(wantKey, activeSetKey)) {
            activeSetKey = wantKey;
            if (wantKey == null) {
                beginFadeOut();
                gapTimer = 0f;
            } else if (!startNextTrack()) {
                gapTimer = GAP_SECONDS;
            }
        }

        watchCurrentTrack(dt);
        if (currentVoice == null && outgoingVoice == null && wantKey != null
            && desiredSet != null && !desiredSet.isEmpty()) {
            gapTimer -= dt;
            if (gapTimer <= 0f && !startNextTrack()) {
                gapTimer = GAP_SECONDS;
            }
        }

        advanceFade(dt, musicGain);
        updateAmbient(interior, underwater);
    }

    /** Stops everything and releases voices. Safe to call more than once. */
    public void dispose() {
        if (disposed) {
            return;
        }
        disposed = true;
        stopVoice(currentVoice);
        stopVoice(outgoingVoice);
        stopVoice(ambientVoice);
        for (AudioBackend.Voice voice : oneShots) {
            stopVoice(voice);
        }
        oneShots.clear();
        oneShotsSeenPlaying.clear();
        stopAllLoops();
        currentVoice = null;
        outgoingVoice = null;
        ambientVoice = null;
        currentPath = null;
        ambientPath = null;
        try {
            backend.dispose();
        } catch (RuntimeException ignored) {
            // Dispose must never throw into the caller either.
        }
    }

    private void recomputeDesired(String regionName, boolean interior) {
        if (pathsCache == null) {
            List<String> listed;
            try {
                listed = lister == null ? null : lister.listAudioPaths();
            } catch (RuntimeException ignored) {
                listed = null;
            }
            pathsCache = MusicSets.normalizeAll(listed);
        }
        if (interior) {
            desiredSet = List.of();
            desiredSetKey = null;
            ambientDry = null;
            ambientWet = null;
            return;
        }
        desiredSet = MusicSets.musicSetForRegion(regionName, pathsCache);
        desiredSetKey = MusicSets.setKeyForRegion(regionName, pathsCache);
        ambientDry = MusicSets.ambientForRegion(regionName, false, pathsCache);
        ambientWet = MusicSets.ambientForRegion(regionName, true, pathsCache);
    }

    private float effectiveMusicGain(boolean underwater) {
        if (!enabled || musicVolume <= 0f) {
            return 0f;
        }
        return musicVolume * (underwater ? UNDERWATER_MUSIC_GAIN : 1f);
    }

    private float effectiveAmbientGain(boolean underwater) {
        if (!enabled || ambientVolume <= 0f) {
            return 0f;
        }
        return ambientVolume * (underwater ? UNDERWATER_AMBIENT_GAIN : 1f);
    }

    private void watchCurrentTrack(float dt) {
        if (currentVoice == null) {
            return;
        }
        currentAge += dt;
        boolean playing;
        try {
            playing = currentVoice.isPlaying();
        } catch (RuntimeException ignored) {
            playing = false;
        }
        if (playing) {
            currentSawPlaying = true;
            return;
        }
        if (outgoingVoice != null) {
            return;
        }
        if (currentSawPlaying) {
            retireCurrent();
            gapTimer = GAP_SECONDS;
        } else if (currentAge > 1f) {
            if (currentPath != null) {
                failedPaths.add(currentPath);
            }
            retireCurrent();
            gapTimer = 0f;
        }
    }

    /**
     * Starts the next track from the current set, crossfading from the old
     * voice when there is one. Returns false when every candidate failed
     * to load; those paths are remembered and skipped from now on.
     */
    private boolean startNextTrack() {
        if (desiredSet == null || desiredSet.isEmpty()) {
            return false;
        }
        List<String> candidates = new ArrayList<>(desiredSet.size());
        for (String p : desiredSet) {
            if (!failedPaths.contains(p) && !p.equals(lastPickedPath)) {
                candidates.add(p);
            }
        }
        if (candidates.isEmpty()) {
            for (String p : desiredSet) {
                if (!failedPaths.contains(p)) {
                    candidates.add(p);
                }
            }
        }
        Collections.shuffle(candidates, rng);
        for (String path : candidates) {
            AudioBackend.Voice voice = loadQuietly(path);
            if (voice == null) {
                failedPaths.add(path);
                continue;
            }
            AudioBackend.Voice old = currentVoice;
            String oldPath = currentPath;
            float oldGain = currentGain;
            if (outgoingVoice != null && outgoingVoice != old) {
                // A second track change mid-crossfade: finish the old fade now.
                stopVoice(outgoingVoice);
                outgoingVoice = null;
                outgoingPath = null;
            }
            currentVoice = voice;
            currentPath = path;
            lastPickedPath = path;
            currentSawPlaying = false;
            currentAge = 0f;
            currentGain = 0f;
            quietSetVolume(voice, 0f);
            quietSetLooping(voice, false);
            quietPlay(voice);
            if (old != null && old != voice) {
                outgoingVoice = old;
                outgoingPath = oldPath;
                outgoingStartGain = oldGain;
                fadeDur = FADE_SECONDS;
            } else {
                outgoingVoice = null;
                outgoingPath = null;
                fadeDur = FADE_IN_SECONDS;
            }
            fadeT = 0f;
            return true;
        }
        return false;
    }

    private void beginFadeOut() {
        if (currentVoice == null) {
            return;
        }
        outgoingVoice = currentVoice;
        outgoingPath = currentPath;
        outgoingStartGain = currentGain;
        currentVoice = null;
        currentPath = null;
        currentSawPlaying = false;
        fadeT = 0f;
        fadeDur = FADE_OUT_SECONDS;
    }

    private void advanceFade(float dt, float targetGain) {
        boolean fadingIn = currentVoice != null && fadeDur > 0f && fadeT < fadeDur;
        if (outgoingVoice == null && !fadingIn) {
            if (currentVoice != null && currentGain != targetGain) {
                currentGain = targetGain;
                quietSetVolume(currentVoice, targetGain);
            }
            return;
        }
        fadeT += dt;
        float p = fadeDur <= 0f ? 1f : Math.min(1f, fadeT / fadeDur);
        if (outgoingVoice != null) {
            quietSetVolume(outgoingVoice, outgoingStartGain * (1f - p));
        }
        if (currentVoice != null) {
            currentGain = targetGain * p;
            quietSetVolume(currentVoice, currentGain);
        }
        if (p >= 1f) {
            if (outgoingVoice != null) {
                stopVoice(outgoingVoice);
                outgoingVoice = null;
                outgoingPath = null;
            }
            fadeT = 0f;
            fadeDur = 0f;
            if (currentVoice != null) {
                currentGain = targetGain;
                quietSetVolume(currentVoice, targetGain);
            }
        }
    }

    private void retireCurrent() {
        stopVoice(currentVoice);
        currentVoice = null;
        currentPath = null;
        currentSawPlaying = false;
        currentAge = 0f;
        currentGain = 0f;
    }

    private void updateAmbient(boolean interior, boolean underwater) {
        String want = !legacyAmbient || interior || !enabled || ambientVolume <= 0f
            ? null
            : (underwater ? ambientWet : ambientDry);
        if (!Objects.equals(want, ambientPath)) {
            stopAmbient();
            if (want != null && !want.equals(lastAmbientAttempt)) {
                lastAmbientAttempt = want;
                AudioBackend.Voice voice = loadQuietly(want);
                if (voice != null) {
                    ambientVoice = voice;
                    ambientPath = want;
                    quietSetLooping(voice, true);
                    quietSetVolume(voice, 0f);
                    quietPlay(voice);
                }
            } else if (want == null) {
                lastAmbientAttempt = null;
            }
        }
        if (ambientVoice != null) {
            boolean playing;
            try {
                playing = ambientVoice.isPlaying();
            } catch (RuntimeException ignored) {
                playing = false;
            }
            if (!playing) {
                quietSetLooping(ambientVoice, true);
                quietPlay(ambientVoice);
            }
            float gain = effectiveAmbientGain(underwater);
            if (ambientGainApplied != gain) {
                ambientGainApplied = gain;
                quietSetVolume(ambientVoice, gain);
            }
        }
    }

    /**
     * Plays one non-looping sound at the given gain (trap/lock
     * sounds). Missing files and a disposed or absent backend are
     * silent no-ops. The voice is retained until {@link #update}
     * observes it finished after having played, then disposed;
     * {@link #dispose} releases anything still retained.
     */
    public void playOneShot(String path, float gain) {
        if (disposed || backend == null || path == null || path.isEmpty()) {
            return;
        }
        AudioBackend.Voice voice = loadQuietly(path);
        if (voice == null) {
            return;
        }
        quietSetLooping(voice, false);
        quietSetVolume(voice, clamp01(gain));
        quietSetPan(voice, 0f);
        quietSetPitch(voice, 1f);
        quietPlay(voice);
        oneShots.add(voice);
    }

    /**
     * Plays one non-looping sound at the given gain, pan and pitch
     * (combat sounds: the values {@code CombatSoundRules.PositionalPlay}
     * already computed). Gain clamps to [0, 1] and pan to [-1, 1] as
     * in {@link #clamp01}; pitch clamps to the libGDX-range
     * [0.5, 2.0] (combat swing pitches sit inside it), with
     * non-finite or non-positive pitch reading as 1. Missing files and a
     * disposed or absent backend are silent no-ops.
     *
     * <p>Unlike {@link #playOneShot(String, float)} the voice is not
     * retained in {@link #oneShots}: the backend plays these
     * fire-and-forget through a cached libGDX {@code Sound}, whose
     * per-play sources have no completion signal for
     * {@link #pruneOneShots} to observe, and the cached sound itself
     * lives as long as the backend. Nothing here leaks into the
     * retention list.
     */
    public void playOneShot(String path, float gain, float pan, float pitch) {
        if (disposed || backend == null || path == null || path.isEmpty()) {
            return;
        }
        quietPlayPositional(path, clamp01(gain), clampPan(pan), clampPitch(pitch));
    }

    /**
     * Drives one keyed actor loop for one frame (the werewolf run loop,
     * character.cpp:1509-1515 @ f4bec41): while {@code path} is non-empty
     * the loop sounds at the given gain/pan, started once and never
     * restarted while it plays (upstream's {@code getSoundPlaying} guard
     * at character.cpp:1511); an empty or null {@code path} stops it, so
     * every off condition — walk, swim, weapon drawn, transform off —
     * converges on the same silent stop upstream reaches through its
     * else branch at character.cpp:1514-1515 (transform-off included:
     * upstream only evaluates inside its werewolf branch, and this stop
     * closes that leak). Gain 0 does not stop the loop: an inaudible
     * loop past the record's max distance keeps playing and turns
     * audible again as the listener approaches, as upstream's 3D loops
     * do. Gain clamps to [0, 1] and pan to [-1, 1]; pitch stays 1 (the
     * {@code Music} voice has no pitch input, and upstream plays this
     * loop at pitch 1.0). A path that fails to load is remembered for
     * the key and not retried until the path changes or the loop stops;
     * a voice that ends under a still-true want is played again, like
     * the ambient loop. A disposed or absent backend, and a null or
     * empty {@code key}, are silent no-ops. Callers own the key space
     * (one key per actor) and must stop a key when its actor goes away.
     */
    public void updateLoop(String key, String path, float gain, float pan) {
        if (disposed || backend == null || key == null || key.isEmpty()) {
            return;
        }
        if (path == null || path.isEmpty()) {
            stopLoop(key);
            return;
        }
        float g = clamp01(gain);
        float p = clampPan(pan);
        LoopVoice loop = loops.get(key);
        if (loop != null && !path.equals(loop.path)) {
            stopVoice(loop.voice);
            loops.remove(key);
            loop = null;
        }
        if (loop == null) {
            AudioBackend.Voice voice = loadQuietly(path);
            loop = new LoopVoice(path, voice);
            loops.put(key, loop);
            if (voice == null) {
                return;
            }
            quietSetLooping(voice, true);
        }
        AudioBackend.Voice voice = loop.voice;
        if (voice == null) {
            return;
        }
        if (loop.gain != g) {
            loop.gain = g;
            quietSetVolume(voice, g);
        }
        if (loop.pan != p) {
            loop.pan = p;
            quietSetPan(voice, p);
        }
        boolean playing;
        try {
            playing = voice.isPlaying();
        } catch (RuntimeException ignored) {
            playing = false;
        }
        if (!playing) {
            quietSetLooping(voice, true);
            quietPlay(voice);
        }
    }

    /** Stops and releases one keyed loop; an unknown or null key is a no-op. */
    public void stopLoop(String key) {
        if (key == null || key.isEmpty()) {
            return;
        }
        LoopVoice loop = loops.remove(key);
        if (loop != null) {
            stopVoice(loop.voice);
        }
    }

    /** Stops and releases every keyed loop (cell change, teardown). */
    public void stopAllLoops() {
        for (LoopVoice loop : loops.values()) {
            stopVoice(loop.voice);
        }
        loops.clear();
    }

    /** True when the key exists and its voice reports playing. */
    public boolean isLoopPlaying(String key) {
        if (key == null) {
            return false;
        }
        LoopVoice loop = loops.get(key);
        if (loop == null || loop.voice == null) {
            return false;
        }
        try {
            return loop.voice.isPlaying();
        } catch (RuntimeException ignored) {
            return false;
        }
    }

    /** Releases one-shot voices that finished after having played (start-latency guard). */
    private void pruneOneShots() {
        for (int i = oneShots.size() - 1; i >= 0; i--) {
            AudioBackend.Voice voice = oneShots.get(i);
            boolean playing;
            try {
                playing = voice.isPlaying();
            } catch (RuntimeException ignored) {
                playing = false;
            }
            if (playing) {
                oneShotsSeenPlaying.add(voice);
            } else if (oneShotsSeenPlaying.remove(voice)) {
                oneShots.remove(i);
                stopVoice(voice);
            }
        }
    }

    private void stopAmbient() {
        stopVoice(ambientVoice);
        ambientVoice = null;
        ambientPath = null;
        ambientGainApplied = -1f;
    }

    private AudioBackend.Voice loadQuietly(String path) {
        try {
            return backend.load(path);
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    private static void stopVoice(AudioBackend.Voice voice) {
        if (voice == null) {
            return;
        }
        try {
            voice.stop();
        } catch (RuntimeException ignored) {
            // Keep disposing the rest.
        }
        try {
            voice.dispose();
        } catch (RuntimeException ignored) {
            // Keep disposing the rest.
        }
    }

    private static void quietPlay(AudioBackend.Voice voice) {
        try {
            voice.play();
        } catch (RuntimeException ignored) {
            // A failed play is caught by the never-played guard in update.
        }
    }

    private static void quietSetVolume(AudioBackend.Voice voice, float volume) {
        try {
            voice.setVolume(clamp01(volume));
        } catch (RuntimeException ignored) {
            // Volume is best effort.
        }
    }

    private void quietPlayPositional(String path, float gain, float pan, float pitch) {
        try {
            backend.playPositional(path, gain, pan, pitch);
        } catch (RuntimeException ignored) {
            // Positional playback is best effort, like loadQuietly.
        }
    }

    private static void quietSetPan(AudioBackend.Voice voice, float pan) {
        try {
            voice.setPan(pan);
        } catch (RuntimeException ignored) {
            // Pan is best effort.
        }
    }

    private static void quietSetPitch(AudioBackend.Voice voice, float pitch) {
        try {
            voice.setPitch(pitch);
        } catch (RuntimeException ignored) {
            // Pitch is best effort.
        }
    }

    private static void quietSetLooping(AudioBackend.Voice voice, boolean looping) {
        try {
            voice.setLooping(looping);
        } catch (RuntimeException ignored) {
            // Looping is best effort.
        }
    }

    private static float clamp01(float v) {
        if (!Float.isFinite(v)) {
            return 0f;
        }
        return Math.max(0f, Math.min(1f, v));
    }

    /** Pan in [-1, 1] (+1 hard right); non-finite reads as center. */
    private static float clampPan(float v) {
        if (!Float.isFinite(v)) {
            return 0f;
        }
        return Math.max(-1f, Math.min(1f, v));
    }

    /**
     * Pitch in [0.5, 2.0], the documented libGDX Sound range
     * (combat swing pitches from {@code CombatSoundRules.swingPitch}
     * sit inside it; script pitches pass through); non-finite or
     * non-positive pitch reads as 1 (the recorded speed).
     */
    private static float clampPitch(float v) {
        if (!Float.isFinite(v) || v <= 0f) {
            return 1f;
        }
        return Math.max(0.5f, Math.min(2.0f, v));
    }

    private static Properties localPropsCache;

    private static String debugValue(String name) {
        String env = System.getenv("JVMMW_DEBUG_" + name.toUpperCase(Locale.ROOT));
        if (env != null && !env.isBlank()) {
            return env.trim();
        }
        String prop = System.getProperty("jvmmw.debug." + name);
        if (prop != null && !prop.isBlank()) {
            return prop.trim();
        }
        Properties p = localProperties();
        String v = p.getProperty("jvmmw.debug." + name);
        return v != null && !v.isBlank() ? v.trim() : null;
    }

    private static Float debugFloat(String name) {
        String raw = debugValue(name);
        if (raw == null) {
            return null;
        }
        try {
            float v = Float.parseFloat(raw);
            return Float.isFinite(v) ? v : null;
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private static Properties localProperties() {
        if (localPropsCache != null) {
            return localPropsCache;
        }
        Properties p = new Properties();
        Path local = Path.of("local.properties");
        if (Files.isRegularFile(local)) {
            try (InputStream in = Files.newInputStream(local)) {
                p.load(in);
            } catch (IOException | RuntimeException ignored) {
                // No local properties is fine; defaults apply.
            }
        }
        localPropsCache = p;
        return p;
    }
}

