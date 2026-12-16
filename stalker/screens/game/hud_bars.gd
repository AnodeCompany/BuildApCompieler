class_name HudBars
extends Control
## Полосы здоровья и выносливости. Стиль HUD меняется здесь: 1–5.

static var style := 5
static var _cache := {}

var phone := false  # на телефоне полосы сверху по центру: снизу их закрывают пальцы
var health := 100.0
var stamina := 100.0


static func tex(name: String) -> Texture2D:
	# ссылку нужно хранить, иначе вместо текстуры рисуется белый квадрат
	var path := "res://assets/ui/hud/v%d/%s.png" % [style, name]
	if not _cache.has(path):
		var t: Texture2D = load(path) if ResourceLoader.exists(path) else null
		if t == null:  # png не импортирован (нет .import) — читаем файл напрямую
			var img := Image.new()
			if img.load(path) != OK:
				img = Image.load_from_file(path)
			if img and not img.is_empty():
				t = ImageTexture.create_from_image(img)
		_cache[path] = t
	return _cache[path]


func _ready() -> void:
	mouse_filter = Control.MOUSE_FILTER_IGNORE
	set_anchors_and_offsets_preset(Control.PRESET_FULL_RECT)
	resized.connect(queue_redraw)


func set_values(hp: float, st: float) -> void:
	if absf(hp - health) > 0.2 or absf(st - stamina) > 0.2 or (st >= 100.0 and stamina < 100.0):
		health = hp
		stamina = st
		queue_redraw()


func _draw() -> void:
	# без рамки и фона: только два ряда тонких сегментов (сверху здоровье, снизу выносливость)
	var o := Vector2(24, size.y - 50)
	if phone:
		draw_set_transform(Vector2(size.x * 0.5 - 140.0 * 1.3, 20), 0.0, Vector2.ONE * 1.3)
		o = Vector2.ZERO
	_bar(o, "seg_hp", health)
	_bar(o + Vector2(0, 17), "seg_st", stamina)


func _bar(at: Vector2, fill: String, v: float) -> void:
	var n := 40
	var lit := ceili(v / 100.0 * n)
	for i in n:
		var t := tex(fill if i < lit else "seg_off")
		draw_texture_rect(t, Rect2(at + Vector2(i * 7, 0), Vector2(4, 12)), false)
