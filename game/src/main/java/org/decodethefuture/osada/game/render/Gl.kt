package org.decodethefuture.osada.game.render

import android.opengl.GLES30.*
import android.util.Log
import java.nio.ByteBuffer
import java.nio.ByteOrder

object Shaders {
    const val WORLD_VS = """#version 300 es
layout(location=0) in vec3 aPos;
layout(location=1) in vec3 aNor;
layout(location=2) in vec4 aCol;
uniform mat4 uVP;
uniform mat4 uModel;
uniform mat4 uLightVP;
out vec3 vNor;
out vec4 vCol;
out vec4 vLight;
out vec3 vWorld;
void main() {
    vec4 w = uModel * vec4(aPos, 1.0);
    vWorld = w.xyz;
    vNor = mat3(uModel) * aNor;
    vCol = aCol;
    vLight = uLightVP * w;
    gl_Position = uVP * w;
}
"""

    const val WORLD_FS = """#version 300 es
precision highp float;
precision highp sampler2DShadow;
in vec3 vNor;
in vec4 vCol;
in vec4 vLight;
in vec3 vWorld;
uniform vec3 uSunDir;
uniform sampler2DShadow uShadow;
uniform float uShadowOn;
uniform float uTexel;
uniform vec4 uTint;
uniform float uAlpha;
uniform float uGrid;
uniform float uTime;
out vec4 oColor;

float shadowAt() {
    vec3 p = vLight.xyz / vLight.w * 0.5 + 0.5;
    if (p.x <= 0.0 || p.x >= 1.0 || p.y <= 0.0 || p.y >= 1.0 || p.z >= 1.0) return 1.0;
    float s = 0.0;
    for (int x = -1; x <= 1; x++)
        for (int y = -1; y <= 1; y++)
            s += texture(uShadow, vec3(p.xy + vec2(float(x), float(y)) * uTexel * 1.25, p.z - 0.0015));
    return s / 9.0;
}

void main() {
    vec3 n = normalize(vNor);
    vec3 base = vCol.rgb;
    float mat = vCol.a;
    if (mat < 0.35) {
        // Crystals glow on their own and shimmer a little.
        float pulse = 0.9 + 0.12 * sin(uTime * 2.6 + vWorld.x * 3.0 + vWorld.y * 5.0);
        vec3 c = base * (0.78 + 0.32 * max(n.y, 0.0) + 0.18 * max(dot(n, uSunDir), 0.0)) * pulse + vec3(0.06, 0.1, 0.12);
        oColor = vec4(mix(c, uTint.rgb, uTint.a), uAlpha);
        return;
    }
    if (uGrid > 0.5 && n.y > 0.9 && mat > 0.9) {
        vec2 g = abs(fract(vWorld.xz) - 0.5);
        float l = smoothstep(0.462, 0.5, max(g.x, g.y));
        base *= 1.0 - 0.075 * l;
    }
    float spec = 0.0;
    if (mat > 0.4 && mat < 0.6) {
        float w1 = sin(vWorld.x * 2.3 + uTime * 1.3 + sin(vWorld.z * 1.7 + uTime * 0.4));
        float w2 = sin(vWorld.z * 2.9 - uTime * 1.1 + vWorld.x * 0.7);
        float w = w1 * w2;
        base = mix(base, vec3(0.66, 0.88, 1.0), smoothstep(0.45, 0.95, w) * 0.5);
        spec = smoothstep(0.82, 1.0, w) * 0.22;
    }
    float ndl = max(dot(n, uSunDir), 0.0);
    float sh = uShadowOn > 0.5 ? shadowAt() : 1.0;
    float hemi = n.y * 0.5 + 0.5;
    vec3 amb = mix(vec3(0.50, 0.48, 0.47), vec3(0.70, 0.75, 0.88), hemi) * 0.70;
    vec3 fillDir = normalize(vec3(-uSunDir.x, 0.35, -uSunDir.z));
    vec3 fill = vec3(0.62, 0.70, 0.92) * 0.16 * max(dot(n, fillDir), 0.0);
    vec3 sun = vec3(1.0, 0.95, 0.85) * 0.50 * ndl * sh;
    vec3 c = base * (amb + fill + sun) + spec;
    c = mix(c, uTint.rgb, uTint.a);
    oColor = vec4(c, uAlpha);
}
"""

    const val DEPTH_VS = """#version 300 es
layout(location=0) in vec3 aPos;
uniform mat4 uLightVP;
uniform mat4 uModel;
void main() {
    gl_Position = uLightVP * uModel * vec4(aPos, 1.0);
}
"""

    const val DEPTH_FS = """#version 300 es
precision mediump float;
void main() {}
"""

    const val CLOUD_VS = """#version 300 es
layout(location=0) in vec3 aPos;
uniform mat4 uVP;
uniform float uHeight;
out vec2 vXZ;
void main() {
    vXZ = aPos.xz;
    gl_Position = uVP * vec4(aPos.x, uHeight, aPos.z, 1.0);
}
"""

    const val CLOUD_FS = """#version 300 es
precision highp float;
in vec2 vXZ;
uniform sampler2D uMask;
uniform float uTime;
uniform float uLayer;
uniform vec3 uPreview;
uniform float uHalf;
uniform float uN;
out vec4 oColor;

float hash(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}
float vnoise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    vec2 u = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + vec2(1.0, 0.0)), u.x),
               mix(hash(i + vec2(0.0, 1.0)), hash(i + vec2(1.0, 1.0)), u.x), u.y);
}
float fbm(vec2 p) {
    float s = 0.0;
    float a = 0.5;
    for (int i = 0; i < 4; i++) {
        s += a * vnoise(p);
        p = p * 2.03 + vec2(1.7, 9.2);
        a *= 0.5;
    }
    return s / 0.9375;
}

void main() {
    vec2 p = vXZ;
    vec2 drift = vec2(uTime * 0.05, uTime * 0.021);
    float n1 = fbm(p * 0.15 + drift + uLayer * 3.7);
    float n2 = fbm(p * 0.41 - drift * 1.6 + uLayer * 1.3);
    vec2 warp = vec2(n1 - 0.5, n2 - 0.5) * 3.2;
    float m = texture(uMask, (p + warp + uHalf) / uN).r;
    float fog = 1.0 - m;
    float d = fog * 1.7 - 0.2 + (n1 - 0.5) * 0.8 + (n2 - 0.5) * 0.35 - uLayer * 0.14;
    float a = smoothstep(0.42, 0.70, d);
    float light = clamp(0.5 + n2 * 0.5 + (n1 - 0.5) * 0.45 + uLayer * 0.07, 0.0, 1.0);
    vec3 col = mix(vec3(0.71, 0.75, 0.85), vec3(1.0), light);
    col *= mix(0.86, 1.0, smoothstep(0.42, 0.95, d));
    if (uPreview.z > 0.0) {
        float dist = length(p - uPreview.xy);
        float inR = 1.0 - smoothstep(uPreview.z - 1.5, uPreview.z + 0.4, dist);
        float pulse = 0.8 + 0.2 * sin(uTime * 3.0);
        col = mix(col, vec3(0.58, 0.98, 0.42), inR * fog * 0.62 * pulse);
    }
    oColor = vec4(col, a);
}
"""
}

class Program(vs: String, fs: String) {
    val id: Int = glCreateProgram()
    private val locs = HashMap<String, Int>()

    init {
        val v = compile(GL_VERTEX_SHADER, vs)
        val f = compile(GL_FRAGMENT_SHADER, fs)
        glAttachShader(id, v)
        glAttachShader(id, f)
        glLinkProgram(id)
        val ok = IntArray(1)
        glGetProgramiv(id, GL_LINK_STATUS, ok, 0)
        if (ok[0] == 0) error("link: " + glGetProgramInfoLog(id))
        glDeleteShader(v)
        glDeleteShader(f)
    }

    private fun compile(type: Int, src: String): Int {
        val s = glCreateShader(type)
        glShaderSource(s, src)
        glCompileShader(s)
        val ok = IntArray(1)
        glGetShaderiv(s, GL_COMPILE_STATUS, ok, 0)
        if (ok[0] == 0) {
            val log = glGetShaderInfoLog(s)
            Log.e("Osada", "shader: $log")
            error("shader: $log")
        }
        return s
    }

    fun use() = glUseProgram(id)
    fun loc(name: String) = locs.getOrPut(name) { glGetUniformLocation(id, name) }
    fun mat(name: String, m: FloatArray) = glUniformMatrix4fv(loc(name), 1, false, m, 0)
    fun f(name: String, v: Float) = glUniform1f(loc(name), v)
    fun v3(name: String, x: Float, y: Float, z: Float) = glUniform3f(loc(name), x, y, z)
    fun v4(name: String, x: Float, y: Float, z: Float, w: Float) = glUniform4f(loc(name), x, y, z, w)
    fun i(name: String, v: Int) = glUniform1i(loc(name), v)
}

/** A static triangle list in GPU memory. */
class Mesh(data: FloatArray, count: Int = data.size) {
    private val vao: Int
    private val vbo: Int
    val vertices = count / MeshBuilder.STRIDE

    init {
        val ids = IntArray(1)
        glGenVertexArrays(1, ids, 0); vao = ids[0]
        glGenBuffers(1, ids, 0); vbo = ids[0]
        glBindVertexArray(vao)
        glBindBuffer(GL_ARRAY_BUFFER, vbo)
        val buf = ByteBuffer.allocateDirect(count * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
        buf.put(data, 0, count).position(0)
        glBufferData(GL_ARRAY_BUFFER, count * 4, buf, GL_STATIC_DRAW)
        val stride = MeshBuilder.STRIDE * 4
        glEnableVertexAttribArray(0)
        glVertexAttribPointer(0, 3, GL_FLOAT, false, stride, 0)
        glEnableVertexAttribArray(1)
        glVertexAttribPointer(1, 3, GL_FLOAT, false, stride, 12)
        glEnableVertexAttribArray(2)
        glVertexAttribPointer(2, 4, GL_FLOAT, false, stride, 24)
        glBindVertexArray(0)
    }

    constructor(b: MeshBuilder) : this(b.data, b.size)

    fun draw() {
        if (vertices == 0) return
        glBindVertexArray(vao)
        glDrawArrays(GL_TRIANGLES, 0, vertices)
    }

    fun release() {
        glDeleteBuffers(1, intArrayOf(vbo), 0)
        glDeleteVertexArrays(1, intArrayOf(vao), 0)
    }
}
