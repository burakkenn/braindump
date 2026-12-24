'use strict';
// Simgeler Android ölçüsünde çizilir: 108x108 tuval, görünen kısım ortadaki 72. m: tek renkli (temalı) hâl.
const RAD = Math.PI / 180, yay = (cx, cy, r, k, a, s) => { const x = r * Math.cos(a * RAD), y = r * Math.sin(a * RAD); return `M${(cx - x).toFixed(1)} ${(cy - y).toFixed(1)}A${r} ${(r * k).toFixed(1)} ${a} 0 ${s} ${(cx + x).toFixed(1)} ${(cy + y).toFixed(1)}` };
const zemin = c => `<path fill="${c}" d="M0 0h108v108H0z"/>`;
const SIMGE = {
  yumak: m => { const b = m ? m.b : '#0d3b44', f = m ? m.f : '#ff8f66', x = 48, y = 54, r = 23;
    return zemin(b) + `<circle cx="${x}" cy="${y}" r="${r}" fill="${f}"/><g fill="none" stroke="${b}" stroke-width="3" stroke-linecap="round">${[.02, .46].map(k => `<path d="${yay(x, y, r, k, 48, 1)}"/>`).join('')}</g>` +
      `<path fill="${f}" d="${yay(x, y, r, .3, -38, 1)}A${r} ${r} 0 0 1 ${(x - r * Math.cos(-38 * RAD)).toFixed(1)} ${(y - r * Math.sin(-38 * RAD)).toFixed(1)}z"/><g fill="none" stroke="${b}" stroke-width="3" stroke-linecap="round"><path d="${yay(x, y, r, .3, -38, 1)}"/><path d="${yay(x, y, r, .06, -38, 0)}"/><path d="${yay(x, y, r, .44, -38, 0)}"/></g><circle cx="${x}" cy="${y}" r="${r - 1.5}" fill="none" stroke="${f}" stroke-width="3"/>` +
      `<path fill="none" stroke="${f}" stroke-width="5" stroke-linecap="round" d="M48 74.500H77"/>` },
  kavanoz: m => { const w = m ? m.f : '#fff', g = (x, y, r, c) => `<circle cx="${x}" cy="${y}" r="${r * 1.75}" fill="${m ? m.f : c}" fill-opacity="${m ? 0 : .28}"/><circle cx="${x}" cy="${y}" r="${r}" fill="${m ? m.f : c}"/>`;
    return zemin(m ? m.b : '#0b2a33') + `<path fill="${w}" fill-opacity=".1" stroke="${w}" stroke-width="4.4" stroke-linejoin="round" d="M41 37h26v2c0 3 8 5 8 13v18a11 11 0 0 1-11 11H44a11 11 0 0 1-11-11V52c0-8 8-10 8-13z"/><rect x="37" y="24.500" width="34" height="8.500" rx="4" fill="${m ? m.f : '#a9e0cb'}"/>` + g(50, 69, 6.4, '#f6cb52') + g(47.5, 51.5, 4.4, '#f6cb52') + g(62, 58.5, 3.8, '#f6cb52') },
  buzdagi: m => { const a = m ? m.f : '#fff', a2 = m ? m.f : '#ffd9cb', c = m ? m.f : '#a9e0cb', c2 = m ? m.f : '#68b9ab', o = m ? ' fill-opacity=".62"' : '';
    return zemin(m ? m.b : '#ff8f66') + (m ? '' : '<path fill="#0f4550" d="M0 47h108v61H0z"/>') + `<path fill="${a}" d="M37.500 47.500l8-14.500 5-3.500 4-6.500 6.500 9 3 1.500 7.500 14z"/>` + (m ? '' : `<path fill="${a2}" d="M55.500 23l6.500 9 3 1.500 7.500 14H59l-2-11.500z"/>`) +
      `<path fill="${c}"${o} d="M30 50h48l-4 14-9 8-4 9-6 4-8-9-9-6z"/>` + (m ? `<path stroke="${m.b}" stroke-width="6" d="M20 49.500h68"/><path stroke="${m.f}" stroke-width="1.800" d="M25 49.500h58"/>` : '') + (m ? '' : `<path fill="${c2}" d="M60 50h18l-4 14-9 8-4 9-6 4 2-17z"/>`) },
  damla: m => { const f = m ? m.f : '#fff', h = m ? m.f : '#0d3b44', e = (rx, ry, w, o) => `<ellipse cx="54" cy="71" rx="${rx}" ry="${ry}" fill="none" stroke="${h}" stroke-width="${w}" stroke-opacity="${o}"/>`;
    return zemin(m ? m.b : '#f6cb52') + e(27, 11, 4.2, m ? .5 : 1) + e(15.5, 6, 4.2, m ? .75 : 1) + `<path fill="${m ? f : '#e4552b'}" d="M54 21c6 9 11.500 14.500 11.500 21.500a11.500 11.500 0 0 1-23 0C42.500 35.500 48 30 54 21z"/>` },
  bd: m => { const w = m ? m.f : '#fff', o = m ? m.f : '#ff8f66', b = m ? m.b : '#0d3b44', R = 14, Y = 60, X = [44.5, 63.5], n = 7;
    // a: halkanın üstündeki kesişme açısı; g: kesişmenin iki yanına kaç derece
    const p = (i, a) => `${(X[i] + R * Math.cos(a * RAD)).toFixed(2)} ${(Y + R * Math.sin(a * RAD)).toFixed(2)}`, arc = (i, a, g) => `M${p(i, a - g)}A${R} ${R} 0 0 1 ${p(i, a + g)}`;
    const c = (d, s, k = n, u = 'butt') => `<path fill="none" stroke="${s}" stroke-width="${k}" stroke-linecap="${u}" d="${d}"/>`, a = Math.acos((X[1] - X[0]) / 2 / R) / RAD;
    const harf = (i, x) => `M${x} 33V${Y}` + `M${x} ${Y}a${R} ${R} 0 1 ${i} ${i ? -2 * R : 2 * R} 0a${R} ${R} 0 1 ${i} ${i ? 2 * R : -2 * R} 0`;
    return zemin(b) + c(harf(0, X[0] - R), w, n, 'round') + c(arc(1, 180 - a, 38), b, n + 4) + c(harf(1, X[1] + R), o, n, 'round') + c(arc(0, -a, 38), b, n + 4) + c(arc(0, -a, 46), w) },
  eski: m => { const k = m ? m.f : 0; return (m ? zemin(m.b) : `<defs><linearGradient id="eg" x1="1" y1="0" x2="0" y2="1"><stop stop-color="#1F7378"/><stop offset=".5" stop-color="#123A43"/><stop offset="1" stop-color="#8A3B22"/></linearGradient></defs>` + zemin('url(#eg)')) + `<rect x="33" y="32" width="42" height="26" rx="6" fill="${k || '#fff'}"/><rect x="33" y="62" width="12" height="14" rx="4" fill="${k || '#F6CB52'}"/><rect x="48" y="62" width="12" height="14" rx="4" fill="${k || '#FF9A78'}"/><rect x="63" y="62" width="12" height="14" rx="4" fill="${k || '#A9E0CB'}"/>` },
};
const ciz = (k, m) => `<svg viewBox="18 18 72 72" aria-hidden="true">${SIMGE[k](m)}</svg>`;
if (typeof module !== 'undefined') module.exports = { ciz, SIMGE };
