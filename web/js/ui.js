'use strict';
// The HUD and the glue between economy and renderer. Port of GameScreen.kt and GameController.kt.

const ICON = {
  points: (s = 20) => `<svg width="${s}" height="${s}" viewBox="0 0 20 20"><g fill="#b5b3ff"><ellipse cx="6.4" cy="9.6" rx="2.4" ry="3.4" transform="rotate(-12 6.4 9.6)"/><ellipse cx="5.8" cy="15.2" rx="2" ry="1.3"/><ellipse cx="14" cy="6" rx="2.4" ry="3.4" transform="rotate(12 14 6)"/><ellipse cx="14.6" cy="11.6" rx="2" ry="1.3"/></g></svg>`,
  wood: (s = 20) => `<svg width="${s}" height="${s}" viewBox="0 0 20 20"><rect x="1.2" y="6" width="14.4" height="8.4" rx="4" fill="#b4703a"/><path d="M3.6 9h8.4M5.6 12h5.4" stroke="#8c5226" stroke-width="1" stroke-linecap="round"/><ellipse cx="15.6" cy="10.2" rx="3" ry="4.2" fill="#e9be82" stroke="#b4703a" stroke-width="1.2"/><ellipse cx="15.6" cy="10.2" rx="1.1" ry="1.5" fill="#c88e55"/></svg>`,
  stone: (s = 20) => `<svg width="${s}" height="${s}" viewBox="0 0 20 20"><path d="M2.4 13.6 4.4 7.2 10 4.4 16 6.8 18.4 13.2 14.4 16H6z" fill="#9aa1ad"/><path d="M4.4 7.2 10 4.4 16 6.8 12.4 10H6.8z" fill="#cdd2da"/></svg>`,
  crystal: (s = 20) => `<svg width="${s}" height="${s}" viewBox="0 0 20 20"><path d="M6 2.8h8l4 4.8-8 10.4-8-10.4z" fill="#3cc4e6"/><path d="M6 2.8 10 7.6V18L2 7.6z" fill="#7fe3f7"/><path d="M6 2.8h8l4 4.8H2z" fill="#b8f2fc"/></svg>`,
  hammer: (s, c) => `<svg width="${s}" height="${s}" viewBox="0 0 20 20"><g transform="rotate(-40 10 10)" fill="${c}"><rect x="8.8" y="6" width="2.6" height="13.2" rx="1"/><rect x="4" y="1.6" width="12" height="5.2" rx="1.2"/></g></svg>`,
  chevron: (s, c, up) => `<svg width="${s}" height="${s}" viewBox="0 0 20 20"><path d="${up ? 'M4.4 12.4 10 7.2l5.6 5.2' : 'M4.4 8 10 13.2 15.6 8'}" fill="none" stroke="${c}" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round"/></svg>`,
  avatar: `<svg class="avatar" viewBox="0 0 40 40"><defs><linearGradient id="ag" x2="0" y2="1"><stop offset="0" stop-color="#6cc35a"/><stop offset="1" stop-color="#4e9f45"/></linearGradient><clipPath id="ac"><rect width="40" height="40" rx="9.6"/></clipPath></defs><g clip-path="url(#ac)"><rect width="40" height="40" fill="url(#ag)"/><rect x="8" y="31.2" width="24" height="16" rx="7" fill="#8e8cf5"/><ellipse cx="20" cy="19.4" rx="9.6" ry="10" fill="#f1c29a"/><path d="M9.6 19.2C8 5.6 32 4 30.8 19.2 28 13.6 18 14.4 15.2 12 13.6 15.2 12 16.8 9.6 19.2z" fill="#5b3620"/><circle cx="16.4" cy="20" r="1.4" fill="#2a2a33"/><circle cx="23.6" cy="20" r="1.4" fill="#2a2a33"/><path d="M17.2 24q2.8 2.4 5.6 0" fill="none" stroke="#b0705a" stroke-width="1.2" stroke-linecap="round"/></g></svg>`,
};

const $ = (html) => { const t = document.createElement('template'); t.innerHTML = html.trim(); return t.content.firstElementChild; };
const fmt = v => v.toFixed(1).replace('.', ',');

// ------------------------------------------------------------------ game objects

const world = new WorldMap();
const state = new GameState(world);
const canvas = document.getElementById('gl');
const ui = { expanded: false, category: 'ALL', menu: false, confirmReset: false, placing: null, placeI: 0, placeJ: 0, placeValid: false, selected: null, toast: null, thumbs: {} };
let mask = state.discoveredMask();
let renderer;

try {
  renderer = new Renderer(canvas, world, state.playerX, state.playerZ, {
    onCrystal(id) {
      const got = state.collectCrystal(id);
      renderer.setCollected(state.collected);
      if (got > 0) toast(`Znalazłeś kryształy! +${got}`, 'good');
      refresh();
    },
    onPlayerMoved(x, z) {
      state.playerX = x; state.playerZ = z;
      if (ui.placing) revalidate();
    },
  });
} catch (e) {
  const err = document.getElementById('err');
  err.style.display = 'grid';
  err.textContent = 'Ta przeglądarka nie uruchomiła WebGL2: ' + e.message;
  throw e;
}

function resize() {
  const r = canvas.getBoundingClientRect(), dpr = Math.min(2, window.devicePixelRatio || 1);
  canvas.width = Math.round(r.width * dpr); canvas.height = Math.round(r.height * dpr);
}
resize();
window.addEventListener('resize', resize);
renderer.setBuildings(state.buildings, false);
renderer.setMask(mask, null);
renderer.setCollected(state.collected);
ui.thumbs = renderer.thumbnails();

// ------------------------------------------------------------------ actions

let toastTimer = 0;
function toast(text, kind = 'info') {
  ui.toast = { text, kind };
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => { ui.toast = null; refresh(); }, 2300);
  refresh();
}

function missingText(type) {
  const c = state.nextCost(type);
  if (!c) return null;
  const m = state.missing(c);
  return m.length ? 'Brakuje: ' + m.map(([r, n]) => `${RES_LABEL[r]} ${n}`).join(', ') : null;
}

function revalidate() {
  const was = ui.placeValid;
  ui.placeValid = state.canPlace(ui.placing, ui.placeI, ui.placeJ, mask);
  renderer.setGhost(ui.placing, ui.placeI, ui.placeJ, ui.placeValid, ui.placing === 'TOWER' ? towerRadius(1) : 0);
  if (was !== ui.placeValid) refresh();
}

function startPlacing(type) {
  ui.selected = null; ui.expanded = false; ui.placing = type;
  const pi = tileOf(state.playerX), pj = tileOf(state.playerZ);
  let best = null, bestS = 1e9;
  for (let j = pj - 9; j <= pj + 9; j++) for (let i = pi - 9; i <= pi + 9; i++) {
    if (!state.canPlace(type, i, j, mask)) continue;
    const s = Math.abs(Math.hypot(i - HALF + 1 - state.playerX, j - HALF + 1 - state.playerZ) - 2.6);
    if (s < bestS) { bestS = s; best = [i, j]; }
  }
  [ui.placeI, ui.placeJ] = best || [pi, pj];
  revalidate();
  refresh();
}

function cancelPlacing() { ui.placing = null; renderer.setGhost(null); refresh(); }

function revealFromTower() {
  const t = state.buildings.find(b => b.type === 'TOWER');
  if (!t) return;
  mask = state.discoveredMask();
  renderer.setMask(mask, [...placedCenter(t), towerRadius(t.level)]);
}

function confirmPlacing() {
  const t = ui.placing;
  if (!t) return;
  if (!state.canPlace(t, ui.placeI, ui.placeJ, mask)) return toast('Tu nie da się postawić', 'warn');
  if (!state.build(t, ui.placeI, ui.placeJ)) return toast(missingText(t) || 'Nie stać cię na to', 'warn');
  ui.placing = null; renderer.setGhost(null);
  renderer.setBuildings(state.buildings, true);
  if (t === 'TOWER') revealFromTower();
  toast(`Postawiono: ${TYPES[t].title}`, 'good');
}

function upgrade(t) {
  if (!state.upgrade(t)) return toast(missingText(t) || 'Nie da się ulepszyć', 'warn');
  renderer.setBuildings(state.buildings, true);
  if (t === 'TOWER') revealFromTower();
  if (ui.selected) ui.selected = state.buildings.find(b => b.type === t);
  toast(`${TYPES[t].title}: poziom ${state.level(t)}`, 'good');
}

function groundTap(fx, fy) {
  const hit = renderer.pick(fx, fy);
  if (!hit) return;
  const [x, z] = hit;
  if (ui.placing) {
    ui.placeI = Math.floor(x + HALF - SIZE / 2 + 0.5);
    ui.placeJ = Math.floor(z + HALF - SIZE / 2 + 0.5);
    revalidate();
    return;
  }
  const b = state.occupiedBy(tileOf(x), tileOf(z));
  ui.selected = b && b !== ui.selected ? b : null;
  refresh();
}

// ------------------------------------------------------------------ HUD

const topEl = document.getElementById('top');
const bottom = document.getElementById('bottom');

const topbar = $(`<div class="topbar">
  ${ICON.avatar}
  <div class="pts"><div class="row">${ICON.points(20)}<b id="v-points"></b><small>pkt</small></div><div class="bar"><i id="v-bar"></i></div></div>
  <div class="spacer"></div>
  <div class="pill" id="p-wood">${ICON.wood()}<span id="v-wood"></span></div>
  <div class="pill" id="p-stone">${ICON.stone()}<span id="v-stone"></span></div>
  <div class="pill" id="p-crystal">${ICON.crystal()}<span id="v-crystal"></span></div>
</div>`);
topEl.appendChild(topbar);
topbar.querySelector('.avatar').onclick = () => { ui.menu = !ui.menu; ui.confirmReset = false; refresh(); };
const topSlot = $('<div style="width:100%;display:flex;flex-direction:column;align-items:center;gap:8px;pointer-events:none"></div>');
topEl.appendChild(topSlot);

function bump(id) {
  const el = document.getElementById(id);
  el.classList.remove('bump'); void el.offsetWidth; el.classList.add('bump');
}

function updateCounters() {
  document.getElementById('v-points').textContent = state.points;
  document.getElementById('v-bar').style.width = Math.max(2, state.pointProgress * 100) + '%';
  for (const r of ['wood', 'stone', 'crystal']) document.getElementById('v-' + r).textContent = state[r];
}

function costRow(c) {
  const short = new Set(state.missing(c).map(m => m[0]));
  return '<div class="costs">' + ['points', 'wood', 'stone', 'crystal'].filter(r => c[r] > 0)
    .map(r => `<span class="cost ${short.has(r) ? 'short' : ''}">${ICON[r](13)}${c[r]}</span>`).join('') + '</div>';
}

function card(type) {
  const T = TYPES[type], level = state.level(type), c = state.nextCost(type), ok = c && state.canAfford(c);
  let status, color;
  if (!c) { status = 'Najwyższy poziom'; color = 'var(--dim)'; }
  else if (!ok) { status = missingText(type); color = 'var(--warn)'; }
  else if (level === 0) { status = 'Dotknij, żeby postawić'; color = 'var(--good)'; }
  else { status = `Ulepsz do poz. ${level + 1}`; color = 'var(--warn)'; }
  const el = $(`<div class="card ${ok ? 'ok' : c ? 'no' : ''}">
    <div class="pic">${ui.thumbs[type] ? `<img src="${ui.thumbs[type]}" alt="">` : ''}${level ? `<span class="lvl">poz. ${level}</span>` : ''}</div>
    <div class="name">${T.title}</div>${c ? costRow(c) : ''}<div class="status" style="color:${color}">${status}</div></div>`);
  el.onclick = () => {
    if (!c) return toast(`${T.title} ma już najwyższy poziom`);
    if (!ok) { el.classList.remove('shake'); void el.offsetWidth; el.classList.add('shake'); return toast(missingText(type), 'warn'); }
    if (level === 0) startPlacing(type); else upgrade(type);
  };
  return el;
}

function refresh() {
  updateCounters();
  topSlot.innerHTML = '';
  if (ui.placing) {
    topSlot.appendChild($(`<div class="hint" style="pointer-events:auto">${ICON.hammer(16, '#b5b3ff')}Stawiasz: ${TYPES[ui.placing].title}<span>dotknij mapy, żeby przesunąć</span></div>`));
  } else if (!ui.expanded) {
    const t = $(`<div class="toggle" style="pointer-events:auto">${ICON.hammer(18, '#181b29')}Buduj${ICON.chevron(16, '#181b29', false)}</div>`);
    t.onclick = () => { ui.expanded = true; ui.menu = false; ui.selected = null; refresh(); };
    topSlot.appendChild(t);
  } else {
    const p = $(`<div class="panel" style="pointer-events:auto">
      <div class="head"><h2>${ICON.hammer(20, '#b5b3ff')}Buduj</h2><div class="spacer"></div><div class="collapse">Zwiń${ICON.chevron(14, '#f4f5fa', true)}</div></div>
      <div class="sub">Wydaj punkty ruchu i surowce na budynki osady.</div><div class="chips"></div><div class="grid"></div></div>`);
    p.querySelector('.collapse').onclick = () => { ui.expanded = false; refresh(); };
    for (const k of ['ALL', 'RESOURCES', 'SCIENCE', 'DISCOVERY']) {
      const ch = $(`<div class="chip ${k === ui.category ? 'on' : ''}">${Cat[k]}</div>`);
      ch.onclick = () => { ui.category = k; refresh(); };
      p.querySelector('.chips').appendChild(ch);
    }
    const grid = p.querySelector('.grid');
    for (const t of Object.keys(TYPES)) if (TYPES[t].menu && (ui.category === 'ALL' || TYPES[t].cat === ui.category)) grid.appendChild(card(t));
    topSlot.appendChild(p);
  }
  if (ui.menu) {
    const m = $(`<div class="menu" style="pointer-events:auto"><h3>Osada</h3><div class="sub" style="margin:0">Wersja testowa. Postęp zapisuje się w tej przeglądarce.</div>
      <button class="btn lav" data-a="cheat">Dodaj surowce do testów</button>
      <button class="btn ${ui.confirmReset ? 'red' : ''}" data-a="reset">${ui.confirmReset ? 'Na pewno? Kliknij, żeby skasować osadę' : 'Zacznij od nowa'}</button>
      <button class="btn" data-a="close">Zamknij</button></div>`);
    m.onclick = e => {
      const a = e.target.dataset.a;
      if (a === 'cheat') { state.cheat(); ui.menu = false; toast('Tryb testowy: +20 pkt, +30 drewna, +30 kamienia, +10 kryształów'); }
      else if (a === 'reset') {
        if (!ui.confirmReset) { ui.confirmReset = true; refresh(); return; }
        state.reset(); ui.menu = false; ui.placing = null; ui.selected = null; mask = state.discoveredMask();
        renderer.setGhost(null); renderer.setBuildings(state.buildings, false); renderer.setMask(mask, null);
        renderer.setCollected([]); renderer.resetPlayer(state.playerX, state.playerZ);
        toast('Nowa gra');
      } else if (a === 'close') { ui.menu = false; refresh(); }
    };
    topSlot.appendChild(m);
  }
  if (ui.toast) {
    const col = { good: 'var(--good)', warn: 'var(--warn)', info: 'var(--lav-light)' }[ui.toast.kind];
    topSlot.appendChild($(`<div class="toast" style="border-color:${col}80"><i style="background:${col}"></i>${ui.toast.text}</div>`));
  }

  bottomSlot.innerHTML = '';
  if (ui.placing) {
    const box = $(`<div style="display:flex;flex-direction:column;align-items:center;gap:8px">
      ${ui.placing === 'TOWER' ? '<div class="note">Zielone chmury rozwieją się po zbudowaniu wieży</div>' : ''}
      <div class="actions"><div class="act cancel">Anuluj</div><div class="act go ${ui.placeValid ? '' : 'off'}">${ui.placeValid ? 'Postaw tutaj' : 'Zajęte miejsce'}</div></div></div>`);
    box.querySelector('.cancel').onclick = cancelPlacing;
    box.querySelector('.go').onclick = confirmPlacing;
    bottomSlot.appendChild(box);
  } else if (ui.selected) {
    const b = ui.selected, T = TYPES[b.type], c = state.nextCost(b.type);
    const what = {
      SAWMILL: `Drewno: +${fmt(state.woodPerMinute)} na minutę`, QUARRY: `Kamień: +${fmt(state.stonePerMinute)} na minutę`,
      LIBRARY: `Kryształy: +${fmt(state.crystalPerMinute)} na minutę`, WORKSHOP: `Cała produkcja +${20 * b.level}%`,
      HUT: `Punkty ruchu: +${fmt(state.pointsPerMinute)} na minutę`, TOWER: `Widzi na ${Math.floor(towerRadius(b.level))} pól wokół`,
      TOWN_HALL: `Drewno +${fmt(state.woodPerMinute)}, kamień +${fmt(state.stonePerMinute)} na minutę (razem)`,
    }[b.type];
    const box = $(`<div class="info"><div class="row"><div class="thumb">${ui.thumbs[b.type] ? `<img src="${ui.thumbs[b.type]}">` : ''}</div>
      <div><b>${T.title} · poz. ${b.level}</b><p>${T.blurb}</p></div><div class="x">✕</div></div>
      <div class="what">${what}</div>
      ${c && T.menu ? `<div class="up ${state.canAfford(c) ? 'ok' : ''}">Ulepsz do poz. ${b.level + 1}${costRow(c)}</div>` : ''}</div>`);
    box.querySelector('.x').onclick = () => { ui.selected = null; refresh(); };
    const up = box.querySelector('.up');
    if (up) up.onclick = () => upgrade(b.type);
    bottomSlot.appendChild(box);
  }
}

// ------------------------------------------------------------------ joysticks and input

const bottomSlot = $('<div style="width:100%;display:flex;justify-content:center"></div>');
bottom.appendChild(bottomSlot);
const sticks = $('<div class="sticks"></div>');
bottom.appendChild(sticks);

const camRing = `<svg style="position:absolute;inset:0" viewBox="0 0 128 128"><g fill="none" stroke="rgba(255,255,255,.55)" stroke-width="3.2" stroke-linecap="round">
  <path d="M27.6 92.6A50 50 0 0 1 22 49"/><path d="M100.4 35.4A50 50 0 0 1 106 79"/></g>
  <g fill="rgba(255,255,255,.55)"><path d="M17 51l6-9 4 10z"/><path d="M111 77l-6 9-4-10z"/></g>
  <g fill="rgba(255,255,255,.35)"><path d="M121 64l-8-5v10z"/><path d="M7 64l8-5v10z"/></g></svg>`;

function stick(label, grad, ring, onMove) {
  const el = $(`<div class="stick"><div class="base">${ring ? camRing : ''}<div class="ring"></div><div class="knob" style="background:${grad}"></div></div><div class="label">${label}</div></div>`);
  const base = el.querySelector('.base'), knob = el.querySelector('.knob');
  let id = null;
  const move = e => {
    const r = base.getBoundingClientRect(), rad = r.width * 0.3;
    let dx = e.clientX - (r.left + r.width / 2), dy = e.clientY - (r.top + r.height / 2);
    const l = Math.hypot(dx, dy);
    if (l > rad) { dx *= rad / l; dy *= rad / l; }
    knob.style.transform = `translate(${dx}px,${dy}px)`;
    onMove(dx / rad, -dy / rad);
  };
  base.addEventListener('pointerdown', e => { id = e.pointerId; base.setPointerCapture(id); move(e); e.preventDefault(); });
  base.addEventListener('pointermove', e => { if (e.pointerId === id) move(e); });
  const end = e => { if (e.pointerId !== id) return; id = null; knob.style.transform = ''; onMove(0, 0); };
  base.addEventListener('pointerup', end); base.addEventListener('pointercancel', end);
  sticks.appendChild(el);
}
stick('Ruch', 'radial-gradient(circle at 32% 28%, #b5b3ff, #8e8cf5 45%, #6e6be6)', false, (x, y) => { stickMove = [x, y]; });
stick('Kamera', 'radial-gradient(circle at 32% 28%, #8ff5e3, #3ed6bc 45%, #1fa894)', true, (x, y) => { stickCam = [x, y]; });
let stickMove = [0, 0], stickCam = [0, 0];

// Keyboard on the computer.
const keys = new Set();
addEventListener('keydown', e => { keys.add(e.code); if (e.code.startsWith('Arrow') || e.code === 'Space') e.preventDefault(); });
addEventListener('keyup', e => keys.delete(e.code));
addEventListener('blur', () => keys.clear());
function applyInput() {
  const k = c => (keys.has(c) ? 1 : 0);
  const kx = k('KeyD') + k('ArrowRight') - k('KeyA') - k('ArrowLeft');
  const ky = k('KeyW') + k('ArrowUp') - k('KeyS') - k('ArrowDown');
  const kc = k('KeyE') - k('KeyQ');
  const kz = k('KeyR') - k('KeyF');
  renderer.input.moveX = stickMove[0] + kx; renderer.input.moveY = stickMove[1] + ky;
  renderer.input.camX = stickCam[0] + kc; renderer.input.camY = stickCam[1] + kz;
}

// Map: click picks, drag turns, wheel zooms.
let drag = null;
canvas.addEventListener('pointerdown', e => { drag = { x: e.clientX, y: e.clientY, moved: false, id: e.pointerId }; canvas.setPointerCapture(e.pointerId); });
canvas.addEventListener('pointermove', e => {
  if (!drag || e.pointerId !== drag.id) return;
  const dx = e.clientX - drag.x;
  if (Math.abs(dx) + Math.abs(e.clientY - drag.y) > 6) drag.moved = true;
  if (drag.moved) { renderer.pendingYaw -= (e.clientX - (drag.lx ?? drag.x)) * 0.008; drag.lx = e.clientX; }
});
canvas.addEventListener('pointerup', e => {
  if (!drag || e.pointerId !== drag.id) return;
  if (!drag.moved) {
    const r = canvas.getBoundingClientRect();
    if (ui.expanded) ui.expanded = false;
    ui.menu = false;
    groundTap((e.clientX - r.left) / r.width, (e.clientY - r.top) / r.height);
    refresh();
  }
  drag = null;
});
canvas.addEventListener('wheel', e => { renderer.pendingZoom *= Math.exp(-e.deltaY * 0.0012); e.preventDefault(); }, { passive: false });

// ------------------------------------------------------------------ loops

refresh();
function loop(t) {
  applyInput();
  renderer.frame(t);
  requestAnimationFrame(loop);
}
requestAnimationFrame(loop);

let lastTick = performance.now(), sinceSave = 0;
setInterval(() => {
  const now = performance.now(), dt = (now - lastTick) / 1000;
  lastTick = now;
  const g = state.tick(dt);
  if (g.points) bump('v-points');
  if (g.wood) bump('p-wood');
  if (g.stone) bump('p-stone');
  if (g.crystal) bump('p-crystal');
  if (g.points || g.wood || g.stone || g.crystal) refresh(); else updateCounters();
  sinceSave += dt;
  if (sinceSave > 10) { sinceSave = 0; state.save(); }
}, 250);
addEventListener('beforeunload', () => state.save());
