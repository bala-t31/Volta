import { $, clamp, smooth, el, write, choices, createStory } from './story.js';
import { buildShapes, clock, REST } from './shapes.js';
import { createPhone, FEATURES, CHARGERS, CYCLES, HEALTH, wattsAt, minutes } from './phone.js';
const live = document.documentElement.classList.contains('live');
const now = () => { const d = new Date(); return `${d.getHours()}`.padStart(2, '0') + ':' + `${d.getMinutes()}`.padStart(2, '0'); };
let time = now(), pick = 0, night = false; const k = [1, 0, 0]; let red = 0;

// Which charger is on show, and what it means in minutes
const cards = $('#cards'); choices(cards, CHARGERS.map(([n, w]) => `${n}<span>${w} W</span>`), i => { pick = i; $('#mins').textContent = `${minutes(20, 80, CHARGERS[i][1])} min`; });
const nb = $('#red'); nb.onclick = () => { night = !night; nb.setAttribute('aria-pressed', night); };
const dur = m => m < 60 ? `${m} min` : `${Math.floor(m / 60)} h ${m % 60} min`;

createStory({
  scenes: [['hero', 1], ['charge', 1.9], ['chargers', 1.5], ['night', 1.4], ['health', 1.7], ['phone', 3.1], ['get', .6]],
  rest: REST, build: (n, W, H, room) => buildShapes(n, W, H, room, time), stops: { charge: 1.15, chargers: .5, night: .45, health: 1.05 },
  phone: createPhone(), features: FEATURES,
  frame(c) {
    const x = c.x, ease = 1 - Math.exp(-6 * c.dt);
    const p = smooth(-.15, 1.2, c.local('charge')), level = Math.round(8 + p * 92); x[0] = c.local('charge') > 1.9 ? 1 : level / 100 * .3 + (8 + p * 92) / 100 * .7;
    if (c.on('charge')) { write($('#level'), String(level)); write($('#full'), level > 99 ? 'Fully charged' : `Full in ${dur(minutes(level, 100))}`); write($('#watts'), level > 99 ? '0 W' : wattsAt(level).toFixed(1) + ' W'); }
    k.forEach((v, i) => { k[i] = v + ((i === pick ? 1 : 0) - v) * ease; x[1 + i] = k[i]; });
    red += (night - red) * ease; x[4] = red; x[6] = .5 + .5 * Math.sin(c.t * Math.PI);
    if (time !== now()) { time = now(); c.swap('night', clock(c.field.count, c.world.asp, time)); }
    const h = smooth(-.05, 1.1, c.local('health')), lost = h * (100 - HEALTH); x[5] = lost + (lost > 0 ? .6 * h : 0);
    if (c.on('health')) { write($('#cycles'), Math.round(h * CYCLES).toLocaleString('en-US')); write($('#left'), `${Math.round(100 - lost)}% of its capacity left`); }
  },
});
