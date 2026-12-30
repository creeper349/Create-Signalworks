package com.mcdev.signalworks;

import static com.mcdev.signalworks.PlayLab.*;
import net.createmod.ponder.foundation.PonderIndex;
import net.createmod.ponder.foundation.ui.PonderUI;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

@EventBusSubscriber(modid = Signalworks.ID, value = Dist.CLIENT)
public final class PonderQa {
    private static final boolean ACTIVE = Boolean.getBoolean("signalworks.ponderQa");
    private static int stage, now, next, current, totalKeys;

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        if (!ACTIVE || stage < 0 || ++now < next) return;
        var game = Minecraft.getInstance();
        if (now > 3800) throw new IllegalStateException("Ponder QA timeout " + stage + " " + game.screen);
        var guide = SignalPonder.GUIDES.get(current);
        switch (stage) {
            case 0 -> { if (create(game,"Ponder-" + System.currentTimeMillis())) step(1,1); }
            case 1 -> {
                if (!ready(game)) return;
                var all = SignalPonder.GUIDES.stream().flatMap(g -> g.components().stream()).distinct().toList();
                for (var item : all) if (!PonderIndex.getSceneAccess().doScenesExistForId(item)) throw new IllegalStateException("No Ponder for " + item);
                Signalworks.LOGGER.info("SW_PONDER {} items mapped",all.size());
                step(2,20);
            }
            case 2 -> {
                var screen = PonderUI.of(guide.components().getFirst());
                if (!screen.getActiveScene().getId().equals(Signalworks.id(guide.id()))) throw new IllegalStateException("Expected " + guide.id() + " got " + screen.getActiveScene().getId());
                game.setScreen(screen);
                screen.setComfyReadingEnabled(false);
                step(3,10);
            }
            case 3 -> {
                var screen = (PonderUI)game.screen;
                var scene = screen.getActiveScene();
                int keys = scene.getKeyframeCount();
                Signalworks.LOGGER.info("SW_PONDER {} {} time={} keys={} bounds={}",guide.id(),scene.getTitle(),scene.getTotalTime(),keys,scene.getBounds());
                if (keys < 4 || scene.getBounds().getXSpan() < 7 || scene.getTitle().contains("ponder."))
                    throw new IllegalStateException("Missing title, scene or keyframes " + guide.id());
                for(int i=1;i<=keys;i++) if (!I18n.exists("signalworks.ponder." + guide.id() + ".text_" + i))
                    throw new IllegalStateException("Missing caption " + i + " " + guide.id());
                totalKeys+=keys;
                screen.seekToTime(scene.getKeyframeTime(1)+12);
                step(4,12);
            }
            case 4 -> {
                shot(game,String.format("%02d-",current+1) + guide.id());
                var screen = (PonderUI)game.screen;
                var scene = screen.getActiveScene();
                screen.seekToTime(scene.getKeyframeTime(scene.getKeyframeCount()-1)+8);
                step(5,10);
            }
            case 5 -> {
                shot(game,String.format("%02d-",current+1) + guide.id()+"-end");
                var screen = (PonderUI)game.screen;
                screen.seekToTime(screen.getActiveScene().getTotalTime());
                step(6,4);
            }
            case 6 -> {
                game.setScreen(null);
                if (current+1 == SignalPonder.GUIDES.size()) step(7,12);
                else { current++; step(2,3); }
            }
            case 7 -> { stage=-1; Signalworks.LOGGER.info("Ponder QA passed, {} captions",totalKeys); game.stop(); }
        }
    }

    private static void step(int value, int delay) { stage=value; next = now + delay; }
}
