package io.github.jvmmw.audio;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Region mapping against fake file lists. The vanilla list mirrors the
 * real data folders: one explore set, battle and special sets, title
 * track inside explore, wind and swamp ambience under sound/fx.
 */
class MusicSetsTest {

    private static final List<String> VANILLA = List.of(
        "music/explore/morrowind title.mp3",
        "music/explore/mx_explore_1.mp3",
        "music/explore/mx_explore_2.mp3",
        "music/explore/mx_explore_3.mp3",
        "music/explore/mx_explore_4.mp3",
        "music/explore/mx_explore_5.mp3",
        "music/explore/mx_explore_6.mp3",
        "music/explore/mx_explore_7.mp3",
        "music/battle/mw battle1.mp3",
        "music/special/mw_death.mp3",
        "sound/fx/envrn/wind_lt.wav",
        "sound/fx/envrn/wind_hvy.wav",
        "sound/fx/envrn/swamp01.wav",
        "sound/fx/envrn/swamp02.wav",
        "sound/fx/envrn/undrwatr.wav",
        "sound/fx/regn/wnddes.wav",
        "sound/fx/regn/wndtree.wav",
        "sound/fx/regn/wndlow.wav",
        "sound/fx/regn/wndcalm.wav");

    private static Set<String> paths(String... extra) {
        java.util.LinkedHashSet<String> all = new java.util.LinkedHashSet<>(VANILLA);
        all.addAll(List.of(extra));
        return MusicSets.normalizeAll(new java.util.ArrayList<>(all));
    }

    @Test
    void vanillaRegionsFallBackToSharedExploreSet() {
        List<String> set = MusicSets.musicSetForRegion("Bitter Coast", paths());
        assertEquals(7, set.size());
        assertTrue(set.contains("music/explore/mx_explore_1.mp3"));
        assertTrue(set.stream().noneMatch(p -> p.contains("title") || p.contains("battle")));
        assertEquals("music/explore", MusicSets.setKeyForRegion("Bitter Coast", paths()));
    }

    @Test
    void unknownAndNullRegionUseExploreSet() {
        assertEquals(7, MusicSets.musicSetForRegion("Nowhere Land", paths()).size());
        assertEquals(7, MusicSets.musicSetForRegion(null, paths()).size());
    }

    @Test
    void perRegionFolderWinsWhenPresent() {
        Set<String> p = paths("music/bitter-coast/theme.mp3", "music/bitter-coast/theme2.mp3");
        List<String> set = MusicSets.musicSetForRegion("Bitter Coast", p);
        assertEquals(List.of("music/bitter-coast/theme.mp3", "music/bitter-coast/theme2.mp3"), set);
        assertEquals("music/bitter-coast", MusicSets.setKeyForRegion("Bitter Coast", p));
    }

    @Test
    void underscoreFolderSpellingAlsoWins() {
        Set<String> p = paths("music/west_gash/gash.mp3");
        assertEquals(List.of("music/west_gash/gash.mp3"),
            MusicSets.musicSetForRegion("West Gash", p));
    }

    @Test
    void withoutExploreFolderAnyNonBattleMusicIsUsed() {
        Set<String> p = MusicSets.normalizeAll(List.of(
            "music/custom/a.mp3", "music/battle/b.mp3", "music/special/c.mp3"));
        assertEquals(List.of("music/custom/a.mp3"), MusicSets.musicSetForRegion("Anywhere", p));
    }

    @Test
    void noMusicFilesMeansEmptySet() {
        Set<String> p = MusicSets.normalizeAll(List.of("sound/fx/envrn/wind_lt.wav"));
        assertTrue(MusicSets.musicSetForRegion("Bitter Coast", p).isEmpty());
    }

    @Test
    void ambientPicksRegionWindOrWater() {
        assertEquals("sound/fx/envrn/swamp01.wav",
            MusicSets.ambientForRegion("Bitter Coast", false, paths()));
        assertEquals("sound/fx/regn/wnddes.wav",
            MusicSets.ambientForRegion("Ashlands", false, paths()));
        assertEquals("sound/fx/regn/wndtree.wav",
            MusicSets.ambientForRegion("Grazelands", false, paths()));
        assertEquals("sound/fx/regn/wndlow.wav",
            MusicSets.ambientForRegion("West Gash", false, paths()));
        assertEquals("sound/fx/envrn/wind_lt.wav",
            MusicSets.ambientForRegion("Ascadian Isles", false, paths()));
        assertEquals("sound/fx/envrn/wind_lt.wav",
            MusicSets.ambientForRegion(null, false, paths()));
    }

    @Test
    void ambientUnderwaterAndMissingCases() {
        assertEquals("sound/fx/envrn/undrwatr.wav",
            MusicSets.ambientForRegion("Bitter Coast", true, paths()));
        Set<String> noWater = MusicSets.normalizeAll(List.of("sound/fx/envrn/wind_lt.wav"));
        assertEquals("sound/fx/envrn/wind_lt.wav",
            MusicSets.ambientForRegion("Bitter Coast", true, noWater));
        assertNull(MusicSets.ambientForRegion("Bitter Coast", false,
            MusicSets.normalizeAll(List.of("music/explore/a.mp3"))));
    }

    @Test
    void normalizeHandlesCaseAndBackslashes() {
        Set<String> p = MusicSets.normalizeAll(List.of("Music\\Explore\\MX_Explore_1.MP3"));
        assertEquals(List.of("music/explore/mx_explore_1.mp3"),
            MusicSets.musicSetForRegion("Anywhere", p));
    }

    @Test
    void displayNameForDump() {
        assertEquals("mx_explore_1.mp3", MusicSets.displayName("music/explore/mx_explore_1.mp3"));
        assertEquals("-", MusicSets.displayName(null));
        assertEquals("-", MusicSets.displayName(""));
    }
}
