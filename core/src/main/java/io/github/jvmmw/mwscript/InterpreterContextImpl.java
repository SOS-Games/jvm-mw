/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.mwscript;

import java.util.List;

/**
 * Script execution context (apps/openmw/mwscript/interpretercontext.hpp:24-134,
 * interpretercontext.cpp:29-516 @ f4bec41; base interface
 * components/interpreter/context.hpp:11-93 @ f4bec41, already ported as
 * {@link MwContext}).
 *
 * <p>OpenMW reaches the World, WindowManager, InputManager and ESMStore
 * through Environment singletons; Java takes injected callbacks instead
 * ({@link Globals}, {@link Messages}, {@link World}, {@link Activation},
 * {@link DeclarationsLookup}; wiring: the world/window/input layers supply
 * them). References are opaque handles (null = empty MWWorld::Ptr). With no
 * world callback the game-state getters return the same fallbacks OpenMW
 * uses on its empty branches: "%" for faction/rank names, "None" for action
 * bindings, "" for plain names, 0 for bounty.
 */
public final class InterpreterContextImpl implements MwContext {

    // OpenMW apps/openmw/mwscript/interpretercontext.hpp:18-22, interpretercontext.cpp:83-86 @ f4bec41
    public static final class MissingImplicitRefError extends RuntimeException {
        public MissingImplicitRefError() {
            super("no implicit reference");
        }
    }

    /**
     * Global variables (World get/setGlobalInt/Float, interpretercontext.cpp:203-251
     * @ f4bec41). Longs share the int store: a global long is internally an int.
     */
    public interface Globals {
        int getInt(String name);

        float getFloat(String name);

        void setInt(String name, int value);

        void setFloat(String name, float value);

        List<String> getGlobals();

        char getGlobalType(String name);
    }

    /** Message box and report output (WindowManager, interpretercontext.cpp:193-201 @ f4bec41). */
    public interface Messages {
        void messageBox(String message, List<String> buttons);

        void report(String message);
    }

    /**
     * Game-state lookups (World/ESMStore/InputManager,
     * interpretercontext.cpp:253-438 @ f4bec41). Returned strings may be null;
     * the context then applies the OpenMW empty-branch fallbacks. NPC/PC-rank
     * methods receive the resolved reference handle (or the player handle for
     * the PC-name methods, decided by the world layer).
     */
    public interface World {
        Object resolveExplicit(String id, boolean activeOnly);

        String idOf(Object ptr);

        /** Script id attached to ptr (Class::getScript, interpretercontext.cpp:57,75 @ f4bec41). */
        String scriptOf(Object ptr);

        /** The ptr's configured locals instance (RefData locals, interpretercontext.cpp:59-61 @ f4bec41). */
        Locals memberLocals(Object ptr);

        String getActionBinding(String action);

        String getActorName(Object ptr);

        String getNPCRace(Object ptr);

        String getNPCClass(Object ptr);

        String getNPCFaction(Object ptr);

        String getNPCRank(Object ptr);

        String getPCName();

        String getPCRace();

        String getPCClass();

        String getPCRank(Object ptr);

        String getPCNextRank(Object ptr);

        int getPCBounty();

        String getCurrentCellName();
    }

    /** Activation action (interpretercontext.cpp:440-459 @ f4bec41); returns the action target handle or null. */
    public interface Activation {
        Object executeActivation(Object ptr, Object actor);
    }

    /** Declaration lookup for member indices (ScriptManager::getLocals, interpretercontext.cpp:90 @ f4bec41). */
    public interface DeclarationsLookup {
        Locals.Declarations declarationsFor(String scriptId);
    }

    private Locals mLocals;
    private Object mReference;
    private final GlobalScripts.GlobalScriptDesc mGlobalScriptDesc;
    private final GlobalScripts mDescOwner;

    private final Globals mGlobals;
    private final Messages mMessages;
    private final World mWorld;
    private final Activation mActivation;
    private final DeclarationsLookup mLocalsLookup;
    private GlobalScripts mGlobalScriptsOverride;

    // OpenMW apps/openmw/mwscript/interpretercontext.cpp:117-121 @ f4bec41
    public InterpreterContextImpl(Locals locals, Object reference) {
        this(locals, reference, null, null, null, null, null);
    }

    public InterpreterContextImpl(Locals locals, Object reference, Globals globals,
                                  Messages messages, World world, Activation activation,
                                  DeclarationsLookup localsLookup) {
        mLocals = locals;
        mReference = reference;
        mGlobalScriptDesc = null;
        mDescOwner = null;
        mGlobals = globals;
        mMessages = messages;
        mWorld = world;
        mActivation = activation;
        mLocalsLookup = localsLookup;
    }

    // OpenMW apps/openmw/mwscript/interpretercontext.cpp:123-134 @ f4bec41
    public InterpreterContextImpl(GlobalScripts.GlobalScriptDesc globalScriptDesc) {
        this(globalScriptDesc, null, null, null, null, null);
    }

    public InterpreterContextImpl(GlobalScripts.GlobalScriptDesc globalScriptDesc, Globals globals,
                                  Messages messages, World world, Activation activation,
                                  DeclarationsLookup localsLookup) {
        mLocals = globalScriptDesc.mLocals;
        mGlobals = globals;
        mMessages = messages;
        mWorld = world;
        mActivation = activation;
        mLocalsLookup = localsLookup;
        mDescOwner = globalScriptDesc.mOwner;
        if (globalScriptDesc.hasResolvedPtr()) {
            mReference = globalScriptDesc.getPtrIfPresent();
            mGlobalScriptDesc = null;
        } else {
            // Target not yet resolved after loading; resolved lazily in getReferenceImp.
            mGlobalScriptDesc = globalScriptDesc;
        }
    }

    /** Global-member access for contexts built from (locals, reference); desc contexts use their owner. */
    public void setGlobalScripts(GlobalScripts globalScripts) {
        mGlobalScriptsOverride = globalScripts;
    }

    // OpenMW apps/openmw/mwscript/interpretercontext.cpp:29-45 @ f4bec41
    private Object getReferenceImp(String id, boolean activeOnly, boolean doThrow) {
        if (id != null && !id.isEmpty()) {
            Object ptr = mWorld == null ? null : mWorld.resolveExplicit(id, activeOnly);
            if (ptr == null) {
                throw new IllegalStateException("reference not found: " + id);
            }
            return ptr;
        } else {
            if (mReference == null && mGlobalScriptDesc != null) {
                mReference = mGlobalScriptDesc.getPtr();
            }

            if (mReference == null && doThrow) {
                throw new MissingImplicitRefError();
            }

            return mReference;
        }
    }

    // OpenMW apps/openmw/mwscript/interpretercontext.cpp:47-63 @ f4bec41
    // idHolder[0] is rewritten to the resolved script id, as the RefId& parameter is in C++.
    private Locals getMemberLocals(boolean global, String[] idHolder) {
        if (global) {
            GlobalScripts globalScripts = mGlobalScriptDesc != null
                ? mGlobalScriptDesc.mOwner
                : (mDescOwner != null ? mDescOwner : mGlobalScriptsOverride);
            if (globalScripts == null) {
                throw new IllegalStateException("global scripts not available in this context");
            }
            return globalScripts.getLocals(idHolder[0]);
        } else {
            Object ptr = getReferenceImp(idHolder[0], false, true);

            if (mWorld == null) {
                throw new IllegalStateException("world not available in this context");
            }
            idHolder[0] = mWorld.scriptOf(ptr);

            return mWorld.memberLocals(ptr);
        }
    }

    // OpenMW apps/openmw/mwscript/interpretercontext.cpp:88-115 @ f4bec41
    private int findLocalVariableIndex(String scriptId, String name, char type) {
        if (mLocalsLookup == null) {
            throw new IllegalStateException("locals lookup not available in this context");
        }
        int index = mLocalsLookup.declarationsFor(scriptId).searchIndex(type, name);

        if (index != -1) {
            return index;
        }

        StringBuilder stream = new StringBuilder();
        stream.append("Failed to access ");

        switch (type) {
            case 's':
                stream.append("short");
                break;
            case 'l':
                stream.append("long");
                break;
            case 'f':
                stream.append("float");
                break;
            default:
                break;
        }

        stream.append(" member variable ").append(name).append(" in script ").append(scriptId);

        throw new RuntimeException(stream.toString());
    }

    // OpenMW apps/openmw/mwscript/interpretercontext.cpp:136-143 @ f4bec41
    @Override
    public String getTarget() {
        if (mReference != null) {
            return mWorld == null ? "" : nullToEmpty(mWorld.idOf(mReference));
        } else if (mGlobalScriptDesc != null) {
            return mGlobalScriptDesc.getId();
        }
        return "";
    }

    // OpenMW apps/openmw/mwscript/interpretercontext.cpp:145-151 @ f4bec41
    @Override
    public int getLocalShort(int index) {
        if (mLocals == null) {
            throw new RuntimeException("local variables not available in this context");
        }
        return mLocals.mShorts[index];
    }

    // OpenMW apps/openmw/mwscript/interpretercontext.cpp:153-159 @ f4bec41
    @Override
    public int getLocalLong(int index) {
        if (mLocals == null) {
            throw new RuntimeException("local variables not available in this context");
        }
        return mLocals.mLongs[index];
    }

    // OpenMW apps/openmw/mwscript/interpretercontext.cpp:161-167 @ f4bec41
    @Override
    public float getLocalFloat(int index) {
        if (mLocals == null) {
            throw new RuntimeException("local variables not available in this context");
        }
        return mLocals.mFloats[index];
    }

    // OpenMW apps/openmw/mwscript/interpretercontext.cpp:169-175 @ f4bec41
    @Override
    public void setLocalShort(int index, int value) {
        if (mLocals == null) {
            throw new RuntimeException("local variables not available in this context");
        }
        mLocals.mShorts[index] = (short) value;
    }

    // OpenMW apps/openmw/mwscript/interpretercontext.cpp:177-183 @ f4bec41
    @Override
    public void setLocalLong(int index, int value) {
        if (mLocals == null) {
            throw new RuntimeException("local variables not available in this context");
        }
        mLocals.mLongs[index] = value;
    }

    // OpenMW apps/openmw/mwscript/interpretercontext.cpp:185-191 @ f4bec41
    @Override
    public void setLocalFloat(int index, float value) {
        if (mLocals == null) {
            throw new RuntimeException("local variables not available in this context");
        }
        mLocals.mFloats[index] = value;
    }

    // OpenMW apps/openmw/mwscript/interpretercontext.cpp:193-199 @ f4bec41
    // The empty-buttons split lives in the WindowManager in C++; the callback gets both.
    @Override
    public void messageBox(String message, List<String> buttons) {
        if (mMessages != null) {
            mMessages.messageBox(message, buttons == null ? List.of() : buttons);
        }
    }

    // OpenMW apps/openmw/mwscript/interpretercontext.cpp:201 @ f4bec41 (empty body there)
    @Override
    public void report(String message) {
        if (mMessages != null) {
            mMessages.report(message);
        }
    }

    private Globals requireGlobals() {
        if (mGlobals == null) {
            throw new IllegalStateException("globals not available in this context");
        }
        return mGlobals;
    }

    // OpenMW apps/openmw/mwscript/interpretercontext.cpp:203-206 @ f4bec41
    @Override
    public int getGlobalShort(String name) {
        return requireGlobals().getInt(name);
    }

    // OpenMW apps/openmw/mwscript/interpretercontext.cpp:208-212 @ f4bec41
    // a global long is internally an int.
    @Override
    public int getGlobalLong(String name) {
        return requireGlobals().getInt(name);
    }

    // OpenMW apps/openmw/mwscript/interpretercontext.cpp:214-217 @ f4bec41
    @Override
    public float getGlobalFloat(String name) {
        return requireGlobals().getFloat(name);
    }

    // OpenMW apps/openmw/mwscript/interpretercontext.cpp:219-222 @ f4bec41
    @Override
    public void setGlobalShort(String name, int value) {
        requireGlobals().setInt(name, value);
    }

    // OpenMW apps/openmw/mwscript/interpretercontext.cpp:224-227 @ f4bec41
    @Override
    public void setGlobalLong(String name, int value) {
        requireGlobals().setInt(name, value);
    }

    // OpenMW apps/openmw/mwscript/interpretercontext.cpp:229-232 @ f4bec41
    @Override
    public void setGlobalFloat(String name, float value) {
        requireGlobals().setFloat(name, value);
    }

    // OpenMW apps/openmw/mwscript/interpretercontext.cpp:234-245 @ f4bec41
    @Override
    public List<String> getGlobals() {
        return requireGlobals().getGlobals();
    }

    // OpenMW apps/openmw/mwscript/interpretercontext.cpp:247-251 @ f4bec41
    @Override
    public char getGlobalType(String name) {
        return requireGlobals().getGlobalType(name);
    }

    // OpenMW apps/openmw/mwscript/interpretercontext.cpp:253-273 @ f4bec41 ("None" fallback at :272)
    @Override
    public String getActionBinding(String action) {
        String binding = mWorld == null ? null : mWorld.getActionBinding(action);
        return binding == null ? "None" : binding;
    }

    // OpenMW apps/openmw/mwscript/interpretercontext.cpp:275-286 @ f4bec41
    @Override
    public String getActorName() {
        Object ptr = getReferenceImp("", false, true);
        String name = mWorld == null ? null : mWorld.getActorName(ptr);
        return nullToEmpty(name);
    }

    // OpenMW apps/openmw/mwscript/interpretercontext.cpp:288-293 @ f4bec41
    @Override
    public String getNPCRace() {
        Object ptr = getReferenceImp("", false, true);
        String value = mWorld == null ? null : mWorld.getNPCRace(ptr);
        return nullToEmpty(value);
    }

    // OpenMW apps/openmw/mwscript/interpretercontext.cpp:295-300 @ f4bec41
    @Override
    public String getNPCClass() {
        Object ptr = getReferenceImp("", false, true);
        String value = mWorld == null ? null : mWorld.getNPCClass(ptr);
        return nullToEmpty(value);
    }

    // OpenMW apps/openmw/mwscript/interpretercontext.cpp:302-316 @ f4bec41 ("%" at :309)
    @Override
    public String getNPCFaction() {
        Object ptr = getReferenceImp("", false, true);
        String value = mWorld == null ? null : mWorld.getNPCFaction(ptr);
        return value == null ? "%" : value;
    }

    // OpenMW apps/openmw/mwscript/interpretercontext.cpp:318-341 @ f4bec41 ("%" at :326,338)
    @Override
    public String getNPCRank() {
        Object ptr = getReferenceImp("", false, true);
        String value = mWorld == null ? null : mWorld.getNPCRank(ptr);
        return value == null ? "%" : value;
    }

    // OpenMW apps/openmw/mwscript/interpretercontext.cpp:343-347 @ f4bec41
    @Override
    public String getPCName() {
        return mWorld == null ? "" : nullToEmpty(mWorld.getPCName());
    }

    // OpenMW apps/openmw/mwscript/interpretercontext.cpp:349-354 @ f4bec41
    @Override
    public String getPCRace() {
        return mWorld == null ? "" : nullToEmpty(mWorld.getPCRace());
    }

    // OpenMW apps/openmw/mwscript/interpretercontext.cpp:356-361 @ f4bec41
    @Override
    public String getPCClass() {
        return mWorld == null ? "" : nullToEmpty(mWorld.getPCClass());
    }

    // OpenMW apps/openmw/mwscript/interpretercontext.cpp:363-393 @ f4bec41 ("%" at :370)
    @Override
    public String getPCRank() {
        Object ptr = getReferenceImp("", false, true);
        String value = mWorld == null ? null : mWorld.getPCRank(ptr);
        return value == null ? "%" : value;
    }

    // OpenMW apps/openmw/mwscript/interpretercontext.cpp:395-426 @ f4bec41 ("%" at :402)
    @Override
    public String getPCNextRank() {
        Object ptr = getReferenceImp("", false, true);
        String value = mWorld == null ? null : mWorld.getPCNextRank(ptr);
        return value == null ? "%" : value;
    }

    // OpenMW apps/openmw/mwscript/interpretercontext.cpp:428-433 @ f4bec41
    @Override
    public int getPCBounty() {
        return mWorld == null ? 0 : mWorld.getPCBounty();
    }

    // OpenMW apps/openmw/mwscript/interpretercontext.cpp:435-438 @ f4bec41
    @Override
    public String getCurrentCellName() {
        return mWorld == null ? "" : nullToEmpty(mWorld.getCurrentCellName());
    }

    // OpenMW apps/openmw/mwscript/interpretercontext.cpp:440-459 @ f4bec41
    public void executeActivation(Object ptr, Object actor) {
        if (mActivation == null) {
            return;
        }
        Object target = mActivation.executeActivation(ptr, actor);
        if (target != null && target != ptr) {
            updatePtr(ptr, target);
        }
    }

    // OpenMW apps/openmw/mwscript/interpretercontext.cpp:461-466 @ f4bec41
    @Override
    public int getMemberShort(String id, String name, boolean global) {
        String[] idHolder = {id};
        Locals locals = getMemberLocals(global, idHolder);
        return locals.mShorts[findLocalVariableIndex(idHolder[0], name, 's')];
    }

    // OpenMW apps/openmw/mwscript/interpretercontext.cpp:468-473 @ f4bec41
    @Override
    public int getMemberLong(String id, String name, boolean global) {
        String[] idHolder = {id};
        Locals locals = getMemberLocals(global, idHolder);
        return locals.mLongs[findLocalVariableIndex(idHolder[0], name, 'l')];
    }

    // OpenMW apps/openmw/mwscript/interpretercontext.cpp:475-480 @ f4bec41
    @Override
    public float getMemberFloat(String id, String name, boolean global) {
        String[] idHolder = {id};
        Locals locals = getMemberLocals(global, idHolder);
        return locals.mFloats[findLocalVariableIndex(idHolder[0], name, 'f')];
    }

    // OpenMW apps/openmw/mwscript/interpretercontext.cpp:482-487 @ f4bec41
    @Override
    public void setMemberShort(String id, String name, int value, boolean global) {
        String[] idHolder = {id};
        Locals locals = getMemberLocals(global, idHolder);
        locals.mShorts[findLocalVariableIndex(idHolder[0], name, 's')] = (short) value;
    }

    // OpenMW apps/openmw/mwscript/interpretercontext.cpp:489-494 @ f4bec41
    @Override
    public void setMemberLong(String id, String name, int value, boolean global) {
        String[] idHolder = {id};
        Locals locals = getMemberLocals(global, idHolder);
        locals.mLongs[findLocalVariableIndex(idHolder[0], name, 'l')] = value;
    }

    // OpenMW apps/openmw/mwscript/interpretercontext.cpp:496-501 @ f4bec41
    @Override
    public void setMemberFloat(String id, String name, float value, boolean global) {
        String[] idHolder = {id};
        Locals locals = getMemberLocals(global, idHolder);
        locals.mFloats[findLocalVariableIndex(idHolder[0], name, 'f')] = value;
    }

    // OpenMW apps/openmw/mwscript/interpretercontext.cpp:503-506 @ f4bec41
    public Object getReference(boolean required) {
        return getReferenceImp("", true, required);
    }

    // OpenMW apps/openmw/mwscript/interpretercontext.cpp:508-516 @ f4bec41
    public void updatePtr(Object base, Object updated) {
        if (mReference != null && mReference == base) {
            mReference = updated;
            if (mWorld != null && mLocals == mWorld.memberLocals(base)) {
                mLocals = mWorld.memberLocals(updated);
            }
        }
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}
