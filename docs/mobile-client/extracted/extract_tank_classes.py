#!/usr/bin/env python3
"""Extract the tank class ("cannon upgrade") data from the decompiled Unity client.

Reads  : ../assetripper/ExportedProject/Assets (read only)
Writes : tank-classes.json next to this script
Needs  : python3 + PyYAML
Usage  : python3 extract_tank_classes.py [--check]   (--check: compare with the existing file, write nothing)

Values are copied 1:1 from the client, data bugs included. "folderParent" is the parent given by the folder
tree; "parent" is the field the client code really uses.
"""
import glob, json, math, os, re, sys
import yaml

HERE = os.path.dirname(os.path.abspath(__file__))
ASSETS = os.path.join(HERE, '..', 'assetripper', 'ExportedProject', 'Assets')
ROOT = os.path.join(ASSETS, 'Resources', 'base upgrades')
LOADER = getattr(yaml, 'CSafeLoader', yaml.SafeLoader)
TANKS = [('GameObject/~ Multiplayer Enemy.prefab', '~ Multiplayer Enemy'), ('GameObject/~ AI Enemy.prefab', '~ AI Enemy'),
         ('__Scenes/MultiplayerScene.unity', '~ Player'), ('__Scenes/MainScene.unity', '~ Player')]
CANNON_TYPES = ['NORMAL_CANNONS', 'NO_CANNONS', 'MOB_GENERATING_CANNONS']
MOB_TYPES = ['TRIANGLE', 'SQUARE']
STATS = [  # UpgradeType order: name, base field, per-point field (the client spells damage "damange")
    ('maxHealth', 'maxHealth', 'upgradeMaxHealth'), ('healthRegen', 'healthRegen', 'upgradeHealthRegen'),
    ('bodyDamage', 'bodyDamange', 'upgradeBodyDamange'), ('bulletSpeed', 'bulletSpeed', 'upgradeBulletSpeed'),
    ('bulletDamage', 'bulletDamage', 'upgradeBulletDamage'), ('reload', 'reload', 'upgradeReload'),
    ('movementSpeed', 'movementSpeed', 'upgradeMovementSpeed'), ('penetration', 'penetration', 'upgradePenetration')]


def read(path):
    with open(path, encoding='utf-8') as f:
        return f.read()


class UnityFile:
    def __init__(self, rel):
        self.raw, self.cache = {}, {}
        for m in re.finditer(r'^--- !u!(\d+) &(\d+)[^\n]*\n(.*?)(?=^--- |\Z)', read(os.path.join(ASSETS, rel)), re.S | re.M):
            self.raw[int(m.group(2))] = (int(m.group(1)), m.group(3))

    def obj(self, file_id):
        if file_id not in self.cache:
            self.cache[file_id] = next(iter(yaml.load(self.raw[file_id][1], LOADER).values()))
        return self.cache[file_id]

    def game_object(self, transform_id):
        return self.obj(self.obj(transform_id)['m_GameObject']['fileID'])

    def children(self, transform_id):
        return [c['fileID'] for c in self.obj(transform_id)['m_Children']]

    def transform_of(self, name):
        for i, (cls, body) in self.raw.items():
            if cls == 1 and re.search(r'^  m_Name: %s$' % re.escape(name), body, re.M):
                for c in self.obj(i)['m_Component']:
                    cid = list(c.values())[-1]['fileID']
                    if self.raw[cid][0] == 4:
                        return cid
        raise KeyError(name)


def rot(q):
    x, y, z, w = (q[k] for k in 'xyzw')
    return [[1-2*(y*y+z*z), 2*(x*y-z*w), 2*(x*z+y*w)], [2*(x*y+z*w), 1-2*(x*x+z*z), 2*(y*z-x*w)], [2*(x*z-y*w), 2*(y*z+x*w), 1-2*(x*x+y*y)]]


def mul(a, b):
    return [[sum(a[i][k]*b[k][j] for k in range(3)) for j in range(len(b[0]))] for i in range(3)]


def step(parent, t):
    """parent = (rotation, rotation*scale matrix, position) -> the same for the child transform t"""
    r, m, p = parent
    lp, s = t['m_LocalPosition'], t['m_LocalScale']
    off = mul(m, [[lp['x']], [lp['y']], [lp['z']]])
    lr = rot(t['m_LocalRotation'])
    scaled = [[lr[i][j]*s['xyz'[j]] for j in range(3)] for i in range(3)]
    return mul(r, lr), mul(m, scaled), [p[i]+off[i][0] for i in range(3)]


def num(v, digits=3):
    v = round(float(v), digits)
    return int(v) if v == int(v) else v


def barrels(tank_file, tank_name):
    """class -> barrels in the space of the tank's "Mesh" object for a tank with localScale 1.
    x = right, z = forward, angle = clockwise from forward (degrees), bulletScale = lossyScale.x"""
    f = UnityFile(tank_file)
    upgrades = f.children(f.children(f.transform_of(tank_name))[0])[0]      # SetCanons(): GetChild(0).GetChild(0)
    ident = [[1, 0, 0], [0, 1, 0], [0, 0, 1]]
    result = {}
    for cls in f.children(upgrades):
        out, base = [], step((ident, ident, [0, 0, 0]), f.obj(cls))
        for cannon in f.children(cls):
            world = step(base, f.obj(cannon))
            r, m, p = step(world, f.obj(f.children(cannon)[0]))             # the barrel is cannon.GetChild(0)
            lossy_x = sum(r[k][0]*m[k][0] for k in range(3))
            angle = num(math.degrees(math.atan2(r[0][2], r[2][2])), 1)
            out.append({'x': num(p[0]) or 0, 'z': num(p[2]) or 0, 'angle': 180 if angle == -180 else angle or 0, 'bulletScale': num(lossy_x)})
        result[f.game_object(cls)['m_Name']] = out
    return result


def main():
    layouts = [barrels(*t) for t in TANKS]
    for (name, _), other in zip(TANKS[1:], layouts[1:]):
        if other != layouts[0]:
            diff = [c for c in layouts[0] if other.get(c) != layouts[0][c]]
            print('WARNING: barrel layout differs in', name, diff)
    sprites = {}
    for meta in glob.glob(os.path.join(ASSETS, 'Sprite', '*.meta')):
        sprites[re.search(r'guid: (\w+)', read(meta)).group(1)] = os.path.basename(meta)[:-5]

    classes = {}
    for path in glob.glob(os.path.join(ROOT, '**', '*.asset'), recursive=True):
        a = yaml.load(read(path).split('\n', 3)[3], LOADER)['MonoBehaviour']
        rel = os.path.relpath(path, ROOT)
        classes[a['m_Name']] = dict(
            id=a['m_Name'], title=a['title'], parent=a['parent'] or '', folderParent=None, tier=rel.count(os.sep)-1,
            cannonType=CANNON_TYPES[a['cannonType']], mobType=MOB_TYPES[a['mobType']] if a['cannonType'] == 2 else None,
            base={n: num(a[b]) for n, b, _ in STATS}, perPoint={n: num(a[u]) for n, _, u in STATS},
            shootForce=num(a['shootForce']), fov=num(a['FOV']), icon=sprites.get(a['sprite'].get('guid')),
            barrels=layouts[0][a['m_Name']], asset=rel)
    by_dir = {os.path.dirname(c['asset']): c['id'] for c in classes.values()}
    for c in classes.values():
        c['folderParent'] = by_dir.get(os.path.dirname(os.path.dirname(c['asset'])), '')
    ordered = sorted(classes.values(), key=lambda c: os.path.dirname(c['asset']).split(os.sep))  # tree order, parent first
    if set(layouts[0]) != set(classes):
        print('WARNING: tank objects and assets differ', set(layouts[0]) ^ set(classes))
    for c in ordered:
        if c['parent'] != c['folderParent']:
            print('NOTE: %s: parent field %r, folder parent %r' % (c['id'], c['parent'], c['folderParent']))

    text = json.dumps({'source': 'docs/mobile-client/assetripper (War.io Tanks client)', 'statOrder': [s[0] for s in STATS],
                       'choiceLevels': [15, 30, 45], 'classes': ordered}, indent=1, ensure_ascii=False)
    # one line per small object keeps the file readable
    text = re.sub(r'\{[^{}\[\]]*\}', lambda m: re.sub(r'\s*\n\s*', ' ', m.group(0)), text)
    text = re.sub(r'\[[^{}\[\]]*\]', lambda m: re.sub(r'\s*\n\s*', ' ', m.group(0)), text) + '\n'
    target = os.path.join(HERE, 'tank-classes.json')
    if '--check' in sys.argv:
        same = os.path.exists(target) and read(target) == text
        print('OK, up to date' if same else 'DIFFERENT from tank-classes.json')
        sys.exit(0 if same else 1)
    with open(target, 'w', encoding='utf-8') as f:
        f.write(text)
    print(len(ordered), 'classes written')


if __name__ == '__main__':
    main()
