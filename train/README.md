# Обучение LoRA стиля иконок

**Быстрый путь:** открой `train_icons.ipynb` в Google Colab (GPU T4), Run all, загрузи `icons.zip` со своими иконками. Ноутбук сам подготовит данные, сделает подписи, обучит и отдаст `icons.safetensors` → положить в `sprite/lora/`.

---
Ручной вариант:

1. Собери 30–100 иконок (чем больше и разнообразнее, тем лучше), положи в `data/train/`.
   Для каждой — подпись в `data/train/metadata.jsonl`:
   `{"file_name":"1.png","text":"game item icon, rusty metal ingot, black outline, white background"}`
2. Фон — белый, предмет по центру, размер 512×512 (можно растянуть/дополнить белым).
3. В Colab:
```
!pip -q install diffusers transformers accelerate peft datasets bitsandbytes
!wget -q https://raw.githubusercontent.com/huggingface/diffusers/main/examples/text_to_image/train_text_to_image_lora.py
!accelerate launch train_text_to_image_lora.py \
  --pretrained_model_name_or_path=stabilityai/sd-turbo \
  --train_data_dir=data --caption_column=text --resolution=512 \
  --train_batch_size=1 --gradient_accumulation_steps=4 --mixed_precision=fp16 \
  --max_train_steps=1500 --learning_rate=1e-4 --rank=16 --seed=42 \
  --output_dir=out
```
4. Из `out/` забери `pytorch_lora_weights.safetensors`, переименуй в `icons.safetensors`,
   положи в `sprite/lora/` и запусти workflow SPRITE GENERATOR — LoRA попадёт в APK.
