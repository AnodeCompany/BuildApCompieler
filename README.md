# Anode AI
Android-приложение + Qwen3.5-9B на GitHub Actions.
1. Actions → **Build APK** → скачать `AnodeAI.apk` из Releases (`latest`).
2. Actions → **Run AI (Qwen3.5-9B)** → Run workflow (ждать ~5–10 мин).
3. Открыть приложение — оно само подтянет адрес сервера.

## Генерация картинок
Actions → **Run Image AI** → Run workflow. Модели: `z-image-turbo` (основная), `sd-turbo` (быстрая), `sdxl-turbo`.
Работает на CPU раннера (stable-diffusion.cpp, Web UI + OpenAI API). Первый запуск ~10–15 мин (сборка и загрузка моделей кешируются), дальше ~5 мин.
В приложении кнопка 🎨/💬 справа сверху переключает «картинки ↔ чат». Адрес сервера читается из ветки `tunnel-image`.
