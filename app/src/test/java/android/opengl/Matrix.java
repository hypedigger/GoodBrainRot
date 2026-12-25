package android.opengl;

/** The same sums as on the phone, for the tests that build or draw meshes on the PC (the stub that ships with the SDK does nothing). */
public final class Matrix {
    private Matrix() {}
    public static void setIdentityM(float[] m, int o) { for (int i = 0; i < 16; i++) m[o + i] = i % 5 == 0 ? 1f : 0f; }
    public static void multiplyMM(float[] r, int ro, float[] a, int ao, float[] b, int bo) {
        float[] t = new float[16];
        for (int c = 0; c < 4; c++) for (int l = 0; l < 4; l++) { float s = 0f; for (int k = 0; k < 4; k++) s += a[ao + k * 4 + l] * b[bo + c * 4 + k]; t[c * 4 + l] = s; }
        System.arraycopy(t, 0, r, ro, 16);
    }
    public static void multiplyMV(float[] r, int ro, float[] m, int mo, float[] v, int vo) {
        float[] t = new float[4]; for (int l = 0; l < 4; l++) for (int k = 0; k < 4; k++) t[l] += m[mo + k * 4 + l] * v[vo + k]; System.arraycopy(t, 0, r, ro, 4);
    }
    public static void translateM(float[] m, int o, float x, float y, float z) { for (int l = 0; l < 4; l++) m[o + 12 + l] += m[o + l] * x + m[o + 4 + l] * y + m[o + 8 + l] * z; }
    public static void translateM(float[] t, int to, float[] m, int o, float x, float y, float z) { System.arraycopy(m, o, t, to, 16); translateM(t, to, x, y, z); }
    public static void scaleM(float[] m, int o, float x, float y, float z) { for (int l = 0; l < 4; l++) { m[o + l] *= x; m[o + 4 + l] *= y; m[o + 8 + l] *= z; } }
    public static void scaleM(float[] t, int to, float[] m, int o, float x, float y, float z) { System.arraycopy(m, o, t, to, 16); scaleM(t, to, x, y, z); }
    public static void setRotateM(float[] m, int o, float deg, float x, float y, float z) {
        double a = Math.toRadians(deg); float s = (float) Math.sin(a), c = (float) Math.cos(a), k = 1f - c, l = (float) Math.sqrt(x * x + y * y + z * z); if (l == 0f) { setIdentityM(m, o); return; } x /= l; y /= l; z /= l;
        float[] r = { x * x * k + c, y * x * k + z * s, x * z * k - y * s, 0f, x * y * k - z * s, y * y * k + c, y * z * k + x * s, 0f, x * z * k + y * s, y * z * k - x * s, z * z * k + c, 0f, 0f, 0f, 0f, 1f }; System.arraycopy(r, 0, m, o, 16);
    }
    public static void rotateM(float[] m, int o, float deg, float x, float y, float z) { float[] r = new float[16]; setRotateM(r, 0, deg, x, y, z); multiplyMM(m, o, m, o, r, 0); }
    public static void rotateM(float[] t, int to, float[] m, int o, float deg, float x, float y, float z) { float[] r = new float[16]; setRotateM(r, 0, deg, x, y, z); multiplyMM(t, to, m, o, r, 0); }
    public static void frustumM(float[] m, int o, float l, float r, float b, float t, float n, float f) {
        float[] q = new float[16]; q[0] = 2f * n / (r - l); q[5] = 2f * n / (t - b); q[8] = (r + l) / (r - l); q[9] = (t + b) / (t - b); q[10] = (f + n) / (n - f); q[11] = -1f; q[14] = 2f * f * n / (n - f); System.arraycopy(q, 0, m, o, 16);
    }
    public static void perspectiveM(float[] m, int o, float fovy, float aspect, float n, float f) { float t = n * (float) Math.tan(Math.toRadians(fovy) / 2.0); frustumM(m, o, -t * aspect, t * aspect, -t, t, n, f); }
    public static void orthoM(float[] m, int o, float l, float r, float b, float t, float n, float f) {
        float[] q = new float[16]; q[0] = 2f / (r - l); q[5] = 2f / (t - b); q[10] = -2f / (f - n); q[12] = -(r + l) / (r - l); q[13] = -(t + b) / (t - b); q[14] = -(f + n) / (f - n); q[15] = 1f; System.arraycopy(q, 0, m, o, 16);
    }
    public static void setLookAtM(float[] m, int o, float ex, float ey, float ez, float cx, float cy, float cz, float ux, float uy, float uz) {
        float fx = cx - ex, fy = cy - ey, fz = cz - ez, l = (float) Math.sqrt(fx * fx + fy * fy + fz * fz); fx /= l; fy /= l; fz /= l;
        float sx = fy * uz - fz * uy, sy = fz * ux - fx * uz, sz = fx * uy - fy * ux; l = (float) Math.sqrt(sx * sx + sy * sy + sz * sz); sx /= l; sy /= l; sz /= l;
        float vx = sy * fz - sz * fy, vy = sz * fx - sx * fz, vz = sx * fy - sy * fx;
        float[] q = { sx, vx, -fx, 0f, sy, vy, -fy, 0f, sz, vz, -fz, 0f, 0f, 0f, 0f, 1f }; System.arraycopy(q, 0, m, o, 16); translateM(m, o, -ex, -ey, -ez);
    }
    public static void transposeM(float[] t, int to, float[] m, int o) { float[] r = new float[16]; for (int i = 0; i < 4; i++) for (int j = 0; j < 4; j++) r[i * 4 + j] = m[o + j * 4 + i]; System.arraycopy(r, 0, t, to, 16); }
    public static boolean invertM(float[] t, int to, float[] m, int o) {
        double[][] a = new double[4][8]; for (int l = 0; l < 4; l++) { for (int c = 0; c < 4; c++) a[l][c] = m[o + c * 4 + l]; a[l][4 + l] = 1.0; }
        for (int i = 0; i < 4; i++) {
            int p = i; for (int l = i + 1; l < 4; l++) if (Math.abs(a[l][i]) > Math.abs(a[p][i])) p = l; if (a[p][i] == 0.0) return false; double[] s = a[i]; a[i] = a[p]; a[p] = s;
            double d = a[i][i]; for (int c = 0; c < 8; c++) a[i][c] /= d; for (int l = 0; l < 4; l++) if (l != i) { double g = a[l][i]; for (int c = 0; c < 8; c++) a[l][c] -= g * a[i][c]; }
        }
        for (int l = 0; l < 4; l++) for (int c = 0; c < 4; c++) t[to + c * 4 + l] = (float) a[l][4 + c]; return true;
    }
}
