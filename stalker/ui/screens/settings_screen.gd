class_name SettingsScreen
extends Control
## Экран «Настройки»: категории → разделы → параметры (ползунки, списки, флажки).
## Изменения копятся в _pending и применяются кнопкой «Применить» (GameSettings.set_values).

signal back_requested

const CATEGORIES := [
	{"name": "Звук", "pages": [
		{"name": "Громкость", "title": "Громкость — Настройки", "rows": [
			{"id": "vol_master", "type": "slider", "label": "Общая громкость", "min": 0.0, "max": 1.0, "step": 0.05, "fmt": "pct"},
			{"id": "vol_music", "type": "slider", "label": "Музыка", "min": 0.0, "max": 1.0, "step": 0.05, "fmt": "pct"},
			{"id": "vol_sfx", "type": "slider", "label": "Эффекты интерфейса", "min": 0.0, "max": 1.0, "step": 0.05, "fmt": "pct"},
		]},
	]},
	{"name": "Графика", "pages": [
		{"name": "Быстро", "title": "Быстро — Графика", "rows": [
			{"id": "preset", "type": "option", "label": "Общий пресет", "options": ["Своё", "Минимум", "Низкое", "Среднее", "Высокое", "Ультра"]},
			{"id": "render_scale", "type": "slider", "label": "Масштаб рендера", "min": 0.5, "max": 1.5, "step": 0.05, "fmt": "pct"},
			{"id": "show_fps", "type": "check", "label": "Показывать FPS"},
		]},
		{"name": "Экран", "title": "Экран — Графика", "rows": [
			{"id": "window_mode", "type": "option", "label": "Режим окна", "options": ["Оконный", "Полный экран"]},
			{"id": "vsync", "type": "check", "label": "Вертикальная синхронизация"},
			{"id": "fps_cap", "type": "option", "label": "Ограничение FPS", "options": ["Без ограничения", "30", "60", "120", "144", "240"]},
			{"id": "scale_mode", "type": "option", "label": "Апскейлинг", "options": ["Билинейный", "FSR 1.0", "FSR 2.2"], "rd": true},
			{"id": "sharpness", "type": "slider", "label": "Резкость FSR", "min": 0.0, "max": 1.0, "step": 0.05, "fmt": "pct", "rd": true},
			{"id": "fov", "type": "slider", "label": "Угол обзора", "min": 60.0, "max": 100.0, "step": 1.0, "fmt": "int"},
		]},
		{"name": "Сглаживание", "title": "Сглаживание — Графика", "rows": [
			{"id": "msaa3d", "type": "option", "label": "MSAA (3D)", "options": ["Откл.", "2x", "4x", "8x"]},
			{"id": "fxaa", "type": "check", "label": "FXAA", "rd": true},
			{"id": "taa", "type": "check", "label": "TAA", "rd": true},
			{"id": "msaa", "type": "option", "label": "MSAA интерфейса", "options": ["Откл.", "2x", "4x", "8x"]},
		]},
		{"name": "Тени", "title": "Тени — Графика", "rows": [
			{"id": "shadows", "type": "option", "label": "Качество теней", "options": ["Откл.", "Низкое", "Среднее", "Высокое", "Ультра"]},
			{"id": "shadow_dist", "type": "slider", "label": "Дальность теней", "min": 10.0, "max": 120.0, "step": 5.0, "fmt": "m"},
			{"id": "local_shadows", "type": "check", "label": "Тени костра и фонаря"},
		]},
		{"name": "Эффекты", "title": "Эффекты — Графика", "rows": [
			{"id": "ssao", "type": "option", "label": "Затенение SSAO", "options": ["Откл.", "Низкое", "Высокое"], "rd": true},
			{"id": "ssil", "type": "check", "label": "Непрямой свет SSIL", "rd": true},
			{"id": "ssr", "type": "check", "label": "Отражения SSR", "rd": true},
			{"id": "vol_fog", "type": "option", "label": "Объёмный туман", "options": ["Откл.", "Низкий", "Средний", "Высокий"], "rd": true},
			{"id": "fog", "type": "check", "label": "Обычный туман"},
			{"id": "glow", "type": "check", "label": "Свечение"},
		]},
		{"name": "Мир", "title": "Мир — Графика", "rows": [
			{"id": "grass", "type": "slider", "label": "Густота травы", "min": 0.0, "max": 1.0, "step": 0.05, "fmt": "pct"},
			{"id": "foliage", "type": "slider", "label": "Густота листвы", "min": 0.2, "max": 1.0, "step": 0.05, "fmt": "pct"},
			{"id": "view_dist", "type": "slider", "label": "Дальность прорисовки", "min": 80.0, "max": 600.0, "step": 20.0, "fmt": "m"},
		]},
		{"name": "Цвет", "title": "Цвет — Графика", "rows": [
			{"id": "brightness", "type": "slider", "label": "Яркость", "min": 0.6, "max": 1.6, "step": 0.05, "fmt": "pct"},
			{"id": "contrast", "type": "slider", "label": "Контраст", "min": 0.8, "max": 1.4, "step": 0.02, "fmt": "pct"},
			{"id": "saturation", "type": "slider", "label": "Насыщенность", "min": 0.0, "max": 1.5, "step": 0.05, "fmt": "pct"},
		]},
	]},
	{"name": "Геймплей", "pages": [
		{"name": "Мир", "title": "Мир — Геймплей", "rows": [
			{"id": "weather", "type": "option", "label": "Погода", "options": ["Авто", "Ясно", "Пасмурно", "Дождь", "Ливень", "Туман", "Снег", "Метель"]},
			{"id": "season", "type": "option", "label": "Время года", "options": ["Лето", "Осень", "Зима", "Весна"]},
			{"id": "daytime", "type": "option", "label": "Освещение", "options": ["Смена дня и ночи", "Утро", "День", "Вечер", "Ночь"]},
			{"id": "day_speed", "type": "slider", "label": "Скорость времени", "min": 0.0, "max": 10.0, "step": 0.5, "fmt": "x"},
			{"id": "push_force", "type": "slider", "label": "Сила толчка", "min": 0.5, "max": 2.0, "step": 0.1, "fmt": "x"},
		]},
	]},
	{"name": "Интерфейс", "pages": [
		{"name": "Меню", "title": "Меню — Настройки", "rows": [
			{"id": "parallax", "type": "check", "label": "Параллакс фона"},
			{"id": "cursor_scale", "type": "slider", "label": "Размер курсора", "min": 0.5, "max": 2.0, "step": 0.1, "fmt": "x"},
		]},
		{"name": "Язык", "title": "Язык — Настройки", "rows": [
			{"id": "lang", "type": "option", "label": "Язык интерфейса", "options": ["Русский", "English"]},
		]},
	]},
	{"name": "Управление", "pages": [
		{"name": "Устройство", "title": "Устройство — Настройки", "rows": [
			{"id": "control_mode", "type": "option", "label": "Тип управления", "options": ["Авто", "ПК (клавиатура и мышь)", "Телефон (сенсор)"]},
		]},
		{"name": "Сенсор", "title": "Сенсор — Настройки", "rows": [
			{"id": "touch_sens", "type": "slider", "label": "Чувствительность обзора", "min": 0.3, "max": 2.5, "step": 0.1, "fmt": "x"},
			{"id": "touch_scale", "type": "slider", "label": "Размер кнопок", "min": 0.7, "max": 1.4, "step": 0.05, "fmt": "pct"},
		]},
		{"name": "Мышь", "title": "Мышь — Настройки", "rows": [
			{"id": "mouse_sens", "type": "slider", "label": "Чувствительность", "min": 0.1, "max": 3.0, "step": 0.1, "fmt": "x"},
			{"id": "invert_y", "type": "check", "label": "Инвертировать ось Y"},
		]},
		{"name": "Клавиши", "title": "Клавиши — Настройки", "rows": [
			{"type": "info", "label": "Выбор пункта меню", "value": "↑ / ↓"},
			{"type": "info", "label": "Подтвердить", "value": "Enter"},
			{"type": "info", "label": "Назад / закрыть", "value": "Esc"},
			{"type": "info", "label": "Подсветка и выбор", "value": "Мышь"},
		]},
	]},
]

var _stage: Control
var _pending: Dictionary = {}
var _cat := 0
var _page := 0
var _cat_box: VBoxContainer
var _page_box: VBoxContainer
var _title: Label
var _rows_box: VBoxContainer
var _status: Label
var _cat_group := ButtonGroup.new()
var _page_group := ButtonGroup.new()
var _toast_tween: Tween


func _ready() -> void:
	theme = UiKit.theme()
	_pending = GameSettings.values.duplicate()
	set_anchors_and_offsets_preset(Control.PRESET_FULL_RECT)
	mouse_filter = Control.MOUSE_FILTER_STOP
	var dim := ColorRect.new()
	dim.color = Color(0, 0, 0, 0.74)
	dim.set_anchors_and_offsets_preset(Control.PRESET_FULL_RECT)
	dim.mouse_filter = Control.MOUSE_FILTER_IGNORE
	add_child(dim)
	_stage = Control.new()
	_stage.size = Vector2(1280, 720)
	_stage.mouse_filter = Control.MOUSE_FILTER_IGNORE
	add_child(_stage)
	resized.connect(_center)
	_build()
	_select_category(0)
	_center.call_deferred()


func _center() -> void:
	_stage.position = ((size - _stage.size) * 0.5).round()


func _input(event: InputEvent) -> void:
	if event is InputEventKey and event.pressed and not event.echo and event.keycode == KEY_ESCAPE:
		get_viewport().set_input_as_handled()
		back_requested.emit()


func _build() -> void:
	var main := UiKit.panel(Vector2(60, 40), Vector2(1160, 640))
	_stage.add_child(main)

	var l1 := UiKit.label("Раздел", 20, UiKit.COL_TITLE, UiKit.FONT_TITLE)
	l1.position = Vector2(22, 14)
	main.add_child(l1)
	var l2 := UiKit.label("Подраздел", 20, UiKit.COL_TITLE, UiKit.FONT_TITLE)
	l2.position = Vector2(282, 14)
	main.add_child(l2)

	_cat_box = _list_column(main, Vector2(20, 50), Vector2(250, 470))
	_page_box = _list_column(main, Vector2(280, 50), Vector2(250, 470))
	for i in CATEGORIES.size():
		var b := _list_button(CATEGORIES[i].name, _cat_group)
		b.pressed.connect(_select_category.bind(i))
		_cat_box.add_child(b)

	# правая часть: заголовок и параметры
	var right := Panel.new()
	right.position = Vector2(550, 20)
	right.size = Vector2(590, 560)
	right.add_theme_stylebox_override("panel", UiKit.skin("inset", 6.0, 0.0))
	main.add_child(right)
	_title = UiKit.label("", 22, UiKit.COL_TITLE, UiKit.FONT_TITLE)
	_title.position = Vector2(0, 14)
	_title.size = Vector2(590, 30)
	_title.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	right.add_child(_title)
	var line := ColorRect.new()
	line.color = Color(1, 1, 1, 0.12)
	line.position = Vector2(14, 54)
	line.size = Vector2(562, 1)
	right.add_child(line)
	var sc := ScrollContainer.new()
	sc.position = Vector2(16, 66)
	sc.size = Vector2(558, 480)
	sc.horizontal_scroll_mode = ScrollContainer.SCROLL_MODE_DISABLED
	right.add_child(sc)
	_rows_box = VBoxContainer.new()
	_rows_box.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	_rows_box.custom_minimum_size = Vector2(540, 0)
	_rows_box.add_theme_constant_override("separation", 6)
	sc.add_child(_rows_box)

	_status = UiKit.label("", 14, UiKit.COL_AMBER, UiKit.FONT_MED)
	_status.position = Vector2(22, 528)
	_status.size = Vector2(510, 20)
	main.add_child(_status)

	# нижние кнопки
	var apply := SpriteButton.new()
	apply.button_id = &"apply"
	apply.position = Vector2(22, 584)
	apply.activated.connect(_apply)
	main.add_child(apply)
	var reset := UiKit.button("Сбросить")
	reset.position = Vector2(184, 584)
	reset.pressed.connect(_reset)
	main.add_child(reset)
	var defaults := UiKit.button("По умолч.")
	defaults.position = Vector2(346, 584)
	defaults.pressed.connect(_defaults)
	main.add_child(defaults)
	var cancel := SpriteButton.new()
	cancel.button_id = &"cancel"
	cancel.position = Vector2(508, 584)
	cancel.activated.connect(func() -> void: back_requested.emit())
	main.add_child(cancel)


func _list_column(parent: Control, pos: Vector2, sz: Vector2) -> VBoxContainer:
	var bg := Panel.new()
	bg.position = pos
	bg.size = sz
	bg.add_theme_stylebox_override("panel", UiKit.skin("inset", 6.0, 0.0))
	parent.add_child(bg)
	var v := VBoxContainer.new()
	v.position = Vector2(8, 8)
	v.size = Vector2(sz.x - 16, sz.y - 16)
	v.add_theme_constant_override("separation", 6)
	bg.add_child(v)
	return v


func _list_button(text: String, group: ButtonGroup) -> Button:
	var b := Button.new()
	b.text = text
	b.toggle_mode = true
	b.button_group = group
	b.theme_type_variation = &"ListButton"
	b.alignment = HORIZONTAL_ALIGNMENT_LEFT
	b.custom_minimum_size = Vector2(0, 36)
	UiKit.hook(b)
	return b


func _select_category(i: int) -> void:
	_cat = i
	(_cat_box.get_child(i) as Button).set_pressed_no_signal(true)
	for c in _page_box.get_children():
		_page_box.remove_child(c)
		c.queue_free()
	var pages: Array = CATEGORIES[i].pages
	for k in pages.size():
		var b := _list_button(pages[k].name, _page_group)
		b.pressed.connect(_select_page.bind(k))
		_page_box.add_child(b)
	_select_page(0)


func _select_page(k: int) -> void:
	_page = k
	(_page_box.get_child(k) as Button).set_pressed_no_signal(true)
	_show_page()


func _show_page() -> void:
	for c in _rows_box.get_children():
		_rows_box.remove_child(c)
		c.queue_free()
	var page: Dictionary = CATEGORIES[_cat].pages[_page]
	_title.text = "%s — %s" % [tr(page.name), tr(CATEGORIES[_cat].name)]
	for spec in page.rows:
		if spec.get("rd", false) and GameSettings.is_compat():
			continue
		_rows_box.add_child(_make_row(spec))
	_refresh_status()


func _make_row(spec: Dictionary) -> Control:
	var row := HBoxContainer.new()
	row.custom_minimum_size = Vector2(0, 46)
	row.add_theme_constant_override("separation", 14)
	var lab := UiKit.label(spec.label, 15, UiKit.COL_TEXT, UiKit.FONT_MED)
	lab.custom_minimum_size = Vector2(250, 0)
	lab.vertical_alignment = VERTICAL_ALIGNMENT_CENTER
	row.add_child(lab)
	var id: String = spec.get("id", "")
	match spec.type:
		"slider":
			var s := HSlider.new()
			s.min_value = spec.min
			s.max_value = spec.max
			s.step = spec.step
			s.value = float(_pending[id])
			s.custom_minimum_size = Vector2(190, 0)
			s.size_flags_vertical = Control.SIZE_SHRINK_CENTER
			var val := UiKit.label(_fmt(spec, s.value), 15, UiKit.COL_TITLE, UiKit.FONT_MED)
			val.custom_minimum_size = Vector2(56, 0)
			val.vertical_alignment = VERTICAL_ALIGNMENT_CENTER
			s.value_changed.connect(func(v: float) -> void:
				_pending[id] = v
				_mark_custom(id)
				val.text = _fmt(spec, v)
				_refresh_status())
			s.drag_started.connect(func() -> void: Sfx.press())
			row.add_child(s)
			row.add_child(val)
		"option":
			var o := OptionButton.new()
			for n in spec.options:
				o.add_item(n)
			for d in spec.get("disabled", []):
				o.set_item_disabled(d, true)
			o.select(clampi(int(_pending[id]), 0, spec.options.size() - 1))
			o.custom_minimum_size = Vector2(190, 32)
			o.size_flags_vertical = Control.SIZE_SHRINK_CENTER
			o.item_selected.connect(func(idx: int) -> void:
				_pending[id] = idx
				if id == "preset" and idx > 0:
					_pending.merge(GameSettings.PRESETS[idx], true)
					_show_page.call_deferred()
				_mark_custom(id)
				_refresh_status())
			UiKit.hook(o)
			row.add_child(o)
		"check":
			var c := CheckBox.new()
			c.button_pressed = bool(_pending[id])
			c.size_flags_vertical = Control.SIZE_SHRINK_CENTER
			c.toggled.connect(func(on: bool) -> void:
				_pending[id] = on
				_mark_custom(id)
				_refresh_status())
			UiKit.hook(c)
			row.add_child(c)
		_:
			var v := UiKit.label(spec.get("value", ""), 15, UiKit.COL_AMBER, UiKit.FONT_MED)
			v.vertical_alignment = VERTICAL_ALIGNMENT_CENTER
			row.add_child(v)
	return row


## Ручное изменение параметра пресета переключает пресет на «Своё».
func _mark_custom(id: String) -> void:
	if GameSettings.PRESETS[1].has(id):
		_pending.preset = 0


func _fmt(spec: Dictionary, v: float) -> String:
	if spec.fmt == "pct":
		return "%d%%" % roundi(v * 100.0)
	if spec.fmt == "m":
		return tr("%d м") % roundi(v)
	if spec.fmt == "int":
		return "%d°" % roundi(v)
	return "%.1fx" % v


func _is_dirty() -> bool:
	for k in GameSettings.DEFAULTS:
		if _pending[k] != GameSettings.values[k]:
			return true
	return false


func _refresh_status() -> void:
	if _toast_tween != null and _toast_tween.is_valid():
		return
	_status.text = "Есть несохранённые изменения" if _is_dirty() else ""
	_status.add_theme_color_override("font_color", UiKit.COL_AMBER)


func _flash(text: String) -> void:
	_status.text = text
	_status.add_theme_color_override("font_color", UiKit.COL_GREEN)
	if _toast_tween != null and _toast_tween.is_valid():
		_toast_tween.kill()
	_toast_tween = create_tween()
	_toast_tween.tween_interval(1.5)
	_toast_tween.tween_callback(_refresh_status)


func _apply() -> void:
	GameSettings.set_values(_pending)
	_show_page.call_deferred()
	_flash("Настройки применены")


func _reset() -> void:
	_pending = GameSettings.values.duplicate()
	_show_page()


func _defaults() -> void:
	_pending = GameSettings.defaults()
	_show_page()
