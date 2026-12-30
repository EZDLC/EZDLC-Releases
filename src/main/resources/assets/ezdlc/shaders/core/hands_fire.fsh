#version 330

in vec2 texCoord;
out vec4 fragColor;

uniform sampler2D SmokeSampler;
uniform sampler2D MaskSampler;

layout(std140) uniform FireData {
    vec4 fireColor1;
    vec4 fireColor2;
    vec4 params1;
    vec4 params2;
};

float hash(vec2 p) {
    p = fract(p * vec2(123.34, 345.45));
    p += dot(p, p + 34.345);
    return fract(p.x * p.y);
}

float noise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);

    float a = hash(i);
    float b = hash(i + vec2(1.0, 0.0));
    float c = hash(i + vec2(0.0, 1.0));
    float d = hash(i + vec2(1.0, 1.0));

    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}

float fbm(vec2 p) {
    float value = 0.0;
    float amplitude = 0.5;
    for (int i = 0; i < 4; i++) {
        value += noise(p) * amplitude;
        p = p * 2.02 + vec2(8.4, 5.7);
        amplitude *= 0.5;
    }
    return value;
}

float ridged(vec2 p) {
    float value = 0.0;
    float amplitude = 0.55;
    for (int i = 0; i < 4; i++) {
        float r = 1.0 - abs(noise(p) * 2.0 - 1.0);
        value += r * amplitude;
        p = p * 2.18 + vec2(3.1, 9.2);
        amplitude *= 0.52;
    }
    return value;
}

void main() {
    vec2 uv = texCoord;
    vec3 color = fireColor1.rgb;
    vec3 color2 = fireColor2.rgb;
    float time = params1.x;
    float height = params1.y;
    float speed = params1.z;
    float intensity = params1.w;
    float windStrength = params2.x;
    float waveStrength = params2.y;
    vec2 camOffset = params2.zw;

    float t = time * max(speed, 0.001);
    vec2 flow = uv * 2.5;
    vec2 drift = vec2(t * 0.35, -t * 0.25);

    bool hasWind = windStrength > 0.001;
    bool hasWave = waveStrength > 0.001;

    float wind = hasWind ? (sin(time * 1.8) * 0.8 + sin(time * 0.9 + 1.5) * 0.6) * windStrength : 0.0;
    float gust = hasWind ? (noise(vec2(uv.x * 3.5, uv.y * 3.5 - time * speed * 1.2)) - 0.5) * windStrength : 0.0;

    float warpX = hasWave ? noise(flow * 0.85 + drift * 0.85 + vec2(0.0, 4.1)) : 0.5;

    float plume = 0.0;
    const int STEPS = 8;
    float jitter = (hash(uv * 137.0 + fract(time * 0.05)) - 0.5) * 0.8;
    for (int i = 1; i <= STEPS; i++) {
        float d = clamp((float(i) + jitter) / float(STEPS), 0.01, 1.0);

        float wave1 = hasWave ? sin((d * 8.0 + time * 1.5)) * 0.03 * waveStrength : 0.0;
        float wave2 = hasWave ? sin((d * 12.0 + time * 2.0 + 2.5)) * 0.02 * waveStrength : 0.0;
        float wave3 = hasWave ? (warpX - 0.5) * 0.04 * d * waveStrength : 0.0;

        float below = uv.y - d * height + camOffset.y * d;
        float x = uv.x - (wind * 0.08 + gust * 0.07 + wave1 + wave2 + wave3) * d + camOffset.x * d;

        vec2 sampleUv = vec2(x, below);
        float inBounds = step(0.0, sampleUv.x) * step(sampleUv.x, 1.0) * step(0.0, sampleUv.y) * step(sampleUv.y, 1.0);
        float m = texture(SmokeSampler, clamp(sampleUv, vec2(0.0), vec2(1.0))).r * inBounds;
        plume = max(plume, m * (1.0 - d));
    }

    if (plume <= 0.002) discard;

    vec2 texSize = vec2(textureSize(MaskSampler, 0));
    vec2 px = 1.0 / max(texSize, vec2(1.0));
    vec2 stepPx = px * 2.0;

    float self = texture(MaskSampler, uv).r;
    float mUp = texture(MaskSampler, uv + vec2(0.0, stepPx.y)).r;
    float mDown = texture(MaskSampler, uv - vec2(0.0, stepPx.y)).r;
    float mLeft = texture(MaskSampler, uv - vec2(stepPx.x, 0.0)).r;
    float mRight = texture(MaskSampler, uv + vec2(stepPx.x, 0.0)).r;

    float minN = min(min(mUp, mDown), min(mLeft, mRight));
    float maxN = max(max(mUp, mDown), max(mLeft, mRight));
    float minV = min(self, minN);
    float maxV = max(self, maxN);
    float handEdge = clamp((maxV - minV) * 1.5, 0.0, 1.0);

    float innerCore = clamp(self - handEdge * 1.25, 0.0, 1.0);
    float coreMask = 1.0 - innerCore;
    if (coreMask <= 0.005) discard;

    vec2 warp = vec2(
        hasWave ? warpX : fbm(flow * 0.85 + drift * 0.85 + vec2(0.0, 4.1)),
        fbm(flow * 0.72 - drift * 0.55 + vec2(3.7, 1.8))
    );
    vec2 q = flow + (warp - 0.5) * 2.2;

    float mist = fbm(q * 0.75 - drift * 0.28 + vec2(4.2, 8.1));
    float veins = ridged(q * 1.75 + vec2(mist * 2.8, mist * 1.8) - drift * 0.58);
    veins = pow(clamp(veins, 0.0, 1.0), 2.4);

    float stripeA = 1.0 - abs(sin((q.x * 1.05 + q.y * 0.4) * 1.8 + time * 0.9 + mist * 4.5));
    float stripeB = 1.0 - abs(sin((q.x * -0.55 + q.y * 1.1) * 1.5 - time * 0.7 - mist * 3.0));
    stripeA = pow(clamp(stripeA, 0.0, 1.0), 5.0);
    stripeB = pow(clamp(stripeB, 0.0, 1.0), 5.5);

    float energy = clamp(mist * 0.2 + veins * 0.9 + stripeA * 0.6 + stripeB * 0.35, 0.0, 1.0);
    float core = smoothstep(0.15, 0.95, energy);

    float fire = plume * coreMask;

    fire *= (0.4 + core * 0.6 + veins * 0.3 * waveStrength);
    fire *= smoothstep(0.05, 0.7, energy);
    fire = clamp(fire * intensity, 0.0, 1.0);
    fire = pow(fire, 0.75);
    if (fire <= 0.005) discard;

    vec3 col = mix(color2, color, fire * (0.7 + core * 0.3));
    fragColor = vec4(col, fire);
}
