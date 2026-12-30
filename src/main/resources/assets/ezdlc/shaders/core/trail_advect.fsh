#version 330

in vec2 texCoord;
out vec4 fragColor;

uniform sampler2D Sampler0;
uniform sampler2D Sampler1;

layout(std140) uniform TrailData {
    vec4 camShiftAndSize;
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

void main() {
    vec2 uv = texCoord;
    vec2 camShift = camShiftAndSize.xy;
    vec2 texSize = camShiftAndSize.zw;
    float time = params1.x;
    float dt = params1.y;
    float trailFade = params1.z;
    float trailStrength = params1.w;
    float motionWeight = params2.x;
    float isGlow = params2.y;

    vec2 px = 1.0 / max(texSize, vec2(1.0));

    float n = noise(uv * 16.0 + vec2(time * 1.2, -time * 1.8)) - 0.5;
    vec2 drift = isGlow > 0.5
        ? vec2(n * 0.003, -0.007 * (0.6 + uv.y * 0.4))
        : vec2(n * 0.002, -0.005 * (0.6 + uv.y * 0.4));
    vec2 prevUv = uv + camShift + drift * clamp(dt * 60.0, 0.5, 2.0);

    vec2 blurR = isGlow > 0.5 ? px * 2.1 : px * 1.4;
    vec4 prev = texture(Sampler0, clamp(prevUv, vec2(0.0), vec2(1.0))) * 0.32;
    prev += texture(Sampler0, clamp(prevUv + vec2(blurR.x, 0.0), vec2(0.0), vec2(1.0))) * 0.12;
    prev += texture(Sampler0, clamp(prevUv - vec2(blurR.x, 0.0), vec2(0.0), vec2(1.0))) * 0.12;
    prev += texture(Sampler0, clamp(prevUv + vec2(0.0, blurR.y), vec2(0.0), vec2(1.0))) * 0.12;
    prev += texture(Sampler0, clamp(prevUv - vec2(0.0, blurR.y), vec2(0.0), vec2(1.0))) * 0.12;
    prev += texture(Sampler0, clamp(prevUv + vec2(blurR.x, blurR.y) * 0.7, vec2(0.0), vec2(1.0))) * 0.05;
    prev += texture(Sampler0, clamp(prevUv + vec2(-blurR.x, blurR.y) * 0.7, vec2(0.0), vec2(1.0))) * 0.05;
    prev += texture(Sampler0, clamp(prevUv + vec2(blurR.x, -blurR.y) * 0.7, vec2(0.0), vec2(1.0))) * 0.05;
    prev += texture(Sampler0, clamp(prevUv + vec2(-blurR.x, -blurR.y) * 0.7, vec2(0.0), vec2(1.0))) * 0.05;

    vec2 inBounds = step(vec2(0.0), prevUv) * step(prevUv, vec2(1.0));
    prev *= inBounds.x * inBounds.y;

    float decay = exp(-trailFade * max(dt, 0.001));
    float oldA = prev.r * decay;
    if (oldA < 0.03) {
        oldA = 0.0;
    } else {
        oldA = (oldA - 0.03) / 0.97;
    }

    float mCenter = texture(Sampler1, uv).r;
    vec2 stepPx = isGlow > 0.5 ? px * 1.75 : px * 0.875;
    float mUp = texture(Sampler1, uv + vec2(0.0, stepPx.y)).r;
    float mDown = texture(Sampler1, uv - vec2(0.0, stepPx.y)).r;
    float mLeft = texture(Sampler1, uv - vec2(stepPx.x, 0.0)).r;
    float mRight = texture(Sampler1, uv + vec2(stepPx.x, 0.0)).r;

    float minN = min(min(mUp, mDown), min(mLeft, mRight));
    float maxN = max(max(mUp, mDown), max(mLeft, mRight));
    float minV = min(mCenter, minN);
    float maxV = max(mCenter, maxN);
    float currentEdge = clamp((maxV - minV) * 1.5, 0.0, 1.0);

    if (uv.x <= px.x || uv.x >= 1.0 - px.x || uv.y <= px.y || uv.y >= 1.0 - px.y) {
        currentEdge = 0.0;
    }

    float edgeNoise = isGlow > 0.5 ? (0.35 + 0.65 * noise(uv * 16.0 + vec2(time * 2.0, -time * 3.0))) : 1.0;
    float currentInjected = currentEdge * edgeNoise * clamp(trailStrength, 0.0, 1.0) * motionWeight;
    float trailOut = max(oldA, currentInjected);
    float combined = isGlow > 0.5 ? trailOut : max(currentEdge, trailOut);

    if (combined < 0.005) {
        fragColor = vec4(0.0);
    } else {
        fragColor = vec4(combined, combined, combined, combined);
    }
}
