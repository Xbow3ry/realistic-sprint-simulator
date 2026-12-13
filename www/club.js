'use strict';
const SprintClub = (() => {
  const rewards = [0,2,2,2,2,3,3,3,3,4,6];
  const perks = ['Клуб спринтеров','Стартовые колодки','Призрак рекорда','Фотофиниш','Вечерняя сессия','Тренер по темпу','Финишная дуэль','Своя трибуна','Тренировка с чемпионом','Золотая дорожка'];
  const goods = [
    ['Форма','Бордовая',2,'#a83553',{power:1}],
    ['Форма','Мятная',2,'#6be3bd',{endur:1}],
    ['Форма','Графитовая',2,'#586679',{speed:1}],
    ['Шиповки','Янтарные',3,'#ffac38',{power:2}],
    ['Шиповки','Кобальтовые',3,'#486ee6',{speed:2}],
    ['Жест','Руки вверх',4,null,{coins:3}],
    ['Жест','Поклон трибуне',4,null,{coins:3}],
    ['Дорожка','Терракота',5,'#ffa07c',{coins:5}],
    ['Дорожка','Синий лёд',5,'#81c7ff',{coins:5}]
  ];
  const buffNames = {power:'к силе',speed:'к скорости',endur:'к выносливости',coins:'к монетам за финиш'};
  function buffText(item) {
    const [[stat, value]] = Object.entries(item[4]);
    return '+' + value + (stat === 'coins' ? '% ' : ' ур. ') + buffNames[stat];
  }
  function equippedBuffs(c) {
    const total = {power:0,speed:0,endur:0,coins:0};
    for (const [slot, id] of Object.entries(c.wear)) {
      const item = goods[id];
      if (item?.[0] !== slot || !c.owned.includes(id)) continue;
      for (const [stat, value] of Object.entries(item[4])) total[stat] += value;
    }
    return total;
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
  return {rewards,perks,goods,buffText,equippedBuffs,goals,tasks,jobs,jobGoals,sync,dateKey,daily,settle,equip};
})();
