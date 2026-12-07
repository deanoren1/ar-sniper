"""Boss projectiles through the OpenAI image API (GitHub Actions, needs OPENAI_API_KEY).
For every portal boss: one 1536x1024 image with two versions of the boss's own projectile on a transparent
background, left = small simple (far away), right = big detailed (close to the player).
The boss's attack sheet is the reference, so the projectile matches its attack effect and colours.
usage: gen_boss_shots_openai.py <out_dir> [boss ...]
"""
import os
import sys
sys.path.insert(0, os.path.dirname(__file__))
from gen_boss_openai import generate

BOSSES = {
    # world: (boss folder, projectile)
    "tundra": ("glacier_titan", "a spinning frost boulder of jagged glowing blue ice crystals with a cold white core and a few ice shards around it"),
    "cyber": ("neon_overlord", "a magenta neon plasma orb with a white-hot core, thin glowing circuit rings orbiting it and small electric sparks"),
    "military": ("war_titan", "a heavy glowing artillery cannonball seen from the front, dark steel with a fiery orange-hot core and flames licking around it"),
    "industrial": ("ironhaul_titan", "a spinning heavy steel crate with yellow-black hazard stripes, wrapped in orange sparks"),
    "ruins": ("ruin_colossus", "an ancient carved stone rune disc glowing bright magenta from inside, with magenta energy crackling around it"),
    "market": ("bazaar_jinn", "a swirling magic orb of blue and gold genie smoke with a bright golden core and tiny stars"),
    "forest": ("forest_titan", "a mossy round boulder wrapped in green vines and leaves, with glowing pink crystals stuck in it"),
    "underwater": ("reef_titan", "a ball of swirling sea water with a glowing cyan core, bubbles and a small whirlpool spiral"),
    "space": ("asterox_prime", "a pink-violet plasma star with a white core and short spiky light rays"),
    "volcano": ("magma_king", "a molten lava ball with a dark cracked rock crust, glowing orange-yellow magma in the cracks and small embers"),
    "cloud": ("storm_titan", "a crackling ball of yellow-white lightning with jagged electric bolts around a bright core"),
}

PROMPT = ("Game VFX sprite for a mobile shooter, matching the style of the boss attack in the reference image: "
          "{what}. This is the projectile the boss fires at the player. "
          "Draw exactly two versions side by side, each centred in its own half of the image with wide empty margin: "
          "LEFT = small and simple version (as seen far away), RIGHT = big detailed version (as seen close up). "
          "Both compact and roughly round so they read well while flying toward the camera. "
          "Glossy chunky 3D-cartoon style, bright glowing core, coloured outer shell, thin dark outline. "
          "Fully transparent background. No character, no hands, no text, no frame, no floor, no shadow.")


def main():
    out = sys.argv[1]
    only = sys.argv[2:] or list(BOSSES)
    os.makedirs(out, exist_ok=True)
    for world in only:
        boss, what = BOSSES[world]
        ref = f"docs/sprites_src/chatgpt/bosses/{boss}/{boss}_attack2.webp"
        png = f"/tmp/{boss}_attack2.png"
        from PIL import Image
        Image.open(ref).convert("RGB").save(png)
        generate(PROMPT.format(what=what), [png], f"{out}/boss_shot_{world}.png")


if __name__ == "__main__":
    main()
