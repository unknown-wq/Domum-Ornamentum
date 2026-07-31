# FINDINGS-A — новое, чего не было в порт-ките (ядро / сборка / регистрация)

Собрано агентом A на порте Domum Ornamentum, NeoForge 26.1 → Fabric 26.2.
Дублей с `NOTES-A.md` / `PORT-ANY-MOD-26.2.md` здесь нет — только то, что пришлось выяснять самому.

---

### `BlockBehaviour.Properties.setId(...)`, когда конструктор блока не принимает `Properties`

- **Было (NeoForge 26.1):** `DeferredRegister.Blocks.register(name, Supplier<B>)` — NeoForge патчил
  `Properties` и проставлял id за тебя, поэтому мод мог сколько угодно строить `Properties` внутри
  собственных конструкторов блоков (`public BarrelBlock() { super(Properties.ofLegacyCopy(Blocks.OAK_PLANKS)); }`).
- **Стало (26.2):** `BlockBehaviour` читает id **в своём конструкторе**, до того как объект вернётся
  наружу:
  ```java
  public BlockBehaviour(final BlockBehaviour.Properties properties) {
      this.drops = properties.effectiveDrops();                 // → requireNonNull(this.id, "Block id not set")
      this.descriptionId = properties.effectiveDescriptionId();  // → то же самое
  ```
  Перехватить неоткуда: `Properties` создаётся статической фабрикой внутри конструктора блока и
  сразу уходит в `super(...)`. Ни рефлексия, ни access widener не помогают — падение происходит
  **раньше**, чем появляется ссылка на объект.
- **Подтверждено:** `/opt/mc-src/net/minecraft/world/level/block/state/BlockBehaviour.java:104-106`
  (конструктор), `:1154-1156` (`effectiveDrops`), `:1288-1290` (`effectiveDescriptionId`),
  `:1278` (`setId`)
- **Комментарий:** референс-моды этой проблемы не показывают, потому что у них конструкторы блоков
  принимают `Properties` (`/workspace/simple-planes/26.2/src/main/java/xyz/przemyk/simpleplanes/setup/SimplePlanesBlocks.java:34-37`) —
  канонический рецепт `factory.apply(properties.setId(key))` работает только в этом случае.
  У мода с 57 блоками и 13 абстрактными корнями, каждый из которых строит `Properties` сам,
  переписывать конструкторы дорого, и это чужие файлы. Рабочий обходной путь — **контекст-держатель
  + миксин на конструктор `Properties`**:
  ```java
  @Mixin(BlockBehaviour.Properties.class)
  public abstract class BlockBehaviourPropertiesMixin {
      @Inject(method = "<init>", at = @At("RETURN"))
      private void mod$applyPendingId(CallbackInfo ci) {
          ResourceKey<Block> pending = BlockIdContext.get();
          if (pending != null) ((BlockBehaviour.Properties) (Object) this).setId(pending);
      }
  }
  ```
  а регистратор открывает окно ровно вокруг вызова фабрики:
  ```java
  BlockIdContext.set(key);
  try { block = factory.get(); } finally { BlockIdContext.clear(); }
  Registry.register(BuiltInRegistries.BLOCK, key, block);
  ```
  Две грабли, на которых это ломается молча:
  1. **Класс-держатель контекста должен быть пустым.** Миксин трогает его при **каждом** создании
     `Properties`, в том числе на бутстрапе ванильных блоков. Если положить поле прямо в `ModBlocks`,
     первое же ванильное `Properties.of()` инициирует класс мода и зарегистрирует все блоки мода
     посреди бутстрапа. Нужен отдельный класс без статических инициализаторов с побочными эффектами.
  2. **Ванилле это не вредит.** `Blocks.register` сам вызывает `properties.setId(id)` уже после
     конструирования `Properties`, так что «испачканный» id перетирается
     (`/opt/mc-src/net/minecraft/world/level/block/Blocks.java:5692-5694`).

---

### `CreativeModeTab.Builder#withTabsBefore` / `.builder()` без аргументов

- **Было (NeoForge 26.1):** `CreativeModeTab.builder().withTabsBefore(otherTab.getId())…build()`.
- **Стало (26.2):** ванильная фабрика — `CreativeModeTab.builder(CreativeModeTab.Row row, int column)`,
  а `withTabsBefore` **удалён целиком**. Для модов правильная точка входа —
  `net.fabricmc.fabric.api.creativetab.v1.FabricCreativeModeTab.builder()` (без аргументов,
  возвращает ванильный `CreativeModeTab.Builder`), затем
  `Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, ResourceKey<CreativeModeTab>, tab)`.
  Порядок модовых вкладок задаётся порядком регистрации, явного API упорядочивания нет.
- **Подтверждено:** `/opt/mc-src/net/minecraft/world/item/CreativeModeTab.java:49,120-192`;
  `javap net.fabricmc.fabric.api.creativetab.v1.FabricCreativeModeTab` →
  `public static net.minecraft.world.item.CreativeModeTab$Builder builder()`
- **Комментарий:** `CreativeModeTab.Output` не изменился (`accept(ItemStack, TabVisibility)` +
  дефолты `accept(ItemStack)`, `accept(ItemLike[, TabVisibility])`, `acceptAll(...)`), поэтому
  обёртки-декораторы над `DisplayItemsGenerator`/`Output` переносятся дословно
  (`/opt/mc-src/net/minecraft/world/item/CreativeModeTab.java:249-271`). А вот сигнатура
  **пополнения чужих** вкладок другая, чем у `ItemGroupEvents`:
  `CreativeModeTabEvents.modifyOutputEvent(ResourceKey<CreativeModeTab>)` отдаёт `Event<ModifyOutput>`,
  где `void modifyOutput(FabricCreativeModeTabOutput output)` — **один** аргумент, не `(entries)`
  и не `(context, entries)`.

---

### `DataComponentType`, который одновременно `Supplier` самого себя

- **Было (NeoForge 26.1):** `DeferredHolder<DataComponentType<?>, DataComponentType<D>>` — он же
  `Supplier`, плюс NeoForge-перегрузки `ItemStack#get/set/getOrDefault(Supplier<DataComponentType<T>>, …)`.
  Поэтому в коде мирно уживаются `FOO.get()` и `stack.set(FOO, value)`.
- **Стало (26.2):** ванильные `ItemStack` / `DataComponentMap` / `DataComponentPatch.Builder`
  принимают только сырой `DataComponentType<T>`; `Supplier`-перегрузок нет.
- **Подтверждено:** `/opt/mc-src/net/minecraft/core/component/DataComponentType.java:16-70`
  (интерфейс: `codec()`, `ignoreSwapAnimation()`, `streamCodec()` — всего три метода)
- **Комментарий:** `NOTES-A §1` называет обходной путь, но не проговаривает две детали, на которых
  легко ошибиться. Первое: **регистрировать надо обёртку, а не делегат** — в реестре должен лежать
  тот же объект, что и в поле, поиск компонентов идентичностный; соответственно `get()` возвращает
  `this`, а не `delegate`. Второе: если обёртка утекает через публичный API-интерфейс
  (`IDomumOrnamentumApi#getMaterialTextureComponentType()`), **тип возврата в интерфейсе тоже надо
  сменить** с `Supplier<DataComponentType<T>>` на конкретный класс обёртки — иначе `stack.set(...)`
  на месте вызова снова не компилируется. Три метода делегируются в одну строку каждый:
  ```java
  public static final class ComponentType<D> implements DataComponentType<D>, Supplier<DataComponentType<D>> {
      private final DataComponentType<D> delegate;
      public Codec<D> codec() { return delegate.codec(); }
      public boolean ignoreSwapAnimation() { return delegate.ignoreSwapAnimation(); }
      public StreamCodec<? super RegistryFriendlyByteBuf, D> streamCodec() { return delegate.streamCodec(); }
      public DataComponentType<D> get() { return this; }
  }
  ```

---

### `BlockEntityType`, который принимает «все блоки, реализующие интерфейс»

- **Было (NeoForge 26.1):** `BlockEntityType.Builder.of(factory, Block[]).build(null)` — билдер брал
  массив и датафиксер.
- **Стало (26.2):** билдера нет вовсе, конструктор `BlockEntityType(BlockEntitySupplier<T>, Set<Block>)`
  — именно **`Set`**, не массив. Плюс `BlockEntityType` заводит intrusive holder прямо в поле
  (`BuiltInRegistries.BLOCK_ENTITY_TYPE.createIntrusiveHolder(this)`), поэтому созданный тип обязан
  быть зарегистрирован **немедленно** — «создать сейчас, зарегистрировать потом» не работает.
- **Подтверждено:** `/opt/mc-src/net/minecraft/world/level/block/entity/BlockEntityType.java:13-21`
- **Комментарий:** мод, который собирает `validBlocks` фильтром по `BuiltInRegistries.BLOCK.stream()`,
  на Fabric получает **порядок инициализации в явном виде**: класс с блок-сущностями обязан
  класс-грузиться после класса с блоками. У NeoForge это гарантировал порядок событий реестров, у
  Fabric — только порядок вызовов в `onInitialize()`. Отсюда паттерн «пустой `public static void init()`
  в каждом классе-реестре + явная последовательность вызовов в entrypoint»: он не делает ничего,
  кроме как фиксирует момент класс-загрузки.

---

### `RecipeType` без `simple(...)`

- **Было (NeoForge 26.1):** `RecipeType.simple(ResourceLocation)`.
- **Стало (26.2):** метода нет; ванилла регистрирует анонимную реализацию —
  `Registry.register(BuiltInRegistries.RECIPE_TYPE, id, new RecipeType<T>() { public String toString() {…} })`.
- **Подтверждено:** `/opt/mc-src/net/minecraft/world/item/crafting/RecipeType.java:7-24`
- **Комментарий:** `RecipeType.register(String)` в ваниле публичный, но подставляет
  `Identifier.withDefaultNamespace(name)`, то есть пространство имён `minecraft:`. Моду им
  пользоваться нельзя, надо копировать тело.

---

### Fabric Loom 1.17.13: `--offline` не работает даже с прогретым кэшем

- **Было:** —
- **Стало (26.2):** `gradle compileJava --offline` падает на
  `net.fabricmc:sponge-mixin:0.17.3+mixin.0.8.7` и `io.github.llamalad7:mixinextras-fabric:0.5.4` —
  «No cached version … available for offline mode», даже когда в кэше уже лежат `minecraft`,
  `fabric-loader` и все модули `fabric-api`. Эти два артефакта — транзитивные зависимости
  `fabric-loader` и попадают в `compileClasspath` **всегда**, независимо от того, использует мод
  миксины или нет.
- **Подтверждено:** `/home/user/Domum-Ornamentum/26.2` — прогон
  `gradle compileJava --no-daemon --offline` против кэша, где
  `~/.gradle/caches/modules-2/files-2.1/net.fabricmc/` содержит `fabric-loader`, `fabric-loom`,
  `tiny-remapper`, но не `sponge-mixin`
- **Комментарий:** практический вывод для контейнера без сети — первый прогон обязан быть онлайн,
  и планировать `--offline` как способ «не ходить в сеть» нельзя. Полезно, чтобы не потратить цикл
  на диагностику «сломанной конфигурации», которой на самом деле нет.

---

### Точки входа: что действительно требуется в `fabric.mod.json`

- **Было (NeoForge 26.1):** `@Mod(MODID)` + конструктор `(FMLModContainer, Dist)`, всё остальное —
  аннотации `@EventBusSubscriber` со сканированием класспаса.
- **Стало (26.2):** три точки входа, все объявляются явно:
  `main` → `ModInitializer#onInitialize()`,
  `client` → `ClientModInitializer#onInitializeClient()`,
  `fabric-datagen` → `net.fabricmc.fabric.api.datagen.v1.DataGeneratorEntrypoint#onInitializeDataGenerator(FabricDataGenerator)`.
- **Подтверждено:** `/workspace/desolation/src/main/resources/fabric.mod.json` (все три + `modmenu`),
  `/workspace/simple-planes/26.2/src/main/resources/fabric.mod.json`
- **Комментарий:** `fabric-datagen` работает только если в `build.gradle` есть блок
  ```groovy
  fabricApi { configureDataGeneration { client = true } }
  ```
  — он и создаёт задачу `runDatagen`. Без него точка входа просто никогда не вызывается, и никакой
  ошибки при этом нет. `pack.mcmeta` в ресурсах мода **не нужен** (у обоих референс-модов его нет),
  а `icon` необязателен — лучше не указывать вовсе, чем указать несуществующий путь.

---

### `@EventBusSubscriber` → явная регистрация: чего не хватает в таблице соответствий

- **Было (NeoForge 26.1):** `RegisterPayloadHandlersEvent` →
  `event.registrar(MOD_ID).versioned(modVersion).playToServer(...)`.
- **Стало (26.2):** у Fabric **нет версионирования пейлоадов**.
  `PayloadTypeRegistry.serverboundPlay()/.clientboundPlay().register(type, codec)` версии не знает,
  поэтому связка `ModList.get().getModContainerById(MOD_ID).get().getModInfo().getVersion()` не
  переносится, а удаляется целиком.
- **Подтверждено:** `/home/user/Domum-Ornamentum/26.2/src/main/java/com/ldtteam/domumornamentum/network/ModNetworking.java:31-39`
- **Комментарий:** побочный эффект — модовый пейлоад, отправленный клиенту другой версии, теперь не
  отвергается рукопожатием, а падает при декодировании. Модам с эволюционирующим протоколом это надо
  закладывать в сам кодек.
