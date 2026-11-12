# S2-INTEGRATE trace (spec item → file:line)

Path prefix: `src/main/java/dev/jackmeds/freezefactory/`

## Merge
| Item | Location |
|---|---|
| track/A, B, C, D merged into main (gate-*-pass) | `git log`: merge commits after `stage0` |
| API_ANCHORS: all stage0 lines kept; new A/B/C/D lines deduplicated and appended; S2 rows appended last | `docs/API_ANCHORS.md` (tail) |

## §2.2 State machine (driven by the controller BE)
| Item | Location |
|---|---|
| Empty-hand use activates (server side, SUCCESS) | `core/ControllerBlock.java:45` → `core/ControllerBlockEntity.java:109` |
| Redstone rising edge; `powered` is persisted | `core/ControllerBlock.java:56`, `core/ControllerBlockEntity.java:95`, save/load `:371/:390` |
| PREWARM/SAMPLING/SEALED + activate → cancel/unseal (unfreeze → deisolate → remove, #46) | `core/ControllerBlockEntity.java:118-124`, `:174` |
| AUDIT: validateAndCreateBox; no three-point box → diagnostic kept on the BE + stale entry removed | `core/ControllerBlockEntity.java:128-139` |
| AUDIT: auditBoundary leak → `box.withRejection` upserted + chat (D2) | `core/ControllerBlockEntity.java:142-146` |
| Audit passed → reset ledgers, isolate (PREWARM, progress 0), new SamplingSession | `core/ControllerBlockEntity.java:149-161` |
| Chat rejection with reason + coordinates (FFLang) | `core/ControllerBlockEntity.java` `rejectionMessage` |

## §2.8.3 Ticker
| Item | Location |
|---|---|
| Server ticker registered | `core/ControllerBlock.java:36` |
| Only boxes this controller activated are driven (`owned`); external entries are mirrored | `core/ControllerBlockEntity.java:218-245` |
| Prewarming/Sampling progress published on phase change, otherwise at most every 20 ticks | `core/ControllerBlockEntity.java:295` |
| Rejected → unfreeze/deisolate, then `withRejection` upsert | `core/ControllerBlockEntity.java:278` |
| Converged → recipe stored, then `freeze` (SEALED), executor created | `core/ControllerBlockEntity.java:305` |
| SEALED → `executor.tickPoll` every `pollTicks` | `core/ControllerBlockEntity.java:321`, `:335` |
| Persistence: state, diagnostic, powered, owned, poll counter, executor recipe + `saveState`/`loadState`; PREWARM/SAMPLING restart a fresh session after reload | `core/ControllerBlockEntity.java:371`, `:390`, `:261-268` |

## §2.8.4 Removal by any means
| Item | Location |
|---|---|
| BE `preRemoveSideEffects` → unfreeze → deisolate → remove (idempotent) | `core/ControllerBlockEntity.java:346`, `:357` |
| Block `affectNeighborsAfterRemoval` second safety net | `core/ControllerBlock.java:66` |

## §2.8.2 / §2.8.6 Sync and client
| Item | Location |
|---|---|
| Attachment sync → ClientSealView (S0 sync handler); changes queued and applied on the client tick | `client/ClientFreezeSync.java:59` |
| Client SEALED → `freeze(clientLevel, box)`; leaving SEALED/removed → `unfreeze(clientLevel, ctrl)` | `client/ClientFreezeSync.java:72`, `:77` |
| ClientSealView cleanup on client chunk/level unload | `client/ClientFreezeSync.java:93`, `:107` |

## Cross-track (#49, #46)
| Item | Location |
|---|---|
| Thread-local internal-snapshot allowance for null-face caps | `server/IsolationGuard.java:41`, `:106` |
| Sampling snapshot runs inside the allowance | `profiling/SamplingServiceImpl.java:38` |

## ThroughputView
| Item | Location |
|---|---|
| Registered | `core/FFCoreInit.java:25` |
| Box lookup (client falls back to ClientSealView); synthetic REJECTED view for a controller with no box | `core/SealThroughputView.java:26`, `:41` |

## §1.1 / §2.8.5 Commands (OP, LEVEL_GAMEMASTERS)
| Item | Location |
|---|---|
| Registration | `core/FFCoreInit.java:34`, `core/FFCommands.java:53-55` |
| `bench <n>` (1..64): chunk grid, standard furnace + hopper box | `core/FFCommands.java:65`, `:115` |
| `unsealall`: all levels, loaded chunks, non-INACTIVE → unfreeze + deisolate + INACTIVE | `core/FFCommands.java:235`, `:256` |

## §2.5.6 README
| Item | Location |
|---|---|
| Positioning, blocks, activation, commands, error statement (litTime, furnace XP) | `README.md` |
