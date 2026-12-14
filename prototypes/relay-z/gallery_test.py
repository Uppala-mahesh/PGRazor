from playwright.sync_api import sync_playwright
with sync_playwright() as p:
 b=p.chromium.launch(executable_path='/usr/bin/chromium',args=['--no-sandbox'])
 for w,h in [(1280,993),(360,800),(320,568)]:
  page=b.new_page(viewport={'width':w,'height':h},has_touch=True,is_mobile=w<=400)
  err=[];page.set_default_timeout(3000)
  page.on('pageerror',lambda e:err.append(str(e)))
  page.on('request',lambda r:err.append('external request') if r.url.startswith('http') and not r.url.startswith('http://127.0.0.1:8431/') else None)
  page.goto('http://127.0.0.1:8431/Relay-Z.html')
  page.wait_for_timeout(550)
  print(w,'errors',err)
  f=page.frame(name='rz-home')
  assert f.locator('.hubitem').count()==6
  assert f.locator('.hubitem[data-nav=battles]').is_visible()
  if w>1023:
   assert page.frame(name='rz-menu').locator('#quick [data-quick]').count()==20
   assert page.frame(name='rz-hunt').locator('#hunt-apply').is_visible()
   page.screenshot(path='Preview.png')
   page.locator('select').last.select_option('game')
   page.wait_for_timeout(430)
   assert page.frame(name='rz-hunt').locator('#pads .pad:visible').count()==3
   page.frame(name='rz-menu').locator('[data-rail]').tap()
   f.locator('[data-density]').tap()
   page.screenshot(path='Alternate.png')
  else:
   f.locator('[data-dock=quick]').tap()
   page.wait_for_timeout(420)
   assert f.locator('#quick').is_visible()
   f.locator('[data-quick=settings]').tap()
   page.wait_for_timeout(420)
   assert f.locator('.hub').is_visible()
   f.locator('[data-nav=battles]').tap()
   assert f.locator('h1').inner_text()=='Battles'
  print('PASS',w,'no uncaught errors, correct scenes, touch navigation')
  assert not err
  page.close()
 b.close()
