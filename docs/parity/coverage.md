# Coverage index: OpenMW apps + components vs JVM port

OpenMW pin: `f4bec41444214a7903bebd178389ca22ca13f646` (tag openmw-0.51.0).

Status legend: PORTED = a Java counterpart covers the OpenMW job; PARTIAL = a counterpart exists with named gaps in the Note; MISSING = no counterpart found; SKIPPED = framework/OS plumbing with no gameplay job to port (reason in Note); DEEP = an existing function-level ledger in this folder covers the file (linked in the row, not re-audited here).

How to read this sweep: each area file has one row per OpenMW `.cpp` (components is directory-level, one row per top-level directory), with the file's job, the Java counterpart that was opened before classifying, and a Note naming the gaps behind any PARTIAL. Counts differ in granularity, so compare rows within an area, not across areas: the 439 rows below represent 821 `.cpp` files (454 of them inside the 47 components rows) plus header-only rows and, in the mwlua file, Lua script rows. DEEP rows were not re-audited in this sweep; their function-level ledgers live alongside these files and are rolled up in [missing-items.md](missing-items.md). PORTED claims were re-audited by a critic pass against OpenMW and Java bodies; 9 of 18 were downgraded to PARTIAL and those rows carry the reason.

| Area file | Scope | PORTED | PARTIAL | MISSING | SKIPPED | DEEP | Rows |
|---|---|---:|---:|---:|---:|---:|---:|
| [coverage_mwgui.md](coverage_mwgui.md) | apps/openmw/mwgui (82 .cpp) | 0 | 27 | 46 | 8 | 1 | 82 |
| [coverage_mwrender.md](coverage_mwrender.md) | apps/openmw/mwrender (40 .cpp + 2 header rows) | 1 | 22 | 9 | 10 | 0 | 42 |
| [coverage_mwworld.md](coverage_mwworld.md) | apps/openmw/mwworld (43 .cpp) | 2 | 30 | 7 | 3 | 1 | 43 |
| [coverage_mwmechanics.md](coverage_mwmechanics.md) | apps/openmw/mwmechanics (48 .cpp) | 0 | 24 | 10 | 0 | 14 | 48 |
| [coverage_mwclass_physics_dialogue.md](coverage_mwclass_physics_dialogue.md) | mwclass + mwphysics + mwdialogue (49 .cpp) | 6 | 28 | 1 | 11 | 3 | 49 |
| [coverage_mwscript_state_input_sound.md](coverage_mwscript_state_input_sound.md) | mwscript + mwstate + mwinput + mwsound + mwbase (42 .cpp + 1 header-area row) | 0 | 12 | 25 | 6 | 0 | 43 |
| [coverage_mwlua.md](coverage_mwlua.md) | mwlua (63 .cpp + 12 header rows + 10 Lua rows; see provenance defect in file) | 0 | 3 | 71 | 10 | 1 | 85 |
| [coverage_components.md](coverage_components.md) | components, directory-level (454 .cpp in 47 rows) | 0 | 23 | 6 | 18 | 0 | 47 |
| **Total** | | **9** | **169** | **175** | **66** | **20** | **439** |

Related: [missing-items.md](missing-items.md) rolls up the DEEP function-level ledgers (combat, barter, spell, movement, skill topics). Known gaps in this sweep: the mwlua Lua script rows classify a build-msvc copy, not the pin source inventory (39 source scripts unclassified; see the provenance defect note in [coverage_mwlua.md](coverage_mwlua.md)); components is directory-level only, so a file-level sweep would split some PARTIAL rows.
