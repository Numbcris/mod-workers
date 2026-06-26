# Architecture

## Package Layout

```
src/main/java/com/cris/modworkers/
├── ModWorkers.java              # @Mod entry point: registers everything
├── init/                        # DeferredRegister holders
│   ├── ModBlocks.java           # CITY_HEART, FISHING_BANNER, MINING_BANNER, CORRAL_GATE
│   ├── ModItems.java            # WORKER_TOOL, NOTEBOOK, ENTITY_CAPSULE
│   ├── ModEntities.java         # WORKER (WorkerEntity), SEAT (SeatEntity)
│   ├── ModMenuTypes.java        # CITY_HEART, WORKER, STORAGE_CRAFT
│   ├── ModBlockEntities.java    # CITY_HEART_BE, FISHING_BANNER_BE, MINING_BANNER_BE
│   └── ModCreativeTabs.java     # creative tab with all mod items
├── entity/
│   ├── WorkerEntity.java        # the single worker entity (PathfinderMob)
│   └── SeatEntity.java          # invisible entity used by Corral Gate to seat mobs
├── worker/
│   ├── WorkerJob.java           # enum: NONE, LOGGER, FORESTER, FARMER, MINER,
│   │                            #        FISHER, BREEDER, WARRIOR, ARCHER, PRIEST
│   └── ai/
│       ├── LogGoal.java         # tree-chopping AI
│       ├── ForestGoal.java      # tree-planting AI
│       ├── FarmGoal.java        # farming AI (till/plant/harvest)
│       ├── MineGoal.java        # mining AI
│       ├── FishGoal.java        # fishing AI
│       ├── BreedGoal.java       # animal breeding/culling AI
│       ├── WarriorGoal.java     # melee guard AI
│       ├── ArcherGoal.java      # ranged guard AI
│       ├── PriestGoal.java      # healer AI
│       └── RestAtBaseGoal.java  # idle goal: stand near assigned storage
├── city/
│   ├── CityManager.java         # SavedData: heartPos + linkedStorages + workerPositions
│   └── WorkerEventLog.java      # SavedData: up to 200 alert entries
├── block/
│   ├── CityHeartBlock.java      # 5-level block, opens menu on use
│   ├── FishingBannerBlock.java  # validates adjacent water on placement
│   ├── MiningBannerBlock.java   # rotatable, stores facing direction
│   └── CorralGateBlock.java     # directional gate, teleports mobs on contact
├── blockentity/
│   ├── CityHeartBlockEntity.java    # level, upgrade materials, range, chunk ticket
│   ├── FishingBannerBlockEntity.java # timer + loot-table simulation
│   └── MiningBannerBlockEntity.java  # anchor pos, worker assignment
├── item/
│   ├── WorkerToolItem.java      # right-click logic: hire / configure / link storage
│   ├── NotebookItem.java        # opens NotebookScreen
│   └── EntityCapsuleItem.java   # capture/release mob
├── menu/
│   ├── CityHeartMenu.java       # upgrade materials + worker list slots
│   ├── WorkerMenu.java          # worker inventory (14 slots) + equipment display
│   ├── StorageCraftMenu.java    # 3×3 craft grid + storage view + player inv
│   └── ToggleableSlot.java      # slot that can be locked (prevents player from removing tool)
├── client/ (client-only)
│   ├── CityHeartScreen.java     # upgrade UI, worker list, zone button
│   ├── WorkerScreen.java        # worker inventory + job info
│   ├── StorageCraftScreen.java  # craft + storage panel with search/sort
│   ├── NotebookScreen.java      # event log + worker management
│   ├── PanoramicViewScreen.java # top-down zone-painting map
│   ├── SummonMinerScreen.java   # choose miner + banner for assignment
│   ├── StorageAssignScreen.java # choose chest to link
│   ├── StorageLabelRenderer.java # floating label on linked chests
│   ├── RangeRenderer.java       # renders city range outline in world
│   ├── BannerPreviewRenderer.java # ghost preview when placing a banner
│   ├── CorralGatePreviewRenderer.java # gate direction preview
│   ├── VeinMineRenderer.java    # highlights vein mine candidates
│   ├── WorkerModel.java         # custom villager-like model
│   ├── WorkerRenderer.java      # entity renderer + fishing rod visual
│   ├── ModTheme.java            # central UI drawing helper (drawPanel, drawSlotBg, etc.)
│   ├── ModKeybinds.java         # VEIN_MINE keybind registration
│   ├── ClientTickHandler.java   # vein-mine key detection per tick
│   ├── BannerPlacementHandler.java # validate/cancel banner placement client-side
│   ├── ClientEvents.java        # @EventBusSubscriber MOD: screen registration
│   └── jei/
│       └── ModJeiPlugin.java    # JEI plugin: registers StorageCraftScreen as crafting table
├── network/
│   └── *Payload.java            # 27 record-based payloads (see NETWORK.md)
├── event/
│   ├── WorkerEvents.java        # GAME bus: onLevelLoad → force-load worker chunks
│   ├── LeafDecayHandler.java    # GAME bus: instant leaf removal on tree chop
│   └── VeinMineHandler.java     # GAME bus: server-side vein mining on key press
└── data/ (data generators)
    └── ...                      # recipe, loot table, tag, lang generators
```

---

## Core Design Patterns

### Registration — DeferredRegister
Every game object (block, item, entity, menu, block entity) is registered via `DeferredRegister` in the `init/` package. All registers are attached to the mod event bus in `ModWorkers` constructor. This is the standard NeoForge 1.21.1 pattern.

### Entity — PathfinderMob + Goal system
`WorkerEntity` extends `PathfinderMob`. All job logic lives in `Goal` subclasses registered in `registerGoals()`. Each goal has:
- `canUse()` — conditions to activate (correct job, has tool, has home, etc.)
- `canContinueToUse()` — conditions to stay active (usually same as canUse)
- `start()` — reset internal state
- `tick()` — main loop, runs every game tick while active
- `stop()` — cleanup (stop navigation)

Priority order (lower number = higher priority):
```
0  FloatGoal          (never drown)
1  FishGoal
2  LogGoal
3  ForestGoal / WarriorGoal / ArcherGoal / PriestGoal
4  FarmGoal / MineGoal / BreedGoal
5  RestAtBaseGoal
6  LookAtPlayerGoal
7  RandomLookAroundGoal
```

Only the highest-priority active goal runs. A goal that claims `Flag.MOVE` blocks all lower-priority goals with the same flag.

### Data Persistence — SavedData
Two `SavedData` classes survive world save/load:
- `CityManager` (key `modworkers_city`) — heart position, linked chests, last-known worker positions
- `WorkerEventLog` (key `modworkers_events`) — alert log entries

Both are per-dimension (attached to `ServerLevel`) and accessed via `level.getDataStorage().computeIfAbsent(...)`.

Worker state (job, inventory, home, work area, crop type, etc.) is serialized in `WorkerEntity.addAdditionalSaveData()` / `readAdditionalSaveData()` as `CompoundTag` inside the entity NBT.

### Synced Entity Data — EntityDataAccessor
Fields that the client renderer needs are declared as `EntityDataAccessor` and synced automatically via `SynchedEntityData`:
- `DATA_JOB` (int) — current job ordinal
- `DATA_FISHING` (boolean) — fishing rod held visual
- `DATA_RESTING` (boolean) — sit-down animation
- `DATA_OUTPUT_STORAGE` (Optional\<BlockPos\>) — chest label renderer
- `DATA_INPUT_STORAGE` (Optional\<BlockPos\>) — chest label renderer

### Network — CustomPacketPayload Records
Every client↔server interaction is a `record` implementing `CustomPacketPayload`. Each has:
- `TYPE` — `CustomPacketPayload.Type<T>` with a `ResourceLocation` id
- `STREAM_CODEC` — encodes/decodes the payload fields
- `handle()` / `handleClient()` — static handler called in `enqueueWork()` (thread-safe)

All payloads are registered in `ModWorkers.registerPayloads()` via `PayloadRegistrar`.

### Chunk Force-Loading — TicketController
A single `TicketController CHUNK_TICKET` (resource id `modworkers:city_heart`) handles all force-chunk operations. Two callers:
1. `CityHeartBlockEntity` — explicit player toggle from UI (`ToggleChunkLoadPayload`)
2. `WorkerEntity.onAddedToLevel()` — each worker force-loads its own chunk on spawn/load, updates the ticket as it moves (every 100 ticks), releases on removal

### Storage — NeoForge IItemHandler Capability
Workers and the Storage Workbench access chests via `Capabilities.ItemHandler.BLOCK`. This works with any mod that exposes `IItemHandler` — vanilla chests, barrels, and any compatible mod chest all work transparently.

### UI — AbstractContainerMenu + AbstractContainerScreen
All menus extend `AbstractContainerMenu`. Screens extend `AbstractContainerScreen`. Communication from screen to server is always via a `*Payload` packet — never direct field access. Screens subscribe to server sync packets via `SyncStorageItemsPayload`, `SyncEventsPayload`, etc.

### Client-Side Rendering — Event Handlers + Renderers
Client event handlers live in `ClientEvents.java` (mod bus) and various `*Handler.java` files (game bus). Renderers are standalone classes injected via `RenderLevelLastEvent` and similar.

---

## Key Class Relationships

```
ModWorkers
 └─ registers ──► ModBlocks, ModItems, ModEntities, ModMenuTypes,
                  ModBlockEntities, ModCreativeTabs,
                  WorkerEntity.createAttributes(),
                  27 Payload types,
                  CHUNK_TICKET

WorkerEntity (PathfinderMob)
 ├─ fields ──────► homeHeartPos, workTargetPos, inputStoragePos, outputStoragePos
 │                 workArea (Set<Long>), cropItem, animalType, guardMode, guardTargetUUID
 │                 inventory (ItemStackHandler 14 slots)
 │                 lastForcedChunk, lastForcedOwnerPos
 ├─ goals ───────► [FishGoal, LogGoal, ForestGoal, WarriorGoal, ArcherGoal,
 │                  PriestGoal, FarmGoal, MineGoal, BreedGoal, RestAtBaseGoal,
 │                  LookAtPlayerGoal, RandomLookAroundGoal]
 └─ synced data ─► DATA_JOB, DATA_FISHING, DATA_RESTING,
                   DATA_OUTPUT_STORAGE, DATA_INPUT_STORAGE

CityHeartBlockEntity
 ├─ fields ──────► level (1–5), upgradeMaterials, chunkForceEnabled
 │                 workers (List<UUID>)
 └─ uses ────────► CityManager.get(level)

CityManager (SavedData)
 ├─ heartPos     ─► single BlockPos
 ├─ linkedStorages ► List<BlockPos>
 └─ workerPositions ► Map<UUID string, BlockPos>  (last known, for chunk loading)

WorkerEventLog (SavedData)
 └─ alerts ───────► List<AlertEntry> capped at 200
                    AlertEntry: timestamp, workerName, workerUUID, alertKey, detail
```
