Balloon monster states (_b2, _b1, _b0) for every world. Replaces ../balloon_states.py, whose straight cut sliced the head off
once all balloons were popped. Needs numpy, opencv, scipy, PyMaxflow; run in a folder that has `bal/`.
1. `bal0.py <world...>`: graph cut between the balloons and the body in every cell of the full sheet (follows the drawn outlines).
2. `balmake.py <world...>`: takes the whole middle balloon (balsplit.py) + one side balloon, places them with a stem on the clean body.
bal0.py reads the shipped _b0 only to find where the body is.
