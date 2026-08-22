<h1 align="center">
  <img src="logo.png" alt="Domum Ornamentum logo" width="180">
  <br>
  Domum Ornamentum — Fabric port for Minecraft 26.2
</h1>

<p align="center">
  <b>Decorative and skinnable building blocks for Minecraft 26.2 on the Fabric loader.</b><br>
  Timber frames, shingles, bricks, paper walls, fancy doors and trapdoors, floating carpets,
  and the Architect's Cutter — an <b>unofficial</b> community port of
  <a href="https://github.com/ldtteam/Domum-Ornamentum">Domum Ornamentum</a> from NeoForge to Fabric.
</p>

<p align="center">
  <img alt="Minecraft 26.2" src="https://img.shields.io/badge/Minecraft-26.2-brightgreen?style=for-the-badge">
  <img alt="Fabric" src="https://img.shields.io/badge/Loader-Fabric%200.19.3-1976d2?style=for-the-badge">
  <img alt="Fabric API" src="https://img.shields.io/badge/Fabric%20API-0.154.2%2B26.2-1976d2?style=for-the-badge">
  <img alt="Java 25" src="https://img.shields.io/badge/Java-25-orange?style=for-the-badge">
  <img alt="License GPL-3.0" src="https://img.shields.io/badge/License-GPL--3.0-blue?style=for-the-badge">
</p>

<p align="center">
  <a href="#%EF%B8%8F-unofficial-port--read-this-first">Unofficial port</a> ·
  <a href="#-download">Download</a> ·
  <a href="#-do-you-need-this-jar">Do you need this jar?</a> ·
  <a href="#-the-other-ports">Other ports</a> ·
  <a href="#-what-this-mod-does">Features</a> ·
  <a href="#-installation">Installation</a> ·
  <a href="#-building-from-source">Build</a> ·
  <a href="#%EF%B8%8F-known-limitations">Limitations</a> ·
  <a href="#-issues-and-bug-reports">Issues</a> ·
  <a href="#-credits-and-license">Credits</a>
</p>

---

## ⚠️ Unofficial port — read this first

This repository is an **unofficial, community-maintained port to the Fabric loader**. It is not
affiliated with, endorsed by or supported by the original authors or LDTTeam — please do not send
them support requests about this build.

- **Report port bugs [here](https://github.com/unknown-wq/Domum-Ornamentum/issues), not upstream.**
  Anything caused by the move to Fabric 26.2 is this repository's doing.
- If the same bug also happens on the official NeoForge build, it belongs
  [upstream](https://github.com/ldtteam/Domum-Ornamentum/issues) instead.
- Original mod: [CurseForge](https://www.curseforge.com/minecraft/mc-mods/domum-ornamentum) ·
  [GitHub](https://github.com/ldtteam/Domum-Ornamentum) ·
  [LDTTeam Discord](https://discord.gg/Tb3PagMpaG)

**This is a port, not a fork with new features.** Every block, texture, recipe and line of game
logic is the original authors' work; what happens here is the move from **NeoForge to Fabric**.
See [Credits and license](#-credits-and-license).

**Port base:** upstream's own `port/26.1` branch, which had already carried the mod from Minecraft
1.21.1 to 26.1 on NeoForge with Java 25. That left **one axis to cross** — NeoForge → Fabric — plus
the 26.1 → 26.2 delta.

---

## 📦 Download

**The built mod jar lives in [`dist/`](dist/).** Grab it there — no build step required.

```
dist/domum_ornamentum-26.2-1.0.0.jar
```

Drop that file into your `mods/` folder together with the [Fabric API](https://modrinth.com/mod/fabric-api).
See [`dist/README.md`](dist/README.md) for the checksum and the full build record.

---

## 🧭 Do you need this jar?

Domum Ornamentum is a **standalone content mod** — it declares no mod dependencies beyond the
loader and Fabric API, and it works perfectly well on its own as a pure decoration mod. But it is
also a dependency of Structurize and MineColonies, and **the MineColonies Fabric port ships it
inside its own jar**, so the answer depends on what you are installing.

The MineColonies port is a single installable file that carries `blockui`, `domum_ornamentum` and
`structurize` in `META-INF/jars/` via Fabric's Jar-in-Jar, and the loader brings them up as
ordinary mods.

| What you are installing | Do you need `dist/domum_ornamentum-26.2-1.0.0.jar`? |
|---|---|
| [MineColonies](https://github.com/unknown-wq/minecolonies) (with or without Structurize) | **No** — it is already inside the MineColonies jar |
| [Structurize](https://github.com/unknown-wq/Structurize) standalone, without MineColonies | **Yes** — Structurize hard-depends on it |
| Domum Ornamentum on its own, as a decoration mod | **Yes** |

### ⚠️ Do not install it both ways

**A jar sitting in `mods/` shadows a nested one regardless of version, silently.** The candidate
sort in `ModPrioSorter#compare` (fabric-loader 0.19.3) is:

```
isRoot()  →  id  →  version  →  minNestLevel  →  parents
```

`isRoot()` comes **first**, so a loose jar in `mods/` wins over a nested one even when the nested
one is newer — bumping the nested version does not help. Nothing about the substitution appears in
the log; the classes from the loose jar simply execute, and a crash can end up pointing at source
lines that no longer exist in the loaded code.

**Check the startup log:** with the MineColonies jar installed, `domum_ornamentum` must appear
**indented under `minecolonies`** in the loaded-mod list. If it sits at the top level, there is a
stray file in `mods/`.

---

## 🧩 The other ports

This repository is one piece of a set. The goal of the whole set is to bring the
**[MineColonies](https://github.com/unknown-wq/minecolonies) mod family to Fabric on Minecraft 26.2**,
and MineColonies does not run alone — it needs its library mods. They are ported bottom-up,
starting with the leaves of the dependency tree, of which this mod is one.

| Mod | Fabric 26.2 port | Original (upstream) | Role in the stack |
|---|---|---|---|
| **Domum Ornamentum** | **you are here** | [ldtteam/Domum-Ornamentum](https://github.com/ldtteam/Domum-Ornamentum) | Skinnable decorative blocks. A leaf — no mod dependencies |
| **BlockUI** | [unknown-wq/BlockUI](https://github.com/unknown-wq/BlockUI) | [ldtteam/BlockUI](https://github.com/ldtteam/BlockUI) | XML-driven GUI framework. Also a leaf |
| **Structurize** | [unknown-wq/Structurize](https://github.com/unknown-wq/Structurize) | [ldtteam/Structurize](https://github.com/ldtteam/Structurize) | Blueprint scanning and placement. Needs both leaves |
| **MineColonies** | [unknown-wq/minecolonies](https://github.com/unknown-wq/minecolonies) | [ldtteam/minecolonies](https://github.com/ldtteam/minecolonies) | The colony-building mod itself |

```
BlockUI  ──┐
           ├──> Structurize ──> MineColonies
Domum Ornamentum ──────────────┘
```

> All of these are **ports, not forks with new features**. The gameplay, content and IDs are the
> original authors' work; what happens here is the move from **NeoForge to Fabric** and up to
> **Minecraft 26.2**.

The porting notes and tooling behind all of them live in
[unknown-wq/port-kit](https://github.com/unknown-wq/port-kit).

---

## 🏛 What this mod does

Domum Ornamentum ("ornamental home") adds **materially textured blocks**: one block shape that
takes on the texture, and the look, of whatever material you feed it. A single fence block becomes
a fence made of any wood, stone or supported modded material — without hundreds of separate block
registrations.

**Blocks and content**

- **Vanilla shapes, any material** — doors, trapdoors, fences, fence gates, slabs, stairs, walls
- **Decorative blocks** — timber frames (static and dynamic), shingles and shingle slabs, coloured
  bricks and brick stairs, panels, paper walls, pillars, posts, floating carpets, framed lights,
  fancy doors and fancy trapdoors, extra blocks and standing/laying barrels
- **The Architect's Cutter** — a fancy stonecutter: insert the materials, pick the shape from the
  middle list, take the finished skinned block out on the right
- **Tag-driven compatibility** — materials are read from block tags, so any mod that adds its
  planks, logs or stone to the usual vanilla tags is picked up automatically, with no patch here

Three creative tabs hold everything the mod adds: **Domum Ornamentum (DO)**,
**DO - Decorative Blocks** and **DO - Floating Carpets**.

**Port facts**

| | |
|---|---|
| Minecraft | 26.2 |
| Loader | Fabric Loader 0.19.3+ |
| Requires | Fabric API 0.154.2+26.2 |
| Java | 25 |
| Environment | client **and** dedicated server (both sides) |
| Mod id | `domum_ornamentum` |
| Mod version | 1.0.0 |
| License | GPL-3.0-only (same as upstream) |

Those values are not prose — they come from [`26.2/gradle.properties`](26.2/gradle.properties) and
[`26.2/src/main/resources/fabric.mod.json`](26.2/src/main/resources/fabric.mod.json).

---

## 🚀 Installation

**Players**

1. Install [Fabric Loader](https://fabricmc.net/use/installer/) 0.19.3 or newer for Minecraft 26.2.
2. Put [Fabric API](https://modrinth.com/mod/fabric-api) for 26.2 into your `mods/` folder.
3. Copy the jar from [`dist/`](dist/) into the same `mods/` folder.
4. Launch the game — the three Domum Ornamentum creative tabs should appear.

Java 25 is a hard requirement of Minecraft 26.2 itself, not of this mod.

**Servers**

Same steps on the server: Fabric Loader, Fabric API, and the jar in `mods/`. The mod is needed on
**both** sides — the client for the block models, the server for the block entities and recipes.

**Other mods**

Domum Ornamentum declares no mod dependencies beyond the loader and Fabric API. If you are also
installing MineColonies, read [Do you need this jar?](#-do-you-need-this-jar) first.

---

## 🔨 Building from source

The build targets **Java 25** and uses **Fabric Loom** on **Gradle 9.6.1**.

```sh
./gradle-dist/install.sh                       # installs Gradle 9.6.1 to /opt and OpenJDK 25
export JAVA_HOME=/usr/lib/jvm/java-25-openjdk-amd64

cd 26.2
/opt/gradle-9.6.1/bin/gradle build             # jar lands in 26.2/build/libs/
```

No dependency jars are needed — this mod is a leaf of the dependency tree.

Useful tasks: `runClient`, `runServer`, `runDatagen`. Minecraft 26.1+ ships unobfuscated, so the
build carries **no mappings line** — Yarn is neither used nor needed.

---

## 🧭 How the port was done

Starting from upstream's `port/26.1` branch, the loader was the one axis left to cross. The main
pieces of work:

- **Registration** — `DeferredRegister`/`DeferredHolder` replaced with vanilla `Registry.register`
  behind `Supplier`-returning helpers, so the existing `.get()` call sites stayed untouched.
- **Entry points** — NeoForge's annotated event bus replaced with `ModInitializer` and
  `ClientModInitializer`; the `@EventBusSubscriber` handlers became Fabric callbacks.
- **Networking** — payloads rebuilt on `CustomPacketPayload` + `StreamCodec` and registered
  through `PayloadTypeRegistry`.
- **The model pipeline** — the heart of the mod. NeoForge's custom geometry loader was replaced
  with a Fabric `ModelLoadingPlugin` plus a `BlockStateModel` wrapper on top of the Fabric
  Rendering API, moving re-texturing from bake time to render time.
- **Block ids** — 26.2 requires a `ResourceKey<Block>` on `BlockBehaviour.Properties` before the
  constructor runs; a small mixin supplies it, so all 57 block classes stayed as their authors
  wrote them. It is the mod's **only** mixin.
- **Data generation** — all 87 generators rewritten against the Fabric datagen API, with the
  upstream generated JSON kept as an oracle: **746 of 746 files reproduce**.

The detailed record lives in [`26.2/PORT-STATUS.md`](26.2/PORT-STATUS.md) and
[`26.2/PORT-GAPS.md`](26.2/PORT-GAPS.md).

### Verification status

- `build` green; `compileJava` clean across the whole tree; `runDatagen` reproduces the oracle.
- A dedicated 26.2 server boots on a fresh world: `Done!`, zero `/ERROR]` lines.
- **Pillar models fixed.** The twelve `*_spec` pillar models inherited `minecraft:block/cube_all`,
  which binds all six faces and the particle to `#all`, while replacing its `elements` and defining
  only `column`/`base`/`capital`/`particle` — so `#all` was never resolved and the client logged
  `Unresolved texture references … #south-> #all` for every pillar model and for the three pillar
  items that inherit them. They now parent `minecraft:block/block`, which carries the display
  transforms and `gui_light` without the six face slots. Audited statically against the shipped jar
  with MineColonies' `model_atlas_audit.py` (`NS=domum_ornamentum`), which resolves models the way
  `TextureSlots.Resolver` does: **162 unresolved references before, 0 after**, no other finding in
  the report. The pillars were not looked at in a running client.
- Client rendering compiles and loads but has **not** been visually play-tested end to end. Please
  [open an issue](https://github.com/unknown-wq/Domum-Ornamentum/issues) if something looks wrong.

---

## ⚠️ Known limitations

Some NeoForge-only hooks have no equivalent in Fabric or in vanilla 26.2. Where that happened the
original code was kept in place, commented out and logged rather than deleted — so every item
below is a known, documented, fixable gap rather than a mystery. **Read these before filing a
bug: they are decisions, not regressions.**

| Area | What differs from upstream | Impact |
|---|---|---|
| **JEI integration** | Removed — no JEI build exists for 26.2 yet | Architect's Cutter recipes do not show in JEI; the cutter, its recipes and crafting all work fully |
| **Explosion resistance by material** | Vanilla 26.2 has no position-aware `getExplosionResistance` | Blocks use their own base strength, not the inserted material's |
| **Block sounds by material** | Vanilla 26.2 has no position-aware `getSoundType` | Blocks use their base sound type, not the inserted material's |
| **Placement ghost preview** | Immediate-mode render buffers are gone in 26.2 | No translucent preview of the block being placed |
| **Item tinting** | `BlockColor`/`ItemColor` were removed from vanilla | Items render with the base model; **placed blocks tint correctly** |
| **Fluid overlay on timber frames** | NeoForge-only rendering hook | Waterlogged frames draw a plain water surface |
| **Legacy NBT upgrade** | NeoForge-only item load hook | Domum Ornamentum items saved in ≤1.20 worlds load without their texture; the upgrade logic itself is ported and intact |
| **Creative tab ordering** | `withTabsBefore` no longer exists | Tab order follows registration order instead |
| **Client rendering** | Verified to compile and to load, not visually play-tested end to end | Please report anything that looks wrong |

Each row maps to a `TODO(port-26.2)` marker in the source (60 in total) and to a row in
[`26.2/PORT-GAPS.md`](26.2/PORT-GAPS.md) with a concrete repair plan.

---

## 🐞 Issues and bug reports

**Found a problem? [Open an issue](https://github.com/unknown-wq/Domum-Ornamentum/issues) — please do.**
Bug reports are genuinely welcome; that is how the remaining rough edges get found.

- Report **port bugs here**, not to LDTTeam or the original authors. Anything caused by the move to
  Fabric 26.2 is this repository's doing, not upstream's.
- Helpful things to include: Minecraft / Fabric Loader / Fabric API versions, the full log
  (`logs/latest.log` or the crash report), the other mods installed, and the steps that
  reproduce it.
- If the same bug also happens on upstream's NeoForge build, it belongs
  [upstream](https://github.com/ldtteam/Domum-Ornamentum/issues) instead.

---

## 📁 Repository layout

```
.
├── dist/                      # ← the built mod jar, ready to drop into mods/
├── 26.2/                      # the Fabric 26.2 port — sources, build, port documentation
├── 26.1/                      # read-only snapshot of upstream port/26.1 (NeoForge 26.1, Java 25) — the port base
├── 1.21.1/                    # read-only snapshot of upstream version/1.21.1 (NeoForge 21.1) — reference for later mod fixes
├── porting-26.2/              # notes, rename tables and scripts collected while porting
├── PORTING-BUNDLE-26.2.md     # the porting-26.2/ notes glued into one document (in Russian)
└── gradle-dist/               # vendored Gradle 9.6.1 + toolchain installer
```

The two snapshot folders are upstream code, kept verbatim for reference and diffing. They are not
edited and are not part of the build.

---

## 🙏 Credits and license

**Domum Ornamentum is the work of OrionOnline (owner) and Raycoms, and contributors, published
under the [LDTTeam (Let's Dev Together)](https://github.com/ldtteam) umbrella.** Every block,
texture, recipe and line of game logic in this repository originates with them. All credit for the
mod belongs to its original authors and contributors:

- Upstream source: **[github.com/ldtteam/Domum-Ornamentum](https://github.com/ldtteam/Domum-Ornamentum)**
- CurseForge: [Domum Ornamentum](https://www.curseforge.com/minecraft/mc-mods/domum-ornamentum)
- Discord: [LDTTeam](https://discord.gg/Tb3PagMpaG)

This repository is an **unofficial, community-maintained port to the Fabric loader**. It is not
affiliated with, endorsed by or supported by the original authors or LDTTeam.

The upstream project is licensed under **GPL-3.0-only**, and so is this port — code and assets
alike. It is distributed under the terms of that licence; the full text is in
[`26.2/LICENSE`](26.2/LICENSE), and complete corresponding source for every jar in
[`dist/`](dist/) is this repository.
