package io.github.jvmmw.luasvc;

import java.util.Locale;
import java.util.function.Function;
import java.util.function.Supplier;

import io.github.jvmmw.esm.EsmFile;

/**
 * GMST lookup for Lua {@code core.gmst} (parent wiring). Values come from
 * {@code EsmFile.gmsts}, retained by the GMST reader: Float for FLTV,
 * Integer for INTV, String for STRV, keyed by lowercase setting name.
 * An absent setting or ESM reads null (the binding's nil), never a fake 0.
 */
// OpenMW components/esm3/loadgmst.cpp:8-15 @ f4bec41
public final class GmstLookup implements Function<String, Object> {

    private final Supplier<EsmFile> esmNow;

    public GmstLookup(Supplier<EsmFile> esmNow) {
        this.esmNow = esmNow;
    }

    @Override
    public Object apply(String setting) {
        if (setting == null || esmNow == null) {
            return null;
        }
        EsmFile file = esmNow.get();
        return file == null ? null : file.gmsts.get(setting.toLowerCase(Locale.ROOT));
    }
}
