package ua.mod.aegis.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import ua.mod.aegis.AegisMod;
import ua.mod.aegis.Net;
import java.util.HashMap;
import java.util.Map;

@Mod.EventBusSubscriber(modid = AegisMod.ID, value = Dist.CLIENT)
public class ClientEvents {
    private static final int LENGTH = 100, CAMERA_LENGTH = 90;
    private static final ResourceLocation WARD = new ResourceLocation(AegisMod.ID, "textures/effect/ward.png");
    private static final ResourceLocation FIELD = new ResourceLocation(AegisMod.ID, "textures/effect/field.png");

    private static class Cast { int age; final Vec3 pos; Cast(Vec3 p) { pos = p; } }
    private static final Map<Integer, Cast> CASTS = new HashMap<>();

    private static ArmorStand camera;
    private static CameraType oldType;
    private static boolean oldHideGui;
    private static float startYaw;

    public static void start(int id) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !(mc.level.getEntity(id) instanceof Player p)) return;
        CASTS.put(id, new Cast(p.position()));
        if (p == mc.player) {
            stopCamera();
            oldType = mc.options.getCameraType();
            oldHideGui = mc.options.hideGui;
            startYaw = p.getYRot();
            camera = new ArmorStand(mc.level, p.getX(), p.getY(), p.getZ());
            moveCamera(0);
            moveCamera(0);
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.options.hideGui = true;
            mc.setCameraEntity(camera);
        }
    }

    public static float age(LivingEntity e) {
        Cast c = CASTS.get(e.getId());
        return c != null && c.age < 40 ? c.age + Minecraft.getInstance().getFrameTime() : -1;
    }

    /** Обліт: камера робить повне коло навколо гравця. */
    private static void moveCamera(int age) {
        Player p = Minecraft.getInstance().player;
        float k = age / (float) CAMERA_LENGTH;
        float angle = startYaw + 360f * k; // yaw камери, без перескоків
        double rad = angle * Mth.DEG_TO_RAD;
        double dist = 5.5, height = 2.0 + 2.5 * k;
        double x = p.getX() + Math.sin(rad) * dist;
        double z = p.getZ() - Math.cos(rad) * dist;
        double y = p.getY() + height - camera.getEyeHeight();
        float pitch = (float) Math.toDegrees(Math.atan2(height - 1.0, dist));

        camera.xo = camera.xOld = camera.getX();
        camera.yo = camera.yOld = camera.getY();
        camera.zo = camera.zOld = camera.getZ();
        camera.yRotO = camera.getYRot();
        camera.yHeadRotO = camera.yHeadRot;
        camera.xRotO = camera.getXRot();
        camera.setPos(x, y, z);
        camera.setYRot(angle);
        camera.yHeadRot = angle;
        camera.setXRot(pitch);
    }

    private static void stopCamera() {
        if (camera == null) return;
        Minecraft mc = Minecraft.getInstance();
        mc.options.setCameraType(oldType);
        mc.options.hideGui = oldHideGui;
        if (mc.player != null) mc.setCameraEntity(mc.player);
        camera = null;
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            CASTS.clear();
            stopCamera();
            return;
        }
        if (e.phase == TickEvent.Phase.START) {
            // F зі щитом у руці = ульта (замість зміни рук)
            if (mc.screen == null && (mc.player.getMainHandItem().is(AegisMod.SHIELD.get())
                    || mc.player.getOffhandItem().is(AegisMod.SHIELD.get()))) {
                boolean pressed = false;
                while (mc.options.keySwapOffhand.consumeClick()) pressed = true;
                if (pressed) Net.CHANNEL.sendToServer(new Net.Request());
            }
            return;
        }
        if (mc.isPaused()) return;
        CASTS.values().removeIf(c -> ++c.age > LENGTH);
        if (camera != null) {
            Cast c = CASTS.get(mc.player.getId());
            if (c == null || c.age > CAMERA_LENGTH || !mc.player.isAlive()) stopCamera();
            else moveCamera(c.age);
        }
    }

    @SubscribeEvent
    public static void hideHand(RenderHandEvent e) {
        if (camera != null) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        float pt = e.getPartialTick();
        Vec3 cam = e.getCamera().getPosition();
        PoseStack ps = e.getPoseStack();
        MultiBufferSource.BufferSource buf = mc.renderBuffers().bufferSource();

        ps.pushPose();
        ps.translate(-cam.x, -cam.y, -cam.z);

        // Коло перед щитом під час блокування
        for (Player p : mc.level.players()) {
            if (!p.isBlocking() || !p.getUseItem().is(AegisMod.SHIELD.get())) continue;
            if (p == mc.player && camera != null) continue;
            Vec3 look = p.getViewVector(pt);
            Vec3 c = p.getEyePosition(pt).add(look.scale(1.5)).add(0, -0.3, 0);
            ps.pushPose();
            ps.translate(c.x, c.y, c.z);
            ps.mulPose(com.mojang.math.Axis.YP.rotationDegrees(-p.getViewYRot(pt)));
            ps.mulPose(com.mojang.math.Axis.XP.rotationDegrees(p.getViewXRot(pt)));
            ps.mulPose(com.mojang.math.Axis.ZP.rotationDegrees((p.tickCount + pt) * 2));
            quad(ps, buf, WARD, 1.3f, 220);
            ps.popPose();
        }

        // Поле на землі під час ульти
        for (Cast c : CASTS.values()) {
            float t = c.age + pt;
            if (t < 20) continue;
            float size = 8f * Math.min(1f, (t - 20) / 10f);
            int alpha = (int) (255 * Mth.clamp((LENGTH - t) / 20f, 0f, 1f));
            ps.pushPose();
            ps.translate(c.pos.x, c.pos.y + 0.03, c.pos.z);
            ps.mulPose(com.mojang.math.Axis.YP.rotationDegrees(t * 1.5f));
            ps.mulPose(com.mojang.math.Axis.XP.rotationDegrees(90));
            quad(ps, buf, FIELD, size, alpha);
            ps.popPose();
        }

        ps.popPose();
        buf.endBatch(RenderType.entityTranslucentEmissive(WARD));
        buf.endBatch(RenderType.entityTranslucentEmissive(FIELD));
    }

    private static void quad(PoseStack ps, MultiBufferSource buf, ResourceLocation tex, float r, int alpha) {
        VertexConsumer v = buf.getBuffer(RenderType.entityTranslucentEmissive(tex));
        Matrix4f m = ps.last().pose();
        Matrix3f n = ps.last().normal();
        vertex(v, m, n, -r, -r, 0, 0, alpha);
        vertex(v, m, n, -r, r, 0, 1, alpha);
        vertex(v, m, n, r, r, 1, 1, alpha);
        vertex(v, m, n, r, -r, 1, 0, alpha);
    }

    private static void vertex(VertexConsumer v, Matrix4f m, Matrix3f n, float x, float y, float u, float t, int a) {
        v.vertex(m, x, y, 0).color(255, 255, 255, a).uv(u, t).overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(LightTexture.FULL_BRIGHT).normal(n, 0, 1, 0).endVertex();
    }
}
