let group = 0;
const artwork = {location:'compass',catching:'pokeball',transfer:'btn_pokedex',items:'vgp',battles:'btn_battle',buddy:'auto-friends',events:'TodayView_Icon_Event',research:'rally',automation:'auto-incense',feeds:'ic_inspect',overlays:'routecube',display:'display',accounts:'accounts',diagnostics:'ic_journal'};
const groupKeys = [['location','catching','transfer','items','battles','buddy'],['automation','feeds','research','events','overlays'],['display','accounts','diagnostics']];
const quickPics = {map:'ic_map',teleport:'ic_pin_pressed',gametap:'ic_target',speed:'ic_speedometer',autowalk:'ic_walk',autothrow:'pokeball',shinies:'auto-shiny-scan',transfer:'TodayView_Icon_Transfer',gifts:'auto-gifts',miniwindow:'ic_phone',feeds:'ic_inspect',favorites:'ic_fav_pressed',hotspots:'raid',routes:'route',research:'ic_journal',automation:'auto-incense',events:'TodayView_Icon_Event',account:'accounts',hide:'ic_occlusionButton_off',settings:'display'};
function sprite(n){return '<img draggable="false" alt="" class="sprite" src="'+ART[n]+'">'}
const tourLines = '<svg viewBox="0 0 180 140" preserveAspectRatio="xMaxYMid slice" aria-hidden="true"><g fill="none" stroke="currentColor" stroke-width="1.3">'+Array.from({length:19},(_,i)=>'<path d="M '+(-7+i*7)+' 146 q 68 -34 36 -68 t 44 -49 t 21 -68"/>').join('')+'</g></svg>'
const tilesIcon='<svg viewBox="0 0 24 24" class="icon" fill="none" stroke="currentColor" stroke-width="1.8"><rect x="4" y="4" width="6" height="6" rx="1.5"/><rect x="14" y="4" width="6" height="6" rx="1.5"/><rect x="4" y="14" width="6" height="6" rx="1.5"/><rect x="14" y="14" width="6" height="6" rx="1.5"/></svg>'
function homeHTML(){
 const p=prefs(), tour=p.tasks.tour, active=tour.state==='running'
 const cards=!!p.relayTiles
 const account=state.account==='a2'?'Trainer B':'Trainer A'
 const tabNames=['Play','Automation','App']
 const definitions=PGR.home.groups.flatMap(g=>g.items)
 const pages=groupKeys[group].map(key=>definitions.find(d=>d.to===key))
 let h='<div class="hub"><div class="hub-top"><button class="accountBtn" data-dlg="accounts" aria-label="Switch account, '+account+'">'+sprite('pikachu')+account+icon('chevrondown')+'</button><button data-night aria-label="Change light or dark theme">'+icon('display')+'</button></div>'
 h+='<div class="tour"><button class="tourOpen" data-open-task="tour">'+tourLines+sprite('compass')+'<span class="tourTag"><i></i>'+(active?'Tour running':esc(taskStateLabel(tour.state)))+'</span><strong>PokéStop Tour</strong><span class="track"><b style="width:'+clamp(Math.round(tour.progress/12*100),0,100)+'%"></b></span><span class="trip tnum">'+tour.progress+' of 12 stops</span></button></div>'
 h+='<div class="vitals"><button data-nav="nearby">'+sprite('combee')+'<span><small>Nearby</small><b>Combee <em>180 m</em></b></span></button><button data-dlg="cooldownhistory">'+icon('clock')+'<span><small>Cooldown</small><b class="tnum" id="hub-clock">'+fmtTime(state.cooldown)+'</b></span></button></div>'
 h+='<div class="hubTabs">'+tabNames.map((n,i)=>'<button aria-pressed="'+(group===i)+'" data-group="'+i+'">'+n+'</button>').join('')+'<button aria-label="'+(cards?'Switch to list':'Switch to tiles')+'" data-density>'+ (cards?icon('feeds'):tilesIcon)+'</button></div>'
 h+='<div class="hub-items '+(cards?'tiled':'')+'">'+pages.map(d=>'<button data-nav="'+d.to+'" class="hubitem"><span class="hub-art">'+sprite(artwork[d.to])+'</span><span class="hub-detail"><b>'+esc(d.name)+'</b><small>'+esc(d.sub)+'</small></span>'+icon('chevron')+'</button>').join('')+'</div>'
 if(group===2)h+=homeFoot()
 return h+'</div>'
}
function homeFoot(){
 let h='';
 FOOT
}
function relayHeader(id){
 const panel=$('#panel')
 panel.dataset.page=id
 if(id!=='home')return
 const h=$('#page-title')
 h.innerHTML=sprite('mark')+'PGRazor'
 $('#page-sub').textContent=''
}
function initRelay(){
 const bar=document.createElement('footer')
 bar.className='relayBar'
 bar.innerHTML=[['map','map','Map'],['hunt','target','Hunt'],['quick','','Menu'],['overlays','layers','Overlays'],['automation','sliders','Tasks']].map(([id,g,t])=>'<button data-dock="'+id+'">'+(g?icon(g):tilesIcon)+'<span>'+t+'</span></button>').join('')
 $('#panel').appendChild(bar)
 const body=$('#panel-body')
 document.addEventListener('click',e=>{
  const b=e.target.closest('button');if(!b)return
  const a=b.dataset
  if(a.dock){if(a.dock==='quick'){closePanel();openQuick()}else go(a.dock)}
  if(a.group!=null){group=+a.group;renderPanel();body.scrollTop=0}
  if(a.density!=null){prefs().relayTiles=!prefs().relayTiles;save();refreshPanel()}
  if(a.night!=null){state.theme=state.theme==='dark'?'light':'dark';save();syncSettings();renderPanel()}
  if(a.rail!=null){prefs().rail=!prefs().rail;save();renderQuick()}
  if(a.slide){const [id,dir]=a.slide.split(':');const arr=prefs().quickOrder[quickById(id).band];const i=arr.indexOf(id);if(arr[i+Number(dir)])moveQuickEntry(id,arr[i+Number(dir)])}
 })
 $('#quick').addEventListener('contextmenu',e=>e.preventDefault())
 const obs=new MutationObserver(()=>document.body.classList.toggle('hasMenu',!$('#quick').hidden))
 obs.observe($('#quick'),{attributes:true,attributeFilter:['hidden']})
}
