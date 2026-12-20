package io.github.jvmmw.translation;

import io.github.jvmmw.esm.DialogueManager;
import io.github.jvmmw.esm.TextEncoding;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;

/**
 * Literal port of Translation::Storage
 * (components/translation/translation.hpp:9-39 and
 * translation.cpp:9-107 @ f4bec41): per-content-file .cel/.top/.mrk
 * translation tables, first-wins on duplicate keys, identity on miss.
 * The Files::Collections/MultiDirCollection lookup is replaced by the
 * {@link DataFiles} seam; every other branch is unchanged.
 */
public class TranslationStorage implements DialogueManager.Translation {

    /** Seam replacing Files::Collections + MultiDirCollection. */
    public interface DataFiles {
        boolean doesExist(String fileName);

        byte[] readAllBytes(String fileName) throws IOException;
    }

    private TextEncoding encoder;
    private final Map<String, String> cellNamesTranslations = new HashMap<>();
    private final Map<String, String> keywords = new HashMap<>();
    private final Map<String, String> phraseForms = new HashMap<>();

    // OpenMW translation.cpp:9-12 @ f4bec41.
    public TranslationStorage() {
        this.encoder = null;
    }

    // OpenMW translation.cpp:14-21 @ f4bec41.
    public void loadTranslationData(DataFiles files, String esmFileName) {
        String esmNameNoExtension = stemFile(esmFileName);

        loadData(cellNamesTranslations, esmNameNoExtension, "cel", files);
        loadData(phraseForms, esmNameNoExtension, "top", files);
        loadData(keywords, esmNameNoExtension, "mrk", files);
    }

    // OpenMW translation.cpp:23-40 @ f4bec41.
    private void loadData(Map<String, String> container, String fileNameNoExtension, String extension,
                          DataFiles files) {
        String fileName = fileNameNoExtension;
        fileName += '.';
        fileName += extension;

        if (files.doesExist(fileName)) {
            byte[] bytes;
            try {
                bytes = files.readAllBytes(fileName);
            } catch (IOException e) {
                throw new IllegalStateException("failed to open translation file: " + fileName, e);
            }

            loadDataFromStream(container, bytes);
        }
    }

    // OpenMW translation.cpp:42-66 @ f4bec41. The C++ getline loop splits
    // on '\n' and keeps a final unterminated line; the segment loop below
    // does the same over the raw bytes.
    private void loadDataFromStream(Map<String, String> container, byte[] bytes) {
        int start = 0;
        while (start <= bytes.length) {
            int end = start;
            while (end < bytes.length && bytes[end] != '\n') {
                end++;
            }
            int lineEnd = end;
            if (lineEnd > start && bytes[lineEnd - 1] == '\r') {
                lineEnd--;
            }

            if (lineEnd > start) {
                // Divergence: C++ dereferences a null mEncoder (UB at
                // translation.cpp:53); fail fast instead.
                if (encoder == null) {
                    throw new IllegalStateException("translation encoder not set");
                }
                String utf8 = encoder.decode(bytes, start, lineEnd - start);

                int tabPos = utf8.indexOf('\t');
                if (tabPos != -1 && tabPos > 0 && tabPos < utf8.length() - 1) {
                    String key = utf8.substring(0, tabPos);
                    String value = utf8.substring(tabPos + 1);

                    if (!key.isEmpty() && !value.isEmpty()) {
                        container.putIfAbsent(key, value);
                    }
                }
            }

            if (end >= bytes.length) {
                break;
            }
            start = end + 1;
        }
    }

    // OpenMW translation.cpp:68-76 @ f4bec41.
    public String translateCellName(String cellName) {
        String entry = cellNamesTranslations.get(cellName);

        if (entry == null) {
            return cellName;
        }

        return entry;
    }

    // OpenMW translation.cpp:78-86 @ f4bec41.
    public String topicStandardForm(String phrase) {
        String phraseFormsIterator = phraseForms.get(phrase);

        if (phraseFormsIterator != null) {
            return phraseFormsIterator;
        } else {
            return phrase;
        }
    }

    // OpenMW translation.cpp:88-96 @ f4bec41.
    @Override
    public String topicKeyword(String phrase) {
        String entry = keywords.get(phrase);

        if (entry == null) {
            return phrase;
        }

        return entry;
    }

    // OpenMW translation.cpp:98-101 @ f4bec41.
    public void addPhraseForm(String phrase, String topicId) {
        phraseForms.putIfAbsent(phrase, topicId);
    }

    // OpenMW translation.cpp:103-106 @ f4bec41.
    public void setEncoder(TextEncoding encoder) {
        this.encoder = encoder;
    }

    // DialogueManager.Translation seam (DialogueManager.java:62): the
    // supplier shape over topicStandardForm(String) above.
    @Override
    public Function<String, String> topicStandardForm() {
        return this::topicStandardForm;
    }

    // OpenMW pathhelpers.hpp:23-31 @ f4bec41.
    private static String getFileName(String path) {
        int namePos = Math.max(path.lastIndexOf('/'), path.lastIndexOf('\\'));
        if (namePos != -1) {
            path = path.substring(namePos + 1);
        }

        return path;
    }

    // OpenMW pathhelpers.hpp:33-43 @ f4bec41.
    private static String stemFile(String path) {
        path = getFileName(path);

        int extPos = path.lastIndexOf('.');
        if (extPos != -1) {
            path = path.substring(0, extPos);
        }

        return path;
    }
}
