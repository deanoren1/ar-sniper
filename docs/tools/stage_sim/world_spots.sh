# WorldSpots.kt for SpotDump: the game's own lists and merge() from AiWorldSpots.kt, without the Android part
python3 - "$1" "$2" <<'E'
import sys,re
t=open(sys.argv[1]).read(); a=t.index('    private val PLANT_NAMES'); b=t.index('    private fun indices'); m=t.index('    private fun merge('); e=t.index('    private fun buildGuide')
ind=t[b:t.index('    /**',b)]
o='package com.arsniper.ml\nobject WorldSpots {\n    var lastDebug = ""\n'+t[a:b]+ind+t[m:e]+'    val PRUNE get() = indices(PRUNE_NAMES)\n}\n'
open(sys.argv[2],'w').write(o.replace('private fun','fun').replace('private val','val'))
E
