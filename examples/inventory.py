from signalworks import robot, network

print("位置", robot.position(), robot.direction())
print("电量", robot.battery(), "%", robot.energy(), "J")
print("信号", robot.signal(), "%", "生命", robot.health())
for slot, item in robot.equipment().items():
    print(slot, item)
bag = robot.inventory()
for item, count in bag.items():
    print(item, count)
print("共计", sum(bag.values()), "件")
