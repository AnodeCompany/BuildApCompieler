class_name NewGameScreen
extends Control
## Экран «Новая игра»: персонаж и группировка, выбор брони за очки, режимы игры.
## Клик по броне — надеть, повторный клик — снять.

signal back_requested
signal start_requested(params: Dictionary)

var _stage: Control
var _loadout: Dictionary = {}   # id -> количество
var _faction := 0
var _modes := {
	"story": false, "faction_war": false, "afterlife": false, "one_life": false, "campfire": false,
	"survival": false, "agony": false, "open_zone": false,
	"difficulty": 0, "economy": 0, "location": 0, "lives": 0, "extra_days": 0, "timer": 0,
}

var _name_edit: LineEdit
var _faction_lbl: Label
var _money_lbl: Label
var _emblem: TextureRect
var _rel_text: RichTextLabel
var _desc_text: RichTextLabel
var _faction_btns: Array[Button] = []
var _armor_btns: Dictionary = {}
var _info_lbl: Label
var _points_lbl: Label
var _toast_lbl: Label
var _toast_tween: Tween
var _checks: Dictionary = {}
var _opts: Dictionary = {}


func _ready() -> void:
	theme = UiKit.theme()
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
	_build_character()
	_build_armor()
	_build_modes()
	_build_buttons()
	_apply_faction()
	_sync_modes()
	_refresh()
	_center.call_deferred()


func _center() -> void:
	_stage.position = ((size - _stage.size) * 0.5).round()


func _input(event: InputEvent) -> void:
	if event is InputEventKey and event.pressed and not event.echo and event.keycode == KEY_ESCAPE:
		get_viewport().set_input_as_handled()
		back_requested.emit()


# ------------------------------------------------------------------ построение

func _build_character() -> void:
	var p := UiKit.panel(Vector2(24, 24), Vector2(480, 340), "Персонаж")
	_stage.add_child(p)

	var hdr := Panel.new()
	hdr.position = Vector2(14, 48)
	hdr.size = Vector2(452, 72)
	hdr.add_theme_stylebox_override("panel", UiKit.skin("inset", 6.0, 0.0))
	p.add_child(hdr)

	_name_edit = LineEdit.new()
	_name_edit.text = "Stalker"
	_name_edit.placeholder_text = "Имя"
	_name_edit.max_length = 20
	_name_edit.position = Vector2(92, 54)
	_name_edit.size = Vector2(362, 28)
	_name_edit.add_theme_stylebox_override("normal", StyleBoxEmpty.new())
	_name_edit.add_theme_stylebox_override("focus", UiKit.box(Color(1, 1, 1, 0.06), Color.TRANSPARENT, 0, 4.0))
	_name_edit.add_theme_font_size_override("font_size", 19)
	p.add_child(_name_edit)

	_faction_lbl = UiKit.label("", 13, UiKit.COL_DIM)
	_faction_lbl.position = Vector2(96, 90)
	p.add_child(_faction_lbl)
	_money_lbl = UiKit.label("", 14, UiKit.COL_AMBER, UiKit.FONT_MED)
	_money_lbl.position = Vector2(300, 90)
	_money_lbl.size = Vector2(154, 18)
	_money_lbl.horizontal_alignment = HORIZONTAL_ALIGNMENT_RIGHT
	p.add_child(_money_lbl)

	_emblem = TextureRect.new()
	_emblem.expand_mode = TextureRect.EXPAND_IGNORE_SIZE
	_emblem.stretch_mode = TextureRect.STRETCH_KEEP_ASPECT_CENTERED
	_emblem.position = Vector2(22, 52)
	_emblem.size = Vector2(64, 64)
	_emblem.mouse_filter = Control.MOUSE_FILTER_IGNORE
	p.add_child(_emblem)

	# список группировок: значок и название
	var group := ButtonGroup.new()
	for i in GameData.FACTIONS.size():
		var b := _icon_button("factions/" + GameData.FACTIONS[i].icon, Vector2(160, 30))
		b.text = GameData.FACTIONS[i].name
		b.alignment = HORIZONTAL_ALIGNMENT_LEFT
		b.icon_alignment = HORIZONTAL_ALIGNMENT_LEFT
		b.add_theme_font_size_override("font_size", 13)
		for st in ["normal", "hover", "pressed", "hover_pressed"]:
			var art: String = "pressed" if st.ends_with("pressed") else st
			b.add_theme_stylebox_override(st, UiKit.skin("btn_" + art, 6.0, 3.0))
		b.button_group = group
		b.position = Vector2(14, 126 + i * 30)
		b.pressed.connect(func() -> void:
			_faction = i
			_apply_faction())
		p.add_child(b)
		_faction_btns.append(b)

	_desc_text = RichTextLabel.new()
	_desc_text.bbcode_enabled = true
	_desc_text.mouse_filter = Control.MOUSE_FILTER_PASS
	_desc_text.position = Vector2(186, 126)
	_desc_text.size = Vector2(280, 108)
	_desc_text.add_theme_font_size_override("normal_font_size", 13)
	p.add_child(_desc_text)

	_rel_text = RichTextLabel.new()
	_rel_text.bbcode_enabled = true
	_rel_text.scroll_active = false
	_rel_text.mouse_filter = Control.MOUSE_FILTER_IGNORE
	_rel_text.position = Vector2(186, 240)
	_rel_text.size = Vector2(280, 96)
	_rel_text.add_theme_font_override("normal_font", UiKit.FONT_MED)
	_rel_text.add_theme_font_size_override("normal_font_size", 12)
	p.add_child(_rel_text)

	var loc := OptionButton.new()
	for n in GameData.LOCATIONS:
		loc.add_item(n)
	loc.position = Vector2(250, 8)
	loc.size = Vector2(210, 28)
	loc.clip_text = true
	loc.tooltip_text = "Стартовая локация"
	loc.item_selected.connect(func(i: int) -> void: _modes["location"] = i)
	UiKit.hook(loc)
	p.add_child(loc)
	_opts["location"] = loc


func _icon_button(path: String, sz: Vector2) -> Button:
	var b := Button.new()
	b.toggle_mode = true
	b.theme_type_variation = &"ListButton"
	b.icon = load("res://assets/%s.png" % path)
	b.expand_icon = true
	b.icon_alignment = HORIZONTAL_ALIGNMENT_CENTER
	b.size = sz
	UiKit.hook(b)
	return b


func _build_armor() -> void:
	var p := UiKit.panel(Vector2(516, 24), Vector2(740, 340), "Броня")
	_stage.add_child(p)
	for i in GameData.ITEMS.size():
		var it: Dictionary = GameData.ITEMS[i]
		var id: String = it.id
		var b := _icon_button("armor/" + id, Vector2(112, 182))
		b.position = Vector2(14 + i * 120, 52)
		for st in ["normal", "hover", "pressed", "hover_pressed", "disabled"]:
			var art: String = "pressed" if st.ends_with("pressed") else st
			b.add_theme_stylebox_override(st, UiKit.skin("btn_" + art, 6.0, 2.0))
		b.vertical_icon_alignment = VERTICAL_ALIGNMENT_TOP
		b.text = tr("%s\n%d оч.") % [tr(it.short), it.cost]
		b.add_theme_font_size_override("font_size", 13)
		b.pressed.connect(_toggle_armor.bind(id))
		p.add_child(b)
		_armor_btns[id] = b
	_info_lbl = UiKit.label("", 15)
	_info_lbl.position = Vector2(18, 248)
	_info_lbl.size = Vector2(704, 44)
	_info_lbl.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART
	p.add_child(_info_lbl)
	_points_lbl = UiKit.label("", 15, UiKit.COL_TEXT, UiKit.FONT_MED)
	_points_lbl.position = Vector2(18, 304)
	p.add_child(_points_lbl)


func _build_modes() -> void:
	var p := UiKit.panel(Vector2(24, 376), Vector2(1232, 264), "Режимы")
	_stage.add_child(p)
	var root := VBoxContainer.new()
	root.position = Vector2(26, 52)
	root.size = Vector2(1180, 200)
	root.add_theme_constant_override("separation", 14)
	p.add_child(root)

	var top := HBoxContainer.new()
	top.add_theme_constant_override("separation", 40)
	top.add_child(_opt_row("difficulty", "Сложность игры", GameData.GAME_DIFFS,
		"Определяет число очков на снаряжение: от 1000 (лёгкая) до 400 (мастер)."))
	top.add_child(_opt_row("economy", "Сложность экономики", GameData.ECONOMY,
		"Определяет стартовые деньги: от 15000 RU (турист) до 0 (мастер)."))
	root.add_child(top)

	var cols := HBoxContainer.new()
	cols.add_theme_constant_override("separation", 30)
	root.add_child(cols)
	var c1 := _column(cols)
	var c2 := _column(cols)
	var c3 := _column(cols)
	c1.add_child(_check("story", "Сюжетный режим", "Игра идёт по сюжетной линии.\n\n• Несовместим с режимом «Открытая Зона»."))
	c1.add_child(_check("afterlife", "«Жизнь после жизни»", "Смерть — это ещё не конец.\n\nПосле смерти вы получите новое тело: ваша душа переместится в случайного сталкера, который действительно существует в Зоне."))
	c1.add_child(_check("survival", "Режим выживания (Beta)", "Голод, жажда и усталость становятся серьёзной угрозой."))
	c1.add_child(_check("open_zone", "Открытая Зона", "В данном режиме для посещения открыты все локации.\n\n• Несовместимо с сюжетным режимом."))
	c2.add_child(_check("faction_war", "«Война группировок»", "Группировки воюют за территории друг с другом."))
	c2.add_child(_check("one_life", "«Одна жизнь»", "Смерть персонажа означает конец игры.\n\n• Отключает «Количество жизней» и «Дней для доп. жизни»."))
	c2.add_child(_opt_row("lives", "Количество жизней", GameData.LIVES, "Сколько раз персонаж может умереть."))
	c2.add_child(_opt_row("extra_days", "Дней для доп. жизни", GameData.EXTRA_DAYS, "Через сколько игровых дней выдаётся дополнительная жизнь."))
	c3.add_child(_check("campfire", "Сохранения у костров", "Сохраняться можно только у костров."))
	c3.add_child(_check("agony", "«Агония»", "Перед смертью персонаж некоторое время может отстреливаться."))
	c3.add_child(_opt_row("timer", "«Таймер»", GameData.TIMERS, "Ограничение времени прохождения."))


func _column(parent: Control) -> VBoxContainer:
	var v := VBoxContainer.new()
	v.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	v.add_theme_constant_override("separation", 10)
	parent.add_child(v)
	return v


func _check(id: String, text: String, tip: String) -> CheckBox:
	var c := CheckBox.new()
	c.text = text
	c.tooltip_text = tip
	c.button_pressed = _modes[id]
	c.toggled.connect(func(on: bool) -> void:
		_modes[id] = on
		_sync_modes())
	UiKit.hook(c)
	_checks[id] = c
	return c


func _opt_row(id: String, text: String, options: Array, tip: String) -> HBoxContainer:
	var row := HBoxContainer.new()
	row.add_theme_constant_override("separation", 10)
	var o := OptionButton.new()
	for n in options:
		o.add_item(n)
	o.custom_minimum_size = Vector2(120, 28)
	o.tooltip_text = tip
	o.item_selected.connect(func(i: int) -> void:
		_modes[id] = i
		if id == "difficulty" or id == "economy":
			_trim_budget()
			_refresh())
	UiKit.hook(o)
	_opts[id] = o
	var l := UiKit.label(text, 15, UiKit.COL_TEXT, UiKit.FONT_MED)
	l.tooltip_text = tip
	l.mouse_filter = Control.MOUSE_FILTER_PASS
	row.add_child(o)
	row.add_child(l)
	return row


func _build_buttons() -> void:
	_toast_lbl = UiKit.label("", 15, UiKit.COL_AMBER, UiKit.FONT_MED)
	_toast_lbl.position = Vector2(0, 640)
	_toast_lbl.size = Vector2(1280, 20)
	_toast_lbl.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	_toast_lbl.modulate.a = 0.0
	_stage.add_child(_toast_lbl)

	var back := SpriteButton.new()
	back.button_id = &"back"
	back.position = Vector2(400, 664)
	back.activated.connect(func() -> void: back_requested.emit())
	_stage.add_child(back)

	var rnd := UiKit.button("Случайно")
	rnd.position = Vector2(565, 664)
	rnd.pressed.connect(_randomize)
	_stage.add_child(rnd)

	var go := UiKit.button("Начать", 150, 36, true)
	go.position = Vector2(730, 664)
	go.pressed.connect(_start)
	_stage.add_child(go)


# ------------------------------------------------------------------ логика

func _apply_faction() -> void:
	var f: Dictionary = GameData.FACTIONS[_faction]
	_faction_lbl.text = "«%s»" % tr(f.name)
	_emblem.texture = load("res://assets/factions/%s.png" % f.icon)
	for i in _faction_btns.size():
		_faction_btns[i].set_pressed_no_signal(i == _faction)
	var rel: String = f.rel
	var txt := "[table=2]"
	for i in GameData.ALL_FACTIONS.size():
		var ch := rel.substr(i, 1)
		if ch == ".":
			continue
		var c := "6fbf3f" if ch == "+" else ("e0c64a" if ch == "0" else "d9533f")
		txt += "[cell][color=#%s]• %s      [/color][/cell]" % [c, tr(GameData.ALL_FACTIONS[i])]
	_rel_text.text = ""
	_rel_text.append_text("[color=#e0dcc4]%s[/color]\n" % tr("Отношения") + txt + "[/table]")
	_desc_text.text = ""
	_desc_text.append_text(tr(f.desc))


func _sync_modes() -> void:
	(_checks["story"] as CheckBox).disabled = _modes.open_zone
	(_checks["open_zone"] as CheckBox).disabled = _modes.story
	var one: bool = _modes.one_life
	(_opts["lives"] as OptionButton).disabled = one
	(_opts["extra_days"] as OptionButton).disabled = one
	if one:
		_modes["lives"] = 0
		_modes["extra_days"] = 0
		(_opts["lives"] as OptionButton).select(0)
		(_opts["extra_days"] as OptionButton).select(0)


func _points_total() -> int:
	return GameData.POINTS[_modes.difficulty]


func _spent() -> int:
	var s := 0
	for id in _loadout:
		s += int(GameData.item(id).cost) * int(_loadout[id])
	return s


## Броня всегда одна: новая заменяет старую, повторный клик снимает.
func _toggle_armor(id: String) -> void:
	if _loadout.has(id):
		_loadout.clear()
	elif int(GameData.item(id).cost) <= _points_total():
		_loadout = {id: 1}
	else:
		_toast("Недостаточно очков")
	_refresh()


func _trim_budget() -> void:
	if _spent() > _points_total():
		_loadout.clear()
		_toast("Очков стало меньше — броня снята")


func _money() -> int:
	return GameData.MONEY[_modes.economy]


func _randomize() -> void:
	_faction = randi() % GameData.FACTIONS.size()
	_apply_faction()
	var loc := randi() % GameData.LOCATIONS.size()
	_modes["location"] = loc
	(_opts["location"] as OptionButton).select(loc)
	var fit: Array = GameData.ITEMS.filter(func(it: Dictionary) -> bool: return int(it.cost) <= _points_total())
	_loadout = {fit.pick_random().id: 1}
	_refresh()
	_toast("Выбрано случайно")


func _start() -> void:
	var nm := _name_edit.text.strip_edges()
	if nm == "":
		_toast("Введите имя персонажа")
		_name_edit.grab_focus()
		return
	var modes := _modes.duplicate(true)
	var params := {
		"name": nm,
		"faction": GameData.FACTIONS[_faction].name,
		"location": GameData.LOCATIONS[_modes.location],
		"game_difficulty": GameData.GAME_DIFFS[_modes.difficulty],
		"economy": GameData.ECONOMY[_modes.economy],
		"money": _money(),
		"points_left": _points_total() - _spent(),
		"loadout": _loadout.duplicate(),
		"modes": modes,
	}
	start_requested.emit(params)


func _toast(text: String) -> void:
	_toast_lbl.text = text
	if _toast_tween != null and _toast_tween.is_valid():
		_toast_tween.kill()
	_toast_lbl.modulate.a = 1.0
	_toast_tween = create_tween()
	_toast_tween.tween_interval(1.6)
	_toast_tween.tween_property(_toast_lbl, "modulate:a", 0.0, 0.5)


# ------------------------------------------------------------------ обновление

func _refresh() -> void:
	_money_lbl.text = "%d RU" % _money()
	var left := _points_total() - _spent()
	_points_lbl.add_theme_color_override("font_color", UiKit.COL_AMBER if left > 0 else UiKit.COL_DIM)
	_points_lbl.text = tr("Очков имеется: %d") % left
	_info_lbl.text = "Броня не выбрана."
	for id in _armor_btns:
		var b: Button = _armor_btns[id]
		var it := GameData.item(id)
		var worn := _loadout.has(id)
		b.set_pressed_no_signal(worn)
		b.disabled = not worn and int(it.cost) > _points_total()
		b.tooltip_text = it.desc
		if worn:
			_info_lbl.text = tr("%s. %s Вес: %.1f кг.") % [tr(it.name), tr(it.desc), it.weight]
