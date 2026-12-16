extends Control
## Главное меню — порт index.html («Главное меню») 1:1.
## Раскладка для окна 16:9 (1280×720), дальше масштабируется stretch-режимом проекта.

const MENU_ENTRY_H := 46.0

@onready var _logo: TextureRect = %Logo
@onready var _items_box: VBoxContainer = %Items
@onready var _footer: RichTextLabel = %Footer
@onready var _sound: SoundToggle = %Sound
@onready var _dialog: ConfirmDialog = %Dialog
@onready var _fade: ScreenFade = %Fade
@onready var _music: MenuMusic = %Music

var _entries: Array[MenuEntry] = []
var _items: Array[Dictionary] = []
var _sel := -1
var _overlay: Control   # открытый экран «Настройки» / «Новая игра»


func _ready() -> void:
	_items = [
		{"label": "Новая игра", "run": func() -> void: _open_overlay(NewGameScreen.new())},
		{"label": "Продолжить", "disabled": true},   # пока нет сохранений
		{"label": "Сохранения", "run": func() -> void: _info("Сохранения", "Сохранённых игр пока нет.")},
		{"label": "Настройки", "run": func() -> void: _open_overlay(SettingsScreen.new())},
		{"label": "Выход", "run": _ask_exit},
	]
	_build_items()
	if GameSettings.use_touch():
		var menu: Control = get_node("Menu")
		menu.pivot_offset = Vector2(220, 115)
		menu.scale = Vector2.ONE * 1.45
		menu.position.y -= 30.0

	_footer.text = ""
	_footer.append_text(tr("Версия 0.1"))
	GameSettings.changed.connect(func() -> void:
		_footer.text = ""
		_footer.append_text(tr("Версия 0.1")))

	_sound.muted = _music.muted
	_sound.toggled.connect(_music.set_muted)
	_music.started.connect(func() -> void: _sound.waiting = false)
	_sound.waiting = not _music.is_started

	_dialog.closed.connect(_on_dialog_closed)

	_fade.color.a = 1.0
	_intro.call_deferred()


func _input(event: InputEvent) -> void:
	if event is InputEventKey and event.pressed:
		_on_key(event)


# ---------------------------------------------------------------- пункты меню

func _build_items() -> void:
	for i in _items.size():
		var it := _items[i]
		var e := MenuEntry.new()
		e.label = it["label"]
		e.disabled = it.get("disabled", false)
		e.custom_minimum_size = Vector2(0, MENU_ENTRY_H)
		e.size_flags_horizontal = Control.SIZE_EXPAND_FILL
		_items_box.add_child(e)
		_entries.append(e)
		if not e.disabled:
			e.entered.connect(_select.bind(i))
			e.pressed_down.connect(func() -> void:
				if not _dialog.is_open():
					Sfx.press())
			e.activated.connect(func() -> void:
				if not _dialog.is_open():
					(it["run"] as Callable).call())
		e.exited.connect(_on_entry_exited)


func _select(i: int) -> void:
	if _dialog.is_open():
		return
	if _sel != i:
		Sfx.geiger(1 + randi() % 2)
	_sel = i
	for k in _entries.size():
		_entries[k].set_hovered(k == i and not _items[k].get("disabled", false))


## mouseleave на #menu: подсветка снимается, только когда курсор ушёл с меню целиком.
func _on_entry_exited() -> void:
	if _dialog.is_open():
		return
	var menu_rect := _items_box.get_global_rect()
	if not menu_rect.has_point(get_global_mouse_position()):
		_sel = -1
		for e in _entries:
			e.clear_state()


# ---------------------------------------------------------------- модальные окна

func _info(title: String, msg: String) -> void:
	_open_dialog(title, msg, [{"id": &"ok"}, {"id": &"close"}])


## Полноэкранные экраны поверх меню (музыка и фон продолжают играть).
func _open_overlay(scr: Control) -> void:
	if _overlay != null or _dialog.is_open():
		return
	_overlay = scr
	for e in _entries:
		e.clear_state()
	_sel = -1
	get_node("Menu").visible = false
	_footer.visible = false
	scr.modulate.a = 0.0
	add_child(scr)
	move_child(scr, _fade.get_index())   # затемнение при старте остаётся поверх
	create_tween().tween_property(scr, "modulate:a", 1.0, 0.25)
	scr.connect("back_requested", _close_overlay)
	if scr.has_signal("start_requested"):
		scr.connect("start_requested", _on_start_requested)


func _close_overlay() -> void:
	if _overlay == null:
		return
	var o := _overlay
	_overlay = null
	get_node("Menu").visible = true
	_footer.visible = true
	var t := create_tween()
	t.tween_property(o, "modulate:a", 0.0, 0.2)
	await t.finished
	o.queue_free()


func _on_start_requested(params: Dictionary) -> void:
	GameHooks.new_game_params = params
	_leave("Загрузка…", GameHooks.on_new_game)


func _ask_exit() -> void:
	_open_dialog("Выход", "Вы уверены, что хотите выйти из игры?", [
		{"id": &"yes", "run": func() -> void: _leave("До встречи, сталкер.", GameHooks.on_exit)},
		{"id": &"no"},
	])


func _open_dialog(title: String, msg: String, buttons: Array) -> void:
	for e in _entries:
		e.clear_state()
	_dialog.open(title, msg, buttons)


func _on_dialog_closed() -> void:
	pass


# ---------------------------------------------------------------- клавиатура

func _on_key(event: InputEventKey) -> void:
	if _overlay != null:
		return
	if _dialog.is_open():
		if event.echo:
			return
		if event.keycode == KEY_ESCAPE:
			_dialog.close()
		elif event.keycode == KEY_ENTER or event.keycode == KEY_KP_ENTER:
			_dialog.confirm_first()
		get_viewport().set_input_as_handled()
		return
	var active: Array[int] = []
	for i in _items.size():
		if not _items[i].get("disabled", false):
			active.append(i)
	match event.keycode:
		KEY_DOWN, KEY_UP:
			var d := 1 if event.keycode == KEY_DOWN else -1
			var at := active.find(_sel)
			if at < 0:
				_select(active[0 if d > 0 else active.size() - 1])
			else:
				_select(active[(at + d + active.size()) % active.size()])
			get_viewport().set_input_as_handled()
		KEY_ENTER, KEY_KP_ENTER:
			if not event.echo and _sel >= 0:
				Sfx.press()
				(_items[_sel]["run"] as Callable).call()
		KEY_ESCAPE:
			if not event.echo:
				_ask_exit()


# ---------------------------------------------------------------- затемнение и переходы

func _intro() -> void:
	await get_tree().process_frame
	# fade .out (1.6 с), затем .ready: логотип, пункты, версия, кнопка звука
	_fade.reveal()
	if _logo.visible:
		_logo.modulate.a = 0.0
		var t := create_tween().set_parallel(true)
		t.tween_property(_logo, "modulate:a", 1.0, 1.6).set_delay(0.6)
	for i in _entries.size():
		_entries[i].play_intro(0.9 + i * 0.1)
	_footer.modulate.a = 0.0
	create_tween().tween_property(_footer, "modulate:a", 1.0, 1.0).set_delay(1.6)
	_sound.play_intro(1.8)


func _leave(text: String, cb: Callable) -> void:
	_fade.leave(text, cb)
