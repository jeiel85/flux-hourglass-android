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
    /** 여러 칸에 걸친 비탈이 버티는 기울기와 흐르다 멈추는 기울기(탄젠트). 32도와 25도. */
    private static final float REST = 0.62f, FLOW = 0.47f;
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
    /** 칸 한가운데에서 비켜 앉는 거리. 씨앗에서 한 번만 셈해 둔다. 알갱이가 벌집무늬로 늘어서 보이지 않게 한다. */
    private final float[] offX, offY;
    private final int[] cell;
    private final byte[] side, run;
    private final boolean[] awake;
    /** 깨어 있는 것과 나는 것의 명단, 그리고 알갱이가 명단의 몇째에 있는지. 뺄 때 뒤지지 않으려고 적어 둔다. */
    private final int[] slot;
    private final int[] active; private int actives;
    private final int[] air; private int airs;
    private int count;
    private final int[] perSide = new int[2];

    private final float[] lean = new float[12];
    private final int[] order = new int[12];
    private float gx = 0, gy = -1, wokeX = 0, wokeY = 0;
    private float carry, since; private boolean slump, flowed;
    private int rnd = 0x2545F491;
    /** 이번 걸음에서 칸에 내려앉은 알갱이 수. 소리의 세기에 쓴다. */
    public int landed;
    /** 이번 걸음에서 구른 알갱이 수. */
    public int rolled;
    public float stirFade = 1.1f, heatFade = 0.16f;
    /** 식은 알갱이가 다시 달아오르는 방. 0이나 1, 둘 다면 BOTH, 없으면 NEITHER. */
    public static final int BOTH = 2, NEITHER = -1;
    public int warm = NEITHER;
    /** 칸이 바뀐 횟수. 그리는 쪽이 칸 그림과 겉면을 다시 잴지 정하고 0으로 되돌린다. */
    public int changed;

    public SandSim(int max, float pitch) {
        this.max = max; this.pitch = pitch; rowH = pitch * 0.8660254f;
        cols = (int) Math.ceil(2 * (Glass.WIDE + pitch) / pitch) + 8;
        rows = 2 * ((int) Math.ceil(Glass.END / rowH) + 4);
        grid = new int[cols * rows]; softSum = new int[grid.length]; softAll = new int[grid.length];
        x = new float[max]; y = new float[max]; vx = new float[max]; vy = new float[max];
        offX = new float[max]; offY = new float[max]; seed = new float[max]; stir = new float[max]; heat = new float[max];
        cell = new int[max]; side = new byte[max]; run = new byte[max]; awake = new boolean[max]; slot = new int[max]; active = new int[max]; air = new int[max];
        for (int p = 0; p < 2; p++) {
            // 30도 간격의 열두 방향. 짝수는 맞닿은 칸, 홀수는 그 사이로 한 칸 건너뛴 칸.
            int e = p == 0 ? 0 : 1;
            int[] dc = {1, 1 + e, e, 0, e - 1, e - 2, -1, e - 2, e - 1, 0, e, 1 + e}, dr = {0, 1, 1, 2, 1, 1, 0, -1, -1, -2, -1, -1};
            for (int k = 0; k < 12; k++) off[p][k] = dr[k] * cols + dc[k];
        }
        int[] n = new int[2];
        for (int c = 0; c < grid.length; c++) {
            float cx = cx(c), cy = cy(c);
            boolean in = Math.abs(cy) > Glass.GATE && Math.abs(cx) < Math.min(Glass.inner(cy), Glass.inner(Math.abs(cy) + pitch * 0.4f)) - pitch * 0.42f;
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
    /** 알갱이가 있는 방. 0은 아래(-y), 1은 위(+y). */
    public int roomOf(int g) { return side[g]; }
    public int capacity(int room) { return nearNeck[room].length; }
    public int flying() { return airs; }
    public int moving() { return actives; }
    public boolean isFlying(int g) { return cell[g] < 0; }

    public void clear() { changed += 1000; for (int g = 0; g < count; g++) if (cell[g] >= 0) grid[cell[g]] = EMPTY; count = 0; actives = 0; airs = 0; perSide[0] = perSide[1] = 0; }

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
        int g = count++; seed[g] = random(); offX[g] = offset(seed[g] * 97.13f); offY[g] = offset(seed[g] * 411.7f); stir[g] = 0; heat[g] = 1; side[g] = (byte) room; run[g] = 0; awake[g] = false; cell[g] = -1; perSide[room]++; vx[g] = vy[g] = 0;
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
        unlist(g); if (cell[g] >= 0) { wakeAround(cell[g]); grid[cell[g]] = EMPTY; }
        perSide[side[g]]--; changed++;
        int l = --count; if (l == g) return;
        x[g] = x[l]; y[g] = y[l]; vx[g] = vx[l]; vy[g] = vy[l]; seed[g] = seed[l]; offX[g] = offX[l]; offY[g] = offY[l]; stir[g] = stir[l]; heat[g] = heat[l]; side[g] = side[l]; run[g] = run[l]; awake[g] = awake[l]; cell[g] = cell[l];
        slot[g] = slot[l];
        if (cell[g] >= 0) { grid[cell[g]] = g; if (awake[g]) active[slot[g]] = g; } else air[slot[g]] = g;
    }
    /** 들어 있는 명단에서 뺀다. 맨 끝의 것이 빈자리를 메운다. */
    private void unlist(int g) {
        int s = slot[g];
        if (cell[g] < 0) { int m = air[--airs]; air[s] = m; slot[m] = s; }
        else if (awake[g]) { awake[g] = false; int m = active[--actives]; active[s] = m; slot[m] = s; }
    }

    /** 방 [from]의 알갱이 [n]개를 목으로 내보낸다. 내보낸 수를 돌려준다. [force]면 목에서 먼 것도 데려온다. */
    public int release(int from, int n, boolean force) {
        int[] cells = nearNeck[from]; int done = 0, reach = force ? cells.length : Math.min(cells.length, 900);
        for (int i = 0; i < reach && done < n; i++) {
            int g = grid[cells[i]]; if (g < 0) continue;
            unseat(g); pass(g, 1 - from); done++;
        }
        if (force) for (int i = airs - 1; i >= 0 && done < n; i--) if (side[air[i]] == from) { int g = air[i]; unlist(g); pass(g, 1 - from); done++; }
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

    private void aim(float ax, float ay) { changed += 1000;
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
        for (int g = 0; g < count; g++) {
            stir[g] *= f; if (heat[g] >= 1f) continue;
            // 달아오르다 저마다 다른 때에 본래 빛으로 넘어간다. 한꺼번에 켜지지 않고 번지듯 살아난다.
            if (warm == BOTH || warm == side[g]) { heat[g] += dt * 0.5f; if (heat[g] > 0.30f + 0.55f * seed[g]) heat[g] = 1f; } else heat[g] *= h;
        }
        // 크게 무너지는 동안에는 더 자주 셈한다. 평소에는 가늘게 흐를 뿐이라 적게 셈해도 된다.
        carry += dt * (slump ? 1400 : 190) * Math.min(1.5f, 0.4f + 0.6f * pull); int n = (int) carry; carry -= n; n = Math.min(n, 24);
        for (int i = 0; i < n; i++) settleStep();
        slump = n > 0 && rolled > n * (slump ? 8 : 24);
        // 아래쪽이 흘러내리면 멀리 위에서 잠든 알갱이 밑도 가팔라진다. 흐른 뒤에는 겉면을 한 번 더 깨워 본다.
        since += dt; if (rolled > 0) flowed = true;
        if (flowed && since > (actives == 0 ? 0.1f : 1f)) { flowed = false; since = 0; wakeSurface(); }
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

    private float offset(float s) { return (s - (float) Math.floor(s) - 0.5f) * pitch * 0.62f; }
    private float tx(int g) { return cx(cell[g]) + offX[g]; }
    private float ty(int g) { return cy(cell[g]) + offY[g]; }

    private void wakeSurface() {
        for (int g = 0; g < count; g++) {
            int c = cell[g]; if (c < 0 || awake[g]) continue; int[] o = off[row(c) & 1];
            for (int k = 0; k < 12; k++) if (grid[c + o[k]] == EMPTY) { wake(g); break; }
        }
    }
    private void wake(int g) { if (!awake[g]) { awake[g] = true; slot[g] = actives; active[actives++] = g; run[g] = 0; } }
    private void wakeAround(int c) { int[] o = off[row(c) & 1]; for (int k = 0; k < 12; k++) { int g = grid[c + o[k]]; if (g >= 0) wake(g); } }
    private void seat(int g, int c) { cell[g] = c; grid[c] = g; changed++; }
    private void unseat(int g) { int c = cell[g]; unlist(g); grid[c] = EMPTY; cell[g] = -1; changed++; wakeAround(c); }
    private void fly(int g) { cell[g] = -1; slot[g] = airs; air[airs++] = g; }

    private void settleStep() {
        int d0 = order[0], d1 = order[1], d2 = order[2];
        for (int i = actives - 1; i >= 0; i--) {
            if (i >= actives) continue;
            int g = active[i], c = cell[g], p = row(c) & 1; int[] o = off[p];
            // 아래가 훤히 비었으면 떨어져 나온다.
            int a = c + o[d0];
            if (grid[a] == EMPTY && grid[c + o[d1]] == EMPTY && grid[c + o[d2]] == EMPTY && grid[a + off[row(a) & 1][d0]] == EMPTY && random() < 0.6f) {
                unseat(g); fly(g);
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
            if (best < 0) best = slide(g, c, going ? 4 + (int) (random() * 11) : 3 + (int) (random() * 4), random() < 0.5f ? 1 : -1, going);
            // 잠들기 전에는 너비를 바꿔 가며 양쪽을 다 본다. 운 나쁘게 놓친 비탈이 가파른 채로 굳지 않게.
            if (best < 0 && run[g] <= -5) for (int n = 3; best < 0 && n <= 15; n += n < 6 ? 1 : 3) { best = slide(g, c, n, 1, false); if (best < 0) best = slide(g, c, n, -1, false); }
            if (best >= 0) {
                grid[c] = EMPTY; seat(g, best); wakeAround(c); run[g] = (byte) Math.min(5, Math.max(0, run[g]) + 1); rolled++; stir[g] = Math.min(1f, stir[g] + 0.12f);
            } else if (--run[g] < -5) { run[g] = 0; unlist(g); }
            else if (run[g] > 1) run[g] = 1;
        }
    }

    /**
     * [n]칸 옆([w]가 1이나 -1)까지 내다보고, 그 사이가 가파르면 내려앉을 칸을 고른다. 없으면 -1.
     * 이웃 칸만 보면 비탈이 벌집의 방향(30도 간격)에만 맞춰져, 기울여도 더미가 걸려서 무너지지 않는다.
     */
    private int slide(int g, int c, int n, int w, boolean going) {
        int best = -1; float ax = -gy * w * pitch, ay = gx * w * pitch, x0 = cx(c), y0 = cy(c);
        for (int j = 1; j <= n; j++) if (grid[cellAt(x0 + ax * j, y0 + ay * j)] != EMPTY) return -1;
        float x1 = x0 + ax * n, y1 = y0 + ay * n, far = n * pitch * 2.5f;
        for (float d = rowH * 0.5f; d < far; d += rowH * 0.5f) { int q = cellAt(x1 + gx * d, y1 + gy * d); if (!ok(q, side[g])) break; best = q; }
        return best >= 0 && (cx(best) - x0) * gx + (cy(best) - y0) * gy > n * pitch * (going ? FLOW : REST) ? best : -1;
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
                if (py * s > Glass.END - gap * 1.5f) { py = s * (Glass.END - gap * 1.5f); if (v * s > 0) { v = -v * 0.25f; u *= 0.7f; } if (Math.hypot(u, v) < 0.16f) { int c = free(px, py, side[g]); if (c >= 0) { sit = c; break; } } }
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
            if (sit >= 0) { unlist(g); seat(g, sit); wake(g); run[g] = 2; landed++; }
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
    /** 겉면 알갱이 하나에 실수 여덟: 자리 둘, 빠르기 둘, 씨앗, 움직인 정도, 식은 정도, 깊이. */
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
            int o = n * STRIDE; out[o] = x[g]; out[o + 1] = y[g]; out[o + 2] = vx[g]; out[o + 3] = vy[g]; out[o + 4] = seed[g]; out[o + 5] = stir[g]; out[o + 6] = heat[g]; out[o + 7] = deep / (float) layers; n++;
        }
        return n;
    }

    /** 겉면 높이 그림의 너비와, 그 그림이 담는 범위(방 한가운데에서 양옆으로, 유리 단위). */
    public static final int TOPS = 128; public static final float SPAN = 0.56f;
    private final boolean[] known = new boolean[TOPS];
    /**
     * 방마다 모래 겉면의 높이를 잰다. 중력의 반대쪽을 위로 놓고, 방 한가운데(0, ±BELLY)에서 옆으로 떨어진 거리마다 하나씩.
     * 그리는 쪽은 이것을 축 둘레로 이어 둥근 더미나 기운 겉면을 만든다.
     * 모래가 없는 데는 겉면을 그 기울기대로 늘여 둔다. 둘레로 이을 때 한쪽에만 모래가 있어도 겉면이 끊기지 않는다.
     */
    public void tops(float[] out) {
        for (int room = 0; room < 2; room++) {
            float my = room == 0 ? -Glass.BELLY : Glass.BELLY, drop = rowH * 0.6f; int base = room * TOPS, from = -1, to = -1;
            for (int i = 0; i < TOPS; i++) {
                float a = ((i + 0.5f) / TOPS * 2 - 1) * SPAN, bx = -gy * a, by = my + gx * a; known[i] = false;
                for (float h = SPAN; h > -SPAN; h -= drop) {
                    float px = bx - gx * h, py = by - gy * h; if ((py > 0) != (room == 1) || Math.abs(px) > Glass.WIDE + pitch) continue;
                    if (grid[cellAt(px, py)] >= 0) { out[base + i] = h + drop * 0.5f; known[i] = true; if (from < 0) from = i; to = i; break; }
                }
            }
            if (from < 0) { java.util.Arrays.fill(out, base, base + TOPS, -9f); continue; }
            for (int i = from + 1, last = from; i <= to; i++) if (known[i]) { for (int k = last + 1; k < i; k++) out[base + k] = out[base + last] + (out[base + i] - out[base + last]) * (k - last) / (i - last); last = i; }
            for (int pass = 0; pass < 2; pass++) { float before = out[base + from]; for (int i = from + 1; i < to; i++) { float v = out[base + i]; out[base + i] = (before + 2 * v + out[base + i + 1]) * 0.25f; before = v; } }
            // 유리에 닿는 끝 두어 칸은 들쭉날쭉해서 빼고, 겉면 전체의 기울기를 잰다.
            int l = Math.min(from + 2, to), r = Math.max(to - 2, l); float lean = r - l < 6 ? 0 : (out[base + r] - out[base + l]) / (r - l);
            for (int i = l - 1; i >= 0; i--) out[base + i] = out[base + i + 1] - lean;
            for (int i = r + 1; i < TOPS; i++) out[base + i] = out[base + i - 1] + lean;
        }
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
