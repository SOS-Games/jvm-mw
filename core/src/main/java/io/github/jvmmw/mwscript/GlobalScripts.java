/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.mwscript;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import io.github.jvmmw.esm.ItemRefNum;

/**
 * Registry of started global scripts (apps/openmw/mwscript/globalscripts.hpp:55-96,
 * globalscripts.cpp:99-321 @ f4bec41).
 *
 * <p>OpenMW reads script records from the ESMStore, resolves targeted-script
 * handles through the World/WorldModel, logs through DebugLog, and saves
 * GSCR records through ESMWriter/ESMReader; Java takes those as injected
 * callbacks ({@link ScriptSource}, {@link PtrResolver}, {@link ErrorSink})
 * and plain {@link SavedGlobalScript} values (wiring: the world/save layers
 * supply them; record IO itself is not ported here). References are opaque
 * handles (null = empty Ptr). Iteration follows insertion order (the C++
 * unordered_map order is unspecified).
 */
public final class GlobalScripts implements Locals.Source {

    /** Script record lookup (ESMStore get&lt;Script&gt; search/find, globalscripts.cpp:134,254,294 @ f4bec41). */
    public interface ScriptSource {
        boolean scriptExists(String id);

        Locals.Declarations declarationsFor(String id);

        /** StartScript record ids, in store order (globalscripts.cpp:199-203 @ f4bec41). */
        List<String> startupScriptIds();
    }

    /**
     * Target resolution (globalscripts.cpp:57-69, 86-96 @ f4bec41):
     * by RefNum, by ref id, and the player-handle test used when saving.
     */
    public interface PtrResolver {
        Object getPtrByRefNum(ItemRefNum refNum);

        Object searchPtr(String id, boolean activeOnly);

        boolean isPlayerPtr(Object ptr);

        String refIdOf(Object ptr);

        ItemRefNum refNumOf(Object ptr);
    }

    /** Runs one script (ScriptManager::run with a fresh InterpreterContext, globalscripts.cpp:180-182 @ f4bec41). */
    public interface ScriptRunner {
        boolean run(String name, GlobalScriptDesc desc);
    }

    /** DebugLog sink; null means silent. */
    public interface ErrorSink {
        void error(String message);
    }

    /** Saved GSCR state (components/esm3/globalscript.hpp:15-25 @ f4bec41). */
    public static final class SavedGlobalScript {
        public String mId = "";
        public final Locals.SavedLocals mLocals = new Locals.SavedLocals();
        public boolean mRunning;
        public String mTargetId = "";
        public ItemRefNum mTargetRef = ItemRefNum.UNSET;
    }

    /** One registered global script (apps/openmw/mwscript/globalscripts.hpp:40-53 @ f4bec41). */
    public static final class GlobalScriptDesc {
        public boolean mRunning;
        public final Locals mLocals;
        /** Registry that owns this desc (member access reaches it, interpretercontext.cpp:51 @ f4bec41). */
        public final GlobalScripts mOwner;

        // variant<MWWorld::Ptr, pair<RefNum, RefId>> mTarget (globalscripts.hpp:44)
        private Object mPtr;
        private boolean mIsPtr = true;
        private ItemRefNum mPendingRefNum = ItemRefNum.UNSET;
        private String mPendingId = "";

        GlobalScriptDesc(GlobalScripts owner, Locals.Source localsSource) {
            mOwner = owner;
            mLocals = new Locals(localsSource);
            mRunning = false;
        }

        /** True when the target is held as a resolved handle (the C++ std::visit Ptr branch). */
        public boolean hasResolvedPtr() {
            return mIsPtr;
        }

        public void setTargetPtr(Object ptr) {
            mPtr = ptr;
            mIsPtr = true;
            mPendingRefNum = ItemRefNum.UNSET;
            mPendingId = "";
        }

        public void setTargetPending(ItemRefNum refNum, String id) {
            mPendingRefNum = refNum == null ? ItemRefNum.UNSET : refNum;
            mPendingId = id == null ? "" : id;
            mIsPtr = false;
            mPtr = null;
        }

        public ItemRefNum getPendingRefNum() {
            return mPendingRefNum;
        }

        public String getPendingId() {
            return mPendingId;
        }

        // OpenMW apps/openmw/mwscript/globalscripts.cpp:50-55 @ f4bec41
        // Returns the resolved handle, or null for the unresolved-pair branch
        // (and for an empty Ptr); hasResolvedPtr distinguishes the two.
        public Object getPtrIfPresent() {
            return mIsPtr ? mPtr : null;
        }

        // OpenMW apps/openmw/mwscript/globalscripts.cpp:111-116 @ f4bec41
        public Object getPtr() {
            Object ptr = resolvePending();
            setTargetPtr(ptr);
            return ptr;
        }

        // OpenMW apps/openmw/mwscript/globalscripts.cpp:57-69 @ f4bec41
        private Object resolvePending() {
            if (mIsPtr) {
                return mPtr;
            }
            PtrResolver resolver = mOwner == null ? null : mOwner.mPtrResolver;
            if (resolver == null) {
                return null;
            }
            if (mPendingRefNum != null && mPendingRefNum.isSet()) {
                return resolver.getPtrByRefNum(mPendingRefNum);
            } else if (mPendingId == null || mPendingId.isEmpty()) {
                return null;
            }
            return resolver.searchPtr(mPendingId, false);
        }

        // OpenMW apps/openmw/mwscript/globalscripts.cpp:118-121, 86-96 @ f4bec41
        public String getId() {
            if (!mIsPtr) {
                return mPendingId == null ? "" : mPendingId;
            }
            if (mPtr == null || mOwner == null || mOwner.mPtrResolver == null) {
                return "";
            }
            String id = mOwner.mPtrResolver.refIdOf(mPtr);
            return id == null ? "" : id;
        }
    }

    /** Record name readRecord accepts (components/esm3 defs REC_GSCR, globalscripts.cpp:245 @ f4bec41). */
    public static final String REC_GSCR = "GSCR";

    private final ScriptSource mScriptSource;
    private PtrResolver mPtrResolver;
    private final ErrorSink mErrorSink;
    private final Map<String, GlobalScriptDesc> mScripts = new LinkedHashMap<>();

    // OpenMW apps/openmw/mwscript/globalscripts.cpp:123-126 @ f4bec41
    public GlobalScripts(ScriptSource scriptSource) {
        this(scriptSource, null, null);
    }

    public GlobalScripts(ScriptSource scriptSource, PtrResolver ptrResolver, ErrorSink errorSink) {
        mScriptSource = scriptSource;
        mPtrResolver = ptrResolver;
        mErrorSink = errorSink;
    }

    /**
     * Late-binds the target resolver (upstream passes the World at
     * construction, globalscripts.cpp:123-126 @ f4bec41; the Java manager
     * exists before the app world does). Null keeps the unresolved-pair
     * behavior: resolved targets then save no id/refnum (write :283-313).
     */
    public void setPtrResolver(PtrResolver resolver) {
        mPtrResolver = resolver;
    }

    private void logError(String message) {
        if (mErrorSink != null) {
            mErrorSink.error(message);
        }
    }

    // Locals.Source (locals.cpp:37-47 @ f4bec41): manager declarations + global-branch lookup.
    @Override
    public Locals.Declarations declarationsFor(String scriptId) {
        return mScriptSource.declarationsFor(scriptId);
    }

    @Override
    public Locals globalLocalsFor(String scriptId) {
        GlobalScriptDesc global = getScriptIfPresent(scriptId);
        return global == null ? null : global.mLocals;
    }

    // OpenMW apps/openmw/mwscript/globalscripts.cpp:128-154 @ f4bec41
    public void addScript(String name, Object target) {
        GlobalScriptDesc desc = mScripts.get(name);

        if (desc == null) {
            if (mScriptSource.scriptExists(name)) {
                desc = new GlobalScriptDesc(this, this);
                desc.setTargetPtr(target);
                desc.mRunning = true;
                desc.mLocals.configure(name, mScriptSource.declarationsFor(name));
                mScripts.put(name, desc);
            } else {
                logError("Failed to add global script " + name + ": script record not found");
            }
        } else if (!desc.mRunning) {
            desc.mRunning = true;
            desc.setTargetPtr(target);
        }
    }

    public void addScript(String name) {
        addScript(name, null);
    }

    // OpenMW apps/openmw/mwscript/globalscripts.cpp:156-162 @ f4bec41
    public void removeScript(String name) {
        GlobalScriptDesc desc = mScripts.get(name);
        if (desc != null) {
            desc.mRunning = false;
        }
    }

    // OpenMW apps/openmw/mwscript/globalscripts.hpp:67 @ f4bec41
    public Map<String, GlobalScriptDesc> getScripts() {
        return Collections.unmodifiableMap(mScripts);
    }

    // OpenMW apps/openmw/mwscript/globalscripts.cpp:164-172 @ f4bec41
    public boolean isRunning(String name) {
        GlobalScriptDesc desc = mScripts.get(name);
        return desc != null && desc.mRunning;
    }

    // OpenMW apps/openmw/mwscript/globalscripts.cpp:174-185 @ f4bec41
    public void run(ScriptRunner runner) {
        for (Map.Entry<String, GlobalScriptDesc> entry : mScripts.entrySet()) {
            if (entry.getValue().mRunning) {
                if (!runner.run(entry.getKey(), entry.getValue())) {
                    entry.getValue().mRunning = false;
                }
            }
        }
    }

    // OpenMW apps/openmw/mwscript/globalscripts.cpp:187-190 @ f4bec41
    public void clear() {
        mScripts.clear();
    }

    // OpenMW apps/openmw/mwscript/globalscripts.cpp:192-218 @ f4bec41
    public void addStartup() {
        List<String> scripts = new ArrayList<>();
        scripts.add("main");
        scripts.addAll(mScriptSource.startupScriptIds());

        for (String script : scripts) {
            try {
                addScript(script);
            } catch (RuntimeException exception) {
                logError("Failed to add start script " + script
                    + " because an exception has been thrown: " + exception.getMessage());
            }
        }
    }

    // OpenMW apps/openmw/mwscript/globalscripts.cpp:220-223 @ f4bec41
    public int countSavedGameRecords() {
        return mScripts.size();
    }

    // OpenMW apps/openmw/mwscript/globalscripts.cpp:225-241 @ f4bec41 (record IO stays with the save layer)
    public List<SavedGlobalScript> write() {
        List<SavedGlobalScript> records = new ArrayList<>();
        for (Map.Entry<String, GlobalScriptDesc> entry : mScripts.entrySet()) {
            GlobalScriptDesc desc = entry.getValue();
            SavedGlobalScript script = new SavedGlobalScript();
            script.mRunning = false;
            if (desc.mIsPtr) {
                Object ptr = desc.mPtr;
                if (ptr != null && mPtrResolver != null) {
                    if (mPtrResolver.isPlayerPtr(ptr)) {
                        script.mTargetId = nullToEmpty(mPtrResolver.refIdOf(ptr));
                    } else if (mPtrResolver.refNumOf(ptr) != null
                        && mPtrResolver.refNumOf(ptr).isSet()) {
                        script.mTargetId = nullToEmpty(mPtrResolver.refIdOf(ptr));
                        script.mTargetRef = mPtrResolver.refNumOf(ptr);
                    }
                }
            } else {
                script.mTargetId = desc.mPendingId == null ? "" : desc.mPendingId;
                script.mTargetRef = desc.mPendingRefNum == null
                    ? ItemRefNum.UNSET : desc.mPendingRefNum;
            }

            script.mId = entry.getKey();
            desc.mLocals.write(script.mLocals, entry.getKey());
            script.mRunning = desc.mRunning;
            records.add(script);
        }
        return records;
    }

    // OpenMW apps/openmw/mwscript/globalscripts.cpp:243-286 @ f4bec41
    public boolean readRecord(String type, SavedGlobalScript script) {
        if (REC_GSCR.equals(type)) {
            GlobalScriptDesc desc = mScripts.get(script.mId);

            if (desc == null) {
                if (mScriptSource.scriptExists(script.mId)) {
                    try {
                        desc = new GlobalScriptDesc(this, this);
                        if (!script.mTargetId.isEmpty() || script.mTargetRef.isSet()) {
                            desc.setTargetPending(script.mTargetRef, script.mTargetId);
                        }
                        desc.mLocals.configure(script.mId,
                            mScriptSource.declarationsFor(script.mId));
                        mScripts.put(script.mId, desc);
                    } catch (RuntimeException exception) {
                        logError("Failed to add start script " + script.mId
                            + " because an exception has been thrown: " + exception.getMessage());
                        return true;
                    }
                } else {
                    // script does not exist anymore
                    return true;
                }
            }

            desc.mRunning = script.mRunning;
            desc.mLocals.read(script.mLocals, script.mId);

            return true;
        }

        return false;
    }

    // OpenMW apps/openmw/mwscript/globalscripts.cpp:288-303 @ f4bec41
    public Locals getLocals(String name) {
        GlobalScriptDesc desc = mScripts.get(name);

        if (desc == null) {
            Locals.Declarations declarations = mScriptSource.declarationsFor(name);
            if (declarations == null) {
                throw new IllegalStateException("script " + name + " does not exist");
            }
            desc = new GlobalScriptDesc(this, this);
            desc.mLocals.configure(name, declarations);
            mScripts.put(name, desc);
        }

        return desc.mLocals;
    }

    // OpenMW apps/openmw/mwscript/globalscripts.cpp:305-311 @ f4bec41
    public GlobalScriptDesc getScriptIfPresent(String name) {
        return mScripts.get(name);
    }

    // OpenMW apps/openmw/mwscript/globalscripts.cpp:313-321 @ f4bec41
    // Ptr equality is handle identity, as in MWWorld::Ptr::operator==.
    public void updatePtrs(Object base, Object updated) {
        for (GlobalScriptDesc desc : mScripts.values()) {
            if (desc.mIsPtr && desc.mPtr == base) {
                desc.setTargetPtr(updated);
            }
        }
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}
