# a second player for the emulator checks, against the real room server. usage: fake_player.py guest CODE NAME SECONDS | host MODE SECONDS KEY STYLE
import asyncio, json, sys, random, time, urllib.request, websockets
S = 'snapboo-front.pages.dev'
async def run():
    role = sys.argv[1]
    if role == 'guest': code, name, secs = sys.argv[2], sys.argv[3], float(sys.argv[4]); mode = None
    else:
        mode, secs, key, style = sys.argv[2], float(sys.argv[3]), sys.argv[4], int(sys.argv[5]); name = 'Noa'
        code = json.load(urllib.request.urlopen(urllib.request.Request(f'https://{S}/create', headers={'User-Agent': 'okhttp/4'})))['code']; open('/tmp/fakecode', 'w').write(code)
    async with websockets.connect(f'wss://{S}/room/{code}', max_size=None, user_agent_header='okhttp/4') as ws:
        me = json.loads(await ws.recv()); i = me['id']; print(name, me, flush=True)
        st = dict(phase='lobby', t0=0, go=False, joined=0)
        async def say(**k): await ws.send(json.dumps(k))
        async def talk():
            n = 0; score = 0
            while True:
                n += 1; now = time.time()
                if st['phase'] == 'lobby':
                    if n % 7 == 1:
                        p = dict(t='rp', i=i, n=name, a=5 + i)
                        if mode: p.update(m=mode, tm={'1': 0, '2': 1}, w='Jungle', ws='Jungle')
                        await say(**p)
                    if mode and st['joined'] and now - st['joined'] > 14:
                        st.update(phase='game', go=False); await say(t='start', style=style, key=key, m=mode, st=1); print('start sent', flush=True)
                elif st['phase'] == 'game':
                    if st.get('m') == 'Coop':
                        if n == 1 or not st['go']: await say(t='gready'); st['go'] = True; st['t0'] = now
                        await say(t='aim', i=i, x=0.5 + 0.3 * random.random(), y=0.5)
                        if n % 3 == 0: await say(t='fire', x=random.random(), y=0.4 + 0.3 * random.random(), d=3)
                    elif not st['go']:
                        if not mode and n % 3 == 0: await say(t='vr', i=i)
                    else:
                        if not st['t0']: st['t0'] = now; score = 0; print('go', flush=True)
                        done = now - st['t0'] > secs
                        if n % 3 == 0 : 
                            if not done: score += random.randint(5, 30)
                            await say(t='vs', i=i, s=score, h=3, w=2, d=1 if done else 0)
                        if now - st['t0'] > secs + 40: st.update(phase='lobby', go=False, t0=0)
                await asyncio.sleep(.2)
        t = asyncio.create_task(talk())
        async for x in ws:
            if isinstance(x, bytes): continue
            j = json.loads(x) if x.startswith('{') else {}
            k = j.get('t')
            if k not in ('snap', 'aim', 'vs', 'rp'): print(name, '<', x[:150], flush=True)
            if k == 'vs': st['last'] = x; 
            if k == 'vs' and random.random() < .06: print(name, '<', x, flush=True)
            if k == 'rp' and not st.get('seen'): st['seen'] = 1; print(name, '<', x, flush=True)
            if k == 'join' : st['joined'] = time.time()
            if k == 'start': st.update(phase='game', go=False, t0=0, m=j.get('m'))
            if k == 'vg': st['go'] = True
            if k == 'vr' and mode: st['go'] = True; await say(t='vg')
            if k == 'end': st.update(phase='lobby')
asyncio.run(asyncio.wait_for(run(), 420))
