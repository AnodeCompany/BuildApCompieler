class_name Minimap
extends Control
## Миникарта: чистая 2D-схема местности (без второй 3D-камеры — она сильно роняла FPS).
## Карта крутится вместе с игроком, верх = направление взгляда.

const SIZE := 212.0
const INNER := 188.0
const SPAN := 44.0  # сколько метров видно по диаметру
const Q := 2        # во сколько раз карта рисуется крупнее (гладкие края)

var player: Node3D
var marks: Array[Dictionary] = []  # {"pos": Vector3, "color": Color}
var trees: Array[Vector2] = []     # позиции деревьев (x, z)
var barrels: Array[RigidBody3D] = []
var tree_tex: Texture2D
var _tex := {}
var _vp: SubViewport
var _map: Control
var _over: Control
var _wait := 0.0

# план блокпоста: [центр, поворот, размер(x, z)]
const BUILDINGS := [
	[Vector2(-11, -9), 0.25, Vector2(7.2, 6.2)],
	[Vector2(12, -16), -0.35, Vector2(10.4, 10.2)],
	[Vector2(-9, 5), 1.25, Vector2(5.5, 2.4)],
]
# забор: [от, до] в мировых координатах (x, z); в северной стене проезд
const FENCES := [
	[Vector2(-22, -24), Vector2(-3.5, -24)],
	[Vector2(3.5, -24), Vector2(23, -24)],
	[Vector2(-22, -24), Vector2(-22, 21)],
	[Vector2(22, -24), Vector2(22, 21)],
]


func _ready() -> void:
	mouse_filter = Control.MOUSE_FILTER_IGNORE
	position = Vector2(24, 52)  # выше остаётся счётчик FPS
	size = Vector2(SIZE, SIZE)
	_vp = SubViewport.new()
	_vp.size = Vector2i(int(INNER) * Q, int(INNER) * Q)
	_vp.disable_3d = true
	_vp.transparent_bg = false
	_vp.render_target_update_mode = SubViewport.UPDATE_DISABLED
	add_child(_vp)
	for n in ["stone", "concrete", "corrugated", "rust"]:
		_tex[n] = load("res://assets/textures/%s_albedo.jpg" % n)
	_map = Control.new()
	_map.texture_repeat = CanvasItem.TEXTURE_REPEAT_ENABLED
	_map.size = Vector2(INNER, INNER) * Q
	_map.draw.connect(_draw_map)
	_vp.add_child(_map)

	var view := TextureRect.new()
	view.texture = _vp.get_texture()
	view.expand_mode = TextureRect.EXPAND_IGNORE_SIZE
	view.texture_filter = CanvasItem.TEXTURE_FILTER_LINEAR
	view.position = Vector2.ONE * (SIZE - INNER) / 2.0
	view.size = Vector2.ONE * INNER
	var sh := Shader.new()
	sh.code = "shader_type canvas_item;\nvoid fragment(){ vec4 c=texture(TEXTURE,UV); COLOR=vec4(c.rgb, 1.0-smoothstep(0.485,0.5,length(UV-0.5))); }"
	var m := ShaderMaterial.new()
	m.shader = sh
	view.material = m
	view.mouse_filter = Control.MOUSE_FILTER_IGNORE
	add_child(view)

	_over = Control.new()
	_over.mouse_filter = Control.MOUSE_FILTER_IGNORE
	_over.draw.connect(_draw_over)
	add_child(_over)


func _process(delta: float) -> void:
	if player == null:
		return
	_wait -= delta
	if _wait <= 0.0:  # 20 обновлений в секунду достаточно
		_wait = 0.05
		_map.queue_redraw()
		_vp.render_target_update_mode = SubViewport.UPDATE_ONCE
		_over.queue_redraw()


## Смещение в мире -> точка на карте (верх карты = взгляд игрока).
func to_map(world: Vector3) -> Vector2:
	var d := world - player.global_position
	return Vector2(d.x, d.z).rotated(player.rotation.y) * (INNER / SPAN)


func _pt(x: float, z: float) -> Vector2:
	return (Vector2.ONE * INNER / 2.0 + to_map(Vector3(x, 0, z))) * Q


## Многоугольник с текстурой, привязанной к мировым координатам (x, z).
func _poly(world: PackedVector2Array, tex: String, tint: Color, tile := 8.0) -> void:
	var pts := PackedVector2Array()
	var uv := PackedVector2Array()
	for w in world:
		pts.append(_pt(w.x, w.y))
		uv.append(w / tile)
	_map.draw_polygon(pts, PackedColorArray([tint]), uv, _tex[tex])


func _draw_map() -> void:
	if player == null:
		return
	var season := int(GameSettings.get_value("season"))
	var me := Vector2(player.global_position.x, player.global_position.z)
	var ground: Color = [Color(0.45, 0.5, 0.3), Color(0.65, 0.45, 0.25), Color(1.5, 1.55, 1.7), Color(0.4, 0.58, 0.3)][season]
	var r := SPAN
	_poly(PackedVector2Array([me + Vector2(-r, -r), me + Vector2(r, -r), me + Vector2(r, r), me + Vector2(-r, r)]), "stone", ground, 12.0)
	var paved := Color(1.2, 1.25, 1.35) if season == 2 else Color(0.65, 0.63, 0.6)
	var pad := PackedVector2Array()
	for i in 40:
		var a := TAU * i / 40.0
		pad.append(Vector2(cos(a) * 10.0, sin(a) * 12.5))
	_poly(PackedVector2Array([Vector2(-3, -70), Vector2(3, -70), Vector2(3, 70), Vector2(-3, 70)]), "concrete", paved)
	_poly(pad, "concrete", paved)
	for f in FENCES:
		_map.draw_line(_pt(f[0].x, f[0].y), _pt(f[1].x, f[1].y), Color(0.12, 0.1, 0.08), 3.0 * Q)
		_map.draw_line(_pt(f[0].x, f[0].y), _pt(f[1].x, f[1].y), Color(0.6, 0.55, 0.45), 1.2 * Q)
	for b in BUILDINGS:
		var c: Vector2 = b[0]
		var s: Vector2 = b[2] * 0.5
		var roof := PackedVector2Array()
		var shadow := PackedVector2Array()
		var pts := PackedVector2Array()
		for k in [Vector2(-s.x, -s.y), Vector2(s.x, -s.y), Vector2(s.x, s.y), Vector2(-s.x, s.y)]:
			var w: Vector2 = c + k.rotated(-b[1])
			roof.append(w)
			shadow.append(_pt(w.x + 0.8, w.y + 0.8))
			pts.append(_pt(w.x, w.y))
		_map.draw_colored_polygon(shadow, Color(0, 0, 0, 0.45))
		_poly(roof, "corrugated", Color(1.6, 1.7, 1.85) if season == 2 else Color.WHITE, 4.0)
		pts.append(pts[0])
		_map.draw_polyline(pts, Color(0.08, 0.08, 0.07), 1.2 * Q)
		var ridge := Vector2(0, s.y).rotated(-b[1])
		_map.draw_line(_pt(c.x - ridge.x, c.y - ridge.y), _pt(c.x + ridge.x, c.y + ridge.y), Color(0.15, 0.13, 0.1), Q)
	for body in barrels:
		var p := _pt(body.global_position.x, body.global_position.z)
		_map.draw_circle(p, 2.6 * Q, Color.BLACK)
		_map.draw_circle(p, 1.9 * Q, Color(0.75, 0.4, 0.2))
	var leaf: Color = [Color(0.6, 0.8, 0.6), Color(1.4, 0.9, 0.4), Color(2.0, 2.3, 2.8), Color(0.6, 1.0, 0.6)][season]
	var size_px := Vector2.ONE * 4.0 * (INNER / SPAN) * Q
	for t in trees:
		if t.distance_to(me) < SPAN:
			_map.draw_texture_rect(tree_tex, Rect2(_pt(t.x, t.y) - size_px / 2.0, size_px), false, leaf)


func _draw_over() -> void:
	if player == null:
		return
	var c := Vector2.ONE * SIZE / 2.0
	_over.draw_texture(HudBars.tex("map_ring"), Vector2.ZERO)
	for mk in marks:
		var p := c + to_map(mk["pos"]).limit_length(INNER / 2.0 - 8.0)
		_over.draw_circle(p, 5.0, Color.BLACK)
		_over.draw_circle(p, 3.5, mk["color"])
	var north := c + Vector2(0, -(SIZE / 2.0 - 8.0)).rotated(player.rotation.y)
	_over.draw_string_outline(UiKit.FONT_MED, north + Vector2(-5, 5), "С", HORIZONTAL_ALIGNMENT_LEFT, -1, 14, 4, Color.BLACK)
	_over.draw_string(UiKit.FONT_MED, north + Vector2(-5, 5), "С", HORIZONTAL_ALIGNMENT_LEFT, -1, 14, UiKit.COL_AMBER)
	# стрелка игрока
	var arrow := PackedVector2Array([c + Vector2(0, -9), c + Vector2(6, 7), c + Vector2(0, 3), c + Vector2(-6, 7)])
	_over.draw_colored_polygon(arrow, UiKit.COL_AMBER)
