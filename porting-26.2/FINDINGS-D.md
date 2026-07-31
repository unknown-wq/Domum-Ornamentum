# FINDINGS-D — датаген NeoForge → Fabric / Minecraft 26.2

Всё, что пришлось выяснить самому при переносе 87 генераторов Domum Ornamentum
(NeoForge 26.1 → Fabric 26.2). §8 кита описывает датаген двумя строками; ниже — полная карта.

Ничего из этого не написано по памяти: каждая строка подтверждена либо файлом в `/opt/mc-src`,
либо рабочим 26.2-модом на диске (`/workspace/desolation`), либо `javap` по джарнику
fabric-api из `~/.gradle/caches`.

---

## 1. Карта замен: NeoForge-датаген → Fabric 26.2 (шпаргалка)

| NeoForge 26.1 | Fabric / ваниль 26.2 |
|---|---|
| `net.neoforged.neoforge.client.model.generators.BlockStateProvider` | `net.fabricmc.fabric.api.client.datagen.v1.provider.FabricModelProvider` (один на мод) |
| `registerStatesAndModels()` | `generateBlockStateModels(BlockModelGenerators)` + `generateItemModels(ItemModelGenerators)` |
| `models()` / `itemModels()` | поле `BlockModelGenerators.modelOutput` типа `BiConsumer<Identifier, ModelInstance>` |
| `ModelFile`, `ModelBuilder<T>`, `ItemModelBuilder` | **не существует**. Модель — это `ModelInstance extends Supplier<JsonElement>`, т.е. сырой `JsonObject` |
| `CustomLoaderBuilder` (`.customLoader(X::new).end()`) | **не существует**. Ключ `"loader"` в JSON пишется руками |
| `models().withExistingParent(path, parent)` | `modelOutput.accept(id, () -> {"parent": parent})` |
| `models().cubeAll(path, texture)` | либо `ModelTemplates.CUBE_ALL.create(...)`, либо тот же сырой JSON |
| `models().getExistingFile(id)` | **исчезло вместе с валидацией** — просто `Identifier` |
| `getVariantBuilder(block)` | `MultiVariantGenerator.dispatch(block[, MultiVariant])` |
| `getVariantBuilder(b).forAllStatesExcept(fn, p…)` | **нет прямого аналога**, см. §4 |
| `getMultipartBuilder(block)` | `MultiPartGenerator.multiPart(block)` |
| `MultiPartBlockStateBuilder.part()…addModel().condition(p,v).end()` | `multiPart.with(ConditionBuilder, MultiVariant)` |
| `ConfiguredModel.builder().modelFile(f).rotationX/Y().uvLock().build()` | `new MultiVariant(WeightedList.of(new Variant(id).withXRot(Quadrant).withYRot(...).withUvLock(true)))` |
| `simpleBlock(block, model)` | `blockStateOutput.accept(MultiVariantGenerator.dispatch(block, multiVariant))` |
| `simpleBlockItem(block, model)` | `modelOutput.accept(item/<name>, json)` + `itemModelOutput.accept(item, ItemModelUtils.plainModel(id))` |
| `ExistingFileHelper` | **нет и не будет**, см. §2 |
| `net.neoforged.neoforge.common.data.BlockTagsProvider` | `net.fabricmc.fabric.api.datagen.v1.provider.FabricTagsProvider.BlockTagsProvider` |
| `net.minecraft.data.tags.ItemTagsProvider` (NeoForge-вариант) | `FabricTagsProvider.ItemTagsProvider` (3-й аргумент ctor — экземпляр блочного провайдера) |
| `this.tag(TagKey)` | `builder(TagKey)` (§5) |
| `this.tag(X).addTags(BlockTags.LOGS, Tags.Blocks.STONES)` — ссылка на чужой тег | `builder(X).forceAddTag(BlockTags.LOGS)` — иначе датаген падает целиком (§5a) |
| `net.neoforged.neoforge.common.Tags.Blocks.X` | `net.fabricmc.fabric.api.tag.convention.v2.ConventionalBlockTags.X` (тот же `c:` на выходе) |
| `net.neoforged.neoforge.common.Tags.Items.X` | `ConventionalItemTags.X` |
| `LootTableProvider(packOutput, Set.of(), List.of(SubProviderEntry…), provider)` | по одному `FabricBlockLootSubProvider` на каждый бывший sub-provider |
| `RecipeProvider extends DataProvider` | `FabricRecipeProvider extends RecipeProvider.Runner` + анонимный `RecipeProvider` внутри (§7) |
| `com.ldtteam.data.LanguageProvider` (внешняя либа) | `FabricLanguageProvider` |
| `GatherDataEvent` в `@EventBusSubscriber` | `DataGeneratorEntrypoint#onInitializeDataGenerator(FabricDataGenerator)`, точка входа `fabric-datagen` в `fabric.mod.json` |

---

## 2. `BlockModelGenerators` — три публичных «стока» + мёртвый `ExistingFileHelper`

### `BlockModelGenerators` — три публичных «стока»
- **Было (NeoForge 26.1):** `BlockStateProvider.models()` / `.itemModels()`, свои билдеры.
- **Стало (26.2 / Fabric):** три поля, и все три — `public final`:
  ```java
  public final Consumer<BlockModelDefinitionGenerator> blockStateOutput;   // assets/<ns>/blockstates/<id>.json
  public final ItemModelOutput                          itemModelOutput;   // assets/<ns>/items/<id>.json
  public final BiConsumer<Identifier, ModelInstance>    modelOutput;       // assets/<ns>/models/<path>.json
  ```
- **Подтверждено:** `/opt/mc-src/net/minecraft/client/data/models/BlockModelGenerators.java:131,135,139`;
  раскладка путей — `/opt/mc-src/net/minecraft/client/data/models/ModelProvider.java:42-44`.
- **Комментарий:** в **26.1** эти поля были `private`, и `/workspace/desolation` открывал их
  access-widener'ом (`desolation.accesswidener`, блок «Model datagen (26.1)»). В 26.2 свой AW не нужен —
  их открывает сам fabric-api через `fabric-data-generation-api-v1.classtweaker`
  (`transitive-accessible field …BlockModelGenerators blockStateOutput …`). **Практическое следствие:**
  ad-hoc `javac` из §3 кита падает на них с «has private access», потому что берёт не тот джарник.
  Компилировать надо против проектного
  `<project>/.gradle/loom-cache/minecraftMaven/net/minecraft/minecraft-merged-<hash>/26.2/…jar`
  (с применённым classtweaker), а не против `~/.gradle/caches/fabric-loom/minecraftMaven/…-deobf-…jar`.

### `ModelInstance` — сырой JSON официально поддержан
- **Было:** `ModelBuilder` с типизированным DSL (`texture()`, `element()`, `transforms()`).
- **Стало:** `public interface ModelInstance extends Supplier<JsonElement> {}` — и всё.
- **Подтверждено:** `/opt/mc-src/net/minecraft/client/data/models/model/ModelInstance.java:9`;
  живой пример сырого JSON — `/workspace/desolation/src/main/java/raltsmc/desolation/data/DesolationModelProvider.java:138-144`.
- **Комментарий:** это **главная зацепка** для порта модов с кастомным модель-лоадером.
  Форму `{"parent": …, "loader": "<mod>:<loader>"}` вани́льным DSL не выразить, но
  `modelOutput.accept(id, () -> jsonObject)` принимает что угодно. Валидации содержимого нет.

### `ExistingFileHelper` — аналога нет, и это важно в трёх местах
- **Было:** NeoForge проверял, что каждый referenced parent/texture существует, и **мержил** выход
  нескольких провайдеров, пишущих в один файл.
- **Стало:** на Fabric ни того, ни другого.
- **Комментарий:** три следствия, каждое ловится только на глаз:
  1. Ссылка на несуществующий `_spec`-родитель молча пройдёт датаген и упадёт в игре.
  2. **Два `FabricTagsProvider`, пишущих один и тот же тег, затирают друг друга.** У DO
     `minecraft:mineable/pickaxe`, `minecraft:stairs`, `minecraft:doors`, `minecraft:wooden_doors`
     заполнялись двумя разными провайдерами каждый — на NeoForge получалось объединение,
     на Fabric осталась бы половина. Лечится сведением всех sub-provider'ов в **один**
     `FabricTagsProvider`: `TagsProvider#builder(tag)` возвращает один и тот же `TagBuilder` на тег.
  3. Аналогично для моделей, но там не молчаливое затирание, а исключение — см. §3.

---

## 3. Дубликаты и повороты

### Дубликат модели — исключение, а не «перезапись»
- **Было:** `models().withExistingParent(name, parent)` при повторном вызове возвращал закэшированный билдер.
- **Стало:** `ModelProvider$SimpleModelCollector#accept` бросает
  `IllegalStateException("Duplicate model definition for " + id)`.
- **Подтверждено:** `/opt/mc-src/net/minecraft/client/data/models/ModelProvider.java:159-163`;
  то же для blockstate (`:78`) и для item-модели (`:113`).
- **Комментарий:** DO строит модели во вложенных циклах (facing × shape × half), и на NeoForge это
  работало за счёт кэша. При переносе один в один датаген падает на первом же таком провайдере.
  Решение — обёртка со `Set<Identifier> emitted` (`datagen/utils/ModelCollector#model`).

### Повороты — теперь `Quadrant`, но старые файлы валидны
- **Было:** `ConfiguredModel.rotationX(int)` принимал любой кратный 90, включая `-90` и `450`.
- **Стало:** `Variant.SimpleModelState(Quadrant x, Quadrant y, Quadrant z, boolean uvLock)`.
- **Подтверждено:** `/opt/mc-src/net/minecraft/client/renderer/block/dispatch/Variant.java:65-75`,
  `/opt/mc-src/com/mojang/math/Quadrant.java:14-28`.
- **Комментарий:** кодек **читает** через `Mth.positiveModulo(degrees, 360)`, т.е. `-90`/`360`/`450`
  в уже существующих JSON загружаются нормально; но **пишет** он только `0/90/180/270`.
  То есть перегенерённые blockstate'ы численно разойдутся со старыми, оставаясь эквивалентными.
  Свои значения нормализовать обязательно: `Variant#withXRot` требует уже готовый `Quadrant`.

---

## 4. `forAllStatesExcept` — единственное, чего в ванили нет

- **Было (NeoForge):** `getVariantBuilder(block).forAllStatesExcept(state -> ConfiguredModel[], POWERED)`.
- **Стало (26.2):** ванильный `MultiVariantGenerator` умеет только `PropertyDispatch` — фан-аут по
  одному свойству за раз (`MultiVariantGenerator#with(PropertyDispatch<VariantMutator>)`).
  Для двери с пятью свойствами (`facing`, `half`, `hinge`, `open`, `type`) это неприменимо.
- **Рабочий обход:** собрать `BlockStateModelDispatcher` руками и отдать его как анонимный
  `BlockModelDefinitionGenerator` (интерфейс из двух методов: `Block block()` и
  `BlockStateModelDispatcher create()`):
  ```java
  Map<String, BlockStateModel.Unbaked> variants = new LinkedHashMap<>();
  for (BlockState state : block.getStateDefinition().getPossibleStates()) {
      PropertyValueList key = PropertyValueList.EMPTY;
      for (Property<?> p : state.getProperties())
          if (!skipped.contains(p)) key = key.extend(valueOf(state, p));   // generic capture-хелпер
      variants.putIfAbsent(key.getKey(), factory.apply(state).toUnbaked());
  }
  new BlockStateModelDispatcher(Optional.of(new BlockStateModelDispatcher.SimpleModelSelectors(variants)),
                                Optional.empty());
  // где: <T extends Comparable<T>> Property.Value<T> valueOf(BlockState s, Property<T> p) {
  //          return p.value(s.getValue(p)); }
  ```
- **Подтверждено:** `/opt/mc-src/net/minecraft/client/data/models/blockstates/BlockModelDefinitionGenerator.java:9-13`,
  `/opt/mc-src/net/minecraft/client/renderer/block/dispatch/BlockStateModelDispatcher.java:27-40,78`,
  `/opt/mc-src/net/minecraft/client/data/models/blockstates/PropertyValueList.java:29-31`,
  `/opt/mc-src/net/minecraft/world/level/block/state/properties/Property.java:29`.
- **Комментарий:** `PropertyValueList#getKey()` даёт **ровно** тот же ключ, что писал NeoForge
  (`name=value`, отсортировано по имени свойства, через запятую) — старые blockstate'ы не ломаются.
  `Property.Value<T>` из `Property<?>` достаётся только через отдельный generic-метод (capture).

---

## 5. Теги

### `builder(...)` вместо `tag(...)`, `add` на `ResourceKey`
- **Было:** `this.tag(BlockTags.FENCES).add(block)`; в 26.1 Fabric — `valueLookupBuilder(...)`.
- **Стало:** `builder(TagKey<T>)`, а `TagAppender<T>#add(ResourceKey<T>)`.
- **Подтверждено:** `/opt/mc-src/net/minecraft/data/tags/TagAppender.java:11-32`;
  `/workspace/desolation/src/main/java/raltsmc/desolation/data/DesolationBlockTagProvider.java:20-21`.
- **Комментарий:** ключ произвольного блока — `block.builtInRegistryHolder().key()`,
  предмета — `item.asItem().builtInRegistryHolder().key()`. Для 400+ вызовов дешевле не править
  каждый, а подсунуть свой аппендер с NeoForge-сигнатурами (`add(Block...)`, `addTags(TagKey...)`),
  делегирующий на `TagAppender` — тогда тела провайдеров не меняются вообще.

### `BlockItemTagAppender` и `BlockItemId`
- **Стало:** `FabricTagsProvider.BlockTagsProvider#builder` возвращает не `TagAppender<Block>`,
  а `BlockItemTagAppender<Block>` — у него есть перегрузки `add(BlockItemId...)`,
  `addAll(ColorCollection<ResourceKey<…>>)`, `addAll(WeatheringCopperCollection<…>)`.
- **Подтверждено:** `javap` по `fabric-data-generation-api-v1-25.4.4+9e7dc27f9e.jar`;
  `/opt/mc-src/net/minecraft/data/tags/BlockItemTagAppender.java:10-37`.
- **Грабли:** нельзя объявить в своём подклассе `public MyAppender tag(TagKey<Block>)` — у
  `TagsProvider` уже есть `tag(TagKey<T>)` с другим возвращаемым типом, javac скажет
  «cannot override … return type is not compatible». Свой sink надо делать отдельным объектом
  (лямбдой), а не самим провайдером.

### Один провайдер на реестр
См. §2, пункт 2. У DO это 30 блочных + 2 предметных sub-provider'а, сведённых в два `DataProvider`.

---

## 5a. Ссылка на чужой тег роняет весь `TagsProvider` — и `forceAddTag` это чинит без потери семантики

Самая дорогая грабля всего датагена. Симптом:

```
IllegalArgumentException: Couldn't define tag domum_ornamentum:default as it is missing following references:
#c:end_stones, #minecraft:terracotta, #minecraft:wool, #c:storage_blocks, #c:glass_blocks,
#minecraft:logs, #minecraft:wart_blocks, #c:stones, #c:cobblestones, #c:obsidians,
#minecraft:stone_bricks, #minecraft:base_stone_nether
    at net.minecraft.data.tags.TagsProvider.lambda$run$5(TagsProvider.java:95)
```

- **Было (NeoForge 26.1):** `this.tag(ModTags.GLOBAL_DEFAULT).addTags(BlockTags.LOGS, Tags.Blocks.STONES, …)` —
  `ExistingFileHelper` знал про ванильные и форджевые теги, и ссылка считалась разрешённой.
- **Стало (26.2):** `TagsProvider#run` строит проверку так:
  ```java
  Predicate<Identifier> tagCheck = id -> this.builders.containsKey(id)                       // тег определён в ЭТОМ провайдере
                                      || c.parent.contains(TagKey.create(registryKey, id));  // или в parentProvider
  … entries.stream().filter(e -> !e.verifyIfPresent(elementCheck, tagCheck)) … throw new IllegalArgumentException(…)
  ```
  Никакого «а есть ли такой тег в ванили» тут нет и быть не может: во время датагена ванильные теги
  не загружены, а `c:*` живут в `fabric-convention-tags-v2` как ресурсы, а не как данные датагена.
  **Любая** ссылка на тег, который не определён твоим же провайдером, валит прогон целиком.
- **Подтверждено:** `/opt/mc-src/net/minecraft/data/tags/TagsProvider.java:79-99`;
  `TagEntry#verifyIfPresent` — `/opt/mc-src/net/minecraft/tags/TagEntry.java:90-92`
  (`return !this.required || (this.tag ? tagCheck : elementCheck).test(this.id);`).

### Три варианта лечения и почему подходит только один

| вариант | что попадёт в JSON | вердикт |
|---|---|---|
| `addOptionalTag(tag)` | `{"id": "#minecraft:logs", "required": false}` | **нет.** Расходится с оракулом и, главное, при отсутствии тега молча даёт пустоту |
| определить чужой тег у себя (`builder(BlockTags.LOGS)`) | тег мода перезапишет/дополнит ванильный | **нет.** Меняет смысл: мод начинает владеть ванильным тегом |
| **`forceAddTag(tag)`** (Fabric) | `"#minecraft:logs"` — байт-в-байт как было | **да** |

`FabricTagAppender#forceAddTag` вставляет `net.fabricmc.fabric.impl.datagen.ForcedTagEntry`:
```java
public ForcedTagEntry(Identifier id) { super(id, /*tag*/ true, /*required*/ true); }
@Override public boolean verifyIfPresent(Predicate<Identifier> e, Predicate<Identifier> t) { return true; }
```
То есть валидация датагена пропускается, а `required` остаётся `true` — значит сериализуется
голой строкой (`TagEntry.CODEC`: `required ? Either.left(id) : Either.right(FULL_CODEC)`),
и **отсутствующий в рантайме тег по-прежнему падает громко**, а не вырождается в пустоту.
- **Подтверждено:** `javap -c` по `net/fabricmc/fabric/impl/datagen/ForcedTagEntry.class`,
  `net/fabricmc/fabric/mixin/datagen/TagBuilderMixin.class` (`fabric_forceAddTag`) и
  `net/fabricmc/fabric/mixin/datagen/BlockItemTagAppenderMixin.class` — все в
  `fabric-data-generation-api-v1-25.4.4+9e7dc27f9e.jar`.

### Практическое правило
Разделять по **неймспейсу**, а не по «ванильный/конвенциональный»: для валидации `#minecraft:*` и `#c:*`
неразличимы (оба невидимы датагену), разница только в рантайме — `minecraft:*` есть всегда,
`c:*` есть, пока в зависимостях `fabric-convention-tags-v2`.
```java
public Appender addTag(TagKey<T> tag) {
    if (MOD_ID.equals(tag.location().getNamespace())) delegate.addTag(tag);   // свой тег: проверку оставляем
    else                                              delegate.forceAddTag(tag);
    return this;
}
```
Свои теги через обычный `addTag` — тогда опечатка в имени собственного тега по-прежнему валит датаген,
а это единственное, ради чего эта валидация вообще существует.

**Грабля внутри граблей:** `forceAddTag` — `default`-метод `FabricTagAppender`, тело которого
`throw new AssertionError("Implemented via mixin")`. Реализаций **две**: миксин на анонимный
`TagAppender$1` (то, что отдаёт `TagAppender.forBuilder`) и отдельный `BlockItemTagAppenderMixin`
на `BlockItemTagAppender` (то, что отдаёт `FabricTagsProvider.BlockTagsProvider#builder`).
Оба делегируют в `TagBuilderHooks#fabric_forceAddTag`. Если ты обернул аппендер во **что-то своё**,
зови `forceAddTag` именно на делегате, а не на своей обёртке.

**Ещё:** `FabricTagsProvider.ItemTagsProvider#copy(blockTag, itemTag)` переносит **те же объекты**
`TagEntry` (`blockBuilder.build().forEach(itemBuilder::add)`), поэтому форсированные записи остаются
форсированными и после `copy` — отдельно чинить item-сторону не нужно.

---

## 6. Лут

- **Было:** `LootTableProvider(packOutput, Set.of(), List.of(new SubProviderEntry(X::new, LootContextParamSets.BLOCK)), provider)`
  + `BlockLootSubProvider(Set<Item>, FeatureFlagSet, HolderLookup.Provider)` + `getKnownBlocks()`.
- **Стало:** `FabricBlockLootSubProvider(FabricPackOutput, CompletableFuture<HolderLookup.Provider>)`,
  сам является `DataProvider`; абстрактный метод — `public void generate()`.
- **`getKnownBlocks()` в 26.2 нет.** Ванильный `BlockLootSubProvider#generate(BiConsumer)` теперь
  обходит **весь** `BuiltInRegistries.BLOCK` и бросает `Missing loottable '%s' for '%s'`.
  Fabric переопределяет этот метод: отдаёт только то, что реально сгенерировано, а проверку
  «на каждый блок мода есть таблица» делает **лишь при включённой strict validation**.
- **Подтверждено:** `/opt/mc-src/net/minecraft/data/loot/BlockLootSubProvider.java:839-866`;
  `javap -c` по `FabricBlockLootSubProvider` (ветка `isStrictValidationEnabled` → `Missing loot table(s) for %s`);
  `/workspace/desolation/src/main/java/raltsmc/desolation/data/DesolationBlockLootTableProvider.java:20-23`.
- **Следствие:** несколько `FabricBlockLootSubProvider`, покрывающих непересекающиеся блоки, — законно.
- **Ещё одна ломка:** `CopyComponentsFunction.copyComponents(CopyComponentsFunction.Source.BLOCK_ENTITY)`
  → `CopyComponentsFunction.copyComponentsFromBlockEntity(LootContextParams.BLOCK_ENTITY)`
  (`/opt/mc-src/net/minecraft/world/level/storage/loot/functions/CopyComponentsFunction.java:102`,
  `/opt/mc-src/net/minecraft/world/level/storage/loot/parameters/LootContextParams.java:23`).
  JSON на выходе тот же: `{"function":"minecraft:copy_components","source":"block_entity","include":[…]}`.

---

## 7. Рецепты

- **Было:** `class X extends RecipeProvider` + `protected void buildRecipes(RecipeOutput)`,
  статические `ShapedRecipeBuilder.shaped(category, item, count)` и `has(...)`.
- **Стало:** двухслойно.
  ```java
  class X extends FabricRecipeProvider {                       // = RecipeProvider.Runner, это DataProvider
      protected RecipeProvider createRecipeProvider(HolderLookup.Provider lookup, RecipeOutput out) {
          return new RecipeProvider(lookup, out) {             // ctor (HolderLookup.Provider, RecipeOutput)
              @Override public void buildRecipes() { … }       // без аргументов!
          };
      }
  }
  ```
- **Подтверждено:** `/opt/mc-src/net/minecraft/data/recipes/RecipeProvider.java:102` (ctor), `:111`
  (`public abstract void buildRecipes()`), `:1192` (`Runner`);
  `/workspace/desolation/src/main/java/raltsmc/desolation/data/DesolationRecipeProvider.java:21-33`.
- **Грабли:**
  - `ShapedRecipeBuilder.shaped(...)` / `ShapelessRecipeBuilder.shapeless(...)` получили **первым**
    аргументом `HolderGetter<Item>` (`ShapedRecipeBuilder.java:40,44`). Публичного конструктора нет.
    Пользоваться надо унаследованными `this.shaped(category, item[, count])` /
    `this.shapeless(...)` (`RecipeProvider.java:1147-1175`).
  - `has(...)` стал **инстанс-методом** `RecipeProvider` (`:1069,1076`) — внутри анонимного класса
    работает как раньше, снаружи нет.
  - `FabricRecipeProvider#getRecipeIdentifier(Identifier)` переопределять нужно только если
    результат рецепта — ванильный предмет (иначе id уедет в `minecraft:`).

---

## 8. Язык

- **Было:** внешний `com.ldtteam.data.LanguageProvider` с вложенными `SubProvider` / `LanguageAcceptor`.
- **Стало:** `FabricLanguageProvider(FabricPackOutput, String languageCode, CompletableFuture<HolderLookup.Provider>)`,
  абстрактный `generateTranslations(HolderLookup.Provider, TranslationBuilder)`.
- **Подтверждено:** `javap` по `fabric-data-generation-api-v1`.
- **Грабли:** `TranslationBuilder#add` **бросает** на повторный ключ. Если у мода есть свой слой
  sub-provider'ов, безопаснее собрать всё в `LinkedHashMap` и вылить одним махом — тогда поведение
  «последний выигрывает» сохраняется. Выход сортируется (`TreeMap`), как и у большинства старых провайдеров.
- **Приём для внешней либы без 26.x-сборки:** воспроизвести её вложенные интерфейсы в своём классе с
  тем же именем (`datagen/LanguageProvider.java` с `SubProvider`/`LanguageAcceptor`) — тогда в
  23 файлах sub-provider'ов меняется ровно одна строка `import`.

---

## 9. 26.2: id-split задел ещё и константы блоков (не только теги)

Это не про датаген как таковой, но ловится именно в нём, потому что теги — главный потребитель `Blocks.*`.

| было | стало |
|---|---|
| `Blocks.<COLOR>_CONCRETE` | `Blocks.CONCRETE.pick(DyeColor.<COLOR>)` |
| `Blocks.<COLOR>_GLAZED_TERRACOTTA` | `Blocks.GLAZED_TERRACOTTA.pick(DyeColor.<COLOR>)` |
| `Blocks.<COLOR>_WOOL` | `Blocks.WOOL.pick(DyeColor.<COLOR>)` |
| `Blocks.COPPER_BLOCK` | `Blocks.COPPER_BLOCK.weathering().unaffected()` |
| `Blocks.WAXED_EXPOSED_CUT_COPPER` | `Blocks.CUT_COPPER.waxed().exposed()` |
| `Blocks.OXIDIZED_COPPER_GRATE` | `Blocks.COPPER_GRATE.weathering().oxidized()` |
| `DyeItem.byColor(color)` | `Items.DYE.pick(color)` |

- **Подтверждено:** `/opt/mc-src/net/minecraft/world/level/block/Blocks.java:755` (`WOOL`), `:3665`
  (`GLAZED_TERRACOTTA`), `:3676` (`CONCRETE`), `:4997,5023,5030,5074` (медь);
  `/opt/mc-src/net/minecraft/world/level/block/ColorCollection.java:16,90` (`pick`);
  `/opt/mc-src/net/minecraft/world/level/block/WeatheringCopperCollection.java:15,128-146`
  (`weathering()`/`waxed()` → `ByState<T>` с `unaffected/exposed/weathered/oxidized`);
  `/opt/mc-src/net/minecraft/world/item/Items.java:1297` (`ColorCollection<Item> DYE`).
- **Комментарий:** `ColorCollection`/`WeatheringCopperCollection` — обычные `record`-ы с
  `asList()`, `forEach()`, `map()`, `pick(...)`. Если порядок в теге не важен,
  `family.asList().toArray(new Block[0])` короче на порядок.
  **Осторожно с regex-заменами:** наивный `s/Blocks.COPPER_BLOCK/…weathering().unaffected()/`
  сначала переписывает короткое имя, а потом ест собственный результат внутри
  `Blocks.WAXED_EXPOSED_COPPER`. Заменять от длинных имён к коротким либо руками.

---

## 10. `assets/<ns>/items/` генерируется сам — и не туда, куда нужно

- **Стало:** ванильный `ModelProvider$ItemInfoCollector#finalizeAndValidate` для **каждого**
  `BlockItem`, у которого нет явной записи, сам дописывает
  `{"model":{"type":"minecraft:model","model":"<ns>:block/<name>"}}`.
- **Подтверждено:** `/opt/mc-src/net/minecraft/client/data/models/ModelProvider.java:123-131`;
  фильтр по namespace + `processedBlocks` — в
  `net/fabricmc/fabric/mixin/datagen/client/ModelProviderItemInfoCollectorMixin`
  (`fabric-data-generation-api-v1.client.mixins.json`).
- **Комментарий:** для мода, у которого модели блоков лежат в подпапках
  (`block/fence/fence_post`, а не `block/vanilla_fence_compat`), автозаполнение сгенерирует
  ссылку на несуществующую модель — **молча**, потому что валидации ссылок нет (§2).
  Правильно — явно звать `itemModelOutput.accept(item, ItemModelUtils.plainModel(<нужный id>))`.
  И обязательно пропускать блоки без предмета: `block.asItem()` вернёт `Items.AIR`, и датаген
  запишет `assets/minecraft/items/air.json` в выход мода.

---

## 10a. Item-модели 1.21.4+ — самая дорогая ломка диапазона (и почему предмет становится невидимым)

Стоила живого бага: **все предметы Domum Ornamentum с вариантами рисовались пустым слотом** — тултип
есть, геометрии нет. Блоки при этом ставились и выглядели правильно, то есть блочный конвейер был цел.

### Что именно умерло
- **`"overrides"` в `models/item/*.json`** больше не читается (с 1.21.4). Ключ не вызывает ошибки —
  его просто игнорируют.
- **`ItemProperties.register(item, id, (stack, level, entity, seed) -> float)`**, который эти
  `overrides` и питал, в 26.2 отсутствует как класс.
- Итог для мода, портированного «байт-в-байт по оракулу»: файл вида
  ```json
  { "parent": "minecraft:block/thin_block",
    "overrides": [ {"model": "…/panel_boss_spec", "predicate": {"domum_ornamentum:trapdoor_type": 0.0}}, … ] }
  ```
  теряет **всю** геометрию: собственных `elements` у него нет, `minecraft:block/thin_block` —
  абстрактный родитель без геометрии, а `overrides` мёртв. Рисовать нечего → прозрачный слот.
  **«Совпало с оракулом» здесь означает «воспроизвели мёртвый формат».**

### Как быстро найти все такие предметы, не запуская игру
Прогнать цепочку `parent` каждой item-модели и посмотреть, чем она заканчивается. Ломаными
считаются те, что упираются в абстрактного ванильного родителя
(`minecraft:block/thin_block`, `minecraft:block/block`) или в файл вообще без `parent` и без `elements`:

```python
ABSTRACT = {'minecraft:block/thin_block', 'minecraft:block/block'}
def chain(mid):
    cur = mid
    for _ in range(12):
        d = load(cur)                       # из resources ∪ выхода датагена
        if d is None:      return cur       # ванильная или отсутствующая
        if 'elements' in d: return 'OK'
        if 'parent' not in d: return 'NO-GEOMETRY ' + str(sorted(d))
        cur = d['parent']
```
У Domum Ornamentum из 104 item-моделей так вскрылось ровно 6 (+ их `_spec`-спутники) — и это в точности
те 6 предметов, для которых в 26.1 регистрировался `ItemProperties`. Совпадение не случайно: сломано
ровно то, что зависело от `overrides`.

### Замена: `minecraft:select` в item-model-definition

`assets/<ns>/items/<item_id>.json`:
```json
{ "model": {
    "type": "minecraft:select",
    "property": "minecraft:block_state",
    "block_state_property": "type",
    "cases": [ { "when": "waffle",
                 "model": { "type": "minecraft:model", "model": "domum_ornamentum:item/panel_waffle" } }, … ],
    "fallback": { "type": "minecraft:model", "model": "domum_ornamentum:item/panel_full" } } }
```
Точные имена полей (не из документации, а из кодеков):
- `ClientItem.CODEC` → верхний уровень `{"model": …}`
  (`/opt/mc-src/net/minecraft/client/renderer/item/ClientItem.java:13-17`);
- `ItemModels.CODEC` — диспатч по `"type"`, список зарегистрированных типов:
  `empty`, `model`, `range_dispatch`, `special`, `composite`, `bundle/selected_item`, `select`, `condition`
  (`.../item/ItemModels.java:20-30`);
- `SelectItemModel.Unbaked.MAP_CODEC` → `transformation?` + инлайновый switch + `fallback?`
  (`.../item/SelectItemModel.java:73-80`);
- `UnbakedSwitch.MAP_CODEC = SelectItemModelProperties.CODEC.dispatchMap("property", …)` → поле `"property"`
  (`:103`), список свойств — `.../properties/select/SelectItemModelProperties.java:20-31`;
- поле `"cases"` и внутри каждого — `"when"` (одно значение **или** список, `compactListCodec`) и `"model"`
  (`SelectItemModelProperty.Type#createCasesFieldCodec` `:42-44`, `SelectItemModel.SwitchCase#codec` `:59-67`).

### `minecraft:block_state` или `minecraft:component`?
Оба существуют, выбирать надо по тому, **где реально лежит значение**:
- `ItemBlockState` (`"property": "minecraft:block_state"`, поле `"block_state_property"`) читает
  `stack.get(DataComponents.BLOCK_STATE).properties().get(<имя>)` и отдаёт **строку**
  (`.../properties/select/ItemBlockState.java:24-29`);
- `ComponentContents` (`"property": "minecraft:component"`, поле `"component"`) отдаёт **значение компонента
  целиком**, и сравнение идёт по нему же (`.../properties/select/ComponentContents.java:22-37`).

Если мод, как DO, пишет вариант через `stack.update(DataComponents.BLOCK_STATE, …, props -> props.with(property, value))`,
то нужен именно `block_state`: `component` заставил бы сравнивать целиком карту `BlockItemStateProperties`.

### Не собирать JSON руками — есть ванильный хелпер
```java
ItemModelUtils.selectBlockItemProperty(Property<T> property,
                                       ItemModel.Unbaked fallback,
                                       Map<T, ItemModel.Unbaked> cases)
```
(`/opt/mc-src/net/minecraft/client/data/models/model/ItemModelUtils.java:176-180`) — сам берёт имя свойства
(`property.getName()`) и сериализованное имя каждого значения (`property.getName(value)`), сортирует кейсы
и строит `new ItemBlockState(...)`. Рядом: `select(...)`, `when(value, model)`, `rangeSelect(...)`,
`condition/hasComponent`, `inOverworld`, `isXmas`.

### Грабля с display-трансформами
`"cases"` подставляет **модель целиком**, вместе с её `display`
(`ModelRenderProperties.fromResolvedModel` → `resolvedModel.getTopTransforms()`,
`/opt/mc-src/net/minecraft/client/renderer/item/ModelRenderProperties.java:14-17`). Если направить кейс
прямо на блочную модель, у которой `display` нет, предмет **станет виден, но нарисуется неповёрнутым**.
Дешёвое решение — на каждый вариант генерировать крошечную item-модель
`{"parent": "<блочная модель варианта>", "display": {…}}` и указывать в кейсе её.
(В старом `overrides`-мире это тоже терялось — там кейс тоже подменял модель целиком, — так что
трансформы заодно чинятся.)

### Блоки, у которых нет своего провайдера, `items/*.json` не получают вообще
Ванильный автозаполнитель (§10) срабатывает только для блоков, обработанных **этим** провайдером
(фильтр `processedBlocks` в `ModelProviderItemInfoCollectorMixin`). Блок с рукописным blockstate'ом
мимо датагена останется совсем без item-definition и нарисуется чёрно-фиолетовым «missing model».
Для таких надо явно звать `itemModelOutput.accept(item, ItemModelUtils.plainModel(<рукописная модель>))`.

**Итоговая шпаргалка ломки:**

| 1.20/NeoForge | 26.2 |
|---|---|
| `models/item/x.json` → `"overrides": [{"predicate": {"mod:p": n}, "model": …}]` | `assets/<ns>/items/x.json` → `{"model":{"type":"minecraft:select", …}}` |
| `ItemProperties.register(item, id, fn)` | ничего: свойство выбирается декларативно из `SelectItemModelProperties` |
| `predicate` по float-ординалу | `"when"` по строковому значению blockstate-свойства или по значению компонента |
| модель предмета = `models/item/x.json` | модель предмета = `items/x.json`, а `models/item/x.json` — лишь геометрия, на которую он ссылается |

---

## 11. Обвязка сборки

- `fabricApi { configureDataGeneration { client = true } }` — `client = true` обязателен, иначе
  `FabricModelProvider` (он в `net.fabricmc.fabric.api.client.datagen.v1`) недоступен рантайму датагена.
- Loom монтирует `src/main/generated` **как ещё один resource-root главного sourceSet**
  (`/workspace/desolation/build.gradle:121-142` — там это прямо описано в комментарии).
  **Грабля:** если мод уже везёт сгенерированный контент в `src/main/resources` (типичная ситуация,
  когда датаген портируют не первым), после первого `runDatagen` `processResources` увидит каждый
  файл дважды. Лечится либо `duplicatesStrategy`, либо удалением дублей из `src/main/resources`.
- Строгая валидация (`strictValidation`) по умолчанию **выключена**. Именно поэтому
  «неполный» датаген не падает, а молча пишет что есть: и отсутствующие blockstate'ы, и
  отсутствующие лут-таблицы, и отсутствующие item-модели проверяются только под ней.
- `FabricDataGenerator.Pack#addProvider` имеет две формы: `Factory<T>` (`FabricPackOutput -> T`) и
  `RegistryDependentFactory<T>` (`(FabricPackOutput, CompletableFuture<HolderLookup.Provider>) -> T`);
  вторая нужна, когда провайдеру надо передать ещё что-то (например блочный tag-провайдер в item-овый):
  `pack.addProvider((output, registries) -> new MyItemTags(output, registries, blockTags));`

---

## 12. Формат данных: то, что ломается молча

- **Ингредиенты рецептов.** `Ingredient.CODEC` — `HolderSetCodec` над `Registries.ITEM`:
  принимает **строку** (`"minecraft:iron_ingot"`), **строку с `#`** (`"#c:strings"`) или список строк.
  Объектную форму `{"item": …}` / `{"tag": …}` он отвергает. Уже скопированные из старой версии
  рецепты надо конвертировать — в ките для этого лежит `porting-26.2/fix-recipes.py`
  (принимает путь к каталогу рецептов аргументом, идемпотентен, чужие `type`-ы не трогает).
  У Domum Ornamentum так чинились 56 из 136 файлов; остальные 80 — рецепты собственного
  сериализатора, у которых ингредиентов в JSON нет.
- **Item-model-definition (`assets/<ns>/items/<id>.json`)** обязателен с 1.21.4. Мод, портируемый
  с NeoForge 26.1, их скорее всего не содержит вовсе: NeoForge держал совместимость со старым
  `models/item/<id>.json`. Отсутствие файла не ломает сервер, но в клиенте предмет — «отсутствующая модель».
- **`"overrides"` в item-моделях мёртв** с 1.21.4. Ключ не вызывает ошибки, его просто никто не читает —
  и именно поэтому баг молчаливый: предмет становится невидим. Разбор целиком — §10a.
- **`DataProvider` сортирует ключи JSON** (`GsonHelper.writeValue(writer, root, KEY_COMPARATOR)`,
  `/opt/mc-src/net/minecraft/data/DataProvider.java:88`). Перегенерённые файлы будут отличаться от
  NeoForge-овских порядком ключей — это нормально и на diff-сверку с «оракулом» надо делать поправку.
