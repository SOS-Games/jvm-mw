package io.github.jvmmw.save;

import io.github.jvmmw.esm.ContainerStore;
import io.github.jvmmw.esm.EsmObject;
import io.github.jvmmw.esm.InventoryStateCodec;
import io.github.jvmmw.esm.ItemRefNum;
import io.github.jvmmw.esm.ItemUnit;
import io.github.jvmmw.esm.JournalEntry;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * SaveFormat + SaveStore headless tests with hand-computed values
 * from the OpenMW code (arithmetic shown per case). Store scan,
 * signature, collapse, and atomic-write cases live here because
 * this chunk's listed save test file is SaveFormatTest.
 */
class SaveFormatTest {
    @TempDir
    Path tempDir;

    private static SaveFormat.Header header(String description, int level) {
        return SaveFormat.Header.builder()
                .description(description)
                .playerName("Test Hero")
                .playerLevel(level)
                .playerClassName("Adventurer")
                .playerRaceId("dark elf")
                .playerBirthsignId("the steed")
                .playerFemale(true)
                .playerHeadId("b_head_1")
                .playerHairId("b_hair_1")
                .playerCellName("Balmora")
                .currentDay(7)
                .currentHealth(63.5f)
                .maximumHealth(100f)
                .timePlayedSeconds(3661.0)
                .contentFiles(List.of("Morrowind.esm", "Tribunal.esm"))
                .build();
    }

    private static SaveSnapshot fullSnapshot() {
        return SaveSnapshot.builder(header("Trip to Balmora", 12))
                .levelProgress(4)
                .skillIncreasesForAttribute(List.of(1, 2, 0, 0, 0, 3, 0, 0))
                .skillIncreasesForSpecialization(List.of(5, 0, 2))
                .attributes(List.of(new SaveSnapshot.AttributePool(50f, 10f, 5f),
                        new SaveSnapshot.AttributePool(40f, 0f, 0f)))
                .skills(List.of(new SaveSnapshot.SkillPool(45f, 0f, 2f, 0.25f)))
                .vitals(new SaveSnapshot.Vitals(63.5f, 44f, 120f, 100f, 50f, 150f, 0f, 5f, 0f))
                .lootIds(List.of("iron_sword", "gold_001", "gold_001"))
                .wornBySlot(Map.of(2, "iron_sword", 0, "shirt"))
                .spells(List.of("flare", "heal"))
                .selectedSpell("heal")
                .usedPowers(Map.of("weekly_power", 123.5))
                .journalEntries(List.of(new JournalEntry("main_quest", 30,
                        "Text with émoji 🐍 and\nnewline", "info_1", 7, 2, 100)))
                .journalStages(Map.of("main_quest", 30))
                .scriptGlobals(Map.of("global_var", 2.5f))
                .actorDispositions(Map.of("npc_a", 55))
                .feet(100f, 200f, -50f)
                .yaw(1.5f)
                .pitch(-0.25f)
                .thirdPerson(true)
                .cameraDistance(180f)
                .cell(SaveSnapshot.CellDescriptor.interior("Balmora"))
                .quickKeys(List.of(new SaveSnapshot.QuickKey(1, "heal")))
                .inventory(new InventoryStateCodec.InventoryData(List.of(
                        new InventoryStateCodec.ItemRecord("iron_sword", 1, 17, 0f, -0.5f,
                                12.5f, "", "npc1", "fighters", 2, "rentvar",
                                new ItemRefNum(9, 2)),
                        new InventoryStateCodec.ItemRecord("misc_soulgem", 1, -1, 0f, 0f,
                                -1f, "scamp", "", "", -2, "", ItemRefNum.UNSET)), 0))
                .wornByInventoryIndex(Map.of(5, 0))
                .build();
    }

    // OpenMW character.cpp:71-79 @ f4bec41: keep [0-9A-Za-z], else
    // '_' per code point.
    // "Ab 1!é€": A->A, b->b, ' '->_, 1->1, !->_, é U+00E9->_, € U+20AC->_
    // = "Ab_1___" (7 code points in, 7 chars out).
    // "a🐍b": snake U+1F40D is ONE code point -> "a_b" (not a__b).
    @Test
    void sanitizeKeepsAlnumElseUnderscorePerCodePoint() {
        assertEquals("Ab_1___", SaveFormat.sanitizeFileName("Ab 1!é€"));
        assertEquals("a_b", SaveFormat.sanitizeFileName("a🐍b"));
        assertEquals("", SaveFormat.sanitizeFileName(""));
        assertEquals("", SaveFormat.sanitizeFileName(null));
        assertEquals("ABCxyz09", SaveFormat.sanitizeFileName("ABCxyz09"));
    }

    // OpenMW character.cpp:84-90 @ f4bec41: base, then " - 1", " - 2".
    @Test
    void uniqueNameSuffixesUntilFree() {
        assertEquals("Foo.jvmsave", SaveFormat.uniqueSlotFileName("Foo", name -> false));
        Set<String> taken = Set.of("Foo.jvmsave", "Foo - 1.jvmsave");
        assertEquals("Foo - 2.jvmsave", SaveFormat.uniqueSlotFileName("Foo", taken::contains));
    }

    // OpenMW character.cpp:32-40 @ f4bec41 (ciEndsWith .esm/.omwgame).
    @Test
    void firstGameFilePicksEsmOrOmwgame() {
        assertEquals("Morrowind.ESM",
                SaveFormat.getFirstGameFile(List.of("a.omwscripts", "Morrowind.ESM")));
        assertEquals("x.omwgame", SaveFormat.getFirstGameFile(List.of("x.omwgame")));
        assertEquals("", SaveFormat.getFirstGameFile(List.of("x.esp", "y.omwaddon")));
        assertEquals("", SaveFormat.getFirstGameFile(List.of()));
    }

    // OpenMW savedgame.cpp:73-88 @ f4bec41 (ciEqual membership).
    @Test
    void missingContentFilesCaseInsensitive() {
        List<String> missing = SaveFormat.getMissingContentFiles(
                List.of("Morrowind.esm", "Foo.ESP", "bar.omwaddon"),
                List.of("morrowind.ESM", "BAR.OMWADDON"));
        assertEquals(List.of("Foo.ESP"), missing);
        assertEquals(List.of(), SaveFormat.getMissingContentFiles(List.of(), List.of("x")));
    }

    // OpenMW savegamedialog.cpp:395-414 @ f4bec41 with en templates
    // "{hours} h ", "{minutes} min ", "{seconds} s " (trailing space).
    // 3661 s: 3661/3600 = 1 h; (3661/60)%60 = 61%60 = 1 min; 3661%60 = 1 s.
    // 7322 s: 7322/3600 = 2 h; (7322/60)%60 = 122%60 = 2 min; 7322%60 = 2 s.
    // 59 s: 0 h, (59/60)%60 = 0 min, 59 s. 60 s: 0 h, 1 min, 0 s.
    @Test
    void formatTimePlayedMatchesUpstreamArithmetic() {
        assertEquals("0 s ", SaveFormat.formatTimePlayed(0));
        assertEquals("0 s ", SaveFormat.formatTimePlayed(-5));
        assertEquals("59 s ", SaveFormat.formatTimePlayed(59));
        assertEquals("1 min ", SaveFormat.formatTimePlayed(60));
        assertEquals("1 h ", SaveFormat.formatTimePlayed(3600));
        assertEquals("1 h 1 min 1 s ", SaveFormat.formatTimePlayed(3661));
        assertEquals("2 h 2 min 2 s ", SaveFormat.formatTimePlayed(7322));
        // Cast truncates toward zero first: 59.9 -> 59 s.
        assertEquals("59 s ", SaveFormat.formatTimePlayed(59.9));
    }

    // Round-trip: header equality is exact; body spot-checked field
    // by field because JournalEntry (existing type) has no equals.
    @Test
    void snapshotRoundTripPreservesHeaderAndBody() throws IOException {
        SaveSnapshot original = fullSnapshot();
        SaveSnapshot restored = SaveFormat.deserialize(SaveFormat.serialize(original));
        assertEquals(original.header(), restored.header());
        assertEquals(4, restored.levelProgress());
        assertEquals(List.of(1, 2, 0, 0, 0, 3, 0, 0), restored.skillIncreasesForAttribute());
        assertEquals(List.of(5, 0, 2), restored.skillIncreasesForSpecialization());
        assertEquals(original.attributes(), restored.attributes());
        assertEquals(original.skills(), restored.skills());
        assertEquals(original.vitals(), restored.vitals());
        assertEquals(List.of("iron_sword", "gold_001", "gold_001"), restored.lootIds());
        assertEquals(Map.of(2, "iron_sword", 0, "shirt"), restored.wornBySlot());
        assertEquals(List.of("flare", "heal"), restored.spells());
        assertEquals("heal", restored.selectedSpell());
        assertEquals(Map.of("weekly_power", 123.5), restored.usedPowers());
        assertEquals(1, restored.journalEntries().size());
        JournalEntry entry = restored.journalEntries().get(0);
        assertEquals("main_quest", entry.questId);
        assertEquals(30, entry.stage);
        assertEquals("Text with émoji 🐍 and\nnewline", entry.text);
        assertEquals("info_1", entry.infoId);
        assertEquals(7, entry.dayOfMonth);
        assertEquals(2, entry.month);
        assertEquals(100, entry.day);
        assertEquals(Map.of("main_quest", 30), restored.journalStages());
        assertEquals(Map.of("global_var", 2.5f), restored.scriptGlobals());
        assertEquals(Map.of("npc_a", 55), restored.actorDispositions());
        assertEquals(100f, restored.feetX());
        assertEquals(200f, restored.feetY());
        assertEquals(-50f, restored.feetZ());
        assertEquals(1.5f, restored.yaw());
        assertEquals(-0.25f, restored.pitch());
        assertTrue(restored.thirdPerson());
        assertEquals(180f, restored.cameraDistance());
        assertEquals(SaveSnapshot.CellDescriptor.interior("Balmora"), restored.cell());
        assertEquals(List.of(new SaveSnapshot.QuickKey(1, "heal")), restored.quickKeys());
        assertEquals(original.inventory(), restored.inventory());
        assertEquals(Map.of(5, 0), restored.wornByInventoryIndex());
        // PlayerIdentity header fields ride the header block.
        assertEquals("dark elf", restored.header().playerRaceId());
        assertEquals("the steed", restored.header().playerBirthsignId());
        assertTrue(restored.header().playerFemale());
        assertEquals("b_head_1", restored.header().playerHeadId());
        assertEquals("b_hair_1", restored.header().playerHairId());
        // Header-only parse ignores the body entirely.
        assertEquals(original.header(), SaveFormat.parseHeader(SaveFormat.serialize(original)));
    }

    // Empty-body snapshot round-trips with record equality (no
    // JournalEntry elements to break equals).
    @Test
    void headerOnlySnapshotRoundTripsIdentical() throws IOException {
        SaveSnapshot original = SaveSnapshot.headerOnly(header("QuickSave", 3));
        assertEquals(original, SaveFormat.deserialize(SaveFormat.serialize(original)));
        assertTrue(SaveFormat.deserialize(SaveFormat.serialize(original)).quickKeys().isEmpty());
    }

    // Per-unit store body: a damaged worn entry (chargeInt 3, not
    // the -1 full sentinel) and a filled soul gem survive the save
    // bytes and reload through InventoryStateCodec.readState
    // (containerstore.cpp:1065-1125 @ f4bec41) with the worn slot
    // still naming the damaged unit, not its pristine stack-mate.
    @Test
    void perUnitInventoryBodyDamagedAndSoulSurvive() throws IOException {
        InventoryStateCodec.InventoryData store = new InventoryStateCodec.InventoryData(
                List.of(
                        new InventoryStateCodec.ItemRecord("iron_sword", 1, 90, 0f, 0f,
                                -1f, "", "", "", -2, "", ItemRefNum.UNSET),
                        new InventoryStateCodec.ItemRecord("iron_sword", 1, 3, 0f, -0.25f,
                                12.5f, "", "npc1", "fighters", 2, "rentvar",
                                new ItemRefNum(9, 2)),
                        new InventoryStateCodec.ItemRecord("misc_soulgem", 2, -1, 0f, 0f,
                                -1f, "scamp", "", "", -2, "", ItemRefNum.UNSET)),
                1);
        SaveSnapshot original = SaveSnapshot.builder(header("PerUnit", 6))
                .inventory(store)
                .wornByInventoryIndex(Map.of(5, 1))
                .build();
        SaveSnapshot restored = SaveFormat.deserialize(SaveFormat.serialize(original));
        assertEquals(store, restored.inventory());
        assertEquals(Map.of(5, 1), restored.wornByInventoryIndex());

        EsmObject swordObj = new EsmObject();
        swordObj.id = "iron_sword";
        swordObj.rec = "WEAP";
        EsmObject gemObj = new EsmObject();
        gemObj.id = "misc_soulgem";
        gemObj.rec = "MISC";
        Map<String, EsmObject> objects = Map.of(
                "iron_sword", swordObj, "misc_soulgem", gemObj);
        ContainerStore loaded = InventoryStateCodec.readState(
                restored.inventory(), objects::get, soul -> soul.equals("scamp"));
        assertEquals(3, loaded.entries().size());
        ItemUnit wornSword = loaded.entries().get(restored.wornByInventoryIndex().get(5));
        assertEquals(3, wornSword.chargeInt);
        assertEquals(-0.25f, wornSword.chargeIntRemainder, 0.0001f);
        assertEquals(12.5f, wornSword.enchantmentCharge, 0.0001f);
        assertEquals("npc1", wornSword.getOwner());
        assertEquals("fighters", wornSword.getFaction());
        assertEquals(2, wornSword.factionRank);
        assertEquals("rentvar", wornSword.globalVariable);
        assertEquals(new ItemRefNum(9, 2), wornSword.refNum);
        assertEquals("scamp", loaded.entries().get(2).getSoul());
        assertEquals(2, loaded.entries().get(2).getCount(false));
        assertSame(wornSword, loaded.getSelectedEnchantItem());
    }

    // Version gate mirrors statemanagerimp.cpp:462-466 @ f4bec41.
    // CURRENT is 20 (marked-position tail), so 21 is too new.
    @Test
    void versionGateRejectsNewOldAndBadMagic() {
        byte[] tooNew = preambleBytes(21);
        SaveFormat.TooNewException newer = assertThrows(SaveFormat.TooNewException.class,
                () -> SaveFormat.deserialize(tooNew));
        assertEquals(21, newer.version);
        assertTrue(newer.getMessage().contains("too new"));

        SaveFormat.TooOldException older = assertThrows(SaveFormat.TooOldException.class,
                () -> SaveFormat.deserialize(preambleBytes(0)));
        assertEquals(0, older.version);
        assertTrue(older.getMessage().contains("too old"));

        byte[] badMagic = "XXXX........".getBytes(StandardCharsets.UTF_8);
        assertThrows(SaveFormat.BadMagicException.class, () -> SaveFormat.deserialize(badMagic));
        // Truncated file cannot even yield a header.
        assertThrows(IOException.class, () -> SaveFormat.parseHeader(new byte[] {'J', 'V'}));
    }

    // v1 bodies (no placed-lock tail) still load, with an empty section.
    // Hand-built: serialize a current header-only snapshot, drop the
    // last 4 bytes (the v4 player-reputation int; the zero locks and
    // reputations counts before it stay unread under a v1 read),
    // stamp version 1.
    @Test
    void v1BodyLoadsWithEmptyPlacedLocks() throws IOException {
        byte[] v4 = SaveFormat.serialize(SaveSnapshot.headerOnly(header("V1", 1)));
        byte[] v1 = java.util.Arrays.copyOf(v4, v4.length - 4);
        v1[7] = 1;
        SaveSnapshot loaded = SaveFormat.deserialize(v1);
        assertTrue(loaded.placedLocks().isEmpty());
        assertEquals("V1", loaded.header().description());
        assertTrue(SaveFormat.deserialize(v4).placedLocks().isEmpty());
    }

    private static byte[] preambleBytes(int version) {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        try {
            java.io.DataOutputStream dos = new java.io.DataOutputStream(out);
            dos.write(SaveFormat.MAGIC);
            dos.writeInt(version);
            dos.flush();
        } catch (IOException e) {
            throw new AssertionError(e);
        }
        return out.toByteArray();
    }

    // Signature = max by (level, timestamp), character.cpp:192-204.
    // Slots: A(level 2, t=100), B(level 5, t=50), C(level 5, t=200).
    // Max level 5 ties B/C; timestamp 200 > 50 picks C.
    @Test
    void signaturePicksMaxLevelThenNewest() {
        SaveStore.Slot a = new SaveStore.Slot(Path.of("a.jvmsave"), header("A", 2), 100L);
        SaveStore.Slot b = new SaveStore.Slot(Path.of("b.jvmsave"), header("B", 5), 50L);
        SaveStore.Slot c = new SaveStore.Slot(Path.of("c.jvmsave"), header("C", 5), 200L);
        SaveStore.Character character = new SaveStore.Character("Hero", Path.of("Hero"),
                List.of(a, b, c));
        assertEquals("C", character.getSignature().description());
        assertThrows(IllegalStateException.class,
                () -> new SaveStore.Character("E", Path.of("E"), List.of()).getSignature());
    }

    // Character ordering, character.cpp:21-30: both empty by path;
    // empty last; else newest compared reversed (newer first).
    // Left newest t=300 (C), right newest t=100 (A): right < left
    // asks 100 < 300 true, so compare(left,right) < 0 (left first).
    @Test
    void characterOrderingNewestFirstEmptyLast() {
        SaveStore.Slot a = new SaveStore.Slot(Path.of("a.jvmsave"), header("A", 2), 100L);
        SaveStore.Slot c = new SaveStore.Slot(Path.of("c.jvmsave"), header("C", 5), 200L);
        SaveStore.Slot d = new SaveStore.Slot(Path.of("d.jvmsave"), header("D", 1), 300L);
        SaveStore.Character left = new SaveStore.Character("Left", Path.of("Left"), List.of(c, d));
        SaveStore.Character right = new SaveStore.Character("Right", Path.of("Right"), List.of(a));
        SaveStore.Character empty = new SaveStore.Character("Empty", Path.of("Empty"), List.of());
        assertTrue(SaveStore.compareCharacters(left, right) < 0);
        assertTrue(SaveStore.compareCharacters(right, left) > 0);
        assertTrue(SaveStore.compareCharacters(empty, right) > 0);
        assertTrue(SaveStore.compareCharacters(right, empty) < 0);
        SaveStore.Character emptyA = new SaveStore.Character("Aaa", Path.of("Aaa"), List.of());
        SaveStore.Character emptyB = new SaveStore.Character("Bbb", Path.of("Bbb"), List.of());
        assertTrue(SaveStore.compareCharacters(emptyA, emptyB) < 0);
    }

    // Scan skips corrupt files silently (character.cpp:109-117);
    // valid header still lists; wrong-game header skipped too.
    @Test
    void scanSkipsCorruptAndWrongGameFiles() throws IOException {
        Path root = tempDir.resolve("saves");
        SaveStore store = new SaveStore(root, "Morrowind.esm", null);
        SaveStore.Slot good = store.save(SaveSnapshot.headerOnly(header("Good", 4)));
        Path charDir = good.path().getParent();
        Files.writeString(charDir.resolve("junk.jvmsave"), "not a save at all");
        // Wrong-game file: valid v1 bytes, other first game file.
        SaveFormat.Header otherGame = SaveFormat.Header.builder()
                .description("OtherGameSave").playerName("Test Hero").playerLevel(9)
                .contentFiles(List.of("OtherGame.esm")).build();
        Files.write(charDir.resolve("OtherGameSave.jvmsave"),
                SaveFormat.serialize(SaveSnapshot.headerOnly(otherGame)));

        store.rescan();
        assertEquals(1, store.characters().size());
        List<SaveStore.Slot> slots = store.characters().get(0).slots();
        assertEquals(1, slots.size());
        assertEquals("Good", slots.get(0).description());
        // junk.jvmsave failed its header read -> one warning (the
        // wrong-game file parses fine and is filtered silently).
        assertEquals(1, store.scanWarnings().size());
        assertTrue(store.scanWarnings().get(0).contains("junk.jvmsave"));
    }

    // Save -> rescan lists newest-first; load round-trips header;
    // last-savegame stamped (statemanagerimp.cpp:342-343).
    @Test
    void saveRescanAndLoadRoundTrip() throws IOException {
        List<String> hooks = new ArrayList<>();
        SaveStore store = new SaveStore(tempDir.resolve("saves"), "", hooks::add);
        SaveStore.Slot first = store.save(SaveSnapshot.headerOnly(header("First", 1)));
        SaveStore.Slot second = store.save(SaveSnapshot.headerOnly(header("Second", 2)));
        // Deterministic stamps: First at 1s, Second at 2s after epoch
        // (same-millis writes would leave scan order unspecified).
        Files.setLastModifiedTime(first.path(),
                java.nio.file.attribute.FileTime.fromMillis(1_000L));
        Files.setLastModifiedTime(second.path(),
                java.nio.file.attribute.FileTime.fromMillis(2_000L));
        assertEquals(second.path(), store.lastSavegame());
        assertTrue(hooks.contains(first.path().getParent().getFileName().toString()));

        store.rescan();
        assertEquals(1, store.characters().size());
        List<SaveStore.Slot> newestFirst = store.characters().get(0).slotsNewestFirst();
        assertEquals(2, newestFirst.size());
        assertEquals("Second", newestFirst.get(0).description());
        assertEquals("First", newestFirst.get(1).description());

        SaveSnapshot loaded = store.load(newestFirst.get(0));
        assertEquals("Second", loaded.header().description());
        assertEquals(2, loaded.header().playerLevel());
        assertEquals(newestFirst.get(0).path(), store.lastSavegame());
    }

    // Duplicate description creates a suffixed file (character.cpp
    // :84-90): "Dup.jvmsave" exists -> "Dup - 1.jvmsave".
    @Test
    void duplicateDescriptionGetsSuffixedFile() throws IOException {
        SaveStore store = new SaveStore(tempDir.resolve("saves"), "", null);
        SaveStore.Slot one = store.save(SaveSnapshot.headerOnly(header("Dup", 1)));
        SaveStore.Slot two = store.save(SaveSnapshot.headerOnly(header("Dup", 1)));
        assertEquals("Dup.jvmsave", one.path().getFileName().toString());
        assertEquals("Dup - 1.jvmsave", two.path().getFileName().toString());
    }

    // Deleting the last slot collapses the character and removes
    // the empty directory (charactermanager.cpp:46-54,
    // character.cpp:124-137 cleanup).
    @Test
    void deleteLastSlotCollapsesCharacter() throws IOException {
        List<String> hooks = new ArrayList<>();
        SaveStore store = new SaveStore(tempDir.resolve("saves"), "", hooks::add);
        SaveStore.Slot slot = store.save(SaveSnapshot.headerOnly(header("Only", 1)));
        Path charDir = slot.path().getParent();
        assertTrue(Files.isDirectory(charDir));

        store.deleteSlot(slot);
        assertTrue(store.characters().isEmpty());
        assertFalse(Files.exists(charDir));
        assertEquals(null, store.currentCharacter());
        assertEquals("", hooks.get(hooks.size() - 1));
        assertThrows(IllegalStateException.class, () -> store.deleteSlot(slot));
    }

    // v4 tail (batch-next9 slice 2): player reputation is one int
    // after the v3 reputations block. Round-trips byte-stably, and
    // a v3 body (v4 bytes minus the last 4, version stamped 3)
    // reads with playerReputation defaulting to 0 and the v3
    // reputations intact (npcstats.cpp:78-113 @ f4bec41).
    @Test
    void playerReputationV4RoundTripAndV3Default() throws IOException {
        // CURRENT is 10 (batch-next29); this v4-tail case still
        // round-trips through the v10 body (empty v5-v10 tails).
        assertEquals(20, SaveFormat.CURRENT_FORMAT_VERSION);
        SaveSnapshot original = SaveSnapshot.builder(header("V4Rep", 9))
                .actorReputations(Map.of("npc_a", 55))
                .playerReputation(37)
                .build();
        byte[] bytes = SaveFormat.serialize(original);
        // Version int big-endian at bytes 4-7; LSB at index 7.
        assertEquals(20, bytes[7]);
        SaveSnapshot restored = SaveFormat.deserialize(bytes);
        assertEquals(37, restored.playerReputation());
        assertEquals(Map.of("npc_a", 55), restored.actorReputations());
        assertTrue(java.util.Arrays.equals(bytes, SaveFormat.serialize(restored)));

        byte[] v3 = java.util.Arrays.copyOf(bytes, bytes.length - 4);
        v3[7] = 3;
        SaveSnapshot legacy = SaveFormat.deserialize(v3);
        assertEquals(0, legacy.playerReputation());
        assertEquals(Map.of("npc_a", 55), legacy.actorReputations());
    }

    // v9 tail (batch-next27): bounty/current/paid crime ids and the
    // witness records round-trip; a v8 body (v9 bytes minus the
    // 16-byte empty-witness tail) reads the defaults 0/0/-1/empty.
    @Test
    void crimeTailV9RoundTripAndV8Default() throws IOException {
        SaveSnapshot original = SaveSnapshot.builder(header("Crime", 3))
                .bounty(250)
                .currentCrimeId(3)
                .paidCrimeId(2)
                .witnesses(List.of(
                    new WitnessSection.Witness("guard_a", 3, -25),
                    new WitnessSection.Witness("npc_b", 1, 0)))
                .build();
        byte[] bytes = SaveFormat.serialize(original);
        SaveSnapshot restored = SaveFormat.deserialize(bytes);
        assertEquals(250, restored.bounty());
        assertEquals(3, restored.currentCrimeId());
        assertEquals(2, restored.paidCrimeId());
        assertEquals(original.witnesses(), restored.witnesses());
        assertTrue(java.util.Arrays.equals(bytes, SaveFormat.serialize(restored)));

        // v8 body = v10 bytes without the crime tail (3 ints + count 0,
        // 16 bytes) and the empty v10 script-state counts (2 ints, 8
        // bytes), version byte stamped 8 (prefix property).
        SaveSnapshot plain = SaveSnapshot.builder(header("Crime", 3)).build();
        byte[] v9plain = SaveFormat.serialize(plain);
        byte[] v8 = java.util.Arrays.copyOf(v9plain, v9plain.length - 24);
        v8[7] = 8;
        SaveSnapshot legacy = SaveFormat.deserialize(v8);
        assertEquals(0, legacy.bounty());
        assertEquals(0, legacy.currentCrimeId());
        assertEquals(-1, legacy.paidCrimeId());
        assertTrue(legacy.witnesses().isEmpty());
    }

    // v10 tail (batch-next29): per-ref script locals + global-script
    // registry round-trip; a v9 body (v10 bytes minus the 8-byte empty
    // script-state counts) reads empty script state, so locals start
    // zero-init and the boot registry stands (3c). No OpenMW save-format
    // analogue exists to port (3d): the upstream harness pins
    // compiler/interpreter only (testutils.hpp @ f4bec41).
    @Test
    void scriptStateV10RoundTripAndV9Default() throws IOException {
        SaveSnapshot original = SaveSnapshot.builder(header("Scripts", 3))
                .scriptLocals(List.of(
                    new ScriptStateSection.ScriptLocals("7:door1:1.0:2.0:3.0", "timer", List.of(
                        new ScriptStateSection.SavedVar("s", (byte) 0, 3, 0f),
                        new ScriptStateSection.SavedVar("l", (byte) 1, 400, 0f),
                        new ScriptStateSection.SavedVar("f", (byte) 2, 0, 2.5f)))))
                .globalScripts(List.of(
                    new ScriptStateSection.SavedGlobal("ticker", true, "target_obj", 42, 0, List.of(
                        new ScriptStateSection.SavedVar("ticks", (byte) 1, 777, 0f)))))
                .build();
        byte[] bytes = SaveFormat.serialize(original);
        SaveSnapshot restored = SaveFormat.deserialize(bytes);
        assertEquals(original.scriptLocals(), restored.scriptLocals());
        assertEquals(original.globalScripts(), restored.globalScripts());
        assertTrue(java.util.Arrays.equals(bytes, SaveFormat.serialize(restored)));

        // v9 body = v10 bytes without the 8 script-state bytes (two zero
        // counts on an empty snapshot), version byte stamped 9.
        SaveSnapshot plain = SaveSnapshot.builder(header("Scripts", 3))
                .bounty(120)
                .build();
        byte[] v10plain = SaveFormat.serialize(plain);
        byte[] v9 = java.util.Arrays.copyOf(v10plain, v10plain.length - 8);
        v9[7] = 9;
        SaveSnapshot legacy = SaveFormat.deserialize(v9);
        assertEquals(120, legacy.bounty());
        assertTrue(legacy.scriptLocals().isEmpty());
        assertTrue(legacy.globalScripts().isEmpty());
    }

    // Failed write leaves the old file intact: serialization runs
    // before any file touch, so a null-header snapshot (rejected
    // by the record) cannot clobber the existing save. No new
    // slot entry appears either (statemanagerimp.cpp:362-367).
    @Test
    void failedSaveLeavesOldFileIntact() throws IOException {
        SaveStore store = new SaveStore(tempDir.resolve("saves"), "", null);
        SaveStore.Slot slot = store.save(SaveSnapshot.headerOnly(header("Keep", 7)));
        byte[] before = Files.readAllBytes(slot.path());
        int slotCount = store.characters().get(0).slots().size();

        assertThrows(NullPointerException.class, () -> {
            SaveSnapshot broken = new SaveSnapshot(null, 0, List.of(), List.of(), List.of(),
                    List.of(), null, List.of(), Map.of(), List.of(), "", Map.of(),
                    List.of(), Map.of(), Map.of(), Map.of(), 0f, 0f, 0f, 0f, 0f,
                    false, 0f, null, List.of(), null, Map.of(), List.of(), Map.of(), 0, Map.of(),
                    Map.of(), java.util.Set.of(), List.of(), List.of(), List.of(),
                    0, 0, -1, List.of(), List.of(), List.of(), null, null, Map.of(), null, null, null, null, null, null, null);
            store.updateSlot(slot, broken);
        });
        assertTrue(java.util.Arrays.equals(before, Files.readAllBytes(slot.path())));
        assertEquals(slotCount, store.characters().get(0).slots().size());
        assertEquals("Keep", store.load(slot).header().description());
    }

    // Read-only mode (noSaveWrites): writes refuse before touching
    // disk, loads keep working, re-enabling restores writes.
    @Test
    void writesDisabledRefusesWritesButLoads() throws IOException {
        SaveStore store = new SaveStore(tempDir.resolve("saves"), "", null);
        store.setWritesDisabled(true);
        assertTrue(store.isWritesDisabled());
        assertThrows(IOException.class, () -> store.save(SaveSnapshot.headerOnly(header("Nope", 1))));
        assertThrows(IOException.class, () -> store.createCharacter("Nobody"));
        assertEquals(0, store.characters().size());

        store.setWritesDisabled(false);
        SaveStore.Slot slot = store.save(SaveSnapshot.headerOnly(header("Kept", 7)));
        byte[] before = Files.readAllBytes(slot.path());

        store.setWritesDisabled(true);
        assertThrows(IOException.class,
            () -> store.updateSlot(slot, SaveSnapshot.headerOnly(header("Changed", 8))));
        assertThrows(IOException.class,
            () -> store.quickSave("quick", 3, SaveSnapshot.headerOnly(header("Quick", 2))));
        assertThrows(IOException.class, () -> store.deleteSlot(slot));
        assertTrue(Files.exists(slot.path()));
        assertTrue(java.util.Arrays.equals(before, Files.readAllBytes(slot.path())));
        assertEquals("Kept", store.load(slot).header().description());
    }
}
