# FINDINGS-B — блоки, предметы, блок-сущности, контейнеры, рецепты, сеть (NeoForge 26.1 → Fabric 26.2)

Только то, чего **не было** в `PORT-ANY-MOD-26.2.md` / `NOTES-A.md` / `NOTES-B.md`.
Всё подтверждено грепом по `/opt/mc-src` (декомпил 26.2) или `javap` по jar'ам fabric-api.

---

## 0. Класспас для проверки без Gradle: нужен **инъецированный** jar, а не `minecraft-merged-deobf`

- **Было:** —
- **Стало:** для быстрой javac-проверки пакета есть два разных minecraft-jar'а, и один из них врёт:
  * `~/.gradle/caches/fabric-loom/minecraftMaven/net/minecraft/minecraft-merged-deobf/26.2/minecraft-merged-deobf-26.2.jar`
    — **без** interface injection от Fabric API;
  * `<project>/.gradle/loom-cache/minecraftMaven/net/minecraft/minecraft-merged-<hash>/26.2/minecraft-merged-<hash>-26.2.jar`
    — **с** инъекциями, это то, чем реально компилирует Loom.
- **Подтверждено:** `javap -cp <deobf>.jar net.minecraft.world.item.crafting.RecipeAccess` → `interface RecipeAccess {…}`;
  `javap -cp <project loom-cache>.jar …RecipeAccess` → `interface RecipeAccess extends net.fabricmc.fabric.api.recipe.v1.FabricRecipeAccess`.
- **Комментарий:** на «плохом» jar'е javac даёт **ложные** ошибки вида
  `cannot find symbol: method getSynchronizedRecipes() location: interface RecipeAccess` и
  `method does not override … getRenderData()`. Это не ошибки порта. `/opt/mc-src` декомпилирован
  из инъецированного jar'а и потому прав — если `/opt/mc-src` показывает `extends Fabric…`, а javac
  ругается, виноват класспас.

---

## 1. Рендер-данные блок-сущности: `ModelData` → `RenderDataBlockEntity#getRenderData()`

- **Было (NeoForge):** `BlockEntity#getModelData()` → `ModelData.builder().with(ModelProperty, value).build()`,
  плюс `BlockEntity#requestModelDataUpdate()` и `BlockEntity#onLoad()`.
- **Стало (26.2):** ванильный `BlockEntity` **уже** реализует
  `net.fabricmc.fabric.api.blockgetter.v2.RenderDataBlockEntity` (инъекция из `fabric-block-getter-api-v2`).
  Единственный метод — `default Object getRenderData()`. Никакого key/value-контейнера нет:
  отдаёшь свой объект как есть, модель на другой стороне его кастует.
  `requestModelDataUpdate()` и `onLoad()` **не существуют** — своя перерисовка делается вручную:
  `level.setBlocksDirty(worldPosition, Blocks.AIR.defaultBlockState(), getBlockState())` под `level.isClientSide()`.
- **Подтверждено:** `/opt/mc-src/net/minecraft/world/level/block/entity/BlockEntity.java:8,43`;
  `javap -cp fabric-block-getter-api-v2-2.0.7+*.jar net.fabricmc.fabric.api.blockgetter.v2.RenderDataBlockEntity`.
- **Комментарий:** `ModelProperty<T>` больше не нужен как ключ — целый класс модовых «properties»
  умирает вместе с `ModelData`. Договоритесь между агентом блоков и агентом моделей о **типе**
  возвращаемого объекта: он и есть весь контракт.

---

## 2. `BlockEntity#saveToItem` удалён; `BlockItem.setBlockEntityData` принимает `TagValueOutput`

- **Было (1.21.1/26.1):** `blockEntity.saveToItem(stack, provider)`;
  `BlockItem.setBlockEntityData(stack, type, CompoundTag)`;
  `BlockEntity#removeComponentsFromTag(CompoundTag)`.
- **Стало (26.2):**
  ```java
  TagValueOutput out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, registries);
  blockEntity.saveCustomOnly(out);
  blockEntity.removeComponentsFromTag(out);          // теперь принимает ValueOutput
  BlockItem.setBlockEntityData(stack, blockEntity.getType(), out);
  stack.applyComponents(blockEntity.collectComponents());
  ```
  Для простого случая (у BE только компоненты) хватает одной строки
  `stack.applyComponents(blockEntity.collectComponents())`.
- **Подтверждено:** `/opt/mc-src/net/minecraft/world/item/BlockItem.java:206`;
  эталон целиком — `/opt/mc-src/net/minecraft/server/network/ServerGamePacketListenerImpl.java:708-716`;
  однострочник — `/opt/mc-src/net/minecraft/world/level/block/ShulkerBoxBlock.java:113`.
- **Комментарий:** `DataComponents.BLOCK_ENTITY_DATA` теперь **не** `CustomData`, а
  `TypedEntityData<BlockEntityType<?>>` (`/opt/mc-src/net/minecraft/core/component/DataComponents.java:267`).
  Читать сырой тег — `typedEntityData.getUnsafe()` / `copyTagWithoutId()`.

---

## 3. Список компаундов в NBT блок-сущности сохраняется байт-в-байт через `childrenList`

- **Было:** `ListTag` из `{offset:int, bool:byte}` + `compound.put("offsets", listTag)`.
- **Стало:**
  ```java
  ValueOutput.ValueOutputList list = output.childrenList("offsets");
  ValueOutput e = list.addChild(); e.putInt("offset", …); e.putBoolean("bool", …);
  // чтение
  for (ValueInput e : input.childrenListOrEmpty("offsets")) { e.getIntOr("offset", -1); e.getBooleanOr("bool", false); }
  ```
- **Подтверждено:** `/opt/mc-src/net/minecraft/world/level/storage/ValueOutput.java:36,50-56`,
  `.../ValueInput.java:20-22,61-65`.
- **Комментарий:** совместимость со старыми сохранениями сохраняется полностью — это не «новый формат»,
  а тот же `ListTag` компаундов. Не поддавайтесь соблазну переписать на `output.list(name, Codec)`:
  тот пишет список **значений кодека**, формат другой, старые миры отвалятся молча.

---

## 4. `Recipe#placementInfo()` не имеет права вернуть `null` — иначе рецепты падают на загрузке датапака

- **Было:** в 1.21.1 такого метода не было; при механическом порте на 26.x его добавляют
  «заглушкой» `return null` (так сделано и в апстримовом `port/26.1` Domum Ornamentum).
- **Стало (26.2):** `RecipeManager#finalizeRecipeLoading` дёргает
  `recipe.placementInfo().isImpossibleToPlace()` **для каждого** загруженного рецепта.
  `null` → `NullPointerException` внутри `forEach` → падает весь этап загрузки рецептов.
  Правильно: `PlacementInfo.NOT_PLACEABLE` (для рецептов не из книги) + `isSpecial() → true`,
  иначе в лог сыплется `Recipe … can't be placed due to empty ingredients and will be ignored`
  по строке на рецепт (у DO это ~700 строк).
  `recipeBookCategory()` тоже не должен быть `null` — берите `RecipeBookCategories.CRAFTING_MISC`.
- **Подтверждено:** `/opt/mc-src/net/minecraft/world/item/crafting/RecipeManager.java:98,230,237`;
  `/opt/mc-src/net/minecraft/world/item/crafting/PlacementInfo.java:11,71`;
  `/opt/mc-src/net/minecraft/world/item/crafting/RecipeBookCategories.java:10`.
- **Комментарий:** близкий родственник ловушки с `ItemStackTemplate`: симптом снаружи почти тот же
  («рецептов нет»), но здесь в консоли всё-таки будет NPE. Проверять обязательно **до** `runServer`.

### Про `ItemStackTemplate` — когда ловушка НЕ применяется
`ShapedRecipe` в 26.2 действительно хранит результат как `ItemStackTemplate`
(`/opt/mc-src/net/minecraft/world/item/crafting/ShapedRecipe.java:11,24,41,71`), и `ItemStack.CODEC`
в поле `result` собственного рецепта — реальная мина. Но если рецепт **не хранит `ItemStack`**,
а хранит `Holder<Block>`/`Identifier` + `count` + `DataComponentPatch` и собирает стак в `assemble()`
уже в рантайме, менять нечего: `BuiltInRegistries.BLOCK.holderByNameCodec()` и
`DataComponentPatch.CODEC` при загрузке датапака валидны.

---

## 5. Свои рецепты, читаемые из меню на клиенте: `RecipeAccess#getSynchronizedRecipes()`

- **Было (NeoForge/1.21.1):** `level.getRecipeManager().getRecipesFor(TYPE, input, level)` работает на обеих сторонах.
- **Стало (26.2 + Fabric):** `Level#getRecipeManager()` удалён; `Level#recipeAccess()` даёт `RecipeAccess`,
  и только серверный экземпляр — `RecipeManager`. Полный список рецептов на клиенте даёт
  `fabric-recipe-api-v1`:
  ```java
  // регистрация (один раз, рядом с регистрацией сериализатора)
  RecipeSynchronization.synchronizeRecipeSerializer(MY_SERIALIZER);
  // использование, обе стороны
  Stream<RecipeHolder<T>> s = level.recipeAccess().getSynchronizedRecipes()
        .<MyInput, MyRecipe>getAllMatches(MY_TYPE, input, level);
  ```
- **Подтверждено:** `/opt/mc-src/net/minecraft/world/level/Level.java:1064`,
  `/opt/mc-src/net/minecraft/world/item/crafting/RecipeAccess.java:3,6`;
  `javap` на `fabric-recipe-api-v1-9.0.20+*.jar`:
  `net.fabricmc.fabric.api.recipe.v1.sync.RecipeSynchronization#synchronizeRecipeSerializer(RecipeSerializer<?>)`,
  `net.fabricmc.fabric.api.recipe.v1.sync.SynchronizedRecipes#getAllMatches(RecipeType,I,Level)`.
- **Комментарий:** пакеты — `…recipe.v1.sync.*` (в NOTES-A они указаны как `…recipe.v1.*`, это неточность);
  `FabricRecipeAccess`/`FabricRecipeManager` лежат в `…recipe.v1`, а `RecipeSynchronization`/`SynchronizedRecipes` —
  в `…recipe.v1.sync`. `getAllMatches` возвращает `Stream`, не `List` (`getRecipesFor` возвращал
  изменяемый список) — нужен `.collect(Collectors.toCollection(ArrayList::new))`, если потом сортируете.
  Без `synchronizeRecipeSerializer` клиент рецептов не увидит и меню будет пустым — молча.

---

## 6. `RecipeHolder#id()` — это `ResourceKey<Recipe<?>>`, а датаген принимает только ключ

- **Было:** `RecipeHolder::id` → `Identifier`; `RecipeOutput#accept(Identifier, Recipe<?>, AdvancementHolder)`.
- **Стало (26.2):** `RecipeHolder#id()` → `ResourceKey<Recipe<?>>`; путь берётся как `holder.id().identifier()`.
  То же в датагене:
  `RecipeOutput#accept(ResourceKey<Recipe<?>>, Recipe<?>, @Nullable AdvancementHolder)`,
  `RecipeUnlockedTrigger.unlocked(ResourceKey<Recipe<?>>)`,
  `AdvancementRewards.Builder.recipe(ResourceKey<Recipe<?>>)`.
  А вот `Advancement.Builder#build(...)` по-прежнему берёт **`Identifier`**.
- **Подтверждено:** `/opt/mc-src/net/minecraft/data/recipes/RecipeOutput.java:11`,
  `/opt/mc-src/net/minecraft/advancements/triggers/RecipeUnlockedTrigger.java:23`,
  `/opt/mc-src/net/minecraft/advancements/AdvancementRewards.java:116`,
  `/opt/mc-src/net/minecraft/advancements/Advancement.java:215`.
- **Комментарий:** конвертация — `ResourceKey.create(Registries.RECIPE, identifier)`. И общий рефлекс 26.2:
  **`ResourceKey#location()` переименован в `ResourceKey#identifier()`** — задевает любой
  `builtInRegistryHolder().key().location()`.

---

## 7. Блочные хуки, которые были NeoForge-only и в 26.2 не имеют замены

| NeoForge (1.21.1/26.1) | 26.2 | что делать |
|---|---|---|
| `Block#getExplosionResistance(BlockState, BlockGetter, BlockPos, Explosion)` | только `Block#getExplosionResistance()` без аргументов (`Block.java:445`) | позиции нет → значение блок-сущности недоступно; §10 |
| `Block#getSoundType(BlockState, LevelReader, BlockPos, Entity)` | только `BlockBehaviour#getSoundType(BlockState)` (`BlockBehaviour.java:404`) | то же |
| `Block#rotate(BlockState, LevelAccessor, BlockPos, Rotation)` | только `rotate(BlockState, Rotation)` (`BlockBehaviour.java:255`) | то же |
| `IBlockExtension#shouldDisplayFluidOverlay(...)` | нет нигде (`grep -rn shouldDisplayFluidOverlay /opt/mc-src` → 0) | миксин в `LiquidBlockRenderer` или §10 |
| `IItemExtension#verifyComponentsAfterLoad(ItemStack)` | нет ни в ванили, ни в `FabricItem` | своя DFU-логика теряет вызывающую сторону; §10 |

`fabric-block-api-v1` даёт **только** `FabricBlock#getAppearance(...)` — на эти дыры он не отвечает
(javap на `fabric-block-api-v1-3.0.3+*.jar`: `FabricBlock`, `FabricBlockState`, `FabricBlock$FabricProperties`,
`BlockFunctionalityTags` — и всё).
`fabric-item-api-v1`'s `FabricItem` — тоже мимо: `allowComponentsUpdateAnimation`,
`allowContinuingBlockBreaking`, `getCraftingRemainder`, `canBeEnchantedWith`, `getCreatorNamespace`.

---

## 8. Ванильные сигнатуры блоков/предметов, изменившиеся в 26.2 (сверх того, что в ките)

| было | стало | источник |
|---|---|---|
| `getCloneItemStack(BlockState, HitResult, LevelReader, BlockPos, Player)` (NeoForge) | `protected ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state, boolean includeData)` | `BlockBehaviour.java:408` |
| `updateShape(BlockState, Direction, BlockState, LevelAccessor, BlockPos, BlockPos)` | `protected BlockState updateShape(BlockState, LevelReader, ScheduledTickAccess, BlockPos, Direction directionToNeighbour, BlockPos neighbourPos, BlockState neighbourState, RandomSource)` | `BlockBehaviour.java:148`, эталон `StairBlock.java:112-129` |
| `level.scheduleTick(pos, Fluids.WATER, …)` внутри `updateShape` | `ticks.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level))` — планировщик теперь отдельный параметр | `StairBlock.java:123` |
| `net.minecraft.world.level.block.state.properties.DirectionProperty` | **класса нет** → `EnumProperty<Direction>` | `HorizontalDirectionalBlock.java:11`, `BlockStateProperties.java:53-57` |
| `WallBlock.NORTH_WALL/EAST_WALL/SOUTH_WALL/WEST_WALL` | на `WallBlock` они называются `NORTH/EAST/SOUTH/WEST`; исходные — `BlockStateProperties.NORTH_WALL` и т.д. | `WallBlock.java:36-39` |
| `BlockBehaviour.Properties#noCollission()` (две `s`) | `noCollision()` | `BlockBehaviour.java:1080` |
| `Block#onRemove(BlockState, Level, BlockPos, BlockState, boolean)` | `protected void affectNeighborsAfterRemoval(BlockState, ServerLevel, BlockPos, boolean movedByPiston)` — **`ServerLevel`**, не `Level` | `BlockBehaviour.java:173` |
| `LevelHeightAccessor#getMinBuildHeight()` | `getMinY()` | `LevelHeightAccessor.java:9` |
| `LevelReader#getShade(Direction, boolean)` | **удалён** | — |
| `LevelReader` — новый абстрактный метод | `EnvironmentAttributeReader environmentAttributes()`; заглушка — `EnvironmentAttributeReader.EMPTY` | `LevelReader.java:222`, `world/attribute/EnvironmentAttributeReader.java:10` |
| `ChunkAccess#setUnsaved(boolean)` | `markUnsaved()` | `ChunkAccess.java:263` |
| `Slot#getSlotIndex()` | `getContainerSlot()` (поле `slot` приватное) | `world/inventory/Slot.java:11,159` |
| `ItemStack#onCraftedBy(Level, Player, int)` | `onCraftedBy(Player, int)` | `ItemStack.java:721` |
| `Items.WHITE_CONCRETE_POWDER` (и прочие цветные) | `Items.CONCRETE_POWDER.pick(DyeColor.WHITE)` — `ColorCollection<Item>`; `DyeColor` лежит в `net.minecraft.world.item` | `Items.java:643`, `block/ColorCollection.java:90` |
| `Item#appendHoverText(ItemStack, TooltipContext, List<Component>, TooltipFlag)` | `appendHoverText(ItemStack, Item.TooltipContext, TooltipDisplay, Consumer<Component>, TooltipFlag)` — `tooltip.add(x)` → `tooltip.accept(x)` | `Item.java:323` (импорты `Item.java:11,75`) |

`ScheduledTickAccess` лежит в **`net.minecraft.world.level`**, а не в `net.minecraft.world.ticks`
(`/opt/mc-src/net/minecraft/world/level/ScheduledTickAccess.java`).

---

## 9. `DataComponentPatch.Builder` нельзя наследовать

- **Было:** мод расширял `DataComponentPatch.Builder`, дополняя его методом `update(...)`; работало,
  потому что NeoForge access-transformer'ом открывал конструктор и поле `map`.
- **Стало (26.2):** `private Builder()` и `private final Reference2ObjectMap<…> map`.
  Fabric-эквивалента AT нет (accesswidener можно, но ради одного билдера не стоит).
  Дешевле держать собственную `Map<DataComponentType<?>, Optional<?>>` и собирать
  `DataComponentPatch.builder()` только в `build()`.
- **Подтверждено:** `/opt/mc-src/net/minecraft/core/component/DataComponentPatch.java:243-274`.

---

## 10. Обёртка «`DataComponentType<T>` + `Supplier<DataComponentType<T>>`» ломает перегрузки

- **Было:** приём из NOTES-A §1 — регистрировать компонент классом, который реализует и
  `DataComponentType<T>`, и `Supplier<DataComponentType<T>>`, чтобы работали и `X`, и `X.get()`.
- **Стало:** приём рабочий, но у него есть побочка: любой ваш **свой** класс, где рядом лежат
  `set(DataComponentType<T>, T)` и `set(Supplier<DataComponentType<T>>, T)`, начинает давать
  `reference to set is ambiguous` — обе перегрузки применимы к обёртке.
- **Комментарий:** лечится удалением `Supplier`-перегрузок (обёртка делает их лишними).
  Проверьте это во всех своих билдерах/хелперах, а не только там, где компилятор ткнул первым.

---

## 11. Сеть: `PacketDistributor` → `PlayerLookup` + `ServerPlayNetworking`, и где взять `MinecraftServer`

- **Было:** `PacketDistributor.sendToPlayer / sendToPlayersInDimension / sendToPlayersNear /
  sendToAllPlayers / sendToPlayersTrackingEntity(AndSelf) / sendToPlayersTrackingChunk / sendToServer`.
- **Стало (26.2 + Fabric):**

  | NeoForge | Fabric |
  |---|---|
  | `sendToPlayer(p, m)` | `ServerPlayNetworking.send(p, m)` |
  | `sendToPlayersInDimension(level, m)` | `PlayerLookup.level(level)` |
  | `sendToPlayersNear(level, excluded, x,y,z,r, m)` | `PlayerLookup.around(level, new Vec3(x,y,z), r)` + вручную отфильтровать `excluded` |
  | `sendToAllPlayers(m)` | `PlayerLookup.all(server)` — **нужен `MinecraftServer`** |
  | `sendToPlayersTrackingEntity(e, m)` | `PlayerLookup.tracking(e)` |
  | `sendToPlayersTrackingEntityAndSelf(e, m)` | `PlayerLookup.tracking(e)` + сам `e`, если это `ServerPlayer` |
  | `sendToPlayersTrackingChunk(level, chunkPos, m)` | `PlayerLookup.tracking(level, chunkPos)` |
  | `sendToServer(m)` | `ClientPlayNetworking.send(m)` — **клиентский класс** |

- **`ServerLifecycleHooks.getCurrentServer()` замены не имеет.** Дешёвая: статическое поле,
  заполняемое из `ServerLifecycleEvents.SERVER_STARTING` и обнуляемое в `SERVER_STOPPED`
  (`fabric-lifecycle-events-v1`, `net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents`).
- **`FMLEnvironment.production`** → `!FabricLoader.getInstance().isDevelopmentEnvironment()`
  (`net.fabricmc.loader.api.FabricLoader`, ядро лоадера, отдельная зависимость не нужна).
- **Комментарий по дедикейт-серверу:** `ClientPlayNetworking` можно звать из **тела** default-метода
  общего интерфейса — константы пула резолвятся лениво per call site. Нельзя — в сигнатуре, типе поля
  или `implements`. Держите один клиентский класс с единственным `sendToServer(payload)`,
  на который ссылается общий `IServerboundDistributor#sendToServer()`.
- **Подтверждено:** `javap` на `fabric-networking-api-v1-6.3.3+*.jar` (`PlayerLookup`, `ServerPlayNetworking`),
  `fabric-lifecycle-events-v1-4.1.3+*.jar` (`ServerLifecycleEvents`).

---

## 12. Приёмник пакета вместо `IPayloadContext`

- **Было:** `void onExecute(IPayloadContext ctx)` + `ctx.player()` + `ctx.enqueueWork(…)`.
- **Стало:** `ServerPlayNetworking.registerGlobalReceiver(TYPE, (payload, context) -> …)`,
  `context.player()` → `ServerPlayer`. `enqueueWork` не нужен и не существует: хендлер уже на
  игровом потоке. Сам `record … implements CustomPacketPayload` + `Type` + `StreamCodec` не меняется
  вообще — это ванильное API.
- **Комментарий:** удобно оставить прежний метод `onExecute`, поменяв параметр с `IPayloadContext`
  на `@Nullable Player`, — тогда тело обработчика не трогается.

---

## 13. Мелочи, стоившие времени

* `CompoundTag#contains(String, int type)` (двухаргументный, с типом) удалён; остался
  `contains(String)`. Типизированная проверка выражается через `Optional`-геттеры:
  `tag.getString(k).ifPresent(...)`, `tag.getCompound(k).ifPresent(...)`
  (`/opt/mc-src/net/minecraft/nbt/CompoundTag.java:275,331,351`).
* `CustomData#getUnsafe()` больше нет — есть `copyTag()`. `getUnsafe()` остался у `TypedEntityData`
  (`/opt/mc-src/net/minecraft/world/item/component/TypedEntityData.java:171`).
* `net.minecraft.Util` → **`net.minecraft.util.Util`** (`Util.copyAndPut` на месте, `Util.java:1181`).
* `ResultContainer#awardUsedRecipes(Player, List<ItemStack>)` жив, но приехал из интерфейса
  `RecipeCraftingHolder` (`/opt/mc-src/net/minecraft/world/inventory/RecipeCraftingHolder.java:17`),
  а не с самого `ResultContainer` — на компиляцию не влияет, но при грепе легко решить, что метод исчез.
* `Recipe#assemble(T input)` — без `HolderLookup.Provider`; `Recipe#getResultItem(...)` удалён
  из интерфейса совсем. Если меню показывает «что получится» без входов — оставьте свой метод
  с тем же именем, но **без** `@Override`.
* `RecipeSerializer` — record, а не интерфейс: класс `XxxRecipeSerializer implements RecipeSerializer<…>`
  превращается в фабрику `static RecipeSerializer<T> create()`.
* Меню, открываемое без дополнительных данных, **не требует** `ExtendedMenuType`: сервер открывает его
  через `state.getMenuProvider(level, pos)` → `player.openMenu(provider)`, клиентский конструктор
  `(int, Inventory)` подходит под обычный `MenuType`. `ExtendedMenuType` нужен только там, где
  NeoForge писал `player.openMenu(provider, buf -> …)`.
* Ловушка порядка при `sed`-переименовании `DirectionProperty` → `EnumProperty<Direction>`:
  в файле после этого нужен импорт `net.minecraft.core.Direction`, а он там был не всегда
  (`DirectionProperty` его не требовал).
* Клиентская сторона обновления блок-сущности: `ClientPacketListener#handleBlockEntityData` зовёт
  `blockEntity.loadWithComponents(TagValueInput.create(...))`
  (`/opt/mc-src/net/minecraft/client/multiplayer/ClientPacketListener.java:1476`) — то есть NeoForge-овские
  `onDataPacket(Connection, ValueInput)` и `handleUpdateTag(ValueInput)` можно просто удалить,
  штатного `loadAdditional(ValueInput)` достаточно.
