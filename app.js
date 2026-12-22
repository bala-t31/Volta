import { $, el, createStory } from './story.js';
import { buildShapes, REST } from './shapes.js';
const APPS = [['volta', 'Volta', 'Battery'], ['flux', 'Flux', 'Data use'], ['aero', 'Aero', 'Weather'], ['quanta', 'Quanta', 'Coming soon']], glow = [0, 0, 0, 0]; let over = -1;
const tags = APPS.map(([id, name, what], i) => { const a = el('a', `<b>${name}</b><span>${what}</span>`, $('#tags')); a.href = '#' + id; a.onpointerenter = a.onfocus = () => { over = i; }; a.onpointerleave = a.onblur = () => { over = -1; }; return a; });
createStory({
  scenes: [['hero', 1], ['volta', 1.2], ['flux', 1.2], ['aero', 1.2], ['quanta', 1.2], ['get', .6]], rest: REST, build: buildShapes, many: 34000,
  frame(c) {
    const e = 1 - Math.exp(-7 * c.dt); glow.forEach((v, i) => { glow[i] = v + ((i === over && c.now === 'hero' ? 1 : 0) - v) * e; c.x[i] = glow[i]; }); c.quiet = over >= 0;
    if (c.on('hero')) tags.forEach((t, i) => { const [x, y] = c.world.at[i], [X, Y, k] = c.spot('hero', [x, y, 0]), u = k * c.world.S.hero.off[3]; t.style.cssText = `width:${(u * 2.5).toFixed(0)}px;height:${(u * 3.3).toFixed(0)}px;transform:translate(${X.toFixed(1)}px,${(Y + u * .32).toFixed(1)}px) translate(-50%,-50%)`; });
  },
});
