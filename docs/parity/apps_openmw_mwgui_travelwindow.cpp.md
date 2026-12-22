# Parity ledger: apps/openmw/mwgui/travelwindow.cpp

OpenMW commit: `f4bec41444214a7903bebd178389ca22ca13f646` (tag openmw-0.51.0).
Tracker: [missing-items.md](missing-items.md). Coverage row:
[coverage_mwgui.md](coverage_mwgui.md).

Destinations come from the speaking actor record's transport list
(NPC or creature `mTransport`), priced per destination, gated by
the dialogue service-refusal search, and paid teleports advance
the clock on exterior-to-exterior trips only.

| OpenMW function | Lines | Java location | Status |
|---|---|---|---|
| TravelWindow::TravelWindow | 31-47 | ui/TravelScreen (libGDX widget tree) | SKIPPED: MyGUI layout has no Java counterpart; TravelScreen is the seated equivalent |
| TravelWindow::addDestination | 49-106 | esm/TravelRules.basePrice/offerPrice/canAfford + JvmMwApp.travelEntries/travelLabel | PORTED: interior flat fare vs 3D-distance price, follower scaling in the rule, max(1) floor, barter-offer pass, gold affordability gate; GMSTs read live (fast-travel slice) |
| TravelWindow::clearDestinations | 108-115 | TravelScreen.show rebuild | SKIPPED: widget lifecycle; show() rebuilds the list |
| TravelWindow::setPtr | 117-173 | JvmMwApp.travelEntries (NPC transport walk) | PORTED for NPCs: unknown interior cells skipped (:147-152), exterior labels via World::getCellName chain over the retained NAME/RGNN index. Creatures deferred (no creature dialogue surface; see missing-items) |
| TravelWindow::onTravelButtonClick | 175-230 | JvmMwApp travel listener (onTravel) | DIFFERS: gold spend + merchant pool credit, traveling flag, interior mysticism-cast sound, exterior-only time advance (rest + calendar + weather fast-forward) and door-arrival teleport all seated; the follower fare multiplier stays 0 and companions are not teleported because companions do not yet cross cells in Java (pre-existing companion-persistence gap) |
| TravelWindow::onCancelButtonClicked | 232-235 | TravelScreen onCloseRequest -> popService | PORTED |
| TravelWindow::updateLabels | 237-244 | TravelScreen.show gold caption | PORTED |
| TravelWindow::onReferenceUnavailable | 246-250 | — | SKIPPED: no per-frame reference liveness check; cell loads reset the service stack instead |
| TravelWindow::onMouseWheel | 252-259 | TravelScreen scroll pane | SKIPPED: widget scroll mechanics |
| TravelWindow::onControllerButtonEvent | 261-304 | — | SKIPPED: controller focus has no Java counterpart |

Counts (10 functions): PORTED 4, DIFFERS 1, SKIPPED 5, MISSING 0.

## GMST and constants

| GMST or constant | Vanilla value | Used in OpenMW at | Found in Java at |
|---|---|---|---|
| fMagesGuildTravel | 10 (FLTV) | travelwindow.cpp:61 | TravelRules.Gmsts (live read, vanilla fallback) |
| fTravelMult | 4000 (FLTV) | travelwindow.cpp:68 | TravelRules.Gmsts |
| fTravelTimeMult | 16000 (FLTV) | travelwindow.cpp:210 | TravelRules.Gmsts |
| 800 (follower radius) | — | actionteleport.cpp getFollowers | Not yet applied (follower fare deferred) |
