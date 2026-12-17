package com.alba.albaphysics;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Random;

import com.mojang.blaze3d.matrix.MatrixStack;
import net.minecraft.client.renderer.IRenderTypeBuffer;
import net.minecraft.client.renderer.ItemRenderer;
import net.minecraft.client.renderer.entity.EntityRendererManager;
import net.minecraft.client.renderer.model.IBakedModel;
import net.minecraft.client.renderer.model.ItemCameraTransforms;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.entity.item.ItemEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.vector.Vector3f;

/**
 * Dibuja los items soltados con orientacion fisica: giran en el aire, aterrizan y se quedan
 * apoyados en el suelo (los items planos tumbados, los bloques de pie), sin flotar ni girar solos.
 */
public class RealisticItemRenderer extends net.minecraft.client.renderer.entity.ItemRenderer {
    private final ItemRenderer itemRenderer;
    private final Map<Integer, State> states = new HashMap<Integer, State>();

    public RealisticItemRenderer(EntityRendererManager manager, ItemRenderer itemRenderer) {
        super(manager, itemRenderer);
        this.itemRenderer = itemRenderer;
    }

    private static final class State {
        boolean init;
        float yaw, pitch, roll, y, pile;
        float lastT;
        long lastSeenMs;
        final float yaw0, pitch0, roll0, rateY, rateP, rateR, tiltA, tiltB, phase;
        final long seed;

        State(long seed) {
            this.seed = seed;
            Random r = new Random(seed);
            yaw0 = r.nextFloat() * 360.0F;
            pitch0 = r.nextFloat() * 360.0F;
            roll0 = r.nextFloat() * 360.0F;
            rateY = (r.nextBoolean() ? 1 : -1) * (4.0F + r.nextFloat() * 5.0F);
            rateP = (r.nextBoolean() ? 1 : -1) * (9.0F + r.nextFloat() * 11.0F);
            rateR = (r.nextBoolean() ? 1 : -1) * (7.0F + r.nextFloat() * 8.0F);
            tiltA = (r.nextFloat() - 0.5F) * 8.0F;
            tiltB = (r.nextFloat() - 0.5F) * 6.0F;
            phase = r.nextFloat() * 6.2831855F;
        }
    }

    private static float wrap(float d) {
        d = d % 360.0F;
        if (d >= 180.0F) d -= 360.0F;
        if (d < -180.0F) d += 360.0F;
        return d;
    }

    private static float approachAngle(float cur, float target, float k) {
        return cur + wrap(target - cur) * k;
    }

    @Override
    public void render(ItemEntity entity, float entityYaw, float pt, MatrixStack ms, IRenderTypeBuffer buf, int light) {
        if (!PhysState.itemsEnabled()) {
            super.render(entity, entityYaw, pt, ms, buf, light);
            return;
        }
        ItemStack stack = entity.getItem();
        if (stack.isEmpty()) {
            return;
        }

        IBakedModel model = this.itemRenderer.getModel(stack, entity.level, null);
        boolean gui3d = model.isGui3d();
        int count = PhysConfig.ITEM_PILES.get() ? this.getRenderAmount(stack) : 1;
        float t = (float) entity.tickCount + pt;

        State st = states.get(entity.getId());
        if (st == null) {
            long seed = entity.getUUID().getLeastSignificantBits() ^ (entity.getUUID().getMostSignificantBits() * 31L);
            st = new State(seed);
            states.put(entity.getId(), st);
        }
        long nowMs = System.currentTimeMillis();
        st.lastSeenMs = nowMs;
        if (states.size() > 600) {
            prune(nowMs);
        }

        boolean inWater = entity.isInWater();
        boolean ground = entity.isOnGround();
        float tumble = (float) (double) PhysConfig.ITEM_TUMBLE.get();

        // orientacion objetivo
        float tYaw, tPitch, tRoll, tY;
        float restPitch = gui3d ? st.tiltA * 0.5F : -90.0F + st.tiltA;
        float restRoll = gui3d ? st.tiltB * 0.5F : st.tiltB;
        float restY = gui3d ? 0.125F : 0.02F;
        if (ground && !inWater) {
            tYaw = st.yaw0;
            tPitch = restPitch;
            tRoll = restRoll;
            tY = restY;
        } else if (inWater) {
            // flota en la superficie, balanceandose suavemente
            tYaw = st.yaw0 + t * 1.2F;
            tPitch = restPitch + 7.0F * (float) Math.sin(t * 0.13F + st.phase);
            tRoll = restRoll + 6.0F * (float) Math.sin(t * 0.17F + st.phase * 2.0F);
            tY = restY + 0.05F + 0.03F * (float) Math.sin(t * 0.11F + st.phase);
        } else {
            tYaw = st.yaw0 + st.rateY * t * tumble;
            tPitch = st.pitch0 + st.rateP * t * tumble;
            tRoll = st.roll0 + st.rateR * t * tumble;
            tY = 0.125F;
        }
        float tPile = (ground || inWater) ? 1.0F : 0.0F;

        if (!st.init) {
            st.init = true;
            st.yaw = tYaw;
            st.pitch = tPitch;
            st.roll = tRoll;
            st.y = tY;
            st.pile = tPile;
            st.lastT = t;
        } else {
            float dt = t - st.lastT;
            if (dt < 0.0F || dt > 6.0F) dt = 1.0F;
            st.lastT = t;
            float k = ground || inWater
                    ? 1.0F - (float) Math.exp(-dt * (inWater ? 0.25F : 0.30F))
                    : 1.0F - (float) Math.exp(-dt * 1.8F);
            st.yaw = approachAngle(st.yaw, tYaw, k);
            st.pitch = approachAngle(st.pitch, tPitch, k);
            st.roll = approachAngle(st.roll, tRoll, k);
            st.y += (tY - st.y) * k;
            st.pile += (tPile - st.pile) * (1.0F - (float) Math.exp(-dt * 0.35F));
        }

        ms.pushPose();
        // compensa la traslacion del "ground" del modelo para girar sobre el centro del item
        float groundComp = gui3d ? 0.1875F : 0.125F;
        for (int k = 0; k < count; k++) {
            ms.pushPose();
            Random r = new Random(st.seed * 31L + k * 7919L);
            float ox = 0.0F, oy = 0.0F, oz = 0.0F, jy = 0.0F;
            if (k > 0) {
                if (gui3d) {
                    float a = k * 2.4F + r.nextFloat();
                    if (k >= 4) {
                        ox = (r.nextFloat() - 0.5F) * 0.06F;
                        oz = (r.nextFloat() - 0.5F) * 0.06F;
                        oy = 0.25F;
                    } else {
                        ox = (float) Math.cos(a) * 0.12F;
                        oz = (float) Math.sin(a) * 0.12F;
                    }
                } else {
                    ox = (r.nextFloat() - 0.5F) * 0.12F;
                    oz = (r.nextFloat() - 0.5F) * 0.12F;
                    oy = k * 0.022F;
                }
                jy = (r.nextFloat() - 0.5F) * 70.0F;
            }
            ms.translate(ox * st.pile, st.y + oy * st.pile, oz * st.pile);
            ms.mulPose(Vector3f.YP.rotationDegrees(st.yaw + jy * st.pile));
            ms.mulPose(Vector3f.XP.rotationDegrees(st.pitch));
            ms.mulPose(Vector3f.ZP.rotationDegrees(st.roll));
            ms.translate(0.0D, -groundComp, 0.0D);
            this.itemRenderer.render(stack, ItemCameraTransforms.TransformType.GROUND, false, ms, buf, light,
                    OverlayTexture.NO_OVERLAY, model);
            ms.popPose();
        }
        ms.popPose();

        if (this.shouldShowName(entity)) {
            this.renderNameTag(entity, entity.getDisplayName(), ms, buf, light);
        }
    }

    private void prune(long nowMs) {
        Iterator<Map.Entry<Integer, State>> it = states.entrySet().iterator();
        while (it.hasNext()) {
            State s = it.next().getValue();
            if (nowMs - s.lastSeenMs > 20000L) {
                it.remove();
            }
        }
        if (states.size() > 900) {
            states.clear();
        }
    }
}
