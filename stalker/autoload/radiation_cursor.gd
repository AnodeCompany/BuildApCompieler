extends CanvasLayer
## Автозагрузка «RadiationCursor»: анимированный курсор (32 кадра, сетка 8×4, 75 мс).
## В оригинале спрайт 64 px показывается как 40×40, hotspot (4, 3) в px экрана.
## Размер курсора не зависит от масштаба окна (как в браузере).

const SHEET: Texture2D = preload("res://assets/cursor/cursor_radiation_sheet_64.png")
const FRAMES := 32
const FRAME_MS := 75
const DISPLAY_PX := 40.0
const HOTSPOT_PX := Vector2(4.0, 3.0)

var _sprite: Sprite2D
var _shown := false


func _ready() -> void:
	layer = 100
	process_mode = Node.PROCESS_MODE_ALWAYS
	Input.mouse_mode = Input.MOUSE_MODE_HIDDEN
	_sprite = Sprite2D.new()
	_sprite.texture = SHEET
	_sprite.hframes = 8
	_sprite.vframes = 4
	_sprite.centered = false
	_sprite.visible = false
	add_child(_sprite)


func _input(event: InputEvent) -> void:
	if event is InputEventMouseMotion and event.device != InputEvent.DEVICE_ID_EMULATION and not _shown:
		_shown = true
		_sprite.visible = true


func _process(_delta: float) -> void:
	@warning_ignore("integer_division")
	_sprite.frame = (Time.get_ticks_msec() / FRAME_MS) % FRAMES
	# px экрана -> единицы вьюпорта (учитываем stretch окна)
	var s := get_viewport().get_final_transform().x.length()
	if s <= 0.0:
		s = 1.0
	var k := 1.0 / s
	_sprite.scale = Vector2.ONE * (DISPLAY_PX * float(GameSettings.get_value("cursor_scale")) / SHEET.get_width() * 8.0) * k
	_sprite.position = get_viewport().get_mouse_position() - HOTSPOT_PX * k
