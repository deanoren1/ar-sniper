# סימולציית שלבים
מריצה את קוד המנוע האמיתי (בלי אנדרואיד) על כל שלב, ומודדת: מאיפה מפלצות נכנסות, כמה הן מתקרבות, אילו מחבואים עובדים (SPOT ... ok), וכמה זמן מפלצת מצוירת מעל משהו קרוב יותר (CUT through).
- `sim2.sh` מהדר (צריך kotlinc), `run.sh <world> <stage>` שלב אחד, `cut.sh` כל השלבים, `cmp.py <לפני> <אחרי>` השוואה. הנתיבים בסקריפטים הם של סביבת העבודה.
- סימון עצמים: `docs/tools/mark_objects.py`, הסימונים ב-`docs/stage-lab/marks_*.json`.
- בדיקה על אמולטור: push לענף `check/night*` (הכול) או `check/extra-list*` (לפי `.github/scripts/stage_list.txt`).
