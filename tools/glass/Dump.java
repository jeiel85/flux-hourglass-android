import com.flux.hourglass.sand.Glass;
import com.flux.hourglass.sand.SandSim;
import java.io.*;
import java.nio.*;
import java.util.*;

/**
 * 모래를 실제로 흘려 본 뒤 그 순간을 파일로 남긴다. preview.py가 부른다.
 * 쓰는 법: java Dump.java 나올파일 n:20000,left:0.6,rate:160,run:3,tilt:0,to:0,ease:0.6
 *   left 위에 남은 비율, rate 초마다 지나가는 수, run 흘려 볼 시간(초), tilt 처음 기울기(도), to 나중 기울기, ease 기울이는 데 걸리는 시간
 */
public final class Dump {
    public static void main(String[] a) throws IOException {
        Map<String, Float> o = new HashMap<>();
        if (a.length > 1) for (String kv : a[1].split(",")) { String[] p = kv.split(":"); try { o.put(p[0], Float.parseFloat(p[1])); } catch (NumberFormatException e) { /* 그리는 쪽에서 쓰는 글자 값 */ } }
        int n = (int) (float) o.getOrDefault("n", 20000f); float pitch = o.getOrDefault("pitch", 0.00465f);
        float left = o.getOrDefault("left", 0.6f), rate = o.getOrDefault("rate", 160f), run = o.getOrDefault("run", 3f);
        float tilt = o.getOrDefault("tilt", 0f), to = o.getOrDefault("to", tilt), ease = o.getOrDefault("ease", 0.6f);
        SandSim s = new SandSim(n, pitch);
        int top = Math.round(n * left);
        s.step(1e-4f, (float) Math.sin(Math.toRadians(tilt)), -(float) Math.cos(Math.toRadians(tilt)), 1);
        s.heap(1, top, -0.42f); s.heap(0, n - top, 0.52f);
        int put = s.count(); float owe = 0; long t0 = System.nanoTime(); double worst = 0; int frames = Math.round(run * 60), missed = 0;
        for (int f = 0; f < frames; f++) {
            float k = Math.min(1, f / 60f / ease); k = k * k * (3 - 2 * k); double d = Math.toRadians(tilt + (to - tilt) * k);
            owe += rate / 60; int want = (int) owe; owe -= want; int got = s.release(1, Math.min(want, s.countIn(1)), false); missed += want - got;
            long b = System.nanoTime(); s.step(1 / 60f, (float) Math.sin(d), -(float) Math.cos(d), 1); worst = Math.max(worst, (System.nanoTime() - b) / 1e6);
        }
        double ms = frames == 0 ? 0 : (System.nanoTime() - t0) / 1e6 / frames;
        // 벽 밖으로 나간 알갱이와 같은 자리에 겹친 알갱이가 없어야 한다.
        int out = 0; for (int g = 0; g < s.count(); g++) if (Math.abs(s.x[g]) > Glass.inner(s.y[g]) + pitch || Math.abs(s.y[g]) > Glass.END) out++;
        System.err.printf(Locale.ROOT, "칸 %d/%d 알갱이 %d(넣으려던 %d) 위 %d 아래 %d 나는 중 %d 깨어 있음 %d 밖 %d 밀린 것 %d, 평균 %.2fms 최대 %.1fms%n", s.capacity(0), s.capacity(1), put, n, s.countIn(1), s.countIn(0), s.flying(), s.moving(), out, missed, ms, worst);
        float[] all = new float[s.count() * SandSim.STRIDE], skin = new float[12000 * SandSim.STRIDE]; s.pack(all); int m = s.packSurface(skin, 5);
        byte[] dens = new byte[s.densityWidth() * s.densityHeight()]; s.density(dens); float[] tops = new float[2 * SandSim.TOPS]; s.tops(tops); double d = Math.toRadians(frames == 0 ? tilt : to);
        ByteBuffer b = ByteBuffer.allocate(24 + tops.length * 4 + all.length * 4 + m * SandSim.STRIDE * 4 + dens.length).order(ByteOrder.LITTLE_ENDIAN);
        b.putInt(s.count()).putInt(m).putInt(s.densityWidth()).putInt(s.densityHeight()).putFloat(pitch).putFloat((float) d); for (float v : tops) b.putFloat(v);
        for (float v : all) b.putFloat(v); for (int i = 0; i < m * SandSim.STRIDE; i++) b.putFloat(skin[i]); b.put(dens);
        try (FileOutputStream f = new FileOutputStream(a[0])) { f.write(b.array()); }
    }
}
