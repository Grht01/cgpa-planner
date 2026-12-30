import subprocess,re,time,sys,base64,os
import xml.etree.ElementTree as E
PK='com.ahmedimrankabir.cgpaplanner'; API=int(sys.argv[1]); res=[]
def sh(c,t=60):
    try: return subprocess.run(['adb','shell',c],capture_output=True,text=True,errors='replace',timeout=t).stdout
    except subprocess.TimeoutExpired: return ''
def nodes():
    for _ in range(6):
        sh('rm -f /sdcard/u.xml; uiautomator dump /sdcard/u.xml'); x=sh('cat /sdcard/u.xml')
        try:
            out=[]
            for n in E.fromstring(x[x.index('<?xml'):].encode()).iter('node'):
                b=list(map(int,re.findall(r'\d+',n.get('bounds'))))
                out.append(dict(t=n.get('text') or '',d=n.get('content-desc') or '',c=n.get('class'),p=n.get('package'),b=b,e=n.get('enabled')))
            return out
        except Exception: time.sleep(1.5)
    return []
def find(s,exact=True,last=False):
    m=[n for n in nodes() if (n['t']==s or n['d']==s if exact else s.lower() in (n['t']+' '+n['d']).lower()) and n['b'][3]>n['b'][1]]
    return (m[-1] if last else m[0]) if m else None
def tapn(n): b=n['b']; sh(f"input tap {(b[0]+b[2])//2} {(b[1]+b[3])//2}"); time.sleep(1.3)
def swipe(up=True):
    w,h=map(int,re.findall(r'(\d+)x(\d+)',sh('wm size'))[-1]); a,b=(int(h*.7),int(h*.35)); 
    if not up:a,b=b,a
    sh(f'input swipe {w//2} {a} {w//2} {b} 400'); time.sleep(1)
def tap(s,exact=True,last=False,scroll=4):
    for i in range(scroll+1):
        n=find(s,exact,last)
        if n: tapn(n); return True
        swipe()
    print('  !! not found:',s,[n['t'] for n in nodes() if n['t']][:40]); return False
def wait(s,t=20,exact=False):
    e=time.time()+t
    while time.time()<e:
        if find(s,exact): return True
        time.sleep(1)
    return False
def edits(): return [n for n in nodes() if n['c']=='android.widget.EditText']
def put(i,v):
    ed=edits()
    if len(ed)<=i: print('  !! no field',i); return
    tapn(ed[i]); sh('input text '+v); time.sleep(.8)
def check(name,ok): res.append((name,bool(ok))); print(('PASS ' if ok else 'FAIL ')+name,flush=True)
def shot(n):
    open('s.png','wb').write(subprocess.run(['adb','exec-out','screencap','-p'],capture_output=True).stdout)
    subprocess.run(['convert','s.png','-resize','300x','-quality','60','s.jpg'])
    print(f'SHOT {API}-{n} '+base64.b64encode(open('s.jpg','rb').read()).decode(),flush=True)
def rot(r): sh(f'settings put system accelerometer_rotation 0; settings put system user_rotation {r}'); time.sleep(4)
def pid(): return sh(f'pidof {PK} || ps | grep {PK}').strip()
def launch(): sh(f'am start -W -n {PK}/.MainActivity'); time.sleep(4)

for ime in sh('ime list -s').split(): sh('pm disable-user --user 0 '+ime.split('/')[0])
sh('logcat -c'); launch()
def setf(i,v):
    ed=edits()
    if len(ed)<=i: print('  !! no field',i); return
    tapn(ed[i]); sh('input keyevent 123; '+'input keyevent 67; '*13); sh('input text '+v); time.sleep(.8)
check('app opens with quick start', wait('Start in under a minute',60)); shot('empty')
tap('Quick start'); setf(0,'3.2'); setf(1,'60'); setf(3,'123'); setf(4,'3.5'); shot('quick'); rot(1)
e=[n['t'] for n in edits()]; check('quick start form keeps text after rotation', '3.2' in e); rot(0); tap('Save')
check('quick start CGPA shown', wait('3.20',15,True)); check('needed average is right', wait('average about 3.79',5)); shot('home-start')
tap('Records'); tap('+ Add trimester'); e=edits(); print('  suggested name:',e and e[0]['t']); check('trimester name is suggested', e and re.match(r'(Spring|Summer|Fall) 20',e[0]['t'])); setf(0,'T1'); tap('Save')
check('trimester saved', wait('T1',15,True))
tap('+ Add course'); e=[n['t'] for n in edits()]; check('credits filled in', '3' in e); put(0,'TESTA'); put(1,'Algebra'); rot(1)
e=[n['t'] for n in edits()]; check('course form keeps text after rotation','TESTA' in e); rot(0); shot('course')
tap('Save + next'); check('save and next stays open', wait('TESTA added',10)); put(0,'TESTB'); tap('Save + next'); wait('TESTB added',10); put(0,'OLDC')
tap('No, first time',False)
for _ in range(5):
    n=find('Yes, old grade was C')
    if n: break
    m=[x for x in nodes() if x['t'].startswith('Yes, old')]
    if len(m)>2: x=(m[0]['b'][0]+m[0]['b'][2])//2; sh(f"input swipe {x} {m[-2]['b'][1]} {x} {m[0]['b'][1]} 500"); time.sleep(1.5)
if n: tapn(n)
else: print('  !! old grade C not reached')
shot('retake'); tap('Save'); check('old grade shown', wait('Old grade C',15)); shot('records')
sh('input keyevent 4'); time.sleep(2); check('Back returns to Home', wait('Cumulative GPA',10)); check('CGPA with retake is 3.36', find('3.36')); check('backup reminder shown', find('Back up your records')); shot('home')
tap('Profile'); put(0,'Tester'); tap('Home'); tap('Profile'); e=edits()
check('unsaved profile text survives tab change', e and e[0]['t']=='Tester'); tap('Save profile & settings'); time.sleep(2)
for t in ('Target','What-if','Suggestions'):
    tap('Plan'); tap(t); check('Plan > '+t+' opens', bool(find({'Target':'Planned new credits','What-if':'What-if simulator','Suggestions':'Suggested courses'}[t],False)))
    if t=='Target': swipe(); check('retake panel shown', find('Retakes that help most')); shot('target')
tap('Courses'); check('Courses opens', wait('Curriculum manager',10))
sh('am force-stop '+PK); launch(); check('data persists after restart', wait('Hello, Tester',40) and find('3.36'))
def export(btn,fn,head):
    tap('Profile'); tap(btn,scroll=5); time.sleep(3); old=pid(); sh('am kill '+PK); time.sleep(1)
    if pid()==old and old:
        subprocess.run(['adb','root'],capture_output=True); time.sleep(3); sh('kill -9 '+old.split()[0 if API>23 else 1]); time.sleep(1)
    print('  process killed while picker open:',pid()!=old)
    n=find('SAVE') or find('Save') 
    if n: tapn(n)
    else: print('  !! no save button',[x['t'] for x in nodes() if x['t']])
    ok=wait('exported' if btn.startswith('Export') else 'Backup saved',25); time.sleep(1)
    body=sh(f'head -c 200 /sdcard/Download/{fn}'); check(f'{btn}: message shown after app was killed',ok); check(f'{btn}: file has content', head in body); print('  size',sh(f'ls -l /sdcard/Download/{fn}').strip())
if API>=29:
    export('Create JSON backup','cgpa-planner-backup.json','schemaVersion'); tap('Home'); check('reminder gone after backup', wait('Cumulative GPA',10) and not find('Back up your records')); export('Export course history CSV','cgpa-course-history.csv','trimester,code'); export('Export PDF report','cgpa-academic-report.pdf','%PDF')
    subprocess.run(['adb','pull','/sdcard/Download/cgpa-academic-report.pdf','r.pdf'],capture_output=True)
    txt=subprocess.run(['pdftotext','-layout','r.pdf','-'],capture_output=True,text=True,errors='replace').stdout; print(txt)
    check('PDF opens and shows the right data', 'CGPA: 3.36' in txt and 'quick start' in txt and 'TESTA' in txt and 'Tester' in txt)
    sh('cmd uimode night yes'); time.sleep(3); tap('Home'); shot('dark'); sh('cmd uimode night no')
sh('input keyevent 3'); time.sleep(2); w,h=map(int,re.findall(r'(\d+)x(\d+)',sh('wm size'))[-1]); sh(f'input swipe {w//2} {int(h*.85)} {w//2} {int(h*.2)} 300') if API>23 else (find('Apps',False) and tapn(find('Apps',False))); time.sleep(3); shot('launcher')
log=sh('logcat -d -v brief *:E'); crash=[l for l in log.splitlines() if 'FATAL EXCEPTION' in l or 'ANR in '+PK in l]
i=log.find('FATAL EXCEPTION'); app=[l for l in log.splitlines() if PK in l and 'AndroidRuntime' in l]
check('no app crash in log', not app)
if app: print(log[i:i+3000])
print(f'SUMMARY API {API}: {sum(o for _,o in res)}/{len(res)} passed'); sys.exit(0 if all(o for _,o in res) else 1)
