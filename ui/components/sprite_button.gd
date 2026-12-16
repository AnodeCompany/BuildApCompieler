class_name SpriteButton
extends Control
## Кнопка из спрайт-листа ui_buttons@2x.png (ячейка 150×36, шаг 156×42 @1x).
## Строка = кнопка, столбец = состояние: normal / hover / pressed / disabled.

signal activated

const SHEET: Texture2D = preload("res://assets/ui/ui_buttons@2x.png")
const ROWS := {
	&"back": 0, &"apply": 1, &"ok": 2, &"exit": 3, &"yes": 4,
	&"no": 5, &"cancel": 6, &"drop": 7, &"use": 8, &"close": 9,
}
const CELL := Vector2(150, 36)     # @1x
const STEP := Vector2(156, 42)     # @1x

var button_id: StringName = &"ok":
	set(v):
		button_id = v
		queue_redraw()
var _hover := false
var _pressed := false


func _ready() -> void:
	custom_minimum_size = CELL
	size = CELL
	mouse_entered.connect(func() -> void:
		_hover = true
		Sfx.geiger(1)
		queue_redraw())
	mouse_exited.connect(func() -> void:
		_hover = false
		_pressed = false
		queue_redraw())


func _gui_input(event: InputEvent) -> void:
	if event is InputEventMouseButton and event.button_index == MOUSE_BUTTON_LEFT:
		if event.pressed:
			_pressed = true
			Sfx.press()
			queue_redraw()
		else:
			var fire := _pressed and Rect2(Vector2.ZERO, size).has_point(event.position)
			_pressed = false
			queue_redraw()
			if fire:
				activated.emit()
		accept_event()


func _draw() -> void:
	var col := 2 if _pressed else (1 if _hover else 0)
	var row: int = ROWS.get(button_id, 0)
	# лист нарисован в 2x
	var src := Rect2(Vector2(col * STEP.x, row * STEP.y) * 2.0, CELL * 2.0)
	draw_texture_rect_region(SHEET, Rect2(Vector2.ZERO, size), src)
