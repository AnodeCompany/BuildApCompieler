class_name MenuEntry
extends Control
## Пункт главного меню (.item из оригинала): текст по центру, при наведении —
## белые линии сверху/снизу, мягкая подсветка и свечение текста; нажатие — янтарный цвет.

signal entered
signal exited
signal pressed_down
signal activated

const FONT: Font = preload("res://assets/fonts/FiraSans-Regular.ttf")
const FONT_SIZE := 20
const COL_BASE := Color("c9c9c0")
const COL_AMBER := Color("e8a23a")
const COL_DISABLED := Color(185.0 / 255.0, 184.0 / 255.0, 168.0 / 255.0, 0.28)

static var _grad_h: GradientTexture2D
static var _glow_v: ImageTexture
static var _radial: GradientTexture2D

var label := "":
	set(v):
		label = v
		queue_redraw()
var disabled := false:
	set(v):
		disabled = v
		queue_redraw()
var hovered := false
var line_t := 0.0:   # scaleX линий, .28 с
	set(v):
		line_t = v
		queue_redraw()
var fade_t := 0.0:   # прозрачность линий и заливки, .2 с
	set(v):
		fade_t = v
		queue_redraw()
var hover_t := 0.0:  # цвет и свечение текста, .18 с
	set(v):
		hover_t = v
		queue_redraw()
var press_t := 0.0:
	set(v):
		press_t = v
		queue_redraw()
var y_off := 0.0:
	set(v):
		y_off = v
		queue_redraw()

var _pressed := false
var _tw: Dictionary = {}


const HIT_PADDING := 28.0   # зона нажатия = ширина текста + отступ с каждой стороны


## Реагируем только на зону вокруг текста, а не на всю строку 440 px.
func _has_point(point: Vector2) -> bool:
	var tw := FONT.get_string_size(tr(label), HORIZONTAL_ALIGNMENT_LEFT, -1, FONT_SIZE).x + HIT_PADDING * 2.0
	var x0 := (size.x - tw) * 0.5
	return point.x >= x0 and point.x <= x0 + tw and point.y >= 0.0 and point.y <= size.y


func _ready() -> void:
	_make_textures()
	mouse_entered.connect(func() -> void:
		if not disabled:
			entered.emit())
	mouse_exited.connect(func() -> void:
		_set_pressed(false)
		exited.emit())


static func _make_textures() -> void:
	if _grad_h != null:
		return
	# линия: transparent -> белый (50%) -> transparent
	var g := Gradient.new()
	g.offsets = PackedFloat32Array([0.0, 0.5, 1.0])
	g.colors = PackedColorArray([Color(1, 1, 1, 0), Color(1, 1, 1, 1), Color(1, 1, 1, 0)])
	_grad_h = GradientTexture2D.new()
	_grad_h.gradient = g
	_grad_h.width = 256
	_grad_h.height = 4
	_grad_h.fill_from = Vector2(0, 0)
	_grad_h.fill_to = Vector2(1, 0)
	# свечение (box-shadow 0 0 10px): мягкий пик по вертикали и мягкие края по горизонтали
	var img := Image.create(64, 64, false, Image.FORMAT_RGBA8)
	for y in 64:
		var vy := exp(-pow((y - 31.5) / 14.0, 2.0))
		for x in 64:
			var hx := smoothstep(0.0, 1.0, minf(x, 63 - x) / 16.0)
			img.set_pixel(x, y, Color(1, 1, 1, 0.30 * vy * hx))
	_glow_v = ImageTexture.create_from_image(img)
	# подложка .fill: radial-gradient(60% 100%, rgba(255,255,255,.09) -> transparent)
	var g3 := Gradient.new()
	g3.offsets = PackedFloat32Array([0.0, 1.0])
	g3.colors = PackedColorArray([Color(1, 1, 1, 0.09), Color(1, 1, 1, 0)])
	_radial = GradientTexture2D.new()
	_radial.gradient = g3
	_radial.width = 256
	_radial.height = 256
	_radial.fill = GradientTexture2D.FILL_RADIAL
	_radial.fill_from = Vector2(0.5, 0.5)
	_radial.fill_to = Vector2(1.0, 0.5)


func _anim(prop: String, to: float, dur: float, trans: Tween.TransitionType, ease_type: Tween.EaseType) -> void:
	if _tw.has(prop) and _tw[prop] != null and (_tw[prop] as Tween).is_valid():
		(_tw[prop] as Tween).kill()
	var t := create_tween()
	t.tween_property(self, prop, to, dur).set_trans(trans).set_ease(ease_type)
	_tw[prop] = t


func set_hovered(on: bool) -> void:
	if disabled:
		on = false
	if hovered == on:
		return
	hovered = on
	_anim("line_t", 1.0 if on else 0.0, 0.28, Tween.TRANS_QUINT, Tween.EASE_OUT)
	_anim("fade_t", 1.0 if on else 0.0, 0.2, Tween.TRANS_CUBIC, Tween.EASE_OUT)
	_anim("hover_t", 1.0 if on else 0.0, 0.18, Tween.TRANS_CUBIC, Tween.EASE_OUT)


func _set_pressed(on: bool) -> void:
	if _pressed == on:
		return
	_pressed = on
	_anim("press_t", 1.0 if on else 0.0, 0.18, Tween.TRANS_CUBIC, Tween.EASE_OUT)


## Сбросить hover/pressed без анимации «входа» (как classList.remove в оригинале).
func clear_state() -> void:
	set_hovered(false)
	_set_pressed(false)


## Появление: opacity 0→1 и сдвиг 12→0 за .8 с с задержкой.
func play_intro(delay: float) -> void:
	modulate.a = 0.0
	y_off = 12.0
	var t := create_tween().set_parallel(true)
	t.tween_property(self, "modulate:a", 1.0, 0.8).set_delay(delay).set_trans(Tween.TRANS_CUBIC).set_ease(Tween.EASE_OUT)
	t.tween_property(self, "y_off", 0.0, 0.8).set_delay(delay).set_trans(Tween.TRANS_CUBIC).set_ease(Tween.EASE_OUT)


func _gui_input(event: InputEvent) -> void:
	if disabled:
		return
	if event is InputEventMouseButton and event.button_index == MOUSE_BUTTON_LEFT:
		if event.pressed:
			_set_pressed(true)
			pressed_down.emit()
		else:
			var inside := _has_point(event.position)
			var was := _pressed
			_set_pressed(false)
			if was and inside:
				activated.emit()
		accept_event()


func _draw() -> void:
	draw_set_transform(Vector2(0.0, y_off))
	var w := size.x
	var h := size.y

	# подложка
	if fade_t > 0.001:
		var u0 := (1.2 - 1.0) / 2.0 / 1.2
		var src := Rect2(256.0 * u0, 256.0 * 0.25, 256.0 * (1.0 - 2.0 * u0), 256.0 * 0.5)
		draw_texture_rect_region(_radial, Rect2(0, 0, w, h), src, Color(1, 1, 1, fade_t))

	# текст
	var col := COL_BASE.lerp(Color.WHITE, hover_t).lerp(COL_AMBER, press_t)
	if disabled:
		col = COL_DISABLED
	var fh := FONT.get_height(FONT_SIZE)
	var asc := FONT.get_ascent(FONT_SIZE)
	var tsz := FONT.get_string_size(tr(label), HORIZONTAL_ALIGNMENT_LEFT, -1, FONT_SIZE)
	var pos := Vector2(roundf((w - tsz.x) * 0.5), roundf((h - fh) * 0.5 + asc))
	# text-shadow: 0 1px 6px rgba(0,0,0,.8) — мягкая тень
	for o in [Vector2(0, 1), Vector2(-2, 2), Vector2(2, 2), Vector2(0, 3)]:
		draw_string(FONT, pos + o, tr(label), HORIZONTAL_ALIGNMENT_LEFT, -1, FONT_SIZE, Color(0, 0, 0, 0.2))
	# text-shadow: 0 0 14px rgba(255,255,255,.55) — свечение при наведении
	if hover_t > 0.01 and not disabled:
		for k in 8:
			var d := Vector2.from_angle(TAU * k / 8.0)
			draw_string(FONT, pos + d * 2.0, tr(label), HORIZONTAL_ALIGNMENT_LEFT, -1, FONT_SIZE, Color(1, 1, 1, 0.10 * hover_t))
			draw_string(FONT, pos + d * 4.5, tr(label), HORIZONTAL_ALIGNMENT_LEFT, -1, FONT_SIZE, Color(1, 1, 1, 0.05 * hover_t))
	draw_string(FONT, pos, tr(label), HORIZONTAL_ALIGNMENT_LEFT, -1, FONT_SIZE, col)

	# линии сверху (2 px) и снизу (1 px)
	var lw := w * line_t
	if lw > 0.5 and fade_t > 0.001:
		var lc := Color.WHITE.lerp(COL_AMBER, press_t)
		var x := (w - lw) * 0.5
		_draw_glow(x, 1.0, lw)
		_draw_glow(x, h - 0.5, lw)
		draw_texture_rect(_grad_h, Rect2(x, 0.0, lw, 2.0), false, Color(lc.r, lc.g, lc.b, fade_t))
		draw_texture_rect(_grad_h, Rect2(x, h - 1.0, lw, 1.0), false, Color(lc.r, lc.g, lc.b, 0.6 * fade_t))


## Свечение вокруг линии: левый/правый край фиксированной ширины, середина растягивается.
func _draw_glow(x: float, y_center: float, width: float) -> void:
	var cap := minf(10.0, width * 0.5)
	var top := y_center - 10.0
	var c := Color(1, 1, 1, fade_t)
	draw_texture_rect_region(_glow_v, Rect2(x, top, cap, 20.0), Rect2(0, 0, 16, 64), c)
	draw_texture_rect_region(_glow_v, Rect2(x + cap, top, width - cap * 2.0, 20.0), Rect2(16, 0, 32, 64), c)
	draw_texture_rect_region(_glow_v, Rect2(x + width - cap, top, cap, 20.0), Rect2(48, 0, 16, 64), c)
