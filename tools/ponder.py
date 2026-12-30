"""Generate original miniature scenes for Create Ponder (Minecraft 1.21.1)."""
from pathlib import Path
import gzip
import io
import json
import nbtlib as nb

ASSETS = Path(__file__).resolve().parents[1] / "src/main/resources/assets/signalworks"
IDS = {
    'cell':'electroenergetics:creative_battery', 'brush':'electroenergetics:three_phase_alternator_brushes',
    'shaft':'electroenergetics:alternator_rotor','stator':'electroenergetics:stator','drive':'create:creative_motor'
}
class Board:
    def __init__(self):
        self.parts = {}
        for x in range(7):
            for z in range(7):
                self.put(x,0,z, 'minecraft:smooth_stone' if (x+z)%2 else 'minecraft:polished_diorite')
        for x in (0,6):
            for z in (0,6):
                self.put(x,0,z,'minecraft:oxidized_copper')

    def put(self,x,y,z,block,face=None,**props):
        block = IDS.get(block,block)
        if ':' not in block:
            block = 'signalworks:'+block
        if face: props['facing'] = face
        self.parts[x,y,z] = (block,props)
        return self

    def add(self,*rows):
        for row in rows:
            x,y,z,block,*face = row
            self.put(x,y,z,block,*(face or (None,)))
        return self

    def fill(self,x,y,z,x1,y1,z1,block,face=None):
        for x0 in range(x,x1+1):
            for y0 in range(y,y1+1):
                for z0 in range(z,z1+1):
                    self.put(x0,y0,z0,block,face)
        return self

    def save(self,name):
        palette,entries=[],[]
        def xyz(nums): return nb.List[nb.Int](map(nb.Int,nums))
        for pos,(block,props) in self.parts.items():
            state = nb.Compound(Name=nb.String(block))
            if props: state['Properties']=nb.Compound({k:nb.String(v) for k,v in props.items()})
            if state not in palette: palette.append(state)
            entries.append(nb.Compound(pos=xyz(pos),state=nb.Int(palette.index(state))))
        size = xyz([7,max(p[1] for p in self.parts)+1,7])
        data = nb.File({'size':size,'palette':nb.List[nb.Compound](palette),'blocks':nb.List[nb.Compound](entries),
                        'entities':nb.List[nb.Compound]([]),'DataVersion':nb.Int(3955)})
        buf = io.BytesIO()
        data.write(buf)
        (ASSETS/'ponder').mkdir(exist_ok=True)
        (ASSETS/'ponder'/f'{name}.nbt').write_bytes(gzip.compress(buf.getvalue(),mtime=0))

N='north'
S='south'
E='east'
W='west'
source=(5,1,5,'cell',N)
switch=(3,1,4,'fiber_switch',N)
computer=(1,1,1,'computer',N)
def station(b,x,z,h):
    return b.fill(x,1,z,x,h,z,'lattice_tower').put(x,h+1,z,'base_station',N)

def structures():
    Board().add(source, switch, computer,(5,1,1,'redstone_controller',N),(2,1,2,'fiber_jack',W),
            (5,1,0,'minecraft:redstone_lamp')).save('first_link')
    station(Board().add(switch,(5,1,1,'camera',N),computer),1,5,3).fill(3,1,2,3,2,3,'minecraft:bricks').save('coverage')
    station(Board().add((4,1,1,'charger',N),switch,(2,1,1,'computer',N),(1,1,1,'printer',N)),1,5,2).save('terminals')
    Board().fill(5,1,4,5,3,4,'lattice_tower').add((5,4,4,'steel_truss',N),(4,4,4,'steel_truss',N),
        (4,3,4,'ptz_camera',N),(5,2,3,'camera',N),computer,switch,(2,1,2,'minecraft:hay_block')).save('watch')
    Board().add(source,computer,switch,(5,1,3,'turret',N),(5,1,0,'minecraft:target')).save('sentry')
    Board().fill(1,1,5,5,3,5,'minecraft:polished_andesite').fill(2,2,4,4,3,4,'lcd',N).add(
        computer,(5,1,1,'fiber_switch',N),(3,1,4,'service_box',N)).save('display')
    Board().add((5,1,4,'sensor',N),(3,1,3,'logic_unit',N),(1,1,5,'smart_light',N),
        (3,1,1,'redstone_controller',N),(3,1,0,'minecraft:redstone_lamp'),computer).save('automation')
    Board().fill(2,1,3,4,3,3,'minecraft:stone_bricks').add((4,1,2,'card_reader',N),computer,(4,2,3,'minecraft:redstone_lamp')).put(
        3,1,3,'minecraft:iron_door',N,half='lower').put(3,2,3,'minecraft:iron_door',N,half='upper').save('access')
    Board().add(computer,(3,1,2,'printer',N),(5,1,2,'speaker',N),(3,2,2,'minecraft:hopper','down'),switch).save('printing')
    Board().add(computer,(4,1,4,'data_rack',N),(3,1,4,'server_bay',N),(5,1,4,'cooling_unit',N),
        (1,1,4,'core_switch',N),(4,2,4,'server_bay',N)).save('storage')
    Board().add(computer,source,(2,1,3,'furnace_array',N),(2,2,3,'minecraft:hopper','down')).fill(
        3,1,3,4,2,3,'electric_furnace',N).save('smelting')
    for board in ('robot_work','robot_code'):
        station(Board().add((2,1,4,'robot_dock',N),computer,(5,1,2,'minecraft:iron_ore'),(5,2,2,'minecraft:stone'),
                (5,1,4,'minecraft:chest',W)),1,5,2).save(board)
    Board().fill(1,1,4,5,3,4,'minecraft:white_concrete').add((5,2,3,'service_box',N),(1,2,3,'camera',N),
            (3,1,3,'fiber_switch',N),(3,1,1,'computer',N)).save('cabling')
    Board().add((3,1,3,'pole_foot',N),(3,2,3,'concrete_shaft',N),(3,3,3,'fiber_crossarm',N),(3,4,3,'four_wire_arm',N),
            (3,5,3,'three_phase_arm',N),(4,1,1,'service_bracket',N),(2,1,1,'tension_string',N)).save('distribution')
    b=Board().add((3,1,3,'tower_foot',N)).fill(3,2,3,3,6,3,'lattice_tower')
    for x in (1,2,4,5): b.put(x,5,3,'steel_truss',N)
    for x in (1,5): b.put(x,4,3,'suspension_string',N)
    b.fill(5,1,0,5,3,0,'concrete_shaft',N).put(5,4,0,'pin_insulator',N)
    b.put(3,7,3,'pin_insulator',N).save('pylon')
    b=Board().add((1,2,5,'drive',E),(4,2,5,'brush',E),(4,1,2,'distribution_box',N),
        (1,1,1,'computer',N),(3,1,1,'fiber_switch',N),(5,1,1,'speaker',N))
    for x in (2,3):
        b.put(x,2,5,'shaft',axis='x')
        for y,z,d in ((1,5,'up'),(3,5,'down'),(2,6,'north')):
            b.put(x,y,z,'stator',d,roll='true')
    b.save('alternator')

LESSONS = {
  "first_link": [
    [
      "接通第一条光纤链路",
      "Your first fiber link"
    ],
    [
      "将交换机的两个电源端子接入 CEE，输入电压有效值需在 110–250 V 之间。",
      "Connect both switch terminals to a CEE supply rated at 110–250 V RMS."
    ],
    [
      "用光纤卷轴右击交换机的空闲光口，再右击光纤接头。每个接头最多连接两段光纤。",
      "Use the Fiber Spool on a free switch port, then on a Fiber Jack. Each jack joins two spans."
    ],
    [
      "从同一接头继续接到电脑。一个方块内可安装 8 个独立接头。",
      "Continue from that jack to the workstation. One block holds up to eight separate jacks."
    ],
    [
      "从另一个光口引出分支。光纤交换机有 8 个光口，核心交换机有 24 个。",
      "Use another port to add a branch. A Fiber Switch has 8 ports and a Core Switch has 24."
    ],
    [
      "用网络诊断仪查看供电、光口和网络编号。潜行右击电脑，将它选为测量起点。",
      "The Network Tester shows power, ports and network ID. Sneak-right-click the workstation to start a trace."
    ],
    [
      "右击另一端，查看光纤长度、经过的交换机数量和整条路径的最低速率。",
      "Right-click the other end to check fiber length, switch count and the slowest link."
    ]
  ],
  "coverage": [
    [
      "架设无线基站",
      "Setting up a base station"
    ],
    [
      "把基站架在高处，接通电源，再用光纤把它连接到交换机。",
      "Mount the base station high up. Supply power and run fiber to the switch."
    ],
    [
      "三种基站的最大覆盖半径分别为 512、1024 和 2048 格。地形遮挡会削弱信号。",
      "Ranges are 512, 1024 and 2048 blocks. Intervening terrain weakens reception."
    ],
    [
      "给摄像头装入无线网卡。固定终端仍需接电，联网时优先使用光纤。",
      "Install a Wireless Network Card in the camera. Fixed devices still need power and prefer a wired link."
    ],
    [
      "手机会自动选网。安装 JourneyMap 后，还可在地图上查看附近基站。",
      "Handsets select a network automatically. JourneyMap can display nearby stations."
    ]
  ],
  "terminals": [
    [
      "手机、电脑与设备配对",
      "Pairing handsets and workstations"
    ],
    [
      "手持手机右击充电座，补充电量。每部手机有独立的号码和收件箱。",
      "Use a handset on a powered charging dock. Each handset has its own ID and inbox."
    ],
    [
      "手持手机对空右击，或空手右击已通电的电脑，检查网络连接。",
      "Right-click the air with a handset or open a powered workstation with an empty hand. Check the connection."
    ],
    [
      "在收件箱里选择联系人或群聊，留空则全服广播。可发送文字、语音、图片和定位。",
      "In the inbox, choose a contact or group. Leave the ID blank to broadcast text, voice, images or your location."
    ],
    [
      "在「设备」页找到同一网络内的打印机并配对。用命名牌给设备命名，方便查找。",
      "Open Devices and pair a printer on this network. Name tags make devices easier to identify."
    ]
  ],
  "watch": [
    [
      "查看远端画面",
      "Remote cameras"
    ],
    [
      "在顶面下安装云台摄像头。固定机位适合长期看守一个方向。",
      "Hang a PTZ camera under a support. Use a fixed camera for a single view."
    ],
    [
      "接通电源，再连接光纤或插入无线网卡。打开终端的「设备」页进行配对。",
      "Power the camera, then connect fiber or install a Wireless Network Card. Pair it in Devices."
    ],
    [
      "点击「查看摄像头」，按 F 切换全屏。云台可水平旋转 360°，向上或向下各转 45°。",
      "Select Open Camera. Press F for full screen. Pan 360° and tilt up or down by up to 45°."
    ],
    [
      "光线不足时可开启补光。点击「拍照」保存照片，关闭画面后会释放远端区块。",
      "Use the light after dark. Take Photo saves a picture. Closing the feed releases the remote chunks."
    ]
  ],
  "sentry": [
    [
      "炮台的供弹与控制",
      "Loading and controlling a turret"
    ],
    [
      "炮台需要电源和网络。装入摄像模块后，可以从终端观察瞄准方向。",
      "Connect the turret to power and a network. Install a Turret Camera Module to see where it aims."
    ],
    [
      "手持雪球或箭右击装填，自动化设备也可从外部补充弹药。",
      "Load snowballs or arrows by hand. Automation can replenish ammunition."
    ],
    [
      "手动模式可调水平角、仰角与发射功率。用雪球向标靶试射。",
      "In manual mode, set pan, tilt and launch power. Try a snowball on the target."
    ],
    [
      "自动模式侦测 24 格内目标。留空时选择敌对生物，也可填写生物 ID。",
      "Auto mode searches a 24-block radius. Leave the list blank for hostiles or enter mob IDs."
    ]
  ],
  "display": [
    [
      "拼接与拆分 LCD 显示屏",
      "Joining and separating LCD panels"
    ],
    [
      "把面板安装在完整墙面上。朝向相同、相邻成矩形的面板会自动拼接。",
      "Place panels against full wall faces. A rectangle of adjacent, aligned panels joins automatically."
    ],
    [
      "每块面板都要供电。控制端接光纤，或安装无线网卡。",
      "Power every panel. Connect the control point to fiber or install a Wireless Network Card."
    ],
    [
      "用机械动力的扳手右击大屏，将它拆成独立的显示屏。",
      "Right-click the display with a Create wrench to separate the panels."
    ],
    [
      "再用扳手右击即可重新拼接。配对后可投放图片、滚动长文或轮播多张图片。",
      "Use the wrench again to rejoin them. Pair the screen to send images, scrolling text and slideshows."
    ]
  ],
  "automation": [
    [
      "从侦测到联动",
      "Sensor-driven automation"
    ],
    [
      "将传感器、逻辑控制器和执行设备接入同一网络，再逐一配对。",
      "Connect and pair the sensor, logic controller and outputs on the same network."
    ],
    [
      "选择检测项目。这里用附近玩家触发，也可用光照、天气或库存。",
      "Choose player presence, light, weather or inventory as the input."
    ],
    [
      "在逻辑控制器中指定输入、比较条件和输出。每台可保存四条规则。",
      "Choose input, comparison and output. A controller holds four rules."
    ],
    [
      "红石控制器向正面输出 0–15 级信号。联网照明灯也能直接作为联动目标。",
      "The Redstone Controller outputs 0–15 from its front. You can also control a Network Lamp directly."
    ]
  ],
  "access": [
    [
      "制作与撤销门禁卡",
      "Issuing and revoking access cards"
    ],
    [
      "给读卡器供电，把正面红石信号引到门锁或指示灯。",
      "Power the reader and route its front redstone output to a lock or indicator."
    ],
    [
      "所有者手持门禁卡，潜行右击读卡器，在卡中登记这扇门。",
      "As the owner, sneak-right-click the reader with an Access Card to register it."
    ],
    [
      "普通右击刷卡。验证通过后发出 3 秒红石脉冲。",
      "Right-click with a registered card to send a three-second redstone pulse."
    ],
    [
      "门禁卡丢失时，在已配对的终端上撤销全部门禁卡，再逐张登记保留的卡。",
      "If a card is lost, revoke all cards at a paired terminal, then register the remaining cards again."
    ]
  ],
  "printing": [
    [
      "打印和远程播音",
      "Printing and audio"
    ],
    [
      "把纸或普通的书装进联网的打印机。也可以从顶部用漏斗供料。",
      "Load the connected printer with paper or ordinary books. A hopper can feed it from above."
    ],
    [
      "在终端选择已配对的打印机。点击「打印纸条」或「打印成书」发送打印任务。",
      "Select the paired printer. Choose Print Note to print on paper or Print Book to fill a book."
    ],
    [
      "空手右击取件。打印机缺纸或输出满时，先检查耗材和产物。",
      "Collect the result with an empty hand. Check supplies and output space if printing stalls."
    ],
    [
      "配对播放器，选择警报或语音播放。在终端上可停止播音。",
      "Pair a speaker, play an alarm or voice message and stop it from the terminal."
    ]
  ],
  "storage": [
    [
      "把资料带到另一台设备",
      "Moving data between devices"
    ],
    [
      "给网络存储机柜接通电源和网络，再用终端配对。每台机柜提供 8 个盘位。",
      "Connect a Network Storage Rack to power and the network, then pair it. Each rack has eight bays."
    ],
    [
      "选择空盘位，可存入文字、图片、录音、机器人程序或建筑蓝图。",
      "Use an empty bay for text, images, audio, robot programs or blueprints."
    ],
    [
      "用移动存储盘右击机柜复制文件，潜行右击导入文件。手持建筑蓝图右击可备份蓝图。",
      "Use a Flash Drive to copy files. Sneak-right-click to upload. Right-click with a blueprint to back it up."
    ],
    [
      "换一台已配对的终端读取资料。共享前先检查设备的访问权限。",
      "Read the file on another paired terminal. Review access before sharing."
    ]
  ],
  "smelting": [
    [
      "智能电熔炉与熔炉阵列",
      "Electric furnaces and arrays"
    ],
    [
      "把每台电炉接到 110–250 V 电源。每台加热时消耗 800 W。",
      "Wire each furnace to 110–250 V. Each active heater draws 800 W."
    ],
    [
      "将控制器和同一所有者的电炉贴面相连。每个阵列最多可接入 64 台电炉。",
      "Place the controller against a connected bank of up to 64 furnaces. All must share the same owner."
    ],
    [
      "从上方或侧面进料，从底部取成品。控制器会自动分料和汇集产物。",
      "Feed the top or sides and extract below. The controller dispatches inputs and gathers output."
    ],
    [
      "配对控制器，设置原料筛选、批量和同时工作的电炉数量。电网容量有限时可分批开炉。",
      "Pair the controller. Set the input filter, batch quota and number of simultaneous heaters."
    ]
  ],
  "robot_work": [
    [
      "部署作业机器人",
      "Deploying a field robot"
    ],
    [
      "给机器人充电座通电，确保作业区有无线信号。机器人电量不足时可返航充电。",
      "Power a Robot Charging Dock and provide wireless coverage. A robot can return to recharge."
    ],
    [
      "在空地放下机器人，空手打开装备和货舱，装入工具与护甲。",
      "Place a robot in open space. Right-click with an empty hand to load tools, armor and cargo."
    ],
    [
      "在「机器人」页选择机器人。设定采掘范围，或用建筑扫描仪选取两个对角顶点制作蓝图。",
      "Select the robot in Robots. Set a mining area or use the Survey Scanner on opposite corners for a blueprint."
    ],
    [
      "采矿消耗工具耐久。建造消耗货舱材料，铁锭可修理受损机器人。",
      "Mining wears tools. Construction uses cargo. Use an iron ingot to repair the robot."
    ]
  ],
  "robot_code": [
    [
      "用 Python 指挥机器人",
      "Programming a robot in Python"
    ],
    [
      "在「机器人」页打开程序编辑器，选择「示例」，按 F5 运行。",
      "Open the robot program editor and choose an example. Press F5 to run."
    ],
    [
      "用 robot.inspect() 查看正前方方块，robot.battery() 读取剩余电量。",
      "Use robot.inspect() to read the front block and robot.battery() to check charge."
    ],
    [
      "用 robot.mine() 开采面前的矿石。根据返回值决定下一步。",
      "Use robot.mine() on the block ahead. Check the return value before continuing."
    ],
    [
      "用 robot.return_home() 安排返航。程序可存入机柜，供其他机器人使用。",
      "Call robot.return_home() to return. Save the program in a Network Storage Rack to reuse it."
    ]
  ],
  "cabling": [
    [
      "墙内走线与检修",
      "Concealed wiring and inspection"
    ],
    [
      "手持暗线穿管卷盘，对空右击切换双芯、单芯或光纤，再右击端口选定起点。",
      "Right-click the air with the Concealed Cable Reel to select twin, single or fiber. Pick a starting port."
    ],
    [
      "右击墙体设置转角，再右击终点。每条线最长 64 格，最多可设 8 个转角。",
      "Right-click walls to mark up to eight bends. Finish at a second port within 64 blocks of cable."
    ],
    [
      "光纤暗线也遵守端口容量。收起穿管卷盘后，墙面保持原貌。",
      "Concealed fiber uses the same port limits. Put the tool away for a clean wall."
    ],
    [
      "用网络诊断仪查看暗线。16 A 支路过载跳闸时，排除故障后用诊断仪潜行右击端点复位。",
      "Inspect with the Network Tester. If a 16 A branch trips, fix the overload and sneak-right-click a terminal."
    ]
  ],
  "distribution": [
    [
      "配电杆与光缆托架",
      "Distribution poles and fiber saddles"
    ],
    [
      "手持线路放样仪，潜行对空右击选型，对空右击备料。请清空预览中标红的位置。",
      "Sneak-right-click the air with the Line Surveyor to select a plan. Right-click to pack. Clear red outlines."
    ],
    [
      "对地面右击架杆。三相针式横担和四线横担分层安装。",
      "Right-click the ground to build. Fit the three-phase and four-wire crossarms at different heights."
    ],
    [
      "用 CEE 线轴点中相同颜色的端子。蓝色代表中性线。",
      "Use a CEE spool between matching terminals. Blue identifies neutral."
    ],
    [
      "下层托架有两个独立光纤通道。用扳手调朝向，线头会跟随托架。",
      "The lower saddle carries two separate fibers. Use a wrench to rotate it along with the attached plugs."
    ]
  ],
  "pylon": [
    [
      "组装鼓形输电塔",
      "Assembling a transmission tower"
    ],
    [
      "从塔基向上叠放格构塔节。角钢、斜撑和桁架可以扩展底座。",
      "Stack lattice sections on a foundation. Use angle columns, braces and trusses for the base."
    ],
    [
      "横梁下方挂悬垂绝缘子串，横向拉线可选耐张绝缘子串。",
      "Hang suspension strings below crossarms. Use strain strings on horizontal anchors."
    ],
    [
      "CEE 线轴对准绝缘子末端金具。塔身与横梁仅提供支撑。",
      "Aim a CEE spool at the hardware at the tip. Frame sections support the line."
    ],
    [
      "线路放样仪可搭建 18 格高的双回路铁塔。瞄准地面即可预览整座塔。",
      "Select the 18-block double-circuit tower in the Line Surveyor. Aim at the ground to preview it."
    ]
  ],
  "alternator": [
    [
      "三相发电与分相供电",
      "Three-phase supplies"
    ],
    [
      "示例使用两段转子、六个定子和 CEE 三相电刷，电机设为 36 RPM。",
      "This example uses two rotors, six stators, CEE three-phase brushes and a motor at 36 RPM."
    ],
    [
      "将 N、L1、L2、L3 分别接入分接箱。诊断仪连续采样 64 刻。",
      "Connect N, L1, L2 and L3 to the distribution box. The Network Tester samples for 64 ticks."
    ],
    [
      "将负载分配到各相。示例每相对 N 约 220 V，接入设备两个电源端。",
      "Spread the loads over the phases. Connect one phase and N for about 220 V here."
    ],
    [
      "本例两相之间约为 381 V，超过设备的 250 V 上限会停机。改接任一相和 N 后复测。",
      "Here two phases supply about 381 V, above the 250 V cutoff. Reconnect to one phase and N, then retest."
    ],
    [
      "用网络诊断仪检查电刷的采样率。转速为 64 RPM 时，每刻至少采样 2 次，也可开启自适应采样。",
      "Use the Network Tester on the brushes. At 64 RPM, use at least two samples per tick or enable adaptive sampling."
    ]
  ]
}

def translations():
    for index,code in enumerate(['zh_cn','en_us']):
        file=ASSETS/'lang'/(code+'.json')
        words=json.loads(file.read_text(encoding='utf-8'))
        words['signalworks.ponder.tag.networks']=['信号工坊','Signalworks'][index]
        words['signalworks.ponder.tag.networks.description']=['从配电到通信，搭建现代化的工厂与住宅。','Power and connect modern homes and factories.'][index]
        for name,rows in LESSONS.items():
            for n,row in enumerate(rows):
                key='header' if n==0 else f'text_{n}'
                words[f'signalworks.ponder.{name}.{key}']=row[index]
        file.write_text(json.dumps(words,indent=2,ensure_ascii=False)+'\n',encoding='utf-8',newline='\n')


if __name__ == '__main__':
    structures()
    translations()
