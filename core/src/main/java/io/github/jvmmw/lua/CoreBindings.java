package io.github.jvmmw.lua;

import io.github.sosgames.engine.lua.LuaApiModule;
import io.github.sosgames.engine.lua.LuaBindings;
import io.github.sosgames.engine.lua.LuaHost;

import java.util.List;
import java.util.function.Consumer;

/**
 * {@code openmw.core} package ported from OpenMW
 * {@code apps/openmw/mwlua/corebindings.cpp} @ f4bec41 onto the
 * engine {@link LuaBindings} allow-list (static tables, data-only
 * returns; see {@code Sandbox.ModuleBindings} in jvm-engine).
 *
 * <p>Real game state sits behind {@link CoreSeam}; the no-arg
 * constructor uses safe defaults (no content files, zero times,
 * scale 1, difficulty 0, GMST nil, no-op quit/events). Sub-packages
 * owned by sibling binding files (magic, stats, mwscripts, land,
 * weather, factions, regions, dialogue, sound) are installed
 * through optional seam installers and default to empty tables.
 * {@code l10n} is a callable loader in OpenMW
 * ({@code components/lua/l10n.cpp:55-75}); engine tables cannot be
 * callable userdata, so it is exposed as a nested {@code format}
 * function instead (DIFFERS).</p>
 */
public final class CoreBindings implements LuaApiModule, LuaBindingPackage {
    public static final String MODULE_NAME = "openmw.core";

    /** Shared-contract alias (sibling slices name this MODULE). */
    public static final String MODULE = MODULE_NAME;

    // OpenMW CMakeLists.txt:85 @ f4bec41 (OPENMW_LUA_API_REVISION);
    // consumed at corebindings.cpp:84.
    public static final int API_REVISION = 129;

    /** Java backing for every core value OpenMW reads from the engine. */
    public interface CoreSeam {
        // corebindings.cpp:38 (World::getContentFiles).
        default List<String> contentFiles() {
            return List.of();
        }

        // corebindings.cpp:63-67 (DateTimeManager).
        default double simulationTime() {
            return 0;
        }

        // Upstream restore writes the clock directly
        // (luamanagerimp.cpp:750 @ f4bec41, DateTimeManager::setSimulationTime).
        // Default no-op keeps every pre-existing seam fail-open/unchanged;
        // owners that can set their clock override this.
        default void setSimulationTime(double seconds) {
        }

        default double simulationTimeScale() {
            return 1;
        }

        default double gameTime() {
            return 0;
        }

        default double gameTimeScale() {
            return 1;
        }

        default boolean worldPaused() {
            return false;
        }

        // corebindings.cpp:73 (Environment::getFrameDuration).
        default double realFrameDuration() {
            return 0;
        }

        // corebindings.cpp:171 (Settings::game difficulty, int -500..500).
        default int gameDifficulty() {
            return 0;
        }

        /**
         * corebindings.cpp:125-145: Float/Long/String GMST value,
         * or null for nil (missing setting or VT_None/VT_Unknown).
         */
        default Object gmst(String setting) {
            return null;
        }

        // corebindings.cpp:95-98 (StateManager::requestQuit).
        default void quit() {
        }

        // corebindings.cpp:149-152 / 158-165 (LuaEvents::addGlobalEvent).
        default void sendGlobalEvent(String eventName, Object eventData) {
        }

        // corebindings.cpp:159 (menu context: State_NoGame check).
        default boolean gameLoaded() {
            return true;
        }

        // corebindings.cpp:93 (Load context omits quit/time/GMST/events).
        default boolean loadContext() {
            return false;
        }

        // corebindings.cpp:147 (menu context omits the sound sub-table).
        default boolean menuContext() {
            return false;
        }

        // corebindings.cpp:72-73 (Global context omits getRealFrameDuration).
        default boolean globalContext() {
            return false;
        }

        // corebindings.cpp:101-121,153-154: sibling-owned sub-packages.
        default Consumer<LuaBindings> magicInstaller() {
            return null;
        }

        default Consumer<LuaBindings> statsInstaller() {
            return null;
        }

        default Consumer<LuaBindings> mwscriptsInstaller() {
            return null;
        }

        default Consumer<LuaBindings> landInstaller() {
            return null;
        }

        default Consumer<LuaBindings> weatherInstaller() {
            return null;
        }

        default Consumer<LuaBindings> factionsInstaller() {
            return null;
        }

        default Consumer<LuaBindings> regionsInstaller() {
            return null;
        }

        default Consumer<LuaBindings> dialogueInstaller() {
            return null;
        }

        default Consumer<LuaBindings> soundInstaller() {
            return null;
        }

        // l10n.cpp:59-66 adapted: format(context, fallbackLocale, key, args).
        default String l10nFormat(String contextName, String fallbackLocale, String key, Object args) {
            return key;
        }
    }

    private final CoreSeam seam;

    public CoreBindings() {
        this(new CoreSeam() {
        });
    }

    public CoreBindings(CoreSeam seam) {
        this.seam = seam == null ? new CoreSeam() {
        } : seam;
    }

    /** Live simulation clock via the seam getter (written at luamanagerimp.cpp:732 @ f4bec41). */
    public double simulationTime() {
        return seam.simulationTime();
    }

    /**
     * Apply a restored simulation clock via the seam setter
     * (luamanagerimp.cpp:750 @ f4bec41). The default seam ignores this,
     * so unwired hosts keep their current clock (fail-open).
     */
    public void setSimulationTime(double seconds) {
        seam.setSimulationTime(seconds);
    }

    /**
     * Difficulty backed by the real {@code SettingsStore}
     * ({@code getInt("difficulty", "Game")}, falling back to the
     * delegate when the key is absent); everything else delegates.
     */
    public static CoreBindings withSettingsStore(io.github.jvmmw.settings.SettingsStore store, CoreSeam delegate) {
        CoreSeam base = delegate == null ? new CoreSeam() {
        } : delegate;
        return new CoreBindings(new CoreSeam() {
            @Override
            public int gameDifficulty() {
                if (store == null) {
                    return base.gameDifficulty();
                }
                try {
                    return store.getInt("difficulty", "Game");
                } catch (RuntimeException e) {
                    return base.gameDifficulty();
                }
            }

            @Override
            public List<String> contentFiles() {
                return base.contentFiles();
            }

            @Override
            public double simulationTime() {
                return base.simulationTime();
            }

            @Override
            public void setSimulationTime(double seconds) {
                base.setSimulationTime(seconds);
            }

            @Override
            public double simulationTimeScale() {
                return base.simulationTimeScale();
            }

            @Override
            public double gameTime() {
                return base.gameTime();
            }

            @Override
            public double gameTimeScale() {
                return base.gameTimeScale();
            }

            @Override
            public boolean worldPaused() {
                return base.worldPaused();
            }

            @Override
            public double realFrameDuration() {
                return base.realFrameDuration();
            }

            @Override
            public Object gmst(String setting) {
                return base.gmst(setting);
            }

            @Override
            public void quit() {
                base.quit();
            }

            @Override
            public void sendGlobalEvent(String eventName, Object eventData) {
                base.sendGlobalEvent(eventName, eventData);
            }

            @Override
            public boolean gameLoaded() {
                return base.gameLoaded();
            }

            @Override
            public boolean loadContext() {
                return base.loadContext();
            }

            @Override
            public boolean menuContext() {
                return base.menuContext();
            }

            @Override
            public boolean globalContext() {
                return base.globalContext();
            }

            @Override
            public Consumer<LuaBindings> magicInstaller() {
                return base.magicInstaller();
            }

            @Override
            public Consumer<LuaBindings> statsInstaller() {
                return base.statsInstaller();
            }

            @Override
            public Consumer<LuaBindings> mwscriptsInstaller() {
                return base.mwscriptsInstaller();
            }

            @Override
            public Consumer<LuaBindings> landInstaller() {
                return base.landInstaller();
            }

            @Override
            public Consumer<LuaBindings> weatherInstaller() {
                return base.weatherInstaller();
            }

            @Override
            public Consumer<LuaBindings> factionsInstaller() {
                return base.factionsInstaller();
            }

            @Override
            public Consumer<LuaBindings> regionsInstaller() {
                return base.regionsInstaller();
            }

            @Override
            public Consumer<LuaBindings> dialogueInstaller() {
                return base.dialogueInstaller();
            }

            @Override
            public Consumer<LuaBindings> soundInstaller() {
                return base.soundInstaller();
            }

            @Override
            public String l10nFormat(String contextName, String fallbackLocale, String key, Object args) {
                return base.l10nFormat(contextName, fallbackLocale, key, args);
            }
        });
    }

    /** Register with safe defaults into an existing bindings table. */
    public static void register(LuaBindings bindings) {
        new CoreBindings().install(bindings);
    }

    public static void register(LuaBindings bindings, CoreSeam seam) {
        new CoreBindings(seam).install(bindings);
    }

    /** Static-install form matching the sibling slices. */
    public static void install(LuaBindings bindings, CoreSeam seam) {
        new CoreBindings(seam).install(bindings);
    }

    @Override
    public void register(LuaHost host) {
        host.addModule(MODULE, bindings -> install(bindings, seam));
    }

    @Override
    public String name() {
        return MODULE_NAME;
    }

    // OpenMW corebindings.cpp:76-175 @ f4bec41 (initCorePackage).
    @Override
    public void install(LuaBindings api) {
        // corebindings.cpp:84.
        api.number("API_REVISION", API_REVISION);

        // OpenMW corebindings.cpp:36-57 @ f4bec41 (initContentFilesBindings).
        // DIFFERS: contentFiles.list is a read-only array table upstream;
        // engine static tables cannot hold numeric keys, so list is a
        // function returning the Lua array instead.
        api.table("contentFiles", contentFiles -> {
            contentFiles.function("list", args -> {
                List<String> files = seam.contentFiles();
                if (files == null) {
                    return List.of();
                }
                java.util.ArrayList<Object> list = new java.util.ArrayList<>(files.size());
                for (String file : files) {
                    list.add(lowerAscii(file));
                }
                return list;
            });
            // corebindings.cpp:44-49 (indexOf: toLuaIndex = i+1, util.hpp:18-21).
            contentFiles.function("indexOf", args -> {
                String wanted = args.string(1);
                List<String> files = seam.contentFiles();
                if (files != null) {
                    for (int i = 0; i < files.size(); i++) {
                        if (ciEqual(files.get(i), wanted)) {
                            return (long) (i + 1);
                        }
                    }
                }
                return null;
            });
            // corebindings.cpp:50-55 (has).
            contentFiles.function("has", args -> {
                String wanted = args.string(1);
                List<String> files = seam.contentFiles();
                if (files != null) {
                    for (String file : files) {
                        if (ciEqual(file, wanted)) {
                            return true;
                        }
                    }
                }
                return false;
            });
        });

        // OpenMW corebindings.cpp:86-92 @ f4bec41 (getFormId).
        api.function("getFormId", args -> {
            String contentFile = args.string(1);
            // sol converts the Lua number to unsigned int (truncate);
            // mask back to 32 bits so negatives wrap like C++.
            long index = ((long) args.number(2)) & 0xFFFF_FFFFL;
            List<String> files = seam.contentFiles();
            if (files != null) {
                for (int i = 0; i < files.size(); i++) {
                    if (ciEqual(files.get(i), contentFile)) {
                        return formIdText(index, i);
                    }
                }
            }
            throw new IllegalStateException("Content file not found: " + contentFile);
        });

        // corebindings.cpp:93: Load context registers none of the below.
        if (!seam.loadContext()) {
            // corebindings.cpp:95-98 (quit; the warning log line has no
            // engine-side equivalent and is dropped).
            api.function("quit", args -> {
                seam.quit();
                return null;
            });

            installTimeBindings(api);

            api.table("magic", orEmpty(seam.magicInstaller()));
            api.table("stats", orEmpty(seam.statsInstaller()));
            api.table("mwscripts", orEmpty(seam.mwscriptsInstaller()));
            api.table("land", orEmpty(seam.landInstaller()));
            api.table("weather", orEmpty(seam.weatherInstaller()));
            api.table("factions", orEmpty(seam.factionsInstaller()));
            api.table("regions", orEmpty(seam.regionsInstaller()));
            api.table("dialogue", orEmpty(seam.dialogueInstaller()));

            // corebindings.cpp:125-145 (getGMST): the seam returns the
            // already-typed Float/Long/String value, or null for nil.
            api.function("getGMST", args -> seam.gmst(args.string(1)));

            // corebindings.cpp:147-166 (sendGlobalEvent; sound table
            // only outside the menu context).
            if (seam.menuContext()) {
                api.function("sendGlobalEvent", args -> {
                    if (!seam.gameLoaded()) {
                        throw new IllegalStateException("Can't send global events when no game is loaded");
                    }
                    seam.sendGlobalEvent(args.string(1), args.count() > 1 ? args.value(2) : null);
                    return null;
                });
            } else {
                api.function("sendGlobalEvent", args -> {
                    seam.sendGlobalEvent(args.string(1), args.count() > 1 ? args.value(2) : null);
                    return null;
                });
                api.table("sound", orEmpty(seam.soundInstaller()));
            }
        }

        // corebindings.cpp:168-169 (l10n), adapted; see class javadoc.
        api.table("l10n", l10n -> l10n.function("format", args -> seam.l10nFormat(
                args.string(1), args.isNil(2) ? null : args.string(2), args.string(3),
                args.count() > 3 ? args.value(4) : null)));

        // corebindings.cpp:171 (getGameDifficulty).
        api.function("getGameDifficulty", args -> (long) seam.gameDifficulty());
    }

    // OpenMW corebindings.cpp:59-74 @ f4bec41 (addCoreTimeBindings).
    private void installTimeBindings(LuaBindings api) {
        api.function("getSimulationTime", args -> seam.simulationTime());
        api.function("getSimulationTimeScale", args -> seam.simulationTimeScale());
        api.function("getGameTime", args -> seam.gameTime());
        api.function("getGameTimeScale", args -> seam.gameTimeScale());
        api.function("isWorldPaused", args -> seam.worldPaused());
        // corebindings.cpp:68-70: steady_clock seconds since epoch.
        api.function("getRealTime", args -> System.nanoTime() / 1_000_000_000.0);
        if (!seam.globalContext()) {
            api.function("getRealFrameDuration", args -> seam.realFrameDuration());
        }
    }

    private static Consumer<LuaBindings> orEmpty(Consumer<LuaBindings> installer) {
        return installer == null ? bindings -> {
        } : installer;
    }

    // OpenMW components/misc/strings/lower.hpp:23-53 @ f4bec41: plain
    // ASCII toLower (A-Z only, locale-unaware).
    static String lowerAscii(String value) {
        StringBuilder out = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c >= 'A' && c <= 'Z') {
                c = (char) (c + ('a' - 'A'));
            }
            out.append(c);
        }
        return out.toString();
    }

    // OpenMW components/misc/strings/algorithm.hpp:31-37 @ f4bec41 (ciEqual).
    static boolean ciEqual(String left, String right) {
        if (left.length() != right.length()) {
            return false;
        }
        for (int i = 0; i < left.length(); i++) {
            if (lowerAsciiChar(left.charAt(i)) != lowerAsciiChar(right.charAt(i))) {
                return false;
            }
        }
        return true;
    }

    private static char lowerAsciiChar(char c) {
        return c >= 'A' && c <= 'Z' ? (char) (c + ('a' - 'A')) : c;
    }

    // OpenMW components/esm/refid.cpp:116 + formid.cpp:6-31 +
    // serializerefid.hpp:14 @ f4bec41: "FormId:" + "0x" + minimal
    // lowercase hex of (index | contentFile << 24); index with any
    // top byte set is rejected (formid.cpp:15-16).
    static String formIdText(long index, long contentFile) {
        if ((index & 0xFF00_0000L) != 0) {
            throw new IllegalArgumentException("Invalid FormId index value: " + index);
        }
        long value = index | (contentFile << 24);
        return "FormId:0x" + Long.toHexString(value);
    }
}
