class_name MenuBackground
extends TextureRect
## Фон меню: растянут на 108% экрана (inset -4%), cover, плюс лёгкий параллакс от мыши.
## Не зависит от раскладки родителя — всегда считает размер от области родителя.

@export var inset := 0.04
@export var parallax := Vector2(26.0, 16.0)   # px экрана
@export var smoothing := 0.08                 # доля пути за кадр при 60 fps

@export var sway_degrees := 1.2               # наклон камеры в каждую сторону
@export var sway_period := 22.0               # секунд на полный цикл

var _time := 0.0
var _target := Vector2.ZERO
var _current := Vector2.ZERO


func _ready() -> void:
	mouse_filter = Control.MOUSE_FILTER_IGNORE
	expand_mode = TextureRect.EXPAND_IGNORE_SIZE
	stretch_mode = TextureRect.STRETCH_KEEP_ASPECT_COVERED
	set_anchors_preset(Control.PRESET_TOP_LEFT)


func _input(event: InputEvent) -> void:
	if event is InputEventMouseMotion:
		if not GameSettings.get_value("parallax"):
			_target = Vector2.ZERO
			return
		var area := _area()
		var m: Vector2 = event.position
		_target = Vector2((m.x / area.x - 0.5) * -parallax.x, (m.y / area.y - 0.5) * -parallax.y)


func _process(delta: float) -> void:
	_current += (_target - _current) * (1.0 - pow(1.0 - smoothing, delta * 60.0))
	var area := _area()
	size = area * (1.0 + inset * 2.0)
	position = -area * inset + _current
	# камера медленно кренится то в одну, то в другую сторону
	_time += delta
	pivot_offset = size * 0.5
	rotation_degrees = sin(_time * TAU / sway_period) * sway_degrees


func _area() -> Vector2:
	return get_parent_area_size()
