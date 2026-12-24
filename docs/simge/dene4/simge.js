'use strict';
// Dördüncü tur: Koca b ile Büyüyen nokta'nın ortak dili. Birkaç yuvarlak, küçükle dev arasındaki fark, kenardan taşma.
// 108x108 tuval, görünen kısım ortadaki 72. Renkler role göre: z zemin, a ana şekil, i ananın içindeki, d zemindeki vurgu, o orta ton.
const RENK = {
  turuncu: { z: '#ff8f66', a: '#0b2a33', i: '#ffffff', d: '#ffffff', o: '#f6cb52' },
  gece: { z: '#0b2a33', a: '#ff8f66', i: '#ffffff', d: '#a9e0cb', o: '#f6cb52' },
  sari: { z: '#f6cb52', a: '#0b2a33', i: '#ffffff', d: '#dd4a22', o: '#ffffff' },
  nane: { z: '#a9e0cb', a: '#0b2a33', i: '#ffffff', d: '#ee5429', o: '#ffffff' },
};
const ILK = { buyuyen: 'gece', noktab: 'gece', kopan: 'nane' };
const d = (x, y, r, c) => `<circle cx="${+x.toFixed(2)}" cy="${+y.toFixed(2)}" r="${r}" fill="${c}"/>`, yol = (p, c) => `<path fill="${c}" d="${p}"/>`;
/** İki dairenin ortak kısmı. */
function ortak(x1, y1, r1, x2, y2, r2) {
  const L = Math.hypot(x2 - x1, y2 - y1), a = (r1 * r1 - r2 * r2 + L * L) / (2 * L), h = Math.sqrt(r1 * r1 - a * a), ux = (x2 - x1) / L, uy = (y2 - y1) / L, x = x1 + a * ux, y = y1 + a * uy, f = n => n.toFixed(2);
  return `M${f(x - h * uy)} ${f(y + h * ux)}A${r1} ${r1} 0 0 0 ${f(x + h * uy)} ${f(y - h * ux)}A${r2} ${r2} 0 0 0 ${f(x - h * uy)} ${f(y + h * ux)}z`;
}
const SIMGE = {
  kocab: c => yol('M29 0h18v47.500a27.500 27.500 0 1 1-18 25.500z', c.a) + d(56.5, 73, 10, c.i),
  buyuyen: c => d(33, 33, 6, c.d) + d(49, 46, 9.5, c.o) + d(78, 76, 27, c.a),
  noktab: c => d(36, 28.5, 4.2, c.d) + d(36, 40.5, 5.4, c.d) + d(36, 55, 6.8, c.o) + d(36, 73, 8.4, c.o) + d(69.5, 69, 25, c.a),
  dusen: c => SIMGE.kocab(c) + d(75, 30, 4, c.d) + d(63, 37, 6, c.d),
  kesisen: (c, m) => d(34, 74, 37, c.a) + d(73, 39, 33, m ? c.a : c.d) + yol(ortak(34, 74, 37, 73, 39, 33), m ? c.z : c.o),
  kopan: c => d(48, 63, 34, c.a) + d(71, 40, 15, c.z) + d(71, 40, 9.5, c.d),
};
const ciz = (k, m, r) => { const c = m ? { z: m.b, a: m.f, i: m.b, d: m.f, o: m.f } : RENK[r || ILK[k] || 'turuncu']; return `<svg viewBox="18 18 72 72" aria-hidden="true"><path fill="${c.z}" d="M0 0h108v108H0z"/>${SIMGE[k](c, m)}</svg>` };
if (typeof module !== 'undefined') module.exports = { ciz, SIMGE };
