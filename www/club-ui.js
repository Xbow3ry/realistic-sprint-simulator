function createClubUI(api) {
  const panel=document.getElementById('clubBody'), C=SprintClub;
  let tab='missions', preview=null, reactionTimer=0, cue=0, attempts=[];
  function button(action,text,disabled=false) {
    return '<button type="button" class="btn" data-club="'+action+'" '+(disabled?'disabled':'')+'>'+text+'</button>';
  }
  function card(head,body) {return '<article class="tcard"><header><h3>'+head+'</h3></header>'+body+'</article>';}
  function cancelDrill(){clearTimeout(reactionTimer);reactionTimer=0;cue=0;attempts=[];}
  function render(){
    const s=api.save(), c=C.sync(s), d=C.daily(c,C.dateKey(),s.unlocked);
    api.persist();
    document.getElementById('clubBalance').textContent=c.rp+' РП';
    let html='<nav class="club-nav">'+['missions','perks','shop'].map((t,i)=>button(t,['Задания','Ребёрты','Магазин'][i],tab===t)).join('')+'</nav>';
    if(tab==='missions'){
      html+=card('Сегодня · '+d.dist+' м',C.tasks.map((t,i)=>'<p>'+t+' · '+d.progress[i]+'/'+d.goals[i]+'</p>').join('')+'<small>За каждое задание +'+Math.round(api.base(d.dist)/2)+' М</small>');
      const j=c.contract;
      html+=card('Контракт тренера',j?C.jobs[j.type]+' · '+j.dist+' м · '+j.count+'/'+C.jobGoals[j.type]:'<p>На '+api.dist()+' м · награда '+api.base(api.dist())+' М</p>'+C.jobs.map((t,i)=>button('job'+i,t+' ×'+C.jobGoals[i])).join(''));
    }else if(tab==='shop'){
      if(preview!==null && s.life){
        const [group,name,price,color]=C.goods[preview];
        const owned=c.owned.includes(preview);
        const detail=color?'<i class="swatch large" style="background:'+color+'"></i>':(preview===5?'Обе руки над головой':'Наклон к зрителям');
        html+=card(group+' · '+name,detail+'<p>'+C.buffText(C.goods[preview])+'</p><p>'+(owned?'В коллекции':'Цена '+price+' РП · '+(c.rp>=price?'останется '+(c.rp-price)+' РП':'не хватает '+(price-c.rp)+' РП'))+'</p>'+button('confirm',owned?(c.wear[group]===preview?'Снять':'Надеть'):'Купить и надеть',!owned&&c.rp<price));
      }
      html+=card('Экипировка',s.life?C.goods.map(([group,name,price,color],i)=>{
        const owned=c.owned.includes(i);
        return button('buy'+i,(color?'<i class="swatch" style="background:'+color+'"></i>':'')+group+' · '+name+' · '+(c.wear[group]===i?'снять':owned?'надеть':price+' РП'));
      }).join(''):'Откроется после первого ребёрта.');
    }else{
      html+=card('Награды · '+s.life+'/10',C.perks.map((name,i)=>'<p>'+ (s.life>i?'✓ ':'')+(i+1)+'. '+name+' · '+C.rewards[i+1]+' РП</p>').join(''));
      if(s.life>=1)html+=card('Стартовый номер','<input id="clubBib" type="number" min="1" max="99" value="'+c.bib+'">'+button('bib','Применить'));
      if(s.life>=2)html+=card('Стартовые колодки',button('reaction','Пять стартов на реакцию')+'<p id="reactionResult"></p>');
      if(s.life>=3)html+=card('Личный призрак',button('ghost',c.personal?'Выключить личного призрака':'Включить личного призрака'));
      if(s.life>=5)html+=card('Освещение',button('night',c.night?'Дневной стадион':'Включить прожекторы'));
      if(s.life>=7)html+=card('Финишная дуэль · '+api.dist()+' м',c.traces[api.dist()]?button('duel','Последние 50 м с хода'):'Заверши забег на этой дистанции для записи призрака.');
      if(s.life>=8)html+=card('Своя трибуна','<input id="fanA" type="color"><input id="fanB" type="color"><input id="fanText" maxlength="20" placeholder="Текст баннера">'+button('fans','Сохранить'));
      if(s.life>=9)html+=card('Тренировка с чемпионом',button('champ','Бежать '+api.dist()+' м'));
      if(c.cup)html+=card('🏆 Первый мировой',c.cup);
    }
    panel.innerHTML=html;
    if(document.getElementById('fanA')){
      document.getElementById('fanA').value=c.fanA||'#e2553a';document.getElementById('fanB').value=c.fanB||'#46d39a';document.getElementById('fanText').value=c.banner||'';
    }
  }
  function nextCue(b){
    b.textContent='Жди сигнал';cue=0;
    reactionTimer=setTimeout(()=>{cue=performance.now();b.textContent='МАРШ!';api.signal();},900+Math.random()*1600);
  }
  panel.addEventListener('click',e=>{
    const b=e.target.closest('[data-club]');if(!b)return;
    const a=b.dataset.club,s=api.save(),c=C.sync(s);
    if(a==='reaction'){
      if(!reactionTimer && !attempts.length){nextCue(b);return;}
      clearTimeout(reactionTimer);
      const result=document.getElementById('reactionResult');
      if(!cue){result.textContent='Фальстарт. Повтори по сигналу.';nextCue(b);return;}
      attempts.push(Math.round(performance.now()-cue));
      result.textContent=attempts.join(' / ')+' мс';
      if(attempts.length===5){result.textContent+=' · Лучшее '+Math.min(...attempts)+' мс';cancelDrill();b.textContent='Ещё пять стартов';}else nextCue(b);
      return;
    }
    cancelDrill();
    if(['missions','perks','shop'].includes(a))tab=a;
    else if(a.startsWith('buy'))preview=Number(a.slice(3));
    else if(a==='confirm' && preview!==null){api.beforeEquip();C.equip(c,preview);preview=null;}
    else if(a.startsWith('job')&&!c.contract)c.contract={type:Number(a.slice(3)),dist:api.dist(),count:0};
    else if(a==='bib')c.bib=Math.max(1,Math.min(99,Math.round(Number(document.getElementById('clubBib').value)||1)));
    else if(a==='night')c.night=!c.night;
    else if(a==='ghost')c.personal=!c.personal;
    else if(a==='fans'){c.banner=document.getElementById('fanText').value.trim();c.fanA=document.getElementById('fanA').value;c.fanB=document.getElementById('fanB').value;}
    else if(a==='duel'||a==='champ'){api.practice(a);return;}
    api.persist();render();if(a.startsWith('buy'))panel.scrollTop=0;
  });
  setInterval(()=>{
    if(!document.getElementById('s-club').hidden && tab==='missions' && C.dateKey()>C.sync(api.save()).day.date)render();
  },1000);
  return {render,cancelDrill};
}
