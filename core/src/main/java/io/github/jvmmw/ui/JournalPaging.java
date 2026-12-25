package io.github.jvmmw.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Pure paging model for the journal book: ordered quests, the
 * journal entry indices placed on each typeset page, the
 * two-page spreads those pages form, and a clamped spread
 * cursor. No rendering and no line wrapping live here; the
 * screen typesets entries into pages (JournalBooks over
 * BookTypeset) and hands the resulting page assignment in,
 * while {@link #chunked} covers callers that only have entry
 * order and a per-page capacity.
 *
 * <p>Spread stepping follows OpenMW journalwindow.cpp
 * @ f4bec41: spreads start on even pages (onOpen
 * fast-forward :253-260, notifyNextPage :667-684,
 * notifyPrevPage :686-702, updateShowingPages :363-413).
 * A quest-index target is the spread holding the quest's
 * first placed entry; quest ids match case-insensitively,
 * as quest names do in JournalModel.
 */
public final class JournalPaging {
    /** One quest and its journal entry indices, in journal order. */
    public record Quest(String questId, List<Integer> entryIndices) {
        public Quest {
            Objects.requireNonNull(questId, "questId");
            entryIndices = List.copyOf(Objects.requireNonNull(entryIndices, "entryIndices"));
        }
    }

    /** One open-book spread: the left page and the right page (empty on a lone last page). */
    public record Spread(List<Integer> leftPage, List<Integer> rightPage) {
        public Spread {
            leftPage = List.copyOf(leftPage);
            rightPage = List.copyOf(rightPage);
        }
    }

    private final List<Quest> quests;
    private final List<List<Integer>> entriesByPage;
    private int currentSpread;

    /**
     * @param quests ordered quest groups, for index lookups
     * @param entriesByPage entry indices per typeset page, in page order
     */
    public JournalPaging(List<Quest> quests, List<List<Integer>> entriesByPage) {
        this.quests = List.copyOf(Objects.requireNonNull(quests, "quests"));
        Objects.requireNonNull(entriesByPage, "entriesByPage");
        List<List<Integer>> pages = new ArrayList<>(entriesByPage.size());
        for (List<Integer> page : entriesByPage) {
            pages.add(List.copyOf(page));
        }
        this.entriesByPage = List.copyOf(pages);
    }

    /**
     * Chunk the quests' entries, concatenated in quest order,
     * into pages of {@code entriesPerPage} entries.
     *
     * @throws IllegalArgumentException when {@code entriesPerPage < 1}
     */
    public static JournalPaging chunked(List<Quest> quests, int entriesPerPage) {
        if (entriesPerPage < 1) {
            throw new IllegalArgumentException("entriesPerPage must be positive");
        }
        List<List<Integer>> pages = new ArrayList<>();
        List<Integer> page = new ArrayList<>();
        for (Quest quest : quests) {
            for (Integer entry : quest.entryIndices()) {
                page.add(entry);
                if (page.size() == entriesPerPage) {
                    pages.add(List.copyOf(page));
                    page.clear();
                }
            }
        }
        if (!page.isEmpty()) {
            pages.add(List.copyOf(page));
        }
        return new JournalPaging(quests, pages);
    }

    public List<Quest> quests() {
        return quests;
    }

    /** Entry indices per page, in page order. */
    public List<List<Integer>> entriesByPage() {
        return entriesByPage;
    }

    /** Quest ids in index order. */
    public List<String> questIds() {
        List<String> ids = new ArrayList<>(quests.size());
        for (Quest quest : quests) {
            ids.add(quest.questId());
        }
        return List.copyOf(ids);
    }

    /** Total entries placed on pages. */
    public int totalEntries() {
        int total = 0;
        for (List<Integer> page : entriesByPage) {
            total += page.size();
        }
        return total;
    }

    public int pageCount() {
        return entriesByPage.size();
    }

    /** True when no page exists (an empty journal book). */
    public boolean isEmpty() {
        return entriesByPage.isEmpty();
    }

    /** Number of spreads: page pairs {@code (0,1), (2,3), ...}. */
    public int spreadCount() {
        return (pageCount() + 1) / 2;
    }

    /** All spreads in order; the last right page is empty on an odd page count. */
    public List<Spread> spreads() {
        List<Spread> spreads = new ArrayList<>(spreadCount());
        for (int spread = 0; spread < spreadCount(); spread++) {
            spreads.add(spreadAt(spread));
        }
        return List.copyOf(spreads);
    }

    /** @throws IndexOutOfBoundsException when {@code index} is not a spread */
    public Spread spreadAt(int index) {
        if (index < 0 || index >= spreadCount()) {
            throw new IndexOutOfBoundsException("spread " + index + " of " + spreadCount());
        }
        List<Integer> left = entriesByPage.get(index * 2);
        List<Integer> right = index * 2 + 1 < pageCount() ? entriesByPage.get(index * 2 + 1) : List.of();
        return new Spread(left, right);
    }

    /** First page holding {@code entryIndex}, or -1 when it is on no page. */
    public int pageOfEntry(int entryIndex) {
        for (int page = 0; page < entriesByPage.size(); page++) {
            if (entriesByPage.get(page).contains(entryIndex)) {
                return page;
            }
        }
        return -1;
    }

    /**
     * Spread holding the quest's first placed entry, or -1
     * when the quest is unknown, holds no entries, or none of
     * its entries are placed on a page.
     */
    public int spreadOfQuest(String questId) {
        if (questId == null) {
            return -1;
        }
        for (Quest quest : quests) {
            if (!quest.questId().equalsIgnoreCase(questId)) {
                continue;
            }
            for (Integer entry : quest.entryIndices()) {
                int page = pageOfEntry(entry);
                if (page >= 0) {
                    return page / 2;
                }
            }
        }
        return -1;
    }

    /** Current spread index; always within the spread range, 0 when empty. */
    public int currentSpread() {
        return currentSpread;
    }

    /** Left-hand page number of the current spread. */
    public int currentLeftPage() {
        return currentSpread * 2;
    }

    public boolean canNext() {
        return currentSpread < spreadCount() - 1;
    }

    public boolean canPrev() {
        return currentSpread > 0;
    }

    /** Advance one spread; stays put at the last spread. */
    public boolean next() {
        if (!canNext()) {
            return false;
        }
        currentSpread++;
        return true;
    }

    /** Step back one spread; stays put at the first spread. */
    public boolean prev() {
        if (!canPrev()) {
            return false;
        }
        currentSpread--;
        return true;
    }

    /** Clamp {@code index} into the spread range, move there, and return it. */
    public int goToSpread(int index) {
        int last = Math.max(0, spreadCount() - 1);
        currentSpread = Math.min(Math.max(index, 0), last);
        return currentSpread;
    }

    /** Fast-forward to the last spread (OpenMW onOpen); returns its index. */
    public int goToLastSpread() {
        return goToSpread(spreadCount() - 1);
    }

    /**
     * Move the cursor to the spread holding the quest's first
     * entry and return it, or -1 (cursor unchanged) when the
     * quest has no placed entry.
     */
    public int jumpToQuest(String questId) {
        int spread = spreadOfQuest(questId);
        if (spread < 0) {
            return -1;
        }
        return goToSpread(spread);
    }
}
