#version 330

in vec2 fragCoord;
in vec2 pixelCoord;
in vec2 rectSize;
in vec4 cornerRadii;
in vec4 fragShadowColor;
in float fragShadowSize;
in float guiScale;

out vec4 outColor;

float roundedBoxSDF(vec2 p, vec2 b, vec4 r) {
    r.xy = (p.x > 0.0) ? r.yz : r.xw;
    r.x = (p.y > 0.0) ? r.y : r.x;
    vec2 q = abs(p) - b + r.x;
    return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r.x;
}

void main() {
    vec2 halfSize = rectSize * 0.5;
    vec2 center = pixelCoord - halfSize;

    float maxRadius = min(halfSize.x, halfSize.y);
    vec4 radii = min(cornerRadii, vec4(maxRadius));

    float dist = roundedBoxSDF(center, halfSize, radii);

    if (dist > fragShadowSize) {
        discard;
    }

    float factor = 1.0 - smoothstep(0.0, fragShadowSize, max(0.0, dist));
    if (factor <= 0.001) {
        discard;
    }

    outColor = vec4(fragShadowColor.rgb, fragShadowColor.a * factor);
}
