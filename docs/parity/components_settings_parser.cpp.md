# components/settings/parser.cpp (+ settings.cpp init) — parity ledger

OpenMW pin: `f4bec41444214a7903bebd178389ca22ca13f646` (tag openmw-0.51.0).
Rollup: [missing-items.md](missing-items.md).

Scope of this pass (Dec 2026, mods/configs): the `[Category]` settings
file parser and the layered load composition. The typed value API and
sanitizer live in `values.cpp`/`sanitizerimpl.cpp` and are covered only
where the parser touches them. Inventory is mechanical (`::` grep of the
pinned `parser.cpp`/`settings.cpp`).

## Functions

| OpenMW function | Lines | Java location | Status |
|---|---|---|---|
| `SettingsFileParser::loadSettingsFile` | parser.cpp:14 | `settings/SettingsFileParser` + `SettingsStore.loadSettingsCfg` | DIFFERS: duplicate keys within one file end last-wins (strict open over layered parse) |
| `SettingsFileParser::saveSettingsFile` | parser.cpp:86 | `SettingsStore.saveSettingsFile` | PORTED: canonical `[Category]` save of the user map |
| `SettingsFileParser::skipWhiteSpace` | parser.cpp:346 | `SettingsFileParser` helpers | PORTED |
| `SettingsFileParser::fail` | parser.cpp:355 | Java throws `IllegalArgumentException` | DIFFERS: upstream is `[[noreturn]]` exit |
| `StaticValues::initDefaults` | settings.cpp:177 | `settings/SettingsCatalog.slice1` | DIFFERS: 29 of 489 upstream entries registered |
| `StaticValues::init` | settings.cpp:186 | `SettingsStore` layering in `JvmMwApp.buildUi` | DIFFERS: defaults ← debug overrides ← cfg sections ← userconfig `settings.cfg` ← legacy cwd `settings.cfg`; upstream chains additional-defaults files instead |

Counts: PORTED 2, DIFFERS 4, SKIPPED 0, MISSING 0 (6 functions).
Java-only: `SettingsFileParser.loadLayeredCfg` (tolerant openmw.cfg
section read: pre-section lines skipped) — mirrors the upstream
`loadConfig` additional-defaults + user composition; no upstream symbol
of this name in `parser.cpp` at this pin.

## Settings keys and constants

| Key / constant | Used in OpenMW at | Java at | Status |
|---|---|---|---|
| `Camera/viewing distance` | settings catalog defaults | user value loads (`getUserString`); catalog default subset | DIFFERS: catalog coverage |
| `GUI/scaling factor` | settings catalog defaults | user value loads | DIFFERS: catalog coverage |
| `GUI/menu transparency` | settings catalog defaults | loads when present in file | DIFFERS: catalog coverage |
| Full catalog (489 entries) | `StaticValues::initDefaults` settings.cpp:177 | `SettingsCatalog.slice1` (29) | MISSING: remaining entries |
| Sanitizer clamping | `sanitizerimpl.cpp` | — | MISSING: values pass through unclamped |
