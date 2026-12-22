# components/files/configurationmanager.cpp — parity ledger

OpenMW pin: `f4bec41444214a7903bebd178389ca22ca13f646` (tag openmw-0.51.0).
Rollup: [missing-items.md](missing-items.md).

Scope of this pass (Dec 2026, mods/configs): the `loadConfig` carrier —
reading `openmw.cfg`, layering section settings, resolving cfg `data=`
dirs, and locating the user settings file. Full path composition (config
dir chain, path variables, slave plugins, archive insertion) is out of
scope and stays MISSING below. Inventory is mechanical (`Manager::` /
`ConfigurationManager::` grep of the pinned file); there is no
`Manager::load` symbol in this `.cpp` at this pin — `loadConfig` is the
entry point.

## Functions

| OpenMW function | Lines | Java location | Status |
|---|---|---|---|
| `ConfigurationManager(bool silent)` | 39 | — | MISSING: no silent/logging ctor; config probing is ad hoc |
| `readConfiguration` | 62 | `esm/PluginGmsts` (`contentList`, `dataDirs`), `settings/SettingsFileParser.loadLayeredCfg` | DIFFERS: cfg read tolerantly; no `?var?` expansion |
| `addExtraConfigDirs` | 168 | — | MISSING: `config=` extra dirs not read |
| `addCommonOptions` | 179 | — | SKIPPED: CLI option registration; Java uses sysprops/debugCli instead |
| `processPath` | 291 | `PluginGmsts.dataDirs` (plain paths) | DIFFERS: `?user-data?`/`?resources?`/`?data-local?` not expanded |
| `processPaths` | 330 | `PluginGmsts.dataDirs` | DIFFERS: cfg `data=` dirs only |
| `processPaths` (path container overload) | 336 | `PluginGmsts.dataDirs` | DIFFERS: same |
| `filterOutNonExistingPaths` | 357 | `resource/TestData` VFS roots | DIFFERS: existence filtering at VFS build, not at cfg read |
| `loadConfig` | 369 | `JvmMwApp.buildUi` settings block; `SettingsStore.loadLayeredCfg` / `loadSettingsCfg` | DIFFERS: layered cfg sections + userconfig `settings.cfg` + legacy cwd file; no additional-defaults chain, no slave/archive handling |
| `getGlobalPath` | 394 | — | MISSING: global config dir not resolved |
| `getUserConfigPath` | 399 | `PluginGmsts.defaultCfg` parent (`Documents\My Games\OpenMW`) | DIFFERS: Windows fixed path vs cross-platform probing |
| `getUserDataPath` | 407 | — | MISSING: `user-data` var unresolved |
| `getLocalPath` | 412 | — | MISSING: local config dir not resolved |
| `getCachePath` | 417 | — | MISSING |
| `getInstallPaths` | 422 | `jvmmw.data` roots in `TestData` | DIFFERS: property-driven roots vs install probing |
| `getScreenshotPath` | 427 | — | MISSING: no counterpart found in this pass |

Counts: PORTED 0, DIFFERS 8, SKIPPED 1, MISSING 7 (16 functions).

## cfg keys and path variables

| Key / variable | Used in OpenMW at | Java at | Status |
|---|---|---|---|
| `data=` | `processPaths` 330/336 | `PluginGmsts.dataDirs` → TestData VFS roots (cfg order, later wins, below `jvmmw.data.extra`) | PORTED |
| `content=` | `loadConfig` consumers | `PluginGmsts.contentList` + GMST merge; `[Game] content` seed | DIFFERS: GMST layering only; multi-ESM world content MISSING |
| `fallback=` | `loadConfig` consumers | `FallbackSeeder` (prior slice) | PORTED |
| `config=` | `addExtraConfigDirs` 168 | — | MISSING |
| `replace=` | `processPaths` | — | MISSING |
| `archive=` | `loadConfig` consumers | — | MISSING |
| `?user-data?`, `?resources?`, `?data-local?`, `?local?`, `?global?` | `processPath` 291 | — | MISSING |
| `settings.cfg` in each config dir (additional defaults) | `loadConfig` 369 | userconfig `settings.cfg` only, plus legacy cwd file on top | DIFFERS |
