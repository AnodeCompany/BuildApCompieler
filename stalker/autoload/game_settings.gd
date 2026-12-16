extends Node
## Автозагрузка «GameSettings»: настройки игрока (user://game_settings.cfg) и их применение.

signal changed

const PATH := "user://game_settings.cfg"
const DEFAULTS := {
	"vol_master": 0.5, "vol_music": 1.0, "vol_sfx": 1.0,
	"window_mode": 0, "vsync": true, "fps_cap": 0, "msaa": 0,
	"show_fps": false, "parallax": true, "cursor_scale": 1.0,
	"mouse_sens": 1.0, "invert_y": false, "lang": 0, "control_mode": 0,
	"preset": 4, "touch_sens": 1.0, "touch_scale": 1.0, "render_scale": 1.0, "scale_mode": 0, "sharpness": 0.8,
	"msaa3d": 1, "fxaa": false, "taa": false,
	"shadows": 3, "shadow_dist": 70.0, "local_shadows": true,
	"ssao": 2, "ssil": false, "ssr": false, "vol_fog": 2, "glow": true, "fog": true,
	"grass": 1.0, "foliage": 1.0, "view_dist": 500.0, "fov": 72.0,
	"brightness": 1.0, "contrast": 1.08, "saturation": 0.9,
	"weather": 0, "season": 0, "daytime": 0, "day_speed": 1.0, "push_force": 1.0,
}
## Пресеты: 1 — минимум … 5 — ультра (0 — свои значения).
const PRESET_NAMES := ["Своё", "Минимум", "Низкое", "Среднее", "Высокое", "Ультра"]
const PRESETS := {
	1: {"render_scale": 0.6, "scale_mode": 1, "msaa3d": 0, "fxaa": false, "taa": false, "shadows": 0, "shadow_dist": 20.0, "local_shadows": false, "ssao": 0, "ssil": false, "ssr": false, "vol_fog": 0, "glow": false, "fog": true, "grass": 0.15, "foliage": 0.4, "view_dist": 120.0},
	2: {"render_scale": 0.75, "scale_mode": 1, "msaa3d": 0, "fxaa": true, "taa": false, "shadows": 1, "shadow_dist": 30.0, "local_shadows": false, "ssao": 0, "ssil": false, "ssr": false, "vol_fog": 0, "glow": false, "fog": true, "grass": 0.35, "foliage": 0.6, "view_dist": 200.0},
	3: {"render_scale": 0.85, "scale_mode": 1, "msaa3d": 0, "fxaa": true, "taa": false, "shadows": 2, "shadow_dist": 45.0, "local_shadows": true, "ssao": 1, "ssil": false, "ssr": false, "vol_fog": 1, "glow": true, "fog": true, "grass": 0.65, "foliage": 0.8, "view_dist": 300.0},
	4: {"render_scale": 1.0, "scale_mode": 0, "msaa3d": 1, "fxaa": false, "taa": false, "shadows": 3, "shadow_dist": 70.0, "local_shadows": true, "ssao": 2, "ssil": false, "ssr": false, "vol_fog": 2, "glow": true, "fog": true, "grass": 1.0, "foliage": 1.0, "view_dist": 500.0},
	5: {"render_scale": 1.0, "scale_mode": 0, "msaa3d": 2, "fxaa": false, "taa": true, "shadows": 4, "shadow_dist": 100.0, "local_shadows": true, "ssao": 2, "ssil": true, "ssr": true, "vol_fog": 3, "glow": true, "fog": true, "grass": 1.0, "foliage": 1.0, "view_dist": 600.0},
}
const FPS_VALUES := [0, 30, 60, 120, 144, 240]
const MSAA_VALUES := [Viewport.MSAA_DISABLED, Viewport.MSAA_2X, Viewport.MSAA_4X, Viewport.MSAA_8X]

var values: Dictionary = DEFAULTS.duplicate()


func _ready() -> void:
	var en := Translation.new()
	en.locale = "en"
	for k in LangEn.TEXT:
		en.add_message(k, LangEn.TEXT[k])
	TranslationServer.add_translation(en)
	values = defaults()
	load_file()
	apply()


## На телефоне по умолчанию «Низкое».
func defaults() -> Dictionary:
	var d := DEFAULTS.duplicate()
	if OS.has_feature("mobile") or OS.has_feature("web_android") or OS.has_feature("web_ios"):
		d.merge(PRESETS[2], true)
		d.msaa3d = 1  # без сглаживания даль рябит
		d.render_scale = 0.85
		d.preset = 2
		d.fps_cap = 2
		d.window_mode = 1  # на телефоне — полный экран
	return d


## Эффекты, которых нет в рендере Compatibility, скрываются из настроек.
func is_compat() -> bool:
	return RenderingServer.get_current_rendering_method() == "gl_compatibility"


func set_preset(i: int) -> void:
	var v: Dictionary = PRESETS[i].duplicate()
	v.preset = i
	set_values(v)


func get_value(id: String) -> Variant:
	return values.get(id, DEFAULTS.get(id))


func load_file() -> void:
	var cfg := ConfigFile.new()
	if cfg.load(PATH) != OK:
		return
	for k in DEFAULTS:
		values[k] = cfg.get_value("settings", k, values[k])
	# старые сохранения на телефоне: один раз включить сглаживание против ряби
	if OS.has_feature("mobile") and int(cfg.get_value("settings", "rev", 0)) < 3:
		values.msaa3d = maxi(int(values.msaa3d), 1)
		values.render_scale = maxf(float(values.render_scale), 0.85)
	if OS.has_feature("mobile") and int(cfg.get_value("settings", "rev", 0)) < 4:
		values.window_mode = 1
	# старые сохранения: один раз убрать источники мерцания
	if not cfg.has_section_key("settings", "rev") and int(values.preset) == 4:
		values.merge(PRESETS[4], true)


func save_file() -> void:
	var cfg := ConfigFile.new()
	for k in values:
		cfg.set_value("settings", k, values[k])
	cfg.set_value("settings", "rev", 4)
	cfg.save(PATH)


func set_values(v: Dictionary) -> void:
	for k in DEFAULTS:
		if v.has(k):
			values[k] = v[k]
	save_file()
	apply()
	changed.emit()


func apply() -> void:
	TranslationServer.set_locale("en" if int(values.lang) == 1 else "ru")
	AudioServer.set_bus_volume_db(0, _db(values.vol_master))
	var sfx := AudioServer.get_bus_index(Sfx.BUS_SFX)
	if sfx != -1:
		AudioServer.set_bus_volume_db(sfx, _db(values.vol_sfx))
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

	_apply_render()


func _apply_render() -> void:
	var vp := get_tree().root
	var compat := is_compat()
	var mode := 0 if compat else int(values.scale_mode)
	vp.scaling_3d_mode = [Viewport.SCALING_3D_MODE_BILINEAR, Viewport.SCALING_3D_MODE_FSR, Viewport.SCALING_3D_MODE_FSR2][mode]
	vp.scaling_3d_scale = float(values.render_scale)
	# в Godot меньше = резче
	vp.fsr_sharpness = (1.0 - float(values.sharpness)) * 2.0
	vp.msaa_3d = MSAA_VALUES[clampi(int(values.msaa3d), 0, 3)]
	vp.screen_space_aa = Viewport.SCREEN_SPACE_AA_FXAA if values.fxaa and not compat else Viewport.SCREEN_SPACE_AA_DISABLED
	vp.use_taa = bool(values.taa) and mode != 2 and not compat
	var q := clampi(int(values.shadows), 0, 4)
	var atlas: int = [1024, 1024, 2048, 4096, 8192][q]
	RenderingServer.directional_shadow_atlas_set_size(atlas, true)
	vp.positional_shadow_atlas_size = mini(atlas, 4096)
	var soft: int = [0, 0, 1, 2, 3][q]
	RenderingServer.directional_soft_shadow_filter_set_quality(soft)
	RenderingServer.positional_soft_shadow_filter_set_quality(soft)
	if not compat:
		var high := int(values.ssao) >= 2
		RenderingServer.environment_set_ssao_quality(RenderingServer.ENV_SSAO_QUALITY_MEDIUM if high else RenderingServer.ENV_SSAO_QUALITY_LOW, not high, 0.5, 2, 50.0, 300.0)
		var fog_res: int = [32, 32, 64, 128][clampi(int(values.vol_fog), 0, 3)]
		RenderingServer.environment_set_volumetric_fog_volume_size(fog_res, fog_res)


## Сенсорное управление: 0 — авто, 1 — ПК, 2 — телефон.
func use_touch() -> bool:
	var m := int(get_value("control_mode"))
	if m != 0:
		return m == 2
	return OS.has_feature("mobile") or OS.has_feature("web_android") or OS.has_feature("web_ios")


func _db(v: Variant) -> float:
	return linear_to_db(maxf(float(v), 0.0001))
