'use strict';
// Island, nature, buildings and the player. Port of Models.kt.

const Pal = {
  GRASS: 0x74B347, GRASS_DARK: 0x5E9A3A, DIRT: 0x8A6440, DIRT_DARK: 0x6A4A2F, ROCK: 0x9AA0A8, WATER: 0x3F8FD8,
  PINE: 0x2C7A3C, PINE_DARK: 0x1F6332, LEAF: 0x47A040, TRUNK: 0x6B4A2E, CREAM: 0xF3ECDC, CREAM_SHADE: 0xE4D9C2,
  ROOF_BLUE: 0x6F70EC, ROOF_GOLD: 0xF2B33C, ROOF_RED: 0xD8493C, ROOF_BROWN: 0x9A5330, ROOF_GRAY: 0x7D838F,
  WOOD: 0xB9773F, WOOD_DARK: 0x8E5A2E, STONE_WALL: 0xA3A8B2, WINDOW: 0x3A4763, DOOR: 0x75512F, GEM: 0x55DDF2,
  LAVENDER: 0x8E8CF5, FOUNDATION: 0xB8B2A6,
};
const HIP_Y = 0.3, SHOULDER_Y = 0.56;

const Models = {
  terrain(w) {
    const b = new MeshBuilder(), noise = new Noise(99), wy = -0.17;
    for (let j = 0; j < N; j++) for (let i = 0; i < N; i++) {
      const g = w.ground[w.idx(i, j)];
      if (g === G.VOID) continue;
      const x0 = i - HALF, z0 = j - HALF, x1 = x0 + 1, z1 = z0 + 1;
      if (g === G.GRASS) {
        b.flat(x0, z0, x1, z1, 0, shade(Pal.GRASS, (noise.fbm(x0 * 0.18, z0 * 0.18) - 0.5) * 0.16));
      } else {
        b.flat(x0, z0, x1, z1, wy, Pal.WATER, MAT.WATER);
        const bank = (ni, nj, ax, az, bx, bz, out) => { if (w.groundAt(ni, nj) === G.GRASS) b.wall(ax, az, bx, bz, wy - 0.02, 0, Pal.DIRT, out); };
        bank(i - 1, j, x0, z0, x0, z1, [1, 0, 0]); bank(i + 1, j, x1, z0, x1, z1, [-1, 0, 0]);
        bank(i, j - 1, x0, z0, x1, z0, [0, 0, 1]); bank(i, j + 1, x0, z1, x1, z1, [0, 0, -1]);
      }
      const cliff = (ni, nj, ax, az, bx, bz, out) => {
        if (w.groundAt(ni, nj) !== G.VOID) return;
        const top = g === G.GRASS ? 0 : wy;
        b.wall(ax, az, bx, bz, top - 0.35, top, Pal.GRASS_DARK, out);
        b.wall(ax, az, bx, bz, -3.5, top - 0.35, Pal.DIRT_DARK, out);
      };
      cliff(i - 1, j, x0, z0, x0, z1, [-1, 0, 0]); cliff(i + 1, j, x1, z0, x1, z1, [1, 0, 0]);
      cliff(i, j - 1, x0, z0, x1, z0, [0, 0, -1]); cliff(i, j + 1, x0, z1, x1, z1, [0, 0, 1]);
    }
    return b;
  },

  bridge(w) {
    const b = new MeshBuilder();
    const tiles = [];
    for (let i = 0; i < N; i++) if (w.ground[w.idx(i, w.bridgeRow)] === G.BRIDGE) tiles.push(i);
    if (!tiles.length) return b;
    const x0 = tiles[0] - HALF - 0.35, x1 = tiles[tiles.length - 1] - HALF + 1.35;
    const z0 = w.bridgeRow - HALF + 0.12, z1 = z0 + 0.76;
    for (let x = x0, k = 0; x < x1; x += 0.22, k++) {
      const c = k % 2 === 0 ? Pal.WOOD : shade(Pal.WOOD, -0.08);
      b.box(x, 0, z0, Math.min(x + 0.2, x1), 0.07, z1, shade(c, -0.15), c);
    }
    for (const zz of [z0 + 0.02, z1 - 0.08]) {
      b.box(x0, 0.28, zz, x1, 0.34, zz + 0.06, Pal.WOOD_DARK, Pal.WOOD);
      for (let px = x0; px <= x1; px += 0.8) b.box(px, -0.2, zz, px + 0.07, 0.34, zz + 0.06, Pal.WOOD_DARK);
    }
    b.box(x0, -0.25, z0 + 0.1, x1, 0, z0 + 0.2, Pal.WOOD_DARK);
    b.box(x0, -0.25, z1 - 0.2, x1, 0, z1 - 0.1, Pal.WOOD_DARK);
    return b;
  },

  trees(w) {
    const b = new MeshBuilder();
    for (const t of w.trees) {
      b.push(); b.translate(t.x, 0, t.z); b.rotateY(t.rot); b.scale(t.scale);
      if (t.kind === 0) {
        const base = shade(t.shade > 0.5 ? Pal.PINE : Pal.PINE_DARK, (t.shade - 0.5) * 0.18);
        b.cylinder(0, 0, 0, 0.07, 0.35, 5, Pal.TRUNK);
        b.cone(0, 0.25, 0, 0.42, 0.75, 7, shade(base, -0.06), 0, shade(base, -0.3));
        b.cone(0, 0.65, 0, 0.34, 0.7, 7, base, 0.4, shade(base, -0.3));
        b.cone(0, 1.05, 0, 0.25, 0.75, 7, shade(base, 0.08), 0.8, shade(base, -0.3));
      } else {
        b.cylinder(0, 0, 0, 0.07, 0.45, 5, Pal.TRUNK);
        b.sphere(0, 1.0, 0, 0.36, 0.62, 0.36, 8, 6, shade(Pal.LEAF, (t.shade - 0.5) * 0.2));
      }
      b.pop();
    }
    return b;
  },

  props(w) {
    const b = new MeshBuilder();
    for (const p of w.props) {
      b.push(); b.translate(p.x, 0, p.z); b.rotateY(p.rot); b.scale(p.scale);
      if (p.kind === 'rock') {
        b.sphere(0, 0.1, 0, 0.32, 0.22, 0.26, 6, 4, Pal.ROCK);
        b.sphere(0.25, 0.05, 0.12, 0.16, 0.13, 0.15, 5, 3, shade(Pal.ROCK, 0.08));
      } else if (p.kind === 'bush') {
        const c = shade(Pal.LEAF, -0.08);
        b.sphere(0, 0.16, 0, 0.24, 0.2, 0.24, 7, 5, c);
        b.sphere(0.18, 0.12, 0.1, 0.16, 0.14, 0.16, 6, 4, shade(c, 0.07));
      } else {
        const c = [0xF5D547, 0xF4F1F7, 0xE9789B][p.variant % 3];
        for (let k = 0; k < 5; k++) {
          const a = k * 1.3, r = 0.12 + (k % 3) * 0.07, fx = Math.cos(a) * r, fz = Math.sin(a) * r;
          b.cylinder(fx, 0, fz, 0.012, 0.12, 3, Pal.GRASS_DARK);
          b.boxC(fx, 0.12, fz, 0.06, 0.04, 0.06, c, shade(c, 0.2));
        }
      }
      b.pop();
    }
    return b;
  },

  crystalCluster() {
    const b = new MeshBuilder();
    b.sphere(0, 0.02, 0, 0.3, 0.12, 0.26, 6, 4, Pal.ROCK);
    b.gem(0, 0.05, 0, 0.12, 0.55, Pal.GEM);
    b.push(); b.translate(0.14, 0.02, 0.06); b.rotateZ(-0.35); b.gem(0, 0, 0, 0.08, 0.36, shade(Pal.GEM, 0.1)); b.pop();
    b.push(); b.translate(-0.12, 0.02, -0.04); b.rotateX(0.3); b.rotateZ(0.4); b.gem(0, 0, 0, 0.07, 0.3, shade(Pal.GEM, -0.05)); b.pop();
    return b;
  },

  footprint() { const b = new MeshBuilder(); b.flat(-1, -1, 1, 1, 0.025, 0xFFFFFF); return b; },

  building(type, level) {
    const b = new MeshBuilder();
    b.push(); b.scale(1 + 0.08 * (level - 1));
    B[type](b, level);
    b.pop();
    if (level >= 2 && type !== 'TOWER') pennant(b, -0.78, 0.62, level >= 3 ? Pal.ROOF_GOLD : Pal.LAVENDER);
    return b;
  },

  character() {
    const skin = 0xF1C29A, hair = 0x5B3620, shirt = Pal.LAVENDER, pants = 0x2F3B5E, shoes = 0x2A2B33;
    const body = new MeshBuilder();
    body.box(-0.17, 0.27, -0.1, 0.17, 0.6, 0.1, shirt, shade(shirt, 0.08));
    body.box(-0.175, 0.27, -0.105, 0.175, 0.31, 0.105, pants);
    body.box(-0.13, 0.32, 0.1, -0.09, 0.6, 0.115, 0xE8E6F2);
    body.box(0.09, 0.32, 0.1, 0.13, 0.6, 0.115, 0xE8E6F2);
    body.box(-0.14, 0.34, -0.2, 0.14, 0.58, -0.1, 0x5E5CC9, 0x6F6DDB);
    body.cylinder(0, 0.58, 0, 0.06, 0.06, 6, skin);
    body.sphere(0, 0.81, 0, 0.215, 0.205, 0.2, 12, 8, skin);
    body.push(); body.translate(0, 0.83, -0.015); body.rotateX(-0.42);
    body.sphere(0, 0, 0, 0.232, 0.225, 0.225, 12, 8, hair, MAT.SOLID, 4);
    body.pop();
    body.box(-0.17, 0.9, 0.13, 0.17, 0.97, 0.19, hair);
    body.box(-0.1, 0.79, 0.185, -0.055, 0.85, 0.222, 0x2A2A33);
    body.box(0.055, 0.79, 0.185, 0.1, 0.85, 0.222, 0x2A2A33);
    body.box(-0.06, 0.72, 0.18, 0.06, 0.735, 0.212, 0xC98A6E);
    body.sphere(-0.215, 0.8, 0, 0.035, 0.05, 0.04, 5, 3, shade(skin, -0.05));
    body.sphere(0.215, 0.8, 0, 0.035, 0.05, 0.04, 5, 3, shade(skin, -0.05));
    const leg = x => { const m = new MeshBuilder(); m.box(x - 0.065, 0.06, -0.065, x + 0.065, HIP_Y, 0.065, pants); m.box(x - 0.07, 0, -0.07, x + 0.07, 0.07, 0.1, shoes); return m; };
    const arm = x => { const m = new MeshBuilder(); m.box(x - 0.05, 0.36, -0.055, x + 0.05, SHOULDER_Y + 0.03, 0.055, shirt); m.box(x - 0.045, 0.29, -0.045, x + 0.045, 0.36, 0.045, skin); return m; };
    return [body, leg(-0.085), leg(0.085), arm(-0.22), arm(0.22)];
  },
};

// ---- building helpers ----
function foundation(b, w, d) { b.boxC(0, 0, 0, w + 0.1, 0.07, d + 0.1, shade(Pal.FOUNDATION, -0.1), Pal.FOUNDATION); }
function frontWindows(b, z, y, xs, w = 0.15, h = 0.2) {
  for (const x of xs) {
    b.box(x - w / 2 - 0.025, y - 0.025, z - 0.005, x + w / 2 + 0.025, y + h + 0.025, z + 0.02, Pal.CREAM_SHADE);
    b.box(x - w / 2, y, z, x + w / 2, y + h, z + 0.035, Pal.WINDOW);
  }
}
function sideWindows(b, x, y, zs, w = 0.15, h = 0.2) {
  for (const z of zs) {
    b.box(x - 0.005, y - 0.025, z - w / 2 - 0.025, x + 0.02, y + h + 0.025, z + w / 2 + 0.025, Pal.CREAM_SHADE);
    b.box(x, y, z - w / 2, x + 0.035, y + h, z + w / 2, Pal.WINDOW);
  }
}
function door(b, z, x = 0, w = 0.22, h = 0.36, color = Pal.DOOR) {
  b.box(x - w / 2 - 0.03, 0.06, z - 0.005, x + w / 2 + 0.03, 0.06 + h + 0.03, z + 0.02, shade(color, -0.25));
  b.box(x - w / 2, 0.06, z, x + w / 2, 0.06 + h, z + 0.04, color);
  b.box(x - w / 2 - 0.05, 0, z, x + w / 2 + 0.05, 0.06, z + 0.12, Pal.FOUNDATION);
}
function gemSpire(b, x, y, z, s = 1) { b.cylinder(x, y, z, 0.022 * s, 0.16 * s, 4, 0xD9D3C4); b.gem(x, y + 0.12 * s, z, 0.07 * s, 0.26 * s, Pal.GEM); }
function pennantFlag(b, x, top, z, color) {
  const c = rgb(color), a = [x, top, z], bb = [x, top - 0.18, z], t = [x + 0.3, top - 0.09, z];
  b.tri(a, bb, t, c, [0, 0, 1]); b.tri(a, bb, t, c, [0, 0, -1]);
}
function pennant(b, x, z, color) { b.cylinder(x, 0, z, 0.02, 1.0, 4, 0xD9D3C4); pennantFlag(b, x, 1.0, z, color); }

const B = {
  TOWN_HALL(b) {
    const w = 1.6, d = 1.15, h = 0.78;
    foundation(b, w, d);
    b.box(-w / 2, 0.07, -d / 2, w / 2, h, d / 2, Pal.CREAM);
    b.box(-w / 2 - 0.01, h - 0.08, -d / 2 - 0.01, w / 2 + 0.01, h, d / 2 + 0.01, Pal.CREAM_SHADE);
    b.hipRoof(-w / 2, -d / 2, w / 2, d / 2, h, 0.58, 0.5, Pal.ROOF_BLUE, 0.12);
    gemSpire(b, 0, h + 0.55, 0);
    door(b, d / 2, 0, 0.24, 0.4);
    frontWindows(b, d / 2, 0.36, [-0.5, 0.5]);
    sideWindows(b, w / 2, 0.36, [-0.25, 0.25]);
    sideWindows(b, -w / 2 - 0.035, 0.36, [-0.25, 0.25]);
  },
  HUT(b, level) {
    const w = 0.92, d = 0.82, h = 0.56;
    foundation(b, w, d);
    b.box(-w / 2, 0.07, -d / 2, w / 2, h, d / 2, 0xEBD7AE);
    b.hipRoof(-w / 2, -d / 2, w / 2, d / 2, h, 0.48, 0, Pal.ROOF_GOLD, 0.1);
    door(b, d / 2, -0.12, 0.2, 0.32);
    frontWindows(b, d / 2, 0.3, [0.22], 0.13, 0.15);
    sideWindows(b, w / 2, 0.3, [0], 0.13, 0.15);
    if (level >= 2) {
      for (let k = 0; k <= 6; k++) b.boxC(-0.6 + k * 0.2, 0, d / 2 + 0.36, 0.04, 0.18, 0.04, Pal.WOOD);
      b.boxC(0, 0.11, d / 2 + 0.36, 1.24, 0.035, 0.025, Pal.WOOD);
    }
  },
  SAWMILL(b) {
    const w = 1.2, d = 0.9, h = 0.56;
    foundation(b, w, d);
    b.box(-w / 2, 0.07, -d / 2, w / 2, h, d / 2, Pal.WOOD);
    for (let k = 1; k <= 3; k++) b.box(-w / 2 - 0.006, 0.07 + k * 0.12, -d / 2 - 0.006, w / 2 + 0.006, 0.08 + k * 0.12, d / 2 + 0.006, Pal.WOOD_DARK);
    b.gableRoof(-w / 2, -d / 2, w / 2, d / 2, h, 0.42, Pal.ROOF_BROWN, Pal.WOOD);
    door(b, d / 2, -0.25, 0.26, 0.34, Pal.WOOD_DARK);
    frontWindows(b, d / 2, 0.3, [0.28], 0.15, 0.15);
    b.push(); b.translate(w / 2 + 0.22, 0, 0.15);
    [[-0.13, 0.075], [0, 0.075], [0.13, 0.075], [-0.065, 0.2], [0.065, 0.2], [0, 0.32]].forEach(([px, py], k) => {
      b.push(); b.translate(px, py, 0); b.rotateX(PI / 2);
      b.cylinder(0, -0.28, 0, 0.065, 0.56, 7, k % 2 === 0 ? 0xA8693A : 0x9A5E33, 0xE6BE85);
      b.pop();
    });
    b.pop();
  },
  QUARRY(b) {
    const w = 1.35, d = 0.85, h = 0.42;
    foundation(b, w, d);
    b.box(-w / 2, 0.07, -d / 2, w / 2, h, d / 2, Pal.STONE_WALL);
    b.box(-w / 2 - 0.006, 0.22, -d / 2 - 0.006, w / 2 + 0.006, 0.235, d / 2 + 0.006, shade(Pal.STONE_WALL, -0.15));
    b.gableRoof(-w / 2, -d / 2, w / 2, d / 2, h, 0.24, Pal.ROOF_GRAY, Pal.STONE_WALL);
    door(b, d / 2, 0.3, 0.3, 0.3, 0x5E636E);
    b.boxC(-0.85, 0, 0.35, 0.24, 0.18, 0.2, 0xC6CAD2, 0xD5D9E0);
    b.boxC(-0.85, 0.18, 0.33, 0.2, 0.15, 0.18, 0xB9BEC7, 0xCED2D9);
    b.boxC(-0.82, 0, 0, 0.2, 0.16, 0.22, 0xBEC2CA, 0xD1D5DC);
    b.sphere(-0.5, 0.06, 0.6, 0.14, 0.1, 0.12, 5, 3, Pal.ROCK);
  },
  TOWER(b, level) {
    const w = 0.58, h = 1.55 + 0.3 * (level - 1);
    foundation(b, w + 0.08, w + 0.08);
    b.box(-w / 2, 0.07, -w / 2, w / 2, h, w / 2, 0xF1EDE4);
    b.box(-w / 2 - 0.04, h - 0.1, -w / 2 - 0.04, w / 2 + 0.04, h, w / 2 + 0.04, Pal.CREAM_SHADE);
    b.hipRoof(-w / 2, -w / 2, w / 2, w / 2, h, 0.62, 0, Pal.ROOF_BLUE, 0.08);
    gemSpire(b, 0, h + 0.6, 0, 0.9);
    door(b, w / 2, 0, 0.18, 0.3);
    for (let y = 0.62; y < h - 0.3; y += 0.42) {
      frontWindows(b, w / 2, y, [0], 0.1, 0.15);
      sideWindows(b, w / 2, y + 0.1, [0], 0.1, 0.15);
    }
    if (level >= 2) {
      const y = h + 0.95, color = level >= 3 ? Pal.ROOF_GOLD : Pal.LAVENDER;
      b.cylinder(0, y - 0.3, 0, 0.015, 0.35, 4, 0xD9D3C4);
      pennantFlag(b, 0, y + 0.05, 0, color);
    }
  },
  LIBRARY(b) {
    const w = 1.45, d = 1.0, h = 0.68;
    foundation(b, w, d);
    b.box(-w / 2, 0.07, -d / 2, w / 2, h, d / 2, 0xE6E7EE);
    b.gableRoof(-w / 2, -d / 2, w / 2, d / 2, h, 0.44, Pal.ROOF_GRAY, 0xE6E7EE);
    for (const x of [-0.55, -0.3, 0.3, 0.55]) b.cylinder(x, 0.07, d / 2 + 0.08, 0.045, h - 0.07, 6, 0xF6F6FA);
    b.box(-0.68, h - 0.06, d / 2 - 0.02, 0.68, h, d / 2 + 0.16, 0xD5D6DE);
    door(b, d / 2, 0, 0.24, 0.38, 0x6A5FD8);
    sideWindows(b, w / 2, 0.34, [-0.22, 0.22], 0.13, 0.22);
    sideWindows(b, -w / 2 - 0.035, 0.34, [-0.22, 0.22], 0.13, 0.22);
    b.push(); b.translate(w / 2 - 0.02, h + 0.18, 0); b.rotateZ(-PI / 2);
    b.cylinder(0, 0, 0, 0.08, 0.03, 8, Pal.GEM, Pal.GEM, MAT.GLOW);
    b.pop();
  },
  WORKSHOP(b) {
    const w = 1.25, d = 0.9, h = 0.58;
    foundation(b, w, d);
    b.box(-w / 2, 0.07, -d / 2, w / 2, h, d / 2, 0xEFE2CA);
    b.gableRoof(-w / 2, -d / 2, w / 2, d / 2, h, 0.42, Pal.ROOF_RED, 0xEFE2CA);
    b.box(0.22, h + 0.05, -0.22, 0.38, h + 0.66, -0.06, 0xA6452F, 0x6E2D20);
    b.box(0.2, h + 0.62, -0.24, 0.4, h + 0.7, -0.04, 0x8E3B28);
    door(b, d / 2, -0.22, 0.3, 0.36);
    frontWindows(b, d / 2, 0.3, [0.3], 0.17, 0.17);
    sideWindows(b, w / 2, 0.3, [0], 0.15, 0.17);
    b.boxC(0.75, 0, 0.3, 0.12, 0.12, 0.12, 0x5A5F6A);
    b.boxC(0.75, 0.12, 0.3, 0.22, 0.07, 0.12, 0x6E7480);
  },
};
