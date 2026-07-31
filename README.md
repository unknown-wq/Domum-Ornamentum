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

Проверено по импортам в `26.1/src` (232 java-файла). **Ни одной внешней библиотеки
ldtteam в рантайме** — ни BlockUI, ни Structurize, ни `ldtteam.common`. Domum Ornamentum
здесь лист дерева зависимостей, и портировать его можно первым и в одиночку.

| Импорт | Вхождений | Файлов | Что это |
|---|---:|---:|---|
| `com.ldtteam.domumornamentum` | 900 | — | сам мод |
| `org.jetbrains.annotations` | 204 | — | аннотации; при желании → `org.jspecify` (2 вхождения уже есть) |
| `com.google.common` | 63 | — | Guava, приезжает с игрой |
| **`com.ldtteam.data`** | 23 | **23** | **только `LanguageProvider`, и только в `datagen/`** — заменяется Fabric-провайдером или обходится тем, что lang-JSON уже сгенерирован и лежит в ресурсах |
| **`mezz.jei.api`** | 22 | **4** | интеграция с JEI в отдельном пакете `jei/` — режется по §10 или портируется потом |
| `com.mojang.blaze3d` / `serialization` | 25 | — | ваниль |
| apache commons/logging, joml, gson, fastutil, lwjgl | 17 | — | приезжают с игрой |

**Вывод:** единственные два внешних имени — датаген-провайдер языка (23 файла, все в
`datagen/`) и JEI (4 файла, изолированы в своём пакете). Ни то ни другое не мешает
получить работающий мод: оба выключаются, не задевая игровой логики.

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
