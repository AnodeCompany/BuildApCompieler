# Обучение LoRA иконок — прямо на GitHub Actions (без Colab)

1. Загрузи иконки в `train/data/` — можно **одним `.zip`** (GitHub → Add file → Upload files) или россыпью PNG/JPG.
   Подписи: берутся из имени файла (`metal_ingot.png` → «metal ingot»). Если имена цифровые — подпишет модель BLIP.
   Свои подписи: `train/data/metadata.jsonl`, строки вида `{"file_name":"a.png","text":"game item icon, ..."}`.
2. Actions → **TRAIN SPRITE LORA** → Run workflow. На CPU это медленно: лимит ~5 часов за запуск.
   Прогресс сохраняется в `train/state/`, повторный запуск **продолжает** обучение (при тех же res и rank).
3. По окончании: `sprite/lora/icons.safetensors` + превью в артефакте `lora-result` (4 тестовые иконки).
   Если включено «build_apk», сам запустится **SPRITE GENERATOR** и соберёт APK с LoRA.

Скрипт: `train/train_lora.py` (LoRA на внимании UNet SD-Turbo, шаги по расписанию turbo 999/749/499/249).
