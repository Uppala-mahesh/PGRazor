from playwright.sync_api import sync_playwright
with sync_playwright() as p:
 b=p.chromium.launch(executable_path='/usr/bin/chromium',args=['--no-sandbox'])
 page=b.new_page(viewport={'width':390,'height':844})
 page.set_default_timeout(2500)
 err=[]
 page.on("pageerror",lambda e:err.append(str(e)[:200]))
 page.on("request",lambda r:err.append('unexpected request '+r.url[:32]) if r.url.startswith('http') and not r.url.startswith('http://127.0.0.1:8431/') else None)
 page.goto('http://127.0.0.1:8431/Fusion.html')
 page.evaluate('document.fonts.ready')
 page.wait_for_timeout(350)
 loc=page.locator
 def hit(sel):loc(sel).first.click()
 def js(x):return page.evaluate(x)
 def wait(t=305):page.wait_for_timeout(t)
 def show(n):
  js("present('"+n+"')");wait()
 def shot(n):page.screenshot(path='check-'+n+'.png')
 def viewport(w,h):page.set_viewport_size({'width':w,'height':h});wait(60)
 assert js('PGR.quick.length')==20 and js('PGR.pads.length')==13
 print('Catalog counts:',js('[PGR.quick.length,PGR.tasks.length,PGR.pads.length]'))
 hit('.accountBtn');assert loc('#modal').is_visible();hit('#sheet-close')
 hit('[data-night]');assert js('state.theme')=='light';shot('light');hit('[data-night]')
 hit('[data-density]');shot('tile');hit('[data-density]')
 for g in range(3):
  hit('[data-group="'+str(g)+'"]')
  ids=loc('.hubitem').evaluate_all('(xs)=>xs.map(x=>x.dataset.nav)')
  for ident in ids:
   hit('.hubitem[data-nav="'+ident+'"]');assert js('state.page')==ident,(ident,js('state.page'))
   if ident=='battles':assert 'raids' in loc('#panel-body').inner_text().lower()
   hit('#back-btn');assert js('state.page')=='home'
 hit('[data-group="0"]')
 print('PASS account dialog, theme, density, 14 destinations with back and Battles')
 hit('[data-dock=quick]');wait();assert loc('[data-quick]').count()==20
 assert js("[...document.querySelectorAll('.qcell img')].every(i=>i.naturalWidth>0)")
 hit('[data-quick=speed]');assert js('state.speedLabel')=='30 km/h'
 hit('[data-quick=transfer]');assert loc('#modal').is_visible();hit('#sheet-close')
 v=js("quickCellState(quickById('autothrow')).pressed")
 el=loc('[data-quick=autothrow]');el.hover();page.mouse.down();wait(970);assert loc('#tooltip').is_visible();page.mouse.up();assert js("quickCellState(quickById('autothrow')).pressed")==v
 hit('[data-quick=autothrow]');assert js('getSet("autothrow")')!=v
 hit('[data-rail]');assert loc('#quick.rail').count()==1;shot('rail');hit('[data-rail]')
 hit('[data-qedit]');shot('edit')
 assert loc('[data-hideentry=settings]').count()==0
 a=loc('[data-reorder=map]').bounding_box();r=loc('[data-reorder=teleport]').bounding_box();assert loc('[data-qcell=map] .qlabel').bounding_box()['x']>=a['x']+a['width']-1
 page.mouse.move(a['x']+15,a['y']+14);page.mouse.down();page.mouse.move(r['x']+9,r['y']+19,steps=7);page.mouse.up();assert js('prefs().quickOrder.move[1]')=='map';hit('[data-slide="map:-1"]')
 hit('[data-slide="map:1"]');assert js('prefs().quickOrder.move[1]')=='map'
 hit('[data-hideentry=map]');hit('[data-qedit]');assert loc('[data-quick]').count()==19
 hit('[data-qlabels]');assert loc('.qlabel').count()==19
 hit('[data-qlabels]');hit('[data-qedit]');hit('[data-qreset]');wait()
 if js('state.quickEdit'):hit('[data-qedit]')
 assert loc('[data-quick]').count()==20
 hit('[data-qclose]');wait()
 print('PASS PNG icons, speed, transfer confirmation, long press, state sync, side dock, labels, move/hide/reset')
 selector='.pad[data-id=automation]'
 rect=loc(selector).bounding_box()
 page.mouse.move(rect['x']+30,rect['y']+15);page.mouse.down();page.mouse.move(rect['x']+78,rect['y']+64,steps=8)
 during=loc(selector).bounding_box();assert during['x']-rect['x']>=45,(during,rect)
 page.mouse.up();wait(160)
 assert abs(loc(selector).bounding_box()['x']-during['x'])<2
 hit('[data-fold=automation]');assert loc(selector+' .pad-body').is_hidden()
 hit('[data-fold=automation]');hit('[data-padact=stop]');wait(80)
 print('Stop controls',loc('#modal button').all_inner_texts())
 page.get_by_role('button',name='Stop PokéStop Tour',exact=True).click()
 assert js('prefs().tasks.tour.state')=='stopped'
 assert loc('.pad[data-id=nearby]').is_visible()
 hit('#launcher');hit('[data-quick=settings]');wait()
 assert loc('.tourTag').inner_text().lower().find('running')<0
 print('PASS drag while held, drop, fold, stop tour, independent panels, status sync')
 hit('[data-dock=hunt]');wait()
 assert loc('.result-count .big').inner_text()=='6'
 hit('[data-preset="0"]');assert loc('.result-count .big').inner_text()=='2'
 hit('[data-seg=bg][data-val=yes]');assert loc('.result-count .big').inner_text()=='1'
 assert 'Audino' in loc('#hunt-results').inner_text()
 for key,num in [('ivmax','101'),('dmin','1001'),('cpmax','-1')]:
  loc('[data-hf='+key+']').fill(num);assert loc('#hunt-apply').is_disabled(),key
  loc('[data-hf='+key+']').fill('')
 assert loc('#hunt-apply').is_enabled()
 for t in ['rules','collection','encounters','goals','hunt']:hit('[data-hunt-tab='+t+']')
 print('PASS hunt tabs, 6 → 2 → Audino, invalid ranges')
 for w,h in [(320,568),(360,740),(412,915),(844,390),(390,844)]:
  viewport(w,h)
  for n in ['home','menu','hunt','game','battles']:
   show(n)
   if w in (320,844) and n in ('home','menu','hunt'):shot(str(w)+n)
   bad=js("""[...document.querySelectorAll('#quick,#panel,#panel-body,.pad,.appbar,.relayBar,.hub,.field,.tourOpen,.qgrid,.hubTabs')].filter(e=>{const r=e.getBoundingClientRect();return r.width>1&&(r.left< -1||r.right>innerWidth+1||r.bottom>innerHeight+1&&e.matches('.pad,#quick,#panel')||e.scrollWidth-e.clientWidth>1&&!e.matches('.hubTabs,.relayBar'))}).map(e=>[e.className,e.offsetWidth,e.scrollWidth])""")
   if bad:print('Layout issue',n,w,bad)
   assert not bad
  print('PASS viewport',w,h)
 print('Errors',err);assert not err
 b.close()
