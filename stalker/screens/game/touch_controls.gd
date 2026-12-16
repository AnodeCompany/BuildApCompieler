class_name TouchControls
extends Control
## Сенсорное управление: джойстик закреплён слева внизу, остальной экран — обзор, кнопки справа.

signal look(relative: Vector2)
signal torch_pressed
signal pause_pressed

const R := 90.0
## Радиус всех круглых кнопок одинаков (джойстик — отдельно, R)
const BTN := 46.0

var move := Vector2.ZERO
var jump := false
var run := false
var _run_toggle := false
var _sprint := false
var _paused := false
var _stick_id := -1
var _look_id := -1
var _jump_id := -1
var _knob := Vector2.ZERO


func _ready() -> void:
	set_anchors_and_offsets_preset(Control.PRESET_FULL_RECT)
	mouse_filter = Control.MOUSE_FILTER_IGNORE


func _k() -> float:
	return float(GameSettings.get_value("touch_scale"))


func _buttons() -> Dictionary:
	var s := size
	var k := _k()
	return {
		"jump": [s - Vector2(110, 120) * k, BTN * k],
		"run": [s - Vector2(235, 85) * k, BTN * k],
		"torch": [s - Vector2(110, 235) * k, BTN * k],
		"pause": [Vector2(s.x - 62, 58), BTN],
	}


## Основание джойстика закреплено на экране и не двигается.
func _stick_center() -> Vector2:
	var k := _k()
	return Vector2(170 * k, size.y - 160 * k)


func set_paused(on: bool) -> void:
	_paused = on
	_release_all()


func _release_all() -> void:
	_stick_id = -1
	_look_id = -1
	_jump_id = -1
	move = Vector2.ZERO
	jump = false
	_sprint = false
	run = _run_toggle
	queue_redraw()


func _notification(what: int) -> void:
	if what == NOTIFICATION_APPLICATION_FOCUS_OUT:
		_release_all()


func _input(e: InputEvent) -> void:
	if e is InputEventScreenTouch:
		_touch(e.index, e.position, e.pressed)
	elif e is InputEventScreenDrag:
		_drag(e.index, e.position, e.relative)
	# принудительный режим на ПК: мышь работает как один палец
	elif e.device != InputEvent.DEVICE_ID_EMULATION and not DisplayServer.is_touchscreen_available():
		if e is InputEventMouseButton and e.button_index == MOUSE_BUTTON_LEFT:
			_touch(0, e.position, e.pressed)
		elif e is InputEventMouseMotion and e.button_mask & MOUSE_BUTTON_MASK_LEFT:
			_drag(0, e.position, e.relative)


func _touch(id: int, pos: Vector2, pressed: bool) -> void:
	if not pressed:
		if id == _stick_id:
			_stick_id = -1
			move = Vector2.ZERO
			_sprint = false
			run = _run_toggle
		if id == _jump_id:
			_jump_id = -1
			jump = false
		if id == _look_id:
			_look_id = -1
		queue_redraw()
		return
	var b := _buttons()
	for key in b:
		if pos.distance_to(b[key][0]) <= b[key][1] * 1.15:
			if key == "pause":
				pause_pressed.emit()
			elif not _paused:
				match key:
					"jump":
						_jump_id = id
						jump = true
						# тем же пальцем можно сразу вести обзор
						if _look_id == -1:
							_look_id = id
					"run":
						_run_toggle = not _run_toggle
						run = _run_toggle or _sprint
					"torch":
						torch_pressed.emit()
			queue_redraw()
			return
	if _paused:
		return
	if _stick_id == -1 and pos.distance_to(_stick_center()) <= R * _k() * 1.6:
		_stick_id = id
		_drag(id, pos, Vector2.ZERO)
	elif _look_id == -1:
		_look_id = id
	queue_redraw()


func _drag(id: int, pos: Vector2, rel: Vector2) -> void:
	var r := R * _k()
	if id == _stick_id:
		var c := _stick_center()
		var raw := pos - c
		# палец далеко вверх за основание — спринт без отдельной кнопки
		_sprint = raw.y < -r * 1.5
		run = _run_toggle or _sprint
		var v := raw.limit_length(r)
		_knob = c + v
		var m := clampf((v.length() / r - 0.12) / 0.78, 0.0, 1.0)
		move = v.normalized() * m
		queue_redraw()
	if id == _look_id:
		look.emit(rel * 1.6 * float(GameSettings.get_value("touch_sens")))


func _draw() -> void:
	var b := _buttons()
	for key in b:
		if _paused and key != "pause":
			continue
		var on: bool = (key == "run" and run) or (key == "jump" and jump)
		_icon(key + ("_on" if on else ""), b[key][0], b[key][1])
	if _paused:
		return
	var k := _k()
	var base := _stick_center()
	_icon("stick_base", base, R * k)
	_icon("stick_knob", _knob if _stick_id != -1 else base, 36 * k)


func _icon(name: String, c: Vector2, r: float) -> void:
	draw_texture_rect(HudBars.tex(name), Rect2(c - Vector2(r, r), Vector2(r, r) * 2.0), false)
