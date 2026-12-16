class_name ScreenFade
extends ColorRect
## Чёрное затемнение экрана с надписью по центру (#fade из оригинала).

@onready var _msg: Label = %FadeMsg

const FONT_FADE: Font = preload("res://theme/font_stalker_fade.tres")


func _ready() -> void:
	color = Color.BLACK
	mouse_filter = Control.MOUSE_FILTER_IGNORE
	_msg.add_theme_font_override("font", FONT_FADE)
	_msg.add_theme_font_size_override("font_size", 46)
	_msg.add_theme_color_override("font_color", Color("6f6e62"))
	_msg.modulate.a = 0.0


## Первое появление: чёрный экран -> сцена за 1.6 с.
func reveal() -> void:
	create_tween().tween_property(self, "color:a", 0.0, 1.6).set_trans(Tween.TRANS_CUBIC).set_ease(Tween.EASE_OUT)


## Уход: затемнение, надпись, вызов cb через 1.4 с, затем возврат через 2.2 с.
func leave(text: String, cb: Callable) -> void:
	_msg.text = text
	mouse_filter = Control.MOUSE_FILTER_STOP
	var t := create_tween().set_parallel(true)
	t.tween_property(self, "color:a", 1.0, 0.8)
	t.tween_property(_msg, "modulate:a", 1.0, 0.8).set_delay(0.5)
	var tree := get_tree()
	await tree.create_timer(1.4).timeout
	if cb.is_valid():
		cb.call()
	# cb мог сменить сцену: тогда меню уже удалено из дерева
	if not is_inside_tree():
		return
	await tree.create_timer(2.2).timeout
	mouse_filter = Control.MOUSE_FILTER_IGNORE
	var t2 := create_tween().set_parallel(true)
	t2.tween_property(self, "color:a", 0.0, 1.6).set_trans(Tween.TRANS_CUBIC).set_ease(Tween.EASE_OUT)
	t2.tween_property(_msg, "modulate:a", 0.0, 0.8).set_delay(0.5)
