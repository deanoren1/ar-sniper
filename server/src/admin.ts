/** עמוד בדיקה פשוט לעולמות מדווחים: מציג אותם עם תמונה, ומאפשר להחזיר, למחוק או לחסום את היוצר. נשען על מפתח ADMIN_KEY של השרת. */
export const ADMIN_HTML = `<!doctype html><html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>SnapBoo admin</title>
<style>
:root{color-scheme:light dark}body{font:15px system-ui,sans-serif;max-width:900px;margin:24px auto;padding:0 16px}
.card{border:1px solid #8885;border-radius:10px;padding:12px;margin:12px 0;display:flex;gap:12px;flex-wrap:wrap}
.card img{width:240px;max-width:100%;border-radius:8px;background:#8883}
button{padding:8px 12px;border-radius:8px;border:1px solid #8886;cursor:pointer;margin:2px}
.mut{opacity:.7;font-size:13px}.bad{color:#c33}
</style></head><body>
<h1>SnapBoo admin</h1>
<p><input id="key" type="password" placeholder="Admin key" size="30"> <button id="go">Reported</button></p>
<p>Official worlds: <select id="fam"><option value="">all worlds</option>
<option>tundra</option><option>jungle</option><option>cyber</option><option>military</option><option>industrial</option><option>ruins</option>
<option>underwater</option><option>space</option><option>market</option><option>rockforest</option><option>candy</option><option>desert</option>
<option>haunted</option><option>crystal</option><option>pirate</option><option>cloud</option></select> <button id="shared">Shared worlds</button></p>
<p class="mut">Share a world from the game, then mark it OFFICIAL here. Official worlds play from the world's PLAY card and also appear in RANDOM.</p>
<div id="msg" class="mut"></div><div id="list"></div>
<script>
const $=id=>document.getElementById(id);
const hdr=()=>({"x-admin-key":$("key").value});
async function api(path,method){const r=await fetch(path,{method:method||"GET",headers:hdr()});if(!r.ok)throw new Error(r.status);return r}
async function load(){
  $("msg").textContent="Loading...";$("list").innerHTML="";
  try{
    const items=await (await api("/admin/api/reported")).json();
    $("msg").textContent=items.length?items.length+" worlds":"Nothing to review";
    sessionStorage.setItem("k",$("key").value);
    for(const w of items){
      const card=document.createElement("div");card.className="card";
      const img=document.createElement("img");
      api("/admin/api/img/"+w.id).then(r=>r.blob()).then(b=>{img.src=URL.createObjectURL(b)}).catch(()=>{});
      const box=document.createElement("div");
      box.innerHTML="<b>"+w.style+"</b><br><span class='mut'>reports: "+w.n+" · "+(w.hidden?"<span class='bad'>hidden</span>":"visible")+"<br>creator: "+w.device.slice(0,8)+"…</span><br>";
      const act=(label,path)=>{const b=document.createElement("button");b.textContent=label;b.onclick=async()=>{if(!confirm(label+"?"))return;try{await api(path,"POST");load()}catch(e){alert("Failed "+e.message)}};box.appendChild(b)};
      act("RESTORE","/admin/api/restore?id="+w.id);
      act("DELETE","/admin/api/remove?id="+w.id);
      act("BAN CREATOR","/admin/api/ban?device="+encodeURIComponent(w.device));
      card.append(img,box);$("list").appendChild(card);
    }
  }catch(e){$("msg").textContent="Error: "+e.message}
}
async function shared(){
  $("msg").textContent="Loading...";$("list").innerHTML="";
  try{
    const items=await (await api("/admin/api/worlds?style="+$("fam").value)).json();
    $("msg").textContent=items.length?items.length+" worlds (official first)":"No shared worlds";
    sessionStorage.setItem("k",$("key").value);
    for(const w of items){
      const card=document.createElement("div");card.className="card";
      const img=document.createElement("img");
      api("/admin/api/img/"+w.id).then(r=>r.blob()).then(b=>{img.src=URL.createObjectURL(b)}).catch(()=>{});
      const box=document.createElement("div");
      box.innerHTML="<b>"+w.style+"</b> "+(w.official?"⭐ <b>OFFICIAL</b>":"")+"<br><span class='mut'>"+new Date(w.at).toLocaleString()+" · "+(w.hidden?"<span class='bad'>hidden</span>":"visible")+"<br>creator: "+w.device.slice(0,8)+"…</span><br>";
      const b=document.createElement("button");b.textContent=w.official?"REMOVE OFFICIAL":"MAKE OFFICIAL";
      b.onclick=async()=>{try{await api("/admin/api/official?id="+w.id+"&on="+(w.official?0:1),"POST");shared()}catch(e){alert("Failed "+e.message)}};
      box.appendChild(b);card.append(img,box);$("list").appendChild(card);
    }
  }catch(e){$("msg").textContent="Error: "+e.message}
}
$("shared").onclick=shared;
$("go").onclick=load;$("key").value=sessionStorage.getItem("k")||"";
</script></body></html>`;
