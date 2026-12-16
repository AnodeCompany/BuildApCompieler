class_name Vignette
extends ColorRect
## Передаёт размер прямоугольника в шейдер виньетки.


func _ready() -> void:
	mouse_filter = Control.MOUSE_FILTER_IGNORE
	resized.connect(_sync)
	_sync()


func _sync() -> void:
	(material as ShaderMaterial).set_shader_parameter("rect_size", size)
