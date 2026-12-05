import hashlib
import io
import json
import re
from pathlib import Path
from zipfile import ZIP_DEFLATED, ZipFile

import yaml
import numpy as np
from PIL import Image, ImageDraw
from scipy import ndimage

ROOT = Path('work/pyro-icons')
NAMESPACE = 'bms_pyro_fish'
CONTENTS = f'ItemsAdder/contents/{NAMESPACE}'
ASSETS = f'{CONTENTS}/resourcepack/assets/{NAMESPACE}'
TIERS = {
    'Bronze': (6, 6, 34), 'Silver': (5, 5, 21), 'Gold': (5, 4, 18),
    'Diamond': (5, 3, 15), 'Platinum': (5, 5, 24), 'Mythical': (5, 3, 14),
}


def cell(sheet, columns, rows, index):
    col, row = index % columns, index // columns
    bounds = (
        round(col * sheet.width / columns), round(row * sheet.height / rows),
        round((col + 1) * sheet.width / columns), round((row + 1) * sheet.height / rows),
    )
    return texture_icon(sheet.crop(bounds).convert('RGBA'))


def texture_icon(tile):
    opacity = tile.getchannel('A')
    box = opacity.point(lambda p: 255 if p >= 90 else 0).getbbox()
    assert box is not None
    tile = tile.crop(box)
    tile.thumbnail((30, 30), Image.Resampling.LANCZOS)
    icon = Image.new('RGBA', (32, 32))
    icon.paste(tile, ((32 - tile.width) // 2, (32 - tile.height) // 2))
    return icon


def separate_jellyfish(sheet):
    alpha = np.asarray(sheet.getchannel('A'))
    labels, _ = ndimage.label(alpha >= 90, structure=np.ones((3, 3)))
    seeds = [(510, 135), (1170, 280), (1840, 218)]
    ids = [labels[y, x] for x, y in seeds]
    assert all(ids) and len(set(ids)) == 3
    results = []
    for label in ids:
        mask = ndimage.binary_dilation(labels == label, iterations=2)
        sprite = sheet.copy()
        sprite.putalpha(Image.fromarray(np.where(mask, alpha, 0).astype('uint8')))
        results.append(texture_icon(sprite))
    return results


def main():
    original = yaml.safe_load((ROOT / 'fish-before.yml').read_bytes())
    updated = yaml.safe_load((ROOT / 'fish-before.yml').read_bytes())
    sprites = []
    items = {}
    files = {}
    manifest = []
    new_ids = {}
    for tier, (columns, rows, count) in TIERS.items():
        key = tier.lower()
        sheet = Image.open(ROOT / f'{key}.png')
        fish = updated['Fish'][tier]
        originals = [(number, entry) for number, entry in fish.items()
                     if entry['Enabled'] and not entry.get('CustomModelData', {}).get('Use')]
        assert len(originals) == count, (tier, len(originals))
        jelly = separate_jellyfish(Image.open(ROOT / 'silver-jellyfish.png')) if tier == 'Silver' else None
        for index, (number, entry) in enumerate(originals):
            model_id = 26000 + len(manifest)
            name = re.sub(r'#[0-9a-fA-F]{6}|&[0-9a-fk-orA-FK-OR]', '', entry['Name'])
            slug = re.sub(r'[^a-z0-9]+', '_', name.lower()).strip('_')
            item_id = f'{key}_{number}_{slug}'
            entry['CustomModelData'] = {'Use': True, 'Number': model_id}
            texture = f'fish/{key}/{item_id}.png'
            if jelly is not None and number in ('18', '19', '20'):
                icon = jelly[int(number) - 18]
            else:
                icon = cell(sheet, columns, rows, index)
            png = io.BytesIO()
            icon.quantize(colors=64, dither=Image.Dither.NONE).save(png, 'PNG', optimize=True)
            files[f'{ASSETS}/textures/{texture}'] = png.getvalue()
            items[item_id] = {
                'display_name': entry['Name'].replace('&l', ''),
                'resource': {'material': entry['Material'], 'model_id': model_id,
                             'generate': True, 'textures': [texture]},
            }
            sprites.append((tier, number, name, icon))
            manifest.append({'tier': tier, 'fish': number, 'name': name, 'item': item_id,
                             'material': entry['Material'], 'model_id': model_id})
            new_ids[(tier, number)] = model_id
    assert len(manifest) == len({v['model_id'] for v in manifest}) == 126
    assert len({hashlib.sha256(v).digest() for v in files.values()}) == 126
    assert len({icon.getchannel('A').tobytes() for _, _, _, icon in sprites}) == 126
    for tier, tier_entries in original['Fish'].items():
        assert updated['Fish'][tier].keys() == tier_entries.keys()
        for number, old in tier_entries.items():
            entry = dict(updated['Fish'][tier][number])
            if (tier, number) in new_ids:
                entry['CustomModelData'] = old['CustomModelData']
            assert entry == old, (tier, number)
    with ZipFile(ROOT / 'pack-before.zip') as z:
        for n in z.namelist():
            if n.endswith(('/items/cod.json','/items/salmon.json','/items/tropical_fish.json','/items/pufferfish.json')):
                all_thresholds = json.loads(z.read(n))['model'].get('entries', [])
                assert not any(26000 <= e['threshold'] <= 26125 for e in all_thresholds), n
    (ROOT / 'fish-with-icons.yml').write_text(yaml.safe_dump(updated, sort_keys=False, allow_unicode=True, width=1000), encoding='utf-8')
    files[f'{CONTENTS}/configs/fish.yml'] = yaml.safe_dump(
        {'info': {'namespace': NAMESPACE}, 'items': items}, sort_keys=False, allow_unicode=True).encode()
    (ROOT / 'manifest.json').write_text(json.dumps(manifest, indent=2), encoding='utf-8')
    with ZipFile(ROOT / 'itemsadder-icons.zip', 'w', ZIP_DEFLATED) as z:
        for path, content in sorted(files.items()):
            z.writestr(path, content)
    preview = Image.new('RGBA', (1080, 13 * 77), '#1b2335')
    draw = ImageDraw.Draw(preview)
    for index, (tier, number, name, icon) in enumerate(sprites):
        x, y = index % 10 * 108, index // 10 * 77
        preview.alpha_composite(icon, (x + 30, y + 1))
        draw.text((x + 54, y + 49), f'{tier} {number}', fill='#b3cbe9', anchor='mt')
        draw.text((x + 54, y + 61), name[:19], fill='white', anchor='mt')
    preview.convert('RGB').save(ROOT / 'preview.png')
    print('Built', len(manifest), 'unique models and textures')


if __name__ == '__main__':
    main()
