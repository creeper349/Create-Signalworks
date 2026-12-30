package com.mcdev.signalworks;

import com.mcdev.signalworks.mixin.MonitorMinecraftAccess;
import com.mcdev.signalworks.mixin.MonitorCameraAccess;
import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.BitSet;
import java.util.HashMap;
import java.util.List;
import java.util.Iterator;
import java.util.Map;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.LevelEvent;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;

final class CameraRenderer implements AutoCloseable {
    private static final int MIN_WIDTH = 640;
    private static final int MAX_WIDTH = 1920;
    private final Minecraft minecraft = Minecraft.getInstance();
    private final ChunkPos center;
    private final List<ChunkPos> initialArea;
    private final java.util.ArrayDeque<Pending> pending = new java.util.ArrayDeque<>();
    private final Map<Long, Long> chunkVersions = new HashMap<>();
    private long due;
    private MonitorPackets.Scene initial;
    private MonitorWiring.Snapshot lines = MonitorWiring.Snapshot.EMPTY;
    private final Eye camera = new Eye();
    private ClientLevel level;
    private LevelRenderer renderer;
    private SodiumCameraChunks sodium;
    private TextureTarget image;
    private LightTexture lights;
    private LensParticles particles;
    private Entity focus;
    private MonitorPackets.Scene scene;
    private boolean rendered;
    private long lastRender;
    private int warmupFrames, warmupChecks, receivedRadius;
    private float clearDistance = 16;
    private boolean failed;

    CameraRenderer(long position) {
        center = new ChunkPos(BlockPos.of(position));
        initialArea = ChunkPos.rangeClosed(center, 1).toList();
    }

    void accept(MonitorWiring packet) { queue(packet.delay(), () -> lines = packet.data()); }

    MonitorWiring.Snapshot wiring() { return lines; }

    void accept(MonitorPackets.Chunk packet) { queue(packet.delay(), () -> applyChunk(packet)); }

    void accept(MonitorPackets.Patch packet) { queue(packet.delay(), () -> applyPatch(packet)); }

    void accept(MonitorPackets.Scene packet) {
        if (initial == null) initial = packet;
        queue(packet.delay(), () -> applyScene(packet));
    }

    private void queue(int delay, Runnable change) {
        // Preserve the server's reliable packet order even if the radio improves mid-stream.
        due = Math.max(due, deadline(delay));
        pending.addLast(new Pending(due, change));
    }

    void tick() {
        if (failed || scene == null) return;
        var local = minecraft.gameRenderer.getMainCamera();
        var access = (MonitorCameraAccess)minecraft.gameRenderer;
        NativeMonitorContext.enter(scene.eye(), scene.radius());
        exchangeParticles();
        try {
            access.signalworks$camera(camera);
            level.tickEntities();
            renderer.tick();
            lights.tick();
            if (rendered) {
                var point = BlockPos.containing(scene.eye());
                level.animateTick(point.getX(), point.getY(), point.getZ());
                if (level.isRaining()) renderer.tickRain(camera);
                minecraft.particleEngine.tick();
            }
        } catch (RuntimeException error) {
            failed = true;
            Signalworks.LOGGER.error("Remote scene stopped during client tick", error);
        } finally {
            exchangeParticles();
            access.signalworks$camera(local);
            NativeMonitorContext.exit();
        }
    }

    private void exchangeParticles() {
        ((LensParticles.Engine)minecraft.particleEngine).signalworks$exchange(particles);
    }

    int particleCount() { return particles.count(); }

    int loadedChunks() { return chunkVersions.size(); }
    int totalChunks() { return initial == null ? 0 : (initial.radius()*2+1)*(initial.radius()*2+1); }
    float clearDistance() { return clearDistance; }
    ClientLevel remoteLevel() { return level; }

    MonitorPackets.Scene scene() { return scene; }
    boolean rendered() { return rendered; }

    void photograph(java.util.function.Consumer<net.minecraft.network.chat.Component> result) {
        if (!rendered || failed || image == null) return;
        String name = "signalworks-camera-" + center.x + "-" + center.z + "-" + java.util.UUID.randomUUID().toString().substring(0, 8) + ".png";
        net.minecraft.client.Screenshot.grab(minecraft.gameDirectory, name, image, result);
    }

    void saveFrame(String name) {
        net.minecraft.client.Screenshot.grab(minecraft.gameDirectory, name, image, message -> Signalworks.LOGGER.info(message.getString()));
    }

    private static long deadline(int ticks) { return System.nanoTime() + ticks * 50_000_000L; }

    boolean draw(GuiGraphics gui, int x, int y, int width, int height) {
        if (failed) return false;
        long now = System.nanoTime();
        if (initial != null) {
            gui.flush();
            try {
                if (level == null) initialize(initial);
                while (!pending.isEmpty() && pending.peekFirst().due <= now) pending.removeFirst().change.run();
                if (scene != null && (!rendered || now - lastRender >= 1_000_000_000L / NativeCameraFeed.fps(scene.signal()))) {
                    if (receivedRadius < scene.radius()) updateRings();
                    if (receivedRadius < 1) return false;
                    float target = receivedRadius == scene.radius() ? 16 * scene.radius() : Math.max(16, 16 * (receivedRadius - 1));
                    clearDistance = Math.min(target, clearDistance + Math.min(12, (now - lastRender) * 8e-8f));
                    ensureTarget(width);
                    renderFrame();
                    lastRender = now;
                    if (!rendered && initialTerrainReceived()) rendered = ++warmupFrames >= 3;
                }
            } catch (RuntimeException error) {
                failed = true;
                Signalworks.LOGGER.error("Signalworks could not render a remote native view", error);
            }
        }
        if (!rendered || failed) return false;
        gui.flush();
        RenderSystem.disableBlend();
        RenderSystem.setShaderColor(1, 1, 1, 1);
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        RenderSystem.setShaderTexture(0, image.getColorTextureId());
        Matrix4f pose = gui.pose().last().pose();
        var quads = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        quads.addVertex(pose, x, y + height, 0).setUv(0, 0);
        quads.addVertex(pose, x + width, y + height, 0).setUv(1, 0);
        quads.addVertex(pose, x + width, y, 0).setUv(1, 1);
        quads.addVertex(pose, x, y, 0).setUv(0, 1);
        BufferUploader.drawWithShader(quads.buildOrThrow());
        RenderSystem.enableBlend();
        return true;
    }

    private void initialize(MonitorPackets.Scene first) {
        ClientLevel base = minecraft.level;
        if (base == null || minecraft.getConnection() == null) throw new IllegalStateException("No active client level");
        renderer = new LevelRenderer(minecraft, minecraft.getEntityRenderDispatcher(), minecraft.getBlockEntityRenderDispatcher(), minecraft.renderBuffers());
        int radius = first.radius();
        level = new CameraLevel(minecraft, base, renderer, center, first);
        sodium = SodiumCameraChunks.open(level, center, radius);
        focus = EntityType.MARKER.create(level);
        particles = new LensParticles(level);
        lights = new LightTexture(minecraft.gameRenderer, minecraft);
        NativeMonitorContext.enter(first.eye(), first.radius());
        try {
            renderer.setLevel(level);
        } finally {
            NativeMonitorContext.exit();
            minecraft.getEntityRenderDispatcher().setLevel(base);
            minecraft.getMainRenderTarget().bindWrite(true);
        }
    }

    private void ensureTarget(int guiWidth) {
        int wanted = (int) Math.ceil(guiWidth * minecraft.getWindow().getGuiScale() / 16) * 16;
        int display = minecraft.getWindow().getWidth() / 16 * 16;
        int width = Math.clamp(Math.max(wanted, display), MIN_WIDTH, MAX_WIDTH);
        int height = width * 9 / 16;
        if (image == null) image = new TextureTarget(width, height, true, Minecraft.ON_OSX);
        else if (image.width != width) image.resize(width, height, Minecraft.ON_OSX);
        else return;
        image.setFilterMode(GL11.GL_LINEAR);
        renderer.resize(width, height);
    }

    private void updateRings() {
        while (receivedRadius < scene.radius()) {
            int r = receivedRadius + 1, side = 2*r+1;
            if (loadedChunks() < side*side) return;
            for (int x = -r; x<=r; x++) for (int z = -r; z<=r; z++) {
                if (Math.max(Math.abs(x),Math.abs(z)) < r && r > 1) continue;
                if (!chunkVersions.containsKey(ChunkPos.asLong(center.x+x, center.z+z))) return;
            }
            receivedRadius = r;
        }
    }

    private boolean initialTerrainReceived() {
        if (receivedRadius < 2) return false;
        for (ChunkPos nearby : initialArea) {
            if (!chunkVersions.containsKey(nearby.toLong())) return false;
            var chunk = level.getChunkSource().getChunkNow(nearby.x, nearby.z);
            if (chunk == null) return false;
            for (int index = 0; index < chunk.getSections().length; index++) {
                var section = chunk.getSections()[index];
                // Empty sections have no mesh. Visible terrain must have finished its first upload.
                if (section.hasOnlyAir()) continue;
                var pos = nearby.getBlockAt(8, level.getSectionYFromSectionIndex(index) * 16 + 8, 8);
                if (renderer.getFrustum().isVisible(net.minecraft.world.phys.AABB.ofSize(pos.getCenter(), 16, 16, 16))
                        && !renderer.isSectionCompiled(pos) && warmupChecks < 90) {
                    warmupChecks++;
                    return false;
                }
            }
        }
        return true;
    }

    int renderedSections() { return renderer == null ? 0 : renderer.countRenderedSections(); }

    private void applyChunk(MonitorPackets.Chunk update) {
        var packet = update.data();
        long key = ChunkPos.asLong(packet.getX(), packet.getZ());
        if (update.version() <= chunkVersions.getOrDefault(key, Long.MIN_VALUE)) return;
        int x = packet.getX();
        int z = packet.getZ();
        var data = packet.getChunkData();
        var chunk = level.getChunkSource().replaceWithPacketData(x, z, data.getReadBuffer(), data.getHeightmaps(), data.getBlockEntitiesTagsConsumer(x, z));
        if (chunk == null) return;
        chunkVersions.put(key, update.version());
        var engine = level.getChunkSource().getLightEngine();
        var light = packet.getLightData();
        applyLights(engine, LightLayer.SKY, x, z, light.getSkyYMask(), light.getEmptySkyYMask(), light.getSkyUpdates().iterator());
        applyLights(engine, LightLayer.BLOCK, x, z, light.getBlockYMask(), light.getEmptyBlockYMask(), light.getBlockUpdates().iterator());
        engine.setLightEnabled(chunk.getPos(), true);
        for (int i = 0; i < chunk.getSections().length; i++) {
            int section = level.getSectionYFromSectionIndex(i);
            engine.updateSectionStatus(SectionPos.of(chunk.getPos(), section), chunk.getSections()[i].hasOnlyAir());
            level.setSectionDirtyWithNeighbors(x, section, z);
        }
        if (sodium != null) sodium.lit(x, z);
    }

    private void applyPatch(MonitorPackets.Patch patch) {
        if (patch.version() <= chunkVersions.getOrDefault(patch.key(), -1L)) return;
        for (var change : patch.changes()) {
            level.setServerVerifiedBlockState(change.pos(), change.state(), 19);
            if (change.data() != null) {
                level.getBlockEntity(change.pos(), change.data().getType()).ifPresent(be ->
                        be.onDataPacket(minecraft.getConnection().getConnection(), change.data(), level.registryAccess()));
            }
        }
        if (patch.light() != null) {
            int x = patch.light().getX(), z = patch.light().getZ();
            var engine = level.getChunkSource().getLightEngine();
            var data = patch.light().getLightData();
            applyLights(engine, LightLayer.SKY, x, z, data.getSkyYMask(), data.getEmptySkyYMask(), data.getSkyUpdates().iterator());
            applyLights(engine, LightLayer.BLOCK, x, z, data.getBlockYMask(), data.getEmptyBlockYMask(), data.getBlockUpdates().iterator());
            BitSet sections = new BitSet();
            sections.or(data.getSkyYMask());
            sections.or(data.getEmptySkyYMask());
            sections.or(data.getBlockYMask());
            sections.or(data.getEmptyBlockYMask());
            sections.stream().forEach(i -> level.setSectionDirtyWithNeighbors(x, i + engine.getMinLightSection(), z));
        }
        chunkVersions.put(patch.key(), patch.version());
    }

    private static void applyLights(LevelLightEngine engine, LightLayer type, int x, int z, BitSet nonempty, BitSet empty, Iterator<byte[]> arrays) {
        for (int i = 0; i < engine.getLightSectionCount(); i++) {
            if (!nonempty.get(i) && !empty.get(i)) continue;
            DataLayer data = nonempty.get(i) ? new DataLayer(arrays.next().clone()) : new DataLayer();
            engine.queueSectionData(type, SectionPos.of(x, engine.getMinLightSection() + i, z), data);
        }
    }

    private void applyScene(MonitorPackets.Scene update) {
        scene = update;
        level.setGameTime(update.time());
        level.setDayTime(update.daytime());
        level.setRainLevel(update.rain());
        level.setThunderLevel(update.thunder());
        level.updateSkyBrightness();
        for (int id : update.removed()) level.removeEntity(id, Entity.RemovalReason.DISCARDED);
        for (var actor : update.actors()) {
            var packet = actor.spawn();
            Entity entity = level.getEntity(actor.id());
            boolean fresh = entity == null || packet != null && !entity.getUUID().equals(packet.getUUID());
            if (fresh) {
                if (packet == null) continue;
                if (entity != null) level.removeEntity(actor.id(), Entity.RemovalReason.DISCARDED);
                if (packet.getType() == EntityType.PLAYER) {
                    var info = minecraft.getConnection().getPlayerInfo(packet.getUUID());
                    entity = new RemotePlayer(level, info == null ? new GameProfile(packet.getUUID(), actor.playerName()) : info.getProfile());
                } else entity = packet.getType().create(level);
                if (entity == null) continue;
                entity.recreateFromPacket(packet);
                level.addEntity(entity);
                if (actor.extra() != null && entity instanceof net.neoforged.neoforge.entity.IEntityWithComplexSpawn custom) {
                    var data = new net.minecraft.network.RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.wrappedBuffer(actor.extra()),
                            level.registryAccess(), net.neoforged.neoforge.network.connection.ConnectionType.NEOFORGE);
                    try {
                        custom.readSpawnData(data);
                    } finally {
                        data.release();
                    }
                }
            }
            var move = actor.motion();
            if (move != null) {
                var pos = move.pos();
                if (fresh || entity.distanceToSqr(pos) > 64) {
                    entity.moveTo(pos.x, pos.y, pos.z, move.yaw(), move.pitch());
                    entity.setYHeadRot(move.head());
                    entity.setOldPosAndRot();
                } else {
                    entity.lerpTo(pos.x, pos.y, pos.z, move.yaw(), move.pitch(), update.interval() + 1);
                    entity.lerpHeadTo(move.head(), update.interval() + 1);
                }
                entity.setOnGround(move.grounded());
                entity.setDeltaMovement(move.velocity());
            }
            if (actor.metadata() != null) entity.getEntityData().assignValues(actor.metadata().packedItems());
            if (entity instanceof net.minecraft.world.entity.LivingEntity living && actor.equipment() != null) {
                actor.equipment().getSlots().forEach(entry -> living.setItemSlot(entry.getFirst(), entry.getSecond()));
            }
        }
        for (var actor : update.actors()) {
            if (actor.motion() == null) continue;
            Entity entity = level.getEntity(actor.id());
            if (entity == null) continue;
            Entity vehicle = level.getEntity(actor.motion().vehicle());
            if (vehicle != entity.getVehicle()) {
                entity.stopRiding();
                if (vehicle != null) entity.startRiding(vehicle, true);
            }
        }
    }

    private void renderFrame() {
        ClientLevel previousLevel = minecraft.level;
        LevelRenderer previousRenderer = minecraft.levelRenderer;
        var previousTarget = minecraft.getMainRenderTarget();
        var access = (MonitorMinecraftAccess) minecraft;
        var rendererAccess = (MonitorCameraAccess) minecraft.gameRenderer;
        GameRenderer game = minecraft.gameRenderer;
        Camera earlierCamera = game.getMainCamera();
        Entity earlierEntity = minecraft.cameraEntity;
        LightTexture earlierLights = game.lightTexture();
        float distance = game.getRenderDistance();
        double previousViewScale = Entity.getViewScale();
        boolean previousCull = minecraft.smartCull;
        float fov = rendererAccess.signalworks$fov(), oldFov = rendererAccess.signalworks$oldFov();
        boolean hand = rendererAccess.signalworks$hand(), outline = rendererAccess.signalworks$outline();
        var matrixStack = RenderSystem.getModelViewStack();
        var profiler = minecraft.getProfiler();
        profiler.push("signalworks_camera");
        RenderSystem.backupProjectionMatrix();
        matrixStack.pushMatrix().identity();
        RenderSystem.applyModelViewMatrix();
        NativeMonitorContext.enter(scene.eye(), scene.radius());
        NativeMonitorContext.lines = lines;
        NativeMonitorContext.clearDistance = clearDistance;
        exchangeParticles();
        try {
            minecraft.level = level;
            minecraft.smartCull = false;
            access.signalworks$renderer(renderer);
            access.signalworks$target(image);
            image.bindWrite(true);
            minecraft.cameraEntity = focus;
            camera.state = scene;
            rendererAccess.signalworks$camera(camera);
            rendererAccess.signalworks$lights(lights);
            rendererAccess.signalworks$fov(1);
            rendererAccess.signalworks$oldFov(1);
            game.setRenderHand(false);
            game.setRenderBlockOutline(false);
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(true);
            game.renderLevel(minecraft.getTimer());
            image.bindWrite(false);
            // The GUI blit discards alpha-zero pixels, including vanilla's fog-colored clear.
            RenderSystem.colorMask(false, false, false, true);
            try {
                RenderSystem.clearColor(0, 0, 0, 1);
                RenderSystem.clear(GL11.GL_COLOR_BUFFER_BIT, Minecraft.ON_OSX);
            } finally {
                RenderSystem.colorMask(true, true, true, true);
            }
        } finally {
            exchangeParticles();
            game.setRenderHand(hand);
            game.setRenderBlockOutline(outline);
            rendererAccess.signalworks$distance(distance);
            rendererAccess.signalworks$fov(fov);
            rendererAccess.signalworks$oldFov(oldFov);
            rendererAccess.signalworks$lights(earlierLights);
            rendererAccess.signalworks$camera(earlierCamera);
            minecraft.cameraEntity = earlierEntity;
            minecraft.level = previousLevel;
            minecraft.smartCull = previousCull;
            Entity.setViewScale(previousViewScale);
            access.signalworks$renderer(previousRenderer);
            access.signalworks$target(previousTarget);
            NativeMonitorContext.exit();
            previousTarget.bindWrite(true);
            matrixStack.popMatrix();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.restoreProjectionMatrix();
            minecraft.getEntityRenderDispatcher().prepare(previousLevel, minecraft.gameRenderer.getMainCamera(), minecraft.crosshairPickEntity);
            minecraft.getBlockEntityRenderDispatcher().prepare(previousLevel, minecraft.gameRenderer.getMainCamera(), minecraft.hitResult);
            RenderSystem.setShaderFogStart(Float.MAX_VALUE);
            RenderSystem.enableDepthTest();
            profiler.pop();
        }
    }

    @Override
    public void close() {
        if (renderer != null) {
            renderer.setLevel(null);
            renderer.close();
            minecraft.getEntityRenderDispatcher().setLevel(minecraft.level);
        }
        if (level != null) NeoForge.EVENT_BUS.post(new LevelEvent.Unload(level));
        if (lights != null) lights.close();
        if (image != null) image.destroyBuffers();
        pending.clear();
    }

    private static final class Eye extends Camera {
        private MonitorPackets.Scene state;

        @Override public void setup(net.minecraft.world.level.BlockGetter level, Entity focus, boolean thirdPerson, boolean mirror, float partial) {
            var point = state.eye();
            focus.moveTo(point.x, point.y, point.z, state.yaw(), state.pitch());
            super.setup(level, focus, false, false, partial);
            setPosition(point);
            setRotation(state.yaw(), state.pitch(), 0);
        }
    }

    private record Pending(long due, Runnable change) { }
}
