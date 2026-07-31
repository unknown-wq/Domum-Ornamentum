# Domum Ornamentum → Fabric / Minecraft 26.2

Рабочий репозиторий порта. Обе папки — снапшоты апстрима `ldtteam/Domum-Ornamentum`,
**только код и ресурсы, для чтения, не редактируют**. Сборочная обвязка апстрима удалена:
собирать будем своим Gradle 9.6.1 под Java 25 в отдельной папке `26.2/`.

```
/
├── 26.1/       # ← port/26.1: MC 26.1, NeoForge 26.1.0.2-beta, Java 25, 232 java
├── 1.21.1/     # ← version/1.21.1: MC 1.21.1, NeoForge 21.1.+, Java 21, 231 java
└── 26.2/       # (появится) сам порт на Fabric 26.2
```

## Главное: у апстрима уже есть порт на 26.1

Здесь, в отличие от MineColonies и Structurize, «самой свежей веткой» оказались **две
разные вещи**, и выбирать между ними должен оркестратор, поэтому положены обе.

| | `26.1/` (`port/26.1`) | `1.21.1/` (`version/1.21.1`) |
|---|---|---|
| Коммит | `247f16a`, **30.03.2026** | `9b5af6b`, **24.06.2026** |
| Minecraft | **26.1** | 1.21.1 |
| Лоадер | NeoForge `26.1.0.2-beta` | NeoForge `21.1.+` |
| Java | **25** | 21 |
| `Identifier` вместо `ResourceLocation` | **74 файла уже переписаны**, осталось 2 | 0 (везде `ResourceLocation`, 76 файлов) |
| Build | новый DSL `tableau` | старый ldtteam gradle |

`port/26.1` — настоящий порт: коммит так и называется, «Refactor ResourceLocation to
Identifier in block classes and update gradle properties for versioning», и это
подтверждается кодом. То есть **вся ванильная ось 1.21.1 → 26.1 там уже пройдена**
чужими руками, включая Java 25.

Чего в нём нет: трёх месяцев правок самого мода, ушедших в линию 1.21.1 после 30 марта
(последняя — «Provide block state when querying sub-model quads in
`RetexturedBakedModelBuilder`»), и, разумеется, смены лоадера — это по-прежнему NeoForge.

**Рекомендация:** порт на Fabric 26.2 базировать на `26.1/`. Останется одна ось из двух —
смена лоадера — плюс дельта 26.1 → 26.2 (§8 чеклиста). Мод-фиксы из `1.21.1/` при желании
переносятся точечным диффом: папки лежат рядом именно для этого.

## Зависимости: мод автономен

Проверено на трёх уровнях, и все три говорят одно.

**1. Объявленные зависимости мода.** В `neoforge.mods.toml` обеих веток **ноль секций
`[[dependencies]]`** — только `loaderVersion="[4,)"`. Ни BlockUI, ни Structurize, ни
`ldtteam.common`. В дереве ldtteam Domum Ornamentum — лист, а не потребитель.

**2. Build-уровень.** Весь список внешних зависимостей живёт в `gradle/dependencies.gradle`
и состоит ровно из двух позиций:

```groovy
implementation "mezz.jei:jei-${jei_mcversion}-common-api:${jei_version}"      // JEI API
implementation "mezz.jei:jei-${jei_mcversion}-neoforge-api:${jei_version}"
runtimeOnly    "mezz.jei:jei-${jei_mcversion}-neoforge:${jei_version}"
implementation ("com.ldtteam:datagenerators:${dataGeneratorsVersion}:universal") {
    transitive = false
}
```

⚠ **В ветке `port/26.1` этот блок целиком закомментирован**, а исходники, которые его
используют, на месте (JEI — 4 файла, 22 импорта; `com.ldtteam.data.LanguageProvider` —
23 импорта). То есть 26.1-порт апстрима в опубликованном виде **не собирается** без
одного из двух действий: вырезать эти файлы или дать им замену. Это не мешает
использовать ветку как базу — наоборот, автор уже показал, что именно эти две вещи
и не имеют сборки под 26.x, — но знать надо до старта.

**3. Импорты в коде** (`26.1/src`, 232 java-файла):

| Импорт | Вхождений | Файлов | Что это |
|---|---:|---:|---|
| `com.ldtteam.domumornamentum` | 900 | — | сам мод |
| `org.jetbrains.annotations` | 204 | — | аннотации; при желании → `org.jspecify` (2 вхождения уже есть) |
| `com.google.common` | 63 | — | Guava, приезжает с игрой |
| **`com.ldtteam.data`** | 23 | **23** | **только `LanguageProvider`, и только в `datagen/`** — заменяется `FabricLanguageProvider` или обходится тем, что lang-JSON уже сгенерирован и лежит в ресурсах |
| **`mezz.jei.api`** | 22 | **4** | интеграция с JEI в отдельном пакете `jei/` — режется по §10 или портируется потом |
| `com.mojang.blaze3d` / `serialization` | 25 | — | ваниль |
| apache commons/logging, joml, gson, fastutil, lwjgl | 17 | — | приезжают с игрой |

**Вывод:** внешних имён ровно два, и оба необязательные — датаген-провайдер языка
(23 файла, все в `datagen/`) и JEI (4 файла в своём пакете). Игровая логика не задета
ни тем, ни другим, так что Domum Ornamentum портируется первым и в одиночку.

### Раскладка сорссетов (одинаковая в обеих ветках)

| Сорссет | Содержимое |
|---|---|
| `src/main` | **212 java** — блоки, блок-сущности, рендер, рецепты, `jei/` (4) |
| `src/api` | 19–20 файлов — публичный API, входит в основной jar (`isPartOfPrimaryJar = true`) |
| `src/datagen` | 87 java-генераторов + ~750 уже сгенерированных JSON |

Сгенерированные JSON лежат в репозитории, поэтому датаген для рабочего мода не обязателен —
это ещё одна причина, по которой `com.ldtteam.data` можно просто отрезать.

## Версии на момент снапшотов

Из удалённых `gradle.properties` — больше их взять негде.

**`26.1/`**: `minecraft.version=26.1`, `neoforge.version=26.1.0.2-beta`, `javaVersion=25`,
`curse.id=527361`, build на DSL `tableau` (sourceSets `api` + `main`, api входит в
основной jar).

**`1.21.1/`**: `minecraft.version=1.21.1` (минимум 1.21), `neoforge.version=21.1.+`,
`javaVersion=21`, `modId=domumornamentum`, лицензия GPL-3.0, parchment `2024.11.13`,
JEI `19.8.2.99` для MC 1.21, `dataGeneratorsVersion=1.20.4-0.1.57-ALPHA`.

## Что вычищено из обоих снапшотов

- **Сборка:** `build.gradle`, `settings.gradle`, `gradle.properties`,
  `gradle.backup.properties`, `gradlew`, `gradlew.bat`, `gradle/`.
- **CI:** `.github/` — воркфлоу сборки и релиза на инфраструктуру ldtteam.

Осталось: `src/` (`api` + `main` + `datagen` сорссеты и ресурсы), `LICENSE` (GPL-3.0),
`readme.md` и логотипы самого мода, `.gitattributes`.

## Инструкции по порту

Лежат в форке MineColonies и общие для всей связки: `unknown-wq/minecolonies` →
`porting-26.2/` (план оркестратора, пофайловые рецепты, скрипты ренеймов),
`API-CHECKLIST-26.2.md` (карта изменений API) и `gradle-dist/` (вендорный Gradle 9.6.1).

Порядок портирования по §2 плана — от листьев к потребителям:
**Domum Ornamentum → BlockUI → Structurize → MineColonies.**
