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

    float NdotV = max(dot(N, V), 0.0);
    float rim = pow(1.0 - NdotV, 2.2);

    vec3 glow = vertexColor.rgb * (0.7 + 1.3 * rim) + vec3(0.2) * (rim * rim);
    float alpha = vertexColor.a * (0.8 + 0.2 * rim);

    fragColor = vec4(glow * alpha, alpha) * ColorModulator;
}
