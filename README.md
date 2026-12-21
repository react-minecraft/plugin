<div align="center">

<a href="https://git.io/typing-svg"><img src="https://readme-typing-svg.demolab.com?font=Manrope&weight=700&size=38&pause=1000&color=EB2544&background=FFFFFF00&center=true&vCenter=true&width=700&lines=React+AntiCheat;Minecraft+Cheat+Protection" alt="React Typing SVG"/></a>

<p>Защита основанная на AI аналитике поворотов</p>

<p>
  <a href="https://github.com/react-minecraft/plugin/actions/workflows/build.yml">
    <img src="https://img.shields.io/github/actions/workflow/status/react-minecraft/plugin/build.yml?style=plastic&label=build&logo=github&logoColor=white" alt="Build">
  </a>
  <a href="https://jitpack.io/#react-minecraft/plugin">
    <img src="https://img.shields.io/badge/JitPack-39A6A3?style=plastic&logo=jitpack&logoColor=white" alt="JitPack">
  </a>
  <a href="https://github.com/react-minecraft/plugin/blob/master/LICENSE">
    <img src="https://img.shields.io/github/license/react-minecraft/plugin?style=plastic&logo=opensourceinitiative&logoColor=white" alt="License">
  </a>
    <br>
  <a href="https://github.com/react-minecraft/plugin/stargazers">
    <img src="https://img.shields.io/github/stars/react-minecraft/plugin?style=plastic&logo=github&logoColor=white" alt="Stars">
  </a>
  <a href="https://github.com/react-minecraft/plugin/network/members">
    <img src="https://img.shields.io/github/forks/react-minecraft/plugin?style=plastic&logo=git&logoColor=white" alt="Forks">
  </a>
</p>

<p>
  <a href="https://react-ac.space"><img src="https://img.shields.io/badge/Website-EB2544?style=plastic&logo=googlechrome&logoColor=white" alt="Website"/></a>
  <a href="https://t.me/react_ac"><img src="https://img.shields.io/badge/Telegram-26A5E4?style=plastic&logo=telegram&logoColor=white" alt="Telegram"/></a>
  <a href="https://t.me/react_ac_support"><img src="https://img.shields.io/badge/Support-555555?style=plastic&logo=telegram&logoColor=white" alt="Support"/></a>
</p>

</div>

---

> [English version](README.en.md)

## Скачивание плагина

- Последние обновления:
    - **[GitHub Nightly](https://github.com/react-minecraft/plugin/releases/tag/nightly)** *(рекомендуется)*
    - **[SpigotMC RU](https://spigotmc.ru/resources/react-besplatnyj-antichit-s-ii-proverkami.5997/updates)**

---

## Требования & Установка

- Платформы (React 2.0.1, API 2): `Paper / Spigot` (с `1.16.5`), `Folia` (`1.19.4+`), `Fabric` (`26.2`), `Minestom` (`26.2`), `Sponge` (`API 17`).
- Java: от 17 для `react-bukkit-*.jar` (Paper/Spigot), от 21 для `react-folia-*.jar`, `react-sponge-*.jar`, `react-fabric-*.jar`, `react-minestom-*.jar`. Само ядро может требовать более новую версию.
- React включает [PacketEvents](https://github.com/retrooper/packetevents) (GPL-3.0). Если на сервере уже установлен совместимый PacketEvents, React использует его. PlaceholderAPI нужен только для его плейсхолдеров.
- Сборки Bukkit и Folia отправляют стандартную статистику в [bStats](https://bstats.org/plugin/bukkit/React%20AntiCheat/35616). Чтобы отключить её, задайте `enabled: false` в `plugins/bStats/config.yml`.

1. Скачайте JAR под свою платформу: `react-bukkit-*.jar` (Paper/Spigot), `react-folia-*.jar` (Folia), `react-fabric-*.jar` (Fabric), `react-minestom-*.jar` (Minestom) или `react-sponge-*.jar` (Sponge).
2. Положите JAR в папку плагинов/модов (`plugins/` для Bukkit/Paper/Folia, `mods/` для Fabric, `plugins/` для Sponge; для Minestom используйте `MinestomRuntime.start`). При переходе со старой сборки `react-paper-*.jar` замените старый JAR вручную и сохраните папку `plugins/React/`.
3. Запустите сервер. Плагин сам скачает React RCP в `plugins/React/.rcp/providers/`, когда есть подписанный стабильный релиз под API 2. Для проверки nightly [поставьте RCP вручную](https://github.com/react-minecraft/rcp#что-это).

Для nightly React 2.0.1 используйте RCP и аддоны, собранные под API 2. Выпущенные ранее версии аддонов под API 1 нужно заменить совместимыми сборками (`hologram-addon` 1.2.2+, `menu-addon` 1.1.2+, `punish-addon` 1.0.4+).
4. Привяжите сервер к аккаунту на https://www.react-ac.space/: `/react link` или `/react link <код>`

> [!IMPORTANT]
> При автоскачивании React проверяет SHA-256 и подпись Ed25519. Если проверка не прошла или GitHub недоступен, React всё равно может загрузить уже установленный совместимый RCP.

### Настройка через окружение

React читает переменные окружения и свойства JVM с теми же именами. Переменная окружения имеет приоритет перед `-D`. Значения `react.config.<файл>.<ключ>` применяются поверх YAML и действуют только в процессе сервера.

Пример для Windows CMD:

```bat
set "react.language=ru"
set "react.config.main.player.combat.time=3s"
set "react.config.rcp-update.channel=prerelease"
set "react.api.url=http://127.0.0.1:18765"
set "react.api.token=<локальный токен>"
```

Язык задаётся значением `ru` или `en`. Доступные имена конфигов: `main`, `actions`, `history`, `punishments`, `database`, `database-driver`, `aim-ai`, `updates`, `plugin-update`, `rcp` и `rcp-update`. Используйте ключи из соответствующего YAML. Списки и карты можно задавать в виде `[...]` и `{...}`. Локальный токен RCP передаётся только на `127.0.0.1` или `[::1]`.

### React RCP

Сторонние библиотеки React хранятся в `plugins/React/.data/libraries`. При первом запуске React скачивает
общие библиотеки и зависимости выбранной базы данных. Если хранилище выключено, драйверы не скачиваются.
При следующих запусках React проверяет SHA-256 локальных JAR и скачивает только отсутствующие или повреждённые файлы.

Аддоны и RCP объявляют связи через Java `ExtensionBootstrap`. Например, `rcp:react-inference` экспортирует
пакет API, который аддон может подключить через `context.require(...)` или `context.optional(...)`.
Библиотеки расширений используют тот же общий кэш.
Пример вызова сервиса и объявления библиотеки есть в [example-addon](https://github.com/react-minecraft/example-addon#вызов-api-установленного-rcp).

Модели и подключение к React живут не в плагине, а в RCP (Runtime Communication Protocol).
Настройки загрузки лежат в `plugins/React/.rcp/react-rcp.yml`:

| Ключ                   | По умолчанию | Описание                                                                |
|------------------------|--------------|-------------------------------------------------------------------------|
| `settings.enabled`     | `true`       | Загружать ли React RCP                                                  |

Обновления React RCP настраиваются в `plugins/React/update/rcp/React.yml`: `enabled`, `channel`
(`release` или `prerelease`) и `pinned-version`. Общие настройки обновлений лежат в
`plugins/React/update/settings.yml`.

Свои настройки RCP хранит в `plugins/React/.rcp/react-inference-rcp/`.

| Модель | ID | Старый ID | Вес запроса | Запросов за 1 кредит |
|---|---|---|---:|---:|
| React Neuron 2.0 | `neuron` | `flower/baseline` | ×1 | 100 000 |
| React Layer 2.0 | `layer` | `flower/ultra` | ×2 | 50 000 |
| React Mind 1.0 `Preview` | `mind` | `vector/preview` | ×4 | 25 000 |

История распознаёт оба варианта ID. Старые записи сохраняются без изменений.
В [React RCP](https://github.com/react-minecraft/rcp#настройки) можно ограничить выбор одной доступной моделью через `model-id` в `plugins/React/.rcp/react-inference-rcp/config.yml`.

Доступ к React Mind 1.0 предоставляется по заявке. Проверить доступные модели можно командой `/react link check`.

| Команда                | Описание                                                       |
|------------------------|----------------------------------------------------------------|
| `/react rcps`          | Все RCP: версия, `api-version`, канал, время последней проверки |
| `/react reboot <all\|rcp\|addons\|имя>` | Перезагрузить выбранные расширения |
| `/react reboot` | Перезагрузить React там, где это поддерживается. На Folia нужен рестарт сервера |
| `/react update [plugin\|имя]` | Проверить обновления сразу: плагин, RCP и аддоны с `enabled: true` в `update/*.yml`. RCP и аддоны перезагружаются при `auto-reboot: true`, плагин применится после рестарта сервера (`react.command.update`, по умолчанию op) |
| `/react test alert [игрок] [проверка] [vl]` | Тестовое оповещение без VL, наказаний и записи в историю (`react.command.test`) |
| `/react test inference [игрок] [вероятность]` | Показать, как модель оценила бы вероятность, только вам (`react.command.test`) |
| `/react link`          | Получить ссылку и привязать сервер к аккаунту React            |
| `/react link <код>`    | Привязать сервер к аккаунту React                               |
| `/react link check`    | Проверить привязку и доступные модели                          |
| `/react alerts [ники]` | Оповещения обо всех игроках или только о указанных             |
| `/react monitor [ники]`| Мониторинг каждого анализа (алиас `/react verbose`)            |

---

## Старт с готовыми настройками

После установки выполните `/react link`, включите `/react alerts` и отправьте себе `/react test alert`. Тест не изменяет VL или историю. В новом `actions.yml` ник в алерте открывает историю, а кнопка ▶ ведёт к сохранённому повтору в Menu. При изменении имени команды Menu обновите ссылку в шаблоне. Для просмотра повтора нужны права меню и `react.menu.replay`.

Отсутствующие официальные аддоны при первом запуске используют канал и закреплённую версию из `update/addons/<имя>.yml`. Стандартный канал аддонов API 2 — `prerelease`, то есть подписанные nightly. Для самого ядра по умолчанию выбран канал релизов. Сторонние репозитории при первой установке используют релизы. При обновлении без закрепления версии ядро не заменяет nightly на релиз с тем же номером. Более новый релиз по-прежнему устанавливается.

## Кик по правилу

В `punishments.yml` действие `[kick] <причина>` отключает игрока, у которого сработало правило. При первом запуске порог Aim-AI составляет 10 VL, затем следующие срабатывания идут через 8 VL. Для режима только с оповещениями оставьте оба раздела `at: {}` и `every: {}` пустыми.

Если установлен совместимый Punish, отключение совпадает с кульминацией сцены. Без обработчика кик выполняется сразу. Действие `[console] kick <player> ...` всегда запускает консольную команду напрямую. Миграция на версию 4 заменяет только точную прежнюю одиночную строку стандартного правила `aim.every."10;8"`. Пользовательские команды и пороги сохраняются.

**Важно для серверов с сохранением вещей.** При установленном Punish его стандартный профиль выбрасывает инвентарь на землю при кике и бане. В `addons/punish-addon/main-config.yml` укажите `settings.stack-drop.types: []`, чтобы отключить реальную потерю вещей. Для автоматических киков можно отдельно выбрать `settings.rule-kick.inventory: visual`.

Аддон может предложить сцену через `KickAnimationEvent.offer(...)`. Ядро выбирает первое предложение после проверки отмены `CheckPunishEvent`. Обработчик вызывает переданный ему `Runnable` в момент удара. Защита от повторных вызовов, смены сессии и зависания сцены на 640 тиков находится в ядре.

## Сборка исходников

Для сборки нужен JDK 21.

1. `git clone https://github.com/react-minecraft/plugin.git`
2. `cd plugin`
3. `./gradlew build`
4. Готовые файлы плагина будут лежать в папках `<ядро>/build/libs`

---

## Как работает анализ?

- Суть плагина в том, что он лишь отправляет запросы на внешний настроенный сайт, вы можете использовать наш
  сайт https://www.react-ac.space/ или же сделать свою модель и использовать ее.
- После получения ответа на запрос анализа, плагин работает с этими данными, для того чтобы мы могли смотреть
  статистику / историю аналитики игроков, так же эти данные сохраняются и доступны в аддонах.
- То что делать с данными уже исключительно ваше решение, можете банить, можете кикать, можете просто проверять вручную,
  но суть плагина - облегчить задачу

---

## Структура

| Модуль   | Описание                                           |
|----------|----------------------------------------------------|
| `api`    | API для RCP и аддонов, контракты серверной платформы |
| `common` | Проверки, данные и загрузка расширений |
| `platform/bukkit` | Единый JAR для Paper и Spigot и общий адаптер для Folia. Встроенный PacketEvents с переиспользованием совместимой установленной версии |
| `platform/folia`  | Точка входа для Folia серверов |
| `platform/fabric` | Адаптер для Fabric |
| `platform/minestom` | Адаптер для Minestom |
| `platform/sponge` | Адаптер для Sponge |

---

## API для разработчиков

> [!IMPORTANT]
> Если вы хотите добавить в плагин какую либо функцию / механику, то вы можете создать аддон, помощь в их создании
> оказывает https://t.me/g4vrk/
>
> Для React 2.0.1 укажите `api-version: 2` в метаданных расширения.

Примеры с пояснениями:

- **[example-rcp](https://github.com/react-minecraft/example-rcp)**: своя модель, результат в проверке и подкоманда `/react`.
  RCP собирается только против `react-api` и грузится, пока совпадает `api-version`;
- **[example-addon](https://github.com/react-minecraft/example-addon)**: аддон на событиях плагина, собирается против `react-common`.

<details>
<summary><b>Подключение через JitPack</b></summary>

<br>

<div align="center">

<b>Gradle (Kotlin DSL)</b>

</div>

```kotlin
repositories {
    maven("https://jitpack.io")
}

dependencies {
    compileOnly("com.github.react-minecraft.plugin:react-api:VERSION")
    compileOnly("com.github.react-minecraft.plugin:react-common:VERSION")
}
```

<div align="center">

<b>Maven</b>

</div>

```xml

<repositories>
    <repository>
        <id>jitpack.io</id>
        <url>https://jitpack.io</url>
    </repository>
</repositories>

<dependency>
    <groupId>com.github.react-minecraft.plugin</groupId>
    <artifactId>react-common</artifactId>
    <version>VERSION</version>
    <scope>provided</scope>
</dependency>
```

</details>

---

## Лицензия

Плагин распространяется под MIT — см. [LICENSE](LICENSE).
