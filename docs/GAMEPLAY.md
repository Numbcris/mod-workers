# Gameplay Guide

Everything the player can do in Mod Workers, explained step by step.

---

## 1. Getting Started — City Heart

**Craft and place** the City Heart block. It emits a subtle visual and becomes the center of your city.

**Open the City Heart UI** by right-clicking with an empty hand or the Worker Tool.

The UI shows:
- Current level (1–5) and the range in blocks
- Slot for depositing upgrade materials
- Button to toggle chunk force-loading for the city area
- List of all hired workers with their names, jobs, and status
- Button to open Panoramic Zone View

**Upgrade the City Heart** by depositing the required materials in the upgrade slot and clicking Upgrade. Each level expands the work radius:

| Level | Radius |
|-------|--------|
| 1 | 48 blocks |
| 2 | 80 blocks |
| 3 | 120 blocks |
| 4 | 180 blocks |
| 5 | 240 blocks |

---

## 2. Hiring Workers

Hold the **Worker Tool** and right-click a villager or an empty area within the city range.

- Costs experience points
- The worker spawns as a `WorkerEntity` with no job (`NONE`)
- The worker's UUID is registered in `CityHeartBlockEntity`
- The worker gets a default name you can change later

You can have multiple workers — one per job is typical, but any configuration works.

---

## 3. Assigning a Job

Right-click a worker with the **Worker Tool** (or click their name in the City Heart UI) to open the **Worker Screen**.

The Worker Screen shows:
- Worker's name (editable)
- Job selector (click to cycle through all jobs)
- Worker's 14-slot inventory with equipment display
- Assigned output storage (chest to deposit into)
- Assigned input storage (chest to take materials from)
- Work zone color (for the panoramic map)
- Guard mode selector (for Warrior, Archer, Priest)
- Animal type selector (for Breeder)
- Crop type selector (for Farmer)
- Summon Miner button (for Miner — assigns a Mining Banner)

Workers start working immediately when assigned a valid job with the required tools in their inventory.

---

## 4. Giving Workers Tools

Open the Worker Screen and place tools in the worker's inventory:

| Job | Tool Slot 0 | Slot 1 |
|-----|------------|--------|
| Logger | Axe (any tier) | — |
| Farmer | Hoe (any tier) | — |
| Miner | Pickaxe (any tier) | Shovel (optional, for dirt/gravel) |
| Fisher | Fishing Rod | — |
| Breeder | Sword (any tier) | Food item (wheat, carrot, etc.) |
| Warrior | Sword | — |
| Archer | Bow | Arrows (in any slot) |
| Forester | — | Saplings (any type) |
| Priest | — | Potions (in any slot) |

Tools degrade from use. When a tool breaks, the worker logs an alert and stops working until you give them a new one.

---

## 5. Linking Storage

Workers need chests to deposit resources into (output) and take materials from (input).

**To link a chest:**
1. Hold the Worker Tool
2. Sneak + right-click the chest → enters link mode
3. Right-click the worker to link output storage
4. Sneak + right-click worker to link input storage

Workers walk to their assigned chest to deposit/withdraw. Linked chests get a floating label showing which worker uses them.

**Storage Workbench:** Any chest linked to the city also appears in the Storage Workbench (craft from all linked storage simultaneously).

---

## 6. Painting Work Zones

By default, workers operate within the entire City Heart range.

To restrict a worker to a specific area, open **Panoramic Zone View** (button in City Heart UI).

The panoramic view shows the city area as a top-down grid. Each cell = one column of blocks.

- **Left-click** a cell to paint it in the selected worker's color
- **Right-click** to erase a cell
- **Scroll** to zoom in/out
- Workers only work within their painted cells once any cell is painted

Workers from different jobs can share or overlap zones.

---

## 7. Worker Jobs — How They Work

### Logger
1. Scans the work zone for tree bases (a log block whose block below is not a log)
2. Walks to the tree
3. Chops the base block with realistic break time based on the axe tier
4. BFS flood-fills all connected log blocks and breaks them instantly (like FallingTree)
5. Triggers instant leaf decay on all surrounding leaves
6. Spends ~100 ticks (5 seconds) walking around collecting item drops
7. When inventory full, walks to output chest and deposits everything except the axe
8. If no trees: rests near the output chest and scans every 3 seconds

Logger will **skip** trees it cannot reach after 10 seconds of trying and move on.

### Forester
1. Scans the work zone for soil blocks (dirt, grass, podzol)
2. Checks that no tree is within minimum spacing distance
3. Plants a sapling from inventory (slot 0 or any slot)
4. Rests until a new opportunity appears
5. Does NOT chop trees — pair with a Logger for a full cycle

### Farmer
1. Scans the work zone for work in priority order: **harvest** > **plant** > **till**
2. **Till**: walks to dirt/grass, uses hoe to convert to farmland
3. **Plant**: walks to empty farmland, places the configured seed (set via Worker Screen)
4. **Harvest**: walks to fully grown crop, collects drops directly, replants immediately if seeds available
5. If out of seeds, walks to input chest to restock
6. When inventory full, walks to output chest to deposit (slots 2–13 only; slot 0 = hoe, slot 1 = seed reserve)

Supports all vanilla crops. Crop type is set per-worker via the Worker Screen.

### Miner
Requires a **Mining Banner** placed first (see section 8).

1. Scans the work zone at the banner's layer for blocks to mine (3 blocks high per column)
2. Skips: air, bedrock, torches, lava, blocks with adjacent lava, blocks with a BlockEntity
3. Walks to the target, shows break animation, breaks block
4. Collects drops directly into inventory
5. Fills nearby floor holes (3×3 around mined block) using any solid block in inventory
6. Places torch if area is dark (light < 8) and no torch within 6 blocks
7. After filling floor holes, finds the next column to mine
8. Deposits when full, rests when area is clear

### Fisher
Requires a **Fishing Banner** placed at water.

1. Walks to the banner position
2. Sits down (uses SeatEntity)
3. Plays fishing animation, waits 100–300 ticks
4. Generates loot using vanilla fishing loot table
5. Adds loot directly to inventory
6. Deposits to output chest when full

### Breeder
1. Scans the work zone for pairs of the configured animal type
2. Walks to adult animals in love mode (feeds them the configured food from slot 1)
3. Animals breed and produce a baby
4. If adult population exceeds configured cap, kills the excess adult
5. Deposits any drops (meat, leather, feathers) to output chest
6. Rests if no breeding opportunities

### Warrior (Guard)
Two modes: **Patrol** and **Bodyguard**

**Patrol mode:**
1. Walks between random points in the work zone
2. Detects hostile mobs within 16 blocks
3. Runs to the mob and attacks with sword
4. Returns to patrol after combat

**Bodyguard mode:**
1. Follows the assigned player (set via Worker Screen)
2. Stays within 5 blocks of player
3. Attacks any hostile mob targeting the player
4. Teleports to player if gets too far away

### Archer (Guard)
Same as Warrior but:
- Keeps distance (6–12 blocks from target)
- Shoots bow instead of melee
- Consumes arrows from inventory

### Priest (Guard)
1. Scans allies within 20 blocks (workers, players, villagers)
2. Walks to the most injured ally
3. Throws a healing potion
4. Waits cooldown before healing again
5. In Bodyguard mode, prioritizes the assigned player

---

## 8. Placing Banners

### Fishing Banner
- Craft and place adjacent to a water block
- The banner validates water on placement and shows an error particle if water is missing
- Right-click to assign a Fisher worker (via Summon menu)

### Mining Banner
- Craft and place underground where you want the miner to work
- The banner anchor position becomes the mining layer (Y = banner Y)
- Right-click to assign a Miner worker (via Summon menu)
- Face direction controls which way the miner exits the mine

---

## 9. Corral Gate

Used to contain animals in a pen.

1. Place the Corral Gate block at the entrance of a pen
2. The gate has a direction (face) — mobs touching the front get teleported to the back
3. Animals pushed through the gate land behind it and cannot exit easily
4. Used with the Breeder worker to keep animals in one area

---

## 10. Storage Workbench

Right-click the Storage Workbench block to open the crafting UI.

The UI shows:
- 3×3 crafting grid (left side)
- Result slot with auto-craft detection
- Storage grid showing all items across all linked chests (right side, scrollable)
- Search box to filter storage items
- Sort buttons (by name A→Z, name Z→A, count high→low, count low→high)

**Crafting from storage:**
- Drag items from the storage grid into the craft grid
- Or use JEI: right-click a recipe in JEI → fills the craft grid from storage automatically
- Click the result to craft — materials are consumed from linked chests

**Depositing to storage:**
- Pick up an item (put it on your cursor)
- Left-click anywhere in the storage panel → item is inserted into the first available chest slot

---

## 11. Notebook

Craft the Notebook and hold it to open the event log UI.

The Notebook screen shows:
- **Events tab** — all worker alerts (tool broke, no wood, inventory full, etc.)
  - Click an alert to dismiss it
  - Each alert shows timestamp, worker name, and detail
- **Workers tab** — list of all workers with job, status, and location
  - Click Teleport to instantly teleport to that worker (no range limit)
  - Click Manage to open that worker's Worker Screen (no range limit)
- **Storage tab** — list of all linked chests with their item counts

Alerts are stored server-side in `WorkerEventLog` (max 200 entries). New alerts trigger an action bar message to notify you.

---

## 12. Vein Mine

Craft nothing — this is a built-in QoL feature.

Hold the **Vein Mine** keybind (default: V) while mining an ore block. All connected blocks of the same type are broken simultaneously.

- Works on any block tagged as an ore
- Uses durability from the held tool once per block
- Client sends `VeinMineKeyPayload` to server when key is pressed
- Visual highlight shows affected blocks while key is held

---

## 13. Entity Capsule

Hold the Entity Capsule and right-click a mob to capture it. The mob is stored inside the capsule as NBT.

Right-click the ground to release the captured mob at that location.

Works on: animals, villagers, WorkerEntity.

---

## Tips

- Workers never attack players and have no combat behavior unless assigned a guard job
- Workers rest near their output chest when idle — place it near their work zone for efficiency
- Chunk force-loading from the City Heart UI keeps the entire city area loaded even when you're far away; individual workers also force-load their own chunk automatically
- You can have multiple City Hearts in one world but they share the same `CityManager` — use the Notebook to manage everything from one place
- Logger + Forester + Farmer can be set to the same zone for a fully automated farm/wood loop
