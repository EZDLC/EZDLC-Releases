#version 330

in vec2 texCoord;
in vec2 texelSize;

out vec4 fragColor;

uniform sampler2D SceneSampler;
uniform sampler2D BlurSampler;
uniform sampler2D MaskSampler;

layout(std140) uniform GlassData {
    vec4 resolution;
    vec4 tintColor;
    vec4 settings;
    vec4 aux;
    vec4 cardRect;
};

vec3 adjustSaturation(vec3 color, float saturation) {
    float gray = dot(color, vec3(0.299, 0.587, 0.114));
    return mix(vec3(gray), color, saturation);
}

void maskGradient(vec2 uv, out float edge, out vec2 normal) {
    float l = texture(MaskSampler, uv - vec2(texelSize.x, 0.0)).r;
    float r = texture(MaskSampler, uv + vec2(texelSize.x, 0.0)).r;
    float d = texture(MaskSampler, uv - vec2(0.0, texelSize.y)).r;
    float u = texture(MaskSampler, uv + vec2(0.0, texelSize.y)).r;

    vec2 grad = vec2(l - r, d - u);
    edge = clamp((abs(grad.x) + abs(grad.y)) * 2.0, 0.0, 1.0);
    float len = length(grad);
    normal = (len < 0.001) ? vec2(0.0) : grad / len;
}

vec3 sampleFrostedFast(vec2 uv) {
    vec2 r = texelSize * 1.5;
    vec3 color = texture(BlurSampler, uv).rgb * 0.4;
    color += texture(BlurSampler, uv + vec2( r.x, 0.0)).rgb * 0.15;
    color += texture(BlurSampler, uv + vec2(-r.x, 0.0)).rgb * 0.15;
    color += texture(BlurSampler, uv + vec2(0.0,  r.y)).rgb * 0.15;
    color += texture(BlurSampler, uv + vec2(0.0, -r.y)).rgb * 0.15;
    return color;
}

float sdRoundedBox(vec2 p, vec2 halfSize, float r, out vec2 normal) {
    vec2 q = abs(p) - halfSize + r;
    vec2 qc = max(q, 0.0);
    float outsideLen = length(qc);
    float dist = min(max(q.x, q.y), 0.0) + outsideLen - r;

    vec2 axisDir   = (q.x > q.y) ? vec2(1.0, 0.0) : vec2(0.0, 1.0);
    vec2 radialDir = (outsideLen > 1e-4) ? qc / outsideLen : axisDir;
    float rr = max(r, 0.001);
    float cornerT = smoothstep(-rr * 0.6, rr * 0.25, min(q.x, q.y));
    normal = sign(p) * normalize(mix(axisDir, radialDir, cornerT));

    return dist;
}

// (DrawUtility.drawLiquidGlass / shaders/core/liquidglass/fragment.fsh):
vec3 liquidLens(vec4 scene) {
    float tintStrength = settings.x;
    float fresnelPower = max(settings.y, 0.0001);
    float convexity    = settings.z;
    float distortPx    = resolution.z;
    float effectAlpha  = settings.w;
    float radiusPx     = resolution.w;
    float domePx       = aux.w;

    vec2 halfSize = cardRect.zw;
    float minHalf = min(halfSize.x, halfSize.y);
    float r = min(radiusPx, minHalf);

    vec2 p = texCoord * resolution.xy - cardRect.xy;
    vec2 n;
    float d = sdRoundedBox(p, halfSize, r, n);

    float shapeAlpha = 1.0 - smoothstep(-0.75, 0.75, d);

    float maxDist = max(minHalf, 1.0);
    float edgeGradient = 1.0 - clamp(abs(d) / maxDist, 0.0, 1.0);
    float fresnel = (fresnelPower > 20.0)
        ? exp(fresnelPower * log(clamp(edgeGradient, 0.001, 1.0)))
        : pow(clamp(edgeGradient, 0.0, 1.0), fresnelPower);
    fresnel = clamp(fresnel, 0.0, 1.0);

    float band = min(clamp(max(r * 1.4, minHalf * 0.30), 3.0, 16.0), minHalf * 0.9);
    float xe = clamp(1.0 + d / band, 0.0, 1.0);
    float dome = 1.0 - cos(xe * 1.5707963);

    float domePxSafe    = min(domePx, r * 1.1 + 1.0);
    float distortPxSafe = min(distortPx, r * 1.1 + 1.0);

    vec2 pLens = p * (1.0 - convexity * (1.0 - dome));

    vec2 dispUV = n * (fresnel * distortPxSafe + dome * domePxSafe) * texelSize;
    vec2 lensUV = clamp((cardRect.xy + pLens) * texelSize + dispUV, 0.0, 1.0);

    vec3 refracted = texture(SceneSampler, lensUV).rgb;

    if (tintStrength > 0.001 && tintColor.a > 0.01) {
        refracted = mix(refracted, tintColor.rgb, tintStrength);
    }

    float alphaOut = clamp(effectAlpha, 0.0, 1.0) * shapeAlpha;
    return mix(scene.rgb, refracted, alphaOut);
}

void main() {
    float maskValue = texture(MaskSampler, texCoord).r;

    float discardOutside = aux.z;
    float liquidMode = aux.x;
    bool analyticCard = liquidMode >= 0.5 && cardRect.z > 0.5;

    float threshold = analyticCard ? 0.01 : 0.5;
    if (maskValue < threshold) {
        if (discardOutside > 0.5) discard;
        fragColor = texture(SceneSampler, texCoord);
        return;
    }

    vec4 scene = texture(SceneSampler, texCoord);

    if (analyticCard) {
        fragColor = vec4(liquidLens(scene), 1.0);
        return;
    }

    float saturation   = resolution.z;
    float tintStrength = settings.x;
    float glowStrength = settings.y;
    float effectAlpha  = settings.w;
    float time         = aux.y;

    float edge;
    vec2 normal;
    maskGradient(texCoord, edge, normal);

    if (liquidMode < 0.5) {
        float coreMask = edge;
        float edgeMask = clamp(2.0 * (1.0 - edge), 0.0, 1.0);

        vec2 uvScaled = texCoord * vec2(resolution.x / max(resolution.y, 1.0), 1.0);
        vec2 primaryDir   = normalize(vec2( 1.0, -0.35));
        vec2 secondaryDir = normalize(vec2(-0.6,  1.0));

        float rayA = sin(dot(uvScaled, primaryDir) * 78.0 - time * 4.2);
        float rayB = sin(dot(uvScaled, secondaryDir) * 62.0 + time * 3.1);
        float rays = clamp((rayA * 0.5 + 0.5) * 0.65 + (rayB * 0.5 + 0.5) * 0.35, 0.0, 1.0);
        rays = pow(rays, 2.35) * (1.0 - smoothstep(0.0, 0.5, edge));

        vec3 baseTint = mix(vec3(1.0), tintColor.rgb, clamp(tintStrength, 0.0, 1.0));
        vec3 bloom    = sampleFrostedFast(texCoord);
        vec3 fillColor = mix(baseTint * 0.72, vec3(1.0), 0.08 + rays * 0.22);
        fillColor = mix(fillColor, bloom, 0.08);

        float fillStrength = mix(0.55, 0.88, coreMask);
        vec3 glowColor = mix(baseTint, vec3(1.0), 0.32);

        vec3 finalColor = mix(scene.rgb, fillColor, fillStrength);
        finalColor += glowColor * edgeMask * glowStrength * 0.62;
        finalColor += vec3(1.0) * rays * glowStrength * 0.24;
        finalColor = clamp(finalColor, 0.0, 1.0);
        finalColor = mix(scene.rgb, finalColor, clamp(effectAlpha, 0.0, 1.0));

        fragColor = vec4(finalColor, 1.0);
        return;
    }

    float edgeLens = edge;
    float t = 1.0 - edge;
    float bodyLens = clamp((t - 0.25) / 0.625, 0.0, 1.0);

    vec2 refrOffset = -normal * edgeLens * 0.008;
    refrOffset += vec2(-normal.y, normal.x) * bodyLens * 0.0012;
    refrOffset *= vec2(resolution.y / max(resolution.x, 1.0), 1.0);

    vec2 blurUV = clamp(texCoord + refrOffset, 0.0, 1.0);
    vec3 glassColor = texture(BlurSampler, blurUV).rgb;

    glassColor = adjustSaturation(glassColor, saturation);
    if (tintStrength > 0.001 && tintColor.a > 0.01) {
        glassColor = mix(glassColor, tintColor.rgb, tintStrength * 0.35);
    }

    float combinedLens = max(edgeLens, bodyLens);
    float innerOpacity = mix(0.88, 0.98, combinedLens);
    glassColor = mix(scene.rgb, glassColor, innerOpacity);
    glassColor = mix(glassColor, vec3(1.0), 0.04);

    float fresnel = edgeLens;
    float glare = fresnel * fresnel * 0.22;
    glassColor += vec3(glare * 0.55);

    vec3 outlineTint = (tintColor.a > 0.01) ? mix(vec3(1.0), tintColor.rgb, 0.18) : vec3(1.0);
    float outlineStrength = edge * glowStrength;
    glassColor = mix(glassColor, outlineTint, outlineStrength * 0.72);
    glassColor += outlineTint * outlineStrength * 0.18;

    glassColor = clamp(glassColor, 0.0, 1.0);
    glassColor = mix(scene.rgb, glassColor, effectAlpha);

    fragColor = vec4(glassColor, 1.0);
}
