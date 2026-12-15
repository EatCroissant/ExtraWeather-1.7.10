#version 120
uniform sampler2D sceneDepth;
uniform vec3 fogTint;
uniform sampler2D dhDepth;
uniform vec2 haze;
uniform vec4 centres[65];
uniform int count;
uniform vec4 profile;
varying vec2 uv;
varying vec4 nearPoint;
varying vec4 farPoint;
varying vec3 eye;

void main() {
    float depth = texture2D(sceneDepth, uv).r;
    vec4 point = mix(nearPoint, farPoint, depth);
    vec3 ray = point.xyz / max(point.w, 0.000001) - eye;
    float distanceToScene = length(ray);
    vec3 unitRay = normalize(ray);
    vec3 ground = unitRay / profile.xyx;
    vec3 upperRadii = vec3(39.0, 9.0, 39.0);
    vec3 upper = unitRay / upperRadii;
    float groundRate = length(ground);
    float upperRate = length(upper);
    float opticalDepth = 0.0;
    for (int i = 0; i < count; ++i) {
        bool raised = centres[i].w < 0.0;
        float rate = raised ? upperRate : groundRate;
        vec3 direction = (raised ? upper : ground) / rate;
        vec3 offset = centres[i].xyz - eye;
        if (!raised) offset.y += profile.z;
        offset /= raised ? upperRadii : profile.xyx;
        float mid = dot(offset, direction);
        vec3 lateral = offset - mid * direction;
        float h2 = 1.0 - dot(lateral, lateral);
        if (h2 <= 0.0) continue;
        float h = sqrt(h2);
        float a = max(-mid, -h);
        float b = min(distanceToScene * rate - mid, h);
        if (b <= a) continue;
        // Exact integral of density 1 - r^2 along the visible chord.
        float extinction = raised ? 0.032 * haze.x : profile.w;
        opticalDepth += extinction * abs(centres[i].w) * (b - a) * (h2 - (a*a + a*b + b*b) / 3.0) / rate;
    }
    if (haze.y > 0.0) {
        // DH projects with different clip planes. Only use its depth as a coverage mask.
        float lod = texture2D(dhDepth, uv).r;
        bool terrain = depth < 1.0;
        bool distant = lod > 0.0 && lod < 1.0;
        float fade = terrain ? smoothstep(haze.y * 0.3, haze.y, distanceToScene) : (distant ? 1.0 : 0.0);
        opticalDepth += 0.38 * haze.x * fade;
    }
    gl_FragColor = vec4(fogTint, 1.0 - exp(-opticalDepth));
}
