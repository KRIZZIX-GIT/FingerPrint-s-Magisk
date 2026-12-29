package com.custom.glassfp;

/**
 * GPU renderer shared by the lock screen, main preview, and catalog thumbnails.
 * The source is kept in parts and joined at runtime so no single string constant exceeds
 * the 65535-byte class-file limit.
 */
final class ExtraAnimationShader {
    private ExtraAnimationShader() {}

    private static String join(String a, String b, String c) {
        return new StringBuilder(a.length() + b.length() + c.length()).append(a).append(b).append(c).toString();
    }

    private static final String PART_1 =
        "uniform shader uBg;\n" +
        "uniform float uHasBg;\n" +
        "uniform float2 uResolution;\n" +
        "uniform float2 uScreenOffset;\n" +
        "uniform float2 uCenter;\n" +
        "uniform float uLocalMaxRadius;\n" +
        "uniform float uScreenMaxRadius;\n" +
        "uniform float uProgress;\n" +
        "uniform float uMode;\n" +
        "float hash21(float2 p) {\n" +
        " p = fract(p * float2(123.34, 456.21));\n" +
        " p += dot(p, p + 45.32);\n" +
        " return fract(p.x * p.y);\n" +
        "}\n" +
        "float noise(float2 p) {\n" +
        " float2 i = floor(p);\n" +
        " float2 f = fract(p);\n" +
        " f = f * f * (3.0 - 2.0 * f);\n" +
        " return mix(mix(hash21(i), hash21(i + float2(1.0, 0.0)), f.x),\n" +
        " mix(hash21(i + float2(0.0, 1.0)), hash21(i + float2(1.0, 1.0)), f.x), f.y);\n" +
        "}\n" +
        "float fbm(float2 p) {\n" +
        " float v = 0.0;\n" +
        " float a = 0.5;\n" +
        " for (int i = 0; i < 3; i++) {\n" +
        " v += a * noise(p);\n" +
        " p = p * 2.03 + float2(7.1, 3.7);\n" +
        " a *= 0.5;\n" +
        " }\n" +
        " return v;\n" +
        "}\n" +
        "float ring(float r, float c, float w) {\n" +
        " float x = (r - c) / max(w, 0.0005);\n" +
        " return exp(-x * x);\n" +
        "}\n" +
        "float4 over(float4 dst, float3 c, float a) {\n" +
        " a = clamp(a, 0.0, 1.0);\n" +
        " return float4(c * a + dst.rgb * (1.0 - a), a + dst.a * (1.0 - a));\n" +
        "}\n" +
        "float3 bg(float2 p) {\n" +
        " if (uHasBg > 0.5) {\n" +
        " return float3(uBg.eval(p + uScreenOffset).rgb);\n" +
        " }\n" +
        " float2 uv = p / max(uResolution, float2(1.0));\n" +
        " return mix(float3(0.05, 0.09, 0.16), float3(0.12, 0.23, 0.36), clamp(uv.y, 0.0, 1.0));\n" +
        "}\n" +
        "float3 spectrum(float x) {\n" +
        " return 0.5 + 0.5 * cos(6.2831853 * (x + float3(0.0, 0.33, 0.67)));\n" +
        "}\n" +
        "float rot2x(float2 p, float a) { return p.x * cos(a) - p.y * sin(a); }\n" +
        "float rot2y(float2 p, float a) { return p.x * sin(a) + p.y * cos(a); }\n" +
        "half4 main(float2 fragCoord) {\n" +
        " float t = uProgress;\n" +
        " if (t <= 0.001 || t >= 0.999) return half4(0.0);\n" +
        " int m = int(uMode + 0.5);\n" +
        " bool full = (m >= 11 && m <= 16) || (m >= 42 && m <= 44) || (m >= 50 && m <= 53) || (m >= 62 && m <= 71) || (m >= 90 && m <= 93) || m == 95 || m == 96 || m == 98;\n" +
        " float R = full ? max(uScreenMaxRadius, 1.0) : max(uLocalMaxRadius, 1.0);\n" +
        " float2 v = (fragCoord - uCenter) / R;\n" +
        " float r = length(v);\n" +
        " float ang = atan(v.y, v.x);\n" +
        " float2 dir = v / max(r, 0.0001);\n" +
        " float e = 1.0 - pow(1.0 - t, 3.0);\n" +
        " float env = smoothstep(0.0, 0.08, t) * (1.0 - smoothstep(0.62, 1.0, t));\n" +
        " float4 o = float4(0.0);\n" +
        " float aa = 1.5 / R;\n" +
        " if (m == 11) {\n" +
        " float front = e * 1.08;\n" +
        " float w = ring(r, front, 0.10);\n" +
        " float tail = smoothstep(front - 0.38, front, r) * (1.0 - smoothstep(front, front + 0.025, r));\n" +
        " float2 shift = dir * R * (0.035 * w + 0.012 * tail);\n" +
        " float3 c = float3(bg(fragCoord + shift * 1.6).r, bg(fragCoord + shift * 0.4).g, bg(fragCoord - shift * 1.6).b);\n" +
        " float rays = pow(0.5 + 0.5 * sin(ang * 9.0 + t * 5.0 + r * 8.0), 6.0);\n" +
        " o = over(o, c, (0.65 * w + 0.30 * tail));\n" +
        " o = over(o, spectrum(ang / 6.2831853 + r * 1.8 - t), 0.72 * w);\n" +
        " o = over(o, spectrum(ang / 6.2831853 + 0.3), rays * tail * 0.38);\n" +
        " }\n" +
        " if (m == 12) {\n" +
        " float pull = sin(3.14159265 * t);\n" +
        " float lens = exp(-r * 3.5) * pull;\n" +
        " float2 lp = fragCoord - dir * R * lens * 0.12;\n" +
        " o = over(o, bg(lp) * 0.65, 0.48 * pull * (1.0 - smoothstep(0.75, 1.1, r)));\n" +
        " for (int i = 0; i < 2; i++) {\n" +
        " float fi = float(i);\n" +
        " float sectors = 46.0 + fi * 27.0;\n" +
        " float a = (ang / 6.2831853 + 0.5) * sectors;\n" +
        " float id = floor(a);\n" +
        " float h = hash21(float2(id, fi + 3.0));\n" +
        " float head = fract(h * 7.0 + t * (1.1 + h));\n" +
        " head = head * head * 1.15;\n" +
        " float len = 0.06 + 0.22 * head;\n" +
        " float along = smoothstep(head - len, head, r) * (1.0 - smoothstep(head, head + 0.012, r));\n" +
        " float lateral = abs(fract(a) - 0.5) / sectors * 6.2831853 * r;\n" +
        " float streak = along * (1.0 - smoothstep(0.001, 0.0025 + 0.004 * r, lateral));\n" +
        " o = over(o, mix(float3(0.45, 0.65, 1.0), float3(1.0), h), streak * smoothstep(0.02, 0.15, r));\n" +
        " }\n" +
        " float tunnel = ring(fract(log(r + 0.03) * 1.4 - t * 2.2), 0.5, 0.08);\n" +
        " o = over(o, float3(0.35, 0.45, 1.0), tunnel * 0.22 * smoothstep(0.03, 0.3, r) * (1.0 - smoothstep(0.6, 1.1, r)));\n" +
        " }\n" +
        " if (m == 13) {\n" +
        " float spacing = max(12.0, min(uResolution.x, uResolution.y) / 26.0);\n" +
        " float2 cell = floor((fragCoord - uCenter) / spacing + 0.5);\n" +
        " float2 cp = uCenter + cell * spacing;\n" +
        " float cr = length(cp - uCenter) / R;\n" +
        " float front = e * 1.1;\n" +
        " float pulse = ring(cr, front, 0.075);\n" +
        " float trail = cr < front ? exp(-(front - cr) * 5.0) * 0.65 : 0.0;\n" +
        " float second = ring(cr, front - 0.28, 0.045) * 0.45;\n" +
        " float intensity = clamp(pulse + trail + second, 0.0, 1.0);\n" +
        " float d = length(fragCoord - cp);\n" +
        " float dotR = spacing * (0.10 + 0.25 * intensity);\n" +
        " float dotMask = 1.0 - smoothstep(dotR - 1.0, dotR + 1.0, d);\n" +
        " float glow = exp(-d * d / (spacing * spacing * 0.22)) * 0.25;\n" +
        " float3 c = (abs(cell.x) + abs(cell.y) < 0.5) ? float3(1.0, 0.12, 0.12) : float3(0.96, 0.96, 0.94);\n" +
        " o = over(o, c, (dotMask + glow) * intensity);\n" +
        " }\n" +
        " if (m == 14) {\n" +
        " float2 uv = fragCoord / max(uResolution, float2(1.0));\n" +
        " float beamY = mix(uCenter.y / max(uResolution.y, 1.0), -0.08, smoothstep(0.0, 0.55, t));\n" +
        " float beam2 = mix(-0.08, 1.08, smoothstep(0.35, 1.0, t));\n" +
        " float b1 = ring(uv.y, beamY, 0.006) + 0.25 * ring(uv.y, beamY, 0.045);\n" +
        " float b2 = (ring(uv.y, beam2, 0.006) + 0.25 * ring(uv.y, beam2, 0.045)) * smoothstep(0.30, 0.42, t);\n" +
        " float front = e * 1.1;\n" +
        " float radial = ring(r, front, 0.012) + 0.3 * ring(r, front, 0.06);\n" +
        " float inside = 1.0 - smoothstep(front - 0.05, front, r);\n" +
        " float gs = max(18.0, min(uResolution.x, uResolution.y) / 14.0);\n" +
        " float2 g = abs(fract((fragCoord - uCenter) / gs + 0.5) - 0.5) * gs;\n" +
        " float grid = 1.0 - smoothstep(0.6, 1.6, min(g.x, g.y));\n" +
        " float scan = 0.5 + 0.5 * sin(fragCoord.y * 0.9 - t * 30.0);\n" +
        " float fadeTrail = exp(-max(front - r, 0.0) * 2.2);\n" +
        " o = over(o, float3(0.0, 0.75, 0.78), inside * (grid * 0.32 + scan * 0.07) * (0.35 + 0.65 * fadeTrail));\n" +
        " o = over(o, float3(0.15, 0.95, 1.0), clamp(b1 + b2, 0.0, 1.0) * 0.85);\n" +
        " o = over(o, float3(0.0, 1.0, 0.78), radial * 0.8);\n" +
        " }\n" +
        " if (m == 15) {\n" +
        " float front = e * 1.25;\n" +
        " float reveal = 1.0 - smoothstep(front - 0.18, front + 0.02, r);\n" +
        " for (int i = 0; i < 3; i++) {\n" +
        " float fi = float(i);\n" +
        " float wave = sin(v.x * (4.0 + fi) + t * (3.0 + fi) + fi * 2.1) * 0.09\n" +
        " + sin(v.x * 9.0 - t * 4.0 + fi) * 0.025;\n" +
        " float center = -0.10 - fi * 0.22 - e * (0.25 + fi * 0.12) + wave;\n" +
        " float dy = v.y - center;\n" +
        " float band = exp(-dy * dy / (0.006 + fi * 0.002));\n" +
        " float curtain = dy < 0.0 ? exp(dy * 7.0) * 0.45 : 0.0;\n" +
        " float shimmer = 0.72 + 0.28 * noise(float2(v.x * 18.0 + fi * 4.0, t * 3.0));\n" +
        " float3 c = i == 0 ? float3(0.10, 1.0, 0.62) : (i == 1 ? float3(0.10, 0.65, 1.0) : float3(0.72, 0.30, 1.0));\n" +
        " o = over(o, c, (band * 0.65 + curtain) * shimmer * reveal);\n" +
        " }\n" +
        " o = over(o, float3(0.25, 0.95, 0.75), ring(r, front - 0.05, 0.08) * 0.35);\n" +
        " }\n" +
        " if (m == 16) {\n" +
        " float front = e * 1.12;\n" +
        " float x = r - front;\n" +
        " float w = ring(r, front, 0.075);\n" +
        " float w2 = ring(r, front - 0.16, 0.055) * 0.55;\n" +
        " float w3 = ring(r, front - 0.30, 0.04) * 0.28;\n" +
        " float wave = sin(x * 65.0) * w + sin((x + 0.16) * 65.0) * w2 + sin((x + 0.30) * 65.0) * w3;\n" +
        " float2 shift = dir * wave * R * 0.045;\n" +
        " float3 c = bg(fragCoord + shift);\n" +
        " float rim = pow(w, 3.0) * (0.35 + 0.35 * max(0.0, dot(dir, float2(-0.6, -0.8))));\n" +
        " o = over(o, c + float3(rim), clamp((w + w2 + w3) * 0.88, 0.0, 0.92));\n" +
        " o = over(o, float3(0.75, 0.90, 1.0), ring(r, front + 0.025, 0.008) * 0.55);\n" +
        " }\n" +
        " if (m == 17) {\n" +
        " float rad = 0.18 + 0.62 * e;\n" +
        " float spiral1 = sin(ang * 2.0 - r * 13.0 + t * 10.0);\n" +
        " float spiral2 = sin(ang * 2.0 + r * 10.0 - t * 8.0 + 1.5);\n" +
        " float body = ring(r, rad * 0.72, 0.22 + 0.12 * e);\n" +
        " float s1 = pow(0.5 + 0.5 * spiral1, 5.0) * body;\n" +
        " float s2 = pow(0.5 + 0.5 * spiral2, 7.0) * exp(-r * 2.2) * (1.0 - smoothstep(rad, rad + 0.2, r));\n" +
        " o = over(o, float3(0.05, 0.35, 1.0), body * 0.32);\n" +
        " o = over(o, float3(0.05, 0.90, 1.0), s1 * 0.9);\n" +
        " o = over(o, float3(0.25, 0.45, 1.0), s2 * 0.85);\n" +
        " o = over(o, float3(0.55, 0.95, 1.0), ring(r, rad, 0.018) * 0.65);\n" +
        " }\n" +
        " if (m == 18) {\n" +
        " float rad = 0.30 + 0.08 * sin(t * 6.0) + 0.55 * smoothstep(0.45, 1.0, t);\n" +
        " for (int i = 0; i < 3; i++) {\n" +
        " float fi = float(i);\n" +
        " float rr = rad - fi * 0.09;\n" +
        " float dirn = i == 1 ? -1.0 : 1.0;\n" +
        " float seg = fract((ang / 6.2831853) * (3.0 + fi) + t * dirn * (1.2 + fi * 0.3));\n" +
        " float arc = smoothstep(0.0, 0.08, seg) * (1.0 - smoothstep(0.55, 0.68, seg));\n" +
        " float line = ring(r, rr, 0.009 + aa) + ring(r, rr, 0.035) * 0.28;\n" +
        " float3 c = mix(float3(1.0, 0.98, 0.92), float3(0.55, 0.82, 1.0), fi * 0.45);\n" +
        " o = over(o, c, line * arc);\n" +
        " }\n" +
        " }\n" +
        " if (m == 19) {\n" +
        " float rad = 0.15 + 0.70 * e;\n" +
        " float halo = ring(r, rad, 0.035) + 0.35 * ring(r, rad, 0.12);\n" +
        " float plasma = 0.65 + 0.35 * sin(ang * 5.0 + t * 12.0 + fbm(v * 5.0) * 5.0);\n" +
        " o = over(o, mix(float3(0.65, 0.25, 1.0), float3(1.0, 0.35, 0.75), 0.5 + 0.5 * sin(ang * 2.0)), halo * plasma * 0.8);\n" +
        " for (int i = 0; i < 18; i++) {\n" +
        " float fi = float(i);\n" +
        " float h = hash21(float2(fi, 8.3));\n" +
        " float pr = (0.12 + 0.78 * h) * (0.25 + 0.85 * e);\n" +
        " float pa = fi * 2.39996 + t * (2.0 + 3.0 * (1.0 - h));\n" +
        " float2 p = float2(cos(pa), sin(pa)) * pr;\n" +
        " float d = length(v - p);\n" +
        " float tw = 0.55 + 0.45 * sin(t * 25.0 + fi * 3.0);\n" +
        " float star = exp(-d * d / 0.00010) + 0.35 * exp(-d * d / 0.0008);\n" +
        " o = over(o, mix(float3(0.75, 0.85, 1.0), float3(1.0, 0.85, 1.0), h), star * tw);\n" +
        " }\n" +
        " }\n" +
        " if (m == 20) {\n" +
        " for (int i = 0; i < 4; i++) {\n" +
        " float fi = float(i);\n" +
        " float local = clamp((t - fi * 0.09) / (1.0 - fi * 0.09), 0.0, 1.0);\n" +
        " float rr = 0.12 + 0.85 * (1.0 - pow(1.0 - local, 2.5));\n" +
        " float speed = pow(0.5 + 0.5 * sin(ang * 12.0 + fi * 1.7 - t * 8.0), 3.0);\n" +
        " float line = ring(r, rr, 0.012) + ring(r, rr - 0.035, 0.045) * (0.18 + 0.35 * speed);\n" +
        " float3 c = mod(fi, 2.0) < 0.5 ? float3(1.0, 0.48, 0.05) : float3(0.05, 0.55, 1.0);\n" +
        " o = over(o, c, line * (1.0 - local * 0.65) * step(0.001, local));\n" +
        " }\n" +
        " float streaks = pow(abs(cos(ang * 8.0)), 30.0) * smoothstep(0.1, 0.3, r) * (1.0 - smoothstep(0.3, 0.95, r));\n" +
        " o = over(o, float3(1.0, 0.65, 0.25), streaks * 0.35 * (1.0 - t));\n" +
        " }\n" +
        " if (m == 21) {\n" +
        " float rad = 0.16 + 0.68 * e;\n" +
        " float soft = ring(r, rad, 0.10);\n" +
        " float rim = ring(r, rad + 0.015, 0.012);\n" +
        " float spec = 0.45 + 0.55 * pow(0.5 + 0.5 * cos(ang + 2.2), 3.0);\n" +
        " o = over(o, float3(0.72, 0.84, 1.0), soft * 0.30);\n" +
        " o = over(o, float3(0.96, 0.98, 1.0), rim * spec * 0.75);\n" +
        " o = over(o, float3(0.80, 0.88, 1.0), (1.0 - smoothstep(0.0, rad, r)) * 0.10);\n" +
        " }\n" +
        " if (m == 22) {\n" +
        " float scale = 0.45 + 0.55 * e;\n" +
        " for (int i = 0; i < 3; i++) {\n" +
        " float fi = float(i);\n" +
        " float rr = (0.35 + fi * 0.25) * scale;\n" +
        " float n = 8.0 + fi * 6.0;\n" +
        " float seg = fract(ang / 6.2831853 * n + (i == 1 ? -t : t) * 0.8);\n" +
        " float on = step(0.22, seg);\n" +
        " float line = ring(r, rr, 0.007 + aa);\n" +
        " o = over(o, float3(0.0, 0.95, 1.0), line * on * 0.95);\n" +
        " o = over(o, float3(0.0, 0.55, 1.0), ring(r, rr, 0.03) * on * 0.2);\n" +
        " }\n" +
        " float ticks = step(0.72, fract(ang / 6.2831853 * 48.0 - t * 0.4));\n" +
        " float tickBand = step(0.48 * scale, r) * step(r, 0.54 * scale);\n" +
        " o = over(o, float3(1.0, 0.25, 0.65), ticks * tickBand * 0.9);\n" +
        " float cross = (1.0 - smoothstep(0.003, 0.008, min(abs(v.x), abs(v.y)))) * step(0.12, r) * step(r, 0.25 * scale);\n" +
        " o = over(o, float3(0.6, 1.0, 1.0), cross);\n" +
        " }\n" +
        " if (m == 23) {\n" +
        " for (int layer = 0; layer < 2; layer++) {\n" +
        " float fl = float(layer);\n" +
        " float a = ang + fl * 0.3927 + t * (layer == 0 ? 0.7 : -0.5);\n" +
        " float petal = pow(abs(cos(a * 4.0)), 1.6);\n" +
        " float edge = (0.12 + (0.62 - fl * 0.20) * e) * (0.28 + 0.72 * petal);\n" +
        " float fill = 1.0 - smoothstep(edge - 0.015, edge + 0.015, r);\n" +
        " float rim = ring(r, edge, 0.012);\n" +
        " float3 c = layer == 0 ? float3(0.0, 0.72, 0.62) : float3(0.25, 0.95, 1.0);\n" +
        " o = over(o, c, fill * (0.18 + 0.35 * r / max(edge, 0.01)));\n" +
        " o = over(o, mix(c, float3(1.0), 0.35), rim * 0.85);\n" +
        " }\n" +
        " for (int i = 0; i < 10; i++) {\n" +
        " float fi = float(i);\n" +
        " float a = fi * 0.628318 + 0.2;\n" +
        " float2 p = float2(cos(a), sin(a)) * (0.2 + 0.75 * e) + float2(0.0, -0.12 * t);\n" +
        " float d = length(v - p);\n" +
        " o = over(o, float3(0.75, 1.0, 0.85), exp(-d * d / 0.00012));\n" +
        " }\n" +
        " }\n" +
        " if (m == 24) {\n" +
        " o = over(o, float3(1.0, 0.75, 0.35), exp(-r * r / 0.015) * (1.0 - smoothstep(0.0, 0.3, t)));\n" +
        " for (int i = 0; i < 24; i++) {\n" +
        " float fi = float(i);\n" +
        " float h = hash21(float2(fi, 2.7));\n" +
        " float a = fi / 24.0 * 6.2831853 + h * 0.12;\n" +
        " float2 pd = float2(cos(a), sin(a));\n" +
        " float speed = 0.65 + 0.30 * h;\n" +
        " float3 c = mod(fi, 2.0) < 0.5 ? float3(1.0, 0.76, 0.22) : float3(1.0, 0.22, 0.72);\n" +
        " for (int j = 0; j < 3; j++) {\n" +
        " float fj = float(j);\n" +
        " float tt = max(0.0, t - fj * 0.035);\n" +
        " float ee = 1.0 - pow(1.0 - tt, 3.0);\n" +
        " float2 p = pd * speed * ee + float2(0.0, 0.18 * tt * tt);\n" +
        " float d = length(v - p);\n" +
        " float spark = exp(-d * d / (0.00009 - fj * 0.00002));\n" +
        " float twinkle = 0.7 + 0.3 * sin(t * 40.0 + fi * 4.0);\n" +
        " o = over(o, c, spark * twinkle * (1.0 - fj * 0.28));\n" +
        " }\n" +
        " }\n" +
        " o = over(o, float3(1.0, 0.45, 0.65), ring(r, 0.1 + 0.65 * e, 0.025) * 0.25);\n" +
        " }\n" +
        " if (m == 25) {\n" +
        " float reach = min(1.0, 0.15 + t * 2.8);\n" +
        " float flick = 0.72 + 0.28 * sin(floor(t * 18.0) * 7.3);\n" +
        " for (int i = 0; i < 7; i++) {\n" +
        " float fi = float(i);\n" +
        " float base = fi * 0.8976 + 0.15 * sin(fi * 3.1);\n" +
        " float along = dot(v, float2(cos(base), sin(base)));\n" +
        " float side = dot(v, float2(-sin(base), cos(base)));\n" +
        " float seed = floor(t * 12.0);\n" +
        " float jag = (noise(float2(along * 12.0, fi * 5.0 + seed)) - 0.5) * 0.20\n" +
        " + (noise(float2(along * 31.0, fi * 3.0 + seed + 9.0)) - 0.5) * 0.07;\n" +
        " float mask = step(0.0, along) * (1.0 - smoothstep(reach - 0.08, reach, along));\n" +
        " float d = abs(side - jag);\n" +
        " float bolt = exp(-d * d / 0.000025) + 0.45 * exp(-d * d / 0.0007);\n" +
        " float branchSide = side - jag - max(0.0, along - 0.42) * 0.65;\n" +
        " float bd = abs(branchSide);\n" +
        " float branch = step(0.42, along) * (1.0 - smoothstep(0.55, 0.75, along))\n" +
        " * (exp(-bd * bd / 0.000015) + 0.3 * exp(-bd * bd / 0.0004));\n" +
        " o = over(o, float3(0.45, 0.35, 1.0), clamp(bolt + branch, 0.0, 1.0) * mask * flick * 0.65);\n" +
        " o = over(o, float3(0.85, 0.95, 1.0), exp(-d * d / 0.000012) * mask * flick);\n" +
        " }\n" +
        " o = over(o, float3(0.4, 0.7, 1.0), exp(-r * r / 0.008) * 0.8);\n" +
        " }\n" +
        " if (m == 26) {\n" +
        " float rad = 0.28 + 0.42 * e;\n" +
        " float n = fbm(float2(cos(ang), sin(ang)) * 2.5 + float2(r * 4.0 - t * 2.0, t * 1.5));\n" +
        " float aura = ring(r + (n - 0.5) * 0.16, rad, 0.10);\n" +
        " o = over(o, mix(float3(0.25, 0.35, 1.0), float3(0.75, 0.30, 1.0), n), aura * 0.75);\n" +
        " o = over(o, float3(0.65, 0.60, 1.0), ring(r, rad * 0.72, 0.008) * 0.8);\n" +
        " float sectors = 12.0;\n" +
        " float a = ang / 6.2831853 * sectors + t * 0.6;\n" +
        " float id = floor(a);\n" +
        " float2 q = float2((fract(a) - 0.5) * 6.2831853 * rad / sectors, r - rad * 0.86);\n" +
        " float glyph = 1.0 - smoothstep(0.004, 0.009, abs(q.x));\n" +
        " glyph *= step(abs(q.y), 0.035);\n" +
        " float bar = (1.0 - smoothstep(0.004, 0.009, abs(q.y - (hash21(float2(id, 1.0)) - 0.5) * 0.04))) * step(abs(q.x), 0.025);\n" +
        " float shimmer = 0.55 + 0.45 * sin(t * 18.0 + id * 1.9);\n" +
        " o = over(o, float3(0.85, 0.80, 1.0), max(glyph, bar) * shimmer);\n" +
        " }\n" +
        " if (m == 27) {\n" +
        " float outer = 0.20 + 0.72 * e;\n" +
        " float inside = 1.0 - smoothstep(outer - 0.03, outer + 0.03, r);\n" +
        " float swirl = ang + 3.0 * (1.0 - r) + t * 4.0;\n" +
        " float bands = 0.5 + 0.5 * sin(log(r + 0.04) * 12.0 + t * 14.0 + sin(swirl * 3.0) * 0.8);\n" +
        " float rings = pow(bands, 8.0);\n" +
        " o = over(o, float3(0.01, 0.03, 0.16), inside * 0.78);\n" +
        " o = over(o, mix(float3(0.05, 0.25, 1.0), float3(0.30, 0.75, 1.0), r), rings * inside * 0.85);\n" +
        " o = over(o, float3(0.20, 0.45, 1.0), ring(r, outer, 0.025) * 0.9);\n" +
        " o = over(o, float3(0.0), (1.0 - smoothstep(0.0, 0.12, r)) * inside * 0.8);\n" +
        " }\n" +
        " if (m == 28) {\n" +
        " float rad = 0.22 + 0.62 * e;\n" +
        " float inside = 1.0 - smoothstep(rad - aa, rad + aa, r);\n" +
        " float z = sqrt(max(0.0, 1.0 - (r * r) / max(rad * rad, 0.0001)));\n" +
        " float lat = v.y / max(rad, 0.001);\n" +
        " float curved = asin(clamp(lat, -1.0, 1.0));\n" +
        " float lines = pow(0.5 + 0.5 * cos(curved * 16.0 - t * 10.0), 12.0);\n" +
        " float lon = pow(0.5 + 0.5 * cos(asin(clamp(v.x / max(rad * sqrt(max(0.05, 1.0 - lat * lat)), 0.001), -1.0, 1.0)) * 6.0 + t * 5.0), 16.0);\n" +
        " float scanPos = sin(t * 6.2831853 - 1.5708);\n" +
        " float scan = ring(lat, scanPos, 0.10);\n" +
        " o = over(o, float3(0.05, 0.85, 0.55), inside * (0.10 + lines * 0.55 + lon * 0.18) * (0.45 + 0.55 * z));\n" +
        " o = over(o, float3(0.55, 1.0, 0.80), inside * scan * 0.55);\n" +
        " o = over(o, float3(0.20, 1.0, 0.65), ring(r, rad, 0.012) * 0.9);\n" +
        " }\n" +
        " if (m == 29) {\n" +
        " for (int i = 0; i < 3; i++) {\n" +
        " float fi = float(i);\n" +
        " float a = t * (0.8 + fi * 0.3) + fi * 2.0;\n" +
        " float2 q = float2(rot2x(v, a), rot2y(v, a));\n" +
        " float n = fbm(q * (3.0 + fi) + float2(fi * 4.7, -t * 1.8));\n" +
        " float spread = 0.18 + (0.55 + fi * 0.12) * e;\n" +
        " float density = (1.0 - smoothstep(spread * 0.25, spread, r + (n - 0.5) * 0.45));\n" +
        " float puff = smoothstep(0.25, 0.75, n + density * 0.35) * density;\n" +
        " float3 c = mix(float3(0.55, 0.58, 0.68), float3(0.90, 0.88, 0.95), fi * 0.5);\n" +
        " o = over(o, c, puff * 0.52);\n" +
        " }\n" +
        " }\n" +
        " if (m == 30) {\n" +
        " float spread = 0.65 + 0.35 * e;\n" +
        " float2 q = v / spread;\n" +
        " float ridgeR = length(float2(q.x * 1.12, q.y * 0.92));\n" +
        " float distort = 0.025 * sin(q.x * 9.0 + q.y * 5.0);\n" +
        " float ridges = pow(0.5 + 0.5 * cos((ridgeR + distort) * 75.0), 10.0);\n" +
        " float mask = (1.0 - smoothstep(0.48, 0.62, ridgeR)) * smoothstep(0.03, 0.10, ridgeR);\n" +
        " float reveal = 1.0 - smoothstep(e * 1.2 - 0.1, e * 1.2, ridgeR);\n" +
        " float breaks = smoothstep(-0.8, -0.4, sin(ang * 3.0 + ridgeR * 12.0));\n" +
        " o = over(o, float3(0.92, 0.96, 1.0), ridges * mask * reveal * breaks * 0.9);\n" +
        " o = over(o, float3(0.75, 0.85, 1.0), ring(r, 0.25 + 0.65 * e, 0.008) * 0.35);\n" +
        "}\n" +
        " if (m == 31) {\n" +
        " float rad = 0.18 + 0.60 * e;\n" +
        " o = over(o, float3(0.45, 0.88, 1.0), ring(r, rad, 0.13) * 0.38);\n" +
        " o = over(o, float3(0.90, 0.98, 1.0), ring(r, rad, 0.015) * 0.65);\n" +
        " o = over(o, float3(0.75, 0.95, 1.0), exp(-r * r / 0.025) * 0.65);\n" +
        " for (int i = 0; i < 22; i++) {\n" +
        " float fi = float(i);\n" +
        " float h = hash21(float2(fi, 31.7));\n" +
        " float a = fi * 2.39996 + 0.25 * t;\n" +
        " float2 p = float2(cos(a), sin(a)) * ((0.15 + 0.78 * h) * (0.30 + 0.70 * e));\n" +
        " float2 q = abs(v - p);\n" +
        " float tw = 0.45 + 0.55 * (0.5 + 0.5 * sin(t * 22.0 + fi * 2.7));\n" +
        " float crossStar = exp(-q.x * 95.0) * exp(-q.y * 24.0) + exp(-q.y * 95.0) * exp(-q.x * 24.0);\n" +
        " float core = exp(-dot(q, q) / 0.00012);\n" +
        " o = over(o, mix(float3(0.55, 0.90, 1.0), float3(1.0), h), (crossStar * 0.65 + core) * tw);\n" +
        " }\n" +
        " }\n" +
        " if (m == 32) {\n" +
        " float pulse = 0.035 * sin(t * 18.0) * (1.0 - t);\n" +
        " float r1 = 0.20 + 0.70 * e + pulse;\n" +
        " float r2 = 0.12 + 0.52 * e - pulse;\n" +
        " float n1 = ring(r, r1, 0.012) + 0.40 * ring(r, r1, 0.055);\n" +
        " float n2 = ring(r, r2, 0.012) + 0.40 * ring(r, r2, 0.055);\n" +
        " float seg = 0.72 + 0.28 * sin(ang * 3.0 + t * 9.0);\n" +
        " o = over(o, float3(0.0, 0.92, 1.0), n1 * seg);\n" +
        " o = over(o, float3(1.0, 0.05, 0.72), n2 * (1.0 - 0.25 * sin(ang * 3.0 - t * 9.0)));\n" +
        " o = over(o, float3(1.0), (ring(r, r1, 0.004) + ring(r, r2, 0.004)) * 0.7);\n" +
        " }\n" +
        " if (m == 33) {\n" +
        " for (int i = 0; i < 3; i++) {\n" +
        " float fi = float(i);\n" +
        " float sectors = 18.0 + fi * 7.0;\n" +
        " float a = (ang / 6.2831853 + 0.5) * sectors + fi * 0.37;\n" +
        " float id = floor(a);\n" +
        " float h = hash21(float2(mod(id, sectors), fi + 33.0));\n" +
        " float head = (0.25 + 0.75 * h) * (0.15 + 1.05 * e);\n" +
        " float len = 0.18 + 0.28 * h;\n" +
        " float along = smoothstep(head - len, head, r) * (1.0 - smoothstep(head, head + 0.015, r));\n" +
        " float lateral = abs(fract(a) - 0.5) / sectors * 6.2831853 * r;\n" +
        " float streak = along * (1.0 - smoothstep(0.002, 0.010 + 0.012 * r, lateral));\n" +
        " float3 c = mix(float3(1.0, 0.30, 0.0), float3(1.0, 0.78, 0.30), along * along);\n" +
        " o = over(o, c, streak * smoothstep(0.04, 0.14, r));\n" +
        " }\n" +
        " for (int i = 0; i < 12; i++) {\n" +
        " float fi = float(i);\n" +
        " float h = hash21(float2(fi, 4.1));\n" +
        " float a = fi * 0.5236 + h * 0.3;\n" +
        " float2 p = float2(cos(a), sin(a)) * (0.12 + (0.45 + 0.45 * h) * e);\n" +
        " float d = length(v - p);\n" +
        " o = over(o, float3(1.0, 0.72, 0.25), exp(-d * d / 0.00010));\n" +
        " }\n" +
        " o = over(o, float3(1.0, 0.48, 0.02), ring(r, 0.16 + 0.12 * e, 0.025) * 0.9);\n" +
        " }\n" +
        " if (m == 34) {\n" +
        " float reach = 0.20 + 0.75 * e;\n" +
        " float longRays = pow(abs(cos(ang * 4.0 + t * 0.8)), 40.0);\n" +
        " float shortRays = pow(abs(cos(ang * 6.0 - t * 1.1 + 0.5)), 60.0);\n" +
        " float fall1 = 1.0 - smoothstep(reach * 0.15, reach, r);\n" +
        " float fall2 = 1.0 - smoothstep(reach * 0.10, reach * 0.72, r);\n" +
        " o = over(o, float3(0.65, 0.30, 1.0), shortRays * fall2 * 0.95);\n" +
        " o = over(o, float3(1.0, 0.78, 0.25), longRays * fall1);\n" +
        " o = over(o, mix(float3(1.0, 0.75, 0.25), float3(0.70, 0.35, 1.0), 0.5 + 0.5 * sin(ang * 2.0)), exp(-r * r / (0.015 + 0.08 * e)) * 0.65);\n" +
        " o = over(o, float3(1.0, 0.95, 0.80), exp(-r * r / 0.006));\n" +
        " o = over(o, float3(0.78, 0.55, 1.0), ring(r, reach * 0.85, 0.008) * 0.45);\n" +
        " }\n" +
        " if (m == 35) {\n" +
        " float snap = 1.0 - pow(1.0 - clamp(t * 1.8, 0.0, 1.0), 4.0);\n" +
        " float rad = 0.22 + 0.55 * snap;\n" +
        " float zig = abs(fract(ang / 6.2831853 * 16.0) - 0.5) * 2.0 - 0.5;\n" +
        " float jag = (noise(float2(cos(ang) * 5.0 + floor(t * 16.0), sin(ang) * 5.0)) - 0.5) * 0.07;\n" +
        " float bolt = rad + zig * 0.13 + jag;\n" +
        " float flash = 0.75 + 0.25 * cos(t * 55.0);\n" +
        " o = over(o, float3(1.0, 0.88, 0.05), (ring(r, bolt, 0.012) + 0.35 * ring(r, bolt, 0.05)) * flash);\n" +
        " float inner = rad * 0.62 - zig * 0.08;\n" +
        " o = over(o, float3(0.0, 0.90, 1.0), (ring(r, inner, 0.010) + 0.30 * ring(r, inner, 0.04)) * flash);\n" +
        " float dart = pow(0.5 + 0.5 * cos(ang * 8.0), 30.0);\n" +
        " float band = smoothstep(inner, inner + 0.03, r) * (1.0 - smoothstep(bolt - 0.02, bolt, r));\n" +
        " o = over(o, float3(0.65, 1.0, 0.75), dart * band * 0.65);\n" +
        " }\n" +
        " if (m == 36) {\n" +
        " for (int i = 0; i < 4; i++) {\n" +
        " float fi = float(i);\n" +
        " float local = clamp((t - fi * 0.10) / (1.0 - fi * 0.10), 0.0, 1.0);\n" +
        " float le = 1.0 - pow(1.0 - local, 2.0);\n" +
        " float2 q = float2(v.x, v.y * 1.08);\n" +
        " float rr = length(q);\n" +
        " float rad = 0.10 + (0.82 - fi * 0.08) * le;\n" +
        " float crest = ring(rr, rad, 0.022 + fi * 0.004);\n" +
        " float body = ring(rr, rad - 0.035, 0.065);\n" +
        " float3 pearl = mix(float3(0.78, 0.90, 1.0), float3(1.0, 0.86, 0.94), 0.5 + 0.5 * sin(ang + fi * 1.7 + t * 3.0));\n" +
        " pearl = mix(pearl, float3(0.78, 1.0, 0.91), 0.25 + 0.25 * cos(ang * 2.0 - fi));\n" +
        " float vis = step(0.001, local) * (1.0 - fi * 0.16);\n" +
        " float3 c = uHasBg > 0.5 ? mix(bg(fragCoord + dir * crest * R * 0.025), pearl, 0.55) : pearl;\n" +
        " o = over(o, c, body * 0.22 * vis);\n" +
        " o = over(o, pearl, crest * (0.55 + 0.30 * sin(ang - 0.8)) * vis);\n" +
        " }\n" +
        " }\n" +
        " if (m == 37) {\n" +
        " float hexAng = mod(ang + 3.14159265, 1.04719755) - 0.52359877;\n" +
        " float hexR = r * cos(hexAng) / 0.8660254;\n" +
        " for (int i = 0; i < 3; i++) {\n" +
        " float fi = float(i);\n" +
        " float local = clamp(t * 1.35 - fi * 0.13, 0.0, 1.0);\n" +
        " float rad = 0.15 + 0.78 * (1.0 - pow(1.0 - local, 3.0));\n" +
        " float surge = 0.025 * sin(ang * 6.0 + t * 20.0 + fi);\n" +
        " float d = hexR + surge;\n" +
        " float line = ring(d, rad, 0.014) + 0.38 * ring(d, rad, 0.05);\n" +
        " float cut = 0.35 + 0.65 * step(0.18, fract(ang / 6.2831853 * 6.0 + fi * 0.33 + t * (i == 1 ? -1.0 : 1.0)));\n" +
        " float3 c = i == 1 ? float3(0.05, 0.40, 1.0) : float3(0.65, 0.10, 1.0);\n" +
        " o = over(o, c, line * cut * step(0.001, local));\n" +
        " }\n" +
        " float claw = pow(0.5 + 0.5 * sin(ang * 3.0 + r * 5.0), 18.0);\n" +
        " o = over(o, float3(0.30, 0.45, 1.0), claw * ring(r, 0.30 + 0.25 * e, 0.20) * 0.75);\n" +
        " }\n" +
        " if (m == 38) {\n" +
        " float breath = 0.42 + 0.16 * sin(t * 6.2831853 - 1.5708) + 0.18 * e;\n" +
        " for (int i = 0; i < 3; i++) {\n" +
        " float fi = float(i);\n" +
        " float harmonic = 0.035 * sin(ang * (3.0 + fi) + t * (5.0 + fi) + fi * 1.4)\n" +
        " + 0.018 * sin(ang * (5.0 + fi) - t * 4.0);\n" +
        " float rad = breath + fi * 0.065 + harmonic;\n" +
        " float3 c = mix(float3(0.05, 0.45, 1.0), float3(0.40, 0.82, 1.0), fi * 0.45);\n" +
        " o = over(o, c, ring(r, rad, 0.018) * (0.85 - fi * 0.2) + ring(r, rad, 0.09) * 0.16);\n" +
        " }\n" +
        " o = over(o, float3(0.10, 0.50, 1.0), (1.0 - smoothstep(0.0, breath, r)) * 0.16);\n" +
        " }\n" +
        " if (m == 39) {\n" +
        " float rad = 0.28 + 0.58 * e;\n" +
        " float facets = abs(fract(ang / 6.2831853 * 12.0 + t * 0.4) - 0.5);\n" +
        " float crystal = rad * (1.0 - facets * 0.10);\n" +
        " float3 rainbow = spectrum(ang / 6.2831853 + t * 0.65);\n" +
        " float band = ring(r, crystal, 0.045);\n" +
        " o = over(o, spectrum(ang / 6.2831853 + (r - crystal) * 5.0 + t * 0.65), band * 0.72);\n" +
        " o = over(o, float3(1.0), ring(r, crystal + 0.035, 0.005) * 0.85);\n" +
        " o = over(o, rainbow, ring(r, crystal - 0.04, 0.006) * 0.75);\n" +
        " float glint = pow(0.5 + 0.5 * cos(ang - t * 8.0), 24.0);\n" +
        " o = over(o, float3(1.0), glint * ring(r, crystal, 0.07) * 0.9);\n" +
        " o = over(o, spectrum(-ang / 6.2831853 + 0.5), ring(r, rad * 0.48, 0.008) * 0.35);\n" +
        " }\n" +
        " if (m == 40) {\n" +
        " float rad = 0.22 + 0.55 * e;\n" +
        " float wobble = 0.06 * sin(ang * 3.0 + t * 3.0) + 0.04 * cos(ang * 2.0 - t * 4.0);\n" +
        " float aura = 1.0 - smoothstep(rad * 0.15, rad + 0.22, r + wobble);\n" +
        " float3 pastel = mix(float3(1.0), spectrum(ang / 6.2831853 + r * 0.7 - t * 0.5), 0.48);\n" +
        " o = over(o, pastel, aura * aura * 0.68);\n" +
        " float3 pastel2 = mix(float3(1.0), spectrum(-ang / 6.2831853 + 0.35 + t * 0.4), 0.55);\n" +
        " o = over(o, pastel2, ring(r, rad * 0.78 + wobble, 0.12) * 0.42);\n" +
        " o = over(o, float3(1.0, 0.96, 0.98), exp(-r * r / 0.04) * 0.35);\n" +
        " }\n" +
        " if (m == 41) {\n" +
        " float scale = 0.92 + 0.08 * e;\n" +
        " float2 q = v / scale;\n" +
        " float rr = length(q);\n" +
        " float u = fract(ang / 6.2831853 + 0.25);\n" +
        " float seg = floor(u * 8.0);\n" +
        " float f = fract(u * 8.0);\n" +
        " float gap = smoothstep(0.04, 0.09, f) * (1.0 - smoothstep(0.76, 0.82, f));\n" +
        " float chase = floor(t * 16.0);\n" +
        " float lit = mod(seg + chase, 4.0) < 2.0 ? 1.0 : 0.30;\n" +
        " float outer = (ring(rr, 0.62, 0.022) + 0.28 * ring(rr, 0.62, 0.065)) * gap * lit;\n" +
        " float innerArc = step(0.15, u) * step(u, 0.45) + step(0.65, u) * step(u, 0.90);\n" +
        " float inner = (ring(rr, 0.38, 0.020) + 0.25 * ring(rr, 0.38, 0.055)) * innerArc\n" +
        " * (0.55 + 0.45 * step(0.0, sin(t * 28.0)));\n" +
        " float bar = (1.0 - smoothstep(0.014, 0.022, abs(q.x))) * step(0.72, q.y) * step(q.y, 0.90);\n" +
        " float dots = 0.0;\n" +
        " for (int i = 0; i < 5; i++) {\n" +
        " float fi = float(i);\n" +
        " float2 p = float2((fi - 2.0) * 0.09, -0.82);\n" +
        " dots += 1.0 - smoothstep(0.018, 0.026, length(q - p));\n" +
        " }\n" +
        " dots *= 0.4 + 0.6 * step(0.0, cos(t * 24.0));\n" +
        " o = over(o, float3(1.0), clamp(outer + inner + bar * 0.9 + dots, 0.0, 1.0));\n" +
        " }\n" +
        " if (m == 42) {\n" +
        " float rad = 0.04 + 0.92 * e;\n" +
        " float coronaNoise = fbm(float2(cos(ang), sin(ang)) * 3.0 + float2(t * 1.5, -t));\n" +
        " float rays = 0.55 + 0.45 * pow(0.5 + 0.5 * sin(ang * 11.0 + coronaNoise * 6.0 + t * 2.0), 3.0);\n" +
        " float outside = max(r - rad, 0.0);\n" +
        " float corona = exp(-outside / (0.025 + 0.045 * coronaNoise)) * smoothstep(rad - 0.006, rad + 0.004, r);\n" +
        " float disk = 1.0 - smoothstep(rad - 0.008, rad, r);\n" +
        " o = over(o, float3(0.015, 0.012, 0.025), disk * 0.62);\n" +
        " o = over(o, float3(1.0, 0.55, 0.08), corona * rays * 0.85);\n" +
        " o = over(o, float3(1.0, 0.88, 0.48), ring(r, rad, 0.008 + aa));\n" +
        " float diamond = pow(0.5 + 0.5 * cos(ang + 2.3 - t * 2.0), 40.0);\n" +
        " o = over(o, float3(1.0, 0.97, 0.82), diamond * ring(r, rad, 0.035));\n" +
        " o = over(o, float3(1.0, 0.65, 0.18), exp(-outside * 5.0) * (1.0 - disk) * 0.16);\n" +
        " }\n" +
        " if (m == 43) {\n" +
        " float front = 0.05 + 1.15 * e;\n" +
        " float reveal = 1.0 - smoothstep(front - 0.18, front + 0.02, r);\n" +
        " float twist = ang + 5.0 * (1.0 - smoothstep(0.0, 1.0, r)) - t * 7.0;\n" +
        " float2 q = float2(cos(twist), sin(twist)) * r;\n" +
        " float n = fbm(q * 4.5 + float2(t * 1.2, -t * 0.8));\n" +
        " float p1 = 0.5 + 0.5 * sin(twist * 3.0 + r * 12.0 + n * 5.0 - t * 6.0);\n" +
        " float p2 = 0.5 + 0.5 * sin(twist * 2.0 - r * 9.0 - n * 4.0 + t * 5.0);\n" +
        " float a1 = pow(p1, 4.0);\n" +
        " float a2 = pow(p2, 5.0);\n" +
        " o = over(o, float3(0.12, 0.0, 0.20), reveal * 0.28);\n" +
        " o = over(o, float3(1.0, 0.05, 0.72), a1 * reveal * 0.72);\n" +
        " o = over(o, float3(0.0, 0.90, 1.0), a2 * reveal * 0.72);\n" +
        " o = over(o, mix(float3(1.0, 0.2, 0.8), float3(0.1, 0.9, 1.0), n), ring(r, front, 0.035) * 0.65);\n" +
        " }\n";

    private static final String PART_2 =
        " if (m == 44) {\n" +
        " float front = 0.04 + 1.15 * e;\n" +
        " float cell = max(10.0, min(uResolution.x, uResolution.y) / 32.0);\n" +
        " float2 grid = floor(fragCoord / cell);\n" +
        " float2 local = fract(fragCoord / cell);\n" +
        " float h = hash21(float2(grid.x, 7.0));\n" +
        " float speed = 5.0 + h * 9.0;\n" +
        " float rows = max(uResolution.y / cell, 1.0);\n" +
        " float head = fract(h * 3.7 + t * speed / max(rows, 1.0) * 2.0) * (rows + 12.0);\n" +
        " float behind = head - grid.y;\n" +
        " float trail = behind >= 0.0 ? exp(-behind * 0.22) : 0.0;\n" +
        " float cr = length((grid + 0.5) * cell - uCenter) / R;\n" +
        " float inside = 1.0 - smoothstep(front - 0.04, front, cr);\n" +
        " float wave = ring(cr, front, 0.055);\n" +
        " float gh = hash21(grid + floor(t * 12.0));\n" +
        " float2 sub = floor(local * 5.0);\n" +
        " float bits = step(0.48, hash21(sub + grid * 3.1 + floor(t * 10.0)));\n" +
        " float glyphMask = step(0.16, local.x) * step(local.x, 0.84) * step(0.12, local.y) * step(local.y, 0.88);\n" +
        " float glyph = bits * glyphMask;\n" +
        " float2 edge = min(local, 1.0 - local);\n" +
        " float gridLine = 1.0 - smoothstep(0.0, 0.07, min(edge.x, edge.y));\n" +
        " float3 c = mix(float3(0.0, 1.0, 0.45), float3(0.0, 0.90, 1.0), step(0.72, h));\n" +
        " o = over(o, c, inside * (glyph * (0.18 + 0.78 * trail) * (0.65 + 0.35 * gh) + gridLine * 0.16));\n" +
        " o = over(o, float3(0.15, 1.0, 0.85), wave * (0.25 + 0.65 * glyph + 0.35 * gridLine));\n" +
        " float bright = behind >= 0.0 && behind < 1.0 ? 1.0 : 0.0;\n" +
        " o = over(o, float3(0.75, 1.0, 0.90), bright * glyph * inside * 0.8);\n" +
        " }\n" +
        " if (m == 45) {\n" +
        " o = over(o, float3(1.0, 0.65, 0.80), ring(r, 0.15 + 0.45 * e, 0.12) * 0.18);\n" +
        " for (int i = 0; i < 20; i++) {\n" +
        " float fi = float(i);\n" +
        " float h = hash21(float2(fi, 45.3));\n" +
        " float h2 = hash21(float2(fi, 12.9));\n" +
        " float a = fi * 2.39996 + t * (1.4 + h);\n" +
        " float dist = (0.20 + 0.68 * h) * (0.18 + 0.82 * e);\n" +
        " float2 p = float2(cos(a), sin(a)) * dist + float2(0.10 * t, 0.16 * t * t);\n" +
        " float2 q = v - p;\n" +
        " float spin = fi + t * (3.0 + 4.0 * h2);\n" +
        " q = float2(rot2x(q, spin), rot2y(q, spin));\n" +
        " float size = 0.045 + 0.035 * h2;\n" +
        " q /= size;\n" +
        " q.x /= 0.65 + 0.35 * abs(cos(t * 6.0 + fi));\n" +
        " float width = 0.62 * (0.75 - 0.35 * q.y);\n" +
        " float shape = length(float2(q.x / max(width, 0.15), q.y));\n" +
        " float petal = 1.0 - smoothstep(0.82, 1.0, shape);\n" +
        " float notch = length(float2(q.x, q.y + 1.05));\n" +
        " petal *= smoothstep(0.20, 0.34, notch);\n" +
        " float3 c = mix(float3(1.0, 0.48, 0.70), float3(1.0, 0.86, 0.93), clamp(0.5 - q.y * 0.45, 0.0, 1.0));\n" +
        " float glow = exp(-dot(q, q) * 0.65) * 0.12;\n" +
        " o = over(o, float3(1.0, 0.60, 0.78), glow);\n" +
        " o = over(o, c, petal * 0.96);\n" +
        " }\n" +
        " }\n" +
        " if (m == 46) {\n" +
        " float front = 0.08 + 0.95 * e;\n" +
        " float reveal = 1.0 - smoothstep(front - 0.22, front + 0.02, r);\n" +
        " for (int i = 0; i < 4; i++) {\n" +
        " float fi = float(i);\n" +
        " float wob = sin(ang * (2.0 + fi) + t * 3.2 + fi * 1.7) * (0.05 + 0.03 * fi);\n" +
        " float wob2 = sin(ang * 3.0 - t * 2.1 + fi * 0.9) * 0.035;\n" +
        " float rc = (0.16 + fi * 0.17) * (0.35 + 0.65 * e) + wob + wob2;\n" +
        " float band = ring(r, rc, 0.030 + 0.012 * fi);\n" +
        " float haze = ring(r, rc, 0.11);\n" +
        " float3 c = mix(float3(0.10, 0.95, 0.62), float3(0.62, 0.36, 1.0), fi / 3.0);\n" +
        " float shimmer = 0.7 + 0.3 * sin(ang * 5.0 + fi * 2.0 - t * 6.0);\n" +
        " o = over(o, c, haze * 0.22 * reveal);\n" +
        " o = over(o, mix(c, float3(1.0), 0.35), band * 0.85 * shimmer * reveal);\n" +
        " }\n" +
        " o = over(o, float3(0.75, 1.0, 0.9), exp(-r * 9.0) * (1.0 - t) * 0.8);\n" +
        " }\n" +
        " if (m == 47) {\n" +
        " float front = 0.05 + 0.95 * e;\n" +
        " float sweep = fract(t * 1.6) * 6.2831853 - 3.14159265;\n" +
        " float da = mod(ang - sweep + 3.14159265, 6.2831853);\n" +
        " float beam = pow(1.0 - da / 6.2831853, 7.0) * (1.0 - smoothstep(front - 0.05, front, r)) * smoothstep(0.02, 0.12, r);\n" +
        " float rings = 0.0;\n" +
        " for (int i = 0; i < 3; i++) {\n" +
        " float fi = float(i);\n" +
        " rings += ring(r, front - fi * 0.16, 0.010 + aa) * (1.0 - fi * 0.3) * step(0.0, front - fi * 0.16);\n" +
        " }\n" +
        " float spokes = pow(abs(cos(ang * 6.0)), 60.0) * (1.0 - smoothstep(front - 0.1, front, r)) * 0.5;\n" +
        " float ticks = pow(abs(cos(ang * 36.0)), 40.0) * ring(r, front, 0.035);\n" +
        " float2 g = abs(v);\n" +
        " float bracket = 0.0;\n" +
        " float bx = step(front * 0.62, g.x) * step(g.x, front * 0.78) * step(front * 0.62, g.y) * (1.0 - smoothstep(front * 0.64, front * 0.66, g.y));\n" +
        " float by = step(front * 0.62, g.y) * step(g.y, front * 0.78) * step(front * 0.62, g.x) * (1.0 - smoothstep(front * 0.64, front * 0.66, g.x));\n" +
        " bracket = clamp(bx + by, 0.0, 1.0);\n" +
        " o = over(o, float3(1.0, 0.05, 0.22), beam * 0.75);\n" +
        " o = over(o, float3(1.0, 0.12, 0.30), rings * 0.9);\n" +
        " o = over(o, float3(0.0, 0.95, 1.0), (spokes + ticks) * 0.8);\n" +
        " o = over(o, float3(1.0, 0.15, 0.55), bracket * 0.9);\n" +
        " o = over(o, float3(1.0, 0.85, 0.9), exp(-r * 14.0) * (1.0 - t) * 0.9);\n" +
        " }\n" +
        " if (m == 48) {\n" +
        " float front = e * 1.0;\n" +
        " for (int i = 0; i < 4; i++) {\n" +
        " float fi = float(i);\n" +
        " float rc = front - fi * 0.15;\n" +
        " if (rc <= 0.0) continue;\n" +
        " float body = smoothstep(rc - 0.13, rc, r) * (1.0 - smoothstep(rc, rc + 0.012, r));\n" +
        " float crest = ring(r, rc, 0.012 + aa);\n" +
        " float inner = ring(r, rc - 0.035, 0.010);\n" +
        " float2 shift = dir * R * 0.018 * body;\n" +
        " float3 refr = float3(bg(fragCoord + shift).r, bg(fragCoord + shift * 0.5).g, bg(fragCoord).b);\n" +
        " o = over(o, mix(refr, float3(0.20, 0.48, 1.0), 0.45), body * (0.34 - fi * 0.06));\n" +
        " o = over(o, float3(0.78, 0.92, 1.0), crest * (0.95 - fi * 0.18));\n" +
        " o = over(o, float3(0.45, 0.72, 1.0), inner * 0.35);\n" +
        " }\n" +
        " o = over(o, float3(0.85, 0.95, 1.0), exp(-r * 10.0) * (1.0 - smoothstep(0.0, 0.35, t)) * 0.7);\n" +
        " }\n" +
        " if (m == 49) {\n" +
        " float bloom = smoothstep(0.0, 0.55, t);\n" +
        " float petals = 6.0;\n" +
        " float rot = t * 0.9;\n" +
        " float shape = 0.30 + 0.16 * cos(ang * petals + rot) + 0.03 * sin(ang * petals * 2.0 - rot);\n" +
        " float pr = shape * (0.25 + 0.75 * bloom);\n" +
        " float inside = 1.0 - smoothstep(pr - 0.03, pr + 0.03, r);\n" +
        " float edge = ring(r, pr, 0.018 + aa);\n" +
        " float hue = 0.5 + 0.5 * cos(ang * petals + rot);\n" +
        " float3 pastel = mix(float3(0.78, 0.72, 1.0), float3(0.66, 0.86, 1.0), hue);\n" +
        " pastel = mix(pastel, float3(1.0, 0.80, 0.90), 0.35 * (0.5 + 0.5 * sin(ang * 2.0 + t * 2.0)));\n" +
        " float shade = 0.55 + 0.45 * (1.0 - r / max(pr, 0.01));\n" +
        " o = over(o, pastel, inside * 0.62 * shade);\n" +
        " o = over(o, mix(pastel, float3(1.0), 0.5), edge * 0.7);\n" +
        " float pr2 = pr * 1.28 + 0.06 * e;\n" +
        " float outer = ring(r, pr2, 0.05) * (0.5 + 0.5 * cos(ang * petals + rot + 3.14159));\n" +
        " o = over(o, float3(0.90, 0.84, 1.0), outer * 0.35 * bloom);\n" +
        " float core = 1.0 - smoothstep(0.05, 0.11 * (0.4 + 0.6 * bloom), r);\n" +
        " o = over(o, float3(1.0, 0.97, 1.0), core * 0.9);\n" +
        " }\n" +
        " if (m == 50) {\n" +
        " float front = 0.03 + 1.2 * e;\n" +
        " float cell = max(11.0, min(uResolution.x, uResolution.y) / 30.0);\n" +
        " float2 rel = fragCoord - uCenter;\n" +
        " float sectors = 72.0;\n" +
        " float a = (ang / 6.2831853 + 0.5) * sectors;\n" +
        " float sid = floor(a);\n" +
        " float h = hash21(float2(sid, 50.7));\n" +
        " float lateral = abs(fract(a) - 0.5) / sectors * 6.2831853;\n" +
        " float lane = 1.0 - smoothstep(0.020, 0.034, lateral);\n" +
        " float dist = r * R / cell;\n" +
        " float head = (0.15 + 0.85 * h) * front * R / cell;\n" +
        " float behind = head - dist;\n" +
        " float trail = behind >= 0.0 ? exp(-behind * 0.16) : 0.0;\n" +
        " float glyphCell = floor(dist * 1.0);\n" +
        " float2 sub = floor(fract(float2(fract(a) * 1.0, dist)) * float2(3.0, 5.0));\n" +
        " float bits = step(0.45, hash21(sub + float2(sid * 1.7, glyphCell * 2.3) + floor(t * 14.0)));\n" +
        " float glyphBox = step(0.18, fract(a)) * step(fract(a), 0.82) * step(0.10, fract(dist)) * step(fract(dist), 0.90);\n" +
        " float glyph = bits * glyphBox * lane;\n" +
        " float inside = 1.0 - smoothstep(front - 0.05, front, r);\n" +
        " float bright = (behind >= 0.0 && behind < 1.2) ? 1.0 : 0.0;\n" +
        " o = over(o, float3(0.0, 0.10, 0.04), inside * 0.22);\n" +
        " o = over(o, float3(0.05, 1.0, 0.38), glyph * trail * inside * 0.95);\n" +
        " o = over(o, float3(0.80, 1.0, 0.86), glyph * bright * inside);\n" +
        " o = over(o, float3(0.20, 1.0, 0.55), ring(r, front, 0.03) * 0.55);\n" +
        " o = over(o, float3(0.6, 1.0, 0.75), exp(-r * 8.0) * (1.0 - t) * 0.6);\n" +
        " }\n" +
        " if (m == 51) {\n" +
        " float flash = exp(-t * 7.0);\n" +
        " float front = 0.05 + 1.2 * e;\n" +
        " float rays = pow(abs(cos(ang * 8.0 + 0.3)), 18.0);\n" +
        " float rays2 = pow(abs(cos(ang * 16.0 - 0.2 + t * 0.6)), 30.0);\n" +
        " float reach = (1.0 - smoothstep(front * 0.25, front, r)) * smoothstep(0.0, 0.05, r);\n" +
        " float burst = (rays * 0.9 + rays2 * 0.5) * reach;\n" +
        " float core = exp(-r * r / (0.004 + 0.05 * (1.0 - t))) ;\n" +
        " float halo = exp(-r * 4.5) * (0.4 + 0.6 * flash);\n" +
        " float shock = ring(r, front, 0.025 + 0.03 * t) + 0.4 * ring(r, front * 0.82, 0.05);\n" +
        " float sparkle = 0.0;\n" +
        " for (int i = 0; i < 14; i++) {\n" +
        " float fi = float(i);\n" +
        " float h = hash21(float2(fi, 51.1));\n" +
        " float sa = fi * 2.39996 + h;\n" +
        " float sd = (0.25 + 0.75 * h) * front;\n" +
        " float2 p = float2(cos(sa), sin(sa)) * sd;\n" +
        " float2 q = v - p;\n" +
        " float star = exp(-abs(q.x) * 90.0) * exp(-abs(q.y) * 14.0) + exp(-abs(q.y) * 90.0) * exp(-abs(q.x) * 14.0);\n" +
        " sparkle += star * (0.5 + 0.5 * sin(t * 20.0 + fi));\n" +
        " }\n" +
        " o = over(o, float3(1.0, 0.72, 0.22), halo * 0.7);\n" +
        " o = over(o, float3(1.0, 0.80, 0.35), burst * 0.9);\n" +
        " o = over(o, float3(1.0, 0.98, 0.90), core);\n" +
        " o = over(o, float3(1.0, 0.86, 0.45), shock * 0.8);\n" +
        " o = over(o, float3(1.0, 0.95, 0.75), clamp(sparkle, 0.0, 1.0) * 0.85);\n" +
        " o = over(o, float3(1.0), flash * exp(-r * 2.0) * 0.5);\n" +
        " }\n" +
        " if (m == 52) {\n" +
        " float wind = t;\n" +
        " o = over(o, float3(1.0, 0.70, 0.84), ring(r, 0.1 + 1.0 * e, 0.10) * 0.16);\n" +
        " for (int i = 0; i < 46; i++) {\n" +
        " float fi = float(i);\n" +
        " float h = hash21(float2(fi, 52.3));\n" +
        " float h2 = hash21(float2(fi, 17.7));\n" +
        " float h3 = hash21(float2(fi, 91.1));\n" +
        " float a = fi * 2.39996 + h * 0.8 + wind * (0.9 + 0.8 * h2);\n" +
        " float dist = (0.08 + 1.15 * e) * (0.35 + 0.65 * h) + 0.05 * sin(wind * 9.0 + fi);\n" +
        " float2 p = float2(cos(a), sin(a)) * dist + float2(0.22 * wind * wind, -0.10 * wind + 0.05 * sin(wind * 7.0 + fi));\n" +
        " float2 q = v - p;\n" +
        " float spin = fi * 0.7 + wind * (4.0 + 5.0 * h3);\n" +
        " q = float2(rot2x(q, spin), rot2y(q, spin));\n" +
        " float size = 0.030 + 0.028 * h2;\n" +
        " q /= size;\n" +
        " q.x /= 0.6 + 0.4 * abs(cos(wind * 8.0 + fi));\n" +
        " float width = 0.62 * (0.78 - 0.32 * q.y);\n" +
        " float shape = length(float2(q.x / max(width, 0.15), q.y));\n" +
        " float petal = 1.0 - smoothstep(0.82, 1.0, shape);\n" +
        " float notch = length(float2(q.x, q.y + 1.05));\n" +
        " petal *= smoothstep(0.20, 0.34, notch);\n" +
        " float fadeIn = smoothstep(0.0, 0.12, t);\n" +
        " float3 c = mix(float3(1.0, 0.52, 0.72), float3(1.0, 0.88, 0.94), clamp(0.5 - q.y * 0.45, 0.0, 1.0));\n" +
        " o = over(o, c, petal * 0.95 * fadeIn);\n" +
        " }\n" +
        " }\n" +
        " if (m == 53) {\n" +
        " float open = smoothstep(0.0, 0.6, t);\n" +
        " float pr = 0.06 + 0.95 * open;\n" +
        " float thick = 0.05 + 0.05 * open;\n" +
        " float twist = ang + (pr - r) * 6.0 - t * 5.0;\n" +
        " float swirl = 0.5 + 0.5 * sin(twist * 5.0 + r * 10.0);\n" +
        " float bandR = ring(r, pr, thick);\n" +
        " float bandG = ring(r, pr, thick * 0.8);\n" +
        " float bandB = ring(r, pr, thick);\n" +
        " float2 offR = float2(cos(ang + 0.0), sin(ang + 0.0)) * R * 0.020 * bandR;\n" +
        " float2 offB = float2(cos(ang + 2.09), sin(ang + 2.09)) * R * 0.020 * bandB;\n" +
        " float3 split = float3(bg(fragCoord + offR).r, bg(fragCoord).g, bg(fragCoord + offB).b);\n" +
        " float insidePortal = 1.0 - smoothstep(pr - thick * 1.5, pr - thick * 0.2, r);\n" +
        " float2 vp = float2(rot2x(v, t * 3.0), rot2y(v, t * 3.0));\n" +
        " float vortex = 0.5 + 0.5 * sin(atan(vp.y, vp.x) * 4.0 + r * 22.0 - t * 12.0);\n" +
        " o = over(o, mix(float3(0.05, 0.0, 0.15), spectrum(vortex * 0.6 + r), 0.55), insidePortal * 0.55 * open);\n" +
        " o = over(o, split, bandG * 0.45);\n" +
        " o = over(o, float3(1.0, 0.1, 0.25), ring(r, pr + 0.018, thick * 0.45) * 0.75);\n" +
        " o = over(o, float3(0.2, 1.0, 0.45), ring(r, pr, thick * 0.35) * 0.8 * (0.6 + 0.4 * swirl));\n" +
        " o = over(o, float3(0.25, 0.45, 1.0), ring(r, pr - 0.018, thick * 0.45) * 0.75);\n" +
        " o = over(o, spectrum(ang / 6.2831853 + t), ring(r, pr, 0.012 + aa) * 0.6);\n" +
        " float sparks = pow(0.5 + 0.5 * sin(twist * 9.0), 12.0) * ring(r, pr + thick * 1.6, 0.05);\n" +
        " o = over(o, float3(1.0), sparks * 0.6);\n" +
        " }\n" +
        " if (m == 54) {\n" +
        " float pr = 0.16 + 0.66 * e;\n" +
        " float halo = ring(r, pr, 0.020);\n" +
        " float glow = ring(r, pr, 0.075);\n" +
        " float refr = ring(r, pr * 0.86, 0.05) * (1.0 - smoothstep(0.0, 0.9, t));\n" +
        " float3 rb = bg(fragCoord + dir * R * 0.03 * refr);\n" +
        " float hue = ang / 6.2831853 + t * 0.35;\n" +
        " float facets = pow(0.5 + 0.5 * cos(ang * 12.0 - t * 4.0), 4.0);\n" +
        " o = over(o, rb, refr * 0.35);\n" +
        " o = over(o, spectrum(hue), glow * 0.55);\n" +
        " o = over(o, mix(spectrum(hue + 0.15), float3(1.0), 0.45), halo * 0.95);\n" +
        " o = over(o, spectrum(hue + 0.5), ring(r, pr + 0.07, 0.012) * facets * 0.7);\n" +
        " o = over(o, float3(0.85, 0.95, 1.0), exp(-r * r / 0.010) * (1.0 - t) * 0.8);\n" +
        " }\n" +
        " if (m == 55) {\n" +
        " float snap = 1.0 - pow(1.0 - clamp(t * 1.6, 0.0, 1.0), 5.0);\n" +
        " for (int i = 0; i < 28; i++) {\n" +
        " float fi = float(i);\n" +
        " float h = hash21(float2(fi, 55.3));\n" +
        " float a = fi * 0.2244 + (h - 0.5) * 0.12;\n" +
        " float head = (0.25 + 0.80 * h) * (0.10 + 1.0 * snap);\n" +
        " float len = 0.22 + 0.30 * h;\n" +
        " float along = smoothstep(head - len, head, r) * (1.0 - smoothstep(head, head + 0.01, r));\n" +
        " float lat = abs(sin(ang - a)) * r;\n" +
        " float streak = along * (1.0 - smoothstep(0.003, 0.012, lat));\n" +
        " float3 c = mod(fi, 2.0) < 1.0 ? float3(1.0, 0.08, 0.18) : float3(0.0, 0.90, 1.0);\n" +
        " o = over(o, c, streak * smoothstep(0.05, 0.15, r));\n" +
        " }\n" +
        " float front = 0.12 + 0.85 * snap;\n" +
        " o = over(o, float3(1.0, 0.10, 0.22), ring(r, front, 0.014) * 0.85);\n" +
        " o = over(o, float3(0.1, 0.95, 1.0), ring(r, front * 0.78, 0.010) * 0.8);\n" +
        " o = over(o, float3(1.0, 0.85, 0.9), exp(-r * r / 0.006) * (1.0 - t));\n" +
        " }\n" +
        " if (m == 56) {\n" +
        " float cell = 0.052;\n" +
        " float2 gp = floor(v / cell + 0.5) * cell;\n" +
        " float2 gv = v - gp;\n" +
        " float dot = 1.0 - smoothstep(0.012, 0.020, length(gv));\n" +
        " float gr = length(gp);\n" +
        " float reveal = 1.0 - smoothstep(e * 1.1 - 0.08, e * 1.1, gr);\n" +
        " float fadeOut = 1.0 - smoothstep(0.55, 0.95, t);\n" +
        " float ridge = pow(0.5 + 0.5 * cos(length(float2(gp.x * 1.1, gp.y * 0.9)) * 70.0), 3.0);\n" +
        " float printMask = 1.0 - smoothstep(0.30, 0.40, gr);\n" +
        " o = over(o, float3(1.0), dot * ridge * printMask * reveal * 0.95);\n" +
        " float led = 0.30 + 0.50 * e;\n" +
        " float arcA = smoothstep(0.2, 1.0, cos(ang - 3.14159 * 0.5 + t * 2.0));\n" +
        " float arcB = smoothstep(0.2, 1.0, cos(ang + 3.14159 * 0.5 - t * 2.0));\n" +
        " float dotsOnRing = step(0.5, fract(ang / 6.2831853 * 64.0 + 0.25));\n" +
        " float ledRing = ring(gr, led, 0.022) * dot;\n" +
        " o = over(o, float3(1.0), ledRing * max(arcA, arcB) * dotsOnRing * 0.0 + ledRing * max(arcA, arcB) * 0.9);\n" +
        " o = over(o, float3(1.0, 0.15, 0.12), ring(gr, led + 0.09, 0.018) * dot * step(0.85, cos(ang - 0.78)) * 1.0);\n" +
        " o = over(o, float3(1.0), ring(r, led, 0.05) * 0.12 * fadeOut);\n" +
        " }\n" +
        " if (m == 57) {\n" +
        " for (int i = 0; i < 4; i++) {\n" +
        " float fi = float(i);\n" +
        " float local = clamp((t - fi * 0.11) / (1.0 - fi * 0.11), 0.0, 1.0);\n" +
        " float le = 1.0 - pow(1.0 - local, 2.2);\n" +
        " float rad = 0.08 + (0.86 - fi * 0.07) * le;\n" +
        " float silk = 0.5 + 0.5 * sin(ang * 3.0 + fi * 1.3 + t * 4.0);\n" +
        " float3 c = mix(float3(0.05, 0.85, 0.55), float3(0.35, 0.98, 0.92), silk);\n" +
        " c = mix(c, float3(0.95, 1.0, 0.98), 0.25 * silk * silk);\n" +
        " float vis = step(0.001, local) * (1.0 - fi * 0.15);\n" +
        " o = over(o, c, ring(r, rad, 0.018 + fi * 0.004) * 0.9 * vis);\n" +
        " o = over(o, c, ring(r, rad - 0.03, 0.06) * 0.22 * vis);\n" +
        " }\n" +
        " o = over(o, float3(0.80, 1.0, 0.92), exp(-r * r / 0.012) * (1.0 - t) * 0.7);\n" +
        " }\n" +
        " if (m == 58) {\n" +
        " float grow = 0.12 + 0.62 * e;\n" +
        " float2 q = float2(rot2x(v, 0.7854 + t * 0.4), rot2y(v, 0.7854 + t * 0.4));\n" +
        " float diamond = abs(q.x) + abs(q.y);\n" +
        " float facetEdge = ring(diamond, grow, 0.014) + 0.4 * ring(diamond, grow, 0.05);\n" +
        " float2 q2 = float2(rot2x(v, t * 0.4), rot2y(v, t * 0.4));\n" +
        " float diamond2 = max(abs(q2.x), abs(q2.y));\n" +
        " float innerEdge = ring(diamond2, grow * 0.55, 0.010);\n" +
        " float facetShade = step(diamond, grow) * (0.10 + 0.18 * step(0.0, q.x * q.y));\n" +
        " float rays = pow(abs(cos(ang * 2.0)), 60.0) + pow(abs(sin(ang * 2.0)), 60.0);\n" +
        " float rayReach = 1.0 - smoothstep(grow * 0.6, grow * 1.45, r);\n" +
        " float3 crystal = mix(float3(0.70, 0.88, 1.0), float3(1.0, 0.82, 0.96), 0.5 + 0.5 * sin(ang * 4.0 + t * 3.0));\n" +
        " o = over(o, crystal, facetShade);\n" +
        " o = over(o, float3(1.0), facetEdge * 0.9);\n" +
        " o = over(o, crystal, innerEdge * 0.8);\n" +
        " o = over(o, float3(1.0, 0.97, 1.0), rays * rayReach * 0.75);\n" +
        " o = over(o, float3(1.0), exp(-r * r / 0.004) * (1.0 - smoothstep(0.3, 0.8, t)));\n" +
        " }\n" +
        " if (m == 59) {\n" +
        " float r1 = 0.18 + 0.66 * e;\n" +
        " float r2 = 0.10 + 0.50 * e;\n" +
        " float sweep = 0.5 + 0.5 * cos(ang - t * 7.0);\n" +
        " float sweep2 = 0.5 + 0.5 * cos(ang + t * 6.0 + 3.14159);\n" +
        " float band1 = ring(r, r1, 0.016) + 0.45 * ring(r, r1, 0.065);\n" +
        " float band2 = ring(r, r2, 0.014) + 0.45 * ring(r, r2, 0.055);\n" +
        " o = over(o, float3(0.10, 0.55, 1.0), band1 * (0.35 + 0.65 * sweep));\n" +
        " o = over(o, float3(0.35, 0.80, 1.0), band2 * (0.35 + 0.65 * sweep2));\n" +
        " o = over(o, float3(0.85, 0.95, 1.0), ring(r, r1, 0.005) * pow(sweep, 3.0));\n" +
        " o = over(o, float3(0.85, 0.95, 1.0), ring(r, r2, 0.005) * pow(sweep2, 3.0));\n" +
        " o = over(o, float3(0.30, 0.70, 1.0), exp(-r * 6.0) * (1.0 - t) * 0.5);\n" +
        " }\n" +
        " if (m == 60) {\n" +
        " float spin = t * 5.0;\n" +
        " float rr = 0.30 + 0.22 * e;\n" +
        " float seg = step(0.28, fract((ang + spin) / 6.2831853 * 12.0));\n" +
        " float seg2 = step(0.45, fract((ang - spin * 1.4) / 6.2831853 * 8.0));\n" +
        " float turbo = ring(r, rr, 0.030) * seg;\n" +
        " float inner = ring(r, rr * 0.70, 0.018) * seg2;\n" +
        " float shock = ring(r, 0.25 + 0.78 * e, 0.020 + 0.03 * t);\n" +
        " float core = exp(-r * r / (0.010 + 0.02 * e));\n" +
        " o = over(o, float3(1.0, 0.12, 0.05), turbo * 0.35 + ring(r, rr, 0.09) * seg * 0.25);\n" +
        " o = over(o, float3(1.0, 0.30, 0.10), turbo);\n" +
        " o = over(o, float3(0.10, 0.85, 1.0), inner * 0.95);\n" +
        " o = over(o, float3(1.0, 0.55, 0.20), shock * 0.8);\n" +
        " o = over(o, float3(1.0, 0.90, 0.70), core * (0.6 + 0.4 * sin(t * 30.0)));\n" +
        " }\n" +
        " if (m == 61) {\n" +
        " for (int i = 0; i < 3; i++) {\n" +
        " float fi = float(i);\n" +
        " float local = clamp((t - fi * 0.14) / (1.0 - fi * 0.14), 0.0, 1.0);\n" +
        " float le = 1.0 - pow(1.0 - local, 3.0);\n" +
        " float rad = 0.12 + 0.80 * le;\n" +
        " float vis = step(0.001, local) * (1.0 - le * 0.55);\n" +
        " o = over(o, mix(float3(0.80, 0.88, 1.0), float3(0.95, 0.97, 1.0), fi * 0.5), ring(r, rad, 0.006 + aa) * vis * 0.95);\n" +
        " }\n" +
        " o = over(o, float3(0.90, 0.95, 1.0), exp(-r * r / 0.006) * (1.0 - smoothstep(0.0, 0.5, t)) * 0.6);\n" +
        " }\n" +
        " if (m == 62) {\n" +
        " float cover = smoothstep(0.0, 0.35, t);\n" +
        " float disc = 0.10 + 0.10 * cover;\n" +
        " float dark = (1.0 - smoothstep(disc - 0.01, disc + 0.01, r)) * cover;\n" +
        " float corona = ring(r, disc + 0.02, 0.035 + 0.02 * sin(t * 9.0));\n" +
        " float flames = fbm(float2(ang * 3.0, r * 6.0 - t * 3.0));\n" +
        " float promin = ring(r, disc + 0.05 + 0.06 * flames, 0.05) * smoothstep(0.35, 0.75, flames);\n" +
        " float front = 0.10 + 1.25 * e;\n" +
        " float plasma = ring(r, front, 0.10 + 0.08 * flames) * (0.55 + 0.45 * flames);\n" +
        " float wash = smoothstep(front - 0.5, front, r) * (1.0 - smoothstep(front, front + 0.05, r));\n" +
        " o = over(o, float3(1.0, 0.55, 0.10), wash * 0.35);\n" +
        " o = over(o, float3(1.0, 0.62, 0.15), plasma * 0.9);\n" +
        " o = over(o, float3(1.0, 0.90, 0.55), ring(r, front, 0.02) * 0.8);\n" +
        " o = over(o, float3(0.0, 0.0, 0.0), dark * 0.92);\n" +
        " o = over(o, float3(1.0, 0.95, 0.80), corona * 0.95);\n" +
        " o = over(o, float3(1.0, 0.45, 0.10), promin * 0.85);\n" +
        " }\n" +
        " if (m == 63) {\n" +
        " float spread = 0.05 + 1.15 * e;\n" +
        " float2 q = float2(rot2x(v, t * 1.8 + r * 2.5), rot2y(v, t * 1.8 + r * 2.5));\n" +
        " float n1 = fbm(q * 3.2 + float2(t * 0.8, 0.0));\n" +
        " float n2 = fbm(q * 5.5 - float2(0.0, t * 1.1) + 4.0);\n" +
        " float cloud = (1.0 - smoothstep(spread * 0.35, spread, r + (n1 - 0.5) * 0.5));\n" +
        " float dust = smoothstep(0.30, 0.80, n1) * cloud;\n" +
        " float dust2 = smoothstep(0.45, 0.85, n2) * cloud;\n" +
        " float3 c = mix(float3(0.45, 0.10, 0.85), float3(0.10, 0.80, 1.0), n2);\n" +
        " o = over(o, c, dust * 0.75);\n" +
        " o = over(o, mix(c, float3(1.0, 0.6, 0.95), 0.5), dust2 * 0.55);\n" +
        " float stars = step(0.985, hash21(floor(v * 60.0))) * cloud;\n" +
        " o = over(o, float3(1.0), stars * 0.9);\n" +
        " o = over(o, float3(0.8, 0.7, 1.0), ring(r, spread, 0.06) * 0.35);\n" +
        " o = over(o, float3(1.0), exp(-r * r / 0.01) * (1.0 - t) * 0.8);\n" +
        " }\n" +
        " if (m == 64) {\n" +
        " float front = 0.05 + 1.2 * e;\n" +
        " float sectors = 22.0;\n" +
        " float a = (ang / 6.2831853 + 0.5) * sectors;\n" +
        " float sid = floor(a);\n" +
        " float h = hash21(float2(sid, 64.1));\n" +
        " float tip = front * (0.65 + 0.35 * h);\n" +
        " float local = abs(fract(a) - 0.5) * 2.0;\n" +
        " float shard = step(r, tip) * step(local, 0.92 - 0.5 * (r / max(tip, 0.01)));\n" +
        " float facet = step(0.5, fract(a)) ;\n" +
        " float cracks = ring(local, 0.0, 0.05) + ring(local, 0.92 - 0.5 * (r / max(tip, 0.01)), 0.04);\n" +
        " float frost = fbm(v * 9.0);\n" +
        " float3 ice = mix(float3(0.62, 0.85, 1.0), float3(0.92, 0.98, 1.0), facet * 0.6 + frost * 0.4);\n" +
        " float grow = smoothstep(0.0, 0.1, t);\n" +
        " o = over(o, ice, shard * (0.22 + 0.18 * facet) * grow);\n" +
        " o = over(o, float3(1.0), shard * cracks * 0.55 * grow);\n" +
        " o = over(o, float3(0.85, 0.95, 1.0), ring(r, front, 0.02) * 0.5);\n" +
        " float sparkle = step(0.93, hash21(floor(v * 45.0) + floor(t * 10.0))) * shard;\n" +
        " o = over(o, float3(1.0), sparkle * 0.8);\n" +
        " }\n" +
        " if (m == 65) {\n" +
        " float front = 0.06 + 1.15 * e;\n" +
        " float turb = fbm(float2(ang * 2.5, t * 2.0));\n" +
        " float molten = ring(r, front + (turb - 0.5) * 0.06, 0.05 + 0.03 * turb);\n" +
        " float heat = smoothstep(front - 0.35, front, r) * (1.0 - smoothstep(front, front + 0.03, r));\n" +
        " float cracks = smoothstep(0.55, 0.8, fbm(v * 7.0 + float2(0.0, -t)));\n" +
        " float3 lava = mix(float3(0.75, 0.08, 0.0), float3(1.0, 0.75, 0.15), turb);\n" +
        " o = over(o, float3(0.35, 0.02, 0.0), heat * 0.45);\n" +
        " o = over(o, lava, heat * cracks * 0.8);\n" +
        " o = over(o, lava, molten);\n" +
        " o = over(o, float3(1.0, 0.95, 0.6), ring(r, front + (turb - 0.5) * 0.06, 0.012) * 0.8);\n" +
        " for (int i = 0; i < 40; i++) {\n" +
        " float fi = float(i);\n" +
        " float h = hash21(float2(fi, 65.7));\n" +
        " float h2 = hash21(float2(fi, 12.3));\n" +
        " float a = fi * 2.39996;\n" +
        " float d = (0.2 + 0.8 * h) * front;\n" +
        " float life = fract(t * (1.2 + h2) + h);\n" +
        " float2 p = float2(cos(a), sin(a)) * d + float2(0.03 * sin(life * 8.0 + fi), -life * 0.25);\n" +
        " float s = exp(-dot(v - p, v - p) / (0.00006 + 0.0001 * h2)) * (1.0 - life);\n" +
        " o = over(o, float3(1.0, 0.55 + 0.35 * h, 0.1), s * 0.95);\n" +
        " }\n" +
        " }\n" +
        " if (m == 66) {\n" +
        " float front = 0.05 + 1.2 * e;\n" +
        " float inside = 1.0 - smoothstep(front - 0.1, front + 0.05, r);\n" +
        " float w1 = sin(r * 38.0 - t * 16.0 + fbm(v * 3.0) * 4.0);\n" +
        " float w2 = sin(r * 21.0 - t * 9.0 + ang * 2.0);\n" +
        " float glowLines = pow(0.5 + 0.5 * w1, 6.0) * 0.8 + pow(0.5 + 0.5 * w2, 8.0) * 0.5;\n" +
        " float plankton = step(0.975, hash21(floor(v * 70.0))) * (0.5 + 0.5 * sin(t * 18.0 + hash21(floor(v * 70.0)) * 20.0));\n" +
        " o = over(o, float3(0.0, 0.18, 0.28), inside * 0.30);\n" +
        " o = over(o, float3(0.05, 0.95, 0.80), glowLines * inside * 0.75);\n" +
        " o = over(o, float3(0.55, 1.0, 0.95), plankton * inside);\n" +
        " o = over(o, float3(0.30, 1.0, 0.90), ring(r, front, 0.035) * 0.85);\n" +
        " o = over(o, float3(0.8, 1.0, 1.0), ring(r, front * 0.6, 0.02) * 0.35);\n" +
        " }\n" +
        " if (m == 67) {\n" +
        " float front = 0.05 + 1.25 * e;\n" +
        " float inside = 1.0 - smoothstep(front - 0.04, front, r);\n" +
        " float2 rel = (fragCoord - uCenter) / max(min(uResolution.x, uResolution.y) * 0.08, 1.0);\n" +
        " float2 g = abs(fract(rel) - 0.5);\n" +
        " float line = 1.0 - smoothstep(0.02, 0.06, min(g.x, g.y));\n" +
        " float2 g2 = abs(fract(rel * 0.5 + 0.25) - 0.5);\n" +
        " float major = 1.0 - smoothstep(0.01, 0.03, min(g2.x, g2.y));\n" +
        " float3 neon = mix(float3(1.0, 0.10, 0.75), float3(0.10, 0.85, 1.0), clamp(r, 0.0, 1.0));\n" +
        " o = over(o, float3(0.08, 0.0, 0.15), inside * 0.25);\n" +
        " o = over(o, neon, line * inside * 0.7);\n" +
        " o = over(o, float3(1.0, 0.4, 0.95), major * inside * 0.6);\n" +
        " o = over(o, float3(0.2, 1.0, 1.0), ring(r, front, 0.018) * 0.95);\n" +
        " o = over(o, float3(1.0, 0.2, 0.8), ring(r, front - 0.05, 0.05) * 0.45);\n" +
        " float spokes = pow(abs(cos(ang * 2.0)), 200.0) + pow(abs(sin(ang * 2.0)), 200.0);\n" +
        " o = over(o, float3(1.0), spokes * inside * 0.35);\n" +
        " }\n" +
        " if (m == 68) {\n" +
        " float front = e * 1.15;\n" +
        " float w = ring(r, front, 0.09);\n" +
        " float tail = smoothstep(front - 0.45, front, r) * (1.0 - smoothstep(front, front + 0.02, r));\n" +
        " float2 shift = dir * R * (0.06 * w + 0.015 * tail);\n" +
        " float3 c = float3(bg(fragCoord + shift * 2.0).r, bg(fragCoord).g, bg(fragCoord - shift * 2.0).b);\n" +
        " float rainbow = ang / 6.2831853 * 2.0 + (r - front) * 4.0 + t * 0.5;\n" +
        " o = over(o, c, 0.55 * w + 0.25 * tail);\n" +
        " o = over(o, spectrum(rainbow), w * 0.85);\n" +
        " o = over(o, spectrum(rainbow + 0.5), ring(r, front - 0.12, 0.03) * 0.6);\n" +
        " o = over(o, float3(1.0), ring(r, front + 0.02, 0.008) * 0.9);\n" +
        " o = over(o, spectrum(rainbow + 0.2), tail * pow(0.5 + 0.5 * sin(ang * 14.0), 8.0) * 0.35);\n" +
        " }\n" +
        " if (m == 69) {\n" +
        " float zoom = t * 3.0;\n" +
        " float rings = 0.0;\n" +
        " for (int i = 0; i < 7; i++) {\n" +
        " float fi = float(i);\n" +
        " float rad = fract(fi / 7.0 + zoom * 0.33);\n" +
        " rad = rad * rad * 1.25;\n" +
        " rings += ring(r, rad, 0.010 + 0.025 * rad) * smoothstep(0.0, 0.1, rad);\n" +
        " }\n" +
        " float streaks = pow(0.5 + 0.5 * sin(ang * 36.0), 20.0) * smoothstep(0.05, 0.6, r);\n" +
        " float3 c = mix(float3(0.35, 0.25, 1.0), float3(0.2, 0.95, 1.0), 0.5 + 0.5 * sin(r * 8.0 - t * 6.0));\n" +
        " o = over(o, float3(0.02, 0.0, 0.10), (1.0 - smoothstep(0.6, 1.3, r)) * 0.35);\n" +
        " o = over(o, c, clamp(rings, 0.0, 1.0) * 0.9);\n" +
        " o = over(o, float3(0.85, 0.9, 1.0), streaks * 0.45);\n" +
        " o = over(o, float3(1.0), exp(-r * r / 0.008) * (1.0 - t) * 0.9);\n" +
        " }\n" +
        " if (m == 70) {\n" +
        " float front = 0.08 + 1.1 * e;\n" +
        " float curl = ang + r * 3.5 - t * 2.0;\n" +
        " float2 q = float2(cos(curl), sin(curl)) * r;\n" +
        " float n = fbm(q * 4.0 + float2(0.0, -t * 2.5));\n" +
        " float plume = pow(0.5 + 0.5 * sin(curl * 5.0 + n * 5.0), 2.0);\n" +
        " float body = smoothstep(front, front * 0.35, r + (n - 0.5) * 0.35) * smoothstep(0.0, 0.06, r + 0.02);\n" +
        " float fire = body * (0.35 + 0.65 * plume) * (0.6 + 0.4 * n);\n" +
        " float3 c = mix(float3(0.95, 0.20, 0.02), float3(1.0, 0.80, 0.25), clamp(1.0 - r / max(front, 0.01) + plume * 0.3, 0.0, 1.0));\n" +
        " o = over(o, c, fire * 0.9);\n" +
        " o = over(o, float3(1.0, 0.95, 0.75), body * pow(plume, 4.0) * 0.6);\n" +
        " for (int i = 0; i < 24; i++) {\n" +
        " float fi = float(i);\n" +
        " float h = hash21(float2(fi, 70.9));\n" +
        " float a = fi * 2.39996 + t * (1.0 + h);\n" +
        " float d = (0.3 + 0.7 * h) * front * 1.1;\n" +
        " float2 p = float2(cos(a), sin(a)) * d;\n" +
        " float feather = exp(-abs(rot2x(v - p, -a)) * 60.0) * exp(-abs(rot2y(v - p, -a)) * 18.0);\n" +
        " o = over(o, float3(1.0, 0.65, 0.15), feather * 0.7 * (1.0 - t));\n" +
        " }\n" +
        " o = over(o, float3(1.0, 0.9, 0.6), exp(-r * r / 0.012) * 0.7);\n" +
        " }\n" +
        " if (m == 71) {\n" +
        " float spread = 0.1 + 1.15 * e;\n" +
        " float spiral = ang * 3.0 + r * 16.0 - t * 14.0;\n" +
        " float arms = pow(0.5 + 0.5 * sin(spiral), 3.0);\n" +
        " float arms2 = pow(0.5 + 0.5 * sin(spiral * 1.0 + 3.14159 + fbm(v * 4.0) * 2.0), 5.0);\n" +
        " float inside = 1.0 - smoothstep(spread * 0.55, spread, r);\n" +
        " float3 c = mix(float3(0.0, 0.75, 0.35), float3(0.1, 1.0, 0.85), arms);\n" +
        " o = over(o, float3(0.0, 0.15, 0.10), inside * 0.3);\n" +
        " o = over(o, c, arms * inside * 0.85);\n" +
        " o = over(o, float3(0.75, 1.0, 0.85), arms2 * inside * 0.7);\n" +
        " o = over(o, float3(0.4, 1.0, 0.7), ring(r, spread * 0.9, 0.03) * 0.6);\n" +
        " o = over(o, float3(0.9, 1.0, 0.95), exp(-r * r / 0.006) * 0.9);\n" +
        " }\n";

    private static final String PART_3 =
        " if (m == 72) {\n" +
        " float s = 0.13;\n" +
        " float2 p = v / s;\n" +
        " float2 h1 = float2(1.0, 1.7320508);\n" +
        " float2 a1 = p - h1 * floor(p / h1 + 0.5);\n" +
        " float2 p2 = p - h1 * 0.5;\n" +
        " float2 a2 = p2 - h1 * floor(p2 / h1 + 0.5);\n" +
        " float2 g = dot(a1, a1) < dot(a2, a2) ? a1 : a2;\n" +
        " float2 ag = abs(g);\n" +
        " float hexd = max(dot(ag, normalize(float2(1.0, 1.7320508))), ag.x);\n" +
        " float edge = smoothstep(0.40, 0.48, hexd);\n" +
        " float2 cellId = p - g;\n" +
        " float cd = length(cellId) * s;\n" +
        " float wave = ring(cd, 0.15 + 0.85 * e, 0.16);\n" +
        " float shield = 1.0 - smoothstep(0.75, 1.0, r);\n" +
        " o = over(o, float3(0.10, 0.70, 1.0), edge * wave * shield * 0.95);\n" +
        " o = over(o, float3(0.30, 0.90, 1.0), (1.0 - edge) * wave * shield * 0.18);\n" +
        " o = over(o, float3(0.6, 0.95, 1.0), ring(r, 0.85, 0.012) * smoothstep(0.2, 0.6, t) * (1.0 - smoothstep(0.6, 1.0, t)) * 0.8);\n" +
        " }\n" +
        " if (m == 73) {\n" +
        " float bars = 48.0;\n" +
        " float a = (ang / 6.2831853 + 0.5) * bars;\n" +
        " float id = floor(a);\n" +
        " float lat = abs(fract(a) - 0.5);\n" +
        " float beat = 0.5 + 0.5 * sin(t * 22.0 + hash21(float2(id, 73.0)) * 12.0);\n" +
        " float hgt = 0.10 + 0.45 * beat * (0.4 + 0.6 * e) * (1.0 - 0.5 * t);\n" +
        " float base = 0.30;\n" +
        " float bar = step(base, r) * step(r, base + hgt) * step(lat, 0.32);\n" +
        " float3 c = mix(float3(0.95, 0.25, 0.85), float3(0.25, 0.75, 1.0), fract(id / bars * 2.0));\n" +
        " o = over(o, c, bar * 0.9);\n" +
        " o = over(o, float3(1.0), ring(r, 0.27, 0.008) * 0.8);\n" +
        " float bass = ring(r, 0.35 + 0.65 * e, 0.03 + 0.04 * (1.0 - t));\n" +
        " o = over(o, float3(0.6, 0.5, 1.0), bass * 0.7);\n" +
        " o = over(o, float3(1.0, 0.8, 1.0), exp(-r * r / 0.02) * (0.4 + 0.6 * beat) * (1.0 - t));\n" +
        " }\n" +
        " if (m == 74) {\n" +
        " float flash = 1.0 - smoothstep(0.0, 0.7, t);\n" +
        " float reach = 0.15 + 0.85 * e;\n" +
        " float r8 = pow(abs(cos(ang * 4.0)), 30.0);\n" +
        " float r16 = pow(abs(cos(ang * 8.0 + 0.3927)), 80.0);\n" +
        " float fall = 1.0 - smoothstep(0.02, reach, r);\n" +
        " float fall2 = 1.0 - smoothstep(0.02, reach * 0.55, r);\n" +
        " o = over(o, float3(0.75, 0.85, 1.0), r8 * fall * 0.95);\n" +
        " o = over(o, float3(1.0, 0.95, 0.80), r16 * fall2 * 0.9);\n" +
        " o = over(o, float3(1.0), exp(-r * r / (0.003 + 0.01 * t)) * (0.5 + 0.5 * flash));\n" +
        " o = over(o, float3(0.85, 0.90, 1.0), ring(r, reach, 0.006) * 0.6);\n" +
        " float tw = pow(abs(cos(ang * 4.0 + 0.7854)), 120.0);\n" +
        " o = over(o, float3(1.0), tw * (1.0 - smoothstep(0.0, reach * 0.35, r)) * 0.8);\n" +
        " }\n" +
        " if (m == 75) {\n" +
        " float drop = 0.10 + 0.62 * e;\n" +
        " float wob = 1.0 + 0.05 * sin(ang * 5.0 + t * 10.0) * (1.0 - t) + 0.03 * sin(ang * 3.0 - t * 7.0);\n" +
        " float rr = r / wob;\n" +
        " float inside = 1.0 - smoothstep(drop - aa * 2.0, drop + aa * 2.0, rr);\n" +
        " float2 nrm = v / max(drop, 0.01);\n" +
        " float shade = clamp(0.55 - nrm.y * 0.45 + 0.25 * sin(nrm.x * 3.0 + t * 2.0), 0.0, 1.0);\n" +
        " float3 chrome = mix(float3(0.18, 0.20, 0.24), float3(0.95, 0.97, 1.0), shade);\n" +
        " chrome = mix(chrome, float3(0.55, 0.60, 0.68), smoothstep(0.75, 1.0, rr / max(drop, 0.01)) * 0.6);\n" +
        " float highlight = exp(-dot(nrm - float2(-0.35, -0.40), nrm - float2(-0.35, -0.40)) / 0.05);\n" +
        " o = over(o, chrome, inside * 0.92);\n" +
        " o = over(o, float3(1.0), inside * highlight * 0.8);\n" +
        " o = over(o, float3(0.9, 0.93, 1.0), ring(rr, drop, 0.010) * 0.9);\n" +
        " float sat = ring(r, drop + 0.12 + 0.1 * e, 0.018) * (1.0 - smoothstep(0.5, 1.0, t));\n" +
        " o = over(o, float3(0.85, 0.88, 0.95), sat * 0.6);\n" +
        " }\n" +
        " if (m == 76) {\n" +
        " float lock = 1.0 - 0.35 * e;\n" +
        " float rot = (1.0 - e) * 1.2;\n" +
        " float2 q = float2(rot2x(v, rot), rot2y(v, rot));\n" +
        " float2 aq = abs(q);\n" +
        " float thick = 0.010 + aa;\n" +
        " float tickH = step(aq.y, thick) * step(0.30 * lock, aq.x) * step(aq.x, 0.62 * lock);\n" +
        " float tickV = step(aq.x, thick) * step(0.30 * lock, aq.y) * step(aq.y, 0.62 * lock);\n" +
        " float bracketR = 0.55 * lock;\n" +
        " float bx = step(abs(aq.x - bracketR), thick * 1.4) * step(bracketR - 0.16, aq.y) * step(aq.y, bracketR);\n" +
        " float by = step(abs(aq.y - bracketR), thick * 1.4) * step(bracketR - 0.16, aq.x) * step(aq.x, bracketR);\n" +
        " float ret = max(max(tickH, tickV), max(bx, by));\n" +
        " float burst = ring(r, 0.20 + 0.80 * e, 0.014);\n" +
        " float burst2 = ring(r, 0.12 + 0.60 * e, 0.008);\n" +
        " o = over(o, float3(0.10, 1.0, 0.55), ret * 0.95);\n" +
        " o = over(o, float3(1.0, 0.20, 0.35), burst * 0.9);\n" +
        " o = over(o, float3(0.20, 0.95, 1.0), burst2 * 0.75);\n" +
        " o = over(o, float3(1.0, 0.3, 0.4), exp(-r * r / 0.0008) * 0.9);\n" +
        " }\n" +
        " if (m == 77) {\n" +
        " float rad = 0.15 + 0.70 * e;\n" +
        " float mist = fbm(v * 3.5 + float2(t * 0.6, -t * 0.4));\n" +
        " float band = ring(r, rad + (mist - 0.5) * 0.18, 0.16 + 0.08 * mist);\n" +
        " float band2 = ring(r, rad * 0.7, 0.12);\n" +
        " float3 silver = mix(float3(0.70, 0.74, 0.90), float3(0.92, 0.94, 1.0), mist);\n" +
        " o = over(o, float3(0.35, 0.36, 0.65), band2 * 0.30);\n" +
        " o = over(o, silver, band * (0.35 + 0.45 * mist));\n" +
        " o = over(o, float3(0.95, 0.96, 1.0), ring(r, rad, 0.012) * 0.45);\n" +
        " o = over(o, float3(0.85, 0.88, 1.0), exp(-r * r / 0.03) * (1.0 - t) * 0.45);\n" +
        " }\n" +
        " if (m == 78) {\n" +
        " float flick = 0.7 + 0.3 * step(0.5, fract(t * 17.0));\n" +
        " float reach = 0.15 + 0.85 * e;\n" +
        " for (int i = 0; i < 9; i++) {\n" +
        " float fi = float(i);\n" +
        " float h = hash21(float2(fi, 78.4));\n" +
        " float a = fi * 0.69813 + (h - 0.5) * 0.4;\n" +
        " float along = dot(v, float2(cos(a), sin(a)));\n" +
        " float side = dot(v, float2(-sin(a), cos(a)));\n" +
        " float jag = (noise(float2(along * 9.0, fi * 3.1 + floor(t * 20.0))) - 0.5) * 0.16 * smoothstep(0.0, 0.3, along);\n" +
        " float branch = (noise(float2(along * 14.0, fi * 7.7 + floor(t * 13.0))) - 0.5) * 0.30 * smoothstep(0.3, 0.8, along);\n" +
        " float len = reach * (0.7 + 0.3 * h);\n" +
        " float vis = step(0.0, along) * (1.0 - smoothstep(len * 0.85, len, along));\n" +
        " float arc = (1.0 - smoothstep(0.004, 0.014, abs(side - jag))) * vis;\n" +
        " float arc2 = (1.0 - smoothstep(0.003, 0.010, abs(side - jag - branch))) * vis * step(0.35, along);\n" +
        " o = over(o, float3(0.35, 0.25, 1.0), (arc + arc2) * 0.35 * flick);\n" +
        " o = over(o, mix(float3(0.30, 0.95, 1.0), float3(0.75, 0.55, 1.0), h), (arc + arc2 * 0.8) * flick);\n" +
        " o = over(o, float3(1.0), arc * 0.5 * flick);\n" +
        " }\n" +
        " o = over(o, float3(0.7, 0.8, 1.0), exp(-r * r / 0.008) * flick);\n" +
        " }\n" +
        " if (m == 79) {\n" +
        " float rad = 0.14 + 0.66 * e;\n" +
        " float w = ring(r, rad, 0.045);\n" +
        " float2 shift = dir * R * 0.02 * w;\n" +
        " float3 frost = bg(fragCoord + shift);\n" +
        " frost = mix(frost, float3(dot(frost, float3(0.333))), 0.35) + 0.12;\n" +
        " float inside = (1.0 - smoothstep(rad - 0.02, rad, r)) * 0.10;\n" +
        " o = over(o, clamp(frost, 0.0, 1.0), w * 0.75);\n" +
        " o = over(o, float3(1.0), inside);\n" +
        " o = over(o, float3(1.0), ring(r, rad + 0.045, 0.004 + aa) * 0.85);\n" +
        " o = over(o, float3(1.0), ring(r, rad - 0.045, 0.003 + aa) * 0.55);\n" +
        " o = over(o, float3(1.0), ring(r, rad - 0.02, 0.012) * pow(max(0.0, -dir.y), 3.0) * 0.5);\n" +
        " }\n" +
        " if (m == 80) {\n" +
        " float pulse = 0.5 + 0.5 * sin(t * 9.0);\n" +
        " float rad = 0.20 + 0.62 * e;\n" +
        " float halo = ring(r, rad, 0.10 + 0.05 * (1.0 - t));\n" +
        " float halo2 = ring(r, rad * 0.72, 0.05);\n" +
        " float silk = 0.5 + 0.5 * sin(ang * 3.0 + t * 4.0);\n" +
        " float3 indigo = float3(0.30, 0.28, 0.95);\n" +
        " float3 cyan = float3(0.25, 0.90, 1.0);\n" +
        " float3 c = mix(indigo, cyan, silk);\n" +
        " float inner = (1.0 - smoothstep(rad - 0.25, rad, r)) * 0.22;\n" +
        " o = over(o, c, inner);\n" +
        " o = over(o, c, halo * 0.55);\n" +
        " o = over(o, mix(c, float3(1.0), 0.55), ring(r, rad, 0.025 + aa) * 0.95);\n" +
        " o = over(o, cyan, halo2 * 0.55);\n" +
        " o = over(o, float3(0.8, 0.85, 1.0), exp(-r * r / 0.02) * (0.5 + 0.3 * pulse) * (1.0 - t));\n" +
        " }\n" +
        " if (m == 81) {\n" +
        " float front = 0.05 + 1.0 * e;\n" +
        " float wave = ring(r, front, 0.08);\n" +
        " float wave2 = ring(r, front * 0.62, 0.04) * 0.6;\n" +
        " float inside = 1.0 - smoothstep(front - 0.1, front + 0.05, r);\n" +
        " float stars = 0.0;\n" +
        " float2 cell = floor(v * 14.0);\n" +
        " float h = hash21(cell + 81.0);\n" +
        " float2 fp = fract(v * 14.0) - 0.5;\n" +
        " float sd = length(fp - (float2(hash21(cell + 3.1), hash21(cell + 7.7)) - 0.5) * 0.6);\n" +
        " float tw = 0.5 + 0.5 * sin(t * 20.0 + h * 30.0);\n" +
        " stars = step(0.86, h) * exp(-sd * sd / 0.004) * tw;\n" +
        " float neb = fbm(v * 3.0 + float2(t, -t * 0.5));\n" +
        " o = over(o, float3(0.05, 0.02, 0.18), inside * 0.45);\n" +
        " o = over(o, mix(float3(0.35, 0.15, 0.75), float3(0.15, 0.35, 0.95), neb), inside * neb * 0.55);\n" +
        " o = over(o, float3(1.0, 0.97, 0.85), stars * inside);\n" +
        " o = over(o, float3(0.75, 0.70, 1.0), wave * 0.9);\n" +
        " o = over(o, float3(0.55, 0.80, 1.0), wave2);\n" +
        " o = over(o, float3(1.0), exp(-r * r / 0.01) * (1.0 - t) * 0.8);\n" +
        " }\n" +
        " if (m == 82) {\n" +
        " float front = 0.08 + 0.95 * e;\n" +
        " float w1 = ring(r, front, 0.13);\n" +
        " float w2 = ring(r, front - 0.22, 0.10) * 0.7;\n" +
        " float w3 = ring(r, front - 0.40, 0.08) * 0.45;\n" +
        " float ang2 = 0.5 + 0.5 * sin(ang * 2.0 + 1.2);\n" +
        " float3 blue = float3(0.15, 0.45, 1.0);\n" +
        " float3 magenta = float3(0.95, 0.20, 0.75);\n" +
        " float3 c = mix(blue, magenta, ang2 * 0.8 + 0.1 * sin(t * 5.0));\n" +
        " float2 shift = dir * R * 0.02 * w1;\n" +
        " o = over(o, bg(fragCoord + shift), w1 * 0.35);\n" +
        " o = over(o, c, w1 * 0.75 + w2 * 0.55 + w3 * 0.4);\n" +
        " o = over(o, mix(c, float3(1.0), 0.6), ring(r, front, 0.02) * 0.7);\n" +
        " o = over(o, float3(0.8, 0.7, 1.0), exp(-r * r / 0.03) * (1.0 - smoothstep(0.2, 0.8, t)) * 0.5);\n" +
        " }\n" +
        " if (m == 83) {\n" +
        " float spacing = max(14.0, min(uResolution.x, uResolution.y) / 22.0);\n" +
        " float2 cell = floor((fragCoord - uCenter) / spacing + 0.5);\n" +
        " float2 cp = uCenter + cell * spacing;\n" +
        " float cr = length(cp - uCenter) / R;\n" +
        " float front = e * 1.05;\n" +
        " float pulse = ring(cr, front, 0.10);\n" +
        " float trail = cr < front ? exp(-(front - cr) * 6.0) * 0.45 : 0.0;\n" +
        " float intensity = clamp(pulse + trail, 0.0, 1.0);\n" +
        " float d = length(fragCoord - cp);\n" +
        " float dotR = spacing * (0.08 + 0.30 * intensity);\n" +
        " float dotMask = 1.0 - smoothstep(dotR - 1.0, dotR + 1.0, d);\n" +
        " bool center = abs(cell.x) + abs(cell.y) < 0.5;\n" +
        " float3 c = center ? float3(1.0, 0.10, 0.10) : float3(0.95, 0.95, 0.93);\n" +
        " float glyph = center ? 1.0 : 0.0;\n" +
        " o = over(o, c, dotMask * intensity);\n" +
        " o = over(o, float3(1.0, 0.2, 0.2), glyph * exp(-d * d / (spacing * spacing * 0.5)) * 0.5 * (1.0 - t));\n" +
        " float sweep = pow(0.5 + 0.5 * cos(ang - t * 6.2831853), 12.0);\n" +
        " o = over(o, float3(1.0), dotMask * sweep * (1.0 - smoothstep(front, front + 0.3, cr)) * step(cr, front) * 0.5);\n" +
        " }\n" +
        " if (m == 84) {\n" +
        " float breathe = 0.5 + 0.5 * sin(t * 7.0);\n" +
        " float rad = 0.25 + 0.55 * e;\n" +
        " float blob = fbm(float2(ang * 1.2, r * 2.0 - t * 1.5) + float2(cos(ang), sin(ang)) * 0.8);\n" +
        " float edge = rad + (blob - 0.5) * 0.22;\n" +
        " float aura = exp(-pow((r - edge) / 0.16, 2.0));\n" +
        " float fill = (1.0 - smoothstep(edge - 0.2, edge + 0.05, r)) * 0.35;\n" +
        " float hue = ang / 6.2831853 + t * 0.3 + blob * 0.2;\n" +
        " float3 pastel = mix(spectrum(hue), float3(1.0, 0.92, 0.85), 0.55);\n" +
        " o = over(o, pastel, fill);\n" +
        " o = over(o, pastel, aura * 0.85);\n" +
        " o = over(o, mix(pastel, float3(1.0), 0.5), ring(r, edge, 0.02) * 0.6);\n" +
        " o = over(o, float3(1.0, 0.95, 0.9), exp(-r * r / 0.025) * (0.4 + 0.3 * breathe) * (1.0 - t));\n" +
        " }\n" +
        " if (m == 85) {\n" +
        " float front = 0.10 + 0.85 * e;\n" +
        " float sharp1 = ring(r, front, 0.010 + aa);\n" +
        " float sharp2 = ring(r, front - 0.07, 0.008 + aa);\n" +
        " float glassBand = ring(r, front - 0.035, 0.05);\n" +
        " float echo = ring(r, front - 0.25, 0.006 + aa) * (1.0 - t) * 0.6;\n" +
        " float2 shift = dir * R * 0.03 * glassBand;\n" +
        " float3 refr = bg(fragCoord + shift);\n" +
        " float seg = 0.75 + 0.25 * step(0.5, fract(ang / 6.2831853 * 24.0 + t));\n" +
        " o = over(o, refr * 1.15, glassBand * 0.55);\n" +
        " o = over(o, float3(0.85, 0.93, 1.0), sharp1 * seg);\n" +
        " o = over(o, float3(0.55, 0.80, 1.0), sharp2 * 0.9);\n" +
        " o = over(o, float3(1.0), echo);\n" +
        " o = over(o, float3(0.7, 0.85, 1.0), exp(-r * r / 0.006) * (1.0 - t) * 0.7);\n" +
        " }\n" +
        " if (m == 86) {\n" +
        " float flare = sin(3.14159265 * clamp(t * 1.1, 0.0, 1.0));\n" +
        " float streakLen = 0.25 + 0.85 * e;\n" +
        " float horiz = exp(-abs(v.y) / 0.018) * exp(-abs(v.x) / streakLen);\n" +
        " float vert = exp(-abs(v.x) / 0.012) * exp(-abs(v.y) / (streakLen * 0.35)) * 0.6;\n" +
        " float diag = exp(-abs(rot2y(v, 0.6)) / 0.010) * exp(-abs(rot2x(v, 0.6)) / (streakLen * 0.5)) * 0.35;\n" +
        " float core = exp(-r * r / 0.012);\n" +
        " float ghost1 = exp(-dot(v - float2(0.35 * e, 0.0), v - float2(0.35 * e, 0.0)) / 0.006);\n" +
        " float ghost2 = exp(-dot(v + float2(0.50 * e, 0.0), v + float2(0.50 * e, 0.0)) / 0.010);\n" +
        " float ghostRing = ring(length(v - float2(-0.3 * e, 0.02)), 0.10, 0.02);\n" +
        " float3 amber = float3(1.0, 0.62, 0.18);\n" +
        " float3 gold = float3(1.0, 0.85, 0.45);\n" +
        " o = over(o, amber, (horiz + vert + diag) * flare);\n" +
        " o = over(o, gold, horiz * 0.5 * flare);\n" +
        " o = over(o, float3(1.0, 0.97, 0.85), core * flare);\n" +
        " o = over(o, float3(0.3, 0.9, 0.8), ghost1 * flare * 0.7);\n" +
        " o = over(o, float3(0.9, 0.4, 0.6), ghost2 * flare * 0.6);\n" +
        " o = over(o, amber, ghostRing * flare * 0.6);\n" +
        " float haloR = ring(r, 0.25 + 0.6 * e, 0.05);\n" +
        " o = over(o, gold, haloR * 0.35 * flare);\n" +
        " }\n" +
        " if (m == 87) {\n" +
        " float front = 0.08 + 0.9 * e;\n" +
        " float frost = fbm(v * 6.0 + 2.0);\n" +
        " float crystal = pow(abs(cos(ang * 3.0)), 30.0) + pow(abs(cos(ang * 3.0 + 1.0472)), 30.0);\n" +
        " float w = ring(r, front, 0.06);\n" +
        " float w2 = ring(r, front * 0.7, 0.03);\n" +
        " float inside = 1.0 - smoothstep(front - 0.3, front, r);\n" +
        " float3 ice = float3(0.62, 0.88, 1.0);\n" +
        " float3 silver = float3(0.88, 0.92, 0.97);\n" +
        " o = over(o, ice, inside * (0.12 + 0.18 * frost));\n" +
        " o = over(o, silver, w * 0.9);\n" +
        " o = over(o, ice, ring(r, front + 0.04, 0.02) * 0.7);\n" +
        " o = over(o, float3(1.0), w2 * 0.7);\n" +
        " o = over(o, float3(0.9, 0.98, 1.0), crystal * inside * smoothstep(0.1, 0.5, r) * 0.55);\n" +
        " o = over(o, float3(1.0), exp(-r * r / 0.008) * (1.0 - t) * 0.8);\n" +
        " }\n" +
        " if (m == 88) {\n" +
        " float front = 0.05 + 1.0 * e;\n" +
        " float surge = pow(0.5 + 0.5 * cos(ang * 2.0 - t * 3.0), 6.0);\n" +
        " float bolt = 0.0;\n" +
        " for (int i = 0; i < 6; i++) {\n" +
        " float fi = float(i);\n" +
        " float a = fi * 1.0472 + 0.3;\n" +
        " float2 d2 = float2(cos(a), sin(a));\n" +
        " float along = dot(v, d2);\n" +
        " float side = rot2y(v, -a);\n" +
        " float jag = (noise(float2(along * 12.0, fi * 5.3 + floor(t * 24.0))) - 0.5) * 0.10;\n" +
        " float len = front * (0.75 + 0.25 * hash21(float2(fi, 88.0)));\n" +
        " float vis = step(0.05, along) * (1.0 - smoothstep(len * 0.85, len, along));\n" +
        " bolt += (1.0 - smoothstep(0.004, 0.016, abs(side - jag))) * vis;\n" +
        " }\n" +
        " float3 orange = float3(1.0, 0.45, 0.05);\n" +
        " float3 blue = float3(0.10, 0.45, 1.0);\n" +
        " float side2 = 0.5 + 0.5 * cos(ang);\n" +
        " o = over(o, mix(orange, blue, side2), ring(r, front, 0.05) * (0.5 + 0.5 * surge));\n" +
        " o = over(o, orange, bolt * 0.5);\n" +
        " o = over(o, float3(1.0, 0.95, 0.8), bolt * 0.9);\n" +
        " float stripes = step(0.5, fract(v.x * 6.0 + v.y * 2.0)) * ring(r, front - 0.12, 0.05);\n" +
        " o = over(o, blue, stripes * 0.45);\n" +
        " o = over(o, float3(1.0), exp(-r * r / 0.01) * (1.0 - t));\n" +
        " }\n" +
        " if (m == 89) {\n" +
        " float front = 0.05 + 1.0 * e;\n" +
        " float shock = ring(r, front, 0.07 + 0.05 * (1.0 - t));\n" +
        " float shock2 = ring(r, front - 0.18, 0.035) * 0.7;\n" +
        " float kinetic = pow(0.5 + 0.5 * sin(ang * 8.0 - r * 10.0 + t * 8.0), 10.0);\n" +
        " float speed = 0.0;\n" +
        " for (int i = 0; i < 16; i++) {\n" +
        " float fi = float(i);\n" +
        " float h = hash21(float2(fi, 89.0));\n" +
        " float a = fi * 0.3927 + h * 0.2;\n" +
        " float2 d2 = float2(cos(a), sin(a));\n" +
        " float along = dot(v, d2);\n" +
        " float side = rot2y(v, -a);\n" +
        " float head = front * (0.8 + 0.2 * h);\n" +
        " float streak = smoothstep(head - 0.35, head, along) * (1.0 - smoothstep(head, head + 0.01, along));\n" +
        " speed += streak * (1.0 - smoothstep(0.003, 0.012, abs(side)));\n" +
        " }\n" +
        " float3 yellow = float3(1.0, 0.88, 0.05);\n" +
        " float3 amber = float3(1.0, 0.60, 0.05);\n" +
        " o = over(o, mix(yellow, amber, 0.5 + 0.5 * sin(ang * 3.0)), shock * 0.95);\n" +
        " o = over(o, amber, shock2);\n" +
        " o = over(o, yellow, kinetic * smoothstep(front - 0.3, front, r) * step(r, front) * 0.5);\n" +
        " o = over(o, float3(1.0, 0.98, 0.7), speed * 0.9);\n" +
        " o = over(o, float3(1.0), exp(-r * r / 0.012) * (1.0 - t));\n" +
        " }\n" +
        " if (m == 90) {\n" +
        " float moonR = 0.18 + 0.55 * e;\n" +
        " float moon = ring(r, moonR, 0.018 + aa);\n" +
        " float moonGlow = ring(r, moonR, 0.09);\n" +
        " float disc = (1.0 - smoothstep(moonR - 0.02, moonR, r)) * 0.10;\n" +
        " float2 sky = fragCoord / max(uResolution, float2(1.0));\n" +
        " o = over(o, float3(0.03, 0.02, 0.10), (1.0 - smoothstep(0.4, 1.3, r)) * 0.35);\n" +
        " o = over(o, float3(0.85, 0.88, 1.0), disc);\n" +
        " o = over(o, float3(0.80, 0.85, 1.0), moonGlow * 0.6);\n" +
        " o = over(o, float3(1.0), moon * 0.95);\n" +
        " for (int i = 0; i < 46; i++) {\n" +
        " float fi = float(i);\n" +
        " float h = hash21(float2(fi, 90.1));\n" +
        " float h2 = hash21(float2(fi, 90.7));\n" +
        " float a = fi * 2.39996 + t * (1.5 + h) * (h2 > 0.5 ? 1.0 : -1.0);\n" +
        " float d = (0.12 + 1.1 * h) * e + 0.05;\n" +
        " float2 p = float2(cos(a), sin(a)) * d + float2(0.05 * sin(t * 8.0 + fi), 0.25 * t * h2);\n" +
        " float rot = t * 10.0 + fi;\n" +
        " float2 q = float2(rot2x(v - p, rot), rot2y(v - p, rot));\n" +
        " float petal = exp(-q.x * q.x / 0.0009 - q.y * q.y / 0.00025);\n" +
        " float3 pc = mix(float3(1.0, 0.62, 0.78), float3(1.0, 0.85, 0.92), h);\n" +
        " o = over(o, pc, petal * (0.9 - 0.3 * t));\n" +
        " }\n" +
        " float stars = step(0.985, hash21(floor(sky * 90.0))) * (0.5 + 0.5 * sin(t * 15.0 + sky.x * 40.0));\n" +
        " o = over(o, float3(1.0), stars * 0.6);\n" +
        " }\n" +
        " if (m == 91) {\n" +
        " float burst = sin(3.14159265 * clamp(t * 1.05, 0.0, 1.0));\n" +
        " float band = floor(fragCoord.y / max(uResolution.y / 40.0, 1.0));\n" +
        " float tick = floor(t * 18.0);\n" +
        " float h = hash21(float2(band, tick));\n" +
        " float tear = step(0.55, h) * (h - 0.55) * 0.25;\n" +
        " float reach = 0.1 + 1.3 * e;\n" +
        " float mask = 1.0 - smoothstep(reach - 0.2, reach, r);\n" +
        " float off = tear * R * mask;\n" +
        " float3 c = float3(bg(fragCoord + float2(off, 0.0)).r, bg(fragCoord).g, bg(fragCoord - float2(off, 0.0)).b);\n" +
        " o = over(o, c, mask * burst * (0.35 + 0.5 * step(0.55, h)));\n" +
        " float slice = step(0.8, h) * mask;\n" +
        " o = over(o, float3(0.1, 1.0, 0.95), slice * step(0.5, fract(fragCoord.x / 40.0 + tick)) * 0.35);\n" +
        " o = over(o, float3(1.0, 0.1, 0.5), slice * step(fract(fragCoord.x / 40.0 + tick), 0.5) * 0.25);\n" +
        " float scan = 0.5 + 0.5 * sin(fragCoord.y * 1.4);\n" +
        " o = over(o, float3(0.0), scan * mask * 0.18);\n" +
        " float block = step(0.93, hash21(floor(v * 12.0) + tick));\n" +
        " o = over(o, spectrum(h), block * mask * 0.7);\n" +
        " o = over(o, float3(1.0), ring(r, reach, 0.012) * burst * 0.6);\n" +
        " }\n" +
        " if (m == 92) {\n" +
        " float2 uv = (fragCoord - uCenter) / max(uResolution.y, 1.0);\n" +
        " float reveal = smoothstep(0.0, 0.6, t);\n" +
        " float fade = 1.0 - smoothstep(0.65, 1.0, t);\n" +
        " for (int i = 0; i < 4; i++) {\n" +
        " float fi = float(i);\n" +
        " float cx = (fi - 1.5) * 0.28 + 0.06 * sin(t * 3.0 + fi);\n" +
        " float sway = 0.08 * sin(uv.y * 5.0 + t * 4.0 + fi * 1.7) + 0.04 * sin(uv.y * 11.0 - t * 3.0 + fi);\n" +
        " float dx = uv.x - cx - sway;\n" +
        " float width = 0.05 + 0.03 * fi;\n" +
        " float curtain = exp(-dx * dx / (width * width));\n" +
        " float rays = 0.6 + 0.4 * sin(dx * 160.0 + fi * 3.0 + t * 2.0);\n" +
        " float vert = smoothstep(-0.9, -0.2, uv.y) * (1.0 - smoothstep(0.3, 1.0, uv.y));\n" +
        " float shimmer = 0.7 + 0.3 * fbm(float2(uv.x * 6.0, uv.y * 3.0 - t * 2.0) + fi);\n" +
        " float3 c = mix(float3(0.10, 1.0, 0.55), float3(0.60, 0.25, 1.0), smoothstep(-0.5, 0.6, uv.y + 0.2 * fi));\n" +
        " o = over(o, c, curtain * rays * vert * shimmer * reveal * 0.8);\n" +
        " o = over(o, float3(0.8, 1.0, 0.9), curtain * pow(rays, 4.0) * vert * reveal * 0.35);\n" +
        " }\n" +
        " o *= fade;\n" +
        " }\n" +
        " if (m == 93) {\n" +
        " float horizon = 0.10 + 0.12 * e;\n" +
        " float pull = sin(3.14159265 * t);\n" +
        " float lensR = horizon * 1.6;\n" +
        " float2 lp = fragCoord - dir * R * (lensR * lensR / max(r * r, 0.0004)) * 0.05 * pull * step(horizon, r);\n" +
        " o = over(o, bg(lp) * 0.8, pull * 0.35 * (1.0 - smoothstep(0.5, 1.2, r)) * step(horizon, r));\n" +
        " float disk = 1.0 - smoothstep(horizon, horizon + 0.01, r);\n" +
        " o = over(o, float3(0.0), disk);\n" +
        " float photon = ring(r, horizon * 1.08, 0.008 + aa);\n" +
        " float swirl = ang + 2.5 / max(r, 0.05) - t * 6.0;\n" +
        " float arms = pow(0.5 + 0.5 * sin(swirl * 2.0), 3.0);\n" +
        " float band = exp(-pow((r - horizon * 2.2) / (horizon * 1.1), 2.0));\n" +
        " float doppler = 0.6 + 0.4 * cos(ang);\n" +
        " float3 gold = mix(float3(1.0, 0.55, 0.10), float3(1.0, 0.92, 0.60), arms);\n" +
        " o = over(o, gold, band * (0.35 + 0.65 * arms) * doppler * step(horizon, r) * pull);\n" +
        " o = over(o, float3(1.0, 0.75, 0.35), band * 0.25 * step(horizon, r) * pull);\n" +
        " o = over(o, float3(1.0, 0.95, 0.8), photon * pull);\n" +
        " float outer = ring(r, horizon * 4.0 + 0.6 * e, 0.03) * 0.4;\n" +
        " o = over(o, float3(1.0, 0.7, 0.3), outer * pull);\n" +
        " }\n" +
        " if (m == 94) {\n" +
        " float bloom = smoothstep(0.0, 0.7, e);\n" +
        " for (int layer = 0; layer < 3; layer++) {\n" +
        " float fl = float(layer);\n" +
        " float petals = 6.0 + fl * 2.0;\n" +
        " float rot = fl * 0.4 + t * (fl - 1.0) * 1.2;\n" +
        " float a = ang + rot;\n" +
        " float sector = 6.2831853 / petals;\n" +
        " float local = abs(fract(a / sector + 0.5) - 0.5) * sector;\n" +
        " float plen = (0.25 + fl * 0.22) * bloom + 0.08;\n" +
        " float shape = plen * pow(max(cos(local * petals * 0.5), 0.0), 0.6) * (1.0 - 0.25 * fl * 0.0);\n" +
        " float petal = (1.0 - smoothstep(shape - 0.02, shape + 0.01, r)) * step(r, plen + 0.02);\n" +
        " float edge = ring(r, shape, 0.010 + aa) * step(local, sector * 0.5);\n" +
        " float3 c = mix(float3(0.15, 0.95, 1.0), float3(0.65, 0.30, 1.0), fl / 2.0);\n" +
        " o = over(o, c, petal * 0.28);\n" +
        " o = over(o, c, edge * 0.95);\n" +
        " o = over(o, mix(c, float3(1.0), 0.5), ring(r, shape, 0.03) * step(local, sector * 0.5) * 0.25);\n" +
        " }\n" +
        " o = over(o, float3(1.0, 0.95, 0.8), exp(-r * r / 0.006) * bloom);\n" +
        " }\n" +
        " if (m == 95) {\n" +
        " float front = 0.05 + 1.35 * e;\n" +
        " float inside = 1.0 - smoothstep(front - 0.05, front + 0.02, r);\n" +
        " float scan = step(0.5, fract(fragCoord.y / 4.0));\n" +
        " float sweepA = t * 9.0;\n" +
        " float da = mod(ang - sweepA + 3.14159265, 6.2831853) - 3.14159265;\n" +
        " float beam = exp(-pow(da / 0.35, 2.0)) * step(da, 0.0) * inside;\n" +
        " float rings = 0.0;\n" +
        " for (int i = 1; i <= 4; i++) {\n" +
        " rings += ring(r, front * float(i) / 4.0, 0.006 + aa) * 0.6;\n" +
        " }\n" +
        " float spokes = pow(abs(cos(ang * 2.0)), 300.0) + pow(abs(sin(ang * 2.0)), 300.0);\n" +
        " float3 green = float3(0.25, 1.0, 0.45);\n" +
        " float3 cyanC = float3(0.20, 0.95, 0.95);\n" +
        " float3 c = mix(green, cyanC, 0.5 + 0.5 * sin(r * 6.0 - t * 4.0));\n" +
        " o = over(o, float3(0.0, 0.08, 0.04), inside * 0.45);\n" +
        " o = over(o, c, inside * (0.08 + 0.10 * scan));\n" +
        " o = over(o, c, beam * 0.8);\n" +
        " o = over(o, float3(0.8, 1.0, 0.85), rings * inside);\n" +
        " o = over(o, c, spokes * inside * 0.5);\n" +
        " o = over(o, float3(0.7, 1.0, 0.8), ring(r, front, 0.02) * 0.9);\n" +
        " float2 nuv = fragCoord / max(uResolution, float2(1.0)) * 2.0 - 1.0;\n" +
        " float curve = 1.0 - 0.15 * dot(nuv, nuv);\n" +
        " o *= clamp(curve, 0.6, 1.0);\n" +
        " }\n" +
        " if (m == 96) {\n" +
        " float front = 0.05 + 1.4 * e;\n" +
        " float inside = 1.0 - smoothstep(front - 0.08, front, r);\n" +
        " float scale = 9.0;\n" +
        " float2 p = v * scale;\n" +
        " float2 ip = floor(p);\n" +
        " float2 fp = fract(p);\n" +
        " float best = 8.0;\n" +
        " float second = 8.0;\n" +
        " float2 bestId = float2(0.0);\n" +
        " for (int y = -1; y <= 1; y++) {\n" +
        " for (int x = -1; x <= 1; x++) {\n" +
        " float2 g = float2(float(x), float(y));\n" +
        " float2 o2 = float2(hash21(ip + g + 96.0), hash21(ip + g + 17.3));\n" +
        " float2 dv = g + o2 - fp;\n" +
        " float dd = dot(dv, dv);\n" +
        " if (dd < best) { second = best; best = dd; bestId = ip + g; }\n" +
        " else { if (dd < second) { second = dd; } }\n" +
        " }\n" +
        " }\n" +
        " float edge = 1.0 - smoothstep(0.02, 0.08, sqrt(second) - sqrt(best));\n" +
        " float h = hash21(bestId + 3.7);\n" +
        " float3 jewel = spectrum(h);\n" +
        " jewel = mix(jewel, jewel * jewel, 0.4);\n" +
        " float shine = 0.7 + 0.3 * sin(t * 10.0 + h * 20.0);\n" +
        " o = over(o, jewel * 0.85, inside * (1.0 - edge) * 0.85 * shine);\n" +
        " o = over(o, float3(0.05, 0.03, 0.05), edge * inside * 0.85);\n" +
        " o = over(o, mix(jewel, float3(1.0), 0.4), ring(r, front, 0.02) * 0.8);\n" +
        " }\n" +
        " if (m == 97) {\n" +
        " float unfold = smoothstep(0.0, 0.8, e);\n" +
        " float rot = t * 2.5;\n" +
        " float sides = 3.0 + floor(t * 5.0);\n" +
        " float a = ang + rot;\n" +
        " float seg = 6.2831853 / sides;\n" +
        " float poly = cos(seg * 0.5) / max(cos(mod(a, seg) - seg * 0.5), 0.001);\n" +
        " float rad = (0.15 + 0.75 * unfold);\n" +
        " float dpoly = r / max(poly, 0.001);\n" +
        " float edge = ring(dpoly, rad, 0.012 + aa);\n" +
        " float edge2 = ring(dpoly, rad * 0.7, 0.008 + aa);\n" +
        " float inner = ring(r, rad * 0.45, 0.006 + aa);\n" +
        " float fold = pow(abs(cos(a * sides * 0.5)), 20.0) * step(dpoly, rad);\n" +
        " float3 c = mix(float3(1.0, 0.20, 0.70), float3(0.20, 0.90, 1.0), 0.5 + 0.5 * sin(a * 2.0 + t * 3.0));\n" +
        " o = over(o, c, edge * 0.95);\n" +
        " o = over(o, mix(c, float3(1.0), 0.4), ring(dpoly, rad, 0.05) * 0.35);\n" +
        " o = over(o, float3(0.9, 0.6, 1.0), edge2 * 0.8);\n" +
        " o = over(o, float3(1.0), inner * 0.6);\n" +
        " o = over(o, c, fold * 0.35 * (1.0 - t));\n" +
        " o = over(o, float3(1.0), exp(-r * r / 0.005) * (1.0 - t));\n" +
        " }\n" +
        " if (m == 98) {\n" +
        " float2 sky = fragCoord / max(uResolution, float2(1.0));\n" +
        " o = over(o, float3(0.02, 0.03, 0.10), (1.0 - smoothstep(0.5, 1.4, r)) * 0.3);\n" +
        " float stars = step(0.988, hash21(floor(sky * 110.0)));\n" +
        " o = over(o, float3(0.9, 0.95, 1.0), stars * 0.5);\n" +
        " for (int i = 0; i < 28; i++) {\n" +
        " float fi = float(i);\n" +
        " float h = hash21(float2(fi, 98.3));\n" +
        " float h2 = hash21(float2(fi, 98.9));\n" +
        " float a = fi * 2.39996 + (h - 0.5) * 0.3;\n" +
        " float2 d2 = float2(cos(a), sin(a));\n" +
        " float head = (0.1 + 1.3 * e) * (0.6 + 0.4 * h2) + h * 0.1;\n" +
        " float along = dot(v, d2);\n" +
        " float side = rot2y(v, -a);\n" +
        " float len = 0.12 + 0.25 * h;\n" +
        " float trail = smoothstep(head - len, head, along) * (1.0 - smoothstep(head, head + 0.01, along));\n" +
        " float line = trail * exp(-side * side / 0.00004);\n" +
        " float headGlow = exp(-dot(v - d2 * head, v - d2 * head) / 0.0004);\n" +
        " float3 c = mix(float3(1.0, 0.80, 0.35), float3(0.45, 0.70, 1.0), h2);\n" +
        " o = over(o, c, line * 0.9);\n" +
        " o = over(o, float3(1.0), headGlow * 0.9);\n" +
        " }\n" +
        " o = over(o, float3(1.0, 0.95, 0.8), exp(-r * r / 0.01) * (1.0 - smoothstep(0.0, 0.4, t)));\n" +
        " }\n" +
        " if (m == 99) {\n" +
        " float pulse = 0.5 + 0.5 * sin(t * 10.0);\n" +
        " float bellR = 0.16 + 0.10 * pulse + 0.25 * e;\n" +
        "  float2 bv = float2(v.x, (v.y + 0.05) * 1.25);\n" +
        " float bellMask = (1.0 - smoothstep(bellR * 0.75, bellR, length(bv))) * step(v.y, 0.08 + 0.1 * e);\n" +
        " float rim = ring(length(bv), bellR, 0.02) * step(v.y, 0.1);\n" +
        " float spread = 0.2 + 0.9 * e;\n" +
        " for (int i = 0; i < 9; i++) {\n" +
        " float fi = float(i);\n" +
        " float base = (fi / 8.0 - 0.5) * 1.4;\n" +
        " float2 start = float2(base * bellR * 0.8, 0.05);\n" +
        " float yy = v.y - start.y;\n" +
        " float sway = 0.06 * sin(yy * 12.0 - t * 9.0 + fi * 1.3) * smoothstep(0.0, 0.3, yy);\n" +
        " float dx = v.x - start.x * (1.0 + yy * 1.2) - sway;\n" +
        " float vis = step(0.0, yy) * (1.0 - smoothstep(spread * 0.7, spread, yy));\n" +
        " float tend = exp(-dx * dx / 0.00012) * vis;\n" +
        " float glow = exp(-dx * dx / 0.0012) * vis;\n" +
        " float3 c = mix(float3(0.65, 0.25, 1.0), float3(0.20, 0.95, 0.95), fi / 8.0);\n" +
        " o = over(o, c, glow * 0.35);\n" +
        " o = over(o, mix(c, float3(1.0), 0.4), tend * 0.85);\n" +
        " }\n" +
        " float3 violet = float3(0.60, 0.25, 1.0);\n" +
        " float3 aqua = float3(0.20, 0.95, 0.95);\n" +
        " o = over(o, mix(violet, aqua, clamp(0.5 - bv.y, 0.0, 1.0)), bellMask * (0.35 + 0.25 * pulse));\n" +
        " o = over(o, float3(0.9, 0.8, 1.0), rim * 0.8);\n" +
        " o = over(o, aqua, ring(r, spread, 0.03) * 0.35);\n" +
        " o = over(o, float3(1.0), exp(-dot(bv, bv) / 0.004) * (0.4 + 0.4 * pulse));\n" +
        " }\n" +
        " if (!full) {\n" +
        " o *= 1.0 - smoothstep(0.90, 1.05, r);\n" +
        " }\n" +
        " return half4(o * env);\n" +
        "}\n";

    static final String SOURCE = join(PART_1, PART_2, PART_3);

    private static volatile String cachedHeader;
    private static volatile String cachedFooter;
    private static volatile java.util.Map<Integer, String> cachedBlocks;
    private static final java.util.concurrent.ConcurrentHashMap<Integer, String> MODE_SOURCES =
        new java.util.concurrent.ConcurrentHashMap<>();

    private static void ensureParsed() {
        if (cachedBlocks != null) return;
        synchronized (ExtraAnimationShader.class) {
            if (cachedBlocks != null) return;
            String all = SOURCE;
            int firstModeIdx = all.indexOf(" if (m == 11) {\n");
            int footerIdx = all.indexOf(" if (!full) {\n");
            if (firstModeIdx < 0 || footerIdx < 0 || footerIdx <= firstModeIdx) {
                cachedHeader = "";
                cachedFooter = "";
                cachedBlocks = java.util.Collections.emptyMap();
                return;
            }
            cachedHeader = all.substring(0, firstModeIdx);
            cachedFooter = all.substring(footerIdx);
            String body = all.substring(firstModeIdx, footerIdx);
            java.util.HashMap<Integer, String> map = new java.util.HashMap<>(128);
            int pos = 0;
            String marker = " if (m == ";
            while (pos < body.length()) {
                int start = body.indexOf(marker, pos);
                if (start < 0) break;
                int numStart = start + marker.length();
                int numEnd = body.indexOf(") {\n", numStart);
                if (numEnd < 0) break;
                int modeId;
                try {
                    modeId = Integer.parseInt(body.substring(numStart, numEnd).trim());
                } catch (NumberFormatException e) {
                    pos = numEnd + 1;
                    continue;
                }
                int next = body.indexOf(marker, numEnd);
                int end = next >= 0 ? next : body.length();
                map.put(modeId, body.substring(start, end));
                pos = end;
            }
            cachedBlocks = map;
        }
    }

    /**
     * Returns a compact AGSL shader containing ONLY the requested mode (typically ~75 lines / ~2.5 KB)
     * instead of the monolithic 1,686-line shader. Avoids Android 14 SkSL / budget GPU shader
     * compilation failures and OOM when opening the Animation Catalog.
     */
    static String sourceForMode(int mode) {
        String cached = MODE_SOURCES.get(mode);
        if (cached != null) return cached;
        ensureParsed();
        String block = cachedBlocks.get(mode);
        if (block == null || cachedHeader.isEmpty() || cachedFooter.isEmpty()) {
            return SOURCE;
        }
        String src = new StringBuilder(cachedHeader.length() + block.length() + cachedFooter.length())
            .append(cachedHeader)
            .append(block)
            .append(cachedFooter)
            .toString();
        MODE_SOURCES.put(mode, src);
        return src;
    }

    static int parsedModeCount() {
        ensureParsed();
        return cachedBlocks.size();
    }
}
