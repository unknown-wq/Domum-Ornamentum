# dist

Compiled build of the Fabric / Minecraft 26.2 port (source in `../26.2/`).

The jar below is a **ready-to-install build** — nothing needs compiling to play, just drop it into
`mods/`. The sources it was built from live in `../26.2/`; the untouched NeoForge originals it was
ported from are in `../26.1/` and `../1.21.1/`.

| File | `domum_ornamentum-26.2-1.0.0.jar` |
|---|---|
| Minecraft | 26.2 |
| Loader | Fabric, loader ≥ 0.19.3 |
| Java | 25 |
| Requires | Fabric API 0.154.2+26.2 or newer |
| Environment | client **and** dedicated server |
| sha256 | `2e11ee0d4a1553f6a7a2ad7e337ca33433f56fd93b1d6acea9e765fb01c69763` |

Install: drop the jar and Fabric API into the `mods/` folder of a Fabric 26.2 profile or server.

Domum Ornamentum is a **content mod** and works on its own — no other mods required. It is also the
base layer for [BlockUI](https://github.com/unknown-wq/BlockUI),
[Structurize](https://github.com/unknown-wq/Structurize) and
[MineColonies](https://github.com/unknown-wq/minecolonies).

## Try it

Craft an **Architect's Cutter**, put the materials in, pick a shape from the middle list, take the
skinned block out on the right. Three creative tabs (general, extra blocks, floating carpets) hold
everything the mod adds.

## What changed in the port

NeoForge → Fabric, one hop, on upstream's already-ported 26.1 source base.

- **Registration** — `DeferredRegister`/`DeferredHolder` replaced with vanilla `Registry.register`
  behind `Supplier`-returning helpers, so existing `.get()` call sites were left alone.
- **Model pipeline rebuilt** — NeoForge's custom geometry loader became a Fabric
  `ModelLoadingPlugin` plus a `BlockStateModel` wrapper on the Fabric Rendering API; re-texturing
  moved from bake time to render time.
- **One mixin**, on `BlockBehaviour.Properties`, to carry the block's `ResourceKey<Block>` into the
  constructor — 26.2 requires it, and all 57 block classes build their properties themselves.
- **Datagen rewritten** on the Fabric API: 87 generators, output diffed against the upstream
  generated JSON as an oracle — **746 of 746 files reproduce**.

## Deliberately dropped

Read these before filing a bug — they are decisions, not regressions. The full log is
`../26.2/PORT-GAPS.md`, one row per cut, with a repair plan; each row has a matching
`TODO(port-26.2)` marker in the source (60 in total).

- **No JEI integration.** No JEI build exists for 26.2. The cutter, its recipes and crafting all
  work; only the JEI recipe category is gone.
- **Explosion resistance and block sounds no longer follow the skin material** — vanilla 26.2 has
  no position-aware `getExplosionResistance`/`getSoundType`, so blocks use their own base values.
- **No translucent placement preview**, no custom render types — immediate-mode render buffers were
  removed in 26.2.
- **Items are not tinted** (`BlockColor`/`ItemColor` are gone from vanilla); placed blocks tint
  correctly.
- **Items saved in ≤1.20 worlds load without their texture** — the NeoForge-only item load hook has
  no Fabric equivalent; the upgrade logic itself is ported and intact.

## Verification status

- **The pillar models no longer leave texture slots dangling.** The twelve `*_spec` pillar models
  inherited `minecraft:block/cube_all`, which binds all six faces and the particle to `#all`, while
  replacing its `elements` and defining only `column`/`base`/`capital`/`particle` — so `#all` was
  never resolved and the client logged `Unresolved texture references … #south-> #all` for every
  pillar model and for the three pillar items that inherit them. They now parent
  `minecraft:block/block`, which carries the display transforms and `gui_light` without the six face
  slots. Audited statically against this jar with MineColonies' `model_atlas_audit.py`
  (`NS=domum_ornamentum`), which resolves models the way `TextureSlots.Resolver` does:
  **162 unresolved references before, 0 after**, and no other finding in the report. The pillars
  were not looked at in a running client.
- `build` green; `compileJava` clean across the whole tree; `runDatagen` reproduces the oracle.
- Dedicated 26.2 server boots on a fresh world: `Done!`, zero `/ERROR]` lines.
- Client code compiles and loads; the rendering path has not been play-tested end to end. Please
  [open an issue](https://github.com/unknown-wq/Domum-Ornamentum/issues) if something looks wrong.

Rebuild with:

```sh
../gradle-dist/install.sh     # vendored Gradle 9.6.1 + Java 25
cd ../26.2
JAVA_HOME=/usr/lib/jvm/java-25-openjdk-amd64 /opt/gradle-9.6.1/bin/gradle build --no-daemon
```
