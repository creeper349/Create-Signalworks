package com.mcdev.signalworks;

import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import org.joml.Matrix4f;

@EventBusSubscriber(modid = Signalworks.ID, value = Dist.CLIENT)
public final class ClientFiberRenderer {
    private static final Vec3 UP = new Vec3(0, 1, 0);
    private static final double THICKNESS = .022;
    private static final int[] COLORS = {0xFF222B34, 0xFF596375, 0xFF343B46, 0xFF151A21};
    private static final MeshCache world = new MeshCache(), monitor = new MeshCache();
    private static List<FiberLink> links = List.of();
    private static String dimension = "";

    static void accept(SignalPackets.Fibers packet) { links = packet.links(); dimension = packet.dimension(); }

    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        links = List.of();
        dimension = "";
        world.clear();
        monitor.clear();
        SignalClient.clearStations();
    }

    @SubscribeEvent public static void draw(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        boolean remote = NativeMonitorContext.active();
        var active = remote ? NativeMonitorContext.lines.fibers() : links;
        Minecraft game = Minecraft.getInstance();
        if (game.level == null || !remote && !dimension.equals(game.level.dimension().location().toString())) return;
        var cables = (remote ? monitor : world).get(active, game);
        if (cables.isEmpty()) return;
        Vec3 camera = event.getCamera().getPosition();
        var buffers = game.renderBuffers().bufferSource();
        var renderType = RenderType.debugQuads();
        VertexConsumer vertices = buffers.getBuffer(renderType);
        Matrix4f matrix = event.getPoseStack().last().pose();
        for (var cable : cables) {
            if (event.getFrustum().isVisible(cable.bounds)) cable.draw(vertices, matrix, camera);
        }
        buffers.endBatch(renderType);
    }

    private static final class MeshCache {
        private List<FiberLink> source;
        private List<Mesh> cables = List.of();

        List<Mesh> get(List<FiberLink> links, Minecraft game) {
            if (source != links) {
                source = links;
                cables = links.stream().map(line -> Mesh.bake(game, line)).toList();
            }
            return cables;
        }

        void clear() { source = null; cables = List.of(); }
    }

    private static Vec3 endpoint(Minecraft game, FiberLink.Socket socket, Vec3 fallback) {
        var pos = BlockPos.of(socket.position());
        if (!game.level.hasChunkAt(pos)) return fallback;
        var state = game.level.getBlockState(pos);
        return FiberSpoolItem.hasPort(state, socket.port()) ? FiberSpoolItem.point(state, pos, socket.port()) : fallback;
    }

    // Server snapshots change when a block rotates. Keep vertices relative to the socket for far-away chunks.
    private record Mesh(Vec3 origin, AABB bounds, float[] rings) {
        static Mesh bake(Minecraft game, FiberLink link) {
            Vec3 a = endpoint(game, link.a(), link.first());
            Vec3 b = endpoint(game, link.b(), link.second());
            Vec3 delta = b.subtract(a);
            double distance = delta.length();
            int steps = Math.max(4, (int)Math.ceil(distance / 2.5));
            double sag = Math.min(3.1, distance * .061);
            Vec3 forward = delta.normalize();
            Vec3 right = forward.cross(UP).normalize();
            if (right.lengthSqr() < .01) right = new Vec3(1, 0, 0);
            Vec3 up = right.cross(forward);
            Vec3[] offsets = {right.scale(THICKNESS), up.scale(THICKNESS), right.scale(-THICKNESS), up.scale(-THICKNESS)};
            float[] rings = new float[(steps+1) * 12];
            int i = 0;
            for (int step=0; step<=steps; step++) {
                double t = (double)step / steps;
                for (Vec3 v : offsets) {
                    rings[i++] = (float)(delta.x * t + v.x);
                    rings[i++] = (float)(delta.y * t - 4 * sag * t * (1 - t) + v.y);
                    rings[i++] = (float)(delta.z * t + v.z);
                }
            }
            return new Mesh(a, new AABB(a, b).inflate(.15, sag + .15, .15), rings);
        }

        void draw(VertexConsumer out, Matrix4f matrix, Vec3 camera) {
            float x = (float)(origin.x-camera.x), y = (float)(origin.y-camera.y), z = (float)(origin.z-camera.z);
            for (int i=0; i<rings.length-12; i+=12) {
                for (int face=0; face<4; face++) {
                    int first = i + face*3, second = i + (face+1)%4*3;
                    int color = COLORS[face];
                    vertex(out, matrix, first, x,y,z, color);
                    vertex(out, matrix, first+12, x,y,z, color);
                    vertex(out, matrix, second+12, x,y,z, color);
                    vertex(out, matrix, second, x,y,z, color);
                }
            }
        }

        void vertex(VertexConsumer out, Matrix4f matrix, int i, float x, float y, float z, int color) {
            out.addVertex(matrix, x+rings[i], y+rings[i+1], z+rings[i+2]).setColor(color);
        }
    }
}
