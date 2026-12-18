/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.esm;

/**
 * A RefNum value ({@code ESM::FormId}: an index plus a content-file
 * number), the identity OpenMW stamps on a placed or generated ref.
 * The unset default is index 0 with content file -1; generated refnums
 * keep a negative content file and count the index upward.
 */
public final class ItemRefNum implements Comparable<ItemRefNum> {
    /** The unset value: index 0, content file -1 (formid.hpp:15-16 @ f4bec41). */
    public static final ItemRefNum UNSET = new ItemRefNum(0, -1);

    /** Unsigned 32-bit index bits held in a signed int (mIndex). */
    public final int index;
    /** Content-file index, or negative for a generated refnum (mContentFile). */
    public final int contentFile;

    public ItemRefNum(int index, int contentFile) {
        this.index = index;
        this.contentFile = contentFile;
    }

    // OpenMW formid.hpp:18 @ f4bec41
    public boolean hasContentFile() {
        return contentFile >= 0;
    }

    // OpenMW formid.hpp:19 @ f4bec41
    public boolean isSet() {
        return index != 0 || contentFile != -1;
    }

    // OpenMW formid.hpp:22 @ f4bec41
    public boolean isZeroOrUnset() {
        return index == 0 && (contentFile == 0 || contentFile == -1);
    }

    // OpenMW formid.cpp:33-40 @ f4bec41
    public int toUint32() {
        if (isSet() && !hasContentFile()) {
            throw new IllegalStateException("Generated FormId can not be converted to 32bit format");
        }
        if (contentFile > 0xfe) {
            throw new IllegalStateException("FormId with mContentFile > 0xFE can not be converted to 32bit format");
        }
        return (index & 0xffffff) | ((hasContentFile() ? contentFile : 0xff) << 24);
    }

    // OpenMW formid.hpp:26 @ f4bec41
    public static ItemRefNum fromUint32(int v) {
        return new ItemRefNum(v & 0xffffff, v >>> 24);
    }

    // OpenMW formid.hpp:29-32 @ f4bec41 (operator==)
    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof ItemRefNum that)) {
            return false;
        }
        return index == that.index && contentFile == that.contentFile;
    }

    @Override
    public int hashCode() {
        return 31 * index + contentFile;
    }

    // OpenMW formid.hpp:34-37 @ f4bec41 (operator<: tie of index, then content file)
    @Override
    public int compareTo(ItemRefNum other) {
        int byIndex = Integer.compareUnsigned(index, other.index);
        return byIndex != 0 ? byIndex : Integer.compare(contentFile, other.contentFile);
    }

    /**
     * The mutable last-assigned counter behind generated refnums
     * ({@code lastAssignedRefNum} in cellref.cpp:43-67, held by the
     * PtrRegistry as {@code mLastGenerated} in ptrregistry.hpp:73
     * @ f4bec41). A fresh generator sits at the unset value, so the
     * first generated refnum is index 1 with content file -1.
     */
    public static final class Generator {
        private int index;
        private int contentFile;

        public Generator() {
            this(UNSET);
        }

        public Generator(ItemRefNum initial) {
            index = initial.index;
            contentFile = initial.contentFile;
        }

        public ItemRefNum lastAssigned() {
            return new ItemRefNum(index, contentFile);
        }

        // OpenMW cellref.cpp:43-67 @ f4bec41 (getOrAssignRefNum body,
        // counter part; the debug assert on a negative content file
        // has no Java surface and the increment runs regardless).
        public ItemRefNum getOrAssign(ItemRefNum current) {
            if (current.isSet()) {
                return current;
            }
            // Generated RefNums have negative mContentFile.
            index++;
            if (index == 0) { // mIndex overflow, so mContentFile should be changed
                if (contentFile > Integer.MIN_VALUE) {
                    contentFile--;
                }
                // else: OpenMW logs a counter-overflow error; no Java surface.
            }
            return new ItemRefNum(index, contentFile);
        }
    }
}
