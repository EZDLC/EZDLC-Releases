#version 330

in vec2 texCoord;

out vec4 fragColor;

uniform sampler2D Sampler0;

layout(std140) uniform SaturationData {
    vec4 uParams1;
    vec4 uParams2;
    vec4 uTint;
    vec4 uVignette;
};

const vec3 LUM_WEIGHT = vec3(0.2126, 0.7152, 0.0722);

void main() {
    vec4 baseColor = texture(Sampler0, texCoord);
    vec3 color = baseColor.rgb;

    float saturation = uParams1.x;
    float vibrance = uParams1.y;
    float contrast = uParams1.z;
    float brightness = uParams1.w;

    float exposure = uParams2.x;
    float temperature = uParams2.y;
    float gamma = uParams2.z;
    float invert = uParams2.w;

    vec3 tintColor = uTint.rgb;
    float tintStrength = uTint.a;

    float vignetteEnable = uVignette.x;
    float vignetteRadius = uVignette.y;
    float vignetteSmooth = uVignette.z;
    float vignetteStrength = uVignette.w;

    float lum = dot(color, LUM_WEIGHT);

    float maxCol = max(color.r, max(color.g, color.b));
    float minCol = min(color.r, min(color.g, color.b));
    float satAmount = maxCol - minCol;
    float vibFactor = (1.0 - satAmount) * (vibrance - 1.0);
    float effectiveSat = saturation + vibFactor;
    color = mix(vec3(lum), color, max(0.0, effectiveSat));

    color = (color - 0.5) * contrast + 0.5;

    color = (color + brightness) * exposure;

    if (temperature > 0.0) {
        color += vec3(0.12, 0.06, -0.10) * temperature;
    } else if (temperature < 0.0) {
        color += vec3(-0.08, -0.04, 0.15) * (-temperature);
    }

    if (tintStrength > 0.001) {
        color = mix(color, color * tintColor, tintStrength);
    }

    if (gamma > 0.01 && abs(gamma - 1.0) > 0.001) {
        color = pow(max(color, vec3(0.0)), vec3(1.0 / gamma));
    }

    if (invert > 0.5) {
        color = vec3(1.0) - color;
    }

    if (vignetteEnable > 0.5) {
        vec2 uvDist = texCoord - vec2(0.5);
        float dist = length(uvDist);
        float vignetteFactor = smoothstep(vignetteRadius, max(0.001, vignetteRadius - vignetteSmooth), dist);
        color *= mix(1.0, vignetteFactor, vignetteStrength);
    }

    fragColor = vec4(clamp(color, 0.0, 1.0), baseColor.a);
}
