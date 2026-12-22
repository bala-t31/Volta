// Every app's sign, made from the same lights.
import { R, hex, mul, lerp, make, gauss, dust, trace, frames } from './lights.js';
const BOLT = 'M11,21h-1l1,-7H7.5c-0.58,0 -0.57,-0.32 -0.38,-0.66 0.19,-0.34 0.05,-0.08 0.07,-0.12C8.48,10.94 10.42,7.54 13,3h1l-1,7h3.5c0.49,0 0.56,0.33 0.47,0.51l-0.07,0.15C12.96,17.55 11,21 11,21z', ARROWS = 'M8 3.500L3.500 8.500h3.250V20.500h2.500V8.500h3.250zM16 20.500l4.500-5h-3.250V3.500h-2.500v12H11.500z', CLOUD = 'M6.5,18.5h11a4,4 0 0,0 0.5,-7.97a6,6 0 0,0 -11.6,-1.4a4.7,4.7 0 0,0 0.1,9.37z';
const GREEN = hex('#32d74b'), BLUE = hex('#0a84ff'), ICE = hex('#5fb4ff'), SKY = hex('#4fa3ff'), SUN = hex('#ffc93c'), WHITE = [.86, .93, 1], VIOLET = hex('#bf5af2'), LILAC = hex('#e6c2ff');
const FAR = d => { d[7] = -9; return d; };

/** What the lights do while a shape rests. The number of a light is ten times its app, plus what part of the sign it is. uX: 0-3 which app is under the pointer */
export const REST = `void rest(inout vec4 p, inout vec4 c, int m, float big, inout float l){
  float n = c.a; if (n < -8.) return; float k = floor(n / 10. + .001), s = n - k * 10.; vec3 at = vec3(0.); float z = 1.;
  if (m == 1) { at = vec3(floor(p.x / 100. + .5), floor(p.y / 100. + .5), 0.) * .1; p.xy -= at.xy * 1000.; z = .5; }
  if (k == 0.) { float w = fract(p.y * .13 - uT * .55 + p.x * .05); l = .4 + 1.9 * pow(w, 7.); }
  if (k == 1.) { float w = fract(p.y * sign(s - .5) * .16 - uT * .42); l = .42 + 1.6 * pow(w, 5.); }
  if (k == 2.) { if (s < .5) { vec2 o = vec2(-1.36, 1.44), q = p.xy - o; float a = uT * .16; p.xy = o + mat2(cos(a), sin(a), -sin(a), cos(a)) * q; } else p.x += .12 * sin(uT * .5); l = .95; }
  if (k == 3.) { float t = mod(uT * .8 - s, 4.), press = smoothstep(0., .12, t) * smoothstep(.55, .16, t); p.z -= press * .55; l = .85 + 1.3 * press; }
  if (m == 1) { float on = uX[int(k)]; p.xyz *= .31 * (1. + .13 * on); p.xy += at.xy + vec2(0., .09 * sin(uT * .8 + k * 1.7)); p.w *= .58; l *= .85 + .8 * on; }
}`;
const dustAt = asp => FAR(dust(asp, BLUE)), P24 = ([x, y]) => [(x - 12) * .4, (12 - y) * .4];
function solid(t, c, id, deep = .4) { const e = R() < .4, [x, y] = P24(e ? t.edge() : t.on()); return [x, y, e ? (R() < .5 ? -deep : deep) : gauss() * deep, e ? .055 : .05 + R() * .05, ...mul(c(x, y), e ? 1 : .68), id]; }
const fill = d => trace(24, 24, x => x.fill(new Path2D(d), 'evenodd'));
const bolt = fill(BOLT), arrows = fill(ARROWS), sun = trace(24, 24, x => { x.beginPath(); x.arc(8.6, 8.4, 3.6, 0, 7); x.fill(); }), rays = trace(24, 24, x => { x.lineWidth = 1.25; x.lineCap = 'round'; x.stroke(new Path2D('M13.70,8.40L15.20,8.40M12.21,12.01L13.27,13.07M8.60,13.50L8.60,15.00M4.99,12.01L3.93,13.07M3.50,8.40L2.00,8.40M4.99,4.79L3.93,3.73M8.60,3.30L8.60,1.80M12.21,4.79L13.27,3.73')); }), cloud = trace(24, 24, x => { x.translate(5, 5.6); x.scale(.8, .8); x.fill(new Path2D(CLOUD)); });
// Quanta: four calculator keys
const key = trace(10, 10, x => { x.beginPath(); x.roundRect(.5, .5, 9, 9, 2.4); x.fill(); }, 24);
const marks = [[[2.7, 5, 7.3, 5], [5, 2.7, 5, 7.3]], [[2.7, 5, 7.3, 5]], [[3.3, 3.3, 6.7, 6.7], [6.7, 3.3, 3.3, 6.7]], [[2.7, 3.9, 7.3, 3.9], [2.7, 6.1, 7.3, 6.1]]].map(l => trace(10, 10, x => { x.lineWidth = 1.05; x.lineCap = 'round'; for (const [a, b, c, d] of l) { x.beginPath(); x.moveTo(a, b); x.lineTo(c, d); x.stroke(); } }, 24));
const sign = [
  () => solid(bolt, () => R() < .35 ? [.65, 1, .69] : GREEN, 0), () => { const p = solid(arrows, x => x < 0 ? ICE : BLUE, 10, .32); if (p[0] < 0) p[7] = 11; return p; },
  () => { const f = R(); if (f < .3) { const p = solid(sun, () => SUN, 20, .4); p[2] -= .6; return p; } if (f < .42) { const p = solid(rays, () => SUN, 20, .15); p[2] -= .6; return p; } const p = solid(cloud, (x, y) => lerp(SKY, WHITE, Math.min(1, Math.max(0, (y + 3) / 4))), 21, .5); p[2] += .3; return p; },
  () => { const k = Math.floor(R() * 4), mark = R() < .34, e = !mark && R() < .55, [x, y] = mark ? marks[k].on() : e ? key.edge() : key.on(), last = k === 3; return [(k % 2 - .5) * 3.95 + (x - 5) * .39, (.5 - (k >> 1)) * 3.95 + (5 - y) * .39, mark ? .34 + gauss() * .06 : e ? (R() < .5 ? .3 : -.3) : gauss() * .28, .05 + R() * .045, ...mul(mark ? [1, 1, 1] : last ? VIOLET : R() < .3 ? LILAC : VIOLET, mark ? .9 : e ? .95 : last ? .75 : .26), 30 + k]; },
];
/** Where the four signs stand in the opening. */
export const spots = tall => (tall ? [[-1.5, 1.9], [1.5, 1.9], [-1.5, -1.5], [1.5, -1.5]] : [[-1.9, 2.1], [1.9, 2.1], [-1.9, -1.7], [1.9, -1.7]]);
const all = (n, asp, at) => make(n, (i, f) => { if (f > .94) return dustAt(asp); const k = i % 4, p = sign[k](); p[0] += Math.round(at[k][0] * 10) * 100; p[1] += Math.round(at[k][1] * 10) * 100; return p; });
const one = k => (n, asp) => make(n, (i, f) => f > .93 ? dustAt(asp) : sign[k]());


export function buildShapes(n, W, H, room) {
  const f = frames(W, H, room), { asp, tall, half, side } = f, y = (id, d = 0) => tall ? f.mid(id) : d, solo = id => ({ rot: [0, -.26], sway: .24, off: [side, y(id, -.05), 0, tall ? f.fit(id, 8.6, 8.6) : f.fit(id, 8.8, 8.6)] }), at = spots(tall);
  return { tall, asp, at, S: {
    hero: { mode: 1, data: all(n, asp, at), rot: [0, 0], sway: .1, off: [side, y('hero', -.1), 0, tall ? f.fit('hero', 5.8, 7) : f.fit('hero', 7, 7.8)] },
    volta: { mode: 0, data: one(0)(n, asp), ...solo('volta') }, flux: { mode: 0, data: one(1)(n, asp), ...solo('flux') }, aero: { mode: 0, data: one(2)(n, asp), ...solo('aero') },
    quanta: { mode: 0, data: one(3)(n, asp), ...solo('quanta') },
    get: { mode: 1, data: all(n, asp, [[-4.2, 0], [-1.4, 0], [1.4, 0], [4.2, 0]]), rot: [0, 0], sway: .1, off: [0, y('get', 2.1), 0, tall ? f.fit('get', 11.2, 4) : 1.12] },
  } };
}
