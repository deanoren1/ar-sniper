import sys,os,subprocess
import numpy as np
from PIL import Image
SRC='/home/claude/ar-sniper/docs/sprites_src/chatgpt'
OUT='/home/claude/ar-sniper/app/src/main/res/drawable-nodpi'
TOOL='/home/claude/ar-sniper/docs/tools/rig2build.py'
M={
 'ruins':[('relic_balloon','rig2_ruins_3_0'),('urn_creeper','rig2_ruins_2_0'),('vine_creeper','rig2_ruins_2_1'),('cursed_idol','rig2_ruins_0_0'),('relic_crawler','rig2_ruins_0_1'),('rune_spirit','rig2f_ruins_4_0')],
 'market':[('spice_octopus','rig2_market_1_0'),('lantern_balloon','rig2_market_3_0'),('pot_lurker','rig2_market_2_0'),('carpet_mimic','rig2_market_0_1'),('merchant_giant','rig2_market_0_0'),('dart_thrower','rig2_market_4_0'),('stall_bandit','rig2_market_4_1'),('magic_carpet_imp','rig2f_market_1_1')],
 'forest':[('moss_octopus','rig2_forest_1_0'),('spore_balloon','rig2_forest_3_0'),('pinecone_roller','rig2_forest_2_0'),('boulder_lurker','rig2_forest_2_1'),('granite_brute','rig2_forest_0_0'),('stump_mimic','rig2_forest_0_1'),('thorn_slinger','rig2_forest_4_0'),('leafwing_sprite','rig2f_forest_4_1')],
}
srcworld={'industrial':'industrial','cyber':'cyber','volcano':'volcano','cloud':'cloud','crystal':'crystal_cave','pirate':'pirate','ruins':'ruins','market':'bazaar','forest':'forest','underwater':'underwater','space':'space','candy':'candy','desert':'desert','haunted':'haunted'}
M.update({
 'industrial':[('warehouse_octopus','rig2_industrial_1_0'),('crate_balloon','rig2_industrial_3_0'),('crate_creeper','rig2_industrial_2_0'),('forklift_brute','rig2_industrial_0_0'),('oil_ooze','rig2_industrial_2_1'),('spark_gremlin','rig2_industrial_4_0'),('steam_drone','rig2f_industrial_4_1'),('conveyor_crawler','rig2_industrial_0_1')],
 'cyber':[('circuit_brute','rig2_cyber_0_0'),('spider_drone','rig2_cyber_0_1'),('spike_roller','rig2_cyber_2_0'),('cyber_cat','rig2_cyber_2_1'),('neon_balloon','rig2_cyber_3_0'),('goggle_snail','rig2_cyber_4_0'),('hacker_wraith','rig2f_cyber_4_1')],
 'cloud':[('storm_octopus','rig2_cloud_1_0'),('sky_balloon','rig2_cloud_3_0'),('cloud_lurker','rig2_cloud_2_0'),('sky_chest_mimic','rig2_cloud_0_1'),('gust_creep','rig2_cloud_2_1'),('thunder_brute','rig2_cloud_0_0'),('bolt_gunner','rig2_cloud_4_0'),('propeller_imp','rig2f_cloud_4_1')],
 'crystal':[('geode_octopus','rig2_crystal_1_0'),('prism_balloon','rig2_crystal_3_0'),('geode_lurker','rig2_crystal_2_0'),('crystal_chest_mimic','rig2_crystal_0_1'),('shard_creep','rig2_crystal_2_1'),('quartz_golem_brute','rig2_crystal_0_0'),('glow_gunner','rig2_crystal_4_0'),('glimmer_wisp','rig2f_crystal_4_1')],
 'pirate':[('buccaneer_octopus','rig2_pirate_1_0'),('powder_keg_balloon','rig2_pirate_3_0'),('barrel_lurker','rig2_pirate_2_0'),('treasure_chest_mimic','rig2_pirate_0_1'),('barnacle_creep','rig2_pirate_2_1'),('anchor_brute','rig2_pirate_0_0'),('cannon_gunner','rig2_pirate_4_0'),('sail_wraith','rig2f_pirate_4_1')],
 'underwater':[('deep_diver_octopus','rig2_underwater_1_0'),('tidal_spiker','rig2f_underwater_4_0'),('depth_torpedo','rig2f_underwater_1_1'),('treasure_creeper','rig2_underwater_2_0'),('ink_ooze','rig2_underwater_2_1'),('coral_brute','rig2_underwater_0_0'),('wreck_crawler','rig2_underwater_0_1'),('anchor_gremlin','rig2_underwater_4_1')],
 'space':[('astro_octopus','rig2_space_1_0'),('planet_balloon','rig2_space_3_0'),('crater_lurker','rig2_space_2_0'),('satellite_mimic','rig2_space_0_1'),('crystal_creep','rig2_space_2_1'),('mech_alien_brute','rig2_space_0_0'),('ray_gunner','rig2_space_4_0'),('ufo_eye','rig2f_space_4_1')],
 'candy':[('gumball_gobbler','rig2_candy_1_0'),('gumball_balloon','rig2_candy_3_0'),('cupcake_lurker','rig2_candy_2_0'),('candy_box_mimic','rig2_candy_0_1'),('taffy_crawler','rig2_candy_2_1'),('jawbreaker_brute','rig2_candy_0_0'),('sprinkle_gunner','rig2_candy_4_0'),('cotton_candy_imp','rig2f_candy_4_1')],
 'desert':[('sand_octopus','rig2_desert_1_0'),('sunstone_balloon','rig2_desert_3_0'),('dune_lurker','rig2_desert_2_0'),('pharaoh_chest_mimic','rig2_desert_0_1'),('cactus_creep','rig2_desert_2_1'),('sandstone_golem_brute','rig2_desert_0_0'),('mirage_slinger','rig2_desert_4_0'),('dust_devil_imp','rig2f_desert_4_1')],
 'haunted':[('phantom_octopus','rig2_haunted_1_0'),('ghost_lantern_balloon','rig2_haunted_3_0'),('grave_lurker','rig2_haunted_2_0'),('coffin_mimic','rig2_haunted_0_1'),('shadow_creep','rig2_haunted_2_1'),('stitched_brute','rig2_haunted_0_0'),('hex_slinger','rig2_haunted_4_0'),('wisp_wraith','rig2f_haunted_4_1')],
    'volcano':[('magma_octopus','rig2_volcano_1_0'),('ember_balloon','rig2_volcano_3_0'),('lava_lurker','rig2_volcano_2_0'),('rock_mimic','rig2_volcano_0_1'),('obsidian_brute','rig2_volcano_0_0'),('flame_slinger','rig2_volcano_4_0'),('cinder_wing','rig2f_volcano_1_1'),('ash_wraith','rig2f_volcano_4_1')],
})
def keyof(p):
    a=np.asarray(Image.open(p).convert('RGB')).astype(int)
    c=np.concatenate([a[:8,:8].reshape(-1,3),a[:8,-8:].reshape(-1,3),a[-8:,:8].reshape(-1,3)]).mean(0)
    return 'green' if c[1]>c[2] else 'blue'
for arena,lst in M.items():
    if len(sys.argv)>1 and arena not in sys.argv[1:]: continue
    for name,out in lst:
        d=f'{SRC}/{srcworld[arena]}/{name}'
        ps=[]
        for k in range(1,5):
            p=f'/tmp/rb_{name}_{k}.png'; Image.open(f'{d}/sheet{k}.webp').convert('RGB').save(p); ps.append(p)
        kind=keyof(ps[0])
        r=subprocess.run(['python3',TOOL,kind,*ps,f'{OUT}/{out}.webp',f'/home/claude/rigbuild/{out}.jpg'],capture_output=True,text=True)
        print(out,kind,r.stdout.strip()[-200:],r.stderr[-300:])
