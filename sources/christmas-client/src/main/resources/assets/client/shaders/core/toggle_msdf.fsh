#version 330

#moj_import <minecraft:dynamictransforms.glsl>

uniform sampler2D Sampler0;

in vec2 texCoord;
in vec4 vertexColor;

out vec4 fragColor;

float median(vec3 color) {
    return max(min(color.r, color.g), min(max(color.r, color.g), color.b));
}

void main() {
    float distance = median(texture(Sampler0, texCoord).rgb) - 0.5;
    vec2 derivative = vec2(dFdx(texCoord.x), dFdy(texCoord.y)) * textureSize(Sampler0, 0);
    float pixels = 10.0 * inversesqrt(dot(derivative, derivative));
    float alpha = smoothstep(-0.5, 0.5, distance * pixels);
    vec4 color = vertexColor * ColorModulator;
    color.a *= alpha;
    if (color.a <= 0.0) {
        discard;
    }
    fragColor = color;
}
