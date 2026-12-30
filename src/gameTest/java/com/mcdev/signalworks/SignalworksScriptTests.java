package com.mcdev.signalworks;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Signalworks.ID)
@PrefixGameTestTemplate(false)
public final class SignalworksScriptTests {
    private static final class Console implements PythonVm.Host {
        final List<String> output = new ArrayList<>();
        @Override public Object call(String name, List<Object> args) { return 73L; }
        @Override public void log(String message) { output.add(message); }
    }

    private static String example(String name) {
        try (var in = SignalworksScriptTests.class.getResourceAsStream("/examples/" + name + ".py")) {
            return new String(java.util.Objects.requireNonNull(in, name).readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        } catch (java.io.IOException error) { throw new IllegalStateException(error); }
    }

    @GameTest(template = "empty_lab", batch = "tunnel", timeoutTicks = 1150)
    public static void tunnelExample(GameTestHelper test) {
        var world = test.getLevel();
        var start = test.absolutePos(new BlockPos(4, 2, 4));
        // Start three blocks short of a boundary, well clear of GameTest's barrier walls and forced chunks.
        var at = new BlockPos((start.getX() & ~15)+7, start.getY(), (start.getZ() & ~15)+512+13);
        test.assertTrue(!world.hasChunkAt(at), "Remote job site is already loaded");
        var bot = SignalworksRobotTests.robot(world, at);
        bot.cargo.setStackInSlot(0,new ItemStack(Items.DIAMOND_PICKAXE));
        var forward = bot.getDirection();
        var end = at.relative(forward,8);
        for (int i=1; i<=8; i++) {
            var pos = at.relative(forward,i);
            for (int h=-1; h<=1; h++) world.setBlockAndUpdate(pos.above(h),Blocks.STONE.defaultBlockState());
        }
        var result = bot.program.launch(example("tunnel"), UUID.randomUUID(), true);
        test.assertTrue(result.isEmpty(), result);
        test.startSequence().thenWaitUntil(() -> {
            test.assertTrue(bot.program.log().contains("进尺 8") && !bot.job.busy() && bot.distanceToSqr(at.getCenter())<4,
                    "Tunnel example incomplete tick=" + bot.tickCount + " " + bot.status() + " " + bot.blockPosition() + " " + bot.program.log());
        }).thenExecute(()->{
            for (int i=1; i<=8; i++) {
                var cell = at.relative(forward,i);
                test.assertTrue(world.getBlockState(cell).isAir() && world.getBlockState(cell.above()).isAir()
                        && world.getBlockState(cell.below()).is(Blocks.STONE), "Incorrect tunnel profile " + cell);
            }
            Signalworks.LOGGER.info("SW_TUNNEL start={} end={} returned={} ticks={} progress={}", at,end,bot.blockPosition(),
                    bot.tickCount,bot.program.log().replace("\n"," "));
            bot.discard();
        }).thenWaitUntil(()->test.assertTrue(!world.hasChunkAt(at) && !world.hasChunkAt(end),
                "Robot held remote chunks after completing the tunnel")).thenSucceed();
    }

    @GameTest(template = "empty_lab", batch = "tunnel", timeoutTicks = 2450)
    public static void remotePatrol(GameTestHelper test) {
        var world = test.getLevel();
        var start = test.absolutePos(new BlockPos(4, 2, 4));
        var home = new BlockPos((start.getX() & ~15)+7, start.getY(), (start.getZ() & ~15)-512+8);
        var end = home.south(80);
        test.assertTrue(!world.hasChunkAt(home) && !world.hasChunkAt(end), "Patrol lane already loaded");
        var bot = SignalworksRobotTests.robot(world, home);
        for (var point : BlockPos.betweenClosed(home.offset(-1,-1,1),end.offset(1,-1,1)))
            world.setBlock(point,Blocks.STONE.defaultBlockState(),2);
        var source = """
                from signalworks import robot, network
                robot.forward(80)
                print("Arrived", robot.position(), robot.signal(), network.connected())
                robot.wait(3)
                robot.return_home()
                print("Returned", robot.position())
                """;
        test.assertTrue(bot.program.launch(source, UUID.randomUUID(), true).isEmpty(), "Patrol failed to start");
        test.startSequence().thenWaitUntil(()->{
            test.assertTrue(bot.blockPosition().equals(end) && bot.linked() && bot.program.log().contains("Arrived")
                    && !world.hasChunkAt(home), "No remote handoff at " + bot.position() + " " + bot.status()
                    + " ticks=" + bot.tickCount + " " + bot.program.log());
        }).thenExecute(()->{
            Signalworks.LOGGER.info("SW_PATROL ticks={} at={} program={} baseLoaded={} status={} link={}", bot.tickCount,bot.blockPosition(),
                    bot.program.log(),world.hasChunkAt(home),bot.status(),bot.linked());
        }).thenWaitUntil(()->test.assertTrue(bot.program.log().contains("Returned") && !bot.job.busy() &&
                bot.distanceToSqr(home.getCenter())<4, "Return failed at " + bot.position() + " " + bot.status()))
            .thenExecute(()->{
                Signalworks.LOGGER.info("SW_PATROL home={} returned={} ticks={} charge={}",home,bot.blockPosition(),bot.tickCount,bot.energy());
                bot.discard();
            }).thenWaitUntil(()->test.assertTrue(!world.hasChunkAt(home) && !world.hasChunkAt(end),
                    "Patrol kept chunks active after it ended")).thenSucceed();
    }

    @GameTest(template = "empty_lab", batch = "tunnel", timeoutTicks = 2200)
    public static void pauseAndReload(GameTestHelper test) {
        var world = test.getLevel();
        var net = SignalNetwork.level(world);
        var base = test.absolutePos(new BlockPos(4,2,4));
        var site = new BlockPos((base.getX() & ~15)+520,base.getY(),(base.getZ() & ~15)+7);
        var bot = SignalworksRobotTests.robot(world,site);
        var id = bot.getUUID();
        var source = """
                from signalworks import robot
                x = 43
                print("checkpoint", x)
                robot.wait(3)
                print("done", x + 7)
                """;
        test.assertTrue(bot.program.launch(source,UUID.randomUUID(),true).isEmpty(), "Program failed to start");
        test.startSequence()
            .thenWaitUntil(()->test.assertTrue(bot.program.log().equals("checkpoint 43"),"Missing checkpoint"))
            .thenExecute(()->bot.program.pause(true))
            .thenWaitUntil(()->test.assertTrue(!world.hasChunkAt(site) && !net.robots.containsKey(id),"Pause did not release chunks"))
            .thenExecute(()->world.setChunkForced(site.getX()>>4,site.getZ()>>4,true))
            .thenWaitUntil(()->test.assertTrue(net.robots.containsKey(id) && world.isPositionEntityTicking(site),"Robot did not reload"))
            .thenExecute(()->{
                var restored=net.robots.get(id);
                test.assertTrue(restored!=bot && restored.program.paused() && restored.program.log().equals("checkpoint 43"),
                        "Checkpoint changed while paused");
                restored.program.pause(false);
                world.setChunkForced(site.getX()>>4,site.getZ()>>4,false);
            })
            .thenWaitUntil(()->{
                var restored=net.robots.get(id);
                test.assertTrue(restored!=null && restored.program.log().equals("checkpoint 43\ndone 50") && !restored.job.busy(),
                        "Robot did not resume across a real chunk unload");
            })
            .thenExecute(()->{
                Signalworks.LOGGER.info("SW_RESUME pause=unloaded restart={}",net.robots.get(id).program.log().replace("\n"," "));
                net.robots.get(id).discard();
            })
            .thenWaitUntil(()->test.assertTrue(!world.hasChunkAt(site),"Completion did not release chunks")).thenSucceed();
    }

    @GameTest(template = "empty_lab", batch = "examples", timeoutTicks = 600)
    public static void workshopExamples(GameTestHelper test) {
        var world = test.getLevel();
        var at = test.absolutePos(new BlockPos(4, 2, 4));
        var bot = SignalworksRobotTests.robot(world, at);
        var bank = at.offset(-3,0,-3);
        var oven = at.east(2);
        SignalworksUpgradeTests.place(world, oven, DeviceKind.ELECTRIC_FURNACE);
        SignalworksUpgradeTests.connectPower(world,bank,oven);
        SignalworksLab.wire(world,bank.east(2),1,oven,0);
        var unit = (MachineEntity)world.getBlockEntity(oven);
        unit.furnace().configure(0,0,"");
        unit.furnace().stock.setStackInSlot(0,new ItemStack(Items.RAW_IRON));
        var lan = SignalNetwork.level(world);
        var terminal = UUID.randomUUID();
        var store = MailStore.of(world.getServer());
        store.register(terminal,"Examples");
        store.pair(terminal, SignalNetwork.binding(lan,lan.index.at(oven.asLong())),true);
        bot.cargo.setStackInSlot(0,new ItemStack(Items.COBBLESTONE,10));
        var result = bot.program.launch(example("inventory"),terminal,true);
        test.assertTrue(result.isEmpty(),result);
        test.runAfterDelay(122, () -> {
            test.assertTrue(bot.program.log().contains("共计 10 件"),"Inventory example: "+bot.program.log());
            test.assertTrue(bot.program.launch(example("wall"),terminal,true).isEmpty(),"Wall compilation");
        });
        test.runAfterDelay(235, () -> {
            for (int dx=-2; dx<=2; dx++) for (int dy=0; dy<2; dy++) {
                var pos = at.offset(dx,dy,2);
                test.assertTrue(world.getBlockState(pos).is(Blocks.COBBLESTONE),"Wall example "+pos+" "+bot.program.log());
            }
            test.assertTrue(bot.program.launch(example("furnace"),terminal,true).isEmpty(),"Furnace compilation");
        });
        test.runAfterDelay(512, () -> {
            test.assertTrue(bot.actions.slotFor(Items.IRON_INGOT)>=0 && bot.program.log().contains("收取 1"),
                    "Furnace example "+bot.program.log()+" / "+unit.supply());
            bot.discard();
            store.remove(terminal);
            test.succeed();
        });
    }

    @GameTest(template = "empty_lab")
    public static void pythonInterpreter(GameTestHelper test) {
        String script = """
                from signalworks import robot, network
                def scale(count):
                    s = 0
                    for i in range(count):
                        if i == 2:
                            continue
                        elif i == 9:
                            break
                        s += i
                        if i == 4:
                            print("checkpoint", s)
                    return s
                d = {"a": [1, 2, 3], "b": robot.battery()}
                if d["b"] > 10 and 3 in d["a"]:
                    a, b = [scale(20), sum(d["a"])]
                    print(a, b, d["a"][-1])
                else:
                    print("bad branch")
                x = 0
                while x < 3:
                    x += 1
                print(x, -3 // 2, -3 % 2, 2 ** 3)
                """;
        var compiled = PythonCode.compile(script);
        var vm = new PythonVm(compiled);
        var host = new Console();
        for (int i = 0; i < 10 && host.output.isEmpty(); i++) vm.tick(host);
        test.assertTrue(host.output.equals(List.of("checkpoint 8")), "Wrong first checkpoint: " + host.output);
        var restored = new PythonVm(compiled);
        restored.restore(vm.checkpoint());
        for (int i = 0; i < 20 && !restored.finished(); i++) restored.tick(host);
        test.assertTrue(restored.finished() && restored.failure().isEmpty()
                && host.output.equals(List.of("checkpoint 8", "34 6 3", "3 -2 1 8")), "VM checkpoint or flow: " + host.output);
        for (String invalid : List.of("import os", "open('abc')", "robot.__class__()", "while True:\npass", "exec('x')")) {
            boolean rejected = false;
            try { PythonCode.compile(invalid); } catch (IllegalArgumentException ex) { rejected = true; }
            test.assertTrue(rejected, "Unexpected accepted code");
        }
        var inventory = PythonCode.compile("""
                backpack = {"minecraft:iron_ore": 3, "minecraft:stone": 12}
                for item, amount in backpack.items():
                    if item.startswith("minecraft:") and item.endswith("_ore"):
                        print(item, amount)
                for index, pair in enumerate(zip([1, 2], [4, 5]), 1):
                    print(index, sum(pair))
                print(sum(range(2, 20, 2)), min(range(10, -1, -3)), max(range(5)))
                print(backpack.get("coal", 0), sum(backpack.values()), all([1, 2]), any([0, False]))
                """);
        var first = new PythonVm(inventory);
        var stock = new Console();
        first.tick(stock);
        var resume = new PythonVm(inventory);
        resume.restore(first.checkpoint());
        for (int i = 0; i < 15 && !resume.finished(); i++) resume.tick(stock);
        test.assertTrue(resume.failure().isEmpty() && stock.output.equals(List.of("minecraft:iron_ore 3",
                "1 5", "2 7", "90 1 4", "0 15 True False")), "Inventory API: " + resume.failure() + " " + stock.output);
        var loop = new PythonVm(PythonCode.compile("while True:\n    pass"));
        test.assertTrue(loop.tick(host) == PythonVm.TICK_LIMIT && !loop.finished(), "No tick budget");
        for (int i = 0; i < 1100 && !loop.finished(); i++) loop.tick(host);
        test.assertTrue(!loop.failure().isEmpty(), "Infinite loop not stopped");
        var output = new Console();
        var error = new PythonVm(PythonCode.compile("print('L3 · division_by_zero')\nprint(5 / 0)"));
        error.tick(output);
        test.assertTrue(error.failure().isEmpty() && !error.finished(), "print yields until the next tick");
        error.tick(output);
        test.assertTrue(error.failure().equals("L2 · division_by_zero") &&
                output.output.equals(List.of("L3 · division_by_zero")), "Script output must stay separate from diagnostics");
        var huge = new PythonVm(PythonCode.compile("a = 'x' * 2000000000"));
        huge.tick(host);
        test.assertTrue(huge.failure().contains("limit"), "Object limit missing");
        test.succeed();
    }

    @GameTest(template = "empty_lab", timeoutTicks = 240)
    public static void tunnelHeadroom(GameTestHelper test) {
        var world = test.getLevel();
        var at = test.absolutePos(new BlockPos(4, 2, 4));
        var bot = SignalworksRobotTests.robot(world, at);
        bot.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.DIAMOND_PICKAXE));
        var ahead = at.relative(bot.getDirection());
        world.setBlockAndUpdate(ahead, Blocks.STONE.defaultBlockState());
        world.setBlockAndUpdate(ahead.above(), Blocks.STONE.defaultBlockState());
        world.setBlockAndUpdate(at.above(2), Blocks.GLASS.defaultBlockState());
        String code = """
                from signalworks import robot
                if robot.mine("front") and robot.mine("front_up"):
                    print(robot.forward())
                """;
        test.assertTrue(bot.program.launch(code, UUID.randomUUID(), true).isEmpty(), "Could not start tunnelling");
        test.runAfterDelay(180, () -> {
            test.assertTrue(world.getBlockState(ahead).isAir() && world.getBlockState(ahead.above()).isAir()
                    && world.getBlockState(at.above(2)).is(Blocks.GLASS) && bot.blockPosition().equals(ahead)
                    && bot.program.log().equals("True"), "Headroom or move failed: " + bot.blockPosition() + " expected " + ahead + " " + world.getBlockState(ahead) + " " + world.getBlockState(ahead.above()) + " / " + bot.status() + " / " + bot.program.log());
            bot.discard();
            test.succeed();
        });
    }

    @GameTest(template = "empty_lab", timeoutTicks = 275)
    public static void programmedRobot(GameTestHelper test) {
        var world = test.getLevel();
        var at = test.absolutePos(new BlockPos(4, 2, 4));
        var bot = SignalworksRobotTests.robot(world, at);
        bot.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
        bot.cargo.setStackInSlot(4,new ItemStack(Items.DIAMOND_PICKAXE));
        bot.cargo.setStackInSlot(5,new ItemStack(Items.IRON_CHESTPLATE));
        world.setBlockAndUpdate(at.east(2), Blocks.STONE.defaultBlockState());
        String script = """
                from signalworks import robot
                robot.equip("diamond_pickaxe")
                robot.equip("iron_chestplate", "chest")
                x, y, z = robot.position()
                if robot.mine(x+2, y, z):
                    print("mined", robot.count("cobblestone"))
                    robot.wait(1)
                    print("placed", robot.place("cobblestone", x-2, y, z))
                robot.move(0, 0, 2)
                robot.unequip("chest")
                print("online", robot.battery() > 0 and robot.equipment()["mainhand"] == "minecraft:diamond_pickaxe")
                """;
        UUID terminal = UUID.randomUUID();
        test.assertTrue(bot.program.launch(script, terminal, true).isEmpty(), "Could not start script");
        test.runAfterDelay(38, () -> {
            String draft = "print('later')";
            test.assertTrue(bot.program.launch(draft, null, false).isEmpty() && bot.program.running(), "Saving interrupted the active task");
            var snapshot = bot.saveWithoutId(new net.minecraft.nbt.CompoundTag());
            var clone = RobotRegistration.ROBOT.get().create(world);
            clone.load(snapshot);
            test.assertTrue(clone.program.running() && clone.program.source().equals(draft) &&
                    snapshot.getCompound("Python").getString("Executing").equals(script), "Draft overwrote checkpoint code");
        });
        test.runAfterDelay(85, () -> {
            test.assertTrue(bot.program.log().contains("mined 1"), "Script mining failed: " + bot.status() + " / " + bot.program.log());
        });
        test.runAfterDelay(208, () -> {
            test.assertTrue(bot.actions.slotFor(Items.IRON_CHESTPLATE) >= 0 && bot.actions.slotFor(Items.IRON_SWORD) >= 0
                    && bot.getItemBySlot(EquipmentSlot.CHEST).isEmpty(), "Equipment did not return to cargo");
            test.assertTrue(world.getBlockState(at.west(2)).is(Blocks.COBBLESTONE) && bot.actions.slotFor(Items.COBBLESTONE) < 0,
                    "Script placement or stock mismatch: " + bot.program.log());
            test.assertTrue(bot.program.log().equals("mined 1\nplaced True\nonline True") && bot.blockPosition().equals(at.south(2))
                    && !bot.job.busy(), "Script didn't complete: " + bot.program.log() + " / " + bot.blockPosition() + " / " + bot.status());
            bot.discard();
            test.succeed();
        });
    }
}
