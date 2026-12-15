// Economy model for progression-plan.md. Change the numbers in NEW, then run from the project root:
//   tools/jdk8u292/bin/jjs docs/backend/economy-model.js
// NEW = the valid numbers (D78-D82, progression.md and economy-and-shop.md). OLD = the numbers before them.
var OLD = {name:'before', expBase:100, expStep:40, price:[100,225,400,600,850,1150,1500,1900,2350,2850],
  gateEvery:5, pointOnGrade:true, gift:0, bluePerGem:1, cap:300, login:93, questBlue:30, questExp:0};
var NEW = {name:'now', expBase:100, expStep:80, price:[100,200,300,400,500,600,700,800,900,1000],
  gateEvery:10, pointOnGrade:false, gift:50, bluePerGem:5, cap:300, login:93, questBlue:30, questExp:100};
var TYPES = [
  {id:'casual',  min:20,  expMin:30, quests:3, gemsMin:1},
  {id:'regular', min:60,  expMin:40, quests:4, gemsMin:1},
  {id:'heavy',   min:180, expMin:50, quests:5, gemsMin:1}];
function expNext(r,l){return r.expBase+r.expStep*(l-1);}
function totalExp(r,l){var t=0;for(var i=1;i<l;i++)t+=expNext(r,i);return t;}
function dayExp(r,p){return p.min*p.expMin+p.quests*r.questExp;}
function dayBlue(r,p){return Math.min(r.cap,p.min*p.gemsMin*r.bluePerGem)+p.quests*r.questBlue+r.login;}
function isGrade(l){return l>1&&(l-1)%5===0;}
function grade(l){return 1+Math.floor((l-1)/5);}
function points(r,l){var n=0;for(var i=2;i<=l;i++)if(r.pointOnGrade||!isGrade(i))n++;return Math.min(n,80);}
function gate(r,l){return Math.min(10,1+Math.floor((l-1)/r.gateEvery));}
function maxFeat(r,l){return Math.min(points(r,l),8*gate(r,l));}
function cost(r,n){var s=0;for(var i=1;i<=n;i++)s+=r.price[Math.ceil(i/8)-1];return s;}
// day by day; share = part of the free gems that goes into features
function run(r,p,share,days){
  var lvl=1,exp=0,feat=0,wF=0,wO=0,earned=0,out=[],lvDay={},fDay=null,full=null;
  for(var d=1;d<=days;d++){
    exp+=dayExp(r,p); var b=dayBlue(r,p);
    while(lvl<100&&exp>=expNext(r,lvl)){exp-=expNext(r,lvl);lvl++;lvDay[lvl]=d;if(isGrade(lvl))b+=r.gift*grade(lvl);}
    earned+=b;wF+=b*share;wO+=b*(1-share);
    while(feat<maxFeat(r,lvl)&&wF>=r.price[Math.ceil((feat+1)/8)-1]){feat++;wF-=r.price[Math.ceil(feat/8)-1];}
    if(feat===80&&!full)full=d;
    out.push({d:d,lvl:lvl,feat:feat,can:maxFeat(r,lvl),wF:wF,wO:wO,earned:earned});
  }
  return {days:out,lvDay:lvDay,full:full};
}

TYPES.forEach(function(p){[OLD,NEW].forEach(function(r){
  var a=run(r,p,0.65,1500);   // 65 % of the free gems go into cannon features
  print(p.id+' ('+p.min+' min/day), '+r.name+': level 100 on day '+a.lvDay[100]+', all features on day '+a.full
    +', '+dayBlue(r,p)+' blue/day + grade gifts');
  print('   '+[1,7,30,90,180].map(function(d){var x=a.days[d-1];return 'day '+d+': level '+x.lvl+', features '+x.feat+' of '+x.can;}).join(' | '));
});});
