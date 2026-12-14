function renderQuick() {
 const q=$('#quick'),p=prefs()
 if(!state.quickOpen){q.hidden=true;return}
 const editing=state.quickEdit, labeled=getSet('labeledlist')||state.textScale>=1.5
 const rail=!!p.rail&&!labeled&&!editing
 p.quickHidden=p.quickHidden.filter(id=>id!=='settings')
 q.className='quick'+(editing||labeled?' labeled':'')+(rail?' rail':'')+(editing?' arrange':'')
 q.hidden=false
 const scroll=editing?q.scrollTop:0
 const tool=(cmd,g,name,active=false)=>'<button class="qf-btn" data-'+cmd+' aria-label="'+name+'" title="'+name+'"'+(active?' aria-pressed="true"':'')+'>'+icon(g)+'</button>'
 let h='<div class="shortcuts">'
 PGR.quickBands.forEach(b=>{
  const ids=p.quickOrder[b.id].filter(id=>quickById(id)&&(editing||!p.quickHidden.includes(id)))
  if(!ids.length)return
  if(!rail)h+='<div class="band" data-band="'+b.id+'">'+(labeled||editing?'<div class="band-label">'+b.label+'</div>':'')+'<div class="qgrid">'
  ids.forEach((id,i)=>{
   const item=quickById(id),s=quickCellState(item),hidden=p.quickHidden.includes(id),pic=sprite(quickPics[id])
   if(editing){
    const move=d=>'<button class="swap" data-slide="'+id+':'+d+'" aria-label="Move '+esc(item.label)+(d<0?' up':' down')+'" '+(i+d<0||i+d>=ids.length?'disabled':'')+'>'+icon('chevrondown')+'</button>'
    h+='<div class="qcell editing'+(hidden?' ishidden':'')+'" data-qcell="'+id+'"><button class="edit-grip" data-reorder="'+id+'" aria-label="Drag '+esc(item.label)+'">'+icon('grip')+'</button><span class="qlabel">'+esc(item.label)+'</span>'+move(-1)+move(1)+(id==='settings'?'<span class="locked">'+icon('shield')+'</span>':tool('hideentry="'+id+'"',hidden?'eyeoff':'eye',(hidden?'Show ':'Hide ')+esc(item.label)))+'</div>'
   }else{
    const name=esc(quickAria(item))
    h+='<button class="qcell '+(s.cls||'')+'" role="'+(item.kind==='toggle'?'menuitemcheckbox':'menuitem')+'" data-quick="'+id+'" aria-label="'+name+'" title="'+name+'"'+(item.kind==='toggle'?' aria-checked="'+!!s.pressed+'"':'')+'>'+pic
    if(labeled)h+='<span class="qlabel">'+esc(item.label)+'</span><span class="qval">'+esc(s.text||'')+'</span>'
    else if(s.pressed)h+='<i class="qcheck">'+icon('check')+'</i>'
    else if(id==='teleport'&&state.cooldown>0)h+='<i class="qlock">'+icon('clock')+'</i>'
    h+='</button>'
   }
  })
  if(!rail)h+='</div></div>'
 })
 h+='</div><div class="quick-foot">'
 if(editing)h+=tool('qreset','reset','Reset shortcut order')+'<button data-qedit class="qdone">Done</button>'
 else h+=tool('qedit','sliders','Arrange shortcuts')+tool('qlabels','book','Show shortcut names',labeled)+tool('rail','layers',rail?'Use grid':'Use side dock',rail)+tool('qclose','close','Close menu')
 q.innerHTML=h+'</div>';q.scrollTop=scroll
 placeQuick()
}
