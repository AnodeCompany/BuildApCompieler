extends CanvasLayer
## Счётчик FPS слева вверху, поверх всех сцен. Включается в настройках.

var _label := Label.new()


func _ready() -> void:
	layer = 100
	process_mode = Node.PROCESS_MODE_ALWAYS
	_label.position = Vector2(14, 8)
	_label.mouse_filter = Control.MOUSE_FILTER_IGNORE
	_label.add_theme_font_override("font", preload("res://assets/fonts/Stalker-Menu.ttf"))
	_label.add_theme_font_size_override("font_size", 22)
	_label.add_theme_color_override("font_color", Color("e0dcc4"))
	_label.add_theme_color_override("font_shadow_color", Color.BLACK)
	_label.add_theme_constant_override("shadow_offset_y", 1)
	add_child(_label)
	GameSettings.changed.connect(_sync)
	_sync()


func _sync() -> void:
	visible = GameSettings.get_value("show_fps")
	set_process(visible)


func _process(_delta: float) -> void:
	_label.text = "FPS: %d" % Engine.get_frames_per_second()
