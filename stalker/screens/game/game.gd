extends Node3D
## Прототип локации «Заброшенный блокпост». Вся сцена строится кодом.
## WASD — ходьба, Shift — бег, Space — прыжок, F — фонарь, Esc — курсор/меню.

const TEX := "res://assets/textures/"
var player: CharacterBody3D
var cam: Camera3D
var torch: SpotLight3D
var fire: OmniLight3D
var pause_menu: PauseMenu
var hint: Control
var env: Environment
var sun: DirectionalLight3D
var bars: HudBars
var minimap: Minimap
var health := 100.0
var stamina := 100.0
var _tired := false
var _hurt_wait := 0.0
var _fall := 0.0
var _spawn := Vector3(0.5, 0.05, 8.5)
var _mobile := OS.has_feature("mobile") or OS.has_feature("web_android") or OS.has_feature("web_ios")
var grass_mm: Array[MultiMesh] = []
var grass_mat: ShaderMaterial
var leaves_mm: Array[MultiMesh] = []  # ели
var sky_mat: ShaderMaterial
var tod := 10.0 * 60.0 + 30.0  # игровое время, минуты
var overcast := 0.3  # облачность 0..1 (1 — дождь)
var touch: TouchControls
var use_touch := false
var t := 0.0
var rng := RandomNumberGenerator.new()
var noise_tex: ImageTexture
var mats := {}
var ground_mat: ShaderMaterial
var rain: GPUParticles3D
var tree_pts: Array[Vector2] = []  # для миникарты
var wet := 0.0  # влажность земли: от неё зависят лужи
var raining := false
var precip := 0.0  # сила осадков 0..1
var _snowing := false
var _sky_tod := -99.0
var _sky_oc := -99.0
var tree_mats: Array[BaseMaterial3D] = []
var barrels: Array[RigidBody3D] = []
var precip_mat: ShaderMaterial
var _weather_t := 30.0  # секунд до первого дождя


func _ready() -> void:
	rng.seed = 1986
	use_touch = GameSettings.use_touch()
	noise_tex = _noise()
	_environment()
	_ground()
	_house(Vector3(-11, 0, -9), 0.25)
	_hangar(Vector3(12, 0, -16), -0.35)
	_props()
	_fence()
	_pylons()
	_vegetation()
	_campfire(Vector3(3.5, 0, -3))
	_extras()
	_merge_static()
	_player()
	_rain()
	_hud()
	_apply_graphics()
	_apply_gameplay()
	GameSettings.changed.connect(_apply_gameplay)
	GameSettings.changed.connect(_apply_graphics)


func _noise() -> ImageTexture:
	var n := FastNoiseLite.new()
	n.seed = 7
	n.frequency = 0.012
	n.fractal_octaves = 5
	var img := n.get_seamless_image(512, 512)
	img.generate_mipmaps()
	return ImageTexture.create_from_image(img)


func _mat(name: String, scale := 0.4, metal := 0.0, rough := 0.85, tint := Color.WHITE) -> StandardMaterial3D:
	var key := "%s%s%s%s" % [name, scale, metal, tint]
	if not mats.has(key):
		var m := StandardMaterial3D.new()
		m.albedo_texture = load(TEX + name + "_albedo.jpg")
		m.albedo_color = tint
		m.normal_enabled = true
		m.normal_texture = load(TEX + name + "_normal.png")
		m.metallic = metal
		m.roughness = rough
		m.uv1_triplanar = true
		m.uv1_world_triplanar = true
		m.uv1_scale = Vector3.ONE * scale
		m.texture_filter = BaseMaterial3D.TEXTURE_FILTER_LINEAR_WITH_MIPMAPS_ANISOTROPIC
		mats[key] = m
	return mats[key]


## Для подвижных предметов: текстура привязана к самому предмету, а не к миру.
func _local(src: StandardMaterial3D, key: String) -> StandardMaterial3D:
	if not mats.has(key):
		var m := src.duplicate() as StandardMaterial3D
		m.uv1_world_triplanar = false
		mats[key] = m
	return mats[key]


func _flat(c: Color, rough := 0.9) -> StandardMaterial3D:
	var key := "flat%s%s" % [c, rough]
	if mats.has(key):
		return mats[key]
	var m := StandardMaterial3D.new()
	mats[key] = m
	m.albedo_color = c
	m.roughness = rough
	return m


func _mesh(parent: Node3D, mesh: Mesh, pos: Vector3, mat: Material, rot := Vector3.ZERO) -> MeshInstance3D:
	var mi := MeshInstance3D.new()
	mi.mesh = mesh
	mi.material_override = mat
	mi.position = pos
	mi.rotation = rot
	parent.add_child(mi)
	return mi


func _collide(mi: Node3D, shape: Shape3D) -> void:
	var body := StaticBody3D.new()
	var cs := CollisionShape3D.new()
	cs.shape = shape
	body.add_child(cs)
	mi.add_child(body)


func _box(parent: Node3D, size: Vector3, pos: Vector3, mat: Material, solid := true, rot := Vector3.ZERO) -> MeshInstance3D:
	var m := BoxMesh.new()
	m.size = size
	var mi := _mesh(parent, m, pos, mat, rot)
	if solid:
		var s := BoxShape3D.new()
		s.size = size
		_collide(mi, s)
	return mi


func _cyl(parent: Node3D, r: float, h: float, pos: Vector3, mat: Material, rot := Vector3.ZERO, solid := false) -> MeshInstance3D:
	var m := CylinderMesh.new()
	m.top_radius = r
	m.bottom_radius = r
	m.height = h
	m.radial_segments = 20
	var mi := _mesh(parent, m, pos, mat, rot)
	if solid:
		var s := CylinderShape3D.new()
		s.radius = r
		s.height = h
		_collide(mi, s)
	return mi


func _beam(parent: Node3D, a: Vector3, b: Vector3, r: float, mat: Material) -> void:
	var mi := _cyl(parent, r, a.distance_to(b), (a + b) * 0.5, mat)
	(mi.mesh as CylinderMesh).radial_segments = 5
	mi.quaternion = Quaternion(Vector3.UP, (b - a).normalized())


func _environment() -> void:
	sky_mat = ShaderMaterial.new()
	sky_mat.shader = load("res://shaders/sky.gdshader")
	sky_mat.set_shader_parameter("noise", noise_tex)
	var sky := Sky.new()
	sky.sky_material = sky_mat
	var e := Environment.new()
	e.background_mode = Environment.BG_SKY
	e.sky = sky
	e.ambient_light_source = Environment.AMBIENT_SOURCE_COLOR  # цвет считается из времени и погоды, не мерцает
	e.ambient_light_energy = 1.0
	e.reflected_light_source = Environment.REFLECTION_SOURCE_SKY
	e.tonemap_mode = Environment.TONE_MAPPER_ACES
	e.tonemap_exposure = 0.78
	e.tonemap_white = 4.0
	e.fog_enabled = true
	e.fog_light_color = Color(0.42, 0.43, 0.4)
	e.fog_density = 0.0045
	e.fog_sky_affect = 0.15
	e.glow_enabled = true
	e.glow_intensity = 0.5
	e.ssao_enabled = true
	e.ssao_intensity = 2.5
	e.ssil_enabled = true
	e.ssr_enabled = true
	e.volumetric_fog_enabled = true
	e.volumetric_fog_density = 0.003
	e.adjustment_enabled = true
	e.adjustment_saturation = 0.9
	e.adjustment_contrast = 1.08
	var we := WorldEnvironment.new()
	we.environment = e
	add_child(we)
	env = e
	# карта отражений обновляется по частям (без мерцания и дёшево)
	sky.process_mode = Sky.PROCESS_MODE_INCREMENTAL
	sky.radiance_size = Sky.RADIANCE_SIZE_64 if _mobile else Sky.RADIANCE_SIZE_128
	sun = DirectionalLight3D.new()
	sun.rotation_degrees = Vector3(-24, -142, 0)
	sun.light_color = Color(1.0, 0.82, 0.6)
	sun.light_energy = 1.5
	sun.shadow_enabled = true
	sun.directional_shadow_blend_splits = true
	add_child(sun)
	_sky_update(0.0, true)


func _ground() -> void:
	var m := ShaderMaterial.new()
	m.shader = load("res://shaders/ground.gdshader")
	m.set_shader_parameter("concrete_a", load(TEX + "concrete_albedo.jpg"))
	m.set_shader_parameter("concrete_n", load(TEX + "concrete_normal.png"))
	m.set_shader_parameter("noise", noise_tex)
	ground_mat = m
	var plane := PlaneMesh.new()
	plane.size = Vector2(240, 240)
	var mi := _mesh(self, plane, Vector3.ZERO, m)
	var s := BoxShape3D.new()
	s.size = Vector3(240, 1, 240)
	var body := StaticBody3D.new()
	var cs := CollisionShape3D.new()
	cs.shape = s
	cs.position.y = -0.5
	body.add_child(cs)
	mi.add_child(body)


func _group(pos: Vector3, yaw: float) -> Node3D:
	var n := Node3D.new()
	n.position = pos
	n.rotation.y = yaw
	add_child(n)
	return n


func _gable(parent: Node3D, w: float, d: float, y: float, rise: float, mat: Material, wall: Material) -> void:
	var a := atan2(rise, w * 0.5)
	var l := Vector2(w * 0.5, rise).length() + 0.45
	for s in [-1.0, 1.0]:
		_box(parent, Vector3(l, 0.08, d + 0.7), Vector3(s * w * 0.25, y + rise * 0.5, 0), mat, false, Vector3(0, 0, -s * a))
		var p := PrismMesh.new()
		p.size = Vector3(w, rise, 0.25)
		_mesh(parent, p, Vector3(0, y + rise * 0.5 - 0.06, s * (d * 0.5 - 0.125)), wall)


func _house(pos: Vector3, yaw: float) -> void:
	var g := _group(pos, yaw)
	var wall := _mat("concrete", 0.35, 0.0, 0.95, Color(0.72, 0.69, 0.62))
	var dark := _flat(Color(0.015, 0.015, 0.012), 0.3)
	var wood := _flat(Color(0.09, 0.06, 0.035))
	# передняя стена с дверным проёмом
	_box(g, Vector3(2.9, 3, 0.25), Vector3(-2.05, 1.5, 3), wall)
	_box(g, Vector3(2.9, 3, 0.25), Vector3(2.05, 1.5, 3), wall)
	_box(g, Vector3(1.2, 0.7, 0.25), Vector3(0, 2.65, 3), wall)
	_box(g, Vector3(7, 3, 0.25), Vector3(0, 1.5, -3), wall)
	_box(g, Vector3(0.25, 3, 6), Vector3(-3.38, 1.5, 0), wall)
	_box(g, Vector3(0.25, 3, 6), Vector3(3.38, 1.5, 0), wall)
	for x in [-2.0, 2.0]:
		_box(g, Vector3(1.1, 1.1, 0.04), Vector3(x, 1.6, 3.14), dark, false)
		for dx in [-0.57, 0.0, 0.57]:
			_box(g, Vector3(0.07, 1.15, 0.08), Vector3(x + dx, 1.6, 3.17), wood, false)
		for dy in [-0.55, 0.55]:
			_box(g, Vector3(1.25, 0.08, 0.12), Vector3(x, 1.6 + dy, 3.17), wood, false)
	_box(g, Vector3(1.1, 2.25, 0.07), Vector3(-0.85, 1.13, 3.5), _mat("rust", 0.8, 0.4, 0.7), true, Vector3(0, 1.1, 0))
	_box(g, Vector3(7.1, 0.35, 6.1), Vector3(0, 0.1, 0), _mat("concrete", 0.5, 0, 0.9, Color(0.4, 0.4, 0.38)))
	_gable(g, 7.2, 6.2, 3.0, 1.6, _mat("corrugated", 0.45, 0.35, 0.6), wall)


func _hangar(pos: Vector3, yaw: float) -> void:
	var g := _group(pos, yaw)
	var sheet := _mat("plates", 0.3, 0.45, 0.65)
	_box(g, Vector3(10, 4.2, 0.2), Vector3(0, 2.1, -5), sheet)
	for s in [-1.0, 1.0]:
		_box(g, Vector3(0.2, 4.2, 10), Vector3(s * 5, 2.1, 0), sheet)
		_box(g, Vector3(2.6, 4.2, 0.2), Vector3(s * 3.7, 2.1, 5), sheet)
		for z in [-5.0, 0.0, 5.0]:
			_box(g, Vector3(0.3, 4.3, 0.3), Vector3(s * 5.1, 2.15, z), _mat("rust", 0.6, 0.5, 0.6), false)
	_box(g, Vector3(10, 0.9, 0.2), Vector3(0, 3.75, 5), sheet)
	_box(g, Vector3(2.5, 3.3, 0.1), Vector3(-3.0, 1.65, 5.2), _mat("panels", 0.5, 0.6, 0.45, Color(0.7, 0.75, 0.68)))
	_gable(g, 10.4, 10.2, 4.2, 1.8, _mat("corrugated", 0.35, 0.35, 0.6), sheet)


func _props() -> void:
	var rust := _mat("rust", 0.9, 0.5, 0.6)
	var barrel_mat := _local(rust, "local_barrel")
	var steel := _mat("panels", 0.6, 0.6, 0.45, Color(0.55, 0.62, 0.5))
	for p in [Vector3(5.5, 0, -7), Vector3(6.4, 0, -7.4), Vector3(5.8, 0, -8.1), Vector3(-6, 0, -2.5)]:
		_barrel(p + Vector3(0, 0.6, 0), Vector3.ZERO, barrel_mat)
	_barrel(Vector3(-4.8, 0.42, -1.6), Vector3(0, 0.7, PI / 2), barrel_mat)
	# контейнер
	var c := _group(Vector3(-9, 0, 5), 1.25)
	_box(c, Vector3(5.5, 2.4, 2.4), Vector3(0, 1.2, 0), _mat("corrugated", 0.7, 0.4, 0.6, Color(0.55, 0.68, 0.62)))
	for x in [-2.75, 2.75]:
		for z in [-1.2, 1.2]:
			_box(c, Vector3(0.16, 2.5, 0.16), Vector3(x, 1.25, z), rust, false)
	for d in [[Vector3(7.5, 0.45, -2), 0.9, 0.2], [Vector3(8.4, 0.35, -1.2), 0.7, -0.4], [Vector3(7.6, 1.25, -2), 0.7, 0.6]]:
		var cube := BoxShape3D.new()
		cube.size = Vector3.ONE * d[1]
		var crate := _body(d[0], Vector3(0, d[2], 0), cube, 40.0 * d[1])
		_box(crate, cube.size, Vector3.ZERO, _local(steel, "local_crate"), false)
	# бетонные плиты и блоки у въезда
	var con := _mat("concrete", 0.6, 0, 0.9, Color(0.65, 0.64, 0.6))
	for i in 4:
		_box(self, Vector3(2.2, 0.8, 0.6), Vector3(-2.6 if i % 2 == 0 else 2.4, 0.4, -12.0 - i * 2.2), con, true, Vector3(0, rng.randf_range(-0.3, 0.3), 0))
	var stone := _mat("stone", 0.5, 0, 0.9, Color(0.5, 0.5, 0.46))
	_box(self, Vector3(1.6, 0.06, 7), Vector3(-8.6, 0.03, -2.5), stone, false, Vector3(0, 0.25, 0))


func _body(pos: Vector3, rot: Vector3, shape: Shape3D, mass: float) -> RigidBody3D:
	var b := RigidBody3D.new()
	b.position = pos
	b.rotation = rot
	b.mass = mass
	b.continuous_cd = true
	b.angular_damp = 2.5
	b.linear_damp = 0.3
	var pm := PhysicsMaterial.new()
	pm.friction = 0.85
	pm.bounce = 0.0
	b.physics_material_override = pm
	var cs := CollisionShape3D.new()
	cs.shape = shape
	b.add_child(cs)
	add_child(b)
	return b


func _barrel(pos: Vector3, rot: Vector3, mat: Material) -> void:
	var s := CylinderShape3D.new()
	s.radius = 0.4
	s.height = 1.15
	var b := _body(pos, rot, s, 35.0)
	_cyl(b, 0.38, 1.15, Vector3.ZERO, mat)
	for y in [-0.52, -0.18, 0.18, 0.54]:
		_cyl(b, 0.4, 0.05, Vector3(0, y, 0), mat)
	barrels.append(b)


func _push_bodies(wish: Vector3) -> void:
	var power := float(GameSettings.get_value("push_force"))
	for i in player.get_slide_collision_count():
		var c := player.get_slide_collision(i)
		var b := c.get_collider() as RigidBody3D
		if b == null:
			continue
		var n := -c.get_normal()
		n.y = 0.0
		n = n.normalized()
		var dv := wish.dot(n) * 0.8 - b.linear_velocity.dot(n)
		if dv > 0.0:
			var at := c.get_position() - b.global_position
			at *= 0.15  # почти в центр: предмет едет, а не крутится
			at.y = 0.0
			b.apply_impulse(n * dv * minf(b.mass, 35.0) * 0.25 * power, at)


func _fence() -> void:
	var sheet := _mat("corrugated", 0.5, 0.35, 0.65, Color(0.8, 0.8, 0.8))
	var post := _mat("rust", 1.0, 0.5, 0.6)
	for side in [[Vector3(-22, 0, -24), Vector3.RIGHT, 0.0], [Vector3(-22, 0, -24), Vector3.BACK, PI / 2], [Vector3(22, 0, -24), Vector3.BACK, PI / 2]]:
		for i in 20:
			var p: Vector3 = side[0] + side[1] * (i * 2.25 + 1.1)
			if (side[2] == 0.0 and absf(p.x) < 3.5) or rng.randf() < 0.08:
				continue
			_box(self, Vector3(2.2, 2.3, 0.07), p + Vector3(0, 1.15, 0), sheet, true, Vector3(0, side[2], rng.randf_range(-0.04, 0.04)))
			_cyl(self, 0.06, 2.6, p - side[1] * 1.12 + Vector3(0, 1.3, 0), post)


func _pylons() -> void:
	var m := _mat("rust", 1.5, 0.5, 0.6, Color(0.45, 0.4, 0.38))
	var tops: Array[Vector3] = []
	for base in [Vector3(-20, 0, -45), Vector3(6, 0, -55), Vector3(32, 0, -48)]:
		var h := 22.0
		for i in 6:
			var y0 := h * i / 6.0
			var y1 := h * (i + 1) / 6.0
			var r0 := lerpf(2.4, 0.6, i / 6.0)
			var r1 := lerpf(2.4, 0.6, (i + 1) / 6.0)
			var c := [Vector2(-1, -1), Vector2(1, -1), Vector2(1, 1), Vector2(-1, 1)]
			for k in 4:
				var a: Vector2 = c[k]
				var b: Vector2 = c[(k + 1) % 4]
				var a0: Vector3 = base + Vector3(a.x * r0, y0, a.y * r0)
				var a1: Vector3 = base + Vector3(a.x * r1, y1, a.y * r1)
				var b1: Vector3 = base + Vector3(b.x * r1, y1, b.y * r1)
				_beam(self, a0, a1, 0.09, m)
				_beam(self, a0, b1, 0.045, m)
				_beam(self, a1, b1, 0.045, m)
		_beam(self, base + Vector3(-3, h, 0), base + Vector3(3, h, 0), 0.1, m)
		tops.append(base + Vector3(0, h, 0))
	var wire := _flat(Color(0.02, 0.02, 0.02))
	for i in tops.size() - 1:
		for off in [-2.8, 2.8]:
			var prev: Vector3 = tops[i] + Vector3(off, 0, 0)
			for s in range(1, 13):
				var f := s / 12.0
				var next: Vector3 = (tops[i] as Vector3).lerp(tops[i + 1], f) + Vector3(off, -sin(f * PI) * 2.0, 0)
				_beam(self, prev, next, 0.025, wire)
				prev = next


## Текстуры листвы и травы рисуются в память.
func _plant_tex(grass: bool) -> ImageTexture:
	var img := Image.create(256, 256, false, Image.FORMAT_RGBA8)
	img.fill(Color(0.25, 0.28, 0.1, 0) if not grass else Color(0.4, 0.36, 0.17, 0))
	if grass:
		for i in 70:
			var x := rng.randf_range(20, 236)
			var h := rng.randf_range(90, 250)
			var lean := rng.randf_range(-45, 45)
			var col := Color(0.2, 0.24, 0.08).lerp(Color(0.62, 0.52, 0.26), rng.randf())
			for y in int(h):
				var f := y / h
				var px := int(x + lean * f * f)
				var w := int(ceil(3.5 * (1.0 - f)))
				img.fill_rect(Rect2i(px, 255 - y, maxi(w, 1), 1), col)
	else:
		for i in 650:
			var a := rng.randf() * TAU
			var r := sqrt(rng.randf()) * 115.0
			var c := Vector2(128, 128) + Vector2(cos(a), sin(a)) * r
			var col := Color(0.13, 0.19, 0.05).lerp(Color(0.5, 0.45, 0.13), rng.randf() * rng.randf())
			var rx := rng.randf_range(4, 9)
			for y in range(-4, 5):
				var half := int(rx * sqrt(1.0 - (y * y) / 17.0))
				img.fill_rect(Rect2i(int(c.x) - half, int(c.y) + y, half * 2, 1), col)
	img.generate_mipmaps()
	return ImageTexture.create_from_image(img)


func _plant_mat(tex: Texture2D, sway: float) -> ShaderMaterial:
	var m := ShaderMaterial.new()
	m.shader = load("res://shaders/foliage.gdshader")
	m.set_shader_parameter("tex", tex)
	m.set_shader_parameter("sway", sway)
	return m


func _scatter(mesh: Mesh, mat: Material, xf: Array[Transform3D], shadows: bool, group := 1, far := 0.0) -> Array[MultiMesh]:
	# перемешиваем группами, чтобы снижение густоты прореживало всю карту равномерно
	var mix := RandomNumberGenerator.new()
	mix.seed = 42
	@warning_ignore("integer_division")
	for i in range(xf.size() / group - 1, 0, -1):
		var j := mix.randi_range(0, i)
		for k in group:
			var tmp := xf[i * group + k]
			xf[i * group + k] = xf[j * group + k]
			xf[j * group + k] = tmp
	# участки по 16/40 м: то, что за спиной или далеко, не рисуется
	var cell := 16.0 if far > 0.0 else 40.0
	var chunks := {}
	for i in range(0, xf.size(), group):
		var o := xf[i].origin
		var key := Vector2i(floori(o.x / cell), floori(o.z / cell))
		if not chunks.has(key):
			chunks[key] = []
		for k in group:
			chunks[key].append(xf[i + k])
	var out: Array[MultiMesh] = []
	for key in chunks:
		var list: Array = chunks[key]
		var center := Vector3((key.x + 0.5) * cell, 0, (key.y + 0.5) * cell)
		var mm := MultiMesh.new()
		mm.transform_format = MultiMesh.TRANSFORM_3D
		mm.use_colors = true
		mm.mesh = mesh
		mm.instance_count = list.size()
		for i in list.size():
			var tr: Transform3D = list[i]
			tr.origin -= center
			mm.set_instance_transform(i, tr)
			var v := rng.randf_range(0.7, 1.15)
			mm.set_instance_color(i, Color(v, v, v * 0.95))
		var mi := MultiMeshInstance3D.new()
		mi.multimesh = mm
		mi.position = center
		if mat:
			mi.material_override = mat
		if not shadows:
			mi.cast_shadow = GeometryInstance3D.SHADOW_CASTING_SETTING_OFF
		if far > 0.0:
			mi.visibility_range_end = far + cell
		add_child(mi)
		out.append(mm)
	return out


func _blocked(p: Vector2) -> bool:
	return absf(p.x) < 3.2 or p.distance_to(Vector2(9, 7)) < 3.5 or p.distance_to(Vector2(-15, 13)) < 4.5 or (p * Vector2(1, 0.8)).length() < 10.0 \
		or p.distance_to(Vector2(-11, -9)) < 5.5 or p.distance_to(Vector2(12, -16)) < 8.0 \
		or p.distance_to(Vector2(-9, 5)) < 3.5


func _vegetation() -> void:
	var quad := QuadMesh.new()
	quad.size = Vector2.ONE
	quad.center_offset = Vector3(0, 0.5, 0)
	var grass: Array[Transform3D] = []
	while grass.size() < (6000 if OS.has_feature("mobile") else 17000):
		var p := Vector2(rng.randf_range(-24, 24), rng.randf_range(-28, 22))
		if _blocked(p) and rng.randf() > 0.09:
			continue
		var s := rng.randf_range(0.35, 0.95)
		var yaw := rng.randf() * PI
		for k in 2:
			grass.append(Transform3D(Basis(Vector3.UP, yaw + k * PI / 2).scaled(Vector3(s, s, s)), Vector3(p.x, -0.02, p.y)))
	grass_mat = _plant_mat(_plant_tex(true), 0.1)
	grass_mm = _scatter(quad, grass_mat, grass, false, 2, 44.0)
	var spruce := _tree_mesh()
	if spruce:
		var firs: Array[Transform3D] = []
		var trees := 0
		while trees < 85:
			var p := Vector2(rng.randf_range(-60, 60), rng.randf_range(-75, 40))
			if (absf(p.x) < 20 and p.y > -23 and p.y < 24) or absf(p.x) < 6:
				continue
			trees += 1
			tree_pts.append(p)
			var s := rng.randf_range(10.0, 17.0) / 30.0  # модель высотой ~30 м
			var basis := Basis(Vector3.UP, rng.randf() * TAU).scaled(Vector3(s, s, s))
			firs.append(Transform3D(basis, Vector3(p.x, -6.8 * s, p.y)))  # голый ствол под землёй
			var body := StaticBody3D.new()
			var cs := CollisionShape3D.new()
			var cyl := CylinderShape3D.new()
			cyl.radius = 0.35
			cyl.height = 3.0
			cs.shape = cyl
			body.position = Vector3(p.x, 1.5, p.y)
			body.add_child(cs)
			add_child(body)
		leaves_mm = _scatter(spruce, null, firs, not _mobile)


## Ель из assets/models/Spruce01_LOD0.glb (материалы берутся из самой модели).
func _tree_mesh() -> Mesh:
	var ps := load("res://assets/models/Spruce01_LOD0.glb") as PackedScene
	if ps == null:
		push_warning("Spruce01_LOD0.glb не импортирован — открой проект в редакторе Godot")
		return null
	var root := ps.instantiate()
	var mi: MeshInstance3D = root as MeshInstance3D
	if mi == null:
		var found := root.find_children("*", "MeshInstance3D", true, false)
		mi = found[0] if found.size() > 0 else null
	var m: Mesh = mi.mesh if mi else null
	if m:
		for i in m.get_surface_count():
			var mat := m.surface_get_material(i) as BaseMaterial3D
			if mat:
				if mat.transparency != BaseMaterial3D.TRANSPARENCY_DISABLED:
					mat.transparency = BaseMaterial3D.TRANSPARENCY_ALPHA_SCISSOR
					mat.alpha_antialiasing_mode = BaseMaterial3D.ALPHA_ANTIALIASING_ALPHA_TO_COVERAGE
				tree_mats.append(mat)
	root.free()
	return m


func _campfire(pos: Vector3) -> void:
	var stone := _mat("stone", 1.5, 0, 0.9, Color(0.4, 0.38, 0.36))
	for i in 9:
		var a := TAU * i / 9.0
		_box(self, Vector3(0.24, 0.17, 0.2), pos + Vector3(cos(a) * 0.55, 0.08, sin(a) * 0.55), stone, false, Vector3(0.2, -a, 0))
	for i in 4:
		_cyl(self, 0.07, 0.85, pos + Vector3(0, 0.13, 0), _flat(Color(0.045, 0.025, 0.012)), Vector3(0, i * PI / 4, PI / 2 - 0.12))
	var fm := StandardMaterial3D.new()
	fm.shading_mode = BaseMaterial3D.SHADING_MODE_UNSHADED
	fm.blend_mode = BaseMaterial3D.BLEND_MODE_ADD
	fm.transparency = BaseMaterial3D.TRANSPARENCY_ALPHA
	fm.billboard_mode = BaseMaterial3D.BILLBOARD_PARTICLES
	fm.vertex_color_use_as_albedo = true
	var gr := Gradient.new()
	gr.colors = PackedColorArray([Color(1, 1, 1, 1), Color(1, 1, 1, 0)])
	var gt := GradientTexture2D.new()
	gt.gradient = gr
	gt.fill = GradientTexture2D.FILL_RADIAL
	gt.fill_from = Vector2(0.5, 0.5)
	gt.fill_to = Vector2(0.5, 0.0)
	fm.albedo_texture = gt
	var q := QuadMesh.new()
	q.size = Vector2(0.45, 0.6)
	q.material = fm
	var p := CPUParticles3D.new()
	p.mesh = q
	p.amount = 34
	p.lifetime = 0.8
	p.preprocess = 1.0
	p.emission_shape = CPUParticles3D.EMISSION_SHAPE_SPHERE
	p.emission_sphere_radius = 0.2
	p.direction = Vector3.UP
	p.spread = 8.0
	p.gravity = Vector3(0, 1.2, 0)
	p.initial_velocity_min = 0.4
	p.initial_velocity_max = 0.9
	var ramp := Gradient.new()
	ramp.offsets = PackedFloat32Array([0.0, 0.45, 1.0])
	ramp.colors = PackedColorArray([Color(1, 0.7, 0.25, 0.8), Color(0.9, 0.25, 0.04, 0.55), Color(0.2, 0.03, 0.0, 0.0)])
	p.color_ramp = ramp
	p.position = pos + Vector3(0, 0.25, 0)
	add_child(p)
	fire = OmniLight3D.new()
	fire.position = pos + Vector3(0, 0.8, 0)
	fire.light_color = Color(1.0, 0.45, 0.14)
	fire.omni_range = 9.0
	fire.shadow_enabled = true
	add_child(fire)


## Дополнения карты: вышка, грузовик, развалины, мешки, трубы, покрышки и границы.
func _extras() -> void:
	var rust := _mat("rust", 0.9, 0.5, 0.6)
	var con := _mat("concrete", 0.5, 0, 0.95, Color(0.6, 0.58, 0.53))
	var wood := _flat(Color(0.09, 0.06, 0.035))
	var rubber := _flat(Color(0.02, 0.02, 0.02))
	var sack := _flat(Color(0.19, 0.16, 0.09))
	var green := _mat("panels", 0.5, 0.5, 0.55, Color(0.33, 0.4, 0.26))
	# вышка
	var w := _group(Vector3(-17, 0, -19), 0.3)
	for x in [-1.4, 1.4]:
		for z in [-1.4, 1.4]:
			_box(w, Vector3(0.18, 6, 0.18), Vector3(x, 3, z), wood)
		_beam(w, Vector3(x, 0.3, -1.4), Vector3(x, 5.5, 1.4), 0.05, wood)
		_box(w, Vector3(0.08, 0.9, 3), Vector3(x * 1.05, 6.55, 0), wood, false)
		_box(w, Vector3(3, 0.9, 0.08), Vector3(0, 6.55, x * 1.05), wood, false)
		for z in [-1.4, 1.4]:
			_box(w, Vector3(0.1, 2, 0.1), Vector3(x, 7.1, z), wood, false)
	_box(w, Vector3(3.2, 0.15, 3.2), Vector3(0, 6, 0), wood)
	_gable(w, 3.4, 3.4, 8.1, 0.8, _mat("corrugated", 0.5, 0.35, 0.6), wood)
	# брошенный грузовик
	var t2 := _group(Vector3(9, 0, 7), -0.6)
	_box(t2, Vector3(2.3, 1.5, 1.7), Vector3(0, 1.55, -2.1), green)
	_box(t2, Vector3(1.9, 0.55, 0.05), Vector3(0, 1.95, -2.97), rubber, false)
	_box(t2, Vector3(2.4, 0.3, 5.4), Vector3(0, 0.75, -0.2), rust)
	for x in [-1.2, 1.2]:
		_box(t2, Vector3(0.1, 0.8, 3.2), Vector3(x, 1.3, 0.9), green)
		for z in [-2.1, 0.5, 1.8]:
			_cyl(t2, 0.55, 0.4, Vector3(x, 0.55, z), rubber, Vector3(0, 0, PI / 2))
	# развалины
	var r := _group(Vector3(-15, 0, 13), 0.15)
	for d in [[-3.0, 2.6], [-1.8, 1.9], [-0.6, 1.1], [1.8, 0.7], [3.0, 2.2]]:
		_box(r, Vector3(1.2, d[1], 0.3), Vector3(d[0], d[1] * 0.5, -2.5), con)
		_box(r, Vector3(0.3, d[1] * 0.8, 1.2), Vector3(-3.5, d[1] * 0.4, d[0] * 0.7), con)
	for i in 14:
		_box(r, Vector3(rng.randf_range(0.2, 0.6), 0.2, rng.randf_range(0.2, 0.5)), Vector3(rng.randf_range(-3, 3), 0.1, rng.randf_range(-2, 2)), con, false, Vector3(0, rng.randf() * PI, 0.2))
	# мешки с песком у въезда
	for side in [-1.0, 1.0]:
		for row in 3:
			for i in 4 - row:
				_box(self, Vector3(0.78, 0.27, 0.45), Vector3(side * (3.6 + i * 0.8 + row * 0.4), 0.14 + row * 0.27, -9.5), sack)
	# трубы и покрышки
	for p in [Vector3(16, 0.6, 2), Vector3(17.3, 0.6, 2), Vector3(16.65, 1.7, 2)]:
		_cyl(self, 0.62, 6.0, p, rust, Vector3(PI / 2, 0, 0), true)
	for i in 5:
		_cyl(self, 0.45, 0.24, Vector3(13.5, 0.12 + i * 0.24, 12), rubber, Vector3.ZERO, true)
	# невидимые границы: нельзя уйти за край мира
	for d in [[Vector3(0, 3, -80), Vector3(132, 6, 1)], [Vector3(0, 3, 45), Vector3(132, 6, 1)], [Vector3(-65, 3, -17), Vector3(1, 6, 126)], [Vector3(65, 3, -17), Vector3(1, 6, 126)]]:
		var s := BoxShape3D.new()
		s.size = d[1]
		var wall := Node3D.new()
		wall.position = d[0]
		add_child(wall)
		_collide(wall, s)


## Склеивает неподвижные меши по материалу и участкам 30 м: в разы меньше draw call.
func _merge_static() -> void:
	var groups := {}
	for node in find_children("*", "MeshInstance3D", true, false):
		var mi := node as MeshInstance3D
		if not mi.material_override is StandardMaterial3D or mi.get_parent() is RigidBody3D:
			continue
		var p := mi.global_position
		var key := [mi.material_override, floori(p.x / 30.0), floori(p.z / 30.0)]
		if not groups.has(key):
			groups[key] = []
		groups[key].append(mi)
	for key in groups:
		var st := SurfaceTool.new()
		for mi: MeshInstance3D in groups[key]:
			st.append_from(mi.mesh, 0, mi.global_transform)
		var merged := MeshInstance3D.new()
		merged.mesh = st.commit()
		merged.material_override = key[0]
		for mi: MeshInstance3D in groups[key]:
			for body in mi.get_children():
				body.reparent(self)
			mi.free()
		add_child(merged)


func _player() -> void:
	player = CharacterBody3D.new()
	player.position = Vector3(0.5, 0.05, 8.5)
	var cs := CollisionShape3D.new()
	var cap := CapsuleShape3D.new()
	cap.radius = 0.35
	cap.height = 1.8
	cs.shape = cap
	cs.position.y = 0.9
	player.add_child(cs)
	cam = Camera3D.new()
	cam.position.y = 1.65
	cam.fov = 72.0
	cam.near = 0.1
	player.add_child(cam)
	torch = SpotLight3D.new()
	torch.spot_range = 25.0
	torch.spot_angle = 26.0
	torch.light_energy = 3.0
	torch.shadow_enabled = true
	torch.visible = false
	cam.add_child(torch)
	add_child(player)


func _hud() -> void:
	RadiationCursor.visible = false
	Input.mouse_mode = Input.MOUSE_MODE_VISIBLE if use_touch else Input.MOUSE_MODE_CAPTURED
	var layer := CanvasLayer.new()
	add_child(layer)
	var rect := ColorRect.new()
	rect.set_anchors_preset(Control.PRESET_FULL_RECT)
	rect.mouse_filter = Control.MOUSE_FILTER_IGNORE
	var sh := Shader.new()
	sh.code = "shader_type canvas_item;\nvoid fragment(){ vec2 d=UV-0.5; float g=fract(sin(dot(UV,vec2(12.98,78.23)))*43758.5)-0.5; COLOR=vec4(vec3(0.0),smoothstep(0.25,0.8,length(d))*0.6+abs(g)*0.012); }"
	var sm := ShaderMaterial.new()
	sm.shader = sh
	rect.material = sm
	layer.add_child(rect)
	var plate := PanelContainer.new()
	plate.add_theme_stylebox_override("panel", UiKit.skin("inset", 6.0, 10.0))
	plate.position = Vector2(260, 20)
	plate.add_child(UiKit.label("WASD — ходьба   Shift — бег   Space — прыжок   F — фонарь   Esc — пауза   R — дождь   T — +2 часа", 14, UiKit.COL_TITLE, UiKit.FONT_MED))
	plate.visible = not use_touch
	hint = plate
	layer.add_child(plate)
	bars = HudBars.new()
	layer.add_child(bars)
	minimap = Minimap.new()
	minimap.player = player
	minimap.trees = tree_pts
	minimap.barrels = barrels
	minimap.tree_tex = _plant_tex(false)
	minimap.marks = [
		{"pos": fire.position, "color": UiKit.COL_AMBER},
		{"pos": _spawn, "color": UiKit.COL_GREEN},
	]
	layer.add_child(minimap)
	if use_touch:
		minimap.scale = Vector2.ONE * 0.85
		bars.phone = true
		touch = TouchControls.new()
		touch.look.connect(_look)
		touch.torch_pressed.connect(func() -> void: torch.visible = not torch.visible)
		touch.pause_pressed.connect(_toggle_pause)
		layer.add_child(touch)
	pause_menu = PauseMenu.new()
	pause_menu.visible = false
	pause_menu.resume_requested.connect(_toggle_pause)
	pause_menu.menu_requested.connect(func() -> void:
		get_tree().paused = false
		get_tree().change_scene_to_file("res://screens/main_menu/main_menu.tscn"))
	layer.add_child(pause_menu)


func _apply_graphics() -> void:
	var g := GameSettings.values
	var compat := GameSettings.is_compat()
	env.ssao_enabled = int(g.ssao) > 0 and not compat
	env.ssil_enabled = bool(g.ssil) and not compat
	env.ssr_enabled = bool(g.ssr) and not compat
	env.volumetric_fog_enabled = int(g.vol_fog) > 0 and not compat
	env.glow_enabled = g.glow
	env.fog_enabled = g.fog
	env.adjustment_brightness = g.brightness
	env.adjustment_contrast = g.contrast
	env.adjustment_saturation = g.saturation
	var on := int(g.shadows) > 0
	sun.shadow_enabled = on
	sun.directional_shadow_max_distance = g.shadow_dist
	fire.shadow_enabled = on and g.local_shadows
	torch.shadow_enabled = on and g.local_shadows
	cam.fov = g.fov
	cam.far = g.view_dist
	for mm in grass_mm:
		mm.visible_instance_count = int(mm.instance_count * float(g.grass) / 2.0) * 2
	for mm in leaves_mm:
		mm.visible_instance_count = ceili(mm.instance_count * float(g.foliage))


func _exit_tree() -> void:
	get_tree().paused = false
	RadiationCursor.visible = true
	Input.mouse_mode = Input.MOUSE_MODE_HIDDEN


func _rain() -> void:
	rain = GPUParticles3D.new()
	rain.amount = 150 if _mobile else 600
	rain.lifetime = 0.7
	rain.visibility_aabb = AABB(Vector3(-14, -10, -14), Vector3(28, 20, 28))
	rain.position = Vector3(0, 9, 0)
	var pm := ParticleProcessMaterial.new()
	pm.emission_shape = ParticleProcessMaterial.EMISSION_SHAPE_BOX
	pm.emission_box_extents = Vector3(12, 0.5, 12)
	pm.direction = Vector3(0, -1, 0)
	pm.spread = 1.0
	pm.initial_velocity_min = 17.0
	pm.initial_velocity_max = 21.0
	pm.gravity = Vector3.ZERO
	rain.process_material = pm
	var streak := BoxMesh.new()
	streak.size = Vector3(0.01, 0.45, 0.01)
	precip_mat = ShaderMaterial.new()
	precip_mat.shader = load("res://shaders/precip.gdshader")
	streak.material = precip_mat
	rain.draw_pass_1 = streak
	rain.emitting = false
	var at := PackedVector4Array()
	var sz := PackedVector4Array()
	for r in [[-11.0, -9.0, 0.25, 3.6, 3.45, 3.0, 1.6], [12.0, -16.0, -0.35, 5.2, 5.45, 4.2, 1.8], [-9.0, 5.0, 1.25, 2.75, 1.2, 2.45, 0.0]]:
		at.append(Vector4(r[0], r[1], cos(r[2]), sin(r[2])))
		sz.append(Vector4(r[3], r[4], r[5], r[6]))
	for m in [precip_mat, ground_mat]:
		m.set_shader_parameter("roof_at", at)
		m.set_shader_parameter("roof_sz", sz)
	player.add_child(rain)


func _set_snow(on: bool) -> void:
	_snowing = on
	var pm := rain.process_material as ParticleProcessMaterial
	var mesh := rain.draw_pass_1 as BoxMesh
	mesh.size = Vector3.ONE * 0.025 if on else Vector3(0.01, 0.45, 0.01)
	pm.initial_velocity_min = 1.5 if on else 17.0
	pm.initial_velocity_max = 2.5 if on else 21.0
	pm.spread = 25.0 if on else 1.0
	rain.lifetime = 5.0 if on else 0.7
	rain.amount = (700 if _mobile else 3000) if on else (300 if _mobile else 1200)
	precip_mat.set_shader_parameter("color", Color(0.95, 0.97, 1.0, 0.8) if on else Color(0.72, 0.76, 0.82, 0.35))


# погода: [облачность, осадки, туман]
const WEATHER := [[0.3, 0.0, 1.0], [0.1, 0.0, 0.5], [0.7, 0.0, 1.2], [1.0, 0.4, 1.5], [1.0, 1.0, 2.2], [0.8, 0.0, 7.0], [0.85, 0.35, 1.6], [1.0, 1.0, 4.5]]


func _weather_id() -> int:
	var id := int(GameSettings.get_value("weather"))
	if id != 0:
		return id
	if not raining:
		return 0
	return 6 if int(GameSettings.get_value("season")) == 2 else 3


## Плавный переход к выбранной погоде; лужи и намокание — от дождя.
func _weather(delta: float) -> void:
	_weather_t -= delta
	if _weather_t <= 0.0:
		raining = not raining
		_weather_t = rng.randf_range(50.0, 90.0) if raining else rng.randf_range(90.0, 160.0)
	var id := _weather_id()
	var winter := int(GameSettings.get_value("season")) == 2
	var snow := id >= 6 or (winter and id >= 3 and id <= 4)
	overcast = move_toward(overcast, WEATHER[id][0], delta * 0.15)
	precip = WEATHER[id][1]
	if snow != _snowing:
		_set_snow(snow)
	rain.emitting = precip > 0.0
	if precip > 0.0:
		rain.amount_ratio = precip
	var w := clampf(wet + (0.04 if precip > 0.0 and not snow else -0.012) * delta, 0.0, 1.0)
	if not is_equal_approx(w, wet):
		wet = w
		ground_mat.set_shader_parameter("wet", wet)


func _apply_gameplay() -> void:
	var season := int(GameSettings.get_value("season"))  # лето, осень, зима, весна
	var time := int(GameSettings.get_value("daytime"))
	if time > 0:
		tod = [420.0, 780.0, 1140.0, 0.0][time - 1]
	var id := _weather_id()
	overcast = WEATHER[id][0]
	ground_mat.set_shader_parameter("snow", 1.0 if season == 2 else 0.0)
	ground_mat.set_shader_parameter("autumn", 1.0 if season == 1 else 0.0)
	var grass: Color = [Color(1, 1, 1), Color(1.9, 1.1, 0.5), Color(2.2, 2.3, 2.6), Color(0.85, 1.35, 0.8)][season]
	grass_mat.set_shader_parameter("tint", Vector3(grass.r, grass.g, grass.b))
	var fir: Color = [Color(1, 1, 1), Color(1.3, 1.0, 0.7), Color(1.5, 1.65, 1.9), Color(0.95, 1.2, 0.9)][season]
	for m in tree_mats:
		m.albedo_color = fir
	for key in mats:
		if key.begins_with("corrugated"):
			var m: StandardMaterial3D = mats[key]
			if not m.has_meta("base"):
				m.set_meta("base", m.albedo_color)
			m.albedo_color = (m.get_meta("base") as Color) * (Color(1.8, 1.9, 2.1) if season == 2 else Color.WHITE)
	_sky_update(0.0, true)


## Время суток и погода → солнце/луна, цвета неба, туман, окружающий свет.
func _sky_update(_delta: float, force := false) -> void:
	if not force and absf(tod - _sky_tod) < 1.0 and absf(overcast - _sky_oc) < 0.03:
		return  # иначе отражения и тени мерцают
	_sky_tod = tod
	_sky_oc = overcast
	var h := tod / 60.0
	var sh := sin((h - 6.0) / 24.0 * TAU)  # высота солнца: 1 в полдень, -1 в полночь
	var day := smoothstep(0.0, 0.3, sh)
	var dayf := smoothstep(-0.12, 0.3, sh)
	var twi := clampf(1.0 - absf(sh) / 0.28, 0.0, 1.0)
	var oc := clampf((overcast - 0.25) / 0.75, 0.0, 1.0)  # 0 — ясно/слегка облачно, 1 — дождь
	# солнце днём, луна ночью (одна и та же лампа)
	var elev := maxf(rad_to_deg(asin(absf(sh))), 4.0)
	sun.rotation_degrees = Vector3(-elev, -90.0 + (h - 6.0) * 15.0 + (180.0 if sh < 0.0 else 0.0), 0.0)
	var night := 1.0 - smoothstep(-0.25, 0.0, sh)
	var sun_col := Color(1.0, 0.5, 0.25).lerp(Color(1.0, 0.95, 0.85), smoothstep(0.0, 0.5, sh))
	sun.light_color = sun_col.lerp(Color(0.5, 0.6, 0.95), night)
	sun.light_energy = (1.6 * day + 0.2 * night) * lerpf(1.0, 0.2, oc)
	var zen := Color(0.01, 0.015, 0.04).lerp(Color(0.17, 0.32, 0.55), dayf).lerp(Color(0.22, 0.17, 0.3), twi * 0.6)
	var hor := Color(0.03, 0.04, 0.07).lerp(Color(0.66, 0.7, 0.74), dayf).lerp(Color(0.95, 0.5, 0.26), twi * 0.7)
	var lum := (0.25 + 0.75 * dayf)
	var grey := Color(0.5, 0.52, 0.55) * lum
	zen = zen.lerp(grey * 0.7, oc * 0.8)
	hor = hor.lerp(grey, oc * 0.7)
	var cl_lit := Color(0.9, 0.88, 0.85).lerp(Color(1.0, 0.65, 0.45), twi) * lerpf(0.04, 1.0, dayf)
	var cl_dark := Color(0.35, 0.37, 0.42) * lerpf(0.03, 1.0, dayf) * lerpf(1.0, 0.6, oc)
	sky_mat.set_shader_parameter("zenith", Vector3(zen.r, zen.g, zen.b))
	sky_mat.set_shader_parameter("horizon", Vector3(hor.r, hor.g, hor.b))
	sky_mat.set_shader_parameter("cloud_lit", Vector3(cl_lit.r, cl_lit.g, cl_lit.b))
	sky_mat.set_shader_parameter("cloud_dark", Vector3(cl_dark.r, cl_dark.g, cl_dark.b))
	sky_mat.set_shader_parameter("cover", lerpf(0.35, 1.0, oc))
	sky_mat.set_shader_parameter("night", night)
	sky_mat.set_shader_parameter("disc", lerpf(6.0, 1.0, oc) * lerpf(2.5 / 6.0, 1.0, day))
	var amb := Color(0.05, 0.07, 0.13).lerp(Color(0.42, 0.47, 0.53), dayf).lerp(Color(0.5, 0.35, 0.3), twi * 0.4)
	env.ambient_light_color = amb.lerp(Color(amb.get_luminance(), amb.get_luminance(), amb.get_luminance()), oc * 0.5)
	env.ambient_light_energy = lerpf(0.7, 0.55, oc) + 0.5 * night
	env.fog_light_color = hor.lerp(Color.BLACK, 0.15)
	env.fog_density = lerpf(0.0045, 0.0085, oc) * float(WEATHER[_weather_id()][2])
	env.fog_sky_affect = 0.25
	env.tonemap_exposure = lerpf(0.9, 0.78, dayf)


func _look(rel: Vector2) -> void:
	var k := 0.0022 * float(GameSettings.get_value("mouse_sens"))
	var inv := -1.0 if GameSettings.get_value("invert_y") else 1.0
	player.rotate_y(-rel.x * k)
	cam.rotation.x = clampf(cam.rotation.x - rel.y * k * inv, -1.45, 1.45)


func _toggle_pause() -> void:
	var on := not pause_menu.visible
	get_tree().paused = on
	if on:
		pause_menu.open()
	else:
		pause_menu.close()
	hint.visible = not on and not use_touch
	RadiationCursor.visible = on
	if touch:
		touch.set_paused(on)
		touch.visible = not on
	else:
		Input.mouse_mode = Input.MOUSE_MODE_HIDDEN if on else Input.MOUSE_MODE_CAPTURED


func _unhandled_input(e: InputEvent) -> void:
	if e is InputEventMouseMotion and not use_touch and Input.mouse_mode == Input.MOUSE_MODE_CAPTURED:
		_look(e.relative)
	elif e is InputEventKey and e.pressed and not e.echo:
		if e.physical_keycode == KEY_F:
			torch.visible = not torch.visible
		elif e.physical_keycode == KEY_R:
			_weather_t = 0.0  # тест: сменить погоду сразу
		elif e.physical_keycode == KEY_T:
			tod = fmod(tod + 120.0, 1440.0)
		elif e.physical_keycode == KEY_ESCAPE:
			get_viewport().set_input_as_handled()
			_toggle_pause()


func _physics_process(delta: float) -> void:
	var dir := Vector2(
		float(Input.is_physical_key_pressed(KEY_D)) - float(Input.is_physical_key_pressed(KEY_A)),
		float(Input.is_physical_key_pressed(KEY_S)) - float(Input.is_physical_key_pressed(KEY_W))).normalized()
	var run := Input.is_physical_key_pressed(KEY_SHIFT)
	var jump := Input.is_physical_key_pressed(KEY_SPACE)
	if touch:
		if touch.move != Vector2.ZERO:
			dir = touch.move
		run = run or touch.run
		jump = jump or touch.jump
	if touch:
		run = run and dir.y < 0.3
	if stamina <= 0.5:
		_tired = true
	elif stamina > 25.0:
		_tired = false
	run = run and not _tired and dir != Vector2.ZERO
	stamina = clampf(stamina + (-16.0 if run else 14.0) * delta, 0.0, 100.0)
	jump = jump and stamina >= 8.0
	var v := player.basis * Vector3(dir.x, 0, dir.y) * (6.0 if run else 3.2)
	# плавный разгон и торможение
	player.velocity.x = move_toward(player.velocity.x, v.x, 30.0 * delta)
	player.velocity.z = move_toward(player.velocity.z, v.z, 30.0 * delta)
	if not player.is_on_floor():
		player.velocity.y -= 14.0 * delta
	elif jump:
		player.velocity.y = 4.6
		stamina = maxf(stamina - 8.0, 0.0)
	_fall = maxf(-player.velocity.y, 0.0) if not player.is_on_floor() else _fall
	player.move_and_slide()
	_push_bodies(v)
	_update_health(delta)
	t += delta
	_weather(delta)
	if int(GameSettings.get_value("daytime")) == 0:
		tod = fmod(tod + delta / 6.0 * float(GameSettings.get_value("day_speed")), 1440.0)
	_sky_update(delta)
	var bob := sin(t * 9.0) * 0.035 if dir != Vector2.ZERO and player.is_on_floor() else 0.0
	cam.position.y = lerpf(cam.position.y, 1.65 + bob, 0.3)
	fire.light_energy = 2.0 + sin(t * 11.0) * 0.25 + sin(t * 23.0) * 0.2


func _update_health(delta: float) -> void:
	_hurt_wait = maxf(_hurt_wait - delta, 0.0)
	if player.is_on_floor():
		if _fall > 8.0:
			_damage((_fall - 8.0) * 9.0)
		_fall = 0.0
	# костёр обжигает
	if Vector2(player.position.x - fire.position.x, player.position.z - fire.position.z).length() < 0.7 and player.position.y < 0.6:
		_damage(14.0 * delta)
	elif _hurt_wait == 0.0:
		health = minf(health + 2.0 * delta, 100.0)
	if health <= 0.0:
		health = 100.0
		stamina = 100.0
		player.position = _spawn
		player.velocity = Vector3.ZERO
	bars.set_values(health, stamina)


func _damage(amount: float) -> void:
	health = maxf(health - amount, 0.0)
	_hurt_wait = 5.0
