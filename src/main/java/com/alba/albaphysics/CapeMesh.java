package com.alba.albaphysics;

/** Utilidades de malla de tela (posiciones en un arreglo plano x,y,z por particula). */
final class CapeMesh {
    /** Normales suaves por particula. */
    static void normals(double[] pos, int nx, int ny, double[] out) {
        for (int r = 0; r < ny; r++) {
            for (int c = 0; c < nx; c++) {
                int cl = Math.max(c - 1, 0), cr = Math.min(c + 1, nx - 1);
                int ru = Math.max(r - 1, 0), rd = Math.min(r + 1, ny - 1);
                int a = (r * nx + cl) * 3, b = (r * nx + cr) * 3;
                int u = (ru * nx + c) * 3, d = (rd * nx + c) * 3;
                double ux = pos[b] - pos[a], uy = pos[b + 1] - pos[a + 1], uz = pos[b + 2] - pos[a + 2];
                double vx = pos[d] - pos[u], vy = pos[d + 1] - pos[u + 1], vz = pos[d + 2] - pos[u + 2];
                double nxv = uy * vz - uz * vy;
                double nyv = uz * vx - ux * vz;
                double nzv = ux * vy - uy * vx;
                double len = Math.sqrt(nxv * nxv + nyv * nyv + nzv * nzv);
                int o = (r * nx + c) * 3;
                if (len < 1.0E-9D) {
                    out[o] = 0.0D;
                    out[o + 1] = 0.0D;
                    out[o + 2] = 1.0D;
                } else {
                    out[o] = nxv / len;
                    out[o + 1] = nyv / len;
                    out[o + 2] = nzv / len;
                }
            }
        }
    }

    private CapeMesh() {}
}
