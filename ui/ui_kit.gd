class_name UiKit
extends RefCounted
## Общий стиль экранов «Настройки» / «Новая игра»: цвета, Theme и конструкторы виджетов.

const FONT: Font = preload("res://assets/fonts/FiraSans-Regular.ttf")
const FONT_MED: Font = preload("res://assets/fonts/FiraSans-Medium.ttf")
const FONT_TITLE: Font = preload("res://assets/fonts/Stalker-Menu.ttf")

const COL_TEXT := Color("c9c9c0")
const COL_DIM := Color("8c8f80")
const COL_AMBER := Color("e8a23a")
const COL_AMBER_DIM := Color("c9801f")
const COL_TITLE := Color("e0dcc4")
const COL_GREEN := Color("6fbf3f")
const COL_RED := Color("d9533f")
const COL_YELLOW := Color("e0c64a")
const COL_PANEL := Color(0.055, 0.058, 0.05, 0.9)
const COL_LINE := Color("3b3c33")

static var _theme: Theme


static func box(bg: Color, border := Color.TRANSPARENT, bw := 0, margin := 6.0) -> StyleBoxFlat:
	var s := StyleBoxFlat.new()
	s.bg_color = bg
	s.border_color = border
	s.set_border_width_all(bw)
	s.set_content_margin_all(margin)
	return s


## 9-slice из спрайтов tools/make_ui.py
static func skin(name: String, slice := 6.0, margin := 8.0) -> StyleBoxTexture:
	var s := StyleBoxTexture.new()
	s.texture = load("res://assets/ui/kit/%s.png" % name)
	s.set_texture_margin_all(slice)
	s.set_content_margin_all(margin)
	s.axis_stretch_horizontal = StyleBoxTexture.AXIS_STRETCH_MODE_TILE_FIT
	s.axis_stretch_vertical = StyleBoxTexture.AXIS_STRETCH_MODE_TILE_FIT
	return s


static func _tex(w: int, h: int, fill: Color, border: Color, inner := Color.TRANSPARENT, inset := 0) -> ImageTexture:
	var img := Image.create(w, h, false, Image.FORMAT_RGBA8)
	img.fill(border)
	img.fill_rect(Rect2i(1, 1, w - 2, h - 2), fill)
	if inner.a > 0.0:
		img.fill_rect(Rect2i(inset, inset, w - inset * 2, h - inset * 2), inner)
	return ImageTexture.create_from_image(img)


static func theme() -> Theme:
	if _theme != null:
		return _theme
	var t := Theme.new()
	t.default_font = FONT
	t.default_font_size = 15
	var empty := StyleBoxEmpty.new()

	# --- кнопки и выпадающие списки
	for type in ["Button", "OptionButton"]:
		t.set_stylebox("normal", type, skin("btn_normal"))
		t.set_stylebox("hover", type, skin("btn_hover"))
		t.set_stylebox("pressed", type, skin("btn_pressed"))
		t.set_stylebox("hover_pressed", type, skin("btn_pressed"))
		t.set_stylebox("disabled", type, skin("btn_disabled"))
		t.set_stylebox("focus", type, empty)
		t.set_color("font_color", type, COL_TEXT)
		t.set_color("font_hover_color", type, COL_TITLE)
		t.set_color("font_pressed_color", type, COL_AMBER)
		t.set_color("font_hover_pressed_color", type, COL_AMBER)
		t.set_color("font_focus_color", type, COL_TEXT)
		t.set_color("font_disabled_color", type, Color(0.42, 0.42, 0.37))
		t.set_font("font", type, FONT_MED)
		t.set_font_size("font_size", type, 15)

	# --- кнопки списков/вкладок (переключатели)
	t.set_type_variation("ListButton", "Button")
	t.set_stylebox("normal", "ListButton", skin("btn_normal"))
	t.set_stylebox("hover", "ListButton", skin("btn_hover"))
	t.set_stylebox("pressed", "ListButton", skin("btn_pressed"))
	t.set_stylebox("hover_pressed", "ListButton", skin("btn_pressed"))
	t.set_stylebox("disabled", "ListButton", skin("btn_disabled"))

	# --- чекбокс
	for st in ["normal", "hover", "pressed", "hover_pressed", "disabled", "focus"]:
		t.set_stylebox(st, "CheckBox", empty)
	var unchecked := _tex(18, 18, Color("14150f"), Color("6a6a5a"))
	var checked := _tex(18, 18, Color("14150f"), COL_AMBER_DIM, COL_AMBER, 4)
	t.set_icon("unchecked", "CheckBox", unchecked)
	t.set_icon("checked", "CheckBox", checked)
	t.set_icon("unchecked_disabled", "CheckBox", _tex(18, 18, Color("10110c"), Color("33342c")))
	t.set_icon("checked_disabled", "CheckBox", _tex(18, 18, Color("10110c"), Color("33342c"), Color("5a4a2a"), 4))
	t.set_constant("h_separation", "CheckBox", 10)
	t.set_font("font", "CheckBox", FONT_MED)
	t.set_font_size("font_size", "CheckBox", 15)
	t.set_color("font_color", "CheckBox", COL_TEXT)
	t.set_color("font_hover_color", "CheckBox", COL_TITLE)
	t.set_color("font_pressed_color", "CheckBox", COL_TITLE)
	t.set_color("font_hover_pressed_color", "CheckBox", COL_TITLE)
	t.set_color("font_disabled_color", "CheckBox", Color(0.4, 0.4, 0.35))

	# --- слайдер
	t.set_icon("grabber", "HSlider", _tex(20, 14, Color("7d7e72"), Color("22231d"), Color("55564b"), 8))
	t.set_icon("grabber_highlight", "HSlider", _tex(20, 14, Color("a9a99a"), COL_AMBER_DIM, Color("6f6f62"), 8))
	t.set_icon("grabber_disabled", "HSlider", _tex(20, 14, Color("3d3e36"), Color("22231d")))
	t.set_stylebox("slider", "HSlider", _line(Color("4b4c41")))
	t.set_stylebox("grabber_area", "HSlider", _line(COL_AMBER_DIM))
	t.set_stylebox("grabber_area_highlight", "HSlider", _line(COL_AMBER))

	# --- прокрутка
	t.set_stylebox("scroll", "VScrollBar", box(Color(0, 0, 0, 0.35), Color.TRANSPARENT, 0, 3.0))
	t.set_stylebox("grabber", "VScrollBar", box(Color("55564b"), Color.TRANSPARENT, 0, 3.0))
	t.set_stylebox("grabber_highlight", "VScrollBar", box(Color("8a8b7e"), Color.TRANSPARENT, 0, 3.0))
	t.set_stylebox("grabber_pressed", "VScrollBar", box(COL_AMBER_DIM, Color.TRANSPARENT, 0, 3.0))

	# --- всплывающее меню списка
	t.set_stylebox("panel", "PopupMenu", box(Color("14150f"), COL_AMBER_DIM, 1, 4.0))
	t.set_stylebox("hover", "PopupMenu", box(Color("2b2112"), Color.TRANSPARENT, 0, 2.0))
	t.set_color("font_color", "PopupMenu", COL_TEXT)
	t.set_color("font_hover_color", "PopupMenu", COL_TITLE)
	t.set_color("font_disabled_color", "PopupMenu", Color(0.4, 0.4, 0.35))
	t.set_font("font", "PopupMenu", FONT_MED)
	t.set_font_size("font_size", "PopupMenu", 15)
	t.set_constant("v_separation", "PopupMenu", 6)

	# --- поле ввода
	t.set_stylebox("normal", "LineEdit", box(Color("0d0e0a"), Color("4a4a3e"), 1, 6.0))
	t.set_stylebox("focus", "LineEdit", box(Color("14130d"), COL_AMBER_DIM, 1, 6.0))
	t.set_color("font_color", "LineEdit", COL_TITLE)
	t.set_color("caret_color", "LineEdit", COL_AMBER)
	t.set_color("selection_color", "LineEdit", Color(0.78, 0.5, 0.12, 0.45))
	t.set_font("font", "LineEdit", FONT_MED)

	# --- подсказки, надписи
	t.set_stylebox("panel", "TooltipPanel", box(Color("11120d"), COL_AMBER_DIM, 1, 9.0))
	t.set_color("font_color", "TooltipLabel", COL_TEXT)
	t.set_font("font", "TooltipLabel", FONT)
	t.set_font_size("font_size", "TooltipLabel", 14)
	t.set_color("font_color", "Label", COL_TEXT)
	t.set_color("default_color", "RichTextLabel", COL_TEXT)
	t.set_font("normal_font", "RichTextLabel", FONT)
	t.set_font_size("normal_font_size", "RichTextLabel", 15)
	_theme = t
	return t


static func _line(c: Color) -> StyleBoxFlat:
	var s := box(c, Color.TRANSPARENT, 0, 0.0)
	s.content_margin_top = 1.5
	s.content_margin_bottom = 1.5
	return s


static func label(text: String, size := 15, color := COL_TEXT, font: Font = FONT) -> Label:
	var l := Label.new()
	l.text = text
	l.add_theme_font_override("font", font)
	l.add_theme_font_size_override("font_size", size)
	l.add_theme_color_override("font_color", color)
	return l


## Тёмная панель с заголовком (шрифт меню) и тонкой линией под ним.
static func panel(pos: Vector2, sz: Vector2, title := "") -> Panel:
	var p := Panel.new()
	p.position = pos
	p.size = sz
	p.add_theme_stylebox_override("panel", skin("panel", 26.0, 0.0))
	if title != "":
		var l := label(title, 22, COL_TITLE, FONT_TITLE)
		l.position = Vector2(18, 7)
		l.add_theme_color_override("font_shadow_color", Color.BLACK)
		l.add_theme_constant_override("shadow_offset_y", 1)
		p.add_child(l)
		var line := ColorRect.new()
		line.color = Color(1, 1, 1, 0.12)
		line.position = Vector2(14, 40)
		line.size = Vector2(sz.x - 28, 1)
		line.mouse_filter = Control.MOUSE_FILTER_IGNORE
		p.add_child(line)
	return p


## Кнопка в стиле спрайтов ui_buttons (для подписей, которых нет в листе).
static func button(text: String, w := 150.0, h := 36.0, accent := false) -> Button:
	var b := Button.new()
	b.text = text
	b.custom_minimum_size = Vector2(w, h)
	b.size = Vector2(w, h)
	if accent:
		b.add_theme_color_override("font_color", COL_AMBER)
	hook(b)
	return b


## Щелчок Гейгера при наведении и «клик» при нажатии — как у кнопок меню.
static func hook(c: Control) -> void:
	c.mouse_entered.connect(func() -> void: Sfx.geiger(1))
	if c is BaseButton:
		(c as BaseButton).button_down.connect(func() -> void: Sfx.press())
