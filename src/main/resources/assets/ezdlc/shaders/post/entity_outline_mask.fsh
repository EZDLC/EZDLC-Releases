#version 330

layout(std140) uniform SamplerInfo {
    vec2 OutSize;
    vec2 InSize;
};

layout(std140) uniform GlowStyle {
    vec4 Params0;
    vec4 Params1;
};

uniform sampler2D InSampler;
uniform sampler2D MaskSampler;

in vec2 texCoord;

out vec4 fragColor;

void main() {
    vec4 mask = texture(MaskSampler, texCoord);
    vec4 glow = texture(InSampler, texCoord);
    float inside = mask.a;

    if (inside < 0.001 && glow.a < 0.001) {
        discard;
    }

    float intensity = Params0.x;
    float falloff = Params0.y;
    float rimStrength = Params0.z;
    float innerStrength = Params0.w;
    int style = int(Params1.x + 0.5);
    float time = Params1.y;
    float animSpeed = Params1.z;

    vec2 oneTexel = 1.0 / OutSize;

    float mU  = texture(MaskSampler, texCoord + vec2(0.0, oneTexel.y)).a;
    float mD  = texture(MaskSampler, texCoord - vec2(0.0, oneTexel.y)).a;
    float mL  = texture(MaskSampler, texCoord - vec2(oneTexel.x, 0.0)).a;
    float mR  = texture(MaskSampler, texCoord + vec2(oneTexel.x, 0.0)).a;
    float mUL = texture(MaskSampler, texCoord + vec2(-oneTexel.x, oneTexel.y)).a;
    float mUR = texture(MaskSampler, texCoord + vec2( oneTexel.x, oneTexel.y)).a;
    float mDL = texture(MaskSampler, texCoord + vec2(-oneTexel.x, -oneTexel.y)).a;
    float mDR = texture(MaskSampler, texCoord + vec2( oneTexel.x, -oneTexel.y)).a;

    vec2 sobel = vec2(
        (mUR + 2.0 * mR + mDR) - (mUL + 2.0 * mL + mDL),
        (mUL + 2.0 * mU + mUR) - (mDL + 2.0 * mD + mDR)
    ) * 0.25;
    float edge = clamp(length(sobel) * 2.2, 0.0, 1.0);

    vec3 baseColor = inside > 0.01 ? mask.rgb : glow.rgb;

    float outside = 1.0 - smoothstep(0.05, 0.95, inside);
    float bloom = pow(glow.a, falloff) * outside * 2.4 * intensity;

    float rim = pow(edge, 1.2) * 1.5 * rimStrength;
    float innerGlow = inside * 0.15 * innerStrength;

    vec3 color;
    if (style == 1) {
        float core = clamp(rim * 0.9, 0.0, 1.0);
        color = mix(baseColor * 1.15, vec3(1.0), core * 0.75);
        bloom *= 1.15;
    } else if (style == 2) {
        float pulse = 0.65 + 0.35 * sin(time * animSpeed * 3.0);
        bloom *= pulse;
        rim *= (0.8 + 0.2 * pulse);
        innerGlow *= pulse;
        color = mix(baseColor, mix(baseColor, vec3(1.0), 0.5), clamp(rim * 0.75, 0.0, 1.0));
    } else if (style == 3) {
        float hue = fract((texCoord.x * 0.6 + texCoord.y * 0.4) - time * animSpeed * 0.25);
        vec3 rainbow = 0.5 + 0.5 * cos(6.2831853 * (hue + vec3(0.0, 0.333, 0.667)));
        vec3 styledBase = mix(baseColor, rainbow, 0.75);
        color = mix(styledBase, vec3(1.0), clamp(rim * 0.6, 0.0, 1.0));
    } else {
        color = mix(baseColor, mix(baseColor, vec3(1.0), 0.5), clamp(rim * 0.75, 0.0, 1.0));
    }

    float alpha = clamp(rim + bloom + innerGlow, 0.0, 1.0);

    if (alpha <= 0.002) {
        discard;
    }

    fragColor = vec4(clamp(color, 0.0, 1.0), alpha);
}
