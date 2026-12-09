# Crystal Sword — мод для Forge 1.20.1

Добавляет меч «Кристальный клинок» (урон 8, прочность 2200, редкий).
Крафт: 2 алмаза + палка (вертикально). Есть своя вкладка в творческом режиме.

## Сборка
Нужны JDK 17 и Gradle 8.1.1+ (или gradle wrapper из шаблона Forge MDK 1.20.1).
    gradle wrapper --gradle-version 8.1.1
    ./gradlew build
Готовый jar: build/libs/crystalsword-1.20.1-1.0.0.jar → в папку mods.

Проще всего: скачать Forge MDK 1.20.1 (files.minecraftforge.net),
и скопировать в него папку src/ из этого проекта (поменяв mod id при желании).

## Текстура
src/main/resources/assets/crystalsword/textures/item/crystal_blade.png (16x16)
