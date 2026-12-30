/**
 * /review: הרובוטים (‏.github/workflows/robots.yml, כל שעתיים) מעלים לכאן תקריב של כל מפלצת במחבוא, ו-Dean מסמן טוב / לא טוב.
 * R2: review/img/<key> (התמונה), review/vote/<key> (הסימון, במטא-דאטה). מקום שסומן לא מצולם שוב עד שמאפסים אותו.
 */
interface ReviewEnv { WORLDS: R2Bucket; ADMIN_KEY?: string }

const KEY = /^[A-Za-z]{2,14}_\d{1,3}_[a-z]{4,6}(_x\d{1,4}y\d{1,4}|\d{1,2})$/;
const WHYS = new Set(["float", "cut", "size", "nothide", "through", "unseen", "other"]);
const nocache = { "cache-control": "no-store" };

async function listAll(env: ReviewEnv, prefix: string): Promise<R2Object[]> {
  const out: R2Object[] = [];
  let cursor: string | undefined;
  do {
    const page: R2Objects = await env.WORLDS.list({ prefix, cursor, include: ["customMetadata"] });
    out.push(...page.objects);
    cursor = page.truncated ? page.cursor : undefined;
  } while (cursor);
  return out;
}

export async function reviewApi(request: Request, env: ReviewEnv, url: URL): Promise<Response> {
  if (!env.WORLDS) return new Response("Not found", { status: 404 });
  const op = url.pathname.slice("/review".length);
  if (op === "" || op === "/") return new Response(REVIEW_HTML, { headers: { "content-type": "text/html; charset=utf-8", ...nocache } });
  if (op === "/list") {
    const [imgs, votes] = await Promise.all([listAll(env, "review/img/"), listAll(env, "review/vote/")]);
    const v = new Map(votes.map((o) => [o.key.slice("review/vote/".length), o.customMetadata?.v ?? ""]));
    return Response.json(imgs.map((o) => { const k = o.key.slice("review/img/".length); return { k, at: o.uploaded.getTime(), v: v.get(k) ?? "" }; }), { headers: nocache });
  }
  const key = url.searchParams.get("key") ?? "";
  if (!KEY.test(key)) return new Response("bad key", { status: 400 });
  if (op === "/img") {
    const o = await env.WORLDS.get("review/img/" + key);
    return o ? new Response(o.body, { headers: { "content-type": "image/jpeg", "cache-control": "public, max-age=86400" } }) : new Response("Not found", { status: 404 });
  }
  if (op === "/vote" && request.method === "POST") {
    const v = url.searchParams.get("v") ?? "";
    if (v !== "" && v !== "good" && !WHYS.has(v)) return new Response("bad vote", { status: 400 });
    if (!(await env.WORLDS.head("review/img/" + key))) return new Response("Not found", { status: 404 });
    if (v === "") await env.WORLDS.delete("review/vote/" + key);
    else await env.WORLDS.put("review/vote/" + key, "", { customMetadata: { v, at: new Date().toISOString() } });
    return Response.json({ ok: true }, { headers: nocache });
  }
  // מכאן רק הרובוטים
  if (!env.ADMIN_KEY || request.headers.get("x-admin") !== env.ADMIN_KEY) return new Response("Not found", { status: 404 });
  if (op === "/put" && request.method === "POST") {
    if (await env.WORLDS.head("review/vote/" + key)) return Response.json({ ok: true, kept: true }, { headers: nocache });
    const body = await request.arrayBuffer();
    if (body.byteLength < 500 || body.byteLength > 400_000) return new Response("bad size", { status: 413 });
    await env.WORLDS.put("review/img/" + key, body);
    return Response.json({ ok: true }, { headers: nocache });
  }
  if (op === "/reset" && request.method === "POST") {
    await env.WORLDS.delete(["review/img/" + key, "review/vote/" + key]);
    return Response.json({ ok: true }, { headers: nocache });
  }
  return new Response("Not found", { status: 404 });
}

export const REVIEW_HTML = `<!doctype html><html lang="he" dir="rtl"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1,viewport-fit=cover"><title>SnapBoo: בדיקת מחבואים</title><style>
*{box-sizing:border-box}body{margin:0;background:#0f1424;color:#eef1fb;font:17px/1.45 system-ui,sans-serif}
main{max-width:560px;margin:0 auto;padding:12px 16px 32px}h1{font-size:20px;margin:4px 0 10px}
.tabs{display:flex;gap:6px;margin-bottom:12px}.tabs button{flex:1;padding:10px 4px;background:#1b2238;color:#b9c2de;font-size:15px}
.tabs .on{background:#3a4a86;color:#fff}button{border:0;border-radius:12px;font:inherit;color:#fff;cursor:pointer;min-height:46px}
#pic{width:100%;aspect-ratio:1;object-fit:contain;background:#080b16;border-radius:14px;display:block}
#name{margin:10px 0;color:#b9c2de;font-size:16px}#ok{width:100%;background:#1f8a4c;font-size:20px;font-weight:700;padding:14px}
.why{display:grid;grid-template-columns:1fr 1fr;gap:8px;margin-top:8px}.why button{background:#8c2f3c;padding:10px}
.nav{display:flex;gap:8px;margin-top:12px}.nav button{flex:1;background:#262f4d}
#grid{display:grid;grid-template-columns:repeat(auto-fill,minmax(150px,1fr));gap:10px}#grid button{background:#1b2238;padding:0 0 8px;font-size:13px;overflow:hidden}
#grid img{width:100%;aspect-ratio:1;object-fit:cover;display:block;margin-bottom:6px}p{color:#b9c2de}[hidden]{display:none!important}
button:focus-visible{outline:3px solid #8fb0ff}</style></head><body><main>
<h1>המפלצת במקום טוב?</h1><div class="tabs"><button id="t0"></button><button id="t1"></button><button id="t2"></button></div>
<div id="one"><img id="pic" alt=""><div id="name"></div><button id="ok">טוב</button>
<div class="why" id="why"></div><div class="nav"><button id="back">חזרה לקודמת</button><button id="skip">דילוג</button></div></div>
<div id="grid"></div><p id="msg">טוען...</p></main><script>
var W={Classic:"קלאסי",Tundra:"טונדרה",Jungle:"ג'ונגל",Cyber:"סייברפאנק",Military:"בסיס צבאי",Volcano:"הר געש",Industrial:"מחסן תעשייתי",Ruins:"חורבות",Underwater:"מתחת למים",Space:"חלל",Market:"שוק",Forest:"יער",Candy:"ממתקים",Desert:"מדבר",Haunted:"עולם רדוף",Crystal:"מערת קריסטל",Pirate:"פיראטים",Cloud:"עננים",Lab:"תמונת ניסוי"};
var P={rise:"עולה מאחורי עצם",side:"מציצה מהצד",window:"בחלון או בדלת",behind:"הולכת ליד עצם",walk:"הולכת על הרצפה"};
var Y={float:"מרחפת או לא על הרצפה",cut:"חתוכה לא טוב",size:"גדולה או קטנה מדי",nothide:"לא באמת מסתתרת",through:"נראית דרך העצם",unseen:"לא רואים אותה",other:"משהו אחר"};
var all=[],tab=0,i=0,past=[],$=function(x){return document.getElementById(x)};
function label(k){var a=k.split("_");return (W[a[0]]||a[0])+" "+a[1]+", "+(P[a[2].replace(/[0-9]/g,"")]||"")}
function src(o){return "/review/img?key="+o.k+"&t="+o.at}
function wait(){return all.filter(function(o){return !o.v})}
function bad(o){return o.v&&o.v!="good"}
function draw(){var w=wait(),g=all.filter(function(o){return o.v=="good"}),b=all.filter(bad);
 $("t0").textContent="לבדיקה ("+w.length+")";$("t1").textContent="לא טוב ("+b.length+")";$("t2").textContent="טוב ("+g.length+")";
 [0,1,2].forEach(function(n){$("t"+n).className=n==tab?"on":""});
 var one=tab==0&&w.length>0;$("one").hidden=!one;$("grid").innerHTML="";$("msg").textContent="";
 if(one){if(i>=w.length)i=0;var o=w[i];$("pic").src=src(o);$("name").textContent=label(o.k);$("back").disabled=!past.length;$("back").style.opacity=past.length?1:.4;if(w[i+1])new Image().src=src(w[i+1])}
 else if(tab==0)$("msg").textContent=all.length?"סיימת הכול. הרובוטים מוסיפים תמונות כל שעתיים.":"עוד אין תמונות. הסבב הראשון של הרובוטים בדרך.";
 else (tab==1?b:g).forEach(function(o){var c=document.createElement("button"),m=document.createElement("img");m.loading="lazy";m.src=src(o);m.alt="";c.appendChild(m);
  c.appendChild(document.createTextNode(label(o.k)+(bad(o)?": "+Y[o.v]:"")));c.title="להחזיר לבדיקה";c.onclick=function(){vote(o,"")};$("grid").appendChild(c)});
 if(tab&&$("grid").children.length)$("msg").textContent="נגיעה בתמונה מחזירה אותה לבדיקה."}
async function vote(o,v){var old=o.v;o.v=v;draw();try{var r=await fetch("/review/vote?key="+o.k+"&v="+v,{method:"POST"});if(!r.ok)throw 0}catch(e){o.v=old;draw();$("msg").textContent="הסימון לא נשמר. בדוק את החיבור ונסה שוב."}}
function mark(v){var o=wait()[i];if(!o)return;past.push(o);vote(o,v)}
$("ok").onclick=function(){mark("good")};$("skip").onclick=function(){i++;draw()};
$("back").onclick=function(){var o=past.pop();if(!o)return;o.v="";i=wait().indexOf(o);vote(o,"")};
Object.keys(Y).forEach(function(y){var b=document.createElement("button");b.textContent=Y[y];b.onclick=function(){mark(y)};$("why").appendChild(b)});
[0,1,2].forEach(function(n){$("t"+n).onclick=function(){tab=n;draw()}});
fetch("/review/list").then(function(r){return r.json()}).then(function(l){all=l.sort(function(a,b){var x=/behind|walk/.test(a.k),y=/behind|walk/.test(b.k);return x!=y?(x?1:-1):a.k<b.k?-1:1});draw()}).catch(function(){$("msg").textContent="הטעינה נכשלה. רענן את הדף."});
</script></body></html>`;
