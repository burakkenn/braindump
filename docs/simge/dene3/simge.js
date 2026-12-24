'use strict';
// Üçüncü tur: Koca b'nin gücü (dev ölçek, taşma, az renk), farklı yollardan. 108x108 tuval, görünen kısım ortadaki 72. m: tek renkli hâl.
let sira = 0;
const zemin = c => `<path fill="${c}" d="M0 0h108v108H0z"/>`;
const lin = (id, a, b, x1 = 0, y1 = 0, x2 = 1, y2 = 1) => `<linearGradient id="${id}" x1="${x1}" y1="${y1}" x2="${x2}" y2="${y2}"><stop stop-color="${a}"/><stop offset="1" stop-color="${b}"/></linearGradient>`;
const rad = (id, c, cx, cy, r) => `<radialGradient id="${id}" gradientUnits="userSpaceOnUse" cx="${cx}" cy="${cy}" r="${r}"><stop stop-color="${c}"/><stop offset="1" stop-color="${c}" stop-opacity="0"/></radialGradient>`;
/** Uygulamanın kendi arka planı: petrol, sağ üstte açık ışık, solda pas. */
const uygulama = u => `<defs>${rad(u + 'a', '#268b90', 86, 22, 56)}${rad(u + 'b', '#b54c2b', 22, 82, 54)}</defs>${zemin('#0b2229')}${zemin(`url(#${u}a)`)}${zemin(`url(#${u}b)`)}`;
const SIMGE = {
  kocab: m => { const f = m ? m.f : '#0b2a33', b = m ? m.b : '#ff8f66';
    return zemin(b) + `<path fill="${f}" d="M29 0h18v47.500a27.500 27.500 0 1 1-18 25.500z"/><circle cx="56.500" cy="73" r="10" fill="${m ? b : '#fff'}"/>` },
  serit: m => { const x = 55, y = 56; return zemin(m ? m.b : '#0b2a33') + [[28, '#f6cb52'], [18.5, '#ff8f66'], [9, '#a9e0cb']].map(([r, c]) => `<path fill="none" stroke="${m ? m.f : c}" stroke-width="6.500" d="M${x - r} 0V${y}A${r} ${r} 0 1 0 ${x} ${y - r}H${r > 9 ? 52.25 : 48}"/>`).join('') },
  virgul: m => zemin(m ? m.b : '#f6cb52') + `<path fill="${m ? m.f : '#0b2a33'}" transform="translate(54 54) scale(1.08) translate(-53 -54)" d="M54 23A22 22 0 0 1 76 45C76 64 65 78 46 86L42 78C51 74 56 70 57 66.800A22 22 0 1 1 54 23z"/>`,
  cizgi: m => zemin(m ? m.b : '#0b2a33') + `<path fill="${m ? m.f : '#fff'}" d="M26 0h13v80.500a6.500 6.500 0 0 1-13 0z"/><circle cx="64" cy="66" r="21" fill="${m ? m.f : '#ff8f66'}"/>`,
  buyuyen: m => { const c = (x, y, r, k) => `<circle cx="${x}" cy="${y}" r="${r}" fill="${m ? m.f : k}"/>`; return zemin(m ? m.b : '#0b2a33') + c(33, 33, 6, '#a9e0cb') + c(49, 46, 9.500, '#f6cb52') + c(78, 76, 27, '#ff8f66') },
  kacan: m => zemin(m ? m.b : '#a9e0cb') + `<path fill="${m ? m.f : '#0b2a33'}" d="M27 0h18v47.500a27.500 27.500 0 1 1-18 25.500z"/><circle cx="54.500" cy="73" r="9.500" fill="${m ? m.b : '#a9e0cb'}"/><circle cx="71.500" cy="35.500" r="9.500" fill="${m ? m.f : '#f0562f'}"/>`,
  isik: (m, u) => { const d = 'M29 0h18v47.500a27.500 27.500 0 1 1-18 25.500z'; if (m) return zemin(m.b) + `<path fill="${m.f}" d="${d}"/><circle cx="56.500" cy="73" r="10" fill="${m.b}"/>`;
    return uygulama(u) + `<defs>${lin(u + 'c', '#ffbd74', '#e8582c', .2, 0, .8, 1)}${rad(u + 'd', '#fff', 56.500, 73, 17)}<filter id="${u}g" x="-40%" y="-40%" width="180%" height="180%"><feGaussianBlur stdDeviation="5"/></filter></defs><path fill="#02090b" fill-opacity=".55" filter="url(#${u}g)" transform="translate(3 4)" d="${d}"/><path fill="url(#${u}c)" fill-opacity=".9" d="${d}"/><path fill="none" stroke="#fff" stroke-opacity=".6" stroke-width="1.200" d="${d}"/><circle cx="56.500" cy="73" r="17" fill="url(#${u}d)" fill-opacity=".4"/><circle cx="56.500" cy="73" r="10" fill="#fff"/>` },
  eski: m => { const k = m ? m.f : 0; return (m ? zemin(m.b) : `<defs>${lin('eg', '#1F7378', '#8A3B22', 1, 0, 0, 1)}</defs>` + zemin('url(#eg)')) + `<rect x="33" y="32" width="42" height="26" rx="6" fill="${k || '#fff'}"/><rect x="33" y="62" width="12" height="14" rx="4" fill="${k || '#F6CB52'}"/><rect x="48" y="62" width="12" height="14" rx="4" fill="${k || '#FF9A78'}"/><rect x="63" y="62" width="12" height="14" rx="4" fill="${k || '#A9E0CB'}"/>` },
};
const ciz = (k, m) => `<svg viewBox="18 18 72 72" aria-hidden="true">${SIMGE[k](m, 's' + ++sira)}</svg>`;
if (typeof module !== 'undefined') module.exports = { ciz, SIMGE };
