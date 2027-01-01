package io.github.jvmmw;

import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.InputAdapter;
import com.badlogic.gdx.InputMultiplexer;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.PerspectiveCamera;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.math.collision.BoundingBox;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.Label.LabelStyle;
import com.badlogic.gdx.scenes.scene2d.ui.ProgressBar;
import com.badlogic.gdx.scenes.scene2d.ui.ProgressBar.ProgressBarStyle;
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane;
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane.ScrollPaneStyle;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.Slider;
import com.badlogic.gdx.scenes.scene2d.ui.Slider.SliderStyle;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton.TextButtonStyle;
import com.badlogic.gdx.scenes.scene2d.ui.Window;
import com.badlogic.gdx.scenes.scene2d.ui.Window.WindowStyle;
import com.badlogic.gdx.scenes.scene2d.utils.ChangeListener;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.graphics.g2d.NinePatch;
import com.badlogic.gdx.scenes.scene2d.utils.Drawable;
import com.badlogic.gdx.scenes.scene2d.utils.NinePatchDrawable;
import com.badlogic.gdx.scenes.scene2d.utils.TextureRegionDrawable;
import com.badlogic.gdx.utils.viewport.ScreenViewport;

import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;

import io.github.jvmmw.actor.ActorVitals;
import io.github.jvmmw.actor.PlayerStats;
import io.github.jvmmw.actor.Spells;
import io.github.jvmmw.audio.AudioBox;
import io.github.jvmmw.ui.BookImageProvider;
import io.github.jvmmw.ui.GameFonts;
import io.github.jvmmw.ui.MwSkinFactory;
import io.github.jvmmw.ui.DebugWindowScreen;
import io.github.jvmmw.render.ContainerOpen;
import io.github.jvmmw.render.ItemTake;
import io.github.jvmmw.ui.CharacterScreen;
import io.github.jvmmw.ui.HudScreen;
import io.github.jvmmw.ui.InventoryWindow;
import io.github.jvmmw.ui.BarterScreen;
import io.github.jvmmw.ui.SpellBuyingScreen;
import io.github.jvmmw.ui.TravelScreen;
import io.github.jvmmw.ui.SpellCreationScreen;
import io.github.jvmmw.ui.EnchantingScreen;
import io.github.jvmmw.ui.TrainingScreen;
import io.github.jvmmw.ui.LoadOrderScreen;
import io.github.jvmmw.actor.PaperDollRules;
import io.github.jvmmw.actor.CreatureTravelRules;
import io.github.jvmmw.actor.DetectMarksRules;
import io.github.jvmmw.actor.QuickKeyDispatch;
import io.github.jvmmw.actor.QuickKeys;
import io.github.jvmmw.actor.ContentReloadRules;
import io.github.jvmmw.esm.PluginLoadOrder;
import io.github.jvmmw.ui.MerchantRepairScreen;
import io.github.jvmmw.ui.CompanionWindow;
import io.github.jvmmw.ui.AlchemyScreen;
import io.github.jvmmw.ui.RepairScreen;
import io.github.jvmmw.ui.RechargeScreen;
import io.github.jvmmw.ui.SoulGemScreen;
import io.github.jvmmw.ui.ItemSelectionDialog;
import io.github.jvmmw.ui.SpellListScreen;
import io.github.sosgames.engine.ui.DebugTogglesScreen;
import io.github.jvmmw.ui.MapScreen;
import io.github.jvmmw.ui.LocalMapView;
import io.github.jvmmw.ui.ChargenNameScreen;
import io.github.sosgames.engine.ui.UiScale;
import io.github.jvmmw.ui.RaceDialogScreen;
import io.github.jvmmw.ui.ClassChoiceScreen;
import io.github.jvmmw.ui.PickClassScreen;
import io.github.jvmmw.ui.CreateClassScreen;
import io.github.jvmmw.ui.ClassQuestionScreen;
import io.github.jvmmw.ui.BirthDialogScreen;
import io.github.jvmmw.ui.ReviewScreen;
import io.github.jvmmw.ui.CreditsScreen;
import io.github.jvmmw.ui.VideoScreen;
import io.github.jvmmw.ui.MwCursors;
import io.github.jvmmw.ui.DeathScreen;
import io.github.jvmmw.ui.MainMenuScreen;
import io.github.jvmmw.ui.SaveGameScreen;
import io.github.jvmmw.ui.SettingsScreen;
import io.github.jvmmw.ui.LoadingScreen;
import io.github.jvmmw.ui.StatsSheetModel;
import io.github.jvmmw.actor.ChargenController;
import io.github.jvmmw.actor.PlayerIdentity;
import io.github.jvmmw.esm.PlayerBuildRules;
import io.github.jvmmw.esm.ChargenQuestionTexts;
import io.github.jvmmw.ui.DialogueWindowScreen;
import io.github.jvmmw.ui.PersuasionScreen;
import io.github.jvmmw.ui.JournalWindowScreen;
import io.github.jvmmw.ui.BookWindowScreen;
import io.github.jvmmw.ui.FontRegistry;
import io.github.jvmmw.ui.MwFontMeasurer;
import io.github.sosgames.engine.ui.TextColours;
import io.github.sosgames.engine.ui.UiProbe;
import io.github.sosgames.engine.ui.RectStore;
import io.github.sosgames.engine.core.WindowRect;
import io.github.jvmmw.ui.WindowRectStore;
import io.github.jvmmw.esm.InventoryStateCodec;
import io.github.jvmmw.esm.ItemStoreFill;
import io.github.jvmmw.esm.MerchantStoreRules;
import io.github.jvmmw.save.SaveFormat;
import io.github.jvmmw.save.SaveSnapshot;
import io.github.jvmmw.save.SaveStore;
import io.github.jvmmw.settings.SettingsCatalog;
import io.github.jvmmw.settings.SettingsScreenProvider;
import io.github.jvmmw.settings.SettingsStore;
import io.github.jvmmw.esm.BookFormatter;
import io.github.jvmmw.esm.BookTypeset;
import io.github.jvmmw.esm.JournalBooks;
import io.github.jvmmw.esm.JournalModel;
import io.github.jvmmw.esm.TextEncoding;
import io.github.jvmmw.ui.ContainerWindow;
import io.github.jvmmw.ui.DragAndDrop;
import io.github.sosgames.engine.ui.MessageBoxLayer;
import io.github.sosgames.engine.ui.MessageDialog;
import io.github.sosgames.engine.ui.MessageQueue;
import io.github.jvmmw.esm.ItemModel;
import io.github.jvmmw.esm.ContainerStore;
import io.github.jvmmw.esm.ItemUnit;
import io.github.jvmmw.ui.MenuTextures;
import io.github.sosgames.engine.ui.UiScreen;
import io.github.jvmmw.render.NpcMannequin;
import io.github.sosgames.engine.ui.UiStack;
import io.github.jvmmw.debug.DebugVars;
import io.github.jvmmw.debug.FrameProfiler;
import io.github.jvmmw.debug.LogRingBuffer;
import io.github.jvmmw.debug.RingBufferLogger;
import io.github.jvmmw.debug.GroundcoverProbe;
import io.github.jvmmw.debug.PerfTrace;
import io.github.jvmmw.esm.CellRef;
import io.github.jvmmw.esm.CombatRules;
import io.github.jvmmw.esm.BarterRules;
import io.github.jvmmw.esm.EquipRules;
import io.github.jvmmw.esm.UseRules;
import io.github.jvmmw.esm.DialogueScripts;
import io.github.jvmmw.esm.DialogueDefines;
import io.github.jvmmw.esm.DialogueFilter;
import io.github.jvmmw.esm.DialogueManager;
import io.github.jvmmw.esm.FactionRankRules;
import io.github.jvmmw.esm.FactionReactionStore;
import io.github.jvmmw.esm.PersuasionRules;
import io.github.jvmmw.esm.JournalEntry;
import io.github.jvmmw.esm.EsmDial;
import io.github.jvmmw.esm.EsmDialInfo;
import io.github.jvmmw.esm.EsmEffect;
import io.github.jvmmw.esm.EsmFile;
import io.github.jvmmw.esm.EsmScript;
import io.github.jvmmw.esm.EsmMagicEffect;
import io.github.jvmmw.esm.EsmNpc;
import io.github.jvmmw.esm.EsmObject;
import io.github.jvmmw.esm.EsmReader;
import io.github.jvmmw.esm.EsmSpell;
import io.github.jvmmw.esm.MagicRules;
import io.github.jvmmw.esm.MovementRules;
import io.github.jvmmw.esm.SwimRules;
import io.github.jvmmw.esm.WaterRules;
import io.github.jvmmw.esm.SkillRules;
import io.github.jvmmw.esm.EsmEnchantment;
import io.github.jvmmw.esm.EsmCreature;
import io.github.jvmmw.esm.ItemSortFilter;
import io.github.jvmmw.esm.AlchemyRules;
import io.github.jvmmw.esm.GeneratedRecords;
import io.github.jvmmw.esm.SoulGemUse;
import io.github.jvmmw.esm.EnchantingRules;
import io.github.jvmmw.esm.ServiceTriggers;
import io.github.jvmmw.esm.RepairRules;
import io.github.jvmmw.esm.RechargeRules;
import io.github.jvmmw.esm.TravelRules;
import io.github.jvmmw.esm.TrainingRules;
import io.github.jvmmw.esm.SpellMakingRules;
import io.github.jvmmw.esm.EsmSkill;
import io.github.jvmmw.esm.LandRecord;
import io.github.jvmmw.esm.CustomMarkers;
import io.github.jvmmw.esm.MapMath;
import io.github.jvmmw.esm.LevelledCreatures;
import io.github.jvmmw.nif.NifFile;
import io.github.jvmmw.render.AssetPrep;
import io.github.jvmmw.render.BulletColliderDebug;
import io.github.jvmmw.render.BulletWorld;
import io.github.jvmmw.render.CellLighting;
import io.github.jvmmw.render.CellSceneBuilder;
import io.github.jvmmw.render.DoorSwing;
import io.github.jvmmw.render.ForwardRenderer;
import io.github.jvmmw.render.GpuCache;
import io.github.jvmmw.render.NifSceneBuilder;
import io.github.jvmmw.render.PathgridDebug;
import io.github.jvmmw.render.NavmeshDb;
import io.github.jvmmw.render.NavmeshDebug;
import io.github.jvmmw.render.SceneNode;
import io.github.jvmmw.render.WaterMesh;
import io.github.jvmmw.resource.TestData;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * The walk-in viewer window: load a cell, fly around, HUD buttons, E to
 * activate. Scene2D is only the overlay Ã¢â‚¬â€ the 3D pass is ForwardRenderer.
 *
 * Town is Seyda Neen. Walking recenters nearby cells in the background.
 * F3 dumps a snapshot; F5 quicksaves; F9 quickloads; F11 opens the
 * debug window with the overlay toggles.
 */
public final class JvmMwApp extends ApplicationAdapter {
    private static final String CELL_PREFIX = "cell:";
    private static final String EXT_PREFIX = "ext:";
    private static final String[] AUTO = {TestData.CHAIR, CELL_PREFIX + TestData.ADDAMASARTUS};

    private static final float START_YAW = 215f;
    private static final float START_PITCH = -20f;

    private PerspectiveCamera camera;
    private SceneNode root;
    private NifSceneBuilder builder;
    private CellSceneBuilder cellBuilder;
    private EsmFile.LoadedCell loadedCell;
    /** Groundcover store built lazily on the first exterior load (batch next25); null while disabled/unbuilt. */
    private io.github.jvmmw.esm.GroundcoverStore groundcoverStore;
    private ForwardRenderer renderer;
    private AudioBox audio;
    /** Last cell the weather region hook saw (batch next30 slice 4). */
    private io.github.jvmmw.esm.EsmFile.LoadedCell weatherCellSeen;
    /** 0 walk, 1 teleport snap, 2 save load (consumed by the region hook). */
    private int pendingWeatherMode;
    /** Lua script host (luamanagerimp.cpp @ f4bec41); bindings live with service adapters for core/settings/cell/world/magic, other callbacks default until their services are wired. */
    private io.github.jvmmw.lua.LuaGameHost luaHost;
    /** Shared dispatch context for Lua binding gates (context.hpp @ f4bec41). */
    private io.github.jvmmw.lua.LuaRuntimeContext luaContext;
    /** Parsed .omwscripts config (configuration.cpp @ f4bec41); null until discovery runs. */
    private io.github.jvmmw.lua.LuaScriptsConfig luaConfig;
    /** Live Lua service bundle (luasvc adapters over this app's state). */
    private io.github.jvmmw.luasvc.LuaLiveAdapters.Services luaServices;
    /** Camera mirror for openmw.camera; synced from eye/yaw/pitch each frame. */
    private final io.github.jvmmw.luasvc.LuaLiveAdapters.CameraState luaCameraState =
        new io.github.jvmmw.luasvc.LuaLiveAdapters.CameraState();
    private boolean luaCameraStatic;
    private boolean luaTeleportingEnabled = true;
    private boolean luaPlayerAddedFired;
    private boolean luaGodMode;
    private boolean luaAiEnabled = true;
    private boolean luaCollisionEnabled = true;
    private boolean luaMwScriptEnabled = true;
    /** Settings pages registered by Lua scripts (ui.registerSettingsPage); display wiring is later. */
    private final java.util.List<java.util.Map<String, Object>> luaSettingsPages = new java.util.ArrayList<>();
    /** Script source: game VFS first, then bundled lua-builtin resources. */
    private io.github.jvmmw.lua.LuaScriptSource luaScriptSource;
    /** Lua handles for cells/refs; stable across cell loads (bindCurrentCell). */
    private io.github.jvmmw.luasvc.LuaHandleRegistry luaHandles;
    private boolean luaErrorLogged;
    private Stage stage;
    // Combined OpenMW gui scale factor and its int(drawable/window)
    // width ratio, captured at build (windowmanagerimp.cpp:207-212).
    private float guiScaleFactor = 1f;
    private int guiDpiRatio = 1;
    // UI supersampling: at fractional combined scale the stage renders
    // into this target at an integer multiple of the window size and
    // downscales linearly, so bitmap fonts/icons stay smooth-sharp
    // instead of shimmering (nearest) or blurring (linear upscale).
    private com.badlogic.gdx.graphics.glutils.FrameBuffer uiSsaaTarget;
    private com.badlogic.gdx.graphics.g2d.SpriteBatch uiBlitBatch;
    private com.badlogic.gdx.graphics.g2d.TextureRegion uiBlitRegion;
    private final com.badlogic.gdx.math.Matrix4 uiBlitOrtho = new com.badlogic.gdx.math.Matrix4();
    private UiStack uiStack;
    // Batch-next19 slice 2: persisted-pin boot-restore latch (in-memory;
    // the pins themselves live in [Windows] settings) and the retained
    // character-sheet feed accumulator, primed so a boot-restored sheet
    // feeds on the first pass.
    private boolean pinnedRestored;
    private float retainedFeedAccumulator = 0.5f;
    private HudScreen hud;
    private ContainerWindow loot;
    private InventoryWindow inventory;
    private MessageQueue messageQueue;
    private MessageBoxLayer messageBoxLayer;
    private DragAndDrop dragAndDrop;
    private CharacterScreen character;
    private io.github.sosgames.engine.ui.ConsoleScreen consoleScreen;
    private DialogueWindowScreen dialogue;
    /** Conversation manager for the loaded cell's dials (rebuilt per cell). */
    private DialogueManager dialogueManager;
    private Map<String, EsmDial> dialogueDialsFor;
    /**
     * Session-persistent known topics (dialoguemanagerimp.cpp write/readRecord
     * DIAS @ f4bec41): the manager is rebuilt per cell, so learned topics
     * harvest back here at rebuild/save and restore at build/load.
     */
    private final Set<String> knownTopicIds = new java.util.LinkedHashSet<>();
    /** Shared faction-reaction overrides across cell rebuilds (same DIAS record). */
    private FactionReactionStore factionReactionStore;
    /** Loaded-save reaction overrides awaiting store creation, else null. */
    private Map<String, Map<String, Integer>> pendingFactionReactions;
    /** Topic-response journal records, kept apart from quest journal entries. */
    private final List<JournalEntry> topicJournalEntries = new ArrayList<>();
    /** Companion minimumprofit script locals by lowercase NPC id (companionitemmodel.cpp @ f4bec41). */
    private final Map<String, Integer> companionProfit = new HashMap<>();
    /** Lowercase NPC ids already talked to this session (TalkedToPc conditions). */
    private final Set<String> talkedActorIds = new HashSet<>();
    /** Actor id while the dialogue pane is open, else null (F3 readout). */
    private String talkActorId;
    private EsmNpc talkNpc;
    /** Creature carrier currently in dialogue (travel offers only). */
    private io.github.jvmmw.esm.EsmCreature talkCreature;
    /** AIDT services bits that mean "this merchant trades" (OpenMW AllItems). */
    private static final int BARTER_SERVICES = 0x27FF;
    private BarterScreen barter;
    private SpellBuyingScreen spellBuying;
    private TravelScreen travelScreen;
    private SpellCreationScreen spellCreation;
    private EnchantingScreen enchanting;
    private TrainingScreen training;
    private LoadOrderScreen loadOrder;
    private MerchantRepairScreen merchantRepair;
    private CompanionWindow companionWindow;
    private AlchemyScreen alchemy;
    private RepairScreen repair;
    private RechargeScreen recharge;
    private SoulGemScreen soulGemDialog;
    private ItemSelectionDialog itemPicker;
    private ItemSelectionDialog namePicker;
    private SpellListScreen spellList;
    private io.github.jvmmw.ui.QuickKeysScreen quickKeysScreen;
    private io.github.jvmmw.ui.MagicSelectionScreen magicSelection;
    private SpellListScreen.SpellListProvider spellListProvider;
    private MapScreen mapScreen;
    private DebugTogglesScreen debugToggles;
    private final CustomMarkers customMarkers = new CustomMarkers();
    // Map completion (localmap.cpp + mapwindow.cpp @ f4bec41): fog of
    // war, explored cells, note editing, and the world-map pictures.
    private final io.github.jvmmw.esm.MapFog mapFog = new io.github.jvmmw.esm.MapFog();
    private io.github.jvmmw.settings.MapSettings mapSettings =
        io.github.jvmmw.settings.MapSettings.defaults();
    private io.github.jvmmw.ui.EditNoteScreen editNoteScreen;
    private io.github.sosgames.engine.ui.ConfirmationScreen noteDeleteConfirm;
    private CustomMarkers.Marker editingMarker;
    private CustomMarkers.Marker pendingNewMarker;
    private final java.util.Map<Long, int[]> mapExteriorRasters = new java.util.HashMap<>();
    private final java.util.Map<String, int[]> mapInteriorRasters = new java.util.HashMap<>();
    private float[] currentInteriorTris;
    private float[] rotatedInteriorTris;
    private String currentInteriorCell;
    private io.github.jvmmw.esm.EsmFile.GlobalMapScan globalScan;
    private io.github.jvmmw.esm.GlobalMapImage.Bounds globalBounds;
    private int[] globalBaseImage;
    private boolean[] globalLandMask;
    private int[] globalOverlay;
    private int globalOverlayVersion;
    private float lastExteriorX;
    private float lastExteriorY;
    private boolean hasLastExterior;
    // Chargen boot gate (Phase 7): menu-before-world new game.
    private boolean chargenBoot;
    private boolean chargenActive;
    private boolean chargenFed;
    private final PlayerIdentity playerIdentity = new PlayerIdentity();
    private final PlayerIdentity previewIdentity = new PlayerIdentity();
    private ChargenController chargenController;
    private MainMenuScreen mainMenuScreen;
    private CreditsScreen creditsScreen;
    private VideoScreen videoScreen;
    private GamepadPoller gamepadPoller;
    private io.github.jvmmw.ui.GamepadNav gamepadNav;
    private DeathScreen deathScreen;
    private SaveGameScreen saveGameScreen;
    private SettingsScreen settingsScreen;
    private LoadingScreen loadingScreen;
    // Spell-service picker routing (one pending pick at a time).
    private enum ServicePick {NONE, ALCHEMY_INGREDIENT, ALCHEMY_TOOL, ENCHANT_ITEM, ENCHANT_SOUL, REPAIR_TOOL, RECHARGE_GEM, EDITOR_SKILL, EDITOR_ATTRIBUTE, QUICKKEY_ITEM}

    private ServicePick pendingPick = ServicePick.NONE;
    private int pendingQuickKeySlot = -1;
    private int pendingAlchemySlot = -1;
    private int pendingAlchemyToolType = -1;
    /** Previous apparatus choices kept across alchemy opens (alchemy.cpp:388-409 @ f4bec41). */
    private String[] previousAlchemyToolIds = new String[AlchemyRules.TOOL_COUNT];
    private int pendingPickEffectId = -1;
    private boolean pendingPickEnchanting;
    private String pendingSoulGemId;
    private String pendingRepairToolId;
    private String pendingRechargeGemId;
    private String pendingEnchantItemId;
    private String pendingEnchantGemId;
    /** True while the enchanting screen runs in self-enchant mode (enchantingdialog.cpp:170 @ f4bec41). */
    private boolean pendingEnchantSelf;
    /** One priced travel-window row (travelwindow.cpp:49-106 @ f4bec41). */
    private record TravelEntry(EsmNpc.TransportDest dest, String label, int price, int hours) {
    }

    private java.util.List<TravelEntry> pendingTravel = java.util.List.of();
    private final String[] alchemySlotIds = new String[4];
    // Generated-record dedup sets and id counter (session-local).
    private final java.util.Set<String> generatedEnchantIds = new java.util.HashSet<>();
    private final java.util.Set<String> generatedObjectIds = new java.util.HashSet<>();
    private final java.util.Set<String> generatedSpellIds = new java.util.HashSet<>();
    private int generatedCounter;
    /**
     * Fallback merchant stores by NPC id (lowercase), seeded from the
     * template when no live actor store exists; the live per-actor
     * ContainerStore is preferred so trades deplete the actor's own
     * inventory (inventorystore.cpp:547-565 @ f4bec41).
     */
    private final Map<String, ContainerStore> merchantFallbackStores = new HashMap<>();
    /** Last timed gold restock per merchant id, in game hours (dialogue.cpp:525-541 @ f4bec41). */
    private final Map<String, Double> merchantLastRestock = new HashMap<>();
    /** Store backing the open barter; gold rides as gold_001 entries. */
    private ContainerStore barterMerchantStore;
    /** Save/settings boot handles (Phase 9 slice 1). */
    private SaveStore saveStore;
    private java.nio.file.Path settingsFilePath;
    private SettingsScreenProvider settingsProvider;
    /** Deferred full-snapshot load result; slot id on the screen, snapshot after parse. */
    private String pendingLoadSlotId;
    private SaveSnapshot pendingApplySnapshot;
    /** Converted OpenMW save waiting for the first frame (loadOmwSave). */
    private SaveSnapshot pendingOmwSnapshot;
    /** CSTA remainders from the same conversion (Batch AV); sinks pending. */
    private io.github.jvmmw.save.CellStateRemainders pendingOmwCstaRemainders;
    /** Per-ref HLOC locals from the same conversion (Batch AW). */
    private io.github.jvmmw.save.CellRefScriptLocals pendingOmwRefScriptLocals;
    /** LUAM + raw input/window records from the same conversion (Batch AY). */
    private io.github.jvmmw.save.LuaInputWindowSaveState pendingOmwLuaInputWindow;
    /** Decoded LUAM result for timer/event restore (Batch BG). */
    private io.github.jvmmw.save.LuaInputWindowDecoder.Result pendingOmwLuaDecoded;
    /** Runtime owner of the Lua RefNum generator (Batch BG). */
    private final io.github.jvmmw.lua.LuaRefNumGeneratorHolder luaRefNums =
        new io.github.jvmmw.lua.LuaRefNumGeneratorHolder();
    /** CSTA remainders of the last applied snapshot (Batch AW collect). */
    private io.github.jvmmw.save.CellStateRemainders currentOmwCstaRemainders;
    /** Live respawn stamps seeded at snapshot apply (Batch BA scaffold). */
    private final io.github.jvmmw.save.CellRespawnState cellRespawnState =
        new io.github.jvmmw.save.CellRespawnState();

    /** Batch BE: container respawn pass for the just-loaded cell. */
    private void runRespawnPassForLoadedCell() {
        if (cellBuilder == null || loadedCell == null) {
            return;
        }
        String key = loadedCell.interior ? "I:" + loadedCell.name
            : "E:" + loadedCell.gridX + "," + loadedCell.gridY;
        cellBuilder.runContainerRespawnPass(cellRespawnState, key,
            calendar.getGameHour(), calendar.getDaysPassed(),
            (int) gmstFloatOr("iMonthsToRespawn", 4),
            id -> barterObject(id), playerMaxCharge());
        // Batch BQ: ungated actor sibling. Batch BR stamps kills
        // from the game clock (actor stamps win over the ref
        // supplier; null only for actors restored without one).
        cellBuilder.setDeathStampSupplier(
            () -> new io.github.jvmmw.save.CellRespawnState.Stamp(
                calendar.getGameHour(), calendar.getDaysPassed()));
        // Batch BT: saved SPAW/RESP state feeds the levlist
        // decision; a respawn evicts the actor's cached script
        // locals (upstream container-script removal).
        cellBuilder.setLevListState(currentCellRemainders(), key);
        cellBuilder.runActorRespawnPass(calendar.getGameHour(), calendar.getDaysPassed(),
            gmstFloatOr("fCorpseRespawnDelay", 72f), gmstFloatOr("fCorpseClearDelay", 72f),
            ref -> null,
            ref -> { if (mwHost != null) mwHost.forgetRef(ref, mwCellKey()); });
    }

    /** Batch BF: converted spawned/moved refs join an interior cell load. */
    private void appendConvertedCellRefs() {
        if (loadedCell == null) {
            return;
        }
        String key = loadedCell.interior ? "I:" + loadedCell.name
            : "E:" + loadedCell.gridX + "," + loadedCell.gridY;
        var remainders = currentCellRemainders();
        var presence = io.github.jvmmw.save.SpawnedRefBodies.presenceIn(
            loadedCell.objects, loadedCell.npcs, loadedCell.creatures, loadedCell.levc);
        // Stateless delegate: safe on a throwaway builder before first begin().
        var builder = cellBuilder != null ? cellBuilder : new CellSceneBuilder();
        builder.appendSpawnedRefs(loadedCell, remainders, key, presence);
        io.github.jvmmw.save.MovedRefBodies.EsmResolver resolver =
            (sourceCellKey, refIndex, refContentFile) -> resolveMovedEsmPlacement(
                sourceCellKey, refIndex);
        builder.appendMovedRefs(loadedCell, remainders, key, presence, resolver);
    }

    private java.util.Optional<io.github.jvmmw.save.MovedRefBodies.EsmPlacement>
            resolveMovedEsmPlacement(String sourceCellKey, int refIndex) {
        try {
            if (luaEsm == null || sourceCellKey == null) {
                return java.util.Optional.empty();
            }
            EsmFile.LoadedCell source = null;
            if (sourceCellKey.startsWith("I:")) {
                source = luaEsm.loadInterior(sourceCellKey.substring(2));
            } else if (sourceCellKey.startsWith("E:")) {
                String[] parts = sourceCellKey.substring(2).split(",");
                if (parts.length == 2) {
                    source = luaEsm.loadExterior(
                        Integer.parseInt(parts[0].trim()),
                        Integer.parseInt(parts[1].trim()));
                }
            }
            if (source == null || source.refs == null) {
                return java.util.Optional.empty();
            }
            for (io.github.jvmmw.esm.CellRef ref : source.refs) {
                if (ref.frmr == refIndex) {
                    return java.util.Optional.of(
                        new io.github.jvmmw.save.MovedRefBodies.EsmPlacement(
                            ref.refId, ref.startPos[0], ref.startPos[1], ref.startPos[2],
                            ref.startRot[0], ref.startRot[1], ref.startRot[2],
                            ref.scale, ref.count));
                }
            }
            return java.util.Optional.empty();
        } catch (Exception ignored) {
            return java.util.Optional.empty();
        }
    }

    /** Batch AY: saved interior water level wins for water carriers. */
    private void applySavedCellWater(EsmFile.LoadedCell cell) {
        if (cell == null) {
            return;
        }
        String key = cell.interior ? "I:" + cell.name
            : "E:" + cell.gridX + "," + cell.gridY;
        cell.waterLevel = io.github.jvmmw.save.CellStateRemainderSection
            .effectiveWaterLevel(cell.waterLevel, cell.interior, cell.hasWater,
                currentCellRemainders(), key);
    }

    private io.github.jvmmw.save.CellStateRemainders currentCellRemainders() {
        return currentOmwCstaRemainders != null ? currentOmwCstaRemainders
            : io.github.jvmmw.save.CellStateRemainders.empty();
    }
    /** Dormant Lua bridge loader (Batch AV); null when Lua off. */
    private io.github.jvmmw.mwscript.MwScriptLuaBridgeLoader mwLuaBridgeLoader;
    /** Seconds of world play since boot, for the save header clock. */
    private double timePlayedSeconds;
    private String barterActorId;
    private EsmNpc barterNpc;
    private io.github.jvmmw.esm.EsmCreature barterCreature;
    private final Map<String, io.github.jvmmw.esm.CreatureMerchantRules.PoolState>
        creatureGoldPools = new HashMap<>();
    private Map<String, Integer> barterStock;
    private final Map<String, Integer> buyPile = new LinkedHashMap<>();
    private final Map<String, Integer> sellPile = new LinkedHashMap<>();
    private List<String> barterStockIds = List.of();
    private List<String> barterYourIds = List.of();
    private List<String> barterBuyPileIds = List.of();
    private List<String> barterSellPileIds = List.of();
    private String barterStatus = "";
    private JournalWindowScreen journal;
    private BookWindowScreen book;
    /** World book currently open for reading; its Take button takes it. */
    private ItemTake.Placed pendingBookPlaced;
    /** Container book currently open for reading; its Take button takes one unit. */
    private ItemModel.ItemStack pendingContainerBook;
    /** Interactive message box (companion negative-profit warning). */
    private MessageDialog messageDialog;
    /** Settings slice-1 store; owns the GUI font size for font consumers. */
    private SettingsStore settingsStore;
    private FontRegistry fontRegistry;
    private MwFontMeasurer fontMeasurer;
    /** Data text encoding (default win1252 until a settings file loads). */
    private TextEncoding dataEncoding = TextEncoding.WINDOWS_1252;
    /** Quest id (lowercase) Ã¢â€ â€™ highest journal stage recorded. */
    private final Map<String, Integer> journalStages = new LinkedHashMap<>();
    /** Append-only journal entries, oldest first. */
    private final List<JournalEntry> journalEntries = new ArrayList<>();
    /** Script-written globals (lowercase name), laid over ESM defaults. */
    private final Map<String, Float> scriptGlobals = new HashMap<>();
    /** Calendar clock (datetimemanager.cpp @ f4bec41); drives the calendar keys in scriptGlobals. */
    private final io.github.jvmmw.world.DateTimeManager calendar = new io.github.jvmmw.world.DateTimeManager();
    /** Fallback values seeded once in buildUi (fallback.cpp @ f4bec41); shared with static render helpers. */
    private final io.github.jvmmw.fallback.FallbackMap fallbackMap = io.github.jvmmw.fallback.FallbackMap.shared();
    /** ESM records loaded once for Lua/MWScript services (hoisted from initLuaHost). */
    private EsmFile luaEsm;
    /** Session merged content ESM (multi-plugin S2): all enabled files later-wins. */
    private EsmFile mergedContent;
    private String contentLoadError;
    private java.util.List<String> orderedContentNames = java.util.List.of();
    /** MWScript globals store mirroring scriptGlobals (parent wiring). */
    private io.github.jvmmw.mwscript.MwGlobalsStore mwGlobals;
    /** MWScript host (fires global and scripted-ref scripts per frame). */
    private io.github.jvmmw.mwscript.MwScriptHost mwHost;
    private io.github.jvmmw.mwscript.AppWorld mwWorld;
    /** Scripted-first activation seam (interpretercontext.cpp:440-459 @ f4bec41). */
    private io.github.jvmmw.mwscript.AppActivation mwActivation;
    /** Rest/wait dialog (waitdialog.cpp @ f4bec41); constructed in buildUi. */
    private io.github.jvmmw.ui.WaitDialogScreen waitDialog;
    /** Level-up attribute picker (levelupdialog.cpp @ f4bec41); constructed in buildUi. */
    private io.github.jvmmw.ui.LevelUpScreen levelUpScreen;
    /** Whether the open rest dialog is sleeping (bed/can-sleep) vs waiting. */
    private boolean pendingSleeping;
    /** WindowManager mRestAllowed (windowmanagerimp.cpp:201,1701 @ f4bec41); EnableRest sets it. */
    private boolean restAllowed = true;
    /** GMST reads over the retained ESM records (loadgmst.cpp @ f4bec41). */
    private io.github.jvmmw.luasvc.GmstLookup gmstLookup;
    /** Dialogue BNAM VM runner (dialoguemanagerimp.cpp:199-269 @ f4bec41); null until the script host exists. */
    private io.github.jvmmw.mwscript.DialogueScriptRunner dialogueVmRunner;

    /**
     * Trap-bolt aim point in GL coords (batch-next11 slice 2):
     * upstream aims at the target's mid-body
     * (spellcasting.cpp:131-132,137 @ f4bec41: eye - eyeHeight +
     * half-extent z), not at the feet. The half-extent comes from
     * the mesh Bounding Box extents.z x CellRef scale
     * (spellcasting.cpp:132, actor.cpp:252-257 @ f4bec41; race
     * height excluded per npc.cpp:1139-1141), via halfZForAim.
     */
    public static float[] trapAimPointGl(float eyeX, float eyeY, float eyeZ,
                                         float eyeHeight, float playerHalfZ) {
        return new float[]{eyeX, eyeY - eyeHeight + playerHalfZ, eyeZ};
    }

    /**
     * Mesh halfZ scaled for trap aim. Null/invalid inputs fall back
     * to the capsule half height (64): documented deviation from
     * upstream, where an absent Bounding Box yields zero extents
     * (actor.cpp:29 @ f4bec41); Java's fixed-height capsule world
     * keeps the bolt aimed mid-body instead.
     */
    public static float halfZForAim(Float meshHalfZ, float refScale) {
        if (meshHalfZ == null || !(meshHalfZ > 0f) || !(refScale > 0f)) {
            return io.github.jvmmw.render.BulletWorld.HEIGHT * 0.5f;
        }
        return meshHalfZ * refScale;
    }

    /** Player mesh Bounding Box halfZ (extents.z), or null when unavailable. */
    private Float trapMeshHalfZ() {
        if (loadedCell == null || playerIdentity.raceId == null || playerIdentity.raceId.isEmpty()) {
            return null;
        }
        String skel = io.github.jvmmw.render.NpcMannequin.playerSkeletonPath(loadedCell, playerIdentity);
        if (skel == null) {
            return null;
        }
        try {
            float[] extents = io.github.jvmmw.nif.NifFile.findBoundingBoxExtents(
                io.github.jvmmw.render.GpuCache.nifFile(skel));
            return extents == null ? null : extents[2];
        } catch (Exception e) {
            return null;
        }
    }

    /** Disease contracted on contact (disease.hpp:68-84 @ f4bec41): learn it and show the message. */
    private void onPlayerContractedDisease(EsmSpell spell) {
        if (spell == null || knownSpells == null) {
            return;
        }
        knownSpells.add(spell.id);
        String shown = spell.name != null && !spell.name.isEmpty() ? spell.name : spell.id;
        queueMessage(gmstString("sMagicContractDisease", "You have contracted %s")
            .replace("%s", shown));
    }

    /** Lock-gate context for a fresh builder (door.cpp/container.cpp @ f4bec41). */
    private void wireLockGate(io.github.jvmmw.render.CellSceneBuilder builder) {
        if (builder == null) {
            return;
        }
        builder.setCrimeListener(
            (npcId, wasHostile, killed) -> crimeOnPlayerHit(npcId, wasHostile, killed));
        builder.bedPlayerWerewolf = () -> playerStats.isWerewolf();
        builder.bedEnemiesNearby = () -> enemiesNearby();
        builder.bedFactionRank = f -> playerStats.isInFaction(f) ? playerStats.getFactionRank(f) : null;
        builder.bedGlobalSet = name -> {
            float value = scriptGlobals.getOrDefault(crimeKey(name), 0f);
            if (value == 0f && loadedCell != null) {
                value = loadedCell.globals.getOrDefault(crimeKey(name), 0f);
            }
            return value != 0f;
        };
        builder.setDiseaseListener(this::onPlayerContractedDisease);
        // Proximity greeting dispatch (actors.cpp:541-548 @ f4bec41).
        builder.setGreetingListener((ref, npcId) -> {
            EsmNpc npc = loadedCell == null || npcId == null ? null
                : loadedCell.npcs.get(npcId.toLowerCase(java.util.Locale.ROOT));
            return npc != null && dialogueManager != null
                && dialogueManager.say(crimeSayActor(npc, false), "hello");
        });
        // Lua Died/Hit local events (luamanagerimp.cpp:482-487,585-626 @ f4bec41).
        builder.setLuaDeathListener(ref -> {
            if (luaHost != null && luaHandles != null && ref != null) {
                long handle = luaHandles.registerRef(ref);
                String key = luaHandles.keyOfHandle(handle);
                if (key != null) {
                    luaHost.actorDied(key);
                }
            }
        });
        builder.setLuaHitListener((target, attacker) -> {
            if (luaHost != null && luaHandles != null && target != null) {
                long targetHandle = luaHandles.registerRef(target);
                String targetKey = luaHandles.keyOfHandle(targetHandle);
                String attackerKey = "player";
                if (attacker != null) {
                    long attackerHandle = luaHandles.registerRef(attacker);
                    String key = luaHandles.keyOfHandle(attackerHandle);
                    if (key != null) {
                        attackerKey = key;
                    }
                }
                if (targetKey != null) {
                    luaHost.onHit(targetKey, attackerKey);
                }
            }
        });
        builder.setCrimeGuardSeams(() -> playerStats.getBounty(),
            id -> crimeStampWitness(id), id -> crimeArrestDialogue(id));
        builder.lockKeyProvider = key -> findPlayerUnit(key) != null;
        builder.lockKeyName = key -> barterItemName(key);
        builder.lockMessageSink = text -> queueMessage(text);
        // ActionTrap delivery (actiontrap.cpp:20-34 + spellcasting.cpp:394
        // @ f4bec41): the trap source is not an actor, so there is no cast
        // roll and no magicka payment; self/touch/target lines land through
        // the same delivery arms as castSelectedSpell with a neutral
        // caster, in range0 -> range1 -> range2 order. Divergence flagged:
        // upstream self-lines inflict on the trap source
        // (spellcasting.cpp:436); here they land on the player (area
        // self-lines splash the player upstream too). The bolt spawns at
        // the trap source aimed at the player (spellcasting.cpp:127-141,
        // projectilemanager.cpp:294 @ f4bec41); the aim point is the
        // target mid-body via trapAimPointGl (spellcasting.cpp:131-132;
        // half-extent is the mesh Bounding Box extents.z via
        // halfZForAim, capsule-64 fallback when absent) and the
        // <1e-6 length guard mirrors upstream's zero-direction abort
        // (projectilemanager.cpp:329-333, beyond-range self aim included:
        // caster==target spawns nothing). The
        // beyond-range self arm and the gate sounds land below
        // (actiontrap.cpp:20-27; door.cpp/container.cpp @ f4bec41).
        builder.trapFireSink = (decision, ref, touch, activatorRef) -> {
            if (loadedCell == null || decision.trapSpellId() == null || cellBuilder == null) {
                return;
            }
            EsmSpell spell = loadedCell.spells.get(
                decision.trapSpellId().toLowerCase(java.util.Locale.ROOT));
            if (spell == null) {
                return;
            }
            EsmMagicEffect[] mgefs = loadedCell.magicEffectsByIndex;
            MagicRules.Caster caster = new MagicRules.Caster();
            if (spellHasRange(spell, 0)) {
                cellBuilder.applyPlayerSpell(spell.effects, 0, mgefs, spell.id, caster, false, false);
                cellBuilder.tickPlayerEffects(0f, playerVitals, playerStats.stats());
                landPlayerMark(spell.effects);
            }
            // Touch lines land on the ACTIVATOR (actiontrap.cpp:28-33 +
            // spellcasting.cpp:439 @ f4bec41), never a looked-at bystander.
            // Trap source is a non-actor caster: never byPlayer.
            if (spellHasRange(spell, 1) && touch != null
                    && touch.targetKind() == io.github.jvmmw.actor.TrapTouchRules.TargetKind.ACTIVATOR) {
                if (touch.activatorIsPlayer()) {
                    cellBuilder.applyPlayerSpell(spell.effects, 1, mgefs, spell.id, caster, false, false);
                    cellBuilder.tickPlayerEffects(0f, playerVitals, playerStats.stats());
                } else if (activatorRef != null) {
                    SceneNode target = cellBuilder.nodeForRef(activatorRef);
                    if (target != null) {
                        cellBuilder.touchStrike(target, spell.effects, mgefs, spell.id, caster, touch.flags());
                    }
                }
            }
            if (spellHasRange(spell, 2)) {
                float vel = (float) MagicRules.boltSpeed(MagicRules.TARGET_SPELL_MAX_SPEED,
                    MagicRules.averageMgefSpeed(spell.effects, mgefs));
                // OpenMW projectilemanager.cpp:294 + spellcasting.cpp:137-138
                // @ f4bec41: spawn at the trap source (TES->GL (x, z, -y), no
                // actor half-extent bump, no Java +48 eye offset), aimed at
                // the player chest point feet + (0,0,64).
                float ox = ref.pos[0];
                float oy = ref.pos[2];
                float oz = -ref.pos[1];
                float dx = eye.x - ox;
                float dy = trapAimPointGl(eye.x, eye.y, eye.z, EYE_HEIGHT,
                    halfZForAim(trapMeshHalfZ(), 1f))[1] - oy;
                float dz = eye.z - oz;
                float len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
                if (len >= 1e-6f) {
                    cellBuilder.spawnTrapBolt(ox, oy, oz,
                        dx / len * vel, dy / len * vel, dz / len * vel,
                        spell, mgefs, 0f, 0f, 1f, 100f);
                }
            }
        };
        // Beyond-range self arm (actiontrap.cpp:20-27 +
        // spellcasting.cpp:436-439 @ f4bec41): the trap casts on
        // itself, so self/touch AREA lines splash around the trap
        // feet (explodeSpell, spellcasting.cpp:238-239,95-123) and
        // area lines land on nearby actors and the player. The bolt
        // launch is skipped (zero-direction parity,
        // projectilemanager.cpp:329-333) and area-0 lines still drop
        // (no trap-source actor). The trap still clears in the builder.
        builder.trapSelfFireSink = (decision, ref, touch, activatorRef) -> {
            if (loadedCell == null || decision.trapSpellId() == null || cellBuilder == null) {
                return;
            }
            EsmSpell spell = loadedCell.spells.get(
                decision.trapSpellId().toLowerCase(java.util.Locale.ROOT));
            if (spell == null) {
                return;
            }
            cellBuilder.trapExplodeAt(ref.pos[0], ref.pos[1], ref.pos[2], spell,
                loadedCell.magicEffectsByIndex, new MagicRules.Caster());
        };
        // Gate sounds (door.cpp:162-181 / container.cpp:182-209 +
        // soundbuffer.cpp:181,196 @ f4bec41): resolve the SOUN record,
        // prefix its file the upstream way, play positionally at
        // the ref (decoded volume folded with the SOUN distance
        // gain; no master/sfx base factor in Java). A missing
        // SOUN record or file stays silent.
        builder.soundSink = (decision, ref) -> {
            if (audio == null || loadedCell == null || decision.sound() == null) {
                return;
            }
            io.github.jvmmw.esm.EsmSound sound = loadedCell.sounds.get(
                decision.sound().toLowerCase(java.util.Locale.ROOT));
            if (sound == null) {
                return;
            }
            playPositionalSound(sound, ref.pos[0], ref.pos[1], ref.pos[2]);
        };
        builder.doorSoundSink = (soundId, ref) -> {
            if (audio == null || loadedCell == null || soundId == null) {
                return;
            }
            io.github.jvmmw.esm.EsmSound sound = loadedCell.sounds.get(
                soundId.toLowerCase(java.util.Locale.ROOT));
            if (sound == null) {
                return;
            }
            playPositionalSound(sound, ref.pos[0], ref.pos[1], ref.pos[2]);
        };
        // Bolt hit sounds (spellcasting.cpp:559-569 @ f4bec41): the
        // first effect line carrying a hit sound plays positionally
        // at the GL hit point (converted to TES here).
        builder.boltHitSoundSink = (px, py, pz, element, mgefs) -> {
            if (audio == null || loadedCell == null || mgefs == null) {
                return;
            }
            for (io.github.jvmmw.esm.EsmMagicEffect mgef : mgefs) {
                if (mgef == null || mgef.hitSound == null || mgef.hitSound.isEmpty()) {
                    continue;
                }
                io.github.jvmmw.esm.EsmSound sound = loadedCell.sounds.get(
                    mgef.hitSound.toLowerCase(java.util.Locale.ROOT));
                if (sound != null) {
                    playPositionalSound(sound, px, -pz, py);
                }
                break;
            }
        };
        // Positional NPC combat sounds (batch 13): pan/pitch ride
        // the libGDX Sound backend (pan is mono-only on desktop).
        // The gain already folds distance and caller volume; do
        // not re-multiply.
        builder.positionalCombatSoundSink = play -> {
            if (audio == null || loadedCell == null || play.soundId() == null) {
                return;
            }
            io.github.jvmmw.esm.EsmSound sound = loadedCell.sounds.get(
                play.soundId().toLowerCase(java.util.Locale.ROOT));
            if (sound == null) {
                return;
            }
            audio.playOneShot(
                io.github.jvmmw.mwscript.SoundExtensions.correctSoundPath(sound.sound),
                sound.decodedVolume() * play.gain(), play.pan(), play.pitch());
        };
        builder.loopSoundSink = play -> {
            if (audio != null) {
                audio.updateLoop(play.key(), play.path(), play.gain(), play.pan());
            }
        };
    }
    /** Scripted refs of the current cell, diffed against the live refs each frame. */
    private final java.util.List<Object> mwScriptedRefs = new java.util.ArrayList<>();
    private final java.util.IdentityHashMap<Object, Boolean> mwScriptedSet = new java.util.IdentityHashMap<>();
    private final java.util.IdentityHashMap<Object, Boolean> mwScanSet = new java.util.IdentityHashMap<>();
    /** Container-held scripted item units of the current cell (identity-keyed). */
    private final java.util.List<Object> mwScriptedItemUnits = new java.util.ArrayList<>();
    private final java.util.IdentityHashMap<Object, Boolean> mwScriptedItemSet = new java.util.IdentityHashMap<>();
    /** Player-held scripted units: locals survive cell changes (Batch AL). */
    private final java.util.IdentityHashMap<Object, Boolean> mwPlayerScriptedItemSet = new java.util.IdentityHashMap<>();
    private final java.util.IdentityHashMap<Object, Boolean> mwItemScanSet = new java.util.IdentityHashMap<>();
    private final java.util.List<io.github.jvmmw.esm.ItemUnit> mwItemCandidates = new java.util.ArrayList<>();
    private EsmFile.LoadedCell lastMwCell;
    /** Level flag read by every CellChanged poll until marked unchanged (scene.cpp:920-923,1023-1026 @ f4bec41). */
    private boolean mwCellChanged;
    private boolean mwErrorLogged;
    /** Frame duration shared by all MWScript Move/Rotate opcodes this frame (batch next26). */
    private float mwFrameDt;
    /** Translation storage for dialogue/journal topics (translation.cpp @ f4bec41). */
    private io.github.jvmmw.translation.TranslationStorage translationStorage;
    /** Debug GL overlays (inert until data feeders publish; F8/F10 toggles). */
    private final io.github.jvmmw.render.ActorsPathsGlDebug actorsPathsGl =
        new io.github.jvmmw.render.ActorsPathsGlDebug(null);
    private final io.github.jvmmw.render.RecastMeshGlDebug recastMeshGl =
        new io.github.jvmmw.render.RecastMeshGlDebug(null);
    /** Debug overlay feeders (actorspaths.cpp / recastmesh.cpp @ f4bec41). */
    private final io.github.jvmmw.render.ActorsPathsPublisher actorsPathsPublisher =
        new io.github.jvmmw.render.ActorsPathsPublisher();
    private final io.github.jvmmw.render.RecastMeshPublisher recastPublisher =
        new io.github.jvmmw.render.RecastMeshPublisher();

    /** Feed the visible debug overlays from live sources (generation-gated, cheap when idle). */
    private void publishDebugOverlays() {
        if (cellBuilder == null) {
            return;
        }
        if (io.github.jvmmw.render.ActorsPathsGlDebug.visible) {
            actorsPathsPublisher.publish(actorsPathsGl.source(), cellBuilder.debugActors(), loadedCell);
        }
        if (io.github.jvmmw.render.RecastMeshGlDebug.visible) {
            recastPublisher.publish(recastMeshGl.source(), cellBuilder.navWorld());
        }
    }
    /** Effect shell with EMPTY source (no producers yet; lifecycle wired). */
    private io.github.jvmmw.render.EffectManager effectManager;
    /** NPC id (lowercase) Ã¢â€ â€™ current disposition, moved by result scripts. */
    private final Map<String, Integer> actorDispositions = new HashMap<>();
    /** Live per-actor reputation overrides (dialogueextensions.cpp:201-239 @ f4bec41); seeded from EsmNpc.reputation on read; persisted since save format v3. */
    private final Map<String, Integer> actorReputations = new HashMap<>();
    /** Per-NPC witness crime memory by lowercase record id: {crimeId, crimeDispMod} (npcstats.cpp:326-334 @ f4bec41; saved v9). */
    private final Map<String, int[]> crimeWitnesses = new HashMap<>();
    /** Stolen-item registry: itemId -> ownerId -> count (mechanicsmanagerimp.cpp:1089-1145 @ f4bec41). Transient: not saved (documented DIFFERS). */
    private final Map<String, Map<String, Integer>> stolenRegistry = new LinkedHashMap<>();
    /** Two-phase jail state (worldimp.cpp:3499-3533 @ f4bec41). */
    private final io.github.jvmmw.actor.JailFlow jailFlow = new io.github.jvmmw.actor.JailFlow();
    private io.github.jvmmw.ui.JailScreen jailScreen;
    private ContainerOpen.Placed lootPlaced;
    /** Live pickpocket session over lootPlaced (pickpocketitemmodel.cpp @ f4bec41). */
    private static final class PickpocketSession {
        String victimId;
        EsmNpc victimRecord;
        ContainerOpen.Placed placed;
        io.github.jvmmw.esm.PickpocketItemModel model;
    }

    private PickpocketSession pickpocketSession;
    /** Player inventory: one entry per stack, per-unit state on the entry. */
    private final ContainerStore playerStore = new ContainerStore(true);
    private final ActorVitals playerVitals = ActorVitals.person();
    /** Player attributes and skills. Mercantile seeds from the debug var at start. */
    private final PlayerStats playerStats = PlayerStats.person();
    /** Worn equipment by slot, the exact carried units. */
    private final Map<Integer, ItemUnit> wornUnits = new HashMap<>();
    /** Starting template gear already issued into carry and worn slots. */
    private boolean avatarSeeded;
    /** Enemy bar: seconds shown after a damaging hit, and the fade at the end (vanilla GMST defaults). */
    private static final float ENEMY_BAR_TIME = 3f;
    private static final float ENEMY_BAR_FADE = 0.5f;

    /** Last actor the player damaged; its health bar shows while the timer runs. */
    private SceneNode enemyTarget;
    private float enemyBarLeft;

    /** Held attack inputs: holding the mouse button or F keeps swinging. */
    private boolean attackHeldKey;
    private boolean attackHeldMouse;
    /** Input that most recently asked to attack: F key true, mouse button false. */
    private boolean attackFromKey;
    /** Held bow or crossbow draw. The source that began it releases the shot. */
    private boolean drawingRanged;
    private float drawSeconds;
    private EsmObject drawWeapon;
    private EsmObject drawAmmo;
    private String drawAmmoId = "";
    private boolean drawFromKey;
    private boolean drawNoAmmoLogged;

    /**
     * Player starter spells in cycle order (phase 84). Resolved with
     * the phase 83 {@code spell} dump on the shipped data: fireball
     * (target Destruction, computed 5, tied with frostball), hearth
     * heal (self Restoration RestoreHealth 20-80, computed 13, the
     * only self heal probed), and flame (touch Destruction, computed
     * 2, lowest probed touch). One single-effect type-0 spell per
     * range kind, lowest computed cost found per kind.
     */
    private final Spells knownSpells = seededPlayerSpells();
    private final QuickKeys quickKeys = new QuickKeys();

    private static Spells seededPlayerSpells() {
        Spells spells = new Spells(java.util.List.of("fireball", "hearth heal", "flame"));
        spells.setSelectedSpell("fireball");
        return spells;
    }
    /** TEMP cast diagnostic for the F3 dump: outcome of the last cast attempt. */
    private String lastCastInfo = "-";
    /** Latched while G is held so one press casts once. */
    private boolean castKeyHeld;
    /** Seconds of breath left (fHoldBreathTime 20 @ f4bec41); refills instantly out of water (actors.cpp:1022-1023 @ f4bec41). */
    private float breathTime = 20f;
    /** Last cell key shown in the HUD cell-name toast (hud.cpp:281-291 @ f4bec41). */
    private String lastHudCellKey = "";

    /** Third-person view (V): camera behind the player body. Wheel zooms. Starts on. */
    private boolean thirdPerson = true;

    // OpenMW mwworld/worldimp.cpp:2161-2169 @ f4bec41 (togglePOV):
    // flips first/third person and routes avatar animation to the
    // FP body while active. Vanilla FP offset is {0,0,0}
    // (mwrender/camera.hpp:148) and FP field of view 60.0
    // (settings-default.cfg:27); the FOV applies only inside the
    // deferred depth-clear FP pass, so v1 keeps the world FOV.
    private static final float[] FP_OFFSET = {0f, 0f, 0f};
    private final float[] fpAnchor = new float[3];

    private void togglePov() {
        thirdPerson = !thirdPerson;
        if (cellBuilder != null) {
            cellBuilder.setFirstPersonActive(!thirdPerson);
        }
        Gdx.app.log("JVM-MW", thirdPerson ? "third person on" : "third person off");
    }
    private float camDist = 256f;


    /** Armed on every load request; consumed by the first post-load
     *  frame with no modal open, so the world owns the cursor at boot
     *  (quickSquare/travel) without fighting a manual Esc uncatch. */
    private boolean bootCatchPending;
    private final Vector3 tmpCamPos = new Vector3();
    private final Vector3 tmpHead = new Vector3();

    /** Combat rolls for the player's swings. Actor strikes roll inside the mannequin. */
    private final Random combatRng = new Random();
    private float playerAttackCooldownLeft;
    /** Timed player melee swing (SwingTimingRules); NPC swings tick inside the mannequin. */
    private final io.github.jvmmw.actor.SwingTimingRules playerSwingTiming =
        new io.github.jvmmw.actor.SwingTimingRules();
    private EsmObject playerSwingWeapon;
    private int playerSwingType = -1;
    private float playerSwingStrength = 1f;
    /** Seconds the "You died" line stays on the status label after a respawn. */
    private float playerDeathLeft;
    /** Death screen already shown for the current death (re-armed once alive). */
    private boolean playerDeadShown;
    private Skin skin;
    private Window hudWin;
    private ScrollPane hudScroll;
    private Label status;
    private Table loader;
    private Image loaderImage;
    private com.badlogic.gdx.scenes.scene2d.ui.Cell<Image> loaderBarCell;
    private boolean chargenLoadingShown;
    private boolean contentSpinnerRaised;
    private Texture loaderTexture;
    private com.badlogic.gdx.scenes.scene2d.Group hudOverlay;
    private String loaderCaption = "LoadingÃ¢â‚¬Â¦";
    private Table walkTiles;
    private Label walkTileCaption;
    private ProgressBar[][] walkBars;
    private float walkHudHold;
    private Label perfLabel;
    private Label fpsLabel;
    private Table fpsHud;
    private Table perfHud;
    private Label aimName;
    private Label aimShadow;
    private final FrameProfiler profiler = new FrameProfiler();
    private final LogRingBuffer logBuffer = new LogRingBuffer(500);
    private DebugWindowScreen debugWindowScreen;
    private int debugWindowFrames;
    private boolean perfHudOn = true;
    private int perfHudFrame;
    private String perfHudText = "";
    private int sceneCountsFrame;
    private final GroundcoverProbe.Snapshot groundcoverSnapshot = new GroundcoverProbe.Snapshot(0, 0, 0, 0);
    private float yaw = START_YAW;
    private float pitch = START_PITCH;
    private float moveScale = 180f;
    /** Remaining jump takeoff velocity in units per second; 0 when grounded. */
    private float jumpVertical;
    /** Feet level at jump takeoff (GL Y); NaN while no jump is in flight. */
    private float jumpFloorY = Float.NaN;
    private boolean jumpKeyWasDown;
    private boolean playerSneaking;
    private boolean sneakKeyWasDown;
    private float fallAccum;
    private float prevFeetY = Float.NaN;
    /** Weapon skill of the last player shot, waiting for its result. */
    private int pendingRangedSkill = -1;
    /** Whole-second athletics accumulators. */
    private float secondsOfRunning;
    private float secondsOfSwimming;
    /** Last WASD input mask intent and step for the F3 dump: fwd=1 back=2 left=4 right=8. */
    private static final String[] MOVE_LABELS = {
        "-", "fwd", "back", "fwd+back", "left", "fwd+left", "back+left", "fwd+back+left",
        "right", "fwd+right", "back+right", "fwd+back+right", "left+right", "fwd+left+right",
        "back+left+right", "all"};
    private String lastMoveLabel = "-";
    private float lastMoveDx;
    private float lastMoveDz;
    /** Last computed carry ratio, for the HUD encumbrance icon. */
    private float playerEncumbrance;
    private final Vector3 eye = new Vector3();
    private final Vector3 lookDir = new Vector3();
    private final Vector2 tmpScreen = new Vector2();
    private final BoundingBox aabb = new BoundingBox();
    private String lastError = "";
    private int lastGlError;
    private int framesOnMesh;
    private boolean dumpedFrame;
    private boolean shotInventoryOpened;
    private boolean autoCycling;
    private int autoIndex;
    private String currentVfs = "";
    private float scrollAccum;
    private String pendingKey;
    // "Failed to find an instance of object X" repeats every frame for
    // scripts polling a missing ref, through both MWScript sinks.
    private final java.util.Set<String> mwFindFailureSeen =
            java.util.Collections.synchronizedSet(new java.util.HashSet<>());
    private long loadHeartbeatStartNs;
    private long loadHeartbeatLastNs;
    private boolean pendingKeepAuto;
    private int pendingVisibleFrames;
    private boolean cellStepping;
    private boolean windowFocused;
    private boolean doorArrival;
    private boolean keepEye;
    private int lastWalkGx = Integer.MIN_VALUE;
    private int lastWalkGy;
    private int walkGx = Integer.MIN_VALUE;
    private int walkGy;
    private int walkPendingGx = Integer.MIN_VALUE;
    private int walkPendingGy;
    private final AtomicInteger walkGen = new AtomicInteger();
    private final AtomicInteger cellParseGen = new AtomicInteger();
    private volatile EsmFile.LoadedCell cellParsed;
    private volatile int cellParsedGen;
    private volatile String cellParseError;
    private volatile int cellParseErrorGen;
    /** Main-thread upload budget while the loading screen is up. */
    private static final long LOAD_BUDGET_BOOT_NS =
        io.github.jvmmw.render.HitchBudgetRules.BOOT_BUDGET_NS;
    /** Main-thread upload budget while the player is already in the world. */
    private static final long LOAD_BUDGET_PLAY_NS =
        io.github.jvmmw.render.HitchBudgetRules.PLAY_BUDGET_NS;
    private volatile EsmFile.LoadedCell walkReady;
    private volatile int walkReadyGen;
    private volatile String walkParseError;
    private volatile int walkErrorGen;
    private CellSceneBuilder walkBuilder;
    /** Batch BR: replaced builder whose leaving-collision removal
     * and dispose spread across frames (hitchSmooth gate on). */
    private CellSceneBuilder walkPendingOld;
    private EsmFile.LoadedCell walkIncoming;
    private boolean walkStepping;
    private final Set<String> takenKeys = new HashSet<>();
    // Retained across cell swaps (like takenKeys): script-disabled
    // refs by cellKey ("I:"+name interior, "E:"+gridX+","+gridY per
    // ref exterior), for the v7 placedEnabledByCell save tail.
    private final Map<String, Set<String>> placedDisabledByCell = new HashMap<>();
    // Same retention for placed locks (v8 tail): cellKey -> takeKey -> record.
    private final Map<String, Map<String, io.github.jvmmw.save.PlacedLockByCellSection.PlacedLockByCell>>
        placedLocksByCell = new HashMap<>();
    private final float[] doorArrivalPos = new float[3];
    /** GetPCTraveling flag (travelwindow.cpp:187 @ f4bec41): set on travel, cleared after the arrival frame's scripts ran. */
    private boolean playerTraveling;
    private boolean travelClearPending;
    /** Reused so the underwater clear does not allocate. */
    private final float[] underFog = new float[3];
    private float doorArrivalYaw;
    private String[] startupArgs = new String[0];

    // Teleport mode (launcher arg "tp"): boot at an exterior TES feet xyz
    // facing a yaw, through the same door-arrival placement doors use.
    private boolean tpMode;
    /** quickSquare boot placement already applied (first town arrival wins). */
    private boolean squarePlaced;
    private float tpTesX;
    private float tpTesY;
    private float tpTesZ;

    // Shot mode (launcher arg "shot"): pin the camera at a TES xyz + yaw/pitch with
    // no physics, wait, dump the F3 snapshot, then exit. For scripted visual checks.
    private boolean shotMode;
    private float shotTesX;
    private float shotTesY;
    private float shotTesZ;
    private float shotYaw;
    private float shotPitch;
    private long shotWaitNanos = 10_000_000_000L;
    private long shotStartNanos;
    private long shotDeadlineNanos = -1;
    private boolean shotDone;
    /** Probe harness: forceDrawn played the ranged draw pose once. */
    private boolean forceDrawnDone;

    // Shot sequence (launcher arg "shotseq <file> [waitSec]"): steps run in one
    // launch, each dumping build/shotseq-<n>.txt when it finishes. Step kinds:
    //   tp   <tesX> <tesY> <tesZ> <yaw> <pitch>      teleport, wait, dump
    //   look <yaw> <pitch>                            turn in place, wait, dump
    //   walk <tesX> <tesY> <seconds> [yaw] [pitch]    walk there through the normal
    //                                                 Bullet movement (walls block),
    //                                                 dump on arrival or timeout
    //   zoom <dist>                                   set third-person distance (the
    //                                                 save load otherwise overwrites it)
    //   cam  <glX> <glY> <glZ> <yaw> <pitch>          absolute GL camera override (the
    //                                                 F3 dump camPos/camDir values), so a
    //                                                 reported framing reproduces exactly
    // Blank lines and lines starting with # are skipped. First step must be tp.
    private boolean shotSeq;
    private final java.util.List<ShotStep> shotSteps = new java.util.ArrayList<>();
    private int shotStepIndex;
    private boolean shotWalk;
    /** PrintScreen pressed: capture at the next render top (last presented frame). */
    private boolean screenshotRequested;
    private String pendingScreenshotClipboard;
    private float shotWalkTesX;
    private float shotWalkTesY;
    private boolean shotWalkArrived;
    private boolean shotCamActive;
    private float shotCamX;
    private float shotCamY;
    private float shotCamZ;
    private float shotCamYaw;
    private float shotCamPitch;

    private static final class ShotStep {
        int kind; // 0 tp, 1 look, 2 walk
        float x;
        float y;
        float z;
        float yaw;
        float pitch;
        float seconds;
    }

    // UI preview mode (launcher arg "ui"): no game load, panes on screen,
    // screenshot to uitest/, then exit. For pixel tests. A "black" arg
    // clears to pure black so stretched texture extents show up.
    private boolean uiPreview;
    private boolean uiPreviewBlack;
    private boolean uiPreviewPieces;
    private boolean uiPreviewDialogue;
    private boolean uiPreviewJournal;
    private boolean uiPreviewBarter;
    private boolean uiPreviewBook;
    private boolean uiPreviewInventory;
    private boolean uiPreviewCharacter;
    private boolean uiPreviewSpells;
    private boolean uiPreviewMap;
    private boolean uiPreviewMainMenu;
    private boolean uiPreviewSettings;
    private boolean uiPreviewSaveGame;
    private boolean uiPreviewCredits;
    private boolean uiPreviewDeath;
    private boolean uiPreviewVideo;
    private boolean uiPreviewAll;
    // Screenshot modes: "geo" draws 1px widget borders on gray (no
    // textures, no text); "gray" keeps real textures on a gray clear so
    // diffs ignore the backdrop. Both prefix their PNGs (geo-/gray-).
    private boolean uiPreviewGeo;
    private boolean uiPreviewGray;
    // "shots": one launch runs the all-screens tour twice, first in
    // geo mode, then in gray mode (same stage batch, pass-through).
    private boolean uiPreviewShots;
    // "overlap": textured UI with geo borders stroked on top in the
    // same frame, so geometry scaling drift shows against texture
    // edges. Captures prefix overlap- and take the golden gate.
    private boolean uiPreviewOverlap;
    // Golden-image gate for geo/gray captures (uitest/golden/): the
    // "goldens" arg updates the goldens instead of comparing.
    private boolean uiPreviewUpdateGoldens;
    private int uiGoldenFailures;
    private io.github.sosgames.engine.ui.GeometryBatch uiPreviewGeometryBatch;
    /** Avatar-only preview (launcher arg "avatar"): render just the player body on black, capture, exit. No world, sound, or UI. */
    private boolean avatarPreview;
    private float avatarPreviewYawDeg = 180f;
    private long avatarPreviewDeadlineNanos;
    private boolean avatarPreviewDone;
    private NpcMannequin avatarMannequin;
    private SceneNode avatarRoot;
    private PerspectiveCamera avatarCam;
    // Inventory avatar preview (own mannequin so the game body is untouched).
    private NpcMannequin previewMannequin;
    private SceneNode previewRoot;
    private PerspectiveCamera previewCam;
    private String previewWornSig = "";
    private boolean previewDumped;
    private static final com.badlogic.gdx.math.Matrix4 AVATAR_IDENTITY = new com.badlogic.gdx.math.Matrix4();
    private int uiPreviewAllStep;
    private int uiPreviewAllFrames;
    private int uiPreviewAllFramesPerScreen = 45;
    private static final int UI_ALL_NORMAL = 0;
    private static final int UI_ALL_BLACK = 1;
    private static final int UI_ALL_DIALOGUE = 2;
    private static final int UI_ALL_JOURNAL = 3;
    private static final int UI_ALL_BARTER = 4;
    private static final int UI_ALL_CHARACTER = 5;
    private static final int UI_ALL_BOOK = 6;
    private static final int UI_ALL_INVENTORY = 7;
    private static final int UI_ALL_PIECES = 8;
    private static final int UI_ALL_SPELLS = 9;
    private static final int UI_ALL_MAP = 10;
    private static final int UI_ALL_MAINMENU = 11;
    private static final int UI_ALL_SETTINGS = 12;
    private static final int UI_ALL_SAVEGAME = 13;
    private static final int UI_ALL_CREDITS = 14;
    private static final int UI_ALL_DEATH = 15;
    private static final int UI_ALL_VIDEO = 16;
    private static final int UI_ALL_LAST = UI_ALL_VIDEO;
    private long uiPreviewDeadlineNanos;
    private boolean uiPreviewDone;
    private static final long SHOT_GIVE_UP_NANOS = 240_000_000_000L;

    /** Launcher entry args: {@code cell <x> <y>}, {@code interior <name>},
     * {@code tp <tesX> <tesY> <tesZ> [yawDeg]}, or
     * {@code shot <tesX> <tesY> <tesZ> <yawDeg> <pitchDeg> [waitSeconds]}. Default is the census spawn. */
    public void setStartupArgs(String[] args) {
        startupArgs = args == null ? new String[0] : args;
        parseShotArgs();
        parseShotSeqArgs();
        parseTpArgs();
        parseUiPreviewArgs();
        parseAvatarPreviewArgs();
    }

    /** Teleport args: {@code tp <tesX> <tesY> <tesZ> [yawDeg]}. Feet position, exterior only. */
    private void parseTpArgs() {
        tpMode = false;
        if (shotMode || startupArgs.length < 4 || !"tp".equalsIgnoreCase(startupArgs[0])) {
            return;
        }
        try {
            tpTesX = Float.parseFloat(startupArgs[1]);
            tpTesY = Float.parseFloat(startupArgs[2]);
            tpTesZ = Float.parseFloat(startupArgs[3]);
            double yawRad = startupArgs.length >= 5
                ? Math.toRadians(Double.parseDouble(startupArgs[4])) : 0.0;
            System.arraycopy(new float[]{tpTesX, tpTesY, tpTesZ}, 0, doorArrivalPos, 0, 3);
            doorArrivalYaw = (float) Math.atan2(Math.sin(yawRad), -Math.cos(yawRad));
            // doorArrival itself is cleared by the initial requestLoad, so
            // frameCellCamera keys off tpMode and clears it once applied.
            tpMode = true;
            pendingWeatherMode = 1;
        } catch (NumberFormatException e) {
            Gdx.app.log("JVM-MW", "bad tp args, ignoring teleport");
        }
    }

    /** Avatar preview args: {@code avatar [yawDeg] [waitSeconds]}. Defaults: front view after 1s of idle. */
    private void parseAvatarPreviewArgs() {
        avatarPreview = startupArgs.length >= 1 && "avatar".equalsIgnoreCase(startupArgs[0]);
        if (!avatarPreview) {
            return;
        }
        long waitNanos = 1_000_000_000L;
        try {
            if (startupArgs.length >= 2) {
                avatarPreviewYawDeg = Float.parseFloat(startupArgs[1]);
            }
            if (startupArgs.length >= 3) {
                waitNanos = (long) (Double.parseDouble(startupArgs[2]) * 1_000_000_000d);
            }
        } catch (NumberFormatException e) {
            Gdx.app.log("JVM-MW", "bad avatar args, ignoring avatar preview");
            avatarPreview = false;
            return;
        }
        avatarPreviewDeadlineNanos = System.nanoTime() + waitNanos;
    }

    private void parseUiPreviewArgs() {
        uiPreview = startupArgs.length >= 1 && "ui".equalsIgnoreCase(startupArgs[0]);
        long waitNanos = 2_000_000_000L;
        boolean sawWait = false;
        if (uiPreview) {
            for (int i = 1; i < startupArgs.length; i++) {
                if ("black".equalsIgnoreCase(startupArgs[i])) {
                    uiPreviewBlack = true;
                } else if ("pieces".equalsIgnoreCase(startupArgs[i])) {
                    uiPreviewPieces = true;
                } else if ("dialogue".equalsIgnoreCase(startupArgs[i])) {
                    uiPreviewDialogue = true;
                } else if ("journal".equalsIgnoreCase(startupArgs[i])) {
                    uiPreviewJournal = true;
                } else if ("barter".equalsIgnoreCase(startupArgs[i])) {
                    uiPreviewBarter = true;
                } else if ("book".equalsIgnoreCase(startupArgs[i])) {
                    uiPreviewBook = true;
                } else if ("inventory".equalsIgnoreCase(startupArgs[i])) {
                    uiPreviewInventory = true;
                } else if ("character".equalsIgnoreCase(startupArgs[i])) {
                    uiPreviewCharacter = true;
                } else if ("spells".equalsIgnoreCase(startupArgs[i])) {
                    uiPreviewSpells = true;
                } else if ("map".equalsIgnoreCase(startupArgs[i])) {
                    uiPreviewMap = true;
                } else if ("mainmenu".equalsIgnoreCase(startupArgs[i])) {
                    uiPreviewMainMenu = true;
                } else if ("settings".equalsIgnoreCase(startupArgs[i])) {
                    uiPreviewSettings = true;
                } else if ("savegame".equalsIgnoreCase(startupArgs[i])) {
                    uiPreviewSaveGame = true;
                } else if ("credits".equalsIgnoreCase(startupArgs[i])) {
                    uiPreviewCredits = true;
                } else if ("death".equalsIgnoreCase(startupArgs[i])) {
                    uiPreviewDeath = true;
                } else if ("video".equalsIgnoreCase(startupArgs[i])) {
                    uiPreviewVideo = true;
                } else if ("all".equalsIgnoreCase(startupArgs[i]) || "cycle".equalsIgnoreCase(startupArgs[i])) {
                    uiPreviewAll = true;
                } else if ("shots".equalsIgnoreCase(startupArgs[i])) {
                    uiPreviewAll = true;
                    uiPreviewShots = true;
                    uiPreviewGeo = true;
                } else if ("overlap".equalsIgnoreCase(startupArgs[i])) {
                    uiPreviewAll = true;
                    uiPreviewOverlap = true;
                } else if ("geo".equalsIgnoreCase(startupArgs[i])) {
                    uiPreviewGeo = true;
                } else if ("gray".equalsIgnoreCase(startupArgs[i])) {
                    uiPreviewGray = true;
                } else if ("goldens".equalsIgnoreCase(startupArgs[i])) {
                    uiPreviewUpdateGoldens = true;
                } else {
                    try {
                        waitNanos = (long) (Double.parseDouble(startupArgs[i]) * 1_000_000_000d);
                        sawWait = true;
                    } catch (NumberFormatException e) {
                        // Keep the default wait.
                    }
                }
            }
        }
        if (uiPreviewAll) {
            long seconds = waitNanos / 1_000_000_000L;
            int frames = sawWait ? (int) Math.max(15, Math.min(240, seconds * 60)) : 45;
            uiPreviewAllFramesPerScreen = frames;
        }
        if (uiPreviewShots && !sawWait) {
            // Two tours in one launch: fewer settle frames per screen
            // keeps the whole command near twenty seconds.
            uiPreviewAllFramesPerScreen = 15;
        }
        uiPreviewDeadlineNanos = System.nanoTime() + waitNanos;
    }

    private void parseShotArgs() {
        shotMode = false;
        if (startupArgs.length < 6 || !"shot".equalsIgnoreCase(startupArgs[0])) {
            return;
        }
        try {
            shotTesX = Float.parseFloat(startupArgs[1]);
            shotTesY = Float.parseFloat(startupArgs[2]);
            shotTesZ = Float.parseFloat(startupArgs[3]);
            shotYaw = Float.parseFloat(startupArgs[4]);
            shotPitch = Float.parseFloat(startupArgs[5]);
            if (startupArgs.length >= 7) {
                shotWaitNanos = (long) (Double.parseDouble(startupArgs[6]) * 1_000_000_000d);
            }
            shotStartNanos = System.nanoTime();
            shotMode = true;
        } catch (NumberFormatException e) {
            Gdx.app.log("JVM-MW", "bad shot args, ignoring shot mode");
        }
    }

    private void parseShotSeqArgs() {
        if (startupArgs.length < 2 || !"shotseq".equalsIgnoreCase(startupArgs[0])) {
            return;
        }
        try {
            float waitSec = 4f;
            if (startupArgs.length >= 3) {
                waitSec = Float.parseFloat(startupArgs[2]);
            }
            for (String raw : Files.readAllLines(Path.of(startupArgs[1]))) {
                String line = raw.trim();
                if (line.isEmpty() || line.startsWith("#")) {
                    continue;
                }
                String[] p = line.split("\\s+");
                ShotStep s = new ShotStep();
                s.yaw = Float.NaN;
                s.pitch = Float.NaN;
                switch (p[0].toLowerCase()) {
                    case "tp" -> {
                        s.kind = 0;
                        s.x = Float.parseFloat(p[1]);
                        s.y = Float.parseFloat(p[2]);
                        s.z = Float.parseFloat(p[3]);
                        s.yaw = Float.parseFloat(p[4]);
                        s.pitch = Float.parseFloat(p[5]);
                        s.seconds = waitSec;
                    }
                    case "look" -> {
                        s.kind = 1;
                        s.yaw = Float.parseFloat(p[1]);
                        s.pitch = Float.parseFloat(p[2]);
                        s.seconds = waitSec;
                    }
                    case "zoom" -> {
                        s.kind = 3;
                        s.x = Float.parseFloat(p[1]);
                        s.seconds = waitSec;
                    }
                    case "cam" -> {
                        s.kind = 4;
                        s.x = Float.parseFloat(p[1]);
                        s.y = Float.parseFloat(p[2]);
                        s.z = Float.parseFloat(p[3]);
                        s.yaw = Float.parseFloat(p[4]);
                        s.pitch = Float.parseFloat(p[5]);
                        s.seconds = waitSec;
                    }
                    case "white" -> {
                        s.kind = 5;
                        s.x = Float.parseFloat(p[1]);
                        s.y = Float.parseFloat(p[2]);
                        s.seconds = waitSec;
                    }
                    case "walk" -> {
                        s.kind = 2;
                        s.x = Float.parseFloat(p[1]);
                        s.y = Float.parseFloat(p[2]);
                        s.seconds = Float.parseFloat(p[3]);
                        if (p.length >= 5) {
                            s.yaw = Float.parseFloat(p[4]);
                        }
                        if (p.length >= 6) {
                            s.pitch = Float.parseFloat(p[5]);
                        }
                    }
                    default -> throw new IllegalArgumentException("bad step: " + line);
                }
                shotSteps.add(s);
            }
            if (shotSteps.isEmpty() || shotSteps.get(0).kind != 0) {
                throw new IllegalArgumentException("first step must be tp");
            }
            ShotStep first = shotSteps.get(0);
            shotMode = true;
            shotSeq = true;
            thirdPerson = true;
            shotTesX = first.x;
            shotTesY = first.y;
            shotTesZ = first.z;
            shotYaw = first.yaw;
            shotPitch = first.pitch;
            shotWaitNanos = (long) (waitSec * 1_000_000_000d);
            shotStartNanos = System.nanoTime();
            // Watchdog: shotseq probes must always exit on their own
            // (about a 30 s cap), even if ready never latches.
            Thread watchdog = new Thread(() -> {
                try {
                    Thread.sleep(25_000);
                } catch (InterruptedException ignored) {
                }
                System.out.println("SHOTSEQ WATCHDOG exit");
                Runtime.getRuntime().exit(0);
            });
            watchdog.setDaemon(true);
            watchdog.start();
        } catch (Exception e) {
            System.err.println("bad shotseq args, ignoring shotseq: " + e.getMessage());
            shotSteps.clear();
            shotSeq = false;
            shotMode = false;
        }
    }

    /** Applies the next sequence step. False means the sequence is finished and the app has exited. */
    private boolean advanceShotStep(long now) {
        shotStepIndex++;
        shotStartNanos = now;
        if (shotStepIndex >= shotSteps.size()) {
            shotDone = true;
            Gdx.app.log("JVM-MW", "shotseq done");
            Gdx.app.exit();
            return false;
        }
        ShotStep s = shotSteps.get(shotStepIndex);
        shotWalk = false;
        shotWalkArrived = false;
        shotDeadlineNanos = -1;
        switch (s.kind) {
            case 0 -> {
                shotTesX = s.x;
                shotTesY = s.y;
                shotTesZ = s.z;
                shotYaw = s.yaw;
                shotPitch = s.pitch;
                shotCamActive = false;
            }
            case 3 -> {
                camDist = s.x;
            }
            case 5 -> {
                io.github.jvmmw.debug.DebugVars.whiteBackground = s.x != 0f;
                io.github.jvmmw.debug.DebugVars.whiteShadows = s.y != 0f;
            }
            case 4 -> {
                shotCamX = s.x;
                shotCamY = s.y;
                shotCamZ = s.z;
                shotCamYaw = s.yaw;
                shotCamPitch = s.pitch;
                shotCamActive = true;
            }
            case 1 -> {
                shotYaw = s.yaw;
                shotPitch = s.pitch;
            }
            case 2 -> {
                shotWalk = true;
                shotWalkTesX = s.x;
                shotWalkTesY = s.y;
                if (!Float.isNaN(s.yaw)) {
                    shotYaw = s.yaw;
                }
                if (!Float.isNaN(s.pitch)) {
                    shotPitch = s.pitch;
                }
                shotDeadlineNanos = now + (long) (s.seconds * 1_000_000_000d);
            }
            default -> {
            }
        }
        return true;
    }

    private String startupLoadKey() {
        if (shotMode) {
            return EXT_PREFIX + LandRecord.cellGrid(shotTesX) + "," + LandRecord.cellGrid(shotTesY);
        }
        if (tpMode) {
            return EXT_PREFIX + LandRecord.cellGrid(tpTesX) + "," + LandRecord.cellGrid(tpTesY);
        }
        try {
            if (startupArgs.length >= 3 && "cell".equalsIgnoreCase(startupArgs[0])) {
                int gx = Integer.parseInt(startupArgs[1]);
                int gy = Integer.parseInt(startupArgs[2]);
                return EXT_PREFIX + gx + "," + gy;
            }
            if (startupArgs.length >= 2 && "interior".equalsIgnoreCase(startupArgs[0])) {
                return CELL_PREFIX + startupArgs[1];
            }
        } catch (NumberFormatException e) {
            Gdx.app.log("JVM-MW", "bad startup cell args, spawning at census");
        }
        return EXT_PREFIX + TestData.TOWN_GRID_X + "," + TestData.TOWN_GRID_Y;
    }

    /** Debug entry modes bypass menu + chargen (spec section 4.1). */
    private boolean hasStartupCellArg() {
        return startupArgs.length >= 2
            && ("cell".equalsIgnoreCase(startupArgs[0])
                || "interior".equalsIgnoreCase(startupArgs[0]));
    }

    @Override
    public void create() {
        RingBufferLogger.install(logBuffer);
        if (!avatarPreview) {
            BulletWorld.initNatives();
        }
        camera = new PerspectiveCamera(50f, Gdx.graphics.getWidth(), Gdx.graphics.getHeight());
        camera.near = 1f;
        camera.far = 8000f;
        renderer = new ForwardRenderer();
        renderer.profiler = profiler;
        if (!uiPreview && !avatarPreview) {
            try {
                audio = AudioBox.createDefault();
            } catch (RuntimeException e) {
                audio = null;
            }
        }
        if (!avatarPreview) {
            buildUi();
        }
        // Content parse is lazy via mergedContent() on the cell-parse
        // worker; Lua/MWScript init finishes from render() once it lands
        // (finishContentInit), so create() returns and frames draw while
        // the parse runs instead of a black window until it completes.
        if (DebugVars.loadOmwSave != null && !DebugVars.loadOmwSave.isBlank()) {
            // Read-only .omwsave import: convert in memory and boot
            // straight into the character (no save file is written).
            try {
                var converted = io.github.jvmmw.save.OmwSaveConverter.convert(
                    java.nio.file.Path.of(DebugVars.loadOmwSave.trim()), TestData.esmPath(),
                    settingsStore == null ? null : luaContentFiles());
                pendingOmwSnapshot = converted.snapshot();
                pendingOmwCstaRemainders = converted.cellRemainders();
                pendingOmwRefScriptLocals = converted.refScriptLocals();
                pendingOmwLuaInputWindow = converted.luaInputWindow();
                if (pendingOmwSnapshot != null && pendingOmwCstaRemainders != null) {
                    pendingOmwSnapshot = pendingOmwSnapshot.withCellRemainders(
                        pendingOmwCstaRemainders);
                }
                if (pendingOmwSnapshot != null && pendingOmwRefScriptLocals != null) {
                    var hlocMapped = io.github.jvmmw.save.HlocLocalsSink.map(
                        pendingOmwRefScriptLocals,
                        entry -> {
                            try {
                                if (luaEsm == null || entry.refId() == null) {
                                    return null;
                                }
                                var npc = luaEsm.npcs.get(entry.refId());
                                if (npc != null && npc.scriptId != null
                                        && !npc.scriptId.isBlank()) {
                                    return npc.scriptId;
                                }
                                var cre = luaEsm.creatures.get(entry.refId());
                                if (cre != null && cre.scriptId != null
                                        && !cre.scriptId.isBlank()) {
                                    return cre.scriptId;
                                }
                                var obj = luaEsm.objects.get(entry.refId());
                                return obj != null && obj.scriptId != null
                                    && !obj.scriptId.isBlank() ? obj.scriptId : null;
                            } catch (Exception ignored) {
                                return null;
                            }
                        },
                        pendingOmwCstaRemainders);
                    if (!hlocMapped.isEmpty()) {
                        pendingOmwSnapshot = pendingOmwSnapshot.withScriptLocals(hlocMapped);
                    }
                }
                if (pendingOmwSnapshot != null && pendingOmwLuaInputWindow != null) {
                    try {
                        var decodedLua = io.github.jvmmw.save.LuaInputWindowDecoder
                            .decode(pendingOmwLuaInputWindow);
                        pendingOmwLuaDecoded = decodedLua;
                        java.util.Map<String, Object> mergedLua = new java.util.LinkedHashMap<>(
                            pendingOmwSnapshot.luaState());
                        java.util.Map<String, Object> glob = new java.util.LinkedHashMap<>();
                        if (mergedLua.get("global") instanceof java.util.Map<?, ?> existing) {
                            for (java.util.Map.Entry<?, ?> e : existing.entrySet()) {
                                glob.put(String.valueOf(e.getKey()), e.getValue());
                            }
                        }
                        // Batch BB: carry sim-time/last-generated slots
                        // (keys = LuaStateSection.KEY_SIMULATION_TIME /
                        // KEY_LAST_GENERATED_REF; class is package-private).
                        for (String slotKey : new String[] {
                                "_simulationTime", "_lastGeneratedRef"}) {
                            if (decodedLua.luaState().containsKey(slotKey)) {
                                mergedLua.put(slotKey, decodedLua.luaState().get(slotKey));
                            }
                        }
                        if (decodedLua.luaState().get("global")
                                instanceof java.util.Map<?, ?> decoded) {
                            for (java.util.Map.Entry<?, ?> e : decoded.entrySet()) {
                                glob.put(String.valueOf(e.getKey()), e.getValue());
                            }
                        }
                        // Batch BA: per-ref locals decode + RefNum remap.
                        java.util.Map<String, Object> localStates =
                            new java.util.LinkedHashMap<>();
                        if (io.github.jvmmw.save.RefLuaScriptsDecoder
                                .decode(pendingOmwLuaInputWindow).luaState().get("local")
                                instanceof java.util.Map<?, ?> locals) {
                            for (java.util.Map.Entry<?, ?> e : locals.entrySet()) {
                                localStates.put(String.valueOf(e.getKey()), e.getValue());
                            }
                        }
                        java.util.List<String> currentContent = settingsStore == null
                            ? null : luaContentFiles();
                        java.util.List<String> saveContent =
                            pendingOmwSnapshot.header().contentFiles();
                        if (!glob.isEmpty()) {
                            Object remapped = io.github.jvmmw.save.LuaRefNumRemap
                                .remap(glob, saveContent, currentContent).value();
                            mergedLua.put("global", remapped);
                        }
                        if (!localStates.isEmpty()) {
                            Object remapped = io.github.jvmmw.save.LuaRefNumRemap
                                .remap(localStates, saveContent, currentContent).value();
                            mergedLua.put("local", remapped);
                        }
                        if (mergedLua.containsKey("global") || mergedLua.containsKey("local")
                                || mergedLua.containsKey("_simulationTime")
                                || mergedLua.containsKey("_lastGeneratedRef")) {
                            pendingOmwSnapshot = pendingOmwSnapshot.withLuaState(mergedLua);
                        }
                    } catch (Exception ignored) {
                        // Fail-open: converted snapshot keeps prior luaState.
                    }
                }
                for (String note : converted.notes()) {
                    Gdx.app.log("JVM-MW", "omw load: " + note);
                }
            } catch (Exception e) {
                Gdx.app.log("JVM-MW", "openmw save load failed, normal boot: " + e.getMessage());
                DebugVars.loadOmwSave = "";
            }
        }
        chargenBoot = !uiPreview && !avatarPreview && !shotMode && !tpMode && !hasStartupCellArg()
            && !DebugVars.quickSquare
            && (DebugVars.loadOmwSave == null || DebugVars.loadOmwSave.isBlank());
        if (DebugVars.quickSquare && !tpMode && !shotMode && !hasStartupCellArg()
                && !uiPreview && !avatarPreview) {
            // Square spawn through the tp path at the Seyda Neen town
            // square: the normal arrival-door pick lands in the walled
            // Census office yard instead.
            tpTesX = -11400f;
            tpTesY = -70800f;
            tpTesZ = 300f;
            System.arraycopy(new float[]{tpTesX, tpTesY, tpTesZ}, 0, doorArrivalPos, 0, 3);
            doorArrivalYaw = (float) Math.PI;
            tpMode = true;
            pendingWeatherMode = 1;
        }
        if (uiPreview) {
            setupUiPreview();
        } else if (avatarPreview) {
            setupAvatarPreview();
        } else if (chargenBoot) {
            // J-1: menu before world; census pair loads behind it.
            chargenActive = true;
            requestLoad(CELL_PREFIX + TestData.CENSUS_CELL, false);
            pushChargenScreen(loadingScreen);
            pushChargenScreen(mainMenuScreen);
            // Intro cinematic over the menu (upstream plays it at
            // boot; any key or click skips to the menu beneath).
            tryPlayVideo("Video/mw_intro.bik");
        } else {
            requestLoad(startupLoadKey(), false);
        }
        InputAdapter look = new InputAdapter() {
            @Override
            public boolean keyDown(int keycode) {
                if ((keycode == Input.Keys.TAB || keycode == Input.Keys.LEFT
                        || keycode == Input.Keys.RIGHT || keycode == Input.Keys.UP
                        || keycode == Input.Keys.DOWN || keycode == Input.Keys.ENTER
                        || keycode == Input.Keys.NUMPAD_ENTER || keycode == Input.Keys.SPACE)
                        && uiStack != null
                        && uiStack.handleNavigationKey(keycode,
                            Gdx.input.isKeyPressed(Input.Keys.SHIFT_LEFT)
                                || Gdx.input.isKeyPressed(Input.Keys.SHIFT_RIGHT))) {
                    return true;
                }
                if (keycode == Input.Keys.ESCAPE) {
                    if (handleEscapeKey()) {
                        return true;
                    }
                    if (isLoading()) {
                        Gdx.input.setCursorCatched(false);
                    } else if (Gdx.input.isCursorCatched()) {
                        Gdx.input.setCursorCatched(false);
                    } else {
                        syncCatchCursor();
                    }
                    return true;
                }
                if (keycode == Input.Keys.F3) {
                    debugSnapshot();
                    return true;
                }
                if (keycode == Input.Keys.PRINT_SCREEN) {
                    screenshotRequested = true;
                    return true;
                }
                if (keycode == Input.Keys.F5) {
                    // Owner decision U-8 (docs/open-decisions.md): F5
                    // quicksaves like the original game; the debug
                    // toggles moved to the F11 debug window.
                    quickSaveNow();
                    return true;
                }
                if (keycode == Input.Keys.F9) {
                    // Owner decision U-8: F9 quickloads like the original.
                    quickLoadNow();
                    return true;
                }
                if (keycode == Input.Keys.F11) {
                    toggleDebugWindow();
                    return true;
                }
                if (keycode == Input.Keys.F10) {
                    toggleSettingsOverlay();
                    return true;
                }
                if (keycode == Input.Keys.F1) {
                    openQuickKeys();
                    return true;
                }
                if (keycode == Input.Keys.R) {
                    if (cellBuilder != null && !isLoading()) {
                        String msg = cellBuilder.commandEscort(eye, lookDir);
                        Gdx.app.log("JVM-MW", msg == null ? "escort none in range" : msg);
                    }
                    return true;
                }
                if (keycode == Input.Keys.F) {
                    attackHeldKey = true;
                    attackFromKey = true;
                    if (cellBuilder != null && !isLoading() && uiStack != null
                        && "-".equals(uiStack.currentName())) {
                        playerAttack();
                    }
                    return true;
                }
                if (keycode == Input.Keys.G) {
                    if (!castKeyHeld) {
                        castKeyHeld = true;
                        castSelectedSpell();
                    }
                    return true;
                }
                if (keycode == Input.Keys.H) {
                    cycleSpellSelected();
                    return true;
                }
                if (QuickKeyDispatch.slotForKeyCode(keycode) >= 0 && !isLoading() && uiStack != null
                        && "-".equals(uiStack.currentName())) {
                    // Digit quickkeys (bindingsmanager.cpp:277-286 @ f4bec41).
                    dispatchQuickKey(keycode);
                    return true;
                }
                if (keycode == Input.Keys.V) {
                    togglePov();
                    return true;
                }
                if (keycode == Input.Keys.E) {
                    if (!isLoading() && uiStack != null
                        && ("loot".equals(uiStack.currentName())
                            || "inventory".equals(uiStack.currentName())
                            || "dialogue".equals(uiStack.currentName())
                            || "barter".equals(uiStack.currentName())
                            || "book".equals(uiStack.currentName())
                            || "journal".equals(uiStack.currentName())
                            || "character".equals(uiStack.currentName()))) {
                        uiStack.pop();
                        return true;
                    }
                    // Batch-next20 slice 1: one scanE pass drives the whole
                    // E chain (worldimp.cpp:1703-1727 @ f4bec41 single
                    // nearest focus). Batch-next21 slice 1: corpse loot
                    // joins the winners 1-5 scripted precedent — order is
                    // dialogue/book, scripted, corpse loot, default
                    // (player.cpp:207 queue + worldbindings.cpp:256-266
                    // gate @ f4bec41: activation queues OnActivate only,
                    // the standard loot action runs through the gate).
                    if (cellBuilder != null && !isLoading()) {
                        io.github.jvmmw.render.CellSceneBuilder.EPick pick =
                            cellBuilder.scanE(eye, lookDir);
                        // OpenMW npc.cpp:850-862, creature.cpp:461-467 and
                        // book.cpp:55-71 @ f4bec41: a werewolf player cannot
                        // activate NPCs, creatures, or books (the WolfNPC /
                        // WolfItem sounds have no Java play site here).
                        if (playerStats.isWerewolf()
                                && (pick.winner == 1 || pick.winner == 6
                                    || (pick.winner == 4 && pick.book != null))) {
                            queueMessage("#{sWerewolfRefusal}");
                            return true;
                        }
                        // OpenMW npc.cpp:884-898 @ f4bec41: knocked-down
                        // and sneaking opens take the pickpocket pane;
                        // combat refuses; a werewolf target stays silent.
                        if (pick.winner == 1 && pick.npc != null && cellBuilder != null) {
                            io.github.jvmmw.actor.PickpocketGate.Outcome outcome =
                                io.github.jvmmw.actor.PickpocketGate.decide(
                                    cellBuilder.actorKnockedDown(pick.npc.id), playerSneaking,
                                    cellBuilder.actorInCombatWithPlayer(pick.npc.id),
                                    cellBuilder.actorWerewolf(pick.npc.id));
                            switch (outcome) {
                                case OPEN_KNOCKED_DOWN -> {
                                    if (openPickpocketPane(pick.npc, true)) {
                                        return true;
                                    }
                                }
                                case OPEN_SNEAKING -> {
                                    if (openPickpocketPane(pick.npc, false)) {
                                        return true;
                                    }
                                }
                                case COMBAT_REFUSAL -> {
                                    queueMessage("#{sActorInCombat}");
                                    return true;
                                }
                                case SILENT -> {
                                    return true;
                                }
                                case TALK -> {
                                }
                            }
                        }
                        if (DebugVars.dialogue && pick.winner == 1 && pick.npc != null) {
                            openDialogue(pick.npc);
                            return true;
                        }
                        if (pick.winner == 1 && pick.npc == null && pick.ref != null && loadedCell != null) {
                            io.github.jvmmw.esm.EsmCreature carrier = loadedCell.creatures.get(
                                pick.ref.refId.toLowerCase(java.util.Locale.ROOT));
                            // creature.cpp:474-492 @ f4bec41: alive and not knocked
                            // down talks regardless of travel service; dead
                            // creatures arrive as corpse picks (winner 6).
                            if (carrier != null && (cellBuilder == null
                                    || !cellBuilder.actorKnockedDown(carrier.id))) {
                                openDialogue(carrier);
                                return true;
                            }
                        }
                        if (pick.winner == 4 && pick.book != null) {
                            openWorldBook(pick.book);
                            return true;
                        }
                        io.github.jvmmw.esm.CellRef looked = pick.ref;
                        // Lua OnActivate queue (luamanagerimp.cpp:87-90 @ f4bec41).
                        if (looked != null && luaHost != null && luaHandles != null) {
                            long lookedHandle = luaHandles.registerRef(looked);
                            String lookedKey = luaHandles.keyOfHandle(lookedHandle);
                            if (lookedKey != null) {
                                luaHost.objectActivated(lookedKey, "player");
                            }
                        }
                        // OpenMW refdata.cpp:284-295 @ f4bec41: a suppressed ref
                        // buffers the activation (OnActivate|Buffered set) and
                        // only the script runs; the standard action never fires.
                        if (looked != null && !looked.activate()) {
                            if (mwActivation != null) {
                                mwActivation.tryScriptedActivation(looked);
                            }
                            // Batch-next21 slice 1 (A4 completion): a
                            // scripted Activate re-enters the standard
                            // action via activateRef's lastOpenedContainer;
                            // open that pane instead of dropping it.
                            ContainerOpen.Placed scriptOpened =
                                cellBuilder.consumeOpenedContainer();
                            if (scriptOpened != null) {
                                openLootPane(scriptOpened);
                            }
                            ItemTake.Placed scriptBook = cellBuilder.consumeOpenedBook();
                            if (scriptBook != null) {
                                openWorldBook(scriptBook);
                            }
                            if (scriptOpened != null || scriptBook != null || pick.winner != 6) {
                                return true;
                            }
                            // Script handled nothing for a corpse: fall
                            // through to the standard corpse loot below.
                        }
                        if (looked != null && mwActivation != null
                                && mwActivation.tryScriptedActivation(looked)) {
                            ContainerOpen.Placed scriptOpened =
                                cellBuilder.consumeOpenedContainer();
                            if (scriptOpened != null) {
                                openLootPane(scriptOpened);
                            }
                            ItemTake.Placed scriptBook = cellBuilder.consumeOpenedBook();
                            if (scriptBook != null) {
                                openWorldBook(scriptBook);
                            }
                            if (scriptOpened != null || scriptBook != null || pick.winner != 6) {
                                return true;
                            }
                        }
                        if (pick.winner == 6 && pick.corpsePlaced != null) {
                            openLootPane(pick.corpsePlaced);
                            return true;
                        }
                        String msg = cellBuilder.activateFromEPick(pick);
                        Gdx.app.log("JVM-MW", msg == null ? "activate none in range" : msg);
                        DoorSwing.InteriorTeleport dest = cellBuilder.doors.consumeInteriorTeleport();
                        if (dest != null) {
                            pendingWeatherMode = 1;
                            if (dest.destCell.isEmpty()) {
                                startExteriorTeleport(dest);
                            } else {
                                startInteriorTeleport(dest);
                            }
                        }
                        ContainerOpen.Placed opened = cellBuilder.consumeOpenedContainer();
                        if (opened != null) {
                            openLootPane(opened);
                        }
                        ItemTake.Placed openedBook = cellBuilder.consumeOpenedBook();
                        if (openedBook != null) {
                            openWorldBook(openedBook);
                        }
                        io.github.jvmmw.render.BedActivation.Decision bedSleep =
                            cellBuilder.consumeBedSleep();
                        if (bedSleep != null
                                && bedSleep.kind() == io.github.jvmmw.render.BedActivation.Kind.SLEEP) {
                            boolean blocked = false;
                            if (bedSleep.owned() && DebugVars.crime) {
                                boolean seen = commitCrime(
                                    io.github.jvmmw.actor.CrimeRules.SLEEPING_IN_OWNED_BED,
                                    crimeNpcRecord(bedSleep.owner()), bedSleep.faction(), 0, false);
                                if (seen) {
                                    queueMessage("#{sNotifyMessage64}");
                                    blocked = true;
                                }
                            }
                            if (!blocked) {
                                openWaitDialog(bedSleep.bedId());
                            }
                        }
                        ItemUnit takenUnit = cellBuilder.consumeTakenItemUnit();
                        if (takenUnit != null) {
                            crimeRecordGroundTake(takenUnit);
                            playerStore.add(takenUnit, takenUnit.getCount(), playerMaxCharge());
                        }
                    }
                    return true;
                }
                if (keycode == Input.Keys.T) {
                    // OpenMW A_Rest (bindingsmanager.cpp:274 @ f4bec41): no GUI mode open.
                    if (!isLoading() && uiStack != null && !uiStack.modalOpen() && !chargenActive) {
                        openWaitDialog(null);
                    }
                    return true;
                }
                if (keycode == Input.Keys.C) {
                    if (!isLoading() && uiStack != null) {
                        if ("character".equals(uiStack.currentName())) {
                            uiStack.pop();
                        } else if ("-".equals(uiStack.currentName())) {
                            openCharacterPane();
                        }
                    }
                    return true;
                }
                if (keycode == Input.Keys.TAB) {
                    if (!isLoading() && uiStack != null) {
                        if ("inventory".equals(uiStack.currentName())) {
                            uiStack.pop();
                        } else if ("-".equals(uiStack.currentName())) {
                            openInventoryPane();
                        }
                    }
                    return true;
                }
                if (keycode == Input.Keys.GRAVE) {
                    if (!isLoading() && uiStack != null) {
                        if ("console".equals(uiStack.currentName())) {
                            uiStack.pop();
                        } else if ("-".equals(uiStack.currentName()) && consoleScreen != null) {
                            uiStack.push(consoleScreen);
                            consoleScreen.focusCommandField();
                        }
                    }
                    return true;
                }
                if (keycode == Input.Keys.J) {
                    if (!isLoading() && uiStack != null) {
                        if ("journal".equals(uiStack.currentName())) {
                            uiStack.pop();
                        } else if ("-".equals(uiStack.currentName())) {
                            openJournalPane();
                        }
                    }
                    return true;
                }
                if (keycode == Input.Keys.M) {
                    if (!isLoading() && uiStack != null) {
                        if ("map".equals(uiStack.currentName())) {
                            uiStack.pop();
                        } else if ("-".equals(uiStack.currentName())) {
                            openMapPane();
                        }
                    }
                    return true;
                }
                if (keycode == Input.Keys.LEFT_BRACKET) {
                    stepHour(-(Gdx.input.isKeyPressed(Input.Keys.SHIFT_LEFT)
                        || Gdx.input.isKeyPressed(Input.Keys.SHIFT_RIGHT) ? 2f : 0.25f));
                    return true;
                }
                if (keycode == Input.Keys.RIGHT_BRACKET) {
                    stepHour(Gdx.input.isKeyPressed(Input.Keys.SHIFT_LEFT)
                        || Gdx.input.isKeyPressed(Input.Keys.SHIFT_RIGHT) ? 2f : 0.25f);
                    return true;
                }
                return false;
            }

            @Override
            public boolean keyUp(int keycode) {
                if (keycode == Input.Keys.G) {
                    castKeyHeld = false;
                }
                if (keycode == Input.Keys.F) {
                    attackHeldKey = false;
                    drawNoAmmoLogged = false;
                    if (drawingRanged && drawFromKey) {
                        releaseShot();
                    }
                }
                return false;
            }

            @Override
            public boolean scrolled(float amountX, float amountY) {
                // Wheel dollies only in mouse-look. With a pane open or
                // the cursor free, the wheel belongs to the stage (the
                // debug window and every pane scroll from it).
                if ((uiStack != null && uiStack.modalOpen()) || !Gdx.input.isCursorCatched()) {
                    return false;
                }
                if (thirdPerson) {
                    camDist = Math.max(96f, Math.min(2048f, camDist + amountY * 64f));
                    return true;
                }
                boolean shift = Gdx.input.isKeyPressed(Input.Keys.SHIFT_LEFT)
                    || Gdx.input.isKeyPressed(Input.Keys.SHIFT_RIGHT);
                scrollAccum += amountY * (shift ? 10f : 1f);
                return true;
            }
        };
        InputAdapter lockOnClick = new InputAdapter() {
            @Override
            public boolean touchDown(int screenX, int screenY, int pointer, int button) {
                if (isLoading() || (uiStack != null && uiStack.modalOpen())) {
                    return false;
                }
                if (Gdx.input.isCursorCatched()) {
                    if (button == Input.Buttons.LEFT) {
                        attackHeldMouse = true;
                        attackFromKey = false;
                        if (cellBuilder != null && uiStack != null
                            && "-".equals(uiStack.currentName())) {
                            playerAttack();
                        }
                    }
                    return button == Input.Buttons.LEFT;
                }
                if (button != Input.Buttons.LEFT) {
                    return false;
                }
                Vector2 at = stage.screenToStageCoordinates(tmpScreen.set(screenX, screenY));
                if (stage.hit(at.x, at.y, true) != null) {
                    return false;
                }
                syncCatchCursor();
                return true;
            }

            @Override
            public boolean touchUp(int screenX, int screenY, int pointer, int button) {
                if (button == Input.Buttons.LEFT) {
                    attackHeldMouse = false;
                    drawNoAmmoLogged = false;
                    if (drawingRanged && !drawFromKey) {
                        releaseShot();
                    }
                }
                return false;
            }
        };
        if (!avatarPreview) {
            Gdx.input.setInputProcessor(new InputMultiplexer(look, lockOnClick, stage));
        }
        Gdx.input.setCursorCatched(false);
    }

    public void setWindowFocused(boolean focused) {
        windowFocused = focused;
        if (!focused) {
            recordSavedLook();
        }
        if (!focused && Gdx.input != null) {
            Gdx.input.setCursorCatched(false);
        } else if (focused) {
            // Defer warp+catch to the next rendered frame: GLFW can
            // ignore a cursor warp issued inside the focus callback
            // itself, leaving the entry-point delta to leak.
            focusRegainedPending = true;
        }
    }

    /** Alt-tab and minimize release the pointer lock; regain it on return
     * when world mouse-look owns the cursor (no modal, not loading). */
    private boolean focusRegainedPending;
    /** Look direction recorded at every tab-out; restored exactly on
     *  tab-in, refreshed each tab-out. */
    private float savedLookYaw;
    private float savedLookPitch;
    private boolean hasSavedLook;

    private void recordSavedLook() {
        savedLookYaw = yaw;
        savedLookPitch = pitch;
        hasSavedLook = true;
    }

    private boolean recatchCursorIfWorldLook() {
        if (Gdx.input == null || stage == null || uiPreview || avatarPreview) {
            return false;
        }
        if ((uiStack != null && uiStack.modalOpen()) || isLoading()) {
            return false;
        }
        syncCatchCursor();
        return true;
    }

    /**
     * Catch with a synced baseline: warp the cursor to the window
     * center while still uncaptured, so the input layer's position
     * baseline resets exactly there. Windows focus events tell us
     * precisely when focus returns; syncing on that event discards
     * all outside travel with no frame counting and no dead time.
     */
    private void syncCatchCursor() {
        Gdx.input.setCursorPosition(Gdx.graphics.getWidth() / 2, Gdx.graphics.getHeight() / 2);
        Gdx.input.setCursorCatched(true);
    }

    private boolean isCellKey(String key) {
        return key != null && (key.startsWith(CELL_PREFIX) || key.startsWith(EXT_PREFIX));
    }

    private boolean isLoading() {
        return cellStepping || isCellKey(pendingKey) || luaAttachPending();
    }

    /** True for loggable MWScript messages; find-failures only once each. */
    private boolean firstMwFindFailure(String msg) {
        return msg == null || !msg.startsWith("Failed to find an instance of object ")
                || mwFindFailureSeen.add(msg);
    }

    private void requestLoad(String key, boolean keepAuto) {
        bootCatchPending = true;
        cancelWalkLoad();
        cancelCellParse();
        doorArrival = false;
        keepEye = false;
        pendingKey = key;
        luaAttachQueue.clear();
        luaAttachIndex = 0;
        luaAttachDone = 0;
        luaAttachTotal = 0;
        luaAttachExteriorPending = false;
        loadHeartbeatStartNs = 0;
        loadHeartbeatLastNs = 0;
        pendingKeepAuto = keepAuto;
        pendingVisibleFrames = 0;
        cellStepping = false;
        lastError = "";
        currentVfs = key.startsWith(CELL_PREFIX) ? key.substring(CELL_PREFIX.length())
            : key.startsWith(EXT_PREFIX) ? key.substring(EXT_PREFIX.length()) : key;
        if (!keepAuto) {
            autoCycling = false;
        }
        if (isCellKey(key)) {
            PerfTrace.finishLoad();
            PerfTrace.beginLoad(currentVfs);
            startCellParse(key);
        }
    }

    private void cancelCellParse() {
        cellParseGen.incrementAndGet();
        cellParsed = null;
        cellParseError = null;
    }

    /** ESM read and record parse, then mesh/texture/land CPU prep. Not the GL thread. */
    private void startCellParse(String key) {
        int gen = cellParseGen.incrementAndGet();
        cellParsed = null;
        cellParseError = null;
        Thread worker = new Thread(() -> {
            try {
                long parseStart = System.nanoTime();
                EsmFile.LoadedCell cell = parseCellKey(key);
                PerfTrace.add("load.parse", System.nanoTime() - parseStart);
                AssetPrep.prefetch(cell);
                if (gen == cellParseGen.get()) {
                    cellParsed = cell;
                    cellParsedGen = gen;
                }
            } catch (Exception e) {
                if (gen == cellParseGen.get()) {
                    cellParseError = e.getMessage() == null ? e.toString() : e.getMessage();
                    cellParseErrorGen = gen;
                    Gdx.app.error("JVM-MW", "cell parse " + key, e);
                }
            }
        }, "cell-parse");
        worker.setDaemon(true);
        worker.start();
    }

    /**
     * Session merged content load (multi-plugin S2): discover enabled
     * files in saved order, validate masters (abort naming violations,
     * esmloader.cpp:50-55 @ f4bec41), then loadAllPaths later-wins.
     * Lazy so UI-preview boots never pay it. Null only after abort.
     */
    // Synchronized: the cell-parse worker and the render thread can both
    // reach the lazy load now that create() no longer preloads it.
    private synchronized EsmFile mergedContent() {
        EsmFile merged = mergedContent;
        if (merged != null) {
            return merged;
        }
        java.util.List<PluginLoadOrder.Plugin> discovered = discoverContentPlugins();
        java.util.List<String> saved = savedContentNames();
        java.util.List<PluginLoadOrder.Plugin> display =
            PluginLoadOrder.mergeSavedOrder(discovered, saved);
        java.util.List<PluginLoadOrder.Plugin> enabled = new java.util.ArrayList<>();
        if (saved.isEmpty()) {
            enabled.addAll(display);
        } else {
            java.util.Set<String> enabledNames = new java.util.LinkedHashSet<>();
            for (String name : saved) {
                if (name != null && !name.isBlank()) {
                    enabledNames.add(name.toLowerCase(java.util.Locale.ROOT));
                }
            }
            for (PluginLoadOrder.Plugin plugin : display) {
                if (enabledNames.contains(plugin.name().toLowerCase(java.util.Locale.ROOT))) {
                    enabled.add(plugin);
                }
            }
            for (String name : enabledNames) {
                boolean found = false;
                for (PluginLoadOrder.Plugin plugin : discovered) {
                    if (plugin.name().equalsIgnoreCase(name)) {
                        found = true;
                        break;
                    }
                }
                if (!found) {
                    Gdx.app.log("JVM-MW", "Saved content file not found, skipped: " + name);
                }
            }
        }
        enabled.removeIf(plugin -> !isLoadableContentKind(plugin.name()));
        PluginLoadOrder.Validation validation = PluginLoadOrder.validate(enabled);
        if (!validation.isValid()) {
            StringBuilder problems = new StringBuilder();
            for (PluginLoadOrder.Violation violation : validation.violations()) {
                if (problems.length() > 0) {
                    problems.append("; ");
                }
                problems.append(violation.kind()).append(' ')
                    .append(violation.plugin()).append(" <- ").append(violation.master());
            }
            contentLoadError = validation.violations().size() + " load-order problem(s): " + problems;
            Gdx.app.error("JVM-MW", "Cannot load content: " + contentLoadError);
            Gdx.app.exit();
            return null;
        }
        java.util.Map<String, java.nio.file.Path> pathsByName = contentPathsByName();
        java.util.List<java.nio.file.Path> ordered = new java.util.ArrayList<>();
        java.util.List<String> orderedNames = new java.util.ArrayList<>();
        for (PluginLoadOrder.Plugin plugin : enabled) {
            java.nio.file.Path path = pathsByName.get(
                plugin.name().toLowerCase(java.util.Locale.ROOT));
            if (path == null) {
                Gdx.app.log("JVM-MW", "Content file vanished during discovery, skipped: " + plugin.name());
                continue;
            }
            ordered.add(path);
            orderedNames.add(plugin.name());
        }
        if (ordered.isEmpty()) {
            ordered.add(TestData.esmPath());
            orderedNames.add(TestData.esmPath().getFileName().toString());
        }
        orderedContentNames = java.util.List.copyOf(orderedNames);
        merged = EsmFile.loadAllPaths(ordered);
        logUnknownSubrecords(merged);
        mergedContent = merged;
        io.github.jvmmw.debug.ProbeContent.bind(merged);
        io.github.jvmmw.render.GpuCache.bindContent(merged);
        Gdx.app.log("JVM-MW", "Loaded " + ordered.size() + " content files in load order: " + orderedNames);
        return merged;
    }

    /**
     * Summarize strict unknown-subrecord tags by count (descending). The
     * raw list can hold one entry per offending record (five figures on
     * a full mod load), which floods the console as one huge line.
     */
    private static void logUnknownSubrecords(EsmFile merged) {
        if (merged.unknownSubrecords.isEmpty()) {
            return;
        }
        java.util.Map<String, Integer> counts = new java.util.HashMap<>();
        for (String tag : merged.unknownSubrecords) {
            counts.merge(tag, 1, Integer::sum);
        }
        java.util.List<java.util.Map.Entry<String, Integer>> sorted = new java.util.ArrayList<>(counts.entrySet());
        sorted.sort((a, b) -> Integer.compare(b.getValue(), a.getValue()));
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < sorted.size() && i < 8; i++) {
            if (i > 0) {
                sb.append(", ");
            }
            sb.append(sorted.get(i).getKey()).append(" x").append(sorted.get(i).getValue());
        }
        if (sorted.size() > 8) {
            sb.append(", ...");
        }
        Gdx.app.log("JVM-MW", "Strict: unknown subrecords in " + merged.unknownSubrecords.size()
            + " record(s): " + sb);
    }

    private static boolean isLoadableContentKind(String name) {
        if (name == null) {
            return false;
        }
        String lower = name.toLowerCase(java.util.Locale.ROOT);
        return lower.endsWith(".esm") || lower.endsWith(".esp")
            || lower.endsWith(".omwaddon") || lower.endsWith(".omwgame");
    }

    /** Name (lowercase) to path over the discovery roots, first root wins. */
    private java.util.Map<String, java.nio.file.Path> contentPathsByName() {
        java.util.LinkedHashSet<java.nio.file.Path> roots = new java.util.LinkedHashSet<>();
        try {
            roots.addAll(io.github.jvmmw.esm.PluginGmsts.dataDirs(
                io.github.jvmmw.esm.PluginGmsts.defaultCfg()));
        } catch (Exception ignored) {
        }
        try {
            roots.add(TestData.dataRoot());
        } catch (Exception ignored) {
        }
        java.util.LinkedHashMap<String, java.nio.file.Path> byName = new java.util.LinkedHashMap<>();
        java.util.HashSet<String> seenRoots = new java.util.HashSet<>();
        for (java.nio.file.Path root : roots) {
            if (root == null) {
                continue;
            }
            String key;
            try {
                key = root.toAbsolutePath().normalize().toString();
            } catch (Exception e) {
                continue;
            }
            if (!seenRoots.add(key) || !java.nio.file.Files.isDirectory(root)) {
                continue;
            }
            try (java.util.stream.Stream<java.nio.file.Path> stream = java.nio.file.Files.list(root)) {
                stream.filter(java.nio.file.Files::isRegularFile)
                    .filter(p -> isLoadableContentKind(p.getFileName().toString()))
                    .sorted(java.util.Comparator.comparing(
                        p -> p.getFileName().toString().toLowerCase(java.util.Locale.ROOT)))
                    .forEach(p -> byName.putIfAbsent(
                        p.getFileName().toString().toLowerCase(java.util.Locale.ROOT), p));
            } catch (Exception ignored) {
            }
        }
        return byName;
    }

    private EsmFile.LoadedCell loadInteriorMerged(String... names) {
        EsmFile merged = mergedContent();
        if (merged == null) {
            throw new IllegalStateException("content load aborted: " + contentLoadError);
        }
        synchronized (merged) {
            return merged.loadInterior(names);
        }
    }

    private EsmFile.LoadedCell loadExteriorMerged(int gridX, int gridY) {
        EsmFile merged = mergedContent();
        if (merged == null) {
            throw new IllegalStateException("content load aborted: " + contentLoadError);
        }
        synchronized (merged) {
            return merged.loadExterior(gridX, gridY);
        }
    }

    /**
     * Apply a load-order edit live (multi-plugin leftovers): decide via
     * ContentReloadRules, rebuild the merged content first and swap on
     * success (old merge stays live on rejection/failure), re-apply
     * GMSTs in the new order, then reload the current cell. Session
     * state (takenKeys, merchant stores) survives the reload exactly
     * like a door-driven cell swap.
     */
    private void applyLoadOrderChange(java.util.List<String> names) {
        java.util.Map<String, PluginLoadOrder.Plugin> discoveredByName = new java.util.LinkedHashMap<>();
        for (PluginLoadOrder.Plugin plugin : discoverContentPlugins()) {
            discoveredByName.putIfAbsent(plugin.name().toLowerCase(java.util.Locale.ROOT), plugin);
        }
        java.util.List<PluginLoadOrder.Plugin> enabled = new java.util.ArrayList<>();
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (String name : names) {
            if (name == null || name.isBlank() || !isLoadableContentKind(name)) {
                continue;
            }
            PluginLoadOrder.Plugin plugin = discoveredByName.get(name.toLowerCase(java.util.Locale.ROOT));
            if (plugin != null && seen.add(plugin.name().toLowerCase(java.util.Locale.ROOT))) {
                enabled.add(plugin);
            }
        }
        ContentReloadRules.CurrentCell cell;
        if (loadedCell == null || chargenActive) {
            cell = ContentReloadRules.CurrentCell.none();
        } else if (loadedCell.interior) {
            cell = ContentReloadRules.CurrentCell.interior(loadedCell.name);
        } else {
            cell = ContentReloadRules.CurrentCell.exterior(loadedCell.gridX, loadedCell.gridY);
        }
        ContentReloadRules.Plan plan = ContentReloadRules.decideEnabled(orderedContentNames, enabled, cell);
        switch (plan.action()) {
            case NO_CHANGE -> {
                if (settingsStore != null) {
                    settingsStore.setStringArray("content", "Game", names);
                }
                saveSettingsUser();
            }
            case REJECTED_KEEP_OLD -> {
                for (PluginLoadOrder.Violation violation : plan.violations()) {
                    Gdx.app.error("JVM-MW", "Load order rejected: " + violation.kind() + " "
                        + violation.plugin() + " <- " + violation.master());
                }
                if (settingsStore != null) {
                    settingsStore.setStringArray("content", "Game", plan.orderedNames());
                }
                saveSettingsUser();
            }
            case REBUILD_ONLY, REBUILD_AND_RELOAD_CELL -> {
                java.util.Map<String, java.nio.file.Path> pathsByName = contentPathsByName();
                java.util.List<java.nio.file.Path> ordered = new java.util.ArrayList<>();
                for (String name : plan.orderedNames()) {
                    java.nio.file.Path path = pathsByName.get(name.toLowerCase(java.util.Locale.ROOT));
                    if (path != null) {
                        ordered.add(path);
                    }
                }
                if (ordered.isEmpty()) {
                    ordered.add(TestData.esmPath());
                }
                EsmFile rebuilt;
                try {
                    rebuilt = EsmFile.loadAllPaths(ordered);
                    logUnknownSubrecords(rebuilt);
                } catch (Throwable e) {
                    Gdx.app.error("JVM-MW", "Content rebuild failed, keeping current load order", e);
                    return;
                }
                if (settingsStore != null) {
                    settingsStore.setStringArray("content", "Game", plan.orderedNames());
                }
                saveSettingsUser();
                mergedContent = rebuilt;
                io.github.jvmmw.debug.ProbeContent.bind(rebuilt);
                io.github.jvmmw.render.GpuCache.bindContent(rebuilt);
                if (previewMannequin != null) {
                    previewMannequin.invalidatePlayerAvatarFor(rebuilt);
                }
                previewWornSig = null;
                orderedContentNames = java.util.List.copyOf(plan.orderedNames());
                luaEsm = rebuilt;
                if (plan.reapplyGmsts()) {
                    // Rebuilt merge already carries GMST puts/DELE erases
                    // in the new order; see ensureContentEsm.
                    Gdx.app.log("JVM-MW", "GMSTs from rebuilt content: " + rebuilt.gmsts.size()
                        + " settings from " + orderedContentNames.size() + " content files");
                }
                Gdx.app.log("JVM-MW", "Content rebuilt for new load order: " + orderedContentNames);
                if (plan.reloadCell() && !isLoading()) {
                    requestLoad(plan.reloadKey(), false);
                }
            }
        }
    }

    private EsmFile.LoadedCell parseCellKey(String key) throws Exception {
        if (key.startsWith(CELL_PREFIX)) {
            String wanted = key.substring(CELL_PREFIX.length());
            String[] names = wanted.equalsIgnoreCase(TestData.CENSUS_CELL)
                ? new String[] { TestData.CENSUS_CELL, TestData.PRISON_SHIP }
                : new String[] { wanted };
            return loadInteriorMerged(names);
        }
        int[] xy = parseGrid(key.substring(EXT_PREFIX.length()));
        EsmFile.LoadedCell cell = loadExteriorMerged(xy[0], xy[1]);
        attachGroundcover(cell);
        return cell;
    }

    /**
     * Attach the groundcover instance map to a fresh exterior cell (batch
     * next25). The store builds once, on the first exterior parse, from
     * {@code jvmmw.data.groundcover} files plus this cell's main-ESM
     * statics; density is read at build time. Interiors and the disabled
     * default keep the empty map.
     */
    private void attachGroundcover(EsmFile.LoadedCell cell) {
        if (cell.interior || !DebugVars.groundcover) {
            return;
        }
        io.github.jvmmw.esm.GroundcoverStore store = groundcoverStore(
            cell.objects == null ? null : cell.objects.values());
        if (store == null) {
            return;
        }
        cell.groundcoverByGrid = store.groundcoverByGrid;
    }

    private synchronized io.github.jvmmw.esm.GroundcoverStore groundcoverStore(
            java.util.Collection<io.github.jvmmw.esm.EsmObject> mainStatics) {
        if (groundcoverStore != null && !groundcoverStore.isStaleFor(mergedContent)) {
            return groundcoverStore;
        }
        groundcoverStore = null;
        try {
            groundcoverStore = io.github.jvmmw.esm.GroundcoverStore.load(
                TestData.groundcoverFiles(), DebugVars.groundcoverDensity, mainStatics);
            groundcoverStore.bindContent(mergedContent);
        } catch (Exception e) {
            Gdx.app.error("JVM-MW", "groundcover load failed", e);
            return null;
        }
        return groundcoverStore;
    }

    // Batch next26 Slice 3 helpers for the transformation adapter below.
    private io.github.jvmmw.esm.CellRef resolveTransformRef(String id) {
        if (mwWorld == null || id == null) {
            return null;
        }
        Object ptr = mwWorld.resolveExplicit(id, false);
        return ptr instanceof io.github.jvmmw.esm.CellRef ref ? ref : null;
    }

    private static boolean isTransformPlayer(String id) {
        return id != null && "player".equalsIgnoreCase(id);
    }

    private boolean playerStandingOnRef(String id) {
        io.github.jvmmw.esm.CellRef ref = resolveTransformRef(id);
        return ref != null && cellBuilder != null
            && BulletWorld.playerStandingOn(cellBuilder.nodeForRef(ref));
    }

    /** OSG attitude quat {x,y,z,w} for TES euler rot: Qz(-rot[2]) * Qy(-rot[1]) * Qx(-rot[0]). */
    private static float[] transformAttitudeOf(float[] rot) {
        float[] qx = {-sinHalf(rot[0]), 0f, 0f, cosHalf(rot[0])};
        float[] qy = {0f, -sinHalf(rot[1]), 0f, cosHalf(rot[1])};
        float[] qz = {0f, 0f, -sinHalf(rot[2]), cosHalf(rot[2])};
        return io.github.jvmmw.mwscript.TransformationExtensions.quatMultiply(qz,
            io.github.jvmmw.mwscript.TransformationExtensions.quatMultiply(qy, qx));
    }

    private static float sinHalf(float radians) {
        return (float) Math.sin(radians * 0.5f);
    }

    private static float cosHalf(float radians) {
        return (float) Math.cos(radians * 0.5f);
    }

    /** TES euler XYZ from OSG attitude quat {x,y,z,w} (inverse of transformAttitudeOf). */
    private static float[] transformEulerOf(float[] quat) {
        com.badlogic.gdx.math.Quaternion q = new com.badlogic.gdx.math.Quaternion();
        q.x = quat[0];
        q.y = quat[1];
        q.z = quat[2];
        q.w = quat[3];
        com.badlogic.gdx.math.Matrix4 m = new com.badlogic.gdx.math.Matrix4().set(q);
        float[] v = m.val;
        float ry = (float) Math.asin(Math.max(-1f, Math.min(1f, -v[2])));
        float rx;
        float rz;
        if (Math.abs(Math.cos(ry)) > 1e-6f) {
            rx = (float) Math.atan2(v[6], v[10]);
            rz = (float) Math.atan2(v[4], v[0]);
        } else {
            rx = 0f;
            rz = (float) Math.atan2(v[4], v[0]);
        }
        return new float[] {rx, ry, rz};
    }

    private java.util.Map<String, String> groundcoverRegistry() {
        io.github.jvmmw.esm.GroundcoverStore store = groundcoverStore;
        return store == null ? java.util.Map.of() : store.meshByStatId;
    }

    private void pumpLoad() {
        PerfTrace.begin("load.pump");
        try {
            pumpLoadBody();
        } finally {
            PerfTrace.end();
        }
    }

    private void pumpLoadBody() {
        // Startup heartbeat: a slow load and a stuck load look identical
        // on screen. Log progress every 5 seconds while loading so the
        // log tail shows whether loading is still moving.
        long heartbeatNow = System.nanoTime();
        if (isLoading()) {
            if (loadHeartbeatStartNs == 0) {
                loadHeartbeatStartNs = heartbeatNow;
                loadHeartbeatLastNs = heartbeatNow;
            } else if (heartbeatNow - loadHeartbeatLastNs >= 5_000_000_000L) {
                loadHeartbeatLastNs = heartbeatNow;
                Gdx.app.log("JVM-MW", "still loading " + currentVfs + " after "
                        + (heartbeatNow - loadHeartbeatStartNs) / 1_000_000_000L
                        + "s (cellStepping=" + cellStepping
                        + (luaAttachTotal > 0 ? ", lua=" + luaAttachDone + "/" + luaAttachTotal : "")
                        + ")");
            }
        } else {
            loadHeartbeatStartNs = 0;
            loadHeartbeatLastNs = 0;
        }
        pumpLuaAttach();
        if (cellStepping && cellBuilder != null) {
            try {
                if (cellBuilder.step(LOAD_BUDGET_BOOT_NS)) {
                    root = cellBuilder.end();
                    attachDebugOverlays();
                    if (keepEye && loadedCell != null && !loadedCell.interior) {
                        keepWalkCamera();
                    } else {
                        frameCamera();
                    }
                    keepEye = false;
                    Gdx.app.log("JVM-MW", cellBuilder.log.toString());
                    cellStepping = false;
                    profiler.resetWindow();
                    PerfTrace.finishLoad();
                }
            } catch (Exception e) {
                lastError = e.getMessage() == null ? e.toString() : e.getMessage();
                Gdx.app.error("JVM-MW", "Cell failed", e);
                cellStepping = false;
                PerfTrace.finishLoad();
            }
            return;
        }
        if (pendingKey == null) {
            return;
        }
        if (isCellKey(pendingKey) && pendingVisibleFrames < 2) {
            pendingVisibleFrames++;
            return;
        }
        if (isCellKey(pendingKey)) {
            if (cellParseError != null && cellParseErrorGen == cellParseGen.get()) {
                lastError = cellParseError;
                cellParseError = null;
                pendingKey = null;
                cellStepping = false;
                doorArrival = false;
                keepEye = false;
                PerfTrace.finishLoad();
                return;
            }
            if (cellParsed == null || cellParsedGen != cellParseGen.get()) {
                return;
            }
            EsmFile.LoadedCell cell = cellParsed;
            cellParsed = null;
            String key = pendingKey;
            boolean keep = pendingKeepAuto;
            pendingKey = null;
            if (key.startsWith(CELL_PREFIX)) {
                loadCell(cell, keep);
            } else {
                loadExterior(cell, keep);
            }
            return;
        }
        String key = pendingKey;
        boolean keep = pendingKeepAuto;
        pendingKey = null;
        load(key, keep);
    }

    private void updateLoader() {
        if (loader == null) {
            return;
        }
        boolean show = isLoading();
        loader.setVisible(show);
        if (!show) {
            return;
        }
        String name = currentVfs.isEmpty() ? "Ã¢â‚¬Â¦" : currentVfs.substring(currentVfs.lastIndexOf('/') + 1);
        int tick = (int) (System.currentTimeMillis() / 400 % 4);
        String dots = ".".repeat(tick);
        String phase;
        if (luaAttachPending()) {
            phase = "lua scripts " + luaAttachDone + "/" + luaAttachTotal;
        } else if (mergedContent == null) {
            phase = "content files " + EsmFile.contentParseDone + "/" + EsmFile.contentParseTotal;
        } else if (cellStepping && cellBuilder != null) {
            phase = cellBuilder.gpuPhase();
        } else {
            phase = "";
        }
        setLoaderCaption("Loading " + name + dots + (phase.isEmpty() ? "" : "\n" + phase));
        if (loaderBarCell != null) {
            loaderBarCell.width(Math.max(1f, 600f * loadingFraction()));
        }
    }

    private void setLoaderCaption(String text) {
        if (text.equals(loaderCaption) && loaderTexture != null) {
            return;
        }
        loaderCaption = text;
        if (loaderTexture != null) {
            loaderTexture.dispose();
        }
        Pixmap pm = AwtText.render(text, 42);
        loaderTexture = new Texture(pm);
        pm.dispose();
        loaderImage.setDrawable(new TextureRegionDrawable(loaderTexture));
        loaderImage.pack();
    }

    private void load(String key, boolean keepAuto) {
        loadMesh(key, keepAuto);
    }

    private void disposeScene() {
        // A pickpocket session belongs to the old cell's actors; the
        // unload drops it without a finish roll.
        pickpocketSession = null;
        harvestRetainedFromLive();
        PerfTrace.begin("load.dispose");
        try {
            if (builder != null) {
                builder.dispose();
                builder = null;
            }
            actorsPathsGl.detach();
            recastMeshGl.detach();
            if (effectManager != null) {
                effectManager.clear();
                effectManager = null;
            }
            if (mwHost != null && loadedCell != null) {
                // Locals persist by takeKey across cell unload (upstream
                // clearCell only unregisters, scene.cpp:417 @ f4bec41);
                // only the running collection resets. Item-unit locals end
                // with their stores.
                mwScriptedRefs.clear();
                mwScriptedSet.clear();
                for (Object unit : mwScriptedItemUnits) {
                    mwHost.forgetRef(unit);
                }
                mwScriptedItemUnits.clear();
                mwScriptedItemSet.clear();
                lastMwCell = null;
            }
            if (cellBuilder != null) {
                cellBuilder.dispose();
                cellBuilder = null;
            }
            BulletWorld.disposeWorld();
            root = null;
        } finally {
            PerfTrace.end();
        }
    }

    private void loadMesh(String vfsPath, boolean keepAuto) {
        if (!keepAuto) {
            autoCycling = false;
        }
        lastError = "";
        dumpedFrame = false; shotInventoryOpened = false;
        framesOnMesh = 0;
        currentVfs = vfsPath;
        disposeScene();
        try {
            var nifPath = TestData.ensureNif(vfsPath);
            byte[] bytes = Files.readAllBytes(nifPath);
            NifFile nif = NifFile.parse(bytes, nifPath.toString());
            builder = new NifSceneBuilder(nif, TestData.testdataRoot(), TestData::vfsExists);
            root = builder.build();
            frameCamera();
            if (nif.records.size() < 80) {
                Gdx.app.log("JVM-MW", nif.debugSummary());
            } else {
                Gdx.app.log("JVM-MW", "records=" + nif.records.size() + " roots=" + nif.roots.size());
            }
            Gdx.app.log("JVM-MW", "flatten\n" + builder.flattenLog);
        } catch (Exception e) {
            lastError = e.getMessage() == null ? e.toString() : e.getMessage();
            Gdx.app.error("JVM-MW", "Load failed: " + vfsPath, e);
        }
    }

    private void loadCell(EsmFile.LoadedCell cell, boolean keepAuto) {
        if (!keepAuto) {
            autoCycling = false;
        }
        lastError = "";
        dumpedFrame = false; shotInventoryOpened = false;
        framesOnMesh = 0;
        castKeyHeld = false;
        playerVitals.bonusHealth = 0f;
        playerVitals.bonusMagicka = 0f;
        playerVitals.bonusFatigue = 0f;
        LevelledCreatures.forget();
        disposeScene();
        try {
            loadedCell = cell;
            applySavedCellWater(loadedCell);
            appendConvertedCellRefs();
            onLuaCellLoaded(loadedCell);
            onMapCellActivated(loadedCell);
            cellBuilder = new CellSceneBuilder();
            wireLockGate(cellBuilder);
            cellBuilder.setFirstPersonActive(!thirdPerson);
            cellBuilder.setPlayerBodyIdentity(playerIdentity);
            cellBuilder.setDifficultySupplier(this::difficultySetting);
            cellBuilder.setProcessingRangeSupplier(() -> (float) (settingsStore == null ? 7168 : settingsStore.getInt("actors processing range", "Game")));
            cellBuilder.setDerivedDispositionFn(this::derivedDisposition);
            cellBuilder.setGroundcoverRegistry(groundcoverRegistry());
            cellBuilder.takenKeys = takenKeys;
            applyPlacedDisabledByCell(loadedCell);
            applyPlacedLocksByCell(loadedCell);
            cellBuilder.applyCstaSuppression(loadedCell, currentCellRemainders(),
                loadedCell.interior ? "I:" + loadedCell.name
                    : "E:" + loadedCell.gridX + "," + loadedCell.gridY);
            cellBuilder.applySavedDeadStamps(currentCellRemainders(),
                loadedCell.interior ? "I:" + loadedCell.name
                    : "E:" + loadedCell.gridX + "," + loadedCell.gridY);
            // Batch BU: moved-in corpses carry source-cell stamps.
            cellBuilder.applyMovedDeadStamps(currentCellRemainders(),
                loadedCell.interior ? "I:" + loadedCell.name
                    : "E:" + loadedCell.gridX + "," + loadedCell.gridY,
                (sourceCellKey, refIndex, refContentFile) -> resolveMovedEsmPlacement(
                    sourceCellKey, refIndex));
            cellBuilder.setMerchantRestorer(id -> {
                ContainerStore fb = merchantFallbackStores.get(id);
                return fb == null ? null
                    : io.github.jvmmw.save.MerchantSection.capture(id, fb, merchantLastRestock.get(id));
            });
            cellBuilder.setRefActivator(cellBuilder::activateRef);
            cellBuilder.begin(loadedCell);
            runRespawnPassForLoadedCell();
            currentVfs = loadedCell.name;
            cellStepping = true;
        } catch (Exception e) {
            lastError = e.getMessage() == null ? e.toString() : e.getMessage();
            Gdx.app.error("JVM-MW", "Cell failed: " + cell.name, e);
            cellStepping = false;
            doorArrival = false;
            PerfTrace.finishLoad();
        }
    }

    private void loadExterior(EsmFile.LoadedCell cell, boolean keepAuto) {
        if (!keepAuto) {
            autoCycling = false;
        }
        lastError = "";
        dumpedFrame = false; shotInventoryOpened = false;
        framesOnMesh = 0;
        castKeyHeld = false;
        playerVitals.bonusHealth = 0f;
        playerVitals.bonusMagicka = 0f;
        playerVitals.bonusFatigue = 0f;
        LevelledCreatures.forget();
        try {
            disposeScene();
            loadedCell = cell;
            applySavedCellWater(loadedCell);
            appendConvertedCellRefs();
            onLuaCellLoaded(loadedCell);
            onMapCellActivated(loadedCell);
            lastWalkGx = loadedCell.gridX;
            lastWalkGy = loadedCell.gridY;
            cellBuilder = new CellSceneBuilder();
            wireLockGate(cellBuilder);
            cellBuilder.setFirstPersonActive(!thirdPerson);
            cellBuilder.setPlayerBodyIdentity(playerIdentity);
            cellBuilder.setDifficultySupplier(this::difficultySetting);
            cellBuilder.setProcessingRangeSupplier(() -> (float) (settingsStore == null ? 7168 : settingsStore.getInt("actors processing range", "Game")));
            cellBuilder.setDerivedDispositionFn(this::derivedDisposition);
            cellBuilder.setGroundcoverRegistry(groundcoverRegistry());
            cellBuilder.takenKeys = takenKeys;
            applyPlacedDisabledByCell(loadedCell);
            applyPlacedLocksByCell(loadedCell);
            cellBuilder.applyCstaSuppression(loadedCell, currentCellRemainders(),
                "E:" + loadedCell.gridX + "," + loadedCell.gridY);
            cellBuilder.applySavedDeadStamps(currentCellRemainders(),
                "E:" + loadedCell.gridX + "," + loadedCell.gridY);
            // Batch BU: moved-in corpses carry source-cell stamps.
            cellBuilder.applyMovedDeadStamps(currentCellRemainders(),
                "E:" + loadedCell.gridX + "," + loadedCell.gridY,
                (sourceCellKey, refIndex, refContentFile) -> resolveMovedEsmPlacement(
                    sourceCellKey, refIndex));
            cellBuilder.setMerchantRestorer(id -> {
                ContainerStore fb = merchantFallbackStores.get(id);
                return fb == null ? null
                    : io.github.jvmmw.save.MerchantSection.capture(id, fb, merchantLastRestock.get(id));
            });
            cellBuilder.setRefActivator(cellBuilder::activateRef);
            cellBuilder.begin(loadedCell);
            runRespawnPassForLoadedCell();
            currentVfs = loadedCell.name + " (" + loadedCell.gridX + "," + loadedCell.gridY + ")";
            cellStepping = true;
        } catch (Exception e) {
            lastError = e.getMessage() == null ? e.toString() : e.getMessage();
            Gdx.app.error("JVM-MW", "Exterior failed: " + cell.gridX + "," + cell.gridY, e);
            cellStepping = false;
            doorArrival = false;
            keepEye = false;
            PerfTrace.finishLoad();
        }
    }

    private static int[] parseGrid(String grid) {
        String[] parts = grid.trim().split("[,\\s]+");
        if (parts.length < 2) {
            throw new IllegalArgumentException("exterior grid needs x y, got " + grid);
        }
        return new int[] { Integer.parseInt(parts[0]), Integer.parseInt(parts[1]) };
    }

    private void startInteriorTeleport(DoorSwing.InteriorTeleport dest) {
        if (loadedCell != null && dest.destCell.equalsIgnoreCase(loadedCell.name)) {
            placeEye(dest.destPos, dest.destRot[2]);
            updateLookDir();
            Gdx.app.log("JVM-MW", "teleport same cell tes=(" + dest.destPos[0] + ','
                + dest.destPos[1] + ',' + dest.destPos[2] + ')');
            return;
        }
        System.arraycopy(dest.destPos, 0, doorArrivalPos, 0, 3);
        doorArrivalYaw = dest.destRot[2];
        requestLoad(CELL_PREFIX + dest.destCell, false);
        doorArrival = true;
    }

    private void startExteriorTeleport(DoorSwing.InteriorTeleport dest) {
        int gx = LandRecord.cellGrid(dest.destPos[0]);
        int gy = LandRecord.cellGrid(dest.destPos[1]);
        if (loadedCell != null && !loadedCell.interior
            && loadedCell.gridX == gx && loadedCell.gridY == gy) {
            placeEye(dest.destPos, dest.destRot[2]);
            updateLookDir();
            Gdx.app.log("JVM-MW", "teleport same exterior tes=(" + dest.destPos[0] + ','
                + dest.destPos[1] + ',' + dest.destPos[2] + ')');
            return;
        }
        System.arraycopy(dest.destPos, 0, doorArrivalPos, 0, 3);
        doorArrivalYaw = dest.destRot[2];
        requestLoad(EXT_PREFIX + gx + "," + gy, false);
        doorArrival = true;
    }

    private void maybeRecenterGrid() {
        if (isLoading() || cellBuilder == null || loadedCell == null || loadedCell.interior) {
            return;
        }
        int[] next = LandRecord.newGridCenter(eye.x, -eye.z, loadedCell.gridX, loadedCell.gridY);
        if (next[0] == loadedCell.gridX && next[1] == loadedCell.gridY) {
            return;
        }
        if (walkBusy() && next[0] == walkGx && next[1] == walkGy) {
            return;
        }
        if (walkBusy()) {
            walkPendingGx = next[0];
            walkPendingGy = next[1];
            return;
        }
        if (next[0] == lastWalkGx && next[1] == lastWalkGy) {
            return;
        }
        startWalkLoad(next[0], next[1]);
    }

    private boolean walkBusy() {
        return walkGx != Integer.MIN_VALUE || walkStepping
            || (walkReady != null && walkReadyGen == walkGen.get());
    }

    private void startWalkLoad(int gx, int gy) {
        PerfTrace.beginLoad("walk " + gx + "," + gy);
        lastWalkGx = gx;
        lastWalkGy = gy;
        walkGx = gx;
        walkGy = gy;
        walkPendingGx = Integer.MIN_VALUE;
        int gen = walkGen.incrementAndGet();
        walkReady = null;
        walkParseError = null;
        profiler.resetWalk();
        Gdx.app.log("JVM-MW", "walk recenter (" + loadedCell.gridX + "," + loadedCell.gridY
            + ") -> (" + gx + "," + gy + ")");
        Thread worker = new Thread(() -> {
            try {
                long parseStart = System.nanoTime();
                EsmFile.LoadedCell cell = loadExteriorMerged(gx, gy);
                attachGroundcover(cell);
                long parseNs = System.nanoTime() - parseStart;
                PerfTrace.add("walk.parse", parseNs);
                AssetPrep.prefetch(cell);
                if (gen == walkGen.get()) {
                    profiler.setWalkParseNs(parseNs);
                    walkReadyGen = gen;
                    walkReady = cell;
                }
            } catch (Exception e) {
                if (gen == walkGen.get()) {
                    walkErrorGen = gen;
                    walkParseError = e.getMessage() == null ? e.toString() : e.getMessage();
                    Gdx.app.error("JVM-MW", "walk parse " + gx + "," + gy, e);
                }
            }
        }, "walk-grid");
        worker.setDaemon(true);
        worker.start();
    }

    private void cancelWalkLoad() {
        walkGen.incrementAndGet();
        walkReady = null;
        walkParseError = null;
        walkIncoming = null;
        walkGx = Integer.MIN_VALUE;
        walkPendingGx = Integer.MIN_VALUE;
        walkStepping = false;
        if (walkBuilder != null) {
            walkBuilder.dispose();
            walkBuilder = null;
        }
    }

    private void pumpWalkLoad() {
        if (walkReady != null && walkReadyGen != walkGen.get()) {
            walkReady = null;
        }
        if (walkParseError != null && walkErrorGen != walkGen.get()) {
            walkParseError = null;
        }
        if (isLoading()) {
            return;
        }
        if (walkParseError != null && walkErrorGen == walkGen.get()) {
            lastError = walkParseError;
            walkParseError = null;
            walkGx = Integer.MIN_VALUE;
            PerfTrace.finishLoad();
            startPendingWalk();
            return;
        }
        if (walkReady != null && walkReadyGen == walkGen.get() && walkBuilder == null) {
            EsmFile.LoadedCell cell = walkReady;
            walkReady = null;
            try {
                long gpuStart = System.nanoTime();
                walkBuilder = new CellSceneBuilder();
                walkBuilder.setFirstPersonActive(!thirdPerson);
                walkBuilder.setDifficultySupplier(this::difficultySetting);
                walkBuilder.setProcessingRangeSupplier(() -> (float) (settingsStore == null ? 7168 : settingsStore.getInt("actors processing range", "Game")));
                walkBuilder.setDerivedDispositionFn(this::derivedDisposition);
                walkBuilder.setGroundcoverRegistry(groundcoverRegistry());
                walkBuilder.takenKeys = takenKeys;
                walkBuilder.setRefActivator(walkBuilder::activateRef);
                walkBuilder.deferBullet = true;
                if (cellBuilder != null && loadedCell != null && !loadedCell.interior && !cell.interior) {
                    Set<Long> incomingActive = new HashSet<>();
                    Set<Long> incomingAll = new HashSet<>();
                    for (EsmFile.GridTile tile : cell.tiles) {
                        long key = CellSceneBuilder.gridKeyOf(tile.gridX, tile.gridY);
                        incomingAll.add(key);
                        if (!tile.far) {
                            incomingActive.add(key);
                        }
                    }
                    java.util.Map<Long, EsmFile.GridTile> incomingByKey = new java.util.HashMap<>();
                    for (EsmFile.GridTile tile : cell.tiles) {
                        incomingByKey.put(CellSceneBuilder.gridKeyOf(tile.gridX, tile.gridY), tile);
                    }
                    Set<Long> kept = new HashSet<>();
                    Set<Long> leaving = new HashSet<>();
                    Set<Long> landKept = new HashSet<>();
                    for (EsmFile.GridTile tile : loadedCell.tiles) {
                        long key = CellSceneBuilder.gridKeyOf(tile.gridX, tile.gridY);
                        EsmFile.GridTile incoming = incomingByKey.get(key);
                        // Transfer land only when the detail class is unchanged; a tile that
                        // changed stride class (or stitch edges) is rebuilt in the new build.
                        if (incoming != null && incoming.effectiveTier() == tile.effectiveTier()
                                && incoming.fineEdges == tile.fineEdges) {
                            landKept.add(key);
                        }
                        if (tile.far) {
                            continue;
                        }
                        if (incomingActive.contains(key)) {
                            kept.add(key);
                        } else {
                            leaving.add(key);
                        }
                    }
                    walkBuilder.keepTilesFrom(cellBuilder, kept, leaving, landKept);
                }
                harvestRetainedFromLive();
                applyPlacedDisabledByCell(cell);
                applyPlacedLocksByCell(cell);
                walkBuilder.begin(cell);
                profiler.addWalkGpuNs(System.nanoTime() - gpuStart);
                walkIncoming = cell;
                walkStepping = true;
                applyExteriorCycle(walkBuilder.lighting);
            } catch (Exception e) {
                lastError = e.getMessage() == null ? e.toString() : e.getMessage();
                Gdx.app.error("JVM-MW", "walk begin", e);
                if (walkBuilder != null) {
                    walkBuilder.dispose();
                    walkBuilder = null;
                }
                walkGx = Integer.MIN_VALUE;
                PerfTrace.finishLoad();
                startPendingWalk();
                return;
            }
        }
        if (walkPendingOld != null) {
            if (!cellBuilder.removeLeavingCollisionBudgeted(walkPendingOld,
                    System.nanoTime(), LOAD_BUDGET_PLAY_NS)) {
                return;
            }
            if (!cellBuilder.bulletLive()) {
                cellBuilder.attachLiveCollision();
            }
            walkPendingOld.dispose();
            walkPendingOld = null;
        }
        if (!walkStepping || walkBuilder == null) {
            return;
        }
        try {
            long stepStart = System.nanoTime();
            boolean done = walkBuilder.step(LOAD_BUDGET_PLAY_NS);
            profiler.addWalkGpuNs(System.nanoTime() - stepStart);
            if (!done) {
                return;
            }
            long swapStart = System.nanoTime();
            // Batch BR walk-swap spread: kept-tile commit pumps
            // across frames before the root installs (gate off =
            // legacy one-shot inside the twin). Old root renders
            // meanwhile; kept children move out progressively.
            if (!walkBuilder.commitKeptTilesBudgeted(stepStart, LOAD_BUDGET_PLAY_NS)) {
                return;
            }
            SceneNode nextRoot = walkBuilder.end();
            walkBuilder.takeWanderFrom(cellBuilder);
            profiler.addWalkGpuNs(System.nanoTime() - swapStart);
            CellSceneBuilder old = cellBuilder;
            cellBuilder = walkBuilder;
            wireLockGate(cellBuilder);
            cellBuilder.setPlayerBodyIdentity(playerIdentity);
            root = nextRoot;
            attachDebugOverlays();
            loadedCell = walkIncoming;
            onLuaCellLoaded(loadedCell);
            onMapCellActivated(loadedCell);
            walkBuilder = null;
            walkIncoming = null;
            walkStepping = false;
            walkGx = Integer.MIN_VALUE;
            lastWalkGx = loadedCell.gridX;
            lastWalkGy = loadedCell.gridY;
            currentVfs = loadedCell.name + " (" + loadedCell.gridX + "," + loadedCell.gridY + ")";
            // Batch BR: leaving-collision removal spreads across
            // frames from walkPendingOld (pumped above); attach
            // and dispose follow completion there.
            if (old != null) {
                walkPendingOld = old;
            } else if (!cellBuilder.bulletLive()) {
                cellBuilder.attachLiveCollision();
            }
            keepWalkCamera();
            applyExteriorCycle(cellBuilder.lighting);
            Gdx.app.log("JVM-MW", cellBuilder.log.toString());
            // old disposes in the walkPendingOld pump above.
            profiler.setWalkSwapNs(System.nanoTime() - swapStart);
            walkHudHold = 0.45f;
            PerfTrace.finishLoad();
            startPendingWalk();
        } catch (Exception e) {
            lastError = e.getMessage() == null ? e.toString() : e.getMessage();
            Gdx.app.error("JVM-MW", "walk step", e);
            PerfTrace.finishLoad();
            walkStepping = false;
            if (walkBuilder != null) {
                walkBuilder.dispose();
                walkBuilder = null;
            }
            walkIncoming = null;
            walkGx = Integer.MIN_VALUE;
            startPendingWalk();
        }
    }

    private void startPendingWalk() {
        if (walkPendingGx == Integer.MIN_VALUE || loadedCell == null || loadedCell.interior) {
            return;
        }
        int gx = walkPendingGx;
        int gy = walkPendingGy;
        walkPendingGx = Integer.MIN_VALUE;
        if (gx == loadedCell.gridX && gy == loadedCell.gridY) {
            return;
        }
        startWalkLoad(gx, gy);
    }

    private String walkStatus() {
        if (walkGx == Integer.MIN_VALUE && !walkStepping && walkReady == null) {
            return "";
        }
        int gx = walkGx != Integer.MIN_VALUE ? walkGx : lastWalkGx;
        int gy = walkGx != Integer.MIN_VALUE ? walkGy : lastWalkGy;
        String phase = walkBuilder != null ? " " + walkBuilder.gpuPhase()
            : walkReady != null ? " gpu" : " parse";
        return " loading grid=(" + gx + "," + gy + ")" + phase;
    }

    private void updateWalkTiles() {
        if (walkTiles == null) {
            return;
        }
        boolean live = walkBusy();
        if (!live && walkHudHold > 0f) {
            walkHudHold -= Gdx.graphics.getDeltaTime();
        }
        boolean show = live || walkHudHold > 0f;
        walkTiles.setVisible(show);
        if (!show) {
            return;
        }
        int gx = walkGx != Integer.MIN_VALUE ? walkGx : lastWalkGx;
        int gy = walkGx != Integer.MIN_VALUE ? walkGy : lastWalkGy;
        CellSceneBuilder gpu = walkBuilder;
        boolean parse = live && gpu == null && walkReady == null;
        String caption;
        if (!live && walkHudHold > 0f) {
            caption = "swap (" + lastWalkGx + "," + lastWalkGy + ")";
        } else if (parse) {
            caption = "parse (" + gx + "," + gy + ")";
        } else if (gpu != null) {
            caption = gpu.gpuPhase() + " (" + gx + "," + gy + ")";
        } else {
            caption = "gpu (" + gx + "," + gy + ")";
        }
        walkTileCaption.setText(caption);
        float pulse = 0.18f + 0.16f * (0.5f + 0.5f * (float) Math.sin(System.currentTimeMillis() / 180.0));
        int radius = EsmFile.CELL_GRID_RADIUS;
        for (int dy = -radius; dy <= radius; dy++) {
            for (int dx = -radius; dx <= radius; dx++) {
                ProgressBar bar = walkBars[dx + radius][dy + radius];
                if (bar == null) {
                    continue;
                }
                float value;
                if (!live && walkHudHold > 0f) {
                    value = 1f;
                } else if (parse) {
                    value = pulse;
                } else if (gpu != null) {
                    value = gpu.tileProgress(gx + dx, gy + dy);
                } else {
                    value = pulse;
                }
                bar.setValue(value);
                if (value >= 1f) {
                    bar.setColor(0.45f, 0.95f, 0.55f, 1f);
                } else if (parse || gpu == null) {
                    bar.setColor(0.95f, 0.85f, 0.35f, 1f);
                } else if (gpu.landIndex() < gpu.landCount()) {
                    bar.setColor(0.95f, 0.7f, 0.35f, 1f);
                } else {
                    bar.setColor(0.55f, 0.85f, 1f, 1f);
                }
            }
        }
    }

    /** Exterior far clip from the farthest loaded tile, floored at 60000 for the default ring. */
    private float exteriorFar() {
        float cheb = 0f;
        if (loadedCell != null) {
            for (EsmFile.GridTile tile : loadedCell.tiles) {
                cheb = Math.max(cheb, Math.max(Math.abs(tile.gridX - loadedCell.gridX),
                    Math.abs(tile.gridY - loadedCell.gridY)));
            }
        }
        return Math.max(60000f, (cheb + 1.5f) * LandRecord.CELL_SIZE * 1.415f);
    }

    private void keepWalkCamera() {
        camera.near = 1f;
        camera.far = exteriorFar();
        moveScale = 220f;
    }

    private void applyExteriorCycle(CellLighting lighting) {
        if (lighting == null || !lighting.exterior || renderer == null) {
            return;
        }
        renderer.cycle.evaluate();
        renderer.cycle.applyLighting(lighting);
    }

    private void frameCamera() {
        aabb.inf();
        if (root != null) {
            root.collectAabb(aabb);
        }
        if (cellBuilder != null && loadedCell != null) {
            frameCellCamera();
            return;
        }
        if (aabb.isValid()) {
            aabb.getCenter(eye);
            float radius = aabb.getDimensions(new Vector3()).len() * 0.5f;
            moveScale = Math.max(40f, radius * 2.4f);
            camera.far = Math.max(8000f, moveScale * 20f);
        } else {
            eye.setZero();
            moveScale = 180f;
        }
        yaw = START_YAW;
        pitch = START_PITCH;
        updateLookDir();
        eye.mulAdd(lookDir, -moveScale);
    }

    private static final float EYE_HEIGHT = BulletWorld.EYE_HEIGHT;

    private void frameCellCamera() {
        // GetPCTraveling reset (travelwindow.cpp:185-186): the arrival
        // frame's scripts already ran with the flag set.
        if (travelClearPending) {
            playerTraveling = false;
            travelClearPending = false;
        }
        camera.near = 1f;
        camera.far = loadedCell.interior
            ? Math.max(8000f, CellLighting.VIEW_DISTANCE + 256f)
            : exteriorFar();
        moveScale = 220f;
        if (doorArrival || tpMode) {
            placeEye(doorArrivalPos, doorArrivalYaw);
            snapWalk();
            doorArrival = false;
            tpMode = false;
            squarePlaced = true;
            if (playerTraveling) {
                travelClearPending = true;
            }
            Gdx.app.log("JVM-MW", "spawn door DODT tes=(" + doorArrivalPos[0] + ','
                + doorArrivalPos[1] + ',' + doorArrivalPos[2] + ')');
            updateLookDir();
            return;
        }
        if (DebugVars.quickSquare && !squarePlaced && !loadedCell.interior
                && loadedCell.gridX == TestData.TOWN_GRID_X && loadedCell.gridY == TestData.TOWN_GRID_Y) {
            // Boot fallback when the create()-time tp arming was skipped
            // (cell launch args): first town arrival lands in the square.
            squarePlaced = true;
            placeEye(new float[]{-11400f, -70800f, 300f}, (float) Math.PI);
            snapWalk();
            Gdx.app.log("JVM-MW", "spawn square tes=(-11400,-70800,300)");
            updateLookDir();
            return;
        }
        if (loadedCell.hasSpawn) {
            // First arrival door with ground under it wins: the first
            // candidate can hang over a void (Census and Excise Office
            // PrisonMarker dest), which otherwise drops the player
            // through the world at chargen spawn.
            CellRef chosen = null;
            for (CellRef candidate : loadedCell.spawnCandidates) {
                placeEye(candidate.destPos, candidate.destRot[2]);
                if (BulletWorld.probeFloorAt(eye, loadedCell.interior)) {
                    chosen = candidate;
                    break;
                }
            }
            if (chosen == null) {
                placeEye(loadedCell.spawnPos, loadedCell.spawnRot[2]);
                chosen = loadedCell.spawnCandidates.isEmpty() ? null : loadedCell.spawnCandidates.get(0);
            }
            snapWalk();
            Gdx.app.log("JVM-MW", "spawn inbound tes=(" + eye.x + ','
                + (-eye.z) + ',' + (eye.y - EYE_HEIGHT) + ")"
                + (chosen == null ? "" : " via " + chosen.refId));
        } else {
            CellRef door = findTeleportDoor(loadedCell);
            if (door != null) {
                float h = door.rot[2];
                float[] tes = {
                    door.pos[0] - (float) Math.sin(h) * 160f,
                    door.pos[1] - (float) Math.cos(h) * 160f,
                    door.pos[2]
                };
                placeEye(tes, h + (float) Math.PI);
                snapWalk();
                Gdx.app.log("JVM-MW", "spawn door=" + door.refId);
            } else if (aabb.isValid()) {
                aabb.getCenter(eye);
                eye.y = aabb.min.y + EYE_HEIGHT;
                snapWalk();
                yaw = START_YAW;
                pitch = START_PITCH;
            } else {
                eye.setZero();
                yaw = START_YAW;
                pitch = START_PITCH;
            }
        }
        updateLookDir();
    }

    private void placeEye(float[] tes, float heading) {
        eye.set(tes[0], tes[2] + EYE_HEIGHT, -tes[1]);
        yaw = (float) Math.toDegrees(Math.atan2(Math.sin(heading), -Math.cos(heading)));
        pitch = 0f;
        snapWalk();
    }

    private void snapWalk() {
        if (cellBuilder != null) {
            BulletWorld.snapSpawn(eye, loadedCell != null && loadedCell.interior);
        }
    }

    private static CellRef findTeleportDoor(EsmFile.LoadedCell cell) {
        CellRef fallback = null;
        boolean[] active = cell.refActiveMask();
        for (int i = 0; i < cell.refs.size(); i++) {
            CellRef ref = cell.refs.get(i);
            if (!active[i] || ref.deleted) {
                continue;
            }
            EsmObject obj = cell.objects.get(ref.refId.toLowerCase(java.util.Locale.ROOT));
            if (obj == null || !"DOOR".equals(obj.rec)) {
                continue;
            }
            if (ref.teleport) {
                return ref;
            }
            if (fallback == null) {
                fallback = ref;
            }
        }
        return fallback;
    }

    /**
     * One melee swing: the cooldown is spent first (air swings included), the
     * nearest actor in reach and arc takes the strike, and fatigue is charged
     * hit or miss. Full swing strength stands in for the missing attack
     * animations; fist damage goes to health until knockdown exists.
     */
    // OpenMW character.cpp:1731-1749 @ f4bec41 (AttackRelease pick/probe).
    private void playerSecurityAttempt(EsmObject tool) {
        ItemUnit unit = wornUnits.get(EquipRules.SLOT_CARRIED_RIGHT);
        if (unit == null || cellBuilder == null) {
            return;
        }
        // A spent pick/probe refuses silently before any roll, sound,
        // or crime report (security.cpp:37-39 @ f4bec41).
        if (io.github.jvmmw.actor.ToolConditionRules.decide(unit).refusal()
                == io.github.jvmmw.actor.ToolConditionRules.Refusal.BROKEN_TOOL) {
            return;
        }
        io.github.jvmmw.esm.CellRef target = cellBuilder.lookedRef(eye, lookDir);
        if (target == null) {
            return;
        }
        boolean pick = "LOCK".equals(tool.rec);
        int uses = unit.chargeInt == -1 ? tool.toolUses : unit.chargeInt;
        float agility = playerStats.attribute(PlayerStats.ATTRIBUTE_AGILITY);
        float luck = playerStats.attribute(PlayerStats.ATTRIBUTE_LUCK);
        float security = playerStats.skill(PlayerStats.SKILL_SECURITY);
        float fatigueTerm = barterPlayerFatigueTerm();
        int roll = combatRng.nextInt(100);
        io.github.jvmmw.actor.SecurityRules.Attempt attempt;
        if (pick) {
            attempt = io.github.jvmmw.actor.SecurityRules.pickLock(target.lockLevel,
                isDoorOrContainerRef(target), uses, tool.toolQuality, agility, luck, security,
                fatigueTerm, roll);
        } else {
            EsmSpell trapSpell = target.trap == null || target.trap.isEmpty() || loadedCell == null
                ? null : loadedCell.spells.get(target.trap.toLowerCase(java.util.Locale.ROOT));
            int trapPoints = MagicRules.spellCost(trapSpell,
                loadedCell == null ? null : loadedCell.magicEffectsByIndex);
            attempt = io.github.jvmmw.actor.SecurityRules.probeTrap(
                target.trap == null || target.trap.isEmpty(), uses, tool.toolQuality, trapPoints,
                agility, luck, security, fatigueTerm, roll);
        }
        if (!attempt.attempted()) {
            return;
        }
        // Attempt sound (character.cpp:1742-1746 / 1759-1762 @ f4bec41):
        // the SOUN record positionally at the target, like the gate sounds.
        if (audio != null && loadedCell != null && attempt.sound() != null) {
            io.github.jvmmw.esm.EsmSound sound = loadedCell.sounds.get(
                attempt.sound().toLowerCase(java.util.Locale.ROOT));
            if (sound != null) {
                playPositionalSound(sound, target.pos[0], target.pos[1], target.pos[2]);
            }
        }
        // unlockAttempted (mechanicsmanagerimp.cpp:964-975 @ f4bec41):
        // pick and probe alike report trespassing on an owned,
        // locked/trapped target.
        if ((target.lockLevel != 0 || target.locked
                || (target.trap != null && !target.trap.isEmpty()))
                && !crimeAllowedToUse(target)) {
            commitCrime(io.github.jvmmw.actor.CrimeRules.TRESPASSING,
                crimeNpcRecord(target.owner), target.faction, 0, false);
        }
        playerAttackCooldownLeft = 1f;
        unit.setCharge(attempt.usesAfter());
        if (attempt.usesAfter() <= 0) {
            EquipRules.unequipUnitSlot(wornUnits, EquipRules.SLOT_CARRIED_RIGHT);
            syncWornUnitsToStore();
            // security.cpp:75-76 @ f4bec41: the spent tool leaves the
            // inventory instead of staying as a broken stack.
            playerStore.remove(unit, 1);
            cellBuilder.rebuildPlayerAvatar(wornIdList());
        }
        if (attempt.message() != null) {
            queueMessage(attempt.message());
        }
        if (attempt.success()) {
            if (pick) {
                io.github.jvmmw.actor.LockTrapGate.applyUnlock(target);
            } else {
                io.github.jvmmw.actor.LockTrapGate.clearTrap(target);
            }
            playerSkillUsed(PlayerStats.SKILL_SECURITY,
                pick ? SkillRules.USE_SECURITY_PICK_LOCK : SkillRules.USE_SECURITY_DISARM_TRAP, 1f);
        }
    }

    private boolean isDoorOrContainerRef(io.github.jvmmw.esm.CellRef target) {
        for (io.github.jvmmw.render.DoorSwing.Placed p : cellBuilder.doors.doors) {
            if (p.cellRef == target) {
                return true;
            }
        }
        for (io.github.jvmmw.render.ContainerOpen.Placed p : cellBuilder.containers.containers) {
            if (p.cellRef == target) {
                return true;
            }
        }
        return false;
    }

    private void playerAttack() {
        if (cellBuilder == null || loadedCell == null || isLoading()) {
            return;
        }
        if (uiStack == null || !"-".equals(uiStack.currentName())) {
            return;
        }
        if (playerAttackCooldownLeft > 0f) {
            return;
        }
        pruneWorn();
        EsmObject heldTool = wornObject(EquipRules.SLOT_CARRIED_RIGHT);
        if (heldTool != null && ("LOCK".equals(heldTool.rec) || "PROB".equals(heldTool.rec))) {
            playerSecurityAttempt(heldTool);
            return;
        }
        EsmObject ranged = rangedWeapon();
        if (ranged != null) {
            beginDraw(ranged);
            return;
        }
        // OpenMW apps/openmw/mwclass/weapon.cpp:97-105 @ f4bec41:
        // thrown goes to CarriedRight as a stack; thrown weapons are
        // the weapon and the ammo, so they draw like ranged weapons.
        EsmObject thrown = thrownWeapon();
        if (thrown != null) {
            beginDraw(thrown);
            return;
        }
        EsmObject weapon = meleeWeapon();
        if (playerSwingTiming.phase() != io.github.jvmmw.actor.SwingTimingRules.Phase.READY) {
            return;
        }
        boolean hasWeapon = weapon != null;
        double speed = hasWeapon ? weapon.weaponSpeed : 1.0;
        playerAttackCooldownLeft = (float) CombatRules.attackCooldownSeconds(speed);
        playerSwingWeapon = weapon;
        playerSwingType = combatRng.nextInt(3);
        playerSwingStrength = 1f;
        cellBuilder.playerWindUpAnim(weapon, playerSwingType);
    }

    /**
     * Timed-swing hit moment (character.cpp:1088-1112 @ f4bec41): the
     * strike body formerly inline in playerAttack, at the sampled
     * swing strength instead of a flat 1.0.
     */
    private void playerSwingStrike() {
        if (cellBuilder == null || loadedCell == null || isLoading()) {
            return;
        }
        EsmObject weapon = playerSwingWeapon;
        boolean hasWeapon = weapon != null;
        float swingStrength = playerSwingStrength;
        CombatRules.Fighter fighter = buildPlayerFighter();
        fighter.attackStrength = swingStrength;
        int skillIdx = CombatRules.SKILL_HAND_TO_HAND;
        if (hasWeapon) {
            int weaponSkill = CombatRules.weaponSkillFor(weapon.weaponType);
            if (weaponSkill >= 0) {
                skillIdx = weaponSkill;
            }
            fighter.weaponWeight = weapon.weight;
        }
        fighter.skill = playerStats.skill(skillIdx);
        if (DebugVars.balancedCombat) {
            fighter.strength += Math.min(20, fighter.skill / 5);
        }
        int attackType = playerSwingType;
        double reach = hasWeapon
            ? CombatRules.meleeReach(true, weapon.weaponReach > 0f ? weapon.weaponReach : 1.0, true)
            : CombatRules.meleeReach(false, 0.0, true);
        float fwdX = lookDir.x;
        float fwdY = -lookDir.z;
        SceneNode target = cellBuilder.meleeTarget((float) reach, eye, fwdX, fwdY);
        // OpenMW combat.cpp:472-508 @ f4bec41: bare-hand hits on a
        // paralyzed or knocked-down victim deal health damage. Factor
        // 2 is the launcher-strength default.
        boolean victimParalyzed = target != null && cellBuilder.meleeTargetParalyzed(target);
        boolean victimKnockedDown = target != null && cellBuilder.meleeTargetKnockedDown(target);
        boolean targetWasDead = target == null || cellBuilder.vitalsOf(target) == null
            || cellBuilder.vitalsOf(target).dead();
        double raw = hasWeapon
            ? CombatRules.weaponDamage(weapon, attackType, swingStrength, fighter.strength,
                playerNormalizedHealth(weapon))
            : CombatRules.handToHandDamage(fighter.skill, fighter.strength, swingStrength,
                victimParalyzed, victimKnockedDown, playerStats.isWerewolf(), 2,
                scriptGlobalFloat("sWerewolfClawMult", 1f));
        // OpenMW combat.cpp:209-222 @ f4bec41: silver bites a werewolf victim.
        if (hasWeapon && target != null) {
            raw = CombatRules.applyWerewolfSilverMult((float) raw, weapon.weaponFlags,
                cellBuilder.targetWerewolf(target));
        }
        CombatRules.Strike strike = null;
        if (target != null) {
            strike = cellBuilder.playerStrike(target, fighter, raw, combatRng);
        }
        if (strike == null) {
            strike = new CombatRules.Strike(false, false, 0.0,
                CombatRules.attackFatigueCost(fighter), 0.0);
        }
        if (!hasWeapon && strike.hit) {
            // combat.cpp:510-523 @ f4bec41: bare-hand landed hits sound;
            // health-damage hits on helpless victims stay silent.
            playCombatSound(null, io.github.jvmmw.esm.CombatSoundRules.Kind.HIT,
                true, victimParalyzed || victimKnockedDown, null);
        }
        // OpenMW npc.cpp:635/655 @ f4bec41: weapon wear from the post-adjust damage, hit or miss.
        if (hasWeapon && target != null) {
            wearPlayerHeldWeapon(weapon, raw, strike.hit);
        }
        playerVitals.fatigue = Math.max(0f, playerVitals.fatigue - (float) strike.fatigueCost);
        // OpenMW npc.cpp:835-837 @ f4bec41: a werewolf attacker's kill
        // counts toward their werewolf kills.
        if (strike.hit && !strike.blocked && target != null && !targetWasDead
                && playerStats.isWerewolf()
                && cellBuilder.vitalsOf(target) != null && cellBuilder.vitalsOf(target).dead()) {
            playerStats.addWerewolfKill();
        }
        if (strike.hit && target != null) {
            // OpenMW npc.cpp:668-673 @ f4bec41: a passed hit roll trains the weapon skill.
            playerSkillUsed(skillIdx, SkillRules.USE_WEAPON_SUCCESSFUL_HIT, 1f);
        }
        if (strike.hit && target != null && weapon != null) {
            // Charge-gated inside; the Enchant train banks through the drain.
            cellBuilder.applyWeaponEnchantByPlayer(target, weapon, false);
        }
        String who = target != null && target.name != null ? target.name : "?";
        if (!strike.hit) {
            Gdx.app.log("JVM-MW", "combat miss target=" + who);
        } else if (strike.blocked) {
            Gdx.app.log("JVM-MW", "combat blocked target=" + who);
        } else {
            Gdx.app.log("JVM-MW", "combat hit target=" + who + " dmg=" + Math.round(strike.damage));
            if (target != null && strike.damage > 0) {
                enemyTarget = target;
                enemyBarLeft = ENEMY_BAR_TIME;
            }
        }
    }

    /**
     * Per-frame timed melee swing tick (SwingTimingRules): starts are
     * owned by playerAttack presses; this drives release (strength
     * sample + segment + swish), the hit-key strike, and follow.
     */
    private void tickPlayerSwing() {
        if (cellBuilder == null || loadedCell == null || isLoading()
                || uiStack == null || !"-".equals(uiStack.currentName())
                || drawingRanged
                || playerSwingTiming.phase() == io.github.jvmmw.actor.SwingTimingRules.Phase.READY) {
            return;
        }
        EsmObject weapon = playerSwingWeapon;
        String type = CombatRules.attackTypeName(Math.max(0, playerSwingType));
        String group = weapon != null ? CombatRules.weaponAnimGroup(weapon.weaponType) : "handtohand";
        float animTime = cellBuilder.playerAnimTime(group);
        float minT = cellBuilder.playerTextKeyTime(group, type + " min attack");
        float maxT = cellBuilder.playerTextKeyTime(group, type + " max attack");
        float hitT = cellBuilder.playerTextKeyTime(group, type + " hit");
        boolean cancel = weapon != null && meleeWeapon() != weapon;
        io.github.jvmmw.actor.SwingTimingRules.Phase phase = playerSwingTiming.phase();
        io.github.jvmmw.actor.SwingTimingRules.Step step = playerSwingTiming.tick(
            new io.github.jvmmw.actor.SwingTimingRules.Input(
                attackHeldKey || attackHeldMouse,
                playerAttackCooldownLeft <= 0f && !playerVitals.dead(),
                cancel,
                false,
                animTime, minT, maxT,
                combatRng.nextFloat(),
                hitT >= 0f && animTime >= hitT,
                phase == io.github.jvmmw.actor.SwingTimingRules.Phase.RELEASE && hitT >= 0f && animTime >= hitT,
                phase == io.github.jvmmw.actor.SwingTimingRules.Phase.FOLLOW
                    && cellBuilder.playerSwingAnimFinished()));
        if (step.cancelled() || step.finished()) {
            playerSwingWeapon = null;
            playerSwingType = -1;
            return;
        }
        if (step.released()) {
            playerSwingStrength = step.strength();
            cellBuilder.playerReleaseAnim(weapon, playerSwingType, step.strength());
            // character.cpp:1249-1268 @ f4bec41: the swish plays at release.
            playCombatSound(weapon, io.github.jvmmw.esm.CombatSoundRules.Kind.SWING,
                weapon == null, false, null);
        }
        if (step.hitMoment()) {
            playerSwingStrike();
        }
        if (step.followStarted()) {
            cellBuilder.playerFollowAnim(weapon, playerSwingType, step.strength());
        }
    }

    /** Advance the spell selection with wrap and log it. Same guards as casting, minus the draw. */
    private void cycleSpellSelected() {
        if (cellBuilder == null || loadedCell == null || isLoading() || playerVitals.dead()) {
            return;
        }
        if (uiStack == null || !"-".equals(uiStack.currentName())) {
            return;
        }
        if (spellListProvider == null) {
            return;
        }
        // spellwindow.cpp:246-303 @ f4bec41: one cycle over the unified
        // spell + enchanted-item list, skipping stacks of the current row.
        io.github.jvmmw.actor.SpellListModel model = io.github.jvmmw.actor.SpellListModel.build(
            spellListProvider.spells(), spellListProvider.items(), "",
            knownSpells.getSelectedSpell(),
            io.github.jvmmw.actor.PlayerSpellSelection.selectedItemId(playerStore),
            loadedCell.magicEffectsByIndex, PlayerStats.SKILL_NAMES, PlayerStats.ATTRIBUTE_NAMES);
        if (model.getItemCount() == 0) {
            return;
        }
        io.github.jvmmw.actor.PlayerSpellSelection.applyNext(knownSpells, playerStore, model, true, row -> {
            ItemUnit current = io.github.jvmmw.actor.PlayerSpellSelection.selectedUnit(playerStore);
            ItemUnit candidate = io.github.jvmmw.actor.PlayerSpellSelection.resolveUnit(
                playerStore, wornUnits.values(), row.id());
            if (current == null || candidate == null) {
                return false;
            }
            return playerStore.stacks(current, candidate, stackUnit -> {
                EsmObject stackObj = stackUnit.obj != null ? stackUnit.obj
                    : loadedCell.objects.get(stackUnit.recordId.toLowerCase(java.util.Locale.ROOT));
                if (stackObj == null || stackObj.enchantId == null) {
                    return 0f;
                }
                EsmEnchantment stackEnchant = loadedCell.enchants.get(
                    stackObj.enchantId.toLowerCase(java.util.Locale.ROOT));
                return stackEnchant == null ? 0f
                    : MagicRules.enchantmentCharge(stackEnchant, loadedCell.magicEffectsByIndex);
            });
        });
        Gdx.app.log("JVM-MW", "spell selected=" + knownSpells.getSelectedSpell()
            + " item=" + io.github.jvmmw.actor.PlayerSpellSelection.selectedItemId(playerStore));
    }

    private static boolean spellHasRange(EsmSpell spell, int range) {
        for (EsmEffect line : spell.effects) {
            if (line.range == range) {
                return true;
            }
        }
        return false;
    }

    /** Display name of the selected spell for the HUD box, empty when none resolves. */
    private String selectedSpellName() {
        if (loadedCell == null) {
            return "";
        }
        EsmSpell spell = loadedCell.spells.get(knownSpells.getSelectedSpell());
        if (spell == null) {
            // An armed enchanted item reads out like a selected spell.
            ItemUnit armed = io.github.jvmmw.actor.PlayerSpellSelection.selectedUnit(playerStore);
            return armed == null ? "" : barterItemName(armed.recordId);
        }
        return spell.name != null && !spell.name.isEmpty() ? spell.name : spell.id;
    }

    /** ITEX icon of the selected spell's first effect, empty when none resolves. */
    private String selectedSpellIcon() {
        if (loadedCell == null) {
            return "";
        }
        EsmSpell spell = loadedCell.spells.get(knownSpells.getSelectedSpell());
        if (spell == null || spell.effects.isEmpty()) {
            ItemUnit armed = io.github.jvmmw.actor.PlayerSpellSelection.selectedUnit(playerStore);
            if (armed == null) {
                return "";
            }
            EsmObject armedObj = armed.obj != null ? armed.obj
                : loadedCell.objects.get(armed.recordId.toLowerCase(java.util.Locale.ROOT));
            if (armedObj == null || armedObj.enchantId == null || armedObj.enchantId.isEmpty()) {
                return "";
            }
            EsmEnchantment armedEnch = loadedCell.enchants.get(
                armedObj.enchantId.toLowerCase(java.util.Locale.ROOT));
            if (armedEnch == null || armedEnch.effects == null || armedEnch.effects.isEmpty()) {
                return "";
            }
            EsmMagicEffect armedMgef = MagicRules.mgefAt(loadedCell.magicEffectsByIndex,
                armedEnch.effects.get(0).effectId);
            return armedMgef == null ? "" : armedMgef.icon;
        }
        EsmMagicEffect mgef = MagicRules.mgefAt(loadedCell.magicEffectsByIndex,
            spell.effects.get(0).effectId);
        return mgef == null ? "" : mgef.icon;
    }

    /** Equipped weapon (CarriedRight slot) name for the HUD weapon box, empty for fists. */
    private String equippedWeaponName() {
        EsmObject weapon = equippedWeaponObject();
        if (weapon == null) {
            return "";
        }
        return weapon.name != null && !weapon.name.isEmpty() ? weapon.name : weapon.id;
    }

    /** Equipped weapon icon path for the HUD weapon box, empty when unarmed. */
    private String equippedWeaponIcon() {
        EsmObject weapon = equippedWeaponObject();
        return weapon == null || weapon.icon == null ? "" : weapon.icon;
    }

    private EsmObject equippedWeaponObject() {
        if (loadedCell == null) {
            return null;
        }
        ItemUnit unit = wornUnits.get(EquipRules.SLOT_CARRIED_RIGHT);
        if (unit == null || unit.recordId == null) {
            return null;
        }
        return loadedCell.objects.get(unit.recordId.toLowerCase(Locale.ROOT));
    }

    /** HUD weapon box click toggles the inventory pane (hud.cpp:281-291 @ f4bec41). */
    private void toggleInventoryFromHud() {
        if (isLoading() || uiStack == null) {
            return;
        }
        if ("inventory".equals(uiStack.currentName())) {
            uiStack.pop();
        } else if ("-".equals(uiStack.currentName())) {
            openInventoryPane();
        }
    }

    /** Icon paths of the player's live effects, for the HUD effects strip. */
    private java.util.List<String> activeEffectIcons() {
        java.util.List<String> icons = new java.util.ArrayList<>();
        if (cellBuilder == null || loadedCell == null) {
            return icons;
        }
        for (io.github.jvmmw.actor.EffectInstance inst : cellBuilder.playerEffectsLive()) {
            if (inst == null) {
                continue;
            }
            EsmMagicEffect mgef = MagicRules.mgefAt(loadedCell.magicEffectsByIndex, inst.effectId);
            if (mgef != null && mgef.icon != null && !mgef.icon.isEmpty()) {
                icons.add(mgef.icon);
            }
        }
        return icons;
    }

    /**
     * Breath and drowning (actors.cpp:984-1023 @ f4bec41): underwater the
     * breath pool drains over fHoldBreathTime (20s), then fSuffocationDamage
     * (3/s) applies; out of water it refills instantly to full.
     */
    private void tickBreath() {
        // Submerged test is feet-based (worldimp.cpp:2095-2098 @ f4bec41);
        // Water Breathing exempts (actors.cpp:984-1023 @ f4bec41).
        boolean submerged = loadedCell != null && !loadedCell.interior && renderer != null
            && WaterRules.isSubmerged(eye.y - EYE_HEIGHT, BulletWorld.HEIGHT * 0.5f,
                loadedCell.waterLevel, loadedCell.hasWater);
        boolean waterBreathing = cellBuilder != null
            && cellBuilder.playerEffectAggregate(MagicRules.EFFECT_WATER_BREATHING) > 0;
        float dt = Gdx.graphics == null ? 0f : Gdx.graphics.getDeltaTime();
        float hold = io.github.jvmmw.fallback.FallbackMap.f("fHoldBreathTime", 20f);
        float suffocation = io.github.jvmmw.fallback.FallbackMap.f("fSuffocationDamage", 3f);
        io.github.jvmmw.actor.SwimBreathRules.BreathTick tick =
            io.github.jvmmw.actor.SwimBreathRules.tickBreath(breathTime, submerged, waterBreathing, dt, hold, suffocation);
        breathTime = tick.breathRemaining();
        if (tick.drownDamage() > 0f) {
            playerVitals.damage(tick.drownDamage());
        }
        hud.setBreath(hold > 0f ? Math.max(0f, Math.min(1f, breathTime / hold)) : 0f, tick.submerged());
    }

    /** Show the cell or region name once per cell key (hud.cpp:281-291 @ f4bec41). */
    private void updateCellNameToast() {
        if (loadedCell == null || isLoading()) {
            return;
        }
        String key = currentVfs == null ? "" : currentVfs;
        if (key.equals(lastHudCellKey)) {
            return;
        }
        lastHudCellKey = key;
        String name = loadedCell.name;
        if (name != null && !name.isEmpty()) {
            hud.setCellName(name);
        }
    }

    /** Carried weight over Strength capacity (OpenMW class.cpp:479-496 @ f4bec41). */
    private float playerNormalizedEncumbrance() {
        if (loadedCell == null) {
            return 0f;
        }
        float weight = playerStore.getWeight();
        return MovementRules.normalizedEncumbrance(weight,
            MovementRules.capacity(movementGmsts(), playerStats.attribute(CombatRules.ATTRIBUTE_STRENGTH)));
    }

    /** Player paralysis from live effects (OpenMW getMaxSpeed and getJump gates). */
    private boolean paralyzedPlayer() {
        return cellBuilder != null
            && cellBuilder.playerEffectAggregate(MagicRules.EFFECT_PARALYZE) > 0;
    }

    /**
     * Player top speed in units per second (OpenMW npc.cpp:919-960
     * @ f4bec41, getMaxSpeed). Travel mode keeps the old debug scale.
     * Sneaking rides the Ctrl stance toggle (character.cpp isSneaking).
     */
    /** Feet-level swim test (worldimp.cpp:2100-2103 @ f4bec41; batch next24 slice 1). */
    private boolean playerSwimmingFeet() {
        if (loadedCell == null) {
            return false;
        }
        float waterLevel = loadedCell.waterLevel;
        boolean hasWater = loadedCell.hasWater;
        if (!loadedCell.interior && luaEsm != null) {
            // Cell at the player's position, not the loaded gameplay
            // cell: the loaded cell swaps only after the async recenter
            // load finishes, which left swim state (gravity, speed,
            // animation) on the previous cell's water for seconds.
            int gx = (int) Math.floor(eye.x / io.github.jvmmw.esm.LandRecord.CELL_SIZE);
            int gy = (int) Math.floor(-eye.z / io.github.jvmmw.esm.LandRecord.CELL_SIZE);
            EsmFile.LoadedCell at = luaEsm.exteriorCellAt(gx, gy);
            if (at != null) {
                waterLevel = at.waterLevel;
                hasWater = at.hasWater;
            } else {
                waterLevel = -1f;
                hasWater = false;
            }
        }
        return SwimRules.isSwimmingFeet(eye.y - EYE_HEIGHT, BulletWorld.HEIGHT * 0.5f,
            waterLevel, hasWater);
    }

    private float playerMoveSpeed(boolean running) {
        float enc = playerNormalizedEncumbrance();
        playerEncumbrance = enc;
        if (DebugVars.travelMode) {
            return Math.max(60f, moveScale) * 0.4f * (running ? 30f : 9f);
        }
        float levitate = cellBuilder == null ? 0
            : cellBuilder.playerEffectAggregate(MagicRules.EFFECT_LEVITATE);
        float swift = cellBuilder == null ? 0
            : cellBuilder.playerEffectAggregate(MagicRules.EFFECT_SWIFT_SWIM);
        // Deviation from OpenMW (npc.cpp getMaxSpeed returns 0 over capacity):
        // the player still walks at the full-load pace, so test hauls stay
        // mobile. NPCs keep the hard stop in MovementRules.
        if (enc > 1f) {
            enc = 1f;
        }
        // OpenMW npc.cpp:1070-1072 @ f4bec41: inventory weight is
        // ignored whole in werewolf form.
        if (playerStats.isWerewolf()) {
            enc = 0f;
        }
        // OpenMW npc.cpp:919-960, :956-957 @ f4bec41: getMaxSpeed with
        // live GMSTs; a running werewolf gains fWereWolfRunMult (its
        // draw state is always Nothing here: a werewolf wears no weapon
        // into the field).
        return MovementRules.npcMaxSpeed(movementGmsts(),
            playerStats.attribute(CombatRules.ATTRIBUTE_SPEED),
            playerStats.skill(PlayerStats.SKILL_ATHLETICS), enc,
            playerSneaking, running, playerSwimmingFeet(), levitate, swift,
            paralyzedPlayer(), playerStats.stats().getKnockedDown(), playerVitals.dead(),
            playerStats.isWerewolf(), true);
    }

    /** Player as a spell caster for potion and ingredient delivery (no spell record, so the uncapped chance reads 0). */
    /**
     * Batch BR: a Mark line landing on the player stores the
     * marked position (spelleffects.cpp:497-505 @ f4bec41).
     * Teleporting is always enabled in this port today, so the
     * disabled-teleport gate passes; the sTeleportDisabled
     * message arrives with that setting if it ever exists.
     */
    private void landPlayerMark(java.util.List<io.github.jvmmw.esm.EsmEffect> lines) {
        if (lines == null || loadedCell == null || playerStats == null) {
            return;
        }
        for (io.github.jvmmw.esm.EsmEffect line : lines) {
            if (line.effectId == MagicRules.EFFECT_RECALL) {
                // Batch BS: Recall teleports to the mark
                // (spelleffects.cpp:506-530 @ f4bec41); no mark is a
                // silent no-op; teleporting is always enabled here.
                var decision = playerStats.markedPosition()
                    .decideRecall(line.effectId, true, true);
                if (decision.teleports()) {
                    var target = decision.target();
                    var dest = DoorSwing.InteriorTeleport.to(
                        target.interior() ? target.cellId() : "",
                        new float[] {target.x(), target.z(), -target.y()},
                        new float[] {0f, 0f, target.rotZ()});
                    if (target.interior()) {
                        startInteriorTeleport(dest);
                    } else {
                        startExteriorTeleport(dest);
                    }
                }
                return;
            }
            if (line.effectId != MagicRules.EFFECT_MARK) {
                continue;
            }
            boolean interior = loadedCell.interior;
            var candidate = new io.github.jvmmw.actor.PlayerMarkedPosition.MarkedPosition(
                (float) eye.x, (float) -eye.z, (float) eye.y, yaw,
                interior ? loadedCell.name : "", "", interior);
            playerStats.markedPosition().tryMark(line.effectId, true, true, candidate);
            return;
        }
    }

    private MagicRules.Caster playerCaster() {
        double fatigueTerm = CombatRules.fatigueTerm(playerVitals.fatigue, playerVitals.baseFatigue);
        double sound = cellBuilder == null ? 0 : cellBuilder.playerEffectAggregate(MagicRules.EFFECT_SOUND);
        double silence = cellBuilder == null ? 0 : cellBuilder.playerEffectAggregate(MagicRules.EFFECT_SILENCE);
        double uncapped = MagicRules.uncappedCastChance(null,
            loadedCell == null ? null : loadedCell.magicEffectsByIndex,
            MagicRules.schoolSkills(playerStats.modifiedSkills()), playerStats.attribute(2), playerStats.luck(),
            fatigueTerm, sound, silence, playerVitals.magicka, false, true);
        return new MagicRules.Caster(playerStats.attribute(2), playerStats.luck(), fatigueTerm, uncapped);
    }

    /**
     * One cast attempt at the selected spell. Payment lands at cast
     * start before the chance roll, so a failed cast still costs;
     * under cost the cast fizzles unpaid. Balanced combat does not
     * guarantee the roll: the cast roll is the hit roll (phase 84).
     * Delivery runs self, then touch, then target.
     */
    /** Armed enchanted item firing (spellcasting.cpp:276-368 @ f4bec41). */
    private void castSelectedItem(ItemUnit unit) {
        EsmObject obj = unit.obj != null ? unit.obj
            : loadedCell.objects.get(unit.recordId.toLowerCase(java.util.Locale.ROOT));
        if (obj == null || obj.enchantId == null || obj.enchantId.isEmpty()) {
            return;
        }
        EsmEnchantment enchant = loadedCell.enchants.get(
            obj.enchantId.toLowerCase(java.util.Locale.ROOT));
        EsmMagicEffect[] mgefs = loadedCell.magicEffectsByIndex;
        io.github.jvmmw.actor.CastOnUseItem.Result result =
            io.github.jvmmw.actor.CastOnUseItem.fire(playerStore, unit, enchant, mgefs,
                playerStats.skill(PlayerStats.SKILL_ENCHANT), false);
        if (!result.fired()) {
            String key = result.decision().messageKey();
            if (key != null && !key.isEmpty()) {
                queueMessage(key);
            }
            // spellcasting.cpp:320-330 @ f4bec41: the school failure
            // sound plays (synthesized per-school table, store.cpp:889-894).
            if (result.decision().refusal()
                    == io.github.jvmmw.actor.CastOnUseItem.Refusal.INSUFFICIENT_CHARGE) {
                String failId = io.github.jvmmw.esm.CombatSoundRules.insufficientChargeSound(
                    enchant, mgefs, io.github.jvmmw.esm.CombatSoundRules.schoolFailureSounds());
                if (!failId.isEmpty()) {
                    playUiSound(failId);
                }
            }
            Gdx.app.log("JVM-MW", "item cast refused item=" + unit.recordId);
            return;
        }
        if (result.decision().trainsEnchantUse()) {
            playerSkillUsed(PlayerStats.SKILL_ENCHANT, SkillRules.USE_ENCHANT_USE_MAGIC_ITEM, 1f);
        }
        pruneWorn();
        syncWornUnitsToStore();
        EsmSpell spell = new EsmSpell();
        spell.id = obj.id;
        spell.type = EsmSpell.TYPE_SPELL;
        if (enchant != null) {
            spell.effects.addAll(enchant.effects);
        }
        String typeName = "target";
        if (!spell.effects.isEmpty()) {
            String range = MagicRules.rangeName(spell.effects.get(0).range);
            if (!"?".equals(range)) {
                typeName = range;
            }
        }
        cellBuilder.playerCastAnim(typeName);
        cellBuilder.spawnFlash(eye.x + lookDir.x * 64f, eye.y + lookDir.y * 64f,
            eye.z + lookDir.z * 64f, io.github.jvmmw.render.ProjectilePool.spellElement(spell));
        lastCastInfo = "cast-ok";
        double willpower = playerStats.attribute(2);
        double luck = playerStats.luck();
        double fatigueTerm = CombatRules.fatigueTerm(playerVitals.fatigue, playerVitals.baseFatigue);
        MagicRules.Caster caster = new MagicRules.Caster(willpower, luck, fatigueTerm, 100.0);
        if (spellHasRange(spell, 0)) {
            cellBuilder.applyPlayerSpell(spell.effects, 0, mgefs, spell.id, caster, true, false);
            cellBuilder.tickPlayerEffects(0f, playerVitals, playerStats.stats());
            landPlayerMark(spell.effects);
        }
        if (spellHasRange(spell, 1)) {
            float reach = (float) CombatRules.meleeReach(false, 0.0);
            SceneNode target = cellBuilder.meleeTarget(reach, eye, lookDir.x, -lookDir.z);
            if (target != null) {
                cellBuilder.touchStrike(target, spell.effects, mgefs, spell.id, caster);
            }
        }
        if (spellHasRange(spell, 2)) {
            float vel = (float) MagicRules.boltSpeed(MagicRules.TARGET_SPELL_MAX_SPEED,
                MagicRules.averageMgefSpeed(spell.effects, mgefs));
            cellBuilder.spawnBolt(
                eye.x + lookDir.x * 48f, eye.y + lookDir.y * 48f, eye.z + lookDir.z * 48f,
                lookDir.x * vel, lookDir.y * vel, lookDir.z * vel, spell, mgefs,
                (float) willpower, (float) luck, (float) fatigueTerm, 100f);
        }
        Gdx.app.log("JVM-MW", "cast item=" + obj.id);
    }

    /** Open the quickkey assignment menu (F1; bindingsmanager.cpp:267 @ f4bec41). */
    private void openQuickKeys() {
        if (quickKeysScreen == null || uiStack == null || isLoading()) {
            return;
        }
        quickKeys.validateAll(new QuickKeys.InventoryProvider() {
            @Override
            public int countOf(String id) {
                return id == null ? 0 : playerStore.count(id);
            }

            @Override
            public String findReplacementId(String id) {
                return id;
            }
        });
        quickKeysScreen.show(quickKeys);
        pushService(quickKeysScreen);
    }

    /** Restore saved quickkey slots (quickkeys.hpp:16-23 @ f4bec41 saved values). */
    private void restoreQuickKeys(SaveSnapshot s) {
        quickKeys.clear();
        java.util.List<SaveSnapshot.QuickKey> saved = s.quickKeys();
        for (int slot = 0; slot < QuickKeys.SLOT_COUNT && slot < saved.size(); slot++) {
            SaveSnapshot.QuickKey entry = saved.get(slot);
            if (entry == null) {
                continue;
            }
            String id = entry.id() == null ? "" : entry.id();
            String name = id;
            if (loadedCell != null && !id.isEmpty()) {
                if (entry.typeValue() == QuickKeys.Type.MAGIC.savedValue) {
                    EsmSpell spell = loadedCell.spells.get(id.toLowerCase(java.util.Locale.ROOT));
                    if (spell != null && spell.name != null && !spell.name.isEmpty()) {
                        name = spell.name;
                    }
                } else if (loadedCell.objects != null) {
                    EsmObject obj = loadedCell.objects.get(id.toLowerCase(java.util.Locale.ROOT));
                    if (obj != null && obj.name != null && !obj.name.isEmpty()) {
                        name = obj.name;
                    }
                }
            }
            switch (entry.typeValue()) {
                case 0 -> quickKeys.assignItem(slot, id, name);
                case 1 -> quickKeys.assignMagic(slot, id, name);
                case 2 -> quickKeys.assignMagicItem(slot, id, name);
                default -> quickKeys.unassign(slot);
            }
        }
    }

    /** Execute one digit quickkey press (quickkeysmenu.cpp:357-466 @ f4bec41). */
    private void dispatchQuickKey(int keycode) {
        java.util.Map<String, QuickKeyDispatch.Carried> carried = new java.util.HashMap<>();
        java.util.Set<ItemUnit> wornSet = new java.util.HashSet<>(wornUnits.values());
        for (ItemUnit unit : playerStore.liveEntries()) {
            if (unit == null || unit.recordId == null) {
                continue;
            }
            String id = unit.recordId.toLowerCase(java.util.Locale.ROOT);
            boolean worn = wornSet.contains(unit);
            boolean equippable = unit.obj != null && EquipRules.slotFor(unit.obj) >= 0;
            boolean broken = playerItemBroken(unit);
            QuickKeyDispatch.Carried prev = carried.get(id);
            carried.put(id, new QuickKeyDispatch.Carried(
                (prev == null ? 0 : prev.count()) + 1,
                worn || (prev != null && prev.worn()),
                equippable || (prev != null && prev.equippable()),
                prev == null ? broken : (prev.broken() && broken)));
        }
        QuickKeyDispatch.Resolution r = QuickKeyDispatch.resolve(keycode, quickKeys,
            new java.util.HashSet<>(knownSpells.getSpells()), carried);
        switch (r.kind()) {
            case CAST_SPELL -> io.github.jvmmw.actor.PlayerSpellSelection.selectSpell(
                knownSpells, playerStore, r.id());
            case SELECT_ENCHANT_ITEM -> {
                if (r.needsEquip()) {
                    equipFromInventory(r.id());
                }
                String armedId = r.id();
                boolean nowWorn = wornUnits.values().stream()
                    .anyMatch(u -> u != null && armedId.equalsIgnoreCase(u.recordId));
                r = QuickKeyDispatch.afterEquip(r, nowWorn);
                if (!r.isNoOp()) {
                    ItemUnit armed = io.github.jvmmw.actor.PlayerSpellSelection.resolveUnit(
                        playerStore, wornUnits.values(), r.id());
                    if (armed != null) {
                        io.github.jvmmw.actor.PlayerSpellSelection.selectItem(
                            knownSpells, playerStore, armed);
                    }
                }
            }
            case USE_ITEM -> {
                if (r.needsEquip()) {
                    equipFromInventory(r.id());
                    String armedId = r.id();
                    boolean nowWorn = wornUnits.values().stream()
                        .anyMatch(u -> u != null && armedId.equalsIgnoreCase(u.recordId));
                    r = QuickKeyDispatch.afterEquip(r, nowWorn);
                }
                if (r.steps().contains(QuickKeyDispatch.Step.USE_ITEM)) {
                    useFromInventory(r.id());
                }
            }
            case HAND_TO_HAND -> {
                EquipRules.unequipUnitSlot(wornUnits, EquipRules.SLOT_CARRIED_RIGHT);
                syncWornUnitsToStore();
                refreshAvatarDressing();
                refreshInventoryPane();
            }
            case NO_OP -> {
                if (r.reason() == QuickKeyDispatch.Reason.SPELL_NOT_KNOWN
                        || r.reason() == QuickKeyDispatch.Reason.ITEM_NOT_CARRIED) {
                    String fmt = gmstString("sQuickMenu5", "%s");
                    queueMessage(fmt.contains("%s") ? String.format(fmt, r.name()) : fmt + " " + r.name());
                }
            }
        }
    }

    private void castSelectedSpell() {
        if (cellBuilder == null || loadedCell == null || isLoading()) {
            return;
        }
        if (uiStack == null || !"-".equals(uiStack.currentName())) {
            return;
        }
        if (playerVitals.dead() || drawingRanged) {
            return;
        }
        String spellId = knownSpells.getSelectedSpell();
        EsmSpell spell = loadedCell.spells.get(spellId);
        if (spell == null) {
            // worldimp.cpp:2946-2964 @ f4bec41: with no spell selected,
            // the armed enchanted item casts instead (no roll, no magicka).
            ItemUnit armedItem = io.github.jvmmw.actor.PlayerSpellSelection.selectedUnit(playerStore);
            if (armedItem != null) {
                castSelectedItem(armedItem);
            } else {
                Gdx.app.log("JVM-MW", "unknown spell " + spellId);
            }
            return;
        }
        EsmMagicEffect[] mgefs = loadedCell.magicEffectsByIndex;
        if (!cellBuilder.playerCanRecast(spell, mgefs)) {
            Gdx.app.log("JVM-MW", "cannot recast spell=" + spellId);
            return;
        }
        int cost = MagicRules.spellCost(spell, mgefs);
        double preMagicka = playerVitals.magicka;
        if (preMagicka < cost) {
            lastCastInfo = "fizzle";
            Gdx.app.log("JVM-MW", "fizzle: not enough magicka spell=" + spellId);
            return;
        }
        int[] schools = MagicRules.schoolSkills(playerStats.modifiedSkills());
        double willpower = playerStats.attribute(2);
        double luck = playerStats.luck();
        double fatigueTerm = CombatRules.fatigueTerm(playerVitals.fatigue, playerVitals.baseFatigue);
        double sound = cellBuilder.playerEffectAggregate(MagicRules.EFFECT_SOUND);
        double silence = cellBuilder.playerEffectAggregate(MagicRules.EFFECT_SILENCE);
        double nowHours = renderer.cycle.hoursPassed;
        boolean powerReady = spell.type != EsmSpell.TYPE_POWER
            || knownSpells.canUsePower(spellId, nowHours);
        double chance = MagicRules.castChance(spell, mgefs, schools, willpower, luck, fatigueTerm,
            sound, silence, preMagicka, powerReady);
        double uncapped = MagicRules.uncappedCastChance(spell, mgefs, schools, willpower, luck,
            fatigueTerm, sound, silence, preMagicka, false, powerReady);
        playerVitals.magicka -= cost;
        // OpenMW worldimp.cpp:2854-2863 @ f4bec41: casting also drains
        // fatigue by cost x (base + encumbrance x mult). Both GMSTs are
        // 0 in vanilla data, so the loss is 0 today either way.
        float castFatigueLoss = cost * (MagicRules.FATIGUE_SPELL_BASE
            + playerNormalizedEncumbrance() * MagicRules.FATIGUE_SPELL_MULT);
        playerVitals.fatigue = Math.max(0f, playerVitals.fatigue - castFatigueLoss);
        lastCastInfo = "cast-ok";
        String typeName = "target";
        if (!spell.effects.isEmpty()) {
            String range = MagicRules.rangeName(spell.effects.get(0).range);
            if (!"?".equals(range)) {
                typeName = range;
            }
        }
        cellBuilder.playerCastAnim(typeName);
        if (combatRng.nextInt(100) >= chance) {
            lastCastInfo = "fail(" + (int) chance + "%)";
            cellBuilder.spawnFizzle(eye.x + lookDir.x * 64f, eye.y + lookDir.y * 64f,
                eye.z + lookDir.z * 64f);
            Gdx.app.log("JVM-MW", "spell failed spell=" + spellId);
            return;
        }
        // OpenMW spellcasting.cpp:424-426 @ f4bec41: a successful power
        // cast stamps the once-per-day timer.
        if (spell.type == EsmSpell.TYPE_POWER) {
            knownSpells.usePower(spellId, nowHours);
        }
        // OpenMW spellcasting.cpp:429-430 @ f4bec41: a successful cast trains the school.
        if (MagicRules.spellIncreasesSkill(spell)) {
            int school = MagicRules.effectiveSchoolIndex(spell, mgefs, schools);
            if (school >= 0 && school < MagicRules.SCHOOL_SKILL.length) {
                playerSkillUsed(MagicRules.SCHOOL_SKILL[school], SkillRules.USE_SPELLCAST_SUCCESS, 1f);
            }
        }
        cellBuilder.spawnFlash(eye.x + lookDir.x * 64f, eye.y + lookDir.y * 64f,
            eye.z + lookDir.z * 64f, io.github.jvmmw.render.ProjectilePool.spellElement(spell));
        MagicRules.Caster caster = new MagicRules.Caster(willpower, luck, fatigueTerm, uncapped);
        if (spellHasRange(spell, 0)) {
            cellBuilder.applyPlayerSpell(spell.effects, 0, mgefs, spell.id, caster, true, false);
            cellBuilder.tickPlayerEffects(0f, playerVitals, playerStats.stats());
            landPlayerMark(spell.effects);
        }
        if (spellHasRange(spell, 1)) {
            float reach = (float) CombatRules.meleeReach(false, 0.0);
            SceneNode target = cellBuilder.meleeTarget(reach, eye, lookDir.x, -lookDir.z);
            if (target == null) {
                lastCastInfo = "touch-miss";
                Gdx.app.log("JVM-MW", "no target in reach spell=" + spellId);
            } else {
                cellBuilder.touchStrike(target, spell.effects, mgefs, spell.id, caster);
            }
        }
        if (spellHasRange(spell, 2)) {
            float vel = (float) MagicRules.boltSpeed(MagicRules.TARGET_SPELL_MAX_SPEED,
                MagicRules.averageMgefSpeed(spell.effects, mgefs));
            boolean spawned = cellBuilder.spawnBolt(
                eye.x + lookDir.x * 48f, eye.y + lookDir.y * 48f, eye.z + lookDir.z * 48f,
                lookDir.x * vel, lookDir.y * vel, lookDir.z * vel, spell, mgefs,
                (float) willpower, (float) luck, (float) fatigueTerm, (float) uncapped);
            lastCastInfo = "bolt" + (int) vel + (spawned ? "" : "-full");
            if (!spawned) {
                Gdx.app.log("JVM-MW", "bolt pool full spell=" + spellId);
            }
        }
        Gdx.app.log("JVM-MW", "cast spell=" + spellId + " cost=" + cost);
    }

    /**
     * Start or refuse a bow draw. A worn bow or crossbow with no matching
     * ammo refuses once and never falls back to fists. Re-entering while a
     * draw runs does nothing; the combat timer accumulates hold time.
     */
    private void beginDraw(EsmObject weapon) {
        if (drawingRanged) {
            return;
        }
        // OpenMW apps/openmw/mwmechanics/character.cpp:1325-1331 @
        // f4bec41: the ammo gate applies only when ammoType != None;
        // thrown weapons (ammoType None) are their own ammo, but the
        // stack must still be non-empty (empty-stack idle upstream).
        String ammoId;
        if (CombatRules.isThrownWeaponType(weapon.weaponType)) {
            if (thrownLiveCount(weapon) <= 0) {
                return;
            }
            ammoId = weapon.id.toLowerCase(Locale.ROOT);
        } else {
            ammoId = findAmmoId(weapon);
        }
        if (ammoId == null) {
            if (!drawNoAmmoLogged) {
                drawNoAmmoLogged = true;
                Gdx.app.log("JVM-MW", "ranged no ammo weapon=" + weapon.id);
            }
            return;
        }
        drawingRanged = true;
        drawSeconds = 0f;
        drawWeapon = weapon;
        drawAmmoId = ammoId;
        drawAmmo = loadedCell.objects.get(ammoId);
        drawFromKey = attackFromKey;
        cellBuilder.playerRangedAnim(weapon, false);
    }

    /** Drop an unfinished draw with no shot, no ammo, and no cooldown spent. */
    private void cancelDraw() {
        drawingRanged = false;
        drawSeconds = 0f;
        drawWeapon = null;
        drawAmmo = null;
        drawAmmoId = "";
    }

    /**
     * Fire the held draw along the current look direction, pitch included,
     * so the player tracks a moving target while holding. A tap is a
     * minimum-draw shot. Fatigue, cooldown, and one ammo unit are spent
     * here; the hit roll happens when the arrow arrives.
     */
    /**
     * One successful player skill use. OpenMW skillhandlers.lua @ f4bec41:
     * the gain comes from the skill record use values. Class flags stay
     * misc until character creation exists.
     */
    private void playerSkillUsed(int skillIdx, int useType, float scale) {
        if (loadedCell == null || skillIdx < 0 || skillIdx >= loadedCell.skillsByIndex.length) {
            return;
        }
        EsmSkill skill = loadedCell.skillsByIndex[skillIdx];
        if (skill == null) {
            return;
        }
        boolean major = playerIdentity.isMajor(skillIdx);
        boolean minor = playerIdentity.isMinor(skillIdx);
        boolean sameSpec = playerIdentity.isSameSpecialization(skill);
        if (playerStats.skillUsed(skillIdx, skill, useType, scale, major, minor, sameSpec)) {
            Gdx.app.log("JVM-MW", "skill increased " + PlayerStats.SKILL_NAMES[skillIdx]
                + " to " + playerStats.skill(skillIdx));
            if (playerStats.levelProgress() >= (int) gmstFloat("iLevelUpTotal", SkillRules.LEVEL_UP_TOTAL)) {
                Gdx.app.log("JVM-MW", "level up ready");
            }
        }
    }

    /** Armor skill of a random worn armor piece, or Unarmored when none is worn. */
    private int randomWornArmorSkill() {
        java.util.List<EsmObject> worn = new java.util.ArrayList<>();
        for (EsmObject obj : wornObjects().values()) {
            if (obj != null && "ARMO".equals(obj.rec)) {
                worn.add(obj);
            }
        }
        if (worn.isEmpty()) {
            return SkillRules.SKILL_UNARMORED;
        }
        return SkillRules.armorSkill(worn.get(combatRng.nextInt(worn.size())));
    }

    private void releaseShot() {
        if (!drawingRanged) {
            return;
        }
        EsmObject weapon = drawWeapon;
        EsmObject ammo = drawAmmo;
        String ammoId = drawAmmoId;
        float held = drawSeconds;
        cancelDraw();
        if (weapon == null || ammoId.isEmpty() || cellBuilder == null || loadedCell == null || isLoading()) {
            return;
        }
        if (uiStack == null || !"-".equals(uiStack.currentName())) {
            return;
        }
        double maxSeconds = CombatRules.attackCooldownSeconds(weapon.weaponSpeed);
        double draw = CombatRules.drawStrength(held, 0.0, maxSeconds);
        CombatRules.Fighter fighter = buildPlayerFighter();
        fighter.attackStrength = draw;
        fighter.weaponWeight = weapon.weight;
        int skillIdx = CombatRules.weaponSkillFor(weapon.weaponType);
        fighter.skill = playerStats.skill(skillIdx >= 0 ? skillIdx : CombatRules.SKILL_MARKSMAN);
        if (DebugVars.balancedCombat) {
            fighter.strength += Math.min(20, fighter.skill / 5);
        }
        // OpenMW apps/openmw/mwrender/weaponanimation.cpp:102-143 @
        // f4bec41: thrown uses the weapon as its own projectile
        // (double chop, thrown speed band, one unit consumed);
        // combat.cpp:224-261 @ f4bec41.
        boolean thrown = CombatRules.isThrownWeaponType(weapon.weaponType);
        double raw = thrown
            ? CombatRules.thrownDamage(weapon, draw, fighter.strength)
            : CombatRules.rangedDamage(weapon, ammo, draw, fighter.strength,
                playerNormalizedHealth(weapon));
        double speed = CombatRules.projectileSpeed(draw, thrown);
        float vel = (float) speed;
        boolean spawned = cellBuilder.spawnPlayerShot(
            eye.x + lookDir.x * 48f, eye.y + lookDir.y * 48f, eye.z + lookDir.z * 48f,
            lookDir.x * vel, lookDir.y * vel, lookDir.z * vel, raw, fighter, ammo, weapon);
        if (!spawned) {
            Gdx.app.log("JVM-MW", "ranged pool full, shot refused");
            return;
        }
        pendingRangedSkill = skillIdx >= 0 ? skillIdx : CombatRules.SKILL_MARKSMAN;
        consumeLootUnit(ammoId);
        pruneWorn();
        playerVitals.fatigue = Math.max(0f,
            playerVitals.fatigue - (float) CombatRules.attackFatigueCost(fighter));
        playerAttackCooldownLeft = (float) (maxSeconds / Math.max(0.05f, DebugVars.rangedSpeedMult));
        cellBuilder.playerRangedAnim(weapon, true);
    }

    // OpenMW components/esm3/loadweap.hpp:44 @ f4bec41 (type 11,
    // MarksmanThrown). The live-count gate mirrors findAmmoId's
    // counts>0 check for bows: a bow refuses without ammo, so an
    // exhausted thrown stack must refuse here rather than throw
    // forever (releaseShot's consume leaves a zero-count entry).
    private EsmObject thrownWeapon() {
        EsmObject obj = wornObject(EquipRules.SLOT_CARRIED_RIGHT);
        if (obj == null || !"WEAP".equals(obj.rec)
                || !CombatRules.isThrownWeaponType(obj.weaponType)) {
            return null;
        }
        return thrownLiveCount(obj) > 0 ? obj : null;
    }

    /** Live units of a thrown stack: the worn unit, else carried counts. */
    private int thrownLiveCount(EsmObject weapon) {
        ItemUnit worn = wornUnits.get(EquipRules.SLOT_CARRIED_RIGHT);
        if (worn != null && weapon.id.equalsIgnoreCase(worn.recordId)) {
            return Math.abs(worn.getCount());
        }
        return playerCounts().getOrDefault(weapon.id.toLowerCase(Locale.ROOT), 0);
    }

    /** Bow or crossbow in CarriedRight (types 9 and 10), or null. */
    private EsmObject rangedWeapon() {
        EsmObject obj = wornObject(EquipRules.SLOT_CARRIED_RIGHT);
        if (obj == null || !"WEAP".equals(obj.rec)) {
            return null;
        }
        return CombatRules.isRangedWeaponType(obj.weaponType) ? obj : null;
    }

    /**
     * Owned ammo id a bow or crossbow draws from: the worn ammunition
     * slot first when it matches and is owned, else the first matching
     * id in carry order. Best-by-damage across kinds is deferred.
     */
    private String findAmmoId(EsmObject weapon) {
        if (loadedCell == null) {
            return null;
        }
        int needType = CombatRules.ammoTypeFor(weapon.weaponType);
        if (needType < 0) {
            return null;
        }
        Map<String, Integer> counts = playerCounts();
        ItemUnit wornAmmo = wornUnits.get(EquipRules.SLOT_AMMUNITION);
        if (wornAmmo != null) {
            String key = wornAmmo.recordId.toLowerCase(Locale.ROOT);
            EsmObject obj = loadedCell.objects.get(key);
            if (counts.getOrDefault(key, 0) > 0 && obj != null && "WEAP".equals(obj.rec)
                && obj.weaponType == needType) {
                return key;
            }
        }
        for (String key : counts.keySet()) {
            EsmObject obj = loadedCell.objects.get(key);
            if (obj != null && "WEAP".equals(obj.rec) && obj.weaponType == needType) {
                return key;
            }
        }
        return null;
    }

    /** Melee weapon in CarriedRight (types 0..8), or null for fists. */
    private EsmObject meleeWeapon() {
        EsmObject obj = wornObject(EquipRules.SLOT_CARRIED_RIGHT);
        if (obj == null || !"WEAP".equals(obj.rec)) {
            return null;
        }
        return obj.weaponType >= 0 && obj.weaponType <= 8 ? obj : null;
    }

    /** Player snapshot shared by the swing and the per-frame defender hand-in. */
    private CombatRules.Fighter buildPlayerFighter() {
        CombatRules.Fighter fighter = new CombatRules.Fighter();
        fighter.strength = playerStats.attribute(CombatRules.ATTRIBUTE_STRENGTH);
        fighter.agility = playerStats.attribute(CombatRules.ATTRIBUTE_AGILITY);
        fighter.luck = playerStats.attribute(CombatRules.ATTRIBUTE_LUCK);
        fighter.blockSkill = playerStats.skill(CombatRules.SKILL_BLOCK);
        fighter.willpower = playerStats.attribute(CombatRules.ATTRIBUTE_WILLPOWER);
        fighter.destructionSkill = playerStats.skill(CombatRules.SKILL_DESTRUCTION);
        fighter.fatigueTerm = CombatRules.fatigueTerm(playerVitals.fatigue, playerVitals.baseFatigue);
        fighter.fatigueCurrent = playerVitals.fatigue;
        fighter.fatigueMax = playerVitals.baseFatigue;
        fighter.sneakSkill = playerStats.skill(CombatRules.SKILL_SNEAK);
        EsmObject boots = wornObject(EquipRules.SLOT_BOOTS);
        fighter.bootWeight = boots != null ? boots.weight : 0.0;
        fighter.armorRating = CombatRules.armorRating(wornObjects(), playerNormalizedHealthMap());
        // OpenMW combat.cpp:320-341 @ f4bec41: effect magnitudes into hit chance.
        if (cellBuilder != null) {
            fighter.fortifyAttack = cellBuilder.playerEffectAggregate(MagicRules.EFFECT_FORTIFY_ATTACK);
            fighter.blind = cellBuilder.playerEffectAggregate(MagicRules.EFFECT_BLIND);
            fighter.chameleon = cellBuilder.playerEffectAggregate(MagicRules.EFFECT_CHAMELEON);
            fighter.invisibility = cellBuilder.playerEffectAggregate(MagicRules.EFFECT_INVISIBILITY);
            fighter.sanctuary = cellBuilder.playerEffectAggregate(MagicRules.EFFECT_SANCTUARY);
            fighter.resistNormalWeapons = cellBuilder.playerEffectAggregate(MagicRules.EFFECT_RESIST_NORMAL_WEAPONS);
            fighter.weaknessToNormalWeapons = cellBuilder.playerEffectAggregate(MagicRules.EFFECT_WEAKNESS_TO_NORMAL_WEAPONS);
        }
        EsmObject held = wornObject(EquipRules.SLOT_CARRIED_RIGHT);
        if (held != null && "WEAP".equals(held.rec)) {
            fighter.hasWeapon = true;
            fighter.weaponFlags = held.weaponFlags;
            fighter.weaponEnchanted = held.enchantId != null && !held.enchantId.isEmpty();
        }
        EsmObject shield = wornObject(EquipRules.SLOT_CARRIED_LEFT);
        fighter.hasShield = shield != null && "ARMO".equals(shield.rec)
            && shield.armorType == EsmObject.ARMO_SHIELD;
        return fighter;
    }

    private EsmObject wornObject(int slot) {
        ItemUnit unit = wornUnits.get(slot);
        if (unit == null) {
            return null;
        }
        return unit.obj != null ? unit.obj : barterObject(unit.recordId);
    }

    /** First live player entry of a record (store first-match). */
    private ItemUnit findPlayerUnit(String itemId) {
        return itemId == null ? null : playerStore.search(itemId.toLowerCase(Locale.ROOT));
    }

    /** Condition of one entry; the -1 sentinel reads full. */
    private static int unitHealthCurrent(ItemUnit unit) {
        if (unit == null || unit.obj == null) {
            return 0;
        }
        int max = CombatRules.maxItemHealth(unit.obj);
        return unit.getCharge() == -1 ? max : unit.getCharge();
    }

    private static double unitHealthNormalized(ItemUnit unit) {
        if (unit == null || unit.obj == null) {
            return 1.0;
        }
        int max = CombatRules.maxItemHealth(unit.obj);
        if (max == 0) {
            return 0.0;
        }
        return (double) unitHealthCurrent(unit) / (double) max;
    }

    private void syncWornUnitsToStore() {
        playerStore.setWornUnits(wornUnits.values());
    }

    /** Restack-on-full can replace worn entries; rebind slots to live units. */
    private void rebindWornAfterRestack() {
        boolean changed = false;
        java.util.Iterator<Map.Entry<Integer, ItemUnit>> it = wornUnits.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Integer, ItemUnit> entry = it.next();
            if (!playerStore.entries().contains(entry.getValue())) {
                ItemUnit replacement = findPlayerUnit(entry.getValue().recordId);
                if (replacement != null) {
                    entry.setValue(replacement);
                } else {
                    it.remove();
                }
                changed = true;
            }
        }
        if (changed) {
            syncWornUnitsToStore();
        }
    }

    /** Worn record ids for avatar dressing rebuilds. */
    private java.util.List<String> wornIdList() {
        java.util.List<String> out = new java.util.ArrayList<>();
        for (ItemUnit unit : wornUnits.values()) {
            out.add(unit.recordId);
        }
        return out;
    }

    /** Total carried units (gold coins counted individually). */
    private int totalItemCount() {
        int total = 0;
        for (ItemUnit unit : playerStore.liveEntries()) {
            total += Math.abs(unit.getCount());
        }
        return total;
    }

    /** Add fresh entries of a record (resolved object attached when known). */
    private void addPlayerUnits(String itemId, int count) {
        if (itemId == null || count <= 0) {
            return;
        }
        playerStore.add(new ItemUnit(itemId, barterObject(itemId), count), count, playerMaxCharge());
    }

    /** Normalized condition of the worn unit of a record, full when unworn. */
    private double playerNormalizedHealth(EsmObject obj) {
        if (obj == null || obj.id == null) {
            return 1.0;
        }
        for (ItemUnit unit : wornUnits.values()) {
            if (unit.recordId.equalsIgnoreCase(obj.id)) {
                return unitHealthNormalized(unit);
            }
        }
        return 1.0;
    }

    /** Normalized condition by lowercase record id for the armor rating. */
    private Map<String, Double> playerNormalizedHealthMap() {
        Map<String, Double> out = new HashMap<>();
        for (ItemUnit unit : wornUnits.values()) {
            if (unit.obj != null) {
                out.put(unit.recordId, unitHealthNormalized(unit));
            }
        }
        return out;
    }

    /**
     * OpenMW combat.cpp:410-444 @ f4bec41 (reduceWeaponCondition)
     * for the player's held weapon: wear from the post-adjust
     * damage; a break at zero unequips the worn slot.
     */
    private void wearPlayerHeldWeapon(EsmObject weapon, double damageAfterAdjust, boolean hit) {
        if (weapon == null || !CombatRules.hasItemHealth(weapon)) {
            return;
        }
        ItemUnit held = wornUnits.get(EquipRules.SLOT_CARRIED_RIGHT);
        if (held == null || !held.recordId.equalsIgnoreCase(weapon.id)) {
            return;
        }
        int current = unitHealthCurrent(held);
        int worn = CombatRules.reducedWeaponCondition(current, damageAfterAdjust, hit);
        held.setCharge(worn);
        if (worn == 0) {
            EquipRules.unequipUnitSlot(wornUnits, EquipRules.SLOT_CARRIED_RIGHT);
            syncWornUnitsToStore();
            if (cellBuilder != null) {
                cellBuilder.rebuildPlayerAvatar(wornIdList());
            }
        }
    }

    /** Worn slot to record map for the armor rating. Unknown ids drop out. */
    private Map<Integer, EsmObject> wornObjects() {
        Map<Integer, EsmObject> worn = new HashMap<>();
        if (loadedCell == null) {
            return worn;
        }
        for (Map.Entry<Integer, ItemUnit> entry : wornUnits.entrySet()) {
            EsmObject obj = entry.getValue().obj != null ? entry.getValue().obj
                : loadedCell.objects.get(entry.getValue().recordId.toLowerCase(Locale.ROOT));
            if (obj != null) {
                worn.put(entry.getKey(), obj);
            }
        }
        return worn;
    }

    /** Per-unit constant grants of worn items (activespells.cpp:312-349 @ f4bec41). */
    private java.util.List<io.github.jvmmw.actor.WornConstantEffects.Grant> playerWornConstant() {
        if (loadedCell == null) {
            return java.util.List.of();
        }
        return io.github.jvmmw.actor.WornConstantEffects.desired(
            io.github.jvmmw.actor.WornConstantEffects.fromUnits(wornUnits.values(),
                u -> u.obj != null ? u.obj
                    : loadedCell.objects.get(u.recordId.toLowerCase(java.util.Locale.ROOT)),
                id -> loadedCell.enchants.get(id)));
    }

    /** Known spell-store records in the loaded cell, keyed by lowercase spell id. */
    private java.util.Map<String, EsmSpell> playerKnownSpells() {
        java.util.Map<String, EsmSpell> out = new java.util.HashMap<>();
        if (loadedCell == null) {
            return out;
        }
        for (String id : knownSpells.getSpells()) {
            EsmSpell spell = loadedCell.spells.get(id.toLowerCase(java.util.Locale.ROOT));
            if (spell != null) {
                out.put(spell.id.toLowerCase(java.util.Locale.ROOT), spell);
            }
        }
        return out;
    }

    /** Attack cooldown and the death line, ticked by frame delta beside the cell update. */
    private void tickCombatTimers(float dt) {
        if (DebugVars.balancedCombat && !playerVitals.dead()) {
            playerVitals.fatigue = Math.min(playerVitals.baseFatigue, playerVitals.fatigue + dt);
            playerVitals.magicka = Math.min(playerVitals.baseMagicka, playerVitals.magicka + dt);
        }
        if (uiStack != null && !"-".equals(uiStack.currentName())) {
            castKeyHeld = false;
        }
        if (cellBuilder != null) {
            if (renderer != null) {
                cellBuilder.setSunVisibility(renderer.cycle.sunVis);
            }
            if (loadedCell != null) {
                cellBuilder.refreshPlayerConstantEffects(playerWornConstant(), playerKnownSpells(),
                    loadedCell.magicEffectsByIndex);
            }
            cellBuilder.tickPlayerEffects(dt, playerVitals, playerStats.stats());
            boolean vampNow = cellBuilder.playerEffectAggregate(MagicRules.EFFECT_VAMPIRISM) > 0f;
            if (vampNow != lastPlayerVampire) {
                lastPlayerVampire = vampNow;
                // NpcAnimation::setVampire avatar re-dress (npcanimation.cpp:1132-1143 @ f4bec41).
                if (!playerStats.isWerewolf() && playerIdentity != null && loadedCell != null) {
                    cellBuilder.rebuildPlayerAvatar(playerIdentity, wornIdList());
                }
            }
        }
        if (playerAttackCooldownLeft > 0f) {
            playerAttackCooldownLeft = Math.max(0f, playerAttackCooldownLeft - dt);
        }
        tickPlayerSwing();
        if (drawingRanged) {
            if (cellBuilder == null || loadedCell == null || isLoading()
                || uiStack == null || !"-".equals(uiStack.currentName())
                || (!attackHeldKey && !attackHeldMouse)) {
                cancelDraw();
            } else {
                drawSeconds += dt * Math.max(0.05f, DebugVars.rangedSpeedMult);
                // Holding the attack at full draw looses on its own, then the
                // held-input branch below re-draws after the cooldown.
                if (drawWeapon != null
                    && drawSeconds >= CombatRules.attackCooldownSeconds(drawWeapon.weaponSpeed)) {
                    releaseShot();
                }
            }
        } else if ((attackHeldKey || attackHeldMouse) && playerAttackCooldownLeft <= 0f) {
            playerAttack();
        }
        if (playerDeathLeft > 0f) {
            playerDeathLeft = Math.max(0f, playerDeathLeft - dt);
        }
        if (!playerVitals.dead()) {
            playerDeadShown = false;
        }
    }

    /** Actor strike results after the cell update: damage, block fatigue, death respawn. */
    private void drainCombatResults() {
        float blockFatigue = cellBuilder.drainBlockFatigue();
        if (blockFatigue > 0f) {
            playerVitals.fatigue = Math.max(0f, playerVitals.fatigue - blockFatigue);
        }
        // OpenMW combat.cpp:172-173 @ f4bec41: each player block trains Block.
        int blocks = cellBuilder.drainBlockHits();
        for (int i = 0; i < blocks; i++) {
            playerSkillUsed(CombatRules.SKILL_BLOCK, SkillRules.USE_BLOCK_SUCCESS, 1f);
        }
        // The shield-class block sound plays positionally in the
        // mannequin at the blocker (combat.cpp:141-148 @ f4bec41);
        // the flat drain play would double it.
        float damage = cellBuilder.drainPlayerDamage();
        if (damage > 0f) {
            playerVitals.damage(damage);
        }
        // npc.cpp:813-822 / character.cpp:392 @ f4bec41: per-strike
        // knockdown roll plus the fatigue knockout, evaluated after
        // this frame's damage and block fatigue have landed.
        java.util.List<float[]> knockStrikes = cellBuilder.drainPlayerKnockdownStrikes();
        if (!knockStrikes.isEmpty() && !playerVitals.dead()) {
            io.github.jvmmw.actor.KnockdownRules.Gmsts kd = knockdownGmsts();
            double agility = playerStats.stats().modifiedAttribute(3);
            for (float[] strike : knockStrikes) {
                boolean down = io.github.jvmmw.actor.KnockdownRules.knockDownFromDamage(
                        kd, (float) agility, strike[0], true, combatRng.nextInt(100))
                    || (strike[1] > 0f && io.github.jvmmw.actor.KnockdownRules.isKnockedOut(
                        playerVitals.fatigue, playerVitals.baseFatigue));
                if (down) {
                    playerStats.stats().setKnockedDown(
                        io.github.jvmmw.actor.KnockdownRules.knockdownDurationSeconds());
                    break;
                }
            }
        }
        // OpenMW combat/local.lua:178-188 @ f4bec41: each hit that lands
        // trains a random worn piece (or Unarmored).
        int armorHits = cellBuilder.drainArmorHits();
        for (int i = 0; i < armorHits; i++) {
            playerSkillUsed(randomWornArmorSkill(), SkillRules.USE_ARMOR_HIT_BY_OPPONENT, 1f);
        }
        // OpenMW actors.cpp:1986-1987 @ f4bec41: sneaking unseen trains Sneak.
        int sneakTrains = cellBuilder.drainSneakAvoidNotice();
        for (int i = 0; i < sneakTrains; i++) {
            playerSkillUsed(CombatRules.SKILL_SNEAK, SkillRules.USE_SNEAK_AVOID_NOTICE, 1f);
        }
        // OpenMW spellcasting.cpp:350-351 @ f4bec41: striking enchantments train Enchant.
        int enchantTrains = cellBuilder.drainEnchantStrikes();
        for (int i = 0; i < enchantTrains; i++) {
            playerSkillUsed(PlayerStats.SKILL_ENCHANT, SkillRules.USE_ENCHANT_CAST_ON_STRIKE, 1f);
        }
        float absorbed = cellBuilder.drainPlayerMagicka();
        if (absorbed > 0f) {
            playerVitals.magicka = Math.min(playerVitals.maxMagicka(), playerVitals.magicka + absorbed);
        }
        if (cellBuilder.drainShotResult()) {
            SceneNode target = cellBuilder.shotResultTarget();
            float shotDamage = cellBuilder.shotResultDamage();
            boolean hit = cellBuilder.shotResultHit();
            String who = target != null && target.name != null ? target.name : "?";
            if (!hit) {
                Gdx.app.log("JVM-MW", "ranged miss target=" + who);
            } else {
                Gdx.app.log("JVM-MW", "ranged hit target=" + who + " dmg=" + Math.round(shotDamage));
                if (pendingRangedSkill >= 0) {
                    // OpenMW combat.cpp:274-275 @ f4bec41: a passed shot roll trains the weapon skill.
                    playerSkillUsed(pendingRangedSkill, SkillRules.USE_WEAPON_SUCCESSFUL_HIT, 1f);
                }
                if (target != null && shotDamage > 0f) {
                    enemyTarget = target;
                    enemyBarLeft = ENEMY_BAR_TIME;
                }
            }
            pendingRangedSkill = -1;
        }
        if (cellBuilder.drainSpellResult()) {
            SceneNode target = cellBuilder.spellResultTarget();
            String who = target != null && target.name != null ? target.name : "?";
            Gdx.app.log("JVM-MW", "spell hit target=" + who);
            if (target != null) {
                enemyTarget = target;
                enemyBarLeft = ENEMY_BAR_TIME;
            }
        }
        if (playerVitals.dead() && !playerDeadShown) {
            // Death screen (Load or Main Menu); the dead game is not
            // resumed in place. Exits force-pop the screen (see the
            // DeathScreen listener and the save-load handler).
            playerDeadShown = true;
            cellBuilder.clearPlayerEffects();
            playerVitals.bonusHealth = 0f;
            playerVitals.bonusMagicka = 0f;
            playerVitals.bonusFatigue = 0f;
            castKeyHeld = false;
            cancelDraw();
            playerAttackCooldownLeft = 0f;
            playerDeathLeft = 3f;
            cellBuilder.clearHostiles();
            if (deathScreen != null && uiStack != null) {
                pushService(deathScreen);
                deathScreen.open();
                Gdx.input.setCursorCatched(false);
            }
            Gdx.app.log("JVM-MW", "player died");
        }
    }

    /** Item ids (lowercase) the mannequin currently wears, from its equip picks. */
    private Set<String> wornIds(EsmNpc npc) {
        Set<String> worn = new HashSet<>();
        if (npc == null || loadedCell == null) {
            return worn;
        }
        for (EsmObject item : NpcMannequin.autoEquip(npc, loadedCell)) {
            if (item != null && item.id != null && !item.id.isEmpty()) {
                worn.add(item.id.toLowerCase(java.util.Locale.ROOT));
            }
        }
        return worn;
    }

    private EsmObject barterObject(String itemId) {
        return loadedCell == null ? null
            : loadedCell.objects.get(itemId.toLowerCase(java.util.Locale.ROOT));
    }

    private String barterItemName(String itemId) {
        EsmObject obj = barterObject(itemId);
        return obj != null && obj.name != null && !obj.name.isEmpty() ? obj.name : itemId;
    }

    private int barterBaseValue(String itemId) {
        EsmObject obj = barterObject(itemId);
        if (obj == null) {
            return 0;
        }
        // OpenMW spellutil.cpp:168-183 @ f4bec41 (getPotionValue): the
        // Autocalc flag prices the potion from its effects instead.
        int value;
        if ("ALCH".equals(obj.rec) && (obj.potionFlags & 1) != 0 && loadedCell != null) {
            value = MagicRules.potionValue(obj.effects, loadedCell.magicEffectsByIndex);
        } else {
            value = obj.value;
        }
        // OpenMW misc.cpp:75-107 @ f4bec41 (Miscellaneous::getValue):
        // gold stacks price 1, filled soul gems carry the soul value.
        ItemUnit miscUnit = findPlayerUnit(itemId);
        String soulId = miscUnit == null ? "" : miscUnit.getSoul();
        Integer creatureSoul = null;
        if (soulId != null && !soulId.isEmpty() && loadedCell != null) {
            EsmCreature creature = loadedCell.creatures.get(soulId.toLowerCase(Locale.ROOT));
            creatureSoul = creature == null ? null : creature.soul;
        }
        value = io.github.jvmmw.esm.MiscValue.getValue(value,
            io.github.jvmmw.esm.ContainerStore.isGoldId(itemId),
            miscUnit == null ? 1 : miscUnit.getCount(), soulId, creatureSoul,
            settingsStore != null && settingsStore.getBool("rebalance soul gem values", "Game"),
            itemId);
        // OpenMW tradewindow.cpp:38-46 @ f4bec41 (getEffectiveValue):
        // condition-carrying items price by normalized health.
        if (CombatRules.hasItemHealth(obj)) {
            value = (int) (value * playerNormalizedHealth(obj));
        }
        return value;
    }

    // OpenMW mechanicsmanagerimp.cpp:574-601 @ f4bec41 (getBarterOffer);
    // creature merchants price at base (mechanicsmanagerimp.cpp:578-579).
    private int barterBuyPrice(String itemId) {
        return BarterRules.buyPrice(barterBaseValue(itemId), playerStats.mercantile(),
            barterSellerMercantile(),
            derivedDisposition(barterNpc), playerStats.luck(), playerStats.personality(),
            barterSellerLuck(), barterSellerPersonality(),
            barterPlayerFatigueTerm(), barterSellerFatigueTerm(), barterCreature != null);
    }

    private int barterSellPrice(String itemId) {
        return BarterRules.sellPrice(barterBaseValue(itemId), playerStats.mercantile(),
            barterSellerMercantile(),
            derivedDisposition(barterNpc), playerStats.luck(), playerStats.personality(),
            barterSellerLuck(), barterSellerPersonality(),
            barterPlayerFatigueTerm(), barterSellerFatigueTerm(), barterCreature != null);
    }

    private int barterSellerMercantile() {
        return barterNpc != null && barterNpc.mercantile >= 0 ? barterNpc.mercantile : 25;
    }

    private int barterSellerLuck() {
        return barterNpc != null && barterNpc.luck >= 0 ? barterNpc.luck : 40;
    }

    private int barterSellerPersonality() {
        return barterNpc != null && barterNpc.personality >= 0 ? barterNpc.personality : 40;
    }

    private float barterPlayerFatigueTerm() {
        return (float) CombatRules.fatigueTerm(playerVitals.fatigue, playerVitals.baseFatigue);
    }

    private float barterSellerFatigueTerm() {
        return cellBuilder == null ? (float) CombatRules.FATIGUE_BASE
            : cellBuilder.npcFatigueTerm(barterActorId);
    }

    /** Player carry counts by lowercase id, gold stack excluded. */
    private Map<String, Integer> playerCounts() {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (ItemUnit unit : playerStore.liveEntries()) {
            if (!"gold_001".equals(unit.recordId)) {
                counts.merge(unit.recordId, Math.abs(unit.getCount()), Integer::sum);
            }
        }
        return counts;
    }

    private int playerGoldNow() {
        return playerStore.count("gold_001");
    }

    private int merchantGoldNow() {
        if (barterCreature != null) {
            String key = barterCreature.id == null ? ""
                : barterCreature.id.toLowerCase(java.util.Locale.ROOT);
            return creatureGoldPools.getOrDefault(key,
                    io.github.jvmmw.esm.CreatureMerchantRules.PoolState.fresh()).goldPool();
        }
        return barterMerchantStore == null ? 0 : MerchantStoreRules.goldAmount(barterMerchantStore);
    }

    // ---- Spell services (dialogue services + inventory triggers) ----

    /** Open the save/load dialog over the current stack (boot or in game). */
    private void openSaveScreen() {
        if (saveGameScreen == null) {
            return;
        }
        if (chargenActive) {
            pushChargenScreen(saveGameScreen);
        } else {
            pushService(saveGameScreen);
        }
        saveGameScreen.show();
    }

    /** Any persisted slot under any character (main-menu Load gate). */
    private boolean hasAnySave() {
        if (saveStore == null) {
            return false;
        }
        for (SaveStore.Character character : saveStore.characters()) {
            if (!character.slotsNewestFirst().isEmpty()) {
                return true;
            }
        }
        return false;
    }

    /**
     * F10 in-game Options overlay: the settings window over the live
     * scene, without the fullscreen main menu behind it, so slider
     * and toggle changes (which apply live through the bound
     * writers) are visible as they are made. Second press closes
     * and persists, like OK. Only from the bare HUD (no other
     * screen up) to avoid stacking over dialogue or menus.
     */
    private void toggleSettingsOverlay() {
        if (settingsScreen == null || uiStack == null || chargenActive || isLoading()
                || loadedCell == null) {
            return;
        }
        if (uiStack.topScreen() == settingsScreen) {
            saveSettingsUser();
            popService("settings");
        } else if (uiStack.topScreen() == null) {
            settingsScreen.show();
            pushService(settingsScreen);
            Gdx.input.setCursorCatched(false);
        }
    }

    private void popService(String name) {
        if (uiStack != null && name.equals(uiStack.currentName())) {
            uiStack.pop();
        }
    }

    /**
     * Lay one screen out at the given stage size. onResize lives on
     * each concrete screen, not on UiScreen; this is the single
     * instanceof dispatch used by push paths, the UiStack push hook
     * (chargen screens pushed by ChargenController), and resize().
     * Stage size arrives in design units (gui-scaled viewport).
     */
    private void dispatchScreenResize(UiScreen screen, float w, float h) {
        if (screen instanceof VideoScreen s) {
            s.onResize(w, h);
        } else if (screen instanceof SpellBuyingScreen s) {
            s.onResize(w, h);
        } else if (screen instanceof TravelScreen s) {
            s.onResize(w, h);
        } else if (screen instanceof SpellCreationScreen s) {
            s.onResize(w, h);
        } else if (screen instanceof EnchantingScreen s) {
            s.onResize(w, h);
        } else if (screen instanceof TrainingScreen s) {
            s.onResize(w, h);
        } else if (screen instanceof MerchantRepairScreen s) {
            s.onResize(w, h);
        } else if (screen instanceof CompanionWindow s) {
            s.onResize(w, h);
        } else if (screen instanceof AlchemyScreen s) {
            s.onResize(w, h);
        } else if (screen instanceof RepairScreen s) {
            s.onResize(w, h);
        } else if (screen instanceof RechargeScreen s) {
            s.onResize(w, h);
        } else if (screen instanceof SoulGemScreen s) {
            s.onResize(w, h);
        } else if (screen instanceof ItemSelectionDialog s) {
            s.onResize(w, h);
        } else if (screen instanceof SpellListScreen s) {
            s.onResize(w, h);
        } else if (screen instanceof CharacterScreen s) {
            s.onResize(w, h);
        } else if (screen instanceof InventoryWindow s) {
            s.onResize(w, h);
        } else if (screen instanceof MapScreen s) {
            s.onResize(w, h);
        } else if (screen instanceof io.github.jvmmw.ui.EditNoteScreen s) {
            s.onResize(w, h);
            if (noteDeleteConfirm != null) {
                noteDeleteConfirm.onResize(w, h);
            }
        } else if (screen instanceof DialogueWindowScreen s) {
            s.onResize(w, h);
        } else if (screen instanceof BarterScreen s) {
            s.onResize(w, h);
        } else if (screen instanceof BookWindowScreen s) {
            s.onResize(w, h);
        } else if (screen instanceof JournalWindowScreen s) {
            s.onResize(w, h);
        } else if (screen instanceof ContainerWindow s) {
            s.onResize(w, h);
        } else if (screen instanceof MainMenuScreen s) {
            s.onResize(w, h);
        } else if (screen instanceof CreditsScreen s) {
            s.onResize(w, h);
        } else if (screen instanceof DeathScreen s) {
            s.onResize(w, h);
        } else if (screen instanceof LoadingScreen s) {
            s.onResize(w, h);
        } else if (screen instanceof SaveGameScreen s) {
            s.onResize(w, h);
        } else if (screen instanceof SettingsScreen s) {
            s.onResize(w, h);
        } else if (screen instanceof BirthDialogScreen s) {
            s.onResize(w, h);
        } else if (screen instanceof ChargenNameScreen s) {
            s.onResize(w, h);
        } else if (screen instanceof ClassChoiceScreen s) {
            s.onResize(w, h);
        } else if (screen instanceof ClassQuestionScreen s) {
            s.onResize(w, h);
        } else if (screen instanceof CreateClassScreen s) {
            s.onResize(w, h);
        } else if (screen instanceof PickClassScreen s) {
            s.onResize(w, h);
        } else if (screen instanceof RaceDialogScreen s) {
            s.onResize(w, h);
        } else if (screen instanceof ReviewScreen s) {
            s.onResize(w, h);
        } else if (screen instanceof io.github.jvmmw.ui.LevelUpScreen s) {
            s.onResize(w, h);
        }
    }

    private void pushService(UiScreen screen) {
        if (screen == null || uiStack == null) {
            return;
        }
        uiStack.push(screen);
        if (stage == null) {
            return;
        }
        dispatchScreenResize(screen, stage.getWidth(), stage.getHeight());
    }

    /** Merchant buy-offer over a base value with the talking actor's terms. */
    private int serviceBuyPrice(int baseValue) {
        return BarterRules.buyPrice(baseValue, playerStats.mercantile(),
            barterSellerMercantile(), derivedDisposition(barterNpc), playerStats.luck(),
            playerStats.personality(), barterSellerLuck(), barterSellerPersonality(),
            barterPlayerFatigueTerm(), barterSellerFatigueTerm(), false);
    }

    // ---- Phase 9 slice 1: settings bound writes + save files ----

    /** Write one DebugVars-bound setting through the engine console writers. */
    private void applyBoundSetting(SettingsCatalog.Entry entry, float value) {
        String key = entry.debugVarsKey();
        if (key == null) {
            return;
        }
        String raw;
        if ("guiScale".equals(key)) {
            applyGuiScale(value);
            raw = Float.toString(value);
        } else {
            // Kind-shaped raw text: bool/int DebugVars writers parse
            // strictly ("1"/"0", integers), floats take the decimal.
            raw = switch (entry.kind()) {
                case BOOL -> value > 0.5f ? "1" : "0";
                case INT -> Integer.toString((int) value);
                case FLOAT, STRING -> Float.toString(value);
            };
        }
        io.github.sosgames.engine.core.DebugVars.shared().set(key, raw);
    }

    /**
     * Apply a new gui scaling factor: recompute the combined factor
     * (windowmanagerimp.cpp:207-212 @ f4bec41), reset the stage
     * viewport units, and redispatch resize so every screen relayouts
     * in the new design units. Before the stage exists (boot wiring)
     * only the stored factor is updated; stage creation reads it.
     * Fonts are not reloaded (OpenMW rescales font resolution by
     * ceil(factor) fontloader.cpp:360 @ f4bec41); the bitmap atlases
     * instead sample with nearest magnification (MwFont/MenuTextures),
     * and the main stage draw supersamples at fractional factors
     * (drawStageWithSsaa) so texels land evenly at any factor past 1:1.
     */
    private void applyGuiScale(float userFactor) {
        int windowW = Gdx.graphics == null ? 0 : Gdx.graphics.getWidth();
        int drawableW = Gdx.graphics == null ? 0 : Gdx.graphics.getBackBufferWidth();
        guiScaleFactor = UiScale.guiScale(userFactor, drawableW, windowW);
        if (stage == null || Gdx.graphics == null) {
            return;
        }
        ((ScreenViewport) stage.getViewport()).setUnitsPerPixel(UiScale.unitsPerPixel(
            Gdx.graphics.getWidth(), Gdx.graphics.getHeight(), guiScaleFactor));
        resize(Gdx.graphics.getWidth(), Gdx.graphics.getHeight());
    }

    /** Stage draw with supersampling at fractional combined scale (see uiSsaaTarget). */
    private void drawStageWithSsaa() {
        int w = Gdx.graphics.getWidth();
        int h = Gdx.graphics.getHeight();
        int ss = 0;
        if (guiScaleFactor > 1.05f && w > 0 && h > 0) {
            ss = Math.min(4, Math.max(2, (int) Math.ceil(guiScaleFactor)));
            while (ss > 1 && ((long) w * ss > 8192 || (long) h * ss > 8192)) {
                ss--;
            }
        }
        if (ss <= 1 || stage == null) {
            stage.draw();
            return;
        }
        if (uiSsaaTarget == null || uiSsaaTarget.getWidth() != w * ss || uiSsaaTarget.getHeight() != h * ss) {
            if (uiSsaaTarget != null) {
                uiSsaaTarget.dispose();
            }
            uiSsaaTarget = new com.badlogic.gdx.graphics.glutils.FrameBuffer(
                com.badlogic.gdx.graphics.Pixmap.Format.RGBA8888, w * ss, h * ss, false);
            uiSsaaTarget.getColorBufferTexture().setFilter(
                com.badlogic.gdx.graphics.Texture.TextureFilter.Linear,
                com.badlogic.gdx.graphics.Texture.TextureFilter.Linear);
        }
        ScreenViewport vp = (ScreenViewport) stage.getViewport();
        float upp = vp.getUnitsPerPixel();
        boolean depthWasOn = Gdx.gl.glIsEnabled(GL20.GL_DEPTH_TEST);
        uiSsaaTarget.begin();
        Gdx.gl.glClearColor(0f, 0f, 0f, 0f);
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT);
        Gdx.gl.glDisable(GL20.GL_DEPTH_TEST);
        vp.setUnitsPerPixel(upp / ss);
        vp.update(w * ss, h * ss);
        stage.draw();
        vp.setUnitsPerPixel(upp);
        vp.update(w, h);
        uiSsaaTarget.end();
        Gdx.gl.glViewport(0, 0, w, h);
        if (depthWasOn) {
            Gdx.gl.glEnable(GL20.GL_DEPTH_TEST);
        }
        if (uiBlitBatch == null) {
            uiBlitBatch = new com.badlogic.gdx.graphics.g2d.SpriteBatch();
            uiBlitRegion = new com.badlogic.gdx.graphics.g2d.TextureRegion();
        }
        uiBlitRegion.setTexture(uiSsaaTarget.getColorBufferTexture());
        uiBlitRegion.setRegion(0f, 0f, 1f, 1f);
        uiBlitRegion.flip(false, true);
        uiBlitBatch.setProjectionMatrix(uiBlitOrtho.setToOrtho2D(0f, 0f, w, h));
        uiBlitBatch.begin();
        uiBlitBatch.draw(uiBlitRegion, 0f, 0f, w, h);
        uiBlitBatch.end();
    }

    /** Current store value of a bound entry as the screen float. */
    private float boundSettingValue(SettingsCatalog.Entry entry) {
        return switch (entry.kind()) {
            case BOOL -> settingsStore.getBool(entry.name(), entry.category()) ? 1f : 0f;
            case INT -> settingsStore.getInt(entry.name(), entry.category());
            case FLOAT -> settingsStore.getFloat(entry.name(), entry.category());
            case STRING -> 0f;
        };
    }

    /** Persist the user settings layer (upstream close saves, settingswindow.cpp:1069-1075 @ f4bec41). */
    private void saveSettingsUser() {
        if (settingsStore == null || settingsFilePath == null) {
            return;
        }
        try {
            settingsStore.saveUser(settingsFilePath);
        } catch (Exception e) {
            Gdx.app.log("JVM-MW", "settings.cfg save failed: " + e.getMessage());
        }
    }

    // ---- Phase 8: per-merchant exact-entry stores + gold restock ----

    /** Live actor store when present, else the seeded fallback store. */
    private ContainerStore merchantStoreFor(EsmNpc npc) {
        if (npc == null || npc.id == null || npc.id.isEmpty()) {
            return null;
        }
        String key = npc.id.toLowerCase(java.util.Locale.ROOT);
        if (cellBuilder != null) {
            ContainerStore live = cellBuilder.merchantStoreForNpc(key);
            if (live != null) {
                // Register so a save captures this merchant even when
                // no fallback store or restock entry exists yet. A plain
                // put keeps the fallback tracking the post-restore live
                // store, so a second cell reload restores current stock.
                merchantFallbackStores.put(key, live);
                return live;
            }
        }
        return merchantFallbackStores.computeIfAbsent(key, k -> seedMerchantFallbackStore(npc));
    }

    /** Live creature actor store when present, else the seeded fallback. */
    private ContainerStore merchantStoreFor(io.github.jvmmw.esm.EsmCreature creature) {
        if (creature == null || creature.id == null || creature.id.isEmpty()) {
            return null;
        }
        String key = creature.id.toLowerCase(java.util.Locale.ROOT);
        if (cellBuilder != null) {
            ContainerStore live = cellBuilder.actorStoreForRefId(creature.id);
            if (live != null) {
                merchantFallbackStores.put(key, live);
                return live;
            }
        }
        return merchantFallbackStores.computeIfAbsent(key,
            k -> seedMerchantFallbackStore(creature));
    }

    /** Template-seeded creature merchant store (creature inventory counts). */
    private ContainerStore seedMerchantFallbackStore(io.github.jvmmw.esm.EsmCreature creature) {
        ContainerStore store = new ContainerStore(true);
        if (loadedCell == null || creature.inventoryCounts == null) {
            return store;
        }
        java.util.List<EsmObject.ContItem> items = new java.util.ArrayList<>();
        for (Map.Entry<String, Integer> e : creature.inventoryCounts.entrySet()) {
            items.add(new EsmObject.ContItem(e.getKey(), e.getValue()));
        }
        ItemStoreFill.Resolver resolver = new ItemStoreFill.Resolver() {
            @Override
            public EsmObject resolve(String recordId) {
                return loadedCell.objects.get(recordId);
            }

            @Override
            public io.github.jvmmw.esm.EsmLevi levelledList(String recordId) {
                return loadedCell.levi.get(recordId);
            }
        };
        ItemStoreFill.fillNonRandom(store, items, creature.id, resolver, playerMaxCharge());
        return store;
    }

    /** Template-seeded merchant store (containerstore.cpp:720-730 @ f4bec41 fill arm). */
    private ContainerStore seedMerchantFallbackStore(EsmNpc npc) {
        ContainerStore store = new ContainerStore(true);
        if (loadedCell == null || npc.inventoryCounts == null) {
            return store;
        }
        java.util.List<EsmObject.ContItem> items = new java.util.ArrayList<>();
        for (Map.Entry<String, Integer> e : npc.inventoryCounts.entrySet()) {
            items.add(new EsmObject.ContItem(e.getKey(), e.getValue()));
        }
        ItemStoreFill.Resolver resolver = new ItemStoreFill.Resolver() {
            @Override
            public EsmObject resolve(String recordId) {
                return loadedCell.objects.get(recordId);
            }

            @Override
            public io.github.jvmmw.esm.EsmLevi levelledList(String recordId) {
                return loadedCell.levi.get(recordId);
            }
        };
        ItemStoreFill.fillNonRandom(store, items, npc.id, resolver, playerMaxCharge());
        return store;
    }

    /** Timed gold reset at dialogue open (dialogue.cpp:525-541 @ f4bec41). */
    private void restockMerchantGold(EsmNpc npc) {
        if (npc == null || npc.id == null || npc.id.isEmpty()) {
            return;
        }
        ContainerStore store = merchantStoreFor(npc);
        if (store == null) {
            return;
        }
        String key = npc.id.toLowerCase(java.util.Locale.ROOT);
        int baseGold = DebugVars.merchantGold >= 0f
            ? Math.round(DebugVars.merchantGold) : Math.max(0, npc.gold);
        double now = renderer.cycle.hoursPassed;
        double last = io.github.jvmmw.esm.MerchantRestockRules.lastRestockTimeOrEpoch(
            merchantLastRestock.get(key));
        double delay = io.github.jvmmw.esm.MerchantRestockRules.parseDelayHours(
            gmstFloatOr("fBarterGoldResetDelay",
                (float) io.github.jvmmw.esm.MerchantRestockRules.BARTER_GOLD_RESET_DELAY_HOURS));
        MerchantStoreRules.RestockDecision decision =
            io.github.jvmmw.esm.MerchantRestockRules.applyDialogueOpenRestock(store,
                baseGold, now, last, delay);
        if (decision.restocked()) {
            merchantLastRestock.put(key, decision.lastRestockTimeHours());
        }
    }

    /** Sellable creature counts: store available, gold excluded (no worn picks). */
    private Map<String, Integer> merchantStockCounts(io.github.jvmmw.esm.EsmCreature creature,
            ContainerStore store) {
        Map<String, Integer> counts = new HashMap<>();
        if (store != null) {
            for (ItemUnit entry : store.entries()) {
                if (ContainerStore.GOLD_ID.equals(entry.recordId)) {
                    continue;
                }
                int avail = MerchantStoreRules.availableCount(entry);
                if (avail > 0) {
                    counts.merge(entry.recordId, avail, Integer::sum);
                }
            }
        } else if (creature != null) {
            counts.putAll(BarterRules.sellableStock(creature.inventoryCounts, Set.of()));
        }
        return counts;
    }

    /** Sellable counts from the merchant store: available minus worn picks, gold excluded. */
    private Map<String, Integer> merchantStockCounts(EsmNpc npc, ContainerStore store) {
        Map<String, Integer> counts = new HashMap<>();
        if (store != null) {
            for (ItemUnit entry : store.entries()) {
                if (ContainerStore.GOLD_ID.equals(entry.recordId)) {
                    continue;
                }
                int avail = MerchantStoreRules.availableCount(entry);
                if (avail > 0) {
                    counts.merge(entry.recordId, avail, Integer::sum);
                }
            }
        } else if (npc != null) {
            counts.putAll(BarterRules.sellableStock(npc.inventoryCounts, wornIds(npc)));
        }
        if (npc != null && loadedCell != null) {
            for (EsmObject item : NpcMannequin.autoEquip(npc, loadedCell)) {
                if (item == null || item.id == null) {
                    continue;
                }
                String wornId = item.id.toLowerCase(java.util.Locale.ROOT);
                Integer have = counts.get(wornId);
                if (have != null) {
                    if (have <= 1) {
                        counts.remove(wornId);
                    } else {
                        counts.put(wornId, have - 1);
                    }
                }
            }
        }
        return counts;
    }

    /** Point barter terms at the talking actor; seed merchant gold once. */
    private void beginServiceMerchant() {
        if (talkNpc == null) {
            return;
        }
        String key = talkNpc.id == null ? "" : talkNpc.id.toLowerCase(java.util.Locale.ROOT);
        barterActorId = key;
        barterNpc = talkNpc;
        barterMerchantStore = merchantStoreFor(talkNpc);
        restockMerchantGold(talkNpc);
    }

    private String serviceMerchantKey() {
        if (barterActorId != null && !barterActorId.isEmpty()) {
            return barterActorId;
        }
        return talkNpc == null || talkNpc.id == null ? ""
            : talkNpc.id.toLowerCase(java.util.Locale.ROOT);
    }

    private void creditServiceMerchant(int amount) {
        if (amount <= 0) {
            return;
        }
        ContainerStore store = barterMerchantStore != null ? barterMerchantStore
            : merchantStoreFor(barterNpc != null ? barterNpc : talkNpc);
        if (store != null) {
            store.add(ContainerStore.GOLD_ID, amount, playerMaxCharge());
        }
    }

    /** Spend gold from the store; false when short (nothing spent). */
    private boolean spendGold(int amount) {
        if (amount < 0 || playerGoldNow() < amount) {
            return false;
        }
        return playerStore.remove("gold_001", amount) == amount;
    }

    private void addLootUnits(String itemId, int count) {
        addPlayerUnits(itemId, count);
    }

    /** Remove units by id (all-or-nothing); false when short (nothing removed). */
    private boolean tryRemoveLootUnits(String itemId, int count) {
        if (itemId == null || count < 0) {
            return false;
        }
        String key = itemId.toLowerCase(java.util.Locale.ROOT);
        if (playerStore.count(key) < count) {
            return false;
        }
        return playerStore.remove(key, count) == count;
    }

    private String generatedId(String prefix) {
        return prefix + "_" + (++generatedCounter);
    }

    /**
     * True when any living hostile actor is up. Reuses the F3 hostile
     * summary ("-" when none); OpenMW's in-combat predicate is broader
     * (recent attackers too), noted in the ledger.
     */
    /** OpenMW getEnemiesNearby(player) (actors.cpp:2273-2295 @ f4bec41) via the mannequin. */
    private boolean enemiesNearby() {
        return cellBuilder != null && cellBuilder.enemiesNearby();
    }

    private boolean playerInCombat() {
        if (cellBuilder == null) {
            return false;
        }
        String summary = cellBuilder.hostileSummary();
        return summary != null && !summary.isEmpty() && !"-".equals(summary);
    }

    private java.util.List<EsmSpell> knownSpellRecords() {
        java.util.List<EsmSpell> out = new java.util.ArrayList<>();
        if (loadedCell != null) {
            for (String id : knownSpells.getSpells()) {
                EsmSpell spell = loadedCell.spells.get(id);
                if (spell != null) {
                    out.add(spell);
                }
            }
        }
        return out;
    }

    /** Soul value of one filled gem unit (0 when empty or unknown). */
    private int soulValueOfGem(String gemId) {
        if (gemId == null || loadedCell == null) {
            return 0;
        }
        ItemUnit unit = findPlayerUnit(gemId);
        if (unit == null || unit.getSoul() == null || unit.getSoul().isEmpty()) {
            return 0;
        }
        EsmCreature creature = loadedCell.creatures.get(unit.getSoul().toLowerCase(java.util.Locale.ROOT));
        return creature == null ? 0 : SoulGemUse.gemCharge(creature.soul);
    }

    /**
     * Enchanting item kind for one record (EnchantingRules KIND_*).
     * Class getEnchantmentPoints throws for other kinds upstream;
     * KIND_OTHER covers them with points 0.
     */
    private static int enchantKindOf(EsmObject obj) {
        if (obj == null || obj.rec == null) {
            return EnchantingRules.KIND_OTHER;
        }
        return switch (obj.rec) {
            case "ARMO" -> EnchantingRules.KIND_ARMOR;
            case "CLOT" -> EnchantingRules.KIND_CLOTHING;
            case "WEAP" -> EnchantingRules.KIND_WEAPON;
            case "BOOK" -> EnchantingRules.KIND_BOOK;
            default -> EnchantingRules.KIND_OTHER;
        };
    }

    /** Weapon class for enchanting (loadweap.hpp Type @ f4bec41). */
    private static int enchantWeaponClassOf(EsmObject obj) {
        if (obj == null || !"WEAP".equals(obj.rec)) {
            return EnchantingRules.WEAPON_OTHER;
        }
        return switch (obj.weaponType) {
            case 9, 10 -> EnchantingRules.WEAPON_RANGED;
            case 11 -> EnchantingRules.WEAPON_THROWN;
            case 12 -> EnchantingRules.WEAPON_AMMO;
            case 0, 1, 2, 3, 4, 5, 6, 7, 8 -> EnchantingRules.WEAPON_MELEE;
            default -> EnchantingRules.WEAPON_OTHER;
        };
    }

    // ---- Phase 9 slice 1: snapshot collect/apply ----

    /** Script globals copy with the six calendar keys written fresh (save body). */
    private java.util.Map<String, Float> calendarScriptGlobalsCopy() {
        java.util.Map<String, Float> copy = new java.util.HashMap<>(scriptGlobals);
        io.github.jvmmw.world.CalendarGlobals.writeToMap(calendar, copy);
        return copy;
    }

    /** Collect the full present-state snapshot for {@code description}. */
    private SaveSnapshot collectSnapshot(String description) {
        boolean interior = loadedCell != null && loadedCell.interior;
        io.github.jvmmw.world.CalendarGlobals.Snapshot calendarSnap =
            io.github.jvmmw.world.CalendarGlobals.Snapshot.of(calendar);
        SaveFormat.Header header = new SaveFormat.Header.Builder()
            .description(description)
            .playerName(playerIdentity.name)
            .playerLevel(playerStats.level())
            .playerClassId(playerIdentity.clazz == null ? "" : playerIdentity.clazz.id)
            .playerClassName(playerIdentity.clazz == null ? "" : playerIdentity.clazz.displayName)
            .playerCellName(interior && currentVfs != null ? currentVfs : "")
            .gameHour(calendarSnap.gameHour())
            .epochDay(calendarSnap.day())
            .epochMonth(calendarSnap.month())
            .epochYear(calendarSnap.year())
            .timePlayedSeconds(timePlayedSeconds)
            .currentDay(calendarSnap.daysPassed() + 1)
            .currentHealth(playerVitals.health)
            .maximumHealth(playerVitals.maxHealth())
            .contentFiles(java.util.List.of())
            .playerRaceId(playerIdentity.raceId)
            .playerBirthsignId(playerIdentity.birthsignId)
            .playerFemale(playerIdentity.female)
            .playerHeadId(playerIdentity.headId)
            .playerHairId(playerIdentity.hairId)
            .build();
        java.util.List<SaveSnapshot.AttributePool> attributes = new java.util.ArrayList<>();
        for (io.github.jvmmw.actor.AttributeValue pool : playerStats.stats().attributes) {
            attributes.add(new SaveSnapshot.AttributePool(
                pool.getBase(), pool.getModifier(), pool.getDamage()));
        }
        java.util.List<SaveSnapshot.SkillPool> skills = new java.util.ArrayList<>();
        for (io.github.jvmmw.actor.SkillValue pool : playerStats.stats().skills) {
            skills.add(new SaveSnapshot.SkillPool(
                pool.getBase(), pool.getModifier(), pool.getDamage(), pool.getProgress()));
        }
        java.util.List<Integer> attrIncreases = new java.util.ArrayList<>();
        for (int i = 0; i < playerStats.attributes.length; i++) {
            attrIncreases.add(playerStats.skillIncreasesForAttribute(i));
        }
        java.util.List<Integer> specIncreases = new java.util.ArrayList<>();
        for (int i = 0; i < 3; i++) {
            specIncreases.add(playerStats.skillIncreasesForSpecialization(i));
        }
        InventoryStateCodec.InventoryData inventory = InventoryStateCodec.writeState(playerStore);
        // Written order skips count-0 entries (writeState); index worn by identity there.
        java.util.Map<ItemUnit, Integer> writtenIndex = new java.util.IdentityHashMap<>();
        int w = 0;
        for (ItemUnit entry : playerStore.entries()) {
            if (entry.getCount() == 0) {
                continue;
            }
            writtenIndex.put(entry, w++);
        }
        java.util.Map<Integer, Integer> wornByIndex = new java.util.HashMap<>();
        java.util.Map<Integer, String> wornBySlot = new java.util.HashMap<>();
        for (Map.Entry<Integer, ItemUnit> e : wornUnits.entrySet()) {
            Integer idx = writtenIndex.get(e.getValue());
            if (idx != null) {
                wornByIndex.put(e.getKey(), idx);
            }
            if (e.getValue().recordId != null) {
                wornBySlot.put(e.getKey(), e.getValue().recordId);
            }
        }
        java.util.List<String> lootIds = new java.util.ArrayList<>(playerCounts().keySet());
        SaveSnapshot.CellDescriptor cell = interior
            ? SaveSnapshot.CellDescriptor.interior(currentVfs)
            : SaveSnapshot.CellDescriptor.exterior(
                LandRecord.cellGrid(eye.x), LandRecord.cellGrid(-eye.z));
        return SaveSnapshot.builder(header)
            .levelProgress(playerStats.levelProgress())
            .skillIncreasesForAttribute(attrIncreases)
            .skillIncreasesForSpecialization(specIncreases)
            .attributes(attributes)
            .skills(skills)
            .vitals(new SaveSnapshot.Vitals(playerVitals.health, playerVitals.magicka,
                playerVitals.fatigue, playerVitals.baseHealth, playerVitals.baseMagicka,
                playerVitals.baseFatigue, playerVitals.bonusHealth, playerVitals.bonusMagicka,
                playerVitals.bonusFatigue))
            .lootIds(lootIds)
            .wornBySlot(wornBySlot)
            .spells(knownSpells.getSpells())
            .selectedSpell(knownSpells.getSelectedSpell() == null ? "" : knownSpells.getSelectedSpell())
            .usedPowers(knownSpells.usedPowers())
            .journalEntries(new java.util.ArrayList<>(journalEntries))
            .journalStages(new java.util.LinkedHashMap<>(journalStages))
            .scriptGlobals(calendarScriptGlobalsCopy())
            .actorDispositions(new java.util.HashMap<>(actorDispositions))
            .actorReputations(new java.util.HashMap<>(actorReputations))
            .playerReputation(playerStats.getReputation())
            .factionRanks(playerStats.factionRanks())
            .factionReputations(playerStats.factionReputations())
            .expelledFactions(playerStats.expelledFactions())
            .placedEnabled(placedEnabledRecords())
            .placedEnabledByCell(placedEnabledByCellRecords())
            .cellRemainders(currentCellRemainders())
            .markedPosition(io.github.jvmmw.save.MarkedPositionSection.Tail.of(
                playerStats.markedPosition().getMarkedPosition(),
                interior ? cell.gridX() : LandRecord.cellGrid(eye.x),
                interior ? cell.gridY() : LandRecord.cellGrid(-eye.z)))
            .placedLocksByCell(placedLocksByCellRecords())
            .bounty(playerStats.getBounty())
            .currentCrimeId(playerStats.getCurrentCrimeId())
            .paidCrimeId(playerStats.getPaidCrimeId())
            .witnesses(crimeWitnessRecords())
            .scriptLocals(collectScriptLocals())
            .globalScripts(collectGlobalScripts())
            .weather(collectWeather())
            .quickKeys(quickKeys.snapshot().stream()
                .map(slot -> new SaveSnapshot.QuickKey(slot.type().savedValue, slot.id())).toList())
            .usedBooks(playerStats.usedBooksSnapshot())
            .luaState(luaHost == null ? java.util.Map.of() : luaHost.saveAll())
            .werewolf(new io.github.jvmmw.save.WerewolfSection.Tail(
                playerStats.isWerewolf(), playerStats.getWerewolfKills(),
                playerStats.savedAttributesSnapshot(), playerStats.savedSkillsSnapshot()))
            .mapState(io.github.jvmmw.save.MapSection.of(customMarkers, mapFog))
            .knownTopics(knownTopicsSnapshot())
            .changedFactionReactions(factionReactionStore == null ? java.util.Map.of()
                : factionReactionStore.exportOverrides())
            .merchants(merchantStates())
            .feet((float) eye.x, (float) -eye.z, (float) (eye.y - EYE_HEIGHT))
            .yaw(yaw)
            .pitch(pitch)
            .thirdPerson(thirdPerson)
            .cameraDistance(camDist)
            .cell(cell)
            .inventory(inventory)
            .wornByInventoryIndex(wornByIndex)
            .placedLocks(placedLockRecords())
            .build();
    }

    // OpenMW cellref.cpp:231-245 @ f4bec41 (placed lock save): collect the
    // current cell's changed door/container refs by takeKey.
    private java.util.List<io.github.jvmmw.save.PlacedLockSection.PlacedLock> placedLockRecords() {
        java.util.List<io.github.jvmmw.esm.CellRef> refs = new java.util.ArrayList<>();
        if (cellBuilder != null) {
            for (io.github.jvmmw.render.DoorSwing.Placed p : cellBuilder.doors.doors) {
                refs.add(p.cellRef);
            }
            for (io.github.jvmmw.render.ContainerOpen.Placed p : cellBuilder.containers.containers) {
                refs.add(p.cellRef);
            }
        }
        return io.github.jvmmw.save.PlacedLockSection.collect(refs);
    }

    /** Merchant gold, stock, and restock times for the save tail. */
    private java.util.List<io.github.jvmmw.save.MerchantSection.MerchantState> merchantStates() {
        java.util.Map<String, ContainerStore> stores = new java.util.HashMap<>(merchantFallbackStores);
        java.util.Set<String> ids = new java.util.HashSet<>();
        ids.addAll(merchantFallbackStores.keySet());
        ids.addAll(merchantLastRestock.keySet());
        if (cellBuilder != null) {
            for (String id : ids) {
                ContainerStore live = cellBuilder.merchantStoreForNpc(id);
                if (live != null) {
                    stores.put(id, live);
                }
            }
        }
        return io.github.jvmmw.save.MerchantSection.captureAll(stores, merchantLastRestock);
    }

    /** Script-disabled refs of the current cell for the v6c save tail (presence = disabled). */
    private java.util.List<io.github.jvmmw.save.PlacedEnabledSection.PlacedEnabled> placedEnabledRecords() {
        return loadedCell == null ? java.util.List.of()
            : io.github.jvmmw.save.PlacedEnabledSection.collect(loadedCell.refs);
    }

    // v7 scope (components/esm3/refdata.cpp:149 @ f4bec41): the
    // retained per-cell disabled set, with the current cell's keys
    // refreshed from its live refs (a re-enabled ref drops out).
    private java.util.List<io.github.jvmmw.save.PlacedEnabledByCellSection.PlacedEnabledByCell>
            placedEnabledByCellRecords() {
        refreshPlacedDisabledFromLive();
        java.util.List<io.github.jvmmw.save.PlacedEnabledByCellSection.PlacedEnabledByCell> records =
            new java.util.ArrayList<>();
        for (Map.Entry<String, Set<String>> e : placedDisabledByCell.entrySet()) {
            for (String takeKey : e.getValue()) {
                records.add(new io.github.jvmmw.save.PlacedEnabledByCellSection.PlacedEnabledByCell(
                    e.getKey(), takeKey));
            }
        }
        records.sort(java.util.Comparator
            .comparing(io.github.jvmmw.save.PlacedEnabledByCellSection.PlacedEnabledByCell::cellKey)
            .thenComparing(io.github.jvmmw.save.PlacedEnabledByCellSection.PlacedEnabledByCell::takeKey));
        return records;
    }

    private static String refCellKey(EsmFile.LoadedCell cell, io.github.jvmmw.esm.CellRef ref) {
        if (cell == null || ref == null) {
            return null;
        }
        return cell.interior ? "I:" + cell.name
            : "E:" + LandRecord.cellGrid(ref.pos[0]) + "," + LandRecord.cellGrid(ref.pos[1]);
    }

    // Flag-only restore before placement (components/esm3/refdata.cpp:118
    // @ f4bec41): flip enabled on the incoming cell's refs by
    // cellKey+takeKey. Scene presence stays deferred whole.
    private void applyPlacedDisabledByCell(EsmFile.LoadedCell cell) {
        if (cell == null || cell.refs == null || placedDisabledByCell.isEmpty()) {
            return;
        }
        Map<String, java.util.List<io.github.jvmmw.esm.CellRef>> byKey = new HashMap<>();
        for (io.github.jvmmw.esm.CellRef ref : cell.refs) {
            String key = refCellKey(cell, ref);
            if (key != null && placedDisabledByCell.containsKey(key)) {
                byKey.computeIfAbsent(key, k -> new java.util.ArrayList<>()).add(ref);
            }
        }
        for (Map.Entry<String, java.util.List<io.github.jvmmw.esm.CellRef>> e : byKey.entrySet()) {
            java.util.List<io.github.jvmmw.save.PlacedEnabledByCellSection.PlacedEnabledByCell> records =
                new java.util.ArrayList<>();
            for (String takeKey : placedDisabledByCell.get(e.getKey())) {
                records.add(new io.github.jvmmw.save.PlacedEnabledByCellSection.PlacedEnabledByCell(
                    e.getKey(), takeKey));
            }
            io.github.jvmmw.save.PlacedEnabledByCellSection.apply(e.getKey(), e.getValue(), records);
        }
    }

    // Live script toggle bookkeeping (miscextensions.cpp:240-290
    // @ f4bec41 flag flip above): keep the retained map in step so a
    // later reload/teleport-back/walk-entry honors the toggle.
    private void retainPlacedDisabled(io.github.jvmmw.esm.CellRef ref) {
        String key = refCellKey(loadedCell, ref);
        if (key == null) {
            return;
        }
        if (ref.enabled) {
            Set<String> set = placedDisabledByCell.get(key);
            if (set != null) {
                set.remove(ref.takeKey());
                if (set.isEmpty()) {
                    placedDisabledByCell.remove(key);
                }
            }
        } else {
            placedDisabledByCell.computeIfAbsent(key, k -> new HashSet<>()).add(ref.takeKey());
        }
    }

    // Refresh the retained disabled set from the live cell (the
    // snapshot merge of batch-next12, now also the write-back and
    // harvest core): each ref's cell group is replaced wholesale.
    private void refreshPlacedDisabledFromLive() {
        if (loadedCell == null || loadedCell.refs == null) {
            return;
        }
        Map<String, java.util.List<io.github.jvmmw.esm.CellRef>> byKey = new HashMap<>();
        for (io.github.jvmmw.esm.CellRef ref : loadedCell.refs) {
            String key = refCellKey(loadedCell, ref);
            if (key != null) {
                byKey.computeIfAbsent(key, k -> new java.util.ArrayList<>()).add(ref);
            }
        }
        for (Map.Entry<String, java.util.List<io.github.jvmmw.esm.CellRef>> e : byKey.entrySet()) {
            Map<String, Set<String>> refreshed =
                io.github.jvmmw.save.PlacedEnabledByCellSection.refreshRetainedDisabled(
                    placedDisabledByCell, e.getKey(), e.getValue());
            placedDisabledByCell.clear();
            placedDisabledByCell.putAll(refreshed);
        }
    }

    // Refresh the retained lock set per live placed ref (blank refs
    // drop their record; unplaced refs stale-survive in the helper).
    private void refreshPlacedLocksFromLive() {
        if (loadedCell == null || cellBuilder == null) {
            return;
        }
        java.util.List<io.github.jvmmw.esm.CellRef> live = new java.util.ArrayList<>();
        for (io.github.jvmmw.render.DoorSwing.Placed p : cellBuilder.doors.doors) {
            live.add(p.cellRef);
        }
        for (io.github.jvmmw.render.ContainerOpen.Placed p : cellBuilder.containers.containers) {
            live.add(p.cellRef);
        }
        live.addAll(cellBuilder.stashedLockRefs());
        Map<String, java.util.List<io.github.jvmmw.esm.CellRef>> byKey = new HashMap<>();
        for (io.github.jvmmw.esm.CellRef ref : live) {
            String key = refCellKey(loadedCell, ref);
            if (key != null) {
                byKey.computeIfAbsent(key, k -> new java.util.ArrayList<>()).add(ref);
            }
        }
        Map<String, Map<String, io.github.jvmmw.save.PlacedLockByCellSection.PlacedLockByCell>> refreshed =
            io.github.jvmmw.save.PlacedLockByCellSection.refreshRetainedLocks(
                placedLocksByCell, byKey);
        placedLocksByCell.clear();
        placedLocksByCell.putAll(refreshed);
    }

    // CellStore retention analogue (cellstore.cpp:721-732 State_Loaded
    // no-op @ f4bec41): harvest the outgoing cell's live disabled/
    // lock state into the retained accumulators before a swap, so
    // within-session revisits keep it. Suppressed while a snapshot
    // load is pending — the snapshot seed is the authority there.
    private void harvestRetainedFromLive() {
        if (pendingApplySnapshot != null || loadedCell == null) {
            return;
        }
        refreshPlacedDisabledFromLive();
        refreshPlacedLocksFromLive();
    }

    // v8 scope (components/esm3/cellref.cpp:231-245 @ f4bec41): the
    // retained per-cell lock set, with the current cell's placed
    // door/container refs refreshed per (cellKey,takeKey) — a ref
    // back at blank drops its retained record.
    private java.util.List<io.github.jvmmw.save.PlacedLockByCellSection.PlacedLockByCell>
            placedLocksByCellRecords() {
        refreshPlacedLocksFromLive();
        java.util.List<io.github.jvmmw.save.PlacedLockByCellSection.PlacedLockByCell> records =
            new java.util.ArrayList<>();
        for (Map<String, io.github.jvmmw.save.PlacedLockByCellSection.PlacedLockByCell> cellLocks
                : placedLocksByCell.values()) {
            records.addAll(cellLocks.values());
        }
        records.sort(java.util.Comparator
            .comparing(io.github.jvmmw.save.PlacedLockByCellSection.PlacedLockByCell::cellKey)
            .thenComparing(io.github.jvmmw.save.PlacedLockByCellSection.PlacedLockByCell::takeKey));
        return records;
    }

    // Flag-only lock restore before placement (components/esm3/cellref.cpp:80-164
    // @ f4bec41): write the five lock fields on the incoming cell's
    // refs by cellKey+takeKey.
    private void applyPlacedLocksByCell(EsmFile.LoadedCell cell) {
        if (cell == null || cell.refs == null || placedLocksByCell.isEmpty()) {
            return;
        }
        Map<String, java.util.List<io.github.jvmmw.esm.CellRef>> byKey = new HashMap<>();
        for (io.github.jvmmw.esm.CellRef ref : cell.refs) {
            String key = refCellKey(cell, ref);
            if (key != null && placedLocksByCell.containsKey(key)) {
                byKey.computeIfAbsent(key, k -> new java.util.ArrayList<>()).add(ref);
            }
        }
        for (Map.Entry<String, java.util.List<io.github.jvmmw.esm.CellRef>> e : byKey.entrySet()) {
            io.github.jvmmw.save.PlacedLockByCellSection.apply(e.getKey(), e.getValue(),
                new java.util.ArrayList<>(placedLocksByCell.get(e.getKey()).values()));
        }
    }

    // OpenMW cellref.cpp:80-164 @ f4bec41 (placed lock load): match saved
    // records against the fresh placements by takeKey.
    private void applyPlacedLocks(java.util.List<io.github.jvmmw.save.PlacedLockSection.PlacedLock> locks) {
        if (cellBuilder == null || locks == null || locks.isEmpty()) {
            return;
        }
        java.util.Map<String, io.github.jvmmw.save.PlacedLockSection.PlacedLock> byKey =
            new java.util.HashMap<>();
        for (io.github.jvmmw.save.PlacedLockSection.PlacedLock lock : locks) {
            byKey.put(lock.takeKey(), lock);
        }
        java.util.function.Consumer<io.github.jvmmw.esm.CellRef> apply = ref -> {
            if (ref == null) {
                return;
            }
            io.github.jvmmw.save.PlacedLockSection.PlacedLock lock = byKey.get(ref.takeKey());
            if (lock == null) {
                return;
            }
            ref.lockLevel = io.github.jvmmw.esm.CellRefLock.lockLevelAfterLoad(lock.lockLevelForSave());
            ref.locked = lock.locked();
            ref.key = lock.key();
            ref.trap = lock.trap();
            ref.referenceBlocked = lock.referenceBlocked();
        };
        for (io.github.jvmmw.render.DoorSwing.Placed p : cellBuilder.doors.doors) {
            apply.accept(p.cellRef);
        }
        for (io.github.jvmmw.render.ContainerOpen.Placed p : cellBuilder.containers.containers) {
            apply.accept(p.cellRef);
        }
    }

    /** Defer a parsed snapshot: request its cell now, apply state once loaded. */
    private void startSnapshotLoad(SaveSnapshot snapshot) {
        if (snapshot == null) {
            return;
        }
        chargenActive = false;
        pendingApplySnapshot = snapshot;
        SaveSnapshot.CellDescriptor cell = snapshot.cell();
        String key = cell.interior() ? CELL_PREFIX + cell.name()
            : EXT_PREFIX + cell.gridX() + "," + cell.gridY();
        // Seed before the load so applyPlacedDisabledByCell flips
        // flags before placement (the scene gate reads them).
        // Pre-v7 saves carry only the current-cell list; seed it under
        // the descriptor key. applySnapshot re-seeds idempotently.
        placedDisabledByCell.clear();
        for (io.github.jvmmw.save.PlacedEnabledByCellSection.PlacedEnabledByCell entry
                : snapshot.placedEnabledByCell()) {
            placedDisabledByCell.computeIfAbsent(entry.cellKey(), k -> new HashSet<>())
                .add(entry.takeKey());
        }
        String descKey = cell.interior() ? "I:" + cell.name()
            : "E:" + cell.gridX() + "," + cell.gridY();
        for (io.github.jvmmw.save.PlacedEnabledSection.PlacedEnabled entry
                : snapshot.placedEnabled()) {
            placedDisabledByCell.computeIfAbsent(descKey, k -> new HashSet<>())
                .add(entry.takeKey());
        }
        // Mirror for locks (v8 by-cell superset + v2 current-cell under
        // the descriptor key) so pre-begin lock apply sees snapshot state.
        placedLocksByCell.clear();
        for (io.github.jvmmw.save.PlacedLockByCellSection.PlacedLockByCell entry
                : snapshot.placedLocksByCell()) {
            placedLocksByCell.computeIfAbsent(entry.cellKey(), k -> new HashMap<>())
                .put(entry.takeKey(), entry);
        }
        for (io.github.jvmmw.save.PlacedLockSection.PlacedLock entry
                : snapshot.placedLocks()) {
            placedLocksByCell.computeIfAbsent(descKey, k -> new HashMap<>())
                .put(entry.takeKey(), new io.github.jvmmw.save.PlacedLockByCellSection.PlacedLockByCell(
                    descKey, entry.takeKey(), entry.lockLevelForSave(), entry.locked(),
                    entry.key(), entry.trap(), entry.referenceBlocked()));
        }
        // Batch BP: CSTA remainders and respawn stamps seed before
        // the load so first-load water, spawned/moved refs, and a
        // due container respawn see them (applySnapshot re-seeds
        // idempotently for the loaded cell).
        currentOmwCstaRemainders = snapshot.cellRemainders();
        for (io.github.jvmmw.save.CellStateRemainders.CellScalars scalars
                : snapshot.cellRemainders().cells()) {
            cellRespawnState.seed(scalars.cellKey(), scalars);
        }
        requestLoad(key, false);
    }

    /** Whether the loaded cell is the pending snapshot's cell. */
    private boolean descriptorMatches(SaveSnapshot.CellDescriptor cell) {
        if (loadedCell == null || cell == null || currentVfs == null) {
            return false;
        }
        if (cell.interior()) {
            return loadedCell.interior && currentVfs.equals(cell.name());
        }
        return !loadedCell.interior
            && loadedCell.gridX == cell.gridX() && loadedCell.gridY == cell.gridY();
    }

    /** Apply a snapshot onto live state (its cell has just loaded). */
    private void applySnapshot(SaveSnapshot s) {
        // Position first: cell load, then placeEye (spec order).
        placeEye(new float[] {s.feetX(), s.feetY(), s.feetZ()}, 0f);
        yaw = s.yaw();
        pitch = s.pitch();
        thirdPerson = s.thirdPerson();
        if (cellBuilder != null) {
            cellBuilder.setFirstPersonActive(!thirdPerson);
        }
        if (s.cameraDistance() > 0f) {
            camDist = s.cameraDistance();
        }
        renderer.cycle.hour = s.header().gameHour();
        renderer.cycle.day = s.header().currentDay();
        timePlayedSeconds = s.header().timePlayedSeconds();
        // Identity (class record resolved against the loaded cell).
        playerIdentity.name = s.header().playerName();
        playerIdentity.raceId = s.header().playerRaceId();
        playerIdentity.birthsignId = s.header().playerBirthsignId();
        playerIdentity.female = s.header().playerFemale();
        playerIdentity.headId = s.header().playerHeadId();
        playerIdentity.hairId = s.header().playerHairId();
        if (cellBuilder != null) {
            cellBuilder.setPlayerBodyIdentity(playerIdentity);
        }
        String classId = s.header().playerClassId();
        playerIdentity.clazz = classId == null || classId.isEmpty() || loadedCell == null
            ? null : loadedCell.classes.get(classId.toLowerCase(java.util.Locale.ROOT));
        // Stats: level + pools + counters.
        playerStats.setLevel(s.header().playerLevel());
        playerStats.setLevelProgress(s.levelProgress());
        // Batch BS: restore the marked position, dropping marks
        // whose cell no longer exists (player.cpp:393-397 @ f4bec41).
        {
            EsmFile merged = mergedContent();
            var restored = s.markedPosition().validated(
                name -> merged != null && merged.interiorNames.stream()
                    .anyMatch(n -> n.equalsIgnoreCase(name)),
                (gx, gy) -> merged != null && merged.exteriorCells.containsKey(
                    ((long) gx << 32) ^ (gy & 0xffffffffL)));
            playerStats.markedPosition().markPosition(restored.toMarkedPosition());
        }
        playerStats.restoreSkillIncreases(s.skillIncreasesForAttribute(),
            s.skillIncreasesForSpecialization());
        java.util.List<SaveSnapshot.AttributePool> attrPools = s.attributes();
        for (int i = 0; i < Math.min(attrPools.size(), playerStats.attributes.length); i++) {
            SaveSnapshot.AttributePool pool = attrPools.get(i);
            playerStats.setAttribute(i, Math.round(pool.base()));
            io.github.jvmmw.actor.AttributeValue live = playerStats.stats().attributes[i];
            live.setBase(pool.base(), true);
            live.damage(pool.damage());
            live.setModifier(pool.modifier());
        }
        java.util.List<SaveSnapshot.SkillPool> skillPools = s.skills();
        for (int i = 0; i < Math.min(skillPools.size(), playerStats.skills.length); i++) {
            SaveSnapshot.SkillPool pool = skillPools.get(i);
            playerStats.setSkill(i, Math.round(pool.base()));
            io.github.jvmmw.actor.SkillValue live = playerStats.stats().skills[i];
            live.setBase(pool.base(), true);
            live.damage(pool.damage());
            live.setModifier(pool.modifier());
            live.setProgress(pool.progress());
        }
        // Vitals.
        SaveSnapshot.Vitals v = s.vitals();
        playerVitals.health = v.health();
        playerVitals.magicka = v.magicka();
        playerVitals.fatigue = v.fatigue();
        playerVitals.baseHealth = v.baseHealth();
        playerVitals.baseMagicka = v.baseMagicka();
        playerVitals.baseFatigue = v.baseFatigue();
        playerVitals.bonusHealth = v.bonusHealth();
        playerVitals.bonusMagicka = v.bonusMagicka();
        playerVitals.bonusFatigue = v.bonusFatigue();
        playerVitals.clampPools();
        // Inventory per-unit body + worn links by written index.
        playerStore.clear();
        wornUnits.clear();
        java.util.List<ItemUnit> loaded = InventoryStateCodec.readStateInto(s.inventory(),
            id -> loadedCell == null ? null : loadedCell.objects.get(id),
            id -> loadedCell != null && loadedCell.creatures.containsKey(id),
            playerStore);
        for (Map.Entry<Integer, Integer> e : s.wornByInventoryIndex().entrySet()) {
            int idx = e.getValue();
            if (idx >= 0 && idx < loaded.size() && loaded.get(idx) != null) {
                wornUnits.put(e.getKey(), loaded.get(idx));
            }
        }
        playerStore.setWornUnits(wornUnits.values());
        // Merchant state: live actor stores win when seeded; otherwise
        // plant the saved stock as the fallback so trading resumes it
        // instead of reseeding from the template.
        merchantFallbackStores.clear();
        merchantLastRestock.clear();
        for (io.github.jvmmw.save.MerchantSection.MerchantState m : s.merchants()) {
            merchantLastRestock.put(m.merchantId(), m.lastRestockHours());
            ContainerStore live = cellBuilder == null ? null
                : cellBuilder.merchantStoreForNpc(m.merchantId());
            if (live != null) {
                io.github.jvmmw.save.MerchantSection.applyTo(m, live,
                    id -> loadedCell == null ? null : loadedCell.objects.get(id),
                    id -> loadedCell != null && loadedCell.creatures.containsKey(id));
                merchantFallbackStores.putIfAbsent(m.merchantId(), live);
            } else {
                ContainerStore planted = new ContainerStore(true);
                io.github.jvmmw.save.MerchantSection.applyTo(m, planted,
                    id -> loadedCell == null ? null : loadedCell.objects.get(id),
                    id -> loadedCell != null && loadedCell.creatures.containsKey(id));
                merchantFallbackStores.put(m.merchantId(), planted);
            }
        }
        // The restored worn set is authoritative: mark the template
        // starting outfit as already seeded so seedAvatarWorn cannot
        // overwrite the saved equipment with free starter gear.
        avatarSeeded = true;
        applyPlacedLocks(s.placedLocks());
        if (loadedCell != null) {
            io.github.jvmmw.save.PlacedEnabledSection.apply(loadedCell.refs, s.placedEnabled());
        }
        placedDisabledByCell.clear();
        for (io.github.jvmmw.save.PlacedEnabledByCellSection.PlacedEnabledByCell entry
                : s.placedEnabledByCell()) {
            placedDisabledByCell.computeIfAbsent(entry.cellKey(), k -> new HashSet<>())
                .add(entry.takeKey());
        }
        applyPlacedDisabledByCell(loadedCell);
        currentOmwCstaRemainders = s.cellRemainders();
        for (io.github.jvmmw.save.CellStateRemainders.CellScalars scalars
                : s.cellRemainders().cells()) {
            cellRespawnState.seed(scalars.cellKey(), scalars);
        }
        if (loadedCell != null) {
            String cstaKey = loadedCell.interior ? "I:" + loadedCell.name
                : "E:" + loadedCell.gridX + "," + loadedCell.gridY;
            io.github.jvmmw.save.CellStateRemainderSection.applySuppression(
                s.cellRemainders(), cstaKey, loadedCell.refs);
            io.github.jvmmw.save.CellStateRemainderSection.applyMovedSuppression(
                s.cellRemainders(), cstaKey, loadedCell.refs);
        }
        placedLocksByCell.clear();
        for (io.github.jvmmw.save.PlacedLockByCellSection.PlacedLockByCell entry
                : s.placedLocksByCell()) {
            placedLocksByCell.computeIfAbsent(entry.cellKey(), k -> new HashMap<>())
                .put(entry.takeKey(), entry);
        }
        applyPlacedLocksByCell(loadedCell);
        // Spells, journal, globals, dispositions.
        knownSpells.removeAllSpells();
        for (String id : s.spells()) {
            knownSpells.addSpell(id);
        }
        knownSpells.restoreUsedPowers(s.usedPowers());
        knownSpells.setSelectedSpell(s.selectedSpell());
        restoreQuickKeys(s);
        journalEntries.clear();
        journalEntries.addAll(s.journalEntries());
        journalStages.clear();
        journalStages.putAll(s.journalStages());
        scriptGlobals.clear();
        scriptGlobals.putAll(s.scriptGlobals());
        io.github.jvmmw.world.CalendarGlobals.Snapshot headerFallback =
            new io.github.jvmmw.world.CalendarGlobals.Snapshot(s.header().gameHour(),
                Math.max(0, s.header().currentDay() - 1), s.header().epochDay(),
                s.header().epochMonth(), s.header().epochYear(),
                io.github.jvmmw.world.CalendarGlobals.Snapshot.defaults().timeScale());
        io.github.jvmmw.world.CalendarGlobals.setupFrom(calendar, scriptGlobals,
            loadedCell == null ? java.util.Map.of() : loadedCell.globals, headerFallback);
        io.github.jvmmw.world.CalendarGlobals.writeToMap(calendar, scriptGlobals);
        if (renderer != null && renderer.cycle != null) {
            renderer.cycle.hour = calendar.getGameHour();
            renderer.cycle.day = calendar.getDaysPassed();
        }
        if (mwGlobals != null) {
            mwGlobals.loadValues(scriptGlobals, loadedCell == null ? null : loadedCell.globalTypes);
        }
        applyScriptState(s);
        applyWeather(s);
        playerStats.restoreUsedBooks(s.usedBooks());
        // v16 dialogue tail: known topics + changed faction reactions
        // (dialoguemanagerimp.cpp write/readRecord @ f4bec41).
        knownTopicIds.clear();
        knownTopicIds.addAll(s.knownTopics());
        if (factionReactionStore != null) {
            factionReactionStore.importOverrides(s.changedFactionReactions());
            pendingFactionReactions = null;
        } else {
            pendingFactionReactions = s.changedFactionReactions();
        }
        if (dialogueManager != null) {
            dialogueManager.clear();
            dialogueManager.restoreKnownTopics(knownTopicIds);
        }
        // The pools above already hold werewolf values when the save
        // was made transformed; the flag, kills, and snapshots ride
        // the v14 tail (pre-v14 saves read not-werewolf defaults).
        playerStats.restoreWerewolfState(s.werewolf().werewolf(), s.werewolf().kills(),
            s.werewolf().savedAttributes(), s.werewolf().savedSkills());
        werewolfFormBuilder = null;
        // v15 map tail (pre-v15 saves read the empty defaults): fog,
        // explored cells, and custom markers; raster caches rebuilt
        // lazily against the restored state.
        mapFog.restore(io.github.jvmmw.save.MapSection.fogSnapshot(s.mapState()));
        // Batch AZ: decoded CSTA interior fog merges over native fog.
        // Batch BP: exterior FTEX merges beside it (last texture wins).
        for (io.github.jvmmw.save.CellStateRemainders.CellScalars scalars
                : s.cellRemainders().cells()) {
            io.github.jvmmw.esm.MapFog.InteriorState fog =
                io.github.jvmmw.render.FogTextureDecoder.decodeInterior(scalars);
            if (fog != null) {
                io.github.jvmmw.esm.MapFog.Snapshot snap = mapFog.snapshot();
                java.util.List<io.github.jvmmw.esm.MapFog.InteriorState> merged =
                    new java.util.ArrayList<>(snap.interiorFogs());
                merged.removeIf(st -> st.cellId().equalsIgnoreCase(fog.cellId()));
                merged.add(fog);
                mapFog.restore(new io.github.jvmmw.esm.MapFog.Snapshot(
                    snap.explored(), snap.exteriorFog(), merged));
            }
            io.github.jvmmw.render.FogTextureDecoder.ExteriorState ext =
                io.github.jvmmw.render.FogTextureDecoder.decodeExterior(scalars);
            if (ext != null) {
                io.github.jvmmw.esm.MapFog.Snapshot snap = mapFog.snapshot();
                java.util.Map<Long, byte[]> exterior =
                    new java.util.HashMap<>(snap.exteriorFog());
                exterior.put(io.github.jvmmw.esm.MapFog.packCell(ext.gridX(), ext.gridY()), ext.alpha());
                mapFog.restore(new io.github.jvmmw.esm.MapFog.Snapshot(
                    snap.explored(), exterior, snap.interiorFogs()));
            }
        }
        customMarkers.clear();
        for (CustomMarkers.Marker marker : s.mapState().markers()) {
            customMarkers.addMarker(marker, false);
        }
        mapExteriorRasters.clear();
        mapInteriorRasters.clear();
        if (globalOverlay != null) {
            java.util.Arrays.fill(globalOverlay, 0);
            globalOverlayVersion++;
            for (io.github.jvmmw.esm.MapFog.Explored cell : mapFog.exploredCells()) {
                stampGlobalCell(cell.gridX(), cell.gridY());
            }
        }
        if (luaHost != null) {
            luaHost.gameLoaded();
            luaHost.loadAll(s.luaState());
            if (pendingOmwLuaDecoded != null) {
                try {
                    var refDecode = io.github.jvmmw.save.RefLuaScriptsDecoder
                        .decode(pendingOmwLuaInputWindow);
                    // Batch BL: stateless refs (no saved Lua scripts)
                    // still receive addressed events when runtime
                    // scripts attach by delivery (upstream rule);
                    // fallback rows come from converter identity.
                    java.util.List<io.github.jvmmw.lua.LuaDestResolver.FallbackRef> fallbackRefs =
                        new java.util.ArrayList<>();
                    fallbackRefs.addAll(io.github.jvmmw.lua.LuaDestResolver
                        .fallbackFromSpawnedRefs(s.cellRemainders().spawnedRefs()));
                    fallbackRefs.addAll(io.github.jvmmw.lua.LuaDestResolver
                        .fallbackFromMovedBodies(s.cellRemainders().movedBodies()));
                    fallbackRefs.addAll(io.github.jvmmw.lua.LuaDestResolver
                        .fallbackFromScriptLocals(pendingOmwRefScriptLocals == null ? null
                            : pendingOmwRefScriptLocals.entries()));
                    // Batch BN: sweep the merged winners into the
                    // live RefNum index (loader-retained adjusted
                    // owners; deleted refs skipped, nulls skipped)
                    // so untouched ESM refs resolve too.
                    if (luaEsm != null && luaHandles != null) {
                        java.util.List<EsmFile.LoadedCell> winners = new java.util.ArrayList<>();
                        winners.addAll(luaEsm.interiorCells.values());
                        winners.addAll(luaEsm.exteriorCells.values());
                        for (EsmFile.LoadedCell cell : winners) {
                            String cellKey = io.github.jvmmw.luasvc.LuaHandleRegistry
                                .cellKeyOf(cell);
                            for (io.github.jvmmw.esm.CellRef ref : cell.refs) {
                                if (ref == null || ref.deleted) {
                                    continue;
                                }
                                var refNum = luaEsm.adjustedRefNumOf(ref);
                                if (refNum != null) {
                                    luaHandles.indexRefNum(refNum,
                                        io.github.jvmmw.luasvc.LuaHandleRegistry
                                            .refKeyOf(ref, cellKey));
                                }
                            }
                        }
                    }
                    luaHost.restoreDecoded(pendingOmwLuaDecoded,
                        io.github.jvmmw.lua.LuaDestResolver.fromDecodedRefsWithLiveIndex(
                            refDecode.refs(), fallbackRefs,
                            luaHandles == null ? null : luaHandles.refNumIndex()));
                    for (var refEntry : refDecode.refs()) {
                        java.util.List<io.github.jvmmw.save.LuaInputWindowDecoder.TimerGroup> groups =
                            new java.util.ArrayList<>();
                        for (var script : refEntry.scripts()) {
                            if (!script.timers().isEmpty()) {
                                groups.add(new io.github.jvmmw.save.LuaInputWindowDecoder.TimerGroup(
                                    script.scriptPath(), script.timers()));
                            }
                        }
                        if (!groups.isEmpty()) {
                            luaHost.restoreTimers(refEntry.objectKey(), groups);
                        }
                    }
                } catch (Exception ignored) {
                    // Fail-open: converted timers/events stay unrestored.
                }
            }
            if (!luaPlayerAddedFired) {
                luaPlayerAddedFired = true;
                luaHost.playerAdded();
            }
        }
        actorDispositions.clear();
        actorDispositions.putAll(s.actorDispositions());
        actorReputations.clear();
        actorReputations.putAll(s.actorReputations());
        playerStats.restoreReputation(s.playerReputation());
        playerStats.setBounty(s.bounty());
        playerStats.restoreCrimeIds(s.currentCrimeId(), s.paidCrimeId());
        crimeWitnesses.clear();
        for (io.github.jvmmw.save.WitnessSection.Witness w : s.witnesses()) {
            crimeWitnesses.put(crimeKey(w.actorId()),
                new int[] {w.crimeId(), w.crimeDispMod()});
        }
        playerStats.restoreFactionRanks(s.factionRanks());
        playerStats.restoreFactionReputation(s.factionReputations());
        playerStats.restoreExpelled(s.expelledFactions());
        pruneWorn();
        refreshInventoryWindow();
    }

    /** Screen row for one store slot (id is the file path). */
    private SaveGameScreen.Slot saveScreenSlot(String characterName, SaveStore.Slot slot) {
        SaveFormat.Header h = slot.header();
        int healthPercent = h.maximumHealth() > 0f
            ? Math.round(100f * h.currentHealth() / h.maximumHealth()) : 0;
        String dateText = h.epochYear() + "-" + h.epochMonth() + "-" + h.epochDay();
        long secs = Math.round(h.timePlayedSeconds());
        String played = secs >= 3600
            ? (secs / 3600) + "h " + ((secs % 3600) / 60) + "m"
            : (secs / 60) + "m " + (secs % 60) + "s";
        return new SaveGameScreen.Slot(slot.path().toString(), characterName,
            h.description(), h.playerLevel(), h.epochDay(), h.epochMonth(),
            healthPercent, dateText, played);
    }

    /** Find a store slot by its screen id (file path), or null. */
    private SaveStore.Slot findSaveSlot(String slotId) {
        if (saveStore == null || slotId == null) {
            return null;
        }
        for (SaveStore.Character character : saveStore.characters()) {
            for (SaveStore.Slot slot : character.slots()) {
                if (slotId.equals(slot.path().toString())) {
                    return slot;
                }
            }
        }
        return null;
    }

    /** F11 debug window toggle (owner decision U-8). */
    private void toggleDebugWindow() {
        if (debugToggles == null || uiStack == null || isLoading()) {
            return;
        }
        if ("debugtoggles".equals(uiStack.currentName())) {
            uiStack.pop();
        } else if ("-".equals(uiStack.currentName())) {
            debugToggles.refresh();
            uiStack.push(debugToggles);
            if (stage != null) {
                debugToggles.onResize(stage.getWidth(), stage.getHeight());
            }
        }
    }

    private void toggleDebugWindowScreen() {
        if (debugWindowScreen == null || uiStack == null || isLoading()) {
            return;
        }
        if (uiStack.topScreen() == debugWindowScreen) {
            uiStack.pop();
        } else {
            uiStack.push(debugWindowScreen);
            debugWindowScreen.show();
            if (stage != null) {
                debugWindowScreen.onResize(stage.getWidth(), stage.getHeight());
            }
        }
    }

    private void togglePerfHud() {
        perfHudOn = !perfHudOn;
        if (perfHud != null) {
            perfHud.setVisible(perfHudOn);
        }
    }

    private void togglePathgridDebug() {
        boolean on = PathgridDebug.toggleVisible();
        Gdx.app.log("JVM-MW", on ? "pathgrid on" : "pathgrid off");
    }

    private void toggleNavmeshDebug() {
        boolean on = NavmeshDebug.toggleVisible();
        Gdx.app.log("JVM-MW", on ? "navmesh on" : "navmesh off");
    }

    private void toggleCollidersDebug() {
        boolean on = BulletColliderDebug.toggleVisible();
        Gdx.app.log("JVM-MW", on ? "colliders on" : "colliders off");
    }

    private void toggleActorPathsDebug() {
        boolean on = io.github.jvmmw.render.ActorsPathsGlDebug.toggleVisible();
        if (on) {
            publishDebugOverlays();
            actorsPathsGl.attach(root);
        } else {
            actorsPathsGl.detach();
        }
        Gdx.app.log("JVM-MW", on ? "actor paths on" : "actor paths off");
    }

    private void toggleRecastMeshDebug() {
        boolean on = io.github.jvmmw.render.RecastMeshGlDebug.toggleVisible();
        if (on) {
            publishDebugOverlays();
            recastMeshGl.attach(root);
        } else {
            recastMeshGl.detach();
        }
        Gdx.app.log("JVM-MW", on ? "recast mesh on" : "recast mesh off");
    }

    /** F5 quicksave (owner decision U-8: original-game keys). */
    private void quickSaveNow() {
        int maxSaves = 3;
        try {
            maxSaves = Math.max(1, settingsStore.getInt("max quicksaves", "Saves"));
        } catch (RuntimeException ignored) {
            // Catalog default stands.
        }
        quickSaveByName("Quick Save", maxSaves);
    }

    /** One named quick-save slot (waitdialog.cpp:191-192 @ f4bec41 autosaves as "Autosave"). */
    private void quickSaveByName(String saveName, int maxSaves) {
        if (saveStore == null || chargenActive || loadedCell == null || isLoading()) {
            return;
        }
        try {
            saveStore.quickSave(saveName, Math.max(1, maxSaves), collectSnapshot(saveName));
            Gdx.app.log("JVM-MW", "quick saved (" + saveName + ")");
        } catch (Exception e) {
            Gdx.app.log("JVM-MW", "quick save failed: " + e.getMessage());
        }
    }

    /** Wait-start autosave, gated on the [Saves] autosave bool (waitdialog.cpp:191-192 @ f4bec41). */
    private void autosaveNow() {
        boolean enabled = true;
        try {
            enabled = settingsStore == null || settingsStore.getBool("autosave", "Saves");
        } catch (RuntimeException ignored) {
            // Catalog default (true) stands.
        }
        if (enabled) {
            quickSaveByName("Autosave", 1);
        }
    }

    /**
     * Quickload (statemanagerimp.cpp:706-715 @ f4bec41): hand the
     * current character's newest slot to the deferred frame-top load
     * consumer, mirroring upstream's deferred requestLoad. Guard
     * parity note: upstream ActionManager adds only the modal guard
     * (actionmanager.cpp:205-215); the chargen/isLoading guards copy
     * quickSaveByName's Java-side safety (DIFFERS). Key binding
     * decided (U-8): F9 quickloads, F5 quicksaves.
     */
    private void quickLoadNow() {
        if (saveStore == null || chargenActive || isLoading() || uiStack == null || uiStack.modalOpen()) {
            return;
        }
        SaveStore.Slot picked = saveStore.pickQuickLoadSlot();
        if (picked == null) {
            return;
        }
        pendingLoadSlotId = picked.path().toString();
    }

    /** Open barter for the talking actor (dialogue stays open underneath). */
    private void openBarter() {
        if (barter == null || uiStack == null
                || (talkNpc == null && talkCreature == null) || loadedCell == null) {
            return;
        }
        if (talkCreature != null) {
            barterCreature = talkCreature;
            barterNpc = null;
            barterActorId = talkCreature.id == null ? ""
                : talkCreature.id.toLowerCase(java.util.Locale.ROOT);
            barterMerchantStore = merchantStoreFor(talkCreature);
            barterStock = merchantStockCounts(talkCreature, barterMerchantStore);
            buyPile.clear();
            sellPile.clear();
            barterStatus = "";
            refreshBarter();
            uiStack.push(barter);
            barter.onResize(stage.getWidth(), stage.getHeight());
            return;
        }
        String key = talkNpc.id == null ? "" : talkNpc.id.toLowerCase(java.util.Locale.ROOT);
        barterActorId = key;
        barterNpc = talkNpc;
        barterCreature = null;
        // Phase 8: exact-entry merchant store (live actor store when
        // present); timed gold restock fires at dialogue open
        // (dialogue.cpp:522 @ f4bec41).
        barterMerchantStore = merchantStoreFor(talkNpc);
        restockMerchantGold(talkNpc);
        barterStock = merchantStockCounts(talkNpc, barterMerchantStore);
        buyPile.clear();
        sellPile.clear();
        barterStatus = "";
        refreshBarter();
        uiStack.push(barter);
        barter.onResize(stage.getWidth(), stage.getHeight());
    }

    /** Player item stacks over counted loot, filtered by record predicate. */
    private java.util.List<ItemModel.ItemStack> playerItemStacks(
            java.util.function.Predicate<EsmObject> keep, String creator) {
        java.util.List<ItemModel.ItemStack> stacks = new java.util.ArrayList<>();
        for (Map.Entry<String, Integer> e : playerCounts().entrySet()) {
            EsmObject obj = barterObject(e.getKey());
            if (obj == null || keep != null && !keep.test(obj)) {
                continue;
            }
            ItemModel.ItemStack stack = new ItemModel.ItemStack(obj, creator, e.getValue(), false);
            if (stack.recordId == null || stack.recordId.isEmpty()) {
                stack.recordId = e.getKey();
            }
            stacks.add(stack);
        }
        return stacks;
    }

    private void openServicePicker(ServicePick kind, java.util.List<ItemModel.ItemStack> stacks, int filter) {
        if (itemPicker == null || uiStack == null) {
            return;
        }
        pendingPick = kind;
        itemPicker.setFilter(filter);
        itemPicker.setCategory(ItemSortFilter.CATEGORY_ALL);
        itemPicker.openContainer(stacks);
        pushService(itemPicker);
    }

    private void openNamePicker(ServicePick kind, String[] names) {
        if (namePicker == null || uiStack == null) {
            return;
        }
        pendingPick = kind;
        java.util.List<ItemModel.ItemStack> stacks = new java.util.ArrayList<>();
        for (String name : names) {
            ItemModel.ItemStack stack = new ItemModel.ItemStack();
            stack.recordId = name.toLowerCase(java.util.Locale.ROOT);
            stack.count = 1;
            stacks.add(stack);
        }
        namePicker.setFilter(0);
        namePicker.setCategory(ItemSortFilter.CATEGORY_ALL);
        namePicker.openContainer(stacks);
        pushService(namePicker);
    }

    /** Buy-spells list for the talking actor (dialogue stays underneath). */
    private void openSpellBuying() {
        if (spellBuying == null || uiStack == null || talkNpc == null || loadedCell == null) {
            return;
        }
        beginServiceMerchant();
        spellBuying.setBarterOffer(base -> serviceBuyPrice(base));
        java.util.List<EsmSpell> offered = new java.util.ArrayList<>();
        for (String id : talkNpc.spells) {
            EsmSpell spell = loadedCell.spells.get(id.toLowerCase(java.util.Locale.ROOT));
            if (spell != null && spell.type == EsmSpell.TYPE_SPELL && !knownSpells.hasSpell(id)) {
                offered.add(spell);
            }
        }
        spellBuying.gmsts = spellGmstsNow();
        spellBuying.open(offered, loadedCell.magicEffectsByIndex, playerGoldNow());
        pushService(spellBuying);
    }

    private static String travelGridName(EsmNpc.TransportDest dest) {
        int gx = Math.floorDiv((int) dest.pos[0], 8192);
        int gy = Math.floorDiv((int) dest.pos[1], 8192);
        return gx + "," + gy;
    }

    /** Travel GMSTs read live (travelwindow.cpp:61, :68, :210 @ f4bec41). */
    private TravelRules.Gmsts travelGmsts() {
        return new TravelRules.Gmsts(
            (int) gmstFloatOr("fMagesGuildTravel", TravelRules.F_MAGES_GUILD_TRAVEL),
            gmstFloatOr("fTravelMult", TravelRules.F_TRAVEL_MULT),
            gmstFloatOr("fTravelTimeMult", TravelRules.F_TRAVEL_TIME_MULT));
    }

    /** Spell dialog GMSTs read live (spellcreationdialog.cpp:724-726 @ f4bec41). */
    private io.github.jvmmw.esm.SpellMakingRules.Gmsts spellGmstsNow() {
        return new io.github.jvmmw.esm.SpellMakingRules.Gmsts(
            gmstFloatOr("fSpellMakingValueMult",
                io.github.jvmmw.esm.SpellMakingRules.SPELL_MAKING_VALUE_MULT),
            gmstFloatOr("fSpellValueMult",
                io.github.jvmmw.esm.SpellMakingRules.SPELL_VALUE_MULT));
    }

    /** Training GMST read live (trainingwindow.cpp:118-121 @ f4bec41). */
    private io.github.jvmmw.esm.TrainingRules.Gmsts trainingGmstsNow() {
        return new io.github.jvmmw.esm.TrainingRules.Gmsts(
            (int) gmstFloatOr("iTrainingMod", io.github.jvmmw.esm.TrainingRules.TRAINING_MOD));
    }

    /** Game-setting projectiles-enchant multiplier (settings-default.cfg:330-333 @ f4bec41). */
    private float projectilesEnchantMultiplier() {
        Float v = null;
        if (settingsStore != null) {
            try {
                v = settingsStore.getFloat("projectiles enchant multiplier", "Game");
            } catch (RuntimeException ignored) {
                v = null;
            }
        }
        return io.github.jvmmw.actor.EnchantingStationRules.projectilesEnchantMultiplier(v);
    }

    /** Crime GMSTs read live (mechanicsmanagerimp.cpp:94-127, :1251-1278 @ f4bec41). */
    private io.github.jvmmw.actor.CrimeRules.Gmsts crimeGmsts() {
        io.github.jvmmw.actor.CrimeRules.Gmsts v = io.github.jvmmw.actor.CrimeRules.Gmsts.VANILLA;
        return new io.github.jvmmw.actor.CrimeRules.Gmsts(
            (int) gmstFloatOr("iCrimeTresspass", v.crimeTresspass()),
            (int) gmstFloatOr("iDispTresspass", v.dispTresspass()),
            (int) gmstFloatOr("iCrimePickPocket", v.crimePickPocket()),
            gmstFloatOr("fDispPickPocketMod", v.dispPickPocketMod()),
            (int) gmstFloatOr("iCrimeAttack", v.crimeAttack()),
            (int) gmstFloatOr("iDispAttackMod", v.dispAttackMod()),
            gmstFloatOr("fDispAttacking", v.dispAttacking()),
            (int) gmstFloatOr("iCrimeKilling", v.crimeKilling()),
            (int) gmstFloatOr("iDispKilling", v.dispKilling()),
            gmstFloatOr("fCrimeStealing", v.crimeStealing()),
            gmstFloatOr("fDispStealing", v.dispStealing()),
            (int) gmstFloatOr("iFightTrespass", v.fightTresspass()),
            (int) gmstFloatOr("iFightPickpocket", v.fightPickpocket()),
            (int) gmstFloatOr("iFightAttacking", v.fightAttacking()),
            (int) gmstFloatOr("iFightAttack", v.fightAttack()),
            (int) gmstFloatOr("iFightKilling", v.fightKilling()),
            gmstFloatOr("fFightStealing", v.fightStealing()),
            gmstFloatOr("fAlarmRadius", v.alarmRadius()),
            (int) gmstFloatOr("iCrimeThreshold", v.crimeThreshold()),
            (int) gmstFloatOr("iCrimeThresholdMultiplier", v.crimeThresholdMultiplier()),
            gmstFloatOr("fCrimeGoldDiscountMult", v.crimeGoldDiscountMult()),
            gmstFloatOr("fCrimeGoldTurnInMult", v.crimeGoldTurnInMult()),
            (int) gmstFloatOr("iDaysinPrisonMod", v.daysInPrisonMod()),
            gmstFloatOr("fFightDispMult", v.fightDispMult()),
            (int) gmstFloatOr("iFightDistanceBase", v.fightDistanceBase()),
            gmstFloatOr("fFightDistanceMultiplier", v.fightDistanceMultiplier()));
    }

    /** Knockdown GMSTs read live (defaultgmsts.cpp:1745,1932-1933 @ f4bec41). */
    private io.github.jvmmw.actor.KnockdownRules.Gmsts knockdownGmsts() {
        io.github.jvmmw.actor.KnockdownRules.Gmsts v = io.github.jvmmw.actor.KnockdownRules.Gmsts.VANILLA;
        return new io.github.jvmmw.actor.KnockdownRules.Gmsts(
            gmstFloatOr("fKnockDownMult", v.knockDownMult()),
            (int) gmstFloatOr("iKnockDownOddsMult", v.knockDownOddsMult()),
            (int) gmstFloatOr("iKnockDownOddsBase", v.knockDownOddsBase()));
    }

    /** Movement GMSTs read live (npc.cpp:919-998, :1424-1455 @ f4bec41). */
    private MovementRules.Gmsts movementGmsts() {
        MovementRules.Gmsts v = MovementRules.Gmsts.VANILLA;
        return new MovementRules.Gmsts(
            gmstFloatOr("fMinWalkSpeed", v.minWalkSpeed()),
            gmstFloatOr("fMaxWalkSpeed", v.maxWalkSpeed()),
            gmstFloatOr("fMinWalkSpeedCreature", v.minWalkSpeedCreature()),
            gmstFloatOr("fMaxWalkSpeedCreature", v.maxWalkSpeedCreature()),
            gmstFloatOr("fEncumberedMoveEffect", v.encumberedMoveEffect()),
            gmstFloatOr("fSneakSpeedMultiplier", v.sneakSpeedMultiplier()),
            gmstFloatOr("fAthleticsRunBonus", v.athleticsRunBonus()),
            gmstFloatOr("fBaseRunMultiplier", v.baseRunMultiplier()),
            gmstFloatOr("fMinFlySpeed", v.minFlySpeed()),
            gmstFloatOr("fMaxFlySpeed", v.maxFlySpeed()),
            gmstFloatOr("fSwimRunBase", v.swimRunBase()),
            gmstFloatOr("fSwimRunAthleticsMult", v.swimRunAthleticsMult()),
            gmstFloatOr("fJumpEncumbranceBase", v.jumpEncumbranceBase()),
            gmstFloatOr("fJumpEncumbranceMultiplier", v.jumpEncumbranceMultiplier()),
            gmstFloatOr("fJumpAcrobaticsBase", v.jumpAcrobaticsBase()),
            gmstFloatOr("fJumpAcroMultiplier", v.jumpAcroMultiplier()),
            gmstFloatOr("fJumpRunMultiplier", v.jumpRunMultiplier()),
            gmstFloatOr("fFatigueJumpBase", v.fatigueJumpBase()),
            gmstFloatOr("fFatigueJumpMult", v.fatigueJumpMult()),
            gmstFloatOr("fFallDamageDistanceMin", v.fallDamageDistanceMin()),
            gmstFloatOr("fFallAcroBase", v.fallAcroBase()),
            gmstFloatOr("fFallAcroMult", v.fallAcroMult()),
            gmstFloatOr("fFallDistanceBase", v.fallDistanceBase()),
            gmstFloatOr("fFallDistanceMult", v.fallDistanceMult()),
            gmstFloatOr("fEncumbranceStrMult", v.encumbranceStrMult()),
            gmstFloatOr("fWereWolfRunMult", v.werewolfRunMult()));
    }

    // World::getCellName @ f4bec41 over the retained exterior
    // NAME/RGNN index (travelwindow.cpp:134-155).
    private String travelLabel(EsmNpc.TransportDest dest) {
        int gx = Math.floorDiv((int) dest.pos[0], 8192);
        int gy = Math.floorDiv((int) dest.pos[1], 8192);
        String exteriorName = "";
        String regionDisplay = "";
        String regionName = "";
        if (loadedCell != null) {
            long key = io.github.jvmmw.esm.GlobalMapImage.cellKey(gx, gy);
            exteriorName = loadedCell.exteriorNames.getOrDefault(key, "");
            regionName = loadedCell.exteriorRegions.getOrDefault(key, "");
            io.github.jvmmw.esm.RegionData region = regionName.isEmpty() ? null
                : loadedCell.regions.get(regionName.toLowerCase(java.util.Locale.ROOT));
            if (region != null) {
                regionDisplay = region.name == null ? "" : region.name;
            }
        }
        return TravelRules.destinationLabel(dest.cellName, exteriorName, regionDisplay, regionName, gx, gy);
    }

    /**
     * Priced travel rows for the talking actor (travelwindow.cpp:117-173
     * @ f4bec41): interior-cell destinations naming unknown cells are
     * skipped (:147-152). The follower fare stays 0: companions do not
     * yet cross cells in Java, so nobody is charged for a follower
     * trip that cannot happen (ActionTeleport follower rules deferred
     * with companion persistence).
     */
    private java.util.List<TravelEntry> travelEntries() {
        if (loadedCell == null || (talkNpc == null && talkCreature == null)) {
            return java.util.List.of();
        }
        boolean merchantInterior = loadedCell.interior;
        TravelRules.Gmsts gmsts = travelGmsts();
        float feetY = eye.y - EYE_HEIGHT;
        java.util.List<CreatureTravelRules.NormalizedDest> dests = talkNpc != null
            ? CreatureTravelRules.normalize(talkNpc, loadedCell.interiorNameSet)
            : CreatureTravelRules.normalize(talkCreature, loadedCell.interiorNameSet);
        java.util.List<TravelEntry> entries = new java.util.ArrayList<>();
        for (CreatureTravelRules.NormalizedDest dest : dests) {
            EsmNpc.TransportDest td = new EsmNpc.TransportDest();
            System.arraycopy(dest.pos(), 0, td.pos, 0, 3);
            System.arraycopy(dest.rot(), 0, td.rot, 0, 3);
            td.cellName = dest.cellName();
            double dx = dest.pos()[0] - eye.x;
            double dy = dest.pos()[1] + eye.z;
            double dz = dest.pos()[2] - feetY;
            int base = TravelRules.basePrice(gmsts, merchantInterior, dx, dy, dz, 0);
            int price = TravelRules.offerPrice(base, playerStats.mercantile(),
                barterSellerMercantile(), derivedDisposition(barterNpc != null ? barterNpc : talkNpc), playerStats.luck(),
                playerStats.personality(), barterSellerLuck(), barterSellerPersonality(),
                barterPlayerFatigueTerm(), barterSellerFatigueTerm(), talkCreature != null);
            int hours = TravelRules.travelHours(gmsts, merchantInterior, dx, dy);
            entries.add(new TravelEntry(td, travelLabel(td), price, hours));
        }
        return entries;
    }

    /** Travel destinations from the talking actor's transport list. */
    private void openTravel() {
        if (travelScreen == null || uiStack == null || (talkNpc == null && talkCreature == null)) {
            return;
        }
        beginServiceMerchant();
        pendingTravel = travelEntries();
        java.util.List<TravelScreen.Destination> destinations = new java.util.ArrayList<>();
        for (int i = 0; i < pendingTravel.size(); i++) {
            TravelEntry entry = pendingTravel.get(i);
            destinations.add(new TravelScreen.Destination(
                String.valueOf(i), entry.label(), entry.price(), entry.hours()));
        }
        travelScreen.show(destinations, playerGoldNow());
        pushService(travelScreen);
    }

    private void openSpellCreation() {
        if (spellCreation == null || uiStack == null || loadedCell == null) {
            return;
        }
        beginServiceMerchant();
        spellCreation.setBarterOffer(base -> serviceBuyPrice(base));
        spellCreation.gmsts = spellGmstsNow();
        spellCreation.open(knownSpellRecords(), loadedCell.magicEffectsByIndex, playerGoldNow(),
            MagicRules.schoolSkills(playerStats.skills),
            playerStats.attribute(CombatRules.ATTRIBUTE_WILLPOWER),
            playerStats.attribute(CombatRules.ATTRIBUTE_LUCK));
        pushService(spellCreation);
    }

    private void openEnchantingNpc() {
        if (enchanting == null || uiStack == null || talkNpc == null || loadedCell == null) {
            return;
        }
        beginServiceMerchant();
        pendingEnchantItemId = null;
        pendingEnchantGemId = null;
        pendingEnchantSelf = false;
        enchanting.setBarterOffer(base -> serviceBuyPrice(base));
        enchanting.open(true, knownSpellRecords(), loadedCell.magicEffectsByIndex, playerGoldNow(),
            talkNpc.skills[PlayerStats.SKILL_ENCHANT],
            talkNpc.attributes[PlayerStats.ATTRIBUTE_INTELLIGENCE],
            talkNpc.attributes[PlayerStats.ATTRIBUTE_LUCK],
            barterSellerFatigueTerm());
        pushService(enchanting);
    }

    /** Self-enchanting after the soul-gem prompt; gem pre-seeded. */
    private void openEnchantingSelf(String gemId) {
        if (enchanting == null || uiStack == null || loadedCell == null) {
            return;
        }
        pendingEnchantItemId = null;
        pendingEnchantGemId = gemId;
        pendingEnchantSelf = true;
        enchanting.open(false, knownSpellRecords(), loadedCell.magicEffectsByIndex, playerGoldNow(),
            playerStats.skill(PlayerStats.SKILL_ENCHANT),
            playerStats.attribute(PlayerStats.ATTRIBUTE_INTELLIGENCE),
            playerStats.attribute(PlayerStats.ATTRIBUTE_LUCK),
            barterPlayerFatigueTerm());
        pushService(enchanting);
        if (gemId != null) {
            enchanting.setSoulGem(barterItemName(gemId), soulValueOfGem(gemId));
            enchanting.setBatchInputs(1f, playerCounts().getOrDefault(
                gemId.toLowerCase(java.util.Locale.ROOT), 1));
        }
    }

    private void openTraining() {
        if (training == null || uiStack == null || talkNpc == null) {
            return;
        }
        beginServiceMerchant();
        training.setBarterOffer(base -> serviceBuyPrice(base));
        float[] values = io.github.jvmmw.esm.TrainingRules.trainerSkillValues(talkNpc,
            loadedCell == null ? null : loadedCell.classes.get(talkNpc.classId.toLowerCase(java.util.Locale.ROOT)),
            loadedCell == null ? null : loadedCell.races.get(talkNpc.race.toLowerCase(java.util.Locale.ROOT)),
            loadedCell == null ? null : loadedCell.skillsByIndex);
        java.util.List<TrainingScreen.TrainingOption> options = new java.util.ArrayList<>();
        for (int idx : TrainingRules.bestSkills(values)) {
            options.add(new TrainingScreen.TrainingOption(idx, PlayerStats.SKILL_NAMES[idx],
                values[idx], playerStats.skills[idx],
                playerStats.attribute(PlayerStats.SKILL_GOVERNING[idx])));
        }
        training.gmsts = trainingGmstsNow();
        training.open(options, playerGoldNow());
        pushService(training);
    }

    private void openMerchantRepair() {
        if (merchantRepair == null || uiStack == null || loadedCell == null) {
            return;
        }
        beginServiceMerchant();
        merchantRepair.setBarterOffer(base -> serviceBuyPrice(base));
        merchantRepair.open(merchantRepairRows(), playerGoldNow());
        pushService(merchantRepair);
    }

    private java.util.List<MerchantRepairScreen.DamagedRow> merchantRepairRows() {
        java.util.List<MerchantRepairScreen.DamagedRow> rows = new java.util.ArrayList<>();
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (ItemUnit unit : playerStore.liveEntries()) {
            if (!seen.add(unit.recordId)) {
                continue;
            }
            EsmObject obj = unit.obj != null ? unit.obj : barterObject(unit.recordId);
            if (obj == null || !CombatRules.hasItemHealth(obj)) {
                continue;
            }
            rows.add(new MerchantRepairScreen.DamagedRow(unit.recordId, barterItemName(unit.recordId),
                unitHealthCurrent(unit), CombatRules.maxItemHealth(obj), obj.value));
        }
        return rows;
    }

    private void openCompanionShare() {
        if (companionWindow == null || uiStack == null || talkNpc == null) {
            return;
        }
        java.util.List<ItemModel.ItemStack> stacks = new java.util.ArrayList<>();
        float encumbrance = 0f;
        for (Map.Entry<String, Integer> e : talkNpc.inventoryCounts.entrySet()) {
            EsmObject obj = barterObject(e.getKey());
            ItemModel.ItemStack stack = new ItemModel.ItemStack(obj, "companion", e.getValue(), false);
            if (obj == null) {
                stack.recordId = e.getKey();
            }
            stacks.add(stack);
            if (obj != null) {
                encumbrance += obj.weight * e.getValue();
            }
        }
        String heading = talkNpc.name != null && !talkNpc.name.isEmpty() ? talkNpc.name : talkNpc.id;
        int capacity = (int) MovementRules.capacity(movementGmsts(), playerStats.attribute(CombatRules.ATTRIBUTE_STRENGTH));
        companionWindow.setPtr(heading, stacks, encumbrance, capacity);
        pushService(companionWindow);
    }

    private void openAlchemy() {
        if (alchemy == null || uiStack == null || loadedCell == null) {
            return;
        }
        java.util.Arrays.fill(alchemySlotIds, null);
        java.util.List<AlchemyScreen.IngredientRow> rows = new java.util.ArrayList<>();
        for (Map.Entry<String, Integer> e : playerCounts().entrySet()) {
            EsmObject obj = barterObject(e.getKey());
            if (obj != null && "INGR".equals(obj.rec)) {
                rows.add(new AlchemyScreen.IngredientRow(e.getKey(), barterItemName(e.getKey()),
                    e.getValue(), obj));
            }
        }
        alchemy.open(rows, loadedCell.magicEffectsByIndex, playerStats.skill(PlayerStats.SKILL_ALCHEMY),
            playerStats.attribute(PlayerStats.ATTRIBUTE_INTELLIGENCE),
            playerStats.attribute(PlayerStats.ATTRIBUTE_LUCK));
        // Best owned apparatus per type, with still-held previous
        // choices locked in (alchemy.cpp:378-417 @ f4bec41).
        java.util.List<EsmObject> heldTools = new java.util.ArrayList<>();
        for (String id : playerCounts().keySet()) {
            EsmObject obj = barterObject(id);
            if (obj != null && "APPA".equals(obj.rec)) {
                heldTools.add(obj);
            }
        }
        io.github.jvmmw.actor.AlchemyStationRules.ResolvedTools resolvedTools =
            io.github.jvmmw.actor.AlchemyStationRules.resolveTools(heldTools, previousAlchemyToolIds);
        for (int t = 0; t < AlchemyRules.TOOL_COUNT; t++) {
            alchemy.setTool(t, resolvedTools.qualities()[t]);
        }
        previousAlchemyToolIds = resolvedTools.toolIds();
        pushService(alchemy);
    }

    private void openRepairSelf() {
        if (repair == null || uiStack == null || loadedCell == null) {
            return;
        }
        java.util.List<RepairScreen.RepairableRow> rows = new java.util.ArrayList<>();
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (ItemUnit unit : playerStore.liveEntries()) {
            if (!seen.add(unit.recordId)) {
                continue;
            }
            EsmObject obj = unit.obj != null ? unit.obj : barterObject(unit.recordId);
            if (obj == null || !CombatRules.hasItemHealth(obj)) {
                continue;
            }
            rows.add(new RepairScreen.RepairableRow(unit.recordId, barterItemName(unit.recordId),
                unitHealthCurrent(unit), CombatRules.maxItemHealth(obj)));
        }
        pendingRepairToolId = null;
        repair.open(rows);
        pushService(repair);
    }

    private java.util.List<RechargeScreen.RechargeableRow> rechargeRows() {
        java.util.List<RechargeScreen.RechargeableRow> rows = new java.util.ArrayList<>();
        if (loadedCell == null) {
            return rows;
        }
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (ItemUnit unit : playerStore.liveEntries()) {
            if (!seen.add(unit.recordId)) {
                continue;
            }
            EsmObject obj = unit.obj != null ? unit.obj : barterObject(unit.recordId);
            if (obj == null || obj.enchantId == null || obj.enchantId.isEmpty()) {
                continue;
            }
            EsmEnchantment ench = loadedCell.enchants.get(obj.enchantId.toLowerCase(java.util.Locale.ROOT));
            int maxCharge = ench == null ? 0
                : (int) io.github.jvmmw.actor.EnchantmentChargeRules.maxCharge(ench, loadedCell.magicEffectsByIndex);
            float charge = unit.getEnchantmentCharge() < 0f ? maxCharge : unit.getEnchantmentCharge();
            rows.add(new RechargeScreen.RechargeableRow(unit.recordId, barterItemName(unit.recordId),
                charge, maxCharge));
        }
        return rows;
    }

    private void openRecharge() {
        if (recharge == null || uiStack == null || loadedCell == null) {
            return;
        }
        pendingRechargeGemId = null;
        recharge.open(rechargeRows());
        pushService(recharge);
    }

    /** Route one item-picker result to the screen that asked for it. */
    private void handleServicePick(String recordId) {
        if (recordId == null || recordId.isEmpty()) {
            return;
        }
        String key = recordId.toLowerCase(java.util.Locale.ROOT);
        EsmObject obj = barterObject(key);
        switch (pendingPick) {
            case ALCHEMY_INGREDIENT -> {
                if (obj != null && pendingAlchemySlot >= 0 && pendingAlchemySlot < alchemySlotIds.length
                        && alchemy != null
                        && alchemy.setIngredient(pendingAlchemySlot, obj,
                            playerCounts().getOrDefault(key, 0))) {
                    alchemySlotIds[pendingAlchemySlot] = key;
                }
            }
            case ALCHEMY_TOOL -> {
                if (obj != null && alchemy != null) {
                    alchemy.setTool(pendingAlchemyToolType, obj.apparatusQuality);
                    if (pendingAlchemyToolType >= 0
                            && pendingAlchemyToolType < previousAlchemyToolIds.length) {
                        previousAlchemyToolIds[pendingAlchemyToolType] = key;
                    }
                }
            }
            case ENCHANT_ITEM -> {
                pendingEnchantItemId = key;
                if (obj != null && enchanting != null) {
                    enchanting.setItem(barterItemName(key), enchantKindOf(obj),
                        enchantWeaponClassOf(obj), obj.enchantPoints);
                    enchanting.setBatchInputs(1f, playerCounts().getOrDefault(key, 1));
                }
            }
            case ENCHANT_SOUL -> {
                pendingEnchantGemId = key;
                if (enchanting != null) {
                    enchanting.setSoulGem(barterItemName(key), soulValueOfGem(key));
                    String item = pendingEnchantItemId;
                    enchanting.setBatchInputs(1f, item == null ? 1
                        : playerCounts().getOrDefault(item.toLowerCase(java.util.Locale.ROOT), 1));
                }
            }
            case REPAIR_TOOL -> {
                pendingRepairToolId = key;
                if (obj != null && repair != null) {
                    int uses = io.github.jvmmw.actor.ToolConditionRules.resolvedUses(playerStore, key);
                    repair.setTool(barterItemName(key), uses, obj.toolQuality);
                }
            }
            case RECHARGE_GEM -> {
                pendingRechargeGemId = key;
                if (recharge != null) {
                    recharge.setGem(barterItemName(key), soulValueOfGem(key),
                        playerCounts().getOrDefault(key, 1));
                }
            }
            case QUICKKEY_ITEM -> {
                if (pendingQuickKeySlot >= 0 && pendingQuickKeySlot < QuickKeys.SLOT_COUNT) {
                    quickKeys.assignItem(pendingQuickKeySlot, key, barterItemName(key));
                    if (quickKeysScreen != null) {
                        quickKeysScreen.show(quickKeys);
                    }
                }
            }
            default -> {
            }
        }
    }

    /** Route one skill/attribute name-picker result into the open editor. */
    private void handleNamePick(String recordId) {
        if (recordId == null) {
            return;
        }
        if (pendingPick == ServicePick.EDITOR_SKILL) {
            int idx = -1;
            for (int i = 0; i < PlayerStats.SKILL_NAMES.length; i++) {
                if (PlayerStats.SKILL_NAMES[i].equalsIgnoreCase(recordId)) {
                    idx = i;
                }
            }
            if (idx < 0) {
                return;
            }
            if (pendingPickEnchanting && enchanting != null) {
                enchanting.editor().addEffectWithSkill(pendingPickEffectId, idx);
            } else if (spellCreation != null) {
                spellCreation.editor().addEffectWithSkill(pendingPickEffectId, idx);
            }
        } else if (pendingPick == ServicePick.EDITOR_ATTRIBUTE) {
            int idx = -1;
            for (int i = 0; i < PlayerStats.ATTRIBUTE_NAMES.length; i++) {
                if (PlayerStats.ATTRIBUTE_NAMES[i].equalsIgnoreCase(recordId)) {
                    idx = i;
                }
            }
            if (idx < 0) {
                return;
            }
            if (pendingPickEnchanting && enchanting != null) {
                enchanting.editor().addEffectWithAttribute(pendingPickEffectId, idx);
            } else if (spellCreation != null) {
                spellCreation.editor().addEffectWithAttribute(pendingPickEffectId, idx);
            }
        }
    }

    /**
     * Apply a finished enchanting buy: generated enchantment record,
     * cloned item record carrying it, one loot unit swapped, gem spent
     * (Azura's Star excepted).
     */
    private void applyEnchantingCreate(String name, java.util.List<EsmEffect> effects,
                                       int castStyle, int price) {
        if (loadedCell == null || pendingEnchantItemId == null || pendingEnchantGemId == null) {
            return;
        }
        EsmObject base = barterObject(pendingEnchantItemId);
        if (base == null || playerCounts().getOrDefault(
                pendingEnchantItemId.toLowerCase(java.util.Locale.ROOT), 0) < 1
                || playerCounts().getOrDefault(
                    pendingEnchantGemId.toLowerCase(java.util.Locale.ROOT), 0) < 1
                || price < 0 || playerGoldNow() < price) {
            return;
        }
        int charge = soulValueOfGem(pendingEnchantGemId);
        boolean gemSpent = false;
        if (pendingEnchantSelf && enchanting != null) {
            // OpenMW enchanting.cpp:74-89 @ f4bec41 (create): the gem is
            // spent before the chance roll (Azura's Star is re-added at
            // once, net kept here); a failed roll destroys the gem with
            // no item made, a success trains Enchant_CreateMagicItem.
            if (!SoulGemUse.isAzuraStarId(pendingEnchantGemId)) {
                ItemUnit gemUnit = findPlayerUnit(pendingEnchantGemId);
                if (gemUnit != null) {
                    playerStore.remove(gemUnit, 1);
                }
                gemSpent = true;
            }
            int chance = enchanting.currentChance(
                playerStats.skill(PlayerStats.SKILL_ENCHANT),
                playerStats.attribute(PlayerStats.ATTRIBUTE_INTELLIGENCE),
                playerStats.attribute(PlayerStats.ATTRIBUTE_LUCK),
                barterPlayerFatigueTerm());
            if (!EnchantingRules.createSucceeds(chance, combatRng.nextInt(100))) {
                // OpenMW enchantingdialog.cpp:381-383 @ f4bec41.
                if (gemSpent) {
                    enchanting.clearSoulGem();
                    pendingEnchantGemId = null;
                }
                playUiSound("enchant fail");
                queueMessage(gmstString("sNotifyMessage34",
                    "The enchantment failed and your gem is destroyed."));
                refreshInventoryWindow();
                return;
            }
            playerSkillUsed(PlayerStats.SKILL_ENCHANT, SkillRules.USE_ENCHANT_CREATE_MAGIC_ITEM, 1f);
        } else if (!spendGold(price)) {
            return;
        }
        // enchanting.cpp:74-98,113-114 @ f4bec41: thrown/ammo batches
        // split the gem charge over the created item count.
        io.github.jvmmw.actor.EnchantingStationRules.CreationPlan enchPlan =
            io.github.jvmmw.actor.EnchantingStationRules.plan(effects, loadedCell.magicEffectsByIndex,
                castStyle, projectilesEnchantMultiplier(), enchantWeaponClassOf(base), "WEAP".equals(base.rec),
                playerCounts().getOrDefault(pendingEnchantItemId.toLowerCase(java.util.Locale.ROOT), 1),
                true, charge, true, base.enchantPoints,
                (int) playerStats.skill(PlayerStats.SKILL_ENCHANT));
        EsmEnchantment ench = GeneratedRecords.findOrInsertEnchantment(loadedCell.enchants,
            generatedEnchantIds, generatedId("jvmmw_ench"), castStyle, enchPlan.baseCastCost(),
            enchPlan.chargePerItem(), 0, effects);
        String newItemId = generatedId("jvmmw_item");
        EsmObject clone = base.copy(newItemId);
        clone.enchantId = ench.id;
        String cloneKey = newItemId.toLowerCase(java.util.Locale.ROOT);
        loadedCell.objects.put(cloneKey, clone);
        generatedObjectIds.add(cloneKey);
        ItemUnit baseUnit = findPlayerUnit(pendingEnchantItemId);
        if (baseUnit != null) {
            playerStore.remove(baseUnit, enchPlan.itemCount());
        }
        ItemUnit cloneUnit = new ItemUnit(cloneKey, clone, enchPlan.itemCount());
        cloneUnit.setEnchantmentCharge(enchPlan.chargePerItem());
        playerStore.add(cloneUnit, enchPlan.itemCount(), playerMaxCharge());
        if (!gemSpent && !SoulGemUse.isAzuraStarId(pendingEnchantGemId)) {
            ItemUnit gemUnit = findPlayerUnit(pendingEnchantGemId);
            if (gemUnit != null) {
                playerStore.remove(gemUnit, 1);
            }
        }
        creditServiceMerchant(price);
        // OpenMW enchantingdialog.cpp:374-377 @ f4bec41: success sound and
        // message in both service and self modes.
        playUiSound("enchant success");
        queueMessage(gmstString("sEnchantmentMenu12",
            "You have successfully created an enchanted item"));
        pendingEnchantItemId = null;
        pendingEnchantGemId = null;
        popService("enchanting");
        refreshInventoryWindow();
    }

    /** CompanionItemModel::hasProfit (companionitemmodel.cpp:29-37 @ f4bec41): the actor script declares minimumprofit. */
    private boolean hasCompanionProfit(EsmNpc npc) {
        if (npc == null || npc.scriptId == null || npc.scriptId.isEmpty() || loadedCell == null) {
            return false;
        }
        EsmScript script = loadedCell.scripts.get(npc.scriptId.toLowerCase(Locale.ROOT));
        return script != null && script.declaresVar("minimumprofit");
    }

    /** Move units from the talking companion to the player (instant take). */
    private void companionGiveToPlayer(ItemModel.ItemStack stack, int count) {
        if (stack == null || talkNpc == null || count <= 0) {
            return;
        }
        String key = stack.recordId == null ? "" : stack.recordId.toLowerCase(java.util.Locale.ROOT);
        int have = talkNpc.inventoryCounts.getOrDefault(key, 0);
        int moved = Math.min(count, have);
        if (moved <= 0) {
            return;
        }
        // CompanionItemModel::removeItem (companionitemmodel.cpp:68-77 @ f4bec41): debit minimumprofit by value moved.
        if (hasCompanionProfit(talkNpc)) {
            EsmObject obj = barterObject(key);
            int unitValue = obj != null ? obj.value : 0;
            String profitKey = talkNpc.id.toLowerCase(Locale.ROOT);
            companionProfit.put(profitKey,
                companionProfit.getOrDefault(profitKey, 0) - unitValue * moved);
        }
        if (moved >= have) {
            talkNpc.inventoryCounts.remove(key);
        } else {
            talkNpc.inventoryCounts.put(key, have - moved);
        }
        // Phase 8: take the exact units out of the merchant store too.
        ContainerStore store = merchantStoreFor(talkNpc);
        if (store != null) {
            int left = moved;
            for (ItemUnit entry : store.entries()) {
                if (left <= 0) {
                    break;
                }
                if (key.equals(entry.recordId) && entry.getCount(false) > 0) {
                    left -= store.remove(entry, Math.min(left, entry.getCount(false)));
                }
            }
        }
        addLootUnits(key, moved);
        refreshCompanionWindow();
        refreshInventoryWindow();
    }

    private void refreshCompanionWindow() {
        if (companionWindow == null || talkNpc == null) {
            return;
        }
        java.util.List<ItemModel.ItemStack> stacks = new java.util.ArrayList<>();
        float encumbrance = 0f;
        for (Map.Entry<String, Integer> e : talkNpc.inventoryCounts.entrySet()) {
            EsmObject obj = barterObject(e.getKey());
            ItemModel.ItemStack stack = new ItemModel.ItemStack(obj, "companion", e.getValue(), false);
            if (obj == null) {
                stack.recordId = e.getKey();
            }
            stacks.add(stack);
            if (obj != null) {
                encumbrance += obj.weight * e.getValue();
            }
        }
        String heading = talkNpc.name != null && !talkNpc.name.isEmpty() ? talkNpc.name : talkNpc.id;
        int capacity = (int) MovementRules.capacity(movementGmsts(), playerStats.attribute(CombatRules.ATTRIBUTE_STRENGTH));
        companionWindow.setPtr(heading, stacks, encumbrance, capacity);
    }

    /** J-2/J-3: push a boot/chargen shell screen and lay it out. */
    private void pushChargenScreen(UiScreen screen) {
        if (screen == null || uiStack == null) {
            return;
        }
        uiStack.push(screen);
        if (stage == null) {
            return;
        }
        float w = stage.getWidth();
        float h = stage.getHeight();
        if (screen instanceof MainMenuScreen s) {
            s.onResize(w, h);
        } else if (screen instanceof CreditsScreen s) {
            s.onResize(w, h);
        } else if (screen instanceof DeathScreen s) {
            s.onResize(w, h);
        } else if (screen instanceof LoadingScreen s) {
            s.onResize(w, h);
        } else if (screen instanceof SaveGameScreen s) {
            s.onResize(w, h);
        } else if (screen instanceof SettingsScreen s) {
            s.onResize(w, h);
        } else if (screen instanceof VideoScreen s) {
            s.onResize(w, h);
        }
    }

    /** Pushes the video screen playing a file; false falls back to text screens. */
    private boolean tryPlayVideo(String vfsPath) {
        if (videoScreen == null) {
            return false;
        }
        try {
            byte[] bytes = TestData.readBytes(vfsPath);
            pushChargenScreen(videoScreen);
            if (!videoScreen.play(bytes)) {
                popService("video");
                return false;
            }
            return true;
        } catch (Exception e) {
            popService("video");
            return false;
        }
    }

    /**
     * Escape routing shared by the keyboard and the gamepad B
     * button: pop the top modal, veto-to-main-menu at chargen,
     * or open the in-game main menu. Cursor toggling stays with
     * the keyboard caller. Returns true when handled.
     */
    private boolean handleEscapeKey() {
        if (uiStack != null && uiStack.handleEscape()) {
            return true;
        }
        // J-6: a vetoing chargen screen (Review) gets the
        // main menu as overlay instead of popping.
        if (chargenActive && uiStack != null && mainMenuScreen != null) {
            UiScreen top = uiStack.topScreen();
            if (top != null && top != mainMenuScreen && !top.canExit()) {
                pushChargenScreen(mainMenuScreen);
                return true;
            }
        }
        // In game: Esc opens the main menu (upstream
        // State_Running menu: Return/Save visible, Load
        // only when saves exist, mainmenu.cpp:297-322
        // @ f4bec41). A mode screen on top pops above.
        if (!chargenActive && !uiPreview && !avatarPreview && !isLoading()
                && loadedCell != null && uiStack != null && mainMenuScreen != null
                && uiStack.topScreen() != mainMenuScreen
                && (uiStack.topScreen() == null || uiStack.topScreen().canExit())) {
            mainMenuScreen.setInGame(true);
            mainMenuScreen.setLoadAvailable(hasAnySave());
            pushService(mainMenuScreen);
            Gdx.input.setCursorCatched(false);
            return true;
        }
        return false;
    }

    /** Installs the platform gamepad poller (desktop launcher). */
    public void setGamepadPoller(GamepadPoller poller) {
        this.gamepadPoller = poller;
    }

    /**
     * One gamepad sample (standard mapping; see GamepadNav).
     * Directions and A act only while a menu is up; B routes
     * through the same escape handling as the keyboard.
     */
    public void handleGamepadInput(float axisX, float axisY, boolean[] buttons, float delta) {
        if (gamepadNav == null) {
            gamepadNav = new io.github.jvmmw.ui.GamepadNav(keycode -> {
                if (keycode == Input.Keys.ESCAPE) {
                    handleEscapeKey();
                } else if (uiStack != null) {
                    uiStack.handleNavigationKey(keycode, false);
                }
            });
        }
        gamepadNav.update(axisX, axisY, buttons, delta);
    }

    /** J-3: apply one chargen rebuild (bases, spells, vitals, avatar). */
    private void applyChargenBuild(PlayerIdentity identity, PlayerBuildRules.BuildResult result) {
        if (result == null) {
            return;
        }
        playerStats.resetForNewGame();
        playerStats.applyBases(result.attributeBases, result.skillBases);
        knownSpells.removeAllSpells();
        knownSpells.clearUsedPowers();
        for (String spellId : result.spellAdds) {
            knownSpells.addSpell(spellId);
        }
        knownSpells.setSelectedSpell(result.spellAdds.isEmpty() ? "" : result.spellAdds.get(0));
        quickKeys.clear();
        playerVitals.bonusHealth = 0f;
        playerVitals.bonusMagicka = 0f;
        playerVitals.bonusFatigue = 0f;
        playerVitals.applyDerivedBases(result.attributeBases[0],
            result.attributeBases[5], result.attributeBases[1]);
        rebuildChargenAvatar(identity);
        playerStore.clear();
        wornUnits.clear();
        avatarSeeded = false;
        seedAvatarWorn();
        refreshAvatarDressing();
        // A fresh character starts with a blank map (LocalMap::clear
        // + MapWindow::clear @ f4bec41).
        clearMapState();
    }

    private void rebuildChargenAvatar(PlayerIdentity identity) {
        if (cellBuilder == null || identity == null
                || identity.raceId == null || identity.raceId.isEmpty()) {
            return;
        }
        cellBuilder.rebuildPlayerAvatar(identity, wornIdList());
    }

    /** J-5: seat loaded store snapshots into the controller, once. */
    private void feedChargenStoresOnce() {
        if (!chargenBoot || chargenFed || chargenController == null
                || loadedCell == null || isLoading()) {
            return;
        }
        chargenController.setStores(
            new java.util.ArrayList<>(loadedCell.races.values()),
            new java.util.ArrayList<>(loadedCell.classes.values()),
            new java.util.ArrayList<>(loadedCell.bodies.values()),
            new java.util.ArrayList<>(loadedCell.birthSigns.values()),
            loadedCell.spells,
            new java.util.ArrayList<>(loadedCell.spells.values()),
            loadedCell.skillsByIndex,
            java.util.List.of());
        chargenController.setPlayerRecord(loadedCell.npcs.get("player"));
        chargenController.setEffectsByIndex(loadedCell.magicEffectsByIndex);
        chargenFed = true;
    }

    /**
     * Real load fraction for the loading bars: the background parse
     * phase reports a quarter done; the build phase maps the builder
     * land/models/collision stages onto the remaining three quarters.
     */
    private float loadingFraction() {
        if (!isLoading()) {
            return 1f;
        }
        if (luaAttachPending()) {
            float luaFrac = luaAttachTotal <= 0 ? 1f : (float) luaAttachDone / luaAttachTotal;
            return 0.9f + 0.1f * luaFrac;
        }
        if (cellStepping && cellBuilder != null) {
            return 0.25f + 0.75f * cellBuilder.loadFraction();
        }
        if (mergedContent == null && EsmFile.contentParseTotal > 0) {
            // Background content parse owns the first quarter of the bar.
            return 0.25f * EsmFile.contentParseDone / EsmFile.contentParseTotal;
        }
        return 0.25f;
    }

    /** J-7: loading overlay for the census-under-menu first load only. */
    private void tickChargenLoading() {
        if (!chargenBoot || loadingScreen == null || uiStack == null) {
            return;
        }
        if (isLoading()) {
            // During the background content parse the loading overlay
            // sits above the menu (its spinner is the only progress
            // signal); once parsed, the menu returns on top as before.
            if (mergedContent == null && !contentSpinnerRaised) {
                if (loadingScreen.root() != null) {
                    loadingScreen.root().toFront();
                }
                contentSpinnerRaised = true;
            } else if (mergedContent != null && contentSpinnerRaised) {
                if (mainMenuScreen != null && mainMenuScreen.root() != null) {
                    mainMenuScreen.root().toFront();
                }
                contentSpinnerRaised = false;
            }
            String caption = mergedContent == null
                ? "Loading content " + EsmFile.contentParseDone + "/" + EsmFile.contentParseTotal + "..."
                : "Loading...";
            if (!chargenLoadingShown) {
                loadingScreen.show(caption);
                chargenLoadingShown = true;
            } else {
                loadingScreen.setProgress(loadingFraction(), caption);
            }
        } else {
            chargenLoadingShown = false;
            loadingScreen.hide();
            uiStack.removeMode("loading");
        }
    }

    private void showSoulGemDialog(String gemId) {
        if (soulGemDialog == null || uiStack == null) {
            return;
        }
        pendingSoulGemId = gemId;
        soulGemDialog.show(barterItemName(gemId));
        pushService(soulGemDialog);
    }

    /** Rebuild every barter row label from the piles and counts. */
    private void refreshBarter() {
        if (barter == null || barterStock == null
                || (barterNpc == null && barterCreature == null)) {
            return;
        }
        barterStockIds = new ArrayList<>();
        List<String> stockRows = new ArrayList<>();
        for (Map.Entry<String, Integer> e : barterStock.entrySet()) {
            if ("gold_001".equals(e.getKey())) {
                continue;
            }
            int avail = e.getValue() - buyPile.getOrDefault(e.getKey(), 0);
            if (avail <= 0) {
                continue;
            }
            barterStockIds.add(e.getKey());
            stockRows.add(barterItemName(e.getKey()) + " (" + avail + ") Ã¢â‚¬â€ "
                + barterBuyPrice(e.getKey()) + "g");
        }
        Map<String, Integer> yours = playerCounts();
        barterYourIds = new ArrayList<>();
        List<String> yourRows = new ArrayList<>();
        for (Map.Entry<String, Integer> e : yours.entrySet()) {
            int avail = e.getValue() - sellPile.getOrDefault(e.getKey(), 0);
            if (avail <= 0) {
                continue;
            }
            barterYourIds.add(e.getKey());
            yourRows.add(barterItemName(e.getKey()) + " (" + avail + ") Ã¢â‚¬â€ "
                + barterSellPrice(e.getKey()) + "g");
        }
        barterBuyPileIds = new ArrayList<>(buyPile.keySet());
        List<String> buyRows = new ArrayList<>();
        int buyTotal = 0;
        for (Map.Entry<String, Integer> e : buyPile.entrySet()) {
            int total = barterBuyPrice(e.getKey()) * e.getValue();
            buyTotal += total;
            buyRows.add(barterItemName(e.getKey()) + " x" + e.getValue() + " Ã¢â‚¬â€ " + total + "g");
        }
        barterSellPileIds = new ArrayList<>(sellPile.keySet());
        List<String> sellRows = new ArrayList<>();
        int sellTotal = 0;
        for (Map.Entry<String, Integer> e : sellPile.entrySet()) {
            int total = barterSellPrice(e.getKey()) * e.getValue();
            sellTotal += total;
            sellRows.add(barterItemName(e.getKey()) + " x" + e.getValue() + " Ã¢â‚¬â€ " + total + "g");
        }
        int balance = sellTotal - buyTotal;
        String balanceText = balance > 0 ? "Merchant owes you " + balance + "g"
            : balance < 0 ? "You owe " + (-balance) + "g" : "Evened up";
        String heading = barterNpc != null
            ? (barterNpc.name == null || barterNpc.name.isEmpty() ? barterNpc.id : barterNpc.name)
            : (barterCreature.name == null || barterCreature.name.isEmpty()
                ? barterCreature.id : barterCreature.name);
        barter.show(heading, stockRows, yourRows, buyRows, sellRows,
            "Your gold: " + playerGoldNow(), heading + "'s gold: " + merchantGoldNow(),
            balanceText, barterStatus, skin);
        barter.setHaggleContext(balance, playerGoldNow(), merchantGoldNow());
    }

    private void addToPile(boolean buying, int index) {
        if (barterStock == null) {
            return;
        }
        if (buying) {
            if (index < 0 || index >= barterStockIds.size()) {
                return;
            }
            String id = barterStockIds.get(index);
            int avail = barterStock.getOrDefault(id, 0) - buyPile.getOrDefault(id, 0);
            if (avail > 0) {
                buyPile.merge(id, 1, Integer::sum);
            }
        } else {
            if (index < 0 || index >= barterYourIds.size()) {
                return;
            }
            String id = barterYourIds.get(index);
            int avail = playerCounts().getOrDefault(id, 0) - sellPile.getOrDefault(id, 0);
            if (avail > 0) {
                sellPile.merge(id, 1, Integer::sum);
            }
        }
        barterStatus = "";
        refreshBarter();
    }

    private void removeFromPile(boolean buying, int index) {
        Map<String, Integer> pile = buying ? buyPile : sellPile;
        List<String> ids = buying ? barterBuyPileIds : barterSellPileIds;
        if (index < 0 || index >= ids.size()) {
            return;
        }
        String id = ids.get(index);
        int left = pile.getOrDefault(id, 0) - 1;
        if (left > 0) {
            pile.put(id, left);
        } else {
            pile.remove(id);
        }
        barterStatus = "";
        refreshBarter();
    }

    /** First merchant entry of an id a buyer can still take (restocking entries never deplete). */
    private ItemUnit firstAvailableEntry(ContainerStore store, String itemId) {
        for (ItemUnit entry : store.entries()) {
            if (itemId.equals(entry.recordId) && MerchantStoreRules.availableCount(entry) > 0) {
                return entry;
            }
        }
        return null;
    }

    /** First unworn player entry of an id (worn gear stays worn). */
    private ItemUnit firstSellablePlayerEntry(String itemId) {
        for (ItemUnit entry : playerStore.entries()) {
            if (itemId.equals(entry.recordId) && entry.getCount(false) > 0
                    && !EquipRules.isUnitWorn(wornUnits, entry)) {
                return entry;
            }
        }
        return null;
    }

    /** Execute the piles at the computed balance, or say why not. */
    private void offerBarter() {
        offerBarter(0, false);
    }

    /** Execute the piles at the player offer (list price when not haggling). */
    private void offerBarter(int signedOffer, boolean haggle) {
        if (barterStock == null || barterActorId == null) {
            return;
        }
        // OpenMW tradewindow.cpp:400-407 @ f4bec41: nothing changes hands.
        if (buyPile.isEmpty() && sellPile.isEmpty()) {
            barterStatus = "You have nothing to trade.";
            refreshBarter();
            return;
        }
        int buyTotal = 0;
        for (Map.Entry<String, Integer> e : buyPile.entrySet()) {
            buyTotal += barterBuyPrice(e.getKey()) * e.getValue();
        }
        int sellTotal = 0;
        for (Map.Entry<String, Integer> e : sellPile.entrySet()) {
            sellTotal += barterSellPrice(e.getKey()) * e.getValue();
        }
        int net = sellTotal - buyTotal;
        int[] merchantGold = {merchantGoldNow()};
        int[] playerGold = {playerGoldNow()};
        // OpenMW tradewindow.cpp:447-463 @ f4bec41: the haggle gate plus the
        // disposition delta. The plain Offer path submits the merchant price,
        // so its roll accepts exactly as before; Haggle submits the player offer.
        int dispositionNow = dispositionBase(barterNpc);
        io.github.jvmmw.ui.BarterHaggleRules.Terms terms =
            new io.github.jvmmw.ui.BarterHaggleRules.Terms(derivedDisposition(barterNpc),
                playerStats.mercantile(), playerStats.luck(), playerStats.personality(),
                barterSellerMercantile(), barterSellerLuck(), barterSellerPersonality(),
                barterPlayerFatigueTerm(), barterSellerFatigueTerm(), barterNpc != null);
        int haggleRoll = combatRng.nextInt(100) + 1;
        io.github.jvmmw.ui.BarterHaggleRules.Outcome outcome = haggle
            ? io.github.jvmmw.ui.BarterHaggleRules.evaluate(net, signedOffer,
                playerGold[0], merchantGold[0], terms, haggleRoll)
            : io.github.jvmmw.ui.BarterHaggleRules.evaluateAtMerchantOffer(net,
                playerGold[0], merchantGold[0], terms, haggleRoll);
        int settled = outcome.playerOffer();
        if (settled < 0 && playerGold[0] < -settled) {
            barterStatus = "You haven't the gold.";
            refreshBarter();
            return;
        }
        if (settled > 0 && merchantGold[0] < settled) {
            barterStatus = "The merchant hasn't enough gold.";
            refreshBarter();
            return;
        }
        int barterDelta = outcome.dispositionDelta();
        if (dialogueManager != null) {
            dialogueManager.applyBarterDispositionChange(barterDelta);
        } else {
            storeDisposition(dispositionNow + barterDelta);
        }
        if (!outcome.accepted()) {
            barterStatus = "The merchant refuses your offer.";
            refreshBarter();
            return;
        }
        // OpenMW tradewindow.cpp:99-113 @ f4bec41: mercantile gain scales with
        // the haggle saving; at list prices the scale is 0 and nothing trains.
        playerSkillUsed(PlayerStats.SKILL_MERCANTILE, SkillRules.USE_MERCANTILE_SUCCESS,
            outcome.mercantileSkillGain());
        Map<String, Integer> yours = playerCounts();
        for (Map.Entry<String, Integer> e : new ArrayList<>(buyPile.entrySet())) {
            for (int i = 0; i < e.getValue(); i++) {
                BarterRules.buy(barterStock, yours, merchantGold, playerGold,
                    e.getKey(), barterBuyPrice(e.getKey()));
            }
        }
        for (Map.Entry<String, Integer> e : new ArrayList<>(sellPile.entrySet())) {
            for (int i = 0; i < e.getValue(); i++) {
                BarterRules.sell(barterStock, yours, merchantGold, playerGold,
                    e.getKey(), barterSellPrice(e.getKey()));
            }
        }
        // Phase 8 exact-entry commit (tradewindow.cpp:465-475 @ f4bec41:
        // items move first, then the gold balance). The BarterRules
        // loops above only maintain the pile count maps; the exact
        // ItemUnits move here between the two stores so condition,
        // charges, soul and refnum ride along (itemmodel.cpp:58-65).
        if (barterMerchantStore != null) {
            ContainerStore.EnchantChargeOf maxCharge = playerMaxCharge();
            for (Map.Entry<String, Integer> e : buyPile.entrySet()) {
                for (int i = 0; i < e.getValue(); i++) {
                    ItemUnit entry = firstAvailableEntry(barterMerchantStore, e.getKey());
                    if (entry != null) {
                        MerchantStoreRules.buyFromMerchant(barterMerchantStore, playerStore,
                            entry, 1, maxCharge);
                    }
                }
            }
            for (Map.Entry<String, Integer> e : sellPile.entrySet()) {
                for (int i = 0; i < e.getValue(); i++) {
                    ItemUnit entry = firstSellablePlayerEntry(e.getKey());
                    if (entry != null) {
                        MerchantStoreRules.sellToMerchant(playerStore, barterMerchantStore,
                            entry, 1, maxCharge);
                    }
                }
            }
            if (barterCreature != null) {
                // Creature pool is separate from inventory
                // (tradewindow.cpp:469-475 @ f4bec41): move only the
                // player's gold, then shift the pool by the balance.
                String poolKey = barterCreature.id == null ? ""
                    : barterCreature.id.toLowerCase(java.util.Locale.ROOT);
                io.github.jvmmw.esm.CreatureMerchantRules.PoolState pool = creatureGoldPools
                    .getOrDefault(poolKey,
                        io.github.jvmmw.esm.CreatureMerchantRules.PoolState.fresh());
                if (pool.canAffordBalance(settled)) {
                    if (settled > 0) {
                        playerStore.add(ContainerStore.GOLD_ID, settled, maxCharge);
                    } else if (settled < 0) {
                        playerStore.remove(ContainerStore.GOLD_ID, -settled);
                    }
                    creatureGoldPools.put(poolKey, pool.afterBalance(settled));
                }
            } else if (settled > 0) {
                MerchantStoreRules.transferGoldToPlayer(barterMerchantStore, playerStore,
                    settled, maxCharge);
            } else if (settled < 0) {
                MerchantStoreRules.transferGoldToMerchant(playerStore, barterMerchantStore,
                    -settled, maxCharge);
            }
        }
        pruneWorn();
        buyPile.clear();
        sellPile.clear();
        barterStatus = "";
        dialogue.onTradeComplete();
        if ("barter".equals(uiStack.currentName())) {
            uiStack.pop();
        }
    }

    /** Open the journal (J). Entries are pushed in on open only. */
    private void openJournalPane() {
        if (journal == null || uiStack == null) {
            return;
        }
        presentJournal(journalEntries);
        uiStack.push(journal);
        journal.onResize(stage.getWidth(), stage.getHeight());
    }

    /**
     * Build the journal model/books over the given entries and open
     * them in the journal window. guiFontSize is snapshotted at
     * construction, as upstream (journalbooks.cpp:158-163).
     */
    private void presentJournal(List<JournalEntry> entries) {
        JournalModel model = journalModelOf(entries);
        JournalBooks books = new JournalBooks(model,
            dataEncoding == TextEncoding.WINDOWS_1251,
            settingsStore.guiFontSize(), fontMeasurer, fontMeasurer,
            fontRegistry.defaultFontName(), journalLinkColours(),
            month -> JOURNAL_MONTHS[Math.floorMod(month, JOURNAL_MONTHS.length)], "Day");
        journal.open(books, model, entries.isEmpty());
    }

    // Tribunal GMST defaults (GMST store deferred); companionwindow.cpp:198-200 @ f4bec41.
    private static final String COMPANION_WARNING_MESSAGE =
        "Your mercenary is poorer now than when he contracted with you.  "
            + "Your mercenary will quit if you do not give him gold or goods to bring his Profit to a positive value.";
    private static final String COMPANION_WARNING_BUTTON_ONE = "Let the mercenary quit.";
    private static final String COMPANION_WARNING_BUTTON_TWO = "Return to Companion Share display.";

    // Vanilla GMST month names (sMonth_1..12); a modded ESM value
    // would need the GMST store threaded here (deferred).
    private static final String[] JOURNAL_MONTHS = {
        "Morning Star", "Sun's Dawn", "First Seed", "Rain's Hand",
        "Second Seed", "Mid Year", "Sun's Height", "Last Seed",
        "Hearthfire", "Frostfall", "Sun's Dusk", "Evening Star"
    };

    /** Journal model over the app's entries; quests group by quest id. */
    private JournalModel journalModelOf(List<JournalEntry> entries) {
        List<JournalModel.StampedEntry> stamped = new ArrayList<>();
        Map<String, Set<String>> infoIdsByQuest = new LinkedHashMap<>();
        for (JournalEntry entry : entries) {
            stamped.add(new JournalModel.StampedEntry(entry.questId, entry.infoId,
                entry.day, entry.month, entry.dayOfMonth, entry.text));
            Set<String> infoIds = infoIdsByQuest.computeIfAbsent(entry.questId, k -> new HashSet<>());
            if (entry.infoId != null && !entry.infoId.isEmpty()) {
                infoIds.add(entry.infoId);
            }
        }
        List<JournalModel.QuestInfo> quests = new ArrayList<>();
        for (Map.Entry<String, Set<String>> quest : infoIdsByQuest.entrySet()) {
            quests.add(new JournalModel.QuestInfo(quest.getKey(), quest.getKey(), false, quest.getValue()));
        }
        // Topics pane (journalwindow.cpp:11-16 @ f4bec41): distinct
        // learned topics plus every recorded response entry.
        List<JournalModel.TopicInfo> topics = new ArrayList<>();
        List<JournalModel.TopicEntryRecord> topicEntries = new ArrayList<>();
        Set<String> seenTopics = new HashSet<>();
        for (JournalEntry entry : topicJournalEntries) {
            String key = entry.questId.toLowerCase(Locale.ROOT);
            if (seenTopics.add(key)) {
                String display = entry.questId;
                if (loadedCell != null) {
                    EsmDial dial = loadedCell.dials.get(key);
                    if (dial != null && dial.id != null && !dial.id.isEmpty()) {
                        display = dial.id;
                    }
                }
                topics.add(new JournalModel.TopicInfo(display, display));
            }
            topicEntries.add(new JournalModel.TopicEntryRecord(
                entry.questId, entry.actorName, entry.text));
        }
        JournalModel.KeywordProvider keywordProvider =
            translationStorage == null ? name -> name : translationStorage::topicKeyword;
        java.util.function.Function<String, String> standardForm =
            translationStorage == null ? form -> form : translationStorage.topicStandardForm();
        return new JournalModel(stamped, quests, topics, topicEntries, keywordProvider, standardForm);
    }

    /** TextColours journal colours (DEFAULT fallback until skin tags resolve). */
    private JournalBooks.LinkColours journalLinkColours() {
        TextColours colours = TextColours.loadColours(null);
        return new JournalBooks.LinkColours(
            textColour(colours.journalLink), textColour(colours.journalLinkOver),
            textColour(colours.journalLinkPressed), textColour(colours.journalTopic),
            textColour(colours.journalTopicOver), textColour(colours.journalTopicPressed));
    }

    private static BookTypeset.Colour textColour(TextColours.Colour colour) {
        return new BookTypeset.Colour(colour.red(), colour.green(), colour.blue());
    }

    /** Record one journal stage advance (result-script Journal writes). */
    private void recordJournalStage(String questId, int stage) {
        String key = questId.toLowerCase(java.util.Locale.ROOT);
        int current = journalStages.getOrDefault(key, 0);
        String text = "";
        String display = questId;
        if (loadedCell != null) {
            EsmDial dial = loadedCell.dials.get(key);
            if (dial != null) {
                display = dial.id;
                for (EsmDialInfo info : dial.infos) {
                    if (info.disposition == stage) {
                        text = info.response == null ? "" : info.response;
                        break;
                    }
                }
            }
        }
        // Journal::addEntry (journalimp.cpp:81-116 @ f4bec41): an
        // already-heard (quest, stage) only advances the index; a new
        // lower stage still records, and empty text is not shown.
        for (JournalEntry entry : journalEntries) {
            if (entry.questId.equalsIgnoreCase(display) && entry.stage == stage) {
                if (current < stage) {
                    journalStages.put(key, stage);
                }
                return;
            }
        }
        if (current < stage) {
            journalStages.put(key, stage);
        }
        if (!text.isEmpty()) {
            journalEntries.add(new JournalEntry(display, stage, text));
        }
    }

    /** Result-script side effects for the dialogue manager. */
    private final DialogueManager.ScriptEffects dialogueEffects = new DialogueManager.ScriptEffects() {
        @Override
        public void setJournalStage(String questId, int stage) {
            recordJournalStage(questId, stage);
        }

        @Override
        public void addItem(String itemId, int count) {
            addPlayerUnits(itemId, count);
        }

        @Override
        public void removeItem(String itemId, int count) {
            playerStore.remove(itemId, count);
            pruneWorn();
        }

        @Override
        public void setGlobal(String name, float value) {
            String key = name.toLowerCase(java.util.Locale.ROOT);
            if (io.github.jvmmw.world.CalendarGlobals.isCalendarKey(key)) {
                calendar.updateGlobalFloat(key, value);
            }
            if (mwGlobals != null) {
                mwGlobals.loadValues(java.util.Map.of(key, value), null);
            }
            scriptGlobals.put(key, value);
        }

        @Override
        public boolean isGlobal(String name) {
            String key = name.toLowerCase(java.util.Locale.ROOT);
            return scriptGlobals.containsKey(key)
                || (loadedCell != null && loadedCell.globals.containsKey(key));
        }
    };

    private boolean hasJournalRecord(List<JournalEntry> records, String topicId, String infoId) {
        for (JournalEntry entry : records) {
            if (entry.questId.equalsIgnoreCase(topicId)
                && entry.infoId != null && entry.infoId.equalsIgnoreCase(infoId)) {
                return true;
            }
        }
        return false;
    }

    /** Topic-response journal surface for the dialogue manager. */
    private final DialogueManager.JournalSink dialogueJournal = new DialogueManager.JournalSink() {
        @Override
        public boolean hasJournalEntry(String topicId, String infoId) {
            return hasJournalRecord(topicJournalEntries, topicId, infoId)
                || hasJournalRecord(journalEntries, topicId, infoId);
        }

        @Override
        public void addTopic(String topicId, String infoId) {
            addTopic(topicId, infoId, null);
        }

        @Override
        public void addTopic(String topicId, String infoId, String actorName) {
            // Journal::addTopic (journalimp.cpp:170-176 @ f4bec41):
            // record the response text and speaking actor so the
            // journal topics book can replay it. The actor name is
            // the threaded attribution when supplied
            // (journalimp.cpp:125-132 @ f4bec41); otherwise it falls
            // back to the talk target.
            String text = "";
            if (loadedCell != null) {
                EsmDial dial = loadedCell.dials.get(topicId.toLowerCase(Locale.ROOT));
                if (dial != null) {
                    for (EsmDialInfo info : dial.infos) {
                        if (infoId != null && infoId.equalsIgnoreCase(info.id)) {
                            text = info.response == null ? "" : info.response;
                            break;
                        }
                    }
                }
            }
            String source = actorName != null && !actorName.isEmpty() ? actorName
                : talkNpc == null ? ""
                : talkNpc.name == null || talkNpc.name.isEmpty() ? talkNpc.id : talkNpc.name;
            // Topic::addEntry (topic.cpp:42-54 @ f4bec41): bail out
            // when this info was already heard for the topic.
            for (JournalEntry heard : topicJournalEntries) {
                if (heard.questId.equalsIgnoreCase(topicId)
                        && heard.infoId.equalsIgnoreCase(infoId == null ? "" : infoId)) {
                    return;
                }
            }
            topicJournalEntries.add(new JournalEntry(topicId, 0, text, infoId, 0, 0, 0, source));
        }

        @Override
        public void removeLastAddedTopicResponse(String topicId, String actorName) {
            for (int i = topicJournalEntries.size() - 1; i >= 0; i--) {
                JournalEntry entry = topicJournalEntries.get(i);
                if (entry.questId.equalsIgnoreCase(topicId)
                        && entry.actorName.equals(actorName == null ? "" : actorName)) {
                    topicJournalEntries.remove(i);
                    return;
                }
            }
        }
    };

    /** Persuasion rolls over live player/NPC state for the dialogue manager. */
    /** Last say() voice start per actor id (sayActive window, dialoguemanagerimp.cpp:625-664). */
    private final Map<String, Long> lastSayMs = new HashMap<>();

    /** say() outputs: subtitle message line plus the voice one-shot. */
    private final DialogueManager.SayEffects dialogueSayEffects = new DialogueManager.SayEffects() {
        @Override
        public boolean subtitlesEnabled() {
            // Vanilla Morrowind shows say lines; no settings surface yet.
            return true;
        }

        @Override
        public void messageBox(String text) {
            queueMessage(text);
        }

        @Override
        public void saySound(String actorId, String soundPath) {
            lastSayMs.put(actorId == null ? "" : actorId.toLowerCase(java.util.Locale.ROOT),
                System.currentTimeMillis());
            playVoice(actorId, soundPath, false, false);
        }
    };

    private final DialogueManager.PersuasionStats dialoguePersuasion = new DialogueManager.PersuasionStats() {
        @Override
        public PersuasionRules.Result persuade(PersuasionRules.Type type, int roll) {
            EsmNpc npc = talkNpc;
            return PersuasionRules.getPersuasionDispositionChange(persuasionGmsts(), type,
                npcPersonalityOf(npc), npcLuckOf(npc), Math.max(0, npc == null ? 0 : npc.reputation),
                npcFatigueTermOf(npc), npc == null ? 0 : npc.level,
                npcSpeechcraftOf(npc), npcMercantileOf(npc), npc == null ? -1 : npc.aiFlee, npc == null ? -1 : npc.aiFight,
                playerStats.personality(), playerStats.luck(), playerStats.getReputation(),
                barterPlayerFatigueTerm(), playerStats.level(),
                playerStats.skill(PlayerStats.SKILL_SPEECHCRAFT), playerStats.mercantile(),
                dialogueManager == null ? dispositionBase(npc) : dialogueManager.getCurrentDisposition(),
                roll);
        }

        @Override
        public void setAiSettings(int flee, int fight) {
            if (talkNpc != null) {
                talkNpc.aiFlee = flee;
                talkNpc.aiFight = fight;
            }
        }

        @Override
        public void skillUsageSucceeded(boolean success) {
            playerSkillUsed(PlayerStats.SKILL_SPEECHCRAFT,
                success ? SkillRules.USE_SPEECHCRAFT_SUCCESS : SkillRules.USE_SPEECHCRAFT_FAIL, 1f);
        }

        @Override
        public void transferGold(int gold) {
            playerStore.remove("gold_001", gold);
            // dialoguemanagerimp.cpp:562-563 @ f4bec41: the bribe lands
            // in the NPC container. Records without an NPDT gold pool
            // (-1) have no pool to credit here.
            if (talkNpc != null && talkNpc.gold >= 0) {
                talkNpc.gold += gold;
            }
        }

        @Override
        public int playerGold() {
            return playerGoldNow();
        }
    };

    private static int npcPersonalityOf(EsmNpc npc) {
        return npc != null && npc.personality >= 0 ? npc.personality : 40;
    }

    private static int npcLuckOf(EsmNpc npc) {
        return npc != null && npc.luck >= 0 ? npc.luck : 40;
    }

    private static int npcMercantileOf(EsmNpc npc) {
        return npc != null && npc.mercantile >= 0 ? npc.mercantile : 25;
    }

    private static int npcSpeechcraftOf(EsmNpc npc) {
        return npc != null && !npc.autocalc && npc.skills.length > PlayerStats.SKILL_SPEECHCRAFT
            ? npc.skills[PlayerStats.SKILL_SPEECHCRAFT] : 25;
    }

    /**
     * Lua host lifecycle (luamanagerimp.cpp @ f4bec41): binding packages
     * register once; global scripts load by VFS path (default set is
     * only the conditional worldeventhandlers opt-in). Any failure logs
     * and disables Lua rather than breaking startup.
     */
    private boolean contentEsmTried;

    /** Lua/MWScript init deferred until the background content parse lands. */
    private boolean contentInitDone;

    /** Render-thread finish for the deferred content init (see create()). */
    private void finishContentInit() {
        contentInitDone = true;
        ensureContentEsm();
        if (DebugVars.lua) {
            initLuaHost();
        } else {
            Gdx.app.log("JVM-MW", "Lua disabled by jvmmw.debug.lua=0");
        }
        if (mwHost == null) {
            initMwScriptHost();
        }
    }

    /** Content ESM load shared by Lua init and MWScript init (Batch AO
     *  decouple): MWScript runs with Lua off (scriptmanagerimp.cpp:87-127
     *  @ f4bec41 never touches Lua states). Runs at most once. */
    private void ensureContentEsm() {
        if (contentEsmTried) {
            return;
        }
        contentEsmTried = true;
        luaEsm = null;
        try {
            luaEsm = mergedContent();
            if (luaEsm == null) {
                throw new IllegalStateException("content load failed: " + contentLoadError);
            }
            // Merged parse already applied GMST puts/DELE erases in load
            // order (EsmFile.readGmst); the historical re-walk re-read
            // every plugin file for identical values (~1.7s freeze on a
            // full mod load), so it is skipped at boot and rebuild alike.
            Gdx.app.log("JVM-MW", "GMSTs from merged content: " + luaEsm.gmsts.size()
                + " settings from " + orderedContentNames.size() + " content files");
            // Gameplay GMST lookup must not depend on Lua init finishing below.
            gmstLookup = new io.github.jvmmw.luasvc.GmstLookup(() -> luaEsm);
        } catch (Throwable esmFailure) {
            Gdx.app.error("JVM-MW", "Lua ESM records unavailable; lookups degrade to cell-local data", esmFailure);
        }
    }

    private void initLuaHost() {
        try {
            // Service adapters (luasvc): real cell/magic record data behind
            // the frozen binding seams. ESM records load once here; on
            // failure they degrade to cell-local data instead of disabling Lua.
            // UiBindings seam is settings-backed (buildUi runs before this init).
            io.github.jvmmw.luasvc.LuaHandleRegistry handles =
                new io.github.jvmmw.luasvc.LuaHandleRegistry();
            luaHandles = handles;
            ensureContentEsm();
            // Calendar boot setup (datetimemanager.cpp:53-64 read order);
            // boot-only: never re-setup on cell load or travel.
            io.github.jvmmw.world.CalendarGlobals.setupFrom(calendar, scriptGlobals,
                luaEsm == null ? java.util.Map.of() : luaEsm.globals);
            io.github.jvmmw.world.CalendarGlobals.writeToMap(calendar, scriptGlobals);
            Gdx.app.log("JVM-MW", "calendar hour=" + calendar.getGameHour()
                + " timescale=" + calendar.getGameTimeScale());
            java.util.function.Supplier<EsmFile.LoadedCell> cellNow = () -> loadedCell;
            luaContext = new io.github.jvmmw.lua.LuaRuntimeContext();
            luaScriptSource = path -> {
                try {
                    if (TestData.vfsExists(path)) {
                        return new String(TestData.readBytes(path), java.nio.charset.StandardCharsets.UTF_8);
                    }
                } catch (Exception ignored) {
                    // fall through to bundled scripts
                }
                try (java.io.InputStream in = JvmMwApp.class.getResourceAsStream("/lua-builtin/" + path)) {
                    return in == null ? null
                        : new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
                } catch (Exception ignored) {
                    return null;
                }
            };
            io.github.jvmmw.luasvc.LuaLiveAdapters.Hooks luaHooks =
                new io.github.jvmmw.luasvc.LuaLiveAdapters.Hooks() {
                    // types/npc.cpp:242-262 @ f4bec41.
                    @Override
                    public boolean npcIsWerewolf(long handle) {
                        if (luaHandles != null && luaHandles.isPlayerHandle(handle)) {
                            return playerStats.isWerewolf();
                        }
                        io.github.jvmmw.esm.CellRef ref = luaHandles == null ? null
                            : luaHandles.refOf(handle);
                        return ref != null && cellBuilder != null
                            && cellBuilder.actorWerewolf(ref.refId);
                    }

                    @Override
                    public void npcSetWerewolf(long handle, boolean werewolf) {
                        if (luaHandles != null && luaHandles.isPlayerHandle(handle)) {
                            setPlayerWerewolf(werewolf);
                            return;
                        }
                        io.github.jvmmw.esm.CellRef ref = luaHandles == null ? null
                            : luaHandles.refOf(handle);
                        if (ref != null && cellBuilder != null) {
                            cellBuilder.setActorWerewolf(ref.refId, werewolf);
                        }
                    }

                    @Override
                    public void teleportObject(io.github.jvmmw.esm.CellRef ref, Object cellOrName,
                            double[] pos, Object rotation, boolean onGround) {
                        if (ref == null) {
                            // Player teleport (current cell only; cross-cell teleports load cells).
                            if (pos != null && pos.length >= 3) {
                                eye.set((float) pos[0], (float) pos[2] + EYE_HEIGHT, (float) -pos[1]);
                            }
                            if (rotation instanceof java.util.List<?> rot && rot.size() >= 3) {
                                pitch = (float) Math.toDegrees(
                                    io.github.jvmmw.luasvc.LuaLiveAdapters.num(rot.get(0)));
                                yaw = (float) Math.toDegrees(
                                    io.github.jvmmw.luasvc.LuaLiveAdapters.num(rot.get(2)));
                            }
                            return;
                        }
                        io.github.jvmmw.luasvc.LuaLiveAdapters.applyRefPose(ref, pos, rotation);
                    }

                    @Override
                    public void activateBy(long handle, long actorHandle) {
                        runLuaStandardActivation(handle);
                    }

                    @Override
                    public void runStandardActivation(long objectHandle, long actorHandle) {
                        runLuaStandardActivation(objectHandle);
                    }

                    @Override
                    public void runStandardUse(long objectHandle, long actorHandle, boolean force) {
                        runLuaStandardActivation(objectHandle);
                    }

                    @Override
                    public void playSoundById(String soundId, float volume, float pitch) {
                        if (audio == null || loadedCell == null || soundId == null) {
                            return;
                        }
                        io.github.jvmmw.esm.EsmSound sound = loadedCell.sounds.get(
                            soundId.toLowerCase(java.util.Locale.ROOT));
                        if (sound != null) {
                            audio.playOneShot(
                                io.github.jvmmw.mwscript.SoundExtensions.correctSoundPath(sound.sound),
                                volume, 0f, pitch);
                        }
                    }

                    @Override
                    public void playSoundFile(String path, float volume, float pitch) {
                        if (audio != null) {
                            audio.playOneShot(path, volume, 0f, pitch);
                        }
                    }

                    @Override
                    public void streamMusic(String path) {
                        if (audio != null) {
                            audio.streamMusic(path);
                        }
                    }

                    @Override
                    public boolean musicPlaying() {
                        return audio != null && audio.isMusicPlaying();
                    }

                    @Override
                    public void stopMusic() {
                        if (audio != null) {
                            audio.stopMusic();
                        }
                    }

                    @Override
                    public void toggleGodMode() { luaGodMode = !luaGodMode; }

                    @Override
                    public boolean godMode() { return luaGodMode; }

                    @Override
                    public void toggleAi() { luaAiEnabled = !luaAiEnabled; }

                    @Override
                    public boolean aiEnabled() { return luaAiEnabled; }

                    @Override
                    public void toggleCollision() { luaCollisionEnabled = !luaCollisionEnabled; }

                    @Override
                    public boolean collisionEnabled() { return luaCollisionEnabled; }

                    @Override
                    public void toggleMwScript() { luaMwScriptEnabled = !luaMwScriptEnabled; }

                    @Override
                    public boolean mwScriptEnabled() { return luaMwScriptEnabled; }

                    @Override
                    public void reloadLua() { reloadLuaScripts(); }

                    @Override
                    public void applyCamera(io.github.jvmmw.luasvc.LuaLiveAdapters.CameraState state) {
                        applyLuaCamera(state);
                    }

                    @Override
                    public double[] playerPositionTes() {
                        return new double[]{eye.x, -eye.z, eye.y - EYE_HEIGHT};
                    }

                    @Override
                    public void quit() {
                        if (Gdx.app != null) {
                            Gdx.app.exit();
                        }
                    }
                };
            luaServices = new io.github.jvmmw.luasvc.LuaLiveAdapters.Services() {
                @Override public io.github.jvmmw.luasvc.LuaHandleRegistry handles() { return handles; }
                @Override public java.util.function.Supplier<EsmFile.LoadedCell> cellNow() { return cellNow; }
                @Override public java.util.function.Supplier<EsmFile> esm() { return () -> luaEsm; }
                @Override public java.util.function.Supplier<io.github.jvmmw.render.CellSceneBuilder> builder() {
                    return () -> cellBuilder;
                }
                @Override public io.github.jvmmw.lua.LuaGameHost luaHost() { return luaHost; }
                @Override public io.github.jvmmw.lua.LuaRuntimeContext context() { return luaContext; }
                @Override public io.github.jvmmw.lua.LuaScriptsConfig config() { return luaConfig; }
                @Override public io.github.jvmmw.lua.LuaScriptSource scriptSource() { return luaScriptSource; }
                @Override public io.github.jvmmw.luasvc.LuaLiveAdapters.Hooks hooks() { return luaHooks; }
            };
            io.github.jvmmw.lua.CoreBindings.CoreSeam luaCoreBase =
                io.github.jvmmw.luasvc.LuaServiceAdapters.coreSeam(settingsStore,
                    null, () -> timePlayedSeconds, t -> timePlayedSeconds = t, null,
                    this::isLoading,
                    () -> Gdx.graphics.getDeltaTime(), new io.github.jvmmw.luasvc.GmstLookup(() -> luaEsm));
            io.github.jvmmw.lua.CoreBindings luaCore = new io.github.jvmmw.lua.CoreBindings(
                new io.github.jvmmw.lua.CoreBindings.CoreSeam() {
                    @Override public int gameDifficulty() { return difficultySetting(); }
                    @Override public double simulationTime() { return luaCoreBase.simulationTime(); }
                    @Override public void setSimulationTime(double s) {
                        luaCoreBase.setSimulationTime(s);
                    }
                    @Override public double simulationTimeScale() { return luaCoreBase.simulationTimeScale(); }
                    @Override public double gameTime() { return luaCoreBase.gameTime(); }
                    @Override public double gameTimeScale() { return calendar.getGameTimeScale(); }
                    @Override public boolean worldPaused() {
                        return luaCoreBase.worldPaused() || calendar.isPaused();
                    }
                    @Override public double realFrameDuration() { return luaCoreBase.realFrameDuration(); }
                    @Override public Object gmst(String setting) { return luaCoreBase.gmst(setting); }
                    @Override public java.util.List<String> contentFiles() { return luaContentFiles(); }
                    @Override public void quit() { luaHooks.quit(); }
                    @Override public void sendGlobalEvent(String eventName, Object eventData) {
                        if (luaHost != null) {
                            luaHost.sendGlobalEvent(eventName, eventData);
                        }
                    }
                    @Override public boolean gameLoaded() { return !chargenActive && loadedCell != null; }
                    @Override public boolean loadContext() {
                        return luaContext != null
                            && luaContext.kind() == io.github.jvmmw.lua.LuaRuntimeContext.Kind.LOAD;
                    }
                    @Override public boolean menuContext() {
                        return luaContext != null
                            && luaContext.kind() == io.github.jvmmw.lua.LuaRuntimeContext.Kind.MENU;
                    }
                    @Override public boolean globalContext() {
                        return luaContext != null
                            && luaContext.kind() == io.github.jvmmw.lua.LuaRuntimeContext.Kind.GLOBAL;
                    }
                    @Override public java.util.function.Consumer<io.github.sosgames.engine.lua.LuaBindings>
                            magicInstaller() {
                        return io.github.jvmmw.luasvc.LuaLiveAdapters.coreMagicInstaller(luaServices);
                    }
                    @Override public java.util.function.Consumer<io.github.sosgames.engine.lua.LuaBindings>
                            landInstaller() {
                        return io.github.jvmmw.luasvc.LuaLiveAdapters.landInstaller(luaServices);
                    }
                    @Override public java.util.function.Consumer<io.github.sosgames.engine.lua.LuaBindings>
                            weatherInstaller() {
                        return io.github.jvmmw.luasvc.LuaLiveAdapters.weatherInstaller(
                            luaServices, renderer == null ? null : renderer.cycle);
                    }
                    @Override public java.util.function.Consumer<io.github.sosgames.engine.lua.LuaBindings>
                            factionsInstaller() {
                        return io.github.jvmmw.luasvc.LuaLiveAdapters.factionsInstaller(luaServices);
                    }
                    @Override public java.util.function.Consumer<io.github.sosgames.engine.lua.LuaBindings>
                            regionsInstaller() {
                        return io.github.jvmmw.luasvc.LuaLiveAdapters.regionsInstaller(luaServices);
                    }
                    @Override public java.util.function.Consumer<io.github.sosgames.engine.lua.LuaBindings>
                            dialogueInstaller() {
                        return io.github.jvmmw.luasvc.LuaLiveAdapters.dialogueInstaller(luaServices);
                    }
                    @Override public java.util.function.Consumer<io.github.sosgames.engine.lua.LuaBindings>
                            soundInstaller() {
                        return io.github.jvmmw.luasvc.LuaLiveAdapters.soundInstaller(luaServices);
                    }
                });
            io.github.jvmmw.lua.ObjectBindings.Callbacks luaObjectCallbacks =
                io.github.jvmmw.luasvc.LuaLiveAdapters.objectCallbacks(luaServices);
            luaHost = new io.github.jvmmw.lua.LuaGameHost(luaContext, java.util.List.of(
                luaCore,
                new io.github.jvmmw.lua.SettingsBindings(
                    io.github.jvmmw.luasvc.LuaSectionStores.globalStore(),
                    io.github.jvmmw.luasvc.LuaSectionStores.playerStore(),
                    io.github.jvmmw.lua.SettingsBindings.Mode.PLAYER),
                io.github.jvmmw.lua.UiBindings.withSettingsStore(settingsStore,
                    new io.github.jvmmw.lua.UiBindings.UiSeam() {
                        @Override
                        public boolean hudVisible() {
                            return io.github.jvmmw.debug.DebugVars.hud;
                        }

                        @Override
                        public void setHudVisible(boolean visible) {
                            io.github.jvmmw.debug.DebugVars.hud = visible;
                        }

                        @Override
                        public void showMessage(String message,
                                io.github.jvmmw.lua.UiBindings.ShowMode mode) {
                            if (mode != io.github.jvmmw.lua.UiBindings.ShowMode.NEVER
                                    && messageQueue != null && message != null && !message.isEmpty()) {
                                messageQueue.createMessageBox(message);
                            }
                        }

                        @Override
                        public int screenWidth() {
                            return Gdx.graphics == null ? 0 : Gdx.graphics.getWidth();
                        }

                        @Override
                        public int screenHeight() {
                            return Gdx.graphics == null ? 0 : Gdx.graphics.getHeight();
                        }

                        @Override
                        public void registerSettingsPage(java.util.Map<String, Object> options) {
                            if (options != null) {
                                luaSettingsPages.add(options);
                            }
                        }
                    }),
                new io.github.jvmmw.lua.UtilBindings(),
                new io.github.jvmmw.lua.ObjectBindings(luaObjectCallbacks),
                new io.github.jvmmw.lua.PlayerBindings(
                    new io.github.jvmmw.lua.PlayerBindings.Callbacks() {
                        // player.cpp:425-470 @ f4bec41. The player
                        // userdata handle is not in the ref/cell
                        // registry, so unregistered handles read as
                        // the player (documented proxy).
                        @Override
                        public boolean isPlayer(long handle) {
                            return luaHandles == null
                                || (!luaHandles.isRefHandle(handle)
                                    && !luaHandles.isCellHandle(handle));
                        }

                        @Override
                        public int crimeLevel(long handle) {
                            return playerStats.getBounty();
                        }

                        @Override
                        public void setCrimeLevel(long handle, int amount) {
                            playerStats.setBounty(amount);
                            if (amount == 0) {
                                playerStats.recordCrimeId();
                            }
                        }

                        @Override
                        public void recordCrimeId(long handle) {
                            playerStats.recordCrimeId();
                        }

                        @Override
                        public boolean isNpc(long handle) {
                            io.github.jvmmw.esm.CellRef ref =
                                luaHandles == null ? null : luaHandles.refOf(handle);
                            return ref != null && crimeNpcRecord(ref.refId) != null;
                        }

                        @Override
                        public boolean factionExists(String factionId) {
                            return factionRecord(factionId) != null;
                        }

                        @Override
                        public boolean commitCrime(long handle, Long victimHandle,
                                                   int type, String faction, int arg,
                                                   boolean victimAware) {
                            EsmNpc victim = null;
                            if (victimHandle != null && luaHandles != null) {
                                io.github.jvmmw.esm.CellRef ref =
                                    luaHandles.refOf(victimHandle);
                                if (ref != null) {
                                    victim = crimeNpcRecord(ref.refId);
                                }
                            }
                            return JvmMwApp.this.commitCrime(
                                type, victim, faction, arg, victimAware);
                        }

                        // Container gates (player.cpp:294,388-392 @ f4bec41) from the host context.
                        @Override
                        public boolean isGlobalOrSelf(long handle) {
                            return io.github.jvmmw.luasvc.LuaLiveAdapters.playerIsGlobalOrSelf(
                                luaContext, handle);
                        }

                        @Override
                        public boolean isGlobal(long handle) {
                            return io.github.jvmmw.luasvc.LuaLiveAdapters.playerIsGlobal(
                                luaContext, handle);
                        }

                        @Override
                        public boolean isLocalNonSelf(long handle) {
                            return io.github.jvmmw.luasvc.LuaLiveAdapters.playerIsLocalNonSelf(
                                luaContext, handle);
                        }

                        @Override
                        public java.util.List<java.util.Map<String, Object>> journalTopics(long handle) {
                            java.util.List<java.util.Map<String, Object>> out = new java.util.ArrayList<>();
                            for (io.github.jvmmw.esm.JournalEntry entry : topicJournalEntries) {
                                java.util.Map<String, Object> map = new java.util.LinkedHashMap<>();
                                map.put("id", entry.questId);
                                map.put("text", entry.text);
                                map.put("month", (long) entry.month);
                                map.put("day", (long) entry.day);
                                map.put("year", (long) (entry.day / 360));
                                out.add(map);
                            }
                            return out;
                        }

                        @Override
                        public java.util.List<java.util.Map<String, Object>> journalEntries(long handle) {
                            java.util.List<java.util.Map<String, Object>> out = new java.util.ArrayList<>();
                            for (io.github.jvmmw.esm.JournalEntry entry : journalEntries) {
                                out.add(journalEntryMap(entry));
                            }
                            return out;
                        }

                        @Override
                        public java.util.Map<String, Object> journalTopic(long handle, String topicId) {
                            for (io.github.jvmmw.esm.JournalEntry entry : topicJournalEntries) {
                                if (entry.questId.equalsIgnoreCase(topicId)) {
                                    return journalEntryMap(entry);
                                }
                            }
                            return null;
                        }

                        @Override
                        public java.util.List<java.util.Map<String, Object>> journalTopicEntries(
                                long handle, String topicId) {
                            java.util.List<java.util.Map<String, Object>> out = new java.util.ArrayList<>();
                            for (io.github.jvmmw.esm.JournalEntry entry : topicJournalEntries) {
                                if (entry.questId.equalsIgnoreCase(topicId)) {
                                    out.add(journalEntryMap(entry));
                                }
                            }
                            return out;
                        }

                        @Override
                        public java.util.List<java.util.Map<String, Object>> quests(long handle) {
                            java.util.List<java.util.Map<String, Object>> out = new java.util.ArrayList<>();
                            for (java.util.Map.Entry<String, Integer> entry : journalStages.entrySet()) {
                                java.util.Map<String, Object> map = new java.util.LinkedHashMap<>();
                                map.put("id", entry.getKey());
                                map.put("stage", (long) entry.getValue());
                                out.add(map);
                            }
                            return out;
                        }

                        @Override
                        public int questStage(long handle, String questId) {
                            return journalStages.getOrDefault(
                                questId.toLowerCase(java.util.Locale.ROOT), 0);
                        }

                        @Override
                        public void setQuestStage(long handle, String questId, int stage) {
                            recordJournalStage(questId, stage);
                        }

                        @Override
                        public void setQuestFinished(long handle, String questId, boolean finished) {
                            if (finished) {
                                recordJournalStage(questId, questStage(handle, questId));
                            }
                        }

                        @Override
                        public void addJournalEntry(long handle, String questId, int stage, Long actor) {
                            recordJournalStage(questId, stage);
                        }

                        @Override
                        public void addTopic(long handle, String topicId) {
                            dialogueJournal.addTopic(topicId, "");
                        }

                        @Override
                        public void sendMenuEvent(long handle, String eventName, Object eventData) {
                            if (luaHost != null) {
                                luaHost.sendMenuEvent(eventName, eventData);
                            }
                        }

                        @Override
                        public boolean getControlSwitch(long handle, String key) {
                            return io.github.jvmmw.luasvc.LuaLiveAdapters.ControlSwitches.shared().get(key);
                        }

                        @Override
                        public void setControlSwitch(long handle, String key, boolean value) {
                            io.github.jvmmw.luasvc.LuaLiveAdapters.ControlSwitches.shared().set(key, value);
                        }

                        @Override
                        public boolean isTeleportingEnabled(long handle) {
                            return luaTeleportingEnabled;
                        }

                        @Override
                        public void setTeleportingEnabled(long handle, boolean enabled) {
                            luaTeleportingEnabled = enabled;
                        }

                        @Override
                        public double charGenState() {
                            return chargenActive ? 0 : -1;
                        }

                        @Override
                        public java.util.List<java.util.Map<String, Object>> birthSigns() {
                            return new java.util.ArrayList<>(
                                io.github.jvmmw.luasvc.LuaLiveAdapters.typesCallbacks(luaServices)
                                    .birthSigns().values());
                        }

                        @Override
                        public String birthSign(long handle) {
                            return playerIdentity == null || playerIdentity.birthsignId == null
                                ? "" : playerIdentity.birthsignId;
                        }

                        @Override
                        public boolean birthSignExists(String id) {
                            return luaEsm != null && id != null
                                && luaEsm.birthSigns.containsKey(id.toLowerCase(java.util.Locale.ROOT));
                        }

                        @Override
                        public void setBirthSign(long handle, String id) {
                            if (playerIdentity != null) {
                                playerIdentity.birthsignId = id;
                            }
                        }
                    }),
                new io.github.jvmmw.lua.CellBindings(
                    io.github.jvmmw.luasvc.LuaServiceAdapters.cellCallbacks(cellNow, handles, luaEsm)),
                new io.github.jvmmw.lua.WorldBindings(
                    io.github.jvmmw.luasvc.LuaLiveAdapters.worldCallbacks(
                        luaServices, renderer == null ? null : renderer.cycle, calendar, scriptGlobals)),
                new io.github.jvmmw.lua.AnimationBindings(
                    io.github.jvmmw.luasvc.LuaLiveAdapters.animationCallbacks(luaServices)),
                new io.github.jvmmw.lua.MagicBindings(
                    io.github.jvmmw.luasvc.LuaServiceAdapters.magicCallbacks(luaEsm, handleObj -> {
                        if (!(handleObj instanceof Number number)) {
                            return null;
                        }
                        long handle = number.longValue();
                        if (handles.isPlayerHandle(handle)) {
                            return knownSpells;
                        }
                        io.github.jvmmw.esm.CellRef ref = handles.refOf(handle);
                        return ref == null || cellBuilder == null
                            ? null : cellBuilder.luaActorSpells(ref);
                    })),
                new io.github.jvmmw.lua.InputBindings(
                    io.github.jvmmw.luasvc.LuaLiveAdapters.inputCallbacks(luaServices)),
                new io.github.jvmmw.lua.NearbyBindings(
                    io.github.jvmmw.luasvc.LuaLiveAdapters.nearbyCallbacks(luaServices)),
                new io.github.jvmmw.lua.TypesBindings(
                    io.github.jvmmw.luasvc.LuaLiveAdapters.typesCallbacks(luaServices)),
                new io.github.jvmmw.lua.AmbientBindings(
                    io.github.jvmmw.luasvc.LuaLiveAdapters.ambientCallbacks(luaServices)),
                new io.github.jvmmw.lua.CameraBindings(
                    io.github.jvmmw.luasvc.LuaLiveAdapters.cameraCallbacks(luaServices, luaCameraState)),
                new io.github.jvmmw.lua.ContentBindings(
                    io.github.jvmmw.luasvc.LuaLiveAdapters.contentCallbacks(luaServices, java.util.Map.of())),
                new io.github.jvmmw.lua.MarkupBindings(new io.github.jvmmw.lua.MarkupBindings.Callbacks() {
                    @Override
                    public String readFile(String path) {
                        return luaScriptSource == null ? null : luaScriptSource.read(path);
                    }
                }),
                new io.github.jvmmw.lua.DebugBindings(
                    io.github.jvmmw.luasvc.LuaLiveAdapters.debugCallbacks(luaServices)),
                new io.github.jvmmw.lua.PostprocessingBindings(),
                new io.github.jvmmw.lua.VfsBindings(new io.github.jvmmw.lua.VfsBindings.Callbacks() {
                    @Override
                    public boolean fileExists(String path) {
                        return TestData.vfsExists(path);
                    }

                    @Override
                    public String type(String path) {
                        return TestData.vfsExists(path) ? "file" : null;
                    }

                    @Override
                    public String readText(String path) {
                        try {
                            return TestData.vfsExists(path)
                                ? new String(TestData.readBytes(path),
                                    java.nio.charset.StandardCharsets.UTF_8) : null;
                        } catch (Exception e) {
                            return null;
                        }
                    }

                    @Override
                    public java.util.List<String> lines(String path) {
                        String text = readText(path);
                        return text == null ? java.util.List.of()
                            : java.util.List.of(text.split("\\R"));
                    }
                }),
                new io.github.jvmmw.lua.InterfacesBindings(),
                new io.github.jvmmw.lua.MenuBindings(),
                new io.github.jvmmw.lua.AsyncBindings()));
            luaHost.setScriptSource(luaScriptSource);
            luaHost.setSimulationTimeSetter(luaCore::setSimulationTime);
            luaHost.setSimulationTimeSupplier(luaCore::simulationTime);
            luaHost.setLastGeneratedRefGenerator(luaRefNums);
            luaHost.setGameTimeSupplier(
                () -> calendar.getDaysPassed() * 24.0 + calendar.getGameHour());
            luaHost.setSelfFactory((key, handle, isPlayer) ->
                io.github.jvmmw.luasvc.LuaLiveAdapters.selfModule(luaServices, luaObjectCallbacks,
                    isPlayer ? luaPlayerSelfCallbacks() : null, key, handle, isPlayer));
            luaHost.setPlayerKey("player");
            luaHost.setProfilerEnabled(DebugVars.luaProfile);
            luaHost.init();
            mwLuaBridgeLoader = io.github.jvmmw.mwscript.MwScriptLuaBridgeLoader.gated(
                DebugVars.lua, () -> luaHost == null ? null : luaHost.host(),
                new io.github.jvmmw.mwscript.MwScriptLuaBridgeDiscovery(
                    () -> luaConfig, luaScriptSource));
            luaConfig = discoverLuaConfigTimed();
            if (mwLuaBridgeLoader != null) {
                mwLuaBridgeLoader.loadAll(
                    new io.github.jvmmw.mwscript.MwScriptLuaBridgeDiscovery(
                        () -> luaConfig, luaScriptSource).discoveredIds());
            }
            if (luaConfig != null && !luaConfig.entries().isEmpty()) {
                int loaded = luaHost.loadConfigured(luaConfig);
                luaHost.attachPlayerScripts("player", handles.playerHandle(),
                    luaConfig.autostart(io.github.jvmmw.lua.LuaScriptsConfig.Flag.PLAYER));
                if (loadedCell != null) {
                    attachLuaLocalScripts(loadedCell);
                }
                Gdx.app.log("JVM-MW", "Lua scripts loaded=" + loaded
                    + " missing=" + luaHost.missingScripts() + " failures=" + luaHost.loadFailures());
            } else {
                luaHost.loadGlobalScripts(java.util.List.of("scripts/omw/worldeventhandlers.lua"));
            }
            io.github.jvmmw.debug.WerewolfProbe.bind(
                () -> new io.github.jvmmw.debug.WerewolfProbe.Snapshot(
                    playerStats.isWerewolf(), playerStats.getWerewolfKills()),
                this::setPlayerWerewolf);
            io.github.jvmmw.debug.VampireProbe.bind(
                () -> new io.github.jvmmw.debug.VampireProbe.Snapshot(
                    cellBuilder != null
                        && cellBuilder.playerEffectAggregate(MagicRules.EFFECT_VAMPIRISM) > 0f,
                    playerVampireClan()),
                this::setPlayerVampire);
            io.github.jvmmw.debug.LuaProbe.bind(() -> {
                io.github.sosgames.engine.lua.ScriptLoadStats loadStats = luaHost.loadStats();
                java.util.List<String> slowest = new java.util.ArrayList<>();
                long unique = 0;
                long instances = 0;
                long hits = 0;
                long misses = 0;
                if (loadStats != null) {
                    unique = loadStats.loadedUniquePaths();
                    instances = loadStats.instances();
                    hits = loadStats.cacheHits();
                    misses = loadStats.cacheMisses();
                    java.util.List<io.github.sosgames.engine.lua.ScriptLoadStats.PathStats> rows =
                            new java.util.ArrayList<>(loadStats.paths());
                    rows.sort((a, b) -> Long.compare(b.totalNs(), a.totalNs()));
                    for (int i = 0; i < Math.min(20, rows.size()); i++) {
                        io.github.sosgames.engine.lua.ScriptLoadStats.PathStats row = rows.get(i);
                        slowest.add(row.path() + " " + row.totalNs() / 1_000_000L + "ms x"
                                + row.instances() + " [read " + row.readNs() / 1_000_000L
                                + " compile " + row.compileNs() / 1_000_000L
                                + " exec " + row.execNs() / 1_000_000L
                                + " env " + row.envNs() / 1_000_000L + "]");
                    }
                }
                return new io.github.jvmmw.debug.LuaProbe.Snapshot(
                    luaHost.globalScriptCount(), luaHost.localScriptObjectCount(),
                    luaHost.localScriptCount(), luaHost.errorCount(),
                    luaHost.missingScripts(), luaHost.loadFailures(),
                    luaHost.stageSnapshot(), unique, instances, hits, misses, slowest);
            });
        } catch (Throwable t) {
            Gdx.app.error("JVM-MW", "Lua host init failed; continuing without Lua", t);
            luaHost = null;
        }
        // render.inspect / render.dumpTargets resolvers (viewer only).
        io.github.jvmmw.debug.RenderInspectProbe.bindResolvers(
            id -> cellBuilder == null ? null : cellBuilder.nodeForRefId(id),
            () -> {
                if (cellBuilder == null || isLoading()) {
                    return null;
                }
                io.github.jvmmw.render.CellSceneBuilder.EPick pick =
                    cellBuilder.scanE(eye, lookDir);
                return pick != null && pick.ref != null ? cellBuilder.nodeForRef(pick.ref) : null;
            },
            () -> {
                if (cellBuilder == null || isLoading()) {
                    return "";
                }
                io.github.jvmmw.render.CellSceneBuilder.EPick pick =
                    cellBuilder.scanE(eye, lookDir);
                return pick != null && pick.ref != null ? pick.ref.refId : "";
            });
    }

    /** Content file names for core.contentFiles (contentbindings list, lowercased). */
    /** Saved [Game] content order, empty when none saved yet. */
    private java.util.List<String> savedContentNames() {
        if (settingsStore == null) {
            return java.util.List.of();
        }
        try {
            java.util.List<String> saved = settingsStore.getStringArray("content", "Game");
            return saved == null ? java.util.List.of() : saved;
        } catch (Exception e) {
            return java.util.List.of();
        }
    }

    /**
     * Enumerate content files in the cfg data dirs plus the test
     * data root, reading each TES3 header's MAST masters
     * (loadtes3.hpp:39-51 @ f4bec41) for the load-order screen.
     * Later roots lose same-name collisions; missing roots are
     * skipped.
     */
    private java.util.List<PluginLoadOrder.Plugin> discoverContentPlugins() {
        java.util.LinkedHashSet<java.nio.file.Path> roots = new java.util.LinkedHashSet<>();
        try {
            roots.addAll(io.github.jvmmw.esm.PluginGmsts.dataDirs(io.github.jvmmw.esm.PluginGmsts.defaultCfg()));
        } catch (Exception ignored) {
        }
        try {
            roots.add(TestData.dataRoot());
        } catch (Exception ignored) {
        }
        java.util.LinkedHashMap<String, java.nio.file.Path> byName = new java.util.LinkedHashMap<>();
        java.util.HashSet<String> seenRoots = new java.util.HashSet<>();
        for (java.nio.file.Path root : roots) {
            if (root == null) {
                continue;
            }
            String key;
            try {
                key = root.toAbsolutePath().normalize().toString();
            } catch (Exception e) {
                continue;
            }
            if (!seenRoots.add(key) || !java.nio.file.Files.isDirectory(root)) {
                continue;
            }
            try (java.util.stream.Stream<java.nio.file.Path> stream = java.nio.file.Files.list(root)) {
                stream.filter(java.nio.file.Files::isRegularFile)
                    .filter(p -> PluginLoadOrder.isPluginFile(p.getFileName().toString()))
                    .sorted(java.util.Comparator.comparing(
                        p -> p.getFileName().toString().toLowerCase(java.util.Locale.ROOT)))
                    .forEach(p -> byName.putIfAbsent(
                        p.getFileName().toString().toLowerCase(java.util.Locale.ROOT), p));
            } catch (Exception ignored) {
            }
        }
        java.util.List<PluginLoadOrder.Plugin> out = new java.util.ArrayList<>();
        for (java.nio.file.Path file : byName.values()) {
            out.add(new PluginLoadOrder.Plugin(file.getFileName().toString(), readHeaderMasters(file)));
        }
        return out;
    }

    /** Header-only TES3 parse: MAST subrecord names in order. */
    private java.util.List<String> readHeaderMasters(java.nio.file.Path file) {
        java.util.List<String> masters = new java.util.ArrayList<>();
        try (java.io.InputStream in = java.nio.file.Files.newInputStream(file)) {
            byte[] header = new byte[16];
            int read = 0;
            while (read < 16) {
                int n = in.read(header, read, 16 - read);
                if (n < 0) {
                    return masters;
                }
                read += n;
            }
            if (header[0] != 'T' || header[1] != 'E' || header[2] != 'S' || header[3] != '3') {
                return masters;
            }
            int size = loadOrderLeInt(header, 4);
            if (size < 0 || size > 16 * 1024 * 1024) {
                return masters;
            }
            byte[] body = in.readNBytes(size);
            if (body.length < size) {
                return masters;
            }
            int pos = 0;
            while (pos + 8 <= body.length) {
                int subSize = loadOrderLeInt(body, pos + 4);
                if (subSize < 0 || pos + 8 + subSize > body.length) {
                    break;
                }
                if (body[pos] == 'M' && body[pos + 1] == 'A' && body[pos + 2] == 'S' && body[pos + 3] == 'T') {
                    int end = pos + 8;
                    int limit = pos + 8 + subSize;
                    while (end < limit && body[end] != 0) {
                        end++;
                    }
                    String name = new String(body, pos + 8, end - (pos + 8),
                        java.nio.charset.StandardCharsets.UTF_8).trim();
                    if (!name.isEmpty()) {
                        masters.add(name);
                    }
                }
                pos += 8 + subSize;
            }
        } catch (Exception ignored) {
        }
        return masters;
    }

    private static int loadOrderLeInt(byte[] bytes, int offset) {
        return (bytes[offset] & 0xff) | ((bytes[offset + 1] & 0xff) << 8)
            | ((bytes[offset + 2] & 0xff) << 16) | ((bytes[offset + 3] & 0xff) << 24);
    }

    private java.util.List<String> luaContentFiles() {
        java.util.List<String> content = settingsStore == null ? java.util.List.of()
            : settingsStore.getStringArray("content", "Game");
        if (content == null || content.isEmpty()) {
            return java.util.List.of("morrowind.esm");
        }
        java.util.List<String> out = new java.util.ArrayList<>(content.size());
        for (String name : content) {
            out.add(name.toLowerCase(java.util.Locale.ROOT));
        }
        return out;
    }

    /**
     * Discover .omwscripts texts: builtin first, then content-listed files
     * (main.cpp:112-113 addContentFile builtin; configuration.cpp:228 @ f4bec41).
     * Returns null when nothing was found (caller keeps the legacy fallback).
     */
    private io.github.jvmmw.lua.LuaScriptsConfig discoverLuaConfig() {
        if (luaScriptSource == null) {
            return null;
        }
        java.util.List<String> texts = new java.util.ArrayList<>();
        String builtin = luaScriptSource.read("builtin.omwscripts");
        if (builtin != null) {
            texts.add(builtin);
        }
        java.util.List<String> content = settingsStore == null ? java.util.List.of()
            : settingsStore.getStringArray("content", "Game");
        if (content != null) {
            for (String name : content) {
                if (name.toLowerCase(java.util.Locale.ROOT).endsWith(".omwscripts")) {
                    String text = luaScriptSource.read(name);
                    if (text != null) {
                        texts.add(text);
                    }
                }
            }
        }
        if (texts.isEmpty()) {
            return null;
        }
        try {
            return io.github.jvmmw.lua.LuaScriptsConfig.parseAll(texts);
        } catch (RuntimeException ex) {
            Gdx.app.error("JVM-MW", "Lua script config parse failed; continuing without autostart", ex);
            return null;
        }
    }

    private io.github.jvmmw.lua.LuaScriptsConfig discoverLuaConfigTimed() {
        long start = System.nanoTime();
        io.github.jvmmw.lua.LuaScriptsConfig config = discoverLuaConfig();
        if (luaHost != null) {
            luaHost.stageStats().noteConfig(config, System.nanoTime() - start);
        }
        return config;
    }

    private boolean luaStartupSummaryLogged;

    /** One-time startup table: stages, unique vs instances, cache, slowest paths. */
    private void logLuaStartupSummary() {
        // Only after a real cell queue (total > 0) has drained; the empty
        // pre-cell drains in early frames would log init-stage numbers only.
        if (luaStartupSummaryLogged || luaHost == null || luaAttachTotal <= 0) {
            return;
        }
        luaStartupSummaryLogged = true;
        io.github.jvmmw.lua.LuaStageStats.Snapshot stages = luaHost.stageSnapshot();
        io.github.sosgames.engine.lua.ScriptLoadStats stats = luaHost.loadStats();
        StringBuilder sb = new StringBuilder("lua startup summary:");
        sb.append(" config=").append(stages.configMs()).append("ms flags=").append(stages.configByFlag());
        for (java.util.Map.Entry<String, io.github.jvmmw.lua.LuaStageStats.StageSnapshot> stage
                : stages.stages().entrySet()) {
            sb.append(' ').append(stage.getKey()).append('=')
                    .append(stage.getValue().instances()).append(" inst/")
                    .append(stage.getValue().uniquePaths()).append(" paths");
        }
        sb.append(" localByType=").append(stages.localByType());
        sb.append(" require=").append(stages.requireReads()).append(" reads/")
                .append(stages.requireUniquePaths()).append(" paths ")
                .append(stages.requireReadNs() / 1_000_000L).append("ms");
        sb.append(" active=").append(stages.activeLocalObjects())
                .append(" inactive=").append(stages.inactiveLocalObjects());
        if (stats != null) {
            sb.append(" unique=").append(stats.loadedUniquePaths())
                    .append(" attempted=").append(stats.uniquePaths())
                    .append(" instances=").append(stats.instances())
                    .append(" cacheHits=").append(stats.cacheHits())
                    .append(" cacheMisses=").append(stats.cacheMisses())
                    .append(" failures=").append(luaHost.loadFailures().size())
                    .append(" missing=").append(luaHost.missingScripts().size());
            java.util.List<io.github.sosgames.engine.lua.ScriptLoadStats.PathStats> rows =
                    new java.util.ArrayList<>(stats.paths());
            rows.sort((a, b) -> Long.compare(b.totalNs(), a.totalNs()));
            sb.append("\nLua slowest (path totalMs [readMs compileMs execMs envMs] xN):");
            for (int i = 0; i < Math.min(20, rows.size()); i++) {
                io.github.sosgames.engine.lua.ScriptLoadStats.PathStats row = rows.get(i);
                sb.append("\n  ").append(row.path()).append(' ')
                        .append(row.totalNs() / 1_000_000L).append("ms [")
                        .append(row.readNs() / 1_000_000L).append(' ')
                        .append(row.compileNs() / 1_000_000L).append(' ')
                        .append(row.execNs() / 1_000_000L).append(' ')
                        .append(row.envNs() / 1_000_000L).append("] x")
                        .append(row.instances());
            }
        }
        Gdx.app.log("JVM-MW", sb.toString());
    }

    private void finishLuaAttachDrain() {
        if (luaAttachExteriorPending) {
            luaAttachExteriorPending = false;
            if (luaHost != null) {
                luaHost.newExterior();
            }
        }
        logLuaStartupSummary();
    }

    // Pending local-script attaches for the current cell, drained a
    // little each frame by pumpLuaAttach. The loader stays on screen
    // (isLoading) while this runs, so its caption can show live Lua
    // progress; the world is not shown until attach completes.
    private final java.util.List<Object[]> luaAttachQueue = new java.util.ArrayList<>();
    private int luaAttachIndex;
    private int luaAttachDone;
    private int luaAttachTotal;
    private boolean luaAttachExteriorPending;

    /** Build the attach queue for a freshly loaded cell (no attach yet). */
    private void attachLuaLocalScripts(EsmFile.LoadedCell cell) {
        luaAttachQueue.clear();
        luaAttachIndex = 0;
        luaAttachDone = 0;
        luaAttachTotal = 0;
        luaAttachExteriorPending = false;
        if (luaHost == null || luaHandles == null || luaConfig == null || cell == null || cell.refs == null) {
            return;
        }
        for (io.github.jvmmw.esm.CellRef ref : cell.refs) {
            if (ref == null || ref.deleted) {
                continue;
            }
            String type = io.github.jvmmw.luasvc.LuaServiceAdapters.luaTypeName(ref, cell, luaEsm);
            String tag = io.github.jvmmw.luasvc.LuaLiveAdapters.typeTagOf(type);
            java.util.List<io.github.jvmmw.lua.LuaScriptsConfig.Entry> entries =
                luaConfig.localForType(tag);
            if (entries.isEmpty()) {
                continue;
            }
            luaAttachQueue.add(new Object[] {ref, entries, tag});
            luaAttachTotal += entries.size();
        }
    }

    private void pumpLuaAttach() {
        if (luaAttachIndex >= luaAttachQueue.size()) {
            finishLuaAttachDrain();
            return;
        }
        long deadline = System.nanoTime() + 10_000_000L;
        while (luaAttachIndex < luaAttachQueue.size()) {
            Object[] work = luaAttachQueue.get(luaAttachIndex++);
            io.github.jvmmw.esm.CellRef ref = (io.github.jvmmw.esm.CellRef) work[0];
            @SuppressWarnings("unchecked")
            java.util.List<io.github.jvmmw.lua.LuaScriptsConfig.Entry> entries =
                (java.util.List<io.github.jvmmw.lua.LuaScriptsConfig.Entry>) work[1];
            long handle = luaHandles.registerRef(ref);
            String key = luaHandles.keyOfHandle(handle);
            if (key != null) {
                luaHost.attachLocalScripts(key, handle, entries, (String) work[2]);
                luaHost.objectAdded(key);
            }
            luaAttachDone += entries.size();
            if (System.nanoTime() >= deadline) {
                break;
            }
        }
        if (luaAttachIndex >= luaAttachQueue.size()) {
            finishLuaAttachDrain();
        }
    }

    private boolean luaAttachPending() {
        return luaAttachIndex < luaAttachQueue.size();
    }

    /** Cell-load hook: bind stable handles, queue local attaches + OnNewExterior. */
    private void onLuaCellLoaded(EsmFile.LoadedCell cell) {
        if (luaHandles == null || cell == null) {
            return;
        }
        luaHandles.bindCurrentCell(cell);
        attachLuaLocalScripts(cell);
        if (!cell.interior && luaHost != null) {
            if (luaAttachQueue.isEmpty()) {
                luaHost.newExterior();
            } else {
                luaAttachExteriorPending = true;
            }
        }
    }

    /** debug.reloadLua: unload everything and re-run discovery + attach. */
    private void reloadLuaScripts() {
        if (luaHost == null) {
            return;
        }
        luaHost.noGame();
        luaPlayerAddedFired = false;
        luaConfig = discoverLuaConfigTimed();
        if (luaConfig != null && !luaConfig.entries().isEmpty()) {
            luaHost.loadConfigured(luaConfig);
            luaHost.attachPlayerScripts("player", luaHandles.playerHandle(),
                luaConfig.autostart(io.github.jvmmw.lua.LuaScriptsConfig.Flag.PLAYER));
            if (loadedCell != null) {
                attachLuaLocalScripts(loadedCell);
            }
        } else {
            luaHost.loadGlobalScripts(java.util.List.of("scripts/omw/worldeventhandlers.lua"));
        }
    }

    /** Standard activation for Lua activateBy/runStandardActivation (worldbindings @ f4bec41). */
    private void runLuaStandardActivation(long handle) {
        if (luaHandles == null || cellBuilder == null) {
            return;
        }
        io.github.jvmmw.esm.CellRef ref = luaHandles.refOf(handle);
        if (ref != null) {
            String msg = cellBuilder.activateRef(ref);
            Gdx.app.log("JVM-MW", "Lua activate " + ref.refId + ": " + msg);
            ContainerOpen.Placed opened = cellBuilder.consumeOpenedContainer();
            if (opened != null) {
                openLootPane(opened);
            }
            ItemTake.Placed openedBook = cellBuilder.consumeOpenedBook();
            if (openedBook != null) {
                openWorldBook(openedBook);
            }
        }
    }

    /** Minimal player callbacks for self modules (crime/journal/control switches). */
    private io.github.jvmmw.lua.PlayerBindings.Callbacks luaPlayerSelfCallbacks() {
        return new io.github.jvmmw.lua.PlayerBindings.Callbacks() {
            @Override
            public int crimeLevel(long handle) {
                return playerStats.getBounty();
            }

            @Override
            public void setCrimeLevel(long handle, int amount) {
                playerStats.setBounty(amount);
                if (amount == 0) {
                    playerStats.recordCrimeId();
                }
            }

            @Override
            public void addJournalEntry(long handle, String questId, int stage, Long actor) {
                recordJournalStage(questId, stage);
            }

            @Override
            public boolean getControlSwitch(long handle, String key) {
                return io.github.jvmmw.luasvc.LuaLiveAdapters.ControlSwitches.shared().get(key);
            }

            @Override
            public void setControlSwitch(long handle, String key, boolean value) {
                io.github.jvmmw.luasvc.LuaLiveAdapters.ControlSwitches.shared().set(key, value);
            }
        };
    }

    private java.util.Map<String, Object> journalEntryMap(io.github.jvmmw.esm.JournalEntry entry) {
        java.util.Map<String, Object> map = new java.util.LinkedHashMap<>();
        map.put("id", entry.questId);
        map.put("text", entry.text);
        map.put("month", (long) entry.month);
        map.put("day", (long) entry.day);
        map.put("year", (long) (entry.day / 360));
        return map;
    }

    /** Sync the camera mirror from the live eye/yaw/pitch (camerabindings @ f4bec41). */
    private void syncLuaCameraState() {
        io.github.jvmmw.luasvc.LuaLiveAdapters.CameraState state = luaCameraState;
        if (!luaCameraStatic) {
            state.mode = thirdPerson ? 2 : 1;
        } else {
            state.mode = 0;
        }
        state.yaw = Math.toRadians(yaw);
        state.pitch = Math.toRadians(pitch);
        state.position[0] = eye.x;
        state.position[1] = -eye.z;
        state.position[2] = eye.y;
        state.trackedPosition[0] = eye.x;
        state.trackedPosition[1] = -eye.z;
        state.trackedPosition[2] = eye.y - EYE_HEIGHT;
        double radYaw = state.yaw;
        double alsoPitch = state.pitch;
        double cp = Math.cos(alsoPitch);
        // GL lookDir (sin,cos) -> TES forward/right, up by cross product.
        double fx = cp * Math.sin(radYaw);
        double fy = -cp * Math.cos(radYaw);
        double fz = Math.sin(alsoPitch);
        double rx = -Math.cos(radYaw);
        double ry = -Math.sin(radYaw);
        state.forward[0] = fx;
        state.forward[1] = fy;
        state.forward[2] = fz;
        state.right[0] = rx;
        state.right[1] = ry;
        state.right[2] = 0;
        state.up[0] = ry * fz - 0 * fy;
        state.up[1] = 0 * fx - rx * fz;
        state.up[2] = rx * fy - ry * fx;
        double dx = eye.x - state.trackedPosition[0];
        double dy = eye.y - state.trackedPosition[2];
        double dz = eye.z + state.trackedPosition[1];
        state.thirdPersonDistance = thirdPerson ? Math.sqrt(dx * dx + dy * dy + dz * dz) : 0;
        if (state.preferredThirdPersonDistance <= 0) {
            state.preferredThirdPersonDistance = state.thirdPersonDistance;
        }
        double fovDegrees = 65;
        if (settingsStore != null) {
            try {
                fovDegrees = settingsStore.getFloat("fov", "Camera");
            } catch (IllegalStateException missing) {
                // No Camera/fov catalog default exists; keep the 65
                // fallback instead of aborting the Lua frame sync.
            }
        }
        state.baseFieldOfView = Math.toRadians(fovDegrees);
        if (state.fieldOfView <= 0) {
            state.fieldOfView = state.baseFieldOfView;
        }
        state.baseViewDistance = io.github.jvmmw.debug.DebugVars.exteriorViewDistance;
        if (state.viewDistance <= 0) {
            state.viewDistance = state.baseViewDistance;
        }
    }

    /** Push Lua camera writes back (mode/yaw/pitch/static position/FOV/view distance). */
    private void applyLuaCamera(io.github.jvmmw.luasvc.LuaLiveAdapters.CameraState state) {
        luaCameraStatic = state.mode == 0;
        if (thirdPerson != (state.mode == 2) && state.mode >= 1 && state.mode <= 2) {
            thirdPerson = state.mode == 2;
            if (cellBuilder != null) {
                cellBuilder.setFirstPersonActive(!thirdPerson);
            }
        }
        yaw = (float) Math.toDegrees(state.yaw);
        pitch = (float) Math.max(-89, Math.min(89, Math.toDegrees(state.pitch)));
        if (luaCameraStatic) {
            eye.set((float) state.position[0], (float) state.position[2], (float) -state.position[1]);
        }
        if (state.fieldOfView > 0 && settingsStore != null) {
            settingsStore.setFloat("fov", "Camera", (float) Math.toDegrees(state.fieldOfView));
        }
        if (state.viewDistance > 0) {
            io.github.jvmmw.debug.DebugVars.exteriorViewDistance = (float) state.viewDistance;
        }
    }

    /** MWScript host creation (parent wiring): ESM globals seed the store, writes mirror into scriptGlobals. */
    private void initMwScriptHost() {
        if (luaEsm == null) {
            Gdx.app.log("JVM-MW", "MWScript host skipped: no ESM records");
            return;
        }
        try {
            mwGlobals = new io.github.jvmmw.mwscript.MwGlobalsStore(null, luaEsm.globalTypes);
            mwGlobals.loadValues(luaEsm.globals, luaEsm.globalTypes);
            mwGlobals.loadValues(scriptGlobals, null);
            mwGlobals.mirrorTo(scriptGlobals);
            io.github.jvmmw.mwscript.AppWorld world = new io.github.jvmmw.mwscript.AppWorld(
                () -> loadedCell, playerIdentity, ref -> {
                    if (mwHost == null) {
                        throw new IllegalStateException("world not available in this context");
                    }
                    return mwHost.localsForRef(ref, mwCellKey());
                },
                () -> loadedCell != null ? loadedCell.factions
                    : luaEsm == null ? java.util.Map.of() : luaEsm.factions,
                () -> playerStats);
            mwWorld = world;
            io.github.jvmmw.mwscript.AppMessages messages = new io.github.jvmmw.mwscript.AppMessages(
                () -> messageQueue, msg -> {
                    if (firstMwFindFailure(msg)) {
                        Gdx.app.log("MWScript", msg);
                    }
                });
            mwActivation = new io.github.jvmmw.mwscript.AppActivation(() -> mwHost, world,
                ref -> {
                    if (mwHost == null) {
                        return false;
                    }
                    try {
                        String scriptId = world.scriptOf(ref);
                        if (scriptId == null || scriptId.isEmpty()) {
                            return false;
                        }
                        mwHost.manager().run(scriptId,
                            mwHost.contextFor(mwHost.localsForRef(ref, mwCellKey()), ref));
                        return true;
                    } catch (Throwable failure) {
                        if (!mwErrorLogged) {
                            mwErrorLogged = true;
                            Gdx.app.error("JVM-MW", "MWScript activation run failed (logged once)", failure);
                        }
                        return false;
                    }
                },
                (ref, actor) -> cellBuilder == null ? null : cellBuilder.activateRef(ref, actor));
            gmstLookup = new io.github.jvmmw.luasvc.GmstLookup(() -> luaEsm);
            io.github.jvmmw.mwscript.Extensions.Callbacks scriptCallbacks =
                new io.github.jvmmw.mwscript.Extensions.Callbacks();
            scriptCallbacks.gui = new io.github.jvmmw.mwscript.GuiExtensions.Callbacks() {
                @Override
                public boolean sleepInBed(String bedId) {
                    // mechanicsmanagerimp.cpp:937-962 @ f4bec41: a
                    // werewolf is refused first; enemies near blocks
                    // next; an owned bed commits
                    // SLEEPING_IN_OWNED_BED; seen blocks rest.
                    if (!DebugVars.crime) {
                        return false;
                    }
                    if (playerStats.isWerewolf()) {
                        messages.messageBox("#{sWerewolfRefusal}", java.util.List.of());
                        return true;
                    }
                    if (enemiesNearby()) {
                        messages.messageBox("#{sNotifyMessage2}", java.util.List.of());
                        return true;
                    }
                    Object resolved = world.resolveExplicit(bedId, false);
                    if (!(resolved instanceof io.github.jvmmw.esm.CellRef bed)
                            || crimeAllowedToUse(bed)) {
                        return false;
                    }
                    boolean seen = commitCrime(
                        io.github.jvmmw.actor.CrimeRules.SLEEPING_IN_OWNED_BED,
                        crimeNpcRecord(bed.owner), bed.faction, 0, false);
                    if (seen) {
                        messages.messageBox("#{sNotifyMessage64}", java.util.List.of());
                        return true;
                    }
                    return false;
                }

                @Override
                public void pushRestMenu(String bedId) {
                    openWaitDialog(bedId);
                }

                @Override
                public void enableRest() {
                    restAllowed = true;
                }

                @Override
                public void pushGuiMode(String mode) {
                    if ("GM_Levelup".equals(mode)) {
                        openLevelUpMenu();
                        return;
                    }
                    var m = io.github.jvmmw.esm.ChargenRules.modeForEnableMenu(mode);
                    if (m != null && chargenController != null) {
                        chargenController.setScriptSequencingEnabled(true);
                        chargenController.showScriptMode(m);
                    }
                }
            };
            // BNAM stage 2: dialogue opcodes bridge onto the DialogueManager
            // sink targets; Choice has the single manager channel
            // (dialoguemanagerimp.cpp:511-515 @ f4bec41). Late-bound: the
            // manager is created after this host.
            scriptCallbacks.dialogue = new io.github.jvmmw.mwscript.DialogueExtensions.Callbacks() {
                @Override
                public void addChoice(String question, int choice) {
                    if (dialogueManager != null) {
                        dialogueManager.addChoice(question, choice);
                    }
                }

                @Override
                public void goodbye() {
                    if (dialogueManager != null) {
                        dialogueManager.goodbye();
                    }
                }

                @Override
                public void addTopic(String topic) {
                    if (dialogueManager != null) {
                        dialogueManager.addTopic(topic);
                    }
                }

                @Override
                public void addJournalEntry(String quest, String actorId, int index) {
                    if (dialogueManager != null) {
                        dialogueManager.journal(quest, index);
                    }
                }

                @Override
                public void modFactionReaction(String faction1, String faction2, int value) {
                    if (dialogueManager != null) {
                        dialogueManager.modFactionReaction(faction1, faction2, value);
                    }
                }

                @Override
                public void setFactionReaction(String faction1, String faction2, int value) {
                    if (dialogueManager != null) {
                        dialogueManager.setFactionReaction(faction1, faction2, value);
                    }
                }

                @Override
                public int getFactionReaction(String faction1, String faction2) {
                    return dialogueManager == null ? 0
                        : dialogueManager.getFactionReaction(faction1, faction2);
                }

                // OpenMW dialogueextensions.cpp:118-135 @ f4bec41: the ESM
                // store search gates AddTopic and the enable checks.
                @Override
                public boolean topicExists(String topic) {
                    return dialogueManager != null && dialogueManager.searchDialogue(topic) != null;
                }

                // OpenMW dialogueextensions.cpp:56-83 @ f4bec41 (journalimp indices).
                @Override
                public int getJournalIndex(String quest) {
                    return journalStages.getOrDefault(
                        quest == null ? "" : quest.toLowerCase(java.util.Locale.ROOT), 0);
                }

                @Override
                public void setJournalIndex(String quest, int index) {
                    recordJournalStage(quest, index);
                }

                // OpenMW dialogueextensions.cpp:306-316 @ f4bec41.
                @Override
                public void clearInfoActor(String id) {
                    if (dialogueManager != null) {
                        dialogueManager.clearInfoActor(id);
                    }
                }

                // OpenMW dialogueextensions.cpp:85-116 @ f4bec41 (OpFillJournal):
                // store rows in chain order (EsmDial.insertInfo maintains
                // PNAM order at parse); journal index = INFO disposition,
                // QS_Name marks the name row.
                @Override
                public List<io.github.jvmmw.mwscript.DialogueExtensions.FillDialogue> getDialogues() {
                    if (loadedCell == null) {
                        return List.of();
                    }
                    List<io.github.jvmmw.mwscript.DialogueExtensions.FillDialogue> rows = new ArrayList<>();
                    for (EsmDial dial : loadedCell.dials.values()) {
                        if (dial.type == EsmDial.TYPE_JOURNAL) {
                            io.github.jvmmw.mwscript.DialogueExtensions.FillDialogue row =
                                new io.github.jvmmw.mwscript.DialogueExtensions.FillDialogue(true, dial.id);
                            for (EsmDialInfo info : dial.infos) {
                                row.journalIndexes.add(info.disposition);
                                row.journalIsName.add(info.questStatus == EsmDialInfo.QS_NAME);
                            }
                            rows.add(row);
                        } else if (dial.type == EsmDial.TYPE_TOPIC) {
                            io.github.jvmmw.mwscript.DialogueExtensions.FillDialogue row =
                                new io.github.jvmmw.mwscript.DialogueExtensions.FillDialogue(false, dial.id);
                            for (EsmDialInfo info : dial.infos) {
                                row.knownInfoIds.add(info.id);
                            }
                            rows.add(row);
                        }
                    }
                    return rows;
                }

                // OpenMW dialogueextensions.cpp:110 @ f4bec41. The
                // actor name is the player's character name for the
                // player, else the actor id (journalimp.cpp:125-132
                // @ f4bec41: mActorName from the actor's class name).
                @Override
                public void addJournalTopic(String dialogueId, String infoId, String actorId) {
                    String actorName = actorId != null && "player".equalsIgnoreCase(actorId)
                        ? playerIdentity.name : actorId;
                    dialogueJournal.addTopic(dialogueId, infoId, actorName);
                }

                // OpenMW dialogueextensions.cpp:160-190 @ f4bec41
                // (OpForceGreeting guards): disabled refs stay silent
                // (:168-169). resolveExplicit already skips deleted
                // refs.
                @Override
                public boolean playerIsWerewolf() {
                    return playerStats.isWerewolf();
                }

                @Override
                public boolean isEnabled(String id) {
                    Object ptr = world.resolveExplicit(id, false);
                    return ptr instanceof io.github.jvmmw.esm.CellRef ref && ref.enabled;
                }

                @Override
                public boolean isActor(String id) {
                    if ("player".equalsIgnoreCase(id)) {
                        return true;
                    }
                    if (loadedCell == null || id == null) {
                        return false;
                    }
                    String key = id.toLowerCase(java.util.Locale.ROOT);
                    return loadedCell.npcs.containsKey(key) || loadedCell.creatures.containsKey(key);
                }

                @Override
                public String getScript(String id) {
                    Object ptr = world.resolveExplicit(id, false);
                    return ptr == null ? "" : world.scriptOf(ptr);
                }

                @Override
                public boolean scriptHasVar(String script, String name) {
                    if (mwHost == null || script == null || script.isEmpty()) {
                        return false;
                    }
                    try {
                        return mwHost.manager().getLocals(script).getIndex(name) != -1;
                    } catch (RuntimeException failure) {
                        return false;
                    }
                }

                @Override
                public void startDialogue(String id) {
                    if (loadedCell == null || id == null) {
                        return;
                    }
                    EsmNpc npc = loadedCell.npcs.get(id.toLowerCase(java.util.Locale.ROOT));
                    if (npc != null) {
                        openDialogue(npc);
                        return;
                    }
                    // Creature carriers (dialogue.cpp:588-590 @ f4bec41):
                    // travel service only, no greeting path.
                    io.github.jvmmw.esm.EsmCreature creature =
                        loadedCell.creatures.get(id.toLowerCase(java.util.Locale.ROOT));
                    if (creature != null && CreatureTravelRules.canOfferTravel(creature)) {
                        openDialogue(creature);
                    }
                }

                // OpenMW dialogueextensions.cpp:201-239 @ f4bec41
                // (reputation): the player is an ordinary Ptr with no
                // special case upstream, so the player branch lands on
                // PlayerStats like any other holder.
                @Override
                public int getReputation(String id) {
                    return reputationOf(id);
                }

                @Override
                public void setReputation(String id, int value) {
                    if (id == null) {
                        return;
                    }
                    if ("player".equalsIgnoreCase(id)) {
                        playerStats.setReputation(value);
                    } else {
                        actorReputations.put(id.toLowerCase(java.util.Locale.ROOT),
                            Math.max(0, Math.min(255, value)));
                    }
                }

                // OpenMW dialogueextensions.cpp:241-253 @ f4bec41
                // (OpSameFaction). playerInFaction deliberately stays the
                // inert default false: no player faction-membership state.
                @Override
                public String getPrimaryFaction(String id) {
                    if (loadedCell == null || id == null) {
                        return "";
                    }
                    EsmNpc npc = loadedCell.npcs.get(id.toLowerCase(java.util.Locale.ROOT));
                    return npc == null || npc.factionId == null ? "" : npc.factionId;
                }
            };
            // Script-activate protocol (miscextensions.cpp:341-366 @ f4bec41):
            // OnActivate/Activate consult the ref's RefData flags through the
            // world; executeActivation runs the scripted/default activation
            // with the player actor null (cell refs have no player CellRef;
            // AppActivation ignores the actor on the scripted branch).
            // hasContainerStore stays literally false: cell pointers carry a
            // null container store upstream (getContainerStore), so the
            // CONT-record check is deliberately not used here.
            scriptCallbacks.misc = new io.github.jvmmw.mwscript.MiscExtensions.Callbacks() {
                @Override
                public boolean getPlayerSleeping() {
                    return playerSleepingNow();
                }

                @Override
                public boolean toggleScripts() {
                    if (mwHost == null) {
                        return false;
                    }
                    boolean enabled = !mwHost.isScriptsEnabled();
                    mwHost.setScriptsEnabled(enabled);
                    return enabled;
                }

                // travelwindow.cpp:185-187 @ f4bec41.
                @Override
                public boolean isPlayerTraveling() {
                    return playerTraveling;
                }

                @Override
                public void wakeUpPlayer() {
                    JvmMwApp.this.wakeUpPlayer();
                }

                // PayFine/PayFineThief/GoToJail/GetPcInJail bodies
                // (miscextensions.cpp:1388-1421 @ f4bec41); opcode call
                // order stays literal in MiscExtensions.
                @Override
                public void setPlayerBounty(int value) {
                    playerStats.setBounty(value);
                }

                @Override
                public void confiscateStolenItems() {
                    crimeConfiscate();
                }

                @Override
                public void recordCrimeId() {
                    playerStats.recordCrimeId();
                }

                @Override
                public void setPlayerDrawStateNothing() {
                    // No player draw-state seam in Java yet (documented no-op).
                }

                @Override
                public void goToJail() {
                    crimeGoToJail();
                }

                @Override
                public boolean isPlayerInJail() {
                    return jailFlow.isPlayerInJail();
                }

                // OpenMW miscextensions.cpp:542-552,561 @ f4bec41
                // (World::isFirstPerson/togglePOV).
                @Override
                public boolean isFirstPerson() {
                    return !thirdPerson;
                }

                @Override
                public void togglePOV() {
                    togglePov();
                }

                @Override
                public boolean onActivate(String id) {
                    Object ptr = world.resolveExplicit(id, false);
                    return ptr instanceof io.github.jvmmw.esm.CellRef ref && ref.onActivate();
                }

                @Override
                public boolean activateByScript(String id) {
                    Object ptr = world.resolveExplicit(id, false);
                    return ptr instanceof io.github.jvmmw.esm.CellRef ref && ref.activateByScript();
                }

                @Override
                public boolean hasContainerStore(String id) {
                    return false;
                }

                @Override
                public void executeActivation(String id) {
                    Object ptr = world.resolveExplicit(id, false);
                    if (ptr instanceof io.github.jvmmw.esm.CellRef ref && mwActivation != null) {
                        mwActivation.executeActivation(ref, null);
                    }
                }

                // OpenMW miscextensions.cpp:240-290 @ f4bec41
                // (OpEnable/OpDisable/OpGetDisabled): the flag lives
                // on the resolved CellRef. String-handle resolution
                // re-resolves the first match (duplicate ids stay
                // ambiguous); the upstream player-disable throw
                // (worldimp.cpp:767-768) is unreachable (no player
                // CellRef). The retained map tracks live toggles so
                // reloads honor them, and stage 1 also toggles the
                // live scene now (near parented refs: hidden,
                // unregistered, uncooked on disable; restored on
                // enable). Stage 1.5 also live-places a never-placed
                // (load-disabled) near ref on enable; stage 2 toggles
                // far-tile chunk membership the same way.
                @Override
                public void enableObject(String id) {
                    Object ptr = world.resolveExplicit(id, false);
                    if (ptr instanceof io.github.jvmmw.esm.CellRef ref) {
                        ref.enabled = true;
                        retainPlacedDisabled(ref);
                        if (cellBuilder != null) {
                            cellBuilder.setRefEnabled(ref, ref.enabled);
                        }
                    }
                }

                @Override
                public void disableObject(String id) {
                    Object ptr = world.resolveExplicit(id, false);
                    if (ptr instanceof io.github.jvmmw.esm.CellRef ref) {
                        ref.enabled = false;
                        retainPlacedDisabled(ref);
                        if (cellBuilder != null) {
                            cellBuilder.setRefEnabled(ref, ref.enabled);
                        }
                    }
                }

                @Override
                public boolean isEnabled(String id) {
                    Object ptr = world.resolveExplicit(id, false);
                    return ptr instanceof io.github.jvmmw.esm.CellRef ref && ref.enabled;
                }

                // OpenMW miscextensions.cpp:263 @ f4bec41 (explicit
                // OpDisable searchPtr): the queried id when found,
                // else "" (empty ptr). Disabled refs stay findable
                // (worldimp.cpp:600-639 @ f4bec41).
                @Override
                public String searchPtr(String id) {
                    return world.resolveExplicit(id, false) != null ? id : "";
                }

                // OpenMW miscextensions.cpp:190-197,201-210,220-227 @ f4bec41:
                // the ESM script record gates start/stop; start resolves the
                // target Ptr first (R()(runtime,false) at :186) and registers
                // it. Java targets travel as ref-id strings, resolved here.
                @Override
                public boolean scriptRecordExists(String name) {
                    return mwHost != null && mwHost.scriptStore().exists(name);
                }

                @Override
                public void startGlobalScript(String name, String targetId) {
                    if (mwHost != null) {
                        mwHost.manager().getGlobalScripts().addScript(name, resolveScriptTarget(targetId));
                    }
                }

                @Override
                public boolean scriptRunning(String name) {
                    return mwHost != null && mwHost.manager().getGlobalScripts().isRunning(name);
                }

                @Override
                public void stopGlobalScript(String name) {
                    if (mwHost != null) {
                        mwHost.manager().getGlobalScripts().removeScript(name);
                    }
                }

                // OpenMW miscextensions.cpp:949,960 @ f4bec41 via
                // worldimp.cpp:2352-2368: standing-on queries. Player-only seam
                // (batch next26): NPC riders deferred (Slice 3 Deferred).
                @Override
                public boolean getPlayerStandingOn(String id) {
                    return playerStandingOnRef(id);
                }

                @Override
                public boolean getActorStandingOn(String id) {
                    return playerStandingOnRef(id);
                }
            };
            // Transformation opcodes (transformationextensions.cpp @ f4bec41):
            // script-driven platform motion + explicit standing carry (batch
            // next26). Player-only carry this batch; NPC riders and the
            // Position/COC/PlaceItem callback family stay deferred defaults.
            // Freeze knob DebugVars.kinematic gates application only.
            scriptCallbacks.transformation =
                new io.github.jvmmw.mwscript.TransformationExtensions.Callbacks() {
                @Override
                public boolean isInCell(String id) {
                    return isTransformPlayer(id) ? loadedCell != null
                        : resolveTransformRef(id) != null;
                }

                @Override
                public String worldspaceOf(String id) {
                    return loadedCell != null && !loadedCell.interior ? "" : null;
                }

                @Override
                public float[] positionOf(String id) {
                    if (isTransformPlayer(id)) {
                        return new float[] {eye.x, -eye.z, eye.y - EYE_HEIGHT};
                    }
                    io.github.jvmmw.esm.CellRef ref = resolveTransformRef(id);
                    return ref == null ? new float[3] : ref.pos.clone();
                }

                @Override
                public float[] startingPositionOf(String id) {
                    if (isTransformPlayer(id)) {
                        return positionOf(id);
                    }
                    io.github.jvmmw.esm.CellRef ref = resolveTransformRef(id);
                    return ref == null ? new float[3] : ref.startPos.clone();
                }

                @Override
                public float[] rotationOf(String id) {
                    io.github.jvmmw.esm.CellRef ref = isTransformPlayer(id) ? null
                        : resolveTransformRef(id);
                    return ref == null ? new float[3] : ref.rot.clone();
                }

                @Override
                public float[] startingRotationOf(String id) {
                    io.github.jvmmw.esm.CellRef ref = isTransformPlayer(id) ? null
                        : resolveTransformRef(id);
                    return ref == null ? new float[3] : ref.startRot.clone();
                }

                @Override
                public float scaleOf(String id) {
                    io.github.jvmmw.esm.CellRef ref = isTransformPlayer(id) ? null
                        : resolveTransformRef(id);
                    return ref == null ? 1f : ref.scale;
                }

                @Override
                public float[] attitudeOf(String id) {
                    io.github.jvmmw.esm.CellRef ref = isTransformPlayer(id) ? null
                        : resolveTransformRef(id);
                    return ref == null ? new float[] {0f, 0f, 0f, 1f}
                        : transformAttitudeOf(ref.rot);
                }

                @Override
                public boolean hasBaseNode(String id) {
                    if (isTransformPlayer(id)) {
                        return true;
                    }
                    io.github.jvmmw.esm.CellRef ref = resolveTransformRef(id);
                    if (ref == null || !ref.enabled || cellBuilder == null) {
                        return false;
                    }
                    SceneNode node = cellBuilder.nodeForRef(ref);
                    return node != null && node.visible;
                }

                @Override
                public java.util.List<String> getActorsStandingOn(String id) {
                    return playerStandingOnRef(id) ? java.util.List.of("player")
                        : java.util.List.of();
                }

                @Override
                public String moveObjectBy(String id, float[] diff, boolean adjust) {
                    if (!DebugVars.kinematic) {
                        return id;
                    }
                    if (isTransformPlayer(id)) {
                        eye.x += diff[0];
                        eye.y += diff[2];
                        eye.z -= diff[1];
                        return id;
                    }
                    io.github.jvmmw.esm.CellRef ref = resolveTransformRef(id);
                    if (ref != null) {
                        ref.pos[0] += diff[0];
                        ref.pos[1] += diff[1];
                        ref.pos[2] += diff[2];
                        if (cellBuilder != null) {
                            cellBuilder.applyScriptedMove(ref);
                        }
                    }
                    return id;
                }

                @Override
                public void rotateObject(String id, float[] rot, boolean inverseOrder) {
                    if (!DebugVars.kinematic || isTransformPlayer(id)) {
                        return;
                    }
                    io.github.jvmmw.esm.CellRef ref = resolveTransformRef(id);
                    if (ref != null) {
                        System.arraycopy(rot, 0, ref.rot, 0, 3);
                        if (cellBuilder != null) {
                            cellBuilder.applyScriptedMove(ref);
                        }
                    }
                }

                @Override
                public void rotateWorldObject(String id, float[] quaternion) {
                    if (!DebugVars.kinematic || isTransformPlayer(id)) {
                        return;
                    }
                    io.github.jvmmw.esm.CellRef ref = resolveTransformRef(id);
                    if (ref != null) {
                        System.arraycopy(transformEulerOf(quaternion), 0, ref.rot, 0, 3);
                        if (cellBuilder != null) {
                            cellBuilder.applyScriptedMove(ref);
                        }
                    }
                }

                @Override
                public void scaleObject(String id, float scale) {
                    if (!DebugVars.kinematic || isTransformPlayer(id)) {
                        return;
                    }
                    io.github.jvmmw.esm.CellRef ref = resolveTransformRef(id);
                    if (ref != null) {
                        ref.scale = scale;
                        if (cellBuilder != null) {
                            cellBuilder.applyScriptedMove(ref);
                        }
                    }
                }

                @Override
                public boolean isActor(String id) {
                    if (isTransformPlayer(id)) {
                        return true;
                    }
                    io.github.jvmmw.esm.CellRef ref = resolveTransformRef(id);
                    if (ref == null || loadedCell == null || loadedCell.objects == null) {
                        return false;
                    }
                    io.github.jvmmw.esm.EsmObject obj = loadedCell.objects.get(
                        ref.refId.toLowerCase(java.util.Locale.ROOT));
                    return obj != null && obj.rec != null
                        && (obj.rec.startsWith("NPC") || obj.rec.equals("CREA"));
                }

                @Override
                public boolean isPlayer(String id) {
                    return isTransformPlayer(id);
                }

                @Override
                public boolean isCellExterior(String id) {
                    return loadedCell != null && !loadedCell.interior;
                }

                @Override
                public float terrainHeightAt(float[] pos, String worldspaceId) {
                    if (loadedCell == null || loadedCell.interior) {
                        return -Float.MAX_VALUE;
                    }
                    float hit = BulletWorld.floorY(pos[0], eye.y, -pos[1]);
                    return Float.isNaN(hit) ? -Float.MAX_VALUE : hit;
                }

                @Override
                public float getFrameDuration() {
                    return mwFrameDt;
                }
            };
            // Container opcodes (containerextensions.cpp:84-184 @ f4bec41):
            // player-only parity via the dialogue ScriptEffects; non-player
            // holders drop (no NPC inventory store yet).
            scriptCallbacks.container = new io.github.jvmmw.mwscript.ContainerExtensions.Callbacks() {
                @Override
                public boolean itemExists(String item) {
                    if (item == null) {
                        return false;
                    }
                    String key = item.toLowerCase(java.util.Locale.ROOT);
                    return (loadedCell != null && loadedCell.objects.containsKey(key))
                        || (luaEsm != null && luaEsm.objects.containsKey(key));
                }

                @Override
                public boolean isPlayer(String id) {
                    return "player".equalsIgnoreCase(id);
                }

                @Override
                public boolean isActor(String id) {
                    if (isPlayer(id) || loadedCell == null || id == null) {
                        return isPlayer(id);
                    }
                    String key = id.toLowerCase(java.util.Locale.ROOT);
                    return loadedCell.npcs.containsKey(key) || loadedCell.creatures.containsKey(key);
                }

                @Override
                public void storeAdd(String holderId, String item, int count) {
                    if (isPlayer(holderId)) {
                        dialogueEffects.addItem(item, count);
                        return;
                    }
                    // Non-player holders (containerextensions.cpp:84-184
                    // @ f4bec41): the actor inventory or placed container
                    // store the builder owns. Unfilled placed stores take
                    // the item now; the template fill appends on open.
                    io.github.jvmmw.esm.ContainerStore store = cellBuilder == null ? null
                        : cellBuilder.containerStoreForHolder(holderId);
                    if (store != null) {
                        store.add(item, count, unit -> 0f);
                    }
                }

                @Override
                public int storeRemove(String holderId, String item, int count) {
                    if (isPlayer(holderId)) {
                        dialogueEffects.removeItem(item, count);
                        return count;
                    }
                    io.github.jvmmw.esm.ContainerStore store = cellBuilder == null ? null
                        : cellBuilder.containerStoreForHolder(holderId);
                    return store == null ? 0 : store.remove(item, count);
                }
            };
            // Disposition opcodes (statsextensions.cpp:741-789 @ f4bec41):
            // every access gates on the current conversation speaker.
            // Moon script colour (skyextensions.cpp:38,47 @ f4bec41).
            scriptCallbacks.sky = new io.github.jvmmw.mwscript.SkyExtensions.Callbacks() {
                @Override
                public void setMoonColour(boolean red) {
                    if (renderer != null) {
                        renderer.setSecundaRed(red);
                    }
                }

                // SkyExtensions weather opcodes (batch next30 slice 4,
                // skyextensions.cpp:69-116 @ f4bec41): script id is the
                // weather index (weather.cpp:1091-1100 @ f4bec41).
                @Override
                public int getCurrentWeatherScriptId() {
                    return renderer == null ? 0 : renderer.cycle.weather().current();
                }

                @Override
                public boolean regionExists(String regionId) {
                    return renderer != null && renderer.cycle.regions().knowsRegion(regionId);
                }

                @Override
                public void changeWeather(String regionId, int id) {
                    if (renderer != null) {
                        renderer.cycle.changeWeather(regionId, id);
                    }
                }

                @Override
                public void modRegion(String regionId, java.util.List<Integer> chances) {
                    if (renderer != null) {
                        renderer.cycle.modRegion(regionId, chances);
                    }
                }
            };
            // Thunder strikes (weather.cpp:287 @ f4bec41, vol/pitch 1.0):
            // resolve the SOUN record like the trap sink above.
            if (renderer != null) {
                renderer.cycle.weather().setThunderListener(soundId -> {
                    if (audio == null || loadedCell == null || soundId == null) {
                        return;
                    }
                    io.github.jvmmw.esm.EsmSound sound = loadedCell.sounds.get(
                        soundId.toLowerCase(java.util.Locale.ROOT));
                    if (sound == null) {
                        return;
                    }
                    audio.playOneShot(
                        io.github.jvmmw.mwscript.SoundExtensions.correctSoundPath(sound.sound),
                        sound.decodedVolume());
                });
            }
            scriptCallbacks.stats = new io.github.jvmmw.mwscript.StatsExtensions.Callbacks() {
                // PcCrimeLevel opcodes (statsextensions.cpp:452-494 @ f4bec41).
                @Override
                public int getBounty() {
                    return playerStats.getBounty();
                }

                @Override
                public void setBounty(int value) {
                    playerStats.setBounty(value);
                }

                @Override
                public void recordCrimeId() {
                    playerStats.recordCrimeId();
                }

                // OnMurder (statsextensions.cpp:1128-1145 @ f4bec41):
                // read+clear the reported-murder flag on the target.
                @Override
                public boolean hasBeenMurdered(String id) {
                    return cellBuilder != null && cellBuilder.hasBeenMurderedById(id);
                }

                @Override
                public void clearHasBeenMurdered(String id) {
                    if (cellBuilder != null) {
                        cellBuilder.clearHasBeenMurderedById(id);
                    }
                }

                // Werewolf opcodes (statsextensions.cpp:1163-1199 @ f4bec41).
                @Override
                public boolean isWerewolf(String id) {
                    if (isPlayerRefId(id)) {
                        return playerStats.isWerewolf();
                    }
                    return cellBuilder != null && cellBuilder.actorWerewolf(id);
                }

                @Override
                public void setWerewolf(String id, boolean value) {
                    if (isPlayerRefId(id)) {
                        setPlayerWerewolf(value);
                    } else if (cellBuilder != null) {
                        cellBuilder.setActorWerewolf(id, value);
                    }
                }

                @Override
                public void applyWerewolfAcrobatics(String id) {
                    float value = io.github.jvmmw.actor.WerewolfGmsts
                        .gmstFloat(gmstLookup, "fWerewolfAcrobatics");
                    if (isPlayerRefId(id)) {
                        playerStats.applyWerewolfAcrobatics(value);
                    } else if (cellBuilder != null) {
                        cellBuilder.applyActorWerewolfAcrobatics(id, value);
                    }
                }

                @Override
                public int getWerewolfKills() {
                    return playerStats.getWerewolfKills();
                }

                private DialogueManager.ActorState speaker() {
                    return dialogueManager == null ? null : dialogueManager.actorState();
                }

                private boolean isSpeaker(String id) {
                    DialogueManager.ActorState actor = speaker();
                    return actor != null && id != null && actor.actorId() != null
                        && actor.actorId().equalsIgnoreCase(id);
                }

                @Override
                public boolean isNpc(String id) {
                    // The player is NPC-class upstream, and spawned NPCs
                    // read by record id outside dialogue too; the
                    // speaker checks below stay the dialogue gate.
                    if (isPlayerRefId(id)) {
                        return true;
                    }
                    DialogueManager.ActorState actor = speaker();
                    if (actor != null && actor.isNpc() && isSpeaker(id)) {
                        return true;
                    }
                    return loadedCell != null && id != null
                        && loadedCell.npcs.containsKey(id.toLowerCase(java.util.Locale.ROOT));
                }

                @Override
                public boolean isPlayer(String id) {
                    return "player".equalsIgnoreCase(id);
                }

                @Override
                public int getBaseDisposition(String id) {
                    DialogueManager.ActorState actor = speaker();
                    return actor == null ? 0 : actor.getBaseDisposition();
                }

                @Override
                public void setBaseDisposition(String id, int value) {
                    DialogueManager.ActorState actor = speaker();
                    if (actor != null && isSpeaker(id)) {
                        actor.setBaseDisposition(value);
                    }
                }

                @Override
                public int getDerivedDisposition(String id) {
                    DialogueManager.ActorState actor = speaker();
                    return actor != null && isSpeaker(id) && actor.conditions() != null
                        ? actor.conditions().derivedDisposition() : 0;
                }

                // Faction opcodes (statsextensions.cpp:629-727 @ f4bec41):
                // existence check throws upstream; membership and ranks
                // live on PlayerStats (npcstats.cpp:91-153 @ f4bec41).
                @Override
                public void requireFaction(String factionId) {
                    if (factionRecord(factionId) == null) {
                        throw new IllegalArgumentException("unknown faction: " + factionId);
                    }
                }

                @Override
                public void playerJoinFaction(String factionId) {
                    playerStats.joinFaction(factionId);
                }

                @Override
                public boolean playerInFaction(String factionId) {
                    return playerStats.isInFaction(factionId);
                }

                @Override
                public int getPlayerFactionRank(String factionId) {
                    return playerStats.getFactionRank(factionId);
                }

                @Override
                public void setPlayerFactionRank(String factionId, int rank) {
                    io.github.jvmmw.esm.EsmFaction faction = factionRecord(factionId);
                    playerStats.setFactionRank(factionId, rank,
                        r -> faction != null && r >= 0 && r < faction.ranks.length
                            && !faction.ranks[r].isEmpty());
                }

                // Per-faction reputation + expulsion
                // (statsextensions.cpp:1008 OpPcExpelFaction guard and
                // npcstats.cpp:126-168 @ f4bec41).
                @Override
                public int getPlayerFactionReputation(String factionId) {
                    return playerStats.getFactionReputation(factionId);
                }

                @Override
                public void setPlayerFactionReputation(String factionId, int value) {
                    playerStats.setFactionReputation(factionId, value);
                }

                @Override
                public boolean getPlayerExpelled(String factionId) {
                    return playerStats.getExpelled(factionId);
                }

                @Override
                public void expellPlayer(String factionId) {
                    if (factionId == null || factionId.isEmpty()) {
                        return;
                    }
                    if (playerStats.expell(factionId)) {
                        io.github.jvmmw.esm.EsmFaction faction = factionRecord(factionId);
                        String name = faction != null && faction.name != null && !faction.name.isEmpty()
                            ? faction.name : factionId;
                        messages.messageBox("#{sExpelledMessage}" + name, java.util.List.of());
                    }
                }

                @Override
                public void clearPlayerExpelled(String factionId) {
                    playerStats.clearExpelled(factionId);
                }
            };
            // CellChanged reads a level flag (scene.cpp:920-923 @ f4bec41):
            // set on cell change, cleared after the frame's local+global
            // runs (engine.cpp:257). Every poll in the entry frame reads 1.
            scriptCallbacks.cell = new io.github.jvmmw.mwscript.CellExtensions.Callbacks() {
                @Override
                public boolean hasCellChanged() {
                    return mwCellChanged;
                }
            };
            // Scripted AI (aiextensions.cpp @ f4bec41): stack/query/combat
            // delegate to the mannequin seams. Guards stay literal in the
            // opcodes (isActor && !player; StartCombat found/not-deleted/
            // not-dead at :508-511) — these answers make them truthful.
            // AI settings, detection/LOS, Face and ToggleAI stay inert
            // (ledger rows, batch next29 slice 2).
            scriptCallbacks.ai = new io.github.jvmmw.mwscript.AiExtensions.Callbacks() {
                @Override
                public boolean isActor(String id) {
                    return cellBuilder != null && cellBuilder.hasActorByRefId(id);
                }

                @Override
                public boolean isPlayer(String id) {
                    return "player".equalsIgnoreCase(id);
                }

                @Override
                public void stackAiActivate(String id, String objectId, boolean repeat) {
                    io.github.jvmmw.esm.AiPackage pack = new io.github.jvmmw.esm.AiPackage();
                    pack.kind = io.github.jvmmw.esm.AiPackage.Kind.ACTIVATE;
                    pack.targetId = objectId;
                    pack.repeat = repeat;
                    stackScriptPackage(id, pack);
                }

                @Override
                public void stackAiTravel(String id, float x, float y, float z, boolean repeat) {
                    io.github.jvmmw.esm.AiPackage pack = new io.github.jvmmw.esm.AiPackage();
                    pack.kind = io.github.jvmmw.esm.AiPackage.Kind.TRAVEL;
                    pack.x = x;
                    pack.y = y;
                    pack.z = z;
                    pack.repeat = repeat;
                    stackScriptPackage(id, pack);
                }

                @Override
                public void stackAiEscort(String id, String actorId, String cellId, int duration,
                                          float x, float y, float z, boolean repeat) {
                    io.github.jvmmw.esm.AiPackage pack = new io.github.jvmmw.esm.AiPackage();
                    pack.kind = io.github.jvmmw.esm.AiPackage.Kind.ESCORT;
                    pack.targetId = actorId;
                    pack.cellName = cellId == null ? "" : cellId;
                    pack.duration = duration;
                    pack.x = x;
                    pack.y = y;
                    pack.z = z;
                    pack.repeat = repeat;
                    stackScriptPackage(id, pack);
                }

                @Override
                public void stackAiWander(String id, int range, int duration, int time,
                                          java.util.List<Integer> idleList, boolean repeat) {
                    io.github.jvmmw.esm.AiPackage pack = new io.github.jvmmw.esm.AiPackage();
                    pack.kind = io.github.jvmmw.esm.AiPackage.Kind.WANDER;
                    pack.distance = Math.max(0, range);
                    pack.duration = duration;
                    pack.timeOfDay = time;
                    pack.repeat = repeat;
                    if (idleList != null) {
                        for (int i = 0; i < Math.min(8, idleList.size()); i++) {
                            pack.idle[i] = idleList.get(i);
                        }
                    }
                    stackScriptPackage(id, pack);
                }

                @Override
                public void stackAiFollow(String id, String actorId, String cellId, float duration,
                                          float x, float y, float z, boolean repeat) {
                    io.github.jvmmw.esm.AiPackage pack = new io.github.jvmmw.esm.AiPackage();
                    pack.kind = io.github.jvmmw.esm.AiPackage.Kind.FOLLOW;
                    pack.targetId = actorId;
                    pack.cellName = cellId == null ? "" : cellId;
                    // Upstream stores float hours; the Java package row is
                    // int hours (ESM shape), truncating here (ledger DIFFERS).
                    pack.duration = (int) duration;
                    pack.x = x;
                    pack.y = y;
                    pack.z = z;
                    pack.repeat = repeat;
                    stackScriptPackage(id, pack);
                }

                @Override
                public boolean cellExists(String cellId) {
                    if (cellId == null || cellId.isEmpty() || loadedCell == null) {
                        return false;
                    }
                    return loadedCell.interior
                        ? cellId.equalsIgnoreCase(loadedCell.name)
                        : cellId.equalsIgnoreCase(loadedCell.gridX + "," + loadedCell.gridY);
                }

                @Override
                public boolean isAiPackageDone(String id) {
                    return cellBuilder != null && cellBuilder.aiPackageDone(id);
                }

                @Override
                public int getLastRunTypeId(String id) {
                    return cellBuilder == null ? -1 : cellBuilder.frontAiPackageTypeId(id);
                }

                @Override
                public boolean isDead(String id) {
                    if ("player".equalsIgnoreCase(id)) {
                        return playerVitals.health <= 0f;
                    }
                    return cellBuilder != null && cellBuilder.actorDeadByRefId(id);
                }

                @Override
                public boolean isDeathAnimationFinished(String id) {
                    if ("player".equalsIgnoreCase(id)) {
                        return playerVitals.health <= 0f;
                    }
                    return cellBuilder != null && cellBuilder.actorDeathAnimFinishedByRefId(id);
                }

                @Override
                public String searchActor(String id) {
                    if (id != null && "player".equalsIgnoreCase(id)) {
                        return "player";
                    }
                    return id != null && world.resolveExplicit(id, false) != null ? id : "";
                }

                @Override
                public String getCombatTargetId(String id) {
                    return cellBuilder == null ? "" : cellBuilder.combatTargetId(id);
                }

                @Override
                public boolean isDeleted(String id) {
                    if (loadedCell == null || id == null) {
                        return false;
                    }
                    for (io.github.jvmmw.esm.CellRef ref : loadedCell.refs) {
                        if (ref != null && ref.deleted && id.equalsIgnoreCase(ref.refId)) {
                            return true;
                        }
                    }
                    return false;
                }

                @Override
                public void startCombat(String actorId, String targetId) {
                    if (cellBuilder != null) {
                        cellBuilder.startCombatByIds(actorId, targetId);
                    }
                }

                @Override
                public void stopCombat(String actorId) {
                    if (cellBuilder != null) {
                        cellBuilder.stopCombatById(actorId);
                    }
                }
            };
            // PlaySound (soundextensions.cpp @ f4bec41): SOUN record ->
            // corrected path at decoded volume scaled by the script volume,
            // pitch forwarded. The 3D/loop/say/music surface stays inert (ledger).
            scriptCallbacks.sound = new io.github.jvmmw.mwscript.SoundExtensions.Callbacks() {
                @Override
                public void playSound(String soundId, float volume, float pitch) {
                    if (audio == null || loadedCell == null || soundId == null) {
                        return;
                    }
                    io.github.jvmmw.esm.EsmSound sound = loadedCell.sounds.get(
                        soundId.toLowerCase(java.util.Locale.ROOT));
                    if (sound == null) {
                        return;
                    }
                    audio.playOneShot(
                        io.github.jvmmw.mwscript.SoundExtensions.correctSoundPath(sound.sound),
                        sound.decodedVolume() * volume, 0f, pitch);
                }

                @Override
                public void say(String id, String soundPath) {
                    // OpSay already corrected the path once
                    // (SoundExtensions.java); play as-is, positionally.
                    playVoice(id, soundPath, "player".equalsIgnoreCase(id), true);
                }
            };
            io.github.jvmmw.mwscript.MwScriptLuaDispatch.LuaStateExecutor mwLuaExecutor =
                io.github.jvmmw.mwscript.MwScriptLuaStateExecutor.gated(DebugVars.lua,
                    () -> luaHost == null ? null : luaHost.host());
            mwHost = io.github.jvmmw.mwscript.MwScriptHost.create(luaEsm, mwGlobals, scriptCallbacks, world, mwActivation,
                messages, msg -> {
                    if (firstMwFindFailure(msg)) {
                        Gdx.app.error("MWScript", msg);
                    }
                },
                () -> io.github.jvmmw.mwscript.MwScriptLuaDispatch.route(
                    DebugVars.lua, mwLuaExecutor != null),
                mwLuaExecutor);
            mwHost.setGlobalScriptPtrResolver(new io.github.jvmmw.mwscript.GlobalScripts.PtrResolver() {
                // OpenMW globalscripts.cpp:57-69,86-96 @ f4bec41 over the live
                // cell: by frmr (content file ignored — one content set),
                // by ref id, player identity as the player handle.
                @Override
                public Object getPtrByRefNum(io.github.jvmmw.esm.ItemRefNum refNum) {
                    if (loadedCell == null || refNum == null) {
                        return null;
                    }
                    for (io.github.jvmmw.esm.CellRef ref : loadedCell.refs) {
                        if (ref != null && !ref.deleted && ref.frmr == refNum.index) {
                            return ref;
                        }
                    }
                    return null;
                }

                @Override
                public Object searchPtr(String id, boolean activeOnly) {
                    if (id != null && "player".equalsIgnoreCase(id)) {
                        return playerIdentity;
                    }
                    return id == null ? null : world.resolveExplicit(id, activeOnly);
                }

                @Override
                public boolean isPlayerPtr(Object ptr) {
                    return ptr == playerIdentity;
                }

                @Override
                public String refIdOf(Object ptr) {
                    if (ptr == playerIdentity) {
                        return "player";
                    }
                    return ptr instanceof io.github.jvmmw.esm.CellRef ref ? ref.refId : "";
                }

                @Override
                public io.github.jvmmw.esm.ItemRefNum refNumOf(Object ptr) {
                    // Java cell refs carry frmr only (no FormId): content
                    // file 0, the first content file. A zero frmr (dynamic
                    // placements) saves no refnum — DIFFERS edge.
                    if (ptr instanceof io.github.jvmmw.esm.CellRef ref && ref.frmr != 0) {
                        return new io.github.jvmmw.esm.ItemRefNum(ref.frmr, 0);
                    }
                    return io.github.jvmmw.esm.ItemRefNum.UNSET;
                }
            });
            // Startup globals: 'main' + SSCR ids (globalscripts.cpp:192-218 @ f4bec41).
            mwHost.manager().getGlobalScripts().addStartup();
            dialogueVmRunner = new io.github.jvmmw.mwscript.DialogueScriptRunner(mwHost, world,
                mwHost.dialogueCompilerContext(), this::mwCellKey);
            Gdx.app.log("JVM-MW", "MWScript host ready");
        } catch (Throwable failure) {
            mwHost = null;
            Gdx.app.error("JVM-MW", "MWScript host init failed; scripts disabled", failure);
        }
    }

    /** Game difficulty setting, clamped as OpenMW's sanitizer does (game.hpp:27 @ f4bec41). */
    private int difficultySetting() {
        int d = settingsStore == null ? 0 : settingsStore.getInt("difficulty", "Game");
        return Math.max(-500, Math.min(500, d));
    }

    private float npcFatigueTermOf(EsmNpc npc) {
        return cellBuilder == null || npc == null || npc.id == null
            ? (float) CombatRules.FATIGUE_BASE
            : cellBuilder.npcFatigueTerm(npc.id.toLowerCase(java.util.Locale.ROOT));
    }

    // ---- Crime service (mechanicsmanagerimp.cpp:1147-1610 @ f4bec41) ----

    private static String crimeKey(String id) {
        return id == null ? "" : id.toLowerCase(java.util.Locale.ROOT);
    }

    /** Witness store entry, created on first write ({crimeId=-1, mod=0}). */
    private int[] crimeWitnessEntry(String npcId) {
        return crimeWitnesses.computeIfAbsent(crimeKey(npcId), k -> new int[] {-1, 0});
    }

    /** Stamps a fresh crime id on a witness (guard sighting, reportCrime). */
    private void crimeStampWitness(String npcId) {
        if (npcId == null || npcId.isEmpty()) {
            return;
        }
        crimeWitnessEntry(npcId)[0] = playerStats.getNewCrimeId();
    }

    /** Derived alarmed flag (dialogue Alarmed condition): a stamped, uncalmed witness. */
    private boolean crimeWitnessAlarmed(EsmNpc npc) {
        if (npc == null || npc.id == null) {
            return false;
        }
        int[] w = crimeWitnesses.get(crimeKey(npc.id));
        return w != null && w[0] != -1
            && !io.github.jvmmw.actor.CrimeRules.witnessCalmed(w[0],
                playerStats.getPaidCrimeId());
    }

    /** Live witness crime modifier; the dialogue-time calm zeroes the mod only. */
    private int crimeModFor(EsmNpc npc) {
        if (npc == null || npc.id == null) {
            return 0;
        }
        int[] w = crimeWitnesses.get(crimeKey(npc.id));
        if (w == null) {
            return 0;
        }
        if (io.github.jvmmw.actor.CrimeRules.witnessCalmed(w[0],
                playerStats.getPaidCrimeId())) {
            w[1] = 0;
            return 0;
        }
        return w[1];
    }

    private EsmNpc crimeNpcRecord(String npcId) {
        if (npcId == null || loadedCell == null) {
            return null;
        }
        return loadedCell.npcs.get(crimeKey(npcId));
    }

    /**
     * isAllowedToUse proxy (mechanicsmanagerimp.cpp:896-935 @
     * f4bec41) for the door/container/bed/item refs the crime hooks
     * see: unlocked untrapped doors pass; the tooltip/activator/
     * NPC-state arms have no Java equivalent for these targets;
     * owned and stolen_goods refs fail.
     */
    private boolean crimeAllowedToUse(io.github.jvmmw.esm.CellRef ref) {
        if (ref == null) {
            return true;
        }
        boolean isDoor = false;
        if (cellBuilder != null) {
            for (io.github.jvmmw.render.DoorSwing.Placed p : cellBuilder.doors.doors) {
                if (p.cellRef == ref) {
                    isDoor = true;
                    break;
                }
            }
        }
        if (isDoor && !ref.locked && (ref.trap == null || ref.trap.isEmpty())) {
            return true;
        }
        if (crimeOwned(ref.owner, ref.faction, ref.factionRank, ref.globalVariable)) {
            return false;
        }
        return !"stolen_goods".equalsIgnoreCase(ref.refId == null ? "" : ref.refId);
    }

    /** isOwned (mechanicsmanagerimp.cpp:88-116 @ f4bec41) over owner/faction fields. */
    private boolean crimeOwned(String owner, String faction, int factionRank,
                               String globalVariable) {
        boolean owned = owner != null && !owner.isEmpty()
            && !"player".equalsIgnoreCase(owner);
        boolean factionOwned = false;
        if (faction != null && !faction.isEmpty()) {
            factionOwned = !playerStats.isInFaction(faction)
                || playerStats.getFactionRank(faction) < factionRank;
        }
        if (globalVariable != null && !globalVariable.isEmpty()) {
            float value = scriptGlobals.getOrDefault(
                crimeKey(globalVariable), 0f);
            if (value == 0f && loadedCell != null) {
                value = loadedCell.globals.getOrDefault(crimeKey(globalVariable), 0f);
            }
            if (value != 0f) {
                owned = false;
                factionOwned = false;
            }
        }
        return owned || factionOwned;
    }

    /** SayActor over a witness record (dialoguemanagerimp.cpp:625-664 @ f4bec41). */
    private DialogueManager.SayActor crimeSayActor(EsmNpc npc, boolean knockedDown) {
        DialogueManager.ActorState base = talkActorState(npc);
        return new DialogueManager.SayActor() {
            @Override
            public String actorId() {
                return base.actorId();
            }

            @Override
            public boolean isNpc() {
                return base.isNpc();
            }

            @Override
            public boolean isDead() {
                return base.isDead();
            }

            @Override
            public boolean hasTalkedToPlayer() {
                return base.hasTalkedToPlayer();
            }

            @Override
            public void markTalkedToPlayer() {
                base.markTalkedToPlayer();
            }

            @Override
            public int getBaseDisposition() {
                return base.getBaseDisposition();
            }

            @Override
            public void setBaseDisposition(int value) {
                base.setBaseDisposition(value);
            }

            @Override
            public String actorName() {
                return base.actorName();
            }

            @Override
            public DialogueFilter.Conditions conditions() {
                return base.conditions();
            }

            @Override
            public DialogueDefines.Context definesContext() {
                return base.definesContext();
            }

            @Override
            public int derivedMinusCharm() {
                return base.derivedMinusCharm();
            }

            @Override
            public boolean sayActive() {
                Long at = lastSayMs.get(base.actorId() == null ? ""
                    : base.actorId().toLowerCase(java.util.Locale.ROOT));
                return at != null && System.currentTimeMillis() - at < 3000;
            }

            @Override
            public boolean isSwimming() {
                return cellBuilder != null && cellBuilder.actorSwimmingById(base.actorId());
            }

            @Override
            public boolean knockedDown() {
                return knockedDown;
            }
        };
    }

    /**
     * commitCrime/reportCrime glue (mechanicsmanagerimp.cpp:1147-1517
     * @ f4bec41): gathers witness snapshots around the player (the
     * victim appended beyond the alarm radius), runs the pure
     * outcome, then applies bounty, expulsion, disposition writes,
     * hostility engages, the assault-victim block, and the
     * thief/intruder say lines. Returns the seen verdict
     * (sleepInBed's gate).
     */
    private boolean commitCrime(int type, EsmNpc victim, String factionId, int arg,
                                boolean victimAware) {
        if (!DebugVars.crime) {
            return false;
        }
        String victimId = victim == null || victim.id == null ? null : crimeKey(victim.id);
        io.github.jvmmw.actor.CrimeRules.Gmsts gmsts = crimeGmsts();
        java.util.List<io.github.jvmmw.render.NpcMannequin.CrimeView> views =
            cellBuilder == null ? java.util.List.of()
                : cellBuilder.crimeWitnessViews(io.github.jvmmw.actor.CrimeRules.alarmRadius(gmsts));
        java.util.List<io.github.jvmmw.actor.CrimeRules.WitnessSnap> snaps =
            new java.util.ArrayList<>(views.size() + 1);
        java.util.List<io.github.jvmmw.render.NpcMannequin.CrimeView> aligned =
            new java.util.ArrayList<>(views.size() + 1);
        io.github.jvmmw.render.NpcMannequin.CrimeView victimView = null;
        for (io.github.jvmmw.render.NpcMannequin.CrimeView view : views) {
            boolean isVictim = victimId != null && victimId.equals(view.id());
            if (isVictim) {
                victimView = view;
            }
            boolean canReport = io.github.jvmmw.actor.CrimeRules.canReportCrime(
                false, !view.creature(), view.dead(), view.hostile(),
                view.knockedDown(), view.follower());
            snaps.add(new io.github.jvmmw.actor.CrimeRules.WitnessSnap(
                canReport, isVictim, view.guard(), view.alarm(), view.los(),
                view.awarenessOk(), view.disp(), view.rating(), view.dist()));
            aligned.add(view);
        }
        if (victim != null && victimView == null) {
            snaps.add(new io.github.jvmmw.actor.CrimeRules.WitnessSnap(
                false, true, "guard".equalsIgnoreCase(
                    victim.classId == null ? "" : victim.classId),
                victim.aiAlarm >= 0 ? victim.aiAlarm : 0, false, false,
                dispositionBase(victim), victim.aiFight >= 0 ? victim.aiFight : 0,
                Float.MAX_VALUE));
            aligned.add(null);
        }
        boolean victimIsGuard = victimView != null ? victimView.guard()
            : victim != null && "guard".equalsIgnoreCase(
                victim.classId == null ? "" : victim.classId);
        boolean victimInPursuit = victimView != null && victimView.arrestPending();
        io.github.jvmmw.actor.CrimeRules.ReportOutcome outcome =
            io.github.jvmmw.actor.CrimeRules.reportOutcome(gmsts,
                type, arg, victimAware, victimIsGuard, victimInPursuit, snaps);
        boolean reportRan = outcome.seen()
            || outcome.assaultFallback()
                == io.github.jvmmw.actor.CrimeRules.AssaultFallback.REPORT;
        int reportId = reportRan ? playerStats.getNewCrimeId() : -1;
        // commitCrime witness complaint (:1192-1199): each witness who
        // saw the theft/pickpocket says "thief" before the report.
        if ((type == io.github.jvmmw.actor.CrimeRules.THEFT
                || type == io.github.jvmmw.actor.CrimeRules.PICKPOCKET)
                && dialogueManager != null) {
            for (int i = 0; i < snaps.size(); i++) {
                io.github.jvmmw.actor.CrimeRules.WitnessSnap snap = snaps.get(i);
                boolean saw = (snap.isVictim() && victimAware)
                    || (snap.los() && snap.awarenessOk());
                if (!snap.canReport() || !saw) {
                    continue;
                }
                io.github.jvmmw.render.NpcMannequin.CrimeView view =
                    i < aligned.size() ? aligned.get(i) : null;
                EsmNpc npc = view != null && view.npc() != null ? view.npc() : victim;
                if (npc != null) {
                    dialogueManager.say(crimeSayActor(npc, view != null && view.knockedDown()), "thief");
                }
            }
        }
        if (outcome.reported()) {
            playerStats.setBounty(io.github.jvmmw.actor.CrimeRules.addBounty(
                playerStats.getBounty(), outcome.bountyDelta()));
            // notifyMurder (:1244): stamp the victim for OnMurder scripts.
            if (type == io.github.jvmmw.actor.CrimeRules.MURDER && victimId != null
                    && cellBuilder != null) {
                cellBuilder.setActorMurderedById(victimId);
            }
        }
        if (reportRan) {
            for (int i = 0; i < outcome.witnesses().size() && i < aligned.size(); i++) {
                io.github.jvmmw.actor.CrimeRules.WitnessOutcome wo =
                    outcome.witnesses().get(i);
                io.github.jvmmw.render.NpcMannequin.CrimeView view = aligned.get(i);
                String wid = view != null ? view.id() : victimId;
                if (wid == null) {
                    continue;
                }
                // reportCrime alarm complaint (:1336-1339).
                if (type == io.github.jvmmw.actor.CrimeRules.TRESPASSING
                        && snaps.get(i).alarm() >= 100 && dialogueManager != null) {
                    EsmNpc npc = view != null && view.npc() != null ? view.npc() : victim;
                    if (npc != null) {
                        dialogueManager.say(crimeSayActor(npc, view != null && view.knockedDown()), "intruder");
                    }
                }
                int curDisp = snaps.get(i).disp();
                int clamped = io.github.jvmmw.actor.CrimeRules.clampDisposition(
                    curDisp, wo.rawMod());
                if (wo.branch() == io.github.jvmmw.actor.CrimeRules.DispBranch.PERMANENT
                        && wo.rawMod() != 0) {
                    EsmNpc npc = view != null && view.npc() != null ? view.npc() : victim;
                    actorDispositions.put(wid, dispositionBase(npc) + clamped);
                } else if (wo.branch() == io.github.jvmmw.actor.CrimeRules.DispBranch.MOD
                        && wo.rawMod() != 0) {
                    crimeWitnessEntry(wid)[1] += clamped;
                } else if (wo.branch()
                        == io.github.jvmmw.actor.CrimeRules.DispBranch.ONLY_IF_HOSTILE
                        && wo.engages() && wo.rawMod() != 0) {
                    crimeWitnessEntry(wid)[1] += clamped;
                }
                if (wo.calmApplies()) {
                    crimeWitnessEntry(wid)[0] = reportId;
                }
                if (wo.engages() && cellBuilder != null) {
                    cellBuilder.setActorHostileById(wid);
                }
            }
        }
        // Assault victim block (:1501-1513): inside the reported gate,
        // a victim not already fighting/pursuing starts combat and
        // takes this report's crime id.
        if (outcome.reported() && type == io.github.jvmmw.actor.CrimeRules.ASSAULT
                && victimView != null && !victimView.hostile()
                && !victimView.arrestPending() && victimId != null) {
            if (cellBuilder != null) {
                cellBuilder.setActorHostileById(victimId);
            }
            crimeWitnessEntry(victimId)[0] = reportId;
        }
        if (outcome.reported()) {
            String faction = victim != null && victim.factionId != null
                && !victim.factionId.isEmpty() ? victim.factionId : factionId;
            if (faction != null && !faction.isEmpty()
                    && playerStats.isInFaction(faction)) {
                playerStats.expell(faction);
            }
        }
        if (outcome.assaultFallback()
                == io.github.jvmmw.actor.CrimeRules.AssaultFallback.COMBAT
                && victimId != null && cellBuilder != null) {
            cellBuilder.setActorHostileById(victimId);
        }
        return outcome.seen();
    }

    /** Strike listener (actorAttacked/actorKilled :1519-1610 @ f4bec41). */
    private void crimeOnPlayerHit(String npcId, boolean wasHostile, boolean killed) {
        if (!DebugVars.crime) {
            return;
        }
        EsmNpc victim = crimeNpcRecord(npcId);
        if (victim == null) {
            return;
        }
        if (killed) {
            // mechanicsmanagerimp.cpp:1569-1577 @ f4bec41: a werewolf or
            // vampire victim draws no murder crime gate.
            boolean canCommit = io.github.jvmmw.actor.CrimeRules.canCommitCrimeAgainst(
                true, true, wasHostile, wasHostile, false,
                cellBuilder != null && cellBuilder.actorWerewolf(npcId),
                cellBuilder == null ? 0
                    : (int) cellBuilder.npcEffectAggregate(npcId, MagicRules.EFFECT_VAMPIRISM));
            int[] w = crimeWitnesses.get(crimeKey(npcId));
            boolean crimeIdArm = w != null && w[0] != -1;
            if (canCommit || crimeIdArm) {
                commitCrime(io.github.jvmmw.actor.CrimeRules.MURDER, victim, "", 0,
                    !wasHostile);
            }
            return;
        }
        boolean canCommit = io.github.jvmmw.actor.CrimeRules.canCommitCrimeAgainst(
            true, true, wasHostile, wasHostile, false,
            cellBuilder != null && cellBuilder.actorWerewolf(npcId),
            cellBuilder == null ? 0
                : (int) cellBuilder.npcEffectAggregate(npcId, MagicRules.EFFECT_VAMPIRISM));
        if (canCommit) {
            commitCrime(io.github.jvmmw.actor.CrimeRules.ASSAULT, victim, "", 0, true);
        }
    }

    /** Records a ground-take theft (itemTaken :1133-1144 @ f4bec41, empty-victim arm). */
    private void crimeRecordGroundTake(ItemUnit unit) {
        if (!DebugVars.crime || unit == null || unit.obj == null) {
            return;
        }
        if (!crimeOwned(unit.owner, unit.faction, unit.factionRank, "")) {
            return;
        }
        int count = Math.abs(unit.getCount());
        if (count <= 0) {
            return;
        }
        String ownerId = unit.owner == null ? "" : crimeKey(unit.owner);
        stolenRegistry.computeIfAbsent(unit.recordId, k -> new LinkedHashMap<>())
            .merge(ownerId, count, Integer::sum);
        commitCrime(io.github.jvmmw.actor.CrimeRules.THEFT,
            crimeNpcRecord(unit.owner), unit.faction, count * unit.obj.value, false);
    }

    /** Arrest dialogue: the guard reaches the player, conversation opens. */
    private void crimeArrestDialogue(String guardId) {
        if (!DebugVars.crime) {
            return;
        }
        EsmNpc guard = crimeNpcRecord(guardId);
        if (guard != null) {
            openDialogue(guard);
        }
    }

    /**
     * Paid-calm tick (actors.cpp:1176-1196 @ f4bec41) plus the jail
     * phase-2 handoff (worldimp.cpp:1555-1565). Sole owner of calm
     * clearing: store reset and mannequin calm in the same tick.
     */
    private void tickCrime() {
        int paid = playerStats.getPaidCrimeId();
        for (Map.Entry<String, int[]> entry : crimeWitnesses.entrySet()) {
            int[] w = entry.getValue();
            if (io.github.jvmmw.actor.CrimeRules.witnessCalmed(w[0], paid)) {
                w[1] = 0;
                w[0] = -1;
                if (cellBuilder != null) {
                    cellBuilder.calmActorById(entry.getKey());
                }
            }
        }
        if (jailFlow.nextFrame()) {
            crimeStartJailScreen();
        }
        io.github.jvmmw.debug.CrimeProbe.bind(
            new io.github.jvmmw.debug.CrimeProbe.Snapshot(playerStats.getBounty(),
            playerStats.getCurrentCrimeId(), playerStats.getPaidCrimeId(),
            (int) crimeWitnesses.values().stream().filter(w -> w[0] != -1).count(),
            stolenRegistry.size()));
    }

    /** Jail phase 2 (jailscreen.cpp:36-67 @ f4bec41): next frame after GoToJail. */
    private void crimeStartJailScreen() {
        playerAttackCooldownLeft = 0f;
        // setPlayerDrawStateNothing has no player draw-state seam in
        // Java yet (documented no-op, Slice 3 decision).
        if (uiStack != null && "dialogue".equals(uiStack.currentName())) {
            uiStack.forcePop();
        }
        crimeTeleportToPrison();
        if (jailScreen != null && uiStack != null) {
            if (!"jail".equals(uiStack.currentName())) {
                uiStack.push(jailScreen);
                if (stage != null) {
                    jailScreen.onResize(stage.getWidth(), stage.getHeight());
                }
            }
            jailScreen.run(100);
        }
    }

    /** Closest prisonmarker ref in the loaded cell (worldimp.cpp:3474-3497 @ f4bec41). */
    private io.github.jvmmw.esm.CellRef crimeClosestPrisonMarker() {
        if (loadedCell == null) {
            return null;
        }
        io.github.jvmmw.esm.CellRef best = null;
        double bestD = Double.MAX_VALUE;
        for (io.github.jvmmw.esm.CellRef ref : loadedCell.refs) {
            if (ref == null || !"prisonmarker".equalsIgnoreCase(
                    ref.refId == null ? "" : ref.refId)) {
                continue;
            }
            double dx = ref.pos[0] - eye.x;
            double dy = ref.pos[1] - (-eye.z);
            double d = dx * dx + dy * dy;
            if (d < bestD) {
                bestD = d;
                best = ref;
            }
        }
        return best;
    }

    /** Teleports the player to the closest marker's destination (no fade: documented DIFFERS). */
    private void crimeTeleportToPrison() {
        io.github.jvmmw.esm.CellRef marker = crimeClosestPrisonMarker();
        if (marker == null || marker.destCell == null || marker.destCell.isEmpty()) {
            Gdx.app.log("JVM-MW", "jail: no usable prisonmarker in this cell");
            return;
        }
        if (loadedCell != null && marker.destCell.equalsIgnoreCase(loadedCell.name)) {
            placeEye(marker.destPos, marker.destRot[2]);
            updateLookDir();
        } else {
            System.arraycopy(marker.destPos, 0, doorArrivalPos, 0, 3);
            doorArrivalYaw = marker.destRot[2];
            requestLoad(CELL_PREFIX + marker.destCell, false);
            doorArrival = true;
        }
    }

    /**
     * Confiscates stolen goods to the stolen_goods chest in the
     * closest prisonmarker's destination cell, lock 50
     * (mechanicsmanagerimp.cpp:1058-1087 @ f4bec41). Cross-cell
     * destination deferred with a log line (items stay registered,
     * never silently dropped).
     */
    private void crimeConfiscate() {
        if (!DebugVars.crime || stolenRegistry.isEmpty()) {
            return;
        }
        io.github.jvmmw.esm.CellRef marker = crimeClosestPrisonMarker();
        if (marker == null || marker.destCell == null || marker.destCell.isEmpty()) {
            Gdx.app.log("JVM-MW", "confiscate: no usable prisonmarker in this cell");
            return;
        }
        if (loadedCell == null || !marker.destCell.equalsIgnoreCase(loadedCell.name)) {
            Gdx.app.log("JVM-MW", "confiscate: destination cell not loaded; deferred");
            return;
        }
        ContainerOpen.Placed chest = null;
        if (cellBuilder != null) {
            for (ContainerOpen.Placed p : cellBuilder.containers.containers) {
                if (p.cellRef != null && "stolen_goods".equalsIgnoreCase(
                        p.cellRef.refId == null ? "" : p.cellRef.refId)) {
                    chest = p;
                    break;
                }
            }
        }
        if (chest == null) {
            Gdx.app.log("JVM-MW", "confiscate: no stolen_goods chest in destination cell");
            return;
        }
        Map<String, Integer> moves = io.github.jvmmw.actor.JailFlow.confiscatePlan(
            stolenRegistry);
        for (Map.Entry<String, Integer> move : moves.entrySet()) {
            EsmObject obj = barterObject(move.getKey());
            if (obj == null) {
                continue;
            }
            chest.store.add(new ItemUnit(move.getKey(), obj, move.getValue()),
                move.getValue(), playerMaxCharge());
            stolenRegistry.remove(move.getKey());
        }
        if (chest.cellRef != null) {
            chest.cellRef.lockLevel = 50;
            chest.cellRef.locked = true;
        }
    }

    /** GoToJail phase 1 (worldimp.cpp:3499-3533 @ f4bec41), IN dialogue. */
    private void crimeGoToJail() {
        if (!DebugVars.crime) {
            return;
        }
        jailFlow.phase1(crimeGmsts(), playerStats.getBounty());
        playerStats.setBounty(0);
        playerStats.recordCrimeId();
        crimeConfiscate();
    }

    /**
     * Sentence served (jailscreen.cpp:78-91 @ f4bec41): rest
     * days*24 one-hour ticks, then the jail skill loss and release.
     * skipWorsenings is an explicit no-op: Java has no
     * worsening/disease-timer seam yet (documented DIFFERS).
     */
    private void crimeServeSentence() {
        int days = jailFlow.days();
        boolean wasSleeping = pendingSleeping;
        pendingSleeping = true;
        io.github.jvmmw.ui.WaitDialogScreen.Listener rest = newWaitDialogListener();
        for (int hour = 0; hour < days * 24; hour++) {
            rest.onHourTick(hour + 1, days * 24);
            // The synthetic loop never sees frame ticks, so burn one
            // game hour of effect time by hand (bulk rest path,
            // actors.cpp:1876-1919 @ f4bec41).
            if (cellBuilder != null) {
                cellBuilder.tickPlayerEffects(3600f, playerVitals, playerStats.stats());
            }
        }
        if (cellBuilder != null) {
            cellBuilder.tickActorEffects(days * 24 * 3600f);
        }
        pendingSleeping = wasSleeping;
        // skipWorsenings(days * 24): no worsening timers exist yet.
        crimeJailTimeServed(days);
        jailFlow.finished();
        if (uiStack != null && "jail".equals(uiStack.currentName())) {
            uiStack.forcePop();
        }
    }

    /**
     * Jail skill loss + release lines
     * (playerskillhandlers.lua:57,119-152 @ f4bec41): one random
     * skill per day loses 1 (security/sneak spared). Message text
     * approximates the l10n strings (documented DIFFERS).
     */
    private void crimeJailTimeServed(int days) {
        if (days <= 0) {
            return;
        }
        int[] before = playerStats.skills.clone();
        int[] after = io.github.jvmmw.actor.JailFlow.applyJailSkillLoss(
            before, days, () -> combatRng.nextInt(before.length));
        StringBuilder text = new StringBuilder(
            "You have been released from prison after serving " + days + " day(s).");
        for (int i = 0; i < after.length && i < before.length; i++) {
            if (after[i] != before[i]) {
                playerStats.setSkill(i, after[i]);
                text.append('\n').append(PlayerStats.SKILL_NAMES[i])
                    .append(after[i] < before[i] ? " decreased to " : " increased to ")
                    .append(after[i]);
            }
        }
        queueMessage(text.toString());
    }

    /** Witness records for the v9 save tail (stamped entries only, sorted by id). */
    private java.util.List<io.github.jvmmw.save.WitnessSection.Witness>
            crimeWitnessRecords() {
        java.util.List<io.github.jvmmw.save.WitnessSection.Witness> records =
            new java.util.ArrayList<>();
        for (Map.Entry<String, int[]> entry : crimeWitnesses.entrySet()) {
            if (entry.getValue()[0] != -1) {
                records.add(new io.github.jvmmw.save.WitnessSection.Witness(
                    entry.getKey(), entry.getValue()[0], entry.getValue()[1]));
            }
        }
        records.sort(java.util.Comparator.comparing(
            io.github.jvmmw.save.WitnessSection.Witness::actorId));
        return records;
    }

    /**
     * OpenMW mechanicsmanagerimp.cpp:486-572 @ f4bec41
     * (getDerivedDisposition). Java supplies personality, disease
     * (spell-store instances), drawn weapon (a wielded weapon),
     * charm, and the faction reaction/rank selection
     * (BarterRules.factionTerms over live ranks, expulsion and the
     * FACT-fed reaction store); bounty still reads neutral.
     */
    private int derivedDisposition(EsmNpc npc) {
        return derivedDispositionCalc(npc, true, true);
    }

    /** Unclamped derived disposition minus charm (goodbye commit reading). */
    private int derivedMinusCharm(EsmNpc npc) {
        return derivedDispositionCalc(npc, false, false);
    }

    private int derivedDispositionCalc(EsmNpc npc, boolean includeCharm, boolean clamp) {
        boolean diseased = playerCommonDisease() || playerBlightDisease();
        boolean weaponDrawn = false;
        for (ItemUnit wornUnit : wornUnits.values()) {
            if (wornUnit != null && wornUnit.obj != null && wornUnit.obj.weaponType >= 0) {
                weaponDrawn = true;
                break;
            }
        }
        float charm = !includeCharm || cellBuilder == null || npc == null || npc.id == null ? 0f
            : cellBuilder.npcEffectAggregate(npc.id.toLowerCase(java.util.Locale.ROOT), MagicRules.EFFECT_CHARM);
        String npcFaction = npc == null || npc.factionId == null ? "" : npc.factionId;
        BarterRules.FactionTerms terms = BarterRules.factionTerms(npcFaction,
            playerStats.factionRanks(), playerStats.expelledFactions(),
            other -> dialogueManager == null ? 0
                : dialogueManager.getFactionReaction(npcFaction, other));
        return clamp
            ? BarterRules.derivedDisposition(dispositionBase(npc), crimeModFor(npc), sameRace(npc),
                playerStats.personality(), terms.reaction(), terms.rank(), playerStats.getBounty(), diseased, weaponDrawn, charm)
            : BarterRules.derivedDispositionUnclamped(dispositionBase(npc), crimeModFor(npc), sameRace(npc),
                playerStats.personality(), terms.reaction(), terms.rank(), playerStats.getBounty(), diseased, weaponDrawn, charm);
    }

    // OpenMW mechanicsmanagerimp.cpp:499 @ f4bec41: RefId equality of
    // player and NPC races. The non-empty guard deviates only
    // pre-chargen, when the player race is unset (upstream would
    // compare two empty RefIds as equal).
    private boolean sameRace(EsmNpc npc) {
        return npc != null && npc.race != null && !npc.race.isEmpty()
            && playerIdentity.raceId != null && !playerIdentity.raceId.isEmpty()
            && playerIdentity.raceId.equalsIgnoreCase(npc.race);
    }

    private boolean playerCommonDisease() {
        return playerDiseaseType() == EsmSpell.TYPE_DISEASE;
    }

    private boolean playerBlightDisease() {
        return playerDiseaseType() == EsmSpell.TYPE_BLIGHT;
    }

    private int playerDiseaseType() {
        if (cellBuilder != null && loadedCell != null) {
            for (io.github.jvmmw.actor.EffectInstance inst : cellBuilder.playerEffectsLive()) {
                if (inst != null && inst.spellStore) {
                    EsmSpell spell = loadedCell.spells.get(inst.sourceId);
                    if (spell != null && (spell.type == EsmSpell.TYPE_DISEASE
                        || spell.type == EsmSpell.TYPE_BLIGHT)) {
                        return spell.type;
                    }
                }
            }
        }
        return -1;
    }

    /** Stored disposition for an NPC, else its record byte, else 50. */
    private int dispositionBase(EsmNpc npc) {
        if (npc == null || npc.id == null) {
            return 50;
        }
        Integer stored = actorDispositions.get(npc.id.toLowerCase(java.util.Locale.ROOT));
        if (stored != null) {
            return stored;
        }
        return npc.disposition >= 0 ? npc.disposition : 50;
    }

    /** FACT record for an id from the live cell, else the any-record luaEsm fallback. */
    private io.github.jvmmw.esm.EsmFaction factionRecord(String factionId) {
        if (factionId == null) {
            return null;
        }
        String key = factionId.toLowerCase(java.util.Locale.ROOT);
        io.github.jvmmw.esm.EsmFaction faction = loadedCell == null ? null
            : loadedCell.factions.get(key);
        if (faction == null && luaEsm != null) {
            faction = luaEsm.factions.get(key);
        }
        return faction;
    }

    /** Directed-reaction base copy for the FactionReactionStore (loadfact.cpp:99-104 @ f4bec41). */
    private java.util.Map<String, java.util.Map<String, Integer>> factionReactionBase() {
        java.util.Map<String, java.util.Map<String, Integer>> base = new java.util.LinkedHashMap<>();
        if (loadedCell != null) {
            for (io.github.jvmmw.esm.EsmFaction faction : loadedCell.factions.values()) {
                base.put(faction.id.toLowerCase(java.util.Locale.ROOT),
                    new java.util.LinkedHashMap<>(faction.reactions));
            }
        }
        return base;
    }

    /** Live reputation: stored override, else the record byte clamped at 0 (EsmNpc.reputation -1 = absent). */
    private int reputationOf(String id) {
        if (id == null) {
            return 0;
        }
        if ("player".equalsIgnoreCase(id)) {
            return playerStats.getReputation();
        }
        String key = id.toLowerCase(java.util.Locale.ROOT);
        Integer stored = actorReputations.get(key);
        if (stored != null) {
            return stored;
        }
        if (loadedCell != null) {
            EsmNpc npc = loadedCell.npcs.get(key);
            if (npc != null) {
                return Math.max(0, npc.reputation);
            }
        }
        return 0;
    }

    private void storeDisposition(int value) {
        if (talkNpc == null || talkNpc.id == null) {
            return;
        }
        actorDispositions.put(talkNpc.id.toLowerCase(java.util.Locale.ROOT),
            Math.max(0, Math.min(100, value)));
    }

    /** Harvest learned topics from the live manager into the session set (save/rebuild seam). */
    private void harvestKnownTopics() {
        if (dialogueManager != null) {
            knownTopicIds.addAll(dialogueManager.knownTopics());
        }
    }

    /** Snapshot list of session known topics for the save tail. */
    private java.util.List<String> knownTopicsSnapshot() {
        harvestKnownTopics();
        return new java.util.ArrayList<>(knownTopicIds);
    }

    /** Build (or rebuild for a new cell) the conversation manager and seat it. */
    private void ensureDialogueManager() {
        if (loadedCell == null || dialogue == null) {
            return;
        }
        if (dialogueManager != null && dialogueDialsFor == loadedCell.dials) {
            return;
        }
        harvestKnownTopics();
        if (factionReactionStore == null) {
            factionReactionStore = new FactionReactionStore(factionReactionBase());
            if (pendingFactionReactions != null) {
                factionReactionStore.importOverrides(pendingFactionReactions);
                pendingFactionReactions = null;
            }
        }
        dialogueManager = new DialogueManager(loadedCell.dials,
            factionReactionStore, translationStorage, null, null, null, dialogueVmRunner,
            dialogueEffects, dialogueJournal, dialoguePersuasion,
            () -> combatRng.nextInt(100), () -> false, dialogueSayEffects);
        dialogueManager.setCrimeGmsts(this::crimeGmsts);
        dialogueManager.restoreKnownTopics(knownTopicIds);
        dialogueManager.setCrimeGlobals(() -> playerStats.getBounty(), this::playerGoldNow,
            (name, value) -> {
                scriptGlobals.put(name, value);
                if (mwGlobals != null) {
                    mwGlobals.loadValues(java.util.Map.of(name, value), null);
                }
            });
        dialogueDialsFor = loadedCell.dials;
        dialogue.setProvider(dialogueManager);
    }

    /** Live per-NPC manager state for one conversation. */
    private DialogueManager.ActorState talkActorState(EsmNpc npc) {
        return new DialogueManager.ActorState() {
            @Override
            public String actorId() {
                return npc.id == null ? "" : npc.id;
            }

            @Override
            public boolean hasTalkedToPlayer() {
                return talkedActorIds.contains(actorId().toLowerCase(java.util.Locale.ROOT));
            }

            @Override
            public void markTalkedToPlayer() {
                talkedActorIds.add(actorId().toLowerCase(java.util.Locale.ROOT));
            }

            @Override
            public int getBaseDisposition() {
                return dispositionBase(npc);
            }

            @Override
            public void setBaseDisposition(int value) {
                if (npc.id != null) {
                    actorDispositions.put(npc.id.toLowerCase(java.util.Locale.ROOT), value);
                }
            }

            @Override
            public String actorName() {
                return npc.name == null || npc.name.isEmpty() ? actorId() : npc.name;
            }

            @Override
            public DialogueFilter.Conditions conditions() {
                return talkConditions(npc);
            }

            @Override
            public DialogueDefines.Context definesContext() {
                return talkDefinesContext(npc);
            }

            @Override
            public int derivedMinusCharm() {
                return JvmMwApp.this.derivedMinusCharm(npc);
            }
        };
    }

    /** Creature speaker state (creature.cpp:485-486 @ f4bec41): non-NPC
     *  terms; the manager guards every disposition write behind isNpc. */
    private DialogueManager.ActorState talkActorState(io.github.jvmmw.esm.EsmCreature creature) {
        return new DialogueManager.ActorState() {
            @Override
            public boolean isNpc() {
                return false;
            }

            @Override
            public String actorId() {
                return creature.id == null ? "" : creature.id;
            }

            @Override
            public boolean hasTalkedToPlayer() {
                return talkedActorIds.contains(actorId().toLowerCase(java.util.Locale.ROOT));
            }

            @Override
            public void markTalkedToPlayer() {
                talkedActorIds.add(actorId().toLowerCase(java.util.Locale.ROOT));
            }

            @Override
            public int getBaseDisposition() {
                return 0;
            }

            @Override
            public void setBaseDisposition(int value) {
                // Creature disposition is never stored (manager NPC-guards).
            }

            @Override
            public String actorName() {
                return creature.name == null || creature.name.isEmpty() ? actorId() : creature.name;
            }

            @Override
            public DialogueFilter.Conditions conditions() {
                return talkConditions(creature);
            }

            @Override
            public DialogueDefines.Context definesContext() {
                return talkDefinesContext(creature);
            }

            @Override
            public int derivedMinusCharm() {
                return 0;
            }
        };
    }

    /** Creature filter conditions: actor terms from the record, player
     *  terms shared with the NPC path; race/class/faction stay unset. */
    private DialogueFilter.Conditions talkConditions(io.github.jvmmw.esm.EsmCreature creature) {
        return new DialogueFilter.Conditions() {
            @Override
            public boolean isCreature() {
                return true;
            }

            @Override
            public String actorId() {
                return creature.id == null ? "" : creature.id;
            }

            @Override
            public int actorLevel() {
                return creature.level;
            }

            @Override
            public boolean actorWerewolf() {
                return cellBuilder != null && cellBuilder.actorWerewolf(creature.id);
            }

            @Override
            public int actorReputation() {
                return reputationOf(creature.id);
            }

            @Override
            public int playerReputation() {
                return playerStats.getReputation();
            }

            @Override
            public int playerBounty() {
                return playerStats.getBounty();
            }

            @Override
            public java.util.Map<String, Integer> playerFactionRanks() {
                return playerStats.factionRanks();
            }

            @Override
            public int playerFactionRank(String factionId) {
                return playerStats.getFactionRank(factionId);
            }

            @Override
            public boolean playerExpelled(String factionId) {
                return playerStats.getExpelled(factionId);
            }

            @Override
            public boolean hasFactionRankSkillRequirements(String factionId, int rank) {
                return FactionRankRules.hasSkillRequirements(factionRecord(factionId), rank,
                    playerBaseSkills(), playerBaseAttributes());
            }

            @Override
            public boolean hasFactionRankReputationRequirements(String factionId, int rank) {
                io.github.jvmmw.esm.EsmFaction faction = factionRecord(factionId);
                if (faction == null || rank < 0 || rank >= faction.rankData.length) {
                    return false;
                }
                return playerStats.getFactionReputation(factionId)
                    >= faction.rankData[rank].factReputation;
            }

            @Override
            public int aiSetting(int argument) {
                return switch (argument) {
                    case 0 -> creature.aiHello;
                    case 1 -> creature.aiFight;
                    case 2 -> creature.aiFlee;
                    case 3 -> creature.aiAlarm;
                    default -> 0;
                };
            }

            @Override
            public String actorCellName() {
                return loadedCell == null ? "" : loadedCell.name;
            }

            @Override
            public int playerLevel() {
                return playerStats.level();
            }

            @Override
            public String playerRace() {
                return playerIdentity.raceId == null ? "" : playerIdentity.raceId;
            }

            @Override
            public int playerGender() {
                return playerIdentity.female ? 1 : 0;
            }

            @Override
            public int playerAttribute(int argument) {
                return playerStats.attribute(argument);
            }

            @Override
            public int playerSkill(int argument) {
                return playerStats.skill(argument);
            }

            @Override
            public int playerWerewolfKills() {
                return playerStats.getWerewolfKills();
            }

            @Override
            public boolean playerCommonDisease() {
                return JvmMwApp.this.playerCommonDisease();
            }

            @Override
            public boolean playerBlightDisease() {
                return JvmMwApp.this.playerBlightDisease();
            }

            @Override
            public boolean playerVampire() {
                return cellBuilder != null
                    && cellBuilder.playerEffectAggregate(MagicRules.EFFECT_VAMPIRISM) > 0f;
            }

            @Override
            public float playerHealth() {
                return playerVitals.health;
            }

            @Override
            public float playerMagicka() {
                return playerVitals.magicka;
            }

            @Override
            public float playerFatigue() {
                return playerVitals.fatigue;
            }

            @Override
            public int playerHealthPercent() {
                return playerVitals.baseHealth > 0f
                    ? (int) (100f * playerVitals.health / playerVitals.baseHealth) : 0;
            }

            @Override
            public int journalIndex(String topicId) {
                return journalStages.getOrDefault(topicId.toLowerCase(java.util.Locale.ROOT), 0);
            }

            @Override
            public int inventoryCount(String itemId) {
                return itemId == null ? 0 : playerStore.count(itemId);
            }

            @Override
            public char globalType(String name) {
                String key = name.toLowerCase(java.util.Locale.ROOT);
                return scriptGlobals.containsKey(key)
                    || (loadedCell != null && loadedCell.globals.containsKey(key)) ? 'f' : ' ';
            }

            @Override
            public float globalFloat(String name) {
                String key = name.toLowerCase(java.util.Locale.ROOT);
                Float value = scriptGlobals.get(key);
                if (value == null && loadedCell != null) {
                    value = loadedCell.globals.get(key);
                }
                return value == null ? 0f : value;
            }

            @Override
            public boolean inExteriorOrQuasiExterior() {
                return loadedCell != null && !loadedCell.interior;
            }

            @Override
            public int currentWeather() {
                return currentWeatherCode();
            }

            @Override
            public String playerCellName() {
                return loadedCell == null ? "" : loadedCell.name;
            }

            @Override
            public int actorHealthPercent() {
                if (cellBuilder == null) {
                    return 100;
                }
                io.github.jvmmw.actor.ActorVitals vitals = cellBuilder.actorVitalsByNpcId(creature.id);
                if (vitals == null || vitals.maxHealth() <= 0f) {
                    return 100;
                }
                return (int) (vitals.health / vitals.maxHealth() * 100f);
            }

            @Override
            public int derivedDisposition() {
                return -1;
            }

            @Override
            public boolean detected() {
                return true;
            }

            @Override
            public int factionReaction(String faction1, String faction2) {
                return dialogueManager == null ? 0
                    : dialogueManager.getFactionReaction(faction1, faction2);
            }

            @Override
            public EsmDial findDialogue(String id) {
                return loadedCell == null ? null
                    : loadedCell.dials.get(id.toLowerCase(java.util.Locale.ROOT));
            }
        };
    }

    /** Creature defines context: speaker name plus shared globals. */
    private DialogueDefines.Context talkDefinesContext(io.github.jvmmw.esm.EsmCreature creature) {
        return new DialogueDefines.Context() {
            @Override
            public String getActorName() {
                return creature.name == null ? "" : creature.name;
            }

            @Override
            public int getPCBounty() {
                return playerStats.getBounty();
            }

            @Override
            public String getCurrentCellName() {
                return loadedCell == null ? "" : loadedCell.name;
            }

            @Override
            public List<String> getGlobals() {
                java.util.LinkedHashSet<String> names =
                    new java.util.LinkedHashSet<>(scriptGlobals.keySet());
                if (loadedCell != null) {
                    names.addAll(loadedCell.globals.keySet());
                }
                return new ArrayList<>(names);
            }

            private float globalValue(String name) {
                String key = name.toLowerCase(java.util.Locale.ROOT);
                Float value = scriptGlobals.get(key);
                if (value == null && loadedCell != null) {
                    value = loadedCell.globals.get(key);
                }
                return value == null ? 0f : value;
            }

            @Override
            public char getGlobalType(String name) {
                String key = name.toLowerCase(java.util.Locale.ROOT);
                return scriptGlobals.containsKey(key)
                    || (loadedCell != null && loadedCell.globals.containsKey(key)) ? 'f' : ' ';
            }

            @Override
            public int getGlobalShort(String name) {
                return (int) globalValue(name);
            }

            @Override
            public int getGlobalLong(String name) {
                return (int) globalValue(name);
            }

            @Override
            public float getGlobalFloat(String name) {
                return globalValue(name);
            }
        };
    }

    /** Live filter conditions over current game state (no open-time snapshot). */
    private DialogueFilter.Conditions talkConditions(EsmNpc npc) {
        return new DialogueFilter.Conditions() {
            @Override
            public String actorId() {
                return npc.id == null ? "" : npc.id;
            }

            @Override
            public String actorRace() {
                return npc.race == null ? "" : npc.race;
            }

            @Override
            public String actorClass() {
                return npc.classId == null ? "" : npc.classId;
            }

            @Override
            public String actorFaction() {
                return npc.factionId == null ? "" : npc.factionId;
            }

            @Override
            public int actorGenderCode() {
                return npc.female() ? 0 : 1;
            }

            @Override
            public int actorLevel() {
                return npc.level;
            }

            @Override
            public boolean actorWerewolf() {
                return cellBuilder != null && cellBuilder.actorWerewolf(npc.id);
            }

            @Override
            public int actorReputation() {
                return reputationOf(npc.id);
            }

            @Override
            public int playerReputation() {
                return playerStats.getReputation();
            }

            @Override
            public int playerBounty() {
                return playerStats.getBounty();
            }

            @Override
            public boolean alarmed() {
                return crimeWitnessAlarmed(npc);
            }

            @Override
            public java.util.Map<String, Integer> playerFactionRanks() {
                return playerStats.factionRanks();
            }

            @Override
            public int playerFactionRank(String factionId) {
                return playerStats.getFactionRank(factionId);
            }

            @Override
            public boolean playerExpelled(String factionId) {
                return playerStats.getExpelled(factionId);
            }

            // filter.cpp:688-702 @ f4bec41: favored-attribute bases
            // plus hasSkillsForRank (FactionRankRules).
            @Override
            public boolean hasFactionRankSkillRequirements(String factionId, int rank) {
                return FactionRankRules.hasSkillRequirements(factionRecord(factionId), rank,
                    playerBaseSkills(), playerBaseAttributes());
            }

            // filter.cpp:704-712 @ f4bec41: reputation needed for the
            // rank; upstream .at() throws out of range, Java guards false.
            @Override
            public boolean hasFactionRankReputationRequirements(String factionId, int rank) {
                io.github.jvmmw.esm.EsmFaction faction = factionRecord(factionId);
                if (faction == null || rank < 0 || rank >= faction.rankData.length) {
                    return false;
                }
                return playerStats.getFactionReputation(factionId)
                    >= faction.rankData[rank].factReputation;
            }

            @Override
            public int actorRank() {
                return npc.rank;
            }

            @Override
            public int aiSetting(int argument) {
                return switch (argument) {
                    case 0 -> npc.aiHello;
                    case 1 -> npc.aiFight;
                    case 2 -> npc.aiFlee;
                    case 3 -> npc.aiAlarm;
                    default -> 0;
                };
            }

            @Override
            public String actorCellName() {
                return loadedCell == null ? "" : loadedCell.name;
            }

            @Override
            public int playerLevel() {
                return playerStats.level();
            }

            @Override
            public String playerRace() {
                return playerIdentity.raceId == null ? "" : playerIdentity.raceId;
            }

            // filter.cpp:449 @ f4bec41: 0 male, 1 female.
            @Override
            public int playerGender() {
                return playerIdentity.female ? 1 : 0;
            }

            // filter.cpp getSelectStructInteger: modified values.
            @Override
            public int playerAttribute(int argument) {
                return playerStats.attribute(argument);
            }

            @Override
            public int playerSkill(int argument) {
                return playerStats.skill(argument);
            }

            @Override
            public int playerWerewolfKills() {
                return playerStats.getWerewolfKills();
            }

            @Override
            public boolean playerCommonDisease() {
                return JvmMwApp.this.playerCommonDisease();
            }

            @Override
            public boolean playerBlightDisease() {
                return JvmMwApp.this.playerBlightDisease();
            }

            @Override
            public boolean playerVampire() {
                // filter.cpp:643-650 @ f4bec41 (Function_PcVampire).
                return cellBuilder != null
                    && cellBuilder.playerEffectAggregate(MagicRules.EFFECT_VAMPIRISM) > 0f;
            }

            @Override
            public float playerHealth() {
                return playerVitals.health;
            }

            @Override
            public float playerMagicka() {
                return playerVitals.magicka;
            }

            @Override
            public float playerFatigue() {
                return playerVitals.fatigue;
            }

            @Override
            public int playerHealthPercent() {
                return playerVitals.baseHealth > 0f
                    ? (int) (100f * playerVitals.health / playerVitals.baseHealth) : 0;
            }

            @Override
            public int journalIndex(String topicId) {
                return journalStages.getOrDefault(topicId.toLowerCase(java.util.Locale.ROOT), 0);
            }

            @Override
            public int inventoryCount(String itemId) {
                return itemId == null ? 0 : playerStore.count(itemId);
            }

            @Override
            public char globalType(String name) {
                String key = name.toLowerCase(java.util.Locale.ROOT);
                return scriptGlobals.containsKey(key)
                    || (loadedCell != null && loadedCell.globals.containsKey(key)) ? 'f' : ' ';
            }

            @Override
            public float globalFloat(String name) {
                String key = name.toLowerCase(java.util.Locale.ROOT);
                Float value = scriptGlobals.get(key);
                if (value == null && loadedCell != null) {
                    value = loadedCell.globals.get(key);
                }
                return value == null ? 0f : value;
            }

            @Override
            public boolean inExteriorOrQuasiExterior() {
                return loadedCell != null && !loadedCell.interior;
            }

            // filter.cpp:502-504 @ f4bec41: world script weather id.
            @Override
            public int currentWeather() {
                return currentWeatherCode();
            }

            @Override
            public String playerCellName() {
                return loadedCell == null ? "" : loadedCell.name;
            }

            // filter.cpp:340-344 @ f4bec41: (int)(health ratio * 100);
            // untracked actors read full health (interface default).
            @Override
            public int actorHealthPercent() {
                if (cellBuilder == null) {
                    return 100;
                }
                io.github.jvmmw.actor.ActorVitals vitals = cellBuilder.actorVitalsByNpcId(npc.id);
                if (vitals == null || vitals.maxHealth() <= 0f) {
                    return 100;
                }
                return (int) (vitals.health / vitals.maxHealth() * 100f);
            }

            @Override
            public int derivedDisposition() {
                return JvmMwApp.this.derivedDisposition(npc);
            }

            // OpenMW filter.cpp:660-662 @ f4bec41: Detected is
            // awarenessCheck(player, actor); defaulting it false let
            // Detected==0 greeting INFOs hijack every conversation.
            @Override
            public boolean detected() {
                return cellBuilder == null || cellBuilder.playerDetectedBy(npc);
            }

            @Override
            public int factionReaction(String faction1, String faction2) {
                return dialogueManager == null ? 0
                    : dialogueManager.getFactionReaction(faction1, faction2);
            }

            @Override
            public EsmDial findDialogue(String id) {
                return loadedCell == null ? null
                    : loadedCell.dials.get(id.toLowerCase(java.util.Locale.ROOT));
            }
        };
    }

    /** Defines substitution context over the speaker; player identity arrives with chargen. */
    private DialogueDefines.Context talkDefinesContext(EsmNpc npc) {
        return new DialogueDefines.Context() {
            @Override
            public String getActorName() {
                return npc.name == null ? "" : npc.name;
            }

            @Override
            public String getNPCRace() {
                return npc.race == null ? "" : npc.race;
            }

            @Override
            public String getNPCClass() {
                return npc.classId == null ? "" : npc.classId;
            }

            @Override
            public String getNPCFaction() {
                return npc.factionId == null ? "" : npc.factionId;
            }

            @Override
            public int getPCBounty() {
                return playerStats.getBounty();
            }

            @Override
            public String getCurrentCellName() {
                return loadedCell == null ? "" : loadedCell.name;
            }

            @Override
            public List<String> getGlobals() {
                java.util.LinkedHashSet<String> names =
                    new java.util.LinkedHashSet<>(scriptGlobals.keySet());
                if (loadedCell != null) {
                    names.addAll(loadedCell.globals.keySet());
                }
                return new ArrayList<>(names);
            }

            private float globalValue(String name) {
                String key = name.toLowerCase(java.util.Locale.ROOT);
                Float value = scriptGlobals.get(key);
                if (value == null && loadedCell != null) {
                    value = loadedCell.globals.get(key);
                }
                return value == null ? 0f : value;
            }

            @Override
            public char getGlobalType(String name) {
                String key = name.toLowerCase(java.util.Locale.ROOT);
                return scriptGlobals.containsKey(key)
                    || (loadedCell != null && loadedCell.globals.containsKey(key)) ? 'f' : ' ';
            }

            @Override
            public int getGlobalShort(String name) {
                return (int) globalValue(name);
            }

            @Override
            public int getGlobalLong(String name) {
                return (int) globalValue(name);
            }

            @Override
            public float getGlobalFloat(String name) {
                return globalValue(name);
            }
        };
    }

    /** Goodbye commit, then pop (every dialogue exit path goes here). */
    private void popDialogue() {
        if (dialogueManager != null) {
            dialogueManager.goodbyeSelected();
        }
        if ("dialogue".equals(uiStack.currentName())) {
            uiStack.pop();
        }
    }

    /** Pane services over the NPC record; travel/companion surfaces arrive later. */
    private DialogueWindowScreen.ActorServices talkServices(EsmNpc npc) {
        return new DialogueWindowScreen.ActorServices(npc.services, true,
            CreatureTravelRules.canOfferTravel(npc), false);
    }

    /** Creature services row (creature.cpp:610-613 @ f4bec41); travel is not services-gated. */
    private DialogueWindowScreen.ActorServices talkServices(io.github.jvmmw.esm.EsmCreature creature) {
        return new DialogueWindowScreen.ActorServices(creature.services, false,
            CreatureTravelRules.canOfferTravel(creature), false);
    }

    /**
     * Open talk with an NPC (E). The manager owns greeting search,
     * topic learning, choices, and the disposition triple; the
     * window only renders what the manager emits.
     */
    private void openDialogue(EsmNpc npc) {
        if (dialogue == null || uiStack == null || loadedCell == null || npc == null) {
            return;
        }
        ensureDialogueManager();
        talkNpc = npc;
        talkCreature = null;
        talkActorId = npc.id;
        // Timed merchant gold restock at dialogue open (dialogue.cpp:522 @ f4bec41).
        restockMerchantGold(npc);
        String heading = npc.name == null || npc.name.isEmpty() ? npc.id : npc.name;
        dialogue.openConversation(heading, talkServices(npc), "", "");
        if (dialogueManager != null) {
            dialogueManager.startDialogue(talkActorState(npc), dialogue::addResponse);
            dialogue.updateTopics();
        }
        if (!"dialogue".equals(uiStack.currentName())) {
            uiStack.push(dialogue);
            dialogue.onResize(stage.getWidth(), stage.getHeight());
        }
    }

    /**
     * Open talk with a creature carrier (dialogue.cpp:588-590
     * @ f4bec41): the travel service row only. Creatures have no
     * greeting runs over the creature speaker state (creature.cpp:485-486
     * @ f4bec41); disposition terms stay NPC-guarded in the manager.
     */
    private void openDialogue(io.github.jvmmw.esm.EsmCreature creature) {
        if (dialogue == null || uiStack == null || loadedCell == null || creature == null) {
            return;
        }
        ensureDialogueManager();
        talkNpc = null;
        talkCreature = creature;
        talkActorId = creature.id;
        // Creature gold-pool restock at dialogue open (dialogue.cpp:522,
        // 525-541 @ f4bec41): pool resets to NPDT base gold when due.
        if (creature.id != null && renderer != null && renderer.cycle != null) {
            String poolKey = creature.id.toLowerCase(java.util.Locale.ROOT);
            double delay = io.github.jvmmw.esm.MerchantRestockRules.parseDelayHours(
                gmstFloatOr("fBarterGoldResetDelay",
                    (float) io.github.jvmmw.esm.MerchantRestockRules.BARTER_GOLD_RESET_DELAY_HOURS));
            io.github.jvmmw.esm.CreatureMerchantRules.PoolState pool = creatureGoldPools
                .getOrDefault(poolKey,
                    io.github.jvmmw.esm.CreatureMerchantRules.PoolState.fresh());
            creatureGoldPools.put(poolKey, pool.onDialogueOpen(
                Math.max(0, creature.gold), renderer.cycle.hoursPassed, delay));
        }
        String heading = creature.name == null || creature.name.isEmpty() ? creature.id : creature.name;
        dialogue.openConversation(heading, talkServices(creature), "", "");
        if (dialogueManager != null) {
            dialogueManager.startDialogue(talkActorState(creature), dialogue::addResponse);
            dialogue.updateTopics();
        }
        if (!"dialogue".equals(uiStack.currentName())) {
            uiStack.push(dialogue);
            dialogue.onResize(stage.getWidth(), stage.getHeight());
        }
    }


    /**
     * Opens the pickpocket pane over a living victim's live store
     * (pickpocketitemmodel.cpp:18-55 @ f4bec41) through the shared
     * {@link io.github.jvmmw.esm.PickpocketItemModel}: worn stacks
     * never list, and each other stack hides on a roll against the
     * player's Sneak skill unless the victim is knocked down.
     * False when no spawned actor store backs the record.
     */
    private boolean openPickpocketPane(EsmNpc npc, boolean knockedDownAtOpen) {
        if (cellBuilder == null || npc == null || loot == null || uiStack == null) {
            return false;
        }
        io.github.jvmmw.esm.ContainerStore store = cellBuilder.actorStoreForRefId(npc.id);
        float[] victim = cellBuilder.actorPickpocketStats(npc.id);
        if (store == null || victim == null) {
            return false;
        }
        SceneNode node = cellBuilder.actorNodeForRefId(npc.id);
        ContainerOpen.Placed placed = ContainerOpen.pickpocket(node, npc.id, npc.name, store);
        java.util.List<ItemModel.ItemStack> source = new ArrayList<>();
        for (ItemUnit entry : store.liveEntries()) {
            ItemModel.ItemStack stack = new ItemModel.ItemStack(
                entry.obj, placed, entry.getCount(false), false);
            stack.recordId = entry.recordId;
            stack.type = store.isWornUnit(entry)
                ? ItemModel.ItemStack.Type.Equipped : ItemModel.ItemStack.Type.Normal;
            stack.ref = entry;
            source.add(stack);
        }
        float[] thief = pickpocketThiefStats();
        PickpocketSession session = new PickpocketSession();
        session.victimId = npc.id;
        session.victimRecord = npc;
        session.placed = placed;
        session.model = new io.github.jvmmw.esm.PickpocketItemModel(source,
            new io.github.jvmmw.esm.PickpocketItemModel.Inputs(
                thief[0], thief[1], thief[2], thief[3],
                victim[0], victim[1], victim[2], victim[3]),
            () -> cellBuilder.actorKnockedDown(npc.id),
            !knockedDownAtOpen,
            () -> combatRng.nextInt(100),
            new io.github.jvmmw.esm.PickpocketItemModel.Listener() {
                // commitCrime(player, actor, OT_Pickpocket, RefId(), 0,
                // true) (pickpocketitemmodel.cpp:98,126 @ f4bec41).
                @Override
                public void onCommitCrimePickpocket() {
                    if (DebugVars.crime) {
                        commitCrime(io.github.jvmmw.actor.CrimeRules.PICKPOCKET, npc, "", 0, true);
                    }
                }

                // skillUsageSucceeded(Sneak, Sneak_PickPocket) (cpp:132).
                @Override
                public void onSkillUsageSucceeded() {
                    playerSkillUsed(CombatRules.SKILL_SNEAK,
                        SkillRules.USE_SNEAK_PICK_POCKET, 1f);
                }

                // removeGuiMode(GM_Container) (cpp:100,128); suppressed
                // while the pane close itself is running the finish
                // roll (session already cleared there).
                @Override
                public void onCloseContainer() {
                    if (pickpocketSession != null && uiStack != null
                            && "container".equals(uiStack.currentName())) {
                        uiStack.pop();
                    }
                }
                // onItemTaken stays default: the integrator stamps
                // stolen owners on the moved units after the take.
            });
        pickpocketSession = session;
        openLootPane(placed);
        return true;
    }

    /** Thief roll inputs {agility, luck, sneak} modified plus the fatigue term. */
    private float[] pickpocketThiefStats() {
        return new float[] {
            playerStats.stats().attributes[CombatRules.ATTRIBUTE_AGILITY].getModified(),
            playerStats.stats().attributes[CombatRules.ATTRIBUTE_LUCK].getModified(),
            playerStats.stats().skills[CombatRules.SKILL_SNEAK].getModified(),
            barterPlayerFatigueTerm(),
        };
    }

    private boolean pickpocketPaneOpen() {
        return pickpocketSession != null && lootPlaced == pickpocketSession.placed;
    }

    /** Open the loot pane on a container (E activation). Pushes only once. */
    private void openLootPane(ContainerOpen.Placed opened) {
        lootPlaced = opened;
        // Corpse disease contact (actionopen.cpp:28 @ f4bec41).
        if (cellBuilder != null) {
            cellBuilder.diseaseContactFromCorpse(opened.node);
        }
        lootPlaced.ensureFilled(id -> barterObject(id), playerMaxCharge());
        refreshLootPane();
        // Looting opens the inventory too, under the loot pane, so
        // items drag straight across (pickpocket stays loot-only).
        if (!pickpocketPaneOpen() && inventory != null && !uiStack.isShown(inventory)
                && "-".equals(uiStack.currentName())) {
            openInventoryPane();
        }
        if (!"container".equals(uiStack.currentName())) {
            uiStack.push(loot);
            loot.onResize(stage.getWidth(), stage.getHeight());
        }
        // Loot beside the inventory so items drag straight across.
        if (inventory != null && uiStack.isShown(inventory)) {
            float[] inv = inventory.windowStageRect();
            loot.placeBeside(inv[0], inv[1], inv[2], inv[3], stage.getWidth(), stage.getHeight());
        }
    }

    /** Rebuild the pane's stacks from the open container's current contents. */
    private void refreshLootPane() {
        if (loot == null || lootPlaced == null) {
            return;
        }
        List<ItemModel.ItemStack> stacks = new ArrayList<>();
        boolean pickpocketPane = pickpocketPaneOpen();
        // Pickpocket listing (pickpocketitemmodel.cpp:38-55 @ f4bec41):
        // the model's visible stacks (worn never list, hidden stay
        // hidden), matched back to live entries by unit identity.
        java.util.Set<ItemUnit> visibleRefs = null;
        if (pickpocketPane) {
            visibleRefs = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
            for (ItemModel.ItemStack visible : pickpocketSession.model.visibleItems()) {
                if (visible.ref instanceof ItemUnit unit) {
                    visibleRefs.add(unit);
                }
            }
        }
        for (ItemUnit entry : lootPlaced.store.liveEntries()) {
            if (pickpocketPane && !visibleRefs.contains(entry)) {
                continue;
            }
            ItemModel.ItemStack stack = new ItemModel.ItemStack(entry.obj, lootPlaced, entry.getCount(false), false);
            if (entry.obj == null) {
                stack.recordId = entry.recordId;
            }
            stack.ref = entry;
            stacks.add(stack);
        }
        boolean corpse = !pickpocketPane && lootPlaced.kf == null
            && lootPlaced.title != null && !lootPlaced.title.isEmpty();
        String heading = lootPlaced.title != null && !lootPlaced.title.isEmpty()
            ? lootPlaced.title
            : (cellBuilder == null ? "Container" : cellBuilder.itemName(lootPlaced.refId));
        loot.setPtr(heading, stacks, corpse, corpse, false);
        loot.onResize(stage.getWidth(), stage.getHeight());
    }

    /** Show one status line through the shared message queue. */
    private float gmstFloat(String key, float dflt) {
        if (gmstLookup == null) {
            return dflt;
        }
        Object value = gmstLookup.apply(key);
        return value instanceof Number n ? n.floatValue() : dflt;
    }

    /** GMST string over the retained ESM records, vanilla-probed fallback. */
    private String gmstString(String key, String fallback) {
        if (gmstLookup != null) {
            Object value = gmstLookup.apply(key);
            if (value instanceof String s && !s.isEmpty()) {
                return s;
            }
        }
        return fallback;
    }

    /** Live GMST float, or the vanilla fallback when absent/non-numeric. */
    private float gmstFloatOr(String name, float fallback) {
        if (gmstLookup != null) {
            Object value = gmstLookup.apply(name);
            if (value instanceof Number number) {
                return number.floatValue();
            }
        }
        return fallback;
    }

    /** Persuasion GMSTs read live (mechanicsmanagerimp.cpp:63-69, :632-644 @ f4bec41). */
    private PersuasionRules.Gmsts persuasionGmsts() {
        PersuasionRules.Gmsts vanilla = PersuasionRules.Gmsts.VANILLA;
        return new PersuasionRules.Gmsts(
            gmstFloatOr("fPersonalityMod", vanilla.personalityMod()),
            gmstFloatOr("fLuckMod", vanilla.luckMod()),
            gmstFloatOr("fReputationMod", vanilla.reputationMod()),
            gmstFloatOr("fLevelMod", vanilla.levelMod()),
            gmstFloatOr("fBribe10Mod", vanilla.bribe10Mod()),
            gmstFloatOr("fBribe100Mod", vanilla.bribe100Mod()),
            gmstFloatOr("fBribe1000Mod", vanilla.bribe1000Mod()),
            gmstFloatOr("iPerMinChance", vanilla.perMinChance()),
            gmstFloatOr("iPerMinChange", vanilla.perMinChange()),
            gmstFloatOr("fPerDieRollMult", vanilla.perDieRollMult()),
            gmstFloatOr("fPerTempMult", vanilla.perTempMult()));
    }

    /** World weather script id (World::getCurrentWeatherScriptId @ f4bec41). */
    private int currentWeatherCode() {
        return renderer == null ? 0 : renderer.cycle.weather().current();
    }

    /** Player base skill values by index (rank-requirement checks read BASE). */
    private int[] playerBaseSkills() {
        int[] out = new int[io.github.jvmmw.actor.ActorStats.SKILL_COUNT];
        for (int i = 0; i < out.length; i++) {
            out[i] = (int) playerStats.stats().skills[i].getBase();
        }
        return out;
    }

    /** Player base attribute values by index. */
    private int[] playerBaseAttributes() {
        int[] out = new int[io.github.jvmmw.actor.ActorStats.ATTRIBUTE_COUNT];
        for (int i = 0; i < out.length; i++) {
            out[i] = (int) playerStats.stats().attributes[i].getBase();
        }
        return out;
    }

    /** OpenMW WindowManager::getRestEnabled (windowmanagerimp.cpp:1813-1820 @ f4bec41). */
    private boolean restEnabled() {
        if (!restAllowed && !chargenActive) {
            restAllowed = true;
        }
        return restAllowed;
    }

    /** OpenMW WindowManager::getPlayerSleeping (windowmanagerimp.cpp:1822-1825 @ f4bec41). */
    private boolean playerSleepingNow() {
        return pendingSleeping && uiStack != null && "wait".equals(uiStack.currentName());
    }

    /** OpenMW WaitDialog::wakeUp (waitdialog.cpp:387-395 @ f4bec41). */
    private void wakeUpPlayer() {
        if (waitDialog == null || uiStack == null || !"wait".equals(uiStack.currentName())) {
            return;
        }
        pendingSleeping = false;
        if (waitDialog.interruptArmed()) {
            waitDialog.fireInterrupted();
        } else {
            waitDialog.stopWaiting();
            popWaitDialog();
        }
    }

    /** Opens the level-up menu (waitdialog.cpp:286-289 / EnableLevelupMenu @ f4bec41). */
    private void openLevelUpMenu() {
        if (levelUpScreen == null || uiStack == null || uiStack.containsMode("levelup")) {
            return;
        }
        int[] multipliers = new int[8];
        for (int i = 0; i < multipliers.length; i++) {
            multipliers[i] = SkillRules.levelUpAttributeMultiplier(
                playerStats.skillIncreasesForAttribute(i));
        }
        levelUpScreen.show(PlayerStats.ATTRIBUTE_NAMES,
            playerStats.attributes.clone(), multipliers);
        pushService(levelUpScreen);
    }

    // OpenMW waitdialog.cpp:87-116 @ f4bec41 (setPtr gate).
    private void openWaitDialog(String bedId) {
        if (waitDialog == null || uiStack == null || isLoading() || !restEnabled()) {
            return;
        }
        boolean hasBed = bedId != null && !bedId.isEmpty();
        // mechanicsmanagerimp.cpp:939-943 @ f4bec41 (sleepInBed): a
        // werewolf cannot use a bed at all.
        if (hasBed && playerStats.isWerewolf()) {
            queueMessage("#{sWerewolfRefusal}");
            return;
        }
        // World::canRest components (worldimp.cpp:2264-2293 @ f4bec41):
        // underwater or walking on water; not on solid ground or
        // flying; enemies nearby; cell allows sleep and not werewolf.
        boolean walkingOnWater = loadedCell != null && loadedCell.hasWater
            && cellBuilder != null
            && cellBuilder.playerEffectAggregate(MagicRules.EFFECT_WATER_WALKING) > 0
            && !playerSwimmingFeet();
        boolean underwater = WaterMesh.eyeBelow(eye.y) || walkingOnWater;
        boolean levitating = cellBuilder != null
            && cellBuilder.playerEffectAggregate(MagicRules.EFFECT_LEVITATE) > 0;
        boolean inAir = !BulletWorld.onGround || levitating;
        io.github.jvmmw.actor.RestGate.Decision decision = io.github.jvmmw.actor.RestGate.decide(
            underwater, inAir, hasBed, enemiesNearby(),
            (loadedCell == null || !loadedCell.noSleep) && !playerStats.isWerewolf());
        if (!decision.allowed()) {
            for (String message : decision.messages()) {
                queueMessage(message);
            }
            return;
        }
        pendingSleeping = decision.sleeping();
        waitDialog.setHealedButtonVisible(pendingSleeping && !playerPoolsFull());
        if (!"wait".equals(uiStack.currentName())) {
            uiStack.push(waitDialog);
            if (stage != null) {
                waitDialog.onResize(stage.getWidth(), stage.getHeight());
            }
        }
        waitDialog.show(restDateLine());
    }

    private boolean playerPoolsFull() {
        return playerVitals == null
            || (playerVitals.health >= playerVitals.maxHealth()
                && playerVitals.magicka >= playerVitals.maxMagicka());
    }

    private String restDateLine() {
        io.github.jvmmw.world.CalendarGlobals.Snapshot s =
            io.github.jvmmw.world.CalendarGlobals.Snapshot.of(calendar);
        return s.day() + "/" + (s.month() + 1) + "/" + s.year() + " " + (int) s.gameHour() + ":00";
    }

    /** Creature list armed by the current sleep roll (waitdialog.cpp:224 @ f4bec41). */
    private String interruptCreatureList = "";

    // OpenMW waitdialog.cpp:201-229 @ f4bec41: exterior sleeping in a
    // region with a sleep list rolls rollDice(hours) < fSleepRandMod *
    // hours; the wake lands at hours - int(fSleepRestMod * hours).
    private int restInterruptAt(int hours) {
        interruptCreatureList = "";
        if (!pendingSleeping || loadedCell == null || loadedCell.interior
                || loadedCell.region == null || loadedCell.region.isEmpty()
                || renderer == null || hours <= 0) {
            return -1;
        }
        String list = renderer.cycle.regions().sleepListFor(loadedCell.region);
        if (list.isEmpty()) {
            return -1;
        }
        int roll = renderer.cycle.weather().rng().nextInt(hours);
        int at = io.github.jvmmw.actor.RestRules.interruptAtFor(hours, roll,
            gmstFloat("fSleepRandMod", 0f), gmstFloat("fSleepRestMod", 0f), true);
        if (at >= 0) {
            interruptCreatureList = list;
        }
        return at;
    }

    private void popWaitDialog() {
        if (uiStack != null && "wait".equals(uiStack.currentName())) {
            uiStack.forcePop();
        }
    }

    /**
     * One hour of player rest restore (actors.cpp:843-911 @ f4bec41):
     * health/magicka only when sleeping, fatigue either way. Shared
     * by the wait tick and the trainer's rest(2, false).
     */
    private void restorePlayerRestHour(boolean sleeping) {
        float endurance = playerStats.attribute(io.github.jvmmw.actor.PlayerStats.ATTRIBUTE_ENDURANCE);
        float intelligence = playerStats.attribute(io.github.jvmmw.actor.PlayerStats.ATTRIBUTE_INTELLIGENCE);
        float enc = 0f;
        if (cellBuilder != null) {
            float carried = playerStore.getWeight();
            float burdened = MovementRules.encumbrance(carried,
                cellBuilder.playerEffectAggregate(MagicRules.EFFECT_FEATHER),
                cellBuilder.playerEffectAggregate(MagicRules.EFFECT_BURDEN));
            float capacity = MovementRules.capacity(movementGmsts(),
                playerStats.attribute(CombatRules.ATTRIBUTE_STRENGTH));
            enc = MovementRules.normalizedEncumbrance(burdened, capacity);
        }
        // Stunted magicka: rate from the live effect duration at the
        // game time scale (actors.cpp:860-879 @ f4bec41).
        float stuntedMagnitude = cellBuilder == null ? 0f
            : cellBuilder.playerEffectAggregate(MagicRules.EFFECT_STUNTED_MAGICKA);
        double restoreHours = io.github.jvmmw.actor.StuntedMagickaDuration.magickaRestoreHours(
            stuntedMagnitude,
            io.github.jvmmw.actor.StuntedMagickaDuration.stuntedDuration(
                cellBuilder == null ? java.util.List.of() : cellBuilder.playerEffectsLive()),
            calendar.getGameTimeScale());
        io.github.jvmmw.actor.RestRules.restoreOneHour(playerVitals, endurance, intelligence,
            gmstFloat("frestmagicmult", 0f), enc,
            gmstFloat("ffatiguereturnbase", 0f), gmstFloat("ffatiguereturnmult", 0f),
            gmstFloat("fendfatiguemult", 0f), sleeping, restoreHours);
    }

    /** Bulk rest for every loaded actor (batch next31 slice 7). */
    private void restLoadedActors(float hours, boolean sleep) {
        if (cellBuilder != null) {
            cellBuilder.restLoadedActors(hours, sleep,
                    gmstFloat("frestmagicmult", 0f), gmstFloat("ffatiguereturnbase", 0f),
                    gmstFloat("ffatiguereturnmult", 0f), gmstFloat("fendfatiguemult", 0f),
                    calendar.getGameTimeScale());
        }
    }

    private io.github.jvmmw.ui.WaitDialogScreen.Listener newWaitDialogListener() {
        return new io.github.jvmmw.ui.WaitDialogScreen.Listener() {
            @Override
            public void onWait(int hours) {
                // OpenMW waitdialog.cpp:189-195 @ f4bec41: autosave first,
                // before the advancer starts; never in the per-hour tick.
                autosaveNow();
                waitDialog.startWaiting(hours, restInterruptAt(hours));
            }

            @Override
            public void onWaitUntilHealed() {
                if (!pendingSleeping || playerPoolsFull()) {
                    return;
                }
                int hours = io.github.jvmmw.actor.RestRules.hoursToRest(playerVitals,
                    playerStats.attribute(io.github.jvmmw.actor.PlayerStats.ATTRIBUTE_ENDURANCE),
                    playerStats.attribute(io.github.jvmmw.actor.PlayerStats.ATTRIBUTE_INTELLIGENCE),
                    gmstFloat("frestmagicmult", 0f),
                    cellBuilder != null && cellBuilder.playerEffectAggregate(
                        MagicRules.EFFECT_STUNTED_MAGICKA) > 0);
                autosaveNow();
                waitDialog.startWaiting(hours, restInterruptAt(hours));
            }

            // OpenMW waitdialog.cpp:258-267 @ f4bec41: rest(1) then advanceTime(1) per hour.
            @Override
            public void onHourTick(int currentHour, int totalHours) {
                restorePlayerRestHour(pendingSleeping);
                restLoadedActors(1f, pendingSleeping);
                io.github.jvmmw.world.CalendarGlobals.advance(calendar, renderer.cycle, scriptGlobals, 1.0);
                renderer.cycle.fastForwardWeather();
                if (playerVitals.dead()) {
                    waitDialog.stopWaiting();
                    popWaitDialog();
                }
            }

            @Override
            public void onFinished() {
                // OpenMW waitdialog.cpp:286-289 @ f4bec41: finishing closes
                // the wait dialog, then the level-up dialog opens when the
                // progress total is met (GMST iLevelUpTotal, else the
                // SkillRules default of 10).
                if (uiStack != null && "wait".equals(uiStack.currentName())) {
                    uiStack.pop();
                }
                int levelUpTotal = (int) gmstFloat("iLevelUpTotal", SkillRules.LEVEL_UP_TOTAL);
                if (pendingSleeping && playerStats.levelProgress() >= levelUpTotal) {
                    openLevelUpMenu();
                }
            }

            @Override
            public void onInterrupted() {
                queueMessage("#{sSleepInterrupt}");
                // OpenMW waitdialog.cpp:269-274 @ f4bec41: the creature
                // comes 220 units ahead (worldimp.cpp:3579-3595), count
                // 1 + rollDice(iNumberCreatures).
                if (cellBuilder != null && !interruptCreatureList.isEmpty()) {
                    java.util.Random rng = renderer.cycle.weather().rng();
                    int maxCreatures = Math.max(1, (int) gmstFloat("iNumberCreatures", 1f));
                    int count = 1 + rng.nextInt(maxCreatures);
                    float dirX = lookDir.x;
                    float dirY = -lookDir.z;
                    float len = (float) Math.sqrt(dirX * dirX + dirY * dirY);
                    if (len < 1e-4f) {
                        dirX = 0f;
                        dirY = 1f;
                    } else {
                        dirX /= len;
                        dirY /= len;
                    }
                    cellBuilder.spawnRandomCreature(interruptCreatureList, count,
                            eye.x, -eye.z, eye.y - EYE_HEIGHT, dirX, dirY,
                            playerStats.level(), rng);
                    interruptCreatureList = "";
                }
                popWaitDialog();
            }
        };
    }

    private void queueMessage(String text) {
        if (messageQueue == null || text == null || text.isEmpty()) {
            return;
        }
        // Raw #{key} texts resolve through the GMST table instead of
        // showing the bare key name.
        String shown = resolveMessageTags(text);
        messageQueue.createMessageBox(shown);
    }

    /** Replaces every {@code #{key}} token with its GMST string (key itself when absent). */
    private String resolveMessageTags(String text) {
        if (!text.contains("#{")) {
            return text;
        }
        StringBuilder out = new StringBuilder(text.length());
        int i = 0;
        while (i < text.length()) {
            int open = text.indexOf("#{", i);
            if (open < 0) {
                out.append(text, i, text.length());
                break;
            }
            int close = text.indexOf('}', open + 2);
            if (close < 0) {
                out.append(text, i, text.length());
                break;
            }
            out.append(text, i, open);
            String key = text.substring(open + 2, close);
            out.append(gmstString(key, key));
            i = close + 1;
        }
        return out.toString();
    }

    /** Combat one-shot resolved upstream-style; flat playback (no pitch or distance yet). */
    private void playCombatSound(EsmObject weapon, io.github.jvmmw.esm.CombatSoundRules.Kind kind,
                                 boolean bareHands, boolean healthDamage, EsmObject shield) {
        if (loadedCell == null || audio == null) {
            return;
        }
        String soundId = io.github.jvmmw.esm.CombatSoundRules.resolve(weapon, kind, bareHands,
            playerStats.isWerewolf(), healthDamage, shield, loadedCell.sounds, combatRng);
        if (soundId != null && !soundId.isEmpty()) {
            playUiSound(soundId);
        }
    }

    /**
     * Positional one-shot at a TES source point (door/container
     * gate sounds, trap attempts): the SOUN row's decoded ranges
     * give the distance gain and the listener facing gives the
     * pan, mirroring the combat positional plays. Past the
     * record's max distance the play is silent.
     */
    private void playPositionalSound(io.github.jvmmw.esm.EsmSound sound,
                                     double sx, double sy, double sz) {
        if (audio == null || sound == null) {
            return;
        }
        float minDistance = io.github.jvmmw.esm.CombatSoundRules.decodedMinDistance(
            sound, audioGmst("faudiodefaultmindistance",
                io.github.jvmmw.esm.CombatSoundRules.FALLBACK_MIN_DISTANCE));
        float maxDistance = io.github.jvmmw.esm.CombatSoundRules.decodedMaxDistance(
            sound, audioGmst("faudiodefaultmaxdistance",
                io.github.jvmmw.esm.CombatSoundRules.FALLBACK_MAX_DISTANCE), minDistance);
        double lx = eye.x;
        double ly = -eye.z;
        double lz = eye.y - EYE_HEIGHT;
        double dx = sx - lx;
        double dy = sy - ly;
        double dz = sz - lz;
        float gain = io.github.jvmmw.esm.CombatSoundRules.distanceGain(
            Math.sqrt(dx * dx + dy * dy + dz * dz), minDistance, maxDistance);
        if (gain <= 0f) {
            return;
        }
        float pan = camera == null ? 0f
            : io.github.jvmmw.esm.CombatSoundRules.panFor(
                lx, ly, camera.direction.x, -camera.direction.z, sx, sy);
        audio.playOneShot(
            io.github.jvmmw.mwscript.SoundExtensions.correctSoundPath(sound.sound),
            sound.decodedVolume() * gain, pan, 1f);
    }

    private float ambientRegionTimer;
    private final java.util.Random ambientRng = new java.util.Random();

    /** Ambient mix (Batch AJ + near-water seam): weather
     *  ambient/rain loops, the underwater loop, timed region
     *  one-shots, and the terrain-sampled near-water loop. */
    private void driveAmbientMix(float dt, boolean interior, boolean underwater) {
        if (audio == null || loadedCell == null || renderer == null || renderer.cycle == null) {
            return;
        }
        io.github.jvmmw.render.WeatherState weather = renderer.cycle.weather();
        io.github.jvmmw.render.WeatherTable table = weather.table();
        io.github.jvmmw.render.WeatherTable.Row cur = table.row(weather.current());
        boolean exterior = !interior;
        io.github.jvmmw.esm.AmbientMixRules.LoopIds curIds =
            new io.github.jvmmw.esm.AmbientMixRules.LoopIds(
                cur.ambientLoopSoundId, cur.rainLoopSoundId);
        io.github.jvmmw.esm.AmbientMixRules.LoopIds nextIds = null;
        float threshold = io.github.jvmmw.esm.AmbientMixRules.FALLBACK_RAIN_THRESHOLD;
        if (weather.next() >= 0) {
            io.github.jvmmw.render.WeatherTable.Row nxt = table.row(weather.next());
            nextIds = new io.github.jvmmw.esm.AmbientMixRules.LoopIds(
                nxt.ambientLoopSoundId, nxt.rainLoopSoundId);
            threshold = nxt.rainThreshold;
        }
        io.github.jvmmw.esm.AmbientMixRules.WeatherDecision decision =
            io.github.jvmmw.esm.AmbientMixRules.weatherLoops(exterior, curIds, nextIds,
                weather.blendFactor(), threshold);
        updateAmbientLoop("weatherAmbient", decision.ambientId(), decision.volume());
        updateAmbientLoop("weatherRain", decision.rainId(), decision.volume());
        updateAmbientLoop("underwater",
            io.github.jvmmw.esm.AmbientMixRules.underwaterLoop(underwater), 1f);
        // Near-water loop: upstream samples the terrain grid only
        // within the outdoor tolerance (watersoundupdater.cpp:41-64
        // @ f4bec41); the sampled count feeds nearWater, and a 0
        // volume stops the voice through updateAmbientLoop.
        float nearWaterDist = io.github.jvmmw.esm.AmbientMixRules.nearWaterDist(
            loadedCell.waterLevel, eye.y);
        int nearWaterRadius = fallbackMap.getInt("Water_NearWaterRadius");
        if (nearWaterRadius <= 0) {
            nearWaterRadius = io.github.jvmmw.esm.AmbientMixRules.DEFAULT_NEAR_WATER_RADIUS;
        }
        int nearWaterPoints = fallbackMap.getInt("Water_NearWaterPoints");
        if (nearWaterPoints <= 0) {
            nearWaterPoints = io.github.jvmmw.esm.AmbientMixRules.DEFAULT_NEAR_WATER_POINTS;
        }
        float nearWaterIndoorTol = io.github.jvmmw.fallback.FallbackMap.f(
            "Water_NearWaterIndoorTolerance",
            io.github.jvmmw.esm.AmbientMixRules.DEFAULT_NEAR_WATER_INDOOR_TOLERANCE);
        float nearWaterOutdoorTol = io.github.jvmmw.fallback.FallbackMap.f(
            "Water_NearWaterOutdoorTolerance",
            io.github.jvmmw.esm.AmbientMixRules.DEFAULT_NEAR_WATER_OUTDOOR_TOLERANCE);
        int nearWaterUnderwaterPoints = 0;
        if (exterior && loadedCell.hasWater && !underwater && nearWaterPoints > 1
                && nearWaterDist < nearWaterOutdoorTol) {
            java.util.Map<Long, io.github.jvmmw.esm.LandRecord> landsByGrid =
                io.github.jvmmw.render.LandMesh.indexLands(loadedCell.lands);
            nearWaterUnderwaterPoints = io.github.jvmmw.esm.AmbientMixRules.countSubmergedPoints(
                eye.x, -eye.z, nearWaterRadius, nearWaterPoints,
                (tesX, tesY) -> io.github.jvmmw.render.LandMesh.heightAtTes(landsByGrid, tesX, tesY));
        }
        io.github.jvmmw.esm.AmbientMixRules.NearWater nearWater =
            io.github.jvmmw.esm.AmbientMixRules.nearWater(
                exterior, underwater, loadedCell.hasWater, nearWaterDist,
                nearWaterUnderwaterPoints, nearWaterPoints,
                nearWaterIndoorTol, nearWaterOutdoorTol,
                fallbackMap.getString("Water_NearWaterIndoorID"),
                fallbackMap.getString("Water_NearWaterOutdoorID"));
        updateAmbientLoop("nearWater", nearWater.soundId(), nearWater.volume());
        io.github.jvmmw.esm.RegionData region = loadedCell.region == null
            || loadedCell.region.isEmpty() || loadedCell.regions == null ? null
            : loadedCell.regions.get(loadedCell.region.toLowerCase(java.util.Locale.ROOT));
        if (exterior && region != null && !region.sounds.isEmpty()) {
            ambientRegionTimer -= dt;
            if (ambientRegionTimer <= 0f) {
                ambientRegionTimer = io.github.jvmmw.esm.AmbientMixRules.nextEnvDelay(
                    io.github.jvmmw.fallback.FallbackMap.f(
                        "Weather_Minimum_Time_Between_Environmental_Sounds", 1f),
                    io.github.jvmmw.fallback.FallbackMap.f(
                        "Weather_Maximum_Time_Between_Environmental_Sounds", 5f),
                    ambientRng);
                String pick = io.github.jvmmw.esm.AmbientMixRules.pickRegionSound(
                    region.sounds, ambientRng);
                if (pick != null && !pick.isEmpty()) {
                    io.github.jvmmw.esm.EsmSound sound = loadedCell.sounds.get(
                        pick.toLowerCase(java.util.Locale.ROOT));
                    if (sound != null) {
                        audio.playOneShot(
                            io.github.jvmmw.mwscript.SoundExtensions.correctSoundPath(sound.sound),
                            sound.decodedVolume() * DebugVars.ambientVolume, 0f, 1f);
                    }
                }
            }
        }
    }

    private void updateAmbientLoop(String key, String soundId, float volumeScale) {
        io.github.jvmmw.esm.EsmSound sound = soundId == null || soundId.isEmpty()
            || loadedCell == null ? null
            : loadedCell.sounds.get(soundId.toLowerCase(java.util.Locale.ROOT));
        if (sound == null) {
            audio.updateLoop(key, "", 0f, 0f);
            return;
        }
        audio.updateLoop(key,
            io.github.jvmmw.mwscript.SoundExtensions.correctSoundPath(sound.sound),
            sound.decodedVolume() * DebugVars.ambientVolume * volumeScale, 0f);
    }

    /** Positional voice play (dialoguemanagerimp.cpp:657-658 @ f4bec41):
     *  the INFO SNAM filename at the actor over the voice GMST ranges.
     *  Script Say paths arrive already corrected once and pass
     *  alreadyCorrected; dialogue say paths arrive raw. */
    private void playVoice(String actorId, String soundPath, boolean playerActor,
            boolean alreadyCorrected) {
        if (audio == null || loadedCell == null || soundPath == null || soundPath.isEmpty()) {
            return;
        }
        double lx = eye.x;
        double ly = -eye.z;
        double lz = eye.y - EYE_HEIGHT;
        double ax = lx;
        double ay = ly;
        double az = lz;
        if (!playerActor && actorId != null) {
            for (io.github.jvmmw.esm.CellRef ref : loadedCell.refs) {
                if (!ref.deleted && actorId.equalsIgnoreCase(ref.refId)) {
                    ax = ref.pos[0];
                    ay = ref.pos[1];
                    az = ref.pos[2];
                    break;
                }
            }
        }
        io.github.jvmmw.esm.VoiceRules.VoicePlay play =
            io.github.jvmmw.esm.VoiceRules.resolvePositionalVoice(soundPath, playerActor,
                lx, ly, lz,
                camera == null ? 1 : camera.direction.x,
                camera == null ? 0 : -camera.direction.z,
                ax, ay, az,
                audioGmst("faudiovoicedefaultmindistance",
                    io.github.jvmmw.esm.CombatSoundRules.FALLBACK_MIN_DISTANCE),
                audioGmst("faudiovoicedefaultmaxdistance",
                    io.github.jvmmw.esm.CombatSoundRules.FALLBACK_MAX_DISTANCE),
                audioGmst("faudiomindistancemult", 1f),
                audioGmst("faudiomaxdistancemult", 1f));
        if (play.audible()) {
            audio.playOneShot(alreadyCorrected ? play.path()
                : io.github.jvmmw.mwscript.SoundExtensions.correctSoundPath(play.path()),
                play.gain(), play.pan(), play.pitch());
        }
    }

    private float audioGmst(String id, float fallback) {
        Object v = loadedCell == null ? null : loadedCell.gmsts.get(id);
        return v instanceof Number n ? n.floatValue() : fallback;
    }

    /** WindowManager::playSound one-shot (SOUN record to file at decoded volume). */
    private void playUiSound(String soundId) {
        if (audio == null || loadedCell == null || soundId == null) {
            return;
        }
        io.github.jvmmw.esm.EsmSound sound = loadedCell.sounds.get(
            soundId.toLowerCase(java.util.Locale.ROOT));
        if (sound == null) {
            return;
        }
        audio.playOneShot(io.github.jvmmw.mwscript.SoundExtensions.correctSoundPath(sound.sound),
            sound.decodedVolume());
    }

    /** The store entry behind a pane stack (carried on stack.ref, else by record id). */
    private ItemUnit containerEntryOf(ItemModel.ItemStack stack) {
        if (lootPlaced == null || stack == null) {
            return null;
        }
        if (stack.ref instanceof ItemUnit) {
            return (ItemUnit) stack.ref;
        }
        for (ItemUnit entry : lootPlaced.store.liveEntries()) {
            if (entry.recordId != null && entry.recordId.equalsIgnoreCase(stack.recordId)) {
                return entry;
            }
        }
        return null;
    }

    /** Enchantment max-charge view over the loaded cell's enchants. */
    private ContainerStore.EnchantChargeOf playerMaxCharge() {
        return unit -> {
            if (loadedCell == null || unit == null) {
                return 0f;
            }
            io.github.jvmmw.esm.EsmEnchantment ench = loadedCell.enchants.get(unit.recordId);
            return ench == null ? 0f : ench.charge;
        };
    }

    private void takeFromContainer(ItemModel.ItemStack stack, int count) {
        if (stack == null) {
            return;
        }
        ItemUnit entry = containerEntryOf(stack);
        if (entry == null) {
            return;
        }
        // Pickpocket take (pickpocketitemmodel.cpp:57-92 @ f4bec41):
        // the model rolls detection first (listener commits the
        // crime, trains Sneak, and closes the pane on detection);
        // a clean take then moves and stamps the victim as owner.
        boolean pickpocketTake = pickpocketPaneOpen();
        if (pickpocketTake) {
            ItemModel.ItemStack paneStack = new ItemModel.ItemStack(
                entry.obj, lootPlaced, entry.getCount(false), false);
            paneStack.recordId = entry.recordId;
            paneStack.ref = entry;
            if (!pickpocketSession.model.onTakeItem(paneStack, count)) {
                return;
            }
        }
        for (ItemUnit unit : ContainerOpen.take(lootPlaced, entry, count)) {
            int n = unit.getCount();
            if (n != 0) {
                if (pickpocketTake) {
                    unit.owner = pickpocketSession.victimId;
                    crimeRecordGroundTake(unit);
                } else {
                    // Loot-pane theft (itemTaken :1133-1144 @ f4bec41):
                    // owned container/corpse contents record theft with
                    // the pane's owner stamped on the moved units.
                    stampLootOwner(unit);
                    crimeRecordGroundTake(unit);
                }
                playerStore.add(unit, n, playerMaxCharge());
                // Corpse panes hold a copy store: sync the dead actor's
                // worn visuals (armor slot/weapon dressing) with the take.
                if (!pickpocketTake && lootPlaced != null && lootPlaced.kf == null
                        && lootPlaced.title != null && !lootPlaced.title.isEmpty()
                        && cellBuilder != null) {
                    io.github.jvmmw.esm.EsmObject takenObj = unit.obj != null
                        ? unit.obj : barterObject(unit.recordId);
                    cellBuilder.onCorpseLootTaken(lootPlaced.node, takenObj, unit.recordId, n);
                }
            }
        }
        refreshLootPane();
        refreshInventoryPane();
    }

    private void removeLootUnits(String recordId, int count) {
        playerStore.remove(recordId, count);
    }

    /** Stamp the open loot pane's CellRef ownership (or corpse owner) on a taken unit. */
    private void stampLootOwner(ItemUnit unit) {
        if (unit == null || (unit.owner != null && !unit.owner.isEmpty())) {
            return;
        }
        if (lootPlaced != null && lootPlaced.cellRef != null) {
            unit.owner = lootPlaced.cellRef.owner;
            unit.faction = lootPlaced.cellRef.faction;
            unit.factionRank = lootPlaced.cellRef.factionRank;
        } else if (lootPlaced != null && lootPlaced.ownerId != null
                && !lootPlaced.ownerId.isEmpty()) {
            unit.owner = lootPlaced.ownerId;
        }
    }

    private void handleWindowDrop(ItemModel.ItemStack item, int count) {
        if (item == null || count <= 0) {
            return;
        }
        if (item.creator == lootPlaced && lootPlaced != null) {
            takeFromContainer(item, count);
        } else if (lootPlaced != null) {
            // Reverse pickpocketing is refused upstream
            // (pickpocketitemmodel.cpp:177-181 onDropItem @ f4bec41).
            if (pickpocketPaneOpen()) {
                return;
            }
            ItemUnit src = item.ref instanceof ItemUnit u ? u : null;
            ItemUnit proto = src != null ? src : new ItemUnit(item.recordId, item.obj, count);
            ContainerOpen.putBack(lootPlaced, proto, count, playerMaxCharge());
            if (src != null) {
                playerStore.remove(src, count);
            } else {
                removeLootUnits(item.recordId, count);
            }
            refreshLootPane();
            refreshInventoryPane();
        } else {
            ItemUnit src = item.ref instanceof ItemUnit u ? u : null;
            if (src != null) {
                playerStore.remove(src, count);
            } else {
                removeLootUnits(item.recordId, count);
            }
            refreshInventoryPane();
        }
    }

    /** One click on an inventory stack: read, equip/unequip, or use. */
    private void useEquipOne(String itemId) {
        ItemUnit unit = findPlayerUnit(itemId);
        if (unit != null) {
            useEquipOne(unit);
        }
    }

    private void useEquipOne(ItemUnit unit) {
        if (unit == null) {
            return;
        }
        EsmObject obj = unit.obj != null ? unit.obj : barterObject(unit.recordId);
        if (obj == null) {
            return;
        }
        String itemId = unit.recordId;
        // mwclass use dispatch with Action guards (ServiceTriggers);
        // force=false for inventory double-clicks.
        boolean soulPresent = unit.getSoul() != null && !unit.getSoul().isEmpty();
        boolean creatureFound = false;
        if (soulPresent && loadedCell != null) {
            creatureFound = loadedCell.creatures.containsKey(
                unit.getSoul().toLowerCase(java.util.Locale.ROOT));
        }
        ServiceTriggers.UseDecision decision = ServiceTriggers.classifyUse(
            obj, soulPresent, creatureFound, playerInCombat(), false);
        switch (decision.kind()) {
            case READ -> {
                readFromInventory(itemId);
                return;
            }
            case DRINK, EAT -> {
                useFromInventory(unit);
                return;
            }
            case OPEN_ALCHEMY -> {
                openAlchemy();
                return;
            }
            case OPEN_REPAIR -> {
                openRepairSelf();
                return;
            }
            case SOULGEM_PROMPT -> {
                showSoulGemDialog(itemId);
                return;
            }
            case EMPTY_GEM_MESSAGE, COMBAT_REFUSAL -> {
                if (decision.messageKey() != null) {
                    queueMessage("#{" + decision.messageKey() + "}");
                }
                return;
            }
            case NOOP -> {
                return;
            }
            case EQUIP -> {
                // Falls through to the equip dispatch below.
            }
        }
        int slot = EquipRules.slotFor(unit);
        if (slot >= 0) {
            if (EquipRules.isUnitWorn(wornUnits, unit)) {
                unequipUnit(unit);
            } else {
                equipUnit(unit);
            }
        } else {
            useFromInventory(unit);
        }
    }

    /** Open the inventory pane (Tab). Contents are rebuilt on open and after each action. */
    private void openInventoryPane() {
        // MechanicsManager::setWerewolf force-hides GW_Inventory
        // (mechanicsmanagerimp.cpp:1982 @ f4bec41); it stays shut.
        if (inventory == null || uiStack == null || playerStats.isWerewolf()) {
            return;
        }
        refreshInventoryWindow();
        uiStack.push(inventory);
        inventory.onResize(stage.getWidth(), stage.getHeight());
    }

    private void refreshInventoryPane() {
        refreshInventoryWindow();
        if (inventory != null && uiStack != null && "inventory".equals(uiStack.currentName())) {
            inventory.onResize(stage.getWidth(), stage.getHeight());
        }
    }

    /** Rebuild the inventory window stacks from counted loot. */
    private void refreshInventoryWindow() {
        if (inventory == null) {
            return;
        }
        pruneWorn();
        List<ItemModel.ItemStack> stacks = new ArrayList<>();
        float carried = 0f;
        ContainerStore.EnchantChargeOf maxCharge = playerMaxCharge();
        for (ItemUnit unit : playerStore.liveEntries()) {
            EsmObject obj = unit.obj != null ? unit.obj : barterObject(unit.recordId);
            if (unit.obj == null && obj != null) {
                unit.obj = obj;
            }
            boolean worn = EquipRules.isUnitWorn(wornUnits, unit);
            ItemModel.ItemStack stack = ItemModel.fromUnit(unit, "player",
                worn ? ItemModel.ItemStack.Type.Equipped : ItemModel.ItemStack.Type.Normal,
                maxCharge.maxChargeOf(unit));
            if (obj != null && obj.enchantId != null && !obj.enchantId.isEmpty() && loadedCell != null) {
                EsmEnchantment ench = loadedCell.enchants.get(obj.enchantId.toLowerCase(java.util.Locale.ROOT));
                if (ench != null) {
                    stack.enchantType = ench.type;
                }
            }
            stacks.add(stack);
            if (obj != null) {
                carried += obj.weight * Math.abs(unit.getCount());
            }
        }
        List<InventoryWindow.WornSlot> worn = new ArrayList<>();
        List<Integer> slots = new ArrayList<>(wornUnits.keySet());
        java.util.Collections.sort(slots);
        Map<Integer, EsmObject> wornObjs = new LinkedHashMap<>();
        for (Integer slot : slots) {
            ItemUnit wornUnit = wornUnits.get(slot);
            if (wornUnit == null) {
                continue;
            }
            worn.add(new InventoryWindow.WornSlot(String.valueOf(slot), barterItemName(wornUnit.recordId)));
            EsmObject wornObj = wornUnit.obj != null ? wornUnit.obj : barterObject(wornUnit.recordId);
            if (wornObj != null) {
                wornObjs.put(slot, wornObj);
            }
        }
        int capacity = (int) MovementRules.capacity(movementGmsts(),
            playerStats.attribute(CombatRules.ATTRIBUTE_STRENGTH));
        int armor = (int) Math.round(CombatRules.armorRating(wornObjs));
        inventory.updatePlayer(stacks, worn, (int) Math.ceil(carried), capacity, armor);
    }

    /** Drop worn marks for units no longer owned (sold, removed, or used). */
    private void pruneWorn() {
        seedAvatarWorn();
        if (EquipRules.pruneUnits(wornUnits, unit -> playerStore.entries().contains(unit)) > 0) {
            syncWornUnitsToStore();
            refreshAvatarDressing();
        }
    }

    /**
     * Issue the avatar template's starting outfit as real carry and worn
     * gear, once the body exists. The template dressing alone left the
     * player owning and wearing nothing: empty Tab menu, fists only.
     */
    private void seedAvatarWorn() {
        if (avatarSeeded || cellBuilder == null || !cellBuilder.playerAvatarBuilt()) {
            return;
        }
        avatarSeeded = true;
        for (String id : cellBuilder.avatarSeedItemIds()) {
            if (playerStore.count(id) == 0) {
                addPlayerUnits(id, 1);
            }
            ItemUnit unit = findPlayerUnit(id);
            if (unit != null && unit.obj != null) {
                // Seeding fills empty slots only; it must never swap out
                // gear the player already wears (equipUnit swaps).
                int slot = EquipRules.targetSlot(wornUnits, unit);
                if (slot >= 0 && !wornUnits.containsKey(slot)) {
                    EquipRules.equipUnit(wornUnits, unit);
                }
            }
        }
        syncWornUnitsToStore();
        if (DebugVars.startItem != null && !DebugVars.startItem.isBlank()) {
            String id = DebugVars.startItem.toLowerCase(java.util.Locale.ROOT).trim();
            if (barterObject(id) != null && playerStore.count(id) == 0) {
                addPlayerUnits(id, 1);
            }
        }
        if (DebugVars.startAllWeapons && loadedCell != null) {
            java.util.List<String> ids = new java.util.ArrayList<>(loadedCell.objects.keySet());
            java.util.Collections.sort(ids);
            java.util.Set<Integer> seenTypes = new java.util.HashSet<>();
            for (String id : ids) {
                EsmObject obj = loadedCell.objects.get(id);
                if (obj == null || !"WEAP".equals(obj.rec) || obj.weaponType < 0 || obj.weaponType > 13) {
                    continue;
                }
                if (!seenTypes.add(obj.weaponType)) {
                    continue;
                }
                int copies = obj.weaponType == 12 || obj.weaponType == 13 ? 500 : 1;
                if (copies == 1 && playerStore.count(id) > 0) {
                    continue;
                }
                addPlayerUnits(id, copies);
            }
        }
    }

    /** Re-dress the player body from the worn set after gear changes. */
    private void refreshAvatarDressing() {
        if (cellBuilder != null) {
            if (playerStats.isWerewolf()) {
                cellBuilder.rebuildPlayerAvatar(werewolfIdentity(), wornIdList());
            } else {
                cellBuilder.rebuildPlayerAvatar(wornIdList());
            }
        }
    }

    // Werewolf transformation (mechanicsmanagerimp.cpp:1936-2044 @ f4bec41).

    /** Cell builder the beast form was last dressed on; reapplied per cell. */
    private CellSceneBuilder werewolfFormBuilder;
    /** Last seen player vampire state, for the avatar head re-dress on flip. */
    private boolean lastPlayerVampire;

    private static boolean isPlayerRefId(String id) {
        return id != null && "player".equalsIgnoreCase(id);
    }

    /** Identity carrying the werewolf race (npcanimation.cpp:671 @ f4bec41). */
    private PlayerIdentity werewolfIdentity() {
        PlayerIdentity identity = new PlayerIdentity();
        identity.name = playerIdentity.name;
        identity.raceId = "werewolf";
        identity.female = playerIdentity.female;
        identity.birthsignId = playerIdentity.birthsignId;
        identity.clazz = playerIdentity.clazz;
        return identity;
    }

    private void setScriptGlobalFloat(String name, float value) {
        String key = name.toLowerCase(java.util.Locale.ROOT);
        if (io.github.jvmmw.world.CalendarGlobals.isCalendarKey(key)) {
            calendar.updateGlobalFloat(key, value);
        }
        if (mwGlobals != null) {
            mwGlobals.loadValues(java.util.Map.of(key, value), null);
        }
        scriptGlobals.put(key, value);
    }

    private float scriptGlobalFloat(String name, float fallback) {
        String key = name.toLowerCase(java.util.Locale.ROOT);
        Float value = scriptGlobals.get(key);
        if (value == null && loadedCell != null) {
            value = loadedCell.globals.get(key);
        }
        return value == null ? fallback : value;
    }

    private void unequipAllWornUnits() {
        for (Integer slot : new ArrayList<>(wornUnits.keySet())) {
            io.github.jvmmw.esm.EquipRules.unequipUnitSlot(wornUnits, slot);
        }
        syncWornUnitsToStore();
    }

    private void equipWerewolfRobe() {
        io.github.jvmmw.esm.EsmObject robe = barterObject("werewolfrobe");
        if (robe == null) {
            return;
        }
        ItemUnit unit = new ItemUnit("werewolfrobe", robe, 1);
        playerStore.add(unit, 1, playerMaxCharge());
        io.github.jvmmw.esm.EquipRules.equipUnit(wornUnits, unit);
        syncWornUnitsToStore();
    }

    private void removeWerewolfRobe() {
        ItemUnit unit = wornUnits.get(io.github.jvmmw.esm.EquipRules.SLOT_ROBE);
        if (unit != null && "werewolfrobe".equalsIgnoreCase(unit.recordId)) {
            io.github.jvmmw.esm.EquipRules.unequipUnitSlot(wornUnits,
                io.github.jvmmw.esm.EquipRules.SLOT_ROBE);
            playerStore.remove(unit.recordId, 1);
        }
        syncWornUnitsToStore();
    }

    /** Re-dress the player body for the current form on this cell's builder. */
    private void applyPlayerFormVisuals() {
        if (cellBuilder == null) {
            return;
        }
        if (playerStats.isWerewolf()) {
            PlayerIdentity wolf = werewolfIdentity();
            cellBuilder.rebuildPlayerAvatar(wolf, wornIdList());
            cellBuilder.rebuildFirstPersonAvatar(wolf, wornIdList());
        } else {
            cellBuilder.rebuildPlayerAvatar(playerIdentity, wornIdList());
            cellBuilder.rebuildFirstPersonAvatar(wornIdList());
        }
        werewolfFormBuilder = cellBuilder;
    }

    /** Clan from the known specials (VampClan global mirror): 1 Aundae, 2 Berne, 3 Quarra, 0 none. */
    private int playerVampireClan() {
        if (knownSpells == null) {
            return 0;
        }
        if (knownSpells.hasSpell("vampire aundae specials")) {
            return 1;
        }
        if (knownSpells.hasSpell("vampire berne specials")) {
            return 2;
        }
        if (knownSpells.hasSpell("vampire quarra specials")) {
            return 3;
        }
        return 0;
    }

    /**
     * Test toggle mirroring the transformation scripts
     * (Vampire_Aundae_PC:9-18 and Vampire_Cure_PC @ f4bec41, without the
     * cure's permanent immunity marks): learn the clan spell set and set
     * PCVampire/VampClan, or remove them and clear the globals.
     */
    private void setPlayerVampire(boolean on, int clan) {
        if (knownSpells == null) {
            return;
        }
        String clanName = switch (clan) {
            case 2 -> "berne";
            case 3 -> "quarra";
            default -> "aundae";
        };
        int clanNum = switch (clan) {
            case 2 -> 2;
            case 3 -> 3;
            default -> 1;
        };
        String[] every = {"vampire attributes", "vampire skills", "vampire immunities",
            "vampire sun damage", "vampire touch",
            "vampire aundae specials", "vampire berne specials", "vampire quarra specials"};
        if (on) {
            for (String id : every) {
                if (!id.equals("vampire " + clanName + " specials") && id.endsWith("specials")) {
                    knownSpells.remove(id);
                }
            }
            for (String id : every) {
                if (!id.endsWith("specials") || id.equals("vampire " + clanName + " specials")) {
                    knownSpells.add(id);
                }
            }
            setScriptGlobalFloat("PCVampire", 1f);
            setScriptGlobalFloat("VampClan", clanNum);
            if (mwHost != null) {
                mwHost.manager().getGlobalScripts().addScript("vampdreamScript",
                    resolveScriptTarget(""));
            }
        } else {
            for (String id : every) {
                knownSpells.remove(id);
            }
            setScriptGlobalFloat("PCVampire", 0f);
            setScriptGlobalFloat("VampClan", 0f);
            if (mwHost != null) {
                mwHost.manager().getGlobalScripts().removeScript("vampdreamScript");
            }
        }
        if (cellBuilder != null && loadedCell != null) {
            cellBuilder.refreshPlayerConstantEffects(playerWornConstant(), playerKnownSpells(),
                loadedCell.magicEffectsByIndex);
        }
    }

    // MechanicsManager::setWerewolf player half (mechanicsmanagerimp.cpp:1966-2033
    // @ f4bec41). The spell draw-state reset has no Java draw state to clear.
    private void setPlayerWerewolf(boolean werewolf) {
        if (playerStats.isWerewolf() == werewolf) {
            return;
        }
        boolean hadWeaponDrawn = werewolf
            && wornUnits.get(EquipRules.SLOT_CARRIED_RIGHT) != null;
        playerStats.setWerewolf(werewolf);
        if (werewolf) {
            String wolfId = io.github.jvmmw.esm.CombatSoundRules.werewolfEquipSound(
                true, hadWeaponDrawn, loadedCell == null ? null : loadedCell.sounds, combatRng);
            if (!wolfId.isEmpty()) {
                playUiSound(wolfId);
            }
        }
        if (werewolf) {
            unequipAllWornUnits();
            equipWerewolfRobe();
        } else {
            removeWerewolfRobe();
        }
        if (cellBuilder != null) {
            cellBuilder.purgePlayerTemporaryEffects();
        }
        float healthMult = gmstFloat("fWereWolfHealth", 1f);
        if (werewolf) {
            playerStats.saveStats();
            playerStats.setWerewolfStats(playerVitals,
                io.github.jvmmw.actor.WerewolfGmsts.attributeValues(gmstLookup),
                io.github.jvmmw.actor.WerewolfGmsts.skillValues(gmstLookup), healthMult);
            if (uiStack != null && "inventory".equals(uiStack.currentName())) {
                uiStack.pop();
            }
        } else {
            playerStats.restoreStats(playerVitals, healthMult);
        }
        applyPlayerFormVisuals();
        werewolfWitnessScan();
    }

    // Witnesses of the transformation (mechanicsmanagerimp.cpp:1994-2032 @ f4bec41):
    // any NPC in alarm radius with line of sight and awareness makes the
    // player a known werewolf; a reporting witness adds the bounty.
    private void werewolfWitnessScan() {
        if (cellBuilder == null) {
            return;
        }
        float radius = crimeGmsts().alarmRadius();
        boolean detected = false;
        boolean reported = false;
        for (var view : cellBuilder.crimeWitnessViews(radius)) {
            if (view.creature()) {
                continue;
            }
            if (view.los() && view.awarenessOk()) {
                detected = true;
                if (view.alarm() > 0) {
                    reported = true;
                    break;
                }
            }
        }
        if (detected) {
            queueMessage("#{sWerewolfAlarmMessage}");
            setScriptGlobalFloat("sPCKnownWerewolf", 1f);
            if (reported) {
                int add = (int) gmstFloat("iWereWolfBounty", 0f);
                playerStats.setBounty(Math.max(0, playerStats.getBounty() + add));
            }
        }
    }

    /** Remove one unit of an item from the carry. */
    private boolean consumeLootUnit(String itemId) {
        return playerStore.remove(itemId, 1) == 1;
    }

    /**
     * Whether an entry's condition is spent. OpenMW
     * mwclass/actionequip.cpp @ f4bec41 refuses broken gear.
     */
    private boolean playerItemBroken(ItemUnit unit) {
        return unit != null && unit.obj != null && CombatRules.hasItemHealth(unit.obj)
            && unit.getCharge() == 0;
    }

    private void equipUnit(ItemUnit unit) {
        if (unit == null || unit.obj == null || playerItemBroken(unit)) {
            return;
        }
        if (EquipRules.equipUnit(wornUnits, unit) == null) {
            return;
        }
        // Weapon draw sound by weapon type (character.cpp:1474-1478 @ f4bec41).
        String upSound = io.github.jvmmw.esm.CombatSoundRules.weaponEquipUpSound(unit.obj.weaponType);
        if (!upSound.isEmpty()) {
            playUiSound(upSound);
        }
        syncWornUnitsToStore();
        refreshAvatarDressing();
        refreshInventoryPane();
    }

    private void equipFromInventory(String itemId) {
        ItemUnit unit = findPlayerUnit(itemId);
        if (unit != null) {
            equipUnit(unit);
        }
    }

    private void unequipUnit(ItemUnit unit) {
        if (unit == null) {
            return;
        }
        for (int slot = 0; slot < EquipRules.SLOT_NAMES.length; slot++) {
            if (wornUnits.get(slot) == unit) {
                EquipRules.unequipUnitSlot(wornUnits, slot);
                // Weapon sheathe sound by weapon type (character.cpp:1415-1417 @ f4bec41).
                if (unit.obj != null) {
                    String downSound = io.github.jvmmw.esm.CombatSoundRules.weaponEquipDownSound(
                        unit.obj.weaponType);
                    if (!downSound.isEmpty()) {
                        playUiSound(downSound);
                    }
                }
                syncWornUnitsToStore();
                refreshAvatarDressing();
                break;
            }
        }
        refreshInventoryPane();
    }

    private void unequipFromInventory(String itemId) {
        for (ItemUnit unit : new ArrayList<>(wornUnits.values())) {
            if (unit.recordId.equalsIgnoreCase(itemId)) {
                unequipUnit(unit);
                return;
            }
        }
        refreshInventoryPane();
    }

    private void useFromInventory(String itemId) {
        ItemUnit unit = findPlayerUnit(itemId);
        if (unit != null) {
            useFromInventory(unit);
        }
    }

    private void useFromInventory(ItemUnit unit) {
        if (unit == null) {
            return;
        }
        EsmObject obj = unit.obj != null ? unit.obj : barterObject(unit.recordId);
        if (obj == null || playerStore.remove(unit, 1) < 1) {
            return;
        }
        if (UseRules.isPotion(obj)) {
            // OpenMW spellcasting.cpp:385-390 @ f4bec41 (cast potion):
            // every line lands on the drinker as a real effect.
            if (cellBuilder != null && loadedCell != null) {
                // OpenMW spellcasting.cpp:385 @ f4bec41: potions are Stackable.
                cellBuilder.applyPlayerSpell(obj.effects, -1, loadedCell.magicEffectsByIndex,
                    obj.id, playerCaster(), true, true);
                cellBuilder.tickPlayerEffects(0f, playerVitals, playerStats.stats());
                landPlayerMark(obj.effects);
            }
        } else if (UseRules.isIngredient(obj)) {
            // OpenMW spellcasting.cpp:446-474 @ f4bec41 (cast ingredient)
            // with spellutil.cpp:175-176 @ f4bec41: slot 0 only; an empty
            // slot or a failed Alchemy roll lands nothing.
            MagicRules.IngredientRoll landed = null;
            EsmMagicEffect[] mgefs = loadedCell == null ? null : loadedCell.magicEffectsByIndex;
            if (cellBuilder != null && mgefs != null && obj.ingredientEffects[0] >= 0) {
                int effectId = obj.ingredientEffects[0];
                EsmMagicEffect mgef = effectId < mgefs.length ? mgefs[effectId] : null;
                int roll = java.util.concurrent.ThreadLocalRandom.current().nextInt(100);
                landed = MagicRules.rollIngredientEffect(effectId,
                    obj.ingredientSkills[0], obj.ingredientAttributes[0], mgef,
                    playerStats.skill(PlayerStats.SKILL_ALCHEMY),
                    playerStats.attribute(PlayerStats.ATTRIBUTE_INTELLIGENCE), playerStats.luck(),
                    playerStats.attribute(PlayerStats.ATTRIBUTE_ENDURANCE),
                    CombatRules.fatigueTerm(playerVitals.fatigue, playerVitals.baseFatigue), roll);
            }
            if (landed != null) {
                EsmEffect line = new EsmEffect(landed.effectId, landed.skill, landed.attribute,
                    0, 0, landed.duration, landed.magnitude, landed.magnitude);
                // OpenMW spellcasting.cpp:450 @ f4bec41: ingredients are Stackable.
                cellBuilder.applyPlayerSpell(List.of(line), 0, mgefs, obj.id, playerCaster(), true, true);
                cellBuilder.tickPlayerEffects(0f, playerVitals, playerStats.stats());
                landPlayerMark(List.of(line));
                // OpenMW actioneat.cpp:13-14 @ f4bec41: Alchemy trains only
                // when the consume cast lands.
                playerSkillUsed(PlayerStats.SKILL_ALCHEMY, SkillRules.USE_ALCHEMY_USE_INGREDIENT, 1f);
            } else {
                // OpenMW spellcasting.cpp:461-471 @ f4bec41 (sNotifyMessage50).
                queueMessage(gmstString("sNotifyMessage50", "%s has no effect on you.")
                    .replace("%s", barterItemName(obj.id)));
            }
        } else {
            addPlayerUnits(obj.id.isEmpty() ? unit.recordId : obj.id, 1);
            return;
        }
        pruneWorn();
        refreshInventoryPane();
    }

    /**
     * First-read skill gain (actionread.cpp:49-56 @ f4bec41): the
     * book's BKDT skill rises once per book record, then the book is
     * flagged used either way.
     */
    private void applyBookSkillGain(io.github.jvmmw.esm.EsmObject obj) {
        if (obj == null || loadedCell == null || playerStats.hasBeenUsed(obj.id)) {
            return;
        }
        // actionread.cpp:42-49 @ f4bec41: only skill books teach and
        // flag as used; plain books are never flagged.
        int idx = obj.bookSkillId;
        if (idx >= 0 && idx < loadedCell.skillsByIndex.length) {
            io.github.jvmmw.esm.EsmSkill skill = loadedCell.skillsByIndex[idx];
            if (skill != null && playerStats.skillLevelUpFromSource(idx, skill,
                    playerIdentity.isMajor(idx), playerIdentity.isMinor(idx), false)) {
                Gdx.app.log("JVM-MW", "skill increased " + PlayerStats.SKILL_NAMES[idx]
                    + " to " + playerStats.skill(idx));
            }
            playerStats.flagAsUsed(obj.id);
        }
    }

    /** World/container book read (bookwindow.cpp:96 @ f4bec41): Take shown outside the inventory. */
    private void openWorldBook(ItemTake.Placed placed) {
        if (loadedCell == null || book == null || uiStack == null || placed == null) {
            return;
        }
        // The placement's unit already carries the resolved record, so a
        // map miss must not silently swallow the read; fall back to it.
        EsmObject obj = placed.unit != null ? placed.unit.obj : null;
        if (obj == null || !"BOOK".equals(obj.rec)) {
            obj = loadedCell.objects.get(placed.refId.toLowerCase(Locale.ROOT));
        }
        if (obj == null) {
            return;
        }
        pendingBookPlaced = placed;
        pendingContainerBook = null;
        applyBookSkillGain(obj);
        book.showMarkup(barterItemName(placed.refId), obj.bookText == null ? "" : obj.bookText, true, false);
        uiStack.push(book);
        book.onResize(stage.getWidth(), stage.getHeight());
    }

    private void readFromInventory(String itemId) {
        EsmObject obj = barterObject(itemId);
        if (obj == null || book == null || uiStack == null) {
            return;
        }
        // OpenMW actionread.cpp:30-38 @ f4bec41: no reading from your
        // own inventory while enemies are near (world reads still open).
        if (enemiesNearby()) {
            queueMessage("#{sInventoryMessage4}");
            return;
        }
        applyBookSkillGain(obj);
        pendingContainerBook = null;
        book.showMarkup(barterItemName(itemId), obj.bookText == null ? "" : obj.bookText, false, false);
        uiStack.push(book);
        book.onResize(stage.getWidth(), stage.getHeight());
    }

    /** Container book read (actionread.cpp:30-38 @ f4bec41): ungated outside own inventory; pane Take takes one unit. */
    private void openContainerBook(ItemModel.ItemStack stack) {
        if (stack == null || book == null || uiStack == null) {
            return;
        }
        EsmObject obj = stack.obj != null ? stack.obj : barterObject(stack.recordId);
        if (obj == null || !"BOOK".equals(obj.rec)) {
            return;
        }
        pendingBookPlaced = null;
        pendingContainerBook = stack;
        applyBookSkillGain(obj);
        book.showMarkup(barterItemName(stack.recordId), obj.bookText == null ? "" : obj.bookText, true, false);
        uiStack.push(book);
        book.onResize(stage.getWidth(), stage.getHeight());
    }

    /** Append attributes, skills (three per line), and worn gear to sheet lines. */
    private void appendStatsLines(List<String> lines) {
        lines.add("Attributes");
        for (int half = 0; half < 4; half++) {
            int a = half * 2;
            lines.add(PlayerStats.ATTRIBUTE_NAMES[a] + " " + playerStats.attribute(a)
                + " Ã‚Â· " + PlayerStats.ATTRIBUTE_NAMES[a + 1] + " " + playerStats.attribute(a + 1));
        }
        lines.add("Skills");
        for (int i = 0; i < PlayerStats.SKILL_NAMES.length; i += 3) {
            StringBuilder sb = new StringBuilder();
            for (int k = 0; k < 3 && i + k < PlayerStats.SKILL_NAMES.length; k++) {
                if (k > 0) {
                    sb.append("   ");
                }
                sb.append(PlayerStats.SKILL_NAMES[i + k]).append(' ').append(playerStats.skill(i + k));
            }
            lines.add(sb.toString());
        }
        if (!wornUnits.isEmpty()) {
            lines.add("Worn");
            for (int slot = 0; slot < EquipRules.SLOT_NAMES.length; slot++) {
                ItemUnit wornUnit = wornUnits.get(slot);
                if (wornUnit != null) {
                    lines.add(EquipRules.SLOT_NAMES[slot] + ": " + barterItemName(wornUnit.recordId));
                }
            }
        }
    }

    /**
     * C-1: the C-key sheet from StatsSheetModel.build with the
     * chargen identity's major/minor lists, plus carried/gold/worn
     * lines the model does not own.
     */
    /** Structured sheet snapshot for the pane layout (C key). */
    private StatsSheetModel.Input characterSheetInput() {
        StatsSheetModel.Input input = new StatsSheetModel.Input();
        input.playerName = playerIdentity.name == null ? "" : playerIdentity.name;
        input.raceName = playerIdentity.raceDisplayName(loadedCell == null ? Map.of() : loadedCell.races);
        input.className = playerIdentity.classDisplayName(loadedCell == null ? Map.of() : loadedCell.classes);
        input.birthSignName =
            playerIdentity.birthSignDisplayName(loadedCell == null ? Map.of() : loadedCell.birthSigns);
        input.health = playerVitals.health;
        input.maxHealth = playerVitals.baseHealth;
        input.magicka = playerVitals.magicka;
        input.maxMagicka = playerVitals.baseMagicka;
        input.fatigue = playerVitals.fatigue;
        input.maxFatigue = playerVitals.baseFatigue;
        input.attributeModified = playerStats.modifiedAttributes();
        input.attributeBases = playerStats.attributes.clone();
        input.levelProgress = playerStats.levelProgress();
        input.level = playerStats.level();
        input.reputation = playerStats.getReputation();
        input.bounty = playerStats.getBounty();
        java.util.List<String> majorIds = new java.util.ArrayList<>();
        java.util.List<String> minorIds = new java.util.ArrayList<>();
        java.util.List<String> miscIds = new java.util.ArrayList<>();
        int count = loadedCell == null ? 0
            : Math.min(loadedCell.skillsByIndex.length, PlayerStats.SKILL_NAMES.length);
        for (int i = 0; i < count; i++) {
            EsmSkill skill = loadedCell.skillsByIndex[i];
            if (skill == null) {
                continue;
            }
            boolean major = playerIdentity.isMajor(i);
            boolean minor = playerIdentity.isMinor(i);
            float requirement = SkillRules.progressRequirement(playerStats.skills[i], major, minor,
                playerIdentity.isSameSpecialization(skill));
            input.skillValues.put(skill.id, new StatsSheetModel.SkillRow(skill.id,
                PlayerStats.SKILL_NAMES[i], playerStats.skill(i), playerStats.skills[i], 0f, requirement, true));
            if (major) {
                majorIds.add(skill.id);
            } else if (minor) {
                minorIds.add(skill.id);
            } else {
                miscIds.add(skill.id);
            }
        }
        input.majorSkillIds = majorIds;
        input.minorSkillIds = minorIds;
        input.miscSkillIds = miscIds;
        return input;
    }

    private List<String> characterSheetLines(int gold) {
        List<String> lines = new ArrayList<>(StatsSheetModel.build(characterSheetInput()));
        lines.add("Items carried: " + totalItemCount());
        if (gold > 0) {
            lines.add("Gold: " + gold);
        }
        if (!wornUnits.isEmpty()) {
            lines.add("Worn");
            for (int slot = 0; slot < EquipRules.SLOT_NAMES.length; slot++) {
                ItemUnit wornUnit = wornUnits.get(slot);
                if (wornUnit != null) {
                    lines.add(EquipRules.SLOT_NAMES[slot] + ": " + barterItemName(wornUnit.recordId));
                }
            }
        }
        return lines;
    }

    /** Open the character sheet (C). Lines rebuild on open only. */
    private void openCharacterPane() {
        if (character == null || uiStack == null) {
            return;
        }
        pruneWorn();
        character.show(StatsSheetModel.toSheetData(characterSheetInput()), skin);
        uiStack.push(character);
        character.onResize(stage.getWidth(), stage.getHeight());
    }

    /**
     * Open the map window (M): local 3x3 grid (CELL_GRID_RADIUS,
     * MapMath.java:17 @ f4bec41) around the player cell, custom
     * markers plotted by world position, caption from the cell name
     * (mapwindow.cpp:1083-1086 setCellName). Fog/visited tiles and
     * the world map stay deferred; tilesDrawn -1 shows every tile.
     */
    /** HUD spell box click (hud.cpp:278 @ f4bec41): toggle the spell window. */
    private void toggleSpellWindow() {
        if (isLoading() || uiStack == null || spellList == null) {
            return;
        }
        if ("spelllist".equals(uiStack.currentName())) {
            uiStack.pop();
        } else if ("-".equals(uiStack.currentName())) {
            spellList.open();
            pushService(spellList);
        }
    }

    private void openMapPane() {
        if (mapScreen == null || uiStack == null || loadedCell == null) {
            return;
        }
        feedMapData();
        uiStack.push(mapScreen);
        mapScreen.show();
        mapScreen.onResize(stage.getWidth(), stage.getHeight());
    }

    /**
     * Batch-next19 slice 2 + map completion: the data half of
     * openMapPane, extracted so the per-frame retained feed can
     * refresh the map without show() (which would reset mode/zoom).
     * Feeds the local view (cell pictures, fog, markers, doors,
     * arrow) and the global view (world picture, explored overlay,
     * aggregated markers) from MapFog state.
     * OpenMW windowmanagerimp.cpp:865-890 @ f4bec41 (updateMap).
     */
    private void feedMapData() {
        if (mapScreen == null || loadedCell == null) {
            return;
        }
        float tesX = (float) eye.x;
        float tesY = (float) -eye.z;
        float dirX = lookDir.x;
        float dirY = -lookDir.z;
        float flatLen = (float) Math.sqrt(dirX * dirX + dirY * dirY);
        if (flatLen > 1e-6f) {
            dirX /= flatLen;
            dirY /= flatLen;
        } else {
            dirX = 0f;
            dirY = 1f;
        }
        if (loadedCell.interior) {
            feedInteriorMap(tesX, tesY, dirX, dirY);
        } else {
            feedExteriorMap(tesX, tesY, dirX, dirY);
        }
        if (playerStats != null) {
            // Batch BR: marked-position marker feed (exterior
            // worldspace is the mainland "" in Morrowind data).
            mapScreen.setMarkedPosition(playerStats.markedPosition().getMarkedPosition(),
                loadedCell.interior ? loadedCell.name : "", "", loadedCell.interior);
        }
        feedGlobalMap(tesX, tesY, dirX, dirY);
        String title = loadedCell.name != null && !loadedCell.name.isEmpty()
            ? loadedCell.name : (currentVfs == null ? "" : currentVfs);
        int cut = title.lastIndexOf(" (");
        if (cut > 0) {
            title = title.substring(0, cut);
        }
        mapScreen.setTitleText(title);
    }

    private void feedExteriorMap(float tesX, float tesY, float dirX, float dirY) {
        int gx = LandRecord.cellGrid(tesX);
        int gy = LandRecord.cellGrid(tesY);
        int radius = MapMath.localViewingDistance(DebugVars.exteriorViewDistance,
            mapSettings.maxLocalViewingDistance(), mapSettings.allowZooming(), true);
        int[] grid = MapMath.createRect(gx, gy, radius);
        java.util.List<io.github.jvmmw.ui.LocalMapView.CellImage> cells = new java.util.ArrayList<>();
        for (int cy = grid[1]; cy <= grid[3]; cy++) {
            for (int cx = grid[0]; cx <= grid[2]; cx++) {
                int[] argb = exteriorRaster(cx, cy);
                if (argb == null) {
                    continue;
                }
                // The picture exists now, so fog may paint here
                // (localmap.cpp:533 @ f4bec41 segment gate).
                mapFog.markExteriorRendered(cx, cy);
                cells.add(new io.github.jvmmw.ui.LocalMapView.CellImage(cx, cy, argb,
                    mapSettings.localMapResolution(), mapFog.exteriorFog(cx, cy)));
            }
        }
        java.util.List<CustomMarkers.Marker> markers = new java.util.ArrayList<>();
        for (CustomMarkers.Marker marker : customMarkers.markers()) {
            if (marker == null) {
                continue;
            }
            int mx = (int) Math.floor(marker.worldX() / MapMath.CELL_SIZE_IN_UNITS);
            int my = (int) Math.floor(marker.worldY() / MapMath.CELL_SIZE_IN_UNITS);
            if (mx < grid[0] || mx > grid[2] || my < grid[1] || my > grid[3]) {
                continue;
            }
            markers.add(marker);
        }
        float nx = tesX / MapMath.CELL_SIZE_IN_UNITS - gx;
        float ny = tesY / MapMath.CELL_SIZE_IN_UNITS - gy;
        mapScreen.setLocalData(new MapScreen.LocalData(grid, cells, markers, exteriorDoors(grid),
            gx, gy, nx, ny, io.github.jvmmw.ui.LocalMapView.arrowRotationDeg(dirX, dirY), false,
            detectedMarks(tesX, tesY, eye.y - EYE_HEIGHT)));
    }

    private void feedInteriorMap(float tesX, float tesY, float dirX, float dirY) {
        if (!mapFog.hasInteriorLayout()) {
            mapScreen.setLocalData(new MapScreen.LocalData(new int[] {-1, -1, 0, 0},
                java.util.List.of(), java.util.List.of(), java.util.List.of(),
                0, 0, 0.5f, 0.5f, 0f, true));
            return;
        }
        int[] grid = mapFog.interiorGrid();
        java.util.List<io.github.jvmmw.ui.LocalMapView.CellImage> cells = new java.util.ArrayList<>();
        float minX = mapFog.interiorMinX();
        float minY = mapFog.interiorMinY();
        for (int segY = 0; segY < grid[3]; segY++) {
            for (int segX = 0; segX < grid[2]; segX++) {
                String key = currentInteriorCell + ":" + segX + "," + segY;
                int[] argb = mapInteriorRasters.get(key);
                if (argb == null) {
                    argb = io.github.jvmmw.render.MapRaster.rasterRect(
                        minX + segX * MapMath.CELL_SIZE_IN_UNITS,
                        minY + segY * MapMath.CELL_SIZE_IN_UNITS,
                        MapMath.CELL_SIZE_IN_UNITS, rotatedInteriorTris, mapSettings.localMapResolution());
                    mapInteriorRasters.put(key, argb);
                }
                mapFog.markInteriorRendered(segX, segY);
                cells.add(new io.github.jvmmw.ui.LocalMapView.CellImage(segX, segY, argb,
                    mapSettings.localMapResolution(), mapFog.interiorFog(segX, segY)));
            }
        }
        float[] decomposed = mapFog.worldToInteriorMapPosition(tesX, tesY);
        float[] mapDir = io.github.jvmmw.esm.MapFog.rotatePoint(dirX, dirY, 0f, 0f,
            mapFog.interiorNorthAngle());
        mapScreen.setLocalData(new MapScreen.LocalData(grid, cells,
            customMarkers.getMarkers(currentInteriorCell), interiorDoors(),
            (int) decomposed[2], (int) decomposed[3], decomposed[0], decomposed[1],
            io.github.jvmmw.ui.LocalMapView.arrowRotationDeg(mapDir[0], mapDir[1]), true,
            detectedMarks(tesX, tesY, eye.y - EYE_HEIGHT)));
    }

    private void feedGlobalMap(float tesX, float tesY, float dirX, float dirY) {
        ensureGlobalBuilt();
        if (globalBounds == null) {
            return;
        }
        float wx = loadedCell.interior ? (hasLastExterior ? lastExteriorX : tesX) : tesX;
        float wy = loadedCell.interior ? (hasLastExterior ? lastExteriorY : tesY) : tesY;
        java.util.List<io.github.jvmmw.ui.GlobalMapView.VisitedMarker> visited = new java.util.ArrayList<>();
        for (io.github.jvmmw.esm.MapFog.Explored cell : mapFog.visitedLocations()) {
            visited.add(new io.github.jvmmw.ui.GlobalMapView.VisitedMarker(
                cell.name(), cell.gridX(), cell.gridY()));
        }
        java.util.Map<Long, Integer> counts = new java.util.HashMap<>();
        for (CustomMarkers.Marker marker : customMarkers.markers()) {
            long key = exteriorCellKeyOf(marker.cellId());
            if (key != Long.MIN_VALUE) {
                counts.merge(key, 1, Integer::sum);
            }
        }
        mapScreen.setGlobalData(new MapScreen.GlobalData(globalBounds, globalBaseImage, globalOverlay,
            globalOverlayVersion, wx, wy, io.github.jvmmw.ui.LocalMapView.arrowRotationDeg(dirX, dirY),
            visited, counts));
    }

    // Exterior custom-marker cell ids use the OpenMW RefId form
    // "#x:y" (esm3exteriorcellrefid.cpp:15 @ f4bec41).
    private static long exteriorCellKeyOf(String cellId) {
        if (cellId == null || !cellId.startsWith("#")) {
            return Long.MIN_VALUE;
        }
        int colon = cellId.indexOf(':');
        if (colon < 0) {
            return Long.MIN_VALUE;
        }
        try {
            int gx = Integer.parseInt(cellId.substring(1, colon));
            int gy = Integer.parseInt(cellId.substring(colon + 1));
            return io.github.jvmmw.esm.GlobalMapImage.cellKey(gx, gy);
        } catch (NumberFormatException e) {
            return Long.MIN_VALUE;
        }
    }

    /** Cached exterior cell picture (terrain + static triangles), or null without data. */
    private int[] exteriorRaster(int gx, int gy) {
        long key = io.github.jvmmw.esm.GlobalMapImage.cellKey(gx, gy);
        int[] cached = mapExteriorRasters.get(key);
        if (cached != null) {
            return cached;
        }
        io.github.jvmmw.esm.EsmFile.GridTile tile = exteriorTile(gx, gy);
        LandRecord land = tile != null ? tile.land : exteriorLand(gx, gy);
        if (land == null) {
            return null;
        }
        float[] tris = tile != null ? gatherRefTris(loadedCell, tile.refStart, tile.refs) : null;
        int[] argb = io.github.jvmmw.render.MapRaster.rasterExteriorCell(gx, gy, land,
            loadedCell.waterLevel, tris, mapSettings.localMapResolution());
        mapExteriorRasters.put(key, argb);
        return argb;
    }

    private io.github.jvmmw.esm.EsmFile.GridTile exteriorTile(int gx, int gy) {
        if (loadedCell == null || loadedCell.tiles == null) {
            return null;
        }
        for (io.github.jvmmw.esm.EsmFile.GridTile tile : loadedCell.tiles) {
            if (tile.gridX == gx && tile.gridY == gy) {
                return tile;
            }
        }
        return null;
    }

    private LandRecord exteriorLand(int gx, int gy) {
        if (loadedCell == null || loadedCell.lands == null) {
            return null;
        }
        for (LandRecord land : loadedCell.lands) {
            if (land.gridX == gx && land.gridY == gy) {
                return land;
            }
        }
        return null;
    }

    // Static placement triangles in TES space for the map raster:
    // CollisionMesh local tris through the placement matrix
    // (EsmTransforms.setLocal). Actors carry no collision soup on
    // the map, matching upstream's render masks.
    private float[] gatherRefTris(io.github.jvmmw.esm.EsmFile.LoadedCell cell, int refStart, int refCount) {
        if (cell == null || cell.refs == null) {
            return null;
        }
        java.util.List<Float> out = new java.util.ArrayList<>();
        com.badlogic.gdx.math.Matrix4 matrix = new com.badlogic.gdx.math.Matrix4();
        com.badlogic.gdx.math.Vector3 v = new com.badlogic.gdx.math.Vector3();
        int end = Math.min(refStart + refCount, cell.refs.size());
        for (int i = Math.max(0, refStart); i < end; i++) {
            appendRefTris(cell, cell.refs.get(i), out, matrix, v);
        }
        return out.isEmpty() ? null : toFloatArray(out);
    }

    private float[] gatherCellTris(io.github.jvmmw.esm.EsmFile.LoadedCell cell) {
        if (cell == null || cell.refs == null) {
            return null;
        }
        return gatherRefTris(cell, 0, cell.refs.size());
    }

    private void appendRefTris(io.github.jvmmw.esm.EsmFile.LoadedCell cell, io.github.jvmmw.esm.CellRef ref,
                               java.util.List<Float> out, com.badlogic.gdx.math.Matrix4 matrix,
                               com.badlogic.gdx.math.Vector3 v) {
        if (ref == null || !ref.enabled || ref.refId == null) {
            return;
        }
        io.github.jvmmw.esm.EsmObject obj = cell.objects == null ? null
            : cell.objects.get(ref.refId.toLowerCase(java.util.Locale.ROOT));
        if (obj == null || obj.rec == null) {
            return;
        }
        if (obj.rec.equals("NPC_") || obj.rec.equals("CREA")) {
            return;
        }
        String mesh = io.github.jvmmw.render.CellSceneBuilder.placeMesh(obj);
        if (mesh == null || mesh.isEmpty()) {
            return;
        }
        io.github.jvmmw.render.CollisionMesh col = io.github.jvmmw.render.CollisionMesh.intern(mesh);
        if (col == null || col.tris == null || col.tris.length == 0) {
            return;
        }
        io.github.jvmmw.render.EsmTransforms.setLocal(matrix, ref.pos, ref.rot, ref.scale);
        float[] tris = col.tris;
        for (int t = 0; t + 8 < tris.length; t += 9) {
            for (int k = 0; k < 3; k++) {
                v.set(tris[t + k * 3], tris[t + k * 3 + 1], tris[t + k * 3 + 2]).mul(matrix);
                out.add(v.x);
                out.add(v.y);
                out.add(v.z);
            }
        }
    }

    private static float[] toFloatArray(java.util.List<Float> values) {
        float[] out = new float[values.size()];
        for (int i = 0; i < out.length; i++) {
            out[i] = values.get(i);
        }
        return out;
    }

    private java.util.List<MapScreen.DoorWorld> exteriorDoors(int[] grid) {
        java.util.List<MapScreen.DoorWorld> doors = new java.util.ArrayList<>();
        if (loadedCell == null || loadedCell.refs == null || loadedCell.tiles == null) {
            return doors;
        }
        for (io.github.jvmmw.esm.EsmFile.GridTile tile : loadedCell.tiles) {
            if (tile.gridX < grid[0] || tile.gridX > grid[2]
                || tile.gridY < grid[1] || tile.gridY > grid[3]) {
                continue;
            }
            int end = Math.min(tile.refStart + tile.refs, loadedCell.refs.size());
            for (int i = Math.max(0, tile.refStart); i < end; i++) {
                addDoor(doors, loadedCell.refs.get(i));
            }
        }
        return doors;
    }

    private java.util.List<MapScreen.DoorWorld> interiorDoors() {
        java.util.List<MapScreen.DoorWorld> doors = new java.util.ArrayList<>();
        if (loadedCell == null || loadedCell.refs == null) {
            return doors;
        }
        for (io.github.jvmmw.esm.CellRef ref : loadedCell.refs) {
            addDoor(doors, ref);
        }
        return doors;
    }

    private void addDoor(java.util.List<MapScreen.DoorWorld> doors, io.github.jvmmw.esm.CellRef ref) {
        if (ref == null || !ref.teleport || !ref.enabled || ref.pos == null) {
            return;
        }
        doors.add(new MapScreen.DoorWorld(doorDestName(ref), ref.pos[0], ref.pos[1]));
    }

    private String doorDestName(io.github.jvmmw.esm.CellRef ref) {
        if (ref.destCell != null && !ref.destCell.isEmpty()) {
            return ref.destCell;
        }
        ensureGlobalBuilt();
        if (globalScan != null && ref.destPos != null) {
            int gx = LandRecord.cellGrid(ref.destPos[0]);
            int gy = LandRecord.cellGrid(ref.destPos[1]);
            String name = globalScan.exteriorNames()
                .get(io.github.jvmmw.esm.GlobalMapImage.cellKey(gx, gy));
            if (name != null) {
                return name;
            }
        }
        return "";
    }

    /**
     * Detect-spell marks (worldimp.cpp:3313-3426 @ f4bec41): one mark
     * per loaded reference matching the player's active detect
     * effects, at live actor positions where an actor exists.
     */
    private java.util.List<MapScreen.DetectedMark> detectedMarks(float tesX, float tesY, float tesZ) {
        if (loadedCell == null || cellBuilder == null || loadedCell.refs == null) {
            return java.util.List.of();
        }
        java.util.List<io.github.jvmmw.actor.EffectInstance> effects = cellBuilder.playerEffectsLive();
        if (DetectMarksRules.magnitudeOf(effects, DetectMarksRules.Kind.CREATURE) == 0f
                && DetectMarksRules.magnitudeOf(effects, DetectMarksRules.Kind.KEY) == 0f
                && DetectMarksRules.magnitudeOf(effects, DetectMarksRules.Kind.ENCHANTMENT) == 0f) {
            return java.util.List.of();
        }
        java.util.IdentityHashMap<io.github.jvmmw.esm.CellRef, io.github.jvmmw.render.ContainerOpen.Placed>
            placedByRef = new java.util.IdentityHashMap<>();
        if (cellBuilder.containers != null) {
            for (io.github.jvmmw.render.ContainerOpen.Placed placed : cellBuilder.containers.containers) {
                if (placed != null && placed.cellRef != null) {
                    placedByRef.put(placed.cellRef, placed);
                }
            }
        }
        java.util.List<DetectMarksRules.RefDesc> descs = new java.util.ArrayList<>();
        for (io.github.jvmmw.esm.CellRef ref : loadedCell.refs) {
            if (ref == null || ref.pos == null) {
                continue;
            }
            String lowerId = ref.refId == null ? "" : ref.refId.toLowerCase(java.util.Locale.ROOT);
            EsmObject obj = loadedCell.objects == null ? null : loadedCell.objects.get(lowerId);
            DetectMarksRules.RecordKind kind;
            if (loadedCell.creatures != null && loadedCell.creatures.containsKey(lowerId)) {
                kind = DetectMarksRules.RecordKind.CREATURE;
            } else if (loadedCell.npcs != null && loadedCell.npcs.containsKey(lowerId)) {
                kind = DetectMarksRules.RecordKind.NPC;
            } else if (obj != null && "CONT".equals(obj.rec)) {
                kind = DetectMarksRules.RecordKind.CONTAINER;
            } else {
                kind = DetectMarksRules.RecordKind.OTHER;
            }
            float[] live = cellBuilder.luaActorPositionTes(ref);
            boolean actorExists = live != null;
            float x = actorExists ? live[0] : ref.pos[0];
            float y = actorExists ? live[1] : ref.pos[1];
            float z = actorExists ? live[2] : ref.pos[2];
            boolean dead = actorExists && !cellBuilder.luaActorAlive(ref);
            boolean key = obj != null && (obj.miscFlags & EsmObject.MISC_KEY) != 0;
            boolean enchanted = obj != null && obj.enchantId != null && !obj.enchantId.isEmpty();
            java.util.List<DetectMarksRules.ItemDesc> contents = new java.util.ArrayList<>();
            if (kind == DetectMarksRules.RecordKind.NPC) {
                io.github.jvmmw.esm.ContainerStore store = cellBuilder.actorStoreForRefId(ref.refId);
                if (store != null) {
                    for (io.github.jvmmw.esm.ItemUnit unit : store.entries()) {
                        appendDetectItem(contents, unit == null ? null : unit.recordId);
                    }
                }
            } else if (kind == DetectMarksRules.RecordKind.CONTAINER) {
                io.github.jvmmw.render.ContainerOpen.Placed placed = placedByRef.get(ref);
                boolean filled = false;
                if (placed != null && placed.store != null) {
                    for (io.github.jvmmw.esm.ItemUnit unit : placed.store.entries()) {
                        appendDetectItem(contents, unit == null ? null : unit.recordId);
                        filled = true;
                    }
                }
                if (!filled && obj != null) {
                    for (EsmObject.ContItem item : obj.contents) {
                        if (item != null && item.count > 0) {
                            appendDetectItem(contents, item.item);
                        }
                    }
                }
            }
            descs.add(new DetectMarksRules.RefDesc(x, y, z, ref.enabled, ref.deleted,
                kind, dead, key, enchanted, contents));
        }
        return DetectMarksRules.compute(effects, playerStats.isWerewolf(), tesX, tesY, tesZ, descs)
            .stream().map(MapScreen.DetectedMark::of).toList();
    }

    private void appendDetectItem(java.util.List<DetectMarksRules.ItemDesc> contents, String recordId) {
        if (recordId == null || loadedCell.objects == null) {
            return;
        }
        EsmObject itemObj = loadedCell.objects.get(recordId.toLowerCase(java.util.Locale.ROOT));
        boolean isKey = itemObj != null && (itemObj.miscFlags & EsmObject.MISC_KEY) != 0;
        boolean isEnchanted = itemObj != null && itemObj.enchantId != null && !itemObj.enchantId.isEmpty();
        contents.add(new DetectMarksRules.ItemDesc(isKey, isEnchanted));
    }

    /** Build the world pictures once (one ESM scan), then stamp explored cells. */
    private void ensureGlobalBuilt() {
        if (globalBounds != null || globalScan != null) {
            return;
        }
        try {
            globalScan = io.github.jvmmw.esm.EsmFile.scanGlobalMap(
                io.github.jvmmw.esm.EsmReader.open(io.github.jvmmw.resource.TestData.esmPath()));
        } catch (Exception e) {
            Gdx.app.error("JVM-MW", "global map scan failed: " + e.getMessage());
            return;
        }
        globalBounds = io.github.jvmmw.esm.GlobalMapImage.boundsOf(globalScan.exteriorCells(),
            mapSettings.globalMapCellSize());
        if (globalBounds == null) {
            return;
        }
        java.util.function.Function<Long, LandRecord> lands = key -> {
            int gx = (int) (key >> 32);
            int gy = (int) (long) key;
            LandRecord land = LandRecord.flat(gx, gy);
            byte[] wnam = globalScan.wnamByCell().get(key);
            if (wnam != null) {
                land.wnam = wnam;
            }
            return land;
        };
        globalBaseImage = io.github.jvmmw.esm.GlobalMapImage.buildBase(globalBounds, lands);
        globalLandMask = io.github.jvmmw.esm.GlobalMapImage.buildLandMask(globalBounds, lands);
        globalOverlay = new int[globalBounds.width() * globalBounds.height()];
        globalOverlayVersion = 1;
        for (io.github.jvmmw.esm.MapFog.Explored cell : mapFog.exploredCells()) {
            stampGlobalCell(cell.gridX(), cell.gridY());
        }
    }

    private void stampGlobalCell(int gx, int gy) {
        if (globalBounds == null || !globalBounds.contains(gx, gy)) {
            return;
        }
        int[] raster = exteriorRaster(gx, gy);
        if (raster == null) {
            return;
        }
        io.github.jvmmw.esm.GlobalMapImage.stampCell(globalOverlay, globalBounds, globalLandMask,
            gx, gy, raster, mapSettings.localMapResolution());
        globalOverlayVersion++;
    }

    /**
     * windowmanagerimp.cpp:1126-1132 @ f4bec41 (setNewPlayerCell):
     * entering an exterior cell explores it and stamps the global
     * overlay; entering an interior cell lays out its fog segments
     * (localmap.cpp:286-336 getBounds/getNorthVector).
     */
    private void onMapCellActivated(io.github.jvmmw.esm.EsmFile.LoadedCell cell) {
        if (cell == null) {
            return;
        }
        if (!cell.interior) {
            currentInteriorTris = null;
            rotatedInteriorTris = null;
            currentInteriorCell = null;
            mapFog.clearInteriorLayout();
            mapFog.markExplored(cell.gridX, cell.gridY, cell.name == null ? "" : cell.name);
            stampGlobalCell(cell.gridX, cell.gridY);
            return;
        }
        currentInteriorCell = cell.name;
        currentInteriorTris = gatherCellTris(cell);
        rotatedInteriorTris = null;
        if (currentInteriorTris == null || currentInteriorTris.length < 9) {
            mapFog.clearInteriorLayout();
            return;
        }
        float[] tris = currentInteriorTris;
        float minX = Float.MAX_VALUE;
        float minY = Float.MAX_VALUE;
        float maxX = -Float.MAX_VALUE;
        float maxY = -Float.MAX_VALUE;
        for (int i = 0; i + 1 < tris.length; i += 3) {
            minX = Math.min(minX, tris[i]);
            maxX = Math.max(maxX, tris[i]);
            minY = Math.min(minY, tris[i + 1]);
            maxY = Math.max(maxY, tris[i + 1]);
        }
        float angle = 0f;
        if (cell.refs != null) {
            for (io.github.jvmmw.esm.CellRef ref : cell.refs) {
                if (ref.refId != null && ref.refId.equalsIgnoreCase("northmarker") && ref.rot != null) {
                    angle = io.github.jvmmw.esm.MapFog.northAngleFromMarkerYaw(ref.rot[2]);
                    break;
                }
            }
        }
        mapFog.setInteriorLayout(cell.name, minX, minY, maxX, maxY, angle);
        rotatedInteriorTris = rotateTris(tris, angle, mapFog.interiorCenterX(), mapFog.interiorCenterY());
    }

    private static float[] rotateTris(float[] tris, float angle, float centerX, float centerY) {
        if (tris == null) {
            return null;
        }
        float[] out = tris.clone();
        for (int i = 0; i + 1 < out.length; i += 3) {
            float[] rotated = io.github.jvmmw.esm.MapFog.rotatePoint(out[i], out[i + 1],
                centerX, centerY, angle);
            out[i] = rotated[0];
            out[i + 1] = rotated[1];
        }
        return out;
    }

    /** Per-frame fog paint around the player (localmap.cpp:478-565 @ f4bec41). */
    private void updateMapFogPaint() {
        if (loadedCell == null || isLoading()) {
            return;
        }
        float tesX = (float) eye.x;
        float tesY = (float) -eye.z;
        if (loadedCell.interior) {
            if (mapFog.hasInteriorLayout()) {
                mapFog.updatePlayerInterior(tesX, tesY);
            }
        } else {
            mapFog.updatePlayerExterior(tesX, tesY);
            lastExteriorX = tesX;
            lastExteriorY = tesY;
            hasLastExterior = true;
        }
    }

    private void closeNoteEditor() {
        editingMarker = null;
        pendingNewMarker = null;
        if (editNoteScreen != null) {
            editNoteScreen.root().setVisible(false);
        }
        if (uiStack != null && "edit-note".equals(uiStack.currentName())) {
            uiStack.pop();
        }
    }

    private void clearMapState() {
        mapFog.clear();
        customMarkers.clear();
        mapExteriorRasters.clear();
        mapInteriorRasters.clear();
        currentInteriorTris = null;
        rotatedInteriorTris = null;
        currentInteriorCell = null;
        hasLastExterior = false;
        if (globalOverlay != null) {
            java.util.Arrays.fill(globalOverlay, 0);
            globalOverlayVersion++;
        }
    }

    /**
     * Batch-next19 slice 2: per-frame feed for retained (pinned)
     * windows while no modal is open. The map tracks the player every
     * frame (updateMap, windowmanagerimp.cpp:865-890 @ f4bec41); the
     * character sheet rebuilds at the 0.5s cadence SpellListScreen's
     * REFRESH_SECONDS uses. Retained spells/inventory need nothing
     * here: UiStack.onFrame forwards their ticks, and the inventory
     * also converges through the action-driven refresh.
     */
    private void feedRetainedWindows(float dt) {
        // Batch-next20 slice 3: pinned windows stay visible beside
        // the inventory modal (UiStack.onFrame derive), so the feed
        // keeps running under it instead of freezing their data.
        if (uiStack == null || (uiStack.modalOpen()
                && !"inventory".equals(uiStack.currentName()))) {
            return;
        }
        if (loadedCell == null || isLoading()) {
            return;
        }
        if (uiStack.isRetained("map") && mapScreen != null) {
            feedMapData();
        }
        if (uiStack.isRetained("character") && character != null) {
            retainedFeedAccumulator += dt;
            if (retainedFeedAccumulator >= 0.5f) {
                retainedFeedAccumulator = 0f;
                // Mirror openCharacterPane's open-time ritual (minus push).
                pruneWorn();
                character.show(StatsSheetModel.toSheetData(characterSheetInput()), skin);
            }
        }
    }

    /**
     * Batch-next19 slice 2: apply persisted pins once the first cell is
     * playable (updatePinnedWindows, windowmanagerimp.cpp:2214-2241
     * @ f4bec41). One render site covers fresh boot (chargen clears
     * chargenActive) and deferred save loads alike.
     */
    private void restorePinnedWindows() {
        if (uiStack == null) {
            return;
        }
        if (mapScreen != null && mapScreen.isPinned()) {
            uiStack.retainRestored(mapScreen);
        }
        if (character != null && character.isPinned()) {
            uiStack.retainRestored(character);
        }
        if (spellList != null && spellList.isPinned()) {
            uiStack.retainRestored(spellList);
        }
        if (inventory != null && inventory.isPinned()) {
            uiStack.retainRestored(inventory);
        }
        feedRetainedWindows(0f);
    }


    /** Avatar preview setup: census records only, build the player body, frame it on black. No world, sound, or UI. */
    private void setupAvatarPreview() {
        try {
            EsmFile.LoadedCell cell = loadInteriorMerged(TestData.CENSUS_CELL);
            avatarMannequin = new NpcMannequin(TestData.testdataRoot());
            SceneNode placed = avatarMannequin.buildPlayerAvatar(cell);
            avatarRoot = new SceneNode();
            // TES Z-up to GL Y-up, matching the cell root conversion.
            avatarRoot.local.setToRotation(1, 0, 0, -90);
            if (placed != null) {
                avatarRoot.addChild(placed);
            }
            avatarCam = new PerspectiveCamera(50f, 800, 600);
            avatarCam.near = 1f;
            avatarCam.far = 4000f;
            avatarCam.position.set(0f, 125f, 340f);
            avatarCam.up.set(0, 1, 0);
            avatarCam.lookAt(0f, 95f, 0f);
            avatarCam.update();
            Gdx.app.log("JVM-MW", "avatar preview ready");
        } catch (Exception e) {
            Gdx.app.log("JVM-MW", "avatar preview failed: " + e);
            Gdx.app.exit();
        }
    }

    /** Avatar preview frame: idle the body, render it alone, capture to uitest/avatar.png at the deadline. */
    private void renderAvatarPreview() {
        float dt = Gdx.graphics.getDeltaTime();
        if (avatarMannequin != null) {
            float yawRad = (float) Math.toRadians(avatarPreviewYawDeg);
            avatarMannequin.updatePlayerAvatar(dt, 0f, 0f, 0f, yawRad, 0f, true);
        }
        Gdx.gl.glClearColor(0f, 0f, 0f, 1f);
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT | GL20.GL_DEPTH_BUFFER_BIT);
        if (avatarRoot != null && avatarCam != null) {
            avatarCam.up.set(0, 1, 0);
            avatarCam.lookAt(0f, 95f, 0f);
            avatarCam.update();
            avatarRoot.updateWorld(AVATAR_IDENTITY);
            renderer.render(avatarCam, avatarRoot);
        }
        if (!avatarPreviewDone && System.nanoTime() >= avatarPreviewDeadlineNanos) {
            avatarPreviewDone = true;
            captureAvatarPreview();
            Gdx.app.exit();
        }
    }

    /**
     * Inventory avatar preview: pose a separate worn body and render it
     * into the small preview target the inventory box shows. Rebuilds
     * only when the worn set changes; idles every frame while open.
     */
    private void renderInventoryPreview(float dt) {
        if (inventory == null || loadedCell == null || !inventory.root().isVisible()) {
            return;
        }
        if (previewMannequin == null) {
            previewMannequin = new NpcMannequin(TestData.testdataRoot());
            previewRoot = new SceneNode();
            previewRoot.local.setToRotation(1, 0, 0, -90);
            previewCam = new PerspectiveCamera(50f, 200, 400);
            previewCam.near = 1f;
            previewCam.far = 4000f;
            previewCam.position.set(0f, 115f, 200f);
        }
        java.util.List<String> worn = wornIdList();
        java.util.List<String> sorted = new java.util.ArrayList<>(worn);
        java.util.Collections.sort(sorted);
        String sig = sorted.toString();
        if (!sig.equals(previewWornSig)) {
            previewWornSig = sig;
            try {
                SceneNode node = previewMannequin.rebuildPlayerAvatar(loadedCell, worn);
                if (node != null && node.parent == null) {
                    previewRoot.addChild(node);
                }
            } catch (Exception e) {
                Gdx.app.log("JVM-MW", "inventory preview rebuild failed: " + e);
                return;
            }
        }
        if (previewMannequin.playerAvatarBuilt()) {
            // Face the camera (yaw PI turns the TES-forward body around).
            previewMannequin.updatePlayerAvatar(dt, 0f, 0f, 0f, (float) Math.PI, 0f, true);
        }
        previewCam.up.set(0, 1, 0);
        previewCam.lookAt(0f, 90f, 0f);
        previewCam.update();
        previewRoot.updateWorld(AVATAR_IDENTITY);
        try {
            renderer.renderPreviewTarget(previewCam, previewRoot);
            inventory.setAvatarPreview(renderer.previewTextureRegion());
            if (DebugVars.dumpSteps && !previewDumped) {
                previewDumped = true;
                renderer.dumpPreviewTarget("build/preview-avatar.png");
            }
        } catch (Exception e) {
            Gdx.app.log("JVM-MW", "inventory preview render failed: " + e);
        }
    }

    /** Avatar capture: the 3D renderer leaves its frame right-side up in the readback, unlike Scene2D (no row flip). */
    private void captureAvatarPreview() {
        Pixmap pm = Pixmap.createFromFrameBuffer(0, 0, 800, 600);
        Gdx.files.local("uitest").file().mkdirs();
        com.badlogic.gdx.graphics.PixmapIO.writePNG(Gdx.files.local("uitest/avatar.png"), pm);
        pm.dispose();
        Gdx.app.log("JVM-MW", "avatar preview screenshot uitest/avatar.png glError=" + Gdx.gl.glGetError());
    }

    /** Preview mode: sample panes at fixed spots, dev windows hidden. */
    private void setupUiPreview() {
        if (hudWin != null) {
            hudWin.setVisible(false);
        }
        perfHudOn = false;
        if (perfHud != null) {
            perfHud.setVisible(false);
        }
        if (uiPreviewAll) {
            showUiPreviewStep(UI_ALL_NORMAL);
            return;
        }
        if (uiPreviewPieces) {
            setupUiPieces();
            return;
        }
        if (uiPreviewDialogue) {
            setupUiDialoguePreview();
            return;
        }
        if (uiPreviewJournal) {
            setupUiJournalPreview();
            return;
        }
        if (uiPreviewBarter) {
            setupUiBarterPreview();
            return;
        }
        if (uiPreviewBook) {
            setupUiBookPreview();
            return;
        }
        if (uiPreviewInventory) {
            setupUiInventoryPreview();
            return;
        }
        if (uiPreviewCharacter) {
            setupUiCharacterPreview();
            return;
        }
        if (uiPreviewSpells) {
            setupUiSpellsPreview();
            return;
        }
        if (uiPreviewMap) {
            setupUiMapPreview();
            return;
        }
        if (uiPreviewMainMenu) {
            setupUiMainMenuPreview();
            return;
        }
        if (uiPreviewSettings) {
            setupUiSettingsPreview();
            return;
        }
        if (uiPreviewSaveGame) {
            setupUiSavePreview();
            return;
        }
        if (uiPreviewCredits) {
            setupUiCreditsPreview();
            return;
        }
        if (uiPreviewDeath) {
            setupUiDeathPreview();
            return;
        }
        if (uiPreviewVideo) {
            setupUiVideoPreview();
            return;
        }
        setupUiNormalPreview();
    }

    /** Combined preview (loot pane): also the black variant, which differs only in clear color. */
    private void setupUiNormalPreview() {
        java.util.List<ItemModel.ItemStack> stacks = new java.util.ArrayList<>();
        for (String id : java.util.Arrays.asList("iron_dagger", "gold_001", "ingred_flora_muckspawn_01",
                "lockpick_01", "steel_longsword", "dwarven_shield")) {
            // Stub record so cells take the real-icon branch (see the
            // inventory preview note).
            EsmObject stub = new EsmObject();
            stub.id = id;
            stub.rec = "MISC";
            stub.icon = previewIcon(id);
            ItemModel.ItemStack stack = new ItemModel.ItemStack(stub, "preview", 1, false);
            stack.recordId = id;
            stacks.add(stack);
        }
        loot.show("Container", stacks, ContainerWindow.Mode.Loot, false);
        loot.onResize(stage.getWidth(), stage.getHeight());
        loot.root().setVisible(true);
        stage.getRoot().addActor(loot.root());
        Gdx.app.log("JVM-MW", "ui preview ready");
    }

    /** One step of the all-screens cycle (ui all): clear the stage, then set up that screen. */
    private void showUiPreviewStep(int step) {
        uiPreviewAllStep = step;
        uiPreviewAllFrames = 0;
        uiPreviewBlack = step == UI_ALL_BLACK;
        stage.getRoot().clearChildren();
        switch (step) {
            case UI_ALL_DIALOGUE -> setupUiDialoguePreview();
            case UI_ALL_JOURNAL -> setupUiJournalPreview();
            case UI_ALL_BARTER -> setupUiBarterPreview();
            case UI_ALL_CHARACTER -> setupUiCharacterPreview();
            case UI_ALL_BOOK -> setupUiBookPreview();
            case UI_ALL_INVENTORY -> setupUiInventoryPreview();
            case UI_ALL_PIECES -> setupUiPieces();
            case UI_ALL_SPELLS -> setupUiSpellsPreview();
            case UI_ALL_MAP -> setupUiMapPreview();
            case UI_ALL_MAINMENU -> setupUiMainMenuPreview();
            case UI_ALL_SETTINGS -> setupUiSettingsPreview();
            case UI_ALL_SAVEGAME -> setupUiSavePreview();
            case UI_ALL_CREDITS -> setupUiCreditsPreview();
            case UI_ALL_DEATH -> setupUiDeathPreview();
            case UI_ALL_VIDEO -> setupUiVideoPreview();
            default -> setupUiNormalPreview();
        }
        Gdx.app.log("JVM-MW", "ui all step " + step + " ready");
    }

    /** Boot main menu (pre-game form; Load shown, deterministic). */
    private void setupUiMainMenuPreview() {
        if (mainMenuScreen == null) {
            setupUiNormalPreview();
            return;
        }
        mainMenuScreen.setInGame(false);
        mainMenuScreen.setLoadAvailable(true);
        mainMenuScreen.freezeBackgroundVideo();
        mainMenuScreen.onResize(stage.getWidth(), stage.getHeight());
        mainMenuScreen.root().setVisible(true);
        stage.getRoot().addActor(mainMenuScreen.root());
        Gdx.app.log("JVM-MW", "ui mainmenu preview ready");
    }

    /** Options window at its default (Video) tab. */
    private void setupUiSettingsPreview() {
        if (settingsScreen == null) {
            setupUiNormalPreview();
            return;
        }
        settingsScreen.show();
        settingsScreen.onResize(stage.getWidth(), stage.getHeight());
        stage.getRoot().addActor(settingsScreen.root());
        Gdx.app.log("JVM-MW", "ui settings preview ready");
    }

    /** Save dialog over synthetic slots (never the real save store). */
    private void setupUiSavePreview() {
        if (saveGameScreen == null) {
            setupUiNormalPreview();
            return;
        }
        saveGameScreen.setProvider(new SaveGameScreen.Provider() {
            @Override
            public java.util.List<SaveGameScreen.Slot> slots() {
                return java.util.List.of(
                    new SaveGameScreen.Slot("preview-1", "Preview Hero", "Seyda Neen", 3, 12, 7,
                        92, "12th of Heartfire", "2h 14m"),
                    new SaveGameScreen.Slot("preview-2", "Preview Hero", "Balmora", 5, 3, 8,
                        100, "3rd of Harvest", "5h 02m"));
            }

            @Override
            public void save(String slotId, String saveName) {
            }

            @Override
            public void delete(String slotId) {
            }
        });
        saveGameScreen.show();
        saveGameScreen.onResize(stage.getWidth(), stage.getHeight());
        stage.getRoot().addActor(saveGameScreen.root());
        Gdx.app.log("JVM-MW", "ui save preview ready");
    }

    /** Credits text screen (stands in for the credits video). */
    private void setupUiCreditsPreview() {
        if (creditsScreen == null) {
            setupUiNormalPreview();
            return;
        }
        creditsScreen.open();
        creditsScreen.onResize(stage.getWidth(), stage.getHeight());
        stage.getRoot().addActor(creditsScreen.root());
        Gdx.app.log("JVM-MW", "ui credits preview ready");
    }

    /** Intro video full screen (first frame; deterministic). */
    private void setupUiVideoPreview() {
        if (videoScreen == null) {
            setupUiNormalPreview();
            return;
        }
        try {
            byte[] bytes = TestData.readBytes("Video/mw_intro.bik");
            videoScreen.onResize(stage.getWidth(), stage.getHeight());
            stage.getRoot().addActor(videoScreen.root());
            videoScreen.play(bytes);
            videoScreen.setPaused(true); // freeze frame 0 for deterministic captures
        } catch (Exception e) {
            setupUiNormalPreview();
            return;
        }
        Gdx.app.log("JVM-MW", "ui video preview ready");
    }

    /** Death screen over the frozen death spot. */
    private void setupUiDeathPreview() {
        if (deathScreen == null) {
            setupUiNormalPreview();
            return;
        }
        deathScreen.open();
        deathScreen.onResize(stage.getWidth(), stage.getHeight());
        stage.getRoot().addActor(deathScreen.root());
        Gdx.app.log("JVM-MW", "ui death preview ready");
    }

    private static String uiPreviewAllPath(int step) {
        return switch (step) {
            case UI_ALL_BLACK -> "uitest/ui-black.png";
            case UI_ALL_DIALOGUE -> "uitest/ui-dialogue.png";
            case UI_ALL_JOURNAL -> "uitest/ui-journal.png";
            case UI_ALL_BARTER -> "uitest/ui-barter.png";
            case UI_ALL_CHARACTER -> "uitest/ui-character.png";
            case UI_ALL_BOOK -> "uitest/ui-book.png";
            case UI_ALL_INVENTORY -> "uitest/ui-inventory.png";
            case UI_ALL_PIECES -> "uitest/ui-pieces.png";
            case UI_ALL_SPELLS -> "uitest/ui-spells.png";
            case UI_ALL_MAP -> "uitest/ui-map.png";
            case UI_ALL_MAINMENU -> "uitest/ui-mainmenu.png";
            case UI_ALL_SETTINGS -> "uitest/ui-settings.png";
            case UI_ALL_SAVEGAME -> "uitest/ui-savegame.png";
            case UI_ALL_CREDITS -> "uitest/ui-credits.png";
            case UI_ALL_DEATH -> "uitest/ui-death.png";
            case UI_ALL_VIDEO -> "uitest/ui-video.png";
            default -> "uitest/ui-preview.png";
        };
    }

    /** Read the framebuffer back upright and write it to a uitest PNG. */
    private void captureUiPreviewTo(String shotPath) {
        Pixmap pm = Pixmap.createFromFrameBuffer(0, 0, 800, 600);
        // Framebuffer readback comes out upside down; flip rows so the
        // file is a normal top-down image for pixel tests and viewers.
        int w = pm.getWidth();
        int h = pm.getHeight();
        byte[] src = new byte[w * h * 4];
        pm.getPixels().duplicate().get(src);
        byte[] flipped = new byte[src.length];
        int rowBytes = w * 4;
        for (int y = 0; y < h; y++) {
            System.arraycopy(src, (h - 1 - y) * rowBytes, flipped, y * rowBytes, rowBytes);
        }
        Pixmap upright = new Pixmap(w, h, Pixmap.Format.RGBA8888);
        upright.getPixels().put(flipped);
        Gdx.files.local("uitest").file().mkdirs();
        com.badlogic.gdx.graphics.PixmapIO.writePNG(Gdx.files.local(shotPath), upright);
        upright.dispose();
        pm.dispose();
        Gdx.app.log("JVM-MW", "ui preview screenshot " + shotPath + " glError=" + Gdx.gl.glGetError());
    }

    /**
     * Text dump of the actor tree beside each preview PNG
     * ({@code uitest/tree-<screen>.txt}): indented class, name,
     * rect, preferred/min sizes, table padding, and label text,
     * so layout numbers can be read, searched, and diffed
     * without opening images. Coordinates are parent-relative.
     */
    private void dumpUiTree(String shotPath) {
        try {
            String base = shotPath.substring(shotPath.lastIndexOf('/') + 1)
                .replace(".png", "")
                .replaceFirst("^(geo|gray|over|ui)-", "");
            StringBuilder out = new StringBuilder();
            out.append("stage ").append(Math.round(stage.getWidth()))
                .append('x').append(Math.round(stage.getHeight())).append('\n');
            dumpActor(stage.getRoot(), 0, out);
            java.nio.file.Path file = Gdx.files.local("uitest").file().toPath()
                .resolve("tree-" + base + ".txt");
            java.nio.file.Files.writeString(file, out.toString());
            Gdx.app.log("JVM-MW", "ui tree dump " + file);
        } catch (Exception e) {
            Gdx.app.log("JVM-MW", "ui tree dump failed: " + e.getMessage());
        }
    }

    private void dumpActor(com.badlogic.gdx.scenes.scene2d.Actor actor, int depth, StringBuilder out) {
        out.append("  ".repeat(depth));
        out.append(actor.getClass().getSimpleName());
        if (actor.getName() != null && !actor.getName().isEmpty()) {
            out.append(" \"").append(actor.getName()).append('"');
        }
        float prefW = actor.getWidth();
        float prefH = actor.getHeight();
        float minW = actor.getWidth();
        float minH = actor.getHeight();
        if (actor instanceof com.badlogic.gdx.scenes.scene2d.ui.Widget widget) {
            prefW = widget.getPrefWidth();
            prefH = widget.getPrefHeight();
            minW = widget.getMinWidth();
            minH = widget.getMinHeight();
        }
        out.append(String.format(" x=%d y=%d w=%d h=%d pref=%dx%d min=%dx%d visible=%s",
            Math.round(actor.getX()), Math.round(actor.getY()),
            Math.round(actor.getWidth()), Math.round(actor.getHeight()),
            Math.round(prefW), Math.round(prefH),
            Math.round(minW), Math.round(minH),
            actor.isVisible()));
        if (actor instanceof com.badlogic.gdx.scenes.scene2d.ui.Table table) {
            out.append(String.format(" pad=%d/%d/%d/%d",
                Math.round(table.getPadLeft()), Math.round(table.getPadTop()),
                Math.round(table.getPadRight()), Math.round(table.getPadBottom())));
        }
        String text = null;
        if (actor instanceof com.badlogic.gdx.scenes.scene2d.ui.Label label) {
            text = label.getText() == null ? null : label.getText().toString();
        } else if (actor instanceof com.badlogic.gdx.scenes.scene2d.ui.TextButton button) {
            text = button.getText() == null ? null : button.getText().toString();
        }
        if (text != null && !text.isEmpty()) {
            out.append(" text=\"").append(text.replace('\n', ' ')).append('"');
        }
        out.append('\n');
        if (actor instanceof com.badlogic.gdx.scenes.scene2d.Group group) {
            for (com.badlogic.gdx.scenes.scene2d.Actor child : group.getChildren()) {
                dumpActor(child, depth + 1, out);
            }
        }
    }

    /** Character-only preview (ui character): sample sheet with stats and worn gear. */
    private void setupUiCharacterPreview() {
        StatsSheetModel.Input input = new StatsSheetModel.Input();
        input.playerName = "Preview Hero";
        input.raceName = "Nord";
        input.className = "Warrior";
        input.birthSignName = "The Warrior";
        input.health = 84;
        input.maxHealth = 100;
        input.magicka = 50;
        input.maxMagicka = 100;
        input.fatigue = 150;
        input.maxFatigue = 150;
        input.level = 3;
        input.levelProgress = 12;
        input.attributeModified = new int[] {45, 30, 32, 28, 35, 40, 30, 33};
        input.attributeBases = input.attributeModified.clone();
        input.attributeMultipliers = new int[] {1, 0, 0, 0, 0, 0, 0, 0};
        input.skillValues.put("long_blade", new StatsSheetModel.SkillRow(
            "long_blade", "Long Blade", 35, 35, 12, 10, true));
        input.skillValues.put("athletics", new StatsSheetModel.SkillRow(
            "athletics", "Athletics", 20, 20, 0, 10, true));
        input.skillValues.put("acrobatics", new StatsSheetModel.SkillRow(
            "acrobatics", "Acrobatics", 15, 15, 0, 10, true));
        input.majorSkillIds = java.util.List.of("long_blade");
        input.minorSkillIds = java.util.List.of("athletics");
        input.miscSkillIds = java.util.List.of("acrobatics");
        character.show(StatsSheetModel.toSheetData(input), skin);
        character.onResize(stage.getWidth(), stage.getHeight());
        character.root().setVisible(true);
        stage.getRoot().addActor(character.root());
        Gdx.app.log("JVM-MW", "ui character preview ready");
    }

    /** Pieces showcase: each menu texture alone, enlarged, for defect hunting. */
    private void setupUiPieces() {
        String[] stems = {
            "menu_thick_border_top_left_corner", "menu_thick_border_top_right_corner",
            "menu_thick_border_bottom_left_corner", "menu_thick_border_bottom_right_corner",
            "menu_thick_border_top", "menu_thick_border_left",
            "menu_button_frame_top_left_corner", "menu_button_frame_top",
            "menu_thin_border_top_left_corner", "menu_thin_border_top",
            "menu_divider", "menu_scroll_scroller_middle"
        };
        float x = 8f;
        float y = 520f;
        for (String stem : stems) {
            try {
                com.badlogic.gdx.graphics.g2d.TextureRegion region =
                    MenuTextures.region("textures/" + stem + ".dds");
                com.badlogic.gdx.scenes.scene2d.ui.Image img =
                    new com.badlogic.gdx.scenes.scene2d.ui.Image(
                        new com.badlogic.gdx.scenes.scene2d.utils.TextureRegionDrawable(region));
                float w = region.getRegionWidth();
                float h = region.getRegionHeight();
                float scale = Math.min(64f / w, 64f / h);
                if (scale < 1f) {
                    scale = 1f;
                }
                float dw = Math.min(256f, w * scale);
                float dh = Math.min(64f, h * scale);
                img.setSize(dw, dh);
                if (x + dw > 792f) {
                    x = 8f;
                    y -= 72f;
                }
                img.setPosition(x, y);
                stage.getRoot().addActor(img);
                x += dw + 8f;
            } catch (Exception e) {
                Gdx.app.log("JVM-MW", "pieces showcase failed for " + stem + ": " + e.getMessage());
            }
        }
        Gdx.app.log("JVM-MW", "ui pieces ready");
    }

    /** Spells-only preview (ui spells): the live provider is empty here. */
    private void setupUiSpellsPreview() {
        spellList.open();
        spellList.onResize(stage.getWidth(), stage.getHeight());
        spellList.root().setVisible(true);
        stage.getRoot().addActor(spellList.root());
        Gdx.app.log("JVM-MW", "ui spells preview ready");
    }

    /** Map-only preview (ui map): Seyda Neen grid, player mid-cell. */
    private void setupUiMapPreview() {
        int[] grid = MapMath.createRect(-2, -9, MapMath.CELL_GRID_RADIUS);
        mapScreen.setLocalData(new MapScreen.LocalData(grid, java.util.List.of(),
            java.util.List.of(), java.util.List.of(), -2, -9, 0.5f, 0.5f, 0f, false));
        mapScreen.setTitleText("Seyda Neen");
        mapScreen.show();
        mapScreen.onResize(stage.getWidth(), stage.getHeight());
        mapScreen.root().setVisible(true);
        stage.getRoot().addActor(mapScreen.root());
        Gdx.app.log("JVM-MW", "ui map preview ready");
    }

    /** Dialogue-only preview (ui dialogue): sample greeting and topics, centered. */
    private void setupUiDialoguePreview() {
        // Forget any previous preview conversation: reopening the
        // same actor otherwise appends the greeting a second time
        // (the tour sets this preview up once per pass).
        dialogue.clear();
        dialogue.openConversation("Sellus Gravius",
            new DialogueWindowScreen.ActorServices(
                DialogueWindowScreen.NPC_ALL_ITEMS, true, false, false),
            "",
            "Ah, here's the insect I've been expecting. You have some papers for me, "
                + "and it is my duty to deliver those papers to the Emperor. Never mind "
                + "your past. I'm sure you will be of great use to the Empire.");
        // Clickable topic entries so the geo/gray tours show the
        // topics pane contents (services above, keywords below).
        dialogue.setKeywords(java.util.Arrays.asList(
            "my papers", "Seyda Neen", "Census and Excise", "Moonmoth Legion Fort",
            "Balmora", "Caius Cosades", "Talos cult", "Darius Petilius",
            "Imperial Legion", "Emperor"));
        dialogue.setDisposition(66);
        dialogue.onResize(stage.getWidth(), stage.getHeight());
        dialogue.root().setVisible(true);
        stage.getRoot().addActor(dialogue.root());
        Gdx.app.log("JVM-MW", "ui dialogue preview ready");
    }

    /** Journal-only preview (ui journal): two sample entries, centered. */
    private void setupUiJournalPreview() {
        presentJournal(java.util.Arrays.asList(
            new JournalEntry("IL_TalosTreason", 50,
                "I have been asked to investigate the Talos cult within the Imperial Legion. "
                    + "I should report to Darius Petilius at Moonmoth Legion Fort for details."),
            new JournalEntry("CensusAndExcisePass", 10,
                "I have been given a package for the Emperor and deported to Morrowind. "
                    + "I should deliver the papers to Caius Cosades in Balmora.")));
        // Centered through onResize: the fixed 170,140 spot puts
        // the packed window off the top/right stage edges.
        journal.onResize(stage.getWidth(), stage.getHeight());
        journal.root().setVisible(true);
        stage.getRoot().addActor(journal.root());
        Gdx.app.log("JVM-MW", "ui journal preview ready");
    }

    /** Barter-only preview (ui barter): sample stock, goods, and piles. */
    private void setupUiBarterPreview() {
        barter.show("Arrille",
            java.util.Arrays.asList("Iron Dagger (2) Ã¢â‚¬â€ 45g", "Bread (5) Ã¢â‚¬â€ 3g", "Torch (4) Ã¢â‚¬â€ 2g"),
            java.util.Arrays.asList("Rusty Spoon (1) Ã¢â‚¬â€ 1g", "Corkbulb (3) Ã¢â‚¬â€ 2g"),
            java.util.Arrays.asList("Iron Dagger x1 Ã¢â‚¬â€ 45g"),
            java.util.Arrays.asList("Corkbulb x1 Ã¢â‚¬â€ 2g"),
            "Your gold: 120", "Arrille's gold: 300", "You owe 43g", "", skin);
        barter.onResize(stage.getWidth(), stage.getHeight());
        barter.root().setVisible(true);
        stage.getRoot().addActor(barter.root());
        Gdx.app.log("JVM-MW", "ui barter preview ready");
    }

    /** Book-only preview (ui book): sample title and text, centered. */
    private void setupUiBookPreview() {
        book.showMarkup("The Lusty Argonian Maid",
            "It was a bright cold day in December, and the winds of winter whispered through the "
                + "trees of eastern Morrowind. Crassius Curio leaned back in his chair and "
                + "sighed, the latest volume of his beloved series open before him.\n\n"
                + "\"Oh, Polonius,\" she cried, \"you doway with my virtue!\"",
            false, false);
        book.onResize(stage.getWidth(), stage.getHeight());
        book.root().setVisible(true);
        stage.getRoot().addActor(book.root());
        Gdx.app.log("JVM-MW", "ui book preview ready");
    }

    /** Inventory-only preview (ui inventory): sample rows with action buttons. */
    /** Real ITEX-style (.tga) icon names for a few preview records. */
    private static String previewIcon(String recordId) {
        String id = recordId == null ? "" : recordId.toLowerCase(java.util.Locale.ROOT);
        if (id.contains("cuirass")) {
            return "a\\tx_iron_cuirass.tga";
        }
        if (id.contains("dagger")) {
            return "w\\tx_dagger_iron.tga";
        }
        if (id.contains("longsword")) {
            return "w\\tx_iron_longsword.tga";
        }
        return "";
    }

    private void setupUiInventoryPreview() {
        java.util.List<ItemModel.ItemStack> stacks = new java.util.ArrayList<>();
        // About a hundred stacks so the item grid overflows its
        // pane and the horizontal scroll container gets exercised
        // (scrollbar, column flow, clipping) in both shot modes.
        String[] sampleIds = {"iron_cuirass", "iron_dagger", "p_restore_health_s",
            "ingred_corkbulb_root_01", "book_skillmarksman1", "gold_001",
            "lockpick_01", "steel_longsword", "dwarven_shield", "torch_01"};
        for (int i = 0; i < 100; i++) {
            String id = sampleIds[i % sampleIds.length];
            // Stub record so ItemWidget takes the real-icon branch
            // (a null obj renders an empty cell, ItemWidget.java:163).
            // Icon strings keep the ESM .tga spelling on purpose: the
            // preview then exercises the .tga-to-.dds resolution.
            EsmObject stub = new EsmObject();
            stub.id = id;
            stub.rec = "MISC";
            stub.icon = previewIcon(id);
            ItemModel.ItemStack stack = new ItemModel.ItemStack(stub, id, 1 + (i % 5), false);
            stack.recordId = id;
            if (i % 17 == 0) {
                stack.type = ItemModel.ItemStack.Type.Equipped;
            }
            stacks.add(stack);
        }
        inventory.updatePlayer(stacks,
            java.util.List.of(new InventoryWindow.WornSlot("1", "Iron Cuirass")), 140, 300, 42);
        inventory.onResize(stage.getWidth(), stage.getHeight());
        inventory.root().setVisible(true);
        stage.getRoot().addActor(inventory.root());
        Gdx.app.log("JVM-MW", "ui inventory preview ready");
    }

    /**
     * Golden-image gate for one geo/gray capture: compares the
     * fresh PNG against uitest/golden/ (pixel diff over a small
     * tolerance) or copies it there in update mode ("goldens"
     * arg). Any failure increments uiGoldenFailures, which
     * exitUiPreview turns into a nonzero process exit so the
     * gradle run fails. Non-gated paths (plain ui- captures)
     * pass through untouched.
     */
    private void checkGolden(String shotPath) {
        if (!shotPath.startsWith("uitest/geo-") && !shotPath.startsWith("uitest/gray-")
                && !shotPath.startsWith("uitest/overlap-")) {
            return;
        }
        String goldenPath = shotPath.replace("uitest/", "uitest/golden/");
        java.io.File shot = Gdx.files.local(shotPath).file();
        java.io.File golden = Gdx.files.local(goldenPath).file();
        if (uiPreviewUpdateGoldens) {
            try {
                golden.getParentFile().mkdirs();
                java.nio.file.Files.copy(shot.toPath(), golden.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                Gdx.app.log("JVM-MW", "GOLDEN UPDATED " + goldenPath);
            } catch (java.io.IOException e) {
                uiGoldenFailures++;
                Gdx.app.error("JVM-MW", "GOLDEN UPDATE FAILED " + goldenPath + ": " + e);
            }
            return;
        }
        if (!golden.exists()) {
            uiGoldenFailures++;
            Gdx.app.error("JVM-MW", "GOLDEN MISSING " + goldenPath
                + " (run once with the goldens arg to create it)");
            return;
        }
        com.badlogic.gdx.graphics.Pixmap fresh = null;
        com.badlogic.gdx.graphics.Pixmap gold = null;
        try {
            fresh = new com.badlogic.gdx.graphics.Pixmap(Gdx.files.local(shotPath));
            gold = new com.badlogic.gdx.graphics.Pixmap(Gdx.files.local(goldenPath));
            if (fresh.getWidth() != gold.getWidth() || fresh.getHeight() != gold.getHeight()) {
                uiGoldenFailures++;
                Gdx.app.error("JVM-MW", "GOLDEN SIZE " + shotPath + " fresh "
                    + fresh.getWidth() + "x" + fresh.getHeight() + " golden "
                    + gold.getWidth() + "x" + gold.getHeight());
                return;
            }
            int w = fresh.getWidth();
            int h = fresh.getHeight();
            int diff = 0;
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    int a = fresh.getPixel(x, y);
                    int b = gold.getPixel(x, y);
                    if (Math.abs(((a >> 24) & 0xff) - ((b >> 24) & 0xff)) > 8
                            || Math.abs(((a >> 16) & 0xff) - ((b >> 16) & 0xff)) > 8
                            || Math.abs(((a >> 8) & 0xff) - ((b >> 8) & 0xff)) > 8) {
                        diff++;
                    }
                }
            }
            int allowed = Math.max(64, (int) (w * h * 0.0005));
            if (diff > allowed) {
                uiGoldenFailures++;
                Gdx.app.error("JVM-MW", "GOLDEN DIFF " + shotPath + " " + diff
                    + " px differ (allowed " + allowed + ")");
            } else {
                Gdx.app.log("JVM-MW", "GOLDEN OK " + shotPath + " diff=" + diff);
            }
        } catch (RuntimeException e) {
            uiGoldenFailures++;
            Gdx.app.error("JVM-MW", "GOLDEN COMPARE FAILED " + shotPath + ": " + e);
        } finally {
            if (fresh != null) {
                fresh.dispose();
            }
            if (gold != null) {
                gold.dispose();
            }
        }
    }

    /** Preview exit: nonzero when the golden gate failed. */
    private void exitUiPreview() {
        if (uiGoldenFailures > 0) {
            Gdx.app.error("JVM-MW", "ui golden gate FAILED: " + uiGoldenFailures
                + " capture(s) missing or differing (run with goldens arg to update)");
            System.exit(1);
        }
        Gdx.app.exit();
    }

    /** Screenshot-mode output prefix: geo-/gray- keeps modes apart from texture goldens. */
    private String previewOutPath(String path) {
        if (uiPreviewGeo) {
            return path.replace("uitest/ui-", "uitest/geo-");
        }
        if (uiPreviewGray) {
            return path.replace("uitest/ui-", "uitest/gray-");
        }
        if (uiPreviewOverlap) {
            return path.replace("uitest/ui-", "uitest/overlap-");
        }
        return path;
    }

    private void renderUiPreview() {
        if (uiPreviewBlack) {
            Gdx.gl.glClearColor(0f, 0f, 0f, 1f);
        } else if (uiPreviewGeo || uiPreviewGray || uiPreviewOverlap) {
            Gdx.gl.glClearColor(0.5f, 0.5f, 0.5f, 1f);
        } else {
            Gdx.gl.glClearColor(0.08f, 0.09f, 0.12f, 1f);
        }
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT | GL20.GL_DEPTH_BUFFER_BIT);
        ForwardRenderer.resetForScene2d();
        updateLoader();
        if (!uiPreviewAll && !uiPreviewPieces && !uiPreviewDialogue && !uiPreviewJournal && !uiPreviewBarter
            && !uiPreviewBook && !uiPreviewInventory && !uiPreviewCharacter
            && !uiPreviewSpells && !uiPreviewMap && !uiPreviewMainMenu
            && !uiPreviewSettings && !uiPreviewSaveGame && !uiPreviewCredits && !uiPreviewDeath && !uiPreviewVideo) {
            loot.onResize(stage.getWidth(), stage.getHeight());
        }
        stage.act(Gdx.graphics.getDeltaTime());
        stage.draw();
        if (uiPreviewAll) {
            uiPreviewAllFrames++;
            if (uiPreviewAllFrames >= uiPreviewAllFramesPerScreen) {
                String tourShotPath = previewOutPath(uiPreviewAllPath(uiPreviewAllStep));
                captureUiPreviewTo(tourShotPath);
                dumpUiTree(tourShotPath);
                checkGolden(tourShotPath);
                if (uiPreviewAllStep >= UI_ALL_LAST) {
                    if (uiPreviewShots && uiPreviewGeo) {
                        // Second pass of "ui shots": same tour with real
                        // textures on gray, same stage batch now in
                        // pass-through mode (Stage has no setBatch).
                        uiPreviewGeo = false;
                        uiPreviewGray = true;
                        if (uiPreviewGeometryBatch != null) {
                            uiPreviewGeometryBatch.setGeometryMode(false);
                        }
                        showUiPreviewStep(UI_ALL_NORMAL);
                    } else {
                        exitUiPreview();
                    }
                } else {
                    showUiPreviewStep(uiPreviewAllStep + 1);
                }
            }
            return;
        }
        if (!uiPreviewDone && System.nanoTime() >= uiPreviewDeadlineNanos) {
            uiPreviewDone = true;
            String shotPath = uiPreviewMainMenu ? "uitest/ui-mainmenu.png"
                : uiPreviewSettings ? "uitest/ui-settings.png"
                : uiPreviewSaveGame ? "uitest/ui-savegame.png"
                : uiPreviewCredits ? "uitest/ui-credits.png"
                : uiPreviewDeath ? "uitest/ui-death.png"
                : uiPreviewVideo ? "uitest/ui-video.png"
                : uiPreviewSpells ? "uitest/ui-spells.png"
                : uiPreviewMap ? "uitest/ui-map.png"
                : uiPreviewPieces ? "uitest/ui-pieces.png"
                : uiPreviewCharacter ? "uitest/ui-character.png"
                : uiPreviewBook ? "uitest/ui-book.png"
                : uiPreviewInventory ? "uitest/ui-inventory.png"
                : uiPreviewBarter ? "uitest/ui-barter.png"
                : uiPreviewJournal ? "uitest/ui-journal.png"
                : uiPreviewDialogue ? "uitest/ui-dialogue.png"
                : uiPreviewBlack ? "uitest/ui-black.png" : "uitest/ui-preview.png";
            String outPath = previewOutPath(shotPath);
            captureUiPreviewTo(outPath);
            dumpUiTree(outPath);
            checkGolden(outPath);
            exitUiPreview();
        }
    }

    private void buildUi() {
        // Boot foundations: settings store (owns gui font size) and
        // the retained font registry + measurer behind the book and
        // journal windows. Morrowind installs name the Fallback
        // stems magic_cards_regular / daedric_font.
        // Phase 9 slice 1 boot: music volume keeps its tuned DebugVars
        // default (0.24) instead of the cfg 0.5; the user file then wins.
        java.util.Map<SettingsStore.SettingKey, String> settingsOverrides = new java.util.HashMap<>();
        for (SettingsCatalog.Entry entry : SettingsCatalog.slice1().entries()) {
            if ("musicVolume".equals(entry.debugVarsKey())) {
                settingsOverrides.put(new SettingsStore.SettingKey(entry.category(), entry.name()),
                    Float.toString(DebugVars.musicVolume));
            }
        }
        settingsStore = new SettingsStore(SettingsCatalog.slice1(), settingsOverrides);
        // User settings live beside openmw.cfg (userconfig settings.cfg,
        // the file Manager::load returns; configurationmanager.cpp
        // Manager::load @ f4bec41). The port's earlier cwd settings.cfg
        // layers on top when distinct, so pre-existing saved values win.
        Path openmwCfgPath = io.github.jvmmw.esm.PluginGmsts.defaultCfg();
        settingsFilePath = openmwCfgPath.getParent() != null
            ? openmwCfgPath.getParent().resolve("settings.cfg")
            : Gdx.files.local("settings.cfg").file().toPath();
        settingsStore.loadLayeredCfg(openmwCfgPath);
        try {
            settingsStore.loadSettingsCfg(settingsFilePath);
        } catch (Exception e) {
            Gdx.app.log("JVM-MW", "settings.cfg load failed: " + e.getMessage());
        }
        Path legacySettingsPath = Gdx.files.local("settings.cfg").file().toPath();
        if (!legacySettingsPath.toAbsolutePath().normalize()
                .equals(settingsFilePath.toAbsolutePath().normalize())) {
            try {
                settingsStore.loadSettingsCfg(legacySettingsPath);
            } catch (Exception e) {
                Gdx.app.log("JVM-MW", "legacy cwd settings.cfg load failed: " + e.getMessage());
            }
        }
        io.github.jvmmw.debug.EngineConsole.bindSettingsStore(() -> settingsStore);
        // [Game] content lives in the user openmw.cfg, not settings.cfg;
        // seed it so content readers (Lua discovery) stop throwing.
        try {
            java.util.List<String> cfgContent = io.github.jvmmw.esm.PluginGmsts.contentList(
                io.github.jvmmw.esm.PluginGmsts.defaultCfg());
            if (!cfgContent.isEmpty() && settingsStore.getUserString("content", "Game") == null) {
                settingsStore.setStringArray("content", "Game", cfgContent);
            }
        } catch (Exception e) {
            Gdx.app.log("JVM-MW", "openmw.cfg content seed failed: " + e.getMessage());
        }
        // Fallback seeding: cfg files first, shipped defaults fill the
        // rest (init is putIfAbsent, so the first writer wins;
        // configurationmanager.cpp composing fallback merge @ f4bec41).
        try {
            int seeded = io.github.jvmmw.fallback.FallbackSeeder.seed(fallbackMap,
                io.github.jvmmw.fallback.FallbackSeeder.defaultSources(settingsFilePath, TestData.dataRoot()));
            int defaults = io.github.jvmmw.fallback.FallbackDefaults.seedInto(fallbackMap);
            Gdx.app.log("JVM-MW", "fallback tokens seeded=" + seeded + " defaults=" + defaults);
        } catch (Throwable seedFailure) {
            Gdx.app.error("JVM-MW", "fallback seeding failed", seedFailure);
        }
        // Translation files (cel/top/mrk) for dialogue/journal topics; absent files stay identity.
        translationStorage = new io.github.jvmmw.translation.TranslationStorage();
        translationStorage.setEncoder(dataEncoding);
        try {
            translationStorage.loadTranslationData(new io.github.jvmmw.translation.TranslationStorage.DataFiles() {
                @Override
                public boolean doesExist(String fileName) {
                    return TestData.vfsExists(fileName);
                }

                @Override
                public byte[] readAllBytes(String fileName) throws java.io.IOException {
                    try {
                        return TestData.readBytes(fileName);
                    } catch (Exception e) {
                        throw new java.io.IOException("failed to open translation file: " + fileName, e);
                    }
                }
            }, "Morrowind.esm");
        } catch (Throwable translationFailure) {
            Gdx.app.error("JVM-MW", "translation data load failed", translationFailure);
        }
        settingsProvider = new SettingsScreenProvider(settingsStore,
            (entry, value) -> applyBoundSetting(entry, value));
        for (SettingsCatalog.Entry entry : settingsProvider.debugVarsBoundEntries()) {
            applyBoundSetting(entry, boundSettingValue(entry));
        }
        try {
            saveStore = new SaveStore(Gdx.files.local("saves").file().toPath(), "",
                name -> {
                    if (settingsStore != null) {
                        settingsStore.setString("character", "Saves", name);
                    }
                });
            saveStore.setWritesDisabled(DebugVars.noSaveWrites);
            if (DebugVars.noSaveWrites) {
                Gdx.app.log("JVM-MW", "save writing disabled (read-only mode)");
            }
        } catch (Exception e) {
            saveStore = null;
            Gdx.app.log("JVM-MW", "saves open failed: " + e.getMessage());
        }
        MwSkinFactory.Assembly assembly = MwSkinFactory.create(dataEncoding,
            () -> settingsStore.guiFontSize());
        fontRegistry = assembly.fonts();
        fontMeasurer = assembly.measurer();
        skin = assembly.skin();
        MenuTextures menuTextures = assembly.menuTextures();
        MwCursors.install();
        Drawable panel = assembly.panel();
        BitmapFont font = assembly.font();
        Drawable dim = assembly.dim();

        guiDpiRatio = Gdx.graphics != null && Gdx.graphics.getWidth() > 0
            ? Gdx.graphics.getBackBufferWidth() / Gdx.graphics.getWidth() : 1;
        guiScaleFactor = UiScale.guiScale(
            settingsStore.guiScalingFactor(),
            Gdx.graphics == null ? 0 : Gdx.graphics.getBackBufferWidth(),
            Gdx.graphics == null ? 0 : Gdx.graphics.getWidth());
        float guiUpp = Gdx.graphics == null ? 1f
            : UiScale.unitsPerPixel(Gdx.graphics.getWidth(),
                Gdx.graphics.getHeight(), guiScaleFactor);
        ScreenViewport guiViewport = new ScreenViewport();
        guiViewport.setUnitsPerPixel(guiUpp);
        uiPreviewGeometryBatch = (uiPreviewGeo || uiPreviewOverlap)
            ? new io.github.sosgames.engine.ui.GeometryBatch() : null;
        if (uiPreviewGeometryBatch != null && uiPreviewOverlap) {
            // Overlap tour/single captures: textures draw normally
            // and the recorded borders stroke on top in one frame.
            uiPreviewGeometryBatch.setGeometryMode(false);
            uiPreviewGeometryBatch.setOverlayMode(true);
        }
        stage = new Stage(guiViewport,
            uiPreviewGeometryBatch != null ? uiPreviewGeometryBatch
                : new com.badlogic.gdx.graphics.g2d.SpriteBatch());
        Group overlay = new Group();
        hudOverlay = overlay;
        Window win = new Window("JVM-MW", skin);
        Table body = new Table();
        body.defaults().pad(6);
        status = new Label("LoadingÃ¢â‚¬Â¦", skin);
        status.setWrap(true);
        body.add(status).width(420).colspan(3).row();
        body.add(meshButton("Town", EXT_PREFIX + TestData.TOWN_GRID_X + "," + TestData.TOWN_GRID_Y));
        body.add(archerButton()).row();
        hudScroll = new ScrollPane(body, skin);
        hudScroll.setFadeScrollBars(false);
        hudScroll.setScrollingDisabled(true, false);
        UiScreen.hoverScrollFocus(hudScroll);
        hudWin = win;
        win.add(hudScroll).growX().row();
        layoutHud();
        overlay.addActor(win);

        loaderImage = new Image();
        loader = new Table();
        loader.setFillParent(true);
        loader.setTouchable(Touchable.enabled);
        loader.setBackground(dim);
        loader.add(loaderImage).row();
        Image loaderBar = new Image(dim);
        loaderBar.setColor(0.8f, 0.8f, 0.8f, 1f);
        loaderBarCell = loader.add(loaderBar).width(1f).height(10f).padTop(6f);
        loader.setVisible(false);
        overlay.addActor(loader);

        walkTileCaption = new Label("", skin);
        walkBars = new ProgressBar[2 * EsmFile.CELL_GRID_RADIUS + 1][2 * EsmFile.CELL_GRID_RADIUS + 1];
        Table grid = new Table();
        int radius = EsmFile.CELL_GRID_RADIUS;
        for (int dy = radius; dy >= -radius; dy--) {
            for (int dx = -radius; dx <= radius; dx++) {
                if (!EsmFile.inCellGrid(dx, dy, 0, 0, radius)) {
                    grid.add().size(38, 10).pad(1);
                    continue;
                }
                ProgressBar bar = new ProgressBar(0f, 1f, 0.01f, false, skin);
                bar.setAnimateDuration(0f);
                walkBars[dx + radius][dy + radius] = bar;
                grid.add(bar).size(36, 10).pad(1);
            }
            grid.row();
        }
        walkTiles = new Table();
        walkTiles.setFillParent(true);
        walkTiles.bottom().right().pad(12);
        walkTiles.setTouchable(Touchable.disabled);
        walkTiles.add(walkTileCaption).right().padBottom(4).row();
        walkTiles.add(grid);
        walkTiles.setVisible(false);
        overlay.addActor(walkTiles);

        perfLabel = new Label("", skin);
        perfHud = new Table();
        perfHud.setFillParent(true);
        perfHud.top().right().pad(12);
        perfHud.setTouchable(Touchable.disabled);
        perfHud.add(perfLabel).right();
        overlay.addActor(perfHud);

        // Always-on FPS readout, top-left, same skin font as the perf HUD.
        fpsLabel = new Label("", skin);
        fpsHud = new Table();
        fpsHud.setFillParent(true);
        fpsHud.top().left().pad(12);
        fpsHud.setTouchable(Touchable.disabled);
        fpsHud.add(fpsLabel).left();
        overlay.addActor(fpsHud);

        LabelStyle aimStyle = new LabelStyle(font, Color.WHITE);
        aimShadow = new Label("", new LabelStyle(font, Color.BLACK));
        aimName = new Label("", aimStyle);
        aimShadow.setTouchable(Touchable.disabled);
        aimName.setTouchable(Touchable.disabled);
        aimShadow.setVisible(false);
        aimName.setVisible(false);
        overlay.addActor(aimShadow);
        overlay.addActor(aimName);
        hud = new HudScreen();
        hud.setSpellBoxClicked(this::toggleSpellWindow);
        hud.setWeaponBoxClicked(this::toggleInventoryFromHud);
        stage.getRoot().addActor(hud.root());
        hud.onResize(stage.getWidth(), stage.getHeight());
        if (uiPreview) {
            // Preview shots frame one screen only: keep the world
            // HUD and debug overlay out of the picture (the HUD bars
            // otherwise leak into every geometry capture).
            hud.root().setVisible(false);
            overlay.setVisible(false);
        }
        // The debug overlay is the stack's base layer; modal screens stack above it later.
        uiStack = new UiStack(stage.getRoot(), overlay);
        uiStack.setResizeDispatch(screen -> {
            if (stage != null) {
                dispatchScreenResize(screen, stage.getWidth(), stage.getHeight());
            }
        });
        UiProbe.bind(uiStack);
        UiProbe.bindRectStore(uiProbeRectStore());
        dragAndDrop = new DragAndDrop();
        dragAndDrop.setListener(new DragAndDrop.Listener() {
            @Override
            public void onBoundRefused(ItemModel.ItemStack item) {
                queueMessage("#{sBarterDialog12}");
            }

            @Override
            public void onDropped(Object targetModel, ItemModel.ItemStack item, int count) {
                handleWindowDrop(item, count);
            }

            @Override
            public void onFinished() {
            }
        });
        // UI sounds have no player yet; the seam stays seated for the audio pass.
        dragAndDrop.setSoundHook(new DragAndDrop.SoundHook() {
            @Override
            public void playUp(ItemModel.ItemStack item) {
            }

            @Override
            public void playDown(ItemModel.ItemStack item) {
            }
        });
        messageQueue = new MessageQueue();
        messageBoxLayer = new MessageBoxLayer(messageQueue, skin);
        uiStack.topLayer().addActor(messageBoxLayer);
        messageBoxLayer.placeWindow(14f, 96f);
        loot = new ContainerWindow(skin, panel,
            menuTextures == null ? null : menuTextures.thinPanel(),
            menuTextures == null ? null : menuTextures.divider(),
            menuTextures == null ? null : menuTextures.titlePlate(), dragAndDrop);
        loot.setListener(new ContainerWindow.Listener() {
            @Override
            public void onTakeItem(ItemModel.ItemStack stack, int count) {
                takeFromContainer(stack, count);
            }

            @Override
            public void onReadItem(ItemModel.ItemStack stack) {
                openContainerBook(stack);
            }

            @Override
            public void onDragItem(ItemModel.ItemStack stack, int count) {
                takeFromContainer(stack, count);
            }

            @Override
            public void onTakeAll() {
                // Pickpocket take-all rolls per visible stack and
                // stops at detection (pickpocketitemmodel.cpp:160-175
                // @ f4bec41 via per-stack onTakeItem).
                if (pickpocketPaneOpen()) {
                    for (ItemModel.ItemStack visible : pickpocketSession.model.visibleItems()) {
                        if (pickpocketSession == null
                                || pickpocketSession.model.pickpocketDetected()) {
                            break;
                        }
                        if (!(visible.ref instanceof ItemUnit entry)) {
                            continue;
                        }
                        ItemModel.ItemStack stack = new ItemModel.ItemStack(
                            entry.obj, lootPlaced, entry.getCount(false), false);
                        stack.recordId = entry.recordId;
                        stack.ref = entry;
                        takeFromContainer(stack, entry.getCount(false));
                    }
                    return;
                }
                for (ItemUnit unit : ContainerOpen.takeAll(lootPlaced)) {
                    int n = unit.getCount();
                    if (n != 0) {
                        playerStore.add(unit, n, playerMaxCharge());
                    }
                }
                refreshLootPane();
                refreshInventoryPane();
            }

            @Override
            public void onCloseRequest() {
                if ("container".equals(uiStack.currentName())) {
                    uiStack.pop();
                }
            }

            @Override
            public void onPaneClosed() {
                // Pickpocket close (pickpocketitemmodel.cpp:94-108
                // @ f4bec41): an undetected session rolls finish()
                // once; a detected one already committed its crime.
                if (pickpocketSession != null && lootPlaced == pickpocketSession.placed) {
                    PickpocketSession session = pickpocketSession;
                    pickpocketSession = null;
                    session.model.onClose(false);
                    lootPlaced = null;
                    return;
                }
                if (lootPlaced != null && cellBuilder != null) {
                    cellBuilder.containers.closeAnimated(lootPlaced);
                }
                lootPlaced = null;
            }

            @Override
            public void onDisposeCorpse() {
                // Empties the corpse loot; removing the body from the
                // world has no path yet.
                if (lootPlaced != null) {
                    lootPlaced.store.clear();
                }
                refreshLootPane();
            }
        });
        loot.setMessageCallback(key -> queueMessage(key));
        character = new CharacterScreen(skin, panel,
            menuTextures == null ? null : menuTextures.thinPanel(),
            menuTextures == null ? null : menuTextures.divider(),
            menuTextures == null ? null : menuTextures.titlePlate(),
            menuTextures == null ? null : menuTextures.pinUp(),
            menuTextures == null ? null : menuTextures.pinDown());
        character.setItemDragActiveSupplier(dragAndDrop::isOnDragAndDrop);
        character.setListener(new CharacterScreen.Listener() {
            @Override
            public void onCloseRequest() {
                if ("character".equals(uiStack.currentName())) {
                    uiStack.pop();
                }
            }
        });
        consoleScreen = new io.github.sosgames.engine.ui.ConsoleScreen(skin, panel,
            menuTextures == null ? null : menuTextures.divider(), io.github.jvmmw.debug.EngineConsole::run);
        inventory = new InventoryWindow(skin, panel,
            menuTextures == null ? null : menuTextures.thinPanel(),
            menuTextures == null ? null : menuTextures.divider(),
            menuTextures == null ? null : menuTextures.titlePlate(), dragAndDrop,
            menuTextures == null ? null : menuTextures.pinUp(),
            menuTextures == null ? null : menuTextures.pinDown());
        inventory.setListener(new InventoryWindow.Listener() {
            @Override
            public void onCloseRequest() {
                if ("inventory".equals(uiStack.currentName())) {
                    uiStack.pop();
                }
            }

            @Override
            public void onUseEquip(ItemModel.ItemStack stack, int count) {
                for (int i = 0; i < count; i++) {
                    if (stack.ref instanceof ItemUnit unit) {
                        useEquipOne(unit);
                    } else {
                        useEquipOne(stack.recordId);
                    }
                }
                refreshInventoryPane();
            }

            @Override
            public void onDropItem(ItemModel.ItemStack stack, int count) {
                // No world-drop spawn path yet: units leave the inventory.
                if (stack.ref instanceof ItemUnit unit) {
                    playerStore.remove(unit, count);
                } else {
                    removeLootUnits(stack.recordId, count);
                }
                refreshInventoryPane();
            }

            @Override
            public void onTransferItem(ItemModel.ItemStack stack, int count) {
                if (lootPlaced != null) {
                    ItemUnit src = stack.ref instanceof ItemUnit u ? u : null;
                    ItemUnit proto = src != null ? src : new ItemUnit(stack.recordId, stack.obj, count);
                    ContainerOpen.putBack(lootPlaced, proto, count, playerMaxCharge());
                    if (src != null) {
                        playerStore.remove(src, count);
                    } else {
                        removeLootUnits(stack.recordId, count);
                    }
                    refreshLootPane();
                }
                refreshInventoryPane();
            }

            @Override
            public void onSellItem(ItemModel.ItemStack stack, int count) {
                // Barter runs on BarterScreen; selling from here is inert.
                refreshInventoryPane();
            }

            @Override
            public void onDragItem(ItemModel.ItemStack stack, int count) {
                for (int i = 0; i < count; i++) {
                    if (stack.ref instanceof ItemUnit unit) {
                        useEquipOne(unit);
                    } else {
                        useEquipOne(stack.recordId);
                    }
                }
                refreshInventoryPane();
            }

            @Override
            public void onSlotClicked(String slotLabel) {
                int colon = slotLabel == null ? -1 : slotLabel.indexOf(':');
                if (colon <= 0) {
                    return;
                }
                try {
                    ItemUnit wornUnit = wornUnits.get(Integer.parseInt(slotLabel.substring(0, colon).trim()));
                    if (wornUnit != null) {
                        unequipUnit(wornUnit);
                    }
                } catch (NumberFormatException ignored) {
                    // Slot label carries no number: nothing to unequip.
                }
                refreshInventoryPane();
            }
        });
        inventory.setMessageCallback(key -> queueMessage(key));
        // Paper-doll drops: the UI overlay resolves slot rects from
        // occupancy only, so re-resolve authoritatively here (broken /
        // already-worn included) and place on the dropped rect, mirroring
        // equipUnit. A worn entry dropped back on its rect unequips.
        inventory.setPaperDollListener(new InventoryWindow.PaperDollListener() {
            @Override
            public void onPaperEquip(ItemModel.ItemStack stack, int count, int targetSlot) {
                ItemUnit unit = stack.ref instanceof ItemUnit u ? u : findPlayerUnit(stack.recordId);
                if (unit == null) {
                    return;
                }
                PaperDollRules.SlotRect rect = PaperDollRules.rectFor(targetSlot);
                if (rect == null) {
                    return;
                }
                PaperDollRules.Decision d = PaperDollRules.resolve(
                    rect.centerX(), rect.centerY(), unit, wornUnits);
                if (d.kind() == PaperDollRules.Kind.UNEQUIP) {
                    unequipUnit(unit);
                    return;
                }
                if (d.kind() != PaperDollRules.Kind.EQUIP || d.targetSlot() < 0
                        || playerItemBroken(unit)) {
                    return;
                }
                if (d.displacedHandSlot() >= 0) {
                    EquipRules.unequipUnitSlot(wornUnits, d.displacedHandSlot());
                }
                EquipRules.unequipUnitSlot(wornUnits, d.targetSlot());
                wornUnits.put(d.targetSlot(), unit);
                syncWornUnitsToStore();
                refreshAvatarDressing();
                refreshInventoryPane();
            }

            @Override
            public void onPaperUnequip(int slot) {
                ItemUnit wornUnit = wornUnits.get(slot);
                if (wornUnit != null) {
                    unequipUnit(wornUnit);
                }
            }
        });
        dialogue = new DialogueWindowScreen(skin, panel,
            menuTextures == null ? null : menuTextures.thinPanel(),
            menuTextures == null ? null : menuTextures.divider(),
            menuTextures == null ? null : menuTextures.titlePlate(),
            TextColours.loadColours(null), null, fontMeasurer, fontMeasurer,
            fontRegistry.defaultFontName(), null);
        dialogue.setColorTopicsEnabled(settingsStore.colorTopicEnabled());
        dialogue.setSoundHook(BookWindowScreen.SoundHook.NO_OP);
        dialogue.setListener(new DialogueWindowScreen.Listener() {
            @Override
            public void onTopicActivated(String topicId) {
                if (dialogueManager != null) {
                    dialogueManager.keywordSelected(topicId, dialogue::addResponse);
                    dialogue.updateTopics();
                }
            }

            @Override
            public void onChoiceActivated(int choiceId) {
                if (dialogueManager != null) {
                    dialogueManager.questionAnswered(choiceId, dialogue::addResponse);
                    dialogue.updateTopics();
                }
            }

            @Override
            public void onGoodbyeActivated() {
                popDialogue();
            }

            @Override
            public void onCloseRequest() {
                popDialogue();
            }

            @Override
            public void onServiceSelected(DialogueWindowScreen.Service service) {
                DialogueManager.ServiceType type = switch (service) {
                    case BARTER -> DialogueManager.ServiceType.BARTER;
                    case SPELLS -> DialogueManager.ServiceType.SPELLS;
                    case TRAVEL -> DialogueManager.ServiceType.TRAVEL;
                    case SPELLMAKING -> DialogueManager.ServiceType.SPELLMAKING;
                    case ENCHANTING -> DialogueManager.ServiceType.ENCHANTING;
                    case TRAINING -> DialogueManager.ServiceType.TRAINING;
                    case REPAIR -> DialogueManager.ServiceType.REPAIR;
                    case COMPANION_SHARE -> null;
                };
                // Any refusal first, then the specific service
                // (dialogue.cpp:443-465 @ f4bec41).
                if (dialogueManager != null) {
                    if (dialogueManager.checkServiceRefused(dialogue::addResponse)) {
                        return;
                    }
                    if (type != null
                            && dialogueManager.checkServiceRefused(dialogue::addResponse, type)) {
                        return;
                    }
                }
                switch (service) {
                    case BARTER -> openBarter();
                    case SPELLS -> openSpellBuying();
                    case TRAVEL -> {
                        if ((talkNpc != null && CreatureTravelRules.canOfferTravel(talkNpc))
                                || (talkCreature != null && CreatureTravelRules.canOfferTravel(talkCreature))) {
                            openTravel();
                        }
                    }
                    case SPELLMAKING -> openSpellCreation();
                    case ENCHANTING -> openEnchantingNpc();
                    case TRAINING -> openTraining();
                    case REPAIR -> openMerchantRepair();
                    case COMPANION_SHARE -> openCompanionShare();
                }
            }

            @Override
            public void onPersuasionAction(PersuasionScreen.Action action) {
                if (dialogueManager != null) {
                    dialogueManager.persuade(action, dialogue::addResponse);
                    dialogue.updateTopics();
                }
            }

            @Override
            public void onPaneClosed() {
                if (dialogueManager != null) {
                    dialogueManager.goodbyeSelected();
                    // Known topics persist across conversations
                    // (OpenMW clears them only on new game,
                    // statemanagerimp.cpp:58 @ f4bec41); harvesting
                    // happens at rebuild/save instead.
                }
                talkActorId = null;
                talkNpc = null;
                talkCreature = null;
            }
        });
        journal = new JournalWindowScreen(skin, panel,
            menuTextures == null ? null : menuTextures.thinPanel(),
            menuTextures == null ? null : menuTextures.divider(),
            menuTextures == null ? null : menuTextures.titlePlate(),
            BookWindowScreen.SoundHook.NO_OP, true);
        journal.setItemDragActiveSupplier(dragAndDrop::isOnDragAndDrop);
        journal.setSettingsStore(settingsStore);
        journal.setListener(new JournalWindowScreen.Listener() {
            @Override
            public void onCloseRequest() {
                if ("journal".equals(uiStack.currentName())) {
                    uiStack.pop();
                }
            }
        });
        // No thin inner ring here: the parchment book background
        // fills the whole window (a panel ring would paint its
        // black center over the pages).
        book = new BookWindowScreen(skin,
            menuTextures != null && menuTextures.bookBackground() != null
                ? menuTextures.bookBackground() : panel, null,
            menuTextures == null ? null : menuTextures.divider(),
            // bookwindow.cpp:146, :206, :217 @ f4bec41: item-up on take,
            // page sounds on turns (WindowManager::playSound one-shots).
            soundId -> playUiSound(soundId),
            new BookFormatter(fontMeasurer, fontMeasurer, fontMeasurer), new BookImageProvider(), 240, 320,
            menuTextures != null ? menuTextures.bookButtons() : null);
        book.setListener(new BookWindowScreen.Listener() {
            @Override
            public void onCloseRequest() {
                pendingBookPlaced = null;
                pendingContainerBook = null;
                if ("book".equals(uiStack.currentName())) {
                    uiStack.pop();
                }
            }

            @Override
            public void onTake() {
                if (pendingContainerBook != null) {
                    ItemModel.ItemStack stack = pendingContainerBook;
                    pendingContainerBook = null;
                    takeFromContainer(stack, 1);
                } else if (pendingBookPlaced != null && cellBuilder != null) {
                    ItemTake.Placed placed = pendingBookPlaced;
                    pendingBookPlaced = null;
                    if (cellBuilder.takePlaced(placed)) {
                        ItemUnit unit = cellBuilder.consumeTakenItemUnit();
                        if (unit != null) {
                            // Taking the read book is a theft like any
                            // ground take (ActionTake, bookwindow.cpp:146-149).
                            crimeRecordGroundTake(unit);
                            playerStore.add(unit, unit.getCount(), playerMaxCharge());
                        }
                    }
                }
                if ("book".equals(uiStack.currentName())) {
                    uiStack.pop();
                }
            }
        });
        barter = new BarterScreen(skin, panel,
            menuTextures == null ? null : menuTextures.thinPanel(),
            menuTextures == null ? null : menuTextures.divider(),
            menuTextures == null ? null : menuTextures.titlePlate());
        barter.setListener(new BarterScreen.Listener() {
            @Override
            public void onBuyRow(int index) {
                addToPile(true, index);
            }

            @Override
            public void onSellRow(int index) {
                addToPile(false, index);
            }

            @Override
            public void onPileRow(boolean buying, int index) {
                removeFromPile(buying, index);
            }

            @Override
            public void onOffer() {
                offerBarter();
            }

            @Override
            public void onHaggleOffer(int haggleOffer) {
                offerBarter(haggleOffer, true);
            }

            @Override
            public void onCancel() {
                buyPile.clear();
                sellPile.clear();
                if ("barter".equals(uiStack.currentName())) {
                    uiStack.pop();
                }
            }

            @Override
            public void onPaneClosed() {
                buyPile.clear();
                sellPile.clear();
                barterActorId = null;
                barterNpc = null;
                barterCreature = null;
                barterMerchantStore = null;
                barterStock = null;
            }
        });
        spellBuying = new SpellBuyingScreen(skin, panel, menuTextures == null ? null : menuTextures.divider());
        spellBuying.setListener(new SpellBuyingScreen.Listener() {
            @Override
            public void onCloseRequest() {
                popService("spellbuying");
            }

            @Override
            public void onBuySpell(String spellId, int price) {
                if (spellId != null && spendGold(price)) {
                    knownSpells.addSpell(spellId);
                    creditServiceMerchant(price);
                    spellBuying.setPlayerGold(playerGoldNow());
                }
            }
        });
        travelScreen = new TravelScreen(skin, panel, menuTextures == null ? null : menuTextures.divider());
        travelScreen.setListener(new TravelScreen.Listener() {
            @Override
            public void onTravel(TravelScreen.Destination destination) {
                int index;
                try {
                    index = Integer.parseInt(destination.id());
                } catch (RuntimeException e) {
                    return;
                }
                if (index < 0 || index >= pendingTravel.size()) {
                    return;
                }
                TravelEntry entry = pendingTravel.get(index);
                if (!spendGold(entry.price())) {
                    return;
                }
                // GetPCTraveling flag (travelwindow.cpp:187); interior
                // merchants also play the mysticism cast (:189-191).
                playerTraveling = true;
                travelClearPending = false;
                if (loadedCell != null && loadedCell.interior) {
                    playUiSound("mysticism cast");
                }
                creditServiceMerchant(entry.price());
                if (renderer != null && renderer.cycle != null) {
                    io.github.jvmmw.world.CalendarGlobals.advance(calendar, renderer.cycle, scriptGlobals, destination.hours());
                    renderer.cycle.fastForwardWeather();
                    pendingWeatherMode = 1;
                    // Travel rests loaded actors only in the exterior
                    // (worldimp.cpp:1871-1884 @ f4bec41).
                    if (loadedCell != null && !loadedCell.interior) {
                        restLoadedActors((float) destination.hours(), true);
                        cellBuilder.tickActorEffects((float) destination.hours() * 3600f);
                    }
                }
                EsmNpc.TransportDest dest = entry.dest();
                String key = dest.cellName != null && !dest.cellName.isEmpty()
                    ? dest.cellName : EXT_PREFIX + travelGridName(dest);
                requestLoad(key, false);
                System.arraycopy(new float[]{dest.pos[0], dest.pos[2], -dest.pos[1]},
                    0, doorArrivalPos, 0, 3);
                doorArrivalYaw = (float) Math.atan2(Math.sin(dest.rot[2]), -Math.cos(dest.rot[2]));
                doorArrival = true;
                popService("travel");
            }

            @Override
            public void onCloseRequest() {
                popService("travel");
            }
        });
        spellCreation = new SpellCreationScreen(skin, panel, menuTextures == null ? null : menuTextures.divider());
        spellCreation.setListener(new SpellCreationScreen.Listener() {
            @Override
            public void onCloseRequest() {
                popService("spellcreation");
            }

            @Override
            public void onBuy(String name, java.util.List<EsmEffect> effects, int price) {
                if (loadedCell == null || !spendGold(price)) {
                    return;
                }
                String newId = generatedId("jvmmw_spell");
                EsmSpell spell = GeneratedRecords.insertSpell(loadedCell.spells,
                    generatedSpellIds, newId, name, EsmSpell.TYPE_SPELL,
                    SpellMakingRules.spellCost(effects, loadedCell.magicEffectsByIndex), 0, effects);
                knownSpells.addSpell(spell.id);
                creditServiceMerchant(price);
                popService("spellcreation");
            }
        });
        spellCreation.setEffectPickListener(new SpellCreationScreen.EffectPickListener() {
            @Override
            public void onSkillPick(int effectId) {
                pendingPickEffectId = effectId;
                pendingPickEnchanting = false;
                openNamePicker(ServicePick.EDITOR_SKILL, PlayerStats.SKILL_NAMES);
            }

            @Override
            public void onAttributePick(int effectId) {
                pendingPickEffectId = effectId;
                pendingPickEnchanting = false;
                openNamePicker(ServicePick.EDITOR_ATTRIBUTE, PlayerStats.ATTRIBUTE_NAMES);
            }
        });
        enchanting = new EnchantingScreen(skin, panel, menuTextures == null ? null : menuTextures.divider());
        enchanting.setListener(new EnchantingScreen.Listener() {
            @Override
            public void onCloseRequest() {
                popService("enchanting");
            }

            @Override
            public void onPickItemRequest() {
                openServicePicker(ServicePick.ENCHANT_ITEM,
                    playerItemStacks(null, "player"), ItemSortFilter.FILTER_ONLY_ENCHANTABLE);
            }

            @Override
            public void onPickSoulRequest() {
                openServicePicker(ServicePick.ENCHANT_SOUL,
                    playerItemStacks(obj -> SoulGemUse.isSoulGemId(obj.id), "player"),
                    ItemSortFilter.FILTER_ONLY_CHARGED_SOULSTONES);
            }

            @Override
            public void onBuyCreate(String name, java.util.List<EsmEffect> effects, int castStyle, int price) {
                applyEnchantingCreate(name, effects, castStyle, price);
            }
        });
        enchanting.setEffectPickListener(new EnchantingScreen.EffectPickListener() {
            @Override
            public void onSkillPick(int effectId) {
                pendingPickEffectId = effectId;
                pendingPickEnchanting = true;
                openNamePicker(ServicePick.EDITOR_SKILL, PlayerStats.SKILL_NAMES);
            }

            @Override
            public void onAttributePick(int effectId) {
                pendingPickEffectId = effectId;
                pendingPickEnchanting = true;
                openNamePicker(ServicePick.EDITOR_ATTRIBUTE, PlayerStats.ATTRIBUTE_NAMES);
            }
        });
        training = new TrainingScreen(skin, panel, menuTextures == null ? null : menuTextures.divider());
        training.setListener(new TrainingScreen.Listener() {
            @Override
            public void onCloseRequest() {
                popService("training");
            }

            @Override
            public void onTrainSelected(int skillIndex, int price) {
                if (skillIndex < 0 || skillIndex >= playerStats.skills.length) {
                    return;
                }
                // OpenMW trainingwindow.cpp:186-195 @ f4bec41: a skill
                // cannot train above its governing attribute (modified),
                // then the raise lands before gold moves.
                io.github.jvmmw.esm.EsmSkill skill = loadedCell == null || skillIndex >= loadedCell.skillsByIndex.length ? null
                    : loadedCell.skillsByIndex[skillIndex];
                if (skill != null && skill.attribute >= 0 && skill.attribute < 8
                        && playerStats.skill(skillIndex) >= playerStats.attribute(skill.attribute)) {
                    queueMessage("#{sNotifyMessage17}");
                    return;
                }
                if (skill == null || playerGoldNow() < price
                        || !playerStats.skillLevelUpFromSource(skillIndex, skill,
                        playerIdentity.isMajor(skillIndex), playerIdentity.isMinor(skillIndex), false)
                        || !spendGold(price)) {
                    return;
                }
                creditServiceMerchant(price);
                // Training takes two hours: rest(2, false) then
                // advanceTime(2) (trainingwindow.cpp:223-224 @ f4bec41);
                // the progress animation is applied instantly here.
                restorePlayerRestHour(false);
                restorePlayerRestHour(false);
                restLoadedActors(2f, false);
                if (cellBuilder != null) {
                    cellBuilder.tickPlayerEffects(7200f, playerVitals, playerStats.stats());
                    cellBuilder.tickActorEffects(7200f);
                }
                if (renderer != null && renderer.cycle != null) {
                    io.github.jvmmw.world.CalendarGlobals.advance(calendar, renderer.cycle, scriptGlobals, 2.0);
                    renderer.cycle.fastForwardWeather();
                }
                training.setProgress(1f);
                training.finishTraining();
            }

            @Override
            public void onTrainingFinished() {
            }
        });
        loadOrder = new LoadOrderScreen(skin, panel, menuTextures == null ? null : menuTextures.divider());
        loadOrder.setProvider(new LoadOrderScreen.Provider() {
            @Override
            public java.util.List<PluginLoadOrder.Plugin> plugins() {
                return PluginLoadOrder.mergeSavedOrder(discoverContentPlugins(), savedContentNames());
            }

            @Override
            public java.util.Set<String> enabled() {
                java.util.List<String> saved = savedContentNames();
                return saved.isEmpty() ? null : new java.util.LinkedHashSet<>(saved);
            }
        });
        loadOrder.setListener(new LoadOrderScreen.Listener() {
            @Override
            public void onCloseRequest() {
                popService("loadorder");
            }

            @Override
            public void onOrderChanged(java.util.List<String> names) {
                applyLoadOrderChange(names);
            }
        });
        merchantRepair = new MerchantRepairScreen(skin, panel, menuTextures == null ? null : menuTextures.divider());
        merchantRepair.setListener(new MerchantRepairScreen.Listener() {
            @Override
            public void onCloseRequest() {
                popService("merchantrepair");
            }

            @Override
            public void onRepairItem(String itemId, int price) {
                EsmObject obj = barterObject(itemId);
                if (obj == null || !spendGold(price)) {
                    return;
                }
                ItemUnit unit = findPlayerUnit(itemId);
                if (unit != null && unit.obj != null) {
                    unit.setCharge(CombatRules.maxItemHealth(unit.obj));
                }
                creditServiceMerchant(price);
                merchantRepair.open(merchantRepairRows(), playerGoldNow());
                refreshInventoryWindow();
            }
        });
        companionWindow = new CompanionWindow(skin, panel,
            menuTextures == null ? null : menuTextures.divider(), dragAndDrop);
        companionWindow.setProfitProvider(new CompanionWindow.ProfitProvider() {
            @Override
            public boolean hasProfit() {
                return hasCompanionProfit(talkNpc);
            }

            @Override
            public int profit() {
                return talkNpc == null ? 0
                    : companionProfit.getOrDefault(talkNpc.id.toLowerCase(Locale.ROOT), 0);
            }
        });
        companionWindow.setListener(new CompanionWindow.Listener() {
            @Override
            public void onCloseRequest() {
                popService("companion");
            }

            @Override
            public void onTakeItem(ItemModel.ItemStack stack, int count) {
                companionGiveToPlayer(stack, count);
            }

            @Override
            public void onDragItem(ItemModel.ItemStack stack, int count) {
                companionGiveToPlayer(stack, count);
            }

            @Override
            public void onNegativeProfitWarning() {
                // companionwindow.cpp:193-206 @ f4bec41: interactive warning box; button 0 leaves.
                if (messageDialog == null || uiStack == null) {
                    return;
                }
                messageDialog.showInteractiveMessage(COMPANION_WARNING_MESSAGE,
                    List.of(COMPANION_WARNING_BUTTON_ONE, COMPANION_WARNING_BUTTON_TWO));
                pushService(messageDialog);
                if (stage != null) {
                    messageDialog.onResize(stage.getWidth(), stage.getHeight());
                }
            }
        });
        messageDialog = new MessageDialog(skin, panel, messageQueue);
        messageDialog.setListener(new MessageDialog.Listener() {
            @Override
            public void onButtonPressed(int index) {
                if ("message".equals(uiStack.currentName())) {
                    uiStack.pop();
                }
                if (index == 0) {
                    popService("companion");
                }
            }

            @Override
            public void onStaticCleared() {
            }
        });
        alchemy = new AlchemyScreen(skin, panel, menuTextures == null ? null : menuTextures.divider());
        alchemy.setListener(new AlchemyScreen.Listener() {
            @Override
            public void onCloseRequest() {
                popService("alchemy");
            }

            @Override
            public void onIngredientPickRequest(int slot) {
                pendingAlchemySlot = slot;
                openServicePicker(ServicePick.ALCHEMY_INGREDIENT,
                    playerItemStacks(obj -> "INGR".equals(obj.rec), "player"),
                    ItemSortFilter.FILTER_ONLY_INGREDIENTS);
            }

            @Override
            public void onApparatusPickRequest(int toolType) {
                pendingAlchemyToolType = toolType;
                openServicePicker(ServicePick.ALCHEMY_TOOL,
                    playerItemStacks(obj -> "APPA".equals(obj.rec), "player"),
                    ItemSortFilter.FILTER_ONLY_ALCHEMY_TOOLS);
            }

            @Override
            public void onCreate(String name, java.util.List<EsmEffect> effects, int brewCount, int potionValue) {
                if (loadedCell == null) {
                    return;
                }
                java.util.List<EsmObject> slotObjs = new java.util.ArrayList<>();
                java.util.List<Integer> slotCounts = new java.util.ArrayList<>();
                Map<String, Integer> heldCounts = playerCounts();
                for (String slotId : alchemySlotIds) {
                    if (slotId != null) {
                        slotObjs.add(barterObject(slotId));
                        slotCounts.add(heldCounts.getOrDefault(
                            slotId.toLowerCase(java.util.Locale.ROOT), 0));
                    }
                }
                io.github.jvmmw.actor.AlchemyStationRules.BrewPlan plan =
                    io.github.jvmmw.actor.AlchemyStationRules.planCreate(slotObjs, alchemy.tools(),
                        name, slotCounts, brewCount,
                        playerStats.skill(PlayerStats.SKILL_ALCHEMY),
                        playerStats.attribute(PlayerStats.ATTRIBUTE_INTELLIGENCE),
                        playerStats.attribute(PlayerStats.ATTRIBUTE_LUCK),
                        loadedCell.magicEffectsByIndex);
                // OpenMW alchemy.cpp:543-593 @ f4bec41 (create/createSingle):
                // NO_EFFECTS spends one set, other refusals spend nothing,
                // each attempt spends its set before rolling. The factor
                // reads the live skill, so mid-loop gains feed later rolls.
                int spendSets = plan.ready() == AlchemyRules.Result.NO_EFFECTS ? 1 : plan.attempted();
                if (spendSets > 0) {
                    Map<String, Integer> need = new java.util.LinkedHashMap<>();
                    for (String slotId : alchemySlotIds) {
                        if (slotId != null) {
                            need.merge(slotId.toLowerCase(java.util.Locale.ROOT), spendSets, Integer::sum);
                        }
                    }
                    for (Map.Entry<String, Integer> e : need.entrySet()) {
                        if (!tryRemoveLootUnits(e.getKey(), e.getValue())) {
                            queueMessage("Not enough ingredients");
                            return;
                        }
                    }
                }
                // Successful-ready brew breaks invisibility before rolls
                // (alchemymanagerimp.cpp:548-554 @ f4bec41).
                if (io.github.jvmmw.actor.AlchemyStationRules.brewBreaksInvisibility(plan)) {
                    io.github.jvmmw.actor.AlchemyStationRules.removeBrewPurgedEffects(
                        cellBuilder.playerEffectsLive());
                }
                int successes = 0;
                for (int i = 0; i < plan.attempted(); i++) {
                    float factor = AlchemyRules.alchemyFactor(
                        playerStats.skill(PlayerStats.SKILL_ALCHEMY),
                        playerStats.attribute(PlayerStats.ATTRIBUTE_INTELLIGENCE),
                        playerStats.attribute(PlayerStats.ATTRIBUTE_LUCK));
                    io.github.jvmmw.actor.AlchemyStationRules.Attempt outcome =
                        io.github.jvmmw.actor.AlchemyStationRules.attempt(
                            plan, factor, combatRng.nextInt(100));
                    if (outcome.createPotion()) {
                        successes++;
                    }
                    if (outcome.gainSkill()) {
                        playerSkillUsed(PlayerStats.SKILL_ALCHEMY,
                            SkillRules.USE_ALCHEMY_CREATE_POTION, 1f);
                    }
                }
                if (successes > 0) {
                    io.github.jvmmw.actor.AlchemyStationRules.PotionInputs inputs =
                        io.github.jvmmw.actor.AlchemyStationRules.potionInputs(
                            plan, name, slotObjs, combatRng.nextInt(6));
                    EsmObject potion = GeneratedRecords.findOrInsertPotion(loadedCell.objects,
                        generatedObjectIds, generatedId("jvmmw_potion"), inputs.name(), "",
                        inputs.weight(), inputs.value(), inputs.flags(), inputs.effects());
                    if (potion.model == null || potion.model.isEmpty()) {
                        potion.model = inputs.model();
                        potion.icon = inputs.icon();
                    }
                    addLootUnits(potion.id, successes);
                    // OpenMW alchemywindow.cpp:144-151 @ f4bec41.
                    playUiSound("potion success");
                    String successText = gmstString("sPotionSuccess", "You created a potion");
                    queueMessage(successes == 1 ? successText : successText + " " + name + " (" + successes + ")");
                } else {
                    // OpenMW alchemywindow.cpp:152-156 @ f4bec41.
                    queueMessage(gmstString("sNotifyMessage8", "Your potion failed."));
                    playUiSound("potion fail");
                }
                alchemy.afterBrew(spendSets);
                refreshInventoryWindow();
            }
        });
        repair = new RepairScreen(skin, panel, menuTextures == null ? null : menuTextures.divider());
        repair.setCasterStats(new RepairScreen.CasterStats() {
            @Override
            public float strength() {
                return playerStats.attribute(CombatRules.ATTRIBUTE_STRENGTH);
            }

            @Override
            public float luck() {
                return playerStats.attribute(CombatRules.ATTRIBUTE_LUCK);
            }

            @Override
            public float armorerSkill() {
                return playerStats.skill(PlayerStats.SKILL_ARMORER);
            }

            @Override
            public float fatigueTerm() {
                return barterPlayerFatigueTerm();
            }

            @Override
            public int nextRoll0to99() {
                return combatRng.nextInt(100);
            }
        });
        repair.setListener(new RepairScreen.Listener() {
            @Override
            public void onCloseRequest() {
                popService("repair");
            }

            @Override
            public void onPickToolRequest() {
                openServicePicker(ServicePick.REPAIR_TOOL,
                    playerItemStacks(obj -> "REPA".equals(obj.rec)
                        && io.github.jvmmw.actor.ToolConditionRules.hasUsable(playerStore, obj), "player"),
                    ItemSortFilter.FILTER_ONLY_REPAIR_TOOLS);
            }

            @Override
            public void onRepairAttempt(String itemId, RepairRules.RepairAttempt attempt, int toolUsesAfter) {
                if (attempt != null) {
                    ItemUnit unit = findPlayerUnit(itemId);
                    if (unit != null) {
                        unit.setCharge(attempt.newHealth());
                    }
                    // repair.cpp:72-82 @ f4bec41: Armorer credit, sound,
                    // and the sRepairSuccess/sRepairFailed message. Texts
                    // are the vanilla GMST values (Morrowind.esm probed).
                    if (attempt.success()) {
                        playerSkillUsed(PlayerStats.SKILL_ARMORER, SkillRules.USE_ARMORER_REPAIR, 1f);
                        playUiSound("Repair");
                        queueMessage("Your repair succeeded!");
                    } else {
                        playUiSound("Repair Fail");
                        queueMessage("Your repair failed!");
                    }
                }
                if (pendingRepairToolId != null) {
                    // Spend on the first usable hammer (the unit whose
                    // uses the screen showed); broken units spend nothing.
                    ItemUnit toolUnit = io.github.jvmmw.actor.ToolConditionRules.firstUsableUnit(
                        playerStore, pendingRepairToolId);
                    if (toolUnit != null) {
                        toolUnit.setCharge(toolUsesAfter);
                    }
                    // repair.cpp:84-112 @ f4bec41: spent tool is removed
                    // with the sNotifyMessage51 notice, then the next
                    // same-id tool is readied with the Item Repair Up sound.
                    if (toolUsesAfter == 0 && toolUnit != null) {
                        String toolName = barterItemName(pendingRepairToolId);
                        playerStore.remove(toolUnit, 1);
                        queueMessage(gmstString("sNotifyMessage51", "The %s has been used up.")
                            .replace("%s", toolName));
                        ItemUnit next = io.github.jvmmw.actor.ToolConditionRules.firstUsableUnit(
                            playerStore, pendingRepairToolId);
                        EsmObject toolObj = loadedCell == null ? null
                            : loadedCell.objects.get(pendingRepairToolId.toLowerCase(java.util.Locale.ROOT));
                        if (next != null && toolObj != null && repair != null) {
                            repair.setTool(toolName,
                                io.github.jvmmw.actor.ToolConditionRules.uses(next),
                                toolObj.toolQuality);
                            playUiSound("Item Repair Up");
                        }
                    }
                }
                refreshInventoryWindow();
            }
        });
        recharge = new RechargeScreen(skin, panel, menuTextures == null ? null : menuTextures.divider());
        recharge.setCasterStats(new RechargeScreen.CasterStats() {
            @Override
            public float enchantSkill() {
                return playerStats.skill(PlayerStats.SKILL_ENCHANT);
            }

            @Override
            public float intelligence() {
                return playerStats.attribute(PlayerStats.ATTRIBUTE_INTELLIGENCE);
            }

            @Override
            public float luck() {
                return playerStats.attribute(CombatRules.ATTRIBUTE_LUCK);
            }

            @Override
            public float fatigueTerm() {
                return barterPlayerFatigueTerm();
            }

            @Override
            public int nextRoll0to99() {
                return combatRng.nextInt(100);
            }
        });
        recharge.setListener(new RechargeScreen.Listener() {
            @Override
            public void onCloseRequest() {
                popService("recharge");
            }

            @Override
            public void onPickGemRequest() {
                openServicePicker(ServicePick.RECHARGE_GEM,
                    playerItemStacks(obj -> SoulGemUse.isSoulGemId(obj.id), "player"),
                    ItemSortFilter.FILTER_ONLY_CHARGED_SOULSTONES);
            }

            @Override
            public void onRechargeAttempt(String itemId, RechargeRules.RechargeAttempt attempt) {
                if (attempt == null) {
                    return;
                }
                ItemUnit unit = findPlayerUnit(itemId);
                if (unit != null) {
                    unit.setEnchantmentCharge(attempt.newCharge());
                }
                // OpenMW recharge.cpp:78-105 @ f4bec41: Enchant Success/Fail
                // sound by roll, Enchant_Recharge trains either way, and
                // the gem is spent either way (Azura's Star re-added after
                // the used-up notice when its count empties).
                playUiSound(attempt.success() ? "Enchant Success" : "Enchant Fail");
                playerSkillUsed(PlayerStats.SKILL_ENCHANT, SkillRules.USE_ENCHANT_RECHARGE, 1f);
                if (pendingRechargeGemId != null) {
                    String gemId = pendingRechargeGemId;
                    boolean azura = SoulGemUse.isAzuraStarId(gemId);
                    tryRemoveLootUnits(gemId, 1);
                    int remaining = playerCounts().getOrDefault(
                        gemId.toLowerCase(java.util.Locale.ROOT), 0);
                    if (remaining == 0) {
                        queueMessage(gmstString("sNotifyMessage51", "The %s has been used up.")
                            .replace("%s", barterItemName(gemId)));
                    }
                    if (azura) {
                        addLootUnits(gemId, 1);
                    }
                    pendingRechargeGemId = null;
                }
                refreshInventoryWindow();
                if (attempt.success()) {
                    recharge.open(rechargeRows());
                }
            }
        });
        soulGemDialog = new SoulGemScreen(skin, panel, menuTextures == null ? null : menuTextures.divider());
        soulGemDialog.setListener(new SoulGemScreen.Listener() {
            @Override
            public void onRechargeChosen() {
                popService("soulgem");
                openRecharge();
                if (pendingSoulGemId != null && recharge != null) {
                    pendingRechargeGemId = pendingSoulGemId;
                    recharge.setGem(barterItemName(pendingSoulGemId),
                        soulValueOfGem(pendingSoulGemId),
                        playerCounts().getOrDefault(
                            pendingSoulGemId.toLowerCase(java.util.Locale.ROOT), 1));
                }
            }

            @Override
            public void onEnchantChosen() {
                popService("soulgem");
                openEnchantingSelf(pendingSoulGemId);
            }

            @Override
            public void onCloseRequest() {
                popService("soulgem");
            }
        });
        itemPicker = new ItemSelectionDialog(skin, panel,
            menuTextures == null ? null : menuTextures.divider(), "Select an item");
        itemPicker.setListener(new ItemSelectionDialog.Listener() {
            @Override
            public void onItemSelected(ItemModel.ItemStack stack) {
                popService("itemselection");
                if (stack != null) {
                    handleServicePick(stack.recordId);
                }
                pendingPick = ServicePick.NONE;
            }

            @Override
            public void onDialogCanceled() {
                pendingPick = ServicePick.NONE;
            }
        });
        namePicker = new ItemSelectionDialog(skin, panel,
            menuTextures == null ? null : menuTextures.divider(), "Choose");
        namePicker.setListener(new ItemSelectionDialog.Listener() {
            @Override
            public void onItemSelected(ItemModel.ItemStack stack) {
                popService("itemselection");
                if (stack != null) {
                    handleNamePick(stack.recordId);
                }
                pendingPick = ServicePick.NONE;
            }

            @Override
            public void onDialogCanceled() {
                pendingPick = ServicePick.NONE;
            }
        });
        spellList = new SpellListScreen(skin, panel,
            menuTextures == null ? null : menuTextures.divider(),
            menuTextures == null ? null : menuTextures.titlePlate(),
            menuTextures == null ? null : menuTextures.pinUp(),
            menuTextures == null ? null : menuTextures.pinDown());
        spellListProvider = new SpellListScreen.SpellListProvider() {
            @Override
            public java.util.List<io.github.jvmmw.actor.SpellListModel.SpellInput> spells() {
                java.util.List<io.github.jvmmw.actor.SpellListModel.SpellInput> out =
                    new java.util.ArrayList<>();
                if (loadedCell == null) {
                    return out;
                }
                for (EsmSpell spell : knownSpellRecords()) {
                    int chance = (int) MagicRules.castChance(spell, loadedCell.magicEffectsByIndex,
                        MagicRules.schoolSkills(playerStats.skills),
                        playerStats.attribute(CombatRules.ATTRIBUTE_WILLPOWER),
                        playerStats.attribute(CombatRules.ATTRIBUTE_LUCK),
                        barterPlayerFatigueTerm(), 0f, 0f, playerVitals.magicka);
                    out.add(new io.github.jvmmw.actor.SpellListModel.SpellInput(spell, chance));
                }
                return out;
            }

            @Override
            public java.util.List<io.github.jvmmw.actor.SpellListModel.ItemInput> items() {
                java.util.List<io.github.jvmmw.actor.SpellListModel.ItemInput> out =
                    new java.util.ArrayList<>();
                if (loadedCell == null) {
                    return out;
                }
                java.util.Set<String> seen = new java.util.HashSet<>();
                for (ItemUnit unit : playerStore.liveEntries()) {
                    if (!seen.add(unit.recordId)) {
                        continue;
                    }
                    EsmObject obj = unit.obj != null ? unit.obj : barterObject(unit.recordId);
                    if (obj == null || obj.enchantId == null || obj.enchantId.isEmpty()) {
                        continue;
                    }
                    EsmEnchantment ench =
                        loadedCell.enchants.get(obj.enchantId.toLowerCase(java.util.Locale.ROOT));
                    int slot = EquipRules.slotFor(unit);
                    out.add(new io.github.jvmmw.actor.SpellListModel.ItemInput(unit.recordId,
                        barterItemName(unit.recordId), playerStore.count(unit.recordId),
                        ench == null ? 0 : ench.type,
                        ench == null ? 0 : io.github.jvmmw.actor.CastOnUseItem.displayCost(ench,
                            loadedCell.magicEffectsByIndex,
                            playerStats.skill(PlayerStats.SKILL_ENCHANT)),
                        unit.getEnchantmentCharge(),
                        ench == null ? 0 : ench.charge,
                        EquipRules.isUnitWorn(wornUnits, unit),
                        slot >= 0,
                        slot >= 0 && wornUnits.get(slot) == null,
                        ench == null ? obj.effects : ench.effects));
                }
                return out;
            }

            @Override
            public EsmMagicEffect[] byIndex() {
                return loadedCell == null ? new EsmMagicEffect[0] : loadedCell.magicEffectsByIndex;
            }

            @Override
            public String[] skillNames() {
                return PlayerStats.SKILL_NAMES;
            }

            @Override
            public String[] attributeNames() {
                return PlayerStats.ATTRIBUTE_NAMES;
            }

            @Override
            public String selectedSpellId() {
                return knownSpells.getSelectedSpell();
            }

            @Override
            public String selectedItemId() {
                return io.github.jvmmw.actor.PlayerSpellSelection.selectedItemId(playerStore);
            }

            @Override
            public java.util.List<io.github.jvmmw.actor.EffectInstance> activeEffects() {
                // Active-effect strip source is deferred (ledger).
                return java.util.List.of();
            }

            @Override
            public String sourceDisplayName(String sourceId) {
                if (loadedCell != null && sourceId != null) {
                    EsmSpell spell = loadedCell.spells.get(sourceId.toLowerCase(java.util.Locale.ROOT));
                    if (spell != null && spell.name != null && !spell.name.isEmpty()) {
                        return spell.name;
                    }
                }
                return sourceId == null ? "" : sourceId;
            }

            @Override
            public boolean showEffectDuration() {
                return true;
            }
        };
        spellList.setProvider(spellListProvider);
        spellList.setItemDragActiveSupplier(dragAndDrop::isOnDragAndDrop);
        spellList.setListener(new SpellListScreen.Listener() {
            @Override
            public void onSpellSelected(String spellId) {
                io.github.jvmmw.actor.PlayerSpellSelection.selectSpell(knownSpells, playerStore, spellId);
            }

            @Override
            public void onEnchantedItemSelected(String itemId) {
                EsmObject obj = barterObject(itemId);
                if (obj != null && EquipRules.slotFor(obj) >= 0) {
                    equipFromInventory(itemId);
                }
                // spellwindow.cpp:120-151 @ f4bec41: arm after equipping;
                // an unresolved unit leaves the selection untouched.
                ItemUnit armed = io.github.jvmmw.actor.PlayerSpellSelection.resolveUnit(
                    playerStore, wornUnits.values(), itemId);
                if (armed != null) {
                    io.github.jvmmw.actor.PlayerSpellSelection.selectItem(
                        knownSpells, playerStore, armed);
                }
            }

            @Override
            public void onSpellDeleteRequested(String spellId) {
                knownSpells.remove(spellId);
                spellList.rebuild();
            }

            @Override
            public void onCloseRequest() {
                popService("spelllist");
            }
        });
        quickKeysScreen = new io.github.jvmmw.ui.QuickKeysScreen(skin, panel,
            menuTextures == null ? null : menuTextures.divider());
        quickKeysScreen.setListener(new io.github.jvmmw.ui.QuickKeysScreen.Listener() {
            @Override
            public void onAssignItemRequest(int slot) {
                pendingQuickKeySlot = slot;
                openServicePicker(ServicePick.QUICKKEY_ITEM, playerItemStacks(null, "player"), 0);
            }

            @Override
            public void onAssignMagicRequest(int slot) {
                pendingQuickKeySlot = slot;
                java.util.List<io.github.jvmmw.ui.MagicSelectionScreen.SpellOption> options =
                    new java.util.ArrayList<>();
                for (EsmSpell spell : knownSpellRecords()) {
                    options.add(new io.github.jvmmw.ui.MagicSelectionScreen.SpellOption(spell.id,
                        spell.name == null || spell.name.isEmpty() ? spell.id : spell.name));
                }
                java.util.List<io.github.jvmmw.ui.MagicSelectionScreen.ItemOption> itemOptions =
                    new java.util.ArrayList<>();
                java.util.Set<String> seenItems = new java.util.HashSet<>();
                if (loadedCell != null && loadedCell.enchants != null) {
                    for (ItemUnit unit : playerStore.liveEntries()) {
                        if (unit == null || unit.obj == null || unit.obj.enchantId == null
                                || unit.obj.enchantId.isEmpty() || unit.recordId == null) {
                            continue;
                        }
                        // SpellModel criteria (spellmodel.cpp:111-141 @ f4bec41):
                        // enchantment exists and is cast-on-use or cast-once.
                        EsmEnchantment enchant = loadedCell.enchants.get(
                            unit.obj.enchantId.toLowerCase(java.util.Locale.ROOT));
                        if (enchant == null || (enchant.type != EsmEnchantment.WHEN_USED
                                && enchant.type != EsmEnchantment.CAST_ONCE)) {
                            continue;
                        }
                        if (seenItems.add(unit.recordId.toLowerCase(java.util.Locale.ROOT))) {
                            itemOptions.add(new io.github.jvmmw.ui.MagicSelectionScreen.ItemOption(
                                unit.recordId, barterItemName(unit.recordId)));
                        }
                    }
                }
                magicSelection.show(options, itemOptions);
                pushService(magicSelection);
            }

            @Override
            public void onUnassign(int slot) {
            }

            @Override
            public void onCloseRequest() {
                popService("quickkeys");
            }
        });
        magicSelection = new io.github.jvmmw.ui.MagicSelectionScreen(skin, panel,
            menuTextures == null ? null : menuTextures.divider());
        magicSelection.setListener(new io.github.jvmmw.ui.MagicSelectionScreen.Listener() {
            @Override
            public void onItemPicked(io.github.jvmmw.ui.MagicSelectionScreen.ItemOption item) {
                if (pendingQuickKeySlot >= 0 && pendingQuickKeySlot < QuickKeys.SLOT_COUNT) {
                    quickKeys.assignMagicItem(pendingQuickKeySlot, item.id(), item.name());
                }
                popService("magic-selection");
                if (quickKeysScreen != null) {
                    quickKeysScreen.show(quickKeys);
                }
            }

            @Override
            public void onPicked(io.github.jvmmw.ui.MagicSelectionScreen.SpellOption spell) {
                if (pendingQuickKeySlot >= 0 && pendingQuickKeySlot < QuickKeys.SLOT_COUNT) {
                    quickKeys.assignMagic(pendingQuickKeySlot, spell.id(), spell.name());
                }
                popService("magic-selection");
                if (quickKeysScreen != null) {
                    quickKeysScreen.show(quickKeys);
                }
            }

            @Override
            public void onCancel() {
                popService("magic-selection");
            }
        });
        mapScreen = new MapScreen(skin, menuTextures);
        mapScreen.setItemDragActiveSupplier(dragAndDrop::isOnDragAndDrop);
        debugToggles = new DebugTogglesScreen(skin, panel,
            menuTextures == null ? null : menuTextures.divider());
        debugToggles.setCloseAction(() -> {
            if (uiStack != null) {
                uiStack.pop();
            }
        });
        debugWindowScreen = new DebugWindowScreen(skin, panel,
            menuTextures == null ? null : menuTextures.divider());
        debugWindowScreen.setLogProvider(() -> logBuffer.lines());
        debugWindowScreen.setProfilerProvider(() -> profiler.profilerRows());
        debugWindowScreen.setLuaProvider(() -> {
            io.github.jvmmw.debug.LuaProbe.Snapshot snapshot = io.github.jvmmw.debug.LuaProbe.snapshot();
            if (snapshot == null) {
                return java.util.List.of("Lua not bound");
            }
            java.util.List<String> rows = new java.util.ArrayList<>();
            rows.add("global=" + snapshot.globalScripts() + " locals=" + snapshot.localScripts()
                + " objects=" + snapshot.localObjects() + " errors=" + snapshot.errorCount());
            rows.add("unique=" + snapshot.uniqueScripts() + " instances=" + snapshot.instances()
                + " cacheHits=" + snapshot.cacheHits() + " misses=" + snapshot.cacheMisses());
            io.github.jvmmw.lua.LuaStageStats.Snapshot stages = snapshot.stages();
            if (stages != null) {
                rows.add("config " + stages.configMs() + "ms " + stages.configByFlag());
                for (java.util.Map.Entry<String, io.github.jvmmw.lua.LuaStageStats.StageSnapshot> stage
                        : stages.stages().entrySet()) {
                    rows.add(stage.getKey() + ": " + stage.getValue().instances()
                        + " inst / " + stage.getValue().uniquePaths() + " paths");
                }
                rows.add("localByType " + stages.localByType());
                rows.add("require " + stages.requireReads() + " reads / "
                    + stages.requireUniquePaths() + " paths");
                rows.add("active=" + stages.activeLocalObjects()
                    + " inactive=" + stages.inactiveLocalObjects());
            }
            rows.addAll(snapshot.slowestStartup());
            return rows;
        });
        debugWindowScreen.setCloseAction(() -> {
            if (uiStack != null) {
                uiStack.pop();
            }
        });
        debugToggles.setToggles(java.util.List.of(
            new DebugTogglesScreen.Toggle("Perf HUD", () -> perfHudOn, this::togglePerfHud),
            new DebugTogglesScreen.Toggle("Pathgrid", () -> PathgridDebug.visible, this::togglePathgridDebug),
            new DebugTogglesScreen.Toggle("Recast carpet", () -> NavmeshDebug.visible, this::toggleNavmeshDebug),
            new DebugTogglesScreen.Toggle("Bullet colliders", () -> BulletColliderDebug.visible, this::toggleCollidersDebug),
            new DebugTogglesScreen.Toggle("Actor paths",
                () -> io.github.jvmmw.render.ActorsPathsGlDebug.visible, this::toggleActorPathsDebug),
            new DebugTogglesScreen.Toggle("Recast mesh",
                () -> io.github.jvmmw.render.RecastMeshGlDebug.visible, this::toggleRecastMeshDebug),
            new DebugTogglesScreen.Toggle("Debug window",
                () -> debugWindowScreen != null && uiStack != null
                    && uiStack.topScreen() == debugWindowScreen, this::toggleDebugWindowScreen)));
        // Note editor over the map (EditNoteDialog, mapwindow.cpp:859-940
        // @ f4bec41): OK updates an edited marker or adds a new one,
        // Delete asks first (sDeleteNote), Cancel closes.
        editNoteScreen = new io.github.jvmmw.ui.EditNoteScreen(skin, panel,
            menuTextures == null ? null : menuTextures.divider());
        noteDeleteConfirm = new io.github.sosgames.engine.ui.ConfirmationScreen(skin, panel,
            menuTextures == null ? null : menuTextures.divider());
        ((Group) editNoteScreen.root()).addActor(noteDeleteConfirm.root());
        noteDeleteConfirm.placeWindow(0f, 0f);
        noteDeleteConfirm.setListener(new io.github.sosgames.engine.ui.ConfirmationScreen.Listener() {
            @Override
            public void onOk() {
                if (editingMarker != null) {
                    customMarkers.deleteMarker(editingMarker);
                }
                closeNoteEditor();
                feedMapData();
            }

            @Override
            public void onCancel() {
                // Confirmation closes itself; the editor stays open.
            }
        });
        editNoteScreen.setListener(new io.github.jvmmw.ui.EditNoteScreen.Listener() {
            @Override
            public void onOk(CustomMarkers.Marker marker, String note) {
                // onNoteEditOk (mapwindow.cpp:872-883 @ f4bec41): the
                // delete button's visibility decides update vs add.
                if (editNoteScreen.isDeleteShown() && editingMarker != null) {
                    customMarkers.updateMarker(editingMarker, note);
                } else if (marker != null) {
                    customMarkers.addMarker(new CustomMarkers.Marker(
                        marker.worldX(), marker.worldY(), marker.cellId(), note));
                }
                closeNoteEditor();
                feedMapData();
            }

            @Override
            public void onDelete(CustomMarkers.Marker marker) {
                noteDeleteConfirm.askForConfirmation("Delete this note?");
            }

            @Override
            public void onCancel() {
                closeNoteEditor();
            }
        });
        mapScreen.setListener(new MapScreen.Listener() {
            @Override
            public void onEditMarker(CustomMarkers.Marker marker) {
                editingMarker = marker;
                pendingNewMarker = null;
                editNoteScreen.show(marker, true);
                uiStack.push(editNoteScreen);
                if (stage != null) {
                    editNoteScreen.onResize(stage.getWidth(), stage.getHeight());
                    noteDeleteConfirm.onResize(stage.getWidth(), stage.getHeight());
                }
            }

            @Override
            public void onMapDoubleClicked(float localX, float localY) {
                // onMapDoubleClicked (mapwindow.cpp:909-940 @ f4bec41):
                // canvas point -> cell + normalized coords -> world.
                io.github.jvmmw.ui.LocalMapView view = mapScreen.localView();
                int[] offset = view.viewOffset();
                float canvasX = localX - offset[0];
                float canvasY = localY - offset[1];
                int cellPixels = view.widgetPixels();
                int[] grid = view.grid();
                if (cellPixels <= 0 || loadedCell == null) {
                    return;
                }
                int widgetX = (int) (canvasX / cellPixels);
                int widgetY = (int) (canvasY / cellPixels);
                float nX = canvasX / cellPixels - widgetX;
                float nY = canvasY / cellPixels - widgetY;
                int cellX = widgetX + grid[0];
                int cellY = grid[3] - widgetY;
                float worldX;
                float worldY;
                String cellId;
                if (loadedCell.interior) {
                    if (!mapFog.hasInteriorLayout()) {
                        return;
                    }
                    float[] world = mapFog.interiorMapToWorldPosition(nX, nY, cellX, cellY);
                    worldX = world[0];
                    worldY = world[1];
                    cellId = loadedCell.name;
                } else {
                    worldX = (cellX + nX) * MapMath.CELL_SIZE_IN_UNITS;
                    worldY = (cellY + (1f - nY)) * MapMath.CELL_SIZE_IN_UNITS;
                    cellId = "#" + cellX + ":" + cellY;
                }
                editingMarker = null;
                pendingNewMarker = new CustomMarkers.Marker(worldX, worldY, cellId, "");
                editNoteScreen.show(pendingNewMarker, false);
                uiStack.push(editNoteScreen);
                if (stage != null) {
                    editNoteScreen.onResize(stage.getWidth(), stage.getHeight());
                    noteDeleteConfirm.onResize(stage.getWidth(), stage.getHeight());
                }
            }

            @Override
            public void onCloseRequest() {
                popService("map");
            }
        });
        io.github.jvmmw.debug.MapProbe.bind(() -> {
            io.github.jvmmw.esm.MapFog.Snapshot fogSnapshot = mapFog.snapshot();
            int segments = 0;
            for (io.github.jvmmw.esm.MapFog.InteriorState state : fogSnapshot.interiorFogs()) {
                segments += state.segments().size();
            }
            return new io.github.jvmmw.debug.MapProbe.Snapshot(
                fogSnapshot.explored().size(), mapFog.visitedLocations().size(),
                fogSnapshot.exteriorFog().size(), fogSnapshot.interiorFogs().size(), segments,
                customMarkers.markers().size(), globalBounds != null, globalOverlayVersion);
        });
        io.github.jvmmw.debug.CraftingProbe.bind(() -> {
            float fatigueTerm = barterPlayerFatigueTerm();
            int alchemy = playerStats.skill(PlayerStats.SKILL_ALCHEMY);
            int intelligence = playerStats.attribute(PlayerStats.ATTRIBUTE_INTELLIGENCE);
            int luck = playerStats.attribute(PlayerStats.ATTRIBUTE_LUCK);
            int strength = playerStats.attribute(CombatRules.ATTRIBUTE_STRENGTH);
            return new io.github.jvmmw.debug.CraftingProbe.Snapshot(
                alchemy,
                playerStats.skill(PlayerStats.SKILL_ENCHANT),
                playerStats.skill(PlayerStats.SKILL_ARMORER),
                playerStats.skill(PlayerStats.SKILL_ACROBATICS),
                playerStats.stats().skills[PlayerStats.SKILL_ALCHEMY].getProgress(),
                playerStats.stats().skills[PlayerStats.SKILL_ENCHANT].getProgress(),
                playerStats.stats().skills[PlayerStats.SKILL_ARMORER].getProgress(),
                playerStats.stats().skills[PlayerStats.SKILL_ACROBATICS].getProgress(),
                strength, intelligence, luck, fatigueTerm,
                AlchemyRules.alchemyFactor(alchemy, intelligence, luck),
                RepairRules.repairChanceX(strength, luck,
                    playerStats.skill(PlayerStats.SKILL_ARMORER), fatigueTerm));
        });
        io.github.jvmmw.debug.DialogueProbe.bind(() -> {
            java.util.List<String> topics = new java.util.ArrayList<>(knownTopicsSnapshot());
            java.util.Collections.sort(topics);
            if (topics.size() > 12) {
                topics = topics.subList(0, 12);
            }
            return new io.github.jvmmw.debug.DialogueProbe.Snapshot(
                knownTopicIds.size(),
                java.util.List.copyOf(topics),
                currentWeatherCode(),
                playerIdentity.raceId == null ? "" : playerIdentity.raceId,
                playerIdentity.female,
                new java.util.LinkedHashMap<>(playerStats.factionRanks()));
        });
        io.github.jvmmw.debug.TravelProbe.bind(() -> {
            java.util.List<String> rows = new java.util.ArrayList<>();
            for (TravelEntry entry : travelEntries()) {
                rows.add(entry.label() + "|" + entry.price() + "|" + entry.hours());
            }
            return new io.github.jvmmw.debug.TravelProbe.Snapshot(
                loadedCell != null && loadedCell.interior, playerGoldNow(), java.util.List.copyOf(rows));
        });
        // CrimeProbe binds per frame with the other snapshot probes;
        // the existing `crime` console command reads it.
        // Chargen boot gate shells (J-2): menu, load/options shells,
        // loading overlay, and the controller over the eight chargen
        // screens. Stores stay empty until the first load pumps (J-5).
        mainMenuScreen = new MainMenuScreen(skin, panel, menuTextures == null ? null : menuTextures.divider());
        try {
            mainMenuScreen.setBackgroundVideo(TestData.readBytes("Video/mw_menu.bik"));
        } catch (Exception ignored) {
            // No menu background video in this install; plain menu stands.
        }
        videoScreen = new VideoScreen();
        videoScreen.setListener(() -> popService("video"));
        creditsScreen = new CreditsScreen(skin, panel, menuTextures == null ? null : menuTextures.divider());
        creditsScreen.setListener(new CreditsScreen.Listener() {
            @Override
            public void onCloseRequest() {
                popService("credits");
            }
        });
        deathScreen = new DeathScreen(skin, panel, menuTextures == null ? null : menuTextures.divider());
        deathScreen.setListener(new DeathScreen.Listener() {
            @Override
            public void onLoad() {
                openSaveScreen();
            }

            @Override
            public void onMainMenu() {
                if (uiStack != null && "deathscreen".equals(uiStack.currentName())) {
                    uiStack.forcePop();
                }
                playerDeadShown = false;
                chargenActive = true;
                if (mainMenuScreen != null) {
                    mainMenuScreen.setInGame(false);
                    mainMenuScreen.setLoadAvailable(hasAnySave());
                    pushChargenScreen(mainMenuScreen);
                }
            }
        });
        mainMenuScreen.setLoadAvailable(hasAnySave());
        mainMenuScreen.setDataFilesAction(() -> {
            if (loadOrder != null) {
                loadOrder.open();
                pushService(loadOrder);
            }
        });
        saveGameScreen = new SaveGameScreen(skin, panel, menuTextures == null ? null : menuTextures.divider());
        saveGameScreen.setProvider(new SaveGameScreen.Provider() {
            @Override
            public java.util.List<SaveGameScreen.Slot> slots() {
                java.util.List<SaveGameScreen.Slot> out = new java.util.ArrayList<>();
                if (saveStore == null) {
                    return out;
                }
                for (SaveStore.Character character : saveStore.characters()) {
                    for (SaveStore.Slot slot : character.slotsNewestFirst()) {
                        out.add(saveScreenSlot(character.directoryName(), slot));
                    }
                }
                return out;
            }

            @Override
            public void save(String slotId, String saveName) {
                if (saveStore == null || chargenActive) {
                    return;
                }
                String description = saveName == null || saveName.isBlank()
                    ? "Save" : saveName.trim();
                try {
                    SaveSnapshot snapshot = collectSnapshot(description);
                    SaveStore.Slot existing = slotId == null ? null : findSaveSlot(slotId);
                    if (existing != null) {
                        saveStore.updateSlot(existing, snapshot);
                    } else {
                        saveStore.save(snapshot);
                    }
                } catch (Exception e) {
                    Gdx.app.log("JVM-MW", "save failed: " + e.getMessage());
                }
            }

            @Override
            public void delete(String slotId) {
                if (saveStore == null || slotId == null) {
                    return;
                }
                SaveStore.Slot slot = findSaveSlot(slotId);
                if (slot == null) {
                    return;
                }
                try {
                    saveStore.deleteSlot(slot);
                } catch (Exception e) {
                    Gdx.app.log("JVM-MW", "delete save failed: " + e.getMessage());
                }
            }
        });
        saveGameScreen.setListener(new SaveGameScreen.Listener() {
            @Override
            public void onLoad(SaveGameScreen.Slot slot) {
                // Defer: parsed and applied at the next frame top (slice 1).
                pendingLoadSlotId = slot == null ? null : slot.id();
                popService("savegame");
                // Loading out of the death screen: the dead game ends here.
                if (uiStack != null && "deathscreen".equals(uiStack.currentName())) {
                    uiStack.forcePop();
                    playerDeadShown = false;
                }
            }

            @Override
            public void onCloseRequest() {
                popService("savegame");
            }
        });
        settingsScreen = new SettingsScreen(skin, panel, menuTextures == null ? null : menuTextures.divider());
        settingsScreen.setProvider(settingsProvider);
        settingsScreen.setListener(new SettingsScreen.Listener() {
            @Override
            public void onOk() {
                saveSettingsUser();
                popService("settings");
            }

            @Override
            public void onCancel() {
                // Screen already restored staged values; persist that state.
                saveSettingsUser();
                popService("settings");
            }
        });
        // Tracked-window rects load once from [Windows] (settings-default.cfg @ f4bec41).
        loot.setSettingsStore(settingsStore);
        loot.setItemDragActiveSupplier(dragAndDrop::isOnDragAndDrop);
        character.setSettingsStore(settingsStore);
        inventory.setSettingsStore(settingsStore);
        inventory.setItemTagResolver(key -> gmstString(key, key));
        loot.setItemTagResolver(key -> gmstString(key, key));
        dialogue.setSettingsStore(settingsStore);
        dialogue.setItemDragActiveSupplier(dragAndDrop::isOnDragAndDrop);
        barter.setSettingsStore(settingsStore);
        spellList.setSettingsStore(settingsStore);
        mapScreen.setSettingsStore(settingsStore);
        companionWindow.setSettingsStore(settingsStore);
        companionWindow.setItemDragActiveSupplier(dragAndDrop::isOnDragAndDrop);
        mapSettings = io.github.jvmmw.settings.MapSettings.read(settingsStore);
        mapScreen.setMapSettings(mapSettings);
        mapScreen.setMapFog(mapFog);
        mapScreen.setPinToggleCallback(() -> {
            saveSettingsUser();
            if (!mapScreen.isPinned()) {
                uiStack.removePinned("map");
            }
        });
        character.setPinToggleCallback(() -> {
            saveSettingsUser();
            if (!character.isPinned()) {
                uiStack.removePinned("character");
            }
        });
        spellList.setPinToggleCallback(() -> {
            saveSettingsUser();
            if (!spellList.isPinned()) {
                uiStack.removePinned("spelllist");
            }
        });
        inventory.setPinToggleCallback(() -> {
            saveSettingsUser();
            if (!inventory.isPinned()) {
                uiStack.removePinned("inventory");
            }
        });
        // Hidden toggles flush settings at once like pin toggles (batch next23 slice 1).
        mapScreen.setHiddenToggleCallback(() -> saveSettingsUser());
        character.setHiddenToggleCallback(() -> saveSettingsUser());
        spellList.setHiddenToggleCallback(() -> saveSettingsUser());
        inventory.setHiddenToggleCallback(() -> saveSettingsUser());
        settingsScreen.setSettingsStore(settingsStore);
        waitDialog = new io.github.jvmmw.ui.WaitDialogScreen(skin, panel,
            menuTextures == null ? null : menuTextures.divider());
        waitDialog.setListener(newWaitDialogListener());
        jailScreen = new io.github.jvmmw.ui.JailScreen(skin, panel,
            menuTextures == null ? null : menuTextures.divider());
        jailScreen.setListener(this::crimeServeSentence);
        levelUpScreen = new io.github.jvmmw.ui.LevelUpScreen(skin, panel,
            menuTextures == null ? null : menuTextures.divider());
        levelUpScreen.setListener((spentAttributes, appliedBases) -> {
            // OpenMW levelupdialog.cpp:241-265 @ f4bec41: bases are raised
            // BEFORE levelUp() reads the Endurance base for the health gain;
            // the screen never pops itself, removeMode closes it (:263).
            playerStats.applyBases(appliedBases, null);
            playerStats.levelUp(playerVitals,
                (int) gmstFloat("iLevelUpTotal", SkillRules.LEVEL_UP_TOTAL));
            if (uiStack != null) {
                uiStack.removeMode("levelup");
            }
        });
        loadingScreen = new LoadingScreen(skin, panel, menuTextures == null ? null : menuTextures.divider());
        chargenController = new ChargenController(uiStack, playerIdentity,
            new ChargenNameScreen(skin, panel, menuTextures == null ? null : menuTextures.divider()),
            new RaceDialogScreen(skin, panel, menuTextures == null ? null : menuTextures.divider()),
            new ClassChoiceScreen(skin, panel, menuTextures == null ? null : menuTextures.divider()),
            new PickClassScreen(skin, panel, menuTextures == null ? null : menuTextures.divider()),
            new CreateClassScreen(skin, panel, menuTextures == null ? null : menuTextures.divider()),
            new ClassQuestionScreen(skin, panel, menuTextures == null ? null : menuTextures.divider()),
            new BirthDialogScreen(skin, panel, menuTextures == null ? null : menuTextures.divider()),
            new ReviewScreen(skin, panel, menuTextures == null ? null : menuTextures.divider()),
            mainMenuScreen,
            java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(),
            java.util.Map.of(), java.util.List.of(), null,
            java.util.List.of(),
            new ChargenController.ApplyCallback() {
                @Override
                public void onName(String name) {
                    // Identity field already written by the controller.
                }

                @Override
                public void onRace(String raceId, boolean female, String headId, String hairId) {
                    // Identity fields already written by the controller.
                }

                @Override
                public void onClass(io.github.jvmmw.esm.EsmClass clazz) {
                    // Identity class already written by the controller.
                }

                @Override
                public void onBirthsign(String birthsignId) {
                    // Identity field already written by the controller.
                }

                @Override
                public void onBuild(PlayerIdentity identity, PlayerBuildRules.BuildResult result) {
                    applyChargenBuild(identity, result);
                }

                @Override
                public void onFinished() {
                    chargenActive = false;
                    // statemanagerimp.cpp:58 @ f4bec41: new game clears
                    // the dialogue manager (known topics included).
                    knownTopicIds.clear();
                    pendingFactionReactions = null;
                    factionReactionStore = null;
                    dialogueManager = null;
                    dialogueDialsFor = null;
                    // Per-run state reset (statemanagerimp.cpp:53-78 cleanup
                    // @ f4bec41): merchant clearing was save-load only;
                    // a second new game must not leak run state.
                    merchantFallbackStores.clear();
                    merchantLastRestock.clear();
                    takenKeys.clear();
                    placedDisabledByCell.clear();
                    placedLocksByCell.clear();
                    journalEntries.clear();
                    journalStages.clear();
                    topicJournalEntries.clear();
                    actorDispositions.clear();
                    actorReputations.clear();
                    crimeWitnesses.clear();
                    stolenRegistry.clear();
                    companionProfit.clear();
                    talkedActorIds.clear();
                    generatedEnchantIds.clear();
                    generatedObjectIds.clear();
                    generatedSpellIds.clear();
                    generatedCounter = 0;
                    jailFlow.reset();
                    timePlayedSeconds = 0;
                    LevelledCreatures.forget();
                    scriptGlobals.clear();
                    io.github.jvmmw.world.CalendarGlobals.setupFrom(calendar, scriptGlobals,
                        luaEsm == null ? java.util.Map.of() : luaEsm.globals,
                        io.github.jvmmw.world.CalendarGlobals.Snapshot.defaults());
                    if (mwGlobals != null) {
                        mwGlobals.resetTo(luaEsm == null ? java.util.Map.of() : luaEsm.globals,
                            luaEsm == null ? null : luaEsm.globalTypes);
                    }
                    io.github.jvmmw.world.CalendarGlobals.writeToMap(calendar, scriptGlobals);
                    if (mwHost != null) {
                        mwHost.clearRefLocals();
                    }
                    if (renderer != null && renderer.cycle != null) {
                        renderer.cycle.hour = calendar.getGameHour();
                        renderer.cycle.day = calendar.getDaysPassed();
                    }
                    if (luaHost != null) {
                        // New game after a previous session: unload stale scripts
                        // first (luamanagerimp clear on noGame @ f4bec41).
                        if (luaPlayerAddedFired) {
                            luaHost.gameEnded();
                            reloadLuaScripts();
                        }
                        luaHost.newGameStarted();
                        if (!luaPlayerAddedFired) {
                            luaPlayerAddedFired = true;
                            luaHost.playerAdded();
                        }
                    }
                }

                @Override
                public void onPreview(String raceId, boolean female, String headId, String hairId) {
                    previewIdentity.raceId = raceId;
                    previewIdentity.female = female;
                    previewIdentity.headId = headId;
                    previewIdentity.hairId = hairId;
                    rebuildChargenAvatar(previewIdentity);
                }

                @Override
                public void onLoadGame() {
                    openSaveScreen();
                }

                @Override
                public void onSaveGame() {
                    openSaveScreen();
                }

                @Override
                public void onReturnGame() {
                    popService("mainmenu");
                    if (!chargenActive && !isLoading()) {
                        syncCatchCursor();
                    }
                }

                @Override
                public void onOptions() {
                    pushChargenScreen(settingsScreen);
                    settingsScreen.show();
                }

                @Override
                public void onCredits() {
                    if (tryPlayVideo("Video/mw_credits.bik")) {
                        return;
                    }
                    if (creditsScreen != null) {
                        pushChargenScreen(creditsScreen);
                        creditsScreen.open();
                    }
                }

                @Override
                public void onExit() {
                    Gdx.app.exit();
                }
            });
        chargenController.setQuizRandom(combatRng);
        // First AWT font and the HUD batch shader are hundreds of ms. Pay that here,
        // before the frame timer starts, so the loading screen does not hitch.
        AwtText.render("Loading Ã¢â‚¬Â¦", 42);
        setLoaderCaption("Loading Ã¢â‚¬Â¦");
        stage.draw();
    }

    /**
     * Teleport to the Imperial Archer east of Seyda Neen (steel longbow,
     * cell 0,-7), landing 1,400 units away facing him. Same placement the
     * {@code tp} launcher arg uses; arrival fields are set after
     * {@code requestLoad} because it clears them.
     */
    private TextButton archerButton() {
        TextButton b = new TextButton("Archer", skin);
        b.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent event, float x, float y) {
                requestLoad(EXT_PREFIX + "0,-7", false);
                System.arraycopy(new float[]{4576f, -57960f, 1826f}, 0, doorArrivalPos, 0, 3);
                double yawRad = Math.toRadians(132.5);
                doorArrivalYaw = (float) Math.atan2(Math.sin(yawRad), -Math.cos(yawRad));
                doorArrival = true;
            }
        });
        return b;
    }

    private TextButton meshButton(String label, String vfs) {
        TextButton b = new TextButton(label, skin);
        b.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent event, float x, float y) {
                requestLoad(vfs, false);
            }
        });
        return b;
    }

    private void layoutHud() {
        if (hudOverlay != null && stage != null) {
            // Fill-parent actors (loader, walk tiles, perf HUD) size
            // against this group; at 0x0 their centered contents clip
            // off the bottom-left corner of the screen.
            hudOverlay.setSize(stage.getWidth(), stage.getHeight());
            hudOverlay.setPosition(0, 0);
        }
        if (hudWin == null || hudScroll == null) {
            return;
        }
        hudScroll.getColor().a = 1f;
        var scrollCell = hudWin.getCell(hudScroll);
        scrollCell.maxHeight(Float.MAX_VALUE).minHeight(0);
        hudWin.pack();
        float available = Math.max(160f, stage.getHeight() - 24f);
        float chrome = hudWin.getPadTop() + hudWin.getPadBottom();
        float height = Math.min(hudWin.getPrefHeight(), available);
        float scrollH = Math.max(48f, height - chrome);
        height = Math.min(available, chrome + scrollH);
        scrollCell.height(scrollH).minHeight(scrollH).maxHeight(scrollH);
        float[] fit = io.github.sosgames.engine.ui.UiScale.fitWindow(hudWin.getPrefWidth(), height,
            stage.getWidth(), stage.getHeight());
        hudWin.setSize(fit[0], fit[1]);
        hudWin.validate();
        hudWin.setPosition(fit[2], fit[3]);
    }

    /** Center the looked-at actor's name on the screen. Empty when the crosshair misses. */
    private void syncAimName() {
        if (aimName == null || aimShadow == null) {
            return;
        }
        String name = "";
        if (cellBuilder != null && !isLoading()) {
            name = cellBuilder.aimName(eye, lookDir);
        }
        if (!name.equals(aimName.getText().toString())) {
            aimName.setText(name);
            aimShadow.setText(name);
            aimName.pack();
            aimShadow.pack();
        }
        boolean show = !name.isEmpty();
        aimName.setVisible(show);
        aimShadow.setVisible(show);
        if (!show) {
            return;
        }
        float x = (stage.getWidth() - aimName.getWidth()) * 0.5f;
        float y = (stage.getHeight() - aimName.getHeight()) * 0.5f;
        aimName.setPosition(x, y);
        aimShadow.setPosition(x + 1f, y - 1f);
    }

    /** Last damaged actor's health bar, fading out a few seconds after the last hit (OpenMW-style). */
    private void syncEnemyBar() {
        if (hud == null) {
            return;
        }
        if (enemyTarget == null || enemyBarLeft <= 0f || cellBuilder == null || isLoading()) {
            hud.hideEnemy();
            return;
        }
        enemyBarLeft -= Gdx.graphics.getDeltaTime();
        io.github.jvmmw.actor.ActorVitals vitals = cellBuilder.vitalsOf(enemyTarget);
        if (enemyBarLeft <= 0f || vitals == null || vitals.dead()) {
            enemyTarget = null;
            hud.hideEnemy();
            return;
        }
        float fraction = vitals.baseHealth > 0f ? vitals.health / vitals.baseHealth : 0f;
        float alpha = Math.min(1f, enemyBarLeft / ENEMY_BAR_FADE);
        hud.showEnemy(fraction, alpha);
    }

    /** Attach debug GL overlays to the live cell root, publishing fresh sources first. */
    private void attachDebugOverlays() {
        actorsPathsGl.detach();
        recastMeshGl.detach();
        publishDebugOverlays();
        if (io.github.jvmmw.render.ActorsPathsGlDebug.visible) {
            actorsPathsGl.attach(root);
        }
        if (io.github.jvmmw.render.RecastMeshGlDebug.visible) {
            recastMeshGl.attach(root);
        }
        if (effectManager == null && root != null) {
            effectManager = new io.github.jvmmw.render.EffectManager(root,
                io.github.jvmmw.render.EffectManager.SceneSource.EMPTY,
                io.github.jvmmw.render.EffectManager.TextureOverrider.NOOP);
        }
    }

    // Save v10 script state (localscripts/globalscripts persistence @ f4bec41):
    // per-ref locals by takeKey + the global registry, converted row-wise.

    // Save v11 weather state (batch next30 slice 4; weather.cpp:1022-1077
    // @ f4bec41): transition slots, wind walks, flashes, regions, timer.
    private io.github.jvmmw.save.WeatherSection.Tail collectWeather() {
        if (renderer == null || renderer.cycle == null) {
            return io.github.jvmmw.save.WeatherSection.Tail.defaults();
        }
        io.github.jvmmw.render.WeatherState w = renderer.cycle.weather();
        io.github.jvmmw.render.WeatherRegions regions = renderer.cycle.regions();
        float[] flashes = new float[io.github.jvmmw.render.WeatherState.WEATHER_COUNT];
        for (int i = 0; i < flashes.length; i++) {
            flashes[i] = w.thunderFlash(i);
        }
        java.util.List<io.github.jvmmw.save.WeatherSection.RegionRow> rows = new java.util.ArrayList<>();
        for (io.github.jvmmw.render.WeatherRegions.Entry e : regions.snapshot()) {
            java.util.List<Integer> chances = new java.util.ArrayList<>(e.chances().length);
            for (int c : e.chances()) {
                chances.add(c);
            }
            rows.add(new io.github.jvmmw.save.WeatherSection.RegionRow(e.id(), e.weather(), chances));
        }
        return new io.github.jvmmw.save.WeatherSection.Tail(
                w.current(), w.next(), w.queued(), w.factor(),
                w.currentWindWalk(), w.nextWindWalk(),
                io.github.jvmmw.save.WeatherSection.flashList(flashes),
                regions.currentRegion(), regions.updateTimerHours(), rows);
    }

    private void applyWeather(SaveSnapshot s) {
        if (renderer == null || renderer.cycle == null || s.weather() == null) {
            return;
        }
        io.github.jvmmw.save.WeatherSection.Tail tail = s.weather();
        io.github.jvmmw.render.WeatherState w = renderer.cycle.weather();
        w.restoreState(tail.current(), tail.next(), tail.queued(), tail.factor());
        w.setWindState(tail.currentWind(), tail.nextWind());
        java.util.List<Float> flashes = tail.thunderFlash();
        for (int i = 0; i < Math.min(flashes.size(), io.github.jvmmw.render.WeatherState.WEATHER_COUNT); i++) {
            w.setThunderFlash(i, flashes.get(i) == null ? 0f : flashes.get(i));
        }
        java.util.List<io.github.jvmmw.render.WeatherRegions.Entry> entries = new java.util.ArrayList<>();
        for (io.github.jvmmw.save.WeatherSection.RegionRow row : tail.regions()) {
            int[] chances = new int[row.chances().size()];
            for (int i = 0; i < chances.length; i++) {
                chances[i] = row.chances().get(i) == null ? 0 : row.chances().get(i);
            }
            entries.add(new io.github.jvmmw.render.WeatherRegions.Entry(row.id(), row.weather(), chances));
        }
        renderer.cycle.regions().restore(tail.currentRegion(), tail.updateTimerHours(), entries);
        pendingWeatherMode = 2;
    }

    private java.util.List<io.github.jvmmw.save.ScriptStateSection.ScriptLocals> collectScriptLocals() {
        if (mwHost == null) {
            return java.util.List.of();
        }
        java.util.List<io.github.jvmmw.save.ScriptStateSection.ScriptLocals> rows = new java.util.ArrayList<>();
        for (io.github.jvmmw.mwscript.MwScriptHost.RefLocalsEntry entry : mwHost.snapshotRefLocals()) {
            rows.add(new io.github.jvmmw.save.ScriptStateSection.ScriptLocals(
                entry.key(), entry.scriptId(), toSavedVars(entry.locals())));
        }
        return rows;
    }

    private java.util.List<io.github.jvmmw.save.ScriptStateSection.SavedGlobal> collectGlobalScripts() {
        if (mwHost == null) {
            return java.util.List.of();
        }
        java.util.List<io.github.jvmmw.save.ScriptStateSection.SavedGlobal> rows = new java.util.ArrayList<>();
        for (io.github.jvmmw.mwscript.GlobalScripts.SavedGlobalScript saved
                : mwHost.manager().getGlobalScripts().write()) {
            rows.add(new io.github.jvmmw.save.ScriptStateSection.SavedGlobal(
                saved.mId, saved.mRunning, saved.mTargetId,
                saved.mTargetRef == null ? 0 : saved.mTargetRef.index,
                saved.mTargetRef == null ? -1 : saved.mTargetRef.contentFile,
                toSavedVars(saved.mLocals)));
        }
        return rows;
    }

    /**
     * Restores script state on load (before the first scripted frame:
     * applySnapshot runs gated on cell-ready). An empty tail (v9 saves)
     * leaves the boot registry and zero-init locals untouched; a v10
     * tail replaces both (clear + readRecord, never append).
     */
    private void applyScriptState(SaveSnapshot s) {
        if (mwHost == null || (s.scriptLocals().isEmpty() && s.globalScripts().isEmpty())) {
            return;
        }
        mwHost.clearRefLocals();
        for (io.github.jvmmw.save.ScriptStateSection.ScriptLocals entry : s.scriptLocals()) {
            try {
                mwHost.restoreRefLocals(entry.takeKey(), entry.scriptId(),
                    toSavedLocals(entry.variables()));
            } catch (RuntimeException dropped) {
                // Saved entry whose script no longer resolves: dropped silently.
            }
        }
        io.github.jvmmw.mwscript.GlobalScripts globals = mwHost.manager().getGlobalScripts();
        globals.clear();
        for (io.github.jvmmw.save.ScriptStateSection.SavedGlobal saved : s.globalScripts()) {
            io.github.jvmmw.mwscript.GlobalScripts.SavedGlobalScript record =
                new io.github.jvmmw.mwscript.GlobalScripts.SavedGlobalScript();
            record.mId = saved.id();
            record.mRunning = saved.running();
            record.mTargetId = saved.targetId();
            record.mTargetRef = new io.github.jvmmw.esm.ItemRefNum(
                saved.targetRefIndex(), saved.targetRefContentFile());
            record.mLocals.mVariables.addAll(toSavedLocals(saved.variables()).mVariables);
            globals.readRecord(io.github.jvmmw.mwscript.GlobalScripts.REC_GSCR, record);
        }
    }

    private static java.util.List<io.github.jvmmw.save.ScriptStateSection.SavedVar> toSavedVars(
            io.github.jvmmw.mwscript.Locals.SavedLocals saved) {
        java.util.List<io.github.jvmmw.save.ScriptStateSection.SavedVar> rows = new java.util.ArrayList<>();
        for (io.github.jvmmw.mwscript.Locals.SavedVariable variable : saved.mVariables) {
            byte tag = switch (variable.mType) {
                case VT_Short -> (byte) 0;
                case VT_Int -> (byte) 1;
                case VT_Float -> (byte) 2;
            };
            rows.add(new io.github.jvmmw.save.ScriptStateSection.SavedVar(
                variable.mName, tag, variable.getInteger(), variable.getFloat()));
        }
        return rows;
    }

    private static io.github.jvmmw.mwscript.Locals.SavedLocals toSavedLocals(
            java.util.List<io.github.jvmmw.save.ScriptStateSection.SavedVar> rows) {
        io.github.jvmmw.mwscript.Locals.SavedLocals saved = new io.github.jvmmw.mwscript.Locals.SavedLocals();
        for (io.github.jvmmw.save.ScriptStateSection.SavedVar row : rows) {
            io.github.jvmmw.mwscript.Locals.SavedVariable variable;
            if (row.type() == 2) {
                variable = io.github.jvmmw.mwscript.Locals.SavedVariable.ofFloat(row.name(), row.floatValue());
            } else if (row.type() == 0) {
                variable = new io.github.jvmmw.mwscript.Locals.SavedVariable(
                    row.name(), io.github.jvmmw.mwscript.Locals.SavedType.VT_Short);
                variable.mIntValue = row.intValue();
            } else {
                variable = io.github.jvmmw.mwscript.Locals.SavedVariable.ofInt(row.name(), row.intValue());
            }
            saved.mVariables.add(variable);
        }
        return saved;
    }

    /** Stacks one script-driven AI package through the builder seam (null-safe). */
    private void stackScriptPackage(String refId, io.github.jvmmw.esm.AiPackage pack) {
        if (cellBuilder != null) {
            cellBuilder.stackAiPackage(refId, pack, loadedCell);
        }
    }

    /**
     * Resolves a script target string to its handle
     * (miscextensions.cpp:186 R()(runtime,false) @ f4bec41): "" is the
     * empty Ptr, "player" the player handle, else the first live cell ref
     * with that id (unresolved stays the empty Ptr).
     */
    private Object resolveScriptTarget(String targetId) {
        if (targetId == null || targetId.isEmpty()) {
            return null;
        }
        if ("player".equalsIgnoreCase(targetId)) {
            return playerIdentity;
        }
        return mwWorld == null ? null : mwWorld.resolveExplicit(targetId, false);
    }

    /** Run this cell's scripted refs (parent wiring; by-ref activation itself deferred). */
    /** Cell qualifier for MWScript locals keys (Batch AN): interior
     *  cells by name, exterior by grid; null before a cell loads. */
    private String mwCellKey() {
        if (loadedCell == null) {
            return null;
        }
        return loadedCell.interior ? "i:" + loadedCell.name
            : "g:" + loadedCell.gridX + "," + loadedCell.gridY;
    }

    private void runMwScriptedRefs() {
        if (mwHost == null || mwWorld == null || loadedCell == null || isLoading()) {
            return;
        }
        try {
            if (loadedCell != lastMwCell) {
                lastMwCell = loadedCell;
                // scene.cpp:985 @ f4bec41: cell change raises the flag the
                // entry frame's polls read (cleared in render after runs).
                mwCellChanged = true;
                // Unregister without forgetting locals: upstream clearCell
                // only unregisters (scene.cpp:417 @ f4bec41) and RefData
                // locals persist by takeKey across unload/reload.
                mwScriptedRefs.clear();
                mwScriptedSet.clear();
                // Item units do not survive a cell rebuild (new store
                // objects), so their identity-keyed locals end here —
                // except player-held units, whose RefData persists
                // upstream across cell changes (worldimp.cpp:854-880).
                for (Object unit : mwScriptedItemUnits) {
                    if (!mwPlayerScriptedItemSet.containsKey(unit)) {
                        mwHost.forgetRef(unit);
                    }
                }
                mwScriptedItemUnits.clear();
                mwScriptedItemSet.clear();
            }
            // Live diff: spawned refs join, deleted/gone refs leave (their
            // locals are forgotten, as a deleted RefData is destroyed).
            // Disabled refs stay listed (D5: matches upstream registration).
            mwScanSet.clear();
            for (io.github.jvmmw.esm.CellRef ref : loadedCell.refs) {
                if (ref == null || ref.deleted) {
                    continue;
                }
                String scriptId = mwWorld.scriptOf(ref);
                if (scriptId == null || scriptId.isEmpty()) {
                    continue;
                }
                mwScanSet.put(ref, Boolean.TRUE);
                if (!mwScriptedSet.containsKey(ref)) {
                    mwScriptedSet.put(ref, Boolean.TRUE);
                    mwScriptedRefs.add(ref);
                }
            }
            for (java.util.Iterator<Object> it = mwScriptedRefs.iterator(); it.hasNext();) {
                Object ref = it.next();
                if (!mwScanSet.containsKey(ref)) {
                    it.remove();
                    mwScriptedSet.remove(ref);
                    mwHost.forgetRef(ref, mwCellKey());
                }
            }
            for (Object ref : mwScriptedRefs) {
                mwHost.runAttachedScript(ref, mwCellKey());
            }
            runMwScriptedItems();
        } catch (Throwable failure) {
            if (!mwErrorLogged) {
                mwErrorLogged = true;
                Gdx.app.error("JVM-MW", "MWScript ref run failed (logged once)", failure);
            }
        }
    }

    /**
     * Runs scripted items held in placed containers and actor inventories
     * of the active cell (localscripts.cpp:39-67,121-130 @ f4bec41: each
     * contents item is its own instance). Player-held units run too
     * (Batch AL); their locals survive cell changes, upstream only
     * re-registering them (worldimp.cpp:854-880 @ f4bec41). DIFFERS:
     * unfilled placed stores are empty until first opened (lazy
     * template fill).
     */
    private void runMwScriptedItems() {
        if (cellBuilder == null || loadedCell == null) {
            return;
        }
        mwItemScanSet.clear();
        mwItemCandidates.clear();
        for (io.github.jvmmw.render.ContainerOpen.Placed placed : cellBuilder.containers.containers) {
            mwItemCandidates.addAll(placed.store.entries());
        }
        mwItemCandidates.addAll(cellBuilder.scriptedActorItems(loadedCell));
        java.util.IdentityHashMap<Object, Boolean> playerUnits = new java.util.IdentityHashMap<>();
        for (io.github.jvmmw.esm.ItemUnit unit : playerStore.liveEntries()) {
            if (unit != null) {
                playerUnits.put(unit, Boolean.TRUE);
            }
        }
        // Worn player units sit in the same entry list (marked worn
        // inside the store), so liveEntries already covers them.
        mwItemCandidates.addAll(playerUnits.keySet().stream()
            .map(u -> (io.github.jvmmw.esm.ItemUnit) u).toList());
        mwPlayerScriptedItemSet.keySet().retainAll(playerUnits.keySet());
        for (io.github.jvmmw.esm.ItemUnit unit : mwItemCandidates) {
            if (unit == null || itemScriptId(unit).isEmpty()) {
                continue;
            }
            mwItemScanSet.put(unit, Boolean.TRUE);
            if (playerUnits.containsKey(unit)) {
                mwPlayerScriptedItemSet.put(unit, Boolean.TRUE);
            }
            if (!mwScriptedItemSet.containsKey(unit)) {
                mwScriptedItemSet.put(unit, Boolean.TRUE);
                mwScriptedItemUnits.add(unit);
            }
        }
        for (java.util.Iterator<Object> it = mwScriptedItemUnits.iterator(); it.hasNext();) {
            Object unit = it.next();
            if (!mwItemScanSet.containsKey(unit)) {
                it.remove();
                mwScriptedItemSet.remove(unit);
                mwPlayerScriptedItemSet.remove(unit);
                mwHost.forgetRef(unit);
            }
        }
        for (Object unit : mwScriptedItemUnits) {
            String scriptId = itemScriptId((io.github.jvmmw.esm.ItemUnit) unit);
            mwHost.manager().run(scriptId,
                mwHost.contextFor(mwHost.localsForItemUnit(unit, scriptId), unit));
        }
    }

    /** Attached script id for one held item: unit record first, cell record second. */
    private String itemScriptId(io.github.jvmmw.esm.ItemUnit unit) {
        if (unit.obj != null && unit.obj.scriptId != null && !unit.obj.scriptId.isEmpty()) {
            return unit.obj.scriptId;
        }
        if (loadedCell != null && loadedCell.objects != null && unit.recordId != null) {
            io.github.jvmmw.esm.EsmObject obj = loadedCell.objects.get(
                unit.recordId.toLowerCase(java.util.Locale.ROOT));
            if (obj != null && obj.scriptId != null && !obj.scriptId.isEmpty()) {
                return obj.scriptId;
            }
        }
        return "";
    }

    /** Runs the started global scripts (globalscripts.cpp:174-185 @ f4bec41). */
    private void runMwGlobalScripts() {
        if (mwHost == null || isLoading()) {
            return;
        }
        try {
            mwHost.tickGlobalScripts();
        } catch (Throwable failure) {
            if (!mwErrorLogged) {
                mwErrorLogged = true;
                Gdx.app.error("JVM-MW", "MWScript global run failed (logged once)", failure);
            }
        }
    }

    private void stepHour(float delta) {
        renderer.cycle.playing = false;
        io.github.jvmmw.world.CalendarGlobals.advance(calendar, renderer.cycle, scriptGlobals, delta);
    }

    @Override
    public void render() {
        if (gamepadPoller != null) {
            gamepadPoller.poll(Gdx.graphics.getDeltaTime());
        }
        if (avatarPreview) {
            renderAvatarPreview();
            return;
        }
        if (uiPreview) {
            renderUiPreview();
            return;
        }
        if (!contentInitDone && (mergedContent != null || cellParseError != null)) {
            finishContentInit();
        } else if (!contentInitDone) {
            // Background content parse in flight: draw the menu/loading
            // screens but throttle so the render thread does not starve
            // the parse worker of CPU.
            try {
                Thread.sleep(20);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
        }
        profiler.beginFrame();
        if (luaHost != null) {
            try {
                syncLuaCameraState();
                // OpenMW engine.cpp @ f4bec41 order: frame (synchronized) before update.
                luaHost.synchronizedUpdate(Gdx.graphics.getDeltaTime());
                luaHost.update(Gdx.graphics.getDeltaTime(), isLoading());
            } catch (Throwable t) {
                if (!luaErrorLogged) {
                    luaErrorLogged = true;
                    Gdx.app.error("JVM-MW", "Lua update failed (logged once)", t);
                }
            }
        }
        if (mwHost != null && !isLoading()) {
            // OpenMW engine.cpp:196 @ f4bec41: frameDuration set once before any
            // script runs this frame. The runs themselves sit after the world
            // update (locals, then globals, then markCellAsUnchanged:
            // engine.cpp:250-257 @ f4bec41), by runMwScriptedRefs below.
            mwFrameDt = Gdx.graphics == null ? 0f : Gdx.graphics.getDeltaTime();
        }
        if (pendingOmwSnapshot != null) {
            SaveSnapshot omwSnapshot = pendingOmwSnapshot;
            pendingOmwSnapshot = null;
            startSnapshotLoad(omwSnapshot);
        }
        // Deferred save load (slice 1): parse at the frame top, then
        // request the snapshot cell; state applies once it has loaded.
        if (pendingLoadSlotId != null) {
            String slotId = pendingLoadSlotId;
            pendingLoadSlotId = null;
            SaveStore.Slot slot = findSaveSlot(slotId);
            if (slot != null && saveStore != null) {
                try {
                    startSnapshotLoad(saveStore.load(slot));
                } catch (Exception e) {
                    Gdx.app.log("JVM-MW", "load failed: " + e.getMessage());
                }
            }
        }
        pumpLoad();
        profiler.begin(FrameProfiler.WALK_STEP);
        pumpWalkLoad();
        profiler.end(FrameProfiler.WALK_STEP);
        feedChargenStoresOnce();
        if (loadedCell != null && !isLoading()) {
            timePlayedSeconds += Gdx.graphics.getDeltaTime();
        }
        // Batch-next19 slice 2: apply persisted window pins once (fresh
        // boot and deferred save loads share this gate; chargenActive
        // keeps pinned windows out from under the chargen screens).
        if (!pinnedRestored && loadedCell != null && !isLoading() && !chargenActive
                && uiStack != null) {
            pinnedRestored = true;
            restorePinnedWindows();
        }
        if (pendingApplySnapshot != null && !isLoading()
                && descriptorMatches(pendingApplySnapshot.cell())) {
            SaveSnapshot applying = pendingApplySnapshot;
            pendingApplySnapshot = null;
            applySnapshot(applying);
        }
        tickChargenLoading();
        if (chargenController != null && chargenActive) {
            chargenController.closeHiddenPicker();
        }
        handleCamera();
        tickCrime();
        if (screenshotRequested) {
            screenshotRequested = false;
            saveScreenshotPng();
        }
        if (pendingScreenshotClipboard != null) {
            String text = pendingScreenshotClipboard;
            pendingScreenshotClipboard = null;
            try {
                Gdx.app.getClipboard().setContents(text);
            } catch (Exception e) {
                Gdx.app.log("JVM-MW", "screenshot clipboard copy failed: " + e.getMessage());
            }
            try {
                Toolkit.getDefaultToolkit().getSystemClipboard()
                    .setContents(new StringSelection(text), null);
            } catch (Exception e) {
                Gdx.app.log("JVM-MW", "screenshot clipboard AWT copy failed: " + e.getMessage());
            }
        }
        tickShot();
        maybeRecenterGrid();
        camera.viewportWidth = Gdx.graphics.getWidth();
        camera.viewportHeight = Gdx.graphics.getHeight();
        if (thirdPerson) {
            tmpHead.set(eye);
            tmpHead.y -= 12f;
            float dist = camDist;
            for (int i = 0; i < 5; i++) {
                camera.position.set(tmpCamPos.set(tmpHead)
                    .add(lookDir.x * -dist, lookDir.y * -dist, lookDir.z * -dist));
                camera.position.y += dist * 0.22f;
                if (dist <= 96f || !BulletWorld.cameraSegment(tmpHead.x, tmpHead.y, tmpHead.z,
                        camera.position.x, camera.position.y, camera.position.z)) {
                    break;
                }
                dist *= 0.55f;
            }
            camera.lookAt(tmpHead.x + lookDir.x * 128f, tmpHead.y + lookDir.y * 128f,
                tmpHead.z + lookDir.z * 128f);
        } else {
            // OpenMW mwrender/camera.cpp:87-99,149-170,346-369 @
            // f4bec41: FP camera sits on the tracked Camera (else
            // Head) bone plus the yaw-rotated first-person offset.
            // Vanilla offset is zero, so the anchor alone applies.
            // Anchor sanity: a never-driven FP avatar reports its build
            // position near the origin; the real camera bone sits within
            // a couple of units of the eye. Farther than 10 m means the
            // anchor is stale — fall back to the eye instead of parking
            // the camera at the origin.
            boolean anchorFilled = cellBuilder != null
                && cellBuilder.firstPersonCameraAnchor(fpAnchor);
            float anchorDx = fpAnchor[0] - eye.x;
            float anchorDy = fpAnchor[1] - eye.y;
            float anchorDz = fpAnchor[2] - eye.z;
            boolean anchorOk = anchorFilled
                && anchorDx * anchorDx + anchorDy * anchorDy + anchorDz * anchorDz < 1000f * 1000f;
            if (anchorOk) {
                double cos = Math.cos(yaw);
                double sin = Math.sin(yaw);
                float ox = (float) (FP_OFFSET[0] * cos - FP_OFFSET[1] * sin);
                float oy = FP_OFFSET[2];
                float oz = (float) (FP_OFFSET[0] * sin + FP_OFFSET[1] * cos);
                camera.position.set(fpAnchor[0] + ox, fpAnchor[1] + oy, fpAnchor[2] + oz);
            } else {
                camera.position.set(eye);
            }
            camera.direction.set(lookDir);
        }
        camera.up.set(0, 1, 0);
        camera.update();
        if (shotSeq && shotCamActive) {
            // Absolute camera override (shotseq "cam" step): reproduce a
            // reported framing exactly, independent of player position,
            // zoom, or collision pull-in. Direction uses the updateLookDir
            // convention (degrees, pitch negative looks down).
            float radYaw = (float) Math.toRadians(shotCamYaw);
            float radPitch = (float) Math.toRadians(shotCamPitch);
            float cp = (float) Math.cos(radPitch);
            camera.position.set(shotCamX, shotCamY, shotCamZ);
            camera.direction.set(cp * (float) Math.sin(radYaw),
                (float) Math.sin(radPitch), cp * (float) Math.cos(radYaw));
            camera.up.set(0, 1, 0);
            camera.update();
        }

        Gdx.gl.glViewport(0, 0, Gdx.graphics.getWidth(), Gdx.graphics.getHeight());
        io.github.jvmmw.world.CalendarGlobals.tick(calendar, renderer.cycle, scriptGlobals, Gdx.graphics.getDeltaTime());
        CellLighting mood = (cellBuilder != null && !isLoading()) ? cellBuilder.lighting : null;
        if (mood != null) {
            applyExteriorCycle(mood);
            mood.updateFlicker(Gdx.graphics.getDeltaTime());
            profiler.begin(FrameProfiler.UPDATE);
            tickCombatTimers(Gdx.graphics.getDeltaTime());
            cellBuilder.setShotRng(combatRng);
            cellBuilder.setPlayerFighter(buildPlayerFighter(), lookDir.x, -lookDir.z);
            cellBuilder.setPlayerWillpower(playerStats.attribute(2));
            cellBuilder.setPlayerItemState(playerStore, wornUnits);
            // OpenMW worldimp.cpp:2100-2103 @ f4bec41: swimming tests the
            // feet plus 1.8 half extents against the cell level. The eye
            // test stays for fog and audio only.
            float swimLevel = loadedCell != null ? loadedCell.waterLevel : -1f;
            boolean swimHasWater = loadedCell != null && loadedCell.hasWater;
            boolean properSwimming = io.github.jvmmw.esm.WaterRules.isSwimming(
                eye.y - EYE_HEIGHT, BulletWorld.HEIGHT * 0.5f, swimLevel, swimHasWater);
            cellBuilder.setPlayerContactState(-(float) Math.sin(Math.toRadians(pitch)),
                properSwimming || DebugVars.travelMode);
            cellBuilder.setPlayerSwimming(properSwimming);
            cellBuilder.setPlayerDead(playerVitals.dead());
        cellBuilder.setCrimeGmsts(crimeGmsts());
            cellBuilder.setMovementGmsts(movementGmsts());
            cellBuilder.setKnockdownGmsts(knockdownGmsts());
            cellBuilder.setPlayerWerewolf(playerStats.isWerewolf(),
                scriptGlobalFloat("sWerewolfClawMult", 1f));
            if (loadedCell != null) {
                float carriedWeight = playerStore.getWeight();
                float playerEnc = MovementRules.encumbrance(carriedWeight,
                    cellBuilder.playerEffectAggregate(MagicRules.EFFECT_FEATHER),
                    cellBuilder.playerEffectAggregate(MagicRules.EFFECT_BURDEN));
                float playerCap = MovementRules.capacity(movementGmsts(),
                    playerStats.attribute(CombatRules.ATTRIBUTE_STRENGTH));
                boolean wornArmor = false;
                boolean wornWeapon = false;
                for (ItemUnit wornUnit : wornUnits.values()) {
                    if (wornUnit == null) {
                        continue;
                    }
                    EsmObject wornObj = wornUnit.obj != null ? wornUnit.obj
                        : loadedCell.objects.get(wornUnit.recordId.toLowerCase(java.util.Locale.ROOT));
                    if (wornObj != null) {
                        if ("ARMO".equals(wornObj.rec)) {
                            wornArmor = true;
                        }
                        if ("WEAP".equals(wornObj.rec)) {
                            wornWeapon = true;
                        }
                    }
                }
                cellBuilder.setPlayerRatingState(playerStats.modifiedSkills(),
                    playerStats.modifiedAttributes(), playerEnc, playerCap, playerVitals.magicka,
                    wornWeapon ? CombatRules.DRAW_WEAPON : CombatRules.DRAW_NONE, wornArmor, wornWeapon);
            }
            cellBuilder.update(Gdx.graphics.getDeltaTime(), eye, renderer.cycle.hoursPassed, camera);
            // OpenMW engine.cpp:250-257 @ f4bec41: local scripts, then global
            // scripts, then markCellAsUnchanged (the CellChanged level flag
            // stays up for every poll in both passes of the entry frame).
            mwHost.setPaused(calendar.isPaused());
            mwHost.setMainMenuOpen(chargenActive
                || (uiStack != null && uiStack.topScreen() == mainMenuScreen));
            runMwScriptedRefs();
            runMwGlobalScripts();
            mwCellChanged = false;
            if (effectManager != null) {
                effectManager.update(Gdx.graphics.getDeltaTime());
            }
            if (actorsPathsGl.attached()) {
                publishDebugOverlays();
                actorsPathsGl.refreshIfChanged(root);
            }
            if (recastMeshGl.attached()) {
                publishDebugOverlays();
                recastMeshGl.refreshIfChanged(root);
            }
            if (debugWindowScreen != null && uiStack != null
                    && uiStack.topScreen() == debugWindowScreen) {
                if (++debugWindowFrames >= 15) {
                    debugWindowFrames = 0;
                    debugWindowScreen.refresh();
                }
            } else {
                debugWindowFrames = 0;
            }
            cellBuilder.setPlayerAirborneState(!BulletWorld.onGround);
            cellBuilder.setPlayerSneakingState(playerSneaking);
            float avatarYaw = (float) Math.atan2(lookDir.x, -lookDir.z);
            float avatarSpeed = (float) Math.hypot(BulletWorld.lastVx, BulletWorld.lastVz);
            cellBuilder.updatePlayerAvatar(Gdx.graphics.getDeltaTime(), eye.x, -eye.z,
                eye.y - EYE_HEIGHT, avatarYaw, avatarSpeed, thirdPerson, wornIdList());
            cellBuilder.updateFirstPersonAvatar(Gdx.graphics.getDeltaTime(), eye.x, -eye.z,
                eye.y - EYE_HEIGHT, avatarYaw, avatarSpeed, !thirdPerson, wornIdList());
            // A new cell builds the template body; re-dress the beast
            // form on it (and after a load that starts transformed).
            if (playerStats.isWerewolf() && werewolfFormBuilder != cellBuilder) {
                applyPlayerFormVisuals();
            }
            drainCombatResults();
            if (cellBuilder.consumePlayerWornChanged()) {
                pruneWorn();
                cellBuilder.rebuildPlayerAvatar(wornIdList());
                if (!thirdPerson) {
                    cellBuilder.rebuildFirstPersonAvatar(wornIdList());
                }
            }
            // OpenMW recharge.cpp:23-37 @ f4bec41: timed recharge tick.
            if (loadedCell != null) {
                playerStore.rechargeItems(Gdx.graphics.getDeltaTime(),
                    unit -> unit.obj == null || unit.obj.enchantId == null
                        || unit.obj.enchantId.isEmpty()
                        ? null
                        : loadedCell.enchants.get(unit.obj.enchantId.toLowerCase(Locale.ROOT)),
                    playerMaxCharge(), MagicRules.MAGIC_ITEM_RECHARGE_PER_SECOND);
                rebindWornAfterRestack();
            }
            profiler.end(FrameProfiler.UPDATE);
            if (mood.exterior && WaterMesh.eyeBelow(eye.y)) {
                mood.underwaterFogColor(underFog);
                Gdx.gl.glClearColor(underFog[0], underFog[1], underFog[2], 1f);
            } else {
                Gdx.gl.glClearColor(mood.fogColor[0], mood.fogColor[1], mood.fogColor[2], 1f);
            }
        } else {
            Gdx.gl.glClearColor(0.08f, 0.09f, 0.12f, 1f);
        }
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT | GL20.GL_DEPTH_BUFFER_BIT);
        renderer.shadowsWanted = DebugVars.shadows;
        renderer.shadowBoxHalf = DebugVars.shadowBoxHalf;
        renderer.shadowBias = DebugVars.shadowBias;
        renderer.shadowNormalBias = DebugVars.shadowNormalBias;
        if (audio != null) {
            audio.setMusicEnabled(DebugVars.music);
            audio.setMusicVolume(DebugVars.musicVolume);
            audio.setAmbientVolume(DebugVars.ambientVolume);
            // No region lookup parses yet; null outdoors plays the shared explore set.
            boolean interior = loadedCell != null && loadedCell.interior;
            boolean underwater = mood != null && mood.exterior && WaterMesh.eyeBelow(eye.y);
            audio.update(null, interior, underwater, Gdx.graphics.getDeltaTime());
            audio.setLegacyAmbient(false);
            driveAmbientMix(Gdx.graphics.getDeltaTime(), interior, underwater);
        }
        if (hud != null) {
            hud.root().setVisible(DebugVars.hud);
            hud.applyValues(playerVitals);
            hud.setSelectedSpell(selectedSpellName(), selectedSpellIcon());
            hud.setOverencumbered(playerEncumbrance > 1f);
            tickBreath();
            hud.setEquippedWeapon(equippedWeaponName(), equippedWeaponIcon());
            hud.setActiveEffects(activeEffectIcons());
            hud.setWerewolfOverlay(playerStats.isWerewolf(),
                settingsStore == null || settingsStore.getBool("werewolf overlay", "GUI"));
            updateCellNameToast();
            hud.tickCellName(Gdx.graphics == null ? 0f : Gdx.graphics.getDeltaTime());
        }
        // Regional weather cell hook (batch next30 slice 4): seed REGN
        // chances once per loaded cell, then walk/teleport/load the
        // cell region into the weather table.
        if (renderer != null && loadedCell != null && loadedCell != weatherCellSeen) {
            weatherCellSeen = loadedCell;
            if (loadedCell.regions != null && !loadedCell.regions.isEmpty()) {
                java.util.Map<String, int[]> chances = new java.util.HashMap<>();
                java.util.Map<String, String> sleepLists = new java.util.HashMap<>();
                for (io.github.jvmmw.esm.RegionData region : loadedCell.regions.values()) {
                    chances.put(region.id, java.util.Arrays.copyOf(region.chances, region.chances.length));
                    if (region.sleepList != null && !region.sleepList.isEmpty()) {
                        sleepLists.put(region.id, region.sleepList);
                    }
                }
                renderer.cycle.seedRegions(chances);
                renderer.cycle.regions().seedSleepLists(sleepLists);
            }
            if (pendingWeatherMode == 1) {
                renderer.cycle.onTeleportRegion(loadedCell.region);
            } else if (pendingWeatherMode == 2) {
                renderer.cycle.onLoadRegion(loadedCell.region);
            } else {
                renderer.cycle.onEnterRegion(loadedCell.region);
            }
            pendingWeatherMode = 0;
        }
        if (root != null) {
            // Shot-mode render.inspect: trace the named ref once its
            // node exists (cell load is async).
            if (DebugVars.inspectRef != null && !DebugVars.inspectRef.isEmpty()
                    && cellBuilder != null
                    && !io.github.jvmmw.debug.RenderInspectProbe.tracing()) {
                SceneNode inspectNode = cellBuilder.nodeForRefId(DebugVars.inspectRef);
                if (inspectNode != null) {
                    io.github.jvmmw.debug.RenderInspectProbe.trace(inspectNode, DebugVars.inspectRef);
                }
            }
            // Preview first: after the main render, its composite blit
            // leaves program/texture state the preview draws must not
            // inherit (drawing in that state crashed the GL driver).
            renderInventoryPreview(Gdx.graphics.getDeltaTime());
            if (cellBuilder != null) {
                renderer.setPrecipOccluder(io.github.jvmmw.debug.DebugVars.precipOcclusion
                    ? cellBuilder.precipOccluder() : null);
            }
            renderer.setActorPositions(cellBuilder != null ? cellBuilder.actorPositions()
                : walkBuilder == null ? null : walkBuilder.actorPositions());
            renderer.render(camera, root, mood);
        }
        if (io.github.jvmmw.debug.RenderInspectProbe.consumeDumpRequest()) {
            renderer.resetStepLatch();
            renderer.dumpRenderTargets();
        }
        lastGlError = Gdx.gl.glGetError();
        ForwardRenderer.resetForScene2d();
        profiler.begin(FrameProfiler.HUD);
        updateLoader();
        // Click-started drags (loot/companion panes) have no press-drag
        // callbacks to move the ghost, so follow the mouse every frame
        // while a drag is active (upstream ControllerFollowMouse).
        if (dragAndDrop != null && dragAndDrop.isOnDragAndDrop() && stage != null) {
            com.badlogic.gdx.math.Vector2 sp = stage.screenToStageCoordinates(
                new com.badlogic.gdx.math.Vector2(Gdx.input.getX(), Gdx.input.getY()));
            dragAndDrop.moveGhost(sp.x, sp.y);
        }
        updateWalkTiles();
        fillSceneCounts();
        // Debug windows (top-left JVM-MW panel, top-right perf stats)
        // show only behind the debug option; the FPS readout always shows.
        if (hudWin != null) {
            hudWin.setVisible(DebugVars.debugWindows && !uiPreview);
        }
        if (perfHud != null) {
            perfHud.setVisible(perfHudOn && DebugVars.debugWindows && !uiPreview);
        }
        if (fpsHud != null) {
            fpsHud.setVisible(!uiPreview);
        }
        if ((perfLabel != null || fpsLabel != null) && (perfHudFrame++ % 6 == 0 || perfHudText.isEmpty())) {
            String hud = profiler.hudText();
            String debug = DebugVars.hudLine();
            perfHudText = debug.isEmpty() ? hud : hud + "\n" + debug;
            if (perfLabel != null) {
                perfLabel.setText(perfHudText);
            }
            if (fpsLabel != null) {
                fpsLabel.setText(String.format(java.util.Locale.US, "%.0f fps", profiler.fps));
            }
        }
        syncAimName();
        syncEnemyBar();
        if (status != null) {
            String err = lastError.isEmpty() ? "" : " err=" + lastError;
            String shortName = currentVfs.isEmpty() ? "?" : currentVfs.substring(currentVfs.lastIndexOf('/') + 1);
            String extra = "";
            if (cellBuilder != null) {
                extra = " placed=" + cellBuilder.placed + " lights=" + cellBuilder.lighting.lights.size()
                    + " fog=" + cellBuilder.lighting.fogDensity
                    + " skip=" + cellBuilder.skippedUnknown
                    + "+" + cellBuilder.skippedEmpty + "+" + cellBuilder.skippedActor
                    + "+" + cellBuilder.skippedNif;
            }
            String fps = String.format(java.util.Locale.US, " fps=%.0f", profiler.fps);
            status.setText(isLoading() ? loaderCaption.replace('\n', ' ')
                : shortName + "  glError=" + lastGlError + extra + walkStatus() + fps + err
                + (playerDeathLeft > 0f ? " You died" : ""));
        }
        float frameDt = Gdx.graphics.getDeltaTime();
        if (uiStack != null) {
            uiStack.onFrame(frameDt);
        }
        updateMapFogPaint();
        feedRetainedWindows(frameDt);
        if (messageBoxLayer != null) {
            messageBoxLayer.onFrame(frameDt);
        }
        stage.act(frameDt);
        drawStageWithSsaa();
        profiler.end(FrameProfiler.HUD);
        profiler.endFrame();
        if (isLoading()) {
            return;
        }
        framesOnMesh++;
        if (DebugVars.shotInventory && !shotInventoryOpened && framesOnMesh == 10) {
            shotInventoryOpened = true;
            openInventoryPane();
        }
        if (!dumpedFrame && framesOnMesh == 20) {
            dumpedFrame = true;
            dumpFrame();
            if (autoCycling) {
                autoIndex++;
                if (autoIndex < AUTO.length) {
                    requestLoad(AUTO[autoIndex], true);
                } else {
                    autoCycling = false;
                }
            }
        }
    }

    private void dumpFrame() {
        if (DebugVars.dumpTargets && renderer != null) {
            renderer.dumpRenderTargets();
        }
        if (DebugVars.inspectRef != null && !DebugVars.inspectRef.isEmpty()) {
            var snap = io.github.jvmmw.debug.RenderInspectProbe.snapshot();
            for (int slot = 0; slot < io.github.jvmmw.debug.RenderInspectProbe.SLOTS; slot++) {
                if (snap.draws()[slot] > 0) {
                    Gdx.app.log("JVM-MW", "inspect pass="
                        + io.github.jvmmw.debug.RenderInspectProbe.PASS_NAMES[slot]
                        + " draws=" + snap.draws()[slot] + " tris=" + snap.tris()[slot]);
                }
            }
            for (var event : snap.events()) {
                Gdx.app.log("JVM-MW", "inspect "
                    + io.github.jvmmw.debug.RenderInspectProbe.PASS_NAMES[event.pass()]
                    + " node=" + event.node() + " " + event.detail());
            }
            Gdx.app.log("JVM-MW", "inspect dropped=" + snap.droppedEvents()
                + " frame=" + snap.frame());
        }
        if (DebugVars.landDump && DebugVars.landTileGx != 99999 && DebugVars.landTileGy != 99999) {
            for (String line : io.github.jvmmw.render.LandMesh.dumpTileDetail(
                    DebugVars.landTileGx, DebugVars.landTileGy)) {
                Gdx.app.log("JVM-MW", "landDump tile=(" + DebugVars.landTileGx + ","
                    + DebugVars.landTileGy + ") " + line);
            }
        }
        String stem = currentVfs.isEmpty() ? "mesh" : currentVfs.substring(currentVfs.lastIndexOf('/') + 1);
        if (stem.endsWith(".nif")) {
            stem = stem.substring(0, stem.length() - 4);
        }
        stem = stem.replace(',', ' ').replace("  ", " ").trim();
        String path = (cellBuilder != null ? "build/phase6-" : "build/phase2-") + stem + ".png";
        int w = Gdx.graphics.getWidth();
        int h = Gdx.graphics.getHeight();
        Pixmap pm = Pixmap.createFromFrameBuffer(0, 0, w, h);
        com.badlogic.gdx.graphics.PixmapIO.writePNG(Gdx.files.local(path), pm);
        pm.dispose();
        Gdx.app.log("JVM-MW", "mesh=" + currentVfs + " glError=" + lastGlError + " meshes=" + countMeshes(root)
            + (cellBuilder != null ? " lights=" + cellBuilder.lighting.lights.size()
                + " fog=" + cellBuilder.lighting.fogDensity : "")
            + " screenshot=" + path
            + (lastError.isEmpty() ? "" : " err=" + lastError));
    }

    private final StringBuilder snapshotBuf = new StringBuilder(1024);

    private String snapshotText() {
        snapshotBuf.setLength(0);
        snapshotBuf.append("cell=").append(currentVfs).append('\n');
        snapshotBuf.append("gl=(").append(eye.x).append(',').append(eye.y).append(',').append(eye.z).append(") yaw=")
            .append(yaw).append(" pitch=").append(pitch).append('\n');
        if (cellBuilder != null) {
            float tesX = eye.x;
            float tesY = -eye.z;
            float tesZ = eye.y - EYE_HEIGHT;
            snapshotBuf.append(posLine()).append('\n');
            snapshotBuf.append("tes=(").append(tesX).append(',').append(tesY).append(',').append(tesZ)
                .append(") eyeHeight=").append(EYE_HEIGHT)
                .append(" recast=(").append(NavmeshDb.recastTile(tesX)).append(',')
                .append(NavmeshDb.recastTile(tesY)).append(")\n");
            snapshotBuf.append("onGround=").append(BulletWorld.onGround)
                .append(" floorY=").append(Float.isNaN(BulletWorld.floorY) ? "none" : BulletWorld.floorY)
                .append(" ceilY=").append(Float.isNaN(BulletWorld.ceilY) ? "none" : BulletWorld.ceilY).append('\n');
            snapshotBuf.append("bullet=").append(BulletWorld.alive() ? 1 : 0)
                .append(" bodies=").append(BulletWorld.bodyCount())
                .append(" shots=").append(cellBuilder.activeShots())
                .append(" particles=").append(cellBuilder.liveParticles())
                .append(" lastCast=").append(lastCastInfo)
                .append(" land=").append(BulletWorld.landCount())
                .append(" world=").append(BulletWorld.worldCount())
                .append(" btFloorY=");
            float btFloor = BulletWorld.floorY(eye.x, eye.y, eye.z);
            snapshotBuf.append(Float.isNaN(btFloor) ? "none" : btFloor);
            snapshotBuf.append(" btHitY=");
            float btHit = BulletWorld.hitY(eye.x, eye.y, eye.z);
            snapshotBuf.append(Float.isNaN(btHit) ? "none" : btHit);
            if (playerStats.isWerewolf()) {
                snapshotBuf.append(" wolf=1 wolfKills=").append(playerStats.getWerewolfKills());
            }
            String blockReason = BulletWorld.blockReason();
            if (!blockReason.isEmpty()) {
                snapshotBuf.append(" block=").append(blockReason);
            }
            String lastBlock = BulletWorld.lastBlockReason();
            if (!lastBlock.isEmpty()) {
                snapshotBuf.append(" lastBlock=").append(lastBlock);
            }
            snapshotBuf.append(" move=").append(lastMoveLabel)
                .append(" (").append(lastMoveDx).append(',').append(lastMoveDz).append(')')
                .append(" vel=(").append(BulletWorld.lastVx).append(',').append(BulletWorld.lastVz).append(')');
            snapshotBuf.append(" gate=").append(BulletWorld.takeGateBlocks())
                .append(" ready=").append(BulletWorld.readyAtGl(eye.x, eye.z))
                .append(" readyN=").append(BulletWorld.readyCount())
                .append(" westReady=").append(BulletWorld.readyAt(eye.x - 200f, -eye.z))
                .append(" lastReady=").append(BulletWorld.lastReady())
                .append(" col=").append(cellBuilder == null ? "-" : cellBuilder.colDebug())
                .append(" screen=").append(uiStack == null ? "-" : uiStack.currentName())
                .append(" inv=").append(totalItemCount())
                .append(" shadow=").append(renderer.shadowsActive ? "on" : "off")
                .append(" shadowMs=").append(renderer.shadowMs)
                .append(" shadowDraws=").append(renderer.shadowDraws)
                .append(" shadowTris=").append(renderer.shadowTris)
                .append(" music=").append(audio == null ? "-" : audio.currentTrack())
                .append(" ambience=").append(audio == null ? "-" : audio.currentAmbience())
                .append(" vitals=").append((int) playerVitals.health).append("/").append((int) playerVitals.baseHealth)
                .append(",").append((int) playerVitals.magicka).append("/").append((int) playerVitals.baseMagicka)
                .append(",").append((int) playerVitals.fatigue).append("/").append((int) playerVitals.baseFatigue);
            snapshotBuf.append(" spell=").append(knownSpells.getSelectedSpell());
            String bountyToken = io.github.jvmmw.actor.CrimeRules.bountyLine(
                playerStats.getBounty());
            if (!bountyToken.isEmpty()) {
                snapshotBuf.append(' ').append(bountyToken);
            }
            snapshotBuf.append(" enc=").append(playerNormalizedEncumbrance())
                .append(" spd=").append(playerMoveSpeed(false))
                .append(playerSneaking ? " sneak=1" : " sneak=0");
            snapshotBuf.append(" swing=").append(cellBuilder != null ? cellBuilder.lastSwing() : "-");
            int playerEffects = cellBuilder == null ? 0 : cellBuilder.playerEffectCount();
            if (playerEffects > 0) {
                snapshotBuf.append(" effects=").append(playerEffects);
            }
            if (talkActorId != null) {
                snapshotBuf.append(" talk=").append(talkActorId);
            }
            if (!journalEntries.isEmpty()) {
                snapshotBuf.append(" journal=").append(journalStages.size())
                    .append('/').append(journalEntries.size());
            }
            if (barterActorId != null) {
                snapshotBuf.append(" barter=").append(barterActorId);
            }
            snapshotBuf.append('\n');
            if (loadedCell != null && !loadedCell.interior) {
                snapshotBuf.append("grid=(").append(loadedCell.gridX).append(',').append(loadedCell.gridY).append(")\n");
            }
            CellLighting fog = cellBuilder.lighting;
            snapshotBuf.append("fogDensity=").append(fog.fogDensity)
                .append(" fogStart=").append(fog.fogStart)
                .append(" fogEnd=").append(fog.fogEnd)
                .append(" fogEnabled=").append(fog.fogEnabled)
                .append(" underwater=").append(renderer.fogUnder ? 1 : 0)
                .append(" lights=").append(fog.lights.size())
                .append(" hour=").append(renderer.cycle.hour)
                .append(" day=").append(renderer.cycle.day)
                .append(" glareFade=").append(renderer.cycle.sunVis).append('\n');
            if (renderer.masserState != null) {
                io.github.jvmmw.render.MoonModel.MoonState ms = renderer.masserState;
                snapshotBuf.append(String.format(java.util.Locale.US,
                    "masserPhase=%s phaseInt=%d angle=%.2f alpha=%.3f shadow=%.3f%n",
                    ms.phase, io.github.jvmmw.render.MoonModel.phaseInt(ms.phase),
                    ms.rotationFromHorizon, ms.moonAlpha, ms.shadowBlend));
            }
            if (renderer.secundaState != null) {
                io.github.jvmmw.render.MoonModel.MoonState ss = renderer.secundaState;
                snapshotBuf.append(String.format(java.util.Locale.US,
                    "secundaPhase=%s phaseInt=%d angle=%.2f alpha=%.3f shadow=%.3f%n",
                    ss.phase, io.github.jvmmw.render.MoonModel.phaseInt(ss.phase),
                    ss.rotationFromHorizon, ss.moonAlpha, ss.shadowBlend));
            }
            snapshotBuf.append(String.format(java.util.Locale.US,
                "eyeY=%.3f waterY=%.3f fogUnder=%d shaderUnder=%d camDist=%.1f%n",
                renderer.surfaceEyeY, WaterMesh.HEIGHT,
                renderer.fogUnder ? 1 : 0, renderer.shaderUnder ? 1 : 0, camDist));
            snapshotBuf.append(String.format(java.util.Locale.US,
                "camPos=%.1f,%.1f,%.1f camDir=%.4f,%.4f,%.4f win=%dx%d%n",
                camera == null ? 0f : camera.position.x,
                camera == null ? 0f : camera.position.y,
                camera == null ? 0f : camera.position.z,
                camera == null ? 0f : camera.direction.x,
                camera == null ? 0f : camera.direction.y,
                camera == null ? 0f : camera.direction.z,
                Gdx.graphics.getWidth(), Gdx.graphics.getHeight()));
            if (loadedCell != null && loadedCell.hasSpawn) {
                snapshotBuf.append("spawn inbound tes=(").append(loadedCell.spawnPos[0]).append(',')
                    .append(loadedCell.spawnPos[1]).append(',').append(loadedCell.spawnPos[2]).append(")\n");
            }
            snapshotBuf.append("nav=").append(cellBuilder.navPolys)
                .append(" tiles=").append(cellBuilder.navTiles)
                .append(" src=").append(cellBuilder.navSource)
                .append(" navPath=").append(cellBuilder.navPath)
                .append(" patch=").append(cellBuilder.navPatch).append('\n');
            snapshotBuf.append("nearBodies=")
                .append(BulletWorld.nearBodiesSummary(eye.x, eye.z, tesZ, eye.y)).append('\n');
            snapshotBuf.append("dirLow=").append(BulletWorld.dirBlockSummary(eye.x, eye.z, tesZ + 10f)).append('\n');
            snapshotBuf.append("dirHigh=").append(BulletWorld.dirBlockSummary(eye.x, eye.z, tesZ + 64f)).append('\n');
            snapshotBuf.append("nearActors=").append(cellBuilder.nearActorsSummary()).append('\n');
        } else {
            snapshotBuf.append("bullet=0\n");
        }
        snapshotBuf.append("glError=").append(lastGlError).append('\n');
        if (cellBuilder != null && DebugVars.dumpDiagnostics) {
            snapshotBuf.append("hostile=").append(cellBuilder.hostileSummary()).append('\n');
            snapshotBuf.append("actors:\n").append(cellBuilder.allActorsSummary());
            snapshotBuf.append("unregistered:\n").append(cellBuilder.unregisteredSummary(eye));
            snapshotBuf.append("glErrPass=").append(renderer == null ? "-" : renderer.glErrorPass)
                .append(" glErrCount=").append(renderer == null ? 0 : renderer.glErrCount).append('\n');
        }
        profiler.appendDump(snapshotBuf);
        DebugVars.appendDump(snapshotBuf);
        return snapshotBuf.toString();
    }

    private String posLine() {
        float tesX = eye.x;
        float tesY = -eye.z;
        float tesZ = eye.y - EYE_HEIGHT;
        int gx = LandRecord.cellGrid(tesX);
        int gy = LandRecord.cellGrid(tesY);
        return String.format(java.util.Locale.US,
            "gl=(%.0f,%.0f,%.0f) tes=(%.0f,%.0f,%.0f) grid=(%d,%d) recast=(%d,%d)",
            eye.x, eye.y, eye.z, tesX, tesY, tesZ, gx, gy,
            NavmeshDb.recastTile(tesX), NavmeshDb.recastTile(tesY));
    }

    private void copyPosition() {
        String text = posLine();
        copySnapshot(text);
    }

    private RectStore uiProbeRectStore() {
        return new RectStore() {
            @Override
            public WindowRect load(String screenName) {
                io.github.jvmmw.settings.WindowRectSettings.Window win = uiProbeWindow(screenName);
                if (win != null && settingsStore != null) {
                    io.github.jvmmw.settings.WindowRectSettings.WindowRect rect =
                        io.github.jvmmw.settings.WindowRectSettings.activeRect(
                            io.github.jvmmw.settings.WindowRectSettings.load(settingsStore, win));
                    return new WindowRect(rect.x(), rect.y(), rect.w(), rect.h());
                }
                return null;
            }

            @Override
            public void save(String screenName, WindowRect rect) {
                io.github.jvmmw.settings.WindowRectSettings.Window win = uiProbeWindow(screenName);
                if (win != null) {
                    new WindowRectStore(settingsStore, win).save(screenName, rect);
                }
            }
        };
    }

    private io.github.jvmmw.settings.WindowRectSettings.Window uiProbeWindow(String screenName) {
        return switch (screenName) {
            case "barter" -> io.github.jvmmw.settings.WindowRectSettings.Window.BARTER;
            case "character" -> io.github.jvmmw.settings.WindowRectSettings.Window.STATS;
            case "container" -> io.github.jvmmw.settings.WindowRectSettings.Window.CONTAINER;
            case "dialogue" -> io.github.jvmmw.settings.WindowRectSettings.Window.DIALOGUE;
            case "inventory" -> io.github.jvmmw.settings.WindowRectSettings.Window.INVENTORY;
            case "map" -> io.github.jvmmw.settings.WindowRectSettings.Window.MAP;
            case "settings" -> io.github.jvmmw.settings.WindowRectSettings.Window.SETTINGS;
            case "spelllist" -> io.github.jvmmw.settings.WindowRectSettings.Window.SPELLS;
            default -> null;
        };
    }

    private void writeSnapshotFile(String text) {
        writeSnapshotFile(text, "debug-snapshot.txt");
    }

    private void writeSnapshotFile(String text, String name) {
        try {
            Path out = Path.of("build/" + name);
            Files.createDirectories(out.getParent());
            Files.writeString(out, text);
        } catch (Exception e) {
            Gdx.app.error("JVM-MW", "snapshot write failed", e);
        }
    }

    private static void copySnapshot(String text) {
        try {
            Gdx.app.getClipboard().setContents(text);
        } catch (Exception e) {
            try {
                Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(text), null);
            } catch (Exception e2) {
                Gdx.app.error("JVM-MW", "snapshot clipboard failed", e2);
            }
        }
    }

    /** PrintScreen: save the last presented frame as a PNG under screenshots/. */
    private void saveScreenshotPng() {
        try {
            com.badlogic.gdx.graphics.Pixmap pm = com.badlogic.gdx.graphics.Pixmap.createFromFrameBuffer(
                0, 0, Gdx.graphics.getWidth(), Gdx.graphics.getHeight());
            int w = pm.getWidth();
            int h = pm.getHeight();
            byte[] src = new byte[w * h * 4];
            pm.getPixels().duplicate().get(src);
            byte[] flipped = new byte[src.length];
            int rowBytes = w * 4;
            for (int y = 0; y < h; y++) {
                System.arraycopy(src, (h - 1 - y) * rowBytes, flipped, y * rowBytes, rowBytes);
            }
            com.badlogic.gdx.graphics.Pixmap upright =
                new com.badlogic.gdx.graphics.Pixmap(w, h, com.badlogic.gdx.graphics.Pixmap.Format.RGBA8888);
            upright.getPixels().put(flipped);
            String stamp = java.time.LocalDateTime.now()
                .format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
            String fileName = "screenshot-" + stamp + ".png";
            com.badlogic.gdx.files.FileHandle out = Gdx.files.local("screenshots/" + fileName);
            out.parent().mkdirs();
            com.badlogic.gdx.graphics.PixmapIO.writePNG(out, upright);
            upright.dispose();
            pm.dispose();
            Gdx.app.log("JVM-MW", "screenshot -> " + out.path());
            // Filename only, applied next frame (pendingScreenshotClipboard):
            // setting it on the key frame races the OS screen-capture
            // clipboard entry, which left the paste holding the image
            // (and a full path) instead of just the name.
            pendingScreenshotClipboard = "screenshot-" + stamp;
        } catch (Exception e) {
            Gdx.app.error("JVM-MW", "screenshot fail", e);
        }
    }

    /** Shot mode: once the cell is ready, wait the requested span, dump F3, and exit. */
    private void tickShot() {
        if (!shotMode || shotDone) {
            return;
        }
        // Probe harness: -Djvmmw.debug.forceDrawn plays the worn ranged
        // weapon's draw pose once, so FP arms pose into frame.
        if (System.getProperty("jvmmw.debug.forceDrawn") != null && !forceDrawnDone
                && cellBuilder != null && loadedCell != null && !isLoading()) {
            forceDrawnDone = true;
            for (EsmObject worn : wornObjects().values()) {
                if (worn != null && "WEAP".equals(worn.rec)) {
                    cellBuilder.playerRangedAnim(worn, false);
                    break;
                }
            }
        }
        // Probe harness: -Djvmmw.debug.forceFp forces first person in
        // shot/shotseq even when the loaded save is third person.
        if (System.getProperty("jvmmw.debug.forceFp") != null) {
            if (thirdPerson) {
                thirdPerson = false;
                if (cellBuilder != null) {
                    cellBuilder.setFirstPersonActive(true);
                }
            }
        } else if (shotSeq && !thirdPerson) {
            // Shotseq framing assumes third person; a save load may flip FP.
            thirdPerson = true;
            if (cellBuilder != null) {
                cellBuilder.setFirstPersonActive(false);
            }
        }
        long now = System.nanoTime();
        if (shotDeadlineNanos < 0 && cellBuilder != null && loadedCell != null && !isLoading()) {
            shotDeadlineNanos = now + shotWaitNanos;
            // Capture steps on settled frames, not loading frames.
            if (renderer != null) {
                renderer.resetStepLatch();
            }
        }
        boolean due = shotDeadlineNanos >= 0 && now >= shotDeadlineNanos;
        boolean arrived = shotSeq && shotWalk && shotWalkArrived;
        boolean giveUp = shotStartNanos != 0 && now - shotStartNanos >= SHOT_GIVE_UP_NANOS;
        // Hard exit 10s after the cell first became ready, so a wedged step
        // sequence can never hold the probe (or the user) hostage.
        boolean hardDue = shotDeadlineNanos >= 0
            && now - (shotDeadlineNanos - shotWaitNanos) >= 10_000_000_000L;
        if (due || arrived || giveUp || hardDue) {
            if (shotSeq && !giveUp && !hardDue) {
                debugSnapshotTo("shotseq-" + shotStepIndex + ".txt");
                advanceShotStep(now);
                return;
            }
            shotDone = true;
            debugSnapshot();
            Gdx.app.log("JVM-MW", "shot done");
            Gdx.app.exit();
        }
    }

    private void debugSnapshot() {
        String text = snapshotText();
        Gdx.app.log("JVM-MW", "F3\n" + text.trim());
        copySnapshot(text);
        writeSnapshotFile(text);
    }

    private void debugSnapshotTo(String name) {
        String text = snapshotText();
        Gdx.app.log("JVM-MW", "F3\n" + text.trim());
        copySnapshot(text);
        writeSnapshotFile(text, name);
    }

    private void fillSceneCounts() {
        if (sceneCountsFrame++ % 6 == 0) {
        // Full mesh walk only every 60th count: it traverses the whole
        // scene graph, and the value is debug-display data.
        if (sceneCountsFrame % 60 == 0) {
            profiler.meshes = countMeshes(root);
        }
        if (cellBuilder != null) {
            profiler.placed = cellBuilder.placed;
            profiler.npc = cellBuilder.placedNpc;
            profiler.crea = cellBuilder.placedCrea;
            profiler.lights = cellBuilder.lighting.lights.size();
        } else {
            profiler.placed = 0;
            profiler.npc = 0;
            profiler.crea = 0;
            profiler.lights = 0;
        }
        profiler.landTiles = loadedCell != null && !loadedCell.interior ? loadedCell.tiles.size() : 0;
        profiler.groundcoverInstances = 0;
        profiler.groundcoverChunks = 0;
        if (loadedCell != null && !loadedCell.interior && groundcoverStore != null) {
            // Instances/chunks among the loaded tiles only (batch next25).
            for (EsmFile.GridTile tile : loadedCell.tiles) {
                java.util.List<io.github.jvmmw.esm.CellRef> refs = loadedCell.groundcoverByGrid.get(
                    CellSceneBuilder.gridKeyOf(tile.gridX, tile.gridY));
                if (refs != null && !refs.isEmpty()) {
                    profiler.groundcoverChunks++;
                    profiler.groundcoverInstances += refs.size();
                }
            }
        }
        groundcoverSnapshot.instances = profiler.groundcoverInstances;
        groundcoverSnapshot.chunks = profiler.groundcoverChunks;
        groundcoverSnapshot.draws = profiler.lastGroundcoverDraws;
        groundcoverSnapshot.tris = profiler.lastGroundcoverTris;
        GroundcoverProbe.bind(groundcoverSnapshot);
        profiler.texGpu = GpuCache.texGpu();
        profiler.nifGpu = GpuCache.nifGpu();
        }
    }

    private static int countMeshes(SceneNode node) {
        if (node == null) {
            return 0;
        }
        int n = node.skipMeshes ? 0 : node.meshes.size();
        for (SceneNode child : node.children) {
            n += countMeshes(child);
        }
        return n;
    }

    private void updateLookDir() {
        float radYaw = (float) Math.toRadians(yaw);
        float radPitch = (float) Math.toRadians(pitch);
        float cp = (float) Math.cos(radPitch);
        lookDir.set(cp * (float) Math.sin(radYaw), (float) Math.sin(radPitch), cp * (float) Math.cos(radYaw));
    }

    private void handleCamera() {
        boolean modal = uiStack != null && uiStack.modalOpen();
        if (!modal) {
            stage.setKeyboardFocus(null);
        }
        // A catch/restore frame skips the look delta below: the entry
        // delta can still hold outside-window travel from before the
        // warp lands, and applying it after a restore visibly jumps
        // the view for one frame before the next restore fixes it.
        boolean skipLookDelta = false;
        if (bootCatchPending && !modal && windowFocused && !isLoading() && !shotMode) {
            bootCatchPending = false;
            if (recatchCursorIfWorldLook()) {
                skipLookDelta = true;
            }
        }
        if (focusRegainedPending && windowFocused && !shotMode) {
            skipLookDelta = true;
            if (hasSavedLook) {
                yaw = savedLookYaw;
                pitch = savedLookPitch;
            }
            if (recatchCursorIfWorldLook()) {
                focusRegainedPending = false;
            }
        }
        if (!skipLookDelta && !modal && Gdx.input.isCursorCatched() && windowFocused && !isLoading()) {
            yaw -= Gdx.input.getDeltaX() * 0.4f / 3f;
            pitch = Math.max(-89f, Math.min(89f, pitch - Gdx.input.getDeltaY() * 0.4f));
        }
        if (shotMode) {
            if (shotSeq && shotWalk && !shotWalkArrived && cellBuilder != null && !isLoading()) {
                // Walk through the normal Bullet movement, so walls block and slide
                // and the controller handles ground height. A wall that stops the
                // walk ends the step at the seconds cap instead of arriving.
                float dtWalk = Gdx.graphics.getDeltaTime();
                float dx = shotWalkTesX - shotTesX;
                float dz = shotTesY - shotWalkTesY;
                float dist = (float) Math.hypot(dx, dz);
                float stepLen = 240f * dtWalk;
                if (dist <= Math.max(stepLen, 1f)) {
                    shotTesX = shotWalkTesX;
                    shotTesY = shotWalkTesY;
                    shotWalkArrived = true;
                    BulletWorld.lastVx = 0f;
                    BulletWorld.lastVz = 0f;
                } else if (BulletWorld.readyAtGl(shotTesX, -shotTesY)) {
                    float mx = dx / dist * stepLen;
                    float mz = dz / dist * stepLen;
                    if (!BulletWorld.readyAtGl(shotTesX + mx, -shotTesY + mz)) {
                        BulletWorld.noteGateBlock();
                    } else {
                        eye.set(shotTesX, shotTesZ + EYE_HEIGHT, -shotTesY);
                        BulletWorld.move(eye, mx, 0f, mz, dtWalk);
                        shotTesX = eye.x;
                        shotTesY = -eye.z;
                        shotTesZ = eye.y - EYE_HEIGHT;
                    }
                }
            }
            eye.set(shotTesX, shotTesZ + EYE_HEIGHT, -shotTesY);
            yaw = shotYaw;
            pitch = Math.max(-89f, Math.min(89f, shotPitch));
        }
        updateLookDir();
        float dt = Gdx.graphics.getDeltaTime();
        float scroll = modal ? 0f : -scrollAccum * 12f;
        scrollAccum = 0f;
        boolean shift = Gdx.input.isKeyPressed(Input.Keys.SHIFT_LEFT)
            || Gdx.input.isKeyPressed(Input.Keys.SHIFT_RIGHT);
        // Seed the starting outfit and debug weapons as soon as the avatar
        // exists, so carry weight (and the HUD icon) is right from spawn
        // instead of jumping on the first swing's pruneWorn.
        if (!avatarSeeded) {
            pruneWorn();
        }
        // Top speed in units per second (OpenMW npc.cpp:919-960 @ f4bec41);
        // travel mode keeps the old debug scale inside playerMoveSpeed.
        float speed = playerMoveSpeed(shift) * dt;
        float radYaw = (float) Math.toRadians(yaw);
        float radPitch = (float) Math.toRadians(pitch);
        float sin = (float) Math.sin(radYaw);
        float cos = (float) Math.cos(radYaw);
        float dx = lookDir.x * scroll;
        float dy = lookDir.y * scroll;
        float dz = lookDir.z * scroll;
        boolean forward = !modal && (Gdx.input.isKeyPressed(Input.Keys.W) || Gdx.input.isKeyPressed(Input.Keys.UP));
        boolean back = !modal && (Gdx.input.isKeyPressed(Input.Keys.S) || Gdx.input.isKeyPressed(Input.Keys.DOWN));
        boolean right = !modal && (Gdx.input.isKeyPressed(Input.Keys.D) || Gdx.input.isKeyPressed(Input.Keys.RIGHT));
        boolean left = !modal && (Gdx.input.isKeyPressed(Input.Keys.A) || Gdx.input.isKeyPressed(Input.Keys.LEFT));
        if (forward) {
            dx += sin * speed;
            dz += cos * speed;
        }
        if (back) {
            dx -= sin * speed;
            dz -= cos * speed;
        }
        if (right) {
            dx -= cos * speed;
            dz += sin * speed;
        }
        if (left) {
            dx += cos * speed;
            dz -= sin * speed;
        }
        boolean levitating = !DebugVars.travelMode && cellBuilder != null
            && cellBuilder.playerEffectAggregate(MagicRules.EFFECT_LEVITATE) > 0;
        boolean swimmingNow = !DebugVars.travelMode && playerSwimmingFeet();
        // WolfRun loop want (character.cpp:1506-1516 @ f4bec41): player
        // local 2D; empty want stops (transform-off included).
        if (audio != null) {
            String wolfId = io.github.jvmmw.esm.CombatSoundRules.werewolfRunSound(
                playerStats.isWerewolf(),
                shift && (forward || back || left || right) && !playerSneaking
                    && !paralyzedPlayer() && !playerVitals.dead(),
                swimmingNow,
                wornUnits.get(EquipRules.SLOT_CARRIED_RIGHT) == null ? -1 : -3);
            io.github.jvmmw.esm.EsmSound wolfRow = wolfId.isEmpty() || loadedCell == null ? null
                : loadedCell.sounds.get(wolfId.toLowerCase(java.util.Locale.ROOT));
            audio.updateLoop("player",
                wolfRow == null ? ""
                    : io.github.jvmmw.mwscript.SoundExtensions.correctSoundPath(wolfRow.sound),
                wolfRow == null ? 0f : wolfRow.decodedVolume(), 0f);
        }
        // Pitch steers vertical swim (movementsolver.cpp:161-165 @ f4bec41):
        // horizontal keeps cos(pitch) of the WASD speed, dy gains sin(pitch).
        if (swimmingNow && (forward || back)) {
            float fwd = (forward ? speed : 0f) - (back ? speed : 0f);
            float cosP = (float) Math.cos(radPitch);
            dx -= sin * fwd * (1f - cosP);
            dz -= cos * fwd * (1f - cosP);
            dy += SwimRules.pitchVertical(fwd, radPitch);
        }
        if (swimmingNow) {
            // Water current seam: upstream has no current and no data
            // source, so ZERO composes today's displacement exactly.
            var pushed = io.github.jvmmw.actor.WaterCurrentRules.withCurrentDisplacement(
                true, dx, dy, dz, 0f, 0f, 0f, dt);
            dx = pushed.dx();
            dy = pushed.dy();
            dz = pushed.dz();
        }
        boolean spaceDown = !modal && Gdx.input.isKeyPressed(Input.Keys.SPACE);
        boolean jumpStarted = false;
        boolean verticalFree = DebugVars.travelMode || levitating;
        if (spaceDown && verticalFree) {
            dy += speed;
        } else if (spaceDown && !jumpKeyWasDown && BulletWorld.onGround && !swimmingNow) {
            // OpenMW npc.cpp:962-998 @ f4bec41 (getJump) plus
            // physicssystem.cpp:61-90 @ f4bec41 (handleJump fatigue).
            float jumpMag = cellBuilder == null ? 0
                : cellBuilder.playerEffectAggregate(MagicRules.EFFECT_JUMP);
            float enc = playerNormalizedEncumbrance();
            jumpVertical = MovementRules.npcJump(movementGmsts(),
                playerStats.skill(PlayerStats.SKILL_ACROBATICS), jumpMag, enc,
                CombatRules.fatigueTerm(playerVitals.fatigue, playerVitals.baseFatigue),
                shift, paralyzedPlayer(), playerStats.stats().getKnockedDown(), playerVitals.dead());
            if (jumpVertical > 0f) {
                jumpStarted = true;
                jumpFloorY = eye.y - EYE_HEIGHT;
                playerVitals.fatigue = Math.max(0f,
                    playerVitals.fatigue - MovementRules.jumpFatigueLoss(movementGmsts(), enc));
                // OpenMW physicssystem.cpp:71 @ f4bec41: jumping trains Acrobatics.
                playerSkillUsed(PlayerStats.SKILL_ACROBATICS, SkillRules.USE_ACROBATICS_JUMP, 1f);
            }
        }
        jumpKeyWasDown = spaceDown;
        if (jumpVertical > 0f) {
            dy += jumpVertical * dt;
            jumpVertical -= MovementRules.GRAVITY * dt;
            if (jumpVertical <= 0f) {
                jumpVertical = 0f;
                jumpFloorY = Float.NaN;
            }
        }
        // Landing cancels leftover takeoff velocity. The motor reports
        // grounded while the feet are still within step-down tolerance
        // above the floor, so onGround alone would zero the jump one
        // frame after takeoff; require the feet back at the takeoff
        // level instead (and never on the takeoff frame itself).
        if (!jumpStarted && BulletWorld.onGround && !Float.isNaN(jumpFloorY)
                && eye.y - EYE_HEIGHT <= jumpFloorY + 1f) {
            jumpVertical = 0f;
            jumpFloorY = Float.NaN;
        }
        if (!modal && verticalFree && (Gdx.input.isKeyPressed(Input.Keys.CONTROL_LEFT)
            || Gdx.input.isKeyPressed(Input.Keys.CONTROL_RIGHT))) {
            dy -= speed;
        }
        // Sneak stance toggle (character.cpp:2950 isSneaking): Ctrl edges
        // flip the stance outside free-vertical modes, where Ctrl descends.
        boolean sneakKeyDown = !modal && (Gdx.input.isKeyPressed(Input.Keys.CONTROL_LEFT)
            || Gdx.input.isKeyPressed(Input.Keys.CONTROL_RIGHT));
        if (sneakKeyDown && !sneakKeyWasDown && !verticalFree && !swimmingNow && !playerVitals.dead()) {
            playerSneaking = !playerSneaking;
        }
        sneakKeyWasDown = sneakKeyDown;
        if (playerVitals.dead()) {
            playerSneaking = false;
        }
        // OpenMW character.cpp:2133-2153 @ f4bec41: whole seconds moving train
        // Athletics (swimming, or running without sneaking). Debug travel
        // mode never trains.
        if (!modal && !DebugVars.travelMode && (forward || back || left || right)) {
            if (swimmingNow) {
                secondsOfSwimming += dt;
                while (secondsOfSwimming > 1f) {
                    playerSkillUsed(PlayerStats.SKILL_ATHLETICS, SkillRules.USE_ATHLETICS_SWIM_ONE_SECOND, 1f);
                    secondsOfSwimming -= 1f;
                }
            } else if (shift && !playerSneaking) {
                secondsOfRunning += dt;
                while (secondsOfRunning > 1f) {
                    playerSkillUsed(PlayerStats.SKILL_ATHLETICS, SkillRules.USE_ATHLETICS_RUN_ONE_SECOND, 1f);
                    secondsOfRunning -= 1f;
                }
            }
        }
        int moveMask = (forward ? 1 : 0) | (back ? 2 : 0) | (left ? 4 : 0) | (right ? 8 : 0);
        lastMoveLabel = MOVE_LABELS[moveMask];
        lastMoveDx = dx;
        lastMoveDz = dz;
        // Surface breach clamp (movementsolver.cpp:208-214 @ f4bec41):
        // a non-flier below the swim level never rises past it.
        if (swimmingNow && !shotMode) {
            float feetNow = eye.y - EYE_HEIGHT;
            float swimLevelForClamp = loadedCell != null ? loadedCell.waterLevel : -1f;
            boolean clampFlying = levitating || DebugVars.travelMode;
            dy = SwimRules.clampNextFeetZ(feetNow, feetNow + dy,
                SwimRules.swimLevelFeet(swimLevelForClamp, BulletWorld.HEIGHT * 0.5f),
                clampFlying) - feetNow;
        }
        if (!shotMode && cellBuilder != null && !isLoading()) {
            if (BulletWorld.readyAtGl(eye.x, eye.z)) {
                if ((dx != 0f || dz != 0f) && !BulletWorld.readyAtGl(eye.x + dx, eye.z + dz)) {
                    BulletWorld.noteGateBlock();
                    dx = 0f;
                    dz = 0f;
                }
                // Shore exit (batch next24 slice 3, DIFFERS): a surface
                // swimmer in the ledge band gains the old Space swim-up
                // term so the motor step/slide can take over. Guarded
                // off when Space already adds the same term.
                if (dx != 0f || dz != 0f) {
                    float destFloorY = BulletWorld.hitY(eye.x + dx, eye.y + 512f, eye.z + dz);
                    float exitWater = loadedCell != null ? loadedCell.waterLevel : -1f;
                    boolean exitHasWater = loadedCell != null && loadedCell.hasWater;
                    if (!spaceDown && WaterRules.shouldWaterExitBoost(eye.y - EYE_HEIGHT,
                            BulletWorld.HEIGHT * 0.5f, exitWater, exitHasWater, destFloorY,
                            dx, dz, BulletWorld.STEP_UP, BulletWorld.GROUND_OFFSET)) {
                        dy += speed;
                    }
                }
                PerfTrace.begin("player.move");
                BulletWorld.move(eye, dx, dy, dz, dt, swimmingNow ? 0f : 1f);
                PerfTrace.end();
            }
        } else {
            eye.add(dx, dy, dz);
        }
        // Fall tracking (creaturestats.cpp:377-395 addToFallHeight/land):
        // accumulate descent while airborne, land on ground contact.
        float feetY = eye.y - EYE_HEIGHT;
        if (!Float.isNaN(prevFeetY) && !BulletWorld.onGround && prevFeetY > feetY) {
            fallAccum += prevFeetY - feetY;
        }
        prevFeetY = feetY;
        if (BulletWorld.onGround && fallAccum > 0f) {
            if (!swimmingNow && !levitating && !DebugVars.travelMode) {
                applyFallDamage(fallAccum);
            }
            fallAccum = 0f;
        }
    }

    /** Landing damage (character.cpp:2237-2273 @ f4bec41): fatigue-softened, Acrobatics use on a survived fall. */
    private void applyFallDamage(float height) {
        float jumpBonus = cellBuilder == null ? 0
            : cellBuilder.playerEffectAggregate(MagicRules.EFFECT_JUMP);
        int acro = playerStats.skill(PlayerStats.SKILL_ACROBATICS);
        float lost = MovementRules.fallDamage(movementGmsts(), height, acro, jumpBonus);
        if (lost <= 0f) {
            return;
        }
        double fatigueTerm = CombatRules.fatigueTerm(playerVitals.fatigue, playerVitals.baseFatigue);
        playerVitals.damage((float) (lost * (1.0 - 0.25 * fatigueTerm)));
        if (lost <= acro * fatigueTerm) {
            playerSkillUsed(PlayerStats.SKILL_ACROBATICS, SkillRules.USE_ACROBATICS_FALL, 1f);
        } else {
            // OpenMW character.cpp:2263-2267 @ f4bec41: harder falls knock down.
            playerStats.stats().setKnockedDown(io.github.jvmmw.actor.ActorStats.KNOCKDOWN_SECONDS);
        }
    }

    @Override
    public void resize(int width, int height) {
        if (avatarPreview) {
            return;
        }
        camera.viewportWidth = width;
        camera.viewportHeight = height;
        camera.update();
        stage.getViewport().update(width, height, true);
        layoutHud();
        if (hud != null) {
            hud.onResize(stage.getWidth(), stage.getHeight());
        }
        if (!uiPreview) {
            float sw = stage.getWidth();
            float sh = stage.getHeight();
            if (loot != null) {
                loot.onResize(sw, sh);
            }
            if (inventory != null) {
                inventory.onResize(sw, sh);
            }
            if (character != null) {
                character.onResize(sw, sh);
            }
            if (dialogue != null) {
                dialogue.onResize(sw, sh);
            }
            if (journal != null) {
                journal.onResize(sw, sh);
            }
            if (book != null) {
                book.onResize(sw, sh);
            }
            if (barter != null) {
                barter.onResize(sw, sh);
            }
            if (spellList != null) {
                spellList.onResize(sw, sh);
            }
            if (mapScreen != null) {
                mapScreen.onResize(sw, sh);
            }
            if (mainMenuScreen != null) {
                mainMenuScreen.onResize(sw, sh);
            }
            if (loadingScreen != null) {
                loadingScreen.onResize(sw, sh);
            }
            if (saveGameScreen != null) {
                saveGameScreen.onResize(sw, sh);
            }
            if (settingsScreen != null) {
                settingsScreen.onResize(sw, sh);
            }
            if (messageBoxLayer != null) {
                messageBoxLayer.onResize(sw, sh);
            }
            // Chargen/service screens on the stack (push hook covers
            // pushes; this covers the screen already open at resize).
            if (uiStack != null && uiStack.topScreen() != null) {
                dispatchScreenResize(uiStack.topScreen(), sw, sh);
            }
        }
    }

    @Override
    public void pause() {
        recordSavedLook();
        if (Gdx.input != null) {
            Gdx.input.setCursorCatched(false);
        }
    }

    @Override
    public void resume() {
        focusRegainedPending = true;
    }

    @Override
    public void dispose() {
        if (mapScreen != null) {
            mapScreen.disposeTextures();
        }
        if (hud != null) {
            hud.dispose();
            hud = null;
        }
        if (audio != null) {
            audio.dispose();
            audio = null;
        }
        if (luaHost != null) {
            try {
                luaHost.dispose();
            } catch (Throwable ignored) {
            }
            luaHost = null;
            luaHandles = null;
        }
        if (builder != null) {
            builder.dispose();
        }
        if (cellBuilder != null) {
            cellBuilder.dispose();
        }
        if (walkBuilder != null) {
            walkBuilder.dispose();
            walkBuilder = null;
        }
        BulletWorld.disposeWorld();
        BulletWorld.disposeInterned();
        actorsPathsGl.detach();
        recastMeshGl.detach();
        if (renderer != null) {
            renderer.dispose();
        }
        if (loaderTexture != null) {
            loaderTexture.dispose();
            loaderTexture = null;
        }
        if (stage != null) {
            stage.dispose();
        }
        if (skin != null) {
            skin.dispose();
        }
    }
}
