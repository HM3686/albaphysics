package com.alba.albaphysics;

import net.minecraft.client.entity.player.AbstractClientPlayerEntity;
import net.minecraft.entity.Pose;

/**
 * Sistema de coordenadas del cuerpo del jugador (igual al que usa el render de vanilla):
 * local +x = derecha del jugador, +y = arriba, +z = hacia la espalda.
 */
final class CapeFrame {
    static final double SC = 0.9375D;        // escala del modelo del jugador
    static final double TOP_Y = 1.407D;      // linea de los hombros
    static final double BACK_Z = 0.176D;     // un poco detras de la espalda

    final double[] r = new double[9];        // rotacion (por filas)
    double preX, preY, preZ;                 // se suma al punto local antes de rotar
    double tx, ty, tz;                       // origen en el mundo
    boolean crouch;

    static double lerp(double t, double a, double b) {
        return a + t * (b - a);
    }

    static double wrap(double d) {
        d = d % 360.0D;
        if (d >= 180.0D) d -= 360.0D;
        if (d < -180.0D) d += 360.0D;
        return d;
    }

    static double[] rotX(double deg) {
        double a = Math.toRadians(deg), c = Math.cos(a), s = Math.sin(a);
        return new double[] {1, 0, 0, 0, c, -s, 0, s, c};
    }

    static double[] rotY(double deg) {
        double a = Math.toRadians(deg), c = Math.cos(a), s = Math.sin(a);
        return new double[] {c, 0, s, 0, 1, 0, -s, 0, c};
    }

    static double[] mul(double[] a, double[] b) {
        double[] o = new double[9];
        for (int i = 0; i < 3; i++) {
            for (int j = 0; j < 3; j++) {
                o[i * 3 + j] = a[i * 3] * b[j] + a[i * 3 + 1] * b[3 + j] + a[i * 3 + 2] * b[6 + j];
            }
        }
        return o;
    }

    static CapeFrame of(AbstractClientPlayerEntity p, float pt) {
        CapeFrame f = new CapeFrame();
        double yawBody = p.yBodyRotO + pt * wrap((double) p.yBodyRot - (double) p.yBodyRotO);
        double[] m = rotY(180.0D - yawBody);

        if (p.getPose() == Pose.FALL_FLYING || p.isAutoSpinAttack()) {
            double f1 = 1.0D;
            if (p.getPose() == Pose.FALL_FLYING && !p.isAutoSpinAttack()) {
                double t = (double) p.getFallFlyingTicks() + pt;
                f1 = Math.max(0.0D, Math.min(1.0D, t * t / 100.0D));
            }
            m = mul(m, rotX(f1 * (-90.0D - p.xRot)));
        } else {
            float sw = p.getSwimAmount(pt);
            if (sw > 0.0F) {
                double f3 = p.isInWater() ? -90.0D - p.xRot : -90.0D;
                if (p.getPose() == Pose.SWIMMING) {
                    f.preY = -1.0D;
                    f.preZ = 0.3D;
                }
                m = mul(m, rotX(lerp(sw, 0.0D, f3)));
            }
        }
        System.arraycopy(m, 0, f.r, 0, 9);
        f.tx = lerp(pt, p.xo, p.getX());
        f.ty = lerp(pt, p.yo, p.getY());
        f.tz = lerp(pt, p.zo, p.getZ());
        f.crouch = p.isCrouching();
        if (f.crouch) f.ty -= 0.125D;
        return f;
    }

    /** local -> relativo al origen de la entidad (sin traslacion). */
    void toRel(double lx, double ly, double lz, double[] out) {
        double x = lx + preX, y = ly + preY, z = lz + preZ;
        out[0] = r[0] * x + r[1] * y + r[2] * z;
        out[1] = r[3] * x + r[4] * y + r[5] * z;
        out[2] = r[6] * x + r[7] * y + r[8] * z;
    }

    void toWorld(double lx, double ly, double lz, double[] out) {
        toRel(lx, ly, lz, out);
        out[0] += tx;
        out[1] += ty;
        out[2] += tz;
    }

    void toLocal(double wx, double wy, double wz, double[] out) {
        double x = wx - tx, y = wy - ty, z = wz - tz;
        out[0] = r[0] * x + r[3] * y + r[6] * z - preX;
        out[1] = r[1] * x + r[4] * y + r[7] * z - preY;
        out[2] = r[2] * x + r[5] * y + r[8] * z - preZ;
    }

    /** direccion "hacia atras" del cuerpo en el mundo. */
    void backDir(double[] out) {
        out[0] = r[2];
        out[1] = r[5];
        out[2] = r[8];
    }

    double attachY() {
        return crouch ? TOP_Y - 0.09D : TOP_Y;
    }

    double attachZ() {
        return crouch ? BACK_Z - 0.28D : BACK_Z;
    }

    static double colX(int c, int nx, double width) {
        return -width * 0.5D + width * c / (double) (nx - 1);
    }
}
