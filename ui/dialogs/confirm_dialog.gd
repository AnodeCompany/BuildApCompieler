class_name ConfirmDialog
extends Control
## Модальное окно (#modal / #panel из оригинала): панель 440×210, заголовок,
## сообщение и до двух кнопок из ui_buttons. Кнопки: {id: &"yes", run: Callable}.

signal closed

const FONT_MEDIUM: Font = preload("res://assets/fonts/FiraSans-Medium.ttf")
const COL_TITLE := Color("e0dcc4")
const COL_TEXT := Color("b9b8a8")
const BUTTON_X := [60.0, 230.0]
const BUTTON_Y := 156.0

@onready var _panel: Control = %Panel
@onready var _title: Label = %Title
@onready var _message: Label = %Message

var _buttons: Array[SpriteButton] = []
var _actions: Array[Callable] = []


func _ready() -> void:
	visible = false
	_title.add_theme_font_override("font", FONT_MEDIUM)
	_title.add_theme_font_size_override("font_size", 16)
	_title.add_theme_color_override("font_color", COL_TITLE)
	_message.add_theme_font_override("font", FONT_MEDIUM)
	_message.add_theme_font_size_override("font_size", 14)
	_message.add_theme_color_override("font_color", COL_TEXT)
	# line-height: 24px
	_message.add_theme_constant_override("line_spacing", int(24.0 - FONT_MEDIUM.get_height(14)))


func is_open() -> bool:
	return visible


func open(title: String, message: String, buttons: Array) -> void:
	_title.text = title
	_message.text = message
	for b in _buttons:
		b.queue_free()
	_buttons.clear()
	_actions.clear()
	for i in buttons.size():
		var spec: Dictionary = buttons[i]
		var btn := SpriteButton.new()
		btn.button_id = spec.get("id", &"ok")
		btn.position = Vector2(BUTTON_X[i], BUTTON_Y)
		var run: Callable = spec.get("run", Callable())
		_actions.append(run)
		btn.activated.connect(_on_button.bind(run))
		_panel.add_child(btn)
		_buttons.append(btn)
	visible = true
	modulate.a = 0.0
	create_tween().tween_property(self, "modulate:a", 1.0, 0.15)   # fadein .15s


func close() -> void:
	visible = false
	closed.emit()


## Enter: выполнить первую кнопку.
func confirm_first() -> void:
	var run: Callable = _actions[0] if not _actions.is_empty() else Callable()
	close()
	if run.is_valid():
		run.call()


func _on_button(run: Callable) -> void:
	close()
	if run.is_valid():
		run.call()
