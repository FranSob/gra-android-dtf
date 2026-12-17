'use strict';
// The settlement's economy. A port of game/.../state/Buildings.kt and GameState.kt; saves to localStorage.

const Cat = { ALL: 'Wszystkie', RESOURCES: 'Surowce', SCIENCE: 'Nauka', DISCOVERY: 'Odkrywanie', HOME: 'Osada' };
const RES_LABEL = { points: 'punkty', wood: 'drewno', stone: 'kamień', crystal: 'kryształ' };
const C = (points, wood, stone, crystal) => ({ points, wood, stone, crystal });

const TYPES = {
  SAWMILL: { title: 'Tartak', cat: 'RESOURCES', costs: [C(6, 6, 3, 0), C(9, 10, 6, 0), C(13, 16, 10, 1)], menu: true, blurb: 'Ścina drewno z okolicznego lasu.' },
  QUARRY: { title: 'Kamieniołom', cat: 'RESOURCES', costs: [C(6, 8, 2, 0), C(9, 12, 5, 0), C(13, 18, 8, 1)], menu: true, blurb: 'Wydobywa kamień.' },
  TOWER: { title: 'Wieża', cat: 'DISCOVERY', costs: [C(8, 10, 8, 0), C(12, 14, 12, 1), C(16, 20, 16, 2)], menu: true, blurb: 'Rozwiewa chmury wokół siebie. Wyższa wieża widzi dalej.' },
  LIBRARY: { title: 'Biblioteka', cat: 'SCIENCE', costs: [C(10, 12, 10, 2), C(14, 16, 14, 3), C(18, 22, 18, 4)], menu: true, blurb: 'Uczeni zamieniają wiedzę w kryształy.' },
  WORKSHOP: { title: 'Warsztat', cat: 'SCIENCE', costs: [C(8, 10, 6, 1), C(12, 14, 10, 2), C(16, 20, 14, 3)], menu: true, blurb: 'Lepsze narzędzia: cała osada produkuje szybciej.' },
  HUT: { title: 'Chata', cat: 'HOME', costs: [C(4, 6, 2, 0), C(5, 8, 4, 0), C(8, 14, 8, 1)], menu: true, blurb: 'Dom mieszkańców. Szybciej odnawia punkty ruchu.' },
  TOWN_HALL: { title: 'Ratusz', cat: 'HOME', costs: [C(0, 0, 0, 0)], menu: false, blurb: 'Serce osady. Daje odrobinę drewna i kamienia.' },
};
const SIZE = 2;
const towerRadius = level => 9 + 3 * (level - 1);
const placedCenter = b => [b.i - HALF + SIZE / 2, b.j - HALF + SIZE / 2];
const covers = (b, i, j) => i >= b.i && i < b.i + SIZE && j >= b.j && j < b.j + SIZE;

class GameState {
  constructor(world) {
    this.world = world;
    if (!this.load()) this.newGame();
  }
  newGame() {
    this.points = 18; this.wood = 12; this.stone = 7; this.crystal = 3;
    this.pointProgress = 0.62;
    this.acc = { wood: 0, stone: 0, crystal: 0 };
    this.buildings = [{ type: 'TOWN_HALL', i: HALF - 3, j: HALF - 4, level: 1 }, { type: 'HUT', i: HALF + 2, j: HALF - 2, level: 1 }];
    this.collected = [];
    this.playerX = 0.5; this.playerZ = 1.5;
  }
  level(t) { const b = this.buildings.find(b => b.type === t); return b ? b.level : 0; }
  nextCost(t) { const l = this.level(t); return l < TYPES[t].costs.length ? TYPES[t].costs[l] : null; }
  missing(c) {
    const out = [];
    for (const r of ['points', 'wood', 'stone', 'crystal']) if (this[r] < c[r]) out.push([r, c[r] - this[r]]);
    return out;
  }
  canAfford(c) { return this.missing(c).length === 0; }
  pay(c) { this.points -= c.points; this.wood -= c.wood; this.stone -= c.stone; this.crystal -= c.crystal; }
  occupiedBy(i, j) { return this.buildings.find(b => covers(b, i, j)); }
  canPlace(t, i, j, mask) {
    for (let tj = j; tj < j + SIZE; tj++) for (let ti = i; ti < i + SIZE; ti++) {
      if (!this.world.buildable(ti, tj)) return false;
      if (mask[this.world.idx(ti, tj)] < 0.5) return false;
      if (this.occupiedBy(ti, tj)) return false;
    }
    const cx = i - HALF + 1, cz = j - HALF + 1;
    if (Math.abs(this.playerX - cx) < 1.3 && Math.abs(this.playerZ - cz) < 1.3) return false;
    return true;
  }
  build(t, i, j) {
    const c = this.nextCost(t);
    if (!c || this.level(t) !== 0 || !this.canAfford(c)) return false;
    this.pay(c); this.buildings.push({ type: t, i, j, level: 1 }); this.save(); return true;
  }
  upgrade(t) {
    const c = this.nextCost(t);
    const b = this.buildings.find(b => b.type === t);
    if (!c || !b || !this.canAfford(c)) return false;
    this.pay(c); b.level++; this.buildings = this.buildings.slice(); this.save(); return true;
  }
  collectCrystal(id) {
    if (this.collected.includes(id)) return 0;
    const s = this.world.crystals.find(c => c.id === id);
    if (!s) return 0;
    this.collected.push(id); this.crystal += s.amount; this.save(); return s.amount;
  }
  discoveredMask() {
    const m = Float32Array.from(this.world.startDiscovered);
    for (const b of this.buildings) if (b.type === 'TOWER') { const [x, z] = placedCenter(b); this.reveal(m, x, z, towerRadius(b.level)); }
    return m;
  }
  reveal(m, cx, cz, r) {
    for (let j = 0; j < N; j++) for (let i = 0; i < N; i++) {
      if (this.world.ground[this.world.idx(i, j)] === G.VOID) continue;
      if (Math.hypot(center(i) - cx, center(j) - cz) < r) m[this.world.idx(i, j)] = 1;
    }
  }
  get boost() { return 1 + 0.2 * this.level('WORKSHOP'); }
  get woodPerMinute() { return (0.6 + 2 * this.level('SAWMILL')) * this.boost; }
  get stonePerMinute() { return (0.4 + 1.5 * this.level('QUARRY')) * this.boost; }
  get crystalPerMinute() { return 0.4 * this.level('LIBRARY') * this.boost; }
  get pointsPerMinute() { return 1 + 0.35 * Math.max(0, this.level('HUT') - 1); }
  tick(seconds) {
    const m = seconds / 60;
    this.acc.wood += this.woodPerMinute * m;
    this.acc.stone += this.stonePerMinute * m;
    this.acc.crystal += this.crystalPerMinute * m;
    const pAcc = this.pointProgress + this.pointsPerMinute * m;
    const g = { points: Math.floor(pAcc) };
    this.pointProgress = pAcc - g.points;
    for (const r of ['wood', 'stone', 'crystal']) { g[r] = Math.floor(this.acc[r]); this.acc[r] -= g[r]; }
    for (const r of ['points', 'wood', 'stone', 'crystal']) this[r] += g[r];
    return g;
  }
  cheat() { this.points += 20; this.wood += 30; this.stone += 30; this.crystal += 10; this.save(); }
  reset() { this.newGame(); this.save(); }
  save() {
    const o = {
      v: 1, points: this.points, wood: this.wood, stone: this.stone, crystal: this.crystal, pp: this.pointProgress, acc: this.acc,
      px: this.playerX, pz: this.playerZ, t: Date.now(), b: this.buildings, c: this.collected,
    };
    try { localStorage.setItem('osada-save', JSON.stringify(o)); } catch (e) { /* private mode */ }
  }
  load() {
    try {
      const o = JSON.parse(localStorage.getItem('osada-save'));
      if (!o || o.v !== 1) return false;
      Object.assign(this, { points: o.points, wood: o.wood, stone: o.stone, crystal: o.crystal, pointProgress: o.pp, acc: o.acc, playerX: o.px, playerZ: o.pz });
      this.buildings = o.b.filter(b => TYPES[b.type]);
      this.collected = o.c;
      const away = (Date.now() - o.t) / 1000;
      if (away > 1) this.tick(Math.min(away, 8 * 3600));
      return true;
    } catch (e) { return false; }
  }
}
