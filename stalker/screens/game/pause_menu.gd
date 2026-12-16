class_name PauseMenu
extends Control
## Меню паузы на текстурах UiKit: действия слева, быстрая графика и FPS справа.

signal resume_requested
signal menu_requested

var _stage: Control
var _settings: SettingsScreen


func _ready() -> void:
	process_mode = Node.PROCESS_MODE_ALWAYS
	theme = UiKit.theme()
	set_anchors_and_offsets_preset(Control.PRESET_FULL_RECT)
	var dim := ColorRect.new()
	dim.color = Color(0, 0, 0, 0.6)
	dim.set_anchors_and_offsets_preset(Control.PRESET_FULL_RECT)
	add_child(dim)
	_stage = Control.new()
	_stage.size = Vector2(380, 280)
	add_child(_stage)
	resized.connect(_center)

	var panel := UiKit.panel(Vector2.ZERO, Vector2(380, 280), "Пауза")
	_stage.add_child(panel)
	_button(panel, "Продолжить", 70, resume_requested.emit, true)
	_button(panel, "Настройки", 134, _open_settings)
	_button(panel, "Выйти в меню", 198, menu_requested.emit)
	_center.call_deferred()


func _button(parent: Control, text: String, y: float, action: Callable, accent := false) -> Button:
	var b := UiKit.button(text, parent.size.x - 48, 46, accent)
	b.position = Vector2(24, y)
	b.pressed.connect(action)
	parent.add_child(b)
	return b


func _center() -> void:
	_stage.position = ((size - _stage.size) * 0.5).round()
	if GameSettings.use_touch():
		_stage.pivot_offset = _stage.size * 0.5
		_stage.scale = Vector2.ONE * minf(size.x * 0.9 / _stage.size.x, size.y * 0.82 / _stage.size.y)


func open() -> void:
	show()
	_center()


func close() -> void:
	_close_settings()
	hide()


func _open_settings() -> void:
	_stage.hide()
	_settings = SettingsScreen.new()
	_settings.back_requested.connect(_close_settings)
	add_child(_settings)


func _close_settings() -> void:
	if _settings:
		_settings.queue_free()
		_settings = null
	_stage.show()


func _unhandled_input(e: InputEvent) -> void:
	if visible and e is InputEventKey and e.pressed and not e.echo and e.physical_keycode == KEY_ESCAPE:
		get_viewport().set_input_as_handled()
		resume_requested.emit()
