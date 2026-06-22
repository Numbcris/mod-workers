# Mod Workers — NeoForge 1.21.1

## Build & Run

```bash
# Compilar el mod
.\gradlew.bat build

# Ejecutar cliente Minecraft con el mod
.\gradlew.bat runClient

# Ejecutar servidor dedicado
.\gradlew.bat runServer
```

El JAR compilado queda en `build/libs/`.

## Stack

- **Minecraft** 1.21.1 / **NeoForge** 21.1.176 / **Java** 21 (Microsoft OpenJDK)
- **Gradle** 8.14.2 con NeoGradle 7.0.170
- **Mod ID**: `modworkers` / **Package**: `com.cris.modworkers`

## Arquitectura de paquetes

```
src/main/java/com/cris/modworkers/
├── ModWorkers.java              # Clase principal (@Mod), registros globales
├── init/                        # Registros: bloques, items, entidades, menús, etc.
│   ├── ModBlocks.java
│   ├── ModItems.java
│   ├── ModEntities.java
│   ├── ModMenuTypes.java
│   ├── ModBlockEntities.java
│   └── ModCreativeTabs.java
├── block/                       # Bloques custom (CityHeart, FishingBanner, MinerBanner)
├── blockentity/                 # BlockEntities con lógica (CityHeartBlockEntity)
├── entity/                      # Entidades de aldeanos trabajadores
│   └── WorkerEntity.java        # Entidad base con AI Goals
├── worker/                      # Lógica de trabajos
│   ├── WorkerJob.java           # Enum/interfaz base de trabajos
│   ├── LoggerJob.java
│   ├── ForesterJob.java
│   ├── FarmerJob.java
│   ├── MinerJob.java
│   └── FisherJob.java
├── city/                        # Sistema del Corazón de la Ciudad
│   ├── CityData.java            # Datos persistentes de una ciudad (nivel, zonas, workers)
│   ├── CityManager.java         # SavedData global, gestiona todas las ciudades
│   └── ZoneManager.java         # Asignación de zonas en grilla de chunks
├── item/                        # Items custom
│   ├── WorkerToolItem.java      # Tool única contextual
│   └── NotebookItem.java        # Libreta de eventos
├── menu/                        # Menús (containers)
│   ├── CityHeartMenu.java       # Menú upgrade + zonas
│   ├── StorageAssignMenu.java   # Asignación de storage in/out
│   └── WorkerAssignMenu.java    # Asignación de trabajo al aldeano
├── screen/                      # Pantallas GUI (client-side)
│   ├── CityHeartScreen.java
│   ├── PanoramicViewScreen.java # Vista panorámica estilo mapa para zonas
│   └── ...
├── network/                     # Paquetes cliente↔servidor
├── data/                        # Data generators (recipes, loot tables, tags)
└── event/                       # Event handlers globales
```

## Convenciones

- **Performance**: escaneos periódicos (cada 20-60 ticks según trabajo), nunca por tick. Zonas fijas, sin detección dinámica.
- **Storage**: usar `Capabilities.ItemHandler.BLOCK` de NeoForge — soporta cualquier mod compatible automáticamente.
- **Registro**: todo via `DeferredRegister` en paquete `init/`.
- **GUI**: menús extienden `AbstractContainerMenu`, pantallas extienden `AbstractContainerScreen`. Comunicación via network packets.
- **Persistencia**: `SavedData` para datos de ciudad. `CompoundTag` para serialización de workers.
- **Idioma**: código en inglés, comentarios mínimos. Localizaciones en `assets/modworkers/lang/`.

## Milestones

### M1 — Esqueleto base ← ACTUAL
- Bloque City Heart (colocable, 5 niveles, menú de upgrade con depósito de materiales)
- WorkerEntity básica (spawn al contratar, sin AI todavía)
- Tool única con detección de contexto (click en CityHeart → menú, click en aldeano → asignar)
- Sistema de contratación con costo en XP
- Tab creativa del mod

### M2 — Pescador
- Banderín de pesca (bloque colocable, valida agua adyacente)
- FisherJob: timer + loot table vanilla simulada
- Integración storage (depositar pesca)

### M3 — Logger
- LoggerJob: busca árboles en zona, rompe tronco base, columna cae
- Lógica de detección de árboles (log + hoja adyacente)
- Desgaste de hacha del inventario

### M4 — Zonas + Vista panorámica
- PanoramicViewScreen: grilla de celdas 3×3 chunks sobre mapa
- Asignación de zonas a Logger, Forester, Pescador
- ForesterJob: planta saplings con separación mínima
- Expansión de rango al subir nivel del City Heart

### M5 — Farmer
- Sistema de plots individuales (no zonas genéricas)
- Asignación de tipo de crop via tool
- Cosecha al 100% de crecimiento, depósito en storage

### M6 — Minero
- Banderín del minero (define layer + sub-área)
- Patrón zigzag, 3 bloques de altura
- Relleno de huecos, colocación de antorchas
- Chequeo simple de lava (bloque destino únicamente)

### M7 — Libreta + Polish
- NotebookItem: registro global event-driven, 50 entradas
- Aviso actionbar por evento nuevo
- Balanceo general, polish visual, bug fixes
