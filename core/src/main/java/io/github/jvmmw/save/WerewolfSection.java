package io.github.jvmmw.save;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;

/**
 * v14 tail: player werewolf state (npcstats.cpp:436-506 WOLF/WKIL
 * @ f4bec41, plus the Player::saveStats snapshots from
 * mwworld/player.cpp:67-75): the flag, the kill count, and the
 * 8 attribute and 27 skill modified values snapped at
 * transformation time. The live pools already ride the main body;
 * while transformed they hold werewolf values, exactly as upstream
 * stores the swapped pools. Pre-v14 saves read the defaults.
 */
public final class WerewolfSection {

    /** Saved werewolf state; arrays are fixed at 8 and 27 on read. */
    public record Tail(boolean werewolf, int kills, float[] savedAttributes, float[] savedSkills) {
        public static Tail defaults() {
            return new Tail(false, 0, new float[8], new float[27]);
        }

        // Array components compare by value so snapshot equality
        // holds across a round trip.
        @Override
        public boolean equals(Object other) {
            if (this == other) {
                return true;
            }
            if (!(other instanceof Tail tail)) {
                return false;
            }
            return werewolf == tail.werewolf && kills == tail.kills
                && java.util.Arrays.equals(savedAttributes, tail.savedAttributes)
                && java.util.Arrays.equals(savedSkills, tail.savedSkills);
        }

        @Override
        public int hashCode() {
            int result = Boolean.hashCode(werewolf);
            result = 31 * result + kills;
            result = 31 * result + java.util.Arrays.hashCode(savedAttributes);
            result = 31 * result + java.util.Arrays.hashCode(savedSkills);
            return result;
        }
    }

    private WerewolfSection() {
    }

    static void write(DataOutput out, Tail tail) throws IOException {
        Tail value = tail == null ? Tail.defaults() : tail;
        out.writeBoolean(value.werewolf());
        out.writeInt(value.kills());
        writeFloats(out, value.savedAttributes(), 8);
        writeFloats(out, value.savedSkills(), 27);
    }

    static Tail read(DataInput in) throws IOException {
        boolean werewolf = in.readBoolean();
        int kills = in.readInt();
        float[] savedAttributes = readFloats(in, 8);
        float[] savedSkills = readFloats(in, 27);
        return new Tail(werewolf, kills, savedAttributes, savedSkills);
    }

    private static void writeFloats(DataOutput out, float[] values, int count) throws IOException {
        for (int i = 0; i < count; i++) {
            out.writeFloat(values != null && i < values.length ? values[i] : 0f);
        }
    }

    private static float[] readFloats(DataInput in, int count) throws IOException {
        float[] out = new float[count];
        for (int i = 0; i < count; i++) {
            out[i] = in.readFloat();
        }
        return out;
    }
}
