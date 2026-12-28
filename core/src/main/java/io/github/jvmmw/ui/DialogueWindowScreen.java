package io.github.jvmmw.ui;

import io.github.sosgames.engine.ui.UiWindow;

import io.github.sosgames.engine.ui.WindowChrome;

import io.github.sosgames.engine.ui.UiScreen;

import io.github.sosgames.engine.ui.TitlePlate;

import io.github.sosgames.engine.ui.Divider;

import io.github.sosgames.engine.ui.UiScale;

import io.github.sosgames.engine.ui.TextColours;

import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.ui.Cell;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.ProgressBar;
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.scenes.scene2d.utils.ChangeListener;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.scenes.scene2d.utils.Drawable;
import com.badlogic.gdx.utils.Align;

import io.github.jvmmw.esm.BookTypeset;
import io.github.jvmmw.esm.DialogueKeywords;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;

/**
 * Dialogue window: typeset history (responses with clickable topic
 * links, notify-coloured messages, choice and goodbye links),
 * topics pane (Persuasion first for NPCs, then services by bit,
 * companion share, separator, learned keywords), and the derived
 * disposition bar. Exit is vetoed while a choice is pending.
 *
 * <p>Port of DialogueWindow and its Response/Message/Link helpers
 * from OpenMW dialogue.cpp @ f4bec41 (ResponseCallback :39-47,
 * Response ctor/write :204-277, Message :279-291, Choice/Topic/
 * Goodbye.activated :295-311, ctor :318-358, onTradeComplete
 * :360-364, exit :366-379, onWindowResize :381-390, onByeClicked
 * :403-409, onSelectListItem :411-469, setPtr :471-523, restock
 * :525-541, onClose :548-554, setKeywords :556-564,
 * redrawTopicsList :566-572, updateTopicsPane :574-647,
 * updateHistory :649-738, notifyLinkClicked :740-743,
 * onTopicActivated :745-752, onChoiceActivated :754-763,
 * onGoodbyeActivated :765-770, addResponse :777-781,
 * addMessageBox :783-787, updateDisposition :789-819,
 * onReferenceUnavailable :821-824, onFrame :826-838,
 * updateTopicFormat :840-874, updateTopics :876-881).
 * Gamepad handlers (:897-1012) are not ported. Everything the
 * DialogueManager, merchant restock, crime-disposition expiry,
 * service refusal checks and translation keyword storage would
 * supply arrives through {@link Provider} or the listener; see
 * the integrator notes on those interfaces.
 */
public final class DialogueWindowScreen extends UiScreen {
    /** One DialogueManager choice (text, id) pair. */
    public record Choice(String text, int id) {
    }

    /** Services the topics pane can route to (onSelectListItem). */
    public enum Service {
        BARTER,
        SPELLS,
        TRAVEL,
        SPELLMAKING,
        ENCHANTING,
        TRAINING,
        REPAIR,
        COMPANION_SHARE
    }

    /**
     * DialogueManager stand-ins. Every method defaults to the
     * empty answer OpenMW would give a window with nothing to
     * show, so the integrator implements only what it wires.
     */
    public interface Provider {
        default List<Choice> choices() {
            return List.of();
        }

        default boolean isGoodbye() {
            return false;
        }

        default boolean inChoice() {
            return false;
        }

        /** Derived disposition 0..100, or -1 to hide the bar. */
        default int derivedDisposition() {
            return -1;
        }

        default boolean referenceAvailable() {
            return true;
        }

        /** Translation::Storage::topicKeyword stand-in. */
        default String topicKeyword(String topicName) {
            return null;
        }

        /** Translation::Storage::topicStandardForm stand-in. */
        default Function<String, String> topicStandardForm() {
            return s -> s;
        }

        /** DialogueManager::getAvailableTopics. */
        default List<String> availableTopics() {
            return List.of();
        }

        /** TopicType flags: Specific=1, Exhausted=2 (dialoguemanager.hpp:75-79). */
        default int topicFlag(String topicId) {
            return 0;
        }

        default int playerGold() {
            return 0;
        }

        /** Merchant gold-pool restock hook (dialogue.cpp:525-541). */
        default void restock() {
        }
    }

    public interface Listener {
        /** keywordSelected(topicId): a topic keyword was chosen. */
        void onTopicActivated(String topicId);

        /** questionAnswered(choiceId): a choice link was clicked. */
        void onChoiceActivated(int choiceId);

        /** goodbyeSelected + pop: the goodbye link was clicked. */
        void onGoodbyeActivated();

        /** Goodbye button (exit() passed): pop this screen. */
        void onCloseRequest();

        /** Service pane entry chosen; refusal checks are integrator-side. */
        void onServiceSelected(Service service);

        /** Persuasion action chosen; rolls are integrator-side. */
        void onPersuasionAction(PersuasionScreen.Action action);

        /** This screen left the stack, by button or Esc. */
        void onPaneClosed();
    }

    /**
     * GMST/interface strings in pane order (dialogue.cpp:421-429,
     * :596-620, :700-701). Null components take the English
     * defaults below; the integrator supplies the real strings.
     */
    public record ServiceLabels(String persuasion, String companionShare, String barter,
            String spells, String travel, String spellmaking, String enchanting,
            String training, String repair, String goodbye, String barterDialog5, String gold) {
        public ServiceLabels {
            if (persuasion == null) persuasion = "Persuasion";
            if (companionShare == null) companionShare = "Companion Share";
            if (barter == null) barter = "Barter";
            if (spells == null) spells = "Spells";
            if (travel == null) travel = "Travel";
            if (spellmaking == null) spellmaking = "Spellmaking";
            if (enchanting == null) enchanting = "Enchanting";
            if (training == null) training = "Training";
            if (repair == null) repair = "Repair";
            if (goodbye == null) goodbye = "Goodbye";
            if (barterDialog5 == null) barterDialog5 = "Thank you for your patronage.";
            if (gold == null) gold = "Gold";
        }

        public static ServiceLabels defaults() {
            return new ServiceLabels(null, null, null, null, null, null, null, null, null, null, null, null);
        }
    }

    /** Actor service bits for updateTopicsPane (loadnpc.hpp:35-61). */
    public record ActorServices(int services, boolean isNpc, boolean canTravel, boolean companion) {
    }

    public static final int NPC_ALL_ITEMS = 0x27FF;
    public static final int NPC_SPELLS = 0x00800;
    public static final int NPC_TRAINING = 0x04000;
    public static final int NPC_SPELLMAKING = 0x08000;
    public static final int NPC_ENCHANTING = 0x10000;
    public static final int NPC_REPAIR = 0x20000;
    public static final int TOPIC_SPECIFIC = 1;
    public static final int TOPIC_EXHAUSTED = 2;

    private enum LinkKind {
        TOPIC, CHOICE, GOODBYE
    }

    private record Link(LinkKind kind, String topicId, int choiceId) {
    }

    private abstract static class HistoryEntry {
        final String text;

        HistoryEntry(String text) {
            this.text = text;
        }
    }

    private static final class Response extends HistoryEntry {
        final String title;
        final boolean needMargin;

        Response(String text, String title, boolean needMargin) {
            super(text);
            this.title = title;
            this.needMargin = needMargin;
        }
    }

    private static final class Message extends HistoryEntry {
        Message(String text) {
            super(text);
        }
    }

    private static final float HISTORY_WIDTH = 400f;
    private static final float HISTORY_HEIGHT = 360f;
    private static final float SIDE_WIDTH = 220f;
    private static final float TOPICS_HEIGHT = 272f;
    private static final int HISTORY_TYPES_WIDTH = 382;

    private final Skin skin;
    private final Table window;
    private final Table body;
    private final TitlePlate titlePlate;
    private final float inT;
    private final Group historyGroup;
    private final ScrollPane historyScroll;
    private final Table topicsTable;
    private final Table dispositionBox;
    private final Cell<Table> dispositionCell;
    private final ProgressBar dispositionBar;
    private final Label dispositionText;
    private final TextButton goodbyeButton;
    private final PersuasionScreen persuasion;
    private final TextColours colours;
    private final ServiceLabels labels;
    private final BookTypeset.Measurer measurer;
    private final BookTypeset.FontResolver fonts;
    private final String defaultFontName;
    private final Drawable divider;

    private final List<HistoryEntry> historyContents = new ArrayList<>();
    private final List<TextButton> topicButtons = new ArrayList<>();
    private List<String> keywords = List.of();
    private ActorServices actorServices;
    private boolean companionKnown;
    private String actorTitle;
    private DialogueKeywords keywordSearch = new DialogueKeywords();
    private final Map<String, Long> topicLinkIds = new HashMap<>();
    private final Map<String, String> topicLinkKeywords = new HashMap<>();
    private Map<Long, Link> links = new HashMap<>();
    private List<Choice> choicesSnapshot = List.of();
    private boolean goodbye;
    private List<Choice> pushedChoices = List.of();
    private boolean colorTopicsEnabled = true;
    private Provider provider;
    private Listener listener;
    private float lastStageWidth;
    private float lastStageHeight;

    /** Place the window's bottom-left corner (preview mode). */
    public void placeWindow(float x, float y) {
        window.setPosition(x, y);
    }

    /**
     * @param colours resolved TextColours (null gives all-white)
     * @param persuasion embedded PersuasionDialog child, or null
     *                   to create one from skin/background/divider
     */
    public DialogueWindowScreen(Skin skin, Drawable background, Drawable divider, TextColours colours,
            ServiceLabels labels, BookTypeset.Measurer measurer, BookTypeset.FontResolver fonts,
            String defaultFontName, PersuasionScreen persuasion) {
        this(skin, background, null, divider, colours, labels, measurer, fonts, defaultFontName, persuasion);
    }

    /** Frame ctor: thinBorder is the inner ring (MenuTextures.thinPanel()). */
    public DialogueWindowScreen(Skin skin, Drawable background, Drawable thinBorder, Drawable divider,
            TextColours colours, ServiceLabels labels, BookTypeset.Measurer measurer,
            BookTypeset.FontResolver fonts, String defaultFontName, PersuasionScreen persuasion) {
        this(skin, background, thinBorder, divider, null, colours, labels, measurer, fonts,
            defaultFontName, persuasion);
    }

    /** Frame + caption-plate ctor (plate art: MenuTextures.titlePlate()). */
    public DialogueWindowScreen(Skin skin, Drawable background, Drawable thinBorder, Drawable divider,
            Drawable titlePlateBackground, TextColours colours, ServiceLabels labels,
            BookTypeset.Measurer measurer, BookTypeset.FontResolver fonts, String defaultFontName,
            PersuasionScreen persuasion) {
        super("dialogue", new Group());
        this.skin = skin;
        this.divider = divider;
        this.colours = colours != null ? colours : TextColours.loadColours(null);
        this.labels = labels != null ? labels : ServiceLabels.defaults();
        this.measurer = Objects.requireNonNull(measurer, "measurer");
        this.fonts = Objects.requireNonNull(fonts, "fonts");
        this.defaultFontName = defaultFontName == null ? "" : defaultFontName;
        this.persuasion = persuasion != null ? persuasion : new PersuasionScreen(skin, background, divider);
        this.persuasion.setListener(new PersuasionScreen.Listener() {
            @Override
            public void onPersuade(PersuasionScreen.Action action) {
                if (listener != null) {
                    listener.onPersuasionAction(action);
                }
            }

            @Override
            public void onCancel() {
            }
        });

        UiWindow.Frame frame = UiWindow.frame(skin, background, thinBorder, titlePlateBackground);
        window = frame.window();
        body = frame.body();
        inT = background == null ? 0f : background.getTopHeight();
        titlePlate = new TitlePlate(skin, titlePlateBackground);
        UiWindow.captionCells(frame.caption(), frame.captionCell(), titlePlate, null);
        historyGroup = new Group();
        historyGroup.setSize(HISTORY_TYPES_WIDTH, HISTORY_HEIGHT);
        // History sits in its MW_Box (openmw_dialogue_window.layout
        // @ f4bec41): the thin ring backgrounds the scroll pane.
        ScrollPane.ScrollPaneStyle historyStyle = skin == null ? new ScrollPane.ScrollPaneStyle()
            : new ScrollPane.ScrollPaneStyle(skin.get(ScrollPane.ScrollPaneStyle.class));
        historyStyle.background = thinBorder;
        historyScroll = new ScrollPane(historyGroup, historyStyle);
        // Bars fade when idle: an always-on track paints a wide
        // strip over the pane edge (OpenMW shows none at rest).
        historyScroll.setFadeScrollBars(true);
        historyScroll.setScrollingDisabled(true, false);
        hoverScrollFocus(historyScroll);
        topicsTable = new Table(skin);
        ScrollPane topicsScroll = new ScrollPane(topicsTable, skin);
        topicsScroll.setFadeScrollBars(true);
        topicsScroll.setScrollingDisabled(true, false);
        hoverScrollFocus(topicsScroll);

        dispositionText = new Label("", skin);
        dispositionBar = makeDispositionBar(skin);
        dispositionBox = new Table(skin);
        dispositionBox.add(dispositionText).align(Align.left).expandX().padBottom(2f).row();
        if (dispositionBar != null) {
            dispositionBox.add(dispositionBar).width(SIDE_WIDTH).height(12f).align(Align.left);
        }

        goodbyeButton = new TextButton("Goodbye", skin);
        goodbyeButton.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                onByeClicked();
            }
        });

        Table right = new Table(skin);
        dispositionCell = right.add(dispositionBox).width(SIDE_WIDTH).padBottom(6f);
        right.row();
        dispositionCell.height(0f).padBottom(0f);
        right.add(topicsScroll).width(SIDE_WIDTH).height(TOPICS_HEIGHT).padBottom(8f).row();
        right.add(goodbyeButton).width(SIDE_WIDTH).height(23f).align(Align.left);

        Table content = new Table(skin);
        // History box insets (2px a side) come out of the wider
        // cell so the 400px typeset viewport is unchanged.
        // History absorbs width when the stage clamps the window
        // (its pane scrolls), so the right column never pushes
        // over the window's right border.
        content.add(historyScroll).width(HISTORY_WIDTH + 4f).height(HISTORY_HEIGHT)
            .fillX().expandX().minWidth(180f).padRight(8f);
        content.add(right);
        body.add(content);
        window.pack();
        ((Group) root()).addActor(window);
        ((Group) root()).addActor(this.persuasion.root());
    }

    private ProgressBar makeDispositionBar(Skin skin) {
        try {
            ProgressBar bar = new ProgressBar(0f, 100f, 1f, false, skin, "default-horizontal");
            bar.setValue(0f);
            return bar;
        } catch (RuntimeException e) {
            return null;
        }
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    public void setProvider(Provider provider) {
        this.provider = provider;
    }

    public PersuasionScreen persuasion() {
        return persuasion;
    }

    /** Settings::gui().mColorTopicEnable stand-in (updateTopicFormat). */
    public void setColorTopicsEnabled(boolean enabled) {
        colorTopicsEnabled = enabled;
        updateTopicFormat();
    }

    private List<Choice> currentChoices() {
        return provider != null ? provider.choices() : pushedChoices;
    }

    private boolean inChoiceNow() {
        return provider != null ? provider.inChoice() : !pushedChoices.isEmpty();
    }

    private BookWindowScreen.SoundHook sound = BookWindowScreen.SoundHook.NO_OP;

    /** "Menu Click" hook for link activations (dialogue.cpp:295-311). */
    public void setSoundHook(BookWindowScreen.SoundHook sound) {
        this.sound = sound != null ? sound : BookWindowScreen.SoundHook.NO_OP;
    }

    private int pushedDisposition = -1;
    private boolean dispositionShown;

    /** Disposition source when no Provider is set; -1 hides the bar. */
    public void setDisposition(int value) {
        pushedDisposition = value;
        updateDisposition();
    }

    private boolean goodbyeNow() {
        return provider != null && provider.isGoodbye();
    }

    /**
     * Open on an actor (dialogue.cpp:471-523 @ f4bec41 setPtr,
     * minus the DialogueManager greeting lookup and companion
     * fallback, which are integrator-side). History survives
     * reopening the same actor; a new actor resets it. An empty
     * greeting text adds no entry, matching the greeting
     * callback's needMargin=false path for found greetings.
     */
    public void openConversation(String actorName, ActorServices services,
            String greetingTitle, String greetingText) {
        boolean sameActor = Objects.equals(actorTitle, actorName);
        if (!sameActor) {
            keywords = List.of();
            companionKnown = false;
            keywordSearch = new DialogueKeywords();
            topicLinkIds.clear();
            topicLinkKeywords.clear();
            links.clear();
            historyContents.clear();
        }
        actorTitle = actorName;
        actorServices = services;
        companionKnown = services != null && services.companion();
        goodbye = false;
        titlePlate.setText(actorName == null ? "" : actorName);
        if (greetingText != null && !greetingText.isEmpty()) {
            historyContents.add(new Response(greetingText, greetingTitle == null ? "" : greetingTitle, false));
        }
        updateTopics();
        updateTopicsPane();
        updateDisposition();
        if (provider != null) {
            provider.restock();
        }
        window.pack();
        recenter();
    }

    /** Choices source when no Provider is set (pushed by the app). */
    public void setChoices(List<Choice> choices) {
        pushedChoices = choices == null ? List.of() : List.copyOf(choices);
        updateHistory();
    }

    /** Goodbye flag source when no Provider is set. */
    public void setGoodbye(boolean goodbyeFlag) {
        goodbye = goodbyeFlag;
        updateHistory();
    }

    // OpenMW dialogue.cpp:366-379 @ f4bec41 (exit). The
    // resetReference + goodbyeSelected effects land in onExit /
    // the listener, as popping is integrator-side.
    @Override
    public boolean canExit() {
        if (inChoiceNow()) {
            return false;
        }
        historyScroll.setScrollY(0f);
        return true;
    }

    // OpenMW dialogue.cpp:403-409 @ f4bec41 (onByeClicked).
    private void onByeClicked() {
        if (canExit() && listener != null) {
            listener.onCloseRequest();
        }
    }

    // OpenMW dialogue.cpp:360-364 @ f4bec41 (onTradeComplete).
    public void onTradeComplete() {
        addResponse("", labels.barterDialog5(), true);
    }

    // OpenMW dialogue.cpp:777-781 @ f4bec41 (addResponse).
    public void addResponse(String title, String text, boolean needMargin) {
        historyContents.add(new Response(text == null ? "" : text, title == null ? "" : title, needMargin));
        updateHistory();
    }

    public void addResponse(String title, String text) {
        addResponse(title, text, true);
    }

    // OpenMW dialogue.cpp:783-787 @ f4bec41 (addMessageBox).
    public void addMessageBox(String text) {
        historyContents.add(new Message(text == null ? "" : text));
        updateHistory();
    }

    /** History entries held (the greeting callback counts too). */
    public int historySize() {
        return historyContents.size();
    }

    // OpenMW dialogue.cpp:411-469 @ f4bec41 (onSelectListItem).
    // Persuasion opens the child dialog; companion share and the
    // refused-check services report through the listener, whose
    // owner runs checkServiceRefused before opening anything.
    private void onSelectListItem(String topic) {
        if (goodbye || inChoiceNow()) {
            return;
        }
        if (topic.equals(labels.persuasion())) {
            showPersuasion();
        } else if (topic.equals(labels.companionShare())) {
            if (listener != null) {
                listener.onServiceSelected(Service.COMPANION_SHARE);
            }
        } else if (topic.equals(labels.barter())) {
            service(Service.BARTER);
        } else if (topic.equals(labels.spells())) {
            service(Service.SPELLS);
        } else if (topic.equals(labels.travel())) {
            service(Service.TRAVEL);
        } else if (topic.equals(labels.spellmaking())) {
            service(Service.SPELLMAKING);
        } else if (topic.equals(labels.enchanting())) {
            service(Service.ENCHANTING);
        } else if (topic.equals(labels.training())) {
            service(Service.TRAINING);
        } else if (topic.equals(labels.repair())) {
            service(Service.REPAIR);
        } else {
            onTopicActivated(topic);
        }
    }

    private void service(Service service) {
        if (listener != null) {
            listener.onServiceSelected(service);
        }
    }

    private void showPersuasion() {
        persuasion.setGoldCaption(labels.gold());
        persuasion.setGold(provider != null ? provider.playerGold() : 0);
        persuasion.showDialog();
        var stage = ((Group) root()).getStage();
        if (stage != null) {
            persuasion.onResize(stage.getWidth(), stage.getHeight());
        }
    }

    // OpenMW dialogue.cpp:556-564 @ f4bec41 (setKeywords).
    public boolean setKeywords(List<String> newKeywords) {
        List<String> incoming = newKeywords == null ? List.of() : List.copyOf(newKeywords);
        boolean companion = actorServices != null && actorServices.companion();
        if (keywords.equals(incoming) && companion == companionKnown) {
            return false;
        }
        companionKnown = companion;
        keywords = incoming;
        updateTopicsPane();
        return true;
    }

    // OpenMW dialogue.cpp:876-881 @ f4bec41 (updateTopics).
    public void updateTopics() {
        if (provider != null && !setKeywords(provider.availableTopics())) {
            updateTopicFormat();
        }
    }

    // OpenMW dialogue.cpp:574-647 @ f4bec41 (updateTopicsPane,
    // minus controller focus): Persuasion for NPCs, services by
    // bit in fixed order, travel, companion, separator, keywords.
    private void updateTopicsPane() {
        topicsTable.clear();
        topicButtons.clear();
        topicLinkIds.clear();
        topicLinkKeywords.clear();
        keywordSearch = new DialogueKeywords();
        long nextId = 1;

        int services = actorServices != null ? actorServices.services() : 0;
        boolean isNpc = actorServices != null && actorServices.isNpc();
        boolean travel = actorServices != null && actorServices.canTravel();
        boolean companion = actorServices != null && actorServices.companion();

        if (isNpc) {
            addTopicRow(labels.persuasion());
        }
        if ((services & NPC_ALL_ITEMS) != 0) {
            addTopicRow(labels.barter());
        }
        if ((services & NPC_SPELLS) != 0) {
            addTopicRow(labels.spells());
        }
        if (travel) {
            addTopicRow(labels.travel());
        }
        if ((services & NPC_SPELLMAKING) != 0) {
            addTopicRow(labels.spellmaking());
        }
        if ((services & NPC_ENCHANTING) != 0) {
            addTopicRow(labels.enchanting());
        }
        if ((services & NPC_TRAINING) != 0) {
            addTopicRow(labels.training());
        }
        if ((services & NPC_REPAIR) != 0) {
            addTopicRow(labels.repair());
        }
        if (companion) {
            addTopicRow(labels.companionShare());
        }
        if (!topicButtons.isEmpty()) {
            addSeparatorRow();
        }
        for (String keyword : keywords) {
            addTopicRow(keyword);
            String topicId = lowerAscii(keyword);
            String seed = provider != null ? provider.topicKeyword(keyword) : null;
            keywordSearch.seed(seed != null && !seed.isEmpty() ? seed : keyword, topicId);
            topicLinkIds.put(topicId, nextId);
            topicLinkKeywords.put(topicId, keyword);
            links.put(nextId, new Link(LinkKind.TOPIC, keyword, 0));
            nextId++;
        }
        redrawTopicsList();
        updateHistory();
    }

    // ASCII-only lowercasing, matching Misc::StringUtils::lowerCase
    // (components/misc/strings/lower.hpp:26-52 @ f4bec41), as
    // BookTextParser.lowerAscii does inside the esm package.
    private static String lowerAscii(String s) {
        StringBuilder out = null;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= 'A' && c <= 'Z') {
                if (out == null) {
                    out = new StringBuilder(s.length());
                    out.append(s, 0, i);
                }
                out.append((char) (c + ('a' - 'A')));
            } else if (out != null) {
                out.append(c);
            }
        }
        return out == null ? s : out.toString();
    }

    private void addTopicRow(String label) {
        TextButton row = new TextButton(label, skin);
        // Topic rows are plain clickable text in OpenMW, not
        // framed buttons: keep the skin font and colours, drop
        // every button background.
        TextButton.TextButtonStyle style = new TextButton.TextButtonStyle(
            skin.get(TextButton.TextButtonStyle.class));
        style.up = null;
        style.down = null;
        style.over = null;
        style.checked = null;
        style.disabled = null;
        row.setStyle(style);
        row.getLabel().setAlignment(Align.left);
        row.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                onSelectListItem(label);
            }
        });
        topicButtons.add(row);
        // sVerticalPadding (dialogue.cpp:316): 3px above and below.
        topicsTable.add(row).align(Align.left).expandX().padLeft(4f).padTop(3f).padBottom(3f).row();
    }

    private void addSeparatorRow() {
        if (divider != null) {
            topicsTable.add(new Divider(divider)).fillX().padTop(3f).padBottom(3f).row();
        } else {
            topicsTable.add(new Label("", skin)).height(8f).row();
        }
    }

    // OpenMW dialogue.cpp:566-572 @ f4bec41 (redrawTopicsList).
    private void redrawTopicsList() {
        updateTopicFormat();
        if (lastStageWidth > 0f) {
            onResize(lastStageWidth, lastStageHeight);
        }
    }

    // OpenMW dialogue.cpp:840-874 @ f4bec41 (updateTopicFormat).
    // Specific/Exhausted skins have no Java row-colour form yet;
    // the label colours here mark the same two states.
    private void updateTopicFormat() {
        if (!colorTopicsEnabled) {
            return;
        }
        for (TextButton row : topicButtons) {
            String label = row.getText().toString();
            if (provider == null || !keywords.contains(label)) {
                continue;
            }
            int flag = provider.topicFlag(label);
            if ((flag & TOPIC_SPECIFIC) != 0) {
                row.getLabel().setColor(1f, 0.82f, 0.35f, 1f);
            } else if ((flag & TOPIC_EXHAUSTED) != 0) {
                row.getLabel().setColor(0.55f, 0.55f, 0.55f, 1f);
            }
        }
    }

    // OpenMW dialogue.cpp:649-738 @ f4bec41 (updateHistory, minus
    // the scrollbar-visibility dance and controller choice focus;
    // the libGDX ScrollPane owns scrolling and starts at the
    // bottom like the OpenMW range-1 position).
    private void updateHistory() {
        BookTypeset.Typesetter typesetter = BookTypeset.create(HISTORY_TYPES_WIDTH, Integer.MAX_VALUE,
            measurer, fonts, defaultFontName);
        for (HistoryEntry entry : historyContents) {
            if (entry instanceof Response response) {
                writeResponse(typesetter, response);
            } else if (entry instanceof Message message) {
                writeMessage(typesetter, message);
            }
        }
        BookTypeset.Style body = typesetter.createStyle("", new BookTypeset.Colour(1f, 1f, 1f), false);

        Map<Long, Link> newLinks = new HashMap<>();
        for (Map.Entry<String, Long> entry : topicLinkIds.entrySet()) {
            newLinks.put(entry.getValue(), new Link(LinkKind.TOPIC, topicLinkKeywords.get(entry.getKey()), 0));
        }
        long nextId = topicLinkIds.size() + 1L;

        typesetter.sectionBreak(9);
        List<Choice> choices = currentChoices();
        choicesSnapshot = choices == null ? List.of() : List.copyOf(choices);
        for (Choice choice : choicesSnapshot) {
            long id = nextId++;
            newLinks.put(id, new Link(LinkKind.CHOICE, null, choice.id()));
            typesetter.lineBreak();
            BookTypeset.Style questionStyle = typesetter.createHotStyle(body,
                toBook(colours.answer), toBook(colours.answerOver), toBook(colours.answerPressed), id);
            typesetter.write(questionStyle, choice.text());
        }

        boolean goodbyeLink = goodbyeNow();
        if (provider == null) {
            goodbyeLink = goodbye;
        }
        goodbye = goodbyeLink;
        if (goodbyeLink) {
            long id = nextId++;
            newLinks.put(id, new Link(LinkKind.GOODBYE, null, 0));
            BookTypeset.Style questionStyle = typesetter.createHotStyle(body,
                toBook(colours.answer), toBook(colours.answerOver), toBook(colours.answerPressed), id);
            typesetter.lineBreak();
            typesetter.write(questionStyle, labels.goodbye());
        }
        links = newLinks;

        BookTypeset.TypesetBook book = typesetter.complete();
        renderHistory(book);

        boolean goodbyeEnabled = !inChoiceNow() || goodbye;
        goodbyeButton.setDisabled(!goodbyeEnabled);
        boolean topicsEnabled = !inChoiceNow() && !goodbye;
        for (TextButton row : topicButtons) {
            row.setDisabled(!topicsEnabled);
        }
        // History height changed: re-anchor at the fraction rect.
        if (lastStageWidth > 0f) {
            onResize(lastStageWidth, lastStageHeight);
        }
    }

    // OpenMW dialogue.cpp:211-277 @ f4bec41 (Response::write).
    private void writeResponse(BookTypeset.Typesetter typesetter, Response response) {
        typesetter.sectionBreak(response.needMargin ? 9 : 0);
        if (!response.title.isEmpty()) {
            BookTypeset.Style title = typesetter.createStyle("", toBook(colours.header), false);
            typesetter.write(title, response.title);
            typesetter.sectionBreak();
        }
        Function<String, String> standardForm = provider != null ? provider.topicStandardForm() : s -> s;
        List<DialogueKeywords.Match> matches = keywordSearch.parseHyperText(response.text, standardForm);
        DialogueKeywords.Substitution substitution = DialogueKeywords.substitute(response.text, matches);
        String text = substitution.body();
        typesetter.addContent(text);
        BookTypeset.Style textStyle = typesetter.createStyle("", toBook(colours.normal), false);
        int i = 0;
        for (DialogueKeywords.Token token : substitution.tokens()) {
            Long id = topicLinkIds.get(token.topicId());
            if (id == null) {
                continue;
            }
            if (i < token.begin()) {
                typesetter.write(textStyle, i, token.begin());
            }
            BookTypeset.Style linkStyle = typesetter.createHotStyle(textStyle,
                toBook(colours.link), toBook(colours.linkOver), toBook(colours.linkPressed), id);
            typesetter.write(linkStyle, token.begin(), token.end());
            i = token.end();
        }
        if (i < text.length()) {
            typesetter.write(textStyle, i, text.length());
        }
    }

    // OpenMW dialogue.cpp:284-291 @ f4bec41 (Message::write).
    private void writeMessage(BookTypeset.Typesetter typesetter, Message message) {
        BookTypeset.Style title = typesetter.createStyle("", toBook(colours.notify), false);
        typesetter.sectionBreak(9);
        typesetter.write(title, message.text);
    }

    private static BookTypeset.Colour toBook(TextColours.Colour colour) {
        return colour == null ? new BookTypeset.Colour(1f, 1f, 1f)
            : new BookTypeset.Colour(colour.red(), colour.green(), colour.blue());
    }

    // Render the whole typeset book into the history group (one
    // page, top-down typeset rects flipped to libGDX y-up).
    // Interactive runs resolve through TypesetBook.hitTestWithMargin
    // from the clicked label's typeset position, the
    // PageDisplay click path (bookpage.cpp:1085-1120).
    private void renderHistory(BookTypeset.TypesetBook book) {
        historyGroup.clearChildren();
        int totalHeight = Math.max(1, book.getSize()[1]);
        historyGroup.setSize(HISTORY_TYPES_WIDTH, totalHeight);
        book.visitRuns(0, totalHeight, (section, line, run) -> {
            String text = run.text();
            if (text.isEmpty()) {
                return;
            }
            Label label = BookWindowScreen.runLabel(text, skin, run.style.fontName, run.style.normalColour);
            int lineHeight = Math.max(1, line.rect.height());
            int x = section.rect.left + line.rect.left + run.left;
            label.setSize(Math.max(1, run.right - run.left), lineHeight);
            label.setPosition(x, totalHeight - line.rect.top - lineHeight);
            if (run.style.interactiveId != 0) {
                wireLink(label, run.style, book, x, line.rect.top, lineHeight);
            }
            historyGroup.addActor(label);
        });
        historyScroll.setScrollY(Float.MAX_VALUE);
    }

    // Hover hot / pressed active colours and press-release on the
    // same item (bookpage.cpp:1026-1120 PageDisplay), resolved
    // through hitTestWithMargin at the label's typeset position:
    // local (x, y) -> typeset (runX + x, lineTop + lineHeight - y),
    // flipping libGDX's y-up local coords into typeset top-down.
    private void wireLink(Label label, BookTypeset.Style style, BookTypeset.TypesetBook book,
            int runX, int lineTop, int lineHeight) {
        label.addListener(new ClickListener() {
            @Override
            public void enter(InputEvent event, float x, float y, int pointer, com.badlogic.gdx.scenes.scene2d.Actor fromActor) {
                if (pointer == -1 && style.hotColour != null) {
                    label.setColor(style.hotColour.red(), style.hotColour.green(), style.hotColour.blue(), 1f);
                }
            }

            @Override
            public boolean touchDown(InputEvent event, float x, float y, int pointer, int button) {
                boolean handled = super.touchDown(event, x, y, pointer, button);
                if (handled && style.activeColour != null) {
                    label.setColor(style.activeColour.red(), style.activeColour.green(), style.activeColour.blue(), 1f);
                }
                return handled;
            }

            @Override
            public void exit(InputEvent event, float x, float y, int pointer, com.badlogic.gdx.scenes.scene2d.Actor toActor) {
                if (pointer == -1 && style.normalColour != null) {
                    label.setColor(style.normalColour.red(), style.normalColour.green(), style.normalColour.blue(), 1f);
                }
            }

            @Override
            public void clicked(InputEvent event, float x, float y) {
                int typesetX = runX + (int) x;
                int typesetY = lineTop + lineHeight - (int) y;
                BookTypeset.Style hit = book.hitTestWithMargin(typesetX, typesetY);
                if (hit != null && hit.interactiveId != 0) {
                    notifyLinkClicked(hit.interactiveId);
                } else {
                    notifyLinkClicked(style.interactiveId);
                }
                if (style.normalColour != null) {
                    label.setColor(style.normalColour.red(), style.normalColour.green(), style.normalColour.blue(), 1f);
                }
            }
        });
    }

    // OpenMW dialogue.cpp:740-743 @ f4bec41 (notifyLinkClicked);
    // each Link kind plays "Menu Click" then delegates (:295-311).
    public void notifyLinkClicked(long interactiveId) {
        Link link = links.get(interactiveId);
        if (link == null) {
            return;
        }
        sound.play("Menu Click");
        switch (link.kind()) {
            case TOPIC:
                onTopicActivated(link.topicId());
                break;
            case CHOICE:
                onChoiceActivated(link.choiceId());
                break;
            case GOODBYE:
                onGoodbyeActivated();
                break;
            default:
                break;
        }
    }

    // OpenMW dialogue.cpp:745-752 @ f4bec41 (onTopicActivated).
    private void onTopicActivated(String topicId) {
        if (goodbye || topicId == null) {
            return;
        }
        if (listener != null) {
            listener.onTopicActivated(topicId);
        }
    }

    // OpenMW dialogue.cpp:754-763 @ f4bec41 (onChoiceActivated).
    private void onChoiceActivated(int choiceId) {
        if (goodbye) {
            onGoodbyeActivated();
            return;
        }
        if (listener != null) {
            listener.onChoiceActivated(choiceId);
        }
    }

    // OpenMW dialogue.cpp:765-770 @ f4bec41 (onGoodbyeActivated):
    // goodbyeSelected and removeGuiMode are the listener's side.
    private void onGoodbyeActivated() {
        if (listener != null) {
            listener.onGoodbyeActivated();
        }
    }

    // OpenMW dialogue.cpp:789-819 @ f4bec41 (updateDisposition,
    // minus the crime-disposition expiry, which is
    // MechanicsManager state the Provider already reflects).
    public void updateDisposition() {
        boolean visible = false;
        int derived = -1;
        if (actorTitle != null && actorServices != null && actorServices.isNpc()) {
            derived = provider != null ? provider.derivedDisposition() : pushedDisposition;
            visible = derived >= 0;
        }
        if (visible) {
            int clamped = Math.max(0, Math.min(100, derived));
            if (dispositionBar != null) {
                dispositionBar.setValue(clamped);
            }
            dispositionText.setText("Disposition " + derived + "/100");
        }
        if (visible != dispositionShown) {
            dispositionShown = visible;
            dispositionCell.height(visible ? dispositionBox.getPrefHeight() : 0f);
            dispositionCell.padBottom(visible ? 6f : 0f);
            dispositionBox.setVisible(visible);
            window.pack();
        }
    }

    // OpenMW dialogue.cpp:826-838 @ f4bec41 (onFrame), minus
    // deleteLater (rebuilt links replace deferred deletion).
    @Override
    public void onFrame(float dt) {
        if (provider != null && !provider.referenceAvailable()) {
            if (listener != null) {
                listener.onCloseRequest();
            }
            return;
        }
        if (actorTitle == null) {
            return;
        }
        updateDisposition();
        List<Choice> nowChoices = currentChoices();
        boolean nowGoodbye = provider != null ? goodbyeNow() : goodbye;
        if (!Objects.equals(nowChoices, choicesSnapshot) || nowGoodbye != goodbye) {
            updateHistory();
        }
    }

    // OpenMW dialogue.cpp:548-554 @ f4bec41 (onClose).
    @Override
    public void onExit() {
        historyContents.clear();
        if (listener != null) {
            listener.onPaneClosed();
        }
    }

    /** resetReference form (dialogue.hpp:159): forget the actor. */
    public void clear() {
        actorTitle = null;
        actorServices = null;
        historyContents.clear();
        keywords = List.of();
        companionKnown = false;
        updateHistory();
    }

    private void recenter() {
        var stage = ((Group) root()).getStage();
        if (stage != null) {
            onResize(stage.getWidth(), stage.getHeight());
        }
    }

    // Tracked-window rects from [Windows] settings (windowmanagerimp.cpp:1924-1940 @ f4bec41); null = shipped defaults.
    private io.github.jvmmw.settings.WindowRectSettings.WindowSettings winSettings;

    /** Load this window's rects once; never reloaded on resize. */
    public void setSettingsStore(io.github.jvmmw.settings.SettingsStore store) {
        winSettings = io.github.jvmmw.settings.WindowRectSettings.load(store, io.github.jvmmw.settings.WindowRectSettings.Window.DIALOGUE);
        // Non-button areas drag the window; release persists the regular rect (windowmanagerimp.cpp:1962-1986 @ f4bec41).
        window.addListener(WindowChrome.dragListener(window,
            new WindowRectStore(store, io.github.jvmmw.settings.WindowRectSettings.Window.DIALOGUE), "dialogue",
            () -> window.getStage() == null ? 0f : window.getStage().getWidth(),
            () -> window.getStage() == null ? 0f : window.getStage().getHeight()));
    }

    private io.github.jvmmw.settings.WindowRectSettings.WindowRect windowRect() {
        return winSettings != null
            ? io.github.jvmmw.settings.WindowRectSettings.activeRect(winSettings)
            : io.github.jvmmw.settings.WindowRectSettings.activeRect(
                io.github.jvmmw.settings.WindowRectSettings.load(null, io.github.jvmmw.settings.WindowRectSettings.Window.DIALOGUE));
    }

    // OpenMW dialogue.cpp:381-390 @ f4bec41 (onWindowResize):
    // unchanged size is a plain move; a real resize re-typesets.
    public void onResize(float stageWidth, float stageHeight) {
        UiWindow.packFit(window, stageWidth, stageHeight);
        // Tracked-window anchor (settings-default.cfg:783-786 dialogue
        // x/y/w/h .15/.5/.7/.45 via trackWindow @ f4bec41): position
        // only; the fixed content size does not stretch to the rect.
        var trackedRect = windowRect();
        float[] rect = UiScale.fractionRect(new io.github.sosgames.engine.core.WindowRect(trackedRect.x(), trackedRect.y(), trackedRect.w(), trackedRect.h()), stageWidth, stageHeight);
        float wx = Math.max(0f, Math.min(rect[0], stageWidth - window.getWidth()));
        float wy = Math.max(0f, Math.min(rect[1] + rect[3] - window.getHeight(),
            stageHeight - window.getHeight()));
        window.setPosition(wx, wy, Align.bottomLeft);
        if (stageWidth != lastStageWidth || stageHeight != lastStageHeight) {
            boolean first = lastStageWidth == 0 && lastStageHeight == 0;
            lastStageWidth = stageWidth;
            lastStageHeight = stageHeight;
            if (!first) {
                redrawTopicsList();
                updateHistory();
            }
        }
        if (persuasion.root().isVisible()) {
            persuasion.onResize(stageWidth, stageHeight);
        }
    }
}
