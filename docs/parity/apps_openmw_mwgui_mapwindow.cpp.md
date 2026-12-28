# Parity ledger: apps/openmw/mwgui/mapwindow.cpp

OpenMW pin: `f4bec41444214a7903bebd178389ca22ca13f646` (openmw-0.51.0).
Rollup tracker: [missing-items.md](missing-items.md) (Map window leftovers).

Covers mapwindow.cpp/hpp plus the two renderers it drives:
mwrender/localmap.cpp (fog paint, cell pictures) and
mwrender/globalmap.cpp (world base + explored overlay). Java:
`ui/MapScreen.java`, `ui/LocalMapView.java`, `ui/GlobalMapView.java`,
`esm/MapMath.java` (earlier slice), `esm/MapFog.java`,
`esm/GlobalMapImage.java`, `esm/GlobalMapPalette.java`,
`esm/CustomMarkers.java`, `render/MapRaster.java`, `save/MapSection.java`,
`ui/EditNoteScreen.java` (wired this slice), `actor/DetectMarksRules.java`
(detect-effect listing, fed by `JvmMwApp.detectedMarks` into
`MapScreen.setDetectedMarks`/`LocalData.detected` and plotted by
`LocalMapView`), `JvmMwApp` feed/activation hooks,
`debug/MapProbe.java` (`engine map.info`). Recount (Dec 2026):
line ranges below are the pin's `mapwindow.cpp` ranges.

## Functions

| OpenMW function | lines | Java location | status |
|---|---|---|---|
| LocalMapBase::LocalMapBase | 183-230 | ui/LocalMapView.java (canvas, views) | PORTED |
| LocalMapBase::initMap | 215-230 (init) | MapScreen ctor (sizes from relayout) | PORTED |
| LocalMapBase::renderGlobalMap | 1075-1079 | MapScreen.setWorldMode | PORTED |
| LocalMapBase::toggleFogOfWar | 232-237 | LocalMapView.setFogOfWarEnabled | PORTED |
| LocalMapBase::applyFogOfWar | 239-251 | LocalMapView fog overlays | PORTED |
| LocalMapBase::getPosition | 253-259 | esm/MapMath.getPosition | PORTED |
| LocalMapBase::getMarkerPosition | 261-285 | esm/MapMath.getMarkerPosition (exteriorMarkerPosition) | PORTED |
| LocalMapBase::centerView | 314-320 (in setPlayerPos area) | LocalMapView.centerView | PORTED |
| LocalMapBase::updateCustomMarkers | 335-376 | MapScreen.refreshLocal (exterior filter) | PORTED |
| LocalMapBase::setActiveCell | 378-497 | JvmMwApp.feedExteriorMap grid | PORTED |
| LocalMapBase::requestMapRender | 499-502 | JvmMwApp.exteriorRaster cache | PORTED |
| LocalMapBase::redraw | 504-508 | LocalMapView.show | PORTED |
| LocalMapBase::setPlayerPos | 515-531 | MapScreen.maybeCenterLocal + JvmMwApp feed | PORTED |
| LocalMapBase::setPlayerDir | 533-548 | LocalMapView arrow rotation (LocalMapView.arrowRotationDeg) | PORTED |
| LocalMapBase::updatePlayerPreProcess | — (no such function in pin mapwindow.cpp) | JvmMwApp.updateMapFogPaint (fog paint itself: LocalMap::updatePlayer row below) | SKIPPED: no pin counterpart under this name; job covered by the updatePlayer row |
| LocalMapBase::addDetectionMarkers | 550-585 | actor/DetectMarksRules.compute (+iconTexture/MARKER_SIZE) fed by JvmMwApp.detectedMarks; plotted via MapScreen.DetectedMark/setDetectedMarks + LocalMapView detect glyphs | PORTED: per-kind 8px glyphs are procedural silhouettes in LocalMapView.makeDetectTexture (no DDS loader in view), not the upstream detect_*_icon.dds textures named by DetectMarksRules.iconTexture |
| LocalMapBase::onFrame | 587-604 | JvmMwApp per-frame feed (feedMapData/feedRetainedWindows); detect marks re-fed each feed | PORTED (marked-position magic refresh still open; see updateMagicMarkers) |
| LocalMapBase::updateRequiredMaps | 613-662 | JvmMwApp.feedMapData (visible grid) | PORTED |
| LocalMapBase::updateDoorMarkers | 664-724 | JvmMwApp.exteriorDoors/interiorDoors + MapScreen plot | PORTED |
| LocalMapBase::updateMagicMarkers | 726-755 | detection half: see addDetectionMarkers row; marked-position half: — | PARTIAL: detection marks landed; marked-position marker (getMarkedPosition + textures\menu_map_smark.dds, pin :737-752) still absent — no marked-position state or smark texture reference in Java |
| LocalMapBase::updateLocalMap | 757-785 | LocalMapView.show/relayout | PORTED |
| MapWindow::MapWindow | 788-870 | ui/MapScreen ctor | PORTED |
| MapWindow::onOpen | 1284-1289 | MapScreen.show | PORTED |
| MapWindow::onMapDoubleClicked | 909-940 | JvmMwApp MapScreen.Listener.onMapDoubleClicked | PORTED |
| MapWindow::onMapZoomed | 942-1005 | LocalMapView/GlobalMapView scrolled + MapScreen zoom-limit hand-offs | PORTED |
| MapWindow::zoomOnCursor | 1007-1017 | MapMath.zoomedViewOffset in both views | PORTED |
| MapWindow::updateGlobalMap | 1019-1038 | GlobalMapView.rebuildMarkers + JvmMwApp.feedGlobalMap | PORTED |
| MapWindow::renderGlobalMap | 1075-1079 | GlobalMapView.show | PORTED |
| MapWindow::getMarkerSize | 1196-1202 | esm/MapMath.getMarkerSize | PORTED |
| MapWindow::resizeGlobalMap | 1204-1210 | GlobalMapView.relayoutImages/relayout (bounds size x zoom) | PORTED: pin sets canvas = render size x zoom (mwrender/globalmap.cpp:286-287 sizes the render target); the old two-size-cache note cited globalmap.cpp:36-40, which is createTexturedQuad in this pin |
| MapWindow::getGlobalMapSize | — (mwrender/globalmap.hpp:41-42 getWidth/getHeight) | GlobalMapImage.Bounds width/height | PORTED |
| MapWindow::updateGlobalMapOverlayVisibility | 825-826, 1346-1349 (overlay depth/texture in ctor/ensureGlobalMapLoaded) | GlobalMapView overlay Image (shown with base in show) | PORTED |
| MapWindow::setCellName | 1083-1086 | MapScreen.setTitleText | PORTED |
| MapWindow::cellExplored | 1162-1166 | MapFog.markExplored + JvmMwApp.stampGlobalCell | PORTED |
| MapWindow::addVisitedLocation | 1122-1160 | MapFog.visitedLocations + GlobalMapView markers | PORTED |
| MapWindow::onFrame | 1168-1172 | JvmMwApp feedRetainedWindows | PORTED |
| MapWindow::onWorldButtonClicked | 1253-1265 | MapScreen.setWorldMode | PORTED |
| MapWindow::worldPosToGlobalMapImageSpace | 1212-1217 | esm/MapMath.worldPosToGlobalMapImageSpace | PORTED |
| MapWindow::globalMapUpdatePlayer | 1291-1299 | JvmMwApp.feedGlobalMap (last-exterior when indoors) | PORTED |
| MapWindow::setGlobalMapPlayerPosition | 1319-1324 | GlobalMapView.show arrow | PORTED |
| MapWindow::globalMapToWorldPosition | — (no such MapWindow function in pin; render-side forward only, mwrender/globalmap.cpp:306-311) | — (MapMath has the forward transform only, no inverse) | SKIPPED: no pin function and no GUI consumer to port |
| MapWindow::createMarkerCoords | 1088-1098 | esm/MapMath.createMarkerCoords | PORTED |
| MapWindow::onPinToggled | 1267-1272 | MapScreen PinState (earlier slice) | PORTED |
| MapWindow::setMinimapVisibility | 1267-1272 (WindowManager call in onPinToggled) | retained pinned feed (pinned pane is the minimap) | PORTED |
| MapWindow::write / read | 1369-1398 | save/MapSection (v15 tail) | DIFFERS: upstream saves the overlay PNG + marker set in REC_GMAP (esm3/globalmap.hpp); ours saves fog grids + explored set + markers and rebuilds the overlay by re-stamping |
| MapWindow::updateCustomMarkers (global) | 1219-1226 | JvmMwApp.feedGlobalMap counts | PORTED |
| MapWindow::centerView (global) | 1308-1317 | GlobalMapView.centerView | PORTED |
| MarkerWidget (ctor/setCaption/setCustomMarker) | 64-85, 1408-1423 | LocalMapView.PlottedMarker + labels | PORTED |
| NoteEditDialog ctor/onOk/onDelete/onCancel | 1499-1574 | ui/EditNoteScreen.java (wired this slice) | PORTED |
| LocalMap::updatePlayer (fog paint) | localmap.cpp:478-565 | esm/MapFog.paintAround/updatePlayerExterior/Interior | PORTED |
| LocalMap::isPositionExplored | localmap.cpp:454-471 | esm/MapFog.isPositionExplored | PORTED |
| LocalMap::worldToInteriorMapPosition / interiorMapToWorldPosition | localmap.cpp:432-452 | esm/MapFog (same names) | PORTED |
| LocalMap::getBounds / getNorthVector / divideIntoSegments | localmap.cpp:286-336, 43-51 | JvmMwApp.onMapCellActivated + MapFog.setInteriorLayout | PORTED |
| LocalMap::initFogOfWar / saveFogOfWar / loadFogOfWar | localmap.cpp:608-640, 342-430 | MapFog grids + save/MapSection | DIFFERS: upstream bounds-expansion on angle/bounds mismatch (localmap.cpp:349-386) is simplified to drop-on-mismatch; PNG encoding replaced by raw alpha grids |
| LocalMapRender::renderCell (scene RTT) | localmap.cpp:707-777 | render/MapRaster (CPU raster: LAND hillshade + static triangles, same light rig) | DIFFERS: software raster instead of live-scene render; structures flat-shaded, NC meshes absent |
| GlobalMapRender::CreateMapWorkItem (WNAM base) | globalmap.cpp:142-215 | esm/GlobalMapImage.buildBase + esm/EsmFile.scanGlobalMap | PORTED |
| GlobalMapRender::exploreCell (overlay stamp) | globalmap.cpp:394-411 | esm/GlobalMapImage.stampCell + JvmMwApp.stampGlobalCell | PORTED |
| GlobalMapRender::write/read | globalmap.cpp:413-452 | save/MapSection (regenerated overlay) | DIFFERS: see MapWindow::write |

Counts (recount Dec 2026): PORTED 51, DIFFERS 4, PARTIAL 1,
SKIPPED 2, MISSING 0. PARTIAL = updateMagicMarkers (detection half
landed above; marked-position half absent). SKIPPED =
updatePlayerPreProcess + globalMapToWorldPosition (no such pin
functions; reasons in rows). DIFFERS = MapWindow::write/read,
LocalMap::initFogOfWar/saveFogOfWar/loadFogOfWar,
LocalMapRender::renderCell, GlobalMapRender::write/read.

## GMSTs, settings, and constants

| Name | OpenMW use | Java location |
|---|---|---|
| Map/global map cell size = 18 | settings-default.cfg:164; globalmap.cpp:287 | settings/SettingsCatalog.java, settings/MapSettings.java, esm/GlobalMapImage.CELL_SIZE |
| Map/local map resolution = 256 | settings-default.cfg:172; localmap.cpp:57 | SettingsCatalog, render/MapRaster.RESOLUTION |
| Map/local map widget size = 512 | settings-default.cfg:175; mapwindow.cpp:859 | SettingsCatalog, LocalMapView.baseWidgetSize |
| Map/allow zooming = false | settings-default.cfg:181; mapwindow.cpp:844-855 | SettingsCatalog, MapSettings.allowZooming (gates wheel) |
| Map/global = false | settings-default.cfg:177; mapwindow.cpp:816-821 | SettingsCatalog, MapScreen.setMapSettings |
| Map/max local viewing distance = 10 | settings-default.cfg:184; mapwindow.cpp:857 | SettingsCatalog, esm/MapMath.localViewingDistance |
| Map/local map hud fog of war = false | settings-default.cfg:168 | SettingsCatalog, MapSettings.localMapHudFogOfWar (stored; HUD minimap toggle reads it later) |
| Fog resolution 32 | localmap.hpp:144 | esm/MapFog.FOG_RESOLUTION |
| Fog explore radius 0.17 * 31 | localmap.cpp:503 | esm/MapFog.paintAround |
| Explored alpha threshold 200 | localmap.cpp:470 | esm/MapFog.isPositionExplored |
| Interior padding 500 | localmap.cpp:333 | esm/MapFog.INTERIOR_PADDING |
| sMapMarkerSize 16 / sDoorMarkerSize 8 / sGlobalMapMarkerSize 12 | mapwindow.cpp:24-30 | LocalMapView hit radius / door 8px / MapMath marker sizes |
| Palette omw_map_color_palette.dds | globalmap.cpp:289-299 | esm/GlobalMapPalette (decoded constants) |

No GMST (f*/i*/s*) names are read by mapwindow.cpp; all tunables are
[Map] settings above.

## Console

`engine map.info` (debug/MapProbe.java bound by JvmMwApp): JSON with
bound flag, explored/visited counts, fog cell/segment counts, custom
marker count, global-built flag, overlay version. Headless reports
zeroes with bound=false.
