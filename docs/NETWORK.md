# Network Reference

All client↔server communication uses `CustomPacketPayload` records registered in `ModWorkers.registerPayloads()`. Every payload has a unique `ResourceLocation` ID under the `modworkers` namespace, a `StreamCodec` for serialization, and a static `handle()` method.

---

## Registration Pattern

```java
// In ModWorkers.registerPayloads():
PayloadRegistrar registrar = event.registrar(MODID).versioned("1.0");

// Client → Server
registrar.playToServer(MyPayload.TYPE, MyPayload.STREAM_CODEC, MyPayload::handle);

// Server → Client
registrar.playToClient(MyPayload.TYPE, MyPayload.STREAM_CODEC, MyPayload::handleClient);
```

Handlers always call `context.enqueueWork(() -> { ... })` to ensure execution on the main game thread.

---

## Payload Index

### Client → Server (27 total)

| Payload | Trigger | Data Sent |
|---------|---------|-----------|
| `HireWorkerPayload` | Worker Tool right-click on villager | villager UUID |
| `AssignJobPayload` | Job selector in Worker Screen | worker UUID, job ordinal |
| `AssignStoragePayload` | Link storage action from Worker Tool | worker UUID, chest pos, mode (in/out) |
| `UnlinkStoragePayload` | Unlink button in Storage Assign Screen | worker UUID, mode (in/out) |
| `OpenLinkedStoragePayload` | Open chest button in Storage Assign Screen | chest pos |
| `EditAreaPayload` | Panoramic View paint/erase | worker UUID, list of encoded XZ cells, add/remove flag |
| `SetAreaColorPayload` | Color picker in Panoramic View | worker UUID, color index |
| `SetCropPayload` | Crop picker in Worker Screen (Farmer) | worker UUID, item registry ID string |
| `SetAnimalPayload` | Animal picker in Worker Screen (Breeder) | worker UUID, entity type string |
| `SetGuardModePayload` | Guard mode toggle in Worker Screen | worker UUID, mode (0=patrol, 1=bodyguard) |
| `RotateDirectionPayload` | Direction button in Worker Screen | worker UUID, direction |
| `SummonMinerPayload` | Assign button in Summon Miner Screen | worker UUID, Mining Banner pos |
| `RequestWorkerAreasPayload` | Opens Panoramic View | — (server responds with SyncWorkerAreasPayload) |
| `RequestStorageItemsPayload` | Opens Storage Workbench | — (server responds with SyncStorageItemsPayload) |
| `CraftFromStoragePayload` | Click craft result in Storage Workbench | 3×3 grid ItemStack list |
| `StoreToStoragePayload` | Click storage area with cursor item | — (server reads carried item directly) |
| `TakeFromStoragePayload` | Click item in storage grid | item index in display list, quantity |
| `TeleportToWorkerPayload` | Teleport button in Notebook | worker UUID |
| `OpenWorkerMenuPayload` | Manage button in Notebook | worker UUID |
| `DismissAlertPayload` | Dismiss button on alert entry | alert index |
| `MarkAlertResolvedPayload` | Internal — marks alert read | alert index |
| `ToggleChunkLoadPayload` | Chunk force-load button in CityHeart UI | block pos of CityHeart, enabled flag |
| `VeinMineKeyPayload` | Client tick: vein mine key held | block being mined, tool used |

---

## Payload Details

### `HireWorkerPayload`
**Direction:** Client → Server  
**Data:** `UUID villagerUUID`  
**Handler:**
1. Find villager in world by UUID
2. Verify within CityHeart range
3. Verify player has enough XP
4. Spawn `WorkerEntity` at villager's position
5. Remove villager
6. Register worker UUID in `CityHeartBlockEntity`
7. Set `homeHeartPos` on worker

---

### `AssignJobPayload`
**Direction:** Client → Server  
**Data:** `UUID workerUUID, int jobOrdinal`  
**Handler:**
1. Find worker entity by UUID
2. Call `worker.setWorkerJob(WorkerJob.fromOrdinal(ordinal))`
3. Stop any current navigation
4. Log event to `WorkerEventLog`

---

### `AssignStoragePayload`
**Direction:** Client → Server  
**Data:** `UUID workerUUID, BlockPos chestPos, int mode` (0 = output, 1 = input)  
**Handler:**
1. Find worker entity
2. If mode 0: `worker.setOutputStoragePos(chestPos)`
3. If mode 1: `worker.setInputStoragePos(chestPos)`
4. Calls `CityManager.addLinkedStorage(chestPos)` if not already linked

---

### `UnlinkStoragePayload`
**Direction:** Client → Server  
**Data:** `UUID workerUUID, int mode`  
**Handler:**
1. Find worker entity
2. Clear input or output storage pos on worker
3. If no other worker uses that chest, call `CityManager.removeLinkedStorage()`

---

### `EditAreaPayload`
**Direction:** Client → Server  
**Data:** `UUID workerUUID, List<Long> cells, boolean add`  
**Handler:**
1. Find worker entity
2. For each encoded XZ cell: call `worker.addAreaCell(cell)` or `worker.removeAreaCell(cell)`
3. Worker saves area in `Set<Long> workArea` (persisted in NBT)

---

### `SetCropPayload`
**Direction:** Client → Server  
**Data:** `UUID workerUUID, String cropItemId` (e.g., `"minecraft:wheat_seeds"`)  
**Handler:**
1. Find worker entity
2. Call `worker.setCropItem(cropItemId)`

---

### `SetAnimalPayload`
**Direction:** Client → Server  
**Data:** `UUID workerUUID, String entityTypeId` (e.g., `"minecraft:cow"`)  
**Handler:**
1. Find worker entity
2. Call `worker.setAnimalType(entityTypeId)`

---

### `SetGuardModePayload`
**Direction:** Client → Server  
**Data:** `UUID workerUUID, int mode` (0 = patrol, 1 = bodyguard)  
**Handler:**
1. Find worker entity
2. Call `worker.setGuardMode(mode)`

---

### `SummonMinerPayload`
**Direction:** Client → Server  
**Data:** `UUID workerUUID, BlockPos bannerPos`  
**Handler:**
1. Find worker entity
2. Set `worker.setWorkTargetPos(bannerPos)`
3. Register worker UUID in `MiningBannerBlockEntity`

---

### `RequestWorkerAreasPayload`
**Direction:** Client → Server  
**Data:** none  
**Handler:**
1. Gather all workers registered in `CityHeartBlockEntity`
2. For each worker: collect UUID + work area cells + color index
3. Send `SyncWorkerAreasPayload` back to requesting player

---

### `SyncWorkerAreasPayload`
**Direction:** Server → Client  
**Data:** `Map<UUID, WorkerAreaData>` where each entry has `Set<Long> cells, int colorIndex`  
**Handler (client):**
1. Store in static client-side cache
2. `PanoramicViewScreen` reads this cache to render the zone grid

---

### `RequestStorageItemsPayload`
**Direction:** Client → Server  
**Data:** none  
**Handler:**
1. Aggregate items across all `CityManager.getLinkedStorages()`
2. Build `List<StorageEntry>` (item, total count, source chest pos list)
3. Send `SyncStorageItemsPayload` to requesting player

---

### `SyncStorageItemsPayload`
**Direction:** Server → Client  
**Data:** `List<StorageEntry>` — each entry: `ItemStack representative, int totalCount`  
**Uses:** `RegistryFriendlyByteBuf` for `ItemStack` serialization  
**Handler (client):**
1. Store in `StorageCraftScreen.serverItems` list
2. Screen re-filters and re-sorts display on next render

---

### `CraftFromStoragePayload`
**Direction:** Client → Server  
**Data:** `List<ItemStack> grid` (9 items, some empty)  
**Handler:**
1. Build `CraftingInput.of(3, 3, grid)`
2. Find matching recipe in `RecipeManager`
3. For each non-empty ingredient slot: extract that item from linked chests via `IItemHandler.extractItem()`
4. Add result to player inventory (or drop if full)
5. Trigger advancement check
6. Send updated `SyncStorageItemsPayload`

---

### `StoreToStoragePayload`
**Direction:** Client → Server  
**Data:** none  
**Handler:**
1. Read `sp.containerMenu.getCarried()` (cursor item)
2. If empty, return
3. Iterate `CityManager.getLinkedStorages()`
4. For each chest: try `IItemHandler.insertItem()` per slot until item is fully placed
5. Update carried item with remainder
6. `sp.containerMenu.broadcastChanges()`
7. Send updated `SyncStorageItemsPayload`

---

### `TakeFromStoragePayload`
**Direction:** Client → Server  
**Data:** `int displayIndex, int quantity`  
**Handler:**
1. Re-build current storage item list (same order as last sync)
2. Find item at `displayIndex`
3. Extract `quantity` from first chest that has it
4. Add to player cursor or inventory
5. Send updated `SyncStorageItemsPayload`

---

### `TeleportToWorkerPayload`
**Direction:** Client → Server  
**Data:** `UUID workerUUID`  
**Handler:**
1. Look up last known position in `CityManager.getWorkerPos(uuid)`
2. If position is in unloaded chunk, load the chunk
3. Teleport player to position (server-side `player.teleportTo()`)
4. No range limit — works from anywhere

---

### `OpenWorkerMenuPayload`
**Direction:** Client → Server  
**Data:** `UUID workerUUID`  
**Handler:**
1. Find worker entity (triggers chunk load if needed via `WorkerEvents.onLevelLoad` mechanism)
2. Call `NetworkHooks.openScreen(serverPlayer, WorkerMenu, extraData)` with worker UUID
3. Server opens the menu, client opens `WorkerScreen`

---

### `DismissAlertPayload`
**Direction:** Client → Server  
**Data:** `int alertIndex`  
**Handler:**
1. Get `WorkerEventLog.get(level)`
2. Remove alert at index
3. Send updated `SyncEventsPayload`

---

### `MarkAlertResolvedPayload`
**Direction:** Client → Server  
**Data:** `int alertIndex`  
**Handler:**
1. Mark alert as read (shown grayed-out instead of bold)
2. Send updated `SyncEventsPayload`

---

### `SyncEventsPayload`
**Direction:** Server → Client  
**Data:** `List<AlertEntry>` — each: `long timestamp, String workerName, String workerUUID, String alertKey, String detail`  
**Handler (client):**
1. Store in `NotebookScreen.events` list
2. Screen re-renders event list on next open

---

### `ToggleChunkLoadPayload`
**Direction:** Client → Server  
**Data:** `BlockPos heartPos, boolean enabled`  
**Handler:**
1. Get `CityHeartBlockEntity` at `heartPos`
2. Call `blockEntity.toggleChunk(enabled)`
3. `toggleChunk()` calls `ModWorkers.CHUNK_TICKET.forceChunk(level, heartPos, chunkX, chunkZ, enabled, true)` for every chunk in range

---

### `VeinMineKeyPayload`
**Direction:** Client → Server  
**Data:** `BlockPos minedBlock, ItemStack tool`  
**Handler:**
1. Validate the block being mined is an ore (`#minecraft:ores` tag)
2. BFS flood-fill all connected blocks of same type (max 64 blocks)
3. Break each block via `level.destroyBlock(pos, true, player)`
4. Damage tool once per block

---

### `RotateDirectionPayload`
**Direction:** Client → Server  
**Data:** `UUID workerUUID, Direction direction`  
**Handler:**
1. Find worker entity
2. Store direction on worker (used by guard goals for patrol orientation)

---

## Codec Patterns

**Simple record (no fields):**
```java
public static final StreamCodec<FriendlyByteBuf, MyPayload> STREAM_CODEC =
    StreamCodec.of((buf, p) -> {}, buf -> new MyPayload());
```

**Record with UUID + BlockPos:**
```java
public static final StreamCodec<FriendlyByteBuf, MyPayload> STREAM_CODEC =
    StreamCodec.composite(
        ByteBufCodecs.STRING_UTF8, p -> p.uuid().toString(),
        ByteBufCodecs.INT,         p -> p.blockPos().getX(),
        ByteBufCodecs.INT,         p -> p.blockPos().getY(),
        ByteBufCodecs.INT,         p -> p.blockPos().getZ(),
        (uuid, x, y, z) -> new MyPayload(UUID.fromString(uuid), new BlockPos(x, y, z))
    );
```

**ItemStack list (requires RegistryFriendlyByteBuf):**
```java
public static final StreamCodec<RegistryFriendlyByteBuf, SyncStorageItemsPayload> STREAM_CODEC = ...
    // Uses ItemStack.STREAM_CODEC.apply(ByteBufCodecs.list()) for ItemStack serialization
```
