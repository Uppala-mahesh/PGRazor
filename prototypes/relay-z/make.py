from pathlib import Path
import re,base64,json
def data(p):return 'data:image/'+('svg+xml' if p.suffix=='.svg' else 'png')+';base64,'+base64.b64encode(p.read_bytes()).decode()
s=Path('Z.html').read_text()
def sub(a,b):
 global s
 assert a in s,a
 s=s.replace(a,b)
def span(a,b,repl):
 global s
 i=s.index(a);j=s.index(b,i)
 s=s[:i]+repl+'\n'+s[j:]
sub(', user-scalable=no','')
sub('PGRazor — independent interface study','PGRazor · Relay / Z')
art=Path('prior/studio/art')
artfiles='ic_map ic_pin_pressed ic_target ic_speedometer ic_walk TodayView_Icon_Transfer ic_phone ic_inspect ic_fav_pressed ic_journal TodayView_Icon_Event ic_occlusionButton_off display btn_pokedex btn_battle'.split()
pics={k:data(art/(k+'.png')) for k in artfiles}
pics['mark']=data(art/'pgrazor.svg')
sub('const ART = {','const ART = {'+json.dumps(pics)[1:-1]+',')
sub('</head>','<style>\n'+Path('hybrid.css').read_text()+'\n'+Path('details.css').read_text()+'\n</style></head>')
foot=s[s.index("  h += '<div class=\"home-foot"):s.index('/* ------------------------------------------------------------------ search */')].split('  return h;')[0]
home=Path('home.js').read_text().replace(' FOOT',foot)
span('function homeHTML()', '/* ------------------------------------------------------------------ search */',home)
span('function renderQuick()', 'function placeQuick()',Path('menu.js').read_text())
sub("const LS = 'pgrazor.prototype.v1';","const LS = 'pgrazor.relayz.3.'+(location.hash.slice(1)||'panel');")
sub("  pb.innerHTML = body;","""  pb.innerHTML = body;
  relayHeader(id);
  const top=pb.querySelector('.hub-top')
  if(top){document.querySelector('.appbar .hub-top')?.remove();document.querySelector('.appbar').insertBefore(top,$('#search-btn'))}""")
sub("state.theme==='dark'?'light':'dark';save()", "state.theme==='dark'?'light':'dark';prefs().settings.darktheme=state.theme==='dark';save()")
sub("const t = $('#pads .pad[data-id=\"cooldown\"] .pm-t');","""const clock=$('#hub-clock');if(clock)clock.textContent=fmtTime(state.cooldown)
    const t = $('#pads .pad[data-id="cooldown"] .pm-t');""")
sub("if (tp) tp.textContent = fmtTime(state.cooldown);","""if(tp)tp.textContent=state.cooldown?fmtTime(state.cooldown):'Ready';
      const c=$('#quick [data-quick="teleport"]');if(c){const name=quickAria(quickById('teleport'));c.title=name;c.setAttribute('aria-label',name);if(!state.cooldown){c.querySelector('.qlock')?.remove();c.classList.remove('unavailable')}}""")
sub("const padEl = head;","const padEl = pad;")
sub("padEl.addEventListener('pointerup', up);","padEl.addEventListener('pointerup', up);padEl.addEventListener('pointercancel', up, {once:true});")
sub("host.appendChild(el);","""host.appendChild(el);
    cfg.y=clamp(cfg.y,34,Math.max(34,window.innerHeight-el.offsetHeight-8));el.style.top=cfg.y+'px';""")
sub('clampPad(cfg, id);\n      padEl.style.left','clampPad(cfg, id);\n      cfg.y=Math.min(cfg.y,window.innerHeight-padEl.offsetHeight-8);\n      padEl.style.left')
sub("    pressEl = cell;", "    delete cell.dataset.longpressed;pressEl = cell;")
sub("      setTimeout(() => { delete cell.dataset.longpressed; }, 400);","")
sub("if (document.activeElement === cell) showTooltip", "if (document.activeElement === cell && cell.matches(':focus-visible')) showTooltip")
sub("if (cell && cell.dataset.longpressed)","if (cell && cell.dataset.longpressed && e.detail!==0)")
sub("if (id === 'speed') {\n    const vals", """if(id==='transfer'&&!prefs().quickToggles.transfer){
    openSheet('Transfer new catches?', '<p>This changes the example setting only. No Pokémon will be transferred.</p>',[
    {label:'Enable transfer',cls:'danger',onClick:()=>{closeSheet();setSet('transfercatch',true);renderQuick()}},{label:'Cancel'}]);return
  }
  if (id === 'speed') {
    const vals""")
sub("  const v = !getSet(id);\n  setSet(id, v);","""  const v = !getSet(id);
  if(v&&id==='transfercatch'){openSheet('Transfer new catches?', '<p>This changes the example setting only.</p>',[{label:'Enable transfer',cls:'danger',onClick:()=>{closeSheet();setSet('transfercatch',true);refreshPanel()}},{label:'Cancel'}]);return}
  setSet(id, v);""")
sub("icon: 'transfer', value: true, caution: true","icon: 'transfer', value: false, caution: true")
sub("prefs().settings[id] = !!v; save();","""prefs().settings[id] = !!v;
  if(id==='autothrow'||id==='transfercatch')prefs().quickToggles[id==='autothrow'?'autothrow':'transfer']=!!v;
  save();""")
sub("p.quickToggles[id] = !p.quickToggles[id];","""p.quickToggles[id] = !p.quickToggles[id];
    if(id==='autothrow'||id==='transfer')p.settings[id==='transfer'?'transfercatch':'autothrow']=p.quickToggles[id];""")
sub("p.pads = Object.assign({}, p.pads, p.miniPrev); p.miniPrev = null;", "Object.entries(p.miniPrev).forEach(([id,v])=>{p.pads[id].folded=v.folded}); p.miniPrev = null;")
sub("toast('Mini window on · pads compacted');","toast('Compact overlay preview');")
sub("if (q.id === 'speed') return", "if (q.id === 'miniwindow')return {text:p.miniPrev?'On':'Off',pressed:!!p.miniPrev,cls:p.miniPrev?'on':''};\n  if (q.id === 'speed') return")
sub("    save(); renderPads(); return;\n  }\n  if (q.kind === 'toggle')", "    save(); renderPads();renderQuick(); return;\n  }\n  if (q.kind === 'toggle')")
sub("const folded = p.id === 'nearby' && window.innerHeight < 640;", "const folded = ['nearby','automation'].includes(p.id) && window.innerHeight < 620;")
sub("  if (id === 'automation' || id === 'nearby') return 200;", "  if (id === 'automation' || id === 'nearby') return 224;")
sub("vw - 208, y: landscape ? 150 : (compact ? 316 : Math.round(vh * 0.42))","vw - 234, y: landscape ? 132 : (compact ? 258 : Math.round(vh * 0.415))")
sub("Math.round(vh * (landscape ? 0.59 : 0.72))","Math.min(vh-148,Math.round(vh*(landscape?.56:.72)))")
sub("let x = l.left, y = l.top - h - 6;", """if(q.classList.contains('rail')){
    q.style.left=(l.left<vw/2?vw-w-10:10)+'px';q.style.top=Math.max(28,(vh-h)/2)+'px';return
  }
  let x = l.left, y = l.top - h - 6;""")
sub("  q.style.left = x + 'px';\n  q.style.top = y + 'px';", """  q.style.left = (l.left<vw/2?12:Math.max(6,vw-w-12))+'px';
  q.style.top = clamp(l.top-h-10,30,Math.max(30,vh-h-10))+'px';""")
span("  let x = l.left, y = l.top - h - 6;","  q.style.left = (l.left", "  const x=l.left;")
sub("data-hf=\"' + minId", "placeholder=\"Min\" data-hf=\"' + minId")
sub("data-hf=\"' + maxId", "placeholder=\"Max\" data-hf=\"' + maxId")
sub('Private prototype · 20 quick actions','Offline preview')
sub("Feeds › Nearby › Hunt · proposal","Nearby · Sample data")
sub("1.8.2 · up to date","Offline preview")
sub("initCore();\ninitPanelBoot();","""state.quickOpen=false;state.panelOpen=false;state.quickEdit=false;
initCore();
initPanelBoot();
initRelay();
function present(which){
 closeSheet();closeQuick();
 state.stack=[];
 if(which==='game'||which==='menu'){closePanel();if(which==='menu')openQuick()}
 else{openPanel(which||'home');state.stack=which==='home'?[]:['home']}
}
present(['menu','game','hunt','battles','automation','overlays'].includes(location.hash.slice(1))?location.hash.slice(1):'home');
""")
exec(Path("polish.py").read_text())
Path('Fusion.html').write_text(s)

Path('Relay-Z.html').write_text(Path('gallery.html').read_text().replace('MARKURL',pics['mark']).replace('HTMLSOURCE',json.dumps(s,ensure_ascii=False).replace('</','<\\/')))
