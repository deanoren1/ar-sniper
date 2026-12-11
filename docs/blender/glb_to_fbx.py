"""GLB -> FBX with embedded textures, for Mixamo. Run: blender -b -P glb_to_fbx.py -- <in.glb> <out.fbx>"""
import sys
import bpy

a = sys.argv[sys.argv.index("--") + 1:]
bpy.ops.wm.read_factory_settings(use_empty=True)
bpy.ops.import_scene.gltf(filepath=a[0])
for o in list(bpy.data.objects):
    if o.type != "MESH":
        bpy.data.objects.remove(o)
bpy.ops.object.select_all(action="SELECT")
bpy.context.view_layer.objects.active = [o for o in bpy.data.objects if o.type == "MESH"][0]
bpy.ops.object.transform_apply(location=True, rotation=True, scale=True)
bpy.ops.export_scene.fbx(filepath=a[1], use_selection=False, path_mode="COPY", embed_textures=True, apply_scale_options="FBX_SCALE_ALL")
print("saved", a[1])
