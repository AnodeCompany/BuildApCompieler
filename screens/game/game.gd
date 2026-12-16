extends Control
## Заглушка игровой сцены: показывает выбранные при старте параметры.
## Замени эту сцену своей: параметры лежат в GameHooks.new_game_params.


func _ready() -> void:
	theme = UiKit.theme()
	var bg := ColorRect.new()
	bg.color = Color("0b0c09")
	bg.set_anchors_and_offsets_preset(Control.PRESET_FULL_RECT)
	add_child(bg)
	var p := GameHooks.new_game_params
	var box := VBoxContainer.new()
	box.set_anchors_and_offsets_preset(Control.PRESET_CENTER)
	box.custom_minimum_size = Vector2(620, 0)
	box.position -= Vector2(310, 220)
	box.add_theme_constant_override("separation", 12)
	add_child(box)
	modulate.a = 0.0
	create_tween().tween_property(self, "modulate:a", 1.0, 0.8)
	box.add_child(UiKit.label("Игра запущена (заглушка)", 30, UiKit.COL_AMBER, UiKit.FONT_TITLE))
	var info := RichTextLabel.new()
	info.fit_content = true
	info.bbcode_enabled = true
	info.custom_minimum_size = Vector2(620, 0)
	info.append_text(_summary(p))
	box.add_child(info)
	var back := UiKit.button("В главное меню", 200, 38)
	back.pressed.connect(func() -> void: get_tree().change_scene_to_file("res://screens/main_menu/main_menu.tscn"))
	box.add_child(back)


func _summary(p: Dictionary) -> String:
	if p.is_empty():
		return "Параметры новой игры не переданы."
	var s := "Имя: %s\nГруппировка: %s\nЛокация: %s\nСложность: %s, экономика: %s\nДеньги: %d RU, очков осталось: %d\n\nБроня:\n" % [
		p.name, p.faction, p.location, p.game_difficulty, p.economy, p.money, p.points_left]
	if p.loadout.is_empty():
		s += "  — ничего —\n"
	for id in p.loadout:
		s += "  • %s\n" % GameData.item(id).name
	var on: Array[String] = []
	for k in p.modes:
		if p.modes[k] is bool and p.modes[k]:
			on.append(k)
	s += "\nВключённые режимы: %s" % (", ".join(on) if not on.is_empty() else "—")
	return s
