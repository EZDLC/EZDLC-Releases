package ezdlc.util.render;

import ezdlc.countermine.model.ModelHitbox;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

import java.util.*;

public final class SmokeShellMesh {
    private static final double BASE_STEP = 0.90;
    private static final double MAX_GRID_SPAN_CELLS = 14.0;
    private static final double HITBOX_PAD = 0.36;
    private static final int SMOOTH_PASSES = 2;
    private static final double SMOOTH_LAMBDA = 0.45;
    private static final double COPLANAR_DOT = 0.992;

    private static final int[][] CELL_EDGES = {
            {0, 1}, {2, 3}, {4, 5}, {6, 7},
            {0, 2}, {1, 3}, {4, 6}, {5, 7},
            {0, 4}, {1, 5}, {2, 6}, {3, 7}
    };

    private static final int[][] CORNER_OFFSETS = {
            {0, 0, 0}, {1, 0, 0}, {0, 1, 0}, {1, 1, 0},
            {0, 0, 1}, {1, 0, 1}, {0, 1, 1}, {1, 1, 1}
    };

    private final Vec3d[] vertices;
    private final int[] quads;
    private final int[] edgeV0;
    private final int[] edgeV1;
    private final int[] edgeQuadA;
    private final int[] edgeQuadB;
    private final boolean[] edgeCrease;
    private final Vec3d center;
    private final double minY;
    private final double maxY;
    private final Set<UUID> outerEntityIds;
    private final boolean[] solidGrid;
    private final double originX;
    private final double originY;
    private final double originZ;
    private final double step;
    private final int nx;
    private final int ny;
    private final int nz;

    private SmokeShellMesh(
            Vec3d[] vertices,
            int[] quads,
            int[] edgeV0,
            int[] edgeV1,
            int[] edgeQuadA,
            int[] edgeQuadB,
            boolean[] edgeCrease,
            Vec3d center,
            double minY,
            double maxY,
            Set<UUID> outerEntityIds,
            boolean[] solidGrid,
            double originX,
            double originY,
            double originZ,
            double step,
            int nx,
            int ny,
            int nz
    ) {
        this.vertices = vertices;
        this.quads = quads;
        this.edgeV0 = edgeV0;
        this.edgeV1 = edgeV1;
        this.edgeQuadA = edgeQuadA;
        this.edgeQuadB = edgeQuadB;
        this.edgeCrease = edgeCrease;
        this.center = center;
        this.minY = minY;
        this.maxY = maxY;
        this.outerEntityIds = outerEntityIds;
        this.solidGrid = solidGrid;
        this.originX = originX;
        this.originY = originY;
        this.originZ = originZ;
        this.step = step;
        this.nx = nx;
        this.ny = ny;
        this.nz = nz;
    }

    public Vec3d[] getVertices() {
        return vertices;
    }

    public int[] getQuads() {
        return quads;
    }

    public int getQuadCount() {
        return quads.length / 4;
    }

    public int getEdgeCount() {
        return edgeV0.length;
    }

    public int[] getEdgeV0() {
        return edgeV0;
    }

    public int[] getEdgeV1() {
        return edgeV1;
    }

    public int[] getEdgeQuadA() {
        return edgeQuadA;
    }

    public int[] getEdgeQuadB() {
        return edgeQuadB;
    }

    public boolean[] getEdgeCrease() {
        return edgeCrease;
    }

    public Vec3d getCenter() {
        return center;
    }

    public double getMinY() {
        return minY;
    }

    public double getMaxY() {
        return maxY;
    }

    public Set<UUID> getOuterEntityIds() {
        return outerEntityIds;
    }

    public boolean isInside(Vec3d pos) {
        if (pos == null || solidGrid == null) return false;
        int ix = (int) Math.round((pos.x - originX) / step);
        int iy = (int) Math.round((pos.y - originY) / step);
        int iz = (int) Math.round((pos.z - originZ) / step);
        if (ix < 0 || ix >= nx || iy < 0 || iy >= ny || iz < 0 || iz >= nz) {
            return false;
        }
        return solidGrid[(iz * ny + iy) * nx + ix];
    }

    public static SmokeShellMesh build(List<ModelHitbox> hitboxes, List<UUID> owners, Box boundingBox) {
        if (hitboxes == null || hitboxes.isEmpty() || boundingBox == null) {
            return null;
        }

        double spanX = Math.max(0.5, boundingBox.maxX - boundingBox.minX);
        double spanY = Math.max(0.5, boundingBox.maxY - boundingBox.minY);
        double spanZ = Math.max(0.5, boundingBox.maxZ - boundingBox.minZ);
        double maxSpan = Math.max(spanX, Math.max(spanY, spanZ));
        double step = Math.max(BASE_STEP, maxSpan / MAX_GRID_SPAN_CELLS);
        double invStep = 1.0 / step;

        double margin = step * 2.0 + HITBOX_PAD;
        double originX = boundingBox.minX - margin;
        double originY = boundingBox.minY - margin;
        double originZ = boundingBox.minZ - margin;

        int nx = Math.max(5, (int) Math.ceil((boundingBox.maxX + margin - originX) * invStep) + 1);
        int ny = Math.max(5, (int) Math.ceil((boundingBox.maxY + margin - originY) * invStep) + 1);
        int nz = Math.max(5, (int) Math.ceil((boundingBox.maxZ + margin - originZ) * invStep) + 1);

        int totalNodes = nx * ny * nz;
        boolean[] solid = new boolean[totalNodes];
        UUID[] nodeOwner = new UUID[totalNodes];

        int count = hitboxes.size();
        for (int i = 0; i < count; i++) {
            ModelHitbox hb = hitboxes.get(i);
            Box aabb = hb.getAabb();
            if (aabb == null) continue;
            UUID ownerId = (owners != null && i < owners.size()) ? owners.get(i) : null;

            Vec3d hbCenter = hb.getCenter();
            if (hbCenter != null) {
                int cx = clamp((int) Math.round((hbCenter.x - originX) * invStep), 1, nx - 2);
                int cy = clamp((int) Math.round((hbCenter.y - originY) * invStep), 1, ny - 2);
                int cz = clamp((int) Math.round((hbCenter.z - originZ) * invStep), 1, nz - 2);
                int cIdx = (cz * ny + cy) * nx + cx;
                solid[cIdx] = true;
                if (ownerId != null) nodeOwner[cIdx] = ownerId;
            }

            Matrix4f inv = hb.getInverseTransformMatrix();
            Box localBox = hb.getLocalBox();
            Vec3d partPos = hb.getPartPos();
            if (inv == null || localBox == null || partPos == null) continue;

            float m00 = inv.m00(), m10 = inv.m10(), m20 = inv.m20(), m30 = inv.m30();
            float m01 = inv.m01(), m11 = inv.m11(), m21 = inv.m21(), m31 = inv.m31();
            float m02 = inv.m02(), m12 = inv.m12(), m22 = inv.m22(), m32 = inv.m32();

            double padX = HITBOX_PAD * Math.sqrt(m00 * m00 + m10 * m10 + m20 * m20);
            double padY = HITBOX_PAD * Math.sqrt(m01 * m01 + m11 * m11 + m21 * m21);
            double padZ = HITBOX_PAD * Math.sqrt(m02 * m02 + m12 * m12 + m22 * m22);

            double lMinX = localBox.minX - padX;
            double lMaxX = localBox.maxX + padX;
            double lMinY = localBox.minY - padY;
            double lMaxY = localBox.maxY + padY;
            double lMinZ = localBox.minZ - padZ;
            double lMaxZ = localBox.maxZ + padZ;

            int minIx = clamp((int) Math.floor((aabb.minX - HITBOX_PAD - originX) * invStep), 1, nx - 2);
            int maxIx = clamp((int) Math.ceil((aabb.maxX + HITBOX_PAD - originX) * invStep), 1, nx - 2);
            int minIy = clamp((int) Math.floor((aabb.minY - HITBOX_PAD - originY) * invStep), 1, ny - 2);
            int maxIy = clamp((int) Math.ceil((aabb.maxY + HITBOX_PAD - originY) * invStep), 1, ny - 2);
            int minIz = clamp((int) Math.floor((aabb.minZ - HITBOX_PAD - originZ) * invStep), 1, nz - 2);
            int maxIz = clamp((int) Math.ceil((aabb.maxZ + HITBOX_PAD - originZ) * invStep), 1, nz - 2);

            for (int iz = minIz; iz <= maxIz; iz++) {
                float dz = (float) (originZ + iz * step - partPos.z);
                int zOff = iz * ny;
                for (int iy = minIy; iy <= maxIy; iy++) {
                    float dy = (float) (originY + iy * step - partPos.y);
                    int yzOff = (zOff + iy) * nx;
                    for (int ix = minIx; ix <= maxIx; ix++) {
                        int idx = yzOff + ix;
                        if (solid[idx]) continue;
                        float dx = (float) (originX + ix * step - partPos.x);
                        float lx = m00 * dx + m10 * dy + m20 * dz + m30;
                        if (lx < lMinX || lx > lMaxX) continue;
                        float ly = m01 * dx + m11 * dy + m21 * dz + m31;
                        if (ly < lMinY || ly > lMaxY) continue;
                        float lz = m02 * dx + m12 * dy + m22 * dz + m32;
                        if (lz < lMinZ || lz > lMaxZ) continue;
                        solid[idx] = true;
                        if (ownerId != null) nodeOwner[idx] = ownerId;
                    }
                }
            }
        }

        int strideY = nx;
        int strideZ = nx * ny;
        List<Integer> fillVoids = new ArrayList<>();
        Set<UUID> outerOwners = new HashSet<>();

        for (int iz = 1; iz < nz - 1; iz++) {
            for (int iy = 1; iy < ny - 1; iy++) {
                int row = (iz * ny + iy) * nx;
                for (int ix = 1; ix < nx - 1; ix++) {
                    int idx = row + ix;
                    boolean s = solid[idx];
                    boolean allNeighborsSolid = solid[idx - 1] && solid[idx + 1]
                            && solid[idx - strideY] && solid[idx + strideY]
                            && solid[idx - strideZ] && solid[idx + strideZ];
                    if (!s && allNeighborsSolid) {
                        fillVoids.add(idx);
                    } else if (s && !allNeighborsSolid) {
                        UUID oid = nodeOwner[idx];
                        if (oid != null) {
                            outerOwners.add(oid);
                        }
                    }
                }
            }
        }
        for (int idx : fillVoids) {
            solid[idx] = true;
        }

        int cxCount = nx - 1;
        int cyCount = ny - 1;
        int czCount = nz - 1;
        int[] cellVert = new int[cxCount * cyCount * czCount];
        Arrays.fill(cellVert, -1);

        List<double[]> vertPos = new ArrayList<>(256);

        for (int cz = 0; cz < czCount; cz++) {
            for (int cy = 0; cy < cyCount; cy++) {
                for (int cx = 0; cx < cxCount; cx++) {
                    int mask = 0;
                    for (int c = 0; c < 8; c++) {
                        int[] off = CORNER_OFFSETS[c];
                        int nIdx = ((cz + off[2]) * ny + (cy + off[1])) * nx + (cx + off[0]);
                        if (solid[nIdx]) {
                            mask |= (1 << c);
                        }
                    }
                    if (mask == 0 || mask == 255) {
                        continue;
                    }

                    double sx = 0.0;
                    double sy = 0.0;
                    double sz = 0.0;
                    int crossings = 0;

                    for (int[] edge : CELL_EDGES) {
                        boolean a = ((mask >> edge[0]) & 1) != 0;
                        boolean b = ((mask >> edge[1]) & 1) != 0;
                        if (a != b) {
                            int[] o0 = CORNER_OFFSETS[edge[0]];
                            int[] o1 = CORNER_OFFSETS[edge[1]];
                            sx += (o0[0] + o1[0]) * 0.5;
                            sy += (o0[1] + o1[1]) * 0.5;
                            sz += (o0[2] + o1[2]) * 0.5;
                            crossings++;
                        }
                    }

                    if (crossings == 0) continue;
                    double invC = 1.0 / crossings;
                    double vx = originX + (cx + sx * invC) * step;
                    double vy = originY + (cy + sy * invC) * step;
                    double vz = originZ + (cz + sz * invC) * step;

                    int vIdx = vertPos.size();
                    vertPos.add(new double[]{vx, vy, vz});
                    cellVert[(cz * cyCount + cy) * cxCount + cx] = vIdx;
                }
            }
        }

        if (vertPos.size() < 4) {
            return null;
        }

        List<Integer> quadList = new ArrayList<>(vertPos.size() * 4);

        for (int z = 1; z < nz - 1; z++) {
            for (int y = 1; y < ny - 1; y++) {
                for (int x = 0; x < nx - 1; x++) {
                    boolean s0 = solid[(z * ny + y) * nx + x];
                    boolean s1 = solid[(z * ny + y) * nx + (x + 1)];
                    if (s0 == s1) continue;
                    int v0 = cellVert[((z - 1) * cyCount + (y - 1)) * cxCount + x];
                    int v1 = cellVert[((z - 1) * cyCount + y) * cxCount + x];
                    int v2 = cellVert[(z * cyCount + y) * cxCount + x];
                    int v3 = cellVert[(z * cyCount + (y - 1)) * cxCount + x];
                    if (v0 < 0 || v1 < 0 || v2 < 0 || v3 < 0) continue;
                    if (s0) {
                        addQuad(quadList, v0, v1, v2, v3);
                    } else {
                        addQuad(quadList, v0, v3, v2, v1);
                    }
                }
            }
        }

        for (int z = 1; z < nz - 1; z++) {
            for (int y = 0; y < ny - 1; y++) {
                for (int x = 1; x < nx - 1; x++) {
                    boolean s0 = solid[(z * ny + y) * nx + x];
                    boolean s1 = solid[(z * ny + (y + 1)) * nx + x];
                    if (s0 == s1) continue;
                    int v0 = cellVert[((z - 1) * cyCount + y) * cxCount + (x - 1)];
                    int v1 = cellVert[(z * cyCount + y) * cxCount + (x - 1)];
                    int v2 = cellVert[(z * cyCount + y) * cxCount + x];
                    int v3 = cellVert[((z - 1) * cyCount + y) * cxCount + x];
                    if (v0 < 0 || v1 < 0 || v2 < 0 || v3 < 0) continue;
                    if (s0) {
                        addQuad(quadList, v0, v1, v2, v3);
                    } else {
                        addQuad(quadList, v0, v3, v2, v1);
                    }
                }
            }
        }

        for (int z = 0; z < nz - 1; z++) {
            for (int y = 1; y < ny - 1; y++) {
                for (int x = 1; x < nx - 1; x++) {
                    boolean s0 = solid[(z * ny + y) * nx + x];
                    boolean s1 = solid[((z + 1) * ny + y) * nx + x];
                    if (s0 == s1) continue;
                    int v0 = cellVert[(z * cyCount + (y - 1)) * cxCount + (x - 1)];
                    int v1 = cellVert[(z * cyCount + (y - 1)) * cxCount + x];
                    int v2 = cellVert[(z * cyCount + y) * cxCount + x];
                    int v3 = cellVert[(z * cyCount + y) * cxCount + (x - 1)];
                    if (v0 < 0 || v1 < 0 || v2 < 0 || v3 < 0) continue;
                    if (s0) {
                        addQuad(quadList, v0, v1, v2, v3);
                    } else {
                        addQuad(quadList, v0, v3, v2, v1);
                    }
                }
            }
        }

        int quadCount = quadList.size() / 4;
        if (quadCount == 0) {
            return null;
        }

        int[] quads = new int[quadList.size()];
        for (int i = 0; i < quads.length; i++) {
            quads[i] = quadList.get(i);
        }

        int vCount = vertPos.size();
        double[] vx = new double[vCount];
        double[] vy = new double[vCount];
        double[] vz = new double[vCount];
        for (int i = 0; i < vCount; i++) {
            double[] p = vertPos.get(i);
            vx[i] = p[0];
            vy[i] = p[1];
            vz[i] = p[2];
        }

        Map<Long, int[]> edgeMap = new LinkedHashMap<>(quadCount * 2);
        for (int q = 0; q < quadCount; q++) {
            int a = quads[q * 4];
            int b = quads[q * 4 + 1];
            int c = quads[q * 4 + 2];
            int d = quads[q * 4 + 3];
            registerEdge(edgeMap, a, b, q);
            registerEdge(edgeMap, b, c, q);
            registerEdge(edgeMap, c, d, q);
            registerEdge(edgeMap, d, a, q);
        }

        double[] sumX = new double[vCount];
        double[] sumY = new double[vCount];
        double[] sumZ = new double[vCount];
        int[] deg = new int[vCount];

        for (int pass = 0; pass < SMOOTH_PASSES; pass++) {
            Arrays.fill(sumX, 0.0);
            Arrays.fill(sumY, 0.0);
            Arrays.fill(sumZ, 0.0);
            Arrays.fill(deg, 0);

            for (int[] rec : edgeMap.values()) {
                int a = rec[0];
                int b = rec[1];
                sumX[a] += vx[b];
                sumY[a] += vy[b];
                sumZ[a] += vz[b];
                deg[a]++;
                sumX[b] += vx[a];
                sumY[b] += vy[a];
                sumZ[b] += vz[a];
                deg[b]++;
            }

            for (int i = 0; i < vCount; i++) {
                if (deg[i] == 0) continue;
                double invD = 1.0 / deg[i];
                vx[i] += (sumX[i] * invD - vx[i]) * SMOOTH_LAMBDA;
                vy[i] += (sumY[i] * invD - vy[i]) * SMOOTH_LAMBDA;
                vz[i] += (sumZ[i] * invD - vz[i]) * SMOOTH_LAMBDA;
            }
        }

        Vec3d[] vertices = new Vec3d[vCount];
        double cxSum = 0.0;
        double cySum = 0.0;
        double czSum = 0.0;
        double minY = Double.MAX_VALUE;
        double maxY = -Double.MAX_VALUE;
        for (int i = 0; i < vCount; i++) {
            vertices[i] = new Vec3d(vx[i], vy[i], vz[i]);
            cxSum += vx[i];
            cySum += vy[i];
            czSum += vz[i];
            if (vy[i] < minY) minY = vy[i];
            if (vy[i] > maxY) maxY = vy[i];
        }
        double invV = 1.0 / vCount;
        Vec3d center = new Vec3d(cxSum * invV, cySum * invV, czSum * invV);

        Vec3d[] quadNormals = new Vec3d[quadCount];
        for (int q = 0; q < quadCount; q++) {
            Vec3d p0 = vertices[quads[q * 4]];
            Vec3d p1 = vertices[quads[q * 4 + 1]];
            Vec3d p2 = vertices[quads[q * 4 + 2]];
            Vec3d p3 = vertices[quads[q * 4 + 3]];
            Vec3d n = p2.subtract(p0).crossProduct(p3.subtract(p1));
            double len = n.length();
            quadNormals[q] = len > 1e-8 ? n.multiply(1.0 / len) : Vec3d.ZERO;
        }

        int ec = edgeMap.size();
        int[] eV0 = new int[ec];
        int[] eV1 = new int[ec];
        int[] eQA = new int[ec];
        int[] eQB = new int[ec];
        boolean[] eCrease = new boolean[ec];

        int ei = 0;
        for (int[] rec : edgeMap.values()) {
            eV0[ei] = rec[0];
            eV1[ei] = rec[1];
            eQA[ei] = rec[2];
            eQB[ei] = rec[3];
            eCrease[ei] = rec[3] < 0 || quadNormals[rec[2]].dotProduct(quadNormals[rec[3]]) < COPLANAR_DOT;
            ei++;
        }

        return new SmokeShellMesh(
                vertices, quads, eV0, eV1, eQA, eQB, eCrease,
                center, minY, maxY, outerOwners,
                solid, originX, originY, originZ, step, nx, ny, nz
        );
    }

    private static void addQuad(List<Integer> list, int a, int b, int c, int d) {
        list.add(a);
        list.add(b);
        list.add(c);
        list.add(d);
    }

    private static void registerEdge(Map<Long, int[]> edgeMap, int v0, int v1, int quadIdx) {
        int lo = Math.min(v0, v1);
        int hi = Math.max(v0, v1);
        long key = ((long) lo << 32) | (hi & 0xFFFFFFFFL);
        int[] rec = edgeMap.get(key);
        if (rec == null) {
            edgeMap.put(key, new int[]{lo, hi, quadIdx, -1});
        } else if (rec[3] < 0) {
            rec[3] = quadIdx;
        }
    }

    private static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
