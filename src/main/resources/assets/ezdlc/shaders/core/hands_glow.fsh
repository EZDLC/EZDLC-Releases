#version 330

in vec2 texCoord;
out vec4 fragColor;

uniform sampler2D BlurSampler;
uniform sampler2D MaskSampler;
uniform sampler2D TrailSampler;

layout(std140) uniform GlowData {
    vec4 glowColor1;
    vec4 glowColor2;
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
    float v = 0.0;
    float a = 0.5;
    for (int i = 0; i < 4; i++) {
        v += noise(p) * a;
        p = p * 2.04 + vec2(2.3, 5.7);
        a *= 0.5;
    }
    return v;
}

void main() {
    vec2 uv = texCoord;
    vec2 texSize = vec2(textureSize(MaskSampler, 0));
    vec2 px = 1.0 / max(texSize, vec2(1.0));

    float time = params1.x;
    float intensity = params1.y;
    float rimSharpness = params1.z;
    float innerIntensity = params1.w;
    float glowSpread = params2.x;
    float trailStrength = params2.y;
    float speed = max(0.2, params2.z);

    float animTime = time * speed;

    float mask = texture(MaskSampler, uv).r;
    float blurred = texture(BlurSampler, uv).r;
    float trailCheck = trailStrength > 0.001 ? texture(TrailSampler, uv).r : 0.0;

    float checkBlur = max(blurred, texture(BlurSampler, uv + vec2(0.0, 0.035 * glowSpread)).r);
    if (mask < 0.001 && checkBlur < 0.001 && trailCheck < 0.001) {
        discard;
    }

    vec2 stepPx = px * 1.5;
    float mU  = texture(MaskSampler, uv + vec2(0.0, stepPx.y)).r;
    float mD  = texture(MaskSampler, uv - vec2(0.0, stepPx.y)).r;
    float mL  = texture(MaskSampler, uv - vec2(stepPx.x, 0.0)).r;
    float mR  = texture(MaskSampler, uv + vec2(stepPx.x, 0.0)).r;
    float mUL = texture(MaskSampler, uv + vec2(-stepPx.x, stepPx.y)).r;
    float mUR = texture(MaskSampler, uv + vec2( stepPx.x, stepPx.y)).r;
    float mDL = texture(MaskSampler, uv + vec2(-stepPx.x, -stepPx.y)).r;
    float mDR = texture(MaskSampler, uv + vec2( stepPx.x, -stepPx.y)).r;

    vec2 sobel = vec2(
        (mUR + 2.0 * mR + mDR) - (mUL + 2.0 * mL + mDL),
        (mUL + 2.0 * mU + mUR) - (mDL + 2.0 * mD + mDR)
    ) * 0.25;
    float edgeDist = length(sobel);
    float edgeLine = clamp(edgeDist * 3.6, 0.0, 1.0);
    float coreRim = pow(edgeLine, 1.35) * rimSharpness;

    float inner = clamp((1.0 - blurred) * 2.0, 0.0, 1.0) * smoothstep(0.42, 0.58, mask);
    float innerRim = pow(inner, 2.6) * innerIntensity;

    float outerFactor = 1.0 - smoothstep(0.42, 0.58, mask);

    if (outerFactor <= 0.001 && coreRim <= 0.001 && innerRim <= 0.001) {
        discard;
    }

    float flamePlume = 0.0;
    float totalFlame = 0.0;
    if (outerFactor > 0.001) {
        vec2 noiseCoord = uv * 3.8 + vec2(0.0, -animTime * 1.5);
        vec2 warp = vec2(
            fbm(noiseCoord + vec2(2.1, 7.3)),
            fbm(noiseCoord + vec2(9.4, 3.8))
        ) - 0.5;

        const int FLAME_STEPS = 7;
        float totalWeight = 0.0;
        for (int i = 0; i < FLAME_STEPS; i++) {
            float fi = float(i) / float(FLAME_STEPS);
            float rise = fi * 0.030 * glowSpread;
            vec2 offset = vec2(
                warp.x * 0.024 * (1.0 + fi * 1.5) + sin(animTime * 2.2 + fi * 3.5) * 0.006,
                -rise + warp.y * 0.014 * (1.0 + fi)
            );
            float sampleBlur = texture(BlurSampler, uv + offset).r;
            float w = exp(-fi * 1.8);
            flamePlume += sampleBlur * w;
            totalWeight += w;
        }
        flamePlume /= max(totalWeight, 0.001);

        float flameNoise = fbm(uv * 7.5 + vec2(warp.x * 2.0, -animTime * 2.0));
        float flameRidges = 1.0 - abs(flameNoise * 2.0 - 1.0);
        flameRidges = pow(flameRidges, 2.2);

        float flameBody = flamePlume * (0.50 + 0.70 * flameRidges);
        flameBody = pow(flameBody, 1.25) * outerFactor;

        float trailGlow = 0.0;
        if (trailStrength > 0.001) {
            float trailSample = texture(TrailSampler, uv + warp * 0.015).r;
            trailGlow = pow(trailSample, 1.8) * trailStrength * (0.35 + 0.65 * flameRidges) * outerFactor;
        }

        totalFlame = max(flameBody, trailGlow);
    }

    float gradT = clamp((uv.y - 0.12) / 0.60, 0.0, 1.0);
    vec3 baseColor = mix(glowColor2.rgb, glowColor1.rgb, gradT);

    vec3 hotColor = mix(baseColor, vec3(1.0), 0.90);
    vec3 flameColor = mix(glowColor2.rgb, glowColor1.rgb, clamp(flamePlume * 1.4, 0.0, 1.0));

    float totalGlow = (totalFlame * 1.35) + (coreRim * 1.4) + innerRim;
    totalGlow = clamp(totalGlow * intensity, 0.0, 1.0);

    if (totalGlow <= 0.003) {
        discard;
    }

    vec3 finalRgb = mix(flameColor, hotColor, clamp(coreRim * 0.85, 0.0, 1.0));
    fragColor = vec4(finalRgb, totalGlow);
}
