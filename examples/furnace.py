from signalworks import robot, network

# 将已配对的电炉或阵列控制器放在机器人以东两格。
x, y, z = robot.position()
x += 2
data = network.status(x, y, z)
if data and data["type"] in ["electric_furnace", "furnace_array"]:
    print("电压", round(data["voltage"]), "V")
    network.furnace(x, y, z, True)
    for i in range(30):
        robot.wait(1)
        data = network.status(x, y, z)
        if not data:
            break
        print("进度", data["progress"], "%")
        if data["products"] > 0:
            print("收取", robot.take(x, y, z))
            break
else:
    print("检查炉位、供电、网络和配对")
