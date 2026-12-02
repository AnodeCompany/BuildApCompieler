import os, sys; sys.path.insert(0, os.path.dirname(__file__))
import torch, server
from PIL import Image
pipe = server.make_pipe(); ims = []
for p in ['wooden sword', 'red health potion', 'leather boots', 'golden key']:
    ims.append(pipe(prompt=f'game item icon, {p}, black outline, white background', num_inference_steps=12,
                    guidance_scale=10, generator=torch.Generator().manual_seed(1)).images[0].resize((256, 256)))
sheet = Image.new('RGB', (1024, 256), 'white')
for i, im in enumerate(ims): sheet.paste(im, (i * 256, 0))
sheet.save('amused/preview.png'); print('preview ok')
