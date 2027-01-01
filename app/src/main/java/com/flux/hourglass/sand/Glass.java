package com.flux.hourglass.sand;

/**
 * 유리의 생김새. 목의 한가운데가 (0, 0)이고 y는 유리의 축을 따라 -1에서 1까지다.
 * assets/glass/common.glsl의 inner()·outer()와 같은 식이다. 한쪽을 고치면 다른 쪽도 고친다.
 */
public final class Glass {
    private Glass() {}

    /** 안쪽 빈 곳의 가장 넓은 반지름, 그 자리, 안쪽이 끝나는 자리, 목의 반지름, 목의 반길이. */
    public static final float WIDE = 0.398f, BELLY = 0.530f, END = 0.938f, NECK = 0.0165f, GATE = 0.020f;

    /** 안쪽 반지름. 끝을 넘으면 0. */
    public static float inner(float y) {
        float t = Math.abs(y);
        if (t >= END) return 0f;
        if (t < BELLY) {
            double u = t / BELLY;
            return (float) (NECK + (WIDE - NECK) * Math.pow(Math.sin(Math.PI / 2 * Math.pow(u, 1.12)), 1.42));
        }
        double u = (t - BELLY) / (END - BELLY);
        return (float) (WIDE * Math.pow(1 - Math.pow(u, 2.08), 0.5));
    }

    /** 안쪽 반지름이 y를 따라 변하는 정도. */
    public static float slope(float y) {
        float h = 0.002f;
        return (inner(y + h) - inner(y - h)) / (2 * h);
    }
}
