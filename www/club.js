'use strict';
const SprintClub = (() => {
  const rewards = [0,2,2,2,2,3,3,3,3,4,6];
  const perks = ['Клуб спринтеров','Стартовые колодки','Призрак рекорда','Фотофиниш','Вечерняя сессия','Тренер по темпу','Финишная дуэль','Своя трибуна','Тренировка с чемпионом','Золотая дорожка'];
  const goods = [
    ['Форма','Бордовая сетчатая',2,'#a83553',{reserve:15}],
    ['Форма','Мятная быстросохнущая',2,'#6be3bd',{recovery:20}],
    ['Форма','Графитовая компрессионная',2,'#586679',{fade:18}],
    ['Шиповки','Янтарные стартовые',3,'#ffac38',{launch:18}],
    ['Шиповки','Кобальтовые спринтерские',3,'#486ee6',{speed:6}],
    ['Жест','Руки вверх',4,null,{winner:20}],
    ['Жест','Поклон трибуне',4,null,{personalBest:25}],
    ['Дорожка','Терракотовый упругий тартан',5,'#ffa07c',{launch:8,speed:3}],
    ['Дорожка','Синий амортизирующий тартан',5,'#81c7ff',{reserve:10,fade:12}]
  ];
  const buffNames = {
    reserve:value => '−' + value + '% расхода сил в забеге',
    recovery:value => '−' + value + '% времени восстановления',
    fade:value => '−' + value + '% потери скорости от усталости',
    launch:value => '−' + value + '% времени разгона',
    speed:value => '+' + value + '% максимальной скорости',
    winner:value => '+' + value + '% монет от спонсора за победу',
    personalBest:value => '+' + value + '% монет от спонсора за личный рекорд ступени'
  };
  function buffText(item) {
    return Object.entries(item[4]).map(([stat, value]) => buffNames[stat](value)).join(' · ');
  }
  function equippedBuffs(c) {
    const total = {reserve:0,recovery:0,fade:0,launch:0,speed:0,winner:0,personalBest:0};
    for (const [slot, id] of Object.entries(c.wear)) {
      const item = goods[id];
      if (item?.[0] !== slot || !c.owned.includes(id)) continue;
      for (const [stat, value] of Object.entries(item[4])) total[stat] += value;
    }
    return total;
  }
  function raceStats(base, buffs) {
    return Object.assign({}, base, {
      tau:base.tau * (1 - buffs.launch / 100),
      vmax:base.vmax * (1 + buffs.speed / 100),
      fade:base.fade * (1 - buffs.fade / 100),
      cap:base.cap * (1 - buffs.fade / 100)
    });
  }
  function sponsorBonus(pay, place, personalBest, buffs) {
    const rate = (place === 1 ? buffs.winner : 0) + (personalBest ? buffs.personalBest : 0);
    return rate ? Math.max(1, Math.round(pay * rate / 100)) : 0;
  }
  const goals = [2,3,10];
  const jobGoals=[2,3,12];
  const jobs=['Финишировать','Чистые старты','Точные шаги во второй половине'];
  const tasks = ['Финишировать','Чистые старты','Точные шаги'];
  function sync(save) {
    const c = save.club ||= {awarded:0,rp:0,owned:[],wear:{},bib:1,traces:{},contract:null,day:null};
    while(c.awarded < save.life) c.rp += rewards[++c.awarded];
    return c;
  }
  function dateKey(date=new Date()) {
    return [date.getFullYear(),String(date.getMonth()+1).padStart(2,'0'),String(date.getDate()).padStart(2,'0')].join('-');
  }
  function daily(c,date,distances) {
    if(!c.day || date>c.day.date) {
      const seed=Number(date.replaceAll('-',''));
      c.day={date,dist:distances[seed%distances.length],progress:[0,0,0],goals:goals.map((g,i)=>g+((seed+i)%3))};
    }
    return c.day;
  }
  function settle(save, attempt, finish, basePay) {
    if(attempt.settled || attempt.practice) return 0;
    attempt.settled=true;
    const c=sync(save), gains=[Number(finish),Number(attempt.cleanStart),attempt.precise];
    let coins=0;
    const day=c.day;
    if(day && day.date===attempt.date && day.dist===attempt.dist) day.progress=day.progress.map((prev,i)=>{
      const next=Math.min(day.goals[i],prev+gains[i]);
      if(prev<day.goals[i] && next===day.goals[i]) coins+=Math.round(basePay/2);
      return next;
    });
    const job=c.contract;
    if(job && job.dist===attempt.dist) {
      job.count+=job.type===2?attempt.lateSteps:gains[job.type];
      if(job.count>=jobGoals[job.type]) {coins+=basePay;c.contract=null;}
    }
    save.coins+=coins;
    return coins;
  }
  function equip(c,id) {
    const item=goods[id];
    if(!item || !c.awarded)return;
    if(!c.owned.includes(id)){
      if(c.rp<item[2])return;
      c.rp-=item[2];c.owned.push(id);
    }
    if(c.wear[item[0]]===id)delete c.wear[item[0]];
    else c.wear[item[0]]=id;
  }
  return {rewards,perks,goods,buffText,equippedBuffs,raceStats,sponsorBonus,goals,tasks,jobs,jobGoals,sync,dateKey,daily,settle,equip};
})();
