class_name SpriteButton
extends Control
## Кнопка из спрайт-листа ui_buttons@2x.png (ячейка 150×36, шаг 156×42 @1x).
## Строка = кнопка, столбец = состояние: normal / hover / pressed / disabled.

signal activated

const CELL := Vector2(150, 36)
const LABELS := {
	&"back": "Назад", &"apply": "Применить", &"ok": "OK", &"exit": "Выход", &"yes": "Да",
	&"no": "Нет", &"cancel": "Отмена", &"drop": "Выбросить", &"use": "Использовать", &"close": "Закрыть",
}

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
	var state := "btn_pressed" if _pressed else ("btn_hover" if _hover else "btn_normal")
	draw_style_box(UiKit.skin(state), Rect2(Vector2.ZERO, size))
	var text := tr(LABELS.get(button_id, "OK"))
	var color := UiKit.COL_AMBER if _pressed else (UiKit.COL_TITLE if _hover else UiKit.COL_TEXT)
	draw_string(UiKit.FONT_MED, Vector2(0, size.y * 0.5 + 6), text, HORIZONTAL_ALIGNMENT_CENTER, size.x, 15, color)


func _notification(what: int) -> void:
	if what == NOTIFICATION_TRANSLATION_CHANGED:
		queue_redraw()
