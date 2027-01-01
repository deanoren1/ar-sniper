# taps the first node on the screen that matches one of the patterns (text, content-desc or resource-id)
import re,subprocess,sys
for _ in range(4):
    subprocess.run('adb shell uiautomator dump /sdcard/ui.xml',shell=True,capture_output=True)
    x=subprocess.run('adb shell cat /sdcard/ui.xml',shell=True,capture_output=True,text=True).stdout
    for pat in sys.argv[1:]:
        for n in re.findall(r'<node [^>]*>',x):
            g=dict(re.findall(r'([\w-]+)="([^"]*)"',n))
            if re.search(pat,g.get('text',''),re.I) or re.search(pat,g.get('content-desc',''),re.I) or re.search(pat,g.get('resource-id',''),re.I):
                a=list(map(int,re.findall(r'\d+',g['bounds'])))
                subprocess.run(f'adb shell input tap {(a[0]+a[2])//2} {(a[1]+a[3])//2}',shell=True); print('tapped',pat,g.get('text'),g.get('content-desc'),g.get('resource-id'),a); sys.exit()
print('NOT FOUND',sys.argv[1:],sorted(set(re.findall(r'(?:text|content-desc|resource-id|package)="([^"]+)"',x)))[:60])
