package io.github.jvmmw.settings;

import io.github.jvmmw.ui.SettingsScreen;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * {@link SettingsScreen.Provider} backed by a {@link SettingsStore}
 * and its {@link SettingsCatalog} (wire spec sections 5.3/5.5):
 * {@code entries(tab)} maps the slice table onto the screen's
 * float dials (toggles carry 0/1 with min==max==1), and
 * {@code apply(id, value)} writes through the store's typed
 * setters so catalog sanitizers run
 * ({@code components/settings/sanitizerimpl.cpp:19-79} @ f4bec41).
 * Ids are {@code Category/name}.
 *
 * <p>Writes record pending changes in the store, as upstream
 * {@code SettingValue.set} does; consuming them (the five-manager
 * fan-out, {@code apply()} at
 * {@code apps/openmw/mwgui/settingswindow.cpp:773-782} @ f4bec41)
 * and {@code saveUser} on close
 * ({@code apps/openmw/mwgui/settingswindow.cpp:1069-1075}
 * @ f4bec41) stay integrator-owned.
 *
 * <p>DebugVars-bound entries (see {@link #debugVarsBoundEntries()})
 * additionally notify the {@link BoundWriter} when one is supplied;
 * without one {@code apply} is store-only and the integrator wires
 * the DebugVars writers itself.
 */
public final class SettingsScreenProvider implements SettingsScreen.Provider {
    /** Write-through sink for DebugVars-bound entries. */
    public interface BoundWriter {
        /** {@code value} is the screen float (0/1 for toggles). */
        void apply(SettingsCatalog.Entry entry, float value);
    }

    private final SettingsStore store;
    private final BoundWriter boundWriter;

    /** Store-only provider (bound entries listed, not written through). */
    public SettingsScreenProvider(SettingsStore store) {
        this(store, null);
    }

    public SettingsScreenProvider(SettingsStore store, BoundWriter boundWriter) {
        this.store = Objects.requireNonNull(store, "store");
        this.boundWriter = boundWriter;
    }

    /** Catalog entries bound to a DebugVars writer key. */
    public List<SettingsCatalog.Entry> debugVarsBoundEntries() {
        List<SettingsCatalog.Entry> bound = new ArrayList<>();
        for (SettingsCatalog.Entry entry : store.catalog().entries()) {
            if (entry.debugVarsKey() != null) {
                bound.add(entry);
            }
        }
        return List.copyOf(bound);
    }

    @Override
    public List<SettingsScreen.SettingEntry> entries(SettingsScreen.Tab tab) {
        if (tab == null) {
            return List.of();
        }
        List<SettingsCatalog.Entry> catalogEntries = store.catalog().entriesForTab(tab);
        List<SettingsScreen.SettingEntry> result = new ArrayList<>(catalogEntries.size());
        for (SettingsCatalog.Entry entry : catalogEntries) {
            result.add(toScreenEntry(entry));
        }
        return List.copyOf(result);
    }

    @Override
    public void apply(String settingId, float value) {
        SettingsCatalog.Entry entry = findById(settingId);
        switch (entry.kind()) {
            case BOOL -> {
                boolean on = value > 0.5f;
                store.setBool(entry.name(), entry.category(), on);
                notifyBound(entry, on ? 1f : 0f);
            }
            // OpenMW apps/openmw/mwgui/settingswindow.cpp:752-755 @ f4bec41:
            // Integer sliders truncate via static_cast<int>.
            case INT -> {
                int intValue = (int) value;
                store.setInt(entry.name(), entry.category(), intValue);
                notifyBound(entry, (float) intValue);
            }
            case FLOAT -> {
                store.setFloat(entry.name(), entry.category(), value);
                notifyBound(entry, value);
            }
            case STRING -> throw new IllegalArgumentException(
                    "Setting is not screen-editable: " + settingId);
        }
    }

    private void notifyBound(SettingsCatalog.Entry entry, float value) {
        if (boundWriter != null && entry.debugVarsKey() != null) {
            boundWriter.apply(entry, value);
        }
    }

    private SettingsCatalog.Entry findById(String settingId) {
        int slash = settingId == null ? -1 : settingId.indexOf('/');
        SettingsCatalog.Entry entry = slash < 0 ? null
                : store.catalog().find(settingId.substring(0, slash),
                        settingId.substring(slash + 1));
        if (entry == null) {
            throw new IllegalArgumentException("Unknown setting id: " + settingId);
        }
        return entry;
    }

    /**
     * Slider detent: ssao tap radius steps in units of 5 (whole
     * centimetres a user can reason about), other integers by 1.
     */
    private static float sliderStep(SettingsCatalog.Entry entry) {
        if (entry.category().equals("SSAO") && entry.name().equals("ssao tap radius")) {
            return 5f;
        }
        return 1f;
    }

    private SettingsScreen.SettingEntry toScreenEntry(SettingsCatalog.Entry entry) {
        String id = entry.category() + "/" + entry.name();
        return switch (entry.kind()) {
            case BOOL -> new SettingsScreen.SettingEntry(id, entry.name(),
                    store.getBool(entry.name(), entry.category()) ? 1f : 0f,
                    1f, 1f, 0f, true);
            case INT -> {
                float[] range = displayRange(entry);
                float value = (float) store.getInt(entry.name(), entry.category());
                if (id.equals("SSAO/ssao tap radius")) {
                    // Detents of 5: snap a stored off-step value (older
                    // float-slider era) to the nearest notch on open.
                    value = Math.round(value / 5f) * 5f;
                }
                yield new SettingsScreen.SettingEntry(id, entry.name(),
                        value, range[0], range[1], sliderStep(entry), false);
            }
            case FLOAT -> {
                float[] range = displayRange(entry);
                yield new SettingsScreen.SettingEntry(id, entry.name(),
                        store.getFloat(entry.name(), entry.category()),
                        range[0], range[1], 0.01f, false);
            }
            case STRING -> throw new IllegalStateException(
                    "String settings have no screen dial: " + id);
        };
    }

    /**
     * Slider range: layout ranges where upstream has a widget
     * (viewing distance and gamma and camera sensitivity and
     * difficulty, {@code openmw_settings_window.layout} @ f4bec41),
     * else the catalog sanitizer bounds. Saves/max quicksaves has
     * no upstream widget; its cap of 16 is a display choice (the
     * store floor is sanitizer Max(1)).
     */
    private static float[] displayRange(SettingsCatalog.Entry entry) {
        SettingsStore.SettingKey key = entry.key();
        if (key.equals(new SettingsStore.SettingKey("Camera", "viewing distance"))) {
            return new float[] {2500f, 7168f};
        }
        if (key.equals(new SettingsStore.SettingKey("Video", "gamma"))) {
            return new float[] {0.1f, 3.0f};
        }
        if (key.equals(new SettingsStore.SettingKey("Game", "difficulty"))) {
            return new float[] {-100f, 100f};
        }
        if (key.equals(new SettingsStore.SettingKey("Input", "camera sensitivity"))) {
            return new float[] {0.2f, 5.0f};
        }
        if (key.equals(new SettingsStore.SettingKey("Saves", "max quicksaves"))) {
            return new float[] {1f, 16f};
        }
        // SSAO radius/strength sliders end at the live menu ceilings,
        // so raising "ssao radius max" extends the radius slider.
        if (key.equals(new SettingsStore.SettingKey("SSAO", "ssao tap radius"))) {
            return new float[] {10f, Math.max(10f, io.github.jvmmw.debug.DebugVars.ssaoRadiusMax)};
        }
        if (key.equals(new SettingsStore.SettingKey("SSAO", "ssao strength"))) {
            return new float[] {0f, Math.max(0.01f, io.github.jvmmw.debug.DebugVars.ssaoStrengthMax)};
        }
        float min = (float) entry.sanitizerMin();
        float max = entry.sanitizerKind() == SettingsCatalog.SanitizerKind.CLAMP
                ? (float) entry.sanitizerMax() : min + 1f;
        return new float[] {min, max};
    }
}
