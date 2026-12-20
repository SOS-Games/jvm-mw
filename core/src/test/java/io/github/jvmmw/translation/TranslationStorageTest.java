package io.github.jvmmw.translation;

import io.github.jvmmw.esm.TextEncoding;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * TranslationStorage file loading, hand-computed from
 * components/translation/translation.cpp:9-107 @ f4bec41. No dedicated
 * upstream test exists: testkeywordsearch.cpp covers addPhraseForm only,
 * never file loading, so the parsing rules (:42-66) are pinned here
 * from the source.
 */
class TranslationStorageTest {

    private static final class StubFiles implements TranslationStorage.DataFiles {
        final Map<String, byte[]> files = new HashMap<>();

        StubFiles put(String name, String content) {
            files.put(name, content.getBytes(StandardCharsets.ISO_8859_1));
            return this;
        }

        StubFiles putBytes(String name, byte[] content) {
            files.put(name, content);
            return this;
        }

        @Override
        public boolean doesExist(String fileName) {
            return files.containsKey(fileName);
        }

        @Override
        public byte[] readAllBytes(String fileName) throws IOException {
            byte[] bytes = files.get(fileName);
            if (bytes == null) {
                throw new IOException("stub missing: " + fileName);
            }
            return bytes;
        }
    }

    private static TranslationStorage storageWith(TranslationStorage.DataFiles files) {
        TranslationStorage storage = new TranslationStorage();
        storage.setEncoder(TextEncoding.WINDOWS_1252);
        storage.loadTranslationData(files, "Morrowind.esm");
        return storage;
    }

    // OpenMW pathhelpers.hpp:33-43 @ f4bec41: stemFile strips the
    // directory and the last extension before appending .cel/.top/.mrk.
    @Test
    void stemRouting() {
        StubFiles files = new StubFiles()
                .put("Morrowind.cel", "Balmora\tBal Mora\n")
                .put("Morrowind.top", "topic phrase\tstandard phrase\n")
                .put("Morrowind.mrk", "topic id\tkeyword\n");

        TranslationStorage storage = new TranslationStorage();
        storage.setEncoder(TextEncoding.WINDOWS_1252);
        storage.loadTranslationData(files, "Morrowind.esm");
        assertEquals("Bal Mora", storage.translateCellName("Balmora"));

        TranslationStorage nested = new TranslationStorage();
        nested.setEncoder(TextEncoding.WINDOWS_1252);
        nested.loadTranslationData(files, "Data/Morrowind.esm");
        assertEquals("Bal Mora", nested.translateCellName("Balmora"));

        TranslationStorage windows = new TranslationStorage();
        windows.setEncoder(TextEncoding.WINDOWS_1252);
        windows.loadTranslationData(files, "Data\\Morrowind.esm");
        assertEquals("Bal Mora", windows.translateCellName("Balmora"));
    }

    // OpenMW translation.cpp:18-20 (cel/top/mrk load order) and :68-96
    // (identity on miss for all three lookups).
    @Test
    void routesAndIdentityFallback() {
        StubFiles files = new StubFiles()
                .put("Morrowind.cel", "cell key\tcell value\n")
                .put("Morrowind.top", "phrase key\tphrase value\n")
                .put("Morrowind.mrk", "id key\tid value\n");
        TranslationStorage storage = storageWith(files);

        assertEquals("cell value", storage.translateCellName("cell key"));
        assertEquals("phrase value", storage.topicStandardForm("phrase key"));
        assertEquals("id value", storage.topicKeyword("id key"));

        assertEquals("missing", storage.translateCellName("missing"));
        assertEquals("missing", storage.topicStandardForm("missing"));
        assertEquals("missing", storage.topicKeyword("missing"));
    }

    // OpenMW translation.cpp:31: absent file is a silent no-op.
    @Test
    void allFilesAbsentIsSilentNoOp() {
        TranslationStorage storage = storageWith(new StubFiles());

        assertEquals("Balmora", storage.translateCellName("Balmora"));
        assertEquals("phrase", storage.topicStandardForm("phrase"));
        assertEquals("id", storage.topicKeyword("id"));
    }

    // OpenMW translation.cpp:48-49: strip ONE trailing '\r'.
    @Test
    void crlfStripsOneCarriageReturn() {
        StubFiles files = new StubFiles()
                .put("Morrowind.cel", "crlf\tv\r\n")
                .put("Morrowind.top", "double\tw\r\r\n");
        TranslationStorage storage = storageWith(files);

        assertEquals("v", storage.translateCellName("crlf"));
        assertEquals("w\r", storage.topicStandardForm("double"));
    }

    // OpenMW translation.cpp:51/:56/:61: empty line, no tab, tab at 0
    // and tab last (empty value) are all skipped.
    @Test
    void skipsMalformedLines() {
        StubFiles files = new StubFiles()
                .put("Morrowind.top", "\nno tab here\n\tleading\ntrailing\t\nvalid\tok\n");
        TranslationStorage storage = storageWith(files);

        assertEquals("no tab here", storage.topicStandardForm("no tab here"));
        assertEquals("leading", storage.topicStandardForm("leading"));
        assertEquals("trailing", storage.topicStandardForm("trailing"));
        assertEquals("", storage.topicStandardForm(""));
        assertEquals("ok", storage.topicStandardForm("valid"));
    }

    // OpenMW translation.cpp:58-59: value is everything after the FIRST tab.
    @Test
    void valueKeepsExtraTabs() {
        StubFiles files = new StubFiles().put("Morrowind.top", "k\ta\tb\n");
        TranslationStorage storage = storageWith(files);

        assertEquals("a\tb", storage.topicStandardForm("k"));
    }

    // OpenMW translation.cpp:61-62: emplace is first-wins, within one
    // file and across repeated loadTranslationData calls.
    @Test
    void duplicateKeyFirstWins() {
        StubFiles files = new StubFiles().put("Morrowind.top", "dup\tfirst\ndup\tsecond\n");
        TranslationStorage storage = storageWith(files);
        assertEquals("first", storage.topicStandardForm("dup"));

        files.put("Morrowind.top", "dup\tthird\nfresh\tnew\n");
        storage.loadTranslationData(files, "Morrowind.esm");
        assertEquals("first", storage.topicStandardForm("dup"));
        assertEquals("new", storage.topicStandardForm("fresh"));
    }

    // OpenMW translation.cpp:53 via TextEncoding.decode: WIN1251 bytes
    // 0xC1='Б', 0xE0='а', 0xEB='л', 0xEC='м', 0xEE='о', 0xF0='р',
    // 0xF3='у' (windows_1251 table, TextEncoding.java:40-48).
    @Test
    void win1251BytesDecode() {
        byte[] key = {(byte) 0xC1, (byte) 0xE0, (byte) 0xEB, (byte) 0xEC, (byte) 0xEE, (byte) 0xF0, (byte) 0xF3};
        byte[] value = {(byte) 0xC1, (byte) 0xE0, (byte) 0xEB, (byte) 0xEC, (byte) 0xEE, (byte) 0xF0, (byte) 0xE0};
        byte[] line = new byte[key.length + 1 + value.length + 1];
        System.arraycopy(key, 0, line, 0, key.length);
        line[key.length] = '\t';
        System.arraycopy(value, 0, line, key.length + 1, value.length);
        line[line.length - 1] = '\n';

        TranslationStorage storage = new TranslationStorage();
        storage.setEncoder(TextEncoding.WINDOWS_1251);
        storage.loadTranslationData(new StubFiles().putBytes("Morrowind.top", line), "Morrowind.esm");

        assertEquals("Балмора", storage.topicStandardForm("Балмору"));
    }

    // OpenMW toutf8.cpp:130 @ f4bec41 (getUtf8 stops at NUL), carried by
    // TextEncoding.decode (TextEncoding.java:136-137).
    @Test
    void nulTruncatesValue() {
        byte[] line = {'k', '\t', 'v', 0, 'j', 'u', 'n', 'k', '\n'};
        TranslationStorage storage = storageWith(new StubFiles().putBytes("Morrowind.top", line));

        assertEquals("v", storage.topicStandardForm("k"));
    }

    // OpenMW translation.cpp:98-101: addPhraseForm emplaces (first-wins)
    // into the same mPhraseForms table the .top files feed.
    @Test
    void addPhraseFormFirstWins() {
        TranslationStorage storage = new TranslationStorage();
        storage.addPhraseForm("Балмору", "Балмора");
        storage.addPhraseForm("Балмору", "other");

        assertEquals("Балмора", storage.topicStandardForm("Балмору"));
    }

    // OpenMW translation.hpp:30 @ f4bec41: map<string,string,less<>>
    // is case-sensitive (unlike the case-folded file map).
    @Test
    void keysAreCaseSensitive() {
        StubFiles files = new StubFiles().put("Morrowind.top", "Guild\tguild value\n");
        TranslationStorage storage = storageWith(files);

        assertEquals("guild value", storage.topicStandardForm("Guild"));
        assertEquals("guild", storage.topicStandardForm("guild"));
    }

    // Divergence pinned: C++ dereferences a null mEncoder at
    // translation.cpp:53; Java throws IllegalStateException instead.
    @Test
    void encoderUnsetThrows() {
        TranslationStorage storage = new TranslationStorage();
        StubFiles files = new StubFiles().put("Morrowind.top", "k\tv\n");

        assertThrows(IllegalStateException.class,
                () -> storage.loadTranslationData(files, "Morrowind.esm"));
    }

    // OpenMW translation.cpp:35-36: open failure throws with this message.
    @Test
    void readFailureMessage() {
        TranslationStorage.DataFiles broken = new TranslationStorage.DataFiles() {
            @Override
            public boolean doesExist(String fileName) {
                return true;
            }

            @Override
            public byte[] readAllBytes(String fileName) throws IOException {
                throw new IOException("boom");
            }
        };
        TranslationStorage storage = new TranslationStorage();
        storage.setEncoder(TextEncoding.WINDOWS_1252);

        IllegalStateException e = assertThrows(IllegalStateException.class,
                () -> storage.loadTranslationData(broken, "Morrowind.esm"));
        assertEquals("failed to open translation file: Morrowind.cel", e.getMessage());
    }

    // DialogueManager.java:60-63 seam: topicKeyword direct, and
    // topicStandardForm() supplies this::topicStandardForm.
    @Test
    void dialogueManagerTranslationSeam() {
        StubFiles files = new StubFiles()
                .put("Morrowind.top", "phrase\tstandard\n")
                .put("Morrowind.mrk", "id\tkeyword\n");
        TranslationStorage storage = storageWith(files);

        assertEquals("keyword", ((io.github.jvmmw.esm.DialogueManager.Translation) storage).topicKeyword("id"));
        assertEquals("standard", storage.topicStandardForm().apply("phrase"));
        assertEquals("phrase-miss", storage.topicStandardForm().apply("phrase-miss"));
    }
}
