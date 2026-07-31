# FINDINGS-C — блочные модели, бейк, кастомные лоадеры и рендер на Fabric / Minecraft 26.2

Всё, что пришлось выяснить самому: `NOTES-C.md` подробно описывает рендереры **сущностей** и экраны,
но про **блочные модели, кастомные модель-лоадеры и запекание** там нет ни строки. Ниже — карта
замен, каждая с ссылкой на файл:строку в `/opt/mc-src` или на jar в `/root/.gradle/caches`.

Проверялось на: `minecraft 26.2`, `fabric-api 0.154.2+26.2`
(`fabric-model-loading-api-v1 8.0.15`, `fabric-renderer-api-v1 14.1.2`, `fabric-rendering-v1 25.3.1`,
`fabric-block-getter-api-v2 2.0.7`).

> **Важно про `/opt/mc-src`.** Это дерево — уже **пропатченный Fabric'ом** Minecraft: ванильные
> интерфейсы в нём наследуют Fabric-интерфейсы (`BlockStateModel extends FabricBlockStateModel`,
> `BlockGetter extends … FabricBlockGetter`). То есть FRAPI не «сбоку», а вшит в игру, и его методы
> видны прямо на ванильных типах. **Но** сырой `minecraft-merged-deobf-26.2.jar` из
> `~/.gradle/caches/fabric-loom/minecraftMaven/` этих инъекций не содержит — офлайн-`javac` по §11
> `NOTES-C` даёт на них ложное `cannot find symbol`. Список известных ложных срабатываний в §9.

---

## 0. Сводная таблица «что чем заменяется» (модели и рендер блоков)

| NeoForge 26.1 / старый Fabric | 26.2 | Подтверждение |
|---|---|---|
| `net.minecraft.client.resources.model.BakedModel` | **не существует.** Блочная модель — `net.minecraft.client.renderer.block.dispatch.BlockStateModel` | `/opt/mc-src/net/minecraft/client/renderer/block/dispatch/BlockStateModel.java` |
| `BakedModel#getQuads(state, dir, rand)` | `BlockStateModel#collectParts(RandomSource, List<BlockStateModelPart>)`, затем `BlockStateModelPart#getQuads(@Nullable Direction)` | `BlockStateModel.java:24`, `BlockStateModelPart.java:16` |
| `BakedModel#getParticleIcon()` | `BlockStateModel#particleMaterial()` → `Material.Baked` | `BlockStateModel.java:26` |
| `SimpleBakedModel.Builder` | **нет.** Ближайшее — `record SimpleModelWrapper(QuadCollection, boolean, Material.Baked)`, создаётся только на этапе бейка | `/opt/mc-src/net/minecraft/client/resources/model/SimpleModelWrapper.java:23` |
| `ChunkRenderTypeSet`, `BakedModel#getRenderTypes(...)` | **нет.** Слой — свойство **каждого квадра**: `BakedQuad.MaterialInfo#layer()` → `ChunkSectionLayer{SOLID,CUTOUT,TRANSLUCENT}` | `/opt/mc-src/net/minecraft/client/resources/model/geometry/BakedQuad.java:62`, `/opt/mc-src/net/minecraft/client/renderer/chunk/ChunkSectionLayer.java:12` |
| `ModelData` / `ModelProperty` (канал BE → модель) | `RenderDataBlockEntity#getRenderData()` + `BlockGetter#getBlockEntityRenderData(BlockPos)` (fabric-block-getter-api-v2). Либо вообще не нужен — см. §3 | `/opt/mc-src/net/minecraft/world/level/BlockGetter.java:25` |
| `IQuadTransformer` / `QuadTransformers` | FRAPI `QuadEmitter` (мутируешь квадр между `fromBakedQuad` и `emit`) или `QuadTransform` (`boolean transform(MutableQuadView)`) через `pushTransform`/`popTransform` | `fabric-renderer-api-v1`: `…v1/mesh/QuadEmitter`, `…/mesh/QuadTransform` |
| `IGeometryLoader` + `ModelEvent.RegisterGeometryLoaders` | `UnbakedModelDeserializer.register(Identifier, …)` — **но диспетчер читает ключ `"fabric:type"`, а не `"loader"`** (§2) | `net.fabricmc.fabric.impl.client.model.loading.UnbakedModelJsonDeserializer` (декомпиляция байткода) |
| `IUnbakedGeometry#bake(IGeometryBakingContext, …)` | `UnbakedGeometry#bake(TextureSlots, ModelBaker, ModelState, ModelDebugName) -> QuadCollection` — возвращает **квадры**, а не модель | `/opt/mc-src/net/minecraft/client/resources/model/geometry/UnbakedGeometry.java:15` |
| `UnbakedModel#bake(baker, spriteGetter, modelState)` | `UnbakedModel` — чисто **данные** JSON-файла: `geometry()`, `parent()`, `textureSlots()`, `transforms()`, `ambientOcclusion()`, `guiLight()`. Метода `bake` на нём нет | `/opt/mc-src/net/minecraft/client/resources/model/UnbakedModel.java` |
| `net.minecraft.client.color.block.BlockColor` | **удалён.** `BlockTintSource` + per-block `List<BlockTintSource>` | `/opt/mc-src/net/minecraft/client/color/block/BlockTintSource.java` |
| `net.minecraft.client.color.item.ItemColor`, `Minecraft#getItemColors()` | **удалены.** Тинт предмета — `ItemTintSource` из item-model JSON | `/opt/mc-src/net/minecraft/client/color/item/ItemTintSources.java` |
| `ItemBlockRenderTypes.setRenderLayer`, fabric `BlockRenderLayerMap` | **удалены.** Слой = альфа спрайта либо `"force_translucent"` в материале модели | `/opt/mc-src/net/minecraft/client/resources/model/sprite/Material.java` |
| `net.minecraft.client.renderer.item.ItemProperties` | **удалён.** Оверрайды моделей предметов — декларативные `SelectItemModel`/`RangeSelectItemModel`/`ConditionalItemModel` в `assets/<ns>/items/<item>.json` | `/opt/mc-src/net/minecraft/client/renderer/item/` |
| `RenderStateShard`, `RenderType.create(name, fmt, mode, size, …, CompositeState)` | **удалены.** `RenderType.create(String, RenderSetup)` поверх Blaze3D `RenderPipeline` | `/opt/mc-src/net/minecraft/client/renderer/rendertype/RenderType.java:41` |

---

## 1. `BakedModel` → `BlockStateModel`: точная форма

- **Было (NeoForge 26.1):** одна `BakedModel` на всё — блок и предмет: `getQuads(state, side, rand,
  ModelData, RenderType)`, `getRenderTypes(...)`, `getRenderPasses(...)`, `getOverrides()`.
- **Стало (26.2):** конвейеры блока и предмета разведены полностью.
  ```java
  // /opt/mc-src/net/minecraft/client/renderer/block/dispatch/BlockStateModel.java
  public interface BlockStateModel extends FabricBlockStateModel {
      void collectParts(RandomSource random, List<BlockStateModelPart> output);
      Material.Baked particleMaterial();
      @BakedQuad.MaterialFlags int materialFlags();
      default boolean hasMaterialFlag(int flag);

      interface Unbaked extends ResolvableModel { BlockStateModel bake(ModelBaker); … }
      interface UnbakedRoot extends ResolvableModel {
          BlockStateModel bake(BlockState, ModelBaker);
          Object visualEqualityGroup(BlockState);
      }
      class SimpleCachedUnbakedRoot implements UnbakedRoot { … }
  }

  // .../block/dispatch/BlockStateModelPart.java
  public interface BlockStateModelPart extends FabricBlockStateModelPart {
      List<BakedQuad> getQuads(@Nullable Direction direction);
      boolean useAmbientOcclusion();
      Material.Baked particleMaterial();
      @BakedQuad.MaterialFlags int materialFlags();
  }
  ```
- **Подтверждено:** `/opt/mc-src/net/minecraft/client/renderer/block/dispatch/BlockStateModel.java`,
  `BlockStateModelPart.java`, `SingleVariant.java`.
- **Комментарий:** готовые формы для копирования — `SingleVariant` (одна часть), `WeightedVariants`,
  `net.minecraft.client.renderer.block.model.{CompositeBlockModel, ConditionalBlockModel,
  BlockStateModelWrapper, SpecialBlockModelWrapper, EmptyBlockModel}`. Предметная сторона совсем
  другая: `net.minecraft.client.renderer.item.{ItemModel, ItemStackRenderState, ItemModelResolver}` —
  общий враппер «на блок и на предмет сразу» сделать нельзя.

### `BakedQuad` — теперь immutable record
```java
public record BakedQuad(Vector3fc position0..3, long packedUV0..3, Direction direction,
                        BakedQuad.MaterialInfo materialInfo) {
    public static final int FLAG_TRANSLUCENT = 1;
    public static final int FLAG_ANIMATED    = 2;
    public record MaterialInfo(TextureAtlasSprite sprite, ChunkSectionLayer layer,
                               RenderType itemRenderType, int tintIndex, boolean shade, int lightEmission) {
        public boolean isTinted();
        public @MaterialFlags int flags();
    }
}
```
**Подтверждено:** `/opt/mc-src/net/minecraft/client/resources/model/geometry/BakedQuad.java`.
**Комментарий:** `getVertices():int[]`, мутабельные `quad.sprite` / `quad.tintIndex` — всё исчезло.
Любой код, который «правил квадры на месте» (типичный приём NeoForge-ретекстуринга), переписывается
через `QuadEmitter` (§4). Спрайт квадра — `quad.materialInfo().sprite()`, имя спрайта —
`sprite.contents().name()`, атлас — `sprite.atlasLocation()`.

---

## 2. `IGeometryLoader` → Fabric: **ключ в JSON называется `fabric:type`, а не `loader`**

- **Было (NeoForge):** `{"loader": "<modid>:<name>", …}` в файле модели, лоадер регистрируется на
  `ModelEvent.RegisterGeometryLoaders`.
- **Стало (26.2 Fabric):** прямой аналог есть —
  ```java
  UnbakedModelDeserializer.register(Identifier id, UnbakedModelDeserializer deserializer);
  // interface: UnbakedModel deserialize(JsonObject, JsonDeserializationContext);
  ```
  но диспетчер `net.fabricmc.fabric.impl.client.model.loading.UnbakedModelJsonDeserializer` читает
  **`"fabric:type"`** и ничего больше. Поддерживаются две формы:
  `"fabric:type": "<ns>:<id>"` и `"fabric:type": {"id": "<ns>:<id>", "optional": true}`.
- **Подтверждено:** `javap -p -c` по
  `~/.gradle/caches/modules-2/files-2.1/net.fabricmc.fabric-api/fabric-model-loading-api-v1/8.0.15+c80601bb9e/…jar`,
  класс `UnbakedModelJsonDeserializer#deserialize`: в байткоде литерал `"fabric:type"`, затем
  `Identifier.parse` → `UnbakedModelDeserializer.get(id)`.
- **Комментарий (важно для портов Forge/NeoForge-модов):**
  1. Чужой ключ `"loader"` **не ломает загрузку**. Ванильный `CuboidModel.Deserializer` читает только
     `elements`, `parent`, `textures`, `ambientocclusion`, `display`, `gui_light` и молча игнорирует
     всё остальное (`/opt/mc-src/net/minecraft/client/resources/model/cuboid/CuboidModel.java`).
     Модель `{"parent": "…", "loader": "…"}` просто загрузится как обычный «наследую родителя» —
     то есть **сотни готовых JSON можно не трогать**.
  2. Отсюда общий рецепт: если поведение можно навесить **по блоку**, а не по файлу модели —
     навешивай по блоку через `ModelLoadingPlugin` (§3) и не трогай ресурсы вовсе. Это ещё и
     надёжнее: блок, у которого модель потеряла маркер, всё равно получит поведение.
  3. `UnbakedModelDeserializer` возвращает `UnbakedModel`, то есть **только данные файла модели**
     (§0). Полноценную кастомную блочную модель через него не сделать — для этого есть
     `CustomUnbakedBlockStateModel` (регистрируется `MapCodec`-ом и парсится из **blockstate**-JSON,
     не из model-JSON) либо `ModelLoadingPlugin`.

### Полный API `fabric-model-loading-api-v1` 8.0.15 (`javap`)
```java
interface ModelLoadingPlugin { static void register(ModelLoadingPlugin); void initialize(Context); }
interface ModelLoadingPlugin.Context {
    void registerBlockStateResolver(Block, BlockStateResolver);
    <T> void addModel(ExtraModelKey<T>, UnbakedExtraModel<T>);
    Event<ModelModifier.OnLoad>          modifyModelOnLoad();
    Event<ModelModifier.OnLoadBlock>     modifyBlockModelOnLoad();
    Event<ModelModifier.BeforeBakeBlock> modifyBlockModelBeforeBake();
    Event<ModelModifier.AfterBakeBlock>  modifyBlockModelAfterBake();
    Event<ModelModifier.BeforeBakeItem>  modifyItemModelBeforeBake();
    Event<ModelModifier.AfterBakeItem>   modifyItemModelAfterBake();
}
interface ModelModifier.AfterBakeBlock {
    BlockStateModel modifyModelAfterBake(BlockStateModel, Context);   // Context: state(), sourceModel(), baker()
}
interface ModelModifier.BeforeBakeBlock {
    BlockStateModel.UnbakedRoot modifyModelBeforeBake(BlockStateModel.UnbakedRoot, Context); // state(), baker()
}
interface BlockStateResolver { void resolveBlockStates(Context); }  // Context: block(), setModel(BlockState, UnbakedRoot)
interface CustomUnbakedBlockStateModel extends BlockStateModel.Unbaked {
    static void register(Identifier, MapCodec<? extends CustomUnbakedBlockStateModel>);
    MapCodec<? extends CustomUnbakedBlockStateModel> codec();
}
// фазы для Event#register(Identifier phase, listener):
ModelModifier.OVERRIDE_PHASE / DEFAULT_PHASE / WRAP_PHASE / WRAP_LAST_PHASE
// готовые абстрактные врапперы:
package …v1.wrapper: WrapperBlockStateModel, WrapperUnbakedRootBlockStateModel,
                     WrapperUnbakedModel, WrapperUnbakedItemModel, WrapperBakedItemModel
```

---

## 3. Данные блок-сущности → модель: **`ModelData` не нужен вовсе**

- **Было (NeoForge):** `BlockEntity#getModelData()` → `ModelData` (ключи `ModelProperty`), модель
  получала его параметром `getQuads(..., ModelData data, ...)`.
- **Стало (26.2):** два независимых механизма, оба рабочие.
  1. **Прямой (проще; использован в этом порте).** FRAPI добавляет каждому `BlockStateModel`:
     ```java
     // net/fabricmc/fabric/api/client/renderer/v1/model/FabricBlockStateModel
     default void emitQuads(QuadEmitter emitter, BlockAndTintGetter level, BlockPos pos,
                            BlockState state, RandomSource random, Predicate<Direction> cullTest);
     default Object          createGeometryKey(BlockAndTintGetter, BlockPos, BlockState, RandomSource);
     default Material.Baked  particleMaterial(BlockAndTintGetter, BlockPos, BlockState);
     default int             materialFlags(BlockAndTintGetter, BlockPos, BlockState, RandomSource);
     ```
     то есть **уровень и позиция уже на входе**, и блок-сущность читается напрямую. Отдельного
     канала передачи данных не требуется в принципе.
  2. **Снимок (правильнее для мутабельного состояния).** `fabric-block-getter-api-v2`:
     ```java
     interface RenderDataBlockEntity { default Object getRenderData(); }   // реализуй на BlockEntity
     interface FabricBlockGetter     { default Object getBlockEntityRenderData(BlockPos); }
     ```
     `BlockGetter` **уже** расширяет `FabricBlockGetter` в 26.2, так что вызывать можно прямо на
     `BlockAndTintGetter`. Регион чанка снимает значение на главном потоке — это точный эквивалент
     `ModelData` и единственный безопасный способ читать мутабельное состояние BE из воркера
     чанк-билдера.
- **Подтверждено:** `javap` по `fabric-renderer-api-v1-14.1.2` и `fabric-block-getter-api-v2-2.0.7`;
  `/opt/mc-src/net/minecraft/world/level/BlockGetter.java:25`
  (`public interface BlockGetter extends LevelHeightAccessor, FabricBlockGetter`).
- **Комментарий / грабли:**
  - `createGeometryKey(...)` по умолчанию возвращает `null`, и это **выключает кэш геометрии**.
    Если модель зависит от данных BE — верни объект с корректными `equals`/`hashCode`
    (у нас `record GeometryKey(BlockState, MaterialTextureData)`), иначе одинаковые соседние блоки
    будут пересчитываться каждый раз, а при неверном ключе — наоборот, покажут чужую текстуру.
  - `materialFlags(...)` надо переопределять вместе с `emitQuads`, если ретекстур может добавить
    полупрозрачность или анимацию: по флагам рендерер решает, ждать ли от блока translucent-геометрию.
    Забудешь — стекло-материал молча пропадёт из translucent-прохода.
  - `emitQuads` вызывается **безусловно** для каждого блока: `SectionCompilerMixin`
    (fabric-renderer-api) перенаправляет `ModelBlockRenderer#tesselateBlock` на
    `AltModelBlockRenderer#tesselateBlock(QuadEmitter, …, BlockStateModel, seed)`. Никакого
    «opt-in» и никаких `instanceof`-быстрых путей в этом миксине нет.
  - После изменения данных BE нужно попросить перебейк: `level.setBlocksDirty(pos, oldState, newState)`
    (замена NeoForge `requestModelDataUpdate()`).

---

## 4. `IQuadTransformer` → `QuadEmitter`: как перетекстурировать квадр

- **Было (NeoForge):** `quad.sprite = newSprite;` + правка `quad.getVertices()[i]` через
  `Float.intBitsToFloat`, плюс `QuadTransformers.applyingColor(argb)`.
- **Стало (26.2):**
  ```java
  emitter.cullFace(cullFace);          // ВАЖНО: до fromBakedQuad
  emitter.fromBakedQuad(quad);         // UV попадают в АТЛАСНЫХ координатах исходного спрайта
  emitter.ambientOcclusion(part.useAmbientOcclusion() ? TriState.DEFAULT : TriState.FALSE);
  emitter.shadeMode(ShadeMode.VANILLA);

  // 1) нормализовать UV обратно в 0..1 внутри СТАРОГО спрайта
  TextureAtlasSprite old = quad.materialInfo().sprite();
  for (int v = 0; v < 4; v++) {
      float u = (emitter.u(v) - old.getU0()) / (old.getU1() - old.getU0());
      float w = (emitter.v(v) - old.getV0()) / (old.getV1() - old.getV0());
      emitter.uv(v, u, w);
  }
  // 2) интерполировать их в НОВЫЙ спрайт + обновить атлас/слой/анимацию/itemRenderType
  emitter.materialBake(newMaterialBaked, MutableQuadView.BAKE_NORMALIZED);

  emitter.multiplyColor(argb);   // тинт
  emitter.tintIndex(-1);         // чтобы не тинтануло второй раз
  emitter.emit();
  ```
- **Подтверждено:** `javap -c` по `fabric-renderer-api-v1-14.1.2`:
  `MutableQuadView#materialBake` → `QuadSpriteBaker.bakeSprite(quad, sprite, flags)` → `interpolate`;
  `postMaterialBake(Material.Baked)` ставит `atlas`, `animated`, `chunkLayer`, `itemRenderType`,
  но **UV не трогает**.
- **Комментарий / грабли:**
  - **`BAKE_NORMALIZED` (бит `32`) обязателен.** Без него `bakeSprite` считает, что UV в ванильном
    пространстве элементов 0..16, и делит их на 16 — текстура «съедется» в угол спрайта.
    Проверено по байткоду `QuadSpriteBaker#bakeSprite` (`bipush 32; iand`).
  - Порядок вызовов — не косметика: канонический ванильный энкодер
    `net.fabricmc.fabric.impl.client.renderer.VanillaBlockModelPartEncoder#emitQuads` делает ровно
    `cullFace → fromBakedQuad → ambientOcclusion → shadeMode → emit`. `fromBakedQuad` перетирает
    часть состояния эмиттера, поэтому `cullFace` ставится до него.
  - **Семантика `Predicate<Direction> cullTest`: `true` = грань надо ПРОПУСТИТЬ.** В том же энкодере
    `if (cullTest.test(face)) continue;`. Легко перепутать и получить пустую модель.
  - Цикл по граням: `for (int i = 0; i <= ModelHelper.NULL_FACE_ID; i++)`, где `NULL_FACE_ID == 6`
    и `ModelHelper.faceFromIndex(6) == null` (бакет «без cull-грани»). Предикат вызывается и с `null`.
  - `QuadView` **не отдаёт спрайт**. Если ты внутри `QuadTransform`, а не итерируешь `BakedQuad`
    сам, спрайт ищется через `SpriteFinder.find(QuadView)` (`…v1/sprite/SpriteFinder`, добывается
    из `FabricTextureAtlas#spriteFinder()`). Проще итерировать части модели самому — там
    `quad.materialInfo().sprite()` под рукой.
  - `Material.Baked` — это `record Baked(TextureAtlasSprite sprite, boolean forceTranslucent)`;
    собирается вручную, конструктор публичный.

---

## 5. Тинты: `BlockColor`/`ItemColor` → `BlockTintSource` / `ItemTintSource`

- **Было:** `BlockColors#getColor(state, level, pos, tintIndex)` и `ItemColors#getColor(stack, tintIndex)`;
  `tintIndex` — произвольное int-значение, в которое моды любили паковать данные.
- **Стало:**
  ```java
  // /opt/mc-src/net/minecraft/client/color/block/BlockTintSource.java
  public interface BlockTintSource {
      int color(BlockState state);
      default int colorInWorld(BlockState, BlockAndTintGetter, BlockPos);
      default int colorAsTerrainParticle(BlockState, BlockAndTintGetter, BlockPos);
      default Set<Property<?>> relevantProperties();
  }
  // /opt/mc-src/net/minecraft/client/color/block/BlockColors.java
  public List<BlockTintSource> getTintSources(BlockState);
  public @Nullable BlockTintSource getTintSource(BlockState, int layer);
  public void register(List<BlockTintSource> layers, Block... blocks);
  ```
  Регистрация на Fabric: `BlockColorRegistry.register(List<BlockTintSource>, Block...)`
  (`fabric-rendering-v1`, пакет `net.fabricmc.fabric.api.client.rendering.v1`). `ColorProviderRegistry`
  **не существует** — это имя из старого Fabric API, в 26.2 его нет ни в одном jar.
- **Подтверждено:** `/opt/mc-src/net/minecraft/client/color/block/`, `…/color/item/`;
  `javap` по `fabric-rendering-v1-25.3.1` (там ровно `BlockColorRegistry` + `ColorResolverRegistry`,
  ничего для предметов).
- **Комментарий / главные грабли:**
  - **`tintIndex` квадра теперь — индекс слоя** в `List<BlockTintSource>` блока, с проверкой границ.
    Любая схема «упакуем данные в tintIndex» мертва.
  - **Для предметов кодового API тинта нет вообще.** `Minecraft#getItemColors()` удалён; тинт
    описывается в item-model-JSON (`ItemTintSources`: `Constant`, `Dye`, `GrassColorSource`,
    `MapColor`, `Potion`, `Firework`, `TeamColor`, `CustomModelDataSource`).
  - Практичный обход для блоков: если ты и так эмитишь квадры сам (§4) — посчитай цвет на месте и
    вмешай его в вершины (`multiplyColor`), а `tintIndex` выстави `-1`. Регистрация тинт-сорса
    тогда не нужна вовсе.

---

## 6. Слои рендера: кода больше нет

- **Было:** `ItemBlockRenderTypes.setRenderLayer(block, RenderType.cutout())`, на Fabric —
  `BlockRenderLayerMap.INSTANCE.putBlock(...)`.
- **Стало:** обоих API нет. Слой вычисляется на квадр: `BakedQuad.MaterialInfo.of(material,
  transparency, …)` вызывает `ChunkSectionLayer.byTransparency(transparency)`, где `transparency`
  берётся из альфы спрайта (`TextureAtlasSprite#transparency()`) либо форсируется флагом материала
  `Material(Identifier sprite, boolean forceTranslucent)` — в JSON это
  `{"sprite": "...", "force_translucent": true}`.
- **Подтверждено:** `/opt/mc-src/net/minecraft/client/resources/model/geometry/BakedQuad.java:65-76`,
  `/opt/mc-src/net/minecraft/client/resources/model/sprite/Material.java`.
- **Комментарий:** при порте мода, который принудительно ставил `translucent` блокам с непрозрачной
  текстурой, поведение изменится (станет `SOLID`). Лечится только датагеном
  (`"force_translucent": true`), кодом — никак.

---

## 7. `RenderType` и `RenderStateShard`

- **Было:** `RenderType.create(name, VertexFormat, Mode, bufSize, crumbling, sorting, CompositeState)`
  с `CompositeState.builder().setShaderState(...).setDepthTestState(...)…`.
- **Стало:** `RenderStateShard` удалён целиком, остался один конструктор
  `RenderType.create(String name, RenderSetup state)`; `RenderSetup` собирается вокруг Blaze3D
  `RenderPipeline` (`state.pipeline`, `state.outputTarget`, `state.layeringTransform`,
  `state.textureTransform`, `state.textures`).
- **Подтверждено:** `/opt/mc-src/net/minecraft/client/renderer/rendertype/RenderType.java:29-41`,
  каталог `/opt/mc-src/net/minecraft/client/renderer/rendertype/`
  (`LayeringTransform`, `OutputTarget`, `PreparedRenderType`, `RenderSetup`, `TextureTransform`).
- **Комментарий:** кастомные пайплайны на Fabric строятся через
  `net.fabricmc.fabric.api.client.rendering.v1.FabricRenderPipeline.Builder`. `RenderSystem.depthFunc`
  и прочая GL-мелочь исчезли — в 26.2 есть Vulkan-бэкенд и обратный depth-буфер, per-draw depth-func
  больше не выражается. Immediate mode тоже мёртв: `RenderType#draw(MeshData)`, `Tesselator`,
  `BufferUploader` — ничего этого нет, рендер уровня идёт через `SubmitNodeCollector`.
  Уровневые события Fabric для своей отрисовки:
  `net.fabricmc.fabric.api.client.rendering.v1.level.{LevelRenderEvents, LevelExtractionEvents}`
  (`AfterOpaqueTerrain`, `BeforeTranslucentTerrain`, `AfterTranslucentTerrain`, `CollectSubmits`, …).

---

## 8. Экраны: два уточнения сверх `NOTES-C` §5

- **`mouseClicked` / `mouseDragged` сменили сигнатуру** (в `NOTES-C` этого нет):
  ```java
  public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick);
  public boolean mouseDragged(MouseButtonEvent event, double dx, double dy);
  public boolean mouseScrolled(double x, double y, double scrollX, double scrollY);  // без изменений
  ```
  `record MouseButtonEvent(double x, double y, MouseButtonInfo buttonInfo)`, кнопка — `event.button()`.
  **Подтверждено:** `/opt/mc-src/net/minecraft/client/gui/screens/inventory/AbstractContainerScreen.java:280,361,143`,
  `/opt/mc-src/net/minecraft/client/input/MouseButtonEvent.java`.
- **`extractBackground` переставил аргументы:** было `renderBg(GuiGraphics, float partialTick, int x, int y)`,
  стало `extractBackground(GuiGraphicsExtractor, int mouseX, int mouseY, float a)`. Старые `x, y` были
  **координатами мыши** и остались ими — при ручном переносе тела легко перепутать смысл.
- Переопределяемого `renderTooltip` больше нет — свои тултипы ставятся из `extractRenderState`
  через `graphics.setTooltipForNextFrame(...)` (есть перегрузка с `ItemStack`:
  `setTooltipForNextFrame(Font, ItemStack, int, int)`, `GuiGraphicsExtractor.java:1073`).
- `graphics.blit` без `RenderPipeline` не существует: `blit(RenderPipeline, Identifier, int x, int y,
  float u, float v, int w, int h, int texW, int texH)`. Размеры текстуры теперь обязательны.

---

## 9. Ложные срабатывания офлайн-`javac` (§11 `NOTES-C`) — расширенный список

Сырой `minecraft-merged-deobf-26.2.jar` не содержит ни access wideners, ни **инъекций интерфейсов**
из classtweaker'ов fabric-api. Поэтому офлайн-проверка типов даёт ошибки, которых под Loom нет:

| Ошибка `javac` | Реальность | Обход, если мешает |
|---|---|---|
| `MenuScreens.register has private access`, `ScreenConstructor has private access` | расширено `fabric-transitive-access-wideners-v1` (javadoc прямо в `/opt/mc-src/.../MenuScreens.java:60,113`) | ничего не делать — ложное |
| `cannot find symbol: getBlockEntityRenderData(BlockPos)` на `BlockAndTintGetter` | `BlockGetter extends … FabricBlockGetter` после classtweaker'а `fabric-block-getter-api-v2` | привести явно: `((FabricBlockGetter) level).getBlockEntityRenderData(pos)` — в рантайме это no-op |

Обратно: методы `FabricBlockStateModel` (`emitQuads`, `createGeometryKey`, …) **видны** офлайн,
потому что `BlockStateModel extends FabricBlockStateModel` записано прямо в исходнике игры,
а не инъектировано.

---

## 10. Мелочи, найденные попутно

| Символ | 26.2 | Подтверждение |
|---|---|---|
| `CompoundTag#getAllKeys()` | `keySet()` | `/opt/mc-src/net/minecraft/nbt/CompoundTag.java:193` |
| `CompoundTag#getString(String)` | возвращает `Optional<String>`; безусловный вариант — `getStringOr(name, def)` | `CompoundTag.java:331,335` |
| `Registry#get(Identifier)`, возвращавший `T` | `getValue(Identifier)` → `@Nullable T`; `get(Identifier)` → `Optional<Holder.Reference<T>>` | `/opt/mc-src/net/minecraft/core/Registry.java:65,133` |
| `Direction.from3DDataValue(int)` / `get3DDataValue()` | без изменений | `/opt/mc-src/net/minecraft/core/Direction.java:45,155` |
| `@Nullable` на вложенном типе | jspecify — это TYPE_USE: писать `Material.@Nullable Baked`, а не `@Nullable Material.Baked` (иначе `type annotation … is not expected here`) | ошибка `javac` |
| `Sheets.translucentCullBlockSheet()`, `cutoutBlockItemSheet()`, `translucentBlockItemSheet()`, `cutoutItemSheet()`, `translucentItemSheet()` | живы, в `net.minecraft.client.renderer.Sheets` | `/opt/mc-src/net/minecraft/client/renderer/Sheets.java` |
| `BlockRenderDispatcher#getBlockModel(state)` | `Minecraft#getModelManager().getBlockStateModelSet().get(BlockState) -> BlockStateModel` | `/opt/mc-src/net/minecraft/client/resources/model/ModelManager.java:90`, `/opt/mc-src/net/minecraft/client/renderer/block/BlockStateModelSet.java` |
| кэш, привязанный к запечённым моделям | инвалидировать по смене инстанса `BlockStateModelSet` (он пересоздаётся на каждой перезагрузке ресурсов) — иначе кэш отдаст спрайты со старого, уже освобождённого атласа | практика |

---

## 11. Рецепт целиком: «модель, перетекстурирующаяся из блок-сущности» на 26.2

Мини-шаблон, который переносится на любой мод с материально-текстурируемыми блоками.

```java
// 1. Плагин загрузки моделей: оборачиваем запечённую модель каждого нужного блок-стейта.
public class MyPlugin implements ModelLoadingPlugin {
    public static void register() { ModelLoadingPlugin.register(new MyPlugin()); }

    @Override public void initialize(Context ctx) {
        ctx.modifyBlockModelAfterBake().register(ModelModifier.WRAP_PHASE, (model, c) ->
            c.state().getBlock() instanceof MyBlock && !(model instanceof MyModel)
                ? new MyModel(model) : model);
    }
}

// 2. Враппер поверх готового абстрактного класса FRAPI.
public class MyModel extends WrapperBlockStateModel {
    public MyModel(BlockStateModel inner) { super(inner); }

    @Override public void emitQuads(QuadEmitter e, BlockAndTintGetter level, BlockPos pos,
                                    BlockState state, RandomSource rnd, Predicate<Direction> cullTest) {
        MyData data = readData(level, pos);                 // §3
        if (data.isEmpty()) { super.emitQuads(e, level, pos, state, rnd, cullTest); return; }

        List<BlockStateModelPart> parts = new ArrayList<>();
        this.wrapped.collectParts(rnd, parts);
        for (BlockStateModelPart part : parts) {
            TriState ao = part.useAmbientOcclusion() ? TriState.DEFAULT : TriState.FALSE;
            for (int i = 0; i <= ModelHelper.NULL_FACE_ID; i++) {
                Direction cull = ModelHelper.faceFromIndex(i);
                if (cullTest.test(cull)) continue;          // true == пропустить!
                for (BakedQuad q : part.getQuads(cull)) {
                    e.cullFace(cull); e.fromBakedQuad(q);
                    e.ambientOcclusion(ao); e.shadeMode(ShadeMode.VANILLA);
                    retextureIfNeeded(e, q, data, state, level, pos);   // §4
                    e.emit();
                }
            }
        }
    }

    @Override public Object createGeometryKey(BlockAndTintGetter l, BlockPos p, BlockState s, RandomSource r) {
        return new Key(s, readData(l, p));                  // иначе кэш геометрии выключен
    }
    @Override public int materialFlags(BlockAndTintGetter l, BlockPos p, BlockState s, RandomSource r) {
        return this.wrapped.materialFlags() | extraFlags(readData(l, p));  // FLAG_TRANSLUCENT / FLAG_ANIMATED
    }
    @Override public Material.Baked particleMaterial(BlockAndTintGetter l, BlockPos p, BlockState s) { … }
}

// 3. Блок-сущность: снимок для воркеров чанк-билдера + запрос перебейка.
public class MyBlockEntity extends BlockEntity /* implements RenderDataBlockEntity */ {
    @Override public Object getRenderData() { return this.data; }          // immutable!
    private void afterDataChanged() {
        if (level != null && level.isClientSide())
            level.setBlocksDirty(worldPosition, Blocks.AIR.defaultBlockState(), getBlockState());
    }
}

// 4. Регистрация — только из ClientModInitializer#onInitializeClient (плагины собираются на init).
```
