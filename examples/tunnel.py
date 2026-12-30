from signalworks import robot, network

# 在两格高的石壁前启动，货舱放入钻石镐或事先装备。
def tunnel(length):
    robot.equip("diamond_pickaxe")
    done = 0
    for i in range(length):
        if robot.battery() < 20:
            break
        if robot.inspect("front_down") in ["minecraft:air", "minecraft:lava", "minecraft:water"]:
            break
        if not robot.dig("front_up") or not robot.dig("front"):
            break
        if not robot.forward():
            break
        done += 1
        print("进尺", done)
    return done

count = tunnel(8)
network.send("掘进 " + str(count) + " 格")
robot.return_home()
