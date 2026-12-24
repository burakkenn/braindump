'use strict';
// İkinci tur: cam, ışık, harf ve karakter. 108x108 tuval, görünen kısım ortadaki 72. m: tek renkli hâl.
let sira = 0;
const zemin = c => `<path fill="${c}" d="M0 0h108v108H0z"/>`;
const lin = (id, a, b, x1 = 0, y1 = 0, x2 = 1, y2 = 1) => `<linearGradient id="${id}" x1="${x1}" y1="${y1}" x2="${x2}" y2="${y2}"><stop stop-color="${a}"/><stop offset="1" stop-color="${b}"/></linearGradient>`;
const rad = (id, c, cx, cy, r) => `<radialGradient id="${id}" gradientUnits="userSpaceOnUse" cx="${cx}" cy="${cy}" r="${r}"><stop stop-color="${c}"/><stop offset="1" stop-color="${c}" stop-opacity="0"/></radialGradient>`;
/** Uygulamanın kendi arka planı: petrol, sağ üstte açık ışık, solda pas. */
const uygulama = u => `<defs>${rad(u + 'a', '#268b90', 86, 22, 56)}${rad(u + 'b', '#b54c2b', 22, 82, 54)}</defs>${zemin('#0b2229')}${zemin(`url(#${u}a)`)}${zemin(`url(#${u}b)`)}`;
/** Kapalı, dalgalı bir halka: kat çizgileri için. */
function halka(cx, cy, r, w) { const p = []; for (let i = 0; i < 90; i++) { const t = i * Math.PI / 45, q = r * (1 + w * (.13 * Math.sin(3 * t + .6) + .09 * Math.sin(2 * t - 1) + .05 * Math.sin(5 * t + 2))); p.push((cx + q * Math.cos(t)).toFixed(1) + ' ' + (cy + q * Math.sin(t)).toFixed(1)) } return 'M' + p.join('L') + 'z' }
const SIMGE = {
  cam: (m, u) => {
    const ust = 'M36 28h20a13.500 13.500 0 0 1 0 27H36a5 5 0 0 1-5-5V33a5 5 0 0 1 5-5z', alt = 'M36 49h25a15.500 15.500 0 0 1 0 31H36a5 5 0 0 1-5-5V54a5 5 0 0 1 5-5z';
    const delik = c => `<rect x="42" y="35.500" width="15" height="7" rx="3.500" fill="${c}"/><rect x="42" y="61" width="20" height="7.500" rx="3.750" fill="${c}"/>`;
    if (m) return zemin(m.b) + `<g transform="translate(54 54) scale(.93) translate(-54 -54)"><path fill="${m.f}" fill-opacity=".62" d="${ust}"/><path fill="${m.f}" fill-opacity=".85" d="${alt}"/>` + delik(m.b) + '</g>';
    return uygulama(u) + `<defs>${lin(u + 'c', '#ffe08a', '#f6b93f')}${lin(u + 'd', '#ffb095', '#f0683f')}<filter id="${u}g" x="-40%" y="-40%" width="180%" height="180%"><feGaussianBlur stdDeviation="4"/></filter></defs><g transform="translate(54 54) scale(.93) translate(-54 -54)"><path fill="#02090b" fill-opacity=".45" filter="url(#${u}g)" transform="translate(1 4)" d="${alt}"/>` +
      `<path fill="url(#${u}c)" d="${ust}"/><path fill="none" stroke="#fff" stroke-opacity=".55" d="${ust}"/><path fill="url(#${u}d)" fill-opacity=".74" d="${alt}"/><path fill="none" stroke="#fff" stroke-opacity=".6" d="${alt}"/>` + delik('#fff') + '</g>';
  },
  imlec: (m, u) => m ? zemin(m.b) + `<path fill="${m.f}" d="M49.500 36.500H46a2.250 2.250 0 0 1 0-4.500h16a2.250 2.250 0 0 1 0 4.500h-3.500v35H62a2.250 2.250 0 0 1 0 4.500H46a2.250 2.250 0 0 1 0-4.500h3.500z"/>` :
    `<defs>${rad(u + 'a', '#ff8a5c', 54, 56, 44)}${rad(u + 'b', '#ffd9a0', 54, 54, 21)}</defs>${zemin('#07181d')}<g transform="translate(54 54) scale(.82 1) translate(-54 -54)">${zemin(`url(#${u}a)`)}${zemin(`url(#${u}b)`)}</g><path class="yan" fill="#fff" d="M49.500 36.500H46a2.250 2.250 0 0 1 0-4.500h16a2.250 2.250 0 0 1 0 4.500h-3.500v35H62a2.250 2.250 0 0 1 0 4.500H46a2.250 2.250 0 0 1 0-4.500h3.500z"/>`,
  kocab: m => { const f = m ? m.f : '#0b2a33', b = m ? m.b : '#ff8f66';
    return zemin(b) + `<path fill="${f}" d="M29 0h18v47.500a27.500 27.500 0 1 1-18 25.500z"/><circle cx="56.500" cy="73" r="10" fill="${m ? b : '#fff'}"/>` },
  gozler: (m, u) => { const g = (x, y) => `<ellipse cx="${x}" cy="${y}" rx="8.200" ry="10.500" fill="${m ? m.b : '#fff'}"/><circle cx="${x - 1.500}" cy="${y - 3.700}" r="4.500" fill="${m ? m.f : '#0b2a33'}"/>`;
    return (m ? zemin(m.b) : `<defs>${lin(u + 'a', '#ffd070', '#ff8a5c', 0, 0, 0, 1)}</defs>${zemin(`url(#${u}a)`)}`) + `<path fill="${m ? m.f : '#12505a'}" d="M27 108V69a27 27 0 0 1 54 0v39z"/><g class="goz">${g(44, 62)}${g(64, 62)}</g>` },
  kivrim: m => { const R = [8, 20, 32, 44, 56], C = ['#fff1c9', '#f9d977', '#ffb27d', '#ff8f66', '#a9e0cb'];
    return zemin(m ? m.b : '#0b2a33') + R.map((r, i) => `<path d="${halka(47, 60, r, Math.min(1.1, .4 + i * .22))}" ${i ? `fill="none" stroke="${m ? m.f : C[i]}" stroke-width="6.400"` : `fill="${m ? m.f : C[0]}"`}/>`).join('') },
  tutulma: (m, u) => m ? zemin(m.b) + `<path fill="${m.f}" transform="translate(-2 2)" d="M35.760 38.320A25 25 0 1 1 70.180 72.740 24.500 24.500 0 0 0 35.760 38.320z"/>` :
    `<defs>${lin(u + 'a', '#fff0c2', '#ff7a4a', .7, 0, .5, 1)}${rad(u + 'b', '#ff9a5c', 62, 46, 40)}${rad(u + 'c', '#123c45', 44, 66, 30)}</defs>${zemin('#06161b')}${zemin(`url(#${u}b)`)}<g transform="translate(-2 2)"><circle cx="57" cy="51.500" r="25" fill="url(#${u}a)"/><circle cx="51" cy="57.500" r="24.500" fill="#06161b"/><circle cx="51" cy="57.500" r="24.500" fill="url(#${u}c)"/></g>`,
  eski: m => { const k = m ? m.f : 0; return (m ? zemin(m.b) : `<defs>${lin('eg', '#1F7378', '#8A3B22', 1, 0, 0, 1)}</defs>` + zemin('url(#eg)')) + `<rect x="33" y="32" width="42" height="26" rx="6" fill="${k || '#fff'}"/><rect x="33" y="62" width="12" height="14" rx="4" fill="${k || '#F6CB52'}"/><rect x="48" y="62" width="12" height="14" rx="4" fill="${k || '#FF9A78'}"/><rect x="63" y="62" width="12" height="14" rx="4" fill="${k || '#A9E0CB'}"/>` },
};
const ciz = (k, m) => `<svg viewBox="18 18 72 72" aria-hidden="true">${SIMGE[k](m, 's' + ++sira)}</svg>`;
if (typeof module !== 'undefined') module.exports = { ciz, SIMGE };
