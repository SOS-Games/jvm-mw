package io.github.jvmmw.esm;

/**
 * Pure voice resolution: which stored voice filename a say line
 * plays, and at what positional gain/pan for an actor heard by a
 * listener, or {@code ""} when upstream plays nothing. Nothing
 * here touches dialogue search, cells, or the screen; callers hand
 * in the already-selected INFO (or its raw SNAM string), whether
 * the actor is the player, listener and actor-head positions in
 * one coordinate frame, and the four voice GMST values. The
 * returned path is the raw INFO sound string, exactly as
 * {@code DialogueManager.SayEffects.saySound} already receives
 * it ("Sound path arrives raw"); playback corrects it once via
 * {@code SoundExtensions.correctSoundPath} before handing it to
 * the audio backend, as {@code playPositionalSound} does for SOUN
 * files. {@code ""} mirrors upstream's empty mSound check
 * (dialoguemanagerimp.cpp:657 @ f4bec41) and is the fail-open
 * answer for every missing input.
 *
 * <p>There is no race/gender/id-to-filename synthesis upstream,
 * and none here. The voice key is the SNAM filename stored on
 * the INFO record itself (loadinfo.cpp:61-63 @ f4bec41); actor
 * id, race and gender only select which INFO wins the search
 * (filter.cpp:86-160 @ f4bec41: mActor at :87-96, mRace at
 * :98-108, gender against the Female flag at :154-160), and
 * that selection already happens in {@code DialogueFilter} /
 * {@code DialogueManager.say}. This class resolves the selected
 * INFO's sound, never a filename from the actor. Proximity
 * greetings reach the same path through say("hello")
 * (actors.cpp:541-548 @ f4bec41); the dialogue-open greeting
 * stores its sound but upstream does not play it there
 * (dialoguemanagerimp.cpp:179-182 @ f4bec41, "TODO play sound"),
 * so no greeting-specific resolution exists here either.
 *
 * <p>Playback is positional at the actor head
 * (soundmanagerimp.cpp:326,329 @ f4bec41) over the voice ranges
 * fAudioVoiceDefaultMin/MaxDistance scaled by
 * fAudioMin/MaxDistanceMult (:205-214), streamed 3D
 * (:229-241; openaloutput.cpp:1354-1367 @ f4bec41) so the gain
 * curve is the same inverse-distance shape
 * {@link CombatSoundRules#distanceGain} mirrors. The player's
 * own voice flattens to 2D instead (:219-227, :329): unity
 * gain, centered, at any distance. There is no pitch input
 * upstream (time-scaled only), so pitch is always 1, and the
 * Voice-type volume folds in at playback
 * ({@code volumeFromType(Type::Voice)}, :217), exactly as the
 * decoded SOUN volume stays with playback in
 * {@link FootstepRules#resolvePositionalNpc}. One voice per
 * actor (stopSay before play, :328) and the sayActive /
 * swimming / knocked-down guards stay with the say dispatch
 * upstream of this resolution.
 */
public final class VoiceRules {

    private VoiceRules() {
    }

    /**
     * One resolved voice play: the raw SNAM sound path (correct
     * once at playback; see the class doc), the positional gain
     * (distance only -- the Voice-type volume folds in at
     * playback), the listener-relative pan in [-1, 1], and the
     * pitch (always 1: upstream voice streams carry no pitch
     * input). The path lives in its own record rather than
     * {@link CombatSoundRules.PositionalPlay}'s soundId slot so
     * a voice filename can never be mistaken for a SOUN record
     * id at the playback seam.
     */
    public record VoicePlay(String path, float gain, float pan, float pitch) {
        /** True when this play should reach the audio backend. */
        public boolean audible() {
            return path != null && !path.isEmpty() && gain > 0f;
        }
    }

    /**
     * Voice filename carried by one selected INFO (SNAM,
     * loadinfo.cpp:61-63 @ f4bec41), raw and uncorrected, or
     * {@code ""} when the INFO is null or its sound is null or
     * empty (the upstream empty check, dialoguemanagerimp.cpp:657
     * @ f4bec41). No trimming or path fixing: upstream tests
     * emptiness only, and a filename that fails to load is
     * silent at playback either way.
     */
    public static String voiceSoundPath(EsmDialInfo info) {
        if (info == null || info.sound == null || info.sound.isEmpty()) {
            return "";
        }
        return info.sound;
    }

    /**
     * Voice min (reference) distance (soundmanagerimp.cpp:213
     * @ f4bec41): {@code max(voiceDefault * mult, 1)}. A
     * non-finite product -- impossible from finite GMST floats,
     * where upstream's std::max has no defined answer -- reads
     * as the 1-unit floor here.
     */
    public static float voiceMinDistance(float voiceDefaultMinDistance, float minDistanceMult) {
        float min = voiceDefaultMinDistance * minDistanceMult;
        return Float.isFinite(min) ? Math.max(min, 1.0f) : 1.0f;
    }

    /**
     * Voice max distance (soundmanagerimp.cpp:214 @ f4bec41):
     * {@code max(voiceDefault * mult, minDistance)}. A
     * non-finite product reads as the decoded min, leaving only
     * the unity zone audible.
     */
    public static float voiceMaxDistance(float voiceDefaultMaxDistance, float maxDistanceMult,
                                         float minDistance) {
        float max = voiceDefaultMaxDistance * maxDistanceMult;
        return Float.isFinite(max) ? Math.max(minDistance, max) : minDistance;
    }

    /**
     * Positional form of {@link #voiceSoundPath}: the resolved
     * voice play for an actor head at ({@code actorX},
     * {@code actorY}, {@code actorZ}) heard by a listener at
     * ({@code listenerX}, {@code listenerY}, {@code listenerZ})
     * facing ({@code listenerFwdX}, {@code listenerFwdY}), all
     * in one coordinate frame (TES in the mannequin, as in
     * {@link FootstepRules#resolvePositionalNpc}). The four
     * range inputs are the fAudioVoiceDefaultMin/MaxDistance
     * GMST values and the fAudioMin/MaxDistanceMult multipliers
     * (soundmanagerimp.cpp:205-214 @ f4bec41), decoded by
     * {@link #voiceMinDistance}/{@link #voiceMaxDistance}. The
     * player actor flattens to 2D (unity gain, centered) at any
     * distance; a null or empty path resolves silent for every
     * actor, player included. A non-finite actor position reads
     * as local through the shared
     * {@link CombatSoundRules#distanceGain}/{@code panFor}
     * fallbacks.
     */
    public static VoicePlay resolvePositionalVoice(String soundPath, boolean playerActor,
                                                   double listenerX, double listenerY, double listenerZ,
                                                   double listenerFwdX, double listenerFwdY,
                                                   double actorX, double actorY, double actorZ,
                                                   float voiceDefaultMinDistance,
                                                   float voiceDefaultMaxDistance,
                                                   float minDistanceMult, float maxDistanceMult) {
        if (soundPath == null || soundPath.isEmpty()) {
            return new VoicePlay("", 0f, 0f, 1f);
        }
        if (playerActor) {
            return new VoicePlay(soundPath, 1f, 0f, 1f);
        }
        float minDistance = voiceMinDistance(voiceDefaultMinDistance, minDistanceMult);
        float maxDistance = voiceMaxDistance(voiceDefaultMaxDistance, maxDistanceMult, minDistance);
        double dx = actorX - listenerX;
        double dy = actorY - listenerY;
        double dz = actorZ - listenerZ;
        double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
        float gain = CombatSoundRules.distanceGain(distance, minDistance, maxDistance);
        float pan = CombatSoundRules.panFor(listenerX, listenerY, listenerFwdX, listenerFwdY,
            actorX, actorY);
        return new VoicePlay(soundPath, gain, pan, 1f);
    }

}
