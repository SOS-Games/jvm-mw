package io.github.jvmmw.esm;

/**
 * One REGN record (components/esm3/loadregn.cpp:9-73 @ f4bec41):
 * id, display name, and the 10-byte WEAT weather probabilities
 * (8-byte pre-1.3 form zero-fills Snow/Blizzard, loadregn.cpp:35-39
 * @ f4bec41). Chances index weathers 0..9 in addWeather order.
 */
public final class RegionData {
    public String id = "";
    public String name = "";
    /** Weather probabilities per index 0..9; vanilla rows sum to 100. */
    public final int[] chances = new int[10];
    /** BNAM sleep creature-list id (loadregn.cpp:46-48 @ f4bec41); empty when none. */
    public String sleepList = "";
    /** SNAM region sounds with chance rolls (loadregn.cpp:52-60 @ f4bec41). */
    public final java.util.List<AmbientMixRules.SoundRef> sounds = new java.util.ArrayList<>();
}
