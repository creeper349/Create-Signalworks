package com.mcdev.swprobe;

import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.client.event.ClientChatReceivedEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.slf4j.Logger;

@Mod("swprobe")
public final class Guest {
    static final Logger LOG=LogUtils.getLogger();
    private static final Path coordination=Path.of(System.getProperty("signalworks.barrier","."));
    private final int port = Integer.getInteger("signalworks.labPort",0);
    private int now, next, stage;
    private boolean received, photo;

    public Guest() {
        var path=ModList.get().getModFileById("signalworks").getFile().getFilePath();
        if (!path.toString().endsWith(".jar")) throw new IllegalStateException("Expected a packaged mod, got "+path);
        LOG.info("SW_PAIR JAR={}",path);
        if (System.getProperty("signalworks.gallery")!=null) {
            var tour=new Tour();
            NeoForge.EVENT_BUS.addListener(tour::tick);
            NeoForge.EVENT_BUS.addListener(tour::clock);
            NeoForge.EVENT_BUS.addListener(tour::projectile);
        }
        if (port>0) {
            NeoForge.EVENT_BUS.addListener(this::tick);
            NeoForge.EVENT_BUS.addListener(this::read);
        }
    }

    private void read(ClientChatReceivedEvent event) {
        var msg=event.getMessage().getString();
        if (msg.contains("0719") && msg.contains("Hangar")) {
            LOG.info("SW_PAIR on-air delivery to closed handset: {}",msg);
            received=true;
        }
        if (msg.contains("signalworks-camera-")) photo=true;
    }

    static void click(Screen screen, String label) {
        for (var widget:screen.children()) if (widget instanceof Button key && key.visible && key.active && key.getMessage().getString().equals(label)) {
            key.onPress();
            return;
        }
        throw new IllegalStateException("Missing button "+label+" in "+screen.children().stream().filter(w->w instanceof Button)
                .map(w->((Button)w).getMessage().getString()).toList());
    }

    static void shot(Minecraft game, String name) {
        Screenshot.grab(game.gameDirectory, name+".png", game.getMainRenderTarget(), message -> LOG.info(message.getString()));
    }

    private static void publish(String key) {
        try {
            Files.writeString(coordination.resolve(key),"ok");
        } catch (IOException e) { throw new IllegalStateException(e); }
    }

    private void step(int pause) {stage++;next=now+pause;}

    private void tick(ClientTickEvent.Post event) {
        if (stage<0 || ++now<next) return;
        var game=Minecraft.getInstance();
        if (now>2600) throw new IllegalStateException("Remote timeout "+stage);
        if (now%100==0) LOG.info("SW_PAIR guest stage={} screen={}",stage,game.screen);
        switch (stage) {
            case 0 -> {
                if (!game.isGameLoadFinished() || game.getOverlay()!=null || !Files.exists(coordination.resolve("ready"))) return;
                game.options.pauseOnLostFocus=false;
                game.options.renderDistance().set(5);
                game.options.guiScale().set(3);
                game.getTutorial().setStep(net.minecraft.client.tutorial.TutorialSteps.NONE);
                var address="127.0.0.1:"+port;
                ConnectScreen.startConnecting(game.screen,game,ServerAddress.parseString(address),
                        new ServerData("Signalworks",address,ServerData.Type.LAN),false,null);
                step(10);
            }
            case 1 -> {
                if (game.player==null || game.screen!=null || !received) return;
                if (game.getSingleplayerServer()!=null || game.player.getX()<550)
                    throw new IllegalStateException("Player did not reach the guest site");
                shot(game,"01-idle-handset");
                game.gameMode.useItem(game.player,InteractionHand.MAIN_HAND);
                step(18);
            }
            case 2 -> {
                if (game.screen==null) return;
                var edit=game.screen.children().stream().filter(w -> w instanceof EditBox)
                    .map(EditBox.class::cast).findFirst().orElseThrow();
                edit.setValue("南站签收 · 双端监看");
                click(game.screen,"发送");
                step(15);
            }
            case 3 -> {
                shot(game,"02-reply");
                click(game.screen,"设备");
                click(game.screen,"测试灯");
                click(game.screen,"15");
                step(22);
            }
            case 4 -> {
                shot(game,"03-relay");
                click(game.screen,"协作机位");
                click(game.screen,"查看摄像头");
                step(122);
            }
            case 5 -> {
                shot(game,"04-first-person");
                click(game.screen,"拍照");
                step(10);
            }
            case 6 -> {
                if (!photo && !hasPhoto(game)) return;
                publish("seen");
                step(6);
            }
            case 7 -> {
                if (!Files.exists(coordination.resolve("changed"))) return;
                game.screen.keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_F,0,0);
                step(45);
            }
            case 8 -> {
                shot(game,"05-remaining");
                game.screen.onClose();
                step(12);
            }
            case 9 -> {
                LOG.info("SW_PAIR verified TCP remote phone, controls, two viewers, photo and final frame");
                stage=-1;
                game.stop();
            }
        }
    }

    private static boolean hasPhoto(Minecraft game) {
        var files=game.gameDirectory.toPath().resolve("screenshots").toFile().list((dir,name)->name.startsWith("signalworks-camera-"));
        return files!=null && files.length>0;
    }
}
