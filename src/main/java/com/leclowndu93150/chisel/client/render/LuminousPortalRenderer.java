package com.leclowndu93150.chisel.client.render;

import com.leclowndu93150.chisel.Chisel;
import com.leclowndu93150.chisel.ChiselConfig;
import com.leclowndu93150.chisel.block.LuminousPortalBlock;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3f;

import java.util.*;

@Mod.EventBusSubscriber(modid = Chisel.MODID, value = Dist.CLIENT)
public final class LuminousPortalRenderer {
    private static final Map<ChunkPos, List<BlockPos>> chunks = new HashMap<>();
    private static final RenderType glow = RenderType.entityTranslucentEmissive(Chisel.id("textures/portal_white.png"));
    private static final Map<String, RenderType[]> skies = new HashMap<>();
    private static final float[] depths = {12, 3.8f, .8f};
    private static final float[] spans = {28, 17.6f, 11.6f};
    private static int tick;

    private record Tint(int color, int fogTicks, int strandTicks) {}
    private static final Map<String, Tint> colors = Map.of(
            "gold", new Tint(0xfca103, 50, 64), "white", new Tint(0xe8f4ff, 80, 90),
            "red", new Tint(0xff2438, 36, 44), "blue", new Tint(0x27cfff, 64, 76),
            "violet", new Tint(0xa342ff, 56, 70));

    @SubscribeEvent
    public static void unload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ClientLevel) chunks.clear();
    }

    @SubscribeEvent
    public static void update(TickEvent.ClientTickEvent event) {
        var mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || mc.level == null || mc.getCameraEntity() == null || mc.isPaused()) return;
        if (ChiselConfig.PORTAL_QUALITY.get() == 0) {
            chunks.clear();
            return;
        }
        var center = mc.getCameraEntity().chunkPosition();
        chunks.keySet().removeIf(pos -> pos.getChessboardDistance(center) > 6);
        tick++;
        for (int x = center.x - 6; x <= center.x + 6; x++) {
            for (int z = center.z - 6; z <= center.z + 6; z++) {
                int interval = Math.abs(x - center.x) <= 1 && Math.abs(z - center.z) <= 1 ? 4 : 20;
                if (Math.floorMod(tick + x * 7 + z * 11, interval) != 0) continue;
                var chunk = mc.level.getChunkSource().getChunkNow(x, z);
                var key = new ChunkPos(x, z);
                if (chunk == null) {
                    chunks.remove(key);
                    continue;
                }
                List<BlockPos> found = new ArrayList<>();
                chunk.findBlocks(state -> state.getBlock() instanceof LuminousPortalBlock,
                        (pos, state) -> found.add(pos.immutable()));
                if (found.isEmpty()) chunks.remove(key);
                else chunks.put(key, found);
            }
        }
    }

    private record Face(BlockPos pos, Direction dir, String variant, double distance, int reach, boolean inset) {}

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || chunks.isEmpty()) return;
        var mc = Minecraft.getInstance();
        var level = mc.level;
        var camera = event.getCamera().getPosition();
        var stack = event.getPoseStack();
        int quality = ChiselConfig.PORTAL_QUALITY.get();
        if (level == null || quality == 0) return;
        List<Face> emitters = new ArrayList<>();
        Map<String, List<Face>> windows = new HashMap<>();
        for (var entry : chunks.entrySet()) {
            if (!level.hasChunk(entry.getKey().x, entry.getKey().z)) continue;
            for (BlockPos pos : entry.getValue()) {
                double dist = camera.distanceToSqr(Vec3.atCenterOf(pos));
                if (dist >= 96 * 96) continue;
                var state = level.getBlockState(pos);
                if (!(state.getBlock() instanceof LuminousPortalBlock block)) continue;
                Direction dir = state.getValue(LuminousPortalBlock.FACING);
                boolean sky = LuminousPortalBlock.isSky(block.variant);
                if (sky && camera.subtract(Vec3.atCenterOf(pos)).dot(Vec3.atLowerCornerOf(dir.getNormal())) <= .5) continue;
                if (!event.getFrustum().isVisible(new AABB(pos).expandTowards(Vec3.atLowerCornerOf(dir.getNormal()).scale(sky ? .02 : 4)))) continue;
                boolean inset = block.transparent && !sky;
                int reach = inset ? 1 : 0;
                for (int i = 1; i <= (sky ? 1 : 4); i++) {
                    var next = pos.relative(dir, i);
                    if (!level.hasChunkAt(next) || level.getBlockState(next).isSolidRender(level, next)) break;
                    reach++;
                }
                if (reach == 0) continue;
                var face = new Face(pos, dir, block.variant, Math.sqrt(dist), reach, inset);
                if (sky) windows.computeIfAbsent(block.variant, k -> new ArrayList<>()).add(face);
                else emitters.add(face);
            }
        }
        var source = mc.renderBuffers().bufferSource();
        float skyTime = (level.getGameTime() % 7200 + event.getPartialTick()) * (Mth.TWO_PI / 7200);
        for (var group : windows.entrySet()) {
            var layers = skies.computeIfAbsent(group.getKey(), LuminousPortalRenderer::skyLayers);
            for (int layer = 0; layer < layers.length; layer++) {
                var buffer = source.getBuffer(layers[layer]);
                for (var face : group.getValue()) {
                    transform(stack, camera, face);
                    window(buffer, stack.last(), camera, face, layer, skyTime);
                    stack.popPose();
                }
                source.endBatch(layers[layer]);
            }
        }
        if (emitters.isEmpty()) return;
        emitters.sort(Comparator.comparingDouble(Face::distance).reversed());
        var buffer = source.getBuffer(glow);
        for (var face : emitters) {
            transform(stack, camera, face);
            boolean fog = face.variant.startsWith("fog_");
            Tint tint = colors.get(face.variant.substring(face.variant.indexOf('_') + 1));
            int period = fog ? tint.fogTicks : tint.strandTicks;
            float t = (level.getGameTime() % period + event.getPartialTick()) * Mth.TWO_PI / period;
            float fade = Mth.clamp((96f - (float) face.distance) / 16f, 0, 1);
            int detail = face.distance > 40 ? 0 : quality == 1 || face.distance > 16 ? 1 : 2;
            if (fog) mist(buffer, stack.last(), face, tint.color, t, fade, detail);
            else strands(buffer, stack.last(), face, tint.color, t, fade, detail);
            stack.popPose();
        }
        source.endBatch(glow);
        var baseLight = RenderType.eyes(Chisel.id("textures/portal_white.png"));
        for (var face : emitters) {
            if (face.inset || !face.variant.startsWith("strand_")) continue;
            float fade = Mth.clamp((96f - (float) face.distance) / 16f, 0, 1);
            transform(stack, camera, face);
            plane(source.getBuffer(baseLight), stack.last(), 0, brighten(0, .58f * fade), 255);
            stack.popPose();
        }
        source.endBatch(baseLight);
    }

    private static void transform(PoseStack stack, Vec3 camera, Face face) {
        stack.pushPose();
        stack.translate(face.pos.getX() + .5 - camera.x, face.pos.getY() + .5 - camera.y, face.pos.getZ() + .5 - camera.z);
        stack.mulPose(face.dir.getRotation());
        stack.translate(0, face.inset ? -.499 : .501, 0);
    }

    private static RenderType[] skyLayers(String name) {
        RenderType[] layers = new RenderType[3];
        for (int i = 0; i < layers.length; i++) {
            layers[i] = RenderType.entityTranslucent(Chisel.id("textures/block/luminous_portal/" + name + "/layer" + i + ".png"));
        }
        return layers;
    }

    private static void window(VertexConsumer b, PoseStack.Pose m, Vec3 camera, Face face, int i, float time) {
        var inverse = face.dir.getRotation().conjugate();
        Vec3 center = Vec3.atCenterOf(face.pos);
        Vector3f eye = camera.subtract(center).toVector3f().rotate(inverse);
        Direction down = face.dir.getAxis().isVertical() ? (face.dir == Direction.UP ? Direction.SOUTH : Direction.NORTH) : Direction.DOWN;
        Direction right = face.dir.getAxis().isVertical() ? Direction.EAST : face.dir.getCounterClockWise();
        double k = depths[i] / Math.max(.75, eye.y - .5);
        double u = .5 + (center.dot(Vec3.atLowerCornerOf(right.getNormal())) - eye.x * k) / spans[i];
        double v = .5 + (center.dot(Vec3.atLowerCornerOf(down.getNormal())) - eye.z * k) / spans[i];
        float r = (float) ((1 + k) * .5 / spans[i]);
        float x = (float) (u - Math.floor(u)), z = (float) (v - Math.floor(v));
        if (i == 0) {
            x += .021f * Mth.sin(time * 2);
            z += .009f * Mth.sin(time * 3);
        }
        int divisions = i == 0 || face.distance > 32 ? 1 : 3;
        for (int row = 0; row < divisions; row++) {
            float top = (float) row / divisions - .5f;
            float bottom = (float) (row + 1) / divisions - .5f;
            for (int col = 0; col < divisions; col++) {
                float left = (float) col / divisions - .5f;
                float rightEdge = (float) (col + 1) / divisions - .5f;
                starVertex(b, m, left, top, x, z, r, i, time);
                starVertex(b, m, left, bottom, x, z, r, i, time);
                starVertex(b, m, rightEdge, bottom, x, z, r, i, time);
                starVertex(b, m, rightEdge, top, x, z, r, i, time);
            }
        }
    }

    private static void starVertex(VertexConsumer b, PoseStack.Pose m, float x, float z, float u, float v, float r, int layer, float time) {
        u += 2 * r * x;
        v += 2 * r * z;
        int brightness = 255;
        if (layer != 0) {
            float phase = Mth.TWO_PI * (7 * u + 5 * v);
            float counter = Mth.TWO_PI * (4 * u - 9 * v);
            if (layer == 1) {
                brightness = Math.round(207 + 28 * Mth.sin(73 * time + phase) + 20 * Mth.sin(49 * time + counter));
            } else {
                float pulse = .5f + .5f * Mth.sin(38 * time + counter + Mth.sin(19 * time + phase));
                brightness = Math.round(204 + 51 * pulse * pulse * pulse);
            }
        }
        vertex(b, m, x, layer * .001f, z, u, v, brightness * 0x010101, 255);
    }

    private static void vertex(VertexConsumer b, PoseStack.Pose m, float x, float y, float z, float u, float v, int rgb, int alpha) {
        b.vertex(m.pose(), x, y, z).color(rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255, alpha)
                .uv(u,v).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LightTexture.FULL_BRIGHT).normal(m.normal(),0,1,0).endVertex();
    }

    private static void plane(VertexConsumer b, PoseStack.Pose m, float y, int rgb, int alpha) {
        vertex(b,m,-.5f,y,-.5f,0,0,rgb,alpha);
        vertex(b,m,-.5f,y,.5f,0,1,rgb,alpha);
        vertex(b,m,.5f,y,.5f,1,1,rgb,alpha);
        vertex(b,m,.5f,y,-.5f,1,0,rgb,alpha);
    }

    private static int brighten(int rgb, float f) {
        return net.minecraft.util.FastColor.ARGB32.lerp(f, rgb, 0xffffff);
    }

    private static void mist(VertexConsumer b, PoseStack.Pose m, Face face, int rgb, float t, float fade, int detail) {
        float pulse = .5f + .5f * Mth.sin(t);
        int layers = detail == 2 ? 40 : detail == 1 ? 14 : 6;
        float extent = 2.7f + .3f * pulse;
        float density = (.14f + .14f * pulse) * fade;
        if (!face.inset) plane(b, m, 0, brighten(rgb, .27f), (int) (195 * fade));
        else density *= .45f;
        for (int i = 0; i < layers; i++) {
            float f = (i + .5f) / layers;
            if (extent * f >= face.reach - .002f) break;
            float alpha = density * (1 - f) * (1 - f);
            int opacity = Math.round(255 * (1 - (float) Math.pow(1 - alpha, 40f / layers)));
            if (opacity > 0) plane(b, m, extent * f, brighten(rgb, .09f * pulse), opacity);
        }
    }

    private static void thread(VertexConsumer b, PoseStack.Pose m, float x, float z, float w, float length, int rgb, int alpha) {
        for (int axis = 0; axis < 2; axis++) {
            float u = axis == 0 ? w : 0, d = axis == 0 ? 0 : w;
            vertex(b,m,x-u,0,z-d,0,0,rgb,alpha);
            vertex(b,m,x+u,0,z+d,1,0,rgb,alpha);
            vertex(b,m,x+u*.38f,length,z+d*.38f,1,1,rgb,0);
            vertex(b,m,x-u*.38f,length,z-d*.38f,0,1,rgb,0);
        }
    }

    private static void strands(VertexConsumer b, PoseStack.Pose m, Face face, int rgb, float t, float fade, int detail) {
        float breath = Mth.sin(t);
        int base = brighten(rgb, .91f + .025f * breath);

        var random = new Random(face.pos.asLong() ^ 5923L);
        int count = detail == 2 ? 96 : detail == 1 ? 40 : 16;
        for (int i = 0; i < count; i++) {
            int cell = i * 37 % 100;
            float x = (cell % 10 + .14f + .72f * random.nextFloat()) * .094f - .47f;
            float z = (cell / 10 + .14f + .72f * random.nextFloat()) * .094f - .47f;
            float pulse = Mth.sin(t + random.nextFloat() * Mth.TWO_PI);
            float length = (.8f + 2.65f * random.nextFloat()) * (1 + .095f * breath + .12f * pulse);
            length = Math.min(length, face.reach - .002f);
            float w = .0035f + .006f * random.nextFloat();
            int alpha = (int) ((180 + 43 * pulse + 30 * breath) * fade);
            int core = brighten(rgb, .24f + .33f * random.nextFloat());
            if (!face.inset && detail == 2) {
                thread(b,m,x,z,.048f,.30f+.06f*pulse,base,(int)((43+6*breath)*fade));
                thread(b,m,x,z,.029f,.15f+.02f*pulse,base,(int)(108*fade));
            }
            if (detail > 0) thread(b,m,x,z,w*3.6f,length*.85f,core,alpha/7);
            thread(b,m,x,z,w,length,core,alpha);
        }
    }
}
