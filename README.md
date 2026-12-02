# Anode AI
Android-приложение + модели на GitHub Actions.

**Чат/картинки (онлайн):**
1. Actions → **Build APK** → скачать `AnodeAI.apk` из Releases (`latest`).
2. Actions → **Run AI** → Run workflow (ждать ~5–10 мин). У моделей-картинок в названии указаны параметры и квантование.
3. Открыть приложение — оно само подтянет адрес сервера.

**Sprite Generator (офлайн, без интернета):**
Actions → **SPRITE GENERATOR** → выбрать квантование (q8_0 / q5_0 / q4_0 / f16) → APK в Releases (`sprite`).
Модель: SD-Turbo, 1.3B параметров, конвертируется в GGUF при сборке. В приложении есть пиксель-постобработка (32/64/128).
