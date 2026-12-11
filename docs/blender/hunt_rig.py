"""
Crystal Hunt opponents: Dean's two Meshy characters (GLB, no skeleton) get an automatic biped rig in code,
their Meshy weapon in the right hand, and a 6x7 sprite sheet:
  row 0 idle (front), row 1 strafe walk, row 2 jump, row 3 dodge (side lean), row 4 fire, row 5 hit, row 6 death.
Run:  blender -b -P docs/blender/hunt_rig.py -- <outdir> <char,weapon> [cell=384] [samples=24] [preview=0]
Output: <outdir>/hunt_<char>.png (sheet) and <outdir>/hunt_<char>_preview.png (a few frames, for checking).

Axes after glTF import (Blender, Z up): the character faces -Y, its right hand is on -X.
The rig and the skin weights are built here (no heat weighting: Meshy meshes are not manifold).
"""
import math
import os
import sys

import bpy
import numpy as np
from mathutils import Matrix, Vector

argv = sys.argv[sys.argv.index("--") + 1:] if "--" in sys.argv else []
OUT = argv[0] if argv else "out"
CHAR, WEAPON = (argv[1] if len(argv) > 1 else "titan,frostbite").split(",")
CELL = int(argv[2]) if len(argv) > 2 else 384
SAMPLES = int(argv[3]) if len(argv) > 3 else 24
PREVIEW = len(argv) > 4 and argv[4] == "1"
os.makedirs(OUT, exist_ok=True)
MODELS = os.path.join(os.path.dirname(os.path.abspath(__file__)), "models", "hunt")
H = 2.0  # character height after scaling

bpy.ops.wm.read_factory_settings(use_empty=True)
scene = bpy.context.scene


def import_glb(name):
    before = set(bpy.data.objects)
    bpy.ops.import_scene.gltf(filepath=os.path.join(MODELS, name + ".glb"))
    objs = [o for o in bpy.data.objects if o not in before and o.type == "MESH"]
    bpy.ops.object.select_all(action="DESELECT")
    for o in objs:
        o.select_set(True)
    bpy.context.view_layer.objects.active = objs[0]
    if len(objs) > 1:
        bpy.ops.object.join()
    ob = bpy.context.view_layer.objects.active
    for o in list(bpy.data.objects):
        if o.type == "EMPTY" and o not in before:
            bpy.data.objects.remove(o)
    ob.parent = None
    bpy.ops.object.transform_apply(location=True, rotation=True, scale=True)
    return ob


def verts(ob):
    n = len(ob.data.vertices)
    a = np.empty(n * 3, dtype=np.float32)
    ob.data.vertices.foreach_get("co", a)
    return a.reshape(-1, 3)


# ------------------------------------------------------------------ character: scale to H, feet on the floor
body = import_glb(CHAR)
V = verts(body)
lo, hi = V.min(0), V.max(0)
s = H / (hi[2] - lo[2])
body.data.transform(Matrix.Translation(Vector((-(lo[0] + hi[0]) / 2, -(lo[1] + hi[1]) / 2, -lo[2]))))
body.data.transform(Matrix.Scale(s, 4))
V = verts(body)
print("char", CHAR, "verts", len(V), "bbox", V.min(0), V.max(0))

# ------------------------------------------------------------------ measure the body
def slab(z0, z1):
    return V[(V[:, 2] >= z0 * H) & (V[:, 2] < z1 * H)]

mid = slab(0.28, 0.55)
hand_x = np.percentile(np.abs(mid[:, 0]), 98)
hands = mid[np.abs(mid[:, 0]) > hand_x * 0.85]
hand_z = float(np.median(hands[:, 2])) if len(hands) else 0.42 * H
chest = slab(0.62, 0.72)
chest_x = np.percentile(np.abs(chest[:, 0]), 90)
feet = slab(0.0, 0.08)
leg_x = max(0.08, float(np.percentile(np.abs(feet[:, 0]), 60)))
sh_x = max(chest_x * 0.62, hand_x * 0.55)
sh_z = 0.72 * H
hip_z = 0.43 * H
print("hand_x", hand_x, "hand_z", hand_z, "shoulder_x", sh_x, "leg_x", leg_x)

# ------------------------------------------------------------------ armature
arm_data = bpy.data.armatures.new("Rig")
rig = bpy.data.objects.new("Rig", arm_data)
scene.collection.objects.link(rig)
bpy.context.view_layer.objects.active = rig
bpy.ops.object.mode_set(mode="EDIT")
eb = arm_data.edit_bones
B = {}


def bone(name, head, tail, parent=None):
    b = eb.new(name)
    b.head = Vector(head)
    b.tail = Vector(tail)
    b.roll = 0.0
    if parent:
        b.parent = B[parent]
        b.use_connect = False
    B[name] = b
    return b


bone("root", (0, 0, 0), (0, 0, 0.2))
bone("hips", (0, 0, hip_z), (0, 0, 0.55 * H), "root")
bone("chest", (0, 0, 0.55 * H), (0, 0, 0.78 * H), "hips")
bone("head", (0, 0, 0.78 * H), (0, 0, H), "chest")
for side, sx in (("R", -1), ("L", 1)):
    sh = (sx * sh_x, 0, sh_z)
    el = (sx * (sh_x + hand_x) / 2, 0.03, (sh_z + hand_z) / 2 + 0.03 * H)
    ha = (sx * hand_x * 0.95, 0, hand_z)
    bone("upper_" + side, sh, el, "chest")
    bone("fore_" + side, el, ha, "upper_" + side)
    bone("hand_" + side, ha, (ha[0], ha[1], ha[2] - 0.08 * H), "fore_" + side)
    bone("thigh_" + side, (sx * leg_x, 0, hip_z), (sx * leg_x, -0.02, 0.21 * H), "hips")
    bone("shin_" + side, (sx * leg_x, -0.02, 0.21 * H), (sx * leg_x, 0, 0.03 * H), "thigh_" + side)
segments = {n: (np.array(b.head), np.array(b.tail)) for n, b in B.items()}
bpy.ops.object.mode_set(mode="OBJECT")

# ------------------------------------------------------------------ skin weights (distance to bone segments, gated by region)
names = [n for n in segments if n != "root"]
D = np.zeros((len(V), len(names)), dtype=np.float32)
for i, n in enumerate(names):
    a, b = segments[n]
    ab = b - a
    t = np.clip(((V - a) @ ab) / max(1e-6, ab @ ab), 0, 1)
    D[:, i] = np.linalg.norm(V - (a + t[:, None] * ab), axis=1)
ax = np.abs(V[:, 0])
z = V[:, 2]
for i, n in enumerate(names):
    side = n[-1]
    sgn = -1 if side == "R" else 1
    if n.startswith(("upper", "fore", "hand")):
        ok = (V[:, 0] * sgn > sh_x * 0.7) & (z < sh_z + 0.08 * H) & (z > 0.15 * H)
    elif n.startswith(("thigh", "shin")):
        ok = (V[:, 0] * sgn > -0.02) & (z < hip_z + 0.04 * H) & (ax < sh_x * 0.95)
    elif n == "head":
        ok = z > 0.7 * H
    else:
        ok = np.ones(len(V), bool)
    D[~ok, i] = 1e3
W = 1.0 / np.maximum(D, 0.01) ** 4
# a vertex may blend only inside its own limb (arm with chest, leg with hips): a hand hanging next to the thigh
# must never follow the leg, or the mesh stretches into long poles when the arm moves
chain = {}
for n in names:
    if n.endswith("_R") or n.endswith("_L"):
        side = n[-1]
        chain[n] = ("arm" if n.startswith(("upper", "fore", "hand")) else "leg") + side
    else:
        chain[n] = "body"
allowed = {
    "armR": {"armR", "body"}, "armL": {"armL", "body"}, "legR": {"legR", "body"}, "legL": {"legL", "body"},
    "body": {"body", "armR", "armL", "legR", "legL"},
}
near = np.argmax(W, axis=1)
for ci, cname in enumerate(sorted(set(chain.values()))):
    rows = np.array([chain[names[i]] for i in near]) == cname
    if not rows.any():
        continue
    for i, n in enumerate(names):
        if chain[n] not in allowed[cname]:
            W[rows, i] = 0.0
        # body vertices blend with a limb only at its root (shoulder / hip), never with hands or shins
        if cname == "body" and n.startswith(("fore", "hand", "shin")):
            W[rows, i] = 0.0
top = np.argsort(-W, axis=1)[:, :2]
groups = {n: body.vertex_groups.new(name=n) for n in names}
for vi in range(len(V)):
    i0, i1 = top[vi]
    w0, w1 = W[vi, i0], W[vi, i1]
    tot = w0 + w1
    groups[names[i0]].add([vi], float(w0 / tot), "REPLACE")
    if w1 / tot > 0.05:
        groups[names[i1]].add([vi], float(w1 / tot), "REPLACE")
body.parent = rig
mod = body.modifiers.new("Rig", "ARMATURE")
mod.object = rig

# ------------------------------------------------------------------ weapon in the right hand, barrel forward (-Y)
gun = import_glb(WEAPON)
G = verts(gun)
glo, ghi = G.min(0), G.max(0)
gun.data.transform(Matrix.Translation(Vector((-(glo[0] + ghi[0]) / 2, -(glo[1] + ghi[1]) / 2, -(glo[2] + ghi[2]) / 2))))
length = 0.62 * H
gun.data.transform(Matrix.Scale(length / (ghi[0] - glo[0]), 4))
gun.data.transform(Matrix.Rotation(math.radians(90), 4, "Z"))  # the barrel was on -X: now it points at the camera (-Y)
G = verts(gun)
# the grip: the lowest part of the rear half
rear = G[G[:, 1] > 0.05 * length]
grip = Vector((0.0, float(np.median(rear[:, 1])) if len(rear) else 0.1, float(G[:, 2].min()) + 0.06 * H))
gun.data.transform(Matrix.Translation(-grip))
# along the hanging arm (barrel down): when the arm is raised forward to aim, the barrel points at the camera
gun.data.transform(Matrix.Rotation(math.radians(90), 4, "X"))
hand = rig.pose.bones["hand_R"]
gun.parent = rig
gun.parent_type = "BONE"
gun.parent_bone = "hand_R"
bpy.context.view_layer.update()
# bone-parent puts the child at the bone tail: place it in world space at the hand, aimed forward
gun.matrix_world = Matrix.Translation(rig.matrix_world @ hand.head + Vector((0, -0.04, -0.03 * H)))

# ------------------------------------------------------------------ camera, light, render settings
cam = bpy.data.objects.new("Cam", bpy.data.cameras.new("Cam"))
scene.collection.objects.link(cam)
scene.camera = cam
cam.data.type = "ORTHO"
cam.data.ortho_scale = H * 1.28
yaw = math.radians(-22)
dist = 8.0
cam.location = (dist * math.sin(yaw), -dist * math.cos(yaw), H * 0.62)
look = Vector((0, 0, H * 0.5)) - cam.location
cam.rotation_euler = look.to_track_quat("-Z", "Y").to_euler()


def light(name, kind, energy, loc, color=(1, 1, 1), size=2.0):
    ld = bpy.data.lights.new(name, kind)
    ld.energy = energy
    ld.color = color
    if kind == "AREA":
        ld.size = size
    o = bpy.data.objects.new(name, ld)
    scene.collection.objects.link(o)
    o.location = loc
    o.rotation_euler = (Vector((0, 0, H * 0.5)) - Vector(loc)).to_track_quat("-Z", "Y").to_euler()


light("Sun", "SUN", 2.4, (2, -4, 8), (1.0, 0.95, 0.88))
light("Key", "AREA", 330, (-3, -5, 5), (1.0, 0.97, 0.92), 3)
light("Fill", "AREA", 120, (4.5, -5, 2), (0.75, 0.82, 1.0), 5)
light("Rim", "AREA", 420, (0, 5, 4.5), (0.7, 0.85, 1.0) if CHAR == "titan" else (1.0, 0.55, 0.3), 4)
scene.world = bpy.data.worlds.new("W")
scene.world.use_nodes = True
scene.world.node_tree.nodes["Background"].inputs[1].default_value = 0.85
scene.render.engine = "CYCLES"
scene.cycles.samples = SAMPLES
scene.cycles.use_denoising = True
scene.cycles.device = "CPU"
scene.render.film_transparent = True
scene.render.resolution_x = CELL
scene.render.resolution_y = CELL
scene.render.image_settings.file_format = "PNG"
scene.render.image_settings.color_mode = "RGBA"
scene.view_settings.view_transform = "Standard"

# ------------------------------------------------------------------ poses (rotations in each bone's own axes: X = pitch forward/back)
P = rig.pose.bones
for pb in P:
    pb.rotation_mode = "QUATERNION"


def reset():
    for pb in P:
        pb.rotation_quaternion = (1, 0, 0, 0)
        pb.location = (0, 0, 0)
    rig.location = (0, 0, 0)
    rig.rotation_euler = (0, 0, 0)


def r(name, x=0.0, y=0.0, zr=0.0):
    """rotate a bone about the WORLD axes (degrees): x = pitch forward(-)/back(+), y = roll sideways, z = turn.
    The rotation is converted into the bone's own rest frame, so it does not depend on how the bone points."""
    from mathutils import Euler
    rest = P[name].bone.matrix_local.to_3x3()
    rw = Euler((math.radians(x), math.radians(y), math.radians(zr)), "XYZ").to_matrix()
    P[name].rotation_quaternion = (rest.inverted() @ rw @ rest).to_quaternion()


def aim_gun(amount=1.0, recoil=0.0):
    """hip-fire: upper arm a little forward, forearm up, so the gun (barrel down at rest) points at the camera.
    Small arm angles keep the mesh from stretching. The left arm only comes slightly forward."""
    r("upper_R", -(32 * amount) + recoil * 6)
    r("fore_R", -(58 * amount) + recoil * 8)
    r("upper_L", -14 * amount)
    r("fore_L", -30 * amount)


def pose(row, i):
    reset()
    k = i / 6.0
    w = 2 * math.pi * k
    if row == 0:  # idle: breathing, gun ready
        aim_gun(0.55)
        r("chest", 2 + 2 * math.sin(w))
        r("head", -2 * math.sin(w))
        P["hips"].location = (0, 0, 0.012 * math.sin(w))
    elif row == 1:  # strafe walk (legs stepping, body facing the camera)
        aim_gun(0.6)
        r("thigh_R", 28 * math.sin(w))
        r("shin_R", max(0, -40 * math.sin(w + 1.2)))
        r("thigh_L", -28 * math.sin(w))
        r("shin_L", max(0, 40 * math.sin(w + 1.2)))
        r("hips", 0, 0, 6 * math.sin(w))
        P["hips"].location = (0, 0, 0.02 * abs(math.sin(w)))
    elif row == 2:  # jump: crouch, launch, top, land
        aim_gun(0.5)
        hgt = [0.0, 0.0, 0.25, 0.42, 0.25, 0.0][i]
        crouch = [0.6, 1.0, 0.0, 0.0, 0.2, 0.8][i]
        r("thigh_R", -45 * crouch - 12 * (hgt > 0))
        r("thigh_L", -45 * crouch - 18 * (hgt > 0))
        r("shin_R", 75 * crouch + 25 * (hgt > 0))
        r("shin_L", 75 * crouch + 35 * (hgt > 0))
        r("chest", 12 * crouch)
        rig.location = (0, 0, -0.07 * H * crouch)
    elif row == 3:  # dodge: quick side lean and hop to his left
        aim_gun(0.4)
        k2 = math.sin(math.pi * k)
        rig.rotation_euler = (0, math.radians(-16 * k2), 0)
        rig.location = (0, 0, 0)
        r("thigh_R", -20 * k2, 0, -18 * k2)
        r("thigh_L", -10 * k2, 0, 10 * k2)
        r("shin_R", 30 * k2)
    elif row == 4:  # fire: recoil burst
        rec = [0.0, 1.0, 0.4, 1.0, 0.4, 0.0][i]
        aim_gun(1.0, rec)
        r("chest", -4 * rec)
        r("head", 3 * rec)
    elif row == 5:  # hit: knocked back
        k2 = [0.4, 1.0, 0.8, 0.5, 0.25, 0.0][i]
        aim_gun(0.4 * (1 - k2))
        r("chest", -22 * k2)
        r("head", -18 * k2)
        r("upper_L", -20 * k2, 0, 30 * k2)
        rig.location = (0, 0.12 * k2, 0)
    elif row == 6:  # death: falls back and down
        k2 = min(1.0, k * 1.2)
        aim_gun(0.3 * (1 - k2))
        rig.rotation_euler = (math.radians(-80 * k2 * k2), 0, 0)
        rig.location = (0, 0.4 * k2, 0.1 * math.sin(math.pi * k2))
        r("thigh_R", -30 * k2)
        r("thigh_L", -10 * k2)
        r("head", -20 * k2)
    bpy.context.view_layer.update()


# ------------------------------------------------------------------ render: frames/<char>_<row>_<col>.png (assembled by make_hunt_sheet.py)
FR = os.path.join(OUT, "frames")
os.makedirs(FR, exist_ok=True)
jobs = [(0, 0), (1, 2), (4, 1), (6, 5)] if PREVIEW else [(r, c) for r in range(7) for c in range(6)]
for row, col in jobs:
    pose(row, col)
    scene.render.filepath = os.path.join(FR, f"{CHAR}_{row}_{col}.png")
    bpy.ops.render.render(write_still=True)
    print("frame", row, col, flush=True)
