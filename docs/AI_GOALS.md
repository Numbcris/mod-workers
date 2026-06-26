# Worker AI Goals

All worker job logic lives in `Goal` subclasses under `worker/ai/`. Each goal is registered in `WorkerEntity.registerGoals()` with a priority number. Lower priority = runs first.

`WorkerEntity` extends `PathfinderMob`. The vanilla goal system evaluates `canUse()` every tick and activates the highest-priority goal whose conditions are met. Goals that claim `Flag.MOVE` block all lower-priority goals with that flag.

---

## Goal Priority Table

| Priority | Goal | Active When |
|----------|------|-------------|
| 0 | `FloatGoal` | In water (always enabled) |
| 1 | `FishGoal` | Job = FISHER |
| 2 | `LogGoal` | Job = LOGGER |
| 3 | `ForestGoal` | Job = FORESTER |
| 3 | `WarriorGoal` | Job = WARRIOR |
| 3 | `ArcherGoal` | Job = ARCHER |
| 3 | `PriestGoal` | Job = PRIEST |
| 4 | `FarmGoal` | Job = FARMER |
| 4 | `MineGoal` | Job = MINER |
| 4 | `BreedGoal` | Job = BREEDER |
| 5 | `RestAtBaseGoal` | Job = NONE (or no higher goal active) |
| 6 | `LookAtPlayerGoal` | Player within 6 blocks |
| 7 | `RandomLookAroundGoal` | Always (lowest priority) |

---

## LogGoal

**File:** `worker/ai/LogGoal.java`  
**Flags:** MOVE, LOOK

### Activation
- `job == LOGGER`
- `homeHeartPos != null`
- Has an axe in inventory (slot 0, slot 1, or any slot — axe is moved to slot 0)

### Internal State
```
scanCooldown     int  — ticks until next tree scan (set to 60 on scan)
depositCooldown  int  — ticks until next deposit attempt
pickupCooldown   int  — ticks until next pickup check
idleCooldown     int  — ticks until rest movement trigger
approachTimer    int  — ticks spent walking toward current tree
stuckTimer       int  — ticks without movement toward tree
targetTree       BlockPos — base log of current target tree
lastChopPos      BlockPos — position of last chopped tree (for pickup phase)
pickupPhaseTimer int  — ticks to spend collecting drops (100 on chop complete)
depositingTrip   bool — committed to a deposit run
chopTimer        int  — ticks until base log breaks
chopping         bool — currently in chop animation
skippedTrees     Set<BlockPos> — trees that couldn't be reached (cleared on success)
```

### Tick Loop (Priority Order)

1. **Resting:** if worker is resting, scan every 60 ticks. If a tree is found, stop resting.

2. **Pickup phase:** after chopping, spend 100 ticks walking around `lastChopPos` collecting item entities within 8 blocks. Uses `tryPickupNearbyItems()` (radius 4) + navigation to closest uncollected item.

3. **Committed deposit:** if `depositingTrip == true`, walk to output chest, insert all non-axe items via `IItemHandler`, set `depositCooldown = 60`.

4. **Deposit if full:** if inventory has no space and output chest exists, start deposit trip.

5. **Pickup ambient items:** try to pick up items within 4 blocks. If inventory full but items exist, start deposit trip. Otherwise navigate toward nearest item within 16 blocks.

6. **Approach tree:** if `targetTree` is set, walk toward it. If within 6 blocks, start chop animation. Break time = `ceil(destroySpeed × 30 / toolSpeed)` ticks. When timer reaches 0:
   - Clear break progress
   - BFS flood-fill all connected log blocks (26-neighbor, max 300 blocks)
   - Break all found logs instantly, collecting drops, damaging axe per log
   - If axe breaks → log alert `"tool_broke"`, clear slot 0
   - Trigger `LeafDecayHandler.onLogsChopped()` for instant leaf removal
   - Set `pickupPhaseTimer = 100`, `lastChopPos = basePos`
   - If stuck for 60 ticks without progress → add tree to `skippedTrees`, find next

7. **Scan for trees:** every 60 ticks. If work area is painted, only search painted cells. Otherwise search entire heart range (minX to maxX, minZ to maxZ, Y ± 10–20 from worker). Valid tree base = `#logs` tag block whose block below is NOT a log.

8. **Rest:** if no trees and `idleCooldown <= 0`, navigate to rest position and sit.

### Tree Detection
`isValidTreeBase(level, pos)`:
- Block must have `#minecraft:logs` tag
- Block directly below must NOT have `#minecraft:logs` tag

### Deposit Logic
Iterates inventory slots 0–13, skips slot 0 if axe. Uses `IItemHandler.insertItem()` per chest slot. Sets `depositCooldown = 60` after depositing.

---

## ForestGoal

**File:** `worker/ai/ForestGoal.java`  
**Flags:** MOVE, LOOK

### Activation
- `job == FORESTER`
- `homeHeartPos != null`
- Has saplings in inventory

### Tick Loop
1. Scan work area for valid planting spots:
   - Ground is dirt, grass, or podzol
   - Block above is air
   - No existing tree (log block) within minimum spacing (4 blocks XZ)
2. Walk to the spot
3. Place sapling from inventory (slot 0 or any slot)
4. Rest and scan again every 60 ticks

Forester does not chop trees. Intended to be paired with a Logger.

---

## FarmGoal

**File:** `worker/ai/FarmGoal.java`  
**Flags:** MOVE, LOOK

### Activation
- `job == FARMER`
- `homeHeartPos != null`
- `cropItem` field is set (not empty string)

### Internal State
```
scanCooldown    int          — ticks between area scans (40 ticks)
depositCooldown int          — ticks between deposit attempts (60 after deposit)
restockCooldown int          — ticks between restock attempts (200 if none found, 60 if success)
idleCooldown    int          — ticks before rest move
targetPos       BlockPos     — current work target
targetAction    TargetAction — TILL / PLANT / HARVEST
depositingTrip  bool         — committed deposit run
```

### Tick Loop (Priority Order)

1. **Resting:** scan every 60 ticks. If work found, stop resting.

2. **Deposit if full** or committed deposit trip.

3. **Pick up nearby drops:** radius 3 blocks. Navigate to nearest item in work zone (up to 64 blocks).

4. **Restock seeds:** if seed slot (slot 1) is empty and input chest is assigned, walk there and extract up to 64 seeds. Refills seed slot from main inventory when slot 1 runs out.

5. **Handle target:** walk to `targetPos`, stop when within 6 blocks. Perform action:
   - **HARVEST:** if crop is at max age, collect drops via `Block.getDrops()`, set block to air, immediately replant if seeds available
   - **PLANT:** place crop block from seed item if farmland below is empty
   - **TILL:** set dirt/grass/dirt_path to farmland, play sound, damage hoe

6. **Scan for work:** find nearest work target in work area. Priority: HARVEST (distance + 0) > PLANT (distance + 1000) > TILL (distance + 2000). Uses heightmap to find surface Y per XZ column.

7. **Rest** near output chest.

### Deposit Logic
Skips slot 0 (hoe) and slot 1 (seed reserve). Deposits slots 2–13.

---

## MineGoal

**File:** `worker/ai/MineGoal.java`  
**Flags:** MOVE, LOOK

### Activation
- `job == MINER`
- `homeHeartPos != null`
- `workTargetPos != null` (Mining Banner position, set via SummonMinerPayload)
- Has pickaxe or shovel in inventory

### Internal State
```
depositCooldown int      — cooldown between deposits
idleCooldown    int      — cooldown before rest/scan
mineTimer       int      — ticks until current block breaks
depositingTrip  bool     — committed deposit run
currentTarget   BlockPos — block being mined or floor hole to fill
fillingFloor    bool     — true when walking to fill a floor hole
```

### Tick Loop (Priority Order)

1. **Resting:** scan every 60 ticks. If pickaxe available, stop resting and find next target.

2. **Deposit if full** or committed deposit trip.

3. **Fill nearby floor holes:** every tick, check 7×7 around worker at `bannerY - 1`. Fill any hole using filler block from secondary slot (slot 1) or any solid block in inventory.

4. **Mine current target:** navigate to block. Break time = `ceil(destroySpeed × 30 / toolSpeed)`. Show break progress. When broken:
   - Pick best tool (shovel vs pickaxe by destroy speed for that block state)
   - Collect drops into inventory
   - Damage tool, log alert if it breaks
   - Fill 5×5 floor holes around mined position
   - Place torch if light < 8 and no torch within 6 blocks

5. **Fill distant floor hole:** walk to a floor hole and fill it + 5×5 around it.

6. **Find next target:** scan work area columns at `bannerY`, `bannerY+1`, `bannerY+2`. Skip: air, bedrock, torches, lava, adjacent lava, BlockEntity blocks.

7. **Rest** if nothing to do.

### Minable Block Criteria
A block is minable if ALL of these are true:
- Not air
- Not bedrock
- Not a torch/wall torch
- `getLightEmission() == 0` (not a glowing block)
- Not lava fluid
- No adjacent face has lava fluid
- No block entity at that position (skips chests, spawners, etc.)

---

## FishGoal

**File:** `worker/ai/FishGoal.java`  
**Flags:** MOVE, LOOK

### Activation
- `job == FISHER`
- `homeHeartPos != null`
- `workTargetPos != null` (Fishing Banner position)
- Has fishing rod in inventory

### Tick Loop
1. Navigate to banner position
2. When within 2 blocks, sit down via `SeatEntity` + set `DATA_FISHING = true`
3. Wait 100–300 ticks (random per cast)
4. Generate loot using vanilla fishing loot table (`minecraft:gameplay/fishing`)
5. Add loot directly to inventory
6. If inventory full, stand up, walk to output chest, deposit, return
7. Repeat

---

## BreedGoal

**File:** `worker/ai/BreedGoal.java`  
**Flags:** MOVE, LOOK

### Activation
- `job == BREEDER`
- `homeHeartPos != null`
- `animalType` field is set
- Has food in slot 1

### Tick Loop
1. Scan work zone for animals of configured type
2. Count adults vs babies
3. If under cap, find two eligible adults not in love mode, walk to them, feed food from slot 1 → triggers vanilla love mode → animals breed
4. If over cap, find adult furthest from others, kill it (sword from slot 0)
5. Collect any drops (meat, leather, etc.) into inventory
6. Deposit when full
7. Rest if no work

---

## WarriorGoal

**File:** `worker/ai/WarriorGoal.java`  
**Flags:** MOVE, LOOK

### Modes
- `guardMode == 0` → **Patrol:** random waypoints in work zone
- `guardMode == 1` → **Bodyguard:** follow assigned player UUID

### Patrol Tick Loop
1. Walk to random work zone cell position
2. Scan for hostile mobs (`!mob.isAlliedTo(worker)`, `mob instanceof Monster`) within 16 blocks
3. When enemy found, path to enemy
4. When within 2 blocks, swing sword, apply damage = `ATTACK_DAMAGE` attribute
5. Return to patrol after enemy death or retreat (enemy > 20 blocks)

### Bodyguard Tick Loop
1. Find target player by UUID
2. Stay within 5 blocks of player
3. If hostile mob targets the player within 16 blocks, intercept it
4. Attack with sword
5. Teleport to player if separated by > 30 blocks

---

## ArcherGoal

**File:** `worker/ai/ArcherGoal.java`  
**Flags:** MOVE, LOOK

Same logic as WarriorGoal but:
- Keeps 6–12 block distance from target
- Fires bow (consumes arrow from inventory)
- Arrow charge time: 20 ticks
- Strafe sideways while charging

---

## PriestGoal

**File:** `worker/ai/PriestGoal.java`  
**Flags:** MOVE, LOOK

### Tick Loop
1. Scan allies within 20 blocks:
   - `WorkerEntity` instances (any job)
   - `Player` instances
   - `AbstractVillager` instances
2. Find the most injured ally (lowest `health / maxHealth` ratio)
3. If ally health < 80% and cooldown elapsed:
   - Walk to ally
   - Throw healing splash potion from inventory
   - Apply potion effect to allies within 4 blocks of throw target
4. Cooldown: 200 ticks between throws

In **Bodyguard** mode, assigned player is checked first regardless of health ratio.

---

## RestAtBaseGoal

**File:** `worker/ai/RestAtBaseGoal.java`  
**Flags:** MOVE, LOOK

### Activation
- Job == NONE  
  or no higher-priority job goal is active

### Tick Loop
1. Compute rest position = 1 block adjacent to output chest (or input chest, or City Heart)
   - Offset is deterministic per worker: `uuid.hashCode() & 7` picks one of 8 offsets so workers spread out
2. Navigate to rest position
3. When arrived, call `worker.startResting()` — stops navigation, faces the chest

---

## Common Patterns Across All Goals

### Deposit Pattern
All production goals (Logger, FarmGoal, MineGoal, etc.) share the same deposit pattern:
1. Check if inventory has no space AND output chest exists AND `depositCooldown <= 0`
2. Set `depositingTrip = true`
3. Navigate to chest
4. When within 4 blocks: iterate chest `IItemHandler`, call `insertItem()` per slot
5. Set `depositCooldown = 60`, `depositingTrip = false`

### Rest Position
`WorkerEntity.getRestPosition()`:
- Target = `outputStoragePos` if set, else `inputStoragePos`, else `homeHeartPos`
- Offset = `{1,0}, {-1,0}, {0,1}, {0,-1}, {1,1}, {-1,1}, {-1,-1}, {1,-1}` indexed by `uuid.hashCode() & 7`

### Work Area Check
`isInWorkArea(x, z)` uses a `Set<Long>` where each entry encodes `(x << 0) | (z << 32)`:
```java
public static long encodeColumn(int x, int z) {
    return ((long) x & 0xFFFFFFFFL) | (((long) z & 0xFFFFFFFFL) << 32);
}
```
If `workArea` is empty, `isInWorkArea()` returns `true` (unlimited range).

### Alert Logging
Workers call `worker.logAlert(alertKey, detail)` for notable events:
- `"tool_broke"` + tool name
- `"no_wood"` — no trees in range
- `"no_seeds"` — out of seeds, no input chest
- `"inventory_full"` — couldn't deposit
- `"no_water"` — Fisher banner has no water

Alerts are saved to `WorkerEventLog` and trigger an actionbar message for the player.
