'use strict';
const byId = id => document.getElementById(id);
const groups = [
  ['00','中庭','正门与中庭','8 −57 51',
    '从南侧水庭进入，左右两翼分别通往智能生活和智能制造。穹顶下的双螺旋雕塑由 Create 机械轴承驱动。绕过北侧的拼屏，就能到室外试验场。',
    '先拿第 1 格导览机，右击打开设备页，搜索 C01。中庭的 21 块屏幕可用扳手分开，再点一次拼回。',
    ['hall/01-arrival','正门 · 访客出生点'],['hall/04-lobby','访客服务台与「回路」雕塑'],['hall/05-atrium','中庭吊环与双螺旋'],['hall/06-sky','穹顶采光'],['hall/12-lcd','M01 · 7 × 3 拼接屏'],['visit/05-camera','手机中的中庭'],['hall/03-campus','园区鸟瞰'],['hall/10-night-entry','夜间正门'],['hall/11-night-inside','中庭夜景']],
  ['01','智能生活','会认人的客厅','−19 −56 8',
    'A01 识别访客证，A02 向门锁输出红石信号。客厅的无线传感器 A03 把读数送给 A05 逻辑控制器，再由它调整 A04 会客灯。',
    '拿第 3 格访客证右击 A01。靠近沙发看灯亮起，再到家庭终端看联动规则。',
    ['hall/23-living','会客厅与家庭影院'],['hall/22-house','访客门禁'],['visit/30-door','刷卡后的门锁'],['hall/24-dining','客厅与餐区'],['visit/32-logic','A05 · 生活联动'],['hall/25-home','家庭终端']],
  ['02','数据中心','沿着光路找到文件','−22 −56 −9',
    '走过冷却设备和桥架，D01 机柜里存有机器人源程序和蓝图。配线架让多路光纤共用一个方块，每个接头独立续接，信号由通电交换机分流。',
    '拿移动存储盘右击 D01，复制 R01 的程序。在配线架旁拿起诊断仪，查看墙内折线路径。',
    ['hall/26-archive','西馆数据中心'],['hall/27-stack','机柜阵列'],['visit/33-files','D01 · 文件列表'],['hall/28-patch','接头、配线灯与跳线终端'],['cable/01-flush','室内暗线 · 日常视角'],['cable/02-diagnostics','同一回路 · 检修视角']],
  ['03','机器人','把程序交给机器人','33 −57 16',
    'R01「鉴石」接通作业灯，用钻石镐采掘三块圆石再铺回原位。R02「飞梭」在来料与出库桶之间往返两趟，共搬运八枚铜锭。',
    '导览机进入「机器人」，选机体，点 Python 3，按 F5。想看现场就到设备页查看 C03。',
    ['hall/32-pair','双工位 · 鉴石与飞梭'],['hall/33-robot','R01 · 采掘与复原'],['visit/20-fleet','机器人列表'],['visit/21-script','编辑和运行程序'],['visit/22-haul','搬运任务'],['visit/07-robots','C03 · 机器人云台'],['industry/02-cargo','装备与货舱']],
  ['04','柔性制造','两条生产线','32 −56 −8',
    'F01 将一批原料分给六台独立接电的电炉，初始最多同时加热三台。F02 连接 Create 溜槽和传送带，熔炼完成后再将成品运送到末端木桶。',
    '在设备页搜索 F01、F02 并启动。先看第一批六枚铁锭，再去传送带尽头收取三枚金锭。',
    ['hall/35-factory','东馆制造区'],['hall/36-kiln','F01 · 六炉阵列'],['visit/25-array-active','远程查看并发和用电'],['hall/37-belt','F02 · 出料线'],['visit/26b-transfer','Create 输送金锭'],['visit/24-belt-control','独立电炉控制']],
  ['05','电力走廊','三相交流实验','34 −55 −32',
    '两节转子、六只定子、三相电刷和四线横担构成一套 CEE 回路。三盏相灯各接相线与中性线，工作电压约 220 V。再向北可见鼓形双回路铁塔。',
    '持第 5 格诊断仪右击分接箱，等 64 刻读数。比较相电压、线电压、相位差和相序。',
    ['hall/43-power','电刷、分接箱和三相负载'],['visit/40-readings','诊断仪实测'],['hall/45-line','四线横担和入户支架'],['hall/42-towers','通信桅杆与输电塔'],['line/02-towers','杆塔样式'],['line/03-terminals','电气与通信端子'],['hall/49-night','北侧夜景']],
  ['06','安防靶场','远程操作雪球炮台','−19 −56 −26',
    'T01 已装摄像模块和一组雪球。云台支持水平一周和上下各 45°。手动操作可以改变发射功率，自动模式按生物列表和可见范围选择目标。',
    '点 T01 打开镜头，分别试 65% 和 80% 功率。C05 能看全景，C06 从标靶旁回望。',
    ['hall/46-range','试验场入口'],['hall/47-shot','T01 · 自动炮台'],['visit/41-target','指定尸壳为演示目标'],['visit/42-turret','同轴镜头'],['visit/43-power','调整功率'],['visit/08-range','C05 · 靶场全景']],
  ['07','湖畔观测','587 格外的湖畔','8 −52 −536',
    '这里装了一台插有无线网卡的云台。玩家停在正门，打开画面后，服务端加载中心 5×5 区块和外围地形。两只熊猫、八条鲑鱼与瀑布同框。',
    '在科技馆任一联网终端搜索 C07，点「查看」。按 F 看全屏或点击「拍照」。关闭后远端区块会释放。',
    ['visit/09-lake','C07 · 导览机中的湖畔'],['visit/10-lake-full','C07 · 全屏实拍'],['visit/photo-lake','云台拍下的原始照片'],['visit/51-map','JourneyMap · 科技馆三座基站']]
];

const comparisons = [
  ['山地','wild/01-player','wild/04-lens','wild/03-wireless','约 459 格外的无线云台。信号 23%，每秒 5 帧，延迟 400 毫秒。4,851 个地形采样点一致。观察右侧与坡顶的轮廓、红白标志和动物。'],
  ['白天','wired/01-day-player','wired/21-day-lens','wired/11-day-monitor','有线机位，终端相距约 208 格。对照广场边缘、线缆、动物与机械构件。矿车的位置和轴承角度随时间变化。'],
  ['夜间','wired/02-night-player','wired/22-night-lens','wired/12-night-monitor','同一处广场入夜后的两次拍摄。比较背光区域、灯光下的地面以及半透明方块。'],
  ['雨天','wired/03-rain-player','wired/23-rain-lens','wired/13-rain-monitor','雨天的天空、雾和地面。原版降雨粒子、营火烟雾、实体和旋转机械均在运动，两次采样会有差异。']
];

const filters = {
  '设备与网络':[
    ['visit/51-map','三座基站','JourneyMap 6.0.9 全屏地图'],
    ['visit/50-ponder','在物品栏按住 W','机器人思索的中文分步演示'],
    ['visit/35-merged','拼屏复原','21 块 LCD 的拆分与拼合'],
    ['line/04-components','杆塔构件','支架、横担和绝缘子'],
    ['cable/02-diagnostics','暗线检修','手持工具时的走线路径'],
    ['visit/40-readings','独立三相回路','电压有效值、相位差与相序']
  ],
  '双人实测':[
    ['duo/01-idle-handset','终端关闭时收到消息','两份游戏客户端通过本机网络连接'],
    ['duo/02-reply','访客回信','通过两个基站和三段光纤送达'],
    ['duo/03-relay','远端红石灯','访客设定输出，主机检查方块状态'],
    ['duo/04-first-person','两人同时观看','镜头内有佩戴装备的玩家和动物'],
    ['duo/05-remaining','第一人关闭后','另一人继续看装备与位置变化'],
    ['wired/14-fullscreen-spare','冗余光路','断开主路径后继续观看']
  ],
  '入门与自动化':[
    ['ponder/01-first_link','第一条光路','在思索里查看端子与接法'],
    ['ponder/16-pylon','架设输电塔','线路放样仪与结构说明'],
    ['ponder/17-alternator','三相机组','在思索中查看装配顺序'],
    ['visit/21-script','Python 3 脚本','编辑、运行与状态输出'],
    ['visit/25-array-active','阵列控制','限功率调度和批量生产'],
    ['visit/32-logic','智能家居','传感器和联网照明联动']
  ],
  '小窗口':[
    ['compact/09-lake','960 × 720','三倍界面缩放下的 C07 云台'],
    ['compact/40b-control','雪球炮台','窄屏中的功率读数和目标选择'],
    ['compact/41-target','目标名单','输入、保存及恢复默认值'],
    ['compact/08c-welcome','欢迎信','服务台发来的导览信息'],
    ['compact/08e-end','长信翻页','417 字私信末页与滚动指示'],
    ['compact/35b-signage','LCD 编辑器','投放文字、图片及开关屏幕']
  ]
};

let route = 0, index = 0;
const src = code => code + '.png';
function buttons(id, names, onClick) {
  byId(id).replaceChildren(...names.map((name, i) => {
    const button = document.createElement('button');
    button.innerHTML = name;
    button.addEventListener('click', () => onClick(i));
    return button;
  }));
}
function mark(id, current) {
  [...byId(id).children].forEach((el, i) => el.setAttribute('aria-pressed',String(i===current)));
}
function displayFrame(i) {
  const count = groups[route].length - 6;
  index = (i + count) % count;
  const [path, title] = groups[route][index+6];
  byId('photo').src = byId('openImage').href = byId('original').href = src(path);
  byId('photo').alt = byId('caption').textContent = title;
  byId('counter').textContent = '0'+(index+1)+' / 0'+count;
  mark('strip',index);
  const strip = byId('strip'), tile = strip.children[index];
  const shift = tile.getBoundingClientRect().left - strip.getBoundingClientRect().left;
  if (shift < 0 || shift+tile.offsetWidth>strip.clientWidth)
    strip.scrollLeft += shift-(strip.clientWidth-tile.offsetWidth)/2;
}
function room(i) {
  route = i;
  const [code,,name,location,intro,hint,...photos] = groups[route];
  byId('code').textContent = code+'  /  '+(i===7?'REMOTE':'GALLERY');
  byId('location').textContent = location;
  byId('room').textContent = name;
  byId('explain').textContent = intro;
  byId('hint').textContent = hint;
  buttons('strip',photos.map(([id,text])=>'<img alt="'+text+'" src="'+src(id)+'">'),displayFrame);
  mark('routes',i);
  displayFrame(0);
}
function scene(i) {
  const [,left,right,ui,about] = comparisons[i];
  byId('playerShot').src = byId('openLeft').href = src(left);
  byId('lensShot').src = byId('openRight').href = src(right);
  byId('openFeed').href = src(ui);
  byId('compareInfo').textContent = about;
  byId('slide').value = 500;
  slide();
  mark('scenes',i);
}
function slide() {
  const value = Number(byId('slide').value)/10;
  byId('compareView').style.setProperty('--position', value+'%');
  byId('slide').setAttribute('aria-valuetext','玩家 '+value+'%，镜头 '+(100-value).toFixed(1)+'%');
}
function filter(i) {
  byId('tiles').innerHTML = Object.values(filters)[i].map(([file,title,desc]) =>
    '<a class="tile" href="'+src(file)+'" target="_blank" rel="noopener"><img src="'+src(file)+'" loading="lazy" alt="'+title+'" width="1920" height="1080"><b>'+title+' ↗</b><p>'+desc+'</p></a>'
  ).join('');
  mark('filter',i);
}
byId('next').onclick = () => displayFrame(index+1);
byId('back').onclick = () => displayFrame(index-1);
byId('slide').oninput = slide;
buttons('routes',groups.map(([id,name])=>'<span>'+id+'</span>'+name),room);
buttons('scenes',comparisons.map(([title])=>title),scene);
buttons('filter',Object.keys(filters),filter);
function highlight() {
  const links = [...document.querySelectorAll('nav a')];
  let selected = links.findLast(link=>document.querySelector(link.hash).getBoundingClientRect().top<=150) || links[0];
  if (window.innerHeight+window.scrollY>=document.documentElement.scrollHeight-4) selected = links.at(-1);
  links.forEach(link=>link.classList.toggle('active',link===selected));
}
document.addEventListener('keydown',e=>{
  if (e.target.tagName==='INPUT' || e.altKey || e.ctrlKey || e.metaKey || byId('tour').getBoundingClientRect().bottom<250) return;
  if (e.key==='ArrowRight' || e.key==='ArrowLeft') {
    e.preventDefault();
    displayFrame(index+(e.key==='ArrowRight'?1:-1));
  }
});
document.addEventListener('scroll',highlight,{passive:true});
room(0);
scene(0);
filter(0);
highlight();
