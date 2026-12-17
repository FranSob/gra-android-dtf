'use strict';
// WebGL2 renderer: the walk, the camera, shadows, clouds. Port of GameRenderer.kt.

const M4 = {
  ident: () => { const m = new Float32Array(16); m[0] = m[5] = m[10] = m[15] = 1; return m; },
  mul(a, b) {
    const r = new Float32Array(16);
    for (let c = 0; c < 4; c++) for (let row = 0; row < 4; row++) {
      let s = 0; for (let k = 0; k < 4; k++) s += a[k * 4 + row] * b[c * 4 + k]; r[c * 4 + row] = s;
    }
    return r;
  },
  persp(fovDeg, aspect, n, f) {
    const t = 1 / Math.tan(fovDeg * Math.PI / 360), m = new Float32Array(16);
    m[0] = t / aspect; m[5] = t; m[10] = (f + n) / (n - f); m[11] = -1; m[14] = 2 * f * n / (n - f); return m;
  },
  ortho(l, r, b, t, n, f) {
    const m = M4.ident();
    m[0] = 2 / (r - l); m[5] = 2 / (t - b); m[10] = -2 / (f - n);
    m[12] = -(r + l) / (r - l); m[13] = -(t + b) / (t - b); m[14] = -(f + n) / (f - n); return m;
  },
  lookAt(ex, ey, ez, cx, cy, cz) {
    let fx = cx - ex, fy = cy - ey, fz = cz - ez; const fl = Math.hypot(fx, fy, fz); fx /= fl; fy /= fl; fz /= fl;
    let sx = fy * 0 - fz * 1, sy = fz * 0 - fx * 0, sz = fx * 1 - fy * 0; const sl = Math.hypot(sx, sy, sz); sx /= sl; sy /= sl; sz /= sl;
    const ux = sy * fz - sz * fy, uy = sz * fx - sx * fz, uz = sx * fy - sy * fx;
    const m = M4.ident();
    m[0] = sx; m[4] = sy; m[8] = sz; m[1] = ux; m[5] = uy; m[9] = uz; m[2] = -fx; m[6] = -fy; m[10] = -fz;
    m[12] = -(sx * ex + sy * ey + sz * ez); m[13] = -(ux * ex + uy * ey + uz * ez); m[14] = fx * ex + fy * ey + fz * ez;
    return m;
  },
  translate(m, x, y, z) { const t = M4.ident(); t[12] = x; t[13] = y; t[14] = z; return M4.mul(m, t); },
  rotY(m, r) { const c = Math.cos(r), s = Math.sin(r), t = M4.ident(); t[0] = c; t[2] = -s; t[8] = s; t[10] = c; return M4.mul(m, t); },
  rotX(m, r) { const c = Math.cos(r), s = Math.sin(r), t = M4.ident(); t[5] = c; t[6] = s; t[9] = -s; t[10] = c; return M4.mul(m, t); },
  scale(m, s) { const t = M4.ident(); t[0] = t[5] = t[10] = s; return M4.mul(m, t); },
  invert(m) {
    const inv = new Float32Array(16);
    inv[0] = m[5] * m[10] * m[15] - m[5] * m[11] * m[14] - m[9] * m[6] * m[15] + m[9] * m[7] * m[14] + m[13] * m[6] * m[11] - m[13] * m[7] * m[10];
    inv[4] = -m[4] * m[10] * m[15] + m[4] * m[11] * m[14] + m[8] * m[6] * m[15] - m[8] * m[7] * m[14] - m[12] * m[6] * m[11] + m[12] * m[7] * m[10];
    inv[8] = m[4] * m[9] * m[15] - m[4] * m[11] * m[13] - m[8] * m[5] * m[15] + m[8] * m[7] * m[13] + m[12] * m[5] * m[11] - m[12] * m[7] * m[9];
    inv[12] = -m[4] * m[9] * m[14] + m[4] * m[10] * m[13] + m[8] * m[5] * m[14] - m[8] * m[6] * m[13] - m[12] * m[5] * m[10] + m[12] * m[6] * m[9];
    inv[1] = -m[1] * m[10] * m[15] + m[1] * m[11] * m[14] + m[9] * m[2] * m[15] - m[9] * m[3] * m[14] - m[13] * m[2] * m[11] + m[13] * m[3] * m[10];
    inv[5] = m[0] * m[10] * m[15] - m[0] * m[11] * m[14] - m[8] * m[2] * m[15] + m[8] * m[3] * m[14] + m[12] * m[2] * m[11] - m[12] * m[3] * m[10];
    inv[9] = -m[0] * m[9] * m[15] + m[0] * m[11] * m[13] + m[8] * m[1] * m[15] - m[8] * m[3] * m[13] - m[12] * m[1] * m[11] + m[12] * m[3] * m[9];
    inv[13] = m[0] * m[9] * m[14] - m[0] * m[10] * m[13] - m[8] * m[1] * m[14] + m[8] * m[2] * m[13] + m[12] * m[1] * m[10] - m[12] * m[2] * m[9];
    inv[2] = m[1] * m[6] * m[15] - m[1] * m[7] * m[14] - m[5] * m[2] * m[15] + m[5] * m[3] * m[14] + m[13] * m[2] * m[7] - m[13] * m[3] * m[6];
    inv[6] = -m[0] * m[6] * m[15] + m[0] * m[7] * m[14] + m[4] * m[2] * m[15] - m[4] * m[3] * m[14] - m[12] * m[2] * m[7] + m[12] * m[3] * m[6];
    inv[10] = m[0] * m[5] * m[15] - m[0] * m[7] * m[13] - m[4] * m[1] * m[15] + m[4] * m[3] * m[13] + m[12] * m[1] * m[7] - m[12] * m[3] * m[5];
    inv[14] = -m[0] * m[5] * m[14] + m[0] * m[6] * m[13] + m[4] * m[1] * m[14] - m[4] * m[2] * m[13] - m[12] * m[1] * m[6] + m[12] * m[2] * m[5];
    inv[3] = -m[1] * m[6] * m[11] + m[1] * m[7] * m[10] + m[5] * m[2] * m[11] - m[5] * m[3] * m[10] - m[9] * m[2] * m[7] + m[9] * m[3] * m[6];
    inv[7] = m[0] * m[6] * m[11] - m[0] * m[7] * m[10] - m[4] * m[2] * m[11] + m[4] * m[3] * m[10] + m[8] * m[2] * m[7] - m[8] * m[3] * m[6];
    inv[11] = -m[0] * m[5] * m[11] + m[0] * m[7] * m[9] + m[4] * m[1] * m[11] - m[4] * m[3] * m[9] - m[8] * m[1] * m[7] + m[8] * m[3] * m[5];
    inv[15] = m[0] * m[5] * m[10] - m[0] * m[6] * m[9] - m[4] * m[1] * m[10] + m[4] * m[2] * m[9] + m[8] * m[1] * m[6] - m[8] * m[2] * m[5];
    const det = m[0] * inv[0] + m[1] * inv[4] + m[2] * inv[8] + m[3] * inv[12];
    for (let i = 0; i < 16; i++) inv[i] /= det;
    return inv;
  },
  xform(m, v) {
    return [0, 1, 2, 3].map(r => m[r] * v[0] + m[4 + r] * v[1] + m[8 + r] * v[2] + m[12 + r] * v[3]);
  },
};

class Renderer {
  constructor(canvas, world, startX, startZ, listener) {
    this.canvas = canvas; this.world = world; this.listener = listener;
    const gl = canvas.getContext('webgl2', { antialias: true, alpha: false, preserveDrawingBuffer: false });
    if (!gl) throw new Error('WebGL2 niedostępny');
    this.gl = gl;
    this.input = { moveX: 0, moveY: 0, camX: 0, camY: 0 };
    this.px = startX; this.pz = startZ; this.tx = startX; this.tz = startZ;
    this.facing = 0.6; this.walk = 0; this.walkAmount = 0; this.lastReport = 0;
    this.yaw = 0.785; this.pitch = 0.62; this.zoom = 8.5; // zoom = half the visible width, in tiles
    this.pendingYaw = 0; this.pendingZoom = 1;
    this.time = 0; this.last = 0;
    this.buildings = []; this.occupied = new Uint8Array(N * N); this.spawn = {};
    this.collected = new Set(); this.pickedAt = {}; this.reported = new Set();
    this.mask = new Float32Array(N * N); this.maskTarget = new Float32Array(N * N); this.maskDirty = true; this.reveals = [];
    this.ghost = null; this.preview = [0, 0, 0];
    const s = [0.34, 0.66, 0.68], l = Math.hypot(...s); this.sun = s.map(v => v / l);
    this.shadowSize = 2048;
    this.setup();
  }

  program(vs, fs) {
    const gl = this.gl;
    const sh = (type, src) => {
      const s = gl.createShader(type); gl.shaderSource(s, src); gl.compileShader(s);
      if (!gl.getShaderParameter(s, gl.COMPILE_STATUS)) throw new Error(gl.getShaderInfoLog(s));
      return s;
    };
    const p = gl.createProgram();
    gl.attachShader(p, sh(gl.VERTEX_SHADER, vs)); gl.attachShader(p, sh(gl.FRAGMENT_SHADER, fs)); gl.linkProgram(p);
    if (!gl.getProgramParameter(p, gl.LINK_STATUS)) throw new Error(gl.getProgramInfoLog(p));
    const locs = {};
    const loc = n => (n in locs ? locs[n] : (locs[n] = gl.getUniformLocation(p, n)));
    return {
      use: () => gl.useProgram(p),
      mat: (n, m) => gl.uniformMatrix4fv(loc(n), false, m),
      f: (n, v) => gl.uniform1f(loc(n), v),
      v3: (n, a, b, c) => gl.uniform3f(loc(n), a, b, c),
      v4: (n, a, b, c, d) => gl.uniform4f(loc(n), a, b, c, d),
      i: (n, v) => gl.uniform1i(loc(n), v),
    };
  }

  mesh(builder) {
    const gl = this.gl;
    const vao = gl.createVertexArray(), vbo = gl.createBuffer();
    gl.bindVertexArray(vao); gl.bindBuffer(gl.ARRAY_BUFFER, vbo);
    gl.bufferData(gl.ARRAY_BUFFER, builder.data.subarray(0, builder.size), gl.STATIC_DRAW);
    const st = STRIDE * 4;
    gl.enableVertexAttribArray(0); gl.vertexAttribPointer(0, 3, gl.FLOAT, false, st, 0);
    gl.enableVertexAttribArray(1); gl.vertexAttribPointer(1, 3, gl.FLOAT, false, st, 12);
    gl.enableVertexAttribArray(2); gl.vertexAttribPointer(2, 4, gl.FLOAT, false, st, 24);
    gl.bindVertexArray(null);
    const count = builder.size / STRIDE;
    return { draw: () => { if (count) { gl.bindVertexArray(vao); gl.drawArrays(gl.TRIANGLES, 0, count); } } };
  }

  setup() {
    const gl = this.gl;
    this.world3d = this.program(SHADERS.WORLD_VS, SHADERS.WORLD_FS);
    this.depth = this.program(SHADERS.DEPTH_VS, SHADERS.DEPTH_FS);
    this.clouds = this.program(SHADERS.CLOUD_VS, SHADERS.CLOUD_FS);
    const w = this.world;
    this.terrain = this.mesh(Models.terrain(w));
    this.treesM = this.mesh(Models.trees(w));
    this.propsM = this.mesh(Models.props(w));
    this.bridgeM = this.mesh(Models.bridge(w));
    this.crystalM = this.mesh(Models.crystalCluster());
    this.footprintM = this.mesh(Models.footprint());
    const cq = new MeshBuilder(); cq.flat(-90, -90, 90, 90, 0, 0xFFFFFF); this.cloudQuad = this.mesh(cq);
    this.hero = Models.character().map(b => this.mesh(b));
    this.buildingMeshes = {};

    this.shadowTex = gl.createTexture();
    gl.bindTexture(gl.TEXTURE_2D, this.shadowTex);
    gl.texImage2D(gl.TEXTURE_2D, 0, gl.DEPTH_COMPONENT24, this.shadowSize, this.shadowSize, 0, gl.DEPTH_COMPONENT, gl.UNSIGNED_INT, null);
    gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MIN_FILTER, gl.LINEAR);
    gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MAG_FILTER, gl.LINEAR);
    gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_S, gl.CLAMP_TO_EDGE);
    gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_T, gl.CLAMP_TO_EDGE);
    gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_COMPARE_MODE, gl.COMPARE_REF_TO_TEXTURE);
    gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_COMPARE_FUNC, gl.LEQUAL);
    this.shadowFbo = gl.createFramebuffer();
    gl.bindFramebuffer(gl.FRAMEBUFFER, this.shadowFbo);
    gl.framebufferTexture2D(gl.FRAMEBUFFER, gl.DEPTH_ATTACHMENT, gl.TEXTURE_2D, this.shadowTex, 0);
    gl.drawBuffers([gl.NONE]); gl.readBuffer(gl.NONE);
    gl.bindFramebuffer(gl.FRAMEBUFFER, null);

    this.maskTex = gl.createTexture();
    gl.bindTexture(gl.TEXTURE_2D, this.maskTex);
    gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MIN_FILTER, gl.LINEAR);
    gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MAG_FILTER, gl.LINEAR);
    gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_S, gl.CLAMP_TO_EDGE);
    gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_T, gl.CLAMP_TO_EDGE);
    this.maskBytes = new Uint8Array(N * N);
  }

  buildingMesh(type, level) {
    const k = type + level;
    return this.buildingMeshes[k] || (this.buildingMeshes[k] = this.mesh(Models.building(type, level)));
  }

  // ---- from the game ----
  setBuildings(list, animate) {
    const before = {}; for (const b of this.buildings) before[b.type] = b.level;
    this.buildings = list.map(b => ({ ...b }));
    this.occupied.fill(0);
    for (const b of list) for (let j = b.j; j < b.j + SIZE; j++) for (let i = b.i; i < b.i + SIZE; i++) if (this.world.inside(i, j)) this.occupied[this.world.idx(i, j)] = 1;
    if (animate) for (const b of list) if (before[b.type] !== b.level) this.spawn[b.type] = this.time;
  }
  setCollected(ids) {
    for (const id of ids) if (!this.collected.has(id) && !(id in this.pickedAt)) this.pickedAt[id] = this.time;
    this.collected = new Set(ids);
  }
  setMask(target, from) {
    this.maskTarget.set(target);
    if (!from) { this.mask.set(target); this.maskDirty = true; } else this.reveals.push({ x: from[0], z: from[1], r: from[2], start: this.time });
  }
  setGhost(type, i, j, valid, radius) {
    this.ghost = type ? { type, i, j, valid } : null;
    this.preview = type ? [i - HALF + 1, j - HALF + 1, radius] : [0, 0, 0];
  }
  resetPlayer(x, z) { this.px = this.tx = x; this.pz = this.tz = z; this.reported.clear(); this.pickedAt = {}; }

  /** Screen fraction → point on the ground. */
  pick(fx, fy) {
    const nx = 2 * fx - 1, ny = 1 - 2 * fy;
    const a = M4.xform(this.invVp, [nx, ny, -1, 1]), b = M4.xform(this.invVp, [nx, ny, 1, 1]);
    for (let k = 0; k < 3; k++) { a[k] /= a[3]; b[k] /= b[3]; }
    const dy = b[1] - a[1];
    if (Math.abs(dy) < 1e-6) return null;
    const t = -a[1] / dy;
    if (t < 0) return null;
    return [a[0] + (b[0] - a[0]) * t, a[2] + (b[2] - a[2]) * t];
  }

  // ---- per frame ----
  frame(nowMs) {
    const dt = this.last ? Math.min(0.05, (nowMs - this.last) / 1000) : 0.016;
    this.last = nowMs; this.time += dt;
    this.update(dt);
    this.camera();
    this.shadowPass();
    this.mainPass();
  }

  blockedTile(i, j) {
    if (!this.world.walkable(i, j)) return true;
    const k = this.world.idx(i, j);
    return this.occupied[k] || this.mask[k] < 0.5;
  }
  blocked(x, z) {
    const r = 0.24;
    return this.blockedTile(tileOf(x - r), tileOf(z - r)) || this.blockedTile(tileOf(x + r), tileOf(z - r)) ||
      this.blockedTile(tileOf(x - r), tileOf(z + r)) || this.blockedTile(tileOf(x + r), tileOf(z + r));
  }

  update(dt) {
    const inp = this.input;
    this.yaw += inp.camX * 2 * dt + this.pendingYaw; this.pendingYaw = 0;
    this.zoom = Math.min(24, Math.max(6, this.zoom * Math.exp(-inp.camY * 1.3 * dt) / this.pendingZoom)); this.pendingZoom = 1;

    let jx = inp.moveX, jy = inp.moveY;
    const m = Math.hypot(jx, jy);
    if (m > 1) { jx /= m; jy /= m; }
    if (m > 0.12) {
      const fx = -Math.sin(this.yaw), fz = -Math.cos(this.yaw), rx = Math.cos(this.yaw), rz = -Math.sin(this.yaw);
      const dx = rx * jx + fx * jy, dz = rz * jx + fz * jy;
      const sp = 3.4 * Math.min(1, m);
      const nx = this.px + dx * sp * dt, nz = this.pz + dz * sp * dt;
      if (!this.blocked(nx, this.pz)) this.px = nx;
      if (!this.blocked(this.px, nz)) this.pz = nz;
      let d = Math.atan2(dx, dz) - this.facing;
      while (d > PI) d -= TAU; while (d < -PI) d += TAU;
      this.facing += d * Math.min(1, dt * 12);
      this.walk += dt * (6 + 5 * Math.min(1, m));
      this.walkAmount = Math.min(1, this.walkAmount + dt * 6);
    } else this.walkAmount = Math.max(0, this.walkAmount - dt * 5);

    for (const c of this.world.crystals) {
      if (this.collected.has(c.id) || this.reported.has(c.id)) continue;
      if (Math.hypot(c.x - this.px, c.z - this.pz) < 1.15 && this.mask[this.world.idx(c.i, c.j)] > 0.5) {
        this.reported.add(c.id); this.listener.onCrystal(c.id);
      }
    }
    if (this.time - this.lastReport > 0.5) { this.lastReport = this.time; this.listener.onPlayerMoved(this.px, this.pz); }

    this.reveals = this.reveals.filter(r => {
      const radius = (this.time - r.start) * 7;
      for (let j = 0; j < N; j++) for (let i = 0; i < N; i++) {
        const k = this.world.idx(i, j);
        if (this.mask[k] < this.maskTarget[k] && Math.hypot(center(i) - r.x, center(j) - r.z) < radius) {
          this.mask[k] = Math.min(this.maskTarget[k], this.mask[k] + dt * 2.2); this.maskDirty = true;
        }
      }
      if (radius > r.r + 12) { this.mask.set(this.maskTarget); this.maskDirty = true; return false; }
      return true;
    });

    const f = Math.min(1, dt * 5);
    this.tx += (this.px - this.tx) * f; this.tz += (this.pz - this.tz) * f;
  }

  camera() {
    const w = this.canvas.width, h = this.canvas.height;
    // Isometric look: an orthographic camera from far away.
    const D = 60, W = this.zoom, H = W * h / w;
    const ex = this.tx + D * Math.cos(this.pitch) * Math.sin(this.yaw);
    const ey = D * Math.sin(this.pitch);
    const ez = this.tz + D * Math.cos(this.pitch) * Math.cos(this.yaw);
    this.vp = M4.mul(M4.ortho(-W, W, -H, H, 1, 160), M4.lookAt(ex, ey, ez, this.tx, 0.4, this.tz));
    this.invVp = M4.invert(this.vp);
    const s = 4 + Math.max(W, H * 0.75), sun = this.sun;
    this.lightVp = M4.mul(M4.ortho(-s, s, -s, s, 5, 85), M4.lookAt(this.tx + sun[0] * 40, sun[1] * 40, this.tz + sun[2] * 40, this.tx, 0, this.tz));
  }

  buildingModel(b) {
    let s = 1;
    const st = this.spawn[b.type];
    if (st !== undefined) {
      const t = (this.time - st) / 0.6;
      if (t < 1) { const c1 = 1.70158, c3 = c1 + 1, u = t - 1; s = 1 + c3 * u * u * u + c1 * u * u; }
    }
    const [cx, cz] = placedCenter(b);
    return M4.scale(M4.translate(M4.ident(), cx, 0, cz), Math.max(0.01, s));
  }
  crystalModel(c) {
    let y = 0.04 * Math.sin(this.time * 2 + c.id), s = 1;
    const p = this.pickedAt[c.id];
    if (p !== undefined) {
      const t = (this.time - p) / 0.7;
      if (t >= 1) return null;
      y += t * 1.4; s = 1 - t * t;
    } else if (this.collected.has(c.id)) return null;
    return M4.scale(M4.rotY(M4.translate(M4.ident(), c.x, y, c.z), this.time * 0.61 + c.id * 0.87), s);
  }

  drawCasters(p) {
    const I = M4.ident();
    p.mat('uModel', I); this.treesM.draw(); this.propsM.draw(); this.bridgeM.draw();
    for (const b of this.buildings) { p.mat('uModel', this.buildingModel(b)); this.buildingMesh(b.type, b.level).draw(); }
    for (const c of this.world.crystals) { const m = this.crystalModel(c); if (m) { p.mat('uModel', m); this.crystalM.draw(); } }
    const swing = Math.sin(this.walk) * 0.65 * this.walkAmount, bob = Math.abs(Math.sin(this.walk)) * 0.04 * this.walkAmount;
    const base = M4.rotY(M4.translate(M4.ident(), this.px, bob, this.pz), this.facing);
    p.mat('uModel', base); this.hero[0].draw();
    const limb = (mesh, py, a) => { p.mat('uModel', M4.translate(M4.rotX(M4.translate(base, 0, py, 0), a), 0, -py, 0)); mesh.draw(); };
    limb(this.hero[1], HIP_Y, swing); limb(this.hero[2], HIP_Y, -swing);
    limb(this.hero[3], SHOULDER_Y, -swing * 0.8); limb(this.hero[4], SHOULDER_Y, swing * 0.8);
  }

  shadowPass() {
    const gl = this.gl;
    gl.bindFramebuffer(gl.FRAMEBUFFER, this.shadowFbo);
    gl.viewport(0, 0, this.shadowSize, this.shadowSize);
    gl.clear(gl.DEPTH_BUFFER_BIT);
    gl.enable(gl.DEPTH_TEST); gl.disable(gl.BLEND);
    gl.enable(gl.POLYGON_OFFSET_FILL); gl.polygonOffset(2, 4);
    this.depth.use(); this.depth.mat('uLightVP', this.lightVp);
    this.drawCasters(this.depth);
    gl.disable(gl.POLYGON_OFFSET_FILL);
    gl.bindFramebuffer(gl.FRAMEBUFFER, null);
  }

  mainPass() {
    const gl = this.gl;
    if (this.maskDirty) {
      this.maskDirty = false;
      for (let k = 0; k < N * N; k++) this.maskBytes[k] = Math.round(Math.min(1, Math.max(0, this.mask[k])) * 255);
      gl.bindTexture(gl.TEXTURE_2D, this.maskTex);
      gl.pixelStorei(gl.UNPACK_ALIGNMENT, 1);
      gl.texImage2D(gl.TEXTURE_2D, 0, gl.R8, N, N, 0, gl.RED, gl.UNSIGNED_BYTE, this.maskBytes);
    }
    gl.viewport(0, 0, this.canvas.width, this.canvas.height);
    gl.clearColor(0.83, 0.86, 0.93, 1);
    gl.clear(gl.COLOR_BUFFER_BIT | gl.DEPTH_BUFFER_BIT);
    gl.enable(gl.DEPTH_TEST); gl.depthMask(true); gl.disable(gl.BLEND); gl.disable(gl.CULL_FACE);

    const p = this.world3d;
    p.use();
    p.mat('uVP', this.vp); p.mat('uLightVP', this.lightVp);
    p.v3('uSunDir', ...this.sun);
    gl.activeTexture(gl.TEXTURE1); gl.bindTexture(gl.TEXTURE_2D, this.shadowTex);
    p.i('uShadow', 1); p.f('uShadowOn', 1); p.f('uTexel', 1 / this.shadowSize);
    p.v4('uTint', 0, 0, 0, 0); p.f('uAlpha', 1); p.f('uTime', this.time);
    p.f('uGrid', 1); p.mat('uModel', M4.ident()); this.terrain.draw();
    p.f('uGrid', 0);
    this.drawCasters(p);

    const g = this.ghost;
    if (g) {
      const cx = g.i - HALF + 1, cz = g.j - HALF + 1, pulse = 0.5 + 0.5 * Math.sin(this.time * 5);
      if (g.valid) p.v4('uTint', 0.55, 1, 0.6, 0.22 + 0.1 * pulse); else p.v4('uTint', 1, 0.35, 0.3, 0.4);
      p.mat('uModel', M4.translate(M4.ident(), cx, 0.04 + 0.04 * pulse, cz));
      this.buildingMesh(g.type, 1).draw();
      gl.enable(gl.BLEND); gl.blendFunc(gl.SRC_ALPHA, gl.ONE_MINUS_SRC_ALPHA); gl.depthMask(false);
      p.f('uShadowOn', 0);
      if (g.valid) p.v4('uTint', 0.45, 1, 0.55, 1); else p.v4('uTint', 1, 0.3, 0.28, 1);
      p.f('uAlpha', 0.38 + 0.12 * pulse);
      p.mat('uModel', M4.translate(M4.ident(), cx, 0, cz)); this.footprintM.draw();
      p.f('uAlpha', 1); p.f('uShadowOn', 1); p.v4('uTint', 0, 0, 0, 0);
      gl.depthMask(true); gl.disable(gl.BLEND);
    }

    gl.enable(gl.BLEND); gl.blendFunc(gl.SRC_ALPHA, gl.ONE_MINUS_SRC_ALPHA); gl.depthMask(false);
    const c = this.clouds;
    c.use(); c.mat('uVP', this.vp);
    gl.activeTexture(gl.TEXTURE0); gl.bindTexture(gl.TEXTURE_2D, this.maskTex);
    c.i('uMask', 0); c.f('uTime', this.time); c.f('uHalf', HALF); c.f('uN', N);
    c.v3('uPreview', ...this.preview);
    [0.1, 0.8, 1.6, 2.5].forEach((h, k) => { c.f('uHeight', h); c.f('uLayer', k); this.cloudQuad.draw(); });
    gl.depthMask(true); gl.disable(gl.BLEND);
  }

  /** Card pictures: every building drawn alone on a transparent background. */
  thumbnails() {
    const gl = this.gl, w = 512, h = 400;
    const fbo = gl.createFramebuffer(), tex = gl.createTexture(), rb = gl.createRenderbuffer();
    gl.bindTexture(gl.TEXTURE_2D, tex);
    gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGBA, w, h, 0, gl.RGBA, gl.UNSIGNED_BYTE, null);
    gl.bindRenderbuffer(gl.RENDERBUFFER, rb);
    gl.renderbufferStorage(gl.RENDERBUFFER, gl.DEPTH_COMPONENT24, w, h);
    gl.bindFramebuffer(gl.FRAMEBUFFER, fbo);
    gl.framebufferTexture2D(gl.FRAMEBUFFER, gl.COLOR_ATTACHMENT0, gl.TEXTURE_2D, tex, 0);
    gl.framebufferRenderbuffer(gl.FRAMEBUFFER, gl.DEPTH_ATTACHMENT, gl.RENDERBUFFER, rb);
    gl.viewport(0, 0, w, h);
    const px = new Uint8Array(w * h * 4), out = {};
    const cnv = document.createElement('canvas'); cnv.width = w; cnv.height = h;
    const ctx = cnv.getContext('2d');
    const small = document.createElement('canvas'); small.width = w / 2; small.height = h / 2;
    const sctx = small.getContext('2d');
    const p = this.world3d;
    for (const type of Object.keys(TYPES)) {
      const tall = type === 'TOWER', ty = tall ? 1.0 : 0.5, half = tall ? 1.45 : 1.05;
      const vp = M4.mul(M4.ortho(-half * w / h, half * w / h, -half, half, 0.1, 30), M4.lookAt(3.72, ty + 3, 3.72, 0, ty, 0));
      gl.clearColor(0, 0, 0, 0); gl.clear(gl.COLOR_BUFFER_BIT | gl.DEPTH_BUFFER_BIT);
      gl.enable(gl.DEPTH_TEST); gl.disable(gl.BLEND);
      p.use(); p.mat('uVP', vp); p.mat('uLightVP', M4.ident()); p.v3('uSunDir', ...this.sun);
      gl.activeTexture(gl.TEXTURE1); gl.bindTexture(gl.TEXTURE_2D, this.shadowTex); p.i('uShadow', 1);
      p.f('uShadowOn', 0); p.v4('uTint', 0, 0, 0, 0); p.f('uAlpha', 1); p.f('uGrid', 0); p.f('uTime', 0);
      p.mat('uModel', M4.ident());
      this.buildingMesh(type, 1).draw();
      gl.readPixels(0, 0, w, h, gl.RGBA, gl.UNSIGNED_BYTE, px);
      const img = ctx.createImageData(w, h);
      for (let y = 0; y < h; y++) img.data.set(px.subarray((h - 1 - y) * w * 4, (h - y) * w * 4), y * w * 4);
      ctx.putImageData(img, 0, 0);
      sctx.clearRect(0, 0, w / 2, h / 2);
      sctx.drawImage(cnv, 0, 0, w / 2, h / 2);
      out[type] = small.toDataURL();
    }
    gl.bindFramebuffer(gl.FRAMEBUFFER, null);
    gl.deleteFramebuffer(fbo); gl.deleteTexture(tex); gl.deleteRenderbuffer(rb);
    return out;
  }
}
