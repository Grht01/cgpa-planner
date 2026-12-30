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
check('app opens on empty dashboard', wait('Cumulative GPA',60)); shot('home-empty')
tap('Records'); tap('+ Add trimester'); put(0,'T1'); rot(1)
e=edits(); check('trimester form keeps text after rotation', e and e[0]['t']=='T1'); rot(0); tap('Save')
check('trimester saved', wait('T1',15,True))
tap('+ Add course'); put(0,'TESTA'); put(1,'Algebra'); put(2,'3'); shot('course-form'); rot(1)
e=[n['t'] for n in edits()]; check('course form keeps text after rotation', 'TESTA' in e); rot(0)
e=[n['t'] for n in edits()]; check('all course fields intact', e[:3]==['TESTA','Algebra','3']); tap('Save')
check('course saved and counted', wait('Counts in CGPA',15)); shot('records')
tap('Home'); check('CGPA is 4.00', wait('4.00',10,True)); shot('home')
tap('Profile'); put(0,'Tester'); tap('Home'); tap('Profile'); e=edits()
check('unsaved profile text survives tab change', e and e[0]['t']=='Tester'); shot('profile')
tap('Save profile & settings'); time.sleep(2)
for t in ('Target','What-if','Suggestions'):
    tap('Plan'); tap(t); check('Plan > '+t+' opens', bool(find({'Target':'Planned new credits','What-if':'What-if simulator','Suggestions':'Suggested courses'}[t],False)))
shot('suggestions'); tap('Courses'); check('Courses opens', wait('Curriculum manager',10))
sh('am force-stop '+PK); launch(); check('data persists after restart', wait('Hello, Tester',40) and find('4.00'))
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
    export('Create JSON backup','cgpa-planner-backup.json','schemaVersion'); export('Export course history CSV','cgpa-course-history.csv','trimester,code'); export('Export PDF report','cgpa-academic-report.pdf','%PDF')
    subprocess.run(['adb','pull','/sdcard/Download/cgpa-academic-report.pdf','r.pdf'],capture_output=True)
    txt=subprocess.run(['pdftotext','-layout','r.pdf','-'],capture_output=True,text=True,errors='replace').stdout; print(txt)
    check('PDF opens and shows the right data', 'CGPA: 4.00' in txt and 'TESTA' in txt and 'Tester' in txt)
    sh('cmd uimode night yes'); time.sleep(3); tap('Home'); shot('dark'); sh('cmd uimode night no')
log=sh('logcat -d -v brief *:E'); crash=[l for l in log.splitlines() if 'FATAL EXCEPTION' in l or 'ANR in '+PK in l]
i=log.find('FATAL EXCEPTION'); app=[l for l in log.splitlines() if PK in l and 'AndroidRuntime' in l]
check('no app crash in log', not app)
if app: print(log[i:i+3000])
print(f'SUMMARY API {API}: {sum(o for _,o in res)}/{len(res)} passed'); sys.exit(0 if all(o for _,o in res) else 1)
