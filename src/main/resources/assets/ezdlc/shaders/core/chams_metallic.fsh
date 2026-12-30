#version 330

layout(std140) uniform DynamicTransforms {
    mat4 ModelViewMat;
    vec4 ColorModulator;
    vec3 ModelOffset;
    mat4 TextureMat;
};

uniform sampler2D Sampler0;

in vec2 texCoord0;
in vec4 vertexColor;
in vec3 viewPos;

out vec4 fragColor;

void main() {
    vec4 tex = texture(Sampler0, texCoord0);
    if (tex.a < 0.1) {
        discard;
    }

    vec3 V = normalize(-viewPos);
    vec3 N = normalize(cross(dFdx(viewPos), dFdy(viewPos)));
    if (dot(N, V) < 0.0) {
        N = -N;
    }

    vec3 R = reflect(-V, N);

    vec3 sky = vec3(0.95, 0.95, 1.0);
    vec3 ground = vec3(0.12, 0.12, 0.16);
    vec3 env = mix(ground, sky, smoothstep(0.35, 0.65, R.y * 0.5 + 0.5));

    vec3 L1 = vec3(0.57735, 0.57735, 0.57735);
    vec3 H1 = normalize(L1 + V);
    float spec1 = pow(max(dot(N, H1), 0.0), 48.0);

    vec3 L2 = vec3(-0.66667, 0.33333, 0.66667);
    vec3 H2 = normalize(L2 + V);
    float spec2 = pow(max(dot(N, H2), 0.0), 24.0);

    float NdotV = max(dot(N, V), 0.0);
    float fresnel = pow(1.0 - NdotV, 3.0);

    vec3 base = vertexColor.rgb;
    vec3 reflection = base * env * 1.5;
    vec3 highlights = mix(vec3(1.0), base, 0.3) * (spec1 * 1.8 + spec2 * 0.8);
    vec3 rim = mix(base, vec3(1.0), 0.7) * fresnel * 1.2;

    vec3 finalColor = base * 0.2 + reflection + highlights + rim;

    fragColor = vec4(finalColor, vertexColor.a) * ColorModulator;
}
