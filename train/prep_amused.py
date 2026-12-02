"""Готовит train/amused_data/: PNG 256x256 на белом фоне + metadata.jsonl (image, text) для train_amused.py"""
import json, os, sys
sys.path.insert(0, os.path.dirname(__file__))
from train_lora import read_dataset
imgs, caps = read_dataset('train/data', 256)
os.makedirs('train/amused_data', exist_ok=True)
with open('train/amused_data/metadata.jsonl', 'w', encoding='utf-8') as f:
    for i, (im, c) in enumerate(zip(imgs, caps)):
        im.save(f'train/amused_data/{i:04d}.png'); f.write(json.dumps({'file_name': f'{i:04d}.png', 'text': c}, ensure_ascii=False) + '\n')
print(len(imgs), 'иконок подготовлено')
