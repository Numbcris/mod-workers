# Unity Migration Notes

How each system in Mod Workers maps to Unity/C# concepts. This is a design reference for building a standalone isometric city-builder with similar mechanics (Albion Online aesthetic, Hades-style combat, Genshin-style finite world).

---

## Core Mapping Table

| Minecraft / NeoForge Concept | Unity Equivalent |
|------------------------------|-----------------|
| `PathfinderMob` + `Goal` system | `NavMeshAgent` + State Machine or Behavior Tree |
| `DeferredRegister` | `ScriptableObject` asset catalogs |
| `SavedData` (NBT) | JSON / binary save files, Unity `JsonUtility` or `Newtonsoft.Json` |
| `SynchedEntityData` | `NetworkVariable<T>` (Mirror/Netcode) or simple property sync |
| `IItemHandler` Capability | `IInventory` interface / `InventoryComponent` |
| `CustomPacketPayload` | `ClientRpc` / `ServerRpc` (Mirror) or custom `NetworkMessage` |
| `BlockEntity` | `MonoBehaviour` on an in-scene object with persistence |
| `AbstractContainerMenu` + screen | `UIDocument` (UI Toolkit) or uGUI `Canvas` |
| `RecipeManager` | `CraftingSystem` class with `CraftingRecipeSO` ScriptableObjects |
| `TicketController` (chunk loading) | Not applicable — Unity scenes load fully or not at all |
| `LevelEvent.Load` | `SceneManager.sceneLoaded` event |
| `BlockTags` | Unity `Tag` system or custom `string[]` categories in `ScriptableObject` |
| Loot tables (JSON) | `LootTableSO : ScriptableObject` with `List<LootEntry>` |

---

## System-by-System Design

---

### 1. Worker Entity → Unity Agent

**Minecraft:** `WorkerEntity extends PathfinderMob`, goals registered in `registerGoals()`.

**Unity approach:**

```csharp
// WorkerAgent.cs
[RequireComponent(typeof(NavMeshAgent))]
public class WorkerAgent : MonoBehaviour
{
    public WorkerJob job;
    public WorkerInventory inventory;
    public Transform outputStorage;
    public Transform inputStorage;
    public Bounds workZone;

    private IWorkerState currentState;

    void Update() => currentState?.Tick(this);
    public void SetState(IWorkerState next) { currentState?.Exit(this); currentState = next; next.Enter(this); }
}

public interface IWorkerState
{
    void Enter(WorkerAgent w);
    void Tick(WorkerAgent w);
    void Exit(WorkerAgent w);
}

// Example states
public class LogState : IWorkerState { ... }
public class DepositState : IWorkerState { ... }
public class RestState : IWorkerState { ... }
```

Or use a **Behavior Tree** plugin (e.g., BehaviorDesigner or NodeCanvas) to replicate the priority logic cleanly. The goal priority table maps directly to a Behavior Tree selector with ordered children.

---

### 2. Jobs / Work Types → ScriptableObject

**Minecraft:** `WorkerJob` enum + job-specific `Goal` classes.

**Unity approach:**

```csharp
// WorkerJobSO.cs
[CreateAssetMenu(menuName = "ModWorkers/Job")]
public class WorkerJobSO : ScriptableObject
{
    public string jobId;
    public Sprite icon;
    public ToolType requiredTool;
    public bool usesWorkZone;
    public bool isGuard;
}
```

Each job gets a ScriptableObject asset + a corresponding state class. The Worker screen binds to `WorkerJobSO` list to populate the job selector.

---

### 3. City Heart → Manager MonoBehaviour + ScriptableObject Config

**Minecraft:** `CityHeartBlockEntity` with level, range, worker list. `CityManager` as global `SavedData`.

**Unity approach:**

```csharp
// CityHeart.cs — placed in scene
public class CityHeart : MonoBehaviour, IPersistable
{
    [SerializeField] private CityHeartConfigSO config;  // levels/ranges/costs in SO
    public int level;
    public float Range => config.rangesPerLevel[level - 1];
    public List<WorkerAgent> workers = new();
    public List<StorageContainer> linkedStorages = new();
}

// CityHeartConfigSO.cs
[CreateAssetMenu]
public class CityHeartConfigSO : ScriptableObject
{
    public float[] rangesPerLevel = { 48, 80, 120, 180, 240 };
    public UpgradeCost[] upgradeCosts;
}
```

---

### 4. Inventory System → InventoryComponent

**Minecraft:** `ItemStackHandler` (NeoForge), 14 slots, `IItemHandler` capability.

**Unity approach:**

```csharp
public class InventoryComponent : MonoBehaviour
{
    public List<ItemStack> slots = new(14);

    public bool TryInsert(ItemStack item) { ... }
    public bool TryExtract(string itemId, int amount, out ItemStack result) { ... }
    public bool HasSpace => slots.Any(s => s == null || s.IsEmpty);
}

[Serializable]
public class ItemStack
{
    public ItemSO item;
    public int count;
    public bool IsEmpty => item == null || count <= 0;
}

[CreateAssetMenu]
public class ItemSO : ScriptableObject
{
    public string itemId;
    public Sprite icon;
    public int maxStack;
    public ToolType toolType;
    public float toolDurabilityMax;
}
```

---

### 5. Linked Storage → StorageNetwork

**Minecraft:** `CityManager.linkedStorages` (List of BlockPos). Workers get items via `IItemHandler` capability.

**Unity approach:**

```csharp
// StorageNetwork.cs (singleton or attached to CityHeart)
public class StorageNetwork : MonoBehaviour
{
    public List<StorageContainer> linked = new();

    public ItemStack TakeFirst(string itemId, int amount) { ... }
    public bool Insert(ItemStack item) { ... }
    public List<AggregatedEntry> GetAllItems() { ... }  // for Storage Workbench UI
}

// StorageContainer.cs — attached to chest prefab
public class StorageContainer : MonoBehaviour, IPersistable
{
    public InventoryComponent inventory;
}
```

---

### 6. Work Zone Painting → Grid Selection

**Minecraft:** `Set<Long>` of encoded XZ columns. Painted in `PanoramicViewScreen`.

**Unity approach:**
- Use a 2D grid overlay (top-down camera or UI canvas in world space)
- Each cell = `Vector2Int` in a `HashSet<Vector2Int> workZone`
- Paint mode: `Camera.ScreenToWorldPoint` → grid coordinate → add/remove from set
- Render zone with `LineRenderer` or a custom `MeshRenderer` grid overlay

```csharp
public class WorkZone
{
    public HashSet<Vector2Int> cells = new();

    public bool Contains(Vector3 worldPos) {
        var cell = new Vector2Int(Mathf.FloorToInt(worldPos.x), Mathf.FloorToInt(worldPos.z));
        return cells.Count == 0 || cells.Contains(cell);
    }
}
```

---

### 7. AI Behavior Loop → State Machine

The Minecraft goal system maps cleanly to a state machine. Example for Logger:

```csharp
public enum LoggerState { Scanning, Approaching, Chopping, Collecting, Depositing, Resting }

public class LoggerBehavior : MonoBehaviour
{
    private LoggerState state = LoggerState.Scanning;
    private Transform targetTree;
    private float scanTimer, chopTimer, pickupTimer;

    void Update()
    {
        switch (state)
        {
            case LoggerState.Scanning:
                scanTimer -= Time.deltaTime;
                if (scanTimer <= 0) { scanTimer = 3f; targetTree = FindNearestTree(); }
                if (targetTree) state = LoggerState.Approaching;
                break;

            case LoggerState.Approaching:
                MoveToward(targetTree.position);
                if (Vector3.Distance(transform.position, targetTree.position) < 2f)
                    state = LoggerState.Chopping;
                break;

            case LoggerState.Chopping:
                chopTimer -= Time.deltaTime;
                PlayChopAnimation();
                if (chopTimer <= 0) { ChopTree(targetTree); state = LoggerState.Collecting; }
                break;

            // ... etc
        }
    }
}
```

---

### 8. Crafting System → Recipe ScriptableObjects

**Minecraft:** `RecipeManager` + `CraftingInput` + vanilla recipe JSON.

**Unity approach:**

```csharp
[CreateAssetMenu]
public class CraftingRecipeSO : ScriptableObject
{
    public ItemSO[,] grid = new ItemSO[3, 3];  // null = any/empty
    public ItemStack result;
    public bool shapeless;

    public bool Matches(ItemSO[,] input)
    {
        if (shapeless) return MatchShapeless(input);
        return MatchShaped(input);
    }
}

public static class CraftingSystem
{
    public static CraftingRecipeSO FindRecipe(ItemSO[,] grid, List<CraftingRecipeSO> recipes)
        => recipes.FirstOrDefault(r => r.Matches(grid));
}
```

---

### 9. Persistence → Save System

**Minecraft:** `SavedData` (NBT), `CompoundTag`, `addAdditionalSaveData()`.

**Unity approach:**

```csharp
// SaveManager.cs
public class SaveManager : MonoBehaviour
{
    [Serializable]
    public class WorldSave
    {
        public CityHeartSave cityHeart;
        public List<WorkerSave> workers;
        public List<AlertEntry> events;
        public List<Vector3Int> linkedStorages;
    }

    public void Save() {
        string json = JsonUtility.ToJson(BuildSaveData());
        File.WriteAllText(SavePath, json);
    }

    public void Load() {
        string json = File.ReadAllText(SavePath);
        ApplySaveData(JsonUtility.FromJson<WorldSave>(json));
    }
}

[Serializable]
public class WorkerSave
{
    public string guid;
    public string jobId;
    public Vector3 position;
    public string cropItemId;
    public string animalTypeId;
    public int guardMode;
    public List<Vector2Int> workZone;
    public List<ItemStackSave> inventory;
}
```

---

### 10. Network (Multiplayer) → Mirror or Unity Netcode

**Minecraft:** `CustomPacketPayload` records with `playToServer` / `playToClient`.

**Unity equivalent (Mirror):**

```csharp
// WorkerManager.cs : NetworkBehaviour
[Command]  // Client → Server (equivalent to playToServer)
public void CmdAssignJob(uint workerNetId, int jobOrdinal) {
    WorkerAgent worker = NetworkServer.spawned[workerNetId].GetComponent<WorkerAgent>();
    worker.job = (WorkerJob)jobOrdinal;
}

[ClientRpc]  // Server → Client (equivalent to playToClient)
public void RpcSyncStorageItems(List<AggregatedEntry> items) {
    StorageCraftUI.Instance.UpdateDisplay(items);
}
```

For singleplayer (like your planned game), skip networking entirely — all state lives on one machine.

---

### 11. Event Log (Notebook) → Event Bus + UI

**Minecraft:** `WorkerEventLog` SavedData, `SyncEventsPayload`, `NotebookScreen`.

**Unity approach:**

```csharp
public static class WorkerEventBus
{
    public static event Action<AlertEntry> OnAlert;

    public static void Raise(string workerName, string key, string detail) {
        var entry = new AlertEntry { timestamp = Time.time, workerName, key, detail };
        AlertLog.Instance.Add(entry);
        OnAlert?.Invoke(entry);
    }
}

// UI subscribes
NotebookUI.Instance.Subscribe(WorkerEventBus.OnAlert);
```

---

### 12. Vein Mine → Physics Query + Tag Check

**Minecraft:** BFS flood-fill on same block type with `#minecraft:ores` tag check.

**Unity equivalent:**

```csharp
public static List<Vector3Int> FindVein(Vector3Int start, string blockId, int maxBlocks = 64)
{
    var result = new List<Vector3Int>();
    var visited = new HashSet<Vector3Int>();
    var queue = new Queue<Vector3Int>();
    queue.Enqueue(start);

    while (queue.Count > 0 && result.Count < maxBlocks)
    {
        var pos = queue.Dequeue();
        if (!visited.Add(pos)) continue;
        if (WorldGrid.GetBlock(pos)?.id != blockId) continue;
        result.Add(pos);
        foreach (var neighbor in GetAdjacent(pos))
            queue.Enqueue(neighbor);
    }
    return result;
}
```

---

## What's New in Unity That Wasn't in the Mod

The Minecraft mod assumes an infinite procedural world and uses Minecraft's engine for rendering, physics, pathfinding, and world storage. In a standalone Unity game you need to build or choose:

| System | Options |
|--------|---------|
| World / terrain | Tilemap 3D, procedural mesh, pre-authored levels |
| Pathfinding | Unity NavMesh (bake at runtime or per-level), A* Pathfinding Project (plugin) |
| Camera | Isometric `Camera.orthographic` at 45° angle, or 3/4 perspective |
| Combat (Hades-style) | `Physics.OverlapSphere` hitboxes, dash = `NavMeshAgent.Warp` + iframe timer |
| Map size (Genshin-style) | Finite tilemap chunks loaded by zone, no infinite generation |
| Rendering | URP for performance + stylized look; GPU instancing for trees/animals |
| UI | UI Toolkit (new) or uGUI (proven, more tutorials) |
| Animation | Animator Controller with blend trees for walk/idle/chop/fish/attack |
| Save system | `JsonUtility` for simple data, SQLite for large inventories/logs |
| Mod support | Not applicable; ScriptableObjects can serve as data-driven content |

---

## Recommended Architecture

```
Assets/
├── ScriptableObjects/
│   ├── Jobs/         (WorkerJobSO per job)
│   ├── Items/        (ItemSO per item)
│   ├── Recipes/      (CraftingRecipeSO)
│   ├── LootTables/   (LootTableSO)
│   └── World/        (CityHeartConfigSO, BiomeSO, etc.)
├── Prefabs/
│   ├── Workers/      (WorkerAgent prefab per visual variant)
│   ├── Buildings/    (CityHeart, Banner, CorralGate prefabs)
│   ├── Animals/      (cow, pig, chicken, sheep prefabs)
│   └── UI/           (NotebookUI, WorkerScreenUI, StorageUI panels)
├── Scripts/
│   ├── Workers/      (WorkerAgent, job state classes)
│   ├── City/         (CityHeart, StorageNetwork, WorkZone)
│   ├── Inventory/    (InventoryComponent, ItemStack)
│   ├── Crafting/     (CraftingSystem)
│   ├── Combat/       (PlayerCombat, EnemyAI, HitBox)
│   ├── World/        (WorldGrid, ChunkLoader, TerrainGen if needed)
│   ├── Save/         (SaveManager, WorldSave, WorkerSave)
│   ├── UI/           (all UI controllers)
│   └── Events/       (WorkerEventBus, AlertLog)
└── Scenes/
    ├── MainMenu
    └── World (main game scene)
```
