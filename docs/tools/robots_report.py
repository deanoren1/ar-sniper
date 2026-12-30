"""robots_report.py [branch prefix] : one table from the robots' play.txt files (branches check-out-*): deaths, hits and seconds per setup, averaged over repeats"""
import subprocess,re,sys,collections
pre=sys.argv[1] if len(sys.argv)>1 else 'check-out'
subprocess.run(['git','fetch','-q','origin',f'+refs/heads/{pre}-*:refs/remotes/origin/{pre}-*'])
D=collections.defaultdict(list); bad=[]
for b in subprocess.run(['git','branch','-r','--list',f'origin/{pre}-*','--format=%(refname:short)'],capture_output=True,text=True).stdout.split():
    t=subprocess.run(['git','show',f'{b}:play.txt'],capture_output=True,text=True).stdout
    for g in re.split(r'^=== ',t,flags=re.M)[1:]:
        n=g.split('\n')[0]; m=re.search(r'END (\w+) hurtTotal=(\d+) deaths=(\d+) firstDeath=(\d+) seconds=(\d+)',g)
        if '=' not in n: continue
        bad+=[n+' | '+l for l in g.split('\n') if re.search('STUCK|EMPTY|CRASH|TIMEOUT|FAILED',l)]
        mem=[int(x) for x in re.findall(r'mem=(\d+)MB',g)]
        if m: D[n].append([int(m[i]) for i in (2,3,4,5)]+[(mem[-1]-mem[0]) if len(mem)>1 else 0])
print(f"{'setup':58} n  hits deaths firstDeath seconds memGrow")
for n,v in sorted(D.items()):
    a=[sum(x[i] for x in v)/len(v) for i in range(5)]
    print(f"{n:58} {len(v)} {a[0]:5.1f} {a[1]:5.1f}  {','.join(str(x[2]) for x in v):9} {a[3]:6.0f} {a[4]:6.0f}")
print('\n'.join(bad))
