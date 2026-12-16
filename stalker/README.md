# STALKER — главное меню (Godot 4.7)

Перенос HTML-меню «Главное меню» 1:1: фон с параллаксом, виньетка, пункты меню
с линиями/свечением, модальные окна на спрайтах `ui_buttons`/`ui_confirm_panel`, анимированный
курсор-радиация, кнопка музыки, процедурная музыка (Am–G–F–E), щелчки счётчика Гейгера.

Открыть: Godot 4.7 → Import → `project.godot` → F5.

## Структура

```
project.godot
autoload/                 sfx.gd · game_settings.gd (настройки) · game_hooks.gd · radiation_cursor.gd
audio/                    menu_music.gd — процедурная музыка меню
screens/main_menu/        main_menu.tscn|gd · menu_background.gd (фон+параллакс)
                          vignette.gd · screen_fade.gd
ui/ui_kit.gd              общий стиль (Theme, цвета, конструкторы)
ui/screens/               settings_screen.gd · new_game_screen.gd (оверлеи поверх меню)
ui/components/            menu_entry · sprite_button · sound_toggle · item_slot · faction_emblem
ui/dialogs/               confirm_dialog.tscn|gd
data/game_data.gd         группировки, локации, сложность, каталог предметов
screens/game/             заглушка игровой сцены (показывает выбранные параметры)
shaders/  theme/          vignette.gdshader · шрифты
assets/                   backgrounds, fonts, ui, cursor, audio
stalker_icon.png/.ico     иконка проекта
```

## Экраны

- **Настройки** — разделы/подразделы, ползунки громкости, режим окна, VSync, FPS, сглаживание,
  параллакс, размер курсора, мышь. «Применить» сохраняет в `user://game_settings.cfg`.
- **Новая игра** — персонаж, группировка (отношения и описание), стартовая локация, выбор
  снаряжения за очки (ЛКМ — взять, клик по выбранному — вернуть), режимы игры. Параметры
  уходят в `GameHooks.new_game_params`.

## Куда подключать игру

`GameHooks.new_game_requested` (сигнал) или сцена `res://screens/game/game.tscn` (сейчас заглушка) —
она откроется сама после «Новая игра → Начать». «Выход → Да» вызывает `get_tree().quit()`.

## Настройки

- `Music` (узел в main_menu.tscn): `start_on_first_input` — старт музыки только после первого
  клика/клавиши (как в браузере); `music_file` — свой трек вместо процедурного.
- Узел `Logo` скрыт: в оригинальном HTML его нет в DOM (CSS есть). Включить — галочка Visible.
- Mute сохраняется в `user://settings.cfg`.

## Если видна старая иконка

Распаковывай архив в **новую** пустую папку. Если поверх старого проекта — удали там `.godot/`
и `icon.svg`, затем открой проект заново (Godot пересоздаст кэш). Иконка проекта — `stalker_icon.png`,
для Windows-экспорта — `stalker_icon.ico` (`application/config/windows_native_icon`).

## Игровая сцена (прототип)

`screens/game/game.tscn` — «Заброшенный блокпост», строится кодом из `game.gd` (в редакторе виден только корневой узел, запускай через F6).
Рендер переключён на Forward+. Текстуры: `assets/textures/`.
