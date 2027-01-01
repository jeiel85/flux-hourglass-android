package com.flux.hourglass.sand;

/**
 * 유리 안의 모래. 알갱이 하나하나가 자리를 가진다.
 *
 * 쌓인 알갱이는 벌집 모양 칸에 하나씩 들어가고, 기댈 곳이 없어지면 떨어져 나와 날아가다가 다시 칸에 앉는다.
 * 칸을 쓰므로 쌓인 더미가 눌리거나 떨지 않고, 움직이지 않는 알갱이는 셈하지 않는다.
 * 두 방 사이로는 [release]로 센 만큼만 지나간다. 그래서 위에 남은 알갱이 수가 곧 남은 시간이다.
 *
 * 안드로이드에 기대지 않는다. tools/glass가 이 파일을 그대로 컴파일해 미리보기를 그린다.
 */
public final class SandSim {
    private static final int EMPTY = -1, WALL = -2;
    /** 가만히 있던 알갱이가 구르기 시작하는 기울기와, 구르던 알갱이가 멈추는 기울기(사인값). 둘이 달라서 더미가 쌓였다가 무너진다. */
    private static final float STAND = 0.60f, ROLL = 0.46f;
    private static final float DRAG = 0.55f;

    public final int max;
    public final float pitch;
    private final float rowH;
    private final int cols, rows;
    private final int[] grid;
    private final int[][] off = new int[2][12];
    /** 방마다 목에서 가까운 칸부터 늘어놓은 것. 0은 아래(-y), 1은 위(+y). */
    private final int[][] nearNeck = new int[2][];

    /** 그리는 자리와 빠르기(유리 단위). */
    public final float[] x, y, vx, vy;
    /** 알갱이마다 다른 값(0~1), 마지막으로 움직인 뒤 식은 정도(1=방금), 목을 지난 뒤 식은 정도(1=아직 안 지남). */
    public final float[] seed, stir, heat;
    private final int[] cell;
    private final byte[] side, run;
    private final boolean[] awake;
    private final int[] active; private int actives;
    private final int[] air; private int airs;
    private int count;
    private final int[] perSide = new int[2];

    private final float[] lean = new float[12];
    private final int[] order = new int[12];
    private float gx = 0, gy = -1, wokeX = 9, wokeY = 9;
    private float carry;
    private int rnd = 0x2545F491;
    /** 이번 걸음에서 칸에 내려앉은 알갱이 수. 소리의 세기에 쓴다. */
    public int landed;
    /** 이번 걸음에서 구른 알갱이 수. */
    public int rolled;
    public float stirFade = 1.1f, heatFade = 0.16f;

    public SandSim(int max, float pitch) {
        this.max = max; this.pitch = pitch; rowH = pitch * 0.8660254f;
        cols = (int) Math.ceil(2 * (Glass.WIDE + pitch) / pitch) + 8;
        rows = 2 * ((int) Math.ceil(Glass.END / rowH) + 4);
        grid = new int[cols * rows]; softSum = new int[grid.length]; softAll = new int[grid.length];
        x =new float[max]; y = new float[max]; vx = new float[max]; vy = new float[max];
        seed = new float[max]; stir = new float[max]; heat = new float[max];
        cell = new int[max]; side = new byte[max]; run = new byte[max]; awake = new boolean[max]; active = new int[max]; air = new int[max];
        for (int p = 0; p < 2; p++) {
            // 30도 간격의 열두 방향. 짝수는 맞닿은 칸, 홀수는 그 사이로 한 칸 건너뛴 칸.
            int e = p == 0 ? 0 : 1;
            int[] dc = {1, 1 + e, e, 0, e - 1, e - 2, -1, e - 2, e - 1, 0, e, 1 + e}, dr = {0, 1, 1, 2, 1, 1, 0, -1, -1, -2, -1, -1};
            for (int k = 0; k < 12; k++) off[p][k] = dr[k] * cols + dc[k];
        }
        int[] n = new int[2];
        for (int c = 0; c < grid.length; c++) {
            float cx = cx(c), cy = cy(c);
            boolean in = Math.abs(cy) > Glass.GATE && Math.abs(cx) < Glass.inner(cy) - pitch * 0.42f;
            grid[c] = in ? EMPTY : WALL; if (in) n[cy > 0 ? 1 : 0]++;
        }
        for (int s = 0; s < 2; s++) {
            Long[] keys = new Long[n[s]]; int i = 0;
            for (int c = 0; c < grid.length; c++) if (grid[c] == EMPTY && (cy(c) > 0) == (s == 1)) keys[i++] = ((long) (Math.hypot(cx(c), cy(c)) * 1e6) << 24) | c;
            java.util.Arrays.sort(keys);
            nearNeck[s] = new int[n[s]]; for (i = 0; i < n[s]; i++) nearNeck[s][i] = (int) (keys[i] & 0xFFFFFF);
        }
        aim(0, -1);
    }

    private int row(int c) { return c / cols; }
    private float cy(int c) { return (row(c) - rows / 2 + 0.5f) * rowH; }
    private float cx(int c) { int r = row(c); return (c - r * cols - cols / 2 + 0.5f * (r & 1)) * pitch; }
    private int cellAt(float px, float py) {
        int r = Math.round(py / rowH + rows / 2 - 0.5f); r = Math.max(2, Math.min(rows - 3, r));
        int c = Math.round(px / pitch + cols / 2 - 0.5f * (r & 1)); c = Math.max(3, Math.min(cols - 4, c));
        return r * cols + c;
    }
    private float random() { rnd ^= rnd << 13; rnd ^= rnd >>> 17; rnd ^= rnd << 5; return (rnd & 0xFFFFFF) / 16777216f; }

    public int count() { return count; }
    /** 그 방에 있는 알갱이 수. 날고 있는 것도 그 방에 든다. */
    public int countIn(int room) { return perSide[room]; }
    public int capacity(int room) { return nearNeck[room].length; }
    public int flying() { return airs; }
    public int moving() { return actives; }
    public boolean isFlying(int g) { return cell[g] < 0; }

    public void clear() { for (int g = 0; g < count; g++) if (cell[g] >= 0) grid[cell[g]] = EMPTY; count = 0; actives = 0; airs = 0; perSide[0] = perSide[1] = 0; }

    /**
     * 방 [room]에 알갱이 [n]개를 이미 쌓인 모양으로 놓는다. [cone]이 양수면 가운데가 솟은 더미, 음수면 가운데가 꺼진 웅덩이.
     * 앱을 다시 열었을 때 흐르던 모습을 바로 되살리는 데 쓴다.
     */
    public void heap(int room, int n, float cone) {
        int[] cells = nearNeck[room]; n = Math.min(n, Math.min(cells.length, max - count));
        long[] keys = new long[cells.length];
        for (int i = 0; i < cells.length; i++) {
            int c = cells[i]; float across = Math.abs(-gy * cx(c) + gx * cy(c));
            float up = -(gx * cx(c) + gy * cy(c)) + cone * across + random() * pitch * 1.2f;
            keys[i] = ((long) ((up + 4) * 1e6) << 24) | c;
        }
        java.util.Arrays.sort(keys);
        for (int i = 0, put = 0; put < n && i < keys.length; i++) {
            int c = (int) (keys[i] & 0xFFFFFF); if (grid[c] != EMPTY) continue;
            int g = birth(room); seat(g, c); x[g] = tx(g); y[g] = ty(g); heat[g] = cone > 0 ? 0.03f : 1; put++;
        }
    }

    private int birth(int room) {
        int g = count++; seed[g] = random(); stir[g] = 0; heat[g] = 1; side[g] = (byte) room; run[g] = 0; awake[g] = false; cell[g] = -1; perSide[room]++; vx[g] = vy[g] = 0;
        return g;
    }

    /** 목 위에서 알갱이 [n]개를 새로 쏟아 넣는다. 시간을 늘릴 때. */
    public void pour(int room, int n) {
        n = Math.min(n, Math.min(max - count, capacity(room) - perSide[room]));
        for (int i = 0; i < n; i++) { int g = birth(room); fly(g); spout(g, room); stir[g] = 1; }
    }

    /** 가장 높이 있는 알갱이부터 [n]개를 걷어 낸다. 시간을 줄일 때. */
    public void skim(int n) {
        for (; n > 0 && count > 0; n--) {
            int top = 0; float best = -9;
            // 모두 훑지 않고 드문드문 골라 그중 높은 것을 뺀다. 겉면이 고르게 내려간다.
            for (int i = 0; i < 90; i++) { int g = (int) (random() * count); float up = -(gx * x[g] + gy * y[g]) + (cell[g] < 0 ? 0.3f : 0); if (up > best) { best = up; top = g; } }
            remove(top);
        }
    }

    private void remove(int g) {
        if (cell[g] >= 0) { wakeAround(cell[g]); grid[cell[g]] = EMPTY; drop(active, actives, g, true); } else drop(air, airs, g, false);
        perSide[side[g]]--;
        int l = --count; if (l == g) return;
        x[g] = x[l]; y[g] = y[l]; vx[g] = vx[l]; vy[g] = vy[l]; seed[g] = seed[l]; stir[g] = stir[l]; heat[g] = heat[l]; side[g] = side[l]; run[g] = run[l]; awake[g] = awake[l]; cell[g] = cell[l];
        if (cell[g] >= 0) { grid[cell[g]] = g; if (awake[g]) swap(active, actives, l, g); } else swap(air, airs, l, g);
    }
    private void drop(int[] list, int n, int g, boolean act) {
        if (act && !awake[g]) return;
        for (int i = 0; i < n; i++) if (list[i] == g) { list[i] = list[n - 1]; if (act) { actives--; awake[g] = false; } else airs--; return; }
    }
    private static void swap(int[] list, int n, int from, int to) { for (int i = 0; i < n; i++) if (list[i] == from) { list[i] = to; return; } }

    /** 방 [from]의 알갱이 [n]개를 목으로 내보낸다. 내보낸 수를 돌려준다. [force]면 목에서 먼 것도 데려온다. */
    public int release(int from, int n, boolean force) {
        int[] cells = nearNeck[from]; int done = 0, reach = force ? cells.length : Math.min(cells.length, 900);
        for (int i = 0; i < reach && done < n; i++) {
            int g = grid[cells[i]]; if (g < 0) continue;
            unseat(g); pass(g, 1 - from); done++;
        }
        if (force) for (int i = airs - 1; i >= 0 && done < n; i--) if (side[air[i]] == from) { int g = air[i]; airs--; air[i] = air[airs]; pass(g, 1 - from); done++; }
        return done;
    }
    private void pass(int g, int to) { perSide[side[g]]--; side[g] = (byte) to; perSide[to]++; fly(g); spout(g, to); heat[g] = 0.999f; }
    private void spout(int g, int to) {
        float s = to == 0 ? -1 : 1, a = (random() + random() - 1) * 0.52f;
        x[g] = Glass.NECK * a; y[g] = s * Glass.GATE * (0.2f + 1.5f * random()); vx[g] = (random() - 0.5f) * 0.05f; vy[g] = s * (0.50f + 0.25f * random());
    }

    /** 손가락이 지나간 자리의 알갱이를 밀어낸다. */
    public void poke(float px, float py, float r, float dx, float dy) {
        int span = (int) Math.ceil(r / rowH); int mid = cellAt(px, py);
        for (int j = -span; j <= span; j++) for (int i = -span - 1; i <= span + 1; i++) {
            int c = mid + j * cols + i; if (c < 0 || c >= grid.length) continue;
            int g = grid[c]; if (g < 0) continue;
            float ax = cx(c) - px, ay = cy(c) - py, d = (float) Math.hypot(ax, ay); if (d > r || random() > 0.55f) continue;
            unseat(g); fly(g); float k = 0.9f * (1 - d / r) / Math.max(d, pitch);
            vx[g] = ax * k + dx * 0.7f + (random() - 0.5f) * 0.2f; vy[g] = ay * k + dy * 0.7f + (random() - 0.5f) * 0.2f; stir[g] = 1;
        }
        for (int i = 0; i < airs; i++) { int g = air[i]; float ax = x[g] - px, ay = y[g] - py, d = (float) Math.hypot(ax, ay); if (d < r && d > 1e-4f) { float k = 2.4f * (1 - d / r) / d; vx[g] += ax * k; vy[g] += ay * k; } }
    }

    /** 흔들렸을 때 겉면의 알갱이를 튀게 한다. [power]는 0~1. */
    public void jolt(float power) {
        for (int g = 0; g < count; g++) {
            int c = cell[g]; if (c < 0 || random() > power) continue;
            int p = row(c) & 1; if (grid[c + off[p][(order[0] + 6) % 12]] != EMPTY) continue;
            unseat(g); fly(g); vx[g] = -gx * power * 0.9f * random() + (random() - 0.5f) * 0.5f * power; vy[g] = -gy * power * 0.9f * random() + (random() - 0.5f) * 0.5f * power;
        }
    }

    private void aim(float ax, float ay) {
        gx = ax; gy = ay; float a = (float) Math.atan2(ay, ax);
        for (int k = 0; k < 12; k++) { lean[k] = (float) Math.cos(k * Math.PI / 6 - a); order[k] = k; }
        for (int i = 1; i < 12; i++) { int k = order[i], j = i - 1; while (j >= 0 && lean[order[j]] < lean[k]) { order[j + 1] = order[j]; j--; } order[j + 1] = k; }
    }

    /** 시간을 [dt]초 흘린다. (ax, ay)는 유리를 기준으로 본 아래쪽, [pull]은 끌어당기는 세기(1이 보통). */
    public void step(float dt, float ax, float ay, float pull) {
        landed = 0; rolled = 0;
        float len = (float) Math.hypot(ax, ay); if (len > 1e-4f) { ax /= len; ay /= len; if (ax * gx + ay * gy < 0.99999f) aim(ax, ay); }
        if (gx * wokeX + gy * wokeY < 0.9996f) { wokeX = gx; wokeY = gy; wakeSurface(); }
        float f = (float) Math.exp(-dt * stirFade), h = (float) Math.exp(-dt * heatFade);
        for (int g = 0; g < count; g++) { stir[g] *= f; if (heat[g] < 1f) heat[g] *= h; }
        carry += dt * 190 * Math.min(1.5f, 0.4f + 0.6f * pull); int n = (int) carry; carry -= n; n = Math.min(n, 14);
        for (int i = 0; i < n; i++) settleStep();
        fall(dt, 5.2f * pull);
        // 칸 사이를 뛰지 않고 미끄러지듯 따라가게 한다.
        float k = 1 - (float) Math.exp(-dt * 26), reach = pitch * 2.2f;
        for (int i = 0; i < count; i++) {
            if (cell[i] < 0) continue;
            float dx = tx(i) - x[i], dy = ty(i) - y[i]; if (dx * dx + dy * dy < 1e-10f) { vx[i] = vy[i] = 0; continue; }
            float d = (float) Math.sqrt(dx * dx + dy * dy), m = d > reach ? 1 - reach / d * (1 - k) : k;
            x[i] += dx * m; y[i] += dy * m; vx[i] = dx * m / dt; vy[i] = dy * m / dt;
        }
    }

    private float tx(int g) { float s = seed[g] * 97.13f; return cx(cell[g]) + (s - (float) Math.floor(s) - 0.5f) * pitch * 0.62f; }
    private float ty(int g) { float s = seed[g] * 411.7f; return cy(cell[g]) + (s - (float) Math.floor(s) - 0.5f) * pitch * 0.62f; }

    private void wakeSurface() {
        for (int g = 0; g < count; g++) {
            int c = cell[g]; if (c < 0 || awake[g]) continue; int[] o = off[row(c) & 1];
            for (int k = 0; k < 12; k++) if (grid[c + o[k]] == EMPTY) { wake(g); break; }
        }
    }
    private void wake(int g) { if (!awake[g]) { awake[g] = true; active[actives++] = g; run[g] = 0; } }
    private void wakeAround(int c) { int[] o = off[row(c) & 1]; for (int k = 0; k < 12; k++) { int g = grid[c + o[k]]; if (g >= 0) wake(g); } }
    private void seat(int g, int c) { cell[g] = c; grid[c] = g; }
    private void unseat(int g) { int c = cell[g]; grid[c] = EMPTY; cell[g] = -1; if (awake[g]) { awake[g] = false; for (int i = 0; i < actives; i++) if (active[i] == g) { active[i] = active[--actives]; break; } } wakeAround(c); }
    private void fly(int g) { cell[g] = -1; air[airs++] = g; }

    private void settleStep() {
        int d0 = order[0], d1 = order[1], d2 = order[2];
        for (int i = actives - 1; i >= 0; i--) {
            if (i >= actives) continue;
            int g = active[i], c = cell[g], p = row(c) & 1; int[] o = off[p];
            // 아래가 훤히 비었으면 떨어져 나온다.
            int a = c + o[d0];
            if (grid[a] == EMPTY && grid[c + o[d1]] == EMPTY && grid[c + o[d2]] == EMPTY && grid[a + off[row(a) & 1][d0]] == EMPTY && random() < 0.6f) {
                grid[c] = EMPTY; cell[g] = -1; awake[g] = false; active[i] = active[--actives]; wakeAround(c); fly(g);
                vx[g] = gx * 0.12f + (random() - 0.5f) * 0.08f; vy[g] = gy * 0.12f + (random() - 0.5f) * 0.08f; stir[g] = 1; continue;
            }
            boolean going = run[g] > 0;
            if (random() > (going ? 0.45f + 0.10f * run[g] : 0.55f)) continue;
            int best = -1; float score = 0;
            for (int j = 0; j < 6; j++) {
                int k = order[j]; float l = lean[k]; if (l < ROLL) break;
                int n = c + o[k]; if (grid[n] != EMPTY) continue;
                if ((k & 1) == 1 && grid[c + o[k - 1]] != EMPTY && grid[c + o[(k + 1) % 12]] != EMPTY) continue;
                if (l < STAND && !going) { int[] q = off[row(n) & 1]; if (grid[n + q[d0]] != EMPTY && grid[n + q[d1]] != EMPTY) continue; }
                float s = l + random() * 0.30f; if (s > score) { score = s; best = n; }
            }
            if (best >= 0) {
                grid[c] = EMPTY; seat(g, best); wakeAround(c); run[g] = (byte) Math.min(5, Math.max(0, run[g]) + 1); rolled++; stir[g] = Math.min(1f, stir[g] + 0.12f);
            } else if (--run[g] < -5) { run[g] = 0; awake[g] = false; active[i] = active[--actives]; }
            else if (run[g] > 1) run[g] = 1;
        }
    }

    private void fall(float dt, float pull) {
        float slow = (float) Math.exp(-dt * DRAG), gap = pitch * 0.5f;
        for (int i = airs - 1; i >= 0; i--) {
            int g = air[i]; float u = (vx[g] + gx * pull * dt) * slow, v = (vy[g] + gy * pull * dt) * slow, px = x[g], py = y[g];
            float far = (float) Math.hypot(u, v) * dt; int n = Math.min(24, 1 + (int) (far / (pitch * 0.8f))); float h = dt / n, s = side[g] == 0 ? -1 : 1; int sit = -1;
            stir[g] = 1;
            for (int j = 0; j < n; j++) {
                float ox = px, oy = py; px += u * h; py += v * h;
                // 목은 센 것만 지나간다. 되돌아가려는 알갱이는 막는다.
                if (py * s < Glass.GATE * 0.2f) { py = s * Glass.GATE * 0.2f; if (v * s < 0) v = -v * 0.2f; if (Math.hypot(u, v) < 0.25f) { int c = free(px, s * Glass.GATE * 1.6f, side[g]); if (c >= 0) { sit = c; break; } } }
                if (py * s > Glass.END - gap * 1.5f) { py = s * (Glass.END - gap * 1.5f); if (v * s > 0) { v = -v * 0.25f; u *= 0.7f; } }
                float room = Glass.inner(py) - gap; if (room < 0) room = 0;
                if (Math.abs(px) > room) {
                    float w = px > 0 ? 1 : -1, sl = Glass.slope(py), nl = (float) Math.sqrt(1 + sl * sl), nx = w / nl, ny = -sl / nl, dot = u * nx + v * ny;
                    px = w * room; if (dot > 0) { u -= 1.28f * dot * nx; v -= 1.28f * dot * ny; u *= 0.94f; v *= 0.94f; }
                    if (Math.hypot(u, v) < 0.16f) { int c = free(px, py, side[g]); if (c >= 0) { sit = c; break; } }
                }
                int c = cellAt(px, py), held = grid[c];
                if (held >= 0) {
                    float speed = (float) Math.hypot(u, v);
                    if (speed > 0.7f && random() < 0.30f) {
                        float nx = ox - cx(c) + (random() - 0.5f) * pitch, ny = oy - cy(c) + (random() - 0.5f) * pitch, l = (float) Math.hypot(nx, ny) + 1e-6f, e = speed * (0.10f + 0.20f * random());
                        u = nx / l * e + u * 0.10f; v = ny / l * e + v * 0.10f; px = ox; py = oy;
                    } else { c = free(ox, oy, side[g]); if (c >= 0) { sit = c; if (!awake[held]) wake(held); if (run[held] <= 0 && random() < 0.5f) run[held] = 1; break; } px = ox - gx * pitch; py = oy - gy * pitch; u *= 0.3f; v *= 0.3f; }
                }
            }
            x[g] = px; y[g] = py; vx[g] = u; vy[g] = v;
            if (sit >= 0) { air[i] = air[--airs]; seat(g, sit); wake(g); run[g] = 2; landed++; }
        }
    }

    /** (px, py)에서 가장 가까운 빈칸. 같은 방에서만 찾는다. */
    private int free(float px, float py, int room) {
        int c = cellAt(px, py); if (ok(c, room)) return c;
        int[] o = off[row(c) & 1]; int best = -1; float near = 9;
        for (int k = 0; k < 12; k++) { int n = c + o[k]; if (ok(n, room)) { float d = (float) Math.hypot(cx(n) - px, cy(n) - py) + lean[k] * pitch * 0.4f; if (d < near) { near = d; best = n; } } }
        if (best >= 0) return best;
        for (int k = 0; k < 12; k++) { int m = c + o[k]; if (m < 2 * cols + 2 || m >= grid.length - 2 * cols - 2) continue; int[] q = off[row(m) & 1]; for (int l = 0; l < 12; l++) { int n = m + q[l]; if (ok(n, room)) { float d = (float) Math.hypot(cx(n) - px, cy(n) - py); if (d < near) { near = d; best = n; } } } }
        return best;
    }
    private boolean ok(int c, int room) { return c >= 0 && c < grid.length && grid[c] == EMPTY && (cy(c) > 0) == (room == 1); }

    // ---- 그리는 쪽에 넘기는 것 ----

    /** 알갱이 하나에 실수 여덟: 자리 둘, 빠르기 둘, 씨앗, 움직인 정도, 식은 정도, 겉면에서의 깊이(0 겉, 1 속, 2 나는 중). */
    public static final int STRIDE = 8;
    /** 겉면 알갱이 하나에 실수 여덟: 자리 둘, 겉면이 바라보는 쪽 둘, 씨앗, 움직인 정도, 식은 정도, 깊이. */
    public int pack(float[] out) {
        for (int g = 0, i = 0; g < count; g++) {
            out[i++] = x[g]; out[i++] = y[g]; out[i++] = vx[g]; out[i++] = vy[g]; out[i++] = seed[g]; out[i++] = stir[g]; out[i++] = heat[g]; out[i++] = cell[g] < 0 ? 2 : 1;
        }
        return count;
    }

    /** 공기와 맞닿은 켜만 모은다. 이것을 축 둘레로 돌려 둥근 더미의 겉면을 그린다. */
    public int packSurface(float[] out, int layers) {
        int up = (order[0] + 6) % 12, up2 = (order[1] + 6) % 12, n = 0;
        for (int g = 0; g < count && (n + 1) * STRIDE <= out.length; g++) {
            int c = cell[g]; if (c < 0) continue; int deep = -1, at = c;
            for (int k = 0; k < layers; k++) { at += off[row(at) & 1][(k & 1) == 0 ? up : up2]; int w = grid[at]; if (w == EMPTY) { deep = k; break; } if (w == WALL) break; }
            if (deep < 0) continue;
            float nx = 0, ny = 0; int span = 6;
            for (int j = -span; j <= span; j += 2) for (int i = -span; i <= span; i += 2) { int q = c + j * cols + i; if (q < 0 || q >= grid.length) continue; int w = grid[q]; if (w == EMPTY) { nx += i; ny += j * 0.866f; } else if (w >= 0) { nx -= i; ny -= j * 0.866f; } }
            float l = (float) Math.hypot(nx, ny); if (l < 1e-3f) { nx = -gx; ny = -gy; } else { nx = nx / l * 0.7f - gx * 0.3f; ny = ny / l * 0.7f - gy * 0.3f; }
            int o = n * STRIDE; out[o] = x[g]; out[o + 1] = y[g]; out[o + 2] = nx; out[o + 3] = ny; out[o + 4] = seed[g]; out[o + 5] = stir[g]; out[o + 6] = heat[g]; out[o + 7] = deep / (float) layers; n++;
        }
        return n;
    }

    public int densityWidth() { return cols; }
    public int densityHeight() { return rows; }
    private static final int[] SOFT = {1, 2, 3, 2, 1};
    private final int[] softSum, softAll;
    /** 칸이 찬 정도를 부드럽게 뭉개 0~255로 옮긴다. 벽은 셈에서 빼고 이웃 값으로 메워 유리 가까이가 비어 보이지 않게 한다. */
    public void density(byte[] out) {
        for (int c = 2; c < grid.length - 2; c++) {
            int sum = 0, all = 0;
            for (int k = -2; k <= 2; k++) { int w = grid[c + k]; if (w == WALL) continue; all += SOFT[k + 2]; if (w >= 0) sum += SOFT[k + 2]; }
            softSum[c] = sum; softAll[c] = all;
        }
        for (int c = 2 * cols; c < grid.length - 2 * cols; c++) {
            int sum = 0, all = 0;
            for (int k = -2; k <= 2; k++) { sum += softSum[c + k * cols] * SOFT[k + 2]; all += softAll[c + k * cols] * SOFT[k + 2]; }
            out[c] = (byte) (all == 0 ? 0 : 255 * sum / all);
        }
    }
}
