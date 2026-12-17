'use strict';
// Flat-shaded low-poly geometry: position, normal, colour (alpha = material). Port of MeshBuilder.kt.

const MAT = { SOLID: 1, WATER: 0.5, GLOW: 0.2 };
const STRIDE = 10;
const PI = Math.PI, TAU = Math.PI * 2;

function rgb(c, mat = MAT.SOLID) { return [((c >> 16) & 255) / 255, ((c >> 8) & 255) / 255, (c & 255) / 255, mat]; }
function shade(c, f) {
  const ch = v => Math.max(0, Math.min(255, Math.round(f >= 0 ? v + (255 - v) * f : v * (1 + f))));
  return (ch((c >> 16) & 255) << 16) | (ch((c >> 8) & 255) << 8) | ch(c & 255);
}
const ident = () => { const m = new Float32Array(16); m[0] = m[5] = m[10] = m[15] = 1; return m; };
function mul(a, b) {
  const r = new Float32Array(16);
  for (let c = 0; c < 4; c++) for (let row = 0; row < 4; row++) {
    let s = 0;
    for (let k = 0; k < 4; k++) s += a[k * 4 + row] * b[c * 4 + k];
    r[c * 4 + row] = s;
  }
  return r;
}
const UPV = [0, 1, 0];

class MeshBuilder {
  constructor() { this.data = new Float32Array(8192); this.size = 0; this.m = ident(); this.stack = []; this.pivot = null; }
  push() { this.stack.push(this.m.slice()); }
  pop() { this.m = this.stack.pop(); }
  translate(x, y, z) { const t = ident(); t[12] = x; t[13] = y; t[14] = z; this.m = mul(this.m, t); }
  rotateY(r) { const c = Math.cos(r), s = Math.sin(r), t = ident(); t[0] = c; t[2] = -s; t[8] = s; t[10] = c; this.m = mul(this.m, t); }
  rotateX(r) { const c = Math.cos(r), s = Math.sin(r), t = ident(); t[5] = c; t[6] = s; t[9] = -s; t[10] = c; this.m = mul(this.m, t); }
  rotateZ(r) { const c = Math.cos(r), s = Math.sin(r), t = ident(); t[0] = c; t[1] = s; t[4] = -s; t[5] = c; this.m = mul(this.m, t); }
  scale(x, y = x, z = x) { const t = ident(); t[0] = x; t[5] = y; t[10] = z; this.m = mul(this.m, t); }
  tx(p) {
    const m = this.m, x = p[0], y = p[1], z = p[2];
    return [m[0] * x + m[4] * y + m[8] * z + m[12], m[1] * x + m[5] * y + m[9] * z + m[13], m[2] * x + m[6] * y + m[10] * z + m[14]];
  }
  withPivot(x, y, z, fn) { const old = this.pivot; this.pivot = this.tx([x, y, z]); fn(); this.pivot = old; }

  tri(a, b, c, col, up = null) {
    const pa = this.tx(a); let pb = this.tx(b), pc = this.tx(c);
    const ux = pb[0] - pa[0], uy = pb[1] - pa[1], uz = pb[2] - pa[2];
    const vx = pc[0] - pa[0], vy = pc[1] - pa[1], vz = pc[2] - pa[2];
    let nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx;
    const len = Math.hypot(nx, ny, nz);
    if (len < 1e-9) return;
    nx /= len; ny /= len; nz /= len;
    let flip;
    if (up) flip = nx * up[0] + ny * up[1] + nz * up[2] < 0;
    else if (this.pivot) {
      const p = this.pivot;
      flip = nx * ((pa[0] + pb[0] + pc[0]) / 3 - p[0]) + ny * ((pa[1] + pb[1] + pc[1]) / 3 - p[1]) + nz * ((pa[2] + pb[2] + pc[2]) / 3 - p[2]) < 0;
    } else flip = ny < 0;
    if (flip) { const t = pb; pb = pc; pc = t; nx = -nx; ny = -ny; nz = -nz; }
    if (this.size + 30 > this.data.length) { const d = new Float32Array(this.data.length * 2); d.set(this.data); this.data = d; }
    for (const v of [pa, pb, pc]) {
      this.data.set([v[0], v[1], v[2], nx, ny, nz, col[0], col[1], col[2], col[3]], this.size);
      this.size += STRIDE;
    }
  }
  quad(a, b, c, d, col, up = null) { this.tri(a, b, c, col, up); this.tri(a, c, d, col, up); }

  box(x0, y0, z0, x1, y1, z1, side, top = side, mat = MAT.SOLID) {
    const s = rgb(side, mat), t = rgb(top, mat);
    this.withPivot((x0 + x1) / 2, (y0 + y1) / 2, (z0 + z1) / 2, () => {
      this.quad([x0, y1, z0], [x1, y1, z0], [x1, y1, z1], [x0, y1, z1], t);
      this.quad([x0, y0, z1], [x1, y0, z1], [x1, y1, z1], [x0, y1, z1], s);
      this.quad([x0, y0, z0], [x1, y0, z0], [x1, y1, z0], [x0, y1, z0], s);
      this.quad([x1, y0, z0], [x1, y0, z1], [x1, y1, z1], [x1, y1, z0], s);
      this.quad([x0, y0, z0], [x0, y0, z1], [x0, y1, z1], [x0, y1, z0], s);
    });
  }
  boxC(cx, y0, cz, w, h, d, side, top = side, mat = MAT.SOLID) { this.box(cx - w / 2, y0, cz - d / 2, cx + w / 2, y0 + h, cz + d / 2, side, top, mat); }

  gableRoof(x0, z0, x1, z1, y, h, roof, gable, oh = 0.08) {
    const r = rgb(roof), rd = rgb(shade(roof, -0.12)), g = rgb(gable), rim = rgb(shade(roof, -0.3));
    const zc = (z0 + z1) / 2, ox0 = x0 - oh, ox1 = x1 + oh, oz0 = z0 - oh, oz1 = z1 + oh;
    const eave = y - h * oh / ((z1 - z0) / 2);
    this.withPivot((x0 + x1) / 2, y + h * 0.3, zc, () => {
      this.quad([ox0, eave, oz1], [ox1, eave, oz1], [ox1, y + h, zc], [ox0, y + h, zc], r);
      this.quad([ox0, eave, oz0], [ox1, eave, oz0], [ox1, y + h, zc], [ox0, y + h, zc], rd);
      this.tri([x0, y, z0], [x0, y, z1], [x0, y + h, zc], g);
      this.tri([x1, y, z0], [x1, y, z1], [x1, y + h, zc], g);
      const th = 0.05;
      this.quad([ox0, eave, oz1], [ox1, eave, oz1], [ox1, eave - th, oz1], [ox0, eave - th, oz1], rim);
      this.quad([ox0, eave, oz0], [ox1, eave, oz0], [ox1, eave - th, oz0], [ox0, eave - th, oz0], rim);
    });
  }
  hipRoof(x0, z0, x1, z1, y, h, ridge, roof, oh = 0.08) {
    const cx = (x0 + x1) / 2, cz = (z0 + z1) / 2;
    const a = [x0 - oh, y, z0 - oh], b = [x1 + oh, y, z0 - oh], c = [x1 + oh, y, z1 + oh], d = [x0 - oh, y, z1 + oh];
    const r0 = [cx - ridge / 2, y + h, cz], r1 = [cx + ridge / 2, y + h, cz];
    const col = rgb(roof), dark = rgb(shade(roof, -0.14)), under = rgb(shade(roof, -0.35));
    this.withPivot(cx, y + h * 0.3, cz, () => {
      this.quad(d, c, r1, r0, col); this.quad(a, b, r1, r0, dark);
      this.tri(b, c, r1, col); this.tri(a, d, r0, dark);
    });
    const th = 0.05, lo = p => [p[0], y - th, p[2]];
    this.withPivot(cx, y + 0.5, cz, () => {
      this.quad(a, b, lo(b), lo(a), under); this.quad(b, c, lo(c), lo(b), under);
      this.quad(c, d, lo(d), lo(c), under); this.quad(d, a, lo(a), lo(d), under);
    });
  }
  cylinder(cx, y0, cz, r, h, segs, side, top = side, mat = MAT.SOLID) {
    const s = rgb(side, mat), t = rgb(top, mat);
    this.withPivot(cx, y0 + h / 2, cz, () => {
      for (let k = 0; k < segs; k++) {
        const a0 = k * TAU / segs, a1 = (k + 1) * TAU / segs;
        const p0 = [cx + Math.cos(a0) * r, y0, cz + Math.sin(a0) * r], p1 = [cx + Math.cos(a1) * r, y0, cz + Math.sin(a1) * r];
        this.quad(p0, p1, [p1[0], y0 + h, p1[2]], [p0[0], y0 + h, p0[2]], s);
        this.tri([cx, y0 + h, cz], [p0[0], y0 + h, p0[2]], [p1[0], y0 + h, p1[2]], t);
      }
    });
  }
  cone(cx, y0, cz, r, h, segs, color, rot = 0, under = null) {
    this.withPivot(cx, y0 + h / 3, cz, () => {
      for (let k = 0; k < segs; k++) {
        const a0 = rot + k * TAU / segs, a1 = rot + (k + 1) * TAU / segs;
        const col = rgb(k % 2 === 0 ? color : shade(color, -0.05));
        const p0 = [cx + Math.cos(a0) * r, y0, cz + Math.sin(a0) * r], p1 = [cx + Math.cos(a1) * r, y0, cz + Math.sin(a1) * r];
        this.tri(p0, p1, [cx, y0 + h, cz], col);
        if (under !== null) this.tri(p0, p1, [cx, y0, cz], rgb(under));
      }
    });
  }
  sphere(cx, cy, cz, rx, ry, rz, segs, rings, color, mat = MAT.SOLID, maxRing = rings) {
    const col = rgb(color, mat), alt = rgb(shade(color, -0.04), mat);
    this.withPivot(cx, cy, cz, () => {
      const p = (t, a) => [cx + Math.sin(t) * Math.cos(a) * rx, cy + Math.cos(t) * ry, cz + Math.sin(t) * Math.sin(a) * rz];
      for (let ri = 0; ri < maxRing; ri++) {
        const t0 = ri * PI / rings, t1 = (ri + 1) * PI / rings;
        for (let k = 0; k < segs; k++) {
          const a0 = k * TAU / segs, a1 = (k + 1) * TAU / segs;
          this.quad(p(t0, a0), p(t0, a1), p(t1, a1), p(t1, a0), (ri + k) % 2 === 0 ? col : alt);
        }
      }
    });
  }
  gem(cx, y0, cz, r, h, color, mat = MAT.GLOW, segs = 6) {
    const mid = y0 + h * 0.3;
    this.withPivot(cx, mid, cz, () => {
      for (let k = 0; k < segs; k++) {
        const a0 = k * TAU / segs, a1 = (k + 1) * TAU / segs;
        const p0 = [cx + Math.cos(a0) * r, mid, cz + Math.sin(a0) * r], p1 = [cx + Math.cos(a1) * r, mid, cz + Math.sin(a1) * r];
        this.tri(p0, p1, [cx, y0 + h, cz], rgb(shade(color, k % 2 === 0 ? 0.25 : 0), mat));
        this.tri(p0, p1, [cx, y0, cz], rgb(shade(color, k % 2 === 0 ? -0.1 : -0.22), mat));
      }
    });
  }
  flat(x0, z0, x1, z1, y, color, mat = MAT.SOLID) { this.quad([x0, y, z0], [x1, y, z0], [x1, y, z1], [x0, y, z1], rgb(color, mat), UPV); }
  wall(x0, z0, x1, z1, yb, yt, color, out) { this.quad([x0, yb, z0], [x1, yb, z1], [x1, yt, z1], [x0, yt, z0], rgb(color), out); }
}
