<h1 align="center">
  <img src="logo.png" alt="Domum Ornamentum logo" width="180">
  <br>
  Domum Ornamentum — Fabric port for Minecraft 26.2
</h1>

<p align="center">
  <b>Decorative and skinnable building blocks for Minecraft 26.2 on the Fabric loader.</b><br>
  Timber frames, shingles, bricks, paper walls, fancy doors and trapdoors, floating carpets,
  and the Architect's Cutter — an unofficial community port of
  <a href="https://github.com/ldtteam/Domum-Ornamentum">LDTTeam's Domum Ornamentum</a> from NeoForge to Fabric.
</p>

<p align="center">
  <img alt="Minecraft 26.2" src="https://img.shields.io/badge/Minecraft-26.2-brightgreen?style=for-the-badge">
  <img alt="Fabric" src="https://img.shields.io/badge/Loader-Fabric%200.19.3-1976d2?style=for-the-badge">
  <img alt="Fabric API" src="https://img.shields.io/badge/Fabric%20API-0.154.2%2B26.2-1976d2?style=for-the-badge">
  <img alt="Java 25" src="https://img.shields.io/badge/Java-25-orange?style=for-the-badge">
  <img alt="License GPL-3.0" src="https://img.shields.io/badge/License-GPL--3.0-blue?style=for-the-badge">
</p>

<p align="center">
  <a href="#-download">Download</a> ·
  <a href="#-the-other-ports">Other ports</a> ·
  <a href="#-what-this-mod-does">Features</a> ·
  <a href="#-installation">Installation</a> ·
  <a href="#-building-from-source">Build</a> ·
  <a href="#%EF%B8%8F-known-limitations">Limitations</a> ·
  <a href="#-issues-and-bug-reports">Issues</a> ·
  <a href="#-credits-and-license">Credits</a>
</p>

---

## 🧩 The other ports

This repository is one piece of a set. The goal of the whole set is to bring the
**[MineColonies](https://github.com/unknown-wq/minecolonies) mod family to Fabric on Minecraft 26.2**,
and MineColonies does not run alone — it needs its library mods. They are ported bottom-up,
starting with the leaf of the dependency tree, which is this mod.

| Mod | Fabric 26.2 port | Original (upstream) | Role in the stack |
|---|---|---|---|
| **Domum Ornamentum** | **you are here** | [ldtteam/Domum-Ornamentum](https://github.com/ldtteam/Domum-Ornamentum) | Skinnable decorative blocks. No dependencies — ported first |
| **BlockUI** | [unknown-wq/BlockUI](https://github.com/unknown-wq/BlockUI) | [ldtteam/BlockUI](https://github.com/ldtteam/BlockUI) | XML-driven GUI framework |
| **Structurize** | [unknown-wq/Structurize](https://github.com/unknown-wq/Structurize) | [ldtteam/Structurize](https://github.com/ldtteam/Structurize) | Schematic placement and building tools |
| **MineColonies** | [unknown-wq/minecolonies](https://github.com/unknown-wq/minecolonies) | [ldtteam/minecolonies](https://github.com/ldtteam/minecolonies) | The colony-building mod itself |

> All of these are **ports, not forks with new features**. The gameplay, content and IDs are the
> upstream authors' work; what happens here is the move from **NeoForge to Fabric** and up to
> **Minecraft 26.2**.

---

## 📦 Download

**The built mod jar lives in [`dist/`](dist/).** Grab it there — no build step required.

```
dist/domum_ornamentum-26.2-1.0.0.jar
```

Drop that file into your `mods/` folder together with the [Fabric API](https://modrinth.com/mod/fabric-api).

---

## 🏛 What this mod does

Domum Ornamentum ("ornamental home") adds **materially textured blocks**: one block shape that
takes on the texture, and the look, of whatever material you feed it. A single fence block becomes
a fence made of any wood, stone or supported modded material — without hundreds of separate block
registrations.

**Blocks and content**

- **Vanilla shapes, any material** — doors, trapdoors, fences, fence gates, slabs, stairs, walls
- **Decorative blocks** — timber frames (static and dynamic), shingles and shingle slabs, bricks
  and brick stairs, panels, paper walls, pillars, posts, floating carpets, framed lights,
  fancy doors and fancy trapdoors, extra blocks and barrels
- **The Architect's Cutter** — a fancy stonecutter: insert the materials, pick the shape from the
  list, take the finished skinned block out on the right
- **Tag-driven compatibility** — materials are read from block tags, so any mod that adds its
  planks or logs to the usual vanilla tags is picked up automatically

**Port facts**

| | |
|---|---|
| Minecraft | 26.2 |
| Loader | Fabric Loader 0.19.3+ |
| Requires | Fabric API 0.154.2+26.2 |
| Java | 25 |
| Environment | client **and** dedicated server (both sides) |
| Mod id | `domum_ornamentum` |
| License | GPL-3.0-only (same as upstream) |

---

## 🚀 Installation

**Players**

1. Install [Fabric Loader](https://fabricmc.net/use/installer/) 0.19.3 or newer for Minecraft 26.2.
2. Put [Fabric API](https://modrinth.com/mod/fabric-api) for 26.2 into your `mods/` folder.
3. Copy the jar from [`dist/`](dist/) into the same `mods/` folder.
4. Launch the game — three Domum Ornamentum creative tabs should appear.

**Servers**

Same steps on the server: Fabric Loader, Fabric API, and the jar in `mods/`. The mod is needed on
both sides — clients for the block models, the server for the block entities and recipes.

**Other mods**

Domum Ornamentum is standalone: it declares no mod dependencies beyond the loader and Fabric API.
It is the base layer for BlockUI, Structurize and MineColonies, but it works perfectly well on its
own as a pure decoration mod.

---

## 🔨 Building from source

The build targets **Java 25** and uses **Fabric Loom** on **Gradle 9.6.1**.

```sh
./gradle-dist/install.sh                       # installs Gradle 9.6.1 to /opt and OpenJDK 25
export JAVA_HOME=/usr/lib/jvm/java-25-openjdk-amd64

cd 26.2
/opt/gradle-9.6.1/bin/gradle build             # jar lands in 26.2/build/libs/
```

Useful tasks: `runClient`, `runServer`, `runDatagen`. Minecraft 26.1+ ships unobfuscated, so the
build carries **no mappings line** — Yarn is neither used nor needed.

---

## 🧭 How the port was done

The starting point was upstream's own `port/26.1` branch, which had already taken the mod from
Minecraft 1.21.1 to 26.1 on NeoForge with Java 25. That left one axis to cross — **the loader** —
plus the 26.1 → 26.2 delta. The main pieces of work:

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
  wrote them.
- **Data generation** — all 87 generators rewritten against the Fabric datagen API, with the
  upstream generated JSON kept as an oracle: **746 of 746 files reproduce**.

Status: `build` is green, and a dedicated server on a fresh world reaches `Done!` with zero error
lines. The detailed record lives in [`26.2/PORT-STATUS.md`](26.2/PORT-STATUS.md) and
[`26.2/PORT-GAPS.md`](26.2/PORT-GAPS.md).

---

## ⚠️ Known limitations

Some NeoForge-only hooks have no equivalent in Fabric or in vanilla 26.2. Where that happened the
original code was kept in place, commented out and logged rather than deleted — so every item
below is a known, documented, fixable gap rather than a mystery.

| Area | What differs from upstream | Impact |
|---|---|---|
| **JEI integration** | Removed — no JEI build exists for 26.2 yet | Architect's Cutter recipes do not show in JEI; the cutter itself works fully |
| **Explosion resistance by material** | Vanilla 26.2 has no position-aware `getExplosionResistance` | Blocks use their own base strength, not the inserted material's |
| **Block sounds by material** | Vanilla 26.2 has no position-aware `getSoundType` | Blocks use their base sound type, not the inserted material's |
| **Placement ghost preview** | Immediate-mode render buffers are gone in 26.2 | No translucent preview of the block being placed |
| **Item tinting** | `BlockColor`/`ItemColor` were removed from vanilla | Items render with the base model; **placed blocks tint correctly** |
| **Fluid overlay on timber frames** | NeoForge-only rendering hook | Waterlogged frames draw a plain water surface |
| **Legacy NBT upgrade** | NeoForge-only item load hook | Domum Ornamentum items saved in ≤1.20 worlds load without their texture |
| **Creative tab ordering** | `withTabsBefore` no longer exists | Tab order follows registration order instead |
| **Client rendering** | Verified to compile and to load, not visually play-tested end to end | Please report anything that looks wrong |

Each row maps to a `TODO(port-26.2)` marker in the source and to a row in
[`26.2/PORT-GAPS.md`](26.2/PORT-GAPS.md) with a concrete repair plan.

---

## 🐞 Issues and bug reports

**Found a problem? [Open an issue](https://github.com/unknown-wq/Domum-Ornamentum/issues) — please do.**
Bug reports are genuinely welcome; that is how the remaining rough edges get found.

- Report **port bugs here**, not to LDTTeam. Anything caused by the move to Fabric 26.2 is this
  repository's doing, not upstream's.
- Helpful things to include: Minecraft / Fabric Loader / Fabric API versions, the full log
  (`logs/latest.log` or the crash report), the other mods installed, and the steps that
  reproduce it.
- If the same bug also happens on upstream's NeoForge build, it belongs
  [upstream](https://github.com/ldtteam/Domum-Ornamentum/issues) instead.

---

## 📁 Repository layout

```
.
├── dist/            # ← the built mod jar, ready to drop into mods/
├── 26.2/            # the Fabric 26.2 port — sources, build, port documentation
├── 26.1/            # read-only snapshot of upstream port/26.1 (NeoForge 26.1, Java 25) — the port base
├── 1.21.1/          # read-only snapshot of upstream version/1.21.1 (NeoForge 21.1) — reference for later mod fixes
├── porting-26.2/    # notes, rename tables and scripts collected while porting
└── gradle-dist/     # vendored Gradle 9.6.1 + toolchain installer
```

The two snapshot folders are upstream code, kept verbatim for reference and diffing. They are not
edited and are not part of the build.

---

## 🙏 Credits and license

**Domum Ornamentum is the work of [LDTTeam (Let's Dev Together)](https://github.com/ldtteam)** —
the team behind MineColonies, Structurize and BlockUI. Every block, texture, recipe and line of
game logic in this repository originates with them. All credit for the mod belongs to its original
authors and contributors:

- Upstream source: **[github.com/ldtteam/Domum-Ornamentum](https://github.com/ldtteam/Domum-Ornamentum)**
- CurseForge: [Domum Ornamentum](https://www.curseforge.com/minecraft/mc-mods/domum-ornamentum)
- Discord: [LDTTeam](https://discord.gg/Tb3PagMpaG) · support them on [Patreon](https://www.patreon.com/Minecolonies)

This repository is an **unofficial, community-maintained port to the Fabric loader**. It is not
affiliated with, endorsed by or supported by LDTTeam — please do not send them support requests
about this build.

Licensed under **[GPL-3.0-only](26.2/LICENSE)**, the same license as the upstream project, and
distributed under its terms.
