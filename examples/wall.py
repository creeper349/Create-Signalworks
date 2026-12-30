from signalworks import robot

# 在机器人以南两格的空地砌墙，消耗十个圆石。
x, y, z = robot.position()
for h in range(2):
    for i in range(5):
        if not robot.place("cobblestone", x + i - 2, y + h, z + 2):
            print("检查材料或位置", i, h)
            break
    print("余料", robot.count("cobblestone"))
