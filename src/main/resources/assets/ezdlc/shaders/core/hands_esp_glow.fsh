#version 330

in vec2 texCoord;
out vec4 fragColor;

uniform sampler2D BlurSampler;
uniform sampler2D MaskSampler;

layout(std140) uniform GlowData {
    vec4 glowColor;
    vec4 params0;
    vec4 params1;
};

void main() {
    vec2 uv = texCoord;
    float inside = texture(MaskSampler, uv).r;
    float blur = texture(BlurSampler, uv).r;

    if (inside < 0.001 && blur < 0.001) {
        discard;
    }

    float intensity = params0.x;
    float falloff = params0.y;
    float rimStrength = params0.z;
    float innerStrength = params0.w;
    int style = int(params1.x + 0.5);
    float time = params1.y;
    float animSpeed = params1.z;

    vec2 texSize = vec2(textureSize(MaskSampler, 0));
    vec2 oneTexel = 1.0 / max(texSize, vec2(1.0));

    float mU  = texture(MaskSampler, uv + vec2(0.0, oneTexel.y)).r;
    float mD  = texture(MaskSampler, uv - vec2(0.0, oneTexel.y)).r;
    float mL  = texture(MaskSampler, uv - vec2(oneTexel.x, 0.0)).r;
    float mR  = texture(MaskSampler, uv + vec2(oneTexel.x, 0.0)).r;
    float mUL = texture(MaskSampler, uv + vec2(-oneTexel.x, oneTexel.y)).r;
    float mUR = texture(MaskSampler, uv + vec2( oneTexel.x, oneTexel.y)).r;
    float mDL = texture(MaskSampler, uv + vec2(-oneTexel.x, -oneTexel.y)).r;
    float mDR = texture(MaskSampler, uv + vec2( oneTexel.x, -oneTexel.y)).r;

    vec2 sobel = vec2(
        (mUR + 2.0 * mR + mDR) - (mUL + 2.0 * mL + mDL),
        (mUL + 2.0 * mU + mUR) - (mDL + 2.0 * mD + mDR)
    ) * 0.25;
    float edge = clamp(length(sobel) * 2.4, 0.0, 1.0);

    vec3 baseColor = glowColor.rgb;

    float outside = 1.0 - smoothstep(0.0, 0.85, inside);
    float bloom = pow(blur, falloff) * outside * 2.2 * intensity;

    float rim = pow(edge, 1.2) * 1.4 * rimStrength;
    float fill = inside * 0.12 * innerStrength;

    vec3 color;
    if (style == 1) {
        float core = clamp(rim * 0.9, 0.0, 1.0);
        color = mix(baseColor * 1.15, vec3(1.0), core * 0.75);
        bloom *= 1.15;
    } else if (style == 2) {
        float pulse = 0.65 + 0.35 * sin(time * animSpeed * 3.0);
        bloom *= pulse;
        rim *= (0.8 + 0.2 * pulse);
        fill *= pulse;
        color = mix(baseColor, mix(baseColor, vec3(1.0), 0.5), clamp(rim * 0.75, 0.0, 1.0));
    } else if (style == 3) {
        float hue = fract((uv.x * 0.6 + uv.y * 0.4) - time * animSpeed * 0.25);
        vec3 rainbow = 0.5 + 0.5 * cos(6.2831853 * (hue + vec3(0.0, 0.333, 0.667)));
        vec3 styledBase = mix(baseColor, rainbow, 0.75);
        color = mix(styledBase, vec3(1.0), clamp(rim * 0.6, 0.0, 1.0));
    } else {
        color = mix(baseColor, mix(baseColor, vec3(1.0), 0.5), clamp(rim * 0.75, 0.0, 1.0));
    }

    float alpha = clamp(rim + bloom + fill, 0.0, 1.0);

    if (alpha <= 0.002) {
        discard;
    }

    fragColor = vec4(clamp(color, 0.0, 1.0), alpha);
}
