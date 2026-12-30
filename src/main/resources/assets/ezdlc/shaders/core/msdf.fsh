#version 330

in vec2 texCoord;
in vec4 charColor;
in float outlineWidth;
in vec4 outColor;
in float pxRange;
in vec2 atlasSize;

out vec4 fragColor;

uniform sampler2D Sampler0;

float median(float r, float g, float b) {
    return max(min(r, g), min(max(r, g), b));
}

float screenPxRange() {
    vec2 unitRange = vec2(pxRange) / atlasSize;
    vec2 screenTexSize = vec2(1.0) / max(fwidth(texCoord), vec2(1e-6));
    return max(0.5 * dot(unitRange, screenTexSize), 1.0);
}

void main() {
    if (pxRange <= 0.0) {
        float rawAlpha = texture(Sampler0, texCoord).a;
        float alpha = rawAlpha > 0.0 ? pow(rawAlpha, 0.88) : 0.0;
        fragColor = vec4(charColor.rgb, charColor.a * alpha);
        if (fragColor.a < 0.004) {
            discard;
        }
        return;
    }

    vec3 msd = texture(Sampler0, texCoord).rgb;
    float sd = median(msd.r, msd.g, msd.b);

    float screenPxDist = screenPxRange() * (sd - 0.5);
    float opacity = clamp(screenPxDist + 0.5, 0.0, 1.0);

    if (outlineWidth > 0.0) {
        float outlineDist = screenPxDist + outlineWidth;
        float outlineOpacity = clamp(outlineDist + 0.5, 0.0, 1.0);

        vec4 fill = vec4(charColor.rgb, charColor.a * opacity);
        vec4 outline = vec4(outColor.rgb, outColor.a * max(0.0, outlineOpacity - opacity));

        fragColor = fill + outline * (1.0 - fill.a);
    } else {
        float alpha = opacity > 0.0 ? pow(opacity, 0.88) : 0.0;
        fragColor = vec4(charColor.rgb, charColor.a * alpha);
    }

    if (fragColor.a < 0.004) {
        discard;
    }
}