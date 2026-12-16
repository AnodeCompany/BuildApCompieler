extends Node
## Автозагрузка «GameSettings»: настройки игрока (user://game_settings.cfg) и их применение.

signal changed

const PATH := "user://game_settings.cfg"
const DEFAULTS := {
	"vol_master": 0.5, "vol_music": 1.0, "vol_sfx": 1.0,
	"window_mode": 0, "vsync": true, "fps_cap": 0, "msaa": 0,
	"show_fps": false, "parallax": true, "cursor_scale": 1.0,
	"mouse_sens": 1.0, "invert_y": false, "lang": 0,
}
const FPS_VALUES := [0, 30, 60, 120, 144, 240]
const MSAA_VALUES := [Viewport.MSAA_DISABLED, Viewport.MSAA_2X, Viewport.MSAA_4X, Viewport.MSAA_8X]

var values: Dictionary = DEFAULTS.duplicate()


func _ready() -> void:
	load_file()
	apply()


func get_value(id: String) -> Variant:
	return values.get(id, DEFAULTS.get(id))


func load_file() -> void:
	var cfg := ConfigFile.new()
	if cfg.load(PATH) != OK:
		return
	for k in DEFAULTS:
		values[k] = cfg.get_value("settings", k, DEFAULTS[k])


func save_file() -> void:
	var cfg := ConfigFile.new()
	for k in values:
		cfg.set_value("settings", k, values[k])
	cfg.save(PATH)


func set_values(v: Dictionary) -> void:
	for k in DEFAULTS:
		if v.has(k):
			values[k] = v[k]
	save_file()
	apply()
	changed.emit()


func apply() -> void:
	AudioServer.set_bus_volume_db(0, _db(values.vol_master))
	var sfx := AudioServer.get_bus_index(Sfx.BUS_SFX)
	if sfx != -1:
		AudioServer.set_bus_volume_db(sfx, _db(values.vol_sfx))
	# на телефоне режим окна не трогаем: игра всегда на весь экран
	if not OS.has_feature("mobile"):
		var want_fs := int(values.window_mode) == 1
		var mode := DisplayServer.window_get_mode()
		var is_fs := mode == DisplayServer.WINDOW_MODE_FULLSCREEN or mode == DisplayServer.WINDOW_MODE_EXCLUSIVE_FULLSCREEN
		if want_fs and not is_fs:
			DisplayServer.window_set_mode(DisplayServer.WINDOW_MODE_FULLSCREEN)
		elif not want_fs and is_fs:
			DisplayServer.window_set_mode(DisplayServer.WINDOW_MODE_WINDOWED)
	DisplayServer.window_set_vsync_mode(DisplayServer.VSYNC_ENABLED if values.vsync else DisplayServer.VSYNC_DISABLED)
	Engine.max_fps = FPS_VALUES[clampi(int(values.fps_cap), 0, FPS_VALUES.size() - 1)]
	get_tree().root.msaa_2d = MSAA_VALUES[clampi(int(values.msaa), 0, MSAA_VALUES.size() - 1)]


func _db(v: Variant) -> float:
	return linear_to_db(maxf(float(v), 0.0001))
