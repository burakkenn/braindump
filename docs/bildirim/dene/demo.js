// Saat sorma özelliğinin temsilî davranışı, uygulamanın gerçek app.js dosyasının üstüne eklenir.
const hint = s => { $('say').textContent = s }, ZIL = '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M6 16.500V11a6 6 0 0 1 12 0v5.500l1.500 2h-15zM10 21h4"/></svg>';
const LOGO = '<svg viewBox="18 18 72 72" aria-hidden="true"><path fill="#ff8f66" d="M0 0h108v108H0z"/><path fill="#0b2a33" d="M29 0h18v47.500a27.500 27.500 0 1 1-18 25.500z"/><circle cx="56.500" cy="73" r="10" fill="#fff"/></svg>';
let kendi = 0, sahne = 'a';
const acik = th => S.jobs.filter(j => j.due && !j.done && j.at === null && (!th || j.thought === th));
const ne = j => due(j.due) + (j.at ? ' · ' + j.at : j.at === '' ? ' · haber yok' : '');

/** Sıradaki işin saat sorusu. Tek tek sorar, hepsini birden yığmaz. */
function soru(j, i, n) {
  return `<div class="soru yeni" data-soru="${j.id}"><p class="kim"><span>${esc(j.text)} · ${esc(due(j.due))}</span>${n > 1 ? `<span>${i}/${n}</span>` : ''}</p><h3>Ne zaman haber vereyim?</h3>` +
    (kendi === j.id ? `<div class="kendi"><input class="fld" type="time" id="ks" aria-label="Saat" value="${j.sor[0][0]}"><button data-ks="${j.id}">Tamam</button></div>` : `<div class="sec3">${j.sor.map(([s, a]) => `<button data-sec="${j.id}" data-s="${s}"><b>${s}</b><small>${a}</small></button>`).join('')}</div>`) +
    `<div class="alt2"><button data-kendi="${j.id}">${kendi === j.id ? 'Önerilere dön' : 'Başka saat'}</button><button data-sec="${j.id}" data-s="">Haber verme</button></div></div>`;
}
const satir = j => `<button data-yine="${j.id}">${ZIL}<span><b>${esc(j.text)}</b><small>${esc(ne(j))}</small></span></button>`;

// Cevabın altında
const answer0 = answer;
answer = function () {
  answer0(); const scr = $('r').querySelector('.scr'); if (!cur || !scr || scr.querySelector('.sz')) return;
  const all = S.jobs.filter(j => j.thought === cur.id && j.due); if (!all.length || talk(cur.id).length) return;
  scr.querySelector('.did')?.remove(); const a = acik(cur.id), hazir = all.filter(j => j.at !== null);
  scr.insertAdjacentHTML('beforeend', `<div class="sz in">${a.length ? soru(a[0], all.length - a.length + 1, all.length) : ''}${hazir.length ? `<div class="sonuc">${hazir.map(satir).join('')}</div>` : ''}</div>`);
  const q = scr.querySelector('.soru') || scr.querySelector('.sonuc'), A = q.getBoundingClientRect(), B = scr.getBoundingClientRect(), over = Math.min(A.bottom - B.bottom + 24, A.top - B.top - 16); if (over > 0) scr.scrollTop += over; // soru hep görünsün
};
// Yapılacaklar
const lists0 = lists;
lists = function () {
  lists0(); $('is').querySelectorAll('.tx').forEach(b => { const j = S.jobs.find(j => j.id === +b.dataset.job), s = b.querySelector('small'); if (j.due && s) s.textContent = ne(j) });
  const n = acik().length; if (n) $('is').querySelector('h1').insertAdjacentHTML('afterend', `<button class="uy yeni" data-sirala>${ZIL}<span><b>${n} işin saatini seçmedin</b><small>${S.remind ? `Seçmezsen saat ${S.remind} geçerli` : 'Seçmezsen haber vermem'}</small></span>${NEXT}</button>`);
};
let kac = 0;
function sirala() { const a = acik(); if (!a.length) { $('dg').close(); toast('Hepsinin saati belli'); hint('Bitti. Artık her iş kendi saatinde haber verecek.'); return } kac = Math.max(kac, a.length); open('sor', `<h1>Haber saati</h1>${soru(a[0], kac - a.length + 1, kac)}`, 'Sonra') }
// İşi düzelt ve Ayarlar
const job0 = job;
job = function (id) {
  job0(id); const j = S.jobs.find(j => j.id === id), r = $('jd').closest('.row');
  r.insertAdjacentHTML('afterend', `<label for="ja">Haber saati</label><div class="row yeni" style="border-radius:18px;margin-top:10px"><input class="fld" id="ja" type="time" value="${j.at || ''}"><button class="pl" data-noat>Haber verme</button></div>`);
};
const settings0 = settings;
settings = function () {
  settings0(); const h = [...$('dg').querySelectorAll('h2')].find(h => h.textContent === 'Sabah hatırlatması'); h.textContent = 'Saatini seçmediğin işler'; h.nextElementSibling.textContent = 'Önce sana sorarım. Cevaplamazsan bu saatte haber veririm.';
  const r = h.nextElementSibling.nextElementSibling; r.classList.add('yeni'); r.style.cssText = 'margin-top:12px;border-radius:18px';
};

function yenile() { shown = ''; load(); if (dlg === 'sor') sirala() }
document.addEventListener('click', e => {
  const b = e.target.closest('button'); if (!b) return; const d = b.dataset;
  if (d.sec) { kendi = 0; call('jobAt', { id: +d.sec, at: d.s }); yenile(); son() }
  else if (d.kendi) { kendi = kendi === +d.kendi ? 0 : +d.kendi; yenile() }
  else if (d.ks) { const v = $('ks').value; if (!v) return; kendi = 0; call('jobAt', { id: +d.ks, at: v }); yenile(); son() }
  else if (d.yine) { call('jobAt', { id: +d.yine, at: null }); yenile() }
  else if ('sirala' in d) { kac = 0; sirala() }
  else if ('noat' in d) { $('ja').value = ''; $('ja').dataset.yok = 1 }
}, true);
document.addEventListener('click', e => { const b = e.target.closest('[data-save]'); if (b && $('ja')) call('jobAt', { id: +b.dataset.save, at: $('ja').value || ($('ja').dataset.yok ? '' : null) }) }, true);
function son() { if (sahne === 'a' && dlg !== 'sor') hint(acik(9).length ? 'Kaydedildi, sırada diğer iş var.' : 'Hepsinin saati ayrı. Şimdi üstten Bildirimler’e bak.') }

// Kilit ekranı: yarını saat saat oynatır
let an = 0, kuyruk = [], ekran = [];
const dk = s => +s.slice(0, 2) * 60 + +s.slice(3), yaz2 = n => `${String(Math.floor(n / 60)).padStart(2, '0')}:${String(n % 60).padStart(2, '0')}`;
function kilit() {
  $('st2').textContent = yaz2(an); $('nl').innerHTML = ekran.map(x => `<div class="bl yeni"><p class="ad">${LOGO}BrainDump · ${x.s}</p><b>${esc(x.j.text)}</b><small>${esc(x.j.id === 20 ? 'Randevun 15:00’te' : 'Bugün için yazmıştın')}</small><div><button data-bitti="${x.j.id}">Bitti</button><button data-ert="${x.j.id}">1 saat sonra</button><button data-ak="${x.j.id}">Yarın</button></div></div>`).join('') || '<p class="bos">Bildirim yok</p>';
  $('ile').disabled = !kuyruk.length; $('ile').textContent = kuyruk.length ? 'Saati ilerlet' : 'Bugünlük bu kadar';
}
$('ile').onclick = () => { an = kuyruk[0].n; while (kuyruk[0]?.n === an) { const x = kuyruk.shift(); ekran.unshift({ j: x.j, s: yaz2(an) }) } kilit(); hint('Yalnızca o saatin işi geldi. Düğmelerini dene.') };
$('nl').onclick = e => {
  const b = e.target.closest('button'); if (!b) return; const i = +(b.dataset.bitti || b.dataset.ert || b.dataset.ak), x = ekran.find(x => x.j.id === i); ekran = ekran.filter(y => y !== x);
  if (b.dataset.bitti) { call('jobDone', { id: i, done: true }); hint('Uygulamayı açmadan işi bitirdin.') }
  else if (b.dataset.ert) { kuyruk.push({ n: an + 60, j: x.j }); kuyruk.sort((a, b) => a.n - b.n); hint(`${yaz2(an + 60)} olunca yeniden gelecek. Saati ilerlet.`) }
  else hint('Yarın aynı saatte yeniden gelecek.');
  kilit();
};

function scene(k) {
  sahne = k; if ($('dg').open) $('dg').close(); [...$('pick').children].forEach(b => b.setAttribute('aria-pressed', b.dataset.k === k));
  const eski = Object.fromEntries(D.jobs.map(j => [j.id, j.at])); kur(); kendi = kac = 0; D.draft = ''; $('kl').hidden = k !== 'b'; cur = null; shown = '';
  if (k === 'b') { D.jobs.forEach(j => { if (eski[j.id]) j.at = eski[j.id] }); const y = D.jobs.filter(j => j.due === gun(1) && eski[j.id] !== ''); y.forEach(j => { j.at ||= j.sor[0][0] }); kuyruk = y.map(j => ({ n: dk(j.at), j })).sort((a, b) => a.n - b.n); ekran = []; an = kuyruk.length ? Math.min(540, kuyruk[0].n - 1) : 540; $('gn').textContent = 'Yarın, ' + new Date(Date.now() + 864e5).toLocaleDateString('tr', { day: 'numeric', month: 'long', weekday: 'long' }) }
  load(); blank();
  if (k === 'a') { cur = { id: 9, text: T1, top: 99 }; $('w').hidden = true; $('r').hidden = false; shown = ''; answer(); show('yaz', 1); hint('Yazdığından üç iş çıktı. Her biri için saat seç.') }
  else if (k === 'b') { show('yaz', 1); kilit(); hint(kuyruk.length ? 'Sabah toplu bildirim yok. Saati ilerlet.' : 'Yarın için haber istememiştin, bildirim gelmez.') }
  else { show('is', 1); hint('Soruları geçersen burada bekler. Üstteki karta dokun.') }
}
$('pick').onclick = e => { const b = e.target.closest('button'); if (b) scene(b.dataset.k) };
document.documentElement.style.setProperty('--ust', $('app').getBoundingClientRect().top + 'px');
scene('a');
