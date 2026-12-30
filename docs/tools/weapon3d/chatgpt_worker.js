window._run=async function(id){
if(window._running)return 'already';window._running=1;window._log=window._log||[];window._stop=0;
const L=m=>{_log.push(new Date().toTimeString().slice(0,8)+' '+m);if(_log.length>200)_log.shift()};
const sleep=ms=>new Promise(r=>setTimeout(r,ms));
const db=await new Promise(r=>{const q=indexedDB.open('snapboo_sheets');q.onsuccess=()=>r(q.result)});
const get=k=>new Promise(r=>{const a=db.transaction('g').objectStore('g').get(k);a.onsuccess=()=>r(a.result)});
const keys=()=>new Promise(r=>{const a=db.transaction('g').objectStore('g').getAllKeys();a.onsuccess=()=>r(a.result)});
const put=(k,v)=>new Promise((r,x)=>{const t=db.transaction('g','readwrite');t.objectStore('g').put(v,k);t.oncomplete=()=>r();t.onerror=()=>x(t.error)});
const btns=()=>[...document.querySelectorAll('button')];
const M=()=>[...document.querySelectorAll('main')].filter(m=>m.offsetWidth>0).pop()||document.querySelector('main');
const pics=()=>[...M().querySelectorAll('img')].filter(i=>i.offsetWidth>0&&i.complete&&i.naturalWidth>=1000&&/^(Generated|נוצר)/.test(i.alt));
const ed=()=>[...document.querySelectorAll('div.ProseMirror')].filter(e=>e.offsetWidth>0).pop();
const jobs=JSON.parse(await get('_hold.json'));
document.title='W'+id;
while(!window._stop){try{
  const until=+(localStorage._sb_until||0);if(Date.now()<until){await sleep(15000);continue}
  const have=new Set(await keys());let j=null;
  for(const q of jobs){if(have.has(q.n))continue;const c=+(localStorage['_sbq_'+q.n]||0);if(Date.now()-c<9*60000)continue;const t=+(localStorage['_sbt_'+q.n]||0);if(t>=4)continue;localStorage['_sbq_'+q.n]=Date.now();j=q;break}
  if(!j){const left=jobs.filter(q=>!have.has(q.n)&&+(localStorage['_sbt_'+q.n]||0)<4).length;if(!left){L('all done');break}await sleep(20000);continue}
  window._cur=j.n;L('start '+j.n);
  const nc=btns().concat([...document.querySelectorAll('a')]).find(b=>/^(New chat|צ.אט חדש)/.test((b.getAttribute('aria-label')||b.innerText||'').trim()));
  nc.click();
  for(let i=0;i<40&&(location.pathname!=='/'||pics().length);i++)await sleep(500);
  await sleep(2500);
  if(location.pathname!=='/'){L('no new chat');delete localStorage['_sbq_'+j.n];await sleep(20000);continue}
  const F=ed().closest('form');const inp=[...F.querySelectorAll('input[type=file]')].find(i=>i.id!=='sbin'&&i.accept===''&&i.multiple);
  const dt=new DataTransfer();for(const n of [j.n,...j.refs])dt.items.add(new File([await get('in_'+n)],n,{type:'image/webp'}));
  inp.files=dt.files;inp.dispatchEvent(new Event('change',{bubbles:true}));await sleep(14000);
  const shut=async()=>{for(let i=0;i<8;i++){const D=[...document.querySelectorAll('[role=dialog]')].filter(d=>d.offsetWidth>0).pop();if(!D)return;const c=[...D.querySelectorAll('button')].find(b=>/close|סגור|סגיר/i.test(b.getAttribute('aria-label')||''));if(c)c.click();await sleep(1200)}};
  let typed=0;for(let i=0;i<5&&!typed;i++){await shut();ed().focus();await sleep(300);if(!ed().contains(document.activeElement)&&document.activeElement!==ed())continue;document.execCommand('selectAll');document.execCommand('insertText',false,j.prompt);await sleep(1500);typed=ed().innerText.includes('1536x1024')}
  await shut();if(!typed){L('not typed');delete localStorage['_sbq_'+j.n];await sleep(8000);continue}
  let s=null;for(let i=0;i<60;i++){s=[...ed().closest('form').querySelectorAll('button')].find(b=>/^(Send|שלח)/.test(b.getAttribute('aria-label')||''));if(s&&!s.disabled)break;await sleep(1000)}
  if(!s||s.disabled){L('no send');delete localStorage['_sbq_'+j.n];await sleep(10000);continue}
  s.click();const t0=Date.now();let done=0,quiet=0;await sleep(15000);
  while(Date.now()-t0<10*3600000){localStorage['_sbq_'+j.n]=Date.now();const p=pics(),lb=[...M().querySelectorAll('button')].map(b=>b.getAttribute('aria-label')||''),fin=lb.some(x=>/Copy image|Like this image/.test(x))||p.length>1;
    if(p.length){quiet++;if((fin&&quiet>=2)||quiet>=12){const b=await (await fetch(p[p.length-1].src)).blob();await put(j.n,b);done=1;L('done '+j.n+' '+b.size+' '+Math.round((Date.now()-t0)/1000)+'s');break}}
    else if(/Image generation failed|limit reached|out of images|not enough usage|מגבל|מכס/i.test(M().innerText.split('1536x1024.').pop())){if(++quiet>=5)break}else quiet=0;await sleep(4000)}
  if(!done){const all=M().innerText,tx=all.slice(all.lastIndexOf('1536x1024.')+10).slice(0,500);window._fail=tx;
    const m=tx.match(/(\d+)\s*(דקות|minutes?)/i),h=tx.match(/(\d+)\s*(שעות|hours?)/i),lim=/limit|out of images|not enough usage|מגבל|מכס|reset|מתאפס|מתחדש/i.test(tx);
    if(lim){const w=h?30:(m?Math.min(+m[1]+1,30):10);localStorage._sb_until=Date.now()+w*60000;localStorage._sb_quota=tx;L('limit '+w+'m')}
    else{localStorage['_sbt_'+j.n]=+(localStorage['_sbt_'+j.n]||0)+1;L('fail '+j.n)}
    delete localStorage['_sbq_'+j.n];await sleep(5000)}
  }catch(e){L('err '+e);await sleep(15000)}}
window._running=0;L('stopped')};
