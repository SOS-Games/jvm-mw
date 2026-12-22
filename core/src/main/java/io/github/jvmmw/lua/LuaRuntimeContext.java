package io.github.jvmmw.lua;

/**
 * Which script is running right now, shared between {@link LuaGameHost}
 * (which sets it around every dispatch) and the binding seams (which read
 * it to apply OpenMW's per-container rules, for example the player
 * mutability gates in player.cpp:294,388-392 @ f4bec41).
 *
 * <p>OpenMW carries this as the container/context of the running sandbox
 * (components/lua/context.hpp:20-26 @ f4bec41) plus the script's own object
 * for local/player scripts. The engine runs one thread, so one mutable
 * holder set around each call is enough. {@link #KIND_NONE} means no Lua
 * script is currently executing (Java-side calls only).</p>
 */
public final class LuaRuntimeContext {

    /** Script container kinds (components/esm/luascripts.hpp:21-29 @ f4bec41). */
    public enum Kind {
        LOAD, GLOBAL, MENU, LOCAL, PLAYER
    }

    private Kind kind;
    private String scriptName;
    private String selfKey;
    private long selfHandle;

    public Kind kind() {
        return kind;
    }

    /** Engine script name (container-prefixed path), or null outside dispatch. */
    public String scriptName() {
        return scriptName;
    }

    /** Stable object key of the running local/player script's object, or null. */
    public String selfKey() {
        return selfKey;
    }

    /** Handle of the running local/player script's object; 0 outside local/player dispatch. */
    public long selfHandle() {
        return selfHandle;
    }

    public boolean inGlobal() {
        return kind == Kind.GLOBAL;
    }

    public boolean inLoad() {
        return kind == Kind.LOAD;
    }

    public boolean inMenu() {
        return kind == Kind.MENU;
    }

    public boolean inLocal() {
        return kind == Kind.LOCAL;
    }

    public boolean inPlayer() {
        return kind == Kind.PLAYER;
    }

    void set(Kind kind, String scriptName, String selfKey, long selfHandle) {
        this.kind = kind;
        this.scriptName = scriptName;
        this.selfKey = selfKey;
        this.selfHandle = selfHandle;
    }

    void clear() {
        this.kind = null;
        this.scriptName = null;
        this.selfKey = null;
        this.selfHandle = 0;
    }
}
