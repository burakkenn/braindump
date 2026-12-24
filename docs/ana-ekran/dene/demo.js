'use strict';
{
const $ = i => document.getElementById(i), low = s => s.toLocaleLowerCase('tr'), esc = s => s.replace(/[&<>]/g, c => '&#' + c.charCodeAt(0) + ';');
const calm = matchMedia('(prefers-reduced-motion:reduce)').matches;
const IDEAS = {
  yanki: ['Yankı', 'Yazarken bir kelime eski bir düşüncene değerse altı parlar. Eskiler kendiliğinden açılmaz, istersen dokunup bakarsın.', 'Bu aralar uykum kaçıyor, belki spor yapsam iyi gelir'],
  kutu: ['Aynı kutu', 'Yazarsan kaydeder. Soru sorarsan ikinci bir düğme çıkar, cevabı kendi yazdıklarından bulur.', 'Annem için ne almayı düşünmüştüm?'],
  yarim: ['Yarım cümle', 'Boş sayfa yerine yarım cümleler var. Parmağınla yukarı kaydır, birine dokun, gerisini sen getir.', 'o kursa geçen yıl başlasaydım'],
  yok: ['Gönder yok', 'Yaz ve telefonu kilitle, bu kadar. Kilitlenince yazdığın kendiliğinden kaydedilir.', 'Kargoyu yarın iade etmeyi unutmayayım'],
  yak: ['Dök gitsin', 'Saklamak istemediğin şeyi yaz, düğmeye basılı tut. Yazı yanar, hiçbir yere kaydedilmez, ChatGPT de görmez.', 'Bugün o lafı herkesin içinde söylemesi çok canımı sıktı'],
};
const OLD = [
  [['uyk', 'uyu', 'gece', 'ekran'], 'Gece telefona bakınca uykum kaçıyor, telefonu başka odada bıraksam', '3 hafta önce'],
  [['spor', 'yüz', 'koş'], 'Yüzmeye gittiğim günler çok daha iyi uyuyorum', '2 ay önce'],
  [['staj', 'cv', 'başvur'], 'Staj başvuruları için CV’yi kısaltmam lazım', '5 gün önce'],
  [['para', 'pahalı', 'harca'], 'Dışarıda yemek işi ayın sonunu zorluyor', 'Geçen ay'],
];
const START = ['Aklında ne var?', 'Unutmadan,', 'Keşke', 'Acaba', 'Canımı sıkan şey', 'Bugün fark ettim ki'];
let mode = 'yanki', typing = 0, tt, last = '', count = 31, hold = 0, burning = 0;
const tx = $('tx');

function hits() { return OLD.filter(o => (low(tx.value).match(/\p{L}+/gu) || []).some(w => o[0].some(k => w.startsWith(k)))) }
function draw() {
  const v = tx.value, full = !!v.trim();
  $('stage').style.setProperty('--fs', (v.length > 70 ? 23 : v.length > 26 ? 28 : 35) + 'px');
  $('go').hidden = mode === 'yok'; $('go').disabled = !full;
  const h = mode === 'yanki' ? hits() : [];
  $('mi').innerHTML = mode === 'yanki' ? esc(v).replace(/\p{L}+/gu, w => OLD.some(o => o[0].some(k => low(w).startsWith(k))) ? `<mark>${w}</mark>` : w) : '';
  $('echo').hidden = !h.length; const s = h.length + ' eski düşüncene değdi'; if ($('echo').textContent !== s) $('echo').textContent = s;
  $('ask').hidden = !(mode === 'kutu' && /\?\s*$/.test(v)); 
  $('burn').hidden = !(mode === 'yak' && full);
  $('back').hidden = !(mode === 'yok' && last && !full);
  $('wheel').hidden = !(mode === 'yarim' && !v); tx.placeholder = mode === 'yarim' ? '' : 'Aklında ne var?';
  $('lock').disabled = !full; $('mi').scrollTop = tx.scrollTop;
}
function stop() { clearTimeout(typing); typing = 0; $('play').disabled = false }
function blank() { stop(); $('r').hidden = true; $('w').hidden = false; tx.value = ''; draw() }
function pick(k) {
  clearTimeout(burning); $('w').classList.remove('fire'); if ($('dg').open) $('dg').close();
  mode = k; last = ''; $('off').hidden = true; $('lock').hidden = k !== 'yok'; $('say').textContent = IDEAS[k][1];
  $('pick').innerHTML = Object.entries(IDEAS).map(([i, o]) => `<button role="tab" aria-selected="${i === k}" data-k="${i}">${o[0]}</button>`).join('');
  blank(); $('wheel').scrollTop = 0; wheel();
}
function toast(s) { clearTimeout(tt); $('toast').innerHTML = `<span>${s}</span>`; $('toast').classList.add('on'); tt = setTimeout(() => $('toast').classList.remove('on'), 3200) }
function plus() { $('n').textContent = ++count; if (!calm) $('n').animate([{ transform: 'scale(1.28)' }, { transform: 'none' }], { duration: 420, easing: 'cubic-bezier(.23,1,.32,1)' }) }
function type(s, i = 0) { if (i > s.length) { stop(); return } if (i) tx.value += s[i - 1]; tx.scrollTop = 1e6; draw(); typing = setTimeout(type, 34, s, i + 1) }
const src = o => `<div class="src"><p>${o[1]}</p><small>${o[2]}</small></div>`;

$('pick').onclick = e => { const b = e.target.closest('button'); if (b) pick(b.dataset.k) };
$('play').onclick = () => { if (burning) return; blank(); $('off').hidden = true; $('play').disabled = true; if (mode === 'yarim') tx.value = 'Keşke '; type(IDEAS[mode][2]) };
tx.oninput = () => { stop(); draw() }; tx.onscroll = () => { $('mi').scrollTop = tx.scrollTop };
$('go').onclick = () => { stop(); blank(); plus(); toast('Kaydettim, ChatGPT okuyacak') };

$('echo').onclick = () => { stop(); $('dg').innerHTML = `<div tabindex="-1" autofocus><h1 style="font-size:28px">Eskiden yazmıştın</h1><p class="sub" style="margin:4px 0 14px">Örnek düşünceler, temsilî</p>${hits().map(src).join('')}</div><button class="shut">Yazmaya dön</button>`; $('dg').showModal() };
$('dg').onclick = e => { if (e.target === $('dg') || e.target.closest('.shut')) $('dg').close() };

$('ask').onclick = () => {
  stop(); const q = tx.value.trim(), known = /anne/i.test(q);
  $('w').hidden = true; $('r').hidden = false;
  $('r').innerHTML = `<div class="scr"><p class="said">${esc(q)}</p><p class="ans in">${known ? 'Bahçe eldiveni ve ahşap bir çerçeve. Eldiveni iki kez yazmışsın.' : 'Gerçek uygulamada cevap, kendi yazdıklarından gelecek. Burada yalnızca örnek soru hazır.'}</p>${known ? '<div class="did in">' + [['', 'Annemin bahçe eldiveni yırtılmış, doğum gününe alsam', '12 gün önce'], ['', 'Eski fotoğrafı ahşap çerçeveyle anneme vereyim', 'Geçen ay']].map(src).join('') + '</div><p class="sub">Cevap temsilî. Sorun düşüncelerine eklenmedi.</p>' : ''}</div><div class="foot"><button class="go" id="new">Yeni düşünce</button></div>`;
  $('new').onclick = blank;
};

$('wheel').innerHTML = START.map(s => `<button>${s}</button>`).join('');
function wheel() { const n = Math.round($('wheel').scrollTop / ($('wheel').children[0].offsetHeight || 58)); [...$('wheel').children].forEach((b, i) => b.classList.toggle('on', i === n)) }
$('wheel').onscroll = wheel;
$('wheel').onclick = e => { const i = [...$('wheel').children].indexOf(e.target.closest('button')); if (i < 0) return; tx.value = i ? START[i] + ' ' : ''; if (i) draw(); else $('wheel').hidden = true; tx.focus(); tx.setSelectionRange(tx.value.length, tx.value.length) };
tx.onblur = () => { if (mode === 'yarim') draw() };

$('lock').onclick = () => { stop(); last = tx.value; tx.blur(); $('off').hidden = false; plus(); tx.value = ''; draw() };
$('off').onclick = () => { $('off').hidden = true };
$('back').onclick = () => { tx.value = last; last = ''; $('n').textContent = --count; draw(); tx.focus() };

function burn() {
  hold = 0; stop(); $('burn').classList.remove('hold'); tx.blur(); let i = 0; const n = [...tx.value].length, gap = Math.min(16, 900 / n);
  // Kelimeler bölünmesin diye harfler kelime kelime sarılır
  $('mi').innerHTML = tx.value.split(/(\s+)/).map(w => /^\s*$/.test(w) ? w : `<b style="font-weight:inherit;white-space:nowrap">${[...w].map(c => `<span style="--d:${(i++ * gap).toFixed()}ms;--dx:${(Math.random() * 50 - 25).toFixed()}px;--ro:${(Math.random() * 80 - 40).toFixed()}deg">${esc(c)}</span>`).join('')}</b>`).join('');
  $('w').classList.add('fire'); $('burn').hidden = true; $('go').disabled = true;
  burning = setTimeout(() => { burning = 0; $('w').classList.remove('fire'); blank(); toast('Gitti. Hiçbir yere kaydetmedim.') }, calm ? 200 : 1200 + n * gap);
}
const down = () => { if (!hold && !burning) { $('burn').classList.add('hold'); hold = setTimeout(burn, 1100) } }, up = () => { clearTimeout(hold); hold = 0; $('burn').classList.remove('hold') };
$('burn').onpointerdown = down; for (const e of ['pointerup', 'pointercancel', 'pointerleave', 'blur']) $('burn').addEventListener(e, up);
$('burn').onkeydown = e => { if (e.key === ' ' || e.key === 'Enter') { e.preventDefault(); if (!e.repeat) down() } }; $('burn').onkeyup = up; $('burn').oncontextmenu = e => e.preventDefault();

pick('yanki');
const hot = window.claude?.hot, back = d => { if (d?.mode in IDEAS) { pick(d.mode); tx.value = d.text || ''; draw() } };
hot?.snapshot?.(() => ({ mode, text: tx.value })); hot?.ready ? hot.ready(back) : back(hot?.data);
}
