package io.github.jvmmw.save;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.stream.Stream;

/**
 * Character/slot storage over {@code <savesRoot>/<CharacterDir>/
 * <Description>.jvmsave}, mirroring {@code CharacterManager} +
 * {@code Character} ({@code mwstate/charactermanager.cpp},
 * {@code mwstate/character.cpp} @ f4bec41) with the v1 format
 * deviations disclosed on {@link SaveFormat}. Slot scan reads
 * headers only and skips corrupt/wrong-version files silently
 * (upstream try/catch per file, {@code character.cpp:109-117});
 * skipped files are listed in {@link #scanWarnings()} instead of
 * logged. Slots sort ascending by file timestamp; iteration
 * newest-first mirrors the reverse iterators
 * ({@code character.cpp:182-190}). Writes serialize fully in
 * memory, then temp-file + atomic move over the target (upstream
 * {@code statemanagerimp.cpp:272-340} @ f4bec41); on failure the
 * old file stays and no slot entry appears.
 *
 * <p>The {@code game} key is the boot set's first game file
 * ({@link SaveFormat#getFirstGameFile}); a scanned header whose
 * first game file differs is skipped as another game's save
 * ({@code character.cpp:58-59}). Empty {@code game} disables the
 * filter (v1 files written before a content list exists). The
 * character hook receives the character directory name on every
 * successful save/load and {@code ""} when the current character
 * clears; the integrator maps it to {@code Saves/character}.
 */
public final class SaveStore {
    /** One save slot: path, parsed header, file timestamp. */
    public static final class Slot implements QuickSavePicker.SlotRef {
        private final Path path;
        private final SaveFormat.Header header;
        private final long timestampMillis;

        public Slot(Path path, SaveFormat.Header header, long timestampMillis) {
            this.path = Objects.requireNonNull(path, "path");
            this.header = Objects.requireNonNull(header, "header");
            this.timestampMillis = timestampMillis;
        }

        public Path path() {
            return path;
        }

        public SaveFormat.Header header() {
            return header;
        }

        public long timestampMillis() {
            return timestampMillis;
        }

        // OpenMW character.hpp:11-16 @ f4bec41 (Slot profile).
        @Override
        public String description() {
            return header.description();
        }
    }

    /** One character directory and its slots (ascending by stamp). */
    public static final class Character {
        private final String directoryName;
        private final Path path;
        private final List<Slot> slots;

        public Character(String directoryName, Path path, List<Slot> slots) {
            this.directoryName = Objects.requireNonNull(directoryName, "directoryName");
            this.path = Objects.requireNonNull(path, "path");
            this.slots = new ArrayList<>(slots);
        }

        public String directoryName() {
            return directoryName;
        }

        public Path path() {
            return path;
        }

        /** Slots ascending by timestamp (storage order). */
        public List<Slot> slots() {
            return List.copyOf(slots);
        }

        /** Slots newest-first (reverse storage order). */
        public List<Slot> slotsNewestFirst() {
            List<Slot> reversed = new ArrayList<>(slots);
            java.util.Collections.reverse(reversed);
            return List.copyOf(reversed);
        }


        public boolean isEmpty() {
            return slots.isEmpty();
        }

        // OpenMW character.cpp:192-204 @ f4bec41: max by
        // (playerLevel, timestamp); empty throws logic_error.
        public SaveFormat.Header getSignature() {
            if (slots.isEmpty()) {
                throw new IllegalStateException("character signature not available");
            }
            Slot best = slots.get(0);
            for (Slot slot : slots) {
                int byLevel = Integer.compare(slot.header().playerLevel(), best.header().playerLevel());
                if (byLevel > 0 || (byLevel == 0 && slot.timestampMillis() > best.timestampMillis())) {
                    best = slot;
                }
            }
            return best.header();
        }
    }

    // OpenMW character.cpp:16-19 @ f4bec41 (operator< for Slot).
    public static int compareSlots(Slot left, Slot right) {
        return Long.compare(left.timestampMillis(), right.timestampMillis());
    }

    // OpenMW character.cpp:21-30 @ f4bec41 (operator< for Character):
    // both empty by path; empty sorts last; else newest compared
    // reversed (newer newest-first sorts first).
    public static int compareCharacters(Character left, Character right) {
        if (left.slots.isEmpty() && right.slots.isEmpty()) {
            return left.path.toString().compareTo(right.path.toString());
        } else if (left.slots.isEmpty()) {
            return 1;
        } else if (right.slots.isEmpty()) {
            return -1;
        }
        Slot leftNewest = left.slots.get(left.slots.size() - 1);
        Slot rightNewest = right.slots.get(right.slots.size() - 1);
        return compareSlots(rightNewest, leftNewest);
    }

    private final Path savesRoot;
    private final String game;
    private final Consumer<String> characterHook;
    private final List<Character> characters = new ArrayList<>();
    private final List<String> scanWarnings = new ArrayList<>();
    private Character current;
    private Path lastSavegame;
    private boolean writesDisabled;

    /**
     * Opens the store and scans (upstream
     * {@code charactermanager.cpp:10-33} @ f4bec41; the root is
     * created when missing). {@code characterHook} may be null.
     */
    public SaveStore(Path savesRoot, String game, Consumer<String> characterHook) throws IOException {
        this.savesRoot = Objects.requireNonNull(savesRoot, "savesRoot");
        this.game = game == null ? "" : game;
        this.characterHook = characterHook;
        rescan();
    }

    public Path savesRoot() {
        return savesRoot;
    }

    /**
     * Read-only mode: when true, every save-writing operation
     * (createCharacter, createSlot, updateSlot, deleteSlot, and the
     * save/quickSave conveniences built on them) refuses with an
     * IOException before touching the filesystem. Scans and loads
     * are unaffected.
     */
    public void setWritesDisabled(boolean disabled) {
        writesDisabled = disabled;
    }

    /** Whether save writing is currently refused (read-only mode). */
    public boolean isWritesDisabled() {
        return writesDisabled;
    }

    private void checkWritesEnabled() throws IOException {
        if (writesDisabled) {
            throw new IOException("Save writing is disabled (read-only mode)");
        }
    }

    /** Boot first-game-file key used by the scan filter. */
    public String game() {
        return game;
    }

    /** Characters in upstream sorted order (ascending operator<). */
    public List<Character> characters() {
        return List.copyOf(characters);
    }

    /** Per-file scan skip notes (upstream Warning log mirror). */
    public List<String> scanWarnings() {
        return List.copyOf(scanWarnings);
    }

    public Character currentCharacter() {
        return current;
    }

    // OpenMW statemanagerimp.cpp:706-715 @ f4bec41 (quickLoad): the
    // current character's newest slot overall (begin() = rbegin,
    // character.cpp:182-185), or null with no current character or
    // zero slots. Description-blind, unlike the quicksave pool.
    public Slot pickQuickLoadSlot() {
        Character character = current;
        if (character == null || character.isEmpty()) {
            return null;
        }
        return character.slotsNewestFirst().get(0);
    }

    /** Last successfully saved/loaded slot path, or null. */
    public Path lastSavegame() {
        return lastSavegame;
    }

    public Character findByDirectoryName(String directoryName) {
        for (Character character : characters) {
            if (character.directoryName().equals(directoryName)) {
                return character;
            }
        }
        return null;
    }

    // OpenMW charactermanager.cpp:100-110 @ f4bec41
    // (setCurrentCharacter; null clears). Unknown handle throws.
    public void setCurrentCharacter(Character character) {
        if (character == null) {
            current = null;
            fireCharacterHook("");
            return;
        }
        current = findCharacter(character);
    }

    // OpenMW charactermanager.cpp:87-98 @ f4bec41 (identity search).
    private Character findCharacter(Character character) {
        for (Character candidate : characters) {
            if (candidate == character) {
                return candidate;
            }
        }
        throw new IllegalStateException("invalid character");
    }

    /** Rebuilds the in-memory index from disk (ctor path). */
    public void rescan() throws IOException {
        characters.clear();
        scanWarnings.clear();
        current = null;
        if (!Files.isDirectory(savesRoot)) {
            Files.createDirectories(savesRoot);
            return;
        }
        List<Path> dirs = new ArrayList<>();
        try (Stream<Path> stream = Files.list(savesRoot)) {
            stream.filter(Files::isDirectory).forEach(dirs::add);
        }
        for (Path dir : dirs) {
            Character character = scanCharacter(dir);
            if (!character.isEmpty()) {
                characters.add(character);
            }
        }
        characters.sort(SaveStore::compareCharacters);
    }

    // OpenMW character.cpp:98-122 @ f4bec41 (directory scan + sort)
    // and :42-62 (header check + game filter; timestamp = mtime).
    private Character scanCharacter(Path dir) throws IOException {
        List<Slot> slots = new ArrayList<>();
        List<Path> files = new ArrayList<>();
        try (Stream<Path> stream = Files.list(dir)) {
            stream.filter(Files::isRegularFile)
                    .filter(p -> hasSaveExtension(p.getFileName().toString()))
                    .forEach(files::add);
        }
        for (Path file : files) {
            try {
                SaveFormat.Header header;
                try (InputStream in = Files.newInputStream(file)) {
                    header = SaveFormat.readHeader(in);
                }
                if (!game.isEmpty()
                        && !SaveFormat.getFirstGameFile(header.contentFiles()).equalsIgnoreCase(game)) {
                    continue;
                }
                long stamp = Files.getLastModifiedTime(file).toMillis();
                slots.add(new Slot(file, header, stamp));
            } catch (Exception e) {
                scanWarnings.add("Failed to add slot for game \"" + game + "\" save " + file
                        + ": " + e.getMessage());
            }
        }
        slots.sort(SaveStore::compareSlots);
        String name = dir.getFileName() == null ? "" : dir.getFileName().toString();
        return new Character(name, dir, slots);
    }

    private static boolean hasSaveExtension(String fileName) {
        return fileName.length() >= SaveFormat.EXTENSION.length()
                && fileName.regionMatches(true, fileName.length() - SaveFormat.EXTENSION.length(),
                        SaveFormat.EXTENSION, 0, SaveFormat.EXTENSION.length());
    }

    // OpenMW charactermanager.cpp:57-85 @ f4bec41: sanitized unique
    // directory name; constructed character creates the directory
    // (character.cpp:101-104) and lands at the front of the list.
    public Character createCharacter(String playerName) throws IOException {
        checkWritesEnabled();
        String sanitized = SaveFormat.sanitizeFileName(playerName);
        Path path = savesRoot.resolve(sanitized);
        int i = 0;
        while (Files.exists(path)) {
            path = savesRoot.resolve(sanitized + " - " + (++i));
        }
        Files.createDirectories(path);
        String name = path.getFileName().toString();
        Character character = new Character(name, path, List.of());
        characters.add(0, character);
        return character;
    }

    // OpenMW character.cpp:139-144 @ f4bec41 (createSlot): unique
    // sanitized file name (character.cpp:64-96), push_back. Bytes
    // serialize before any registration, so failure leaves no slot.
    public Slot createSlot(Character character, SaveSnapshot snapshot) throws IOException {
        checkWritesEnabled();
        Character owner = findCharacter(character);
        byte[] bytes = SaveFormat.serialize(snapshot);
        Files.createDirectories(owner.path);
        String fileName = SaveFormat.uniqueSlotFileName(
                SaveFormat.sanitizeFileName(snapshot.header().description()),
                name -> Files.exists(owner.path.resolve(name)));
        Path target = owner.path.resolve(fileName);
        writeAtomically(target, bytes);
        Slot slot = new Slot(target, snapshot.header(),
                Files.getLastModifiedTime(target).toMillis());
        owner.slots.add(slot);
        stampSave(slot);
        return slot;
    }

    /** Creates a slot under the current character (see save). */
    public Slot createSlot(SaveSnapshot snapshot) throws IOException {
        if (current == null) {
            throw new IllegalStateException("no current character");
        }
        return createSlot(current, snapshot);
    }

    // OpenMW character.cpp:161-180 @ f4bec41 (updateSlot): same
    // path, erase + push_back (move-to-back). Deviation: the
    // in-memory entry moves only after the file write succeeds
    // (upstream mutates first; its failure cleanup covers only a
    // missing file). Unknown slot throws "slot not found".
    public Slot updateSlot(Slot slot, SaveSnapshot snapshot) throws IOException {
        checkWritesEnabled();
        Character owner = ownerOf(slot);
        int index = owner.slots.indexOf(slot);
        if (index < 0) {
            throw new IllegalStateException("slot not found");
        }
        byte[] bytes = SaveFormat.serialize(snapshot);
        writeAtomically(slot.path(), bytes);
        Slot updated = new Slot(slot.path(), snapshot.header(),
                Files.getLastModifiedTime(slot.path()).toMillis());
        owner.slots.remove(index);
        owner.slots.add(updated);
        stampSave(updated);
        return updated;
    }

    // OpenMW charactermanager.cpp:40-55 @ f4bec41 (deleteSlot at
    // manager level): remove file + entry; last slot collapses the
    // character (empty-dir cleanup, current clears, hook fires).
    public void deleteSlot(Character character, Slot slot) throws IOException {
        checkWritesEnabled();
        Character owner = findCharacter(character);
        int index = owner.slots.indexOf(slot);
        if (index < 0) {
            throw new IllegalStateException("slot not found");
        }
        Files.deleteIfExists(slot.path());
        owner.slots.remove(index);
        if (owner.slots.isEmpty()) {
            cleanupCharacter(owner);
            if (current == owner) {
                current = null;
                fireCharacterHook("");
            }
            characters.remove(owner);
        }
    }

    /** Deletes a slot, locating its character by identity. */
    public void deleteSlot(Slot slot) throws IOException {
        deleteSlot(ownerOf(slot), slot);
    }

    // OpenMW character.cpp:124-137 @ f4bec41 (cleanup): remove the
    // directory only when still present and re-checked empty.
    private static void cleanupCharacter(Character character) throws IOException {
        if (Files.isDirectory(character.path)) {
            try (Stream<Path> stream = Files.list(character.path)) {
                if (stream.findAny().isEmpty()) {
                    Files.delete(character.path);
                }
            }
        }
    }

    // OpenMW statemanagerimp.cpp:223-230,262-265 @ f4bec41 (saveGame
    // character creation + createSlot) without GUI/screenshot/world
    // writers Java lacks. Quick-save gate stays with the integrator.
    public Slot save(SaveSnapshot snapshot) throws IOException {
        if (current == null) {
            Character created = createCharacter(snapshot.header().playerName());
            current = created;
        }
        return createSlot(current, snapshot);
    }

    /**
     * Picks the quicksave target over the current character
     * (upstream {@code statemanagerimp.cpp:382-396} @ f4bec41):
     * null return means create new. No current character picks null.
     */
    public Slot pickQuickSaveSlot(String saveName, int maxSaves) {
        QuickSavePicker picker = new QuickSavePicker(saveName, maxSaves);
        if (current != null) {
            for (Slot slot : current.slots) {
                picker.visitSave(slot);
            }
        }
        return (Slot) picker.getNextQuickSaveSlot();
    }

    /** Quick-save convenience: recycle picked slot or create new. */
    public Slot quickSave(String saveName, int maxSaves, SaveSnapshot snapshot) throws IOException {
        Slot picked = pickQuickSaveSlot(saveName, maxSaves);
        return picked == null ? save(snapshot) : updateSlot(picked, snapshot);
    }

    /**
     * Parses a slot fully into a detached snapshot (deviation from
     * upstream cleanup-then-stream load: nothing is applied here,
     * so failure leaves the running world intact). On success the
     * last-savegame + character stamps mirror
     * {@code statemanagerimp.cpp:342-343} @ f4bec41.
     */
    public SaveSnapshot load(Slot slot) throws IOException {
        try (InputStream in = Files.newInputStream(slot.path())) {
            SaveSnapshot snapshot = SaveFormat.readSnapshot(in);
            stampSave(slot);
            return snapshot;
        }
    }

    /** Parses a save file by path; stamps track its directory. */
    public SaveSnapshot load(Path path) throws IOException {
        try (InputStream in = Files.newInputStream(path)) {
            SaveSnapshot snapshot = SaveFormat.readSnapshot(in);
            lastSavegame = path;
            Path parent = path.getParent();
            if (parent != null && parent.getFileName() != null) {
                fireCharacterHook(parent.getFileName().toString());
            }
            return snapshot;
        }
    }

    private Character ownerOf(Slot slot) {
        for (Character character : characters) {
            if (character.slots.contains(slot)) {
                return character;
            }
        }
        throw new IllegalStateException("slot not found");
    }

    // OpenMW statemanagerimp.cpp:342-343 @ f4bec41: Saves/character
    // (parent directory file name) + mLastSavegame on save/load.
    private void stampSave(Slot slot) {
        lastSavegame = slot.path();
        if (slot.path().getParent() != null && slot.path().getFileName() != null) {
            Path parent = slot.path().getParent();
            if (parent.getFileName() != null) {
                fireCharacterHook(parent.getFileName().toString());
            }
        }
    }

    private void fireCharacterHook(String directoryName) {
        if (characterHook != null) {
            characterHook.accept(directoryName);
        }
    }

    // Temp file in the target directory + atomic move; the temp
    // file is removed on any failure so no partial slot remains.
    private static void writeAtomically(Path target, byte[] bytes) throws IOException {
        Path dir = target.getParent();
        if (dir == null) {
            dir = Path.of(".");
        }
        Path temp = Files.createTempFile(dir, ".jvmsave-", ".part");
        try {
            Files.write(temp, bytes);
            try {
                Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE,
                        StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temp);
        }
    }
}
