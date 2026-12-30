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

    vec3 key = vec3(0.426, 0.710, 0.554);
    vec3 fill = vec3(-0.569, -0.228, 0.790);

    float diffKey = pow(max(dot(N, key), 0.0) * 0.6 + 0.4, 1.3);
    float diffFill = max(dot(N, fill), 0.0) * 0.25;

    float ao = clamp(N.y * 0.3 + 0.7, 0.35, 1.0);

    vec3 H = normalize(key + V);
    float spec = pow(max(dot(N, H), 0.0), 16.0) * 0.3;

    float NdotV = max(dot(N, V), 0.0);
    float rim = pow(1.0 - NdotV, 3.0) * 0.2;

    vec3 base = vertexColor.rgb;
    vec3 diffuse = (diffKey * 0.75 + diffFill + 0.15) * ao * base;
    vec3 finalColor = diffuse + vec3(spec) + rim * base * 1.5;

    fragColor = vec4(finalColor, vertexColor.a) * ColorModulator;
}
