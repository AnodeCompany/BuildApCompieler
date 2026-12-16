extends Node
## Автозагрузка «Sfx»: аудио-шины и звуки интерфейса (щелчки счётчика Гейгера).
##
## Шины создаются в коде, поэтому отдельный default_bus_layout.tres не нужен:
##   Master (0.5, как master.gain в оригинале)
##   ├─ SFX
##   └─ Music  (Reverb + Compressor, как dry/wet/compressor в оригинале)

const BUS_SFX := &"SFX"
const BUS_MUSIC := &"Music"
const TICK_COUNT := 6
const POOL_SIZE := 8

var _ticks: Array[AudioStream] = []
var _press: AudioStream
var _pool: Array[AudioStreamPlayer] = []
var _next := 0


func _ready() -> void:
	process_mode = Node.PROCESS_MODE_ALWAYS
	AudioServer.set_bus_volume_db(0, linear_to_db(0.5))
	_make_bus(BUS_SFX)
	var music := _make_bus(BUS_MUSIC)
	if music != -1 and AudioServer.get_bus_effect_count(music) == 0:
		var rev := AudioEffectReverb.new()
		rev.room_size = 0.85
		rev.damping = 0.6
		rev.spread = 1.0
		rev.dry = 0.9
		rev.wet = 0.35
		AudioServer.add_bus_effect(music, rev)
		var comp := AudioEffectCompressor.new()
		comp.threshold = -20.0
		comp.ratio = 3.0
		AudioServer.add_bus_effect(music, comp)
	for i in TICK_COUNT:
		_ticks.append(load("res://assets/audio/tick_%d.wav" % i))
	_press = load("res://assets/audio/press.wav")
	for i in POOL_SIZE:
		var p := AudioStreamPlayer.new()
		p.bus = BUS_SFX
		add_child(p)
		_pool.append(p)


## Создаёт шину (если ещё нет) и возвращает её индекс.
func ensure_bus(bus_name: StringName, send: StringName = &"Master") -> int:
	return _make_bus(bus_name, send)


func _make_bus(bus_name: StringName, send: StringName = &"Master") -> int:
	var idx := AudioServer.get_bus_index(bus_name)
	if idx == -1:
		AudioServer.add_bus()
		idx = AudioServer.bus_count - 1
		AudioServer.set_bus_name(idx, bus_name)
		AudioServer.set_bus_send(idx, send)
	return idx


## Щелчок при нажатии (tick(.09, .03) в оригинале).
func press() -> void:
	_play(_press, 0.09 / 0.9)


## Щелчки Гейгера: n штук с разбросом по времени и громкости.
func geiger(n: int = 2) -> void:
	for i in n:
		var delay := i * (0.03 + randf() * 0.06)
		var vol := (0.04 + randf() * 0.03) / 0.9
		var stream: AudioStream = _ticks[randi() % _ticks.size()]
		if delay <= 0.0:
			_play(stream, vol)
		else:
			get_tree().create_timer(delay).timeout.connect(_play.bind(stream, vol))


func _play(stream: AudioStream, linear_volume: float) -> void:
	var p := _pool[_next]
	_next = (_next + 1) % _pool.size()
	p.stream = stream
	p.volume_db = linear_to_db(linear_volume)
	p.play()
