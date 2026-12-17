'use strict';
// The island: N×N one-metre tiles centred on the origin, generated from a fixed seed.
// A port of game/.../world/WorldMap.kt.

class Noise {
  constructor(seed) { this.seed = seed | 0; }
  hash(x, y) {
    let h = (Math.imul(x, 374761393) + Math.imul(y, 668265263) + Math.imul(this.seed, 1442695041)) | 0;
    h = Math.imul(h ^ (h >>> 13), 1274126177);
    h = h ^ (h >>> 16);
    return (h & 0xFFFFFF) / 16777215;
  }
  value(x, y) {
    const xi = Math.floor(x), yi = Math.floor(y);
    const s = t => t * t * (3 - 2 * t);
    const tx = s(x - xi), ty = s(y - yi);
    const a = this.hash(xi, yi), b = this.hash(xi + 1, yi), c = this.hash(xi, yi + 1), d = this.hash(xi + 1, yi + 1);
    const ab = a + (b - a) * tx, cd = c + (d - c) * tx;
    return ab + (cd - ab) * ty;
  }
  fbm(x, y, oct = 4) {
    let sum = 0, amp = 0.5, f = 1, norm = 0;
    for (let i = 0; i < oct; i++) { sum += this.value(x * f, y * f) * amp; norm += amp; amp *= 0.5; f *= 2.03; }
    return sum / norm;
  }
  rand(i, j, salt = 0) { return this.hash(i * 31 + salt * 977, j * 17 - salt * 131); }
}

const smoothstep = (a, b, x) => { const t = Math.min(1, Math.max(0, (x - a) / (b - a))); return t * t * (3 - 2 * t); };

const G = { VOID: 0, GRASS: 1, WATER: 2, BRIDGE: 3 };
const N = 48, HALF = 24;
const tileOf = v => Math.floor(v + HALF);
const center = i => i - HALF + 0.5;

class WorldMap {
  constructor(seed = 7) {
    this.ground = new Uint8Array(N * N);
    this.blocked = new Uint8Array(N * N);
    this.trees = [];
    this.props = [];
    this.crystals = [];
    this.startDiscovered = new Float32Array(N * N);
    const noise = new Noise(seed);
    this.bridgeRow = tileOf(-3.5);

    for (let j = 0; j < N; j++) for (let i = 0; i < N; i++) {
      const x = center(i), z = center(j), d = Math.hypot(x, z), a = Math.atan2(z, x);
      if (d > this.islandRadius(a)) continue;
      const river = Math.abs(x - this.riverX(z)) < 1.15;
      this.ground[this.idx(i, j)] = river ? (j === this.bridgeRow ? G.BRIDGE : G.WATER) : G.GRASS;
      if (d < this.startRadius(a)) this.startDiscovered[this.idx(i, j)] = 1;
    }

    for (let j = 0; j < N; j++) for (let i = 0; i < N; i++) {
      if (this.ground[this.idx(i, j)] !== G.GRASS) continue;
      const x = center(i), z = center(j), d = Math.hypot(x, z), a = Math.atan2(z, x);
      const rim = this.islandRadius(a);
      const edge = smoothstep(rim - 11, rim - 2.5, d);
      const nw = -(x + z) / 34;
      const f = noise.fbm(x * 0.14 + 3.1, z * 0.14 - 1.7);
      const nearRiver = Math.abs(x - this.riverX(z)) < 2.2;
      const nearBridge = Math.abs(z + 3.5) < 1.6 && x > 4;
      const density = f * 0.95 + edge * 0.6 + nw * 0.28 - 0.46;
      const clearing = d < 7.6;
      const r = noise.rand(i, j);
      const forest = !clearing && !nearBridge && density > 0.22 && !(nearRiver && density < 0.42);
      const lone = !clearing && !nearBridge && !forest && d > 5.5 && r < 0.035;
      if (forest || lone) {
        this.blocked[this.idx(i, j)] = 1;
        const count = lone ? 1 : (noise.rand(i, j, 5) < 0.55 ? 2 : 1);
        for (let k = 0; k < count; k++) {
          const spread = count === 1 ? 0.45 : 0.8;
          this.trees.push({
            x: x + (noise.rand(i, j, 11 + k) - 0.5) * spread,
            z: z + (noise.rand(i, j, 23 + k) - 0.5) * spread,
            kind: noise.rand(i, j, 37 + k) < 0.68 ? 0 : 1,
            scale: 0.78 + noise.rand(i, j, 41 + k) * 0.45,
            shade: noise.rand(i, j, 53 + k),
            rot: noise.rand(i, j, 61 + k) * 6.28,
          });
        }
        continue;
      }
      if (d > 4.5 && r > 0.965) {
        this.blocked[this.idx(i, j)] = 1;
        this.props.push({ x, z, kind: 'rock', scale: 0.7 + noise.rand(i, j, 3) * 0.5, rot: noise.rand(i, j, 4) * 6.28, variant: 0 });
      } else if (d > 3.5 && r > 0.9) {
        this.props.push({
          x: x + (noise.rand(i, j, 6) - 0.5) * 0.5, z: z + (noise.rand(i, j, 7) - 0.5) * 0.5,
          kind: noise.rand(i, j, 8) < 0.55 ? 'bush' : 'flowers',
          scale: 0.8 + noise.rand(i, j, 9) * 0.4, rot: noise.rand(i, j, 10) * 6.28, variant: Math.floor(noise.rand(i, j, 12) * 3),
        });
      }
    }

    const wanted = [[0.35, 8.5, 2], [1.4, 15, 3], [2.6, 15.5, 3], [3.7, 16, 4], [4.8, 15, 3], [5.7, 14.5, 4]];
    wanted.forEach(([angle, radius, amount], id) => {
      const cx = Math.cos(angle) * radius, cz = Math.sin(angle) * radius;
      let best = null, bestD = 1e9;
      for (let j = 0; j < N; j++) for (let i = 0; i < N; i++) {
        if (this.ground[this.idx(i, j)] !== G.GRASS) continue;
        const dd = Math.hypot(center(i) - cx, center(j) - cz);
        if (dd < bestD) { bestD = dd; best = [i, j]; }
      }
      if (!best) return;
      const [bi, bj] = best;
      for (let j = bj - 1; j <= bj + 1; j++) for (let i = bi - 1; i <= bi + 1; i++) if (this.inside(i, j)) this.blocked[this.idx(i, j)] = 0;
      const near = o => Math.abs(o.x - center(bi)) < 1.6 && Math.abs(o.z - center(bj)) < 1.6;
      this.trees = this.trees.filter(t => !near(t));
      this.props = this.props.filter(p => !near(p));
      this.crystals.push({ id, i: bi, j: bj, amount, x: center(bi), z: center(bj) });
    });
  }

  idx(i, j) { return j * N + i; }
  inside(i, j) { return i >= 0 && i < N && j >= 0 && j < N; }
  groundAt(i, j) { return this.inside(i, j) ? this.ground[this.idx(i, j)] : G.VOID; }
  islandRadius(a) { return 19.2 + 1.6 * Math.sin(3 * a + 1) + 1.1 * Math.sin(5 * a + 2.3) + 0.7 * Math.sin(7 * a + 0.4); }
  riverX(z) { return 10.2 + 2.0 * Math.sin(z * 0.21 + 0.6) + 0.7 * Math.sin(z * 0.53); }
  startRadius(a) { return 11.5 + 1.0 * Math.sin(3 * a + 0.7) + 0.6 * Math.sin(5 * a); }
  walkable(i, j) {
    if (!this.inside(i, j)) return false;
    const g = this.ground[this.idx(i, j)];
    return (g === G.GRASS || g === G.BRIDGE) && !this.blocked[this.idx(i, j)];
  }
  buildable(i, j) {
    if (!this.inside(i, j)) return false;
    return this.ground[this.idx(i, j)] === G.GRASS && !this.blocked[this.idx(i, j)] && !this.crystals.some(c => c.i === i && c.j === j);
  }
}
