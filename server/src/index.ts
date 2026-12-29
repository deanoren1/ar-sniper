/**
 * SnapBoo: שרת חדרים למשחק משותף.
 *
 * השרת הוא ממסר בלבד: הוא לא מכיר את המשחק. שחקן אחד (המארח) מריץ את המנוע ושולח מצב, האחרים שולחים קלט.
 * כל הודעה (טקסט או בינארי) מועברת לשאר החדר כמו שהיא. כך השרת זול: בלי מסד נתונים, ובלי לפענח הודעות.
 *
 * נקודות קצה:
 *   GET /create        -> {"code":"K7M2P"}  (קוד חדר חדש)
 *   GET /room/<CODE>   -> WebSocket (Upgrade). הראשון בחדר הוא host, האחרים guest.
 *
 * הודעות שהשרת עצמו שולח (טקסט JSON):
 *   {"t":"hello","id":<מספר>,"role":"host"|"guest","peers":<כמה בחדר>}   אליך, בחיבור
 *   {"t":"join","id":<מספר>,"role":"guest","peers":<n>}                 לאחרים כשמישהו הצטרף
 *   {"t":"leave","id":<מספר>,"peers":<n>}                               כשמישהו עזב
 *   {"t":"closed","reason":"host-left"}                                 כשהמארח עזב (החדר נסגר)
 * שליחת הטקסט "ping" מחזירה "pong".
 */

import { LAB_HTML } from "./lab";
import { PRIVACY_HTML, CONTACT_EMAIL } from "./privacy";
import { ADMIN_HTML } from "./admin";

export interface Env {
  ROOMS: DurableObjectNamespace;
  QUOTA: DurableObjectNamespace;
  /** עולמות קהילה: תמונות ב-R2 ואינדקס (SQLite) ב-Durable Object אחד */
  WORLDS: R2Bucket;
  WORLDS_INDEX: DurableObjectNamespace;
  /** מפתח Gemini (סוד בשרת בלבד, לא באפליקציה) */
  GEMINI_API_KEY?: string;
  /** מפתח OpenAI (סוד בשרת בלבד). אם קיים הוא ברירת המחדל לעיבוד */
  OPENAI_API_KEY?: string;
  OPENAI_IMAGE_MODEL?: string;
  OPENAI_IMAGE_QUALITY?: string;
  /** מפתח Muapi האמיתי (סוד בשרת בלבד) ומפתח ה-Sandbox שלהם (נתוני דמה, בלי עלות) */
  MUAPI_KEY?: string;
  MUAPI_KEY_TEST?: string;
  /** מפתח עמוד הבדיקה /admin (סוד בשרת). בלי מפתח העמוד כבוי */
  ADMIN_KEY?: string;
  /** תקרת עיבודים יומית לכל המשתמשים יחד (ברירת מחדל 100) */
  DAILY_BUDGET?: string;
  /** כמה עיבודים חינם ביום לכל מכשיר (ברירת מחדל 20 בזמן בדיקות) */
  DAILY_PER_DEVICE?: string;
  /** מפתח הבעלים (סוד בשרת בלבד): מי ששולח אותו בכותרת x-owner עוקף את המכסות */
  OWNER_KEY?: string;
}

const GEMINI_MODEL = "gemini-2.5-flash-image";
const MAX_UPLOAD_BYTES = 1_200_000;
const PROMPTS: Record<string, string> = {
  tundra:
    "Transform this exact photo into a dramatic frozen tundra winter scene, photorealistic and highly detailed, like a still from a AAA game. " +
    "Heavy fresh snow settled on every upward-facing surface (floor, ledges, tops of objects), thick frost and ice crystals on walls and objects, " +
    "icicles hanging from overhead edges, a glossy icy reflective floor with patches of snow. " +
    "Cold cinematic lighting with deep blue shadows and soft cyan highlights, but keep natural color variety: warm lights and colored objects stay recognizable under the frost. " +
    "Keep the full depth of the scene: the far end must stay clearly visible and detailed, with only a light haze and no white fog wall. " +
    "Sharp, high contrast, fine detail, not blurry, not monochrome. " +
    "Keep the exact same camera, framing and composition, and the exact position, size and shape of every wall, pillar, object and opening. " +
    "Do not add, remove or move anything. No people, no text.",
  tundra_mid:
    "Transform this exact photo into a dramatic frozen tundra winter scene, photorealistic and highly detailed, like a still from a AAA game. " +
    "Heavy fresh snow settled on every upward-facing surface (floor, ledges, tops of objects), thick frost and ice crystals on walls and objects, " +
    "icicles hanging from overhead edges, a glossy icy reflective floor with patches of snow. " +
    "Cold cinematic lighting with deep blue shadows and soft cyan highlights, but keep natural color variety: warm lights and colored objects stay recognizable under the frost. " +
    "Keep the full depth of the scene: the far end must stay clearly visible and detailed, with only a light haze and no white fog wall. " +
    "Sharp, high contrast, fine detail, not blurry, not monochrome. " +
    "Keep the exact same camera, framing and composition, and the exact position, size and shape of every wall, pillar, object and opening. " +
    "Do not add, remove or move anything. No people, no text.",
  tundra_toon: "Transform this exact photo into a frozen ice world, stylized 3D mobile game art like a polished cartoon shooter level: vivid saturated blues and cyans, glossy smooth surfaces, crisp clean shapes, bright and punchy. Thick snow on every upward-facing surface, large glossy icicles hanging from every overhead edge and railing, big translucent blue ice crystal clusters growing from the bases of walls and corners, frosted walls, a shiny wet icy floor with strong reflections. Glowing cold-blue lights, warm orange lamps kept as accents. Far end clearly visible with light blue haze. Keep the exact camera, framing and the position and shape of every wall, pillar, object and opening. No people, no creatures, no text. Keep exact dimensions; no crop.",
  tundra_toon2: "Transform this exact photo into a frozen ice world at night, stylized 3D mobile game art like a polished cartoon shooter level. Deep saturated dark blues, strong contrast, glossy surfaces, crisp shapes. Thick snow on upward surfaces, large glossy icicles on overhead edges and railings, translucent blue ice crystals along walls and in corners, frosted walls. Reduce excessive ice decoration by 20%. Keep all original objects exactly in place, size and shape, clearly visible and recognizable. Ice must never cover or obscure objects. Wet icy floor with strong reflections, warm orange lamps, cyan rim lighting. Far end sharp, minimal haze. Keep central gameplay area open and monsters clearly visible. Same camera and framing. No people, creatures or text. Exact dimensions, no crop.",
  tundra_toon3: "Transform this exact photo into a magical frozen ice fortress, stylized 3D mobile game art like a polished cartoon shooter level: rich saturated blues and cyans, deep shadows, glossy surfaces, crisp clean shapes. Walls and pillars partly encased in thick clear blue ice, huge glowing ice crystal clusters that emit soft cyan light at the bases of walls and in corners, long heavy icicles on every overhead edge, snow drifts on ledges. Shiny icy floor with bright reflections of the glowing crystals. Warm orange lamps as accents. Far end clearly visible. Keep the exact camera, framing and the position and shape of every wall, pillar, object and opening; the floor center stays open. No people, no creatures, no text. Keep exact dimensions; no crop.",
  tundra_v4: "Apply a FROZEN TUNDRA visual skin to this exact photo: a fixed game level, not a new scene. Keep the exact camera, composition, geometry and every object (pillars, platforms, railings, cabinets, windows, doors, barriers, bollards, speed bumps, walls, ceiling, pipes) in the same place, size, shape and silhouette; they are monster hiding spots. Never move, remove, merge, hide or add large objects. Change only materials and lighting: thick frost and ice on surfaces, icicles on edges and ceilings, glowing blue ice crystals beside structures, frosted glass, snow along floor edges, glossy cracked icy floor with reflections, cyan and arctic-blue light, warm orange lamps, distant fog. Stylized 3D cartoon game art like Brawl Stars. No characters, weapons, UI or text. Exact size, no crop.",
  tundra_v5: "Turn this exact photo into the same real place, frozen: a photorealistic winter version, not a painting or cartoon. It is a fixed game level. Keep the exact camera, composition, geometry, real materials and every object (pillars, platforms, railings, cabinets, windows, doors, barriers, bollards, speed bumps, walls, ceiling, pipes) in the same place, size, shape and silhouette; they are monster hiding spots. Never move, remove, merge, hide or add large objects. Add only realistic frost and thin ice on surfaces, real icicles on edges and ceilings, clear ice crystals beside structures, frosted glass, snow along floor edges, a wet icy floor with reflections, cold blue light with the original warm lamps, light haze. Crisp, cinematic. No people, creatures or text. Exact size, no crop.",
  tundra_v6: "Turn this exact photo into a photorealistic Frozen Tundra. Preserve the exact architecture, camera perspective, geometry and the position, size and shape of EVERY object; never move, remove, replace or add objects: all are gameplay hiding spots and stay unchanged and visible. Change ONLY materials, textures and lighting: natural ice on concrete, frosted glass, authentic icicles, snow accumulation, frozen puddles, subtle ice crystals, cinematic cold blue light with realistic warm industrial lights, natural shadows, reflections, subtle mist. NO cartoon, illustration, fantasy painting or stylized game background: it must look like a real photo, a believable home for colorful 3D cartoon monsters. Keep the central combat area open. No characters, UI or text. Exact size, no crop.",
  jungle: "This is the SAME place, years later, reclaimed by a lush jungle, photorealistic, AAA game look. Every object stays exactly what it is and where it is, just aged and overgrown: thick moss, ferns and vines covering floors, ledges, walls and the tops of objects, roots creeping over surfaces, big tropical leaves growing from cracks, damp stone and puddles. Warm golden light shafts, rich greens, keep original colors recognizable. Keep the far end clearly visible. Sharp, high contrast. Keep the exact same camera, framing and composition, and the exact position, size and shape of every wall, pillar, car, object and opening. Do not add, remove, move or replace any object. No people, no animals, no text. Keep exact image dimensions; no crop, zoom or rotate.",
  jungle_mid: "This is the SAME place, years later, reclaimed by a lush jungle, painterly game concept art, stylized realism, soft visible brushwork, slightly saturated colors, gentle glow and rim light. Every object stays exactly what it is and where it is, just aged and overgrown: thick moss, ferns and vines covering floors, ledges, walls and the tops of objects, roots creeping over surfaces, big tropical leaves growing from cracks. Warm golden light, rich greens. Keep the exact same camera, framing and composition, and the exact position, size and shape of every wall, pillar, car, object and opening. Do not add, remove, move or replace any object. No people, no animals, no text. Keep exact image dimensions; no crop, zoom or rotate.",
  cyber_mid: "This is the SAME place, transformed into a neon cyberpunk night city interior, painterly game concept art, stylized realism, soft visible brushwork, slightly saturated colors, gentle glow and rim light. Every object stays exactly what it is and where it is, just transformed by the theme: glowing neon tubes and light strips in magenta, purple and cyan along edges, ceilings and furniture, glossy wet reflective floor with colorful reflections, holographic accents on surfaces, soft fog haze with light glow, deep blue-violet shadows, small screens and signage glow without readable text. Keep the far end clearly visible. Keep the exact same camera, framing and composition, and the exact position, size and shape of every wall, pillar, car, object and opening. Do not add, remove, move or replace any object. No people, no animals, no text. Keep exact image dimensions; no crop, zoom or rotate.",
  military_mid: "This is the SAME place, transformed into an abandoned military base, painterly game concept art, stylized realism, soft visible brushwork, slightly saturated colors, gentle glow and rim light. Every object stays exactly what it is and where it is, just transformed by the theme: olive drab and khaki paint, scuffed steel plates, sandbags and camouflage netting draped over edges and tops of objects, stencil-free metal crates, rust and dust, hazard-stripe accents on ledges, cool overcast light with warm lamp spots. Every car, van and truck becomes a military vehicle of about the same size and position, and the vehicles must be VARIED, never all the same model: mix armored jeeps, a boxy armored personnel carrier with a small turret, a covered canvas army truck, a desert-tan humvee with a roof gun ring, a camouflage-net-draped supply van, and turn the single largest or closest car into a chunky battle TANK with a turret and cannon (only one tank). Use different paint per vehicle (olive drab, desert tan, woodland camouflage, dark gray), with stars and unit markings, spare tires and jerrycans, so no civilian car is left and no two neighbouring vehicles look alike. Keep the far end clearly visible. Keep the exact same camera, framing and composition, and the exact position, size and shape of every wall, pillar, car, object and opening. Do not add, remove, move or replace any object. No people, no animals, no text. Keep exact image dimensions; no crop, zoom or rotate.",
  ruins_mid: "This is the SAME place, transformed into ancient sun-baked ruins, painterly game concept art, stylized realism, soft visible brushwork, slightly saturated colors, gentle glow and rim light. Every object stays exactly what it is and where it is, just transformed by the theme: weathered sandstone and carved stone surfaces, cracked golden plaster, sand drifts on floors and ledges, faded carved patterns without readable text, small vines on stone, warm golden sunlight with dusty light shafts and soft haze. Keep the far end clearly visible. Keep the exact same camera, framing and composition, and the exact position, size and shape of every wall, pillar, car, object and opening. Do not add, remove, move or replace any object. No people, no animals, no text. Keep exact image dimensions; no crop, zoom or rotate.",
  market_mid: "This is the SAME place, transformed into a vibrant old-world bazaar, painterly game concept art, stylized realism, soft visible brushwork, slightly saturated colors, gentle glow and rim light. Every object stays exactly what it is and where it is, just transformed by the theme: colorful fabric awnings and draped cloth over edges and the tops of objects, woven rugs and baskets, string lights and paper lanterns hanging from overhead edges, warm spice-market glow in orange, red and gold, rich saturated colors. Keep the far end clearly visible. Keep the exact same camera, framing and composition, and the exact position, size and shape of every wall, pillar, car, object and opening. Do not add, remove, move or replace any object. No people, no animals, no text. Keep exact image dimensions; no crop, zoom or rotate.",
  industrial_mid: "This is the SAME place, transformed into a gritty abandoned factory, painterly game concept art, stylized realism, soft visible brushwork, slightly saturated colors, gentle glow and rim light. Every object stays exactly what it is and where it is, just transformed by the theme: rusted steel beams, riveted metal panels, pipes and cables along walls and ceiling edges, oil stains and puddles on a glossy dark concrete floor, warm orange furnace glow and sparks against cool grey shadows, steam haze. Keep the far end clearly visible. Keep the exact same camera, framing and composition, and the exact position, size and shape of every wall, pillar, car, object and opening. Do not add, remove, move or replace any object. No people, no animals, no text. Keep exact image dimensions; no crop, zoom or rotate.",
  jungle_toon: "This is the SAME place, years later, reclaimed by a lush jungle, stylized 3D cartoon game art, smooth glossy rounded shapes, bold saturated colors, like a polished mobile game level. Every object stays exactly what it is and where it is, just aged and overgrown: thick moss, ferns and vines covering floors, ledges, walls and the tops of objects, roots creeping over surfaces, big tropical leaves growing from cracks, damp stone and puddles. Warm golden light, rich greens. Keep the exact same camera, framing and composition, and the exact position, size and shape of every wall, pillar, car, object and opening. Do not add, remove, move or replace any object. No people, no animals, no text. Keep exact image dimensions; no crop, zoom or rotate.",
  rockforest: "This is the SAME place, years later, reclaimed by a mossy pine forest, photorealistic, AAA game look. Every object stays exactly what it is and where it is, just aged and overgrown: concrete turns weathered and cracked, covered in moss, lichen and small mushrooms, tree roots and a few thin trunks creeping along walls, fallen leaves and pebbles on the floor. Soft overcast light, cool green-grey tones, gentle mist, keep original colors recognizable. Keep the far end clearly visible. Sharp, high contrast. Keep the exact same camera, framing and composition, and the exact position, size and shape of every wall, pillar, car, object and opening. Do not add, remove, move or replace any object. No people, no animals, no text. Keep exact image dimensions; no crop, zoom or rotate.",
  rockforest_mid: "This is the SAME place, years later, reclaimed by a mossy pine forest, painterly game concept art, stylized realism, soft visible brushwork, slightly saturated colors, gentle glow and rim light. Every object stays exactly what it is and where it is, just aged and overgrown: concrete turns weathered and cracked, covered in moss, lichen and small mushrooms, tree roots and a few thin trunks creeping along walls, fallen leaves and pebbles on the floor. Soft overcast light, cool green-grey tones, gentle mist,. Keep the exact same camera, framing and composition, and the exact position, size and shape of every wall, pillar, car, object and opening. Do not add, remove, move or replace any object. No people, no animals, no text. Keep exact image dimensions; no crop, zoom or rotate.",
  cloud_mid: "This is the SAME place, transformed into a dreamy kingdom floating high in the clouds, painterly game concept art, stylized realism, soft visible brushwork, slightly saturated colors, gentle glow and rim light. Every object stays exactly what it is and where it is, just transformed by the theme: soft white and pastel clouds drifting over the floor and around the base of walls and objects, surfaces turned into white marble and polished gold trim, any windows or openings show a bright blue sky with fluffy clouds and distant floating islands, warm golden sunlight and soft sky-blue haze, bright and airy. Keep the far end clearly visible. Keep the exact same camera, framing and composition, and the exact position, size and shape of every wall, pillar, car, object and opening. Do not add, remove, move or replace any object. No people, no animals, no text. Keep exact image dimensions; no crop, zoom or rotate.",
  crystal_mid: "This is the SAME place, transformed into a glowing crystal cave, painterly game concept art, stylized realism, soft visible brushwork, slightly saturated colors, gentle glow and rim light. Every object stays exactly what it is and where it is, just transformed by the theme: rough cave rock surfaces with clusters of glowing purple, pink and cyan crystals growing from corners, edges and the ceiling, sparkling mineral veins, soft crystal light reflecting on every surface, gentle violet haze, well lit and easy to read. Keep the far end clearly visible. Keep the exact same camera, framing and composition, and the exact position, size and shape of every wall, pillar, car, object and opening. Do not add, remove, move or replace any object. No people, no animals, no text. Keep exact image dimensions; no crop, zoom or rotate.",
  pirate_mid: "This is the SAME place, transformed into a pirate ship deck and harbor hideout, painterly game concept art, stylized realism, soft visible brushwork, slightly saturated colors, gentle glow and rim light. Every object stays exactly what it is and where it is, just transformed by the theme: weathered wooden planks and beams, ropes, nets and rigging along edges, brass lanterns hanging from overhead edges, barrels and crates textures on existing objects, warm sunset light with a sea breeze haze, teal and golden colors. Keep the far end clearly visible. Keep the exact same camera, framing and composition, and the exact position, size and shape of every wall, pillar, car, object and opening. Do not add, remove, move or replace any object. No people, no animals, no text. Keep exact image dimensions; no crop, zoom or rotate.",
  underwater_mid: "This is the SAME place, sunken deep under the sea, painterly game concept art, stylized realism, soft visible brushwork, slightly saturated colors, gentle glow and rim light. Every object stays exactly what it is and where it is, just transformed by the theme: everything submerged in clear blue-green water, coral and soft sea plants growing on edges and corners, barnacles and smooth wet surfaces, sand on the floor, small rising bubbles, shimmering caustic light patterns from above and gentle blue god rays. Keep the far end clearly visible. Keep the exact same camera, framing and composition, and the exact position, size and shape of every wall, pillar, car, object and opening. Do not add, remove, move or replace any object. No people, no animals, no text. Keep exact image dimensions; no crop, zoom or rotate.",
  underwater_v2: "This is the SAME place, sunk deep at the bottom of the ocean, bright vivid game concept art, stylized realism, soft visible brushwork, saturated colors and glow. Every object stays exactly what it is and where it is, just transformed by the theme: the whole scene is clearly underwater, filled with deep turquoise and ocean-blue water, the sky and any open air become deep blue water fading into the depths, big colorful coral reefs (orange, pink, purple and yellow coral, sea fans, brain coral) growing on every edge, railing, bench, pole and corner, tall green kelp and seaweed rising from the ground, sea anemones and starfish-shaped coral clusters, sand and seashells on the floor, streams of rising bubbles, glowing caustic light ripples on every surface and strong god rays from the surface far above; it must look like a coral reef in the deep sea, not a sunny street or a riverside. Keep the far end clearly visible. Keep the exact same camera, framing and composition, and the exact position, size and shape of every wall, pillar, car, object and opening. Do not add, remove, move or replace any object. No people, no animals, no text. Keep exact image dimensions; no crop, zoom or rotate.",
  underwater_v3: "This is the SAME place, sunk deep at the bottom of the ocean, vivid game concept art, stylized realism, soft visible brushwork, rich saturated colors, strong contrast with deep dark blue shadows and bright glowing highlights. Every object stays exactly what it is and where it is, just transformed by the theme: the whole scene is clearly underwater, filled with deep sapphire and cobalt ocean-blue water (blue, not turquoise, not teal, not green-cyan), darker navy blue toward the far end and the top, the sky and any open air become deep navy water fading into dark depths, big colorful coral reefs (orange, pink, purple and yellow coral, sea fans, brain coral) growing on every edge, railing, bench, pole and corner, tall green kelp and seaweed rising from the ground, sea anemones and starfish-shaped coral clusters, sand and seashells on the floor, streams of rising bubbles, glowing caustic light ripples on every surface and strong god rays from the surface far above; the warm coral colors pop against the deep blue water; it must look like a coral reef in the deep sea, not a sunny street, not a riverside, not a shallow turquoise lagoon, not washed out or hazy. Keep the far end clearly visible. Keep the exact same camera, framing and composition, and the exact position, size and shape of every wall, pillar, car, object and opening. Do not add, remove, move or replace any object. No people, no animals, no text. Keep exact image dimensions; no crop, zoom or rotate.",
  underwater_v9: "This is the SAME place, sunk deep at the bottom of the ocean, vivid game concept art, stylized realism, soft visible brushwork, rich saturated colors, strong contrast with deep dark blue shadows and bright glowing highlights. Every object stays exactly what it is and where it is, just transformed by the theme: the whole scene is clearly underwater, filled with deep sapphire and cobalt ocean-blue water (blue, not turquoise, not teal, not green-cyan), darker navy blue toward the far end and the top, the sky and any open air become deep navy water fading into dark depths, big colorful coral reefs (orange, pink, purple and yellow coral, sea fans, brain coral) growing on every edge, railing, bench, pole and corner, tall green kelp and seaweed rising from the ground, sea anemones and starfish-shaped coral clusters, the floor and pavement tinted blue by the water, with sand and seashells on it, streams of rising bubbles, a bright web of glowing light-blue and white caustic light lines rippling across the whole blue floor like sunlight on the bottom of a swimming pool, and caustic light ripples on every other surface and strong god rays from the surface far above; the warm coral colors pop against the deep blue water; it must look like a coral reef in the deep sea, not a sunny street, not a riverside, not a shallow turquoise lagoon, not washed out or hazy. Keep the far end clearly visible. Keep the exact same camera, framing and composition, and the exact position, size and shape of every wall, pillar, car, object and opening. Do not add, remove, move or replace any object. No people, no animals, no text. Keep exact image dimensions; no crop, zoom or rotate.",
  underwater_v10: "This is the SAME place, sunk deep at the bottom of the ocean, vivid game concept art, stylized realism, soft visible brushwork, rich saturated colors, strong contrast with deep dark blue shadows and bright glowing highlights. Every object stays exactly what it is and where it is, just transformed by the theme: the whole scene is clearly underwater, filled with deep sapphire and cobalt ocean-blue water (blue, not turquoise, not teal, not green-cyan), darker navy blue toward the far end and the top, the sky and any open air become deep navy water fading into dark depths, big colorful coral reefs (orange, pink, purple and yellow coral, sea fans, brain coral) growing on every edge, railing, bench, pole and corner, tall green kelp and seaweed rising from the ground, sea anemones and starfish-shaped coral clusters, sand and seashells on the floor, streams of rising bubbles, glowing caustic light ripples on every surface; the ground is the most important part: it must be bluish stone covered edge to edge by a clear net of bright cyan-white caustic light, exactly like the sunlit floor of a swimming pool and strong god rays from the surface far above; the warm coral colors pop against the deep blue water; it must look like a coral reef in the deep sea, not a sunny street, not a riverside, not a shallow turquoise lagoon, not washed out or hazy. Keep the far end clearly visible. Keep the exact same camera, framing and composition, and the exact position, size and shape of every wall, pillar, car, object and opening. Do not add, remove, move or replace any object. No people, no animals, no text. Keep exact image dimensions; no crop, zoom or rotate.",
  underwater_v11: "Transform this place into a fully submerged deep-ocean world, vivid stylized realism, detailed game environment, rich saturated colors, strong contrast. Every object stays exactly what it is and where it is, with the exact same camera, composition, geometry and perspective. Deep sapphire and cobalt-blue water, shimmering ocean surface above, soft sunlight rays filtering through the water. Transform trees and vegetation into flowing kelp and seaweed. Cover existing railings, benches, pillars and walls with algae, marine moss and subtle coral. Add vibrant orange, pink, purple and yellow coral along edges and corners. Transform the pavement into blue underwater stone with bright glowing blue-white caustic light patterns. Add subtle bubbles, floating particles and underwater depth. Keep the far end sharp and clearly visible. Do not add, remove, move or replace any object. No people, no fish, no animals, no text. Keep exact image dimensions; no crop, zoom or rotate.",
  underwater_wide: "Fill the gray side areas by naturally continuing the scene left and right (same perspective, floor and light) into one seamless wide image. Transform this place into a fully submerged deep-ocean world, vivid stylized game art, strong contrast. Every object stays exactly what it is and where it is, with the exact same camera, composition, geometry and perspective. Deep sapphire and cobalt-blue water, shimmering ocean surface above, soft sunlight rays filtering through the water. Transform trees and vegetation into flowing kelp and seaweed. Cover existing railings, benches, pillars and walls with algae, marine moss and subtle coral. Add vibrant orange, pink, purple and yellow coral along edges and corners. Transform the pavement into blue underwater stone with bright glowing blue-white caustic light patterns. Add subtle bubbles, floating particles and underwater depth.  Do not move or remove any object. No people, no fish, no animals, no text.",
  underwater_wide2: "Expand the image horizontally to fill the entire widescreen canvas. Seamlessly outpaint both left and right sides, extending the original environment with matching perspective, geometry, floor, lighting and textures. No dark bars, borders or empty areas. Transform the entire scene into a fully submerged deep-ocean world, vivid stylized game art, rich saturated colors and strong contrast. Preserve the exact position, shape, scale and perspective of every original object. Deep sapphire and cobalt water, shimmering surface above, soft underwater sun rays. Replace vegetation with flowing kelp and seaweed. Cover existing structures with algae, marine moss and subtle coral. Add colorful coral along edges. Transform the floor into blue underwater stone with glowing blue-white caustic patterns. Add subtle bubbles and floating particles. The extended areas must look like a natural continuation of the same location. No object movement, removal, duplication, people, fish, animals or text.",
  wide_fill: "Extend the image horizontally to a wide 21:9 composition. CRITICAL: Preserve the original image's entire central area EXACTLY. Do not redraw, regenerate, move, resize, remove, duplicate or alter ANY original objects, furniture, people, walls or structures. ONLY generate new content in the empty gray side areas needed to fill the wider canvas. Continue the existing environment naturally into both sides, matching its perspective, lighting, textures, colors and artistic style. Create seamless transitions between the original image and the new extensions. The original image must remain pixel-identical in its central area. No object movement or composition changes.",
  // עולם הקרח במשחק (Dean, v20, בדיוק כפי שנכתב). עד 653 תווים: בתמונה צרה השרת מוסיף לפניו את הוראת ההרחבה (147 תווים) והכול צריך להיכנס ב-800
  tundra_s: "Transform this photo into a photorealistic AAA frozen game world. Preserve camera, perspective, composition and every object's identity, shape, size and position. Do not add, remove or move objects. Cover surfaces with frost, ice, snow and icicles. Turn vegetation icy white, silver and pale blue, removing natural colors. Preserve material textures. Cover the entire ground, including the center, with snow and exposed blue ice patches. Create cinematic depth, strong contrast, deep blue shadows and crisp detail. Keep the center playable area clear. Avoid uniform blue tint and excessive brightness. Warm colors only from actual light sources.",
  // הפרומפט של Dean (v14): מעבר אחד, צבעים חמים רק במקורות אור. מקוצר לגבול 750
  tundra_v14: "Transform this exact photo into a photorealistic AAA frozen game world. Preserve camera, perspective and every object's identity, geometry, size and position. Never add, remove or move objects. Fully freeze all surfaces and materials. Cover vegetation entirely in icy blue and frosted white; no original flower or leaf colors. Convert non-light warm colors into cold, weathered or icy tones. Keep material textures beneath frost. Add realistic transparent ice, snow, icicles and crystals where fitting. Cinematic depth, strong contrast, deep blue shadows and clear object separation. Avoid uniform blue tint, excessive brightness and visual clutter. Clear central play area. Preserve warm colors only in actual light sources. No text or characters.",
  // הפרומפט של Dean (v15): הקפאה פיזיקלית, כל חומר נשאר מזוהה מתחת לקרח. מקוצר לגבול 750
  tundra_v15: "Transform this exact photo into a photorealistic AAA frozen game world. Preserve the exact camera, perspective and every object's identity, geometry, size and position. Never add, remove or move objects. Realistically freeze every material: thick frost, transparent ice coatings, snow and icicles where fitting. Vegetation completely frozen in icy blue and white, no natural flower or leaf colors. Keep each material's identity and texture under the ice: wood, brick, stone and metal stay recognizable but frosted. Mute warm object colors under frost; warmth only in actual light sources. Cinematic depth, strong contrast, deep blue shadows, crisp details. Clear central play area. Avoid uniform blue tint, excessive brightness and visual clutter.",
  // הפרומפט של Dean (v16): שכבת שלג טרייה לא אחידה על הרצפה עם כתמי קרח, שלג נצבר בקצוות. מקוצר לגבול 750
  tundra_v16: "Transform this exact photo into a photorealistic AAA frozen game world. Preserve camera, perspective and every object's identity, shape, size and position. Never add, remove or move objects. Freeze all surfaces with realistic frost, transparent ice and snow. Vegetation fully icy blue, silver and white, no natural colors. Non-light red, pink, purple, yellow and green become cold muted tones under frost. Ground: visible uneven fresh snow mixed with frozen ice patches, keeping its texture and details. Snow builds up along edges, corners and around objects without hiding the floor. Icicles, crystals, cinematic depth, strong contrast, deep blue shadows. Clear, readable central play area. Warmth only in real light sources. No text or characters.",
  // הפרומפט של Dean (v17): שלג טרי רציף על כל הרצפה כולל המרכז, אפס צבע מקורי בצמחייה. מקוצר לגבול 750
  tundra_v17: "Transform this exact photo into a photorealistic AAA frozen game world. Keep exact camera, perspective and every object's shape, size and position. Never add, remove or move objects. Completely freeze every surface. Vegetation and flowers keep zero original color: pink, purple, yellow, green become icy white, silver, pale blue. Leaves and flowers encased in clear ice and frost. Wood, brick, stone and metal keep textures under frost. Ground: continuous fresh white snow over the whole floor, center included, with cracked blue ice patches. No bare or dry ground. Snow accumulation, icicles, crystals. Cinematic depth, strong contrast, deep blue shadows, crisp detail. Readable central play area. Warmth only in real lights. No text or characters.",
  // הפרומפט של Dean (v18), הגרסה המלאה לאתר. במשחק רץ הקיצור שלו (tundra_s)
  tundra_v18: "Transform this exact photo into a photorealistic AAA frozen game world. Preserve camera, perspective and every object's identity, shape, size and position. Never add, remove or move objects. Freeze all surfaces with realistic frost, transparent ice and icicles. Vegetation, flowers included, loses all natural colors: icy white, silver and pale blue only. Keep material identity and texture under the frost. Whole ground, center included, covered in visible fresh white snow mixed with exposed blue ice patches. No bare or dry ground. Cinematic depth, strong contrast, deep blue shadows, crisp details. Clear, readable central play area. No uniform blue tint or excessive brightness. Warm colors only from real light sources. No text or characters.",
  // עולם הג'ונגל במשחק (סבב 4 מול ChatGPT): בהיר וצבעוני, בלי החלפת סוגי חפצים. עד 653 תווים
  jungle_s: "Bright cheerful stylized jungle game world, vivid game art: emerald greens, red and orange tropical flowers, warm golden sunlight, no fog or dark shadows. Keep camera, perspective and every object's exact position, size, shape and type; add, move or remove nothing, no new water or statues. Reskin only: vines and moss on huts, walls as mossy temple stone, pots as carved stone urns, vehicles overgrown with vines, statues as tiki idols, rocks stay rocks. Background trees become dense tropical rainforest: palms, giant ferns, tall jungle trees. Lianas on edges. Ground visible, mossy stone with leaves, open center. No people, animals or text.",
  // עולם הפסולת הרעילה: פרומפט שעבר 5 סבבים עם ChatGPT ונבדק על 5 תמונות השלבים
  toxic_s: "Cartoon TOXIC WASTELAND. Preserve camera, perspective and objects' position, size, shape, identity. Surface only; never move, add, remove, merge, split or reshape. Ground materials stay the same: grass becomes dead yellow-olive; dirt stays dirt; concrete/asphalt stay paved, with bold bright neon-lime glowing cracks and a few large flat glowing stains. Buildings: rusty walls, lime drips. Barrels/tanks: rust, hazard stripes, radiation symbols. No additions, pools, puddles, sludge rivers or statues. Bright daylight, purple-violet sky; no fog or dark shadows. Ground visible, center open, windows clear. No people or text.",
  // סייברפאנק: לילה עם ניאון על קצוות כל העצמים וקו רקיע רחוק בשמיים (כמו הדוגמה של ChatGPT ששלח דין), נבדק על 4 תמונות
  cyber_s: "Turn this photo into a vivid CYBERPUNK NEON city at night, polished game art. Glowing magenta and cyan neon tubes trace the edges of every existing object: umbrellas, poles, planters, trees, furniture, vehicles, roofs and walls. Plants glow with pink and teal fairy lights. The sky becomes a dark blue night with a distant futuristic skyline, holograms and flying cars, only far behind. Ground keeps its material, wet with bright magenta and cyan reflections, clearly lit and readable. Keep camera, perspective and every object's exact position, size and shape; add, move or remove nothing in the scene. No text.",
  military_s: "Transform this place into an abandoned military base, vivid stylized game art, rich saturated colors, strong contrast. Keep the exact camera, perspective, and the position, size and shape of every object; do not add, move or remove any object. No people, no animals, no text. Olive drab and khaki painted steel and concrete, rust, hazard stripes, sandbags at wall bases, camouflage netting over edges. Every car becomes a varied military vehicle of the same size (jeep, armored carrier, army truck; the largest one a tank). Floor: cracked concrete with tire tracks and dust. Overcast light.",
  volcano_s: "Transform this place into an erupting volcanic lava world, vivid stylized game art, rich saturated colors, strong contrast. Keep the exact camera, perspective, and the position, size and shape of every object; do not add, move or remove any object. No people, no animals, no text. Sky: dark ash clouds lit red-orange by a distant erupting volcano. Trees: charred black trees with glowing embers. Walls and objects: black obsidian and basalt rock with glowing orange lava cracks. Floor: cracked dark basalt with glowing magma seams and small lava pools. Floating embers.",
  industrial_s: "Transform this place into a gritty abandoned factory, vivid stylized game art, rich saturated colors, strong contrast. Keep the exact camera, perspective, and the position, size and shape of every object; do not add, move or remove any object. No people, no animals, no text. Sky: smoky orange with distant chimneys. Trees: rusty pipes and dry weeds. Walls and objects: rusted riveted steel with pipes and cables along edges. Warning lights and orange furnace glow with sparks in corners. Floor: glossy dark concrete with oil stains, puddles and metal grates. Steam haze.",
  // Dean (29.12): "צהוב מידי, זה לא מדבר": אור יום טבעי וצמחייה, והמבנים הופכים לקירות של הריסות
  ruins_v3: "Rebuild this place as overgrown ancient temple ruins, stylized realistic game art, crisp detail, natural colors. Exact same camera and layout: every object stays in its place with the same size and outline; add or remove nothing. Walls and buildings become broken pale grey-beige stone walls with columns, arches, carvings and crumbled tops. Vehicles, machines, furniture and boxes become carved stone blocks, altars, statues and fallen columns. Ivy, moss and lush green trees. Floor: cracked old paving stones with grass in the gaps. Clear blue sky, white clouds, bright daylight, cool shadows. No yellow or orange tint, no haze, no sand, no people, no text.",
  ruins_v5: "Rebuild this place as overgrown ancient temple ruins, stylized realistic game art, crisp detail, rich colors. Exact same camera and layout: every object stays in its place with the same size and outline; add or remove nothing. Walls and buildings become broken warm beige stone walls with columns, arches, carvings and crumbled tops. Vehicles, machines, furniture and boxes become carved stone blocks, altars, statues and fallen columns, no wheels. Vivid green ivy, moss and trees. Floor: cracked old paving stones with grass in the gaps. Blue sky, white clouds, soft warm sunlight, cool shadows. No yellow or orange haze, no sand, no people, no text.",
  ruins_s: "Transform this place into ancient sun-baked temple ruins, vivid stylized game art, rich saturated colors, strong contrast. Keep the exact camera, perspective, and the position, size and shape of every object; do not add, move or remove any object. No people, no animals, no text. Sky: hot golden haze. Trees: old gnarled trees and vines. Walls and objects: weathered sandstone with cracked golden plaster and faded carvings, no readable text. Vines and stone fragments in corners. Floor: worn ancient stone slabs with sand drifts. Warm dusty light shafts.",
  underwater_s: "Transform this place into a fully submerged deep-ocean world, vivid stylized game art, rich saturated colors, strong contrast. Keep the exact camera, perspective, and the position, size and shape of every object; do not add, move or remove any object. No people, no animals, no text. Deep sapphire and cobalt water, shimmering surface above, soft sun rays. Vegetation becomes flowing kelp and seaweed. Algae, marine moss and subtle coral on railings, benches, pillars and walls. Colorful coral along edges and corners. Floor: blue stone with glowing blue-white caustic patterns. Subtle bubbles.",
  space_s: "Turn this place into a futuristic space colony on an alien planet, clean bright sci-fi game art, not cyberpunk, no neon. Transform every object; nothing stays realistic. Keep the exact camera and the position, size and shape of every object; add, move or remove nothing. No people, animals or text. Every vehicle (car, van, truck, bus, scooter) becomes a white spaceship of the same size: cockpit canopy, thrusters, no wheels. Buildings: white domed habitats. Floor: white and silver landing pads. Sky: deep space, stars, a ringed planet. Plants: glowing alien plants. Palette: white, silver, deep blue, teal.",
  market_s: "Transform this place into a vibrant old-world bazaar, vivid stylized game art, rich saturated colors, strong contrast. Keep the exact camera, perspective, and the position, size and shape of every object; do not add, move or remove any object. No people, no animals, no text. Sky: warm late afternoon crossed by colorful awnings and lantern strings. Plants: palms with string lights. Walls and objects: warm plaster, carved wood and brass, colorful cloth draped over edges. Hanging lanterns from overhead edges. Floor: warm patterned tiles with spice dust. Orange, red and gold glow.",
  rockforest_s: "Transform this place into a misty mossy pine forest that reclaimed it, vivid stylized game art, rich saturated colors, strong contrast. Keep the exact camera, perspective, and the position, size and shape of every object; do not add, move or remove any object. No people, no animals, no text. Sky: soft mist between tall pines. Trees become dark pines and ferns. Moss, lichen and small glowing mushrooms on walls and objects; concrete looks like mossy rock. Roots along walls. Floor: mossy stone with pebbles and pine needles. Gentle mist and light rays.",
  candy_s: "Transform the scene into a Candy Kingdom in vibrant glossy 3D cartoon game style, like Brawl Stars. Keep the exact camera angle and every object's position. Buildings become gingerbread houses with dripping icing; water becomes pink strawberry syrup; railings striped candy canes; trees giant cotton-candy and lollipop trees; lamps candy sticks; benches wafer cookies; kiosks and shops colorful sweet shops. Add giant swirling lollipops, gumdrops and sprinkles. Bright blue sky, vivid pink, turquoise, yellow and purple. Keep the central path open for combat. No characters, enemies, HUD or text.",
  desert_s: "Turn this place into a sun-scorched desert outpost buried in sand, vivid stylized game art, warm golden light. Transform every surface; nothing stays green or modern. Keep the exact camera and the position, size and shape of every object; add, move or remove nothing. No people, animals or text. Sand everywhere: deep golden sand covers the whole floor or road, piles in dunes against walls and drifts over steps and objects. Every plant, tree and flower becomes a cactus, agave or dry shrub. Walls and objects: sandstone, clay, sun-bleached wood. Sky: hot orange, blazing sun, heat shimmer.",
  haunted_s: "Transform this place into an abandoned haunted ghost town at night, vivid stylized game art, strong contrast. Keep the exact camera and every object's position, size and shape; move or remove nothing. No people, animals or text. Sky: stormy purple night, huge pale moon. Buildings: abandoned haunted houses, rotten wood, boarded windows with eerie green glow. Cars: old black hearses. Dead twisted trees. Thick spider webs on corners and railings. Grass: graveyard with crooked tombstones. Floor: cracked stone, thick low fog. Spooky, not gory, moonlit and readable.",
  crystal_s: "Transform this place into a spectacular underground crystal cave, vivid cinematic mobile game art. Keep the exact camera, perspective and every object's position, size and shape; remove nothing and keep every hiding spot. No people, animals or text. Sky becomes a vast crystal cave ceiling with giant stalactites. Buildings and walls: rock structures grown into the cave. Cars: crystal-powered fantasy machines. Plants: glowing crystal growth. Floor and roads: luminous cavern paths with glowing veins. Amethyst, sapphire and cyan crystal clusters, magical reflections.",
  pirate_s: "Transform this place into a pirate harbor hideout at sunset, vivid stylized game art, rich saturated colors, strong contrast. Keep the exact camera, perspective, and the position, size and shape of every object; do not add, move or remove any object. No people, no animals, no text. Sky: orange and pink sunset over the sea with distant ship masts. Trees: palms and vines. Walls and objects: weathered wood planks, tarred beams and brass, wrapped in ropes and nets. Brass lanterns on overhead edges, gold coins in corners. Floor: worn wooden dock planks with wet reflections. Warm golden light.",
  cloud_s: "Transform this place into a dreamy kingdom high in the clouds, vivid stylized game art, rich saturated colors, strong contrast. Keep the exact camera, perspective, and the position, size and shape of every object; do not add, move or remove any object. No people, no animals, no text. Sky: bright blue with fluffy clouds and floating islands with waterfalls. Trees: blossoming pink and white trees. Walls and objects: white marble with gold trim. Soft clouds drifting along the floor and around object bases. Floor: polished white and pale-gold marble with sky reflections. Warm golden light rays.",
  military_s2: "Transform this place into an abandoned military base, vivid stylized game art, strong contrast. Keep the exact camera, perspective, and the position, size and shape of every object; do not add, move or remove objects. No people, no text. Olive and khaki painted steel, rust, hazard stripes, sandbags at wall bases, camo nets over edges. Each car becomes a DIFFERENT military vehicle of the same size: armored jeep, armored carrier, canvas army truck, tan humvee; the largest car a tank. Mixed olive, tan, camo and gray paint. Floor: cracked concrete, tire tracks. Overcast light.",
  cyber_wide: "Fill the gray side areas by naturally continuing the scene left and right (same perspective, floor and light) into one seamless wide image. Transform this place into a neon cyberpunk night city, vivid stylized game art, strong contrast. Every object stays exactly what it is and where it is, with the exact same camera, composition, geometry and perspective. Transform the sky and any windows or openings into a dark night city skyline with glowing skyscrapers and colorful neon signs without readable text. Transform trees and vegetation into glowing holographic trees with cyan and magenta light leaves. Transform walls, railings, benches, pillars and objects into dark glossy metal with glowing neon tubes and light strips in magenta, purple and cyan along every edge. Add small glowing screens, cables and holographic accents on surfaces. Transform the pavement into a glossy wet dark floor with bright colorful neon reflections and puddles. Add soft fog haze, light glow and deep blue-violet shadows; bright neon contrast, easy to read.  Do not move or remove any object. No people, no animals, no text.",
  space_v2: "Transform this place into a sci-fi space station orbiting a planet, vivid stylized realism, detailed game environment, rich saturated colors, strong contrast. Every object stays exactly what it is and where it is, with the exact same camera, composition, geometry and perspective. Transform the sky and any windows or openings into deep space with bright stars, a colorful purple and blue nebula and a large distant planet. Transform trees and vegetation into glowing alien plants with cyan and violet bioluminescent leaves. Transform walls, railings, benches, pillars and objects into sleek white and gunmetal sci-fi metal with glowing cyan and magenta trim lines and small console lights. Transform the pavement into dark metal floor panels with glowing light strips along the seams and soft reflections. Add soft purple haze, floating dust particles and cool rim light. Keep the far end sharp and clearly visible. Do not add, remove, move or replace any object. No people, no animals, no text. Keep exact image dimensions; no crop, zoom or rotate.",
  desert_v2: "Transform this place into a sun-scorched desert outpost, vivid stylized realism, detailed game environment, rich saturated colors, strong contrast. Every object stays exactly what it is and where it is, with the exact same camera, composition, geometry and perspective. Transform the sky into a hot, clear golden-orange desert sky with a blazing sun and heat shimmer. Transform trees and vegetation into palm trees, tall cacti and dry desert shrubs. Transform walls, railings, benches, pillars and objects into warm sandstone, dry clay and sun-bleached wood with faded cloth awnings. Transform the pavement into cracked sandstone tiles with golden sand drifting over it in soft dunes against walls and corners. Add drifting sand dust, intense warm sunlight and long sharp shadows. Keep the far end sharp and clearly visible. Do not add, remove, move or replace any object. No people, no animals, no text. Keep exact image dimensions; no crop, zoom or rotate.",
  haunted_v2: "Transform this place into a spooky haunted town at dusk, vivid stylized realism, detailed game environment, rich saturated colors, strong contrast. Every object stays exactly what it is and where it is, with the exact same camera, composition, geometry and perspective. Transform the sky into a stormy purple dusk sky with a huge glowing full moon and wispy dark clouds. Transform trees and vegetation into twisted bare dead trees with gnarled branches. Transform walls, railings, benches, pillars and objects into old dark wood, cracked stone and rusty iron, with cobwebs on edges and corners. Add glowing jack-o-lanterns and flickering candles along edges and corners, and eerie green and purple glow from windows and lamps. Transform the pavement into old cracked cobblestone with low drifting mist and fallen dry leaves. Playful spooky mood, not gory; keep the whole scene well lit and easy to read, with clear contrast on every surface. Keep the far end sharp and clearly visible. Do not add, remove, move or replace any object. No people, no animals, no text. Keep exact image dimensions; no crop, zoom or rotate.",
  crystal_v2: "Transform this place into a glowing crystal cave, vivid stylized realism, detailed game environment, rich saturated colors, strong contrast. Every object stays exactly what it is and where it is, with the exact same camera, composition, geometry and perspective. Transform the sky and any open air into a dark rocky cave ceiling covered with glowing crystal clusters and hanging stalactites. Transform trees and vegetation into giant glowing crystal formations and luminous cave mushrooms. Transform walls, railings, benches, pillars and objects into rough cave stone and polished amethyst, with sparkling mineral veins. Add clusters of glowing purple, pink and cyan crystals along edges, corners and the bases of walls. Transform the pavement into smooth dark cave stone with glowing crystal veins and colorful reflections. Add sparkling particles, soft violet haze and bright crystal light reflecting on every surface; well lit and easy to read. Keep the far end sharp and clearly visible. Do not add, remove, move or replace any object. No people, no animals, no text. Keep exact image dimensions; no crop, zoom or rotate.",
  pirate_v2: "Transform this place into a pirate harbor hideout at sunset, vivid stylized realism, detailed game environment, rich saturated colors, strong contrast. Every object stays exactly what it is and where it is, with the exact same camera, composition, geometry and perspective. Transform the sky into a warm orange and pink sunset sky over the open sea with a few clouds and distant ship masts. Transform trees and vegetation into tropical palm trees and hanging vines. Transform walls, railings, benches, pillars and objects into weathered wooden planks, tarred beams and brass fittings, wrapped with ropes, fishing nets and rigging. Add brass lanterns hanging from overhead edges, treasure-gold accents and small piles of gold coins and seashells in corners. Transform the pavement into worn wooden dock planks with wet reflections and scattered sand. Add warm golden light, sea breeze haze and teal water glints. Keep the far end sharp and clearly visible. Do not add, remove, move or replace any object. No people, no animals, no text. Keep exact image dimensions; no crop, zoom or rotate.",
  cloud_v2: "Transform this place into a dreamy kingdom floating high in the clouds, vivid stylized realism, detailed game environment, rich saturated colors, strong contrast. Every object stays exactly what it is and where it is, with the exact same camera, composition, geometry and perspective. Transform the sky into a bright blue sky full of fluffy white clouds and distant floating islands with waterfalls. Transform trees and vegetation into blossoming trees with soft pink and white flowers. Transform walls, railings, benches, pillars and objects into white marble with polished gold trim and gentle carvings. Add soft white clouds drifting along the floor and around the bases of walls, railings and objects, and small golden wind chimes and banners on edges. Transform the pavement into polished white and pale-gold marble tiles with soft sky reflections. Add warm golden sunlight, light rays and a bright airy glow. Keep the far end sharp and clearly visible. Do not add, remove, move or replace any object. No people, no animals, no text. Keep exact image dimensions; no crop, zoom or rotate.",
  candy_v3: "Transform this place into a Willy Wonka style candy wonderland, vivid stylized realism, detailed game environment, rich saturated colors, strong contrast. Every object stays exactly what it is and where it is, with the exact same camera, composition, geometry and perspective. Transform the sky into a bright cotton-candy sky with pink and blue swirls and puffy candy clouds. Transform trees and vegetation into giant swirly lollipops, candy floss trees and gumdrop bushes. Transform walls, railings, benches, pillars and objects into glossy chocolate, bright hard candy, wafer and colorful frosting, with red-and-white candy-cane stripes on poles and railings. Add dripping caramel and icing from overhead edges and rainbow sprinkles along edges and corners. Transform the pavement into shiny chocolate and colorful candy tiles with a glossy reflection. Vivid palette of cherry red, lemon yellow, lime green, tangerine orange, bubblegum pink and turquoise, bright cheerful daylight with deep clean shadows; not washed out, not pastel, not a single pink tone over everything. Keep the far end sharp and clearly visible. Do not add, remove, move or replace any object. No people, no animals, no text. Keep exact image dimensions; no crop, zoom or rotate.",
  jungle_v2: "Transform this place into a lush tropical jungle that has reclaimed it, vivid stylized realism, detailed game environment, rich saturated colors, strong contrast. Every object stays exactly what it is and where it is, with the exact same camera, composition, geometry and perspective. Transform the sky into a bright jungle canopy with warm sun rays breaking through the leaves. Transform trees and vegetation into giant tropical trees with hanging lianas, huge monstera and banana leaves and bright tropical flowers. Cover walls, railings, benches, pillars and objects with thick moss, creeping vines and roots, keeping their shape. Add ferns and big tropical leaves growing from cracks, edges and corners. Transform the pavement into old mossy stone half covered by roots, leaves and patches of grass. Add warm golden light shafts, floating pollen and a soft humid haze; rich deep greens with colorful flower accents. Keep the far end sharp and clearly visible. Do not add, remove, move or replace any object. No people, no animals, no text. Keep exact image dimensions; no crop, zoom or rotate.",
  rockforest_v2: "Transform this place into a misty mossy pine forest that has reclaimed it, vivid stylized realism, detailed game environment, rich saturated colors, strong contrast. Every object stays exactly what it is and where it is, with the exact same camera, composition, geometry and perspective. Transform the sky into a soft misty forest sky seen between tall pine trees. Transform trees and vegetation into tall dark pine and fir trees and lush ferns. Cover walls, railings, benches, pillars and objects with moss, lichen and small glowing mushrooms, keeping their shape, and make concrete look like weathered mossy rock. Add tree roots creeping along walls and edges, and ferns and mushrooms in corners. Transform the pavement into a mossy forest floor of stone, pebbles, pine needles and fallen leaves. Add gentle mist, soft light rays through the trees and cool green-grey tones with fresh green highlights. Keep the far end sharp and clearly visible. Do not add, remove, move or replace any object. No people, no animals, no text. Keep exact image dimensions; no crop, zoom or rotate.",
  cyber_v2: "Transform this place into a neon cyberpunk night city, vivid stylized realism, detailed game environment, rich saturated colors, strong contrast. Every object stays exactly what it is and where it is, with the exact same camera, composition, geometry and perspective. Transform the sky and any windows or openings into a dark night city skyline with glowing skyscrapers and colorful neon signs without readable text. Transform trees and vegetation into glowing holographic trees with cyan and magenta light leaves. Transform walls, railings, benches, pillars and objects into dark glossy metal with glowing neon tubes and light strips in magenta, purple and cyan along every edge. Add small glowing screens, cables and holographic accents on surfaces. Transform the pavement into a glossy wet dark floor with bright colorful neon reflections and puddles. Add soft fog haze, light glow and deep blue-violet shadows; bright neon contrast, easy to read. Keep the far end sharp and clearly visible. Do not add, remove, move or replace any object. No people, no animals, no text. Keep exact image dimensions; no crop, zoom or rotate.",
  military_v2: "Transform this place into an abandoned military base, vivid stylized realism, detailed game environment, rich saturated colors, strong contrast. Every object stays exactly what it is and where it is, with the exact same camera, composition, geometry and perspective. Transform the sky into a cool overcast sky with a few breaks of light. Transform trees and vegetation into dry olive bushes and scrubby trees with camouflage netting draped over some of them. Transform walls, railings, benches, pillars and objects into olive drab and khaki painted steel and concrete with rust, scuffs and hazard-stripe accents on ledges. Add sandbags along the bases of walls and railings and camouflage netting draped over edges and the tops of objects. Transform the pavement into cracked concrete and packed dirt with tire tracks and dust. Add cool overcast light with warm lamp spots and light dust haze. Every car, van and truck becomes a military vehicle of about the same size and position, and the vehicles must be VARIED, never all the same model: mix armored jeeps, a boxy armored personnel carrier with a small turret, a covered canvas army truck, a desert-tan humvee with a roof gun ring, a camouflage-net-draped supply van, and turn the single largest or closest car into a chunky battle TANK with a turret and cannon (only one tank). Use different paint per vehicle (olive drab, desert tan, woodland camouflage, dark gray), with stars and unit markings, spare tires and jerrycans, so no civilian car is left and no two neighbouring vehicles look alike. Keep the far end sharp and clearly visible. Do not add, remove, move or replace any object. No people, no animals, no text. Keep exact image dimensions; no crop, zoom or rotate.",
  ruins_v2: "Transform this place into ancient sun-baked temple ruins, vivid stylized realism, detailed game environment, rich saturated colors, strong contrast. Every object stays exactly what it is and where it is, with the exact same camera, composition, geometry and perspective. Transform the sky into a hot golden sky with soft haze. Transform trees and vegetation into old gnarled trees and hanging vines growing through the stone. Transform walls, railings, benches, pillars and objects into weathered sandstone and carved stone with cracked golden plaster and faded carved patterns without readable text, keeping their shape. Add small vines and broken stone fragments along edges and corners. Transform the pavement into worn ancient stone slabs with sand drifts and cracks. Add warm golden sunlight with dusty light shafts and soft haze. Keep the far end sharp and clearly visible. Do not add, remove, move or replace any object. No people, no animals, no text. Keep exact image dimensions; no crop, zoom or rotate.",
  market_v2: "Transform this place into a vibrant old-world bazaar, vivid stylized realism, detailed game environment, rich saturated colors, strong contrast. Every object stays exactly what it is and where it is, with the exact same camera, composition, geometry and perspective. Transform the sky into a warm late-afternoon sky crossed by colorful fabric awnings and strings of lanterns. Transform trees and vegetation into palms and potted plants decorated with string lights. Transform walls, railings, benches, pillars and objects into warm plaster, carved wood and brass, with colorful fabric awnings and draped cloth over edges and the tops of objects. Add hanging paper lanterns and string lights from overhead edges, and woven rugs and baskets textures on existing surfaces. Transform the pavement into warm patterned tiles with scattered spice dust and petals. Add a warm spice-market glow in orange, red and gold, rich saturated colors. Keep the far end sharp and clearly visible. Do not add, remove, move or replace any object. No people, no animals, no text. Keep exact image dimensions; no crop, zoom or rotate.",
  industrial_v2: "Transform this place into a gritty abandoned factory, vivid stylized realism, detailed game environment, rich saturated colors, strong contrast. Every object stays exactly what it is and where it is, with the exact same camera, composition, geometry and perspective. Transform the sky into a smoky orange industrial sky with distant chimneys. Transform trees and vegetation into rusty pipes, dead shrubs and dry weeds. Transform walls, railings, benches, pillars and objects into rusted steel and riveted metal panels, with pipes and cables along walls and edges. Add warning lights and warm orange furnace glow with a few sparks along edges and corners. Transform the pavement into a glossy dark concrete floor with oil stains, puddles and metal grates. Add steam haze and warm orange light against cool grey shadows. Keep the far end sharp and clearly visible. Do not add, remove, move or replace any object. No people, no animals, no text. Keep exact image dimensions; no crop, zoom or rotate.",
  underwater_v8: "This is the SAME place, sunk deep at the bottom of the ocean, vivid game concept art, stylized realism, soft visible brushwork, rich saturated colors, strong contrast with deep dark blue shadows and bright glowing highlights. Every object stays exactly what it is and where it is, just transformed by the theme: the whole scene is clearly underwater, filled with deep sapphire and cobalt ocean-blue water (blue, not turquoise, not teal, not green-cyan), darker navy blue toward the far end and the top, the sky and any open air become deep navy water fading into dark depths, big colorful coral reefs (orange, pink, purple and yellow coral, sea fans, brain coral) growing on every edge, railing, bench, pole and corner, tall green kelp and seaweed rising from the ground, sea anemones, sand and seashells on the floor, exactly three bright orange starfish lying flat on the open floor, spread apart (one near the front, two further back), streams of rising bubbles, glowing caustic light ripples on every surface and strong god rays from the surface far above; the warm coral colors pop against the deep blue water; it must look like a coral reef in the deep sea, not a sunny street, not a riverside, not a shallow turquoise lagoon, not washed out or hazy. Keep the far end clearly visible. Keep the exact same camera, framing and composition, and the exact position, size and shape of every wall, pillar, car, object and opening. Do not remove, move or replace any object; the only new things allowed are the coral, plants, bubbles and the three starfish on the floor. No people, no fish, no other animals, no text. Keep exact image dimensions; no crop, zoom or rotate.",
  underwater_v7: "This is the SAME place, sunk deep at the bottom of the ocean, vivid game concept art, stylized realism, soft visible brushwork, rich saturated colors, strong contrast with deep dark blue shadows and bright glowing highlights. Every object stays exactly what it is and where it is, just transformed by the theme: the whole scene is clearly underwater, filled with rich saturated cobalt and sapphire ocean-blue water (blue, not turquoise, not teal, not green-cyan), deeper navy blue toward the far end and the top, the sky and any open air become deep navy water fading into dark depths, big colorful coral reefs (orange, pink, purple and yellow coral, sea fans, brain coral) growing on every edge, railing, bench, pole and corner, tall kelp and seaweed rising from the ground, green sea moss and algae hanging from railings and benches, sea anemones and starfish-shaped coral clusters, sand and seashells on the floor, streams of rising bubbles, the whole floor and ground covered edge to edge with a strong, sharp, bright web of caustic light (a marble-like net of glowing white-blue lines, like sunlight through waves on a pool floor), clearly visible on every tile and stone and strong god rays from the surface far above; the warm coral colors pop against the deep blue water; it must look like a coral reef in the deep sea, not a sunny street, not a riverside, not a shallow turquoise lagoon, not washed out or hazy. Keep the far end clearly visible. Keep the exact same camera, framing and composition, and the exact position, size and shape of every wall, pillar, car, object and opening. Do not add, remove, move or replace any object. No people, no animals, no text. Keep exact image dimensions; no crop, zoom or rotate.",
  underwater_v6: "This is the SAME place, sunk deep at the bottom of the ocean, vivid game concept art, stylized realism, soft visible brushwork, rich saturated colors, crisp contrast with clean blue shadows and bright glowing highlights. Every object stays exactly what it is and where it is, just transformed by the theme: the whole scene is clearly underwater, filled with bright, clear, luminous azure and cerulean blue water like a sunlit tropical sea (vivid medium blue: not dark navy, not murky, not turquoise-green, not teal), slightly deeper blue toward the far end, the sky and any open air become blue water with the shimmering wavy surface visible high above, big colorful coral reefs (orange, pink, purple and yellow coral, sea fans, brain coral) growing on every edge, railing, bench, pole and corner, tall kelp and seaweed rising from the ground, green sea moss and algae hanging from railings and benches, sea anemones and starfish-shaped coral clusters, sand and seashells on the floor, streams of rising bubbles, a strong bright web of caustic light ripples covering the whole floor and every surface and strong god rays from the surface far above; the warm coral colors pop against the deep blue water; it must look like a coral reef in the deep sea, not a sunny street, not a riverside, not a shallow turquoise lagoon, not washed out or hazy. Keep the far end clearly visible. Keep the exact same camera, framing and composition, and the exact position, size and shape of every wall, pillar, car, object and opening. Do not add, remove, move or replace any object. No people, no animals, no text. Keep exact image dimensions; no crop, zoom or rotate.",
  underwater_v4: "This is the SAME place, a sunken city at the bottom of a clear tropical ocean, vivid game concept art, stylized realism, soft visible brushwork, rich saturated colors, strong contrast. Every object stays exactly what it is and where it is, just transformed by the theme: the whole scene is completely underwater and tinted deep sapphire and cobalt blue (blue, not turquoise, not teal, not green), darker navy blue toward the far end and the top, the sky and any open air become deep blue water with the shimmering wavy water surface visible high above, trees become tall swaying kelp and dark blue sea plants (no green leafy trees, no grass), buildings look like sunken ruins with blue water haze, green sea moss and algae hanging from railings, poles, benches and edges, colorful coral clusters (orange, pink, purple) and sea anemones growing at the bases of walls, railings and corners, a few starfish and seashells on the ground, the ground is pale blue stone and sand covered in a strong bright web of caustic light ripples like dancing sunlight through waves, streams of small rising bubbles, soft god rays from above. Keep the far end clearly visible. Keep the exact same camera, framing and composition, and the exact position, size and shape of every wall, pillar, car, object and opening. Do not add, remove, move or replace any object. No people, no fish, no animals, no text. Keep exact image dimensions; no crop, zoom or rotate.",
  underwater_v5: "This is the SAME place, sunk at the bottom of a clear sunlit tropical sea, vivid game concept art, stylized realism, soft visible brushwork, rich saturated colors, crisp contrast and glow. Every object stays exactly what it is and where it is, just transformed by the theme: the whole scene is completely underwater and filled with bright, clear, luminous azure and cerulean blue water (a vivid medium sky-ocean blue: not dark navy, not murky, not turquoise-green, not teal), slightly deeper blue toward the far end, the sky and any open air become blue water with the shimmering wavy water surface visible high above and soft god rays shining down, trees become tall swaying kelp and blue sea plants (no green leafy trees, no grass), buildings look like sunken ruins in soft blue water haze, green sea moss and algae hanging from railings, poles, benches and edges, colorful coral clusters (orange, pink, purple, yellow) and sea anemones growing at the bases of walls, railings and corners and along the edges, a few starfish and seashells on the ground, the ground is pale blue stone and sand covered everywhere with a strong bright web of caustic light ripples like sunlight dancing through waves, streams of small rising bubbles. Keep the far end clearly visible. Keep the exact same camera, framing and composition, and the exact position, size and shape of every wall, pillar, car, object and opening. Do not add, remove, move or replace any object. No people, no fish, no animals, no text. Keep exact image dimensions; no crop, zoom or rotate.",
  space_mid: "This is the SAME place, transformed into a sci-fi space station orbiting a planet, painterly game concept art, stylized realism, soft visible brushwork, slightly saturated colors, gentle glow and rim light. Every object stays exactly what it is and where it is, just transformed by the theme: sleek metal panels and glowing trim lines on walls and surfaces, soft blue and violet console lights, any windows or openings show a starry sky with a colorful nebula and a distant planet, cool clean lighting with soft purple haze. Keep the far end clearly visible. Keep the exact same camera, framing and composition, and the exact position, size and shape of every wall, pillar, car, object and opening. Do not add, remove, move or replace any object. No people, no animals, no text. Keep exact image dimensions; no crop, zoom or rotate.",
  candy_mid: "This is the SAME place, transformed into a whimsical candy land, painterly game concept art, stylized realism, soft visible brushwork, slightly saturated colors, gentle glow and rim light. Every object stays exactly what it is and where it is, just transformed by the theme: surfaces turned into glossy candy, frosting, chocolate and pastel sugar, candy-cane stripes on poles and edges, sprinkles and gumdrops on ledges, dripping icing from overhead edges, soft pink, mint and lemon colors, warm sugary glow. Keep the far end clearly visible. Keep the exact same camera, framing and composition, and the exact position, size and shape of every wall, pillar, car, object and opening. Do not add, remove, move or replace any object. No people, no animals, no text. Keep exact image dimensions; no crop, zoom or rotate.",
  candy_v2: "This is the SAME place, transformed into a Willy Wonka style candy wonderland, bright vivid game concept art, stylized realism, soft visible brushwork, bold saturated colors, crisp contrast, glossy shiny surfaces and warm glow. Every object stays exactly what it is and where it is, just transformed by the theme: surfaces turned into glossy chocolate, bright hard candy, colorful frosting and wafer, red-and-white candy-cane stripes on poles and edges, giant swirly lollipops and gumdrops on ledges, dripping caramel and icing from overhead edges, rainbow sprinkles, a vivid palette of cherry red, lemon yellow, lime green, tangerine orange, bubblegum pink and turquoise, bright cheerful daylight with deep clean shadows; not washed out, not faded, not pastel, not hazy, not a single pink tone over everything. Keep the far end clearly visible. Keep the exact same camera, framing and composition, and the exact position, size and shape of every wall, pillar, car, object and opening. Do not add, remove, move or replace any object. No people, no animals, no text. Keep exact image dimensions; no crop, zoom or rotate.",
  desert_mid: "This is the SAME place, transformed into a sun-scorched desert outpost, painterly game concept art, stylized realism, soft visible brushwork, slightly saturated colors, gentle glow and rim light. Every object stays exactly what it is and where it is, just transformed by the theme: sandstone and dry clay surfaces, sand dunes drifting over floors and against walls, sun-bleached wood and cloth, small cacti and dry shrubs in corners, heat shimmer, intense warm golden sunlight with long soft shadows. Keep the far end clearly visible. Keep the exact same camera, framing and composition, and the exact position, size and shape of every wall, pillar, car, object and opening. Do not add, remove, move or replace any object. No people, no animals, no text. Keep exact image dimensions; no crop, zoom or rotate.",
  haunted_mid: "This is the SAME place, transformed into a spooky haunted mansion at night, painterly game concept art, stylized realism, soft visible brushwork, slightly saturated colors, gentle glow and rim light. Every object stays exactly what it is and where it is, just transformed by the theme: old dark wood and cracked stone surfaces, cobwebs in corners and on edges, flickering candles and glowing jack-o-lantern lights, drifting low mist on the floor, cold moonlight from openings, eerie purple and green glow, playful spooky mood, not gory; keep the whole scene well lit and easy to read, like dusk rather than pitch-black night, with clear contrast on every surface. Keep the far end clearly visible. Keep the exact same camera, framing and composition, and the exact position, size and shape of every wall, pillar, car, object and opening. Do not add, remove, move or replace any object. No people, no animals, no text. Keep exact image dimensions; no crop, zoom or rotate.",
};

function today(): string {
  return new Date().toISOString().slice(0, 10);
}

async function takeQuota(env: Env, name: string, limit: number): Promise<boolean> {
  const stub = env.QUOTA.get(env.QUOTA.idFromName(name));
  const res = await stub.fetch(`https://quota/take?limit=${limit}&day=${today()}`, { method: "POST" });
  return res.status === 200;
}

async function refundQuota(env: Env, name: string): Promise<void> {
  const stub = env.QUOTA.get(env.QUOTA.idFromName(name));
  await stub.fetch(`https://quota/refund?day=${today()}`, { method: "POST" });
}

function toBase64(bytes: Uint8Array): string {
  let bin = "";
  for (let i = 0; i < bytes.length; i += 0x8000) {
    bin += String.fromCharCode(...bytes.subarray(i, i + 0x8000));
  }
  return btoa(bin);
}

/** POST /restyle?style=tundra, גוף: JPEG, כותרת x-device. עיבוד אחד ביום לכל מכשיר + תקרה יומית כללית. */
async function restyle(request: Request, env: Env): Promise<Response> {
  if (request.method !== "POST") return new Response("POST only", { status: 405 });
  if (!env.GEMINI_API_KEY && !env.OPENAI_API_KEY && !env.MUAPI_KEY && !env.MUAPI_KEY_TEST) return Response.json({ error: "not-configured" }, { status: 503 });
  const device = request.headers.get("x-device") ?? "";
  if (!/^[A-Za-z0-9_-]{8,64}$/.test(device)) return Response.json({ error: "bad-device" }, { status: 400 });
  const style = new URL(request.url).searchParams.get("style") ?? "tundra";
  const basePrompt = PROMPTS[style];
  if (!basePrompt) return Response.json({ error: "bad-style" }, { status: 400 });
  // הרחבה לרוחב המסך: התמונה מגיעה עם צדדים אפורים, והמודל ממשיך את הסצנה לתוכם (באותה קריאה)
  const widen = new URL(request.url).searchParams.get("wide") === "1";
  // אנשים בתמונה של השחקן: "No people" בסוף הפרומפט לא הספיק (המודל שומר כל עצם, כולל אנשים), אז מבקשים במפורש למחוק אותם.
  // נכנס רק כשיש מקום בתקרה של 800 התווים; ברוחב מסך משתמשים בפתיח קצר יותר כדי לפנות לו מקום
  const fits = (t: string) => t.length + PEOPLE_RULE.length <= PROMPT_LIMIT;
  const base = SHORT_PROMPTS[style] ?? basePrompt;
  const prompt = widen
    ? (fits(WIDE_PREFIX + basePrompt) ? WIDE_PREFIX + basePrompt + PEOPLE_RULE
      : fits(WIDE_PREFIX_SHORT + basePrompt) ? WIDE_PREFIX_SHORT + basePrompt + PEOPLE_RULE : WIDE_PREFIX + basePrompt)
    : basePrompt + PEOPLE_RULE;
  // מגבלת אורך: לא חותכים בשקט (הכללים החשובים היו נחתכים), מחזירים שגיאה
  const sent = widen ? prompt : (fits(base) ? base + PEOPLE_RULE : base);
  if (sent.length > PROMPT_LIMIT) return Response.json({ error: "prompt-too-long", length: sent.length, limit: PROMPT_LIMIT }, { status: 400 });
  const body = new Uint8Array(await request.arrayBuffer());
  if (body.length < 1000 || body.length > MAX_UPLOAD_BYTES) return Response.json({ error: "bad-size" }, { status: 413 });

  // בדיקת כפילות: אותה תמונה ואותן הגדרות כבר עובדו (על ידי מישהו כלשהו)? מחזירים אותה, בלי מכסה ובלי עלות.
  const reqUrl = new URL(request.url);
  const dedupe = reqUrl.searchParams.get("sandbox") !== "1" && reqUrl.searchParams.get("nocache") !== "1";
  let cacheStub: DurableObjectStub | null = null;
  if (dedupe) {
    const promptHash = (await sha256Hex(new TextEncoder().encode((SHORT_PROMPTS[style] ?? "") + prompt))).slice(0, 12);
    const keyText = `${await sha256Hex(body)}:${await sha256Hex(new TextEncoder().encode(reqUrl.search))}:${promptHash}`;
    cacheStub = env.QUOTA.get(env.QUOTA.idFromName(`img:${keyText}`));
    for (let wait = 0; wait < 45; wait++) {
      const begin = await (await cacheStub.fetch("https://quota/img-begin", { method: "POST" })).text();
      if (begin === "have") {
        const hit = await cacheStub.fetch("https://quota/img-get");
        if (hit.status === 200) {
          return new Response(hit.body, { headers: { "content-type": hit.headers.get("content-type") ?? "image/jpeg", "cache-control": "no-store", "x-provider": "cache" } });
        }
        break;
      }
      if (begin === "ok") break;
      await new Promise((r) => setTimeout(r, 2000)); // מישהו כבר מעבד את אותה תמונה: מחכים לתוצאה שלו
    }
  }
  const releaseBegin = async () => { if (cacheStub) { try { await cacheStub.fetch("https://quota/img-end", { method: "POST" }); } catch { /* ignore */ } } };

  const perDevice = Number(env.DAILY_PER_DEVICE ?? "20");
  const budget = Number(env.DAILY_BUDGET ?? "100");
  const ownerHeader = request.headers.get("x-owner") ?? "";
  const isOwner = !!env.OWNER_KEY && ownerHeader.length === env.OWNER_KEY.length && ownerHeader === env.OWNER_KEY;
  if (!isOwner) {
    if (!(await takeQuota(env, `dev:${device}`, perDevice))) {
      await releaseBegin();
      return Response.json({ error: "daily-limit" }, { status: 429 });
    }
    if (!(await takeQuota(env, "global", budget))) {
      await refundQuota(env, `dev:${device}`);
      await releaseBegin();
      return Response.json({ error: "budget-reached" }, { status: 429 });
    }
  }
  const fail = async (status: number, error: string, url?: string) => {
    await releaseBegin();
    if (!isOwner) {
      await refundQuota(env, `dev:${device}`);
      await refundQuota(env, "global");
    }
    return Response.json({ error, url }, { status });
  };

  try {
    const wanted = new URL(request.url).searchParams.get("provider");
    const provider = wanted ?? (env.OPENAI_API_KEY ? "openai" : "gemini");
    const size = new URL(request.url).searchParams.get("size") === "portrait" ? "1024x1536" : "1536x1024";
    const q = new URL(request.url).searchParams;
    const quality = ["low", "medium", "high"].includes(q.get("quality") ?? "") ? (q.get("quality") as string) : undefined;
    const model = /^gpt-image-[a-z0-9.\-]{1,30}$/.test(q.get("model") ?? "") ? (q.get("model") as string) : undefined;
    const muModel = MUAPI_MODELS.includes(q.get("model") ?? "") ? (q.get("model") as string) : "qwen3-image-to-image";
    const result =
      provider === "muapi" ? await callMuapi(env, style, sent, body, muModel, q.get("sandbox") === "1", wantedAspect(q, size === "1024x1536"))
      : provider === "openai" ? await callOpenAI(env, prompt, body, size, quality, model)
      : await callGemini(env, prompt, body);
    if ("error" in result) return fail(502, result.error, result.url);
    if (cacheStub) {
      try { await cacheStub.fetch(`https://quota/img-put?mime=${encodeURIComponent(result.mime)}`, { method: "POST", body: result.bytes }); } catch { await releaseBegin(); }
    }
    return new Response(result.bytes, { headers: { "content-type": result.mime, "cache-control": "no-store", "x-provider": provider } });
  } catch {
    return fail(502, "upstream-error");
  }
}

async function sha256Hex(data: Uint8Array): Promise<string> {
  const digest = await crypto.subtle.digest("SHA-256", data);
  return [...new Uint8Array(digest)].map((b) => b.toString(16).padStart(2, "0")).join("");
}

/** יחס רוחב/גובה מבוקש (aspect=1.333), או לפי כיוון התמונה */
function wantedAspect(q: URLSearchParams, portrait: boolean): number {
  const a = parseFloat(q.get("aspect") ?? "");
  if (a >= 0.4 && a <= 2.5) return a;
  return portrait ? 9 / 16 : 16 / 9;
}

type ImageResult = { bytes: Uint8Array; mime: string } | { error: string; url?: string };

function fromBase64(data: string): Uint8Array {
  const bin = atob(data);
  const out = new Uint8Array(bin.length);
  for (let i = 0; i < bin.length; i++) out[i] = bin.charCodeAt(i);
  return out;
}

async function callGemini(env: Env, prompt: string, body: Uint8Array): Promise<ImageResult> {
  if (!env.GEMINI_API_KEY) return { error: "gemini-not-configured" };
  const res = await fetch(`https://generativelanguage.googleapis.com/v1beta/models/${GEMINI_MODEL}:generateContent`, {
    method: "POST",
    headers: { "content-type": "application/json", "x-goog-api-key": env.GEMINI_API_KEY },
    body: JSON.stringify({
      contents: [{ parts: [{ text: prompt }, { inline_data: { mime_type: "image/jpeg", data: toBase64(body) } }] }],
      generationConfig: { responseModalities: ["TEXT", "IMAGE"] },
    }),
  });
  if (!res.ok) return { error: `gemini-${res.status}` };
  const json = (await res.json()) as any;
  const parts: any[] = json?.candidates?.[0]?.content?.parts ?? [];
  const image = parts.find((p) => p.inlineData?.data || p.inline_data?.data);
  const data: string | undefined = image?.inlineData?.data ?? image?.inline_data?.data;
  if (!data) return { error: "gemini-no-image" };
  return { bytes: fromBase64(data), mime: image?.inlineData?.mimeType ?? image?.inline_data?.mime_type ?? "image/png" };
}

/** OpenAI Images API (edits). הדגם נקבע במשתנה OPENAI_IMAGE_MODEL; ברירת מחדל: הקטן והזול */
async function callOpenAI(env: Env, prompt: string, body: Uint8Array, size: string, quality?: string, model?: string): Promise<ImageResult> {
  if (!env.OPENAI_API_KEY) return { error: "openai-not-configured" };
  const form = new FormData();
  form.append("model", model || env.OPENAI_IMAGE_MODEL || "gpt-image-1-mini");
  form.append("prompt", prompt);
  form.append("size", size);
  form.append("quality", quality || env.OPENAI_IMAGE_QUALITY || "medium");
  form.append("output_format", "jpeg");
  form.append("image", new Blob([body], { type: "image/jpeg" }), "photo.jpg");
  const res = await fetch("https://api.openai.com/v1/images/edits", {
    method: "POST",
    headers: { authorization: `Bearer ${env.OPENAI_API_KEY}` },
    body: form,
  });
  if (!res.ok) {
    const text = (await res.text()).slice(0, 160).replace(/[^\w .:,-]/g, "");
    return { error: `openai-${res.status}-${text}` };
  }
  const json = (await res.json()) as any;
  const data: string | undefined = json?.data?.[0]?.b64_json;
  if (!data) return { error: "openai-no-image" };
  return { bytes: fromBase64(data), mime: "image/jpeg" };
}

/** רשימה לבנה של דגמי עריכה ב-Muapi (כדי שאי אפשר יהיה להפעיל דגם יקר אחר דרך השרת) */
const MUAPI_MODELS = [
  "qwen3-image-to-image",
  "qwen-image-edit-plus",
  "qwen-image-edit",
  "qwen-image-edit-2511",
  "qwen2-1-image-to-image",
  "seedream-5.0-flash-edit",
  "kling-o3-image-edit",
  "flux-kontext-pro-i2i",
  "flux-2-klein-9b-edit",
  "muse-image-edit",
  "bytedance-seededit-v3",
];
/** גרסה קצרה של הפרומפט (ל-Muapi יש תקרה של 800 תווים לפרומפט) */
const PROMPT_LIMIT = 800;
const WIDE_PREFIX = "Fill the gray side areas by naturally continuing the scene to the left and right (same perspective, floor and light) into one seamless wide image. ";
const WIDE_PREFIX_SHORT = "Extend the scene seamlessly into the gray side areas, same perspective, floor and light. ";
const PEOPLE_RULE = " Erase every person completely and fill in what is behind them.";

const SHORT_PROMPTS: Record<string, string> = {
  // הבסיס הצבאי נשאר כמו שהוא (Dean): מה שנשלח בפועל עד היום, מקוצר לגבול 750 בסוף משפט
  military_mid: "This is the SAME place, transformed into an abandoned military base, painterly game concept art, stylized realism, soft visible brushwork, slightly saturated colors, gentle glow and rim light. Every object stays exactly what it is and where it is, just transformed by the theme: olive drab and khaki paint, scuffed steel plates, sandbags and camouflage netting draped over edges and tops of objects, stencil-free metal crates, rust and dust, hazard-stripe accents on ledges, cool overcast light with warm lamp spots. Every car, van and truck becomes a military vehicle of about the same size and position, and the vehicles must be VARIED, never all the same model: mix armored jeeps, a boxy armored personnel carrier with a small turret.",
  tundra:
    "Transform this exact photo into a frozen tundra winter scene, photorealistic, AAA game look. " +
    "Heavy snow on every upward-facing surface, frost on walls and objects, long icicles hanging from every overhead edge, glossy icy floor with snow patches. " +
    "Cold cinematic light, blue shadows, cyan highlights. Far end clearly visible. " +
    "Keep the exact camera, framing and the position and shape of every wall, pillar, object and opening; every existing object (cabinets, bicycles) stays visible where it is. " +
    "Add only these on empty floor, far apart, none in the center: exactly 1 jagged ice rock about chest height and exactly 1 small low snow mound; no crates or boxes. " +
    "No people, no text. Keep exact dimensions; no crop.",
  tundra_mid:
    "Transform this exact photo into a frozen tundra winter scene, painterly game concept art, stylized realism, soft brushwork, slightly saturated colors, gentle glow. " +
    "Heavy fresh snow on every upward-facing surface, frost and ice crystals on walls and objects, glossy icy floor with snow patches. " +
    "Cold light, deep blue shadows, soft cyan highlights, warm lights stay recognizable. Keep the far end clearly visible. " +
    "Keep the exact camera, framing and composition and the position of every wall, pillar, object and opening. " +
    "Do not add, remove or move any object; no crates, boxes, barrels or new props anywhere, the floor stays clean of added objects. Smooth natural snow and ice only. No people, no text. Keep exact dimensions; no crop.",
  tundra_toon: "Transform this exact photo into a frozen ice world, stylized 3D mobile game art like a polished cartoon shooter level: vivid saturated blues and cyans, glossy smooth surfaces, crisp clean shapes, bright and punchy. Thick snow on every upward-facing surface, large glossy icicles hanging from every overhead edge and railing, big translucent blue ice crystal clusters growing from the bases of walls and corners, frosted walls, a shiny wet icy floor with strong reflections. Glowing cold-blue lights, warm orange lamps kept as accents. Far end clearly visible with light blue haze. Keep the exact camera, framing and the position and shape of every wall, pillar, object and opening. No people, no creatures, no text. Keep exact dimensions; no crop.",
  tundra_toon2: "Transform this exact photo into a frozen ice world at night, stylized 3D mobile game art like a polished cartoon shooter level. Deep saturated dark blues, strong contrast, glossy surfaces, crisp shapes. Thick snow on upward surfaces, large glossy icicles on overhead edges and railings, translucent blue ice crystals along walls and in corners, frosted walls. Reduce excessive ice decoration by 20%. Keep all original objects exactly in place, size and shape, clearly visible and recognizable. Ice must never cover or obscure objects. Wet icy floor with strong reflections, warm orange lamps, cyan rim lighting. Far end sharp, minimal haze. Keep central gameplay area open and monsters clearly visible. Same camera and framing. No people, creatures or text. Exact dimensions, no crop.",
  tundra_toon3: "Transform this exact photo into a magical frozen ice fortress, stylized 3D mobile game art like a polished cartoon shooter level: rich saturated blues and cyans, deep shadows, glossy surfaces, crisp clean shapes. Walls and pillars partly encased in thick clear blue ice, huge glowing ice crystal clusters that emit soft cyan light at the bases of walls and in corners, long heavy icicles on every overhead edge, snow drifts on ledges. Shiny icy floor with bright reflections of the glowing crystals. Warm orange lamps as accents. Far end clearly visible. Keep the exact camera, framing and the position and shape of every wall, pillar, object and opening; the floor center stays open. No people, no creatures, no text. Keep exact dimensions; no crop.",
  tundra_v4: "Apply a FROZEN TUNDRA visual skin to this exact photo: a fixed game level, not a new scene. Keep the exact camera, composition, geometry and every object (pillars, platforms, railings, cabinets, windows, doors, barriers, bollards, speed bumps, walls, ceiling, pipes) in the same place, size, shape and silhouette; they are monster hiding spots. Never move, remove, merge, hide or add large objects. Change only materials and lighting: thick frost and ice on surfaces, icicles on edges and ceilings, glowing blue ice crystals beside structures, frosted glass, snow along floor edges, glossy cracked icy floor with reflections, cyan and arctic-blue light, warm orange lamps, distant fog. Stylized 3D cartoon game art like Brawl Stars. No characters, weapons, UI or text. Exact size, no crop.",
  tundra_v5: "Turn this exact photo into the same real place, frozen: a photorealistic winter version, not a painting or cartoon. It is a fixed game level. Keep the exact camera, composition, geometry, real materials and every object (pillars, platforms, railings, cabinets, windows, doors, barriers, bollards, speed bumps, walls, ceiling, pipes) in the same place, size, shape and silhouette; they are monster hiding spots. Never move, remove, merge, hide or add large objects. Add only realistic frost and thin ice on surfaces, real icicles on edges and ceilings, clear ice crystals beside structures, frosted glass, snow along floor edges, a wet icy floor with reflections, cold blue light with the original warm lamps, light haze. Crisp, cinematic. No people, creatures or text. Exact size, no crop.",
  tundra_v6: "Turn this exact photo into a photorealistic Frozen Tundra. Preserve the exact architecture, camera perspective, geometry and the position, size and shape of EVERY object; never move, remove, replace or add objects: all are gameplay hiding spots and stay unchanged and visible. Change ONLY materials, textures and lighting: natural ice on concrete, frosted glass, authentic icicles, snow accumulation, frozen puddles, subtle ice crystals, cinematic cold blue light with realistic warm industrial lights, natural shadows, reflections, subtle mist. NO cartoon, illustration, fantasy painting or stylized game background: it must look like a real photo, a believable home for colorful 3D cartoon monsters. Keep the central combat area open. No characters, UI or text. Exact size, no crop.",
  jungle: "This is the SAME place, years later, reclaimed by a lush jungle, photorealistic, AAA game look. Every object stays exactly what it is and where it is, just aged and overgrown: thick moss, ferns and vines covering floors, ledges, walls and the tops of objects, roots creeping over surfaces, big tropical leaves growing from cracks, damp stone and puddles. Warm golden light shafts, rich greens, keep original colors recognizable. Keep the far end clearly visible. Sharp, high contrast. Keep the exact same camera, framing and composition, and the exact position, size and shape of every wall, pillar, car, object and opening. Do not add, remove, move or replace any object. No people, no animals, no text. Keep exact image dimensions; no crop, zoom or rotate.",
  jungle_mid: "This is the SAME place, years later, reclaimed by a lush jungle, painterly game concept art, stylized realism, soft visible brushwork, slightly saturated colors, gentle glow and rim light. Every object stays exactly what it is and where it is, just aged and overgrown: thick moss, ferns and vines covering floors, ledges, walls and the tops of objects, roots creeping over surfaces, big tropical leaves growing from cracks. Warm golden light, rich greens. Keep the exact same camera, framing and composition, and the exact position, size and shape of every wall, pillar, car, object and opening. Do not add, remove, move or replace any object. No people, no animals, no text. Keep exact image dimensions; no crop, zoom or rotate.",
  jungle_toon: "This is the SAME place, years later, reclaimed by a lush jungle, stylized 3D cartoon game art, smooth glossy rounded shapes, bold saturated colors, like a polished mobile game level. Every object stays exactly what it is and where it is, just aged and overgrown: thick moss, ferns and vines covering floors, ledges, walls and the tops of objects, roots creeping over surfaces, big tropical leaves growing from cracks, damp stone and puddles. Warm golden light, rich greens. Keep the exact same camera, framing and composition, and the exact position, size and shape of every wall, pillar, car, object and opening. Do not add, remove, move or replace any object. No people, no animals, no text. Keep exact image dimensions; no crop, zoom or rotate.",
  rockforest: "This is the SAME place, years later, reclaimed by a mossy pine forest, photorealistic, AAA game look. Every object stays exactly what it is and where it is, just aged and overgrown: concrete turns weathered and cracked, covered in moss, lichen and small mushrooms, tree roots and a few thin trunks creeping along walls, fallen leaves and pebbles on the floor. Soft overcast light, cool green-grey tones, gentle mist, keep original colors recognizable. Keep the far end clearly visible. Sharp, high contrast. Keep the exact same camera, framing and composition, and the exact position, size and shape of every wall, pillar, car, object and opening. Do not add, remove, move or replace any object. No people, no animals, no text. Keep exact image dimensions; no crop, zoom or rotate.",
  rockforest_mid: "This is the SAME place, years later, reclaimed by a mossy pine forest, painterly game concept art, stylized realism, soft visible brushwork, slightly saturated colors, gentle glow and rim light. Every object stays exactly what it is and where it is, just aged and overgrown: concrete turns weathered and cracked, covered in moss, lichen and small mushrooms, tree roots and a few thin trunks creeping along walls, fallen leaves and pebbles on the floor. Soft overcast light, cool green-grey tones, gentle mist,. Keep the exact same camera, framing and composition, and the exact position, size and shape of every wall, pillar, car, object and opening. Do not add, remove, move or replace any object. No people, no animals, no text. Keep exact image dimensions; no crop, zoom or rotate.",
};
const MUAPI_BASE = "https://api.muapi.ai/api/v1";

/** Muapi: מעלים את התמונה, שולחים בקשה לדגם ובודקים את התוצאה עד שהיא מוכנה (עד כדקה) */
async function callMuapi(env: Env, style: string, prompt: string, body: Uint8Array, model: string, sandbox: boolean, aspect: number): Promise<ImageResult> {
  // יחס התמונה הקרוב ביותר מהרשימה שהדגמים תומכים בה. כך המבנה נשמר והניתוח של המקור מתאים לתמונה החדשה
  const presets = [
    { r: 21 / 9, a: "21:9", w: 2016, h: 864 },
    { r: 16 / 9, a: "16:9", w: 1536, h: 864 },
    { r: 3 / 2, a: "3:2", w: 1440, h: 960 },
    { r: 4 / 3, a: "4:3", w: 1376, h: 1032 },
    { r: 1, a: "1:1", w: 1024, h: 1024 },
    { r: 3 / 4, a: "3:4", w: 1032, h: 1376 },
    { r: 2 / 3, a: "2:3", w: 960, h: 1440 },
    { r: 9 / 16, a: "9:16", w: 864, h: 1536 },
  ];
  const pick = presets.reduce((best, p) => (Math.abs(Math.log(p.r / aspect)) < Math.abs(Math.log(best.r / aspect)) ? p : best));
  const key = sandbox ? env.MUAPI_KEY_TEST : env.MUAPI_KEY;
  if (!key) return { error: "muapi-not-configured" };
  const clip = async (res: Response) => (await res.text()).slice(0, 160).replace(/[^\w .:,-]/g, "");
  const form = new FormData();
  form.append("file", new Blob([body], { type: "image/jpeg" }), "photo.jpg");
  const up = await fetch(`${MUAPI_BASE}/upload_file`, { method: "POST", headers: { "x-api-key": key }, body: form });
  if (!up.ok) return { error: `muapi-upload-${up.status}-${await clip(up)}` };
  const imageUrl: string | undefined = ((await up.json()) as any)?.url;
  if (!imageUrl) return { error: "muapi-no-upload-url" };

  const submit = await fetch(`${MUAPI_BASE}/${model}`, {
    method: "POST",
    headers: { "x-api-key": key, "content-type": "application/json" },
    // לדגמים שונים שמות שדות שונים לתמונה ולגודל: שולחים את כולם (שדות מיותרים מתעלמים מהם)
    body: JSON.stringify({
      prompt,
      image_url: imageUrl,
      images_list: [imageUrl],
      aspect_ratio: pick.a,
      width: pick.w,
      height: pick.h,
    }),
  });
  if (!submit.ok) return { error: `muapi-submit-${submit.status}-${await clip(submit)}` };
  const id: string | undefined = ((await submit.json()) as any)?.request_id;
  if (!id) return { error: "muapi-no-request-id" };

  for (let i = 0; i < 40; i++) {
    await new Promise((r) => setTimeout(r, 2000));
    const res = await fetch(`${MUAPI_BASE}/predictions/${id}/result`, { headers: { "x-api-key": key } });
    if (!res.ok) return { error: `muapi-result-${res.status}-${await clip(res)}` };
    const json = (await res.json()) as any;
    const status = String(json?.status ?? "").toLowerCase();
    if (status === "completed") {
      const first = json?.outputs?.[0];
      const url: string | undefined = typeof first === "string" ? first : first?.url;
      if (!url) return { error: "muapi-no-output" };
      // ה-CDN של Muapi חוסם בקשות בלי כותרות של דפדפן (403), לכן מזדהים כדפדפן
      const browserHeaders = {
        "user-agent": "Mozilla/5.0 (Linux; Android 14; SM-A546B) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Mobile Safari/537.36",
        accept: "image/avif,image/webp,image/png,image/jpeg,image/*;q=0.8",
        referer: "https://muapi.ai/",
      };
      let img = await fetch(url, { headers: browserHeaders });
      if (img.status === 403 || img.status === 401) img = await fetch(url, { headers: { ...browserHeaders, "x-api-key": key } });
      if (!img.ok) return { error: `muapi-download-${img.status}-${new URL(url).host}${sandbox ? "-sandbox" : ""}`, url };
      return { bytes: new Uint8Array(await img.arrayBuffer()), mime: img.headers.get("content-type") ?? "image/jpeg" };
    }
    if (status === "failed" || status === "error") return { error: `muapi-failed-${String(json?.error ?? "").slice(0, 100).replace(/[^\w .:,-]/g, "")}` };
  }
  return { error: "muapi-timeout" };
}

/** מונה יומי פשוט: מפתח אחד לכל יום. אובייקט לכל מכשיר ואחד גלובלי. */
export class Quota implements DurableObject {
  constructor(private ctx: DurableObjectState) {}

  async fetch(request: Request): Promise<Response> {
    const url = new URL(request.url);
    if (url.pathname.startsWith("/img-")) return this.imageCache(url, request);
    const day = url.searchParams.get("day") ?? "";
    const key = `day:${day}`;
    const used = (await this.ctx.storage.get<number>(key)) ?? 0;
    if (url.pathname === "/take") {
      const limit = Number(url.searchParams.get("limit") ?? "0");
      if (used >= limit) return new Response("full", { status: 429 });
      await this.ctx.storage.put(key, used + 1);
      return new Response("ok");
    }
    if (url.pathname === "/peek") return Response.json({ used });
    if (url.pathname === "/refund") {
      await this.ctx.storage.put(key, Math.max(0, used - 1));
      return new Response("ok");
    }
    return new Response("?", { status: 404 });
  }

  /**
   * מטמון תוצאות העיבוד (בדיקת כפילות): אותה תמונה + אותו סגנון = אותה תוצאה, בלי לשלם שוב.
   * נשמר בחלקים של עד מגה (מגבלת ערך באחסון), ופג אחרי 60 יום. "begin" מסמן עיבוד שבתהליך, כדי שבקשות מקבילות לא ישלמו פעמיים.
   */
  private async imageCache(url: URL, request: Request): Promise<Response> {
    const st = this.ctx.storage;
    const meta = await st.get<{ at: number; chunks: number; mime: string }>("meta");
    const fresh = !!meta && Date.now() - meta.at < IMG_TTL_MS;
    if (url.pathname === "/img-get") {
      if (!fresh || !meta) return new Response("none", { status: 404 });
      const parts: Uint8Array[] = [];
      let total = 0;
      for (let i = 0; i < meta.chunks; i++) {
        const c = await st.get<ArrayBuffer>(`c${i}`);
        if (!c) return new Response("none", { status: 404 });
        const u = new Uint8Array(c);
        parts.push(u);
        total += u.length;
      }
      const out = new Uint8Array(total);
      let o = 0;
      for (const u of parts) { out.set(u, o); o += u.length; }
      return new Response(out, { headers: { "content-type": meta.mime } });
    }
    if (url.pathname === "/img-begin") {
      if (fresh) return new Response("have");
      const busy = await st.get<number>("busy");
      if (busy && Date.now() - busy < 150_000) return new Response("busy");
      await st.put("busy", Date.now());
      return new Response("ok");
    }
    if (url.pathname === "/img-end") {
      await st.delete("busy");
      return new Response("ok");
    }
    if (url.pathname === "/img-put") {
      const bytes = new Uint8Array(await request.arrayBuffer());
      if (bytes.length === 0 || bytes.length > 8_000_000) return new Response("bad", { status: 400 });
      const chunks = Math.ceil(bytes.length / IMG_CHUNK);
      for (let i = 0; i < chunks; i++) {
        const part = bytes.slice(i * IMG_CHUNK, (i + 1) * IMG_CHUNK);
        await st.put(`c${i}`, part.buffer.slice(part.byteOffset, part.byteOffset + part.byteLength));
      }
      await st.put("meta", { at: Date.now(), chunks, mime: url.searchParams.get("mime") ?? "image/jpeg" });
      await st.delete("busy");
      return new Response("ok");
    }
    return new Response("?", { status: 404 });
  }
}

const IMG_CHUNK = 1_000_000;
const IMG_TTL_MS = 60 * 24 * 3600 * 1000;


// ───────────── עולמות קהילה ─────────────

const WORLD_STYLES = new Set(["tundra", "tundra_v14", "tundra_v15", "tundra_v16", "tundra_v17", "tundra_v18", "tundra_mid", "tundra_toon2", "tundra_v4", "tundra_v5", "tundra_v6", "jungle_mid", "rockforest_mid", "cyber_mid", "military_mid", "ruins_mid", "market_mid", "industrial_mid", "underwater_mid", "underwater_v2", "underwater_v3", "underwater_v4", "underwater_v5", "underwater_v6", "underwater_v7", "underwater_v8", "underwater_v9", "underwater_v10", "underwater_v11", "underwater_wide", "underwater_wide2", "cyber_wide", "tundra_s", "jungle_s", "toxic_s", "cyber_s", "military_s", "industrial_s", "ruins_s", "underwater_s", "space_s", "market_s", "rockforest_s", "candy_s", "desert_s", "haunted_s", "crystal_s", "pirate_s", "cloud_s", "volcano_s", "military_s2", "space_v2", "desert_v2", "haunted_v2", "crystal_v2", "pirate_v2", "cloud_v2", "candy_v3", "jungle_v2", "rockforest_v2", "cyber_v2", "military_v2", "ruins_v2", "ruins_v3", "ruins_v5", "market_v2", "industrial_v2", "space_mid", "candy_mid", "desert_mid", "haunted_mid", "candy_v2", "crystal_mid", "pirate_mid", "cloud_mid"]);
const MAX_WORLD_BYTES = 1_800_000;
const MAX_ANALYSIS_BYTES = 2_500_000;
const SHARES_PER_DEVICE_PER_DAY = 10;
const REPORTS_TO_HIDE = 3;

function validDevice(request: Request): string | null {
  const device = request.headers.get("x-device") ?? "";
  return /^[A-Za-z0-9_-]{8,64}$/.test(device) ? device : null;
}

/** מסיר מקובץ JPEG נתוני EXIF/XMP/הערות (מיקום, מכשיר, זמן). משאיר את התמונה ואת פרופיל הצבע */
function stripJpegMetadata(src: Uint8Array): Uint8Array {
  if (!(src[0] === 0xff && src[1] === 0xd8)) return src;
  const parts: Uint8Array[] = [src.subarray(0, 2)];
  let i = 2;
  while (i + 4 <= src.length) {
    if (src[i] !== 0xff) break;
    const m = src[i + 1];
    if (m === 0xff) { i++; continue; }
    if (m === 0xda || m === 0xd9) break;
    const len = (src[i + 2] << 8) | src[i + 3];
    if (len < 2 || i + 2 + len > src.length) return src;
    const drop = m === 0xe1 || (m >= 0xe3 && m <= 0xed) || m === 0xef || m === 0xfe;
    if (!drop) parts.push(src.subarray(i, i + 2 + len));
    i += 2 + len;
  }
  parts.push(src.subarray(i));
  const out = new Uint8Array(parts.reduce((n, p) => n + p.length, 0));
  let o = 0;
  for (const p of parts) { out.set(p, o); o += p.length; }
  return out;
}

/** עמוד בדיקה ומחיקה לעולמות מדווחים: דורש ADMIN_KEY */
async function adminApi(request: Request, env: Env, url: URL): Promise<Response> {
  if (!env.ADMIN_KEY || request.headers.get("x-admin-key") !== env.ADMIN_KEY) return new Response("forbidden", { status: 403 });
  const index = env.WORLDS_INDEX.get(env.WORLDS_INDEX.idFromName("main"));
  const idOf = () => { const id = url.searchParams.get("id") ?? ""; return /^[a-f0-9]{16,64}$/.test(id) ? id : null; };
  const pass = async (path: string) => {
    const res = await index.fetch(`https://idx/${path}`, { method: "POST" });
    return new Response(res.body, { status: res.status, headers: { "content-type": "application/json", "cache-control": "no-store" } });
  };
  if (url.pathname === "/admin/api/reported" && request.method === "GET") {
    const res = await index.fetch("https://idx/reported");
    return new Response(res.body, { status: res.status, headers: { "content-type": "application/json", "cache-control": "no-store" } });
  }
  const img = url.pathname.match(/^\/admin\/api\/img\/([a-f0-9]{16,64})$/);
  if (img && request.method === "GET") {
    const obj = await env.WORLDS.get(`worlds/${img[1]}.jpg`);
    return obj ? new Response(obj.body, { headers: { "content-type": "image/jpeg", "cache-control": "no-store" } }) : new Response("gone", { status: 404 });
  }
  if (url.pathname === "/admin/api/worlds" && request.method === "GET") {
    const style = (url.searchParams.get("style") ?? "").replace(/[^a-z0-9_]/g, "");
    const res = await index.fetch(`https://idx/list?style=${style}`);
    return new Response(res.body, { status: res.status, headers: { "content-type": "application/json", "cache-control": "no-store" } });
  }
  if (request.method !== "POST") return new Response("not found", { status: 404 });
  if (url.pathname === "/admin/api/official") { const id = idOf(); return id ? pass(`mark?id=${id}&on=${url.searchParams.get("on") === "1" ? 1 : 0}`) : new Response("bad id", { status: 400 }); }
  if (url.pathname === "/admin/api/restore") { const id = idOf(); return id ? pass(`restore?id=${id}`) : new Response("bad id", { status: 400 }); }
  if (url.pathname === "/admin/api/remove") {
    const id = idOf();
    if (!id) return new Response("bad id", { status: 400 });
    // הרשומה נשארת מוסתרת (כדי שלא יועלה שוב); הקבצים נמחקים
    await env.WORLDS.delete(`worlds/${id}.jpg`);
    await env.WORLDS.delete(`worlds/${id}.bin.gz`);
    return pass(`remove?id=${id}`);
  }
  if (url.pathname === "/admin/api/ban") {
    const device = url.searchParams.get("device") ?? "";
    return /^[A-Za-z0-9_-]{8,64}$/.test(device) ? pass(`ban?device=${device}`) : new Response("bad device", { status: 400 });
  }
  return new Response("not found", { status: 404 });
}

/** POST /worlds/share?style=  (גוף: JPEG של העולם)   GET /worlds/random?style=&exclude=id,id
 *  GET /worlds/img/<id>   POST /worlds/report?id=   POST /worlds/unshare?id=   כולם עם x-device */
async function worldsApi(request: Request, env: Env, url: URL): Promise<Response> {
  if (!env.WORLDS) return Response.json({ error: "not-configured" }, { status: 503 });
  const index = env.WORLDS_INDEX.get(env.WORLDS_INDEX.idFromName("main"));
  const json = (body: unknown, status = 200) => Response.json(body, { status, headers: { "cache-control": "no-store" } });

  const imgMatch = url.pathname.match(/^\/worlds\/(img|analysis)\/([a-f0-9]{16,64})$/);
  if (imgMatch && request.method === "GET") {
    const isImg = imgMatch[1] === "img";
    const meta = await (await index.fetch(`https://idx/status?id=${imgMatch[2]}`)).json<{ ok: boolean }>();
    if (!meta.ok) return json({ error: "not-found" }, 404);
    const obj = await env.WORLDS.get(isImg ? `worlds/${imgMatch[2]}.jpg` : `worlds/${imgMatch[2]}.bin.gz`);
    if (!obj) return json({ error: "not-found" }, 404);
    return new Response(obj.body, { headers: { "content-type": isImg ? "image/jpeg" : "application/gzip", "cache-control": "public, max-age=86400" } });
  }

  const device = validDevice(request);
  if (!device) return json({ error: "bad-device" }, 400);

  if (url.pathname === "/worlds/share" && request.method === "POST") {
    const style = url.searchParams.get("style") ?? "";
    if (!WORLD_STYLES.has(style)) return json({ error: "bad-style" }, 400);
    // גוף: [אורך העולם: 4 בתים, big-endian][JPEG של העולם][ניתוח הסצנה בדחיסת gzip]
    const all = new Uint8Array(await request.arrayBuffer());
    if (all.length < 24_000 || all.length > MAX_WORLD_BYTES + MAX_ANALYSIS_BYTES + 4) return json({ error: "bad-size" }, 413);
    const worldLen = ((all[0] << 24) | (all[1] << 16) | (all[2] << 8) | all[3]) >>> 0;
    const world = stripJpegMetadata(all.subarray(4, 4 + worldLen));
    const analysis = all.subarray(4 + worldLen);
    if (worldLen < 20_000 || worldLen > MAX_WORLD_BYTES) return json({ error: "bad-size" }, 413);
    if (analysis.length < 200 || analysis.length > MAX_ANALYSIS_BYTES) return json({ error: "bad-analysis" }, 413);
    if (!(world[0] === 0xff && world[1] === 0xd8 && world[2] === 0xff)) return json({ error: "not-jpeg" }, 415);
    if (!(analysis[0] === 0x1f && analysis[1] === 0x8b)) return json({ error: "bad-analysis" }, 415);
    if (!(await takeQuota(env, `share:${device}`, SHARES_PER_DEVICE_PER_DAY))) return json({ error: "share-limit" }, 429);
    const id = (await sha256Hex(world)).slice(0, 32);
    const res = await index.fetch(`https://idx/add?id=${id}&style=${style}&device=${device}`, { method: "POST" });
    const info = await res.json<{ status: string }>();
    if (info.status === "banned") { await refundQuota(env, `share:${device}`); return json({ error: "hidden" }, 403); }
    if (info.status === "new") {
      await env.WORLDS.put(`worlds/${id}.jpg`, world, { httpMetadata: { contentType: "image/jpeg" } });
      await env.WORLDS.put(`worlds/${id}.bin.gz`, analysis, { httpMetadata: { contentType: "application/gzip" } });
    }
    return json({ id, status: info.status });
  }

  if (url.pathname === "/worlds/random" && request.method === "GET") {
    const style = url.searchParams.get("style") ?? "";
    if (!WORLD_STYLES.has(style)) return json({ error: "bad-style" }, 400);
    const exclude = (url.searchParams.get("exclude") ?? "").split(",").filter((x) => /^[a-f0-9]{16,64}$/.test(x)).slice(0, 50).join(",");
    const res = await index.fetch(`https://idx/random?style=${style}&exclude=${exclude}&device=${device}`);
    return new Response(res.body, { status: res.status, headers: { "content-type": "application/json", "cache-control": "no-store" } });
  }

  if (url.pathname === "/worlds/official" && request.method === "GET") {
    const style = url.searchParams.get("style") ?? "";
    if (!WORLD_STYLES.has(style)) return json({ error: "bad-style" }, 400);
    const res = await index.fetch(`https://idx/official?style=${style}`);
    return new Response(res.body, { status: res.status, headers: { "content-type": "application/json", "cache-control": "no-store" } });
  }

  if ((url.pathname === "/worlds/report" || url.pathname === "/worlds/unshare") && request.method === "POST") {
    const id = url.searchParams.get("id") ?? "";
    if (!/^[a-f0-9]{16,64}$/.test(id)) return json({ error: "bad-id" }, 400);
    const op = url.pathname === "/worlds/report" ? "report" : "unshare";
    const res = await index.fetch(`https://idx/${op}?id=${id}&device=${device}`, { method: "POST" });
    const info = await res.json<{ status: string }>();
    if (op === "report" && url.searchParams.get("block") === "1") await index.fetch(`https://idx/block?id=${id}&device=${device}`, { method: "POST" });
    if (op === "unshare" && info.status === "deleted") { await env.WORLDS.delete(`worlds/${id}.jpg`); await env.WORLDS.delete(`worlds/${id}.bin.gz`); }
    return json(info, res.status);
  }
  return json({ error: "not-found" }, 404);
}

/** אינדקס העולמות המשותפים. SQLite: worlds + reports (דיווח אחד לכל מכשיר לכל עולם; 3 דיווחים מסתירים) */
export class WorldsIndex implements DurableObject {
  private sql: SqlStorage;
  constructor(ctx: DurableObjectState) {
    this.sql = ctx.storage.sql;
    this.sql.exec("CREATE TABLE IF NOT EXISTS worlds (id TEXT PRIMARY KEY, style TEXT NOT NULL, device TEXT NOT NULL, at INTEGER NOT NULL, hidden INTEGER NOT NULL DEFAULT 0)");
    this.sql.exec("CREATE TABLE IF NOT EXISTS reports (id TEXT NOT NULL, device TEXT NOT NULL, PRIMARY KEY (id, device))");
    this.sql.exec("CREATE INDEX IF NOT EXISTS worlds_style ON worlds (style, hidden)");
    this.sql.exec("CREATE TABLE IF NOT EXISTS banned (device TEXT PRIMARY KEY)");
    // חסימת יוצר על ידי שחקן: עולמות של היוצר לא יוצגו לו שוב ב-RANDOM
    this.sql.exec("CREATE TABLE IF NOT EXISTS blocks (device TEXT NOT NULL, creator TEXT NOT NULL, PRIMARY KEY (device, creator))");
    // עולם רשמי: עולם שהמנהל סימן; מופיע ב-PLAY של העולם הרשמי וגם ב-RANDOM
    try { this.sql.exec("ALTER TABLE worlds ADD COLUMN official INTEGER NOT NULL DEFAULT 0"); } catch { /* כבר קיימת */ }
  }

  async fetch(request: Request): Promise<Response> {
    const url = new URL(request.url);
    const q = url.searchParams;
    const id = q.get("id") ?? "";
    const device = q.get("device") ?? "";
    const reply = (body: unknown, status = 200) => Response.json(body, { status });

    if (url.pathname === "/status") {
      const row = this.sql.exec("SELECT hidden FROM worlds WHERE id = ?", id).toArray()[0];
      return reply({ ok: !!row && Number(row.hidden) === 0 });
    }
    if (url.pathname === "/add") {
      if (this.sql.exec("SELECT 1 FROM banned WHERE device = ?", device).toArray().length) return reply({ status: "banned" });
      const row = this.sql.exec("SELECT hidden FROM worlds WHERE id = ?", id).toArray()[0];
      if (row) return reply({ status: Number(row.hidden) ? "banned" : "exists" });
      this.sql.exec("INSERT INTO worlds (id, style, device, at) VALUES (?, ?, ?, ?)", id, q.get("style") ?? "", device, Date.now());
      return reply({ status: "new" });
    }
    // סגנון = משפחה (tundra) + גרסת פרומפט (tundra_v6); מחפשים לפי המשפחה, כדי שעולמות מגרסאות קודמות לא ייעלמו
    const family = (q.get("style") ?? "").split("_")[0];
    const famWhere = "(style = ? OR substr(style, 1, ?) = ?)";
    const famArgs = [family, family.length + 1, family + "_"];
    if (url.pathname === "/random") {
      const exclude = (q.get("exclude") ?? "").split(",").filter(Boolean);
      const marks = exclude.map(() => "?").join(",");
      // עולמות רשמיים ועולמות של שחקנים, בסיכוי שווה (שלי לא נכללים, אלא אם הם רשמיים)
      const rows = this.sql.exec(
        `SELECT id FROM worlds WHERE ${famWhere} AND hidden = 0 AND (device != ? OR official = 1) AND device NOT IN (SELECT creator FROM blocks WHERE device = ?)${exclude.length ? ` AND id NOT IN (${marks})` : ""} ORDER BY RANDOM() LIMIT 1`,
        ...famArgs, device, device, ...exclude
      ).toArray();
      if (!rows.length) return reply({ error: "none" }, 404);
      return reply({ id: rows[0].id });
    }
    if (url.pathname === "/official") {
      const rows = this.sql.exec(`SELECT id FROM worlds WHERE ${famWhere} AND hidden = 0 AND official = 1 ORDER BY RANDOM() LIMIT 1`, ...famArgs).toArray();
      if (!rows.length) return reply({ error: "none" }, 404);
      return reply({ id: rows[0].id });
    }
    if (url.pathname === "/mark") {
      this.sql.exec("UPDATE worlds SET official = ? WHERE id = ?", q.get("on") === "1" ? 1 : 0, id);
      return reply({ status: "ok" });
    }
    if (url.pathname === "/list") {
      const rows = family
        ? this.sql.exec(`SELECT id, style, device, hidden, official, at FROM worlds WHERE ${famWhere} ORDER BY official DESC, at DESC LIMIT 80`, ...famArgs).toArray()
        : this.sql.exec("SELECT id, style, device, hidden, official, at FROM worlds ORDER BY official DESC, at DESC LIMIT 80").toArray();
      return reply(rows);
    }
    if (url.pathname === "/report") {
      const row = this.sql.exec("SELECT device FROM worlds WHERE id = ?", id).toArray()[0];
      if (!row) return reply({ status: "not-found" }, 404);
      this.sql.exec("INSERT OR IGNORE INTO reports (id, device) VALUES (?, ?)", id, device);
      const count = Number(this.sql.exec("SELECT COUNT(*) AS n FROM reports WHERE id = ?", id).toArray()[0].n);
      if (count >= REPORTS_TO_HIDE) this.sql.exec("UPDATE worlds SET hidden = 1 WHERE id = ?", id);
      return reply({ status: count >= REPORTS_TO_HIDE ? "hidden" : "reported" });
    }
    if (url.pathname === "/block") {
      const row = this.sql.exec("SELECT device FROM worlds WHERE id = ?", id).toArray()[0];
      if (!row) return reply({ status: "not-found" }, 404);
      if (row.device !== device) this.sql.exec("INSERT OR IGNORE INTO blocks (device, creator) VALUES (?, ?)", device, row.device);
      return reply({ status: "blocked" });
    }
    if (url.pathname === "/reported") {
      const rows = this.sql.exec(
        "SELECT * FROM (SELECT w.id, w.style, w.device, w.hidden, w.at, (SELECT COUNT(*) FROM reports r WHERE r.id = w.id) AS n FROM worlds w) WHERE hidden = 1 OR n > 0 ORDER BY n DESC, at DESC LIMIT 100"
      ).toArray();
      return reply(rows);
    }
    if (url.pathname === "/restore") {
      this.sql.exec("UPDATE worlds SET hidden = 0 WHERE id = ?", id);
      this.sql.exec("DELETE FROM reports WHERE id = ?", id);
      return reply({ status: "restored" });
    }
    if (url.pathname === "/remove") {
      this.sql.exec("UPDATE worlds SET hidden = 1 WHERE id = ?", id);
      return reply({ status: "removed" });
    }
    if (url.pathname === "/ban") {
      this.sql.exec("INSERT OR IGNORE INTO banned (device) VALUES (?)", device);
      this.sql.exec("UPDATE worlds SET hidden = 1 WHERE device = ?", device);
      return reply({ status: "banned" });
    }
    if (url.pathname === "/unshare") {
      const row = this.sql.exec("SELECT device, hidden FROM worlds WHERE id = ?", id).toArray()[0];
      if (!row) return reply({ status: "not-found" }, 404);
      if (row.device !== device) return reply({ status: "forbidden" }, 403);
      // עולם שהוסתר בדיווחים נשאר ברשומה (כדי שלא יועלה שוב); רק עולם תקין נמחק
      if (Number(row.hidden)) return reply({ status: "hidden" });
      this.sql.exec("DELETE FROM worlds WHERE id = ?", id);
      return reply({ status: "deleted" });
    }
    return reply({ error: "not-found" }, 404);
  }
}

const CODE_ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"; // בלי O,0,I,1,L שמתבלבלים
const CODE_LENGTH = 5;
const MAX_PEERS = 4;
const MAX_MESSAGE_BYTES = 900_000;

function newCode(): string {
  const bytes = new Uint8Array(CODE_LENGTH);
  crypto.getRandomValues(bytes);
  let out = "";
  for (const b of bytes) out += CODE_ALPHABET[b % CODE_ALPHABET.length];
  return out;
}

const CREATOR_KINDS = new Set(["floor", "spotsoff", "objects", "windows"]);

async function creatorPut(request: Request, env: Env, url: URL): Promise<Response> {
  if (!env.WORLDS) return new Response("Not found", { status: 404 });
  const name = (url.searchParams.get("name") ?? "").replace(/[^A-Za-z0-9_.-]/g, "").slice(0, 80);
  const kind = url.searchParams.get("kind") ?? "";
  const key = (url.searchParams.get("key") ?? "").replace(/[^A-Za-z0-9_-]/g, "").slice(0, 80);
  if (!name || !CREATOR_KINDS.has(kind)) return new Response("bad request", { status: 400 });
  const body = await request.arrayBuffer();
  // עד 20 עצמים מסומנים, 64KB לעצם (קודם 400KB: מ-7 עצמים ומעלה הסימון נדחה בשקט)
  if (body.byteLength > 1_500_000) return new Response("too big", { status: 413 });
  if (!key) return new Response("bad request", { status: 400 });
  // לפי מפתח התמונה (שם השלב במטא-דאטה): תמונות שונות לא דורסות זו את זו
  const k = `creator/${key}/${kind}`;
  if (body.byteLength === 0) await env.WORLDS.delete(k);
  else await env.WORLDS.put(k, body, { customMetadata: { key, name, at: new Date().toISOString() } });
  return Response.json({ ok: true }, { headers: { "cache-control": "no-store" } });
}

async function creatorDump(request: Request, env: Env): Promise<Response> {
  if (!env.WORLDS || !env.ADMIN_KEY || request.headers.get("x-admin") !== env.ADMIN_KEY) return new Response("Not found", { status: 404 });
  const out: { name: string; kind: string; key: string; at: string; data: string }[] = [];
  let cursor: string | undefined;
  do {
    const page = await env.WORLDS.list({ prefix: "creator/", cursor, include: ["customMetadata"] });
    for (const o of page.objects) {
      const [, folder, kind] = o.key.split("/");
      const obj = await env.WORLDS.get(o.key);
      if (!obj) continue;
      const bytes = new Uint8Array(await obj.arrayBuffer());
      let bin = "";
      for (let i = 0; i < bytes.length; i += 0x8000) bin += String.fromCharCode(...bytes.subarray(i, i + 0x8000));
      out.push({ name: o.customMetadata?.name ?? folder, kind, key: o.customMetadata?.key ?? folder, at: o.customMetadata?.at ?? "", data: btoa(bin) });
    }
    cursor = page.truncated ? page.cursor : undefined;
  } while (cursor);
  return Response.json(out, { headers: { "cache-control": "no-store" } });
}

export default {
  async fetch(request: Request, env: Env): Promise<Response> {
    const url = new URL(request.url);

    if (url.pathname === "/create") {
      return Response.json({ code: newCode() }, { headers: { "cache-control": "no-store" } });
    }

    if (url.pathname === "/restyle") return restyle(request, env);
    if (url.pathname === "/admin") return env.ADMIN_KEY ? new Response(ADMIN_HTML, { headers: { "content-type": "text/html; charset=utf-8", "cache-control": "no-store" } }) : new Response("Not found", { status: 404 });
    if (url.pathname.startsWith("/admin/api/")) return adminApi(request, env, url);
    if (url.pathname.startsWith("/worlds/")) return worldsApi(request, env, url);
    // עדכון האפליקציה מתוך המשחק: build.yml מעלה לכאן (R2) את ה-APK של כל בנייה ב-main
    if (url.pathname === "/app/latest.json" || url.pathname === "/app/snapboo.apk") {
      if (!env.WORLDS) return new Response("Not found", { status: 404 });
      const apk = url.pathname.endsWith(".apk");
      if (apk) {
        // APK גדול מ-300MB מועלה בחלקים (מגבלת wrangler); מגישים אותם ברצף כקובץ אחד
        const info = await env.WORLDS.get("app/latest.json");
        const parts = info ? Number(((await info.json()) as { parts?: number }).parts ?? 0) : 0;
        if (parts > 0) {
          const heads = await Promise.all(Array.from({ length: parts }, (_, i) => env.WORLDS!.head(`app/snapboo.apk.part${i}`)));
          if (heads.every(Boolean)) {
            const total = heads.reduce((n, h) => n + (h as R2Object).size, 0);
            const { readable, writable } = new FixedLengthStream(total);
            (async () => {
              for (let i = 0; i < parts; i++) {
                const part = await env.WORLDS!.get(`app/snapboo.apk.part${i}`);
                if (!part) break;
                await part.body.pipeTo(writable, { preventClose: true });
              }
              await writable.close();
            })().catch(async () => { try { await writable.abort(); } catch { /* */ } });
            return new Response(readable, {
              headers: { "content-type": "application/vnd.android.package-archive", "content-length": String(total), "cache-control": "no-store" },
            });
          }
        }
      }
      const obj = await env.WORLDS.get(apk ? "app/snapboo.apk" : "app/latest.json");
      if (!obj) return new Response("Not found", { status: 404 });
      return new Response(obj.body, {
        headers: {
          "content-type": apk ? "application/vnd.android.package-archive" : "application/json",
          "content-length": String(obj.size),
          "cache-control": "no-store",
        },
      });
    }
    if (url.pathname === "/quota") {
      const device = request.headers.get("x-device") ?? "";
      if (!/^[A-Za-z0-9_-]{8,64}$/.test(device)) return Response.json({ error: "bad-device" }, { status: 400 });
      const limit = Number(env.DAILY_PER_DEVICE ?? "20");
      const stub = env.QUOTA.get(env.QUOTA.idFromName(`dev:${device}`));
      const { used } = await (await stub.fetch(`https://quota/peek?day=${today()}`)).json<{ used: number }>();
      return Response.json({ limit, left: Math.max(0, limit - used) }, { headers: { "cache-control": "no-store" } });
    }
    if (url.pathname === "/privacy") return CONTACT_EMAIL.startsWith("__") ? new Response("Not found", { status: 404 }) : new Response(PRIVACY_HTML, { headers: { "content-type": "text/html; charset=utf-8", "cache-control": "public, max-age=3600" } });
    // עריכות יוצר מהמשחק (רצפה ביד, מחבואים שכובו, עצמים שנוספו): נשמרות כאן כדי להכניס אותן לשלבים רשמיים
    if (url.pathname === "/creator/put" && request.method === "POST") return creatorPut(request, env, url);
    if (url.pathname === "/creator/dump") return creatorDump(request, env);
    if (url.pathname === "/lab") return new Response(LAB_HTML, { headers: { "content-type": "text/html; charset=utf-8", "cache-control": "no-store" } });

    const match = url.pathname.match(/^\/room\/([A-Za-z0-9]{4,8})$/);
    if (match) {
      if (request.headers.get("Upgrade") !== "websocket") {
        return new Response("Expected WebSocket", { status: 426 });
      }
      const code = match[1].toUpperCase();
      const stub = env.ROOMS.get(env.ROOMS.idFromName(code));
      return stub.fetch(request);
    }

    return new Response("SnapBoo rooms server", { status: 200 });
  },
};

interface Attachment {
  id: number;
  role: "host" | "guest";
}

export class Room implements DurableObject {
  constructor(private ctx: DurableObjectState, private env: Env) {}

  private peers(): WebSocket[] {
    return this.ctx.getWebSockets();
  }

  async fetch(request: Request): Promise<Response> {
    const existing = this.peers();
    if (existing.length >= MAX_PEERS) {
      return new Response("Room full", { status: 409 });
    }

    const pair = new WebSocketPair();
    const client = pair[0];
    const server = pair[1];

    // המארח הוא הראשון בחדר. מספרים רצים לפי מי שכבר מחובר (נשמרים ב-attachment)
    const taken = new Set(existing.map((ws) => (ws.deserializeAttachment() as Attachment | null)?.id ?? 0));
    let id = 1;
    while (taken.has(id)) id++;
    const hasHost = existing.some((ws) => (ws.deserializeAttachment() as Attachment | null)?.role === "host");
    const role: Attachment["role"] = hasHost ? "guest" : "host";

    this.ctx.acceptWebSocket(server);
    server.serializeAttachment({ id, role } satisfies Attachment);

    const count = existing.length + 1;
    server.send(JSON.stringify({ t: "hello", id, role, peers: count }));
    for (const ws of existing) {
      ws.send(JSON.stringify({ t: "join", id, role, peers: count }));
    }

    return new Response(null, { status: 101, webSocket: client });
  }

  async webSocketMessage(ws: WebSocket, message: string | ArrayBuffer): Promise<void> {
    if (message === "ping") {
      ws.send("pong");
      return;
    }
    const size = typeof message === "string" ? message.length : message.byteLength;
    if (size > MAX_MESSAGE_BYTES) {
      ws.send(JSON.stringify({ t: "error", reason: "too-large" }));
      return;
    }
    for (const other of this.peers()) {
      if (other !== ws) other.send(message);
    }
  }

  async webSocketClose(ws: WebSocket, code: number, reason: string, wasClean: boolean): Promise<void> {
    this.handleLeave(ws);
    try { ws.close(code, reason); } catch { /* כבר סגור */ }
  }

  async webSocketError(ws: WebSocket): Promise<void> {
    this.handleLeave(ws);
  }

  private handleLeave(ws: WebSocket): void {
    const info = ws.deserializeAttachment() as Attachment | null;
    const rest = this.peers().filter((p) => p !== ws);
    if (info?.role === "host") {
      for (const p of rest) {
        try {
          p.send(JSON.stringify({ t: "closed", reason: "host-left" }));
          p.close(1000, "host-left");
        } catch { /* ignore */ }
      }
      return;
    }
    for (const p of rest) {
      p.send(JSON.stringify({ t: "leave", id: info?.id ?? 0, peers: rest.length }));
    }
  }
}
