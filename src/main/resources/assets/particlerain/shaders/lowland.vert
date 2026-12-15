#version 120
uniform mat4 inverseView;
uniform mat4 inverseClip;
varying vec2 uv;
varying vec4 nearPoint;
varying vec4 farPoint;
varying vec3 eye;

void main() {
    gl_Position = vec4(gl_Vertex.xy, 0.0, 1.0);
    uv = gl_Vertex.xy * 0.5 + 0.5;
    nearPoint = inverseClip * vec4(gl_Vertex.xy, -1.0, 1.0);
    farPoint = inverseClip * vec4(gl_Vertex.xy, 1.0, 1.0);
    eye = inverseView[3].xyz;
}
