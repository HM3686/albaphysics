package com.alba.albaphysics;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.entity.player.AbstractClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.math.BlockPos;

/**
 * Tela de la capa: rejilla de particulas (Verlet) clavada a los hombros, con gravedad, resistencia
 * del aire (levanta y estira la capa al correr o volar), flotacion en el agua y colision con el cuerpo.
 */
final class ClothSim {
    static final double W = 0.586D;          // ancho de la capa (bloques)
    static final double H = 0.9375D;         // largo de la capa (bloques)
    static final double G = 14.0D;           // gravedad
    static final double DT = 1.0D / 60.0D;   // paso de simulacion
    static final int SUB = 3;                // pasos por tick (3 x 1/60 s = 1/20 s)
    static final int ITER = 4;               // iteraciones de restricciones

    final int nx, ny, n;
    final double[] cur, old, prev, top0, top1, nrm;
    final boolean[] wet;
    final int[] ca, cb;
    final double[] cr, ck;
    final int cc;
    boolean init;
    double wetness;
    private double lastX, lastY, lastZ;
    private final double[] tmp = new double[3];

    ClothSim(int nx, int ny) {
        this.nx = nx;
        this.ny = ny;
        this.n = nx * ny;
        cur = new double[n * 3];
        old = new double[n * 3];
        prev = new double[n * 3];
        nrm = new double[n * 3];
        top0 = new double[nx * 3];
        top1 = new double[nx * 3];
        wet = new boolean[n];

        double dx = W / (nx - 1), dy = H / (ny - 1);
        List<double[]> list = new ArrayList<double[]>();
        for (int r = 0; r < ny; r++) {
            for (int c = 0; c < nx; c++) {
                int i = r * nx + c;
                if (c + 1 < nx) list.add(new double[] {i, i + 1, dx, 1.0});
                if (r + 1 < ny) list.add(new double[] {i, i + nx, dy, 1.0});
                if (c + 1 < nx && r + 1 < ny) {
                    double dg = Math.sqrt(dx * dx + dy * dy);
                    list.add(new double[] {i, i + nx + 1, dg, 0.55});
                    list.add(new double[] {i + 1, i + nx, dg, 0.55});
                }
                if (r + 2 < ny) list.add(new double[] {i, i + 2 * nx, 2 * dy, 0.25});
                if (c + 2 < nx) list.add(new double[] {i, i + 2, 2 * dx, 0.20});
            }
        }
        cc = list.size();
        ca = new int[cc];
        cb = new int[cc];
        cr = new double[cc];
        ck = new double[cc];
        for (int k = 0; k < cc; k++) {
            double[] e = list.get(k);
            ca[k] = (int) e[0];
            cb[k] = (int) e[1];
            cr[k] = e[2];
            ck[k] = e[3];
        }
    }

    private void reset(CapeFrame f) {
        double dy = H / (ny - 1);
        for (int r = 0; r < ny; r++) {
            for (int c = 0; c < nx; c++) {
                f.toWorld(CapeFrame.colX(c, nx, W), f.attachY() - r * dy, f.attachZ(), tmp);
                int o = (r * nx + c) * 3;
                cur[o] = old[o] = prev[o] = tmp[0];
                cur[o + 1] = old[o + 1] = prev[o + 1] = tmp[1];
                cur[o + 2] = old[o + 2] = prev[o + 2] = tmp[2];
            }
        }
        System.arraycopy(top1, 0, top0, 0, top1.length);
        init = true;
    }

    private static boolean isWater(ClientWorld world, double x, double y, double z) {
        return world.getFluidState(new BlockPos((int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z)))
                .is(FluidTags.WATER);
    }

    /** Un tick del juego (1/20 s). */
    void step(AbstractClientPlayerEntity p, ClientWorld world, double wind, double waterK) {
        CapeFrame f = CapeFrame.of(p, 1.0F);
        for (int i = 0; i < nx; i++) {
            f.toWorld(CapeFrame.colX(i, nx, W), f.attachY(), f.attachZ(), tmp);
            top1[i * 3] = tmp[0];
            top1[i * 3 + 1] = tmp[1];
            top1[i * 3 + 2] = tmp[2];
        }
        double jump = Math.abs(f.tx - lastX) + Math.abs(f.ty - lastY) + Math.abs(f.tz - lastZ);
        if (!init || jump > 8.0D) {
            reset(f);
        }
        lastX = f.tx;
        lastY = f.ty;
        lastZ = f.tz;
        System.arraycopy(cur, 0, prev, 0, cur.length);

        wetness = p.isInWater() ? Math.min(1.0D, wetness + 0.12D) : Math.max(0.0D, wetness - 1.0D / 280.0D);
        for (int i = 0; i < n; i++) {
            wet[i] = isWater(world, cur[i * 3], cur[i * 3 + 1], cur[i * 3 + 2]);
        }
        double time = (double) p.tickCount * 0.05D;

        for (int s = 1; s <= SUB; s++) {
            double a = (double) s / (double) SUB;
            for (int i = 0; i < nx; i++) {
                int o = i * 3;
                double x = top0[o] + (top1[o] - top0[o]) * a;
                double y = top0[o + 1] + (top1[o + 1] - top0[o + 1]) * a;
                double z = top0[o + 2] + (top1[o + 2] - top0[o + 2]) * a;
                cur[o] = old[o] = x;
                cur[o + 1] = old[o + 1] = y;
                cur[o + 2] = old[o + 2] = z;
            }
            integrate(wind, waterK, time + s * DT);
            for (int it = 0; it < ITER; it++) {
                solve();
            }
            collide(f, p);
        }
        System.arraycopy(top1, 0, top0, 0, top1.length);
    }

    private void integrate(double wind, double waterK, double time) {
        CapeMesh.normals(cur, nx, ny, nrm);
        double c0 = 0.105D * wind * (1.0D - 0.45D * wetness);
        double gMul = 1.0D + 0.5D * wetness;
        for (int i = nx; i < n; i++) {
            int o = i * 3;
            double vx = (cur[o] - old[o]) / DT;
            double vy = (cur[o + 1] - old[o + 1]) / DT;
            double vz = (cur[o + 2] - old[o + 2]) / DT;
            boolean w = wet[i];
            double rx = -vx, ry = -vy, rz = -vz;
            double rl = Math.sqrt(rx * rx + ry * ry + rz * rz);
            double ndot = nrm[o] * rx + nrm[o + 1] * ry + nrm[o + 2] * rz;
            double coef = (w ? c0 * 5.0D : c0) * rl * ndot;
            double ax = coef * nrm[o];
            double ay = coef * nrm[o + 1] - G * gMul;
            double az = coef * nrm[o + 2];
            if (w) {
                // flotacion: en el agua la tela casi no pesa y sube un poco
                ay += G * gMul * 1.03D * waterK;
                ax += 1.1D * Math.sin(time * 1.7D + cur[o + 1] * 3.0D);
                az += 0.9D * Math.cos(time * 1.3D + cur[o] * 2.0D + cur[o + 1]);
            }
            double d = w ? 0.10D : 0.012D + 0.010D * wetness;
            double dx = (cur[o] - old[o]) * (1.0D - d) + ax * DT * DT;
            double dy = (cur[o + 1] - old[o + 1]) * (1.0D - d) + ay * DT * DT;
            double dz = (cur[o + 2] - old[o + 2]) * (1.0D - d) + az * DT * DT;
            double dl = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (dl > 0.35D) {
                double k = 0.35D / dl;
                dx *= k;
                dy *= k;
                dz *= k;
            }
            old[o] = cur[o];
            old[o + 1] = cur[o + 1];
            old[o + 2] = cur[o + 2];
            cur[o] += dx;
            cur[o + 1] += dy;
            cur[o + 2] += dz;
        }
    }

    private void solve() {
        for (int k = 0; k < cc; k++) {
            int a = ca[k] * 3, b = cb[k] * 3;
            double dx = cur[b] - cur[a], dy = cur[b + 1] - cur[a + 1], dz = cur[b + 2] - cur[a + 2];
            double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (d < 1.0E-9D) continue;
            double wa = ca[k] < nx ? 0.0D : 1.0D;
            double wb = cb[k] < nx ? 0.0D : 1.0D;
            double sum = wa + wb;
            if (sum == 0.0D) continue;
            double diff = (d - cr[k]) / d * ck[k] / sum;
            cur[a] += dx * diff * wa;
            cur[a + 1] += dy * diff * wa;
            cur[a + 2] += dz * diff * wa;
            cur[b] -= dx * diff * wb;
            cur[b + 1] -= dy * diff * wb;
            cur[b + 2] -= dz * diff * wb;
        }
    }

    private void collide(CapeFrame f, AbstractClientPlayerEntity p) {
        double feet = p.getY();
        boolean ground = p.isOnGround();
        for (int i = nx; i < n; i++) {
            int o = i * 3;
            f.toLocal(cur[o], cur[o + 1], cur[o + 2], tmp);
            double lx = tmp[0], ly = tmp[1], lz = tmp[2];
            if (Math.abs(lx) < 0.34D && ly > 0.02D && ly < 1.52D) {
                double plane = 0.14D;
                if (f.crouch && ly > 0.95D) {
                    plane = 0.14D - 0.30D * Math.min(1.0D, (ly - 0.95D) / 0.40D);
                }
                if (lz < plane) {
                    double bx = cur[o], by = cur[o + 1], bz = cur[o + 2];
                    f.toWorld(lx, ly, plane, tmp);
                    cur[o] = tmp[0];
                    cur[o + 1] = tmp[1];
                    cur[o + 2] = tmp[2];
                    // frena el movimiento hacia adentro del cuerpo
                    old[o] += (tmp[0] - bx) * 0.6D;
                    old[o + 1] += (tmp[1] - by) * 0.6D;
                    old[o + 2] += (tmp[2] - bz) * 0.6D;
                }
            }
            if (ground && cur[o + 1] < feet + 0.03D) {
                cur[o + 1] = feet + 0.03D;
                old[o + 1] = cur[o + 1];
            }
        }
    }

    /** Posiciones interpoladas, relativas al origen de dibujo (ox, oy, oz). */
    void renderPositions(float pt, double ox, double oy, double oz, double[] out) {
        for (int i = 0; i < n; i++) {
            int o = i * 3;
            out[o] = prev[o] + (cur[o] - prev[o]) * pt - ox;
            out[o + 1] = prev[o + 1] + (cur[o + 1] - prev[o + 1]) * pt - oy;
            out[o + 2] = prev[o + 2] + (cur[o + 2] - prev[o + 2]) * pt - oz;
        }
    }
}
