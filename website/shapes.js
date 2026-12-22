// The shapes Volta's lights take. Numbers come from the same made-up battery as the phone.
import { R, hex, mul, make, gauss, dust, sign, solid, trace, frames } from './lights.js';
import { BOLT, CHARGERS } from './phone.js';
const GREEN = hex('#32d74b'), LIME = hex('#a6ffb0'), ICE = hex('#64d2ff'), AMBER = hex('#ffb02e'), DIM = hex('#2a7a3a');
const FAR = i => { const d = i; d[7] = -9; return d; };

/** What the lights do while a shape rests. uX: 0 level, 1-3 chargers, 4 night, 5 wear, 6 colon */
export const REST = `void rest(inout vec4 p, inout vec4 c, int m, float big, inout float l){
  float n = c.a; if (n < -8.) return;
  if (m == 1) { float w = fract(p.y * .13 - uT * .55 + p.x * .05); l = .4 + 1.9 * pow(w, 7.); p.z += .05 * sin(uT + p.y * 2.); }
  if (m == 2 && n >= 0.) { float s = uX[0] * 6.1 - 3.05 + .09 * sin(p.x * 2.6 + uT * 2.4) + .06 * sin(p.x * 4.3 - uT * 1.7); float d = s - p.y;
    if (n > 1.5) { float y = fract(n + uT * (.12 + aS.x * .2)); p.y = -3. + y * max(0., s + 3.); p.x += .08 * sin(uT * 2. + n * 40.); l = 1.5 * smoothstep(0., .1, y) * step(.02, uX[0]); }
    else { p.x += .06 * sin(uT * 1.3 + p.y * 2. + aS.y * 6.); l = mix(.035, .5, smoothstep(-.04, .04, d)) + 1.7 * exp(-d * d * 55.); } }
  if (m == 3) { int k = int(n + .5); float on = uX[1 + k], w = k == 0 ? 1. : k == 1 ? .56 : .3, span = uAsp * 6.6 / big; float x = mod(p.x * span + uT * (1. + 7. * w) * (.85 + .3 * aS.x), span * 2.) - span;
    float beat = pow(.5 + .5 * sin(x * .9 - uT * 1.4 + n * 2.), 3.); p.x = x; p.y = (1. - n) * 1.7 + p.y * (.2 + .55 * w) * (.6 + 1.1 * beat); p.z *= .6; l = (.35 + .8 * beat) * mix(.3, 1.5, on); }
  if (m == 4) { if (n > .5) l = mix(.12, 1., uX[6]); c.rgb = mix(c.rgb, vec3(1., .13, .08) * max(c.r, c.g), uX[4]); l *= .85 + .3 * sin(uT * .8 + p.x); }
  if (m == 5 && n >= 0.) { float gone = smoothstep(0., .6, uX[5] - (99.5 - n)); p.xyz += gone * vec3((aS.x - .5) * .5, -.2 - aS.z * .3, 1.5); c.rgb = mix(c.rgb, vec3(1., .22, .12), gone); l = mix(.8 + .25 * sin(uT * 1.1 + n * 7.), .13, gone); }
}`;

function bolt(n, asp) { const t = sign(BOLT); return make(n, (i, f) => { if (f > .92) return FAR(dust(asp, GREEN)); const p = solid(t, R() < .4 ? LIME : GREEN, { deep: .42 }); p[0] *= 1.12; p[1] *= 1.12; p[7] = 1; return p; }); }

/** A battery: a glass shell, and lights inside that fill it. */
function battery(n, asp) {
  const w = 1.9, h = 3.25, r = .95, shell = trace(8, 9, x => { x.lineWidth = .1; x.beginPath(); x.roundRect(4 - w, 4.75 - h, w * 2, h * 2, r); x.stroke(); }, 60), cap = trace(8, 9, x => x.fill(new Path2D('M3.200 1.080h1.600q.2 0 .2.200v.1h-2v-.1q0-.2.2-.2z')), 90);
  const inside = () => { for (;;) { const x = (R() * 2 - 1) * (w - .22), y = (R() * 2 - 1) * (h - .2), k = r - .2, dx = Math.max(0, Math.abs(x) - (w - .22 - k)), dy = Math.max(0, Math.abs(y) - (h - .2 - k)); if (dx * dx + dy * dy < k * k) return [x, y]; } };
  return make(n, (i, f) => {
    if (f > .94) return FAR(dust(asp, GREEN)); if (f > .925) { const [x] = inside(); return [x * .85, 0, gauss() * .4, .07 + R() * .06, ...mul(LIME, .7), 2 + R()]; }
    if (f > .62) { const [x, y] = f > .9 ? cap.on() : shell.edge(), z = f > .9 ? gauss() * .4 : (R() < .5 ? -.55 : .55) * (R() < .7 ? 1 : R()); return [x - 4, 4.75 - y, z, .045 + R() * .02, ...mul([.75, 1, .82], .5), -1]; }
    const [x, y] = inside(); return [x, y, gauss() * .55, .045 + R() * .045, ...mul(R() < .2 ? LIME : GREEN, .62), .5];
  });
}

/** Three cables, each carrying what its charger really gives. */
const cables = n => { const sum = CHARGERS.reduce((s, c) => s + c[1], 0), cut = CHARGERS.map((c, i) => CHARGERS.slice(0, i + 1).reduce((s, c) => s + c[1], 0) / sum); return make(n, () => { const f = R(), k = cut.findIndex(c => f <= c), w = gauss(); return [R() * 2 - 1, w * .55 + w * w * w * .7, gauss() * .7, .03 + R() * R() * .07, ...mul([GREEN, ICE, AMBER][k], .35 + R() * .5), k]; }); };

/** The time, in lights. */
export function clock(n, asp, text) {
  let a = 0, b = 0; const t = trace(100, 40, x => { x.font = '250 38px "Inter App", system-ui, sans-serif'; x.textAlign = 'center'; x.textBaseline = 'middle'; const w = x.measureText(text).width, k = Math.min(1, 96 / w), at = i => 50 + (x.measureText(text.slice(0, i)).width - w / 2) * k; a = at(2); b = at(3); x.setTransform(6, 0, 0, 6, 300 * (1 - Math.min(1, 96 / w)), 0); x.scale(Math.min(1, 96 / w), 1); x.fillText(text, 50, 21.5); x.lineWidth = .35; x.strokeText(text, 50, 21.5); }, 6);
  return make(n, (i, f) => { if (f > .93) return FAR(dust(asp, [.6, .65, .7])); const e = R() < .5, [x, y] = e ? t.edge() : t.on(), mid = x > a && x < b ? 1 : 0; return [(x - 50) * .17, (20 - y) * .17, gauss() * .22, .045 + R() * .035, ...mul([.95, .97, 1], e ? .8 : .5), mid]; });
}

/** The battery's capacity as a hundred cells. Some fade as the cycles add up. */
function cells(n, asp) {
  const order = Array.from({ length: 100 }, (_, i) => i); let s = 7; for (let i = 99; i; i--) { s = (s * 16807) % 2147483647; const j = s % (i + 1);[order[i], order[j]] = [order[j], order[i]]; }
  const each = Math.floor(n * .95 / 100); return make(n, i => { const k = Math.floor(i / each); if (k > 99) return FAR(dust(asp, GREEN)); const x = k % 10 - 4.5, y = Math.floor(k / 10) - 4.5, q = () => (R() - .5) * .64; let a = [q(), q(), q()]; if (R() < .55) { const d = Math.floor(R() * 3); a[d] = R() < .5 ? .32 : -.32; if (R() < .5) a[(d + 1) % 3] = R() < .5 ? .32 : -.32; } return [x + a[0], y + a[1], a[2], .05 + R() * .03, ...mul(R() < .15 ? LIME : GREEN, .5), order[k]]; });
}
const ring = (n, asp) => make(n, (i, f) => { if (f > .88) return FAR(dust(asp, GREEN)); const out = f < .6, r = (out ? 4.9 : 4.05) + gauss() * .16, a = R() * 6.283, on = a < 6.283 * (out ? .76 : .94); return [Math.sin(a) * r, Math.cos(a) * r, gauss() * .22, .035 + R() * .035, ...mul(out ? GREEN : ICE, on ? .7 : .1), 0]; });

export function buildShapes(n, W, H, room, time) {
  const f = frames(W, H, room), { asp, tall, half, side } = f, y = (id, d = 0) => tall ? f.mid(id) : d;
  return { tall, asp, S: {
    hero: { mode: 1, data: bolt(n, asp), rot: [0, -.3], sway: .28, off: [side, y('hero', -.1), 0, tall ? f.fit('hero', 7, 8.8) : .98] },
    charge: { mode: 2, data: battery(n, asp), rot: [.04, -.28], sway: .2, off: [side, y('charge', -.15), 0, tall ? f.fit('charge', 6, 7.8) : 1] },
    chargers: { mode: 3, data: cables(n), rot: [0, 0], off: [0, y('chargers', .9), 0, tall ? Math.min(1, f.high('chargers') / 5.8) : 1] },
    night: { mode: 4, data: clock(n, asp, time), rot: [0, 0], sway: .12, off: [0, y('night', 1), 0, tall ? f.fit('night', 16.6, 7) : Math.min(1.12, half * 1.62 / 16)] },
    health: { mode: 5, data: cells(n, asp), rot: [.34, -.4], sway: .12, off: [side * 1.04, y('health', .1), 0, tall ? f.fit('health', 13, 13) : f.fit('health', 14.5, 12, .94, 7.4)] },
    phone: { mode: 0, data: ring(n, asp), rot: [0, 0], sway: .3, off: [tall ? 0 : half * .42, y('phone'), tall ? 0 : -1.5, tall ? Math.min(half * .195, .9) : 1.04] },
    get: { mode: 1, data: bolt(n, asp), rot: [0, 0], sway: .5, off: [0, y('get', 2.1), 0, tall ? f.fit('get', 7, 8.8) : .54] },
  } };
}
