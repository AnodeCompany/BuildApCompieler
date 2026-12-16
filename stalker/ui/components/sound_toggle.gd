class_name SoundToggle
extends Control
## Кнопка музыки (#sound из оригинала): иконка динамика, перечёркнута при mute,
## пока музыка не стартовала — мигает (.wait).

signal toggled(muted: bool)

const COL := Color(185.0 / 255.0, 184.0 / 255.0, 168.0 / 255.0, 0.55)

var muted := false:
	set(v):
		muted = v
		queue_redraw()
var waiting := true:
	set(v):
		waiting = v
		queue_redraw()
var hover_t := 0.0:
	set(v):
		hover_t = v
		queue_redraw()
var _pressed := false
var _clock := 0.0


func _ready() -> void:
	mouse_entered.connect(func() -> void: _tween_hover(1.0))
	mouse_exited.connect(func() -> void:
		_pressed = false
		_tween_hover(0.0))


func _tween_hover(to: float) -> void:
	create_tween().tween_property(self, "hover_t", to, 0.2)


func play_intro(delay: float) -> void:
	modulate.a = 0.0
	create_tween().tween_property(self, "modulate:a", 1.0, 1.0).set_delay(delay)


func _process(delta: float) -> void:
	if waiting:
		_clock += delta
		queue_redraw()


func _gui_input(event: InputEvent) -> void:
	if event is InputEventMouseButton and event.button_index == MOUSE_BUTTON_LEFT:
		if event.pressed:
			_pressed = true
		else:
			var fire := _pressed and Rect2(Vector2.ZERO, size).has_point(event.position)
			_pressed = false
			if fire:
				muted = not muted
				toggled.emit(muted)
		accept_event()


func _arc(c: Vector2, r: float, a0: float, a1: float, n: int = 14) -> PackedVector2Array:
	var pts := PackedVector2Array()
	for i in n + 1:
		pts.append(c + Vector2.from_angle(lerpf(a0, a1, float(i) / n)) * r)
	return pts


func _draw() -> void:
	var s := get_viewport().get_final_transform().x.length()
	if s <= 0.0:
		s = 1.0
	var icon := maxf(22.0 / s, 20.0)           # max(22px, u*20px)
	var k := icon / 24.0
	var origin := (size - Vector2(icon, icon)) * 0.5
	var col := COL.lerp(Color.WHITE, hover_t)
	if waiting:                                # анимация wait: 2 с, пик .35 в середине
		col.a *= lerpf(1.0, 0.35, 0.5 - 0.5 * cos(_clock * TAU / 2.0))
	var w := 1.8 * k
	var P := func(x: float, y: float) -> Vector2: return origin + Vector2(x, y) * k

	# динамик: M4 9.5h3.5L12 5.5v13l-4.5-4H4z
	var body := PackedVector2Array([P.call(4, 9.5), P.call(7.5, 9.5), P.call(12, 5.5), P.call(12, 18.5),
		P.call(7.5, 14.5), P.call(4, 14.5), P.call(4, 9.5)])
	draw_polyline(body, col, w, true)

	if not muted:
		# волны: дуги r=4.5 и r=8
		var a1 := atan2(-3.0, 3.354)
		var p1 := _arc(P.call(12.146, 12.0), 4.5 * k, a1, -a1)
		draw_polyline(p1, col, w, true)
		var a2 := atan2(-5.5, 5.809)
		var p2 := _arc(P.call(12.191, 12.0), 8.0 * k, a2, -a2)
		draw_polyline(p2, col, w, true)
		for pt in [p1[0], p1[p1.size() - 1], p2[0], p2[p2.size() - 1]]:
			draw_circle(pt, w * 0.5, col)
	else:
		draw_line(P.call(16, 9.5), P.call(21, 14.5), col, w, true)
		draw_line(P.call(21, 9.5), P.call(16, 14.5), col, w, true)
		for pt in [P.call(16, 9.5), P.call(21, 14.5), P.call(21, 9.5), P.call(16, 14.5)]:
			draw_circle(pt, w * 0.5, col)
