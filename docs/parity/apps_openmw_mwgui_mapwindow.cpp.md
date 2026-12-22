# Parity ledger: apps/openmw/mwgui/mapwindow.cpp

OpenMW pin: `f4bec41444214a7903bebd178389ca22ca13f646` (openmw-0.51.0).
Rollup tracker: [missing-items.md](missing-items.md) (Map window leftovers).

Covers mapwindow.cpp/hpp plus the two renderers it drives:
mwrender/localmap.cpp (fog paint, cell pictures) and
mwrender/globalmap.cpp (world base + explored overlay). Java:
`ui/MapScreen.java`, `ui/LocalMapView.java`, `ui/GlobalMapView.java`,
`esm/MapMath.java` (earlier slice), `esm/MapFog.java`,
`esm/GlobalMapImage.java`, `esm/GlobalMapPalette.java`,
`render/MapRaster.java`, `save/MapSection.java`, `ui/EditNoteScreen.java`
(wired this slice), `JvmMwApp` feed/activation hooks,
`debug/MapProbe.java` (`engine map.info`).

## Functions

| OpenMW function | lines | Java location | status |
|---|---|---|---|
| LocalMapBase::LocalMapBase | 183-282 | ui/LocalMapView.java (canvas, views) | PORTED |
| LocalMapBase::initMap | 284-293 | MapScreen ctor (sizes from relayout) | PORTED |
| LocalMapBase::renderGlobalMap | 295-312 | MapScreen.setWorldMode | PORTED |
| LocalMapBase::toggleFogOfWar | 314-326 | LocalMapView.setFogOfWarEnabled | PORTED |
| LocalMapBase::applyFogOfWar | 328-333 | LocalMapView fog overlays | PORTED |
| LocalMapBase::getPosition | 335-341 | esm/MapMath.getPosition | PORTED |
| LocalMapBase::getMarkerPosition | 343-376 | esm/MapMath.getMarkerPosition | PORTED |
| LocalMapBase::centerView | 314-320 (in setPlayerPos area) | LocalMapView.centerView | PORTED |
| LocalMapBase::updateCustomMarkers | 621-635 | MapScreen.refreshLocal (exterior filter) | PORTED |
| LocalMapBase::setActiveCell | 378-386 | JvmMwApp.feedExteriorMap grid | PORTED |
| LocalMapBase::requestMapRender | 388-396 | JvmMwApp.exteriorRaster cache | PORTED |
| LocalMapBase::redraw | 398-404 | LocalMapView.show | PORTED |
| LocalMapBase::setPlayerPos | 406-446 | MapScreen.maybeCenterLocal + JvmMwApp feed | PORTED |
| LocalMapBase::setPlayerDir | 448-460 | LocalMapView arrow rotation (LocalMapView.arrowRotationDeg) | PORTED |
| LocalMapBase::updatePlayerPreProcess | 495-505 | JvmMwApp.updateMapFogPaint | PORTED |
| LocalMapBase::addDetectionMarkers | 507-532 | — | MISSING: needs detect-effect reference listing (mwmechanics detect stores) |
| LocalMapBase::onFrame | 534-551 | JvmMwApp per-frame feed; 0.25s magic refresh open | PORTED (magic-marker refresh MISSING with detection) |
| LocalMapBase::updateRequiredMaps | 553-611 | JvmMwApp.feedMapData (visible grid) | PORTED |
| LocalMapBase::updateDoorMarkers | 664-724 | JvmMwApp.exteriorDoors/interiorDoors + MapScreen plot | PORTED |
| LocalMapBase::updateMagicMarkers | 726-755 | — | MISSING: needs marked-position + detect state |
| LocalMapBase::updateLocalMap | 757-785 | LocalMapView.show/relayout | PORTED |
| MapWindow::MapWindow | 788-878 | ui/MapScreen ctor | PORTED |
| MapWindow::onOpen | 880-899 | MapScreen.show | PORTED |
| MapWindow::onMapDoubleClicked | 909-940 | JvmMwApp MapScreen.Listener.onMapDoubleClicked | PORTED |
| MapWindow::onMapZoomed | 942-1005 | LocalMapView/GlobalMapView scrolled + MapScreen zoom-limit hand-offs | PORTED |
| MapWindow::zoomOnCursor | 1007-1017 | MapMath.zoomedViewOffset in both views | PORTED |
| MapWindow::updateGlobalMap | 1019-1056 | GlobalMapView.rebuildMarkers + JvmMwApp.feedGlobalMap | PORTED |
| MapWindow::renderGlobalMap | 1058-1081 | GlobalMapView.show | PORTED |
| MapWindow::getMarkerSize | 1083-1086 | esm/MapMath.getMarkerSize | PORTED |
| MapWindow::resizeGlobalMap | 1088-1115 | GlobalMapView relayout (single render size, no cached pair) | DIFFERS: upstream caches two sizes and swaps at the threshold (mwrender/globalmap.cpp:36-40); ours renders at cell size directly |
| MapWindow::getGlobalMapSize | 1117-1120 | GlobalMapImage.Bounds width/height | PORTED |
| MapWindow::updateGlobalMapOverlayVisibility | 1122-1126 | GlobalMapView overlay Image | PORTED |
| MapWindow::setCellName | 1128-1131 | MapScreen.setTitleText | PORTED |
| MapWindow::cellExplored | 1162-1166 | MapFog.markExplored + JvmMwApp.stampGlobalCell | PORTED |
| MapWindow::addVisitedLocation | 1140-1160 | MapFog.visitedLocations + GlobalMapView markers | PORTED |
| MapWindow::onFrame | 1168-1176 | JvmMwApp feedRetainedWindows | PORTED |
| MapWindow::onWorldButtonClicked | 1253-1265 | MapScreen.setWorldMode | PORTED |
| MapWindow::worldPosToGlobalMapImageSpace | 1267-1287 | esm/MapMath.worldPosToGlobalMapImageSpace | PORTED |
| MapWindow::globalMapUpdatePlayer | 1289-1310 | JvmMwApp.feedGlobalMap (last-exterior when indoors) | PORTED |
| MapWindow::setGlobalMapPlayerPosition | 1312-1324 | GlobalMapView.show arrow | PORTED |
| MapWindow::globalMapToWorldPosition | 1326-1340 | (no GUI consumer ported; MapMath has the inverse pair) | PORTED (math in MapMath) |
| MapWindow::createMarkerCoords | 1342-1354 | esm/MapMath.createMarkerCoords | PORTED |
| MapWindow::onPinToggled | 1356-1362 | MapScreen PinState (earlier slice) | PORTED |
| MapWindow::setMinimapVisibility | 1364-1371 | retained pinned feed (pinned pane is the minimap) | PORTED |
| MapWindow::write / read | 1373-1388 | save/MapSection (v15 tail) | DIFFERS: upstream saves the overlay PNG + marker set in REC_GMAP (esm3/globalmap.hpp); ours saves fog grids + explored set + markers and rebuilds the overlay by re-stamping |
| MapWindow::updateCustomMarkers (global) | 1390-1406 | JvmMwApp.feedGlobalMap counts | PORTED |
| MapWindow::centerView (global) | 1308-1317 area | GlobalMapView.centerView | PORTED |
| MarkerWidget (ctor/setCaption/setCustomMarker) | 1408-1425 | LocalMapView.PlottedMarker + labels | PORTED |
| NoteEditDialog ctor/onOk/onDelete/onCancel | 1427-1470 | ui/EditNoteScreen.java (wired this slice) | PORTED |
| LocalMap::updatePlayer (fog paint) | localmap.cpp:478-565 | esm/MapFog.paintAround/updatePlayerExterior/Interior | PORTED |
| LocalMap::isPositionExplored | localmap.cpp:454-471 | esm/MapFog.isPositionExplored | PORTED |
| LocalMap::worldToInteriorMapPosition / interiorMapToWorldPosition | localmap.cpp:432-452 | esm/MapFog (same names) | PORTED |
| LocalMap::getBounds / getNorthVector / divideIntoSegments | localmap.cpp:286-336, 43-51 | JvmMwApp.onMapCellActivated + MapFog.setInteriorLayout | PORTED |
| LocalMap::initFogOfWar / saveFogOfWar / loadFogOfWar | localmap.cpp:608-640, 342-430 | MapFog grids + save/MapSection | DIFFERS: upstream bounds-expansion on angle/bounds mismatch (localmap.cpp:349-386) is simplified to drop-on-mismatch; PNG encoding replaced by raw alpha grids |
| LocalMapRender::renderCell (scene RTT) | localmap.cpp:707-777 | render/MapRaster (CPU raster: LAND hillshade + static triangles, same light rig) | DIFFERS: software raster instead of live-scene render; structures flat-shaded, NC meshes absent |
| GlobalMapRender::CreateMapWorkItem (WNAM base) | globalmap.cpp:142-215 | esm/GlobalMapImage.buildBase + esm/EsmFile.scanGlobalMap | PORTED |
| GlobalMapRender::exploreCell (overlay stamp) | globalmap.cpp:394-411 | esm/GlobalMapImage.stampCell + JvmMwApp.stampGlobalCell | PORTED |
| GlobalMapRender::write/read | globalmap.cpp:413-452 | save/MapSection (regenerated overlay) | DIFFERS: see MapWindow::write |

Counts: PORTED 51, DIFFERS 5, SKIPPED 0, MISSING 2
(addDetectionMarkers, updateMagicMarkers).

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
