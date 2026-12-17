package com.alba.albaphysics;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.mojang.blaze3d.matrix.MatrixStack;
import com.mojang.blaze3d.vertex.IVertexBuilder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.player.AbstractClientPlayerEntity;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingRenderer;
import net.minecraft.client.renderer.entity.PlayerRenderer;
import net.minecraft.client.renderer.entity.layers.CapeLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerModelPart;
import net.minecraft.inventory.EquipmentSlotType;
import net.minecraft.item.Items;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.vector.Matrix3f;
import net.minecraft.util.math.vector.Matrix4f;
import net.minecraft.util.math.vector.Vector3d;
import net.minecraft.util.math.vector.Vector3f;
import net.minecraft.util.math.vector.Vector4f;
import net.minecraft.util.text.StringTextComponent;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import org.lwjgl.glfw.GLFW;

public final class PhysHandler {
    private static final KeyBinding KEY_ITEMS =
            new KeyBinding("key.albaphysics.items", GLFW.GLFW_KEY_J, "key.categories.albaphysics");
    private static final KeyBinding KEY_CAPES =
            new KeyBinding("key.albaphysics.capes", GLFW.GLFW_KEY_K, "key.categories.albaphysics");
    private static boolean itemsWasDown;
    private static boolean capesWasDown;

    private static final Map<UUID, ClothSim> SIMS = new HashMap<UUID, ClothSim>();
    private static ClientWorld lastWorld;

    // capas de vanilla que se quitaron (para poder restaurarlas)
    private static final Map<PlayerRenderer, List<Object>> REMOVED = new HashMap<PlayerRenderer, List<Object>>();
    private static boolean vanillaCapesRemoved;

    static void registerKeys() {
        ClientRegistry.registerKeyBinding(KEY_ITEMS);
        ClientRegistry.registerKeyBinding(KEY_CAPES);
    }

    // ------------------------------------------------------------------ capas de vanilla

    @SuppressWarnings("unchecked")
    private static void syncVanillaCapes(Minecraft mc, boolean clothOn) {
        try {
            if (clothOn && !vanillaCapesRemoved) {
                for (PlayerRenderer pr : mc.getEntityRenderDispatcher().getSkinMap().values()) {
                    List<Object> removed = new ArrayList<Object>();
                    for (Field f : LivingRenderer.class.getDeclaredFields()) {
                        if (Modifier.isStatic(f.getModifiers()) || !List.class.isAssignableFrom(f.getType())) continue;
                        f.setAccessible(true);
                        List<Object> list = (List<Object>) f.get(pr);
                        Iterator<Object> it = list.iterator();
                        while (it.hasNext()) {
                            Object o = it.next();
                            if (o instanceof CapeLayer) {
                                removed.add(o);
                                it.remove();
                            }
                        }
                    }
                    REMOVED.put(pr, removed);
                }
                vanillaCapesRemoved = true;
            } else if (!clothOn && vanillaCapesRemoved) {
                for (Map.Entry<PlayerRenderer, List<Object>> e : REMOVED.entrySet()) {
                    for (Field f : LivingRenderer.class.getDeclaredFields()) {
                        if (Modifier.isStatic(f.getModifiers()) || !List.class.isAssignableFrom(f.getType())) continue;
                        f.setAccessible(true);
                        List<Object> list = (List<Object>) f.get(e.getKey());
                        list.addAll(e.getValue());
                    }
                }
                REMOVED.clear();
                vanillaCapesRemoved = false;
            }
        } catch (Throwable t) {
            AlbaPhysics.LOGGER.error("No se pudo cambiar la capa de vanilla; se usa la capa de vanilla", t);
            vanillaCapesRemoved = false;
            PhysState.capesOverride = Boolean.FALSE;
        }
    }

    private static void say(Minecraft mc, String text) {
        if (mc.player != null) {
            mc.player.displayClientMessage(new StringTextComponent(text), true);
        }
    }

    // ------------------------------------------------------------------ ticks

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        ClientWorld w = mc.level;
        if (w == null || mc.player == null) {
            SIMS.clear();
            lastWorld = null;
            return;
        }
        if (w != lastWorld) {
            SIMS.clear();
            lastWorld = w;
        }

        boolean inGame = mc.screen == null;
        boolean ki = inGame && KEY_ITEMS.isDown();
        if (ki && !itemsWasDown) {
            PhysState.itemsOverride = !PhysState.itemsEnabled();
            say(mc, "Items realistas: " + (PhysState.itemsEnabled() ? "ACTIVADOS" : "DESACTIVADOS"));
        }
        itemsWasDown = ki;
        boolean kc = inGame && KEY_CAPES.isDown();
        if (kc && !capesWasDown) {
            PhysState.capesOverride = !PhysState.capesEnabled();
            say(mc, "Fisica de capas: " + (PhysState.capesEnabled() ? "ACTIVADA" : "DESACTIVADA"));
        }
        capesWasDown = kc;

        boolean cloth = PhysState.capesEnabled();
        syncVanillaCapes(mc, cloth);
        if (!cloth || mc.isPaused()) return;

        int ny = PhysConfig.CAPE_SEGMENTS.get() + 1;
        double maxD = PhysConfig.CAPE_DISTANCE.get();
        double wind = PhysConfig.CAPE_WIND.get();
        double water = PhysConfig.CAPE_WATER.get();
        Set<UUID> alive = new HashSet<UUID>();
        for (AbstractClientPlayerEntity p : w.players()) {
            UUID id = p.getUUID();
            alive.add(id);
            if (p.distanceToSqr(mc.player) > maxD * maxD) {
                SIMS.remove(id);
                continue;
            }
            ClothSim sim = SIMS.get(id);
            if (sim == null || sim.ny != ny) {
                sim = new ClothSim(6, ny);
                SIMS.put(id, sim);
            }
            sim.step(p, w, wind, water);
        }
        Iterator<UUID> it = SIMS.keySet().iterator();
        while (it.hasNext()) {
            if (!alive.contains(it.next())) it.remove();
        }
    }

    @SubscribeEvent
    public void onRenderTick(TickEvent.RenderTickEvent e) {
        PhysState.inWorldPass = e.phase == TickEvent.Phase.START;
    }

    @SubscribeEvent
    public void onRenderWorldLast(RenderWorldLastEvent e) {
        PhysState.inWorldPass = false;
    }

    @SubscribeEvent
    public void onOverlayPre(RenderGameOverlayEvent.Pre e) {
        PhysState.inWorldPass = false;
    }

    // ------------------------------------------------------------------ dibujo de la capa

    @SubscribeEvent
    public void onLivingPost(RenderLivingEvent.Post<?, ?> e) {
        LivingEntity ent = e.getEntity();
        if (!(ent instanceof AbstractClientPlayerEntity)) return;
        if (!PhysState.capesEnabled() || !vanillaCapesRemoved) return;
        AbstractClientPlayerEntity p = (AbstractClientPlayerEntity) ent;
        if (!p.isCapeLoaded() || p.isInvisible() || !p.isModelPartShown(PlayerModelPart.CAPE)) return;
        ResourceLocation tex = p.getCloakTextureLocation();
        if (tex == null) return;
        if (p.getItemBySlot(EquipmentSlotType.CHEST).getItem() == Items.ELYTRA) return;
        if (!(e.getRenderer() instanceof PlayerRenderer)) return;

        PlayerRenderer pr = (PlayerRenderer) e.getRenderer();
        float pt = e.getPartialRenderTick();
        Vector3d ro = pr.getRenderOffset(p, pt);
        CapeFrame f = CapeFrame.of(p, pt);

        int nx = 6;
        int ny = PhysConfig.CAPE_SEGMENTS.get() + 1;
        double[] pos = new double[nx * ny * 3];
        ClothSim sim = PhysState.inWorldPass ? SIMS.get(p.getUUID()) : null;
        if (sim != null && sim.init && sim.ny == ny) {
            double ox = CapeFrame.lerp(pt, p.xo, p.getX()) + ro.x;
            double oy = CapeFrame.lerp(pt, p.yo, p.getY()) + ro.y;
            double oz = CapeFrame.lerp(pt, p.zo, p.getZ()) + ro.z;
            sim.renderPositions(pt, ox, oy, oz, pos);
        } else {
            double[] tmp = new double[3];
            double dy = ClothSim.H / (ny - 1);
            for (int r = 0; r < ny; r++) {
                for (int c = 0; c < nx; c++) {
                    f.toRel(CapeFrame.colX(c, nx, ClothSim.W), f.attachY() - r * dy, f.attachZ(), tmp);
                    int o = (r * nx + c) * 3;
                    pos[o] = tmp[0];
                    pos[o + 1] = tmp[1];
                    pos[o + 2] = tmp[2];
                }
            }
        }

        double[] back = new double[3];
        f.backDir(back);
        double[] nrm = new double[pos.length];
        CapeMesh.normals(pos, nx, ny, nrm);
        for (int i = 0; i < nx * ny; i++) {
            int o = i * 3;
            if (nrm[o] * back[0] + nrm[o + 1] * back[1] + nrm[o + 2] * back[2] < 0.0D) {
                nrm[o] = -nrm[o];
                nrm[o + 1] = -nrm[o + 1];
                nrm[o + 2] = -nrm[o + 2];
            }
        }

        MatrixStack.Entry entry = e.getMatrixStack().last();
        IVertexBuilder vb = e.getBuffers().getBuffer(RenderType.entitySolid(tex));
        emit(vb, entry.pose(), entry.normal(), pos, nrm, nx, ny, e.getLight());
    }

    private static void vert(IVertexBuilder vb, Matrix4f pose, Matrix3f nmat, double x, double y, double z,
                             float u, float v, int light, double nx, double ny, double nz) {
        Vector4f p = new Vector4f((float) x, (float) y, (float) z, 1.0F);
        p.transform(pose);
        Vector3f n = new Vector3f((float) nx, (float) ny, (float) nz);
        n.transform(nmat);
        vb.vertex(p.x(), p.y(), p.z(), 1.0F, 1.0F, 1.0F, 1.0F, u, v, OverlayTexture.NO_OVERLAY, light,
                n.x(), n.y(), n.z());
    }

    private static void corner(IVertexBuilder vb, Matrix4f pose, Matrix3f nmat, double[] pos, double[] nrm,
                               int idx, int r, int c, int nx, int ny, boolean outer, int light) {
        int o = idx * 3;
        double s = outer ? 0.004D : -0.004D;
        double sg = outer ? 1.0D : -1.0D;
        float u;
        if (outer) {
            u = (float) ((1.0D + 10.0D * c / (nx - 1)) / 64.0D);
        } else {
            u = (float) ((12.0D + 10.0D * (nx - 1 - c) / (nx - 1)) / 64.0D);
        }
        float v = (float) ((1.0D + 16.0D * r / (ny - 1)) / 32.0D);
        vert(vb, pose, nmat, pos[o] + nrm[o] * s, pos[o + 1] + nrm[o + 1] * s, pos[o + 2] + nrm[o + 2] * s,
                u, v, light, nrm[o] * sg, nrm[o + 1] * sg, nrm[o + 2] * sg);
    }

    private static void emit(IVertexBuilder vb, Matrix4f pose, Matrix3f nmat, double[] pos, double[] nrm,
                             int nx, int ny, int light) {
        for (int r = 0; r < ny - 1; r++) {
            for (int c = 0; c < nx - 1; c++) {
                int a = r * nx + c, b = a + 1, d = a + nx, cc = d + 1;
                // cara exterior (se ve desde atras)
                corner(vb, pose, nmat, pos, nrm, a, r, c, nx, ny, true, light);
                corner(vb, pose, nmat, pos, nrm, d, r + 1, c, nx, ny, true, light);
                corner(vb, pose, nmat, pos, nrm, cc, r + 1, c + 1, nx, ny, true, light);
                corner(vb, pose, nmat, pos, nrm, b, r, c + 1, nx, ny, true, light);
                // cara interior (se ve desde el cuerpo)
                corner(vb, pose, nmat, pos, nrm, a, r, c, nx, ny, false, light);
                corner(vb, pose, nmat, pos, nrm, b, r, c + 1, nx, ny, false, light);
                corner(vb, pose, nmat, pos, nrm, cc, r + 1, c + 1, nx, ny, false, light);
                corner(vb, pose, nmat, pos, nrm, d, r + 1, c, nx, ny, false, light);
            }
        }
    }
}
