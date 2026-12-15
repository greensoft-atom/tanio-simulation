#!/usr/bin/env python3
"""Extract the general game data (levels, shop, skins, buffs, shapes, world, AI, sounds) from the decompiled client.

Reads  : ../assetripper/ExportedProject (read only). Tank classes are in extract_tank_classes.py.
Writes : game-data.json next to this script
Needs  : python3 + PyYAML
Usage  : python3 extract_game_data.py [--check]   (--check: compare with the existing file, write nothing)

Values are copied 1:1 from the client. Only "levels" is computed, with the same formulas as the C# code.
"""
import json, os, re, struct, sys
from extract_tank_classes import ASSETS, HERE, UnityFile, num, read
import yaml

CODE = os.path.join(ASSETS, 'Scripts', 'Assembly-CSharp')
MAIN, MULTI = '__Scenes/MainScene.unity', '__Scenes/MultiplayerScene.unity'
ROTATE = ['MESH', 'CANNON', 'ROLLING']
BUFF_FIELDS = [('maxHealth', 'maxHealth'), ('healthRegen', 'healthRegen'), ('bodyDamage', 'bodyDamange'), ('bulletSpeed', 'bulletSpeed'),
               ('bulletDamage', 'bulletDamage'), ('reload', 'reload'), ('movementSpeed', 'movementSpeed'), ('penetration', 'penetration')]
SHOP_STATS = [  # UpgradeType order: name, array in UpgradeStats.cs
    ('maxHealth', 'HealthValues'), ('healthRegen', 'HealValues'), ('bodyDamage', 'BodyDamageValues'), ('bulletSpeed', 'BulletSpeedValues'),
    ('bulletDamage', 'DamageValues'), ('reload', 'AttackSpeedValues'), ('movementSpeed', 'SpeedValues'), ('penetration', 'BulletPenetrationValues')]


def cs(name):
    return read(os.path.join(CODE, name + '.cs'))


def one(pattern, text, flags=0):
    """The first group of a pattern that must occur; a changed source file then fails loudly."""
    m = re.search(pattern, text, flags)
    if not m:
        raise ValueError('not found: ' + pattern)
    return m.group(1)


def floats(text):
    return [num(v, 4) for v in re.findall(r'-?\d+(?:\.\d+)?(?=f\b|\b)', text)]


def field(text, name):
    return num(one(r'\b%s = (-?[\d.]+)f?;' % re.escape(name), text), 4)


def hex_color(c):
    if 'rgba' in c:                                     # Color32 is saved as one number, red in the lowest byte
        v = c['rgba']
        return '#%02X%02X%02X' % (v & 255, v >> 8 & 255, v >> 16 & 255)
    return '#%02X%02X%02X' % tuple(round(max(0, min(1, c[k])) * 255) for k in 'rgb')


GUIDS = {}
for folder, _, files in os.walk(ASSETS):
    for f in files:
        if f.endswith('.meta'):
            m = re.search(r'^guid: (\w+)', read(os.path.join(folder, f)), re.M)
            if m:
                GUIDS[m.group(1)] = os.path.join(folder, f[:-5])


def asset_name(ref):
    path = GUIDS.get((ref or {}).get('guid'))
    return os.path.splitext(os.path.basename(path))[0] if path else None


def material_color(ref):
    path = GUIDS.get((ref or {}).get('guid'))
    if not path:
        return None
    text = read(path)
    m = re.search(r'^\s+_Color: (\{[^}]*\})', text, re.M)
    return hex_color(yaml.safe_load(m.group(1))) if m else None


def scripts(unity_file, name):
    """All components of one script in a scene or prefab."""
    guid = one(r'guid: (\w+)', read(os.path.join(CODE, name + '.cs.meta')))
    return [unity_file.obj(i) for i, (cls, body) in unity_file.raw.items() if cls == 114 and 'guid: ' + guid in body]


def levels():
    code, upgrades = cs('GameController'), cs('UpgradeManager')
    bands = [(int(a), num(b)) for a, b in re.findall(r'new CustomLevel\((\d+), ([\d.]+)f\)', code)]
    max_level, step = int(one(r'maxLevel = (\d+);', upgrades)), float(one(r'([\d.]+)f \* \(float\)\(level - 1\)', upgrades))
    rows, total, points = [], 0.0, 0
    for level in range(1, max_level + 1):
        if level == 2:
            points += 2
        elif 2 < level <= 50 or (level > 50 and level % 2 == 0):
            points += 1
        i = next((k for k, b in enumerate(bands) if level <= b[0]), None)
        to_next = None
        if level < max_level:
            low, low_exp = bands[i-1] if i else (0, 0)
            n = bands[i][0] - low
            to_next = (bands[i][1] - low_exp) / (n / 2 * (n + 1)) * (level - low)
        rows.append({'level': level, 'totalExp': num(total, 1), 'expToNext': None if to_next is None else num(to_next, 1),
                     'skillPoints': points, 'scale': num(0.5 + min(0.5, step * (level - 1)))})
        total += to_next or 0
    return {'bands': [{'lastLevel': a, 'totalExpAtEnd': b} for a, b in bands], 'maxPointsPerStat': int(one(r'int maxed = (\d+);', upgrades)),
            'maxPoints': int(one(r'int maxUpgrades = (\d+);', upgrades)), 'levels': rows}


def shapes():
    code, spawn, out = cs('ShapeTakeDamage'), cs('Shapes_Manager'), []
    for i, name in enumerate(['Cube', 'Pyramid', 'IcoSphere']):
        part = one(r'shape == Shapes\.%s\)(.*?)localScale' % name, code, re.S)
        prefab = UnityFile('GameObject/(%d) MP%s.prefab' % (i, name))
        box = next(prefab.obj(k) for k, (cls, _) in prefab.raw.items() if cls == 65)['m_Size']
        mat = next((GUIDS[g] for g in re.findall(r'guid: (\w+)', ''.join(b for c, b in prefab.raw.values() if c == 23))
                    if g in GUIDS and GUIDS[g].endswith(name + '.mat')), None)
        out.append({'id': i, 'name': name, 'health': field(part, 'maxHealth'), 'exp': field(part, 'exp'),
                    'probability': field(spawn, 'possibility' + name), 'boxSize': [num(box['x']), num(box['z'])],
                    'color': material_color({'guid': next(k for k, v in GUIDS.items() if v == mat)}) if mat else None})
    return out


def world(scene):
    gv, sh, di = (scripts(scene, n)[0] for n in ('GameValues_Manager', 'Shapes_Manager', 'Diamonds_Manager'))
    return {'mapSize': num(gv['floorSize']), 'tankBorder': num(gv['floorSize'] / 2 - field(cs('GameValues_Manager'), 'float offset')),
            'shapes': sh['startShapes'], 'gems': di['startDiamond']}


def skins(scene):
    data, out = scripts(scene, 'PlayerPrefs_Players')[0], []
    for group, key in (('CLASSIC', 'Players_SetUp'), ('LEGENDARY', 'PlayersLegendary_SetUp'), ('HAT', 'PlayersHats_SetUp')):
        for s in data[key]:
            out.append({'id': s['columnName'], 'group': group, 'price': s['price'], 'free': s['status'] == 'unlocked',
                        'rotate': ROTATE[s['rotateType']], 'icon': asset_name(s['shopSprite']), 'material': asset_name(s['material']),
                        'color': material_color(s['material']), 'bodyColor': material_color(s['materialBody'])})
    return out


def ai(scene):
    m, code, stats = scripts(scene, 'AIEnemies_Manager')[0], cs('GameController'), cs('StatsManager')
    g = scripts(scene, 'GameController')[0]
    names = one(r'Names = new List<string>\s*\{(.*?)\};', cs('GameValues_Manager'), re.S)
    return {'count': m['enemyNumber'], 'minSpawnDistance': num(m['minSpawnEnemyDistance']), 'skinProbability': num(m['possibilityBodies']),
            'activeWithin': field(code, 'minDistance'), 'activeWithinFar': field(code, 'maxDistance'), 'maxActiveFar': field(code, 'maxAI'),
            'huntDistance': num(g['huntDistance']), 'lowLevelWeakness': field(stats, 'easyPenalty'), 'weakUntilLevel': field(stats, 'easyPenaltyEndLevel'),
            'lateStrength': -field(stats, 'hardPenalty'), 'lateStrengthSeconds': field(stats, 'hardPenaltyEndTime'),
            'difficultyFactor': dict(zip(['BEGINNER', 'INTERMEDIATE', 'RANKED'],
                                         floats(''.join(re.findall(r'result = [\d.]+f;', one(r'StatsMultiplayer\(\)(.*?)return', code, re.S))[1:])))),
            'colors': [hex_color(c) for c in m['EnemiesColor']], 'names': [n.strip() for n in re.findall(r'"([^"]*)"', names)]}


def sounds():
    out, folder = [], os.path.join(ASSETS, 'AudioClip')
    for f in sorted(os.listdir(folder)):
        if f.endswith('.ogg'):
            with open(os.path.join(folder, f), 'rb') as h:
                b = h.read()
            rate = struct.unpack('<I', b[b.find(b'\x01vorbis') + 12:][:4])[0]
            samples = struct.unpack('<q', b[b.rfind(b'OggS') + 6:][:8])[0]
            out.append({'file': f, 'seconds': num(samples / rate, 2)})
    return out


def main():
    main_scene, multi_scene = UnityFile(MAIN), UnityFile(MULTI)
    skin_list = skins(main_scene)
    if skins(multi_scene) != skin_list:
        print('WARNING: the skin catalogue differs between the two scenes')
    net, stats, iap = cs('MultiplayerController'), cs('UpgradeStats'), cs('InAppManager')
    settings = read(os.path.join(ASSETS, '..', 'ProjectSettings', 'ProjectSettings.asset'))
    buffs = [{'id': b['ID'], 'title': b['title'], **{n: num(b[f]) for n, f in BUFF_FIELDS if b[f]}, 'icon': asset_name(b['sprite'])}
             for b in scripts(main_scene, 'GameController')[0]['buffs']]
    data = {
        'source': 'docs/mobile-client/assetripper (War.io Tanks client)',
        'app': {'product': one(r'productName: (.*)', settings).strip("'"), 'version': one(r'bundleVersion: (.*)', settings),
                'protocolVersion': str(scripts(main_scene, 'ConnectionScreen')[0]['version'])},
        'world': {'singlePlayer': world(main_scene), 'multiplayer': world(multi_scene)},
        'progression': levels(), 'shapes': shapes(), 'buffs': buffs,
        'shopStatUpgrades': {'prices': floats(one(r'prices = new int\[5\] \{([^}]*)\}', stats)),
                             'bonus': {n: floats(one(r'\b%s = new float\[5\] \{([^}]*)\}' % a, stats)) for n, a in SHOP_STATS}},
        'skins': skin_list, 'ai': ai(main_scene),
        'networkSendInterval': {'position': field(net, 'timeBetween_SendPlayerUpdatePosition'), 'info': field(net, 'timeBetween_SendPlayerUpdateInfo'),
                                'droneTarget': field(net, 'timeBetween_SendMobTargetUpdate')},
        'storeProducts': re.findall(r'SKU_GOOGLE_\w+ = "([^"]+)"', iap), 'sounds': sounds()}

    text = json.dumps(data, indent=1, ensure_ascii=False)
    # one line per small object or list keeps the file readable
    text = re.sub(r'\[[^{}\[\]]*\]', lambda m: re.sub(r'\s*\n\s*', ' ', m.group(0)), text)
    text = re.sub(r'\{[^{}]*\}', lambda m: re.sub(r'\s*\n\s*', ' ', m.group(0)), text) + '\n'
    target = os.path.join(HERE, 'game-data.json')
    if '--check' in sys.argv:
        same = os.path.exists(target) and read(target) == text
        print('OK, up to date' if same else 'DIFFERENT from game-data.json')
        sys.exit(0 if same else 1)
    with open(target, 'w', encoding='utf-8') as f:
        f.write(text)
    print(len(data['progression']['levels']), 'levels,', len(skin_list), 'skins,', len(data['ai']['names']), 'AI names written')


if __name__ == '__main__':
    main()
