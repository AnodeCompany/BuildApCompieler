extends Node
## Автозагрузка «GameHooks» — аналог window.STALKER_MENU из оригинала.
## Подпишись на new_game_requested или положи сцену игры в GAME_SCENE.

signal new_game_requested
signal exit_requested

## Параметры, выбранные на экране «Новая игра» (имя, группировка, снаряжение, режимы).
var new_game_params: Dictionary = {}

const GAME_SCENE := "res://screens/game/game.tscn"


func on_new_game() -> void:
	new_game_requested.emit()
	if ResourceLoader.exists(GAME_SCENE):
		get_tree().change_scene_to_file(GAME_SCENE)


func on_exit() -> void:
	exit_requested.emit()
	get_tree().quit()
