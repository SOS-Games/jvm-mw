# Wire spec: font measurer + book infrastructure

Area: `MwFont`-backed glyph measurer for `BookTypeset` / `BookFormatter`,
retained named fonts with `Journalbook ` variants, GUI font-size source,
and the `WINDOWS_1251` selection point. Audit only; no Java was edited.

OpenMW pin: `f4bec41444214a7903bebd178389ca22ca13f646` (`openmw-0.51.0`),
verified with `git rev-parse HEAD` in `D:\coding\morrowind\openmw`.
All OpenMW citations are `<file>:<start>-<end> @ f4bec41`.
Prior rows: `mwgui_batch_plan.md` §9 (`ui/GameFonts.java` / `ui/MwFont.java`,
`[jrnl-8]`, risk R1) and `stage3_wiring_needs.md` §3 + §5.5.

## Scope and counting rule

Inventoried in full: `apps/openmw/mwgui/bookpage.cpp` (typesetter,
measure, paginate, and the `PageDisplay` rendering half),
`apps/openmw/mwgui/formatting.cpp` measure/paginate half (parser excluded;
`esm/BookTextParser.java` already ports it), the glyph-producing half of
`components/fontloader/fontloader.cpp`, the font-sizing slice of
`apps/openmw/mwgui/journalbooks.cpp` + `journalwindow.cpp`.
Remaining `journalwindow.cpp` screen functions are covered by
`mwgui_journal_dialogue.md` and are not re-counted here.
MyGUI itself (`IFont`, `FontManager`, `EditBox`/`EditText`) is an external
dependency not vendored in the OpenMW tree; rows depending on it say so.
Status is strict: `PORTED` only when Java behaviour matches including
side effects. `PARTIAL` = logic exists but backing surface or a side
effect differs. `MISSING` = no Java implementation. `SKIPPED` = replaced
by the libGDX stack or dead upstream, with reason.

Totals: 113 rows = PORTED 31 / PARTIAL 38 / MISSING 13 / SKIPPED 31.

## 1+2. Mechanical inventory and status ledger

### 1a. `apps/openmw/mwgui/bookpage.cpp` — typesetter core (32 rows)

| OpenMW function | Lines @ f4bec41 | Java location | Status |
| --- | --- | --- | --- |
| `getGlyphInfo` (anon) | `mwgui/bookpage.cpp:17-30` | `esm/BookTypeset.java:35-41` (interface only) | MISSING — scale `defaultHeight/guiFontSize`, per-field divide; no impl |
| `ucsLineBreak` | `mwgui/bookpage.cpp:32-35` | `esm/BookTypeset.java:721-723` | PORTED |
| `ucsCarriageReturn` | `mwgui/bookpage.cpp:37-40` | `esm/BookTypeset.java:726-728` | PORTED |
| `ucsSpace` | `mwgui/bookpage.cpp:44-71` | `esm/BookTypeset.java:733-758` | PORTED — U+00A0 excluded both sides |
| `ucsBreakingSpace` | `mwgui/bookpage.cpp:76-100` | `esm/BookTypeset.java:763-785` | PORTED — U+00A0/U+202F/U+FEFF/U+2007 excluded |
| `StyleImpl::match(IFont*)` | `mwgui/bookpage.cpp:126-131` | `esm/BookTypeset.java:140-143` | PARTIAL — compares resource name, not font pointer |
| `StyleImpl::match(string_view)` | `mwgui/bookpage.cpp:133-139` | `esm/BookTypeset.java:140-143` | PORTED |
| `StyleImpl::partialMatch` | `mwgui/bookpage.cpp:141-146` | `esm/BookTypeset.java:146-150` | PORTED |
| `TypesetBookImpl::setColour` | `mwgui/bookpage.cpp:181-191` | `esm/BookTypeset.java:191-202` | PORTED |
| `TypesetBookImpl::addContent` | `mwgui/bookpage.cpp:195-203` | `esm/BookTypeset.java:705-709` | PORTED |
| `TypesetBookImpl::pageCount` | `mwgui/bookpage.cpp:205` | `esm/BookTypeset.java:178-180` | PORTED |
| `TypesetBookImpl::getSize` | `mwgui/bookpage.cpp:207-210` | `esm/BookTypeset.java:184-186` | PORTED |
| `visitRuns(top,bottom,font)` | `mwgui/bookpage.cpp:212-230` | `esm/BookTypeset.java:212-228` | PORTED — font pointer → name compare |
| `visitRuns(top,bottom)` | `mwgui/bookpage.cpp:232-236` | `esm/BookTypeset.java:231-233` | PORTED |
| `hitTestWithMargin` | `mwgui/bookpage.cpp:239-264` | `esm/BookTypeset.java:261-284` | PORTED — margin 10, order top/bottom/left/right |
| `hitTest` | `mwgui/bookpage.cpp:266-293` | `esm/BookTypeset.java:236-256` | PORTED |
| `affectedFont` | `mwgui/bookpage.cpp:295-301` | `esm/BookTypeset.java:288-295` | PARTIAL — returns name, not `IFont*`; sole caller is SKIPPED rendering |
| `Typesetter` ctor | `mwgui/bookpage.cpp:339-349` | `esm/BookTypeset.java:335-341` | PARTIAL — measurer/resolver/default-font injected, none supplied in prod |
| `Typesetter::createStyle` | `mwgui/bookpage.cpp:353-380` | `esm/BookTypeset.java:352-378` | PARTIAL — logic ported; `FontResolver.exists` backing MISSING, throw type adapted |
| `Typesetter::createHotStyle` | `mwgui/bookpage.cpp:382-401` | `esm/BookTypeset.java:386-403` | PORTED |
| `write(style,text)` | `mwgui/bookpage.cpp:403-408` | `esm/BookTypeset.java:406-409` | PORTED |
| `Typesetter::addContent` | `mwgui/bookpage.cpp:410-420` | `esm/BookTypeset.java:416-423` | PORTED |
| `Typesetter::selectContent` | `mwgui/bookpage.cpp:422-427` | `esm/BookTypeset.java:426-429` | PORTED |
| `write(style,begin,end)` | `mwgui/bookpage.cpp:429-439` | `esm/BookTypeset.java:433-441` | PARTIAL — asserts → exceptions; byte offsets → char indices |
| `lineBreak(margin)` | `mwgui/bookpage.cpp:441-449` | `esm/BookTypeset.java:449-453` | PORTED (release semantics; `assert(margin==0)` dropped) |
| `sectionBreak(margin)` | `mwgui/bookpage.cpp:451-464` | `esm/BookTypeset.java:460-470` | PORTED |
| `setSectionAlignment` | `mwgui/bookpage.cpp:466-473` | `esm/BookTypeset.java:473-479` | PORTED |
| `complete()` paginate | `mwgui/bookpage.cpp:475-576` | `esm/BookTypeset.java:487-558` | PORTED — incl. same split-loop stall upstream has |
| `writeImpl` | `mwgui/bookpage.cpp:578-627` | `esm/BookTypeset.java:563-609` | PARTIAL — tokenising ported; advance source MISSING |
| `add_partial_text` | `mwgui/bookpage.cpp:629-676` | `esm/BookTypeset.java:615-652` | PARTIAL — upstream line pitch is `gui().mFontSize` for every font (`:634`); Java asks measurer per font |
| `appendRun` | `mwgui/bookpage.cpp:678-733` | `esm/BookTypeset.java:655-701` | PORTED — plus content-identity merge check |
| `BookTypesetter::create` | `mwgui/bookpage.cpp:736-739` | `esm/BookTypeset.java:715-718` | PARTIAL — extra measurer/resolver/default params |

Interface rows in `mwgui/bookpage.hpp:19-128` (`TypesetBook`,
`BookTypesetter`, `BookPage` virtuals) map to the impl rows above;
`Alignment` (`bookpage.hpp:46-51`) is `esm/BookTypeset.java:53-63` PORTED.

### 1b. `apps/openmw/mwgui/bookpage.cpp` — rendering half (46 rows)

Java replaces the MyGUI vertex pipeline with libGDX `Label`s positioned at
typeset coordinates (`ui/BookWindowScreen.java:278-295`, journal/dialogue
equivalents). Rows are SKIPPED unless a screen-level equivalent exists.

| OpenMW function | Lines @ f4bec41 | Java location | Status |
| --- | --- | --- | --- |
| `RenderXform` ctor | `mwgui/bookpage.cpp:761-777` | — | SKIPPED — MyGUI clip/pixel-scale transform |
| `RenderXform::clip` | `mwgui/bookpage.cpp:779-809` | — | SKIPPED — vertex rect clipping; libGDX clips actors |
| `RenderXform::operator()` | `mwgui/bookpage.cpp:811-820` | — | SKIPPED — NDC transform |
| `GlyphStream` ctor | `mwgui/bookpage.cpp:834-845` | — | SKIPPED — vertex buffer setup |
| `GlyphStream::end` | `mwgui/bookpage.cpp:849` | — | SKIPPED |
| `GlyphStream::reset` | `mwgui/bookpage.cpp:851-858` | `ui/BookWindowScreen.java:355-372` (colour only) | SKIPPED — vertex colour packing |
| `GlyphStream::emitGlyph` | `mwgui/bookpage.cpp:860-880` | — | MISSING — no glyph emission; cursor formula `(int)(bearingX+advance)` must live in measurer |
| `GlyphStream::emitSpace` | `mwgui/bookpage.cpp:882-888` | — | MISSING — same advance formula, space branch |
| `GlyphStream::quad` | `mwgui/bookpage.cpp:891-899` | — | SKIPPED |
| `GlyphStream::vertex` | `mwgui/bookpage.cpp:901-913` | — | SKIPPED |
| `TextFormat` ctor | `mwgui/bookpage.cpp:932-939` | — | SKIPPED — per-font draw item |
| `TextFormat::createDrawItem(node)` | `mwgui/bookpage.cpp:941-950` | — | SKIPPED |
| `TextFormat::destroyDrawItem(node)` | `mwgui/bookpage.cpp:952-961` | — | SKIPPED |
| `TextFormat::doRender` override | `mwgui/bookpage.cpp:963` | — | SKIPPED |
| `PageDisplay::resetPage` | `mwgui/bookpage.cpp:971-975` | — | SKIPPED — `UiScreen` lifecycle replaces page state |
| `PageDisplay::setPage` | `mwgui/bookpage.cpp:977-981` | — | SKIPPED |
| `PageDisplay::isPageDifferent` | `mwgui/bookpage.cpp:983` | — | SKIPPED |
| `PageDisplay::getAdjustedPos` | `mwgui/bookpage.cpp:985-998` | `ui/DialogueWindowScreen.java:833-866` | PARTIAL — typeset-coord hit mapping exists; no scroll-view margin |
| `PageDisplay` ctor | `mwgui/bookpage.cpp:1016-1024` | — | SKIPPED |
| `dirtyFocusItem` | `mwgui/bookpage.cpp:1026-1037` | `ui/JournalWindowScreen.java:715-724` | PARTIAL — hover recolour via labels; no `RenderItem::outOfDate` |
| `onMouseLostFocus` | `mwgui/bookpage.cpp:1039-1051` | label listeners (journal) | PARTIAL |
| `onMouseMove` | `mwgui/bookpage.cpp:1053-1083` | label listeners (journal) | PARTIAL — no press-state machine parity claimed |
| `onMouseButtonPressed` | `mwgui/bookpage.cpp:1085-1098` | label listeners (journal) | PARTIAL |
| `onMouseButtonReleased` | `mwgui/bookpage.cpp:1100-1120` | `ui/JournalWindowScreen.java:724-760`, `ui/DialogueWindowScreen.java:866-870` | PARTIAL — click dispatch exists; active-colour press state differs |
| `PageDisplay::showPage` | `mwgui/bookpage.cpp:1122-1185` | `ui/BookWindowScreen.java:238-250` | PARTIAL — page groups built eagerly; no per-font `TextFormat` cache |
| `CreateActiveFormat::operator()` | `mwgui/bookpage.cpp:1196-1213` | — | SKIPPED — vertex counting (`printableChars*6`) |
| `createActiveFormats` | `mwgui/bookpage.cpp:1216-1223` | — | SKIPPED |
| `PageDisplay::setVisible` | `mwgui/bookpage.cpp:1225-1245` | — | SKIPPED — widget visibility/input reset |
| `createDrawItem(texture,node)` | `mwgui/bookpage.cpp:1247-1253` | — | SKIPPED |
| `RenderRun::operator()` | `mwgui/bookpage.cpp:1266-1292` | `ui/BookWindowScreen.java:282-292` | PARTIAL — hot/active/normal colour choice + CR-skip/space dispatch; glyphs drawn by `Label`, not `GlyphStream` |
| `doRender(TextFormat&)` | `mwgui/bookpage.cpp:1298-1318` | — | SKIPPED |
| `doRender()` | `mwgui/bookpage.cpp:1322` | — | SKIPPED (intentional no-op upstream too) |
| `_updateView` | `mwgui/bookpage.cpp:1324-1331` | — | SKIPPED |
| `_correctView` | `mwgui/bookpage.cpp:1333-1340` | — | SKIPPED |
| `destroyDrawItem()` | `mwgui/bookpage.cpp:1342-1348` | — | SKIPPED |
| `BookPageImpl` ctor | `mwgui/bookpage.cpp:1355-1358` | — | SKIPPED — widget construction |
| `BookPageImpl::showPage` | `mwgui/bookpage.cpp:1360-1363` | `ui/BookWindowScreen.java:238-250` | PARTIAL |
| `adviseLinkClicked` | `mwgui/bookpage.cpp:1365-1368` | `Listener`/`onTopicLink` (journal) | PARTIAL — callback shape replaced |
| `unadviseLinkClicked` | `mwgui/bookpage.cpp:1370-1373` | nullable listener fields | PARTIAL |
| `setFocusItem` | `mwgui/bookpage.cpp:1375-1379` | hover state (journal) | PARTIAL |
| `initialiseOverride` | `mwgui/bookpage.cpp:1382-1394` | — | SKIPPED — sub-widget lookup; throws if absent upstream |
| `onMouseLostFocus` delegate | `mwgui/bookpage.cpp:1396-1401` | — | PARTIAL (via label listeners) |
| `onMouseMove` delegate | `mwgui/bookpage.cpp:1403` | — | PARTIAL |
| `onMouseButtonPressed` delegate | `mwgui/bookpage.cpp:1405-1408` | — | PARTIAL |
| `onMouseButtonReleased` delegate | `mwgui/bookpage.cpp:1410-1413` | — | PARTIAL |
| `BookPage::registerMyGUIComponents` | `mwgui/bookpage.cpp:1418-1424` | — | SKIPPED — MyGUI factory registration |

Render-critical divergence: `typesetPage` positions each run `Label` at
measurer-computed x/y (`ui/BookWindowScreen.java:290-291`) but the glyphs
inside the label advance by the skin `BitmapFont`
(`ui/BookWindowScreen.java:355-372`), today falling back to the single
`"default"` skin font (`JvmMwApp.java:3860-3866` registers only
`"default"`). Upstream measure and render read the same `IFont` via
`getGlyphInfo`. Until the measurer and the skin font share one metric
table and scale, run boxes and ink disagree (§4, risks).

### 1c. `apps/openmw/mwgui/formatting.cpp` measure/paginate (16 rows)

| OpenMW function | Lines @ f4bec41 | Java location | Status |
| --- | --- | --- | --- |
| `Paginator` (ops inline) | `mwgui/formatting.hpp:87-118` | `esm/BookFormatter.java:30-84` | PORTED |
| `BookFormatter::markupToWidget(w,h)` | `mwgui/formatting.cpp:229-393` | `esm/BookFormatter.java:196-336` | PARTIAL — block logic ported; `BlockMeasurer`/`ImageResolver`/`FaceResolver` backings MISSING; widgets → blocks |
| `BookFormatter::markupToWidget(parent)` | `mwgui/formatting.cpp:395-399` | `ui/BookWindowScreen.java:261` (explicit size) | PARTIAL — overload absent; callers pass page size |
| `resetFontProperties` | `mwgui/formatting.cpp:401-404` | `esm/BookFormatter.java:339-341` | PORTED |
| `handleDiv` | `mwgui/formatting.cpp:406-420` | `esm/BookFormatter.java:345-357` | PORTED |
| `handleFont` | `mwgui/formatting.cpp:422-446` | `esm/BookFormatter.java:361-375` | PARTIAL — `FaceResolver` backing missing; null resolver silently drops `face` (upstream always applies) |
| `GraphicElement` ctor | `mwgui/formatting.cpp:449-454` | — | SKIPPED — widget parent replaced by static `paginate` |
| `GraphicElement::paginate` | `mwgui/formatting.cpp:456-467` | `esm/BookFormatter.java:379-387` | PORTED |
| `GraphicElement::pageSplit` | `mwgui/formatting.cpp:469-472` | `esm/BookFormatter.java:417-419` | PORTED |
| `TextElement` ctor | `mwgui/formatting.cpp:475-495` | `esm/BookFormatter.java:242-252` | PARTIAL — `EditBox` creation → `measurer.textHeight`; height backing MISSING |
| `TextElement::getHeight` | `mwgui/formatting.cpp:497-500` | `esm/BookFormatter.java:248` | PARTIAL — upstream `EditBox::getTextSize().height`; Java delegates to missing `BlockMeasurer` |
| `TextElement::pageSplit` | `mwgui/formatting.cpp:502-526` | `esm/BookFormatter.java:394-412` | PARTIAL — split arithmetic ported; `lineWidths` backing missing; unsigned-wrap case clamped (disclosed in code) |
| `TextElement::currentFontHeight` | `mwgui/formatting.hpp:162` (decl only) | — | SKIPPED — never defined or called upstream |
| `ImageElement` ctor | `mwgui/formatting.cpp:529-548` | `esm/BookFormatter.java:303-312`, `:424-434` | PARTIAL — `ImageBox` → `ImageBlock`; left calc ported; texture backing is integrator `ImageProvider` |
| `ImageElement::getHeight` | `mwgui/formatting.cpp:550-553` | `esm/BookFormatter.java:310` | PORTED |
| `ImageElement::pageSplit` | `mwgui/formatting.cpp:555-561` | `esm/BookFormatter.java:416-421` | PORTED |

`TextStyle`/`BlockStyle` defaults (`mwgui/formatting.hpp:13-35`) are
`esm/BookFormatter.java:94-103` PORTED (font `"Journalbook DefaultFont"`,
size 16, colour black, align left|top → `LEFT`).

### 1d. `components/fontloader/fontloader.cpp` — glyph production (13 rows)

| OpenMW function | Lines @ f4bec41 | Java location | Status |
| --- | --- | --- | --- |
| `getProperty` (anon) | `fontloader/fontloader.cpp:33-47` | — | SKIPPED — MyGUI XML helper |
| `getBookSize` (anon) | `fontloader/fontloader.cpp:49-70` | — | MISSING — `JournalBooks` layer size for TTF `bookScale`; no TTF path |
| `utf8ToUnicode` (anon) | `fontloader/fontloader.cpp:72-122` | — | MISSING — no byte→Unicode map; `EsmReader` decodes text only |
| `mapUtf8Char` (anon, Polish hack) | `fontloader/fontloader.cpp:125-198` | — | MISSING |
| `getUnicode` (anon) | `fontloader/fontloader.cpp:203-215` | — | MISSING |
| `fail` (anon) | `fontloader/fontloader.cpp:217-224` | `ui/MwFont.java:48-81` (throws instead) | PARTIAL — no file/offset message; header ints unchecked |
| `FontLoader` ctor | `fontloader/fontloader.cpp:230-245` | — | MISSING — no loader class; `WINDOWS_1252`→`CP437` font-encoding remap absent |
| `loadFonts` | `fontloader/fontloader.cpp:247-269` | `ui/GameFonts.java:34-74` (hardcoded) | MISSING — `DefaultFont`/`ScrollFont`/`MonoFont` ids, Fallback `Fonts_Font_0/_2`, `MysticCards`/`DemonicLetters` TTF fallbacks |
| `loadFont` | `fontloader/fontloader.cpp:271-294` | `ui/GameFonts.java:58-74` | MISSING — `fonts/<name>.fnt` then `.omwfont` VFS lookup; Java hardcodes `magic_cards_regular` |
| `loadTrueTypeFont` | `fontloader/fontloader.cpp:296-386` | — | MISSING — `.omwfont` path: `Resolution`/`Size=guiFontSize`, `bookScale`, `Journalbook ` variant at book resolution |
| `loadBitmapFont` | `fontloader/fontloader.cpp:408-700` | `ui/MwFont.java:48-148` | PARTIAL — header/glyph/tex fields ported; encoding map, fallback/omitted glyphs, `Journalbook ` registration, partial-tex warning missing |
| `overrideLineHeight` | `fontloader/fontloader.cpp:702-728` | — | MISSING — sets `HeightLine = guiFontSize+2`; candidate pitch for `BlockMeasurer.textHeight` (see §4) |
| `getFontForFace` | `fontloader/fontloader.cpp:730-736` | `esm/BookFormatter.java:126-128` (interface) | MISSING impl — `daedric`→`ScrollFont` else `DefaultFont`; one-liner in new file |

### 1e. Journal font-sizing slice (6 rows)

| OpenMW function | Lines @ f4bec41 | Java location | Status |
| --- | --- | --- | --- |
| `getCyrillicIndexPageCount` | `mwgui/journalbooks.cpp:151-156` | `esm/JournalBooks.java:71-73` | PORTED — `guiFontSize < 18 ? 2 : 3`; source tracked in §2 |
| `JournalBooks::createTypesetter` | `mwgui/journalbooks.cpp:314-318` | `esm/JournalBooks.java:64-66` | PARTIAL — 240×320 ported; measurer backing missing |
| `createLatinJournalIndex` | `mwgui/journalbooks.cpp:232-265` | `esm/JournalBooks.java:131-148` | PARTIAL — 92×260, 2×13 ported; backing via `createStyle` |
| `createCyrillicJournalIndex` | `mwgui/journalbooks.cpp:267-312` | `esm/JournalBooks.java:154-176` | PARTIAL — 92×260, skip U+042A/U+042C ported; `guiFontSize` source missing |
| `JournalWindowImpl` ctor (index slice) | `mwgui/journalwindow.cpp:223-227` | `ui/JournalWindowScreen.java:515`, `:575` | PARTIAL — `indexPagesCount` consumed; `mIndexRowCount` controller slice has no Java consumer yet |
| `notifyOptions` (column slice) | `mwgui/journalwindow.cpp:471-492` | `ui/JournalWindowScreen.java:508-531` | PARTIAL — 2-vs-3 index pages shown from `books.indexPagesCount()` |

## 2. GMST / settings / ESM fields / constants touched

No GMST (`f*`/`i*`/`s*`) is read by any inventoried measurer path.
Window-manager text colours and the `ScalingLayer` book scale enter only
through the TTF branch and `handleFont`, noted below.

| Name | OpenMW use @ f4bec41 | Java presence |
| --- | --- | --- |
| GUI `font size` (`Settings::gui().mFontSize`, clamp 12–18, default 16) | `settings/categories/gui.hpp:22`; `files/settings-default.cfg:192`; scale `mwgui/bookpage.cpp:22`, line pitch `:634`, `mwgui/formatting.cpp:505`, Cyrillic threshold `mwgui/journalbooks.cpp:155`, TTF `Size` `fontloader/fontloader.cpp:364`, `HeightLine` `:720` | MISSING as a store. `esm/JournalBooks.java:31,43` takes `guiFontSize` param; no prod supplier. `ui/GameFonts.java:42,67` hardcodes 16/+2. First slice: settings store or `DebugVars` knob; clamped 12–18 upstream |
| Fallback `Fonts_Font_0` (DefaultFont file) | `fontloader/fontloader.cpp:253`; shipped default `MysticCards` (`files/openmw.cfg:68`), Morrowind installs set `magic_cards_regular` (`docs/source/reference/modding/font.rst:29`) | MISSING — no Fallback store; `ui/GameFonts.java:60` hardcodes `magic_cards_regular`, candidates `:21-28` |
| Fallback `Fonts_Font_2` (ScrollFont file) | `fontloader/fontloader.cpp:254`; default `DemonicLetters` (`files/openmw.cfg:70`), installs set `daedric_font` (`font.rst:30`) | MISSING — no `ScrollFont` retained at all |
| Fallback `Fonts_Font_1` | unused for books (`font.rst:13`); `MonoFont` is hardcoded `DejaVuLGCSansMono` (`fontloader.cpp:259`) | MISSING; out of measurer scope except registry completeness |
| Encoding `win1250/win1251/win1252` (CLI/config `encoding`) | `apps/openmw/main.cpp:78-80` → `toutf8/toutf8.cpp:361-372`; `WINDOWS_1252`→`CP437` for fonts (`fontloader.cpp:235-238`); Russian test `mwgui/journalbooks.cpp:224`, `mwgui/journalwindow.cpp:225` | MISSING — `esm/EsmReader.java:253` fixed `ISO_8859_1`; `esm/JournalBooks.java:30` `russian` boolean has no supplier |
| `ToUTF8::FromType` (1250/1251/1252/CP437) | `toutf8/toutf8.hpp:13-21` | MISSING — no Java enum/tables (new file in §5) |
| ESM string bytes (book text, names) | decoded via the selected encoding before typesetting (engine-wide) | `esm/EsmReader.java:243-254` ISO-8859-1 only; Cyrillic bytes become Latin-1 codepoints — wrong glyphs even if fonts load |
| `.fnt` header `fontSize`, glyph `width/kerningLeft/kerningRight/ascent` | `fontloader/fontloader.cpp:412-441`, `:642-648` (`advance=width+kerningRight`, `bearingY=fontSize-ascent`) | PRESENT raw: `ui/MwFont.java:26-43,61-79`; build rounds them (`:120-139`) — see §3 delta |
| Journal/book page sizes 240×320, index 92×260 | `mwgui/journalbooks.cpp:234,269,317` | PORTED `esm/JournalBooks.java:65,132,155` |
| Section-break margin 30; Cyrillic threshold 18; hit margin 10; inline image 50×50; `TextStyle` size 16 | `mwgui/journalbooks.cpp:87,115,155,278`; `mwgui/bookpage.cpp:245`; `mwgui/formatting.cpp:345,349`; `mwgui/formatting.hpp:18` | PORTED (same literals in Java counterparts) |
| `journalHeaderColour` (0.60,0,0) | `mwgui/journalbooks.hpp:13` | PORTED `esm/JournalBooks.java:20` |
| `correctBookartPath` (`bookart`/`textures`, `.dds`, `_W_H` suffix retry) | `misc/resourcehelpers.cpp:156-178`, called `mwgui/formatting.cpp:355-356` | MISSING — `esm/BookFormatter.java:118-123` interface only; no impl. `ui/BookWindowScreen.java:53-55` `ImageProvider` also unimplemented in prod |
| `ScalingLayer::getScaleFactor(bookSize)` (TTF book resolution) | `myguiplatform/scalinglayer.cpp:77-86`, `fontloader/fontloader.cpp:312,372-373` | MISSING — only matters if the `.omwfont` branch is built |
| `Interpreter::fixDefinesBook` | `mwgui/formatting.cpp:33-35` | PARTIAL by design — injected `DefinesFixer`, identity default (`esm/BookTextParser.java:13-17`); not a measurer concern |
| Encoding default | `apps/openmw/options.cpp:77` (`win1252`) | MISSING — Java has no encoding option; default the new knob to 1252 |

## 3. Advance contract (the part that must match)

Upstream measure path, `mwgui/bookpage.cpp:17-30,601-613,879`:

```text
rawAdvance = glyph.width + glyph.kerningRight        (float, fontloader.cpp:642)
if rawAdvance == 0 && glyph.width != 0: rawAdvance = FLT_MIN (≈1.17549435e-38f)
scale = font.getDefaultHeight() / guiFontSize        (bitmap: .fnt fontSize, fontloader.cpp:496-498)
contribution(cp) = (int)(rawAdvance/scale + kerningLeft/scale)   // float div per field, trunc toward zero
missing glyph (getGlyphInfo null) → contribution 0, char still consumed
word/space width = sum of per-glyph contributions    (truncation per glyph, never of the sum)
line pitch (typesetter) = guiFontSize for every font (bookpage.cpp:634)
```

Java seams already encode half of this: `Measurer.advance` returns
advance+bearing and 0 for missing (`esm/BookTypeset.java:37`), and
`writeImpl` sums ints (`:586,595`). The impl must therefore:

- retain raw `MwFont.Parsed` floats by font name — never read back the
  rounded BMFont ints from `MwFont.build` (`ui/MwFont.java:120-139`);
- compute with `float` division per component, then `(int)` cast, per
  glyph. The `FLT_MIN` guard matters at integer boundaries:
  `(int)(-3.0f + tiny)` is `-2` in C++ and Java alike, `(int)(-3.0f)` is
  `-3`. Java `Float.MIN_VALUE` (denormal) is the wrong constant; use
  `1.17549435e-38f`;
- return `guiFontSize` from `fontHeight(font)` for every font
  (`esm/BookTypeset.java:636,644` call it per style; upstream `:634`
  ignores the font). `BlockMeasurer.lineHeight()` likewise returns
  `guiFontSize` (`mwgui/formatting.cpp:505`);
- resolve `Journalbook X` and plain `X` to the same retained bitmap font
  (upstream bitmap variants are metric-identical, `fontloader.cpp:693-699`).
  Dialogue styles use the plain name with `useBookFont=false`
  (`mwgui/dialogue.cpp:224,260,288,668` @ f4bec41;
  `ui/DialogueWindowScreen.java:713,763,772,794`), journal styles the
  prefixed name — the resolver must answer for both or `createStyle`
  throws (`esm/BookTypeset.java:367-369`).

`MwFont.build` delta vs `loadBitmapFont` (rendering only; measurer must
bypass it): char id = raw byte index (`ui/MwFont.java:136`) instead of
Unicode via `getUnicode` + fallback table (`fontloader.cpp:520-629,638-679`),
so every codepoint ≥128 (and all Cyrillic) renders the wrong glyph;
glyphs with `w<=0||h<=0` are dropped (`:121-131`) where upstream emits
zero-size codes preserving advance (`:650-665`); indices <32 skipped
(`:113-115`); zero-advance guard becomes `1` (`:132-134`) then scaled by
`BitmapFontData` scale — close to, not equal to, the trunc path; short
`.tex` throws (`:89-91`) where upstream warns and uses partial data
(`fontloader.cpp:466-468`). `GameFonts.tryMagicCards`
(`ui/GameFonts.java:58-74`) parses then discards the `Parsed` — the
retained copy is the missing surface.

Unverified (MyGUI external, do not guess silently):
`BlockMeasurer.textHeight` pitch. Upstream height is
`EditBox::getTextSize().height` after word-wrap at `pageWidth`
(`mwgui/formatting.cpp:480-499`). Candidates: `guiFontSize+2`
(`HeightLine` override, `fontloader.cpp:720`, but that targets layout
roots, not this programmatic `EditBox`), font `defaultHeight`
(`.fnt fontSize` for bitmap), or `guiFontSize` (`pageSplit` pitch `:505`).
Wrap comparison (float-sum vs per-glyph trunc) is likewise internal to
MyGUI `EditText`. Isolate pitch+wrap in `MwFontMeasurer` and settle with
an in-game OpenMW A/B (known book, page height, `font size` 12/16/18)
before claiming formatter PORTED. The typesetter pitch above is verified.

## 4. Implementation (new disjoint files + integrator tasks)

### 4a. New files to create (4, all integrator-owned, no chunk conflicts)

Base: `core/src/main/java/io/github/jvmmw/`.

1. `esm/TextEncoding.java` — `FromType` port (`toutf8/toutf8.hpp:13-21`):
   `WINDOWS_1250/1251/1252`, `CP437` for fonts when data is 1252
   (`fontloader/fontloader.cpp:235-238`); `calculateEncoding`
   (`toutf8/toutf8.cpp:361-372`, default `win1252`,
   `apps/openmw/options.cpp:77`); byte→Unicode tables ported from
   `components/toutf8/toutf8.cpp` (JDK `windows-1251` etc. may help but
   the Polish `mapUtf8Char` hack `fontloader/fontloader.cpp:125-198`
   must be ported literally); `decode(byte[])` for ESM strings.
2. `ui/RetainedFont.java` — one parsed bitmap font retained by name:
   `MwFont.Parsed` + `defaultHeight=Parsed.fontSize`; Unicode→glyph map
   built per encoding (primary `getUnicode` `fontloader.cpp:203-215,638-639`,
   fallback `additional` `fontloader.cpp:520-629`, `omitted` `:539,554,557,572`,
   zero-size `Selected`/`SelectedBack` `:668-679`); §3 `advance(cp)`.
   No BMFont types here.
3. `ui/FontRegistry.java` — loads `DefaultFont`/`ScrollFont` (+
   `Journalbook ` aliases to the same retained font) via the existing
   VFS (`resource/TestData.java:103` `readBytes`): `fonts/<Fallback_0>.fnt`
   + `.tex` (atlas name from `Parsed.texName`, as
   `ui/GameFonts.java:62-63`); builds Unicode-id BMFonts for the skin
   (register under both plain and `Journalbook ` names so
   `ui/BookWindowScreen.java:357` hits); `exists(name)` strips the
   prefix; `defaultFontName()` returns `"DefaultFont"` (evidence
   `mwgui/formatting.hpp:17`; `FontManager::getDefaultFont` is MyGUI-external).
4. `ui/MwFontMeasurer.java` — implements `BookTypeset.Measurer`,
   `BookTypeset.FontResolver`, `BookFormatter.BlockMeasurer`,
   `BookFormatter.FaceResolver` over `FontRegistry` + a live
   `guiFontSize` supplier (clamp 12–18): `advance` (§3), `fontHeight`
   and `lineHeight` = `guiFontSize`, `fontForFace` (`fontloader.cpp:730-736`),
   `textHeight`/`lineWidths` = word-wrap replicating §3 unverified pitch
   behind one named constant. Also implement `BookFormatter.ImageResolver`
   here or in registry: `correctBookartPath` (`misc/resourcehelpers.cpp:156-178`:
   `bookart`/`textures` dirs, `.dds`, `_W_H` retry) + VFS `exists`.

### 4b. Integrator tasks on existing files (9)

`ui/MwFont.java`:
- IT-1. `build()` char ids become Unicode via `TextEncoding` (+fallback
  map); emit zero-size glyphs with preserved advance instead of dropping
  (`ui/MwFont.java:113-139` vs `fontloader.cpp:631-679`). Space keeps its
  file advance (drop the `max(1,)` invention at `:130` or disclose it).
- IT-2. Short `.tex` warns and pads instead of throwing (`:89-91`);
  validate header `one==1` ints (`:52-53`, upstream `fontloader.cpp:417-430`).

`ui/GameFonts.java`:
- IT-3. `loadDefault()` delegates to `FontRegistry` `DefaultFont`;
  replace hardcoded `bigger(font,16)` (`:42,46,50-55,67`) with scale
  `guiFontSize/fileFontSize` so skin ink tracks measurer scale.
- IT-4. Stop discarding `Parsed` (`:61-68`): registry retains it before
  `build()`; keep candidate probing only as the no-Fallback-store fallback.

`esm/EsmReader.java`:
- IT-5. Thread `TextEncoding` in; `readString` decodes with it instead
  of fixed ISO-8859-1 (`esm/EsmReader.java:253`). `readName` stays ASCII.

`ui/BookWindowScreen.java`:
- IT-6. Align render with measure: named skin fonts resolve once IT-3
  registers them; `formatterPage` re-wraps with `Label` metrics
  (`:312-317`) — set font scale from the same `guiFontSize/fileFontSize`
  or accept+disclose drift. Supply a prod `ImageProvider`
  (VFS bookart → drawable; null → `[image: …]` caption at `:330` today).

`JvmMwApp.java` (wiring, `buildUi` `:3847` area):
- IT-7. Build `TextEncoding` (default 1252) + `FontRegistry` once at
  startup; register skin fonts under OpenMW names alongside `"default"`.
- IT-8. Pass measurer/resolver/`"DefaultFont"` into `JournalBooks`
  (`russian = encoding==WINDOWS_1251`, `guiFontSize` clamped store value),
  `DialogueWindowScreen` (never null/empty default — `:288` turns null
  into `""` which `createStyle(useBookFont=false)` then rejects), and
  `BookFormatter` (non-null `FaceResolver`; null silently drops `face`).

Settings surface (new store per batch plan §9; first slice may wrap
`debug/DebugVars`):
- IT-9. Add `gui font size` (12–18, default 16) + `encoding`
  (1250/1251/1252, default 1252) knobs; measurer reads size live
  (upstream bitmap scale is live), `JournalBooks` snapshots it at
  construction (upstream ctor-time). Encoding/font changes take effect
  on restart only, matching upstream startup-only font load.

No edits needed: `esm/BookTypeset.java`, `esm/BookFormatter.java`,
`esm/JournalBooks.java` (all seams exist; `fontHeight` contract is
satisfied by the impl returning `guiFontSize`, §3).

### 4c. Sequencing prerequisites

`TextEncoding` + IT-9 knobs → IT-5 decode switch (book text codepoints
must be Unicode before any typeset test means anything) → `RetainedFont`
maps → `FontRegistry` load (needs Fallback names; first slice may keep
today's hardcoded `magic_cards_regular`/`daedric_font` stems) → IT-1/IT-2
BMFont ids → `MwFontMeasurer` → IT-3 skin registration → IT-6/IT-7/IT-8
screen wiring. Risk R1 gate (batch plan §11): journal/book/dialogue
pagination is not done until the real measurer is behind the screens;
today only test fakes exist (`BookTypesetTest.java:26-38`,
`BookFormatterTest.java:19-58`). No prod construction of `JournalBooks`
or `BookFormatter` with a real measurer exists in `core/src/main/java`.

### 4d. Risks and disclosed deviations

- **Measure/render split (highest).** Typesetter boxes come from
  `Measurer`; `Label` ink from BMFont rounded ints + `BitmapFontData`
  scale. Per-glyph `round` vs `trunc` drift accumulates per run and can
  flip page breaks on long lines. Mitigate via IT-3 scale; residual
  drift disclosed, verified only by in-game A/B.
- **Formatter pitch/wrap unverified** (§3): `textHeight` pitch and
  `EditText` wrap comparison are MyGUI-internal. Wrong pitch shifts
  every `BookFormatter` page split while unit tests (fake measurer)
  still pass.
- **TTF `.omwfont` branch missing** (`loadTrueTypeFont` MISSING):
  custom TTF book fonts and `Journalbook` book-resolution scaling
  (`bookScale`, `ScalingLayer`) diverge. Vanilla bitmap data unaffected.
- **Missing-glyph rendering:** upstream draws nothing, zero advance
  (`mwgui/bookpage.cpp:864-865`); libGDX substitutes its missing glyph.
  Measurer (0) matches; ink does not, for unsupported codepoints.
- **`printableChars` byte-vs-char:** upstream counts UTF-8 bytes
  (`mwgui/bookpage.cpp:667`), Java UTF-16 units
  (`esm/BookTypeset.java:645`). Only vertex preallocation upstream;
  Java layout ignores it. No action.
- **Assumed default font name:** `"DefaultFont"` rests on
  `mwgui/formatting.hpp:17`, not on readable MyGUI source. If wrong,
  dialogue plain styles break first (`createStyle` throw) — fail loud,
  not silent.
- **Fallback file selection:** without a Fallback store, installs whose
  `Fonts_Font_0/_2` differ from the hardcoded stems load wrong/no fonts.
  Registry must log the resolved stems like `ui/GameFonts.java:69` does.





