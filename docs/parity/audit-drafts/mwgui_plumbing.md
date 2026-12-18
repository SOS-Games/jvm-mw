# mwgui plumbing audit (function level)

OpenMW pin f4bec41444214a7903bebd178389ca22ca13f646 (read-only). Java inspected: ui/UiStack.java, ui/UiScreen.java, ui/UiScale.java, ui/FrameDrawable.java, ui/TiledDrawable.java, ui/StripDrawable.java, ui/BookScreen.java, ui/CharacterScreen.java, ui/HudScreen.java (bars), ui/MenuTextures.java; app wiring JvmMwApp.java UiStack call sites; tests UiStackTest, UiScaleTest.

Method inventory: regex on ClassName::method at namespace brace depth, false-positive call lines removed, nested-namespace/free helpers added manually (controllers.cpp, keyboardnavigation helpers, textcolours getTextColour, resourceskin resizeSkin, postprocessorhud getTechnique). Every Java PORTED/PARTIAL claim below was verified by opening the Java body.

## windowmanagerimp.cpp (2732 lines)

| OpenMW function | Lines | Java location | Status |
|---|---|---|---|
| WindowManager::WindowManager | L150 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::initUI | L312 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::setNewGame | L551 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::~WindowManager | L567 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::setStore | L603 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::cleanupGarbage | L608 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::enableScene | L614 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::updateConsoleObjectPtr | L631 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::updateVisible | L636 | JvmMwApp.java modalOpen()/isLoading() checks — gap: no single visibility-update pass (HUD bars, cursor, input mode) | PARTIAL |
| WindowManager::setDrowningTimeLeft | L741 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::removeDialog | L746 | - deferred-delete garbage list is C++ lifetime glue; Java GC + UiStack.pop suffices | SKIPPED |
| WindowManager::exitCurrentGuiMode | L755 | ui/UiStack.java:55 handleEscape() — gap: no modal-escape bookkeeping (WindowModal stack, controller overlay refresh) | PARTIAL |
| WindowManager::interactiveMessageBox | L781 | - no blocking dialog loop; no readPressedButton result | MISSING |
| WindowManager::messageBox | L822 | - no message-box dialog anywhere in Java UI | MISSING |
| WindowManager::scheduleMessageBox | L835 | - no scheduled-message queue | MISSING |
| WindowManager::staticMessageBox | L840 | - no persistent static message | MISSING |
| WindowManager::removeStaticMessageBox | L845 | - no persistent static message | MISSING |
| WindowManager::readPressedButton | L850 | - no interactive message box to read | MISSING |
| WindowManager::getGameSettingString | L855 | - no GMST string lookup exposed to UI widgets (tag #{s*} resolution absent) | MISSING |
| WindowManager::updateMap | L865 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::getActiveControllerWindow | L892 | - no gamepad input; no controller-window cycling | MISSING |
| WindowManager::cycleActiveControllerWindow | L922 | - no gamepad input | MISSING |
| WindowManager::reapplyActiveControllerWindow | L949 | - no gamepad input | MISSING |
| WindowManager::setActiveControllerWindow | L967 | - no gamepad input; inventory tabs not switchable | MISSING |
| WindowManager::update | L995 | JvmMwApp.java frame loop — gap: no central dispatch (modals, message boxes, drowning bar, controller windows) | PARTIAL |
| WindowManager::changeCell | L1116 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::setActiveMap | L1145 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::setDrowningBarVisibility | L1151 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::setHMSVisibility | L1156 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::setMinimapVisibility | L1161 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::toggleFogOfWar | L1166 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::setFocusObject | L1172 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::setFocusObjectScreenCoords | L1184 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::toggleFullHelp | L1189 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::getFullHelp | L1194 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::setWeaponVisibility | L1199 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::setSpellVisibility | L1204 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::setSneakVisibility | L1210 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::setDragDrop | L1215 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::setCursorVisible | L1221 | ui/UiStack.java:74/84 catch/releaseCursor — gap: cursor catch only; no visible-cursor toggle or custom cursor image | PARTIAL |
| WindowManager::setCursorActive | L1226 | ui/UiStack.java:84 releaseCursor() — gap: no active/inactive cursor state | PARTIAL |
| WindowManager::onRetrieveTag | L1231 | - no #{setting:...}/fontcolour tag replacement engine | MISSING |
| WindowManager::processChangedSettings | L1292 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::windowResized | L1317 | ui/UiScale.java:20 fitWindow() + screen onResize() — gap: no scaling-factor recompute; existing windows not re-clamped on resize | PARTIAL |
| WindowManager::isWindowVisible | L1363 | ui/UiStack.java:59 modalOpen() + currentName() — gap: boolean only; no per-window query | PARTIAL |
| WindowManager::windowVisibilityChange | L1368 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::windowClosed | L1373 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::onCursorChange | L1378 | - no PointerManager event; cursor never changes by hover target | MISSING |
| WindowManager::pushGuiMode | L1383 | ui/UiStack.java:29 push() | PORTED |
| WindowManager::pushGuiMode | L1388 | ui/UiStack.java:29 push() | PORTED |
| WindowManager::forceLootMode | L1393 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::pushGuiMode | L1398 | ui/UiStack.java:29 push() | PORTED |
| WindowManager::setCullMask | L1456 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::getCullMask | L1466 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::popGuiMode | L1471 | ui/UiStack.java:41 pop() | PORTED |
| WindowManager::removeGuiMode | L1522 | - no Java counterpart found in ui tree | MISSING |
| WindowManager::goToJail | L1543 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::setSelectedSpell | L1549 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::setSelectedEnchantItem | L1560 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::getSelectedEnchantItem | L1571 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::setSelectedWeapon | L1576 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::getSelectedWeapon | L1588 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::unsetSelectedSpell | L1593 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::unsetSelectedWeapon | L1606 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::getMousePosition | L1613 | libGDX stage coords in screens — gap: int overload absent; float overload only implicit via actors | PARTIAL |
| WindowManager::getMousePosition | L1620 | libGDX stage coords in screens — gap: int overload absent; float overload only implicit via actors | PARTIAL |
| WindowManager::getWorldMouseOver | L1630 | - no world-hover query for UI | MISSING |
| WindowManager::getScalingFactor | L1635 | ui/UiScale.java (native size, factor 1) — gap: Settings gui scaling factor ignored by design (pixel-matched stage) | PARTIAL |
| WindowManager::executeInConsole | L1640 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::getGuiModeWindows | L1645 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::getInventoryWindow | L1649 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::getCountDialog | L1653 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::getConfirmationDialog | L1657 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::getHud | L1661 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::getTradeWindow | L1665 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::getPostProcessorHud | L1669 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::useItem | L1674 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::isAllowed | L1680 | - no per-window allow list for inventory sub-windows | MISSING |
| WindowManager::allow | L1685 | - no per-window allow list | MISSING |
| WindowManager::disallowAll | L1698 | - no per-window allow list | MISSING |
| WindowManager::toggleVisible | L1709 | - no GuiWindow visibility toggles (map/inventory/spells/stats) | MISSING |
| WindowManager::forceHide | L1721 | - no force-hide flags | MISSING |
| WindowManager::unsetForceHide | L1727 | - no force-hide flags | MISSING |
| WindowManager::isGuiMode | L1733 | ui/UiStack.java:59 modalOpen() | PORTED |
| WindowManager::isConsoleMode | L1738 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::isPostProcessorHudVisible | L1743 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::isSettingsWindowVisible | L1748 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::isInteractiveMessageBoxActive | L1753 | - no interactive message box | MISSING |
| WindowManager::getMode | L1758 | ui/UiStack.java:68 currentName() (name string, not enum) | PORTED |
| WindowManager::disallowMouse | L1765 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::allowMouse | L1770 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::notifyInputActionBound | L1775 | - no input-action rebinding notifications to UI | MISSING |
| WindowManager::containsMode | L1781 | JvmMwApp.java currentName() string compares — gap: no typed mode list; name-string checks scattered in app | PARTIAL |
| WindowManager::showCrosshair | L1789 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::updateActivatedQuickKey | L1795 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::activateQuickKey | L1800 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::setHudVisibility | L1805 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::getRestEnabled | L1813 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::getPlayerSleeping | L1822 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::wakeUpPlayer | L1827 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::addVisitedLocation | L1832 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::getTranslationDataStorage | L1837 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::changePointer | L1842 | - no named-pointer switching (grab/hand/etc.) | MISSING |
| WindowManager::showSoulgemDialog | L1848 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::updatePlayer | L1854 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::setKeyFocusWidget | L1867 | - no key-focus widget concept (libGDX keyboard focus unused for nav) | MISSING |
| WindowManager::onKeyFocusChanged | L1873 | - no focus-change callback (conditions/help text updates) | MISSING |
| WindowManager::setEnemy | L1900 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::getMessagesCount | L1905 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::getLoadingScreen | L1914 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::getCursorVisible | L1919 | - no Java counterpart found in ui tree | MISSING |
| WindowManager::trackWindow | L1924 | - windows not draggable/trackable; no saved rects | MISSING |
| WindowManager::toggleMaximized | L1942 | - no window maximize (shift-double-click title) | MISSING |
| WindowManager::onWindowChangeCoord | L1962 | - no clamp-on-move callback | MISSING |
| WindowManager::clear | L1988 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::write | L2017 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::readRecord | L2038 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::countSavedGameRecords | L2059 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::isSavingAllowed | L2066 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::playVideo | L2074 | - no video playback (decoder absent) | MISSING |
| WindowManager::sizeVideo | L2148 | - no video widget to size | MISSING |
| WindowManager::exitCurrentModal | L2155 | - UiStack pops top screen but no modal-stack escape semantics | MISSING |
| WindowManager::addCurrentModal | L2167 | ui/UiStack.java:19 modal deque — gap: no WindowModal focus save/restore, no escape-target stack | PARTIAL |
| WindowManager::removeCurrentModal | L2181 | ui/UiStack.java:41 pop() — gap: no focus restore or controller-overlay refresh on close | PARTIAL |
| WindowManager::onVideoKeyPressed | L2208 | - no video widget | MISSING |
| WindowManager::updatePinnedWindows | L2214 | - no pin buttons / pinned inventory sub-windows | MISSING |
| WindowManager::pinWindow | L2243 | - no pin buttons | MISSING |
| WindowManager::fadeScreenIn | L2266 | - no screen fader | MISSING |
| WindowManager::fadeScreenOut | L2273 | - no screen fader | MISSING |
| WindowManager::fadeScreenTo | L2280 | - no screen fader | MISSING |
| WindowManager::setBlindness | L2287 | - no blindness overlay | MISSING |
| WindowManager::activateHitOverlay | L2292 | - no hit fader overlay | MISSING |
| WindowManager::setWerewolfOverlay | L2305 | - no werewolf overlay (no werewolf state in Java) | MISSING |
| WindowManager::onClipboardChanged | L2314 | - no OS clipboard bridge / tag stripping | MISSING |
| WindowManager::onClipboardRequested | L2320 | - no OS clipboard bridge / tag insertion | MISSING |
| WindowManager::toggleConsole | L2332 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::toggleDebugWindow | L2347 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::togglePostProcessorHud | L2352 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::toggleSettingsWindow | L2373 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::cycleSpell | L2388 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::cycleWeapon | L2394 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::playSound | L2400 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::updateSpellWindow | L2409 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::setConsoleSelectedObject | L2415 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::getConsoleSelectedObject | L2420 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::printToConsole | L2425 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::setConsoleMode | L2430 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::getConsoleMode | L2435 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::createCursors | L2440 | - cursor.xml resources never parsed; libGDX default cursor only | MISSING |
| WindowManager::createTextures | L2468 | ui/MenuTextures.java:73 load() — gap: white/black/transparent textures only as needed by screens; no menu-transparency texture | PARTIAL |
| WindowManager::setMenuTransparency | L2505 | - no transparent-texture alpha; screens hardcode fills (HudScreen spellBox) | MISSING |
| WindowManager::addCell | L2520 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::removeCell | L2525 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::writeFog | L2530 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::getTextColours | L2535 | - no TextColours object; screens hardcode colours | MISSING |
| WindowManager::injectKeyPress | L2540 | - no synthetic key injection into focused widget | MISSING |
| WindowManager::injectKeyRelease | L2571 | - no synthetic key release | MISSING |
| WindowManager::GuiModeState::update | L2576 | JvmMwApp.java frame loop — gap: no central dispatch (modals, message boxes, drowning bar, controller windows) | PARTIAL |
| WindowManager::watchActor | L2582 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::getWatchedActor | L2587 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::getVersionDescription | L2592 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::handleScheduledMessageBoxes | L2597 | - no scheduled-message queue | MISSING |
| WindowManager::onDeleteCustomData | L2605 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::asyncPrepareSaveMap | L2611 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::setDisabledByLua | L2616 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::isWindowVisible | L2622 | - overload (string_view): no Lua window-id registry; no-arg overload below is PARTIAL-equivalent via currentName | MISSING |
| WindowManager::getAllWindowIds | L2630 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::getAllowedWindowIds | L2638 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |
| WindowManager::getControllerMenuHeight | L2665 | - no controller overlays | MISSING |
| WindowManager::setControllerTooltipVisible | L2675 | - no gamepad tooltips | MISSING |
| WindowManager::setControllerTooltipEnabled | L2683 | - no gamepad tooltips | MISSING |
| WindowManager::restoreControllerTooltips | L2693 | - no gamepad tooltips | MISSING |
| WindowManager::updateControllerButtonsOverlay | L2700 | - no controller-buttons overlay | MISSING |
| WindowManager::inventoryUpdated | L2727 | - framework/other-chunk glue (see per-chunk audits); not plumbing-owned | SKIPPED |

## windowbase.cpp (224 lines)

| OpenMW function | Lines | Java location | Status |
|---|---|---|---|
| MWGui::wrap | L18 | - pure index-wrap logic; no Java equivalent (proposed ControllerFocus.wrap) | MISSING |
| MWGui::setControllerFocus | L38 | - no controller focus; no Button setStateSelected analogue | MISSING |
| WindowBase::WindowBase | L44 | - MyGUI layout construction glue | SKIPPED |
| WindowBase::onTitleDoubleClicked | L65 | - no draggable title bars / maximize | MISSING |
| WindowBase::onDoubleClick | L71 | - no draggable title bars | MISSING |
| WindowBase::setVisible | L76 | ui/UiStack.java:29/41 (root visible + onEnter/onExit) — gap: no mDisabledByLua gate; visibility not queryable per-window while stacked | PARTIAL |
| WindowBase::isVisible | L88 | ui/UiStack.java:59 modalOpen(), JvmMwApp currentName() — gap: no per-window isVisible query | PARTIAL |
| WindowBase::center | L93 | ui/BookScreen.java:88 onResize(), ui/CharacterScreen.java:84 onResize() — gap: per-screen centering only; no generic WindowBase.center() | PARTIAL |
| WindowBase::clampWindowCoordinates | L107 | ui/UiScale.java:20 fitWindow() — gap: clamps at fit time only; no min-size early-out, no clamp of already-placed windows | PARTIAL |
| WindowModal::WindowModal | L135 | - MyGUI layout construction glue | SKIPPED |
| WindowModal::onOpen | L140 | ui/UiScreen.java:43 onEnter() — gap: no modal focus save/restore (WindowModal), no controller-overlay refresh | PARTIAL |
| WindowModal::onClose | L149 | ui/UiScreen.java:47 onExit() — gap: no modal focus restore | PARTIAL |
| NoDrop::NoDrop | L157 | - drag-and-drop absent in Java | MISSING |
| NoDrop::onFrame | L164 | - NoDrop click-through fade; no drag-and-drop in Java | MISSING |
| NoDrop::setAlpha | L195 | - NoDrop alpha fade; no drag-and-drop in Java | MISSING |
| BookWindowBase::BookWindowBase | L201 | - MyGUI layout construction glue | SKIPPED |
| BookWindowBase::adjustButton | L206 | - BookWindowBase button rescale by requested size; Java buttons fixed-size | MISSING |
| WindowBase::getWidget | L209 | - MyGUI named-widget lookup; Java screens hold actor fields directly | SKIPPED |

## windowpinnablebase.cpp (42 lines)

| OpenMW function | Lines | Java location | Status |
|---|---|---|---|
| WindowPinnableBase::WindowPinnableBase | L7 | - no Java counterpart found in ui tree | MISSING |
| WindowPinnableBase::onPinButtonPressed | L17 | - no Java counterpart found in ui tree | MISSING |
| WindowPinnableBase::setPinned | L32 | - no Java counterpart found in ui tree | MISSING |
| WindowPinnableBase::setPinButtonVisible | L38 | - no Java counterpart found in ui tree | MISSING |

## layout.cpp (80 lines)

| OpenMW function | Lines | Java location | Status |
|---|---|---|---|
| Layout::initialise | L12 | - MyGUI .layout XML loading; Java builds actors in code | SKIPPED |
| Layout::shutdown | L33 | - MyGUI widget destruction glue | SKIPPED |
| Layout::setCoord | L40 | Actor.setPosition/setSize in screens (e.g. BookScreen.placeWindow) — gap: no Layout wrapper; each screen positions directly | PARTIAL |
| Layout::setVisible | L45 | ui/UiStack.java root visibility — gap: no Layout wrapper | PARTIAL |
| Layout::setText | L50 | - no name-based widget lookup; screens set labels directly with hardcoded names | MISSING |
| Layout::setTitle | L57 | - no window caption concept; titles are Labels | MISSING |
| Layout::getWidget | L65 | - MyGUI named-widget lookup; Java holds fields | SKIPPED |

## referenceinterface.cpp (18 lines)

| OpenMW function | Lines | Java location | Status |
|---|---|---|---|
| ReferenceInterface::ReferenceInterface | L5 | - framework glue / other chunk: ReferenceInterface::ReferenceInterface | SKIPPED |
| ReferenceInterface::~ReferenceInterface | L7 | - framework glue / other chunk: ReferenceInterface::~ReferenceInterface | SKIPPED |
| ReferenceInterface::checkReferenceAvailable | L9 | - no count==0 invalidation hook; screens rebuilt on open only | MISSING |

## resourceskin.cpp (83 lines)

| OpenMW function | Lines | Java location | Status |
|---|---|---|---|
| resizeSkin (anonymous-namespace helper) | L11 | - framework glue / other chunk: resizeSkin (anonymous-namespace helper) | SKIPPED |
| AutoSizedResourceSkin::deserialization | L78 | - framework glue / other chunk: AutoSizedResourceSkin::deserialization | SKIPPED |

## textcolours.cpp (36 lines)

| OpenMW function | Lines | Java location | Status |
|---|---|---|---|
| getTextColour (free function) | L9 | - no fontcolour tag resolution | MISSING |
| TextColours::loadColours | L14 | - colours hardcoded per screen; no #{fontcolour_*} tag table | MISSING |

## widgets.cpp (544 lines)

| OpenMW function | Lines | Java location | Status |
|---|---|---|---|
| MWSkill::MWSkill | L30 | - no skill row widget; plain-text sheet lines only | MISSING |
| MWSkill::setSkillId | L36 | - no Java counterpart found in ui tree | MISSING |
| MWSkill::setSkillValue | L42 | - no Java counterpart found in ui tree | MISSING |
| MWSkill::updateWidgets | L48 | ui/CharacterScreen.java:91 vitalsLine/sheetLines (plain text) — gap: MWSkill/MWAttribute only: name+value shown as plain lines; increased/decreased state colours and selection link colour missing. MWSpell/MWSpellEffect updateWidgets are MISSING (see notes) | PARTIAL |
| MWSkill::setStateSelected | L71 | - no Java counterpart found in ui tree | MISSING |
| MWSkill::onClicked | L77 | - no Java counterpart found in ui tree | MISSING |
| MWSkill::~MWSkill | L82 | - empty destructor glue | SKIPPED |
| MWSkill::initialiseOverride | L84 | - MyGUI assignWidget glue | SKIPPED |
| MWAttribute::MWAttribute | L110 | - no attribute row widget | MISSING |
| MWAttribute::setAttributeId | L116 | - no Java counterpart found in ui tree | MISSING |
| MWAttribute::setAttributeValue | L122 | - no Java counterpart found in ui tree | MISSING |
| MWAttribute::onClicked | L128 | - no Java counterpart found in ui tree | MISSING |
| MWAttribute::updateWidgets | L133 | ui/CharacterScreen.java:91 vitalsLine/sheetLines (plain text) — gap: MWSkill/MWAttribute only: name+value shown as plain lines; increased/decreased state colours and selection link colour missing. MWSpell/MWSpellEffect updateWidgets are MISSING (see notes) | PARTIAL |
| MWAttribute::setStateSelected | L162 | - no Java counterpart found in ui tree | MISSING |
| MWAttribute::initialiseOverride | L168 | - MyGUI assignWidget glue | SKIPPED |
| MWSpell::MWSpell | L194 | - no spell-name widget with effect list | MISSING |
| MWSpell::setSpellId | L199 | - no Java counterpart found in ui tree | MISSING |
| MWSpell::createEffectWidgets | L205 | - no Java counterpart found in ui tree | MISSING |
| MWSpell::updateWidgets | L235 | - no spell/effect widget in Java UI; effect-line text composition not ported | MISSING |
| MWSpell::setStateSelected | L249 | - no Java counterpart found in ui tree | MISSING |
| MWSpell::initialiseOverride | L255 | - MyGUI assignWidget glue | SKIPPED |
| MWSpell::~MWSpell | L262 | - empty destructor glue | SKIPPED |
| MWEffectList::MWEffectList | L266 | - no effect-list widget | MISSING |
| MWEffectList::setEffectList | L271 | - no Java counterpart found in ui tree | MISSING |
| MWEffectList::createEffectWidgets | L277 | - no Java counterpart found in ui tree | MISSING |
| MWEffectList::updateWidgets | L320 | - empty updateWidgets body in OpenMW | SKIPPED |
| MWEffectList::initialiseOverride | L322 | - MyGUI assignWidget glue | SKIPPED |
| MWEffectList::~MWEffectList | L327 | - empty destructor glue | SKIPPED |
| MWEffectList::effectListFromESM | L329 | - no Java counterpart found in ui tree | MISSING |
| MWSpellEffect::MWSpellEffect | L350 | - no effect icon+line widget; effect text composition not ported to UI | MISSING |
| MWSpellEffect::setSpellEffect | L357 | - no Java counterpart found in ui tree | MISSING |
| MWSpellEffect::updateWidgets | L363 | - no spell/effect widget in Java UI; effect-line text composition not ported | MISSING |
| MWSpellEffect::~MWSpellEffect | L483 | - empty destructor glue | SKIPPED |
| MWSpellEffect::setStateSelected | L485 | - no Java counterpart found in ui tree | MISSING |
| MWSpellEffect::initialiseOverride | L491 | - MyGUI assignWidget glue | SKIPPED |
| MWDynamicStat::MWDynamicStat | L501 | - HudScreen Bar is private inner class; no reusable dynamic-stat widget | MISSING |
| MWDynamicStat::setValue | L510 | ui/HudScreen.java Bar (health/magicka/fatigue) — gap: bar fill only; no title text or "cur/max" bar text widget | PARTIAL |
| MWDynamicStat::setTitle | L528 | - no Java counterpart found in ui tree | MISSING |
| MWDynamicStat::~MWDynamicStat | L534 | - empty destructor glue | SKIPPED |
| MWDynamicStat::initialiseOverride | L536 | - MyGUI assignWidget glue | SKIPPED |

## keyboardnavigation.cpp (301 lines)

| OpenMW function | Lines | Java location | Status |
|---|---|---|---|
| shouldAcceptKeyFocus (free helper) | L16 | - no Java counterpart found in ui tree | MISSING |
| getKeyFocusWidgets (free helper) | L23 | - no Java counterpart found in ui tree | MISSING |
| KeyboardNavigation::KeyboardNavigation | L43 | - MyGUI WidgetManager unlinker registration glue | SKIPPED |
| KeyboardNavigation::~KeyboardNavigation | L51 | - MyGUI unlinker deregistration glue | SKIPPED |
| KeyboardNavigation::saveFocus | L63 | - no Java counterpart found in ui tree | MISSING |
| KeyboardNavigation::restoreFocus | L76 | - no Java counterpart found in ui tree | MISSING |
| KeyboardNavigation::_unlinkWidget | L87 | - MyGUI unlinker callback glue (Java analogue: clear focus on actor removal, part of proposed KeyboardNavigation) | SKIPPED |
| isRootParent (free helper) | L96 | - no Java counterpart found in ui tree | MISSING |
| KeyboardNavigation::onFrame | L103 | - no Java counterpart found in ui tree | MISSING |
| KeyboardNavigation::setDefaultFocus | L135 | - no Java counterpart found in ui tree | MISSING |
| KeyboardNavigation::setModalWindow | L149 | - no Java counterpart found in ui tree | MISSING |
| KeyboardNavigation::setEnabled | L154 | - no Java counterpart found in ui tree | MISSING |
| KeyboardNavigation::injectKeyPress | L169 | - no Java counterpart found in ui tree | MISSING |
| KeyboardNavigation::switchFocus | L202 | - no Java counterpart found in ui tree | MISSING |
| KeyboardNavigation::selectFirstWidget | L269 | - no Java counterpart found in ui tree | MISSING |
| KeyboardNavigation::accept | L286 | - no Java counterpart found in ui tree | MISSING |

## cursor.cpp (71 lines)

| OpenMW function | Lines | Java location | Status |
|---|---|---|---|
| ResourceImageSetPointerFix::ResourceImageSetPointerFix | L11 | - MyGUI resource glue | SKIPPED |
| ResourceImageSetPointerFix::~ResourceImageSetPointerFix | L17 | - empty destructor glue | SKIPPED |
| ResourceImageSetPointerFix::deserialization | L19 | - no Java counterpart found in ui tree | MISSING |
| ResourceImageSetPointerFix::getRotation | L40 | - no Java counterpart found in ui tree | MISSING |
| ResourceImageSetPointerFix::setImage | L45 | - no Java counterpart found in ui tree | MISSING |
| ResourceImageSetPointerFix::setPosition | L51 | - no Java counterpart found in ui tree | MISSING |
| ResourceImageSetPointerFix::getImageSet | L56 | - no Java counterpart found in ui tree | MISSING |
| ResourceImageSetPointerFix::getHotSpot | L61 | - no Java counterpart found in ui tree | MISSING |
| ResourceImageSetPointerFix::getSize | L66 | - no Java counterpart found in ui tree | MISSING |

## controllers.cpp (19 lines)

| OpenMW function | Lines | Java location | Status |
|---|---|---|---|
| ControllerFollowMouse::prepareItem | L10 | - empty MyGUI controller hook | SKIPPED |
| ControllerFollowMouse::addTime | L12 | - no Java counterpart found in ui tree | MISSING |

## exposedwindow.cpp (24 lines)

| OpenMW function | Lines | Java location | Status |
|---|---|---|---|
| Window::getSkinWidgetsByName | L5 | - framework glue / other chunk: Window::getSkinWidgetsByName | SKIPPED |
| Window::getSkinWidget | L10 | - framework glue / other chunk: Window::getSkinWidget | SKIPPED |

## backgroundimage.cpp (63 lines)

| OpenMW function | Lines | Java location | Status |
|---|---|---|---|
| BackgroundImage::setBackgroundImage | L8 | - no full-screen background-image widget with fixed/stretch modes | MISSING |
| BackgroundImage::adjustSize | L37 | - letterbox aspect-fit math not ported (pure; proposed AspectFit) | MISSING |
| BackgroundImage::setSize | L51 | Actor.setSize in screens — gap: no aspect adjustment on resize | PARTIAL |
| BackgroundImage::setCoord | L57 | Actor.setPosition/setSize in screens — gap: no aspect adjustment on move/resize | PARTIAL |

## screenfader.cpp (217 lines)

| OpenMW function | Lines | Java location | Status |
|---|---|---|---|
| FadeOp::FadeOp | L9 | - no Java counterpart found in ui tree | MISSING |
| FadeOp::isRunning | L20 | - no Java counterpart found in ui tree | MISSING |
| FadeOp::start | L25 | - no Java counterpart found in ui tree | MISSING |
| FadeOp::update | L35 | - no Java counterpart found in ui tree | MISSING |
| FadeOp::finish | L79 | - no Java counterpart found in ui tree | MISSING |
| ScreenFader::ScreenFader | L85 | - no Java counterpart found in ui tree | MISSING |
| ScreenFader::~ScreenFader | L106 | - MyGUI eventFrameStart deregistration glue | SKIPPED |
| ScreenFader::onFrameStart | L118 | - no Java counterpart found in ui tree | MISSING |
| ScreenFader::applyAlpha | L128 | - no Java counterpart found in ui tree | MISSING |
| ScreenFader::fadeIn | L134 | - no Java counterpart found in ui tree | MISSING |
| ScreenFader::fadeOut | L139 | - no Java counterpart found in ui tree | MISSING |
| ScreenFader::fadeTo | L144 | - no Java counterpart found in ui tree | MISSING |
| ScreenFader::clear | L149 | - no Java counterpart found in ui tree | MISSING |
| ScreenFader::setFactor | L155 | - no Java counterpart found in ui tree | MISSING |
| ScreenFader::setRepeat | L161 | - no Java counterpart found in ui tree | MISSING |
| ScreenFader::queue | L166 | - no Java counterpart found in ui tree | MISSING |
| ScreenFader::isEmpty | L181 | - no Java counterpart found in ui tree | MISSING |
| ScreenFader::clearQueue | L186 | - no Java counterpart found in ui tree | MISSING |
| ScreenFader::notifyAlphaChanged | L191 | - no Java counterpart found in ui tree | MISSING |
| ScreenFader::notifyOperationFinished | L204 | - no Java counterpart found in ui tree | MISSING |
| ScreenFader::getCurrentAlpha | L213 | - no Java counterpart found in ui tree | MISSING |

## scrollwindow.cpp (154 lines)

| OpenMW function | Lines | Java location | Status |
|---|---|---|---|
| ScrollWindow::ScrollWindow | L23 | ui/BookScreen.java:37 constructor — gap: pane+Close only; no Take button, no adjustButton scaling, no controller buttons | PARTIAL |
| ScrollWindow::setPtr | L49 | ui/BookScreen.java:74 show() — gap: plain wrapped Label vs BookFormatter markup; no BOOK-type validation, no Take-button visibility by ownership, no key focus to Close | PARTIAL |
| ScrollWindow::onKeyButtonPressed | L85 | - arrow-key scrolling by 40px not ported; libGDX wheel only | MISSING |
| ScrollWindow::setTakeButtonShow | L97 | - no Take button | MISSING |
| ScrollWindow::setInventoryAllowed | L103 | - no Take button | MISSING |
| ScrollWindow::onCloseButtonClicked | L109 | ui/BookScreen.java Listener.onCloseRequest -> UiStack.pop() — gap: equivalent close; no GM_Scroll mode removal | PARTIAL |
| ScrollWindow::onTakeButtonClicked | L114 | - take-from-scroll action not wired (ActionTake equivalent belongs to world chunk) | MISSING |
| ScrollWindow::onClose | L124 | ui/UiScreen.java:47 onExit() via UiStack.pop() — gap: no gamepad-cursor re-enable | PARTIAL |
| ScrollWindow::getControllerButtons | L131 | - no gamepad | MISSING |
| ScrollWindow::onControllerButtonEvent | L140 | - no gamepad | MISSING |

## textinput.cpp (101 lines)

| OpenMW function | Lines | Java location | Status |
|---|---|---|---|
| TextInputDialog::TextInputDialog | L15 | - no Java counterpart found in ui tree | MISSING |
| TextInputDialog::setNextButtonShow | L34 | - no Java counterpart found in ui tree | MISSING |
| TextInputDialog::setTextLabel | L47 | - no Java counterpart found in ui tree | MISSING |
| TextInputDialog::onOpen | L52 | - no Java counterpart found in ui tree | MISSING |
| TextInputDialog::onOkClicked | L61 | - no Java counterpart found in ui tree | MISSING |
| TextInputDialog::onTextAccepted | L72 | - no Java counterpart found in ui tree | MISSING |
| TextInputDialog::getTextInput | L80 | - no Java counterpart found in ui tree | MISSING |
| TextInputDialog::setTextInput | L85 | - no Java counterpart found in ui tree | MISSING |
| TextInputDialog::onControllerButtonEvent | L90 | - no Java counterpart found in ui tree | MISSING |

## videowidget.cpp (119 lines)

| OpenMW function | Lines | Java location | Status |
|---|---|---|---|
| VideoWidget::VideoWidget | L18 | - no Java counterpart found in ui tree | MISSING |
| VideoWidget::~VideoWidget | L25 | - empty (defaulted) destructor glue | SKIPPED |
| VideoWidget::setVFS | L27 | - no Java counterpart found in ui tree | MISSING |
| VideoWidget::playVideo | L32 | - no Java counterpart found in ui tree | MISSING |
| VideoWidget::getVideoWidth | L60 | - no Java counterpart found in ui tree | MISSING |
| VideoWidget::getVideoHeight | L65 | - no Java counterpart found in ui tree | MISSING |
| VideoWidget::update | L70 | - no Java counterpart found in ui tree | MISSING |
| VideoWidget::stop | L75 | - no Java counterpart found in ui tree | MISSING |
| VideoWidget::pause | L80 | - no Java counterpart found in ui tree | MISSING |
| VideoWidget::resume | L85 | - no Java counterpart found in ui tree | MISSING |
| VideoWidget::isPaused | L90 | - no Java counterpart found in ui tree | MISSING |
| VideoWidget::hasAudioStream | L95 | - no Java counterpart found in ui tree | MISSING |
| VideoWidget::autoResize | L100 | - no Java counterpart found in ui tree | MISSING |

## postprocessorhud.cpp (505 lines)

| OpenMW function | Lines | Java location | Status |
|---|---|---|---|
| getTechnique (anonymous-namespace helper) | L39 | - no Java counterpart found in ui tree | MISSING |
| PostProcessorHud::ListWrapper::onKeyButtonPressed | L45 | - no Java counterpart found in ui tree | MISSING |
| PostProcessorHud::PostProcessorHud | L54 | - no Java counterpart found in ui tree | MISSING |
| PostProcessorHud::notifyFilterChanged | L101 | - no Java counterpart found in ui tree | MISSING |
| PostProcessorHud::notifyWindowResize | L106 | - no Java counterpart found in ui tree | MISSING |
| PostProcessorHud::notifyResetButtonClicked | L111 | - no Java counterpart found in ui tree | MISSING |
| PostProcessorHud::notifyListChangePosition | L120 | - no Java counterpart found in ui tree | MISSING |
| PostProcessorHud::toggleTechnique | L133 | - no Java counterpart found in ui tree | MISSING |
| PostProcessorHud::notifyActivatePressed | L156 | - no Java counterpart found in ui tree | MISSING |
| PostProcessorHud::notifyDeactivatePressed | L161 | - no Java counterpart found in ui tree | MISSING |
| PostProcessorHud::moveShader | L166 | - no Java counterpart found in ui tree | MISSING |
| PostProcessorHud::notifyShaderUpPressed | L190 | - no Java counterpart found in ui tree | MISSING |
| PostProcessorHud::notifyShaderDownPressed | L195 | - no Java counterpart found in ui tree | MISSING |
| PostProcessorHud::notifyKeyButtonPressed | L200 | - no Java counterpart found in ui tree | MISSING |
| PostProcessorHud::onOpen | L240 | - no Java counterpart found in ui tree | MISSING |
| PostProcessorHud::onClose | L246 | - no Java counterpart found in ui tree | MISSING |
| PostProcessorHud::layout | L253 | - no Java counterpart found in ui tree | MISSING |
| PostProcessorHud::notifyMouseWheel | L280 | - no Java counterpart found in ui tree | MISSING |
| PostProcessorHud::select | L289 | - no Java counterpart found in ui tree | MISSING |
| PostProcessorHud::toggleMode | L295 | - no Java counterpart found in ui tree | MISSING |
| PostProcessorHud::updateConfigView | L310 | - no Java counterpart found in ui tree | MISSING |
| PostProcessorHud::updateTechniques | L414 | - no Java counterpart found in ui tree | MISSING |
| PostProcessorHud::registerMyGUIComponents | L492 | - MyGUI factory registration glue | SKIPPED |

## controllerbuttonsoverlay.cpp (106 lines)

| OpenMW function | Lines | Java location | Status |
|---|---|---|---|
| ControllerButtonsOverlay::ControllerButtonsOverlay | L44 | - no Java counterpart found in ui tree | MISSING |
| ControllerButtonsOverlay::getHeight | L64 | - no Java counterpart found in ui tree | MISSING |
| ControllerButtonsOverlay::setButtons | L70 | - no Java counterpart found in ui tree | MISSING |
| ControllerButtonsOverlay::setIcon | L84 | - no Java counterpart found in ui tree | MISSING |
| ControllerButtonsOverlay::updateButton | L90 | - no Java counterpart found in ui tree | MISSING |

## inventorytabsoverlay.cpp (63 lines)

| OpenMW function | Lines | Java location | Status |
|---|---|---|---|
| InventoryTabsOverlay::InventoryTabsOverlay | L13 | - no Java counterpart found in ui tree | MISSING |
| InventoryTabsOverlay::getHeight | L36 | - no Java counterpart found in ui tree | MISSING |
| InventoryTabsOverlay::onTabClicked | L42 | - no Java counterpart found in ui tree | MISSING |
| InventoryTabsOverlay::setTab | L58 | - no Java counterpart found in ui tree | MISSING |

## Totals

functions inventoried=368 PORTED=6 PARTIAL=32 MISSING=199 SKIPPED=131


## IMPLEMENTATION

Ownership rule applied: this chunk creates only NEW files under core/src/main/java/io/github/jvmmw/ui/ plus new tests. Every edit to an existing shared file (JvmMwApp.java, UiStack.java, UiScreen.java, InventoryScreen.java, BookScreen.java, HudScreen.java, CharacterScreen.java) is listed under Integrator tasks and is NOT part of the chunk diff.

### New Java files to create (chunk-owned)

| New file | OpenMW source | Contents |
|---|---|---|
| ui/TextColours.java | textcolours.cpp, WindowManager::onRetrieveTag (fontcolour part) | Immutable holder for the 15 colours (header/normal/notify/link/linkOver/linkPressed/answer/answerOver/answerPressed/journalLink/journalLinkOver/journalLinkPressed/journalTopic/journalTopicOver/journalTopicPressed); static parse of "R G B" / "#RRGGBB" tag values; ofCss-style hex parse. Colour values injected by caller (GMST/language-tag table) so the class stays dependency-free. |
| ui/ControllerFocus.java | windowbase.cpp wrap/setControllerFocus | Pure index logic: static int wrap(int index, int max, int delta) mirroring MWGui::wrap exactly (including the delta>=max -> 0 and negative-clamp quirks); static boolean focusState(int index, int size). No libGDX types. |
| ui/AspectFit.java | backgroundimage.cpp adjustSize, videowidget.cpp autoResize | Pure letterbox math: static float[] fit(float areaW, float areaH, double aspect) returning {x,y,w,h} with the same integer padding truncation as OpenMW; aspect 0 (stretch) returns the full area. |
| ui/CursorSpec.java | cursor.cpp | Pure parser model: entries with name, point (hotspot), size, rotation, resource name parsed from cursor.xml text (simple Property key/value scan); hotspot offset helper offsetFor(point, mouseX, mouseY). No texture loading. |
| ui/ScreenFaderModel.java | screenfader.cpp FadeOp | Pure fade queue: FadeOp(time, targetAlpha, delay) with start/update(dt)/isRunning/finish semantics identical to OpenMW (delay phase, startAlpha snapshot, zero-time snap, divide-by-mTargetTime stepping); ScreenFaderModel queue with fadeIn/fadeOut/fadeTo/clear/setFactor/setRepeat/isEmpty/clearQueue/notifyOperationFinished/getCurrentAlpha. Emits alpha via a Listener interface; no actors. |
| ui/ScreenFader.java | screenfader.cpp ScreenFader | Thin libGDX actor wrapping ScreenFaderModel: fullscreen black/textured quad, applyAlpha with factor, notifyAlphaChanged hides at effective alpha 0. onFrameStart(dt) called by integrator each frame. |
| ui/StatRow.java | widgets.cpp MWSkill/MWAttribute | Row model + actor factory: name/value/modified/base inputs; pure static String valueState(modified, base) -> "increased"/"decreased"/"normal"; selected colour pick (link vs normal from TextColours); click listener forwarding. Widget built from Table+Labels with caller Skin. |
| ui/EffectLine.java | widgets.cpp MWSpellEffect.updateWidgets, MWEffectList.effectListFromESM | Pure text composition: compose(params, magicEffectName/flags, gmst strings) producing the exact spellLine (magnitude display types MDT_TimesInt/Percentage/Feet/Level/Points, duration with AppliedOnce/NoDuration rules, area, range words, constant-effect suppression, unknown -> "?"); static effectListFromEsm conversion of effect records to param records. String inputs injected; no store access. |
| ui/DynamicStatBar.java | widgets.cpp MWDynamicStat | Reusable actor: setValue(cur, max) (clamped range/position, "cur/max" text), setTitle(text); private Bar drawing extracted pattern from HudScreen (white pixel tinted) but as its own file so HudScreen need not be edited by this chunk. |
| ui/MessageQueue.java | windowmanagerimp.cpp messageBox family | Pure queue model: scheduled messages list, static message slot, interactive request with button-result slot; handleScheduled() drain semantics. No actors. |
| ui/MessageDialog.java | windowmanagerimp.cpp messageBox/interactiveMessageBox/staticMessageBox | UiScreen subclass rendering one MessageQueue message (static = persistent non-modal label; interactive = modal with OK/Cancel buttons returning index via listener). Uses caller Skin + FrameDrawable background. |
| ui/TextInputDialog.java | textinput.cpp | UiScreen subclass: label + TextField + OK/Next button (setNextButtonShow), empty input -> error callback (integrator shows MessageDialog with sNotifyMessage37), accept on Enter, getTextInput/setTextInput/setTextLabel. Controller-button hook left as no-op extension point. |
| ui/KeyboardNavigation.java | keyboardnavigation.cpp | Focus engine over libGDX actors: collect focusable actors (visible+enabled+touchable Button/TextField/ImageButton analogues) under a root; switchFocus(direction, wrap) with OpenMW rules (non-button directional block, AcceptTab user-string opt-out, vertical/horizontal dominance test, clamp vs wrap); selectFirstWidget; saveFocus/restoreFocus per mode key; setModalWindow/setEnabled; injectKeyPress mapping arrows/Tab/Shift-Tab/Enter/Space (repeat suppression on accept). Focus applied via Stage.setKeyboardFocus. |
| ui/BackgroundImage.java | backgroundimage.cpp | UiScreen-root actor: setBackgroundImage(region, fixedRatio, stretch) using AspectFit; setSize/setCoord override re-fit child. Stretch mode draws region fullscreen; fixed mode letterboxes on black. |
| ui/PinState.java | windowpinnablebase.cpp | Pure toggle model: pinned boolean, toggle(), setPinned(bool) firing listener only on change (mirrors onPinButtonPressed skin swap PinDown/PinUp as state names). Actor button wiring left to integrator screens. |
| ui/ControllerButtons.java | controllerbuttonsoverlay.cpp, controllers.cpp | Pure button-definition table (A/B/Dpad/L1/L2/L3/LStick/Menu/R1/R2/R3/RStick/View/X/Y with SDL button/axis ids as ints) + setButtons model: empty label hides, returns visible count; getHeight placeholder 0 until layout exists. No gamepad polling (blocked, see Inputs). |

Files deliberately NOT created by this chunk: VideoWidget.java (no decoder, see Inputs), PostProcessorHud.java (no technique registry, see Inputs), InventoryTabsOverlay.java / ControllerButtonsOverlay.java actors (no gamepad/icons, see Inputs), ScrollWindow replacement (BookScreen exists; Take button is an integrator edit), Layout/ExposedWindow/ResourceSkin/AutoSizedResourceSkin analogues (SKIPPED MyGUI glue), NoDrop (needs drag-and-drop system owned elsewhere).

### Existing Java files to edit — INTEGRATOR-OWNED (do not fold into chunk diff)

1. JvmMwApp.java — construct TextColours at startup and pass to screens; call ScreenFader.onFrameStart(dt) per frame and route fadeScreenIn/Out/To + blindness/hit-overlay calls; push/pop TextInputDialog and MessageDialog; drain MessageQueue.handleScheduled(); dispatch KeyboardNavigation.injectKeyPress before screen key handling when keyboard navigation enabled; apply CursorSpec hotspot (custom cursor actor or libGDX Cursor) and named-pointer switching; replace currentName string mode checks with UiStack.containsMode where touched (optional, behaviour-preserving).
2. UiStack.java — add containsMode(String) and removeMode(String) (typed replacements for scattered currentName compares); add modal focus save/restore hooks so WindowModal.onOpen/onClose semantics (focus widget preserved across modal push/pop) hold; expose setKeyboardNavigationEnabled gate used by KeyboardNavigation.setEnabled.
3. UiScreen.java — no change required for onEnter/onExit (already mirror onOpen/onClose); optional: add setVisible lifecycle guard so onEnter fires only on hidden->visible transitions (WindowBase.setVisible semantics).
4. InventoryScreen.java — pin button backed by PinState (PinUp/PinDown skins via FrameDrawable pieces); inventory tab switching hook for setActiveControllerWindow replacement (mouse tabs already exist as screens; controller path blocked).
5. BookScreen.java — add Take button: show() gains showTake/canTake parameters, Take visibility = showTake && inventoryAllowed (ScrollWindow.setTakeButtonShow/setInventoryAllowed), Take click -> listener callback (ActionTake equivalent in world chunk), Close-button keyboard focus on open (setPtr tail), arrow-key scroll forwarding to KeyboardNavigation/scroll pane offset by 40.
6. HudScreen.java — optionally rebuild bars on DynamicStatBar (setValue/setTitle parity); drowning-bar visibility + time-left hooks (WindowManager.setDrowningTimeLeft/setDrowningBarVisibility) wired from app.
7. CharacterScreen.java — optionally replace plain-text rows with StatRow actors (increased/decreased value colours, link colour when selected, row click) fed by EffectLine/StatRow models; keep sheetLines fallback.
8. MenuTextures.java — expose "black" fullscreen region for BackgroundImage/ScreenFader reuse if integrator prefers texture over generated pixel (optional; both new actors work with a generated white/black pixel and need no edit).

Integrator task count: 8 (items 1-8; item 8 optional).

### Pure-logic classes unit-testable headless

- TextColours (parse + 15-field population from an injected tag map)
- ControllerFocus.wrap (all three OpenMW branches incl. max==0, delta>=max, negative index clamp)
- AspectFit.fit (4:3 letterbox both orientations, stretch aspect 0, truncation)
- CursorSpec (Property scan: Point/Size/Rotation/Resource, malformed lines ignored)
- ScreenFaderModel/FadeOp (delay phase, mid-fade snapshot on start, zero-time snap, repeat requeue, clear, factor application)
- StatRow valueState + selection colour pick
- EffectLine.compose (each magnitude display type, singular/plural second/level/point, AppliedOnce duration floor, NoDuration, area, Self/Touch/Target, constant suppression, unknown "?") and effectListFromEsm field copy
- MessageQueue (schedule drain order, static set/clear, interactive result)
- KeyboardNavigation.switchFocus over plain rect records if rects are modelled as floats (Up/Down/Left/Right dominance, wrap vs clamp, first-widget fallback, AcceptTab opt-out) — actor collection itself needs a Stage and stays out of unit tests
- PinState (toggle/setPinned change-only notification)
- ControllerButtons model (visibility count from label table)

### Tests to add (chunk-owned, under core/src/test/java/io/github/jvmmw/ui/)

| Test file | Covers |
|---|---|
| TextColoursTest.java | hex/rgb parsing, missing tag fallback, all 15 fields populated |
| ControllerFocusTest.java | wrap() table copied from windowbase.cpp semantics incl. edge cases |
| AspectFitTest.java | letterbox math for wide/tall areas, aspect 0 stretch |
| CursorSpecTest.java | sample cursor.xml entries parse to point/size/rotation/resource |
| ScreenFaderModelTest.java | scripted dt sequences asserting alpha at each tick (delay, fadeIn, fadeOut, fadeTo percent, repeat, clear) |
| StatRowTest.java | increased/decreased/normal state, selected colour choice |
| EffectLineTest.java | golden strings per magnitude display type and duration/range/area combinations |
| MessageQueueTest.java | scheduled drain, static message, interactive result slot |
| KeyboardNavigationTest.java | pure rect-list switchFocus cases (if rect model extracted) |
| PinStateTest.java | toggle + setPinned idempotence |
| ControllerButtonsTest.java | visible-count model from label table |

Existing tests UiStackTest and UiScaleTest already cover the PORTED push/pop/escape and fitWindow behaviour; no changes needed there.

### Inputs Java cannot supply yet

- Gamepad input: no SDL controller layer in the Java build (libGDX core has no controller API; gdx-controllers extension not on the classpath). Blocks ControllerFollowMouse.addTime, ControllerButtonsOverlay icons (getControllerButtonIcon/getControllerAxisIcon texture names), InventoryTabsOverlay L2/R2 icons, setActiveControllerWindow/cycle/reapply, ControllerButtons on all screens, and keyboard-navigation gamepad cursor mode. ControllerButtons.java above is model-only until input exists.
- Video decoding: OpenMW uses osg-ffmpeg VideoPlayer over .bik files. The Java build has no Bink/ffmpeg decoder and libGDX's video-playing extension is not a dependency. Blocks VideoWidget (13 functions) and WindowManager.playVideo/sizeVideo/onVideoKeyPressed. AspectFit already covers the letterbox math for whenever a decoder lands.
- Post-processor technique registry: Java ForwardRenderer applies a fixed shader chain; there is no Fx::Technique list, shader config files, or uniform widgets to bind PostProcessorHud (22 functions) to. Needs a renderer-side technique/uniform model first.
- Drag-and-drop: no drag system in Java UI. Blocks NoDrop (windowbase.cpp) click-through fade and any drag-source inventory behaviours outside this chunk.
- Settings/GMST tag engine: WindowManager.onRetrieveTag/getGameSettingString feed #{s...} and #{fontcolour_...} replacement across all screens. TextColours/EffectLine take injected strings; a GMST-backed tag resolver is a prerequisite for wiring them to real Morrowind data (owned by the ESM/data chunk, not plumbing).
- MyGUI layout/skin XML pipeline: Layout, ExposedWindow, ResourceSkin/AutoSizedResourceSkin, and skin-widget lookup (getSkinWidget) have no Java analogue because screens are built in code with FrameDrawable pieces. Classified SKIPPED rather than missing; revisit only if a data-driven layout loader is ever adopted.
- OS clipboard with MyGUI tag conversion (onClipboardChanged/onClipboardRequested): libGDX Clipboard exists, but the plain-text <-> tagged-text conversion depends on the missing tag engine above.
- Werewolf/blindness/hit-fader game state: setWerewolfOverlay needs werewolf state (absent in Java), setBlindness needs blindness effect plumbing from the effects chunk, activateHitOverlay needs the Settings gui hit-fader toggle plus damage-event routing. ScreenFaderModel supports all three once callers exist.

### Notes on borderline calls

- windowmanagerimp.cpp SKIPPED (131 total across files) covers engine glue (MyGUI factory registration, SDL/OSG video wrapper, save/load records, Lua window APIs) and delegations to other chunks (console, map/fog, HUD visibility, quick keys, jail, settings window, selected spell/weapon state held by the app). Those files are audited by their owning chunks; they are not plumbing gaps.
- widgets.cpp MWSpell.updateWidgets and MWSpellEffect.updateWidgets are MISSING (not PARTIAL): CharacterScreen.sheetLines (opened) renders only vitals/items/gold plain lines, and no Java UI code composes effect lines (searched getMagicEffectString/effectString/spoint in the Java tree: no hits). MWSkill/MWAttribute updateWidgets are PARTIAL because sheetLines does show name+value text, minus state colours and click/selection.
- scrollwindow.cpp is PARTIAL overall via BookScreen (opened): title+text+scroll+Close exist; Take button, markup formatting, ownership visibility, key focus, and arrow scrolling do not.
- Layout.setText/setTitle are MISSING (named-widget caption setters) while setCoord/setVisible are PARTIAL (actors positioned directly). getWidget/initialise/shutdown are SKIPPED MyGUI glue.
