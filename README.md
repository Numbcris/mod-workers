# Mod Workers

Minecraft NeoForge mod that adds automated worker entities to a city management system. Players place a **City Heart** block, hire workers, assign jobs, configure work zones, and link storage — all through in-game UIs with no commands required.

---

## Stack

| Component | Version |
|-----------|---------|
| Minecraft | 1.21.1 |
| NeoForge  | 21.1.176 |
| Java      | 21 (Microsoft OpenJDK) |
| Gradle    | 8.14.2 / NeoGradle 7.0.170 |
| JEI       | 19.21.1.312 |

**Mod ID:** `modworkers` | **Package root:** `com.cris.modworkers`

---

## Build & Run

```bash
.\gradlew.bat build          # compile → build/libs/
.\gradlew.bat runClient      # launch Minecraft client
.\gradlew.bat runServer      # launch dedicated server
```

---

## Documentation

| File | Contents |
|------|----------|
| [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) | Package layout, design patterns, class relationships |
| [docs/GAMEPLAY.md](docs/GAMEPLAY.md) | Every player-facing mechanic, step by step |
| [docs/AI_GOALS.md](docs/AI_GOALS.md) | How each worker job AI goal works internally |
| [docs/NETWORK.md](docs/NETWORK.md) | All 27 client↔server packets with data and effects |
| [docs/UNITY_NOTES.md](docs/UNITY_NOTES.md) | How each system maps to Unity/C# equivalents |

---

## Feature Overview

### City Heart
- 5 upgrade levels expanding work radius (48 → 240 blocks)
- Tracks all hired workers by UUID
- Supports chunk force-loading for always-accessible workers
- Material upgrade deposits directly in the block
- Panoramic zone-painting view for assigning work areas

### Worker Jobs

| Job | Required Tool | What They Do |
|-----|--------------|-------------|
| Logger | Axe | Find tree bases, BFS-chop entire trunk, collect drops |
| Forester | — | Replant saplings with minimum spacing |
| Farmer | Hoe | Till soil, plant crops (configurable type), harvest at full growth |
| Miner | Pickaxe | Break blocks in 3-high columns, fill floor holes, place torches |
| Fisher | Fishing Rod | Wait at banner, simulate loot table, deposit |
| Breeder | Sword + Food | Feed animals to breed, cull excess adults |
| Warrior | Sword | Patrol area or bodyguard, engage melee combat |
| Archer | Bow | Patrol area or bodyguard, engage ranged combat |
| Priest | Potions | Heal injured workers, players, and villagers |
| None | — | Rest near assigned storage |

### Key Items
- **Worker Tool** — context-sensitive: hire workers, link storage, configure work
- **Notebook** — monitor all alerts, worker status, linked chests; manage workers from any distance
- **Entity Capsule** — capture and release animals, villagers, and workers

### Key Blocks
- **City Heart** — city control block (levels 1–5)
- **Fishing Banner** — sets fisher work position (requires adjacent water)
- **Mining Banner** — sets miner column anchor and layer height
- **Corral Gate** — one-way teleport gate for animal containment

### QoL Systems
- **Vein Mine** — hold keybind while mining ore to break entire connected vein
- **Instant Leaf Decay** — leaves disappear when a logger chops the tree
- **Chunk Force-Loading** — CityHeart UI + each worker force-loads its own chunk
- **Storage Workbench** — craft using items from all linked chests; JEI integration

---

## Project Status

| Milestone | Status |
|-----------|--------|
| M1 — City Heart + hiring | Done |
| M2 — Fisher | Done |
| M3 — Logger + Forester | Done |
| M4 — Zones + panoramic view | Done |
| M5 — Farmer | Done |
| M6 — Miner | Done |
| M7 — Guards (Warrior, Archer, Priest) | Done |
| M8 — Breeder + Corral Gate | Done |
| M9 — Storage Workbench + JEI | Done |
| M10 — Notebook polish + alerts | Done |
