# SnapBoo – Crystal Hunt opponents: auto-rig Meshy characters + attach weapons.
# Run inside Blender (Scripting tab -> Open -> Run Script).
import bpy, os, json, traceback, math
from mathutils import Vector, Matrix

DL = os.path.join(os.path.expanduser("~"), "Downloads")
OUT = os.path.join(DL, "SnapBoo_rig")
os.makedirs(OUT, exist_ok=True)
LOG = []
def log(*a):
    s = " ".join(str(x) for x in a); print(s); LOG.append(s)

# joint estimates in glTF space (x, y-up, z-forward); negative x = character's RIGHT
JOINTS = {
 "Frostfang_Titan": {'head_top': (0, 0.93, -0.121), 'head': (0, 0.55, 0.015), 'neck': (0, 0.38, 0.011), 'chest': (0, 0.15, -0.013), 'spine': (0, -0.05, 0.04), 'hips': (0, -0.28, -0.064), 'shoulder': (-0.28, 0.22, -0.052), 'elbow': (-0.5, -0.08, -0.031), 'wrist': (-0.47, -0.33, 0.077), 'hand_end': (-0.47, -0.48, 0.113), 'thigh': (-0.18, -0.35, -0.031), 'knee': (-0.32, -0.66, -0.002), 'ankle': (-0.32, -0.88, 0.064), 'toe': (-0.32, -0.95, 0.298)},
 "Molten_Horned_Behemoth": {'head_top': (0, 0.75, 0.03), 'head': (0, 0.45, 0.039), 'neck': (0, 0.3, 0.048), 'chest': (0, 0.08, 0.023), 'spine': (0, -0.15, -0.081), 'hips': (0, -0.4, -0.076), 'shoulder': (-0.33, 0.17, -0.054), 'elbow': (-0.65, -0.2, -0.035), 'wrist': (-0.62, -0.47, 0.075), 'hand_end': (-0.62, -0.63, 0.095), 'thigh': (-0.18, -0.48, -0.102), 'knee': (-0.27, -0.72, -0.156), 'ankle': (-0.27, -0.88, -0.103), 'toe': (-0.27, -0.95, 0.151)},
}
# Weapon holds (glTF character space: x = character's left, y = up, z = forward).
# origin = where the weapon's own origin sits; grips are points on the weapon (weapon glTF space).
WEAPONS = {
 # Rifle, shouldered: stock tucked into right shoulder, right fist on pistol grip,
 # left hand supporting under the front of the receiver, barrel level and forward.
 "Frostfang_Titan": dict(file="Frostbite_Blaster", length=0.95, parent="chest",
     origin=(-0.10, 0.13, 0.50),
     grip_R=(0.50, -0.14, 0.0), dir_R=(0.25, -0.55, 0.80),
     grip_L=(-0.02, -0.02, 0.0), dir_L=(-0.45, 0.35, 0.82),
     lean=8, head=12),
 # Heavy gatling, hip-fire: rear grip at right hip, left hand on the top carry handle,
 # barrel level and forward at waist height, torso braced.
 "Molten_Horned_Behemoth": dict(file="Inferno_Gatling_Blaster", length=1.05, parent="spine",
     origin=(-0.28, -0.17, 0.58),
     grip_R=(0.72, -0.22, 0.0), dir_R=(0.15, -0.60, 0.79),
     grip_L=(0.22, 0.38, 0.0), dir_L=(-0.30, -0.25, 0.92),
     lean=10, head=6),
}

def g2b(p, mirror=False):
    x, y, z = p
    if mirror: x = -x
    return Vector((x, -z, y))

def glb(name):
    c = [os.path.join(DL, f) for f in os.listdir(DL) if f.startswith("Meshy_AI_" + name) and f.endswith(".glb")]
    if not c: raise FileNotFoundError(name)
    p = max(c, key=os.path.getmtime)      # newest download (the 15k remesh)
    log("  using", os.path.basename(p))
    return p

def import_glb(path):
    before = set(bpy.data.objects)
    bpy.ops.import_scene.gltf(filepath=path)
    new = [o for o in bpy.data.objects if o not in before]
    meshes = [o for o in new if o.type == 'MESH']
    bpy.ops.object.select_all(action='DESELECT')
    for o in meshes: o.select_set(True)
    bpy.context.view_layer.objects.active = meshes[0]
    if len(meshes) > 1: bpy.ops.object.join()
    ob = bpy.context.view_layer.objects.active
    ob.parent = None
    bpy.ops.object.transform_apply(location=True, rotation=True, scale=True)
    for o in new:
        if o.name in bpy.data.objects and o != ob and o.type == 'EMPTY':
            bpy.data.objects.remove(o)
    return ob

def set_active(o):
    bpy.ops.object.select_all(action='DESELECT')
    o.select_set(True); bpy.context.view_layer.objects.active = o

def build_armature(name, J):
    arm = bpy.data.armatures.new(name + "_Armature")
    rig = bpy.data.objects.new(name + "_Rig", arm)
    bpy.context.collection.objects.link(rig)
    rig.show_in_front = True
    set_active(rig); bpy.ops.object.mode_set(mode='EDIT')
    eb = arm.edit_bones
    def bone(n, h, t, parent=None, connect=False):
        b = eb.new(n); b.head = h; b.tail = t
        if parent: b.parent = eb[parent]; b.use_connect = connect
        return b
    P = lambda k, m=False: g2b(J[k], m)
    bone("root", Vector((0, 0, P('toe').z)), Vector((0, 0.3, P('toe').z)))
    bone("hips", P('hips'), P('spine'), "root")
    bone("spine", P('spine'), P('chest'), "hips", True)
    bone("chest", P('chest'), P('neck'), "spine", True)
    bone("neck", P('neck'), P('head'), "chest", True)
    bone("head", P('head'), P('head_top'), "neck", True)
    for side, m in (("R", False), ("L", True)):
        sh = P('shoulder', m)
        clav = Vector((sh.x * 0.25, sh.y, sh.z))
        bone("shoulder." + side, clav, sh, "chest")
        bone("upper_arm." + side, sh, P('elbow', m), "shoulder." + side, True)
        bone("forearm." + side, P('elbow', m), P('wrist', m), "upper_arm." + side, True)
        bone("hand." + side, P('wrist', m), P('hand_end', m), "forearm." + side, True)
        bone("thigh." + side, P('thigh', m), P('knee', m), "hips")
        bone("shin." + side, P('knee', m), P('ankle', m), "thigh." + side, True)
        bone("foot." + side, P('ankle', m), P('toe', m), "shin." + side, True)
    bpy.ops.object.mode_set(mode='OBJECT')
    return rig

def skin(mesh, rig):
    # weights computed on a watertight voxel proxy, then transferred (Meshy meshes often break bone-heat)
    set_active(mesh)
    bpy.ops.object.duplicate()
    proxy = bpy.context.view_layer.objects.active
    proxy.name = mesh.name + "_proxy"
    mod = proxy.modifiers.new("vox", 'REMESH'); mod.mode = 'VOXEL'; mod.voxel_size = 0.018
    bpy.ops.object.modifier_apply(modifier=mod.name)
    bpy.ops.object.select_all(action='DESELECT')
    proxy.select_set(True); rig.select_set(True); bpy.context.view_layer.objects.active = rig
    bpy.ops.object.parent_set(type='ARMATURE_AUTO')
    used = set()
    for v in proxy.data.vertices:
        for g in v.groups:
            if g.weight > 0.01: used.add(g.group)
    empty = [vg.name for vg in proxy.vertex_groups if vg.index not in used]
    log("  proxy verts", len(proxy.data.vertices), "groups", len(proxy.vertex_groups), "weakly/unweighted:", empty)
    set_active(mesh)
    dt = mesh.modifiers.new("wt", 'DATA_TRANSFER'); dt.object = proxy
    dt.use_vert_data = True; dt.data_types_verts = {'VGROUP_WEIGHTS'}
    dt.vert_mapping = 'POLYINTERP_NEAREST'
    dt.layers_vgroup_select_src = 'ALL'; dt.layers_vgroup_select_dst = 'NAME'
    bpy.ops.object.datalayout_transfer(modifier=dt.name)
    bpy.ops.object.modifier_apply(modifier=dt.name)
    bpy.data.objects.remove(proxy)
    mesh.parent = rig
    am = mesh.modifiers.new("Armature", 'ARMATURE'); am.object = rig
    log("  mesh groups", len(mesh.vertex_groups))

def nrm(v): v = Vector(v); return v / v.length

def weapon_rig(rig, mesh, J, W):
    w = import_glb(glb(W["file"])); w.name = W["file"]
    xs = [v.co.x for v in w.data.vertices]
    s = W["length"] / (max(xs) - min(xs))
    R = Matrix.Rotation(math.radians(90), 4, 'Z')          # weapon muzzle (-X) -> character forward (-Y)
    O = g2b(W["origin"])
    wpt = lambda p: O + R @ (g2b(p) * s)
    arm = rig.data
    hl = {sd: (g2b(J['hand_end'], sd == "L") - g2b(J['wrist'], sd == "L")).length for sd in "RL"}
    set_active(rig); bpy.ops.object.mode_set(mode='EDIT')
    eb = arm.edit_bones
    wb = eb.new("weapon"); wb.head = O; wb.tail = O + Vector((0, -0.25, 0)); wb.parent = eb[W["parent"]]; wb.use_deform = False
    for sd in "RL":
        fist = wpt(W["grip_" + sd]); d = g2b(nrm(W["dir_" + sd]))
        wrist = fist - d * hl[sd] * 0.5
        t = eb.new("ik_hand." + sd); t.head = wrist; t.tail = wrist + d * hl[sd]; t.parent = wb; t.use_deform = False
    bpy.ops.object.mode_set(mode='POSE')
    pb = rig.pose.bones
    for sd in "RL":
        ik = pb["forearm." + sd].constraints.new('IK')
        ik.target = rig; ik.subtarget = "ik_hand." + sd; ik.chain_count = 2
        cr = pb["hand." + sd].constraints.new('COPY_ROTATION')
        cr.target = rig; cr.subtarget = "ik_hand." + sd
    for b in pb: b.rotation_mode = 'XYZ'
    pb["spine"].rotation_euler = (math.radians(W["lean"]), 0, 0)
    pb["head"].rotation_euler = (math.radians(W["head"]), 0, 0)
    bpy.ops.object.mode_set(mode='OBJECT')
    mw = Matrix.Translation(O) @ R @ Matrix.Scale(s, 4)
    w.parent = rig; w.parent_type = 'BONE'; w.parent_bone = "weapon"
    bpy.context.view_layer.update()
    w.matrix_world = mw
    # report reach
    for sd in "RL":
        sh = g2b(J['shoulder'], sd == "L"); wr = rig.pose.bones["ik_hand." + sd].head
        reach = (g2b(J['elbow'], sd == "L") - sh).length + (g2b(J['wrist'], sd == "L") - g2b(J['elbow'], sd == "L")).length
        log("  hand", sd, "needs", round((wr - sh).length, 3), "arm reach", round(reach, 3))
    log("  weapon", W["file"], "scale", round(s, 3))
    return w


# ---------------- animations (procedural, in place, 24 fps) ----------------
from mathutils import Quaternion
KEYB = ["root", "hips", "spine", "chest", "neck", "head", "thigh.L", "thigh.R", "shin.L", "shin.R", "foot.L", "foot.R", "weapon"]
AX = {"x": Vector((1, 0, 0)), "y": Vector((0, 1, 0)), "z": Vector((0, 0, 1))}
def sm(t): t = max(0.0, min(1.0, t)); return t * t * (3 - 2 * t)
def seg(t, a, b): return sm((t - a) / (b - a)) if b > a else float(t >= a)
def pulse(t, a, peak, b):
    if t < a or t > b: return 0.0
    return sm((t - a) / (peak - a)) if t < peak else 1 - sm((t - peak) / (b - peak))

def apply_pose(rig, rots, locs):
    for n in KEYB:
        pb = rig.pose.bones[n]; M = pb.bone.matrix_local.to_3x3(); Mi = M.inverted()
        R = Matrix.Identity(3)
        for ax, deg in rots.get(n, []):
            R = Matrix.Rotation(math.radians(deg), 3, AX[ax]) @ R
        pb.rotation_mode = 'QUATERNION'
        pb.rotation_quaternion = (Mi @ R @ M).to_quaternion()
        pb.location = Mi @ Vector(locs.get(n, (0, 0, 0)))

def P(): return {}, {}
def add(d, n, ax, deg): d.setdefault(n, []).append((ax, deg))
def addl(d, n, v): d[n] = tuple(a + b for a, b in zip(d.get(n, (0, 0, 0)), v))

def base(W, rots, locs, lean=None):
    add(rots, "spine", "x", W["lean"] if lean is None else lean)
    add(rots, "head", "x", W["head"])

def legs_run(rots, t, amp=34, kne=40):
    for sd, ph in (("L", 0.0), ("R", 0.5)):
        s = math.sin(2 * math.pi * (t + ph))
        add(rots, "thigh." + sd, "x", -amp * s)
        add(rots, "shin." + sd, "x", 12 + kne * max(0.0, math.cos(2 * math.pi * (t + ph))))
        add(rots, "foot." + sd, "x", -10 * s)

def crouch(rots, locs, k, depth):
    # bend both legs by k (0..1); hips drop by depth*k
    for sd in "LR":
        add(rots, "thigh." + sd, "x", -38 * k); add(rots, "shin." + sd, "x", 70 * k); add(rots, "foot." + sd, "x", -32 * k)
    addl(locs, "hips", (0, 0, -depth * k))

def pose_fn(name, W, t):
    r, l = P(); heavy = W["file"].startswith("Inferno")
    if name == "idle":
        s = math.sin(2 * math.pi * t)
        base(W, r, l); add(r, "chest", "x", 2 * s); addl(l, "hips", (0, 0, -0.008 + 0.008 * s))
        addl(l, "weapon", (0, 0, 0.006 * s)); add(r, "weapon", "x", -1.2 * s)
        crouch(r, l, 0.12, 0.05)
    elif name == "run":
        base(W, r, l, W["lean"] + 12); legs_run(r, t)
        addl(l, "hips", (0, 0, -0.025 + 0.022 * math.cos(4 * math.pi * t)))
        add(r, "hips", "z", 8 * math.sin(2 * math.pi * t)); add(r, "chest", "z", -7 * math.sin(2 * math.pi * t))
        addl(l, "weapon", (0, 0, 0.012 * math.cos(4 * math.pi * t)))
    elif name in ("strafe_L", "strafe_R"):
        sg = 1 if name == "strafe_L" else -1
        base(W, r, l); crouch(r, l, 0.18, 0.06)
        add(r, "hips", "y", 7 * sg)
        for sd, ph in (("L", 0.0), ("R", 0.5)):
            s = math.sin(2 * math.pi * (t + ph))
            add(r, "thigh." + sd, "y", -16 * s * sg)
            add(r, "shin." + sd, "x", 25 * max(0.0, math.cos(2 * math.pi * (t + ph))))
        addl(l, "hips", (0, 0, 0.018 * math.cos(4 * math.pi * t)))
    elif name == "jump":
        base(W, r, l)
        k = pulse(t, 0.0, 0.18, 0.32) + pulse(t, 0.72, 0.82, 1.0)
        crouch(r, l, k, 0.10)
        u = (t - 0.28) / 0.48
        if 0 <= u <= 1:
            addl(l, "root", (0, 0, 0.5 * 4 * u * (1 - u)))
            tuck = math.sin(math.pi * u)
            for sd in "LR":
                add(r, "thigh." + sd, "x", -30 * tuck); add(r, "shin." + sd, "x", 55 * tuck)
            add(r, "spine", "x", 6 * tuck)
    elif name in ("dodge_L", "dodge_R"):
        sg = 1 if name == "dodge_L" else -1
        k = pulse(t, 0.0, 0.3, 1.0)
        base(W, r, l); crouch(r, l, 0.35 * k + 0.1, 0.08)
        add(r, "hips", "y", 20 * sg * k); add(r, "chest", "y", 8 * sg * k)
        add(r, "thigh." + ("L" if sg > 0 else "R"), "y", -22 * sg * k)
        u = t / 0.7
        if u <= 1: addl(l, "root", (0, 0, 0.14 * 4 * u * (1 - u)))
    elif name == "fire":
        base(W, r, l); crouch(r, l, 0.15, 0.05)
        if heavy:
            j = math.sin(2 * math.pi * 2 * t)
            addl(l, "weapon", (0, 0.015 + 0.01 * j, 0.004 * j)); add(r, "weapon", "x", -1.5 - 1.0 * j)
            add(r, "chest", "x", -2 + 1.0 * j); add(r, "head", "x", -1)
        else:
            e = (t / 0.12) if t < 0.12 else math.exp(-(t - 0.12) * 9)
            addl(l, "weapon", (0, 0.07 * e, 0.012 * e)); add(r, "weapon", "x", -11 * e)
            add(r, "chest", "x", -4 * e); add(r, "head", "x", -3 * e)
    elif name == "hit":
        e = (t / 0.15) if t < 0.15 else math.exp(-(t - 0.15) * 6)
        base(W, r, l); crouch(r, l, 0.15 + 0.2 * e, 0.06)
        add(r, "spine", "x", -16 * e); add(r, "chest", "z", 8 * e); add(r, "head", "x", -18 * e)
        addl(l, "hips", (0, 0.05 * e, 0)); add(r, "weapon", "x", -10 * e)
    elif name == "death":
        base(W, r, l)
        k = pulse(t, 0.0, 0.25, 0.55) * 0.6 + seg(t, 0.25, 0.55) * 0.4
        crouch(r, l, k, 0.12)
        add(r, "spine", "x", -18 * seg(t, 0.0, 0.25)); add(r, "head", "x", -22 * seg(t, 0.0, 0.2))
        f = seg(t, 0.25, 0.8) ** 2
        add(r, "root", "x", -84 * f)
        addl(l, "root", (0, 0.15 * f, 0.22 * f))
        add(r, "weapon", "x", 105 * seg(t, 0.35, 0.85))
        b = pulse(t, 0.8, 0.86, 0.95)
        addl(l, "root", (0, 0, 0.04 * b))
    else:
        base(W, r, l)
    return r, l

ANIMS = [("idle", 32, True), ("run", 16, True), ("strafe_L", 16, True), ("strafe_R", 16, True),
         ("jump", 26, False), ("dodge_L", 14, False), ("dodge_R", 14, False),
         ("fire", 8, True), ("hit", 12, False), ("death", 36, False)]

def make_anims(rig, W):
    if rig.animation_data is None: rig.animation_data_create()
    acts = []
    for name, n, loop in ANIMS:
        act = bpy.data.actions.new(rig.name.replace("_Rig", "") + "_" + name); act.use_fake_user = True
        rig.animation_data.action = act
        for f in range(n + (1 if loop else 0)):
            t = (f % n) / n if loop else f / max(1, n - 1)
            rots, locs = pose_fn(name, W, t)
            apply_pose(rig, rots, locs)
            for b in KEYB:
                pb = rig.pose.bones[b]
                pb.keyframe_insert("rotation_quaternion", frame=f + 1)
                pb.keyframe_insert("location", frame=f + 1)
        acts.append((name, act, n))
    log("  anims", [a[0] for a in acts])
    return acts

def use_action(rig, act):
    rig.animation_data.action = act
    if hasattr(rig.animation_data, "action_slot") and len(getattr(act, "slots", [])):
        rig.animation_data.action_slot = act.slots[0]

def preview_anims(rig, cam, acts, name, h):
    sc = bpy.context.scene
    sc.render.resolution_x = 360; sc.render.resolution_y = 360
    a = math.radians(35); d = 6
    cam.location = Vector((d * math.sin(a), -d * math.cos(a), h * 0.05)); cam.rotation_euler = (math.radians(90), 0, a)
    cam.data.ortho_scale = h * 1.5
    for an, act, n in acts:
        use_action(rig, act)
        for i in range(6):
            f = 1 + round(i * (n - 1) / 5)
            sc.frame_set(f)
            sc.render.filepath = os.path.join(OUT, "anim", f"{name}_{an}_{i}.png")
            bpy.ops.render.render(write_still=True)

def setup_render(target, h):
    sc = bpy.context.scene
    try: sc.render.engine = 'BLENDER_WORKBENCH'
    except Exception: pass
    sh = sc.display.shading; sh.light = 'STUDIO'; sh.color_type = 'TEXTURE'
    sc.render.resolution_x = 800; sc.render.resolution_y = 800
    sc.render.film_transparent = False
    cam = bpy.data.objects.get("PreviewCam")
    if not cam:
        cam = bpy.data.objects.new("PreviewCam", bpy.data.cameras.new("PreviewCam"))
        sc.collection.objects.link(cam)
    cam.data.type = 'ORTHO'; cam.data.ortho_scale = h * 1.35
    sc.camera = cam
    return cam

def shoot(cam, angle_deg, path, h):
    a = math.radians(angle_deg); d = 6
    cam.location = Vector((d * math.sin(a), -d * math.cos(a), h * 0.05))
    cam.rotation_euler = (math.radians(90), 0, a)
    bpy.context.scene.render.filepath = path
    bpy.ops.render.render(write_still=True)

def aim_pose(rig, on=True):
    pb = rig.pose.bones
    for b in pb: b.rotation_mode = 'XYZ'; b.rotation_euler = (0, 0, 0)
    if on:
        pb["upper_arm.R"].rotation_euler = (math.radians(-55), 0, 0)
        pb["forearm.R"].rotation_euler = (math.radians(-35), 0, 0)
        pb["upper_arm.L"].rotation_euler = (math.radians(-60), 0, math.radians(-25))
        pb["forearm.L"].rotation_euler = (math.radians(-40), 0, 0)
        pb["thigh.L"].rotation_euler = (math.radians(-25), 0, 0)
        pb["shin.L"].rotation_euler = (math.radians(35), 0, 0)
        pb["head"].rotation_euler = (math.radians(10), 0, 0)

def export_game_glb(rig, name):
    for img in bpy.data.images:
        if img.size[0] > 1024:
            img.scale(1024, 1024)
    bpy.ops.object.select_all(action='DESELECT')
    rig.select_set(True)
    for c in rig.children_recursive: c.select_set(True)
    bpy.context.view_layer.objects.active = rig
    path = os.path.join(OUT, f"{name}.glb")
    bpy.ops.export_scene.gltf(filepath=path, export_format='GLB', use_selection=True,
        export_animations=True, export_animation_mode='ACTIONS', export_force_sampling=True,
        export_frame_step=1, export_def_bones=False, export_image_format='JPEG', export_jpeg_quality=85,
        export_apply=False, export_yup=True)
    log("  exported", path, round(os.path.getsize(path) / 1e6, 2), "MB")

def run(name):
    log("==", name)
    if bpy.context.object and bpy.context.object.mode != 'OBJECT':
        bpy.ops.object.mode_set(mode='OBJECT')
    for o in list(bpy.data.objects): bpy.data.objects.remove(o)
    for a in list(bpy.data.actions): bpy.data.actions.remove(a)
    os.makedirs(os.path.join(OUT, 'anim'), exist_ok=True)
    J = JOINTS[name]
    mesh = import_glb(glb(name)); mesh.name = name
    rig = build_armature(name, J)
    skin(mesh, rig)
    weapon_rig(rig, mesh, J, WEAPONS[name])
    h = J['head_top'][1] - J['toe'][1] + 0.15
    cam = setup_render(mesh, h)
    for ang, tag in ((0, "front"), (35, "34"), (90, "side"), (-40, "34L")):
        shoot(cam, ang, os.path.join(OUT, f"{name}_aim_{tag}.png"), h)
    acts = make_anims(rig, WEAPONS[name])
    preview_anims(rig, cam, acts, name, h)
    use_action(rig, acts[0][1])
    bpy.ops.wm.save_as_mainfile(filepath=os.path.join(OUT, f"{name}_rigged.blend"))
    export_game_glb(rig, name)
    log("  saved", name)

for n in JOINTS:
    try: run(n)
    except Exception:
        log("ERROR in", n); log(traceback.format_exc())
open(os.path.join(OUT, "rig_log.txt"), "w").write("\n".join(LOG))
