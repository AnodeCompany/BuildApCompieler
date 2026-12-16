class_name MenuMusic
extends Node
## Фоновая музыка меню — порт процедурной темы из оригинала.
## Медленный перебор a-moll (Am – G – F – E), низкий дрон и далёкий ветер.
## Сэмплы (гитара, пэды, дрон, ветер, гром) рендерит tools/render_audio.py,
## а «партитура» (шаги, случайная панорама/громкость, лиды, гром) играет здесь.
##
## Свой трек: задай music_file = "res://assets/audio/menu_theme.ogg" — тогда
## процедурная часть отключается (аналог STALKER_MENU.musicFile).

signal started

const BPM := 62.0
const EIGHTH := 60.0 / BPM / 2.0
const LEVEL := 1.5
const VOICES := 16
const SETTINGS_PATH := "user://settings.cfg"

const CH := [
	{"r": 45, "f": 52, "a": [57, 60, 64], "pad": "am"},   # Am
	{"r": 43, "f": 50, "a": [55, 59, 62], "pad": "g"},    # G
	{"r": 41, "f": 48, "a": [53, 57, 60], "pad": "f"},    # F
	{"r": 40, "f": 47, "a": [52, 56, 59], "pad": "e"},    # E
]
const PAT := [["r", 1.0], ["a0", 0.5], ["a1", 0.62], ["a2", 0.7], ["f", 0.8], ["a2", 0.5], ["a1", 0.6], ["a0", 0.45]]
const LEAD := [69, 72, 74, 76, 79, 81]
# громкости сэмплов (в wav они нормализованы к 0.9; здесь возвращён исходный уровень)
const PAD_GAIN := {"am": 0.060, "g": 0.0656, "f": 0.0734, "e": 0.0778}
const BOOM_GAIN := 0.2412
const DRONE_GAIN := 0.132
const WIND_GAIN := 0.0367

@export var start_on_first_input := false   # true = как в браузере (после первого клика/клавиши)
@export_file("*.ogg", "*.wav", "*.mp3") var music_file := ""

var muted := false
var is_started := false

var _music_bus := -1
var _voices: Array[AudioStreamPlayer] = []
var _voice_pan: Array[AudioEffectPanner] = []
var _next_voice := 0
var _pads: Array[AudioStreamPlayer] = []
var _next_pad := 0
var _boom: AudioStreamPlayer
var _streams: Dictionary = {}
var _clock := 0.0
var _next_t := 0.0
var _step := 0
var _bar := 0
var _level_tween: Tween


func _ready() -> void:
	_load_settings()
	GameSettings.changed.connect(func() -> void:
		if is_started and not muted:
			_fade_level(_level(), 0.2))
	_music_bus = Sfx.ensure_bus(Sfx.BUS_MUSIC)
	AudioServer.set_bus_volume_db(_music_bus, -80.0)
	if not start_on_first_input:
		start.call_deferred()


func _unhandled_input(event: InputEvent) -> void:
	if start_on_first_input and not is_started:
		if (event is InputEventMouseButton and event.pressed) or (event is InputEventKey and event.pressed):
			start()


func set_muted(value: bool) -> void:
	muted = value
	_save_settings()
	if is_started:
		_fade_level(0.0 if muted else _level(), 0.8)


func start() -> void:
	if is_started:
		return
	is_started = true
	started.emit()
	_fade_level(0.0 if muted else _level(), 6.0)       # плавное появление
	if music_file != "":
		var p := AudioStreamPlayer.new()
		p.stream = _loop(load(music_file))
		p.bus = Sfx.BUS_MUSIC
		add_child(p)
		p.play()
		return
	_build_players()
	_loop_player("drone", DRONE_GAIN)
	_loop_player("wind", WIND_GAIN)
	_next_t = _clock + 0.4
	set_process(true)


func _process(delta: float) -> void:
	if not is_started or music_file != "":
		return
	_clock += delta
	while _clock >= _next_t:
		_play_step()
		_next_t += EIGHTH


func _play_step() -> void:
	var ch: Dictionary = CH[_bar % 4]
	var what: String = PAT[_step][0]
	var v: float = PAT[_step][1]
	var m: int
	if what == "r":
		m = ch["r"]
	elif what == "f":
		m = ch["f"]
	else:
		m = ch["a"][int(what.substr(1))]
	_note(m, v * 0.55, -0.15 if m < 50 else (randf() - 0.5) * 0.5)
	if _step == 0:
		_pad(ch["pad"])
		if _bar % 8 == 0 and randf() < 0.6:
			_play(_boom, _stream("boom"), BOOM_GAIN)
	if _step % 2 == 0 and _bar % 2 == 1 and randf() < 0.16:
		_note(LEAD[randi() % LEAD.size()], 0.34, (randf() - 0.5) * 0.8)
	_step += 1
	if _step == 8:
		_step = 0
		_bar += 1


func _note(midi: int, vel: float, pan: float) -> void:
	var i := _next_voice
	_next_voice = (_next_voice + 1) % VOICES
	_voice_pan[i].pan = pan
	var gain := vel * (0.88 + randf() * 0.24)
	_play(_voices[i], _stream("pluck_%d" % midi), gain)


func _pad(chord: String) -> void:
	var p := _pads[_next_pad]
	_next_pad = (_next_pad + 1) % _pads.size()
	_play(p, _stream("pad_" + chord), PAD_GAIN[chord])


func _play(p: AudioStreamPlayer, stream: AudioStream, linear_gain: float) -> void:
	p.stream = stream
	p.volume_db = linear_to_db(maxf(linear_gain, 0.0001))
	p.play()


func _stream(key: String) -> AudioStream:
	if not _streams.has(key):
		_streams[key] = load("res://assets/audio/%s.wav" % key)
	return _streams[key]


func _loop(stream: AudioStream) -> AudioStream:
	if stream is AudioStreamWAV:
		var s: AudioStreamWAV = (stream as AudioStreamWAV).duplicate()
		s.loop_mode = AudioStreamWAV.LOOP_FORWARD
		s.loop_begin = 0
		var bytes_per_frame := (2 if s.format == AudioStreamWAV.FORMAT_16_BITS else 1) * (2 if s.stereo else 1)
		@warning_ignore("integer_division")
		s.loop_end = s.data.size() / bytes_per_frame
		return s
	if stream is AudioStreamOggVorbis:
		(stream as AudioStreamOggVorbis).loop = true
	elif stream is AudioStreamMP3:
		(stream as AudioStreamMP3).loop = true
	return stream


func _loop_player(key: String, gain: float) -> void:
	var p := AudioStreamPlayer.new()
	p.bus = Sfx.BUS_MUSIC
	p.stream = _loop(_stream(key))
	p.volume_db = linear_to_db(gain)
	add_child(p)
	p.play()


func _build_players() -> void:
	for i in VOICES:
		var bus_name := StringName("MusicVoice%d" % i)
		var existed := AudioServer.get_bus_index(bus_name) != -1
		var idx := Sfx.ensure_bus(bus_name, Sfx.BUS_MUSIC)
		var panner: AudioEffectPanner
		if existed:
			panner = AudioServer.get_bus_effect(idx, 0)
		else:
			panner = AudioEffectPanner.new()
			AudioServer.add_bus_effect(idx, panner)
		_voice_pan.append(panner)
		var p := AudioStreamPlayer.new()
		p.bus = bus_name
		add_child(p)
		_voices.append(p)
	for i in 3:
		var p := AudioStreamPlayer.new()
		p.bus = Sfx.BUS_MUSIC
		add_child(p)
		_pads.append(p)
	_boom = AudioStreamPlayer.new()
	_boom.bus = Sfx.BUS_MUSIC
	add_child(_boom)
	# прогрев кэша (в оригинале — pluck() для всех нот аккордов)
	for c in CH:
		var ms: Array = [c["r"], c["f"]]
		ms.append_array(c["a"])
		for m in ms:
			_stream("pluck_%d" % m)
		_stream("pad_" + c["pad"])
	for m in LEAD:
		_stream("pluck_%d" % m)
	_stream("boom")


func _level() -> float:
	return LEVEL * float(GameSettings.get_value("vol_music"))


func _fade_level(target_linear: float, duration: float) -> void:
	if _level_tween != null and _level_tween.is_valid():
		_level_tween.kill()
	var from := db_to_linear(AudioServer.get_bus_volume_db(_music_bus))
	_level_tween = create_tween()
	_level_tween.tween_method(_set_level, from, target_linear, duration).set_trans(Tween.TRANS_SINE).set_ease(Tween.EASE_OUT)


func _set_level(v: float) -> void:
	AudioServer.set_bus_volume_db(_music_bus, linear_to_db(maxf(v, 0.0001)))


func _load_settings() -> void:
	var cfg := ConfigFile.new()
	if cfg.load(SETTINGS_PATH) == OK:
		muted = bool(cfg.get_value("audio", "menu_music_muted", false))


func _save_settings() -> void:
	var cfg := ConfigFile.new()
	cfg.load(SETTINGS_PATH)
	cfg.set_value("audio", "menu_music_muted", muted)
	cfg.save(SETTINGS_PATH)
