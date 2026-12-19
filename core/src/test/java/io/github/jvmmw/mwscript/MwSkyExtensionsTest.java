package io.github.jvmmw.mwscript;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Sky keywords/ids from extensions0.cpp:334-348 and opcodes.hpp:335-345 @ f4bec41. */
class MwSkyExtensionsTest {

    private static final class FakeSky implements SkyExtensions.Callbacks {
        String region;
        int weatherId = -1;
        List<Integer> chances;

        @Override public boolean regionExists(String regionId) { return "ascadian".equals(regionId); }
        @Override public void changeWeather(String regionId, int id) {
            region = regionId;
            weatherId = id;
        }

        @Override public void modRegion(String regionId, List<Integer> chances) {
            region = regionId;
            this.chances = chances;
        }

        @Override public boolean toggleSky() { return true; }
    }

    private static SkyExtensions.Keyword keyword(String name) {
        for (SkyExtensions.Keyword keyword : SkyExtensions.keywords()) {
            if (keyword.name.equals(name)) {
                return keyword;
            }
        }
        throw new AssertionError("missing keyword " + name);
    }

    @Test
    void keywordTablesMatchOpenMW() {
        assertEquals(0x2000021, keyword("togglesky").code);
        assertEquals(0x2000021, keyword("ts").code);
        assertEquals("Sl", keyword("changeweather").args);
        assertEquals("S/llllllllllX", keyword("modregion").args);
        assertEquals(9, SkyExtensions.keywords().size());
    }

    @Test
    void installCountsMatchOpenMW() {
        // skyextensions.cpp:118-128: seven segment5 installs + ModRegion on segment3.
        Map<Integer, MwOpcode.Opcode0> segment5 = new HashMap<>();
        Map<Integer, MwOpcode.Opcode1> segment3 = new HashMap<>();
        SkyExtensions.installOpcodes(segment5, segment3);
        assertEquals(7, segment5.size());
        assertEquals(1, segment3.size());
    }

    @Test
    void modRegionClampsChancesInPopOrder() {
        // skyextensions.cpp:102-112: region on top, then arg0 chances clamped to [0, 100]
        // in pop order. Stack bottom->top: 150, -5, 42, region -> pops 42, -5, 150.
        FakeSky fake = new FakeSky();
        MwRuntime runtime = ExtensionOpcodeTestSupport.runtime(
            new ExtensionOpcodeTestSupport.FakeContext(), "ascadian");
        runtime.push(150);
        runtime.push(-5);
        runtime.push(42);
        runtime.push(0);
        new SkyExtensions.OpModRegion(fake).execute(runtime, 3);
        assertEquals("ascadian", fake.region);
        assertEquals(List.of(42, 0, 100), fake.chances);
    }

    @Test
    void changeWeatherReportsMissingRegion() {
        // skyextensions.cpp:89-93.
        FakeSky fake = new FakeSky();
        ExtensionOpcodeTestSupport.FakeContext context = new ExtensionOpcodeTestSupport.FakeContext();
        MwRuntime runtime = ExtensionOpcodeTestSupport.runtime(context, "nowhere", "ascadian");
        runtime.push(2);
        runtime.push(0);
        new SkyExtensions.OpChangeWeather(fake).execute(runtime);
        assertEquals(-1, fake.weatherId);
        assertEquals("Warning: Region \"nowhere\" was not found", context.reports.get(0));

        runtime.push(2);
        runtime.push(1);
        new SkyExtensions.OpChangeWeather(fake).execute(runtime);
        assertEquals("ascadian", fake.region);
        assertEquals(2, fake.weatherId);
    }

    @Test
    void toggleSkyReportsNewState() {
        FakeSky fake = new FakeSky();
        ExtensionOpcodeTestSupport.FakeContext context = new ExtensionOpcodeTestSupport.FakeContext();
        MwRuntime runtime = ExtensionOpcodeTestSupport.runtime(context);
        new SkyExtensions.OpToggleSky(fake).execute(runtime);
        assertEquals("Sky -> On", context.reports.get(0));
    }
}
