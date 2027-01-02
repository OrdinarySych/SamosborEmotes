# Samosbor Emotes

[![Minecraft](https://img.shields.io/badge/Minecraft-26.3-5fd38d?style=flat-square)](https://github.com/OrdinarySych/SamosborEmotes/releases/latest)
[![Fabric](https://img.shields.io/badge/Fabric-Loader%20%E2%89%A50.20.1-e5a93c?style=flat-square)](https://fabricmc.net/)
[![Java](https://img.shields.io/badge/Java-25-4c8bf5?style=flat-square)](https://adoptium.net/)
[![Release](https://img.shields.io/badge/Release-v1.1.5-orange?style=flat-square)](https://github.com/OrdinarySych/SamosborEmotes/releases/tag/v1.1.5)
[![License](https://img.shields.io/badge/License-MIT-lightgrey?style=flat-square)](LICENSE)

Клиентский мод для **Minecraft 26.3 (Fabric)** с радиальным колесом эмоций в советской терминальной стилистике сервера **Самосбор Майнкрафт**, анимированными 3D-превью вашего скина в каждом секторе, подколёсами и автосканером команд.

A client-side **Minecraft 26.3 (Fabric)** mod that adds a Soviet industrial radial emote wheel with animated 3D player skin previews in every sector, sub-wheels, and an automatic server command scanner for the **Samosbor** Minecraft server.

![Samosbor Emotes Wheel Preview](docs/preview.png)

---

## Скачать / Download (v1.1.5)

Актуальный файл публикуется в разделе **[Releases](https://github.com/OrdinarySych/SamosborEmotes/releases/latest)**:

| Файл | Назначение |
| --- | --- |
| [`samosbor-emotes-1.1.5+mc26.3.jar`](https://github.com/OrdinarySych/SamosborEmotes/releases/download/v1.1.5/samosbor-emotes-1.1.5+mc26.3.jar) | Клиентский мод (положить в папку `mods/`). |

## Требования / Requirements

- **Minecraft Java** `26.3`
- **Fabric Loader** `>= 0.20.1`
- **Fabric API** для `26.3`
- **Java** `25`
- Мод полностью **клиентский** (на сервер ставить не нужно).

---

## Возможности / Features

- **Советское колесо эмоций (`КПГХ`)**: процедурный SDF-сглаженный атлас с оливковым стальным ободом, винтами, ЭЛТ-экраном, янтарной подсветкой сектора и терракотовым ободом для подколёс.
- **Живые 3D-превью вашего скина в каждом секторе**: поддержка wide/slim моделей и второго слоя одежды.
- **Плавные анимации из реплея сервера**: 7 записанных скелетных клипов с кватернионной SLERP-интерполяцией (помахать, танцы `kokovin93` и `za_dengi`, позы «притвориться мёртвым», «славить солнце», «четвереньки», аплодисменты `искренне` и `саркастично`), а также процедурные анимации для остальных жестов.
- **Основное колесо и подколёса**: одиночные эмоции срабатывают сразу, группы (`▸N`) раскрывают варианты, совместные социальные команды отмечены бейджем `×2`.
- **Простое управление по кликам**: нажал `G` → кликнул по сектору → кликнул по варианту.
- **Автосканер команд сервера**: `/emotewheel scan` (или `/колесо scan`) считывает Brigadier и Tab-подсказки, отфильтровывает ники игроков и сохраняет результат в `config/samosbor-emotes/emotes.json`.

---

## Управление / Controls

| Действие | Кнопка |
| --- | --- |
| Открыть / закрыть колесо | `G` *(переназначается в настройках управления)* |
| Выбрать сектор / открыть подколесо | `ЛКМ` или `1–8` |
| Назад из подколеса / закрыть колесо | `ПКМ`, `Backspace` или клик по центру |
| Переключить страницу (если > 8 секторов) | Колесо мыши, `Q` / `E`, `←` / `→` |
| Закрыть колесо | `Esc` или `G` |

## Команды / Commands

Доступны как `/emotewheel`, так и `/колесо`:

- `/emotewheel` — открыть колесо.
- `/emotewheel scan` — просканировать команды эмоций сервера и их Tab-варианты (`config/samosbor-emotes/emotes.json` и дамп `server-scan.json`).
- `/emotewheel scan <команда>` — проверить варианты конкретной команды.
- `/emotewheel add <команда> [подпись]` — добавить свою команду в колесо.
- `/emotewheel reload` — перечитать `emotes.json`.
- `/emotewheel reset` — сбросить конфиг к стандартным значениям.

---

## Сборка из исходников / Build from Source

Скрипт `build.py` использует установленные библиотеки PrismLauncher (`26.3 Самосбор`), компилирует с `-Xlint:all,-classfile`, прогоняет unit-тесты и упаковывает JAR:

```powershell
python build.py
# или с установкой в PrismLauncher:
python build.py --install
```

## Лицензия / License

Распространяется под лицензией [MIT](LICENSE).
