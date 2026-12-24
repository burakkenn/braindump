'use strict';
// Veri ve ağ işleri Kotlin tarafında. Buradan Native.call ile istenir, haberler onNative ile gelir.
const $ = i => document.getElementById(i), st = $('stage'), M = document.querySelector('main');
const esc = s => String(s).replace(/[&<>"']/g, c => '&#' + c.charCodeAt(0) + ';'), low = s => s.toLocaleLowerCase('tr');
const call = (n, o) => { const r = JSON.parse(Native.call(n, JSON.stringify(o || {}))); if (r.error) throw Error(r.error); return r };
const calm = matchMedia('(prefers-reduced-motion:reduce)').matches;

const I = { yaz: 'M4 20l1-4L16 5l3 3L8 19z', is: 'M4 6.5l1.5 1.5L8 5.5M4 16.5l1.5 1.5L8 15.5M12 7h8M12 17h8', on: 'M9 18h6M10 21h4M8.5 15C6.5 13.5 5.5 11.8 5.5 9.5a6.5 6.5 0 0 1 13 0c0 2.3-1 4-3 5.5z', du: 'M5 5h14M5 12h14M5 19h9' };
const ic = k => `<svg viewBox="0 0 24 24" aria-hidden="true"><path d="${I[k]}"/></svg>`;
const TICK = '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M4 12l5 5L20 6"/></svg>';
const NEXT = '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M9 5l7 7-7 7"/></svg>';
const BELL = '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M6 16.5V11a6 6 0 0 1 12 0v5.5l1.5 2h-15zM10 21h4"/></svg>';
const TABS = [['yaz', 'Yaz'], ['is', 'Yapılacaklar'], ['on', 'Öneriler'], ['du', 'Düşünceler']];

let S, tab = 'yaz', cur = null, asked = null, was = {}, found = null, sync = 0, tt, shown = '', dlg = '', dlgId = 0, loginError = '', limit = 200;

// Tarihler
const day = d => new Date(d.getFullYear(), d.getMonth(), d.getDate());
const iso = d => `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
function when(at) {
  const d = new Date(at), n = Math.round((day(new Date()) - day(d)) / 864e5);
  return n === 0 ? 'Bugün' : n === 1 ? 'Dün' : d.toLocaleDateString('tr', { day: 'numeric', month: 'long', ...(d.getFullYear() !== new Date().getFullYear() && { year: 'numeric' }) });
}
function due(s) {
  const d = new Date(s + 'T00:00'), n = Math.round((d - day(new Date())) / 864e5), t = d.toLocaleDateString('tr', { day: 'numeric', month: 'long', weekday: 'long', ...(d.getFullYear() !== new Date().getFullYear() && { year: 'numeric' }) });
  return n < 0 ? 'Günü geçti, ' + t : n === 0 ? 'Bugün' : n === 1 ? 'Yarın' : t;
}
function range(w) {
  const a = new Date(w.from + 'T00:00'), b = new Date(w.to + 'T00:00'), f = d => d.toLocaleDateString('tr', { day: 'numeric', month: 'long' });
  return (a.getMonth() === b.getMonth() ? a.getDate() : f(a)) + ' – ' + f(b);
}
function age(at) { const n = Math.round((day(new Date()) - day(new Date(at))) / 864e5); return n < 7 ? `${Math.max(1, n)} gündür listede` : `${Math.floor(n / 7)} haftadır listede` }
const WAIT = { OFFLINE: ['Kaydettim.', 'İnternete ulaşamadım. ChatGPT bağlantı gelince okuyacak.'], QUOTA: ['Kaydettim.', 'ChatGPT kullanım sınırın dolmuş. Açılınca okuyacak.'], LOGIN: ['Kaydettim.', 'ChatGPT’ye bağlanınca okunacak.'], '': ['Kaydettim.', 'ChatGPT birazdan okuyacak.'] };

// Sayfalar
function nav() {
  const n = { is: S.jobs.filter(j => !j.done).length, on: S.suggestions.length, du: S.thoughts.length }, fresh = S.suggestions.filter(s => !s.seen).length + (S.week && !S.week.seen ? 1 : 0);
  $('nav').innerHTML = TABS.map(([k, l]) => `<button data-tab="${k}" aria-label="${l}" ${k === tab ? 'aria-current="page"' : ''}>${ic(k)}<span>${l}</span>${k === 'on' && fresh ? `<em>${fresh}</em>` : ''}</button>`).join('');
  $('tiles').innerHTML = TABS.slice(1).map(([k, l]) => `<button data-tab="${k}" style="--c:var(--${{ is: 'is', on: 'oc', du: 'dc' }[k]})"><b>${n[k]}</b>${l}${k === 'on' && fresh ? '<em>yeni</em>' : ''}</button>`).join('');
  TABS.slice(1).forEach(([k], i) => { if (was[k] !== undefined && was[k] !== n[k] && !calm) $('tiles').children[i].firstChild.animate([{ transform: 'scale(1.28)' }, { transform: 'none' }], { duration: 420, easing: 'cubic-bezier(.23,1,.32,1)' }) });
  was = n;
}
function mark(k) {
  tab = k; st.dataset.t = k;
  if (k === 'on' && (S.suggestions.some(s => !s.seen) || (S.week && !S.week.seen))) { call('seen'); S.suggestions.forEach(s => s.seen = true); if (S.week) S.week.seen = true }
  TABS.forEach(([x]) => { $(x).classList.toggle('on', x === k); $(x).inert = x !== k });
  $('nav').inert = k === 'yaz'; nav();
}
function show(k, now) {
  if (k !== 'yaz') $('tx').blur();
  mark(k); clearTimeout(sync); sync = setTimeout(() => { sync = 0; follow() }, 900);
  M.scrollTo({ left: TABS.findIndex(t => t[0] === k) * M.clientWidth, behavior: now || calm ? 'instant' : 'smooth' });
}
function follow() {
  const x = M.scrollLeft / (M.clientWidth || 1);
  st.style.setProperty('--x', x.toFixed(4)); st.style.setProperty('--p', Math.min(1, x).toFixed(4));
  TABS.forEach(([k], i) => $(k).style.setProperty('--d', (i - x).toFixed(3)));
  const k = TABS[Math.min(3, Math.round(x))][0];
  if (!sync && k !== tab) { document.activeElement?.blur?.(); mark(k) }
}
M.addEventListener('scroll', follow, { passive: true });
M.addEventListener('scrollend', () => { clearTimeout(sync); sync = 0; follow() });
M.addEventListener('pointerdown', () => { clearTimeout(sync); sync = 0 });
let mw = 0; new ResizeObserver(() => { if (M.clientWidth !== mw) { mw = M.clientWidth; if (S) show(tab, 1) } }).observe(M);

function lists() {
  const n = unset().length, late = S.remind && unset().some(j => gone(j, S.remind));
  $('is').innerHTML = '<h1>Yapılacaklar</h1>' + (n ? `<button class="wk ask" data-line>${BELL}<span><b>${n} işin saatini seçmedin</b><small>${!S.remind || (late && n === 1) ? 'Seçmezsen haber vermem' : late ? 'Bugünkü için saat seçmezsen haber vermem' : `Seçmezsen saat ${S.remind} geçerli`}</small></span>${NEXT}</button>` : '') + ([['Tarihi olanlar', j => j.due], ['Tarihi olmayanlar', j => !j.due]].map(([n, f]) => {
    const a = S.jobs.filter(f);
    return a.length ? `<h2>${n}</h2><ul>${a.map(j => `<li class="${j.done ? 'done' : ''}"><button class="ck" data-ck="${j.id}" role="checkbox" aria-checked="${j.done}" aria-label="${esc(j.text)}"><i>${TICK}</i></button><button class="tx" data-job="${j.id}"><b>${esc(j.text)}</b>${j.due ? `<small>${esc(plan(j))}</small>` : ''}</button></li>`).join('')}</ul>` : '';
  }).join('') || '<p class="none">Şu an iş yok. Yazdıklarında yapılacak bir şey geçerse buraya eklenir.</p>');
  $('on').innerHTML = '<h1>Öneriler</h1>' + (S.week ? `<button class="wk" data-week><span><b>Haftalık özetin hazır</b><small>${range(S.week)}</small></span>${NEXT}</button>` : '') + (S.suggestions.map(o => `<div class="sg"><p>${esc(o.text)}</p><p class="sub">${esc(o.reason)}</p><div class="ac"><button data-add="${o.id}">Yapılacaklara ekle</button><button class="no" data-no="${o.id}">Gerek yok</button></div></div>`).join('') || '<p class="none">Yeni öneri yok. Yazdıkça burada birikir.</p>');
  find(); nav();
}
function item(t) {
  const w = t.state === 'pending' ? 'Okunmayı bekliyor' : t.state === 'failed' ? 'ChatGPT okuyamadı' : '';
  return `<button class="th" data-th="${t.id}">${esc(t.text)}<small>${esc(when(t.at))}</small>${w ? `<small class="w">${w}</small>` : ''}</button>`;
}
function find() {
  const raw = $('q').value.trim(), v = low(raw), a = S.thoughts.filter(t => !v || v.split(/\s+/).every(w => low(t.text).includes(w)));
  let h = a.slice(0, limit).map(item).join('') + (a.length > limit ? '<button class="more" data-older>Daha eskileri göster</button>' : '') || `<p class="none">${v ? 'Bu kelimeleri içeren bir düşünce yok.' : 'Yazdığın düşünceler burada birikir.'}</p>`;
  if (v && S.thoughts.length) {
    const f = found && found.q === raw ? found : null;
    if (!f) h += '<button class="more" data-mean>Anlamına göre ara</button>';
    else if (f.busy) h += '<p class="none wait">ChatGPT arıyor…</p>';
    else if (f.error) h += `<p class="none">${esc(f.error)}</p><button class="more" data-mean>Yeniden dene</button>`;
    else { const b = f.ids.map(i => S.thoughts.find(t => t.id === i)).filter(t => t && !a.includes(t)); h += `<h2>Anlamca yakın olanlar</h2>` + (b.map(item).join('') || '<p class="none">Başka bir şey bulamadım.</p>') }
  }
  $('tl').innerHTML = h;
}

// Yazma
/** Soru gibi mi? Telefonda soru işareti çoğu zaman yazılmaz; soru ekiyle ya da soru sözüyle bitene de bakar. */
function question(s) {
  const v = low(s.trim()); if (/\?["”’)\s]*$/.test(v)) return true;
  const w = v.match(/\p{L}+/gu) || [], e = w.at(-1) || '';
  return w.length > 1 && (/^m[ıiuü](y[dm][ıiuü]m?|y[ıiuü]m|s[ıiuü]n)?$/.test(e) || /^(neydi|nerede|neredeydi|kimdi|hangisi|hangisiydi|nasıldı|ne zamandı)$/.test(e) || /(^|\s)(ne zaman|hangi|neydi|neredeydi|kimdi|hangisiydi)(?=\s.*(tim|tım|tum|tüm|dim|dım|dum|düm)$)/.test(v));
}
function size() {
  const v = $('tx').value; $('ask').hidden = !question(v);
  st.style.setProperty('--fs', (v.length > 70 ? 23 : v.length > 26 ? 28 : 35) + 'px'); $('go').disabled = !v.trim();
}
function hello() { const h = new Date().getHours(); $('hi').textContent = h < 5 ? 'İyi geceler' : h < 12 ? 'Günaydın' : h < 18 ? 'İyi günler' : 'İyi akşamlar' }
function blank() { cur = asked = null; own = 0; shown = ''; $('r').hidden = true; $('w').hidden = false; $('tx').value = S.draft || ''; hello(); size() }
function send(s) {
  if (s.length > 20000) { toast('Bu çok uzun. İki parçaya bölüp gönder.'); return }
  let r; const top = Math.max(0, ...S.suggestions.map(o => o.id));
  try { r = call('send', { text: s }) } catch (e) { toast('Kaydedemedim, yazın duruyor. Yeniden dene.'); return }
  cur = { id: r.id, text: s, top }; $('tx').blur(); $('tx').value = ''; $('w').hidden = true; $('r').hidden = false; load();
}
// Soru: cevap yazılmış düşüncelerden gelir, soru düşünce olarak kaydedilmez
function askIt(s) {
  if (s.length > 2000) { toast('Bu soru çok uzun, kısaltıp yeniden sor.'); return }
  asked = { id: Date.now(), q: s }; shown = ''; $('tx').blur(); $('w').hidden = true; $('r').hidden = false;
  try { call('ask', { id: asked.id, text: s }) } catch (e) { asked.error = 'Soramadım, yeniden dene.' }
  told();
}
function told() {
  const a = asked; if (!a) return;
  const from = (a.ids || []).map(i => S.thoughts.find(t => t.id === i)).filter(Boolean), key = [a.id, a.text, a.error, S.signedIn, ...from.map(t => t.id)].join(); if (key === shown) return; shown = key;
  const q = `<p class="said">${esc(a.q)}</p>`;
  if (a.error) $('r').innerHTML = `<div class="scr">${q}<p class="ans in" role="status">${esc(a.error)}</p>${S.signedIn ? '<button class="more" data-again>Yeniden dene</button>' : '<button class="more" data-login>ChatGPT’ye bağlan</button>'}</div><div class="foot"><button class="go" id="new">Yazıma dön</button></div>`;
  else if (a.text === undefined) $('r').innerHTML = q + '<p class="ans wait" role="status">Yazdıklarına bakıyorum…</p>';
  else $('r').innerHTML = `<div class="scr">${q}<p class="ans in" role="status">${esc(a.text)}</p>${from.length ? `<div class="did src in">${from.map(t => `<button data-th="${t.id}"><span><b>${esc(t.text)}</b><small>${esc(when(t.at))}</small></span>${NEXT}</button>`).join('')}</div>` : ''}</div><div class="foot in"><button class="go" id="new">Yeni düşünce</button></div>`;
}
// Haber saatleri
let own = 0, total = 0, slot = ''; // own: "Başka saat" yazılan iş
const clock = () => { const d = new Date(); return `${String(d.getHours()).padStart(2, '0')}:${String(d.getMinutes()).padStart(2, '0')}` };
const gone = (j, t) => j.due < iso(new Date()) || (j.due === iso(new Date()) && t <= clock());
/** Günü belli ve gelmemiş, saati henüz sorulan işler. th verilirse yalnızca o düşünceninkiler. */
const unset = th => S.jobs.filter(j => j.due && !j.done && j.remind === null && j.due >= iso(new Date()) && (!th || j.thought === th));
const plan = j => due(j.due) + (j.remind ? ' · ' + j.remind : j.remind === '' ? ' · haber yok' : '');
/** ChatGPT'nin önerdiği saatler; eksikse ya da geçmişse olağan saatlerle üçe tamamlanır. */
function times(j) { const a = j.times.filter(t => !gone(j, t[0])); for (const t of [['09:00', 'sabah'], ['12:30', 'öğlen'], ['18:00', 'akşamüstü'], ['20:30', 'akşam']]) if (a.length < 3 && !gone(j, t[0]) && !a.some(x => x[0] === t[0])) a.push(t); return a }
function when3(j, i, n) {
  const a = times(j), hand = own === j.id || !a.length;
  return `<div class="soru" data-soru="${j.id}"><p class="kim"><span>${esc(j.text)} · ${esc(due(j.due))}</span>${n > 1 ? `<span>${i}/${n}</span>` : ''}</p><h3>Ne zaman haber vereyim?</h3>` +
    (hand ? `<div class="kendi"><input class="fld" type="time" id="ks" aria-label="Haber saati" value="${a[0]?.[0] || ''}"><button data-own="${j.id}">Tamam</button></div>` : `<div class="sec3">${a.map(([t, why]) => `<button data-pick="${j.id}" data-t="${t}"><b>${t}</b><small>${esc(why)}</small></button>`).join('')}</div>`) +
    `<div class="alt2">${a.length ? `<button data-hand="${j.id}">${hand ? 'Önerilere dön' : 'Başka saat'}</button>` : ''}<button data-pick="${j.id}" data-t="">Haber verme</button></div></div>`;
}
/** Cevabın altındaki soru. İşler tek tek sorulur; konuşma sürerken seçilenler listelenmez. */
function slots(fresh) {
  const box = $('r').querySelector('.sz'); if (!box) return;
  const m = talk(cur.id).length, all = S.jobs.filter(j => j.thought === cur.id && j.due), a = unset(cur.id), set = m ? [] : all.filter(j => !a.includes(j));
  const key = JSON.stringify([own, a, set, clock().slice(0, 2)]); if (!fresh && key === slot) return;
  if (box.contains(document.activeElement) && document.activeElement.id === 'ks' && own === a[0]?.id && !fresh) return; // saat yazılırken alan yenilenmez
  slot = key;
  if (!a.length && !set.length) { box.innerHTML = ''; return }
  box.innerHTML = (a.length ? when3(a[0], set.length + 1, set.length + a.length) : '') + (set.length ? `<div class="did sonuc">${set.map(j => `<button data-job="${j.id}">${BELL}<span><b>${esc(j.text)}</b><small>${esc(plan(j))}</small></span></button>`).join('')}</div>` : '');
  if (m && fresh) return;
  const s = box.closest('.scr'), q = (box.querySelector('.soru') || box).getBoundingClientRect(), v = s.getBoundingClientRect(), over = Math.min(q.bottom - v.bottom + 24, q.top - v.top - 16); if (over > 0) s.scrollTop += over; // soru hep görünsün
}
/** Yapılacaklar'daki karttan: seçilmeyenleri sırayla sorar. */
function line() {
  const a = unset(); if (!a.length) { $('dg').close(); toast('Hepsinin saati belli'); return }
  total = Math.max(total, a.length); open('sor', `<h1>Haber saati</h1>${when3(a[0], total - a.length + 1, total)}`, 'Sonra');
}
function remindAt(id, t) {
  const j = S.jobs.find(j => j.id === id); if (!j) return;
  if (t && gone(j, t)) { document.activeElement?.blur(); if (dlg === 'sor') $('dg').close(); toast('Bu saat geçti, daha ileri bir saat seç.'); return }
  own = 0; call('jobRemind', { id, remind: t }); if (t) call('notify'); load(); if (dlg === 'sor') line();
}
// Karşılıklar
const talk = id => S.talk.filter(m => m.thought === id);
/** Son karşılık henüz cevaplanmadıysa ne olduğunu söyler. */
const later = m => m.state === 'failed' ? `<p class="sub">ChatGPT bunu okuyamadı.</p><button class="more" data-rretry="${m.id}">Yeniden dene</button>` : S.busy ? '' : `<p class="sub">${(WAIT[S.wait] || WAIT[''])[1]}</p>`;
const field = id => `<textarea rows="1" data-ry="${id}" aria-label="Karşılık yaz" placeholder="Karşılık yaz">\n${esc(S.half[id] || '')}</textarea>`;
/** Ekran yenilenirken yazılmakta olan karşılığın imleci yerinde kalır. */
function keep(box, draw) {
  const a = document.activeElement, on = box.contains(a) && 'ry' in a.dataset && [a.dataset.ry, a.selectionStart, a.selectionEnd];
  draw(); const x = on && box.querySelector(`[data-ry="${on[0]}"]`); if (x) { x.focus({ preventScroll: true }); x.setSelectionRange(on[1], on[2]) }
}
function say(id) {
  const x = document.querySelector(`${dlg === 'th' ? '#dg' : '#r'} [data-ry="${id}"]`), s = x.value.trim(); if (!s) return;
  if (s.length > 20000) { x.blur(); toast('Bu çok uzun. İki parçaya bölüp gönder.'); return }
  try { call('reply', { id, text: s }) } catch (e) { x.blur(); $('dg').open && $('dg').close(); toast('Kaydedemedim, yazın duruyor. Yeniden dene.'); return }
  x.blur(); load();
}
/** Gönderilen düşüncenin durumunu gösterir. Aynı durum ikinci kez çizilmez, ekran titremez. */
function answer() {
  if (!cur) return;
  const t = S.thoughts.find(t => t.id === cur.id); if (!t) { blank(); return }
  const m = talk(t.id), key = [t.state, S.busy, S.wait, ...m.map(x => x.id + x.state)].join(); if (key === shown) { slots(); return } shown = key;
  const said = `<p class="said">${esc(cur.text)}</p>`;
  if (t.state === 'pending' && S.busy) { $('r').innerHTML = said + '<p class="ans wait" role="status">ChatGPT okuyor…</p>'; return }
  let head, did = [], extra = '';
  if (t.state === 'done') {
    head = t.reply || 'Tamam, aldım.';
    const mine = S.jobs.filter(j => j.thought === t.id); mine.filter(j => !j.due).forEach(j => did.push(['tab="is"', 'is', 'Yapılacaklara ekledim', j.text])); // günü belli olanlar saat sorusunun altında durur
    S.links.filter(l => l.a === t.id).slice(0, 1).forEach(l => did.push([`th="${t.id}"`, 'du', 'Eski bir düşüncenle bağ kurdum', l.reason]));
    S.suggestions.filter(o => o.id > cur.top).slice(0, 1).forEach(o => did.push(['tab="on"', 'on', 'Bir önerim var', o.text]));
    if (m.length) {
      const N = { fix: 'İşi düzelttim', add: 'Yapılacaklara ekledim', del: 'İşi kaldırdım' };
      did = m.at(-1).did.map(d => ['tab="is"', 'is', N[d.k] || '', d.text + (d.due ? ' · ' + due(d.due) : '')]);
    } else if (!did.length && !mine.length) did.push(['tab="du"', 'du', 'Düşüncelerine kaydettim', 'Yapılacak bir iş görmedim.']);
  } else if (t.state === 'failed') { head = 'Kaydettim ama ChatGPT okuyamadı.'; extra = `<button class="more" data-retry="${t.id}">Yeniden dene</button>` }
  else { const w = WAIT[S.wait] || WAIT['']; head = w[0]; extra = `<p class="sub" style="margin-top:12px">${w[1]}</p>` + (S.wait === 'LOGIN' ? '<button class="more" data-login>ChatGPT’ye bağlan</button>' : '') }
  const end = m.at(-1), chat = m.map(x => `<p class="me">${esc(x.me)}</p>` + (x.ai ? `<p class="${x === end ? 'ans in' : 'old'}"${x === end ? ' role="status"' : ''}>${esc(x.ai)}</p>` : x.state === 'pending' && S.busy ? '<p class="ans wait" role="status">ChatGPT okuyor…</p>' : later(x))).join('');
  const foot = t.state === 'done' ? `<div class="foot rp${m.length ? '' : ' in'}">${field(t.id)}<button class="go"></button></div>` : '<div class="foot in"><button class="go" id="new">Yeni düşünce</button></div>';
  keep($('r'), () => { $('r').innerHTML = `<div class="scr">${said}<p class="${m.length ? 'old' : 'ans in'}"${m.length ? '' : ' role="status"'}>${esc(head)}</p>${chat}${did.length ? `<div class="did in">${did.map(d => `<button data-${d[0]}>${d[1] && ic(d[1])}<span><b>${d[2]}</b><small>${esc(d[3])}</small></span></button>`).join('')}</div>` : ''}${t.state === 'done' ? '<div class="sz in"></div>' : ''}${extra}</div>${foot}`; button() });
  if (m.length) { const s = $('r').querySelector('.scr'), l = [...s.querySelectorAll('.me')].at(-1); s.scrollTop = l.offsetTop - s.offsetTop - 14 } // son karşılık üstte, cevabı altında
  $('r').querySelectorAll('.scr>.did button').forEach((b, i) => b.querySelector('svg').style.color = `var(--${{ is: 'is', on: 'oc', du: 'dc' }[did[i][1]]})`);
  slots(1);
}
/** Karşılık alanının yanındaki tek düğme: yazı varsa gönderir, yoksa yeni düşünceye geçer. */
function button() {
  const x = $('r').querySelector('[data-ry]'); if (!x) return; const b = x.nextElementSibling, full = !!x.value.trim();
  b.id = full ? '' : 'new'; b.textContent = full ? 'Gönder' : 'Yeni düşünce'; if (full) b.dataset.say = x.dataset.ry; else delete b.dataset.say;
}
function load() {
  S = call('state'); $('note').hidden = S.signedIn; $('note').querySelector('b').textContent = S.wasSignedIn ? 'ChatGPT’ye yeniden bağlan' : 'ChatGPT’ye bağlan';
  const old = 30 * 864e5, first = S.thoughts.length ? S.thoughts[S.thoughts.length - 1].at : Date.now();
  $('gear').classList.toggle('due', !!S.update || Date.now() - (S.backupAt || first) > old);
  if (!cur && !asked && $('tx').value !== S.draft) { $('tx').value = S.draft; size() } // widget kutusunda yazılan buraya da gelir
  lists(); answer(); told();
  if (dlg === 'th' && sheet(dlgId) !== seen) keep($('dg'), () => thought(dlgId));
}

// Bildirim çubuğu ve pencereler
function toast(s, undo) {
  clearTimeout(tt); const b = $('toast'); b.innerHTML = `<span>${esc(s)}</span>${undo ? '<button>Geri al</button>' : ''}`; b.classList.add('on');
  if (undo) b.lastChild.onclick = () => { undo(); load(); b.classList.remove('on') };
  tt = setTimeout(() => b.classList.remove('on'), undo ? 5000 : 3200);
}
/** Kaydedilmemiş yazı varken güncelleme uygulamayı kapatmasın. */
let dirty = false; const unsaved = v => { if (v !== dirty) { dirty = v; call('dirty', { on: v }) } };
$('dg').addEventListener('input', e => { if (!('ry' in e.target.dataset)) unsaved(true) });
function open(kind, html, shut = 'Kapat') {
  unsaved(false);
  const was0 = dlg; dlg = kind; $('dg').innerHTML = `<div tabindex="-1" autofocus>${html}</div><button class="shut${kind === 'job' || kind === 'hak' ? ' lt' : ''}" data-shut>${shut}</button>`;
  if (!$('dg').open) $('dg').showModal();
  if (kind !== was0) $('dg').scrollTop = 0;
}
$('dg').addEventListener('close', () => { if (dlg === 'sor') { own = 0; slots() } dlg = ''; unsaved(false) });
let seen = ''; // açık pencerede gösterilen konuşmanın hâli
const sheet = id => [S.busy, S.wait, ...talk(id).map(m => m.id + m.state), S.thoughts.find(t => t.id === id)?.state].join();
function thought(id) {
  const t = S.thoughts.find(t => t.id === id); if (!t) return;
  const j = S.jobs.filter(j => j.thought === id), l = S.links.filter(l => l.a === id || l.b === id).map(l => [S.thoughts.find(t => t.id === (l.a === id ? l.b : l.a)), l.reason]).filter(x => x[0]);
  const same = dlg === 'th' && dlgId === id, m = talk(id), new0 = same && m.length && sheet(id) !== seen; dlgId = id; seen = sheet(id); if (!same && dlg === 'th') dlg = '';
  open('th', `<p class="big">${esc(t.text)}</p><p class="sub" style="margin-top:8px">${esc(when(t.at))}</p>` +
    (t.reply ? `<h2>ChatGPT</h2><p>${esc(t.reply)}</p>` : '') +
    m.map(x => `<p class="me">${esc(x.me)}</p>` + (x.ai ? `<p>${esc(x.ai)}</p>` : x.state === 'pending' && S.busy ? '<p class="wait" role="status">ChatGPT okuyor…</p>' : later(x))).join('') +
    (t.state === 'done' ? `<div class="rq">${field(id)}<button class="go" data-say="${id}" ${(S.half[id] || '').trim() ? '' : 'disabled'}>Gönder</button></div>` : '') +
    (t.state !== 'done' ? `<p class="sub" style="margin-top:14px">${t.state === 'failed' ? 'ChatGPT bunu okuyamadı.' : 'ChatGPT henüz okumadı.'}</p>${t.state === 'failed' ? `<button class="more" data-retry="${id}">Yeniden dene</button>` : ''}` : '') +
    (j.length ? `<h2>Bundan çıkan işler</h2>${j.map(j => `<button class="lk" data-job="${j.id}"><span>${esc(j.text)}</span></button>`).join('')}` : '') +
    (l.length ? `<h2>Bağlı düşünceler</h2>${l.map(([o, r]) => `<button class="lk" data-th="${o.id}"><span>${esc(o.text)}<small>${esc(r)}</small></span></button>`).join('')}` : '') +
    `<div class="ac"><button class="del" data-del="${id}">Düşünceyi sil</button></div>`);
  if (new0) $('dg').querySelector('.rq').scrollIntoView({ block: 'center' });
}
function week() {
  const w = S.week; if (!w) return; const top = Math.max(1, ...w.topics.map(t => t.n)), late = w.late.map(i => S.jobs.find(j => j.id === i && !j.done)).filter(Boolean);
  open('week', `<h1>Haftalık özet</h1><p class="sub" style="margin-top:4px">${range(w)}, ${w.n} düşünce</p><p class="big" style="margin-top:16px">${esc(w.text)}</p>` +
    (w.topics.length ? `<h2>En çok bunları düşündün</h2><div class="top3">${w.topics.map(t => `<div><b>${esc(t.name)}<em>${t.n} düşünce</em></b><i style="width:${Math.round(t.n / top * 100)}%"></i></div>`).join('')}</div>` : '') +
    (late.length ? `<h2>${late.length > 1 ? 'Ertelenen işler' : 'Ertelenen iş'}</h2>${late.map(j => `<button class="lk" data-job="${j.id}"><span>${esc(j.text)}<small>${age(j.at)}</small></span></button>`).join('')}` : '') +
    (w.next ? `<h2>Bu hafta için</h2><p>${esc(w.next)}</p>` : ''));
}
function job(id) {
  const j = S.jobs.find(j => j.id === id); if (!j) return;
  open('job', `<h1>İşi düzelt</h1><label for="jt">İş</label><textarea class="fld" id="jt" rows="2">${esc(j.text)}</textarea><label for="jd">Tarih</label><div class="row"><input class="fld" id="jd" type="date" value="${j.due || ''}"><button class="pl" data-nodate>Kaldır</button></div><div id="jr" ${j.due ? '' : 'hidden'}><label for="ja">Haber saati</label><div class="row"><input class="fld" id="ja" type="time" value="${j.remind || ''}"><button class="pl" data-noat>Haber verme</button></div><p class="hint" id="jh">${j.remind === '' ? 'Bu iş için haber vermem.' : j.remind ? '' : S.remind ? `Seçmezsen saat ${S.remind} geçerli.` : 'Seçmezsen haber vermem.'}</p></div>` +
    (S.thoughts.some(t => t.id === j.thought) ? `<button class="lk" style="margin-top:18px" data-th="${j.thought}"><span>Bu işin çıktığı düşünceyi aç</span></button>` : '') +
    `<div class="ac"><button data-save="${id}">Kaydet</button><button class="del" data-jdel="${id}">İşi sil</button></div>`, 'Vazgeç');
}
const LEVEL = { low: 'Düşük', medium: 'Orta', high: 'Yüksek' }, HINT = { astra: 'En güçlüsü, kotayı en çok harcayan', sol: 'Bu iş için önerim', terra: 'Sol’dan daha az harcar', luna: 'En az harcayan, basit işler için' };
function model() {
  const c = S.models.find(m => m.id === S.model);
  open('model', `<h1>Model</h1>` + (c ? `<div role="radiogroup" aria-label="Model" style="margin-top:12px">${S.models.map(m => `<button class="op" role="radio" aria-checked="${m === c}" data-model="${esc(m.id)}"><i></i><span>${esc(m.name)}${HINT[m.family] ? `<small>${HINT[m.family]}</small>` : ''}</span></button>`).join('')}</div>` +
    (c.levels.length ? `<h2>Ne kadar düşünsün?</h2><div class="seg" role="radiogroup" aria-label="Ne kadar düşünsün?">${c.levels.map(l => `<button role="radio" aria-checked="${l === S.effort}" data-level="${l}">${LEVEL[l]}</button>`).join('')}</div>` +
      (S.effortOff ? '<p class="err" role="alert">Hesabın bu seviyeyi kabul etmedi. Model kendi ayarıyla düşünüyor.</p>' : '<p class="hint">Yüksek daha uzun sürer ve kotandan daha çok yer.</p>') : '')
    : '<p class="none">Modelleri ChatGPT’den alıyorum. İnternetin açık olsun.</p>'), 'Tamam');
}
function settings() {
  const mo = S.models.find(m => m.id === S.model);
  const ai = [['ChatGPT', 'Plus hesabınla çalışır'], ['Claude', 'Sonraki sürümde', 1], ['Ücretsiz modeller', 'Sonraki sürümde', 1]];
  const acc = S.signedIn ? `<p>Bağlısın${S.email ? ': ' + esc(S.email) : ''}</p><div class="ac"><button class="lt" data-logout>Bağlantıyı kes</button></div>`
    : S.waiting ? `<p>Tarayıcıda girişi tamamla, sonra buraya dön.</p><label for="pa">Tarayıcı “siteye ulaşılamıyor” derse üstteki adresi buraya yapıştır. Bu adresi kimseyle paylaşma.</label><input class="fld" id="pa" type="text" autocomplete="off" autocapitalize="none" placeholder="http://127.0.0.1…"><div class="ac"><button data-paste>Adresi kullan</button><button class="lt" data-cancel>Vazgeç</button></div>`
    : `<p>Bağlı değilsin. Yazdıkların kaydedilir ama okunmaz.</p><div class="ac"><button data-login>ChatGPT’ye bağlan</button></div>`;
  open('set', `<h1>Ayarlar</h1><h2>Yapay zekâ</h2><div role="radiogroup" aria-label="Yapay zekâ">${ai.map((o, i) => `<button class="op" role="radio" aria-checked="${!i}" ${o[2] ? 'disabled' : ''}><i></i><span>${o[0]}<small>${o[1]}</small></span></button>`).join('')}</div>` +
    (S.signedIn ? `<h2>Model</h2><button class="lk go2" data-models><span>${mo ? esc(mo.name) : 'Model seç'}${mo && S.effort ? `<small>${S.effortOff ? 'Modelin kendi ayarı' : LEVEL[S.effort] + ' düşünme'}</small>` : ''}</span><svg viewBox="0 0 24 24" aria-hidden="true"><path d="M9 5l7 7-7 7"/></svg></button>` : '') +
    `<h2>Hakkımda</h2><button class="lk go2" data-about><span>ChatGPT seni buradan tanır<small>${S.about ? 'Yazılı, dokunup düzenleyebilirsin' : 'Henüz boş'}</small></span><svg viewBox="0 0 24 24" aria-hidden="true"><path d="M9 5l7 7-7 7"/></svg></button>` +
    `<h2>ChatGPT hesabı</h2>${acc}${loginError ? `<p class="err" role="alert">${esc(loginError)}</p>` : ''}` +
    `<h2>Saatini seçmediğin işler</h2><p class="hint">Önce sana sorarım. Cevaplamazsan günü gelince bu saatte haber veririm.</p><div class="row"><input class="fld" id="rt" type="time" aria-label="Olağan haber saati" value="${S.remind || '09:00'}" ${S.remind ? '' : 'disabled'}><button class="pl" data-remind>${S.remind ? 'Kapat' : 'Aç'}</button></div>` +
    `<h2>Yedek</h2><p>${S.backupAt ? 'Son yedek: ' + esc(when(S.backupAt)) : 'Henüz yedek almadın.'}</p><p class="hint">Dosya şifresizdir, güvendiğin bir yere kaydet.</p><div class="ac"><button class="lt" data-backup>Yedek al</button><button class="lt" data-restore>Yedeği yükle</button></div>` +
    `<h2>Uygulama sürümü</h2>` + (S.update ? `<p>${esc(S.update)} hazır, sende ${esc(S.version)} var</p><p class="hint">Düşüncelerin ve girişin yerinde kalır.</p><div class="ac"><button data-update ${S.updating ? 'disabled' : ''}>${S.updating ? 'Güncelleniyor…' : 'Güncelle'}</button></div>${S.updateError ? `<p class="err" role="alert">${esc(S.updateError)}</p>` : ''}`
      : `<p>${esc(S.version)}${S.latest ? ', en yenisi' : ''}</p><p class="hint">Yeni sürüm çıkınca kendiliğinden kurulur.</p>`));
}

const ASK = `Hafızandaki bilgilere ve ulaşabildiğin eski sohbetlerimize bakarak beni anlatan bir özet yaz. Bunu, beni hiç tanımayan başka bir yapay zekâya vereceğim.
Şu başlıkları kullan: kim olduğum, okul ve iş, hedeflerim, projelerim, ilgi alanlarım, alışkanlıklarım, zorlandığım konular, hayatımdaki önemli kişiler, nasıl konuşulmasını sevdiğim.
Kısa maddeler yaz. Emin olmadıklarının yanına "emin değilim" ekle, bilmediğini uydurma. Eskimiş olabilecek bilgileri belirt. En fazla 1 sayfa olsun.`;
function about() {
  open('hak', `<h1>Hakkımda</h1><p class="hint">ChatGPT her düşünceni bunu bilerek okur. İstediğin zaman değiştirebilir ya da silebilirsin.</p><textarea class="fld" id="ab" rows="9" aria-label="Hakkımda" placeholder="Kendini anlat ya da hazır yazıyı yapıştır.">${esc(S.about || '')}</textarea><p class="err" id="ae" role="alert" hidden></p>` +
    `<button class="lk go2" data-ask><span>Hazır soruyu kopyala<small>ChatGPT’ye yapıştır, seni anlatan yazıyı o hazırlasın.</small></span></button><div class="ac" style="margin-top:6px"><button data-asave>Kaydet</button></div>`, 'Vazgeç');
}

// Dokunmalar
$('w').onsubmit = e => { e.preventDefault(); const s = $('tx').value.trim(); if (s) send(s) };
$('ask').onclick = () => askIt($('tx').value.trim());
$('tx').oninput = () => { S.draft = $('tx').value; call('draft', { text: S.draft }); size() };
document.addEventListener('input', e => {
  const i = e.target.dataset?.ry; if (!i) return;
  S.half[i] = e.target.value; call('half', { id: +i, text: e.target.value }); if (dlg === 'th') $('dg').querySelector('[data-say]').disabled = !e.target.value.trim(); else button();
});
$('q').oninput = () => { limit = 200; find() };
$('q').onkeydown = e => { if (e.key === 'Enter') $('q').blur() };
$('gear').onclick = () => { loginError = ''; settings(); if (S.signedIn) call('models'); call('updateCheck') };
$('dg').onclick = e => { if (e.target === $('dg') && !(dlg === 'hak' && $('ab').value !== (S.about || ''))) $('dg').close() };
$('dg').addEventListener('input', e => { if (e.target.id === 'jd') $('jr').hidden = !e.target.value; if (e.target.id === 'ja') { $('jh').textContent = ''; delete $('ja').dataset.no } });
$('dg').addEventListener('change', e => { if (e.target.id === 'rt' && e.target.value) { call('remind', { time: e.target.value }); load(); settings() } });
function login() { loginError = ''; try { call('login') } catch (e) { loginError = 'Giriş başlatılamadı, yeniden dene.' } load(); settings() }
document.addEventListener('click', e => {
  const b = e.target.closest('button'); if (!b) return; const d = b.dataset, id = k => +d[k];
  if (d.tab) show(d.tab);
  else if (b.id === 'new') { blank(); $('tx').focus() }
  else if ('shut' in d) { if (dlg === 'model') settings(); else $('dg').close() }
  else if ('models' in d) { model(); if (!S.models.length) call('models') }
  else if (d.model) { call('model', { id: d.model }); load(); model() }
  else if (d.level) { call('effort', { level: d.level }); load(); model() }
  else if (d.ck) { const j = S.jobs.find(j => j.id === id('ck')), n = !j.done; call('jobDone', { id: j.id, done: n }); load(); if (n) toast('Bitti', () => call('jobDone', { id: j.id, done: false })) }
  else if ('again' in d) askIt(asked.q);
  else if (d.say) say(id('say'));
  else if (d.rretry) { call('replyRetry', { id: id('rretry') }); load() }
  else if ('week' in d) week();
  else if (d.job) job(id('job'));
  else if (d.th) thought(id('th'));
  else if ('nodate' in d) { $('jd').value = ''; $('jr').hidden = true }
  else if ('noat' in d) { $('ja').value = ''; $('ja').dataset.no = 1; $('jh').textContent = 'Bu iş için haber vermem.'; unsaved(true) }
  else if ('line' in d) { total = own = 0; line() }
  else if (d.pick) remindAt(id('pick'), d.t);
  else if (d.own) { const x = b.previousElementSibling; if (x.value) remindAt(id('own'), x.value); else x.focus() }
  else if (d.hand) { own = own === id('hand') ? 0 : id('hand'); if (dlg === 'sor') line(); else slots() }
  else if (d.save) { const t = $('jt').value.trim(); if (!t) { $('jt').focus(); return } const old = S.jobs.find(j => j.id === id('save')), day = $('jd').value || null, at = $('ja').value || (old?.remind === '' || 'no' in $('ja').dataset ? '' : null), late = day && at && (day !== old?.due || at !== old?.remind) && gone({ due: day }, at);
    call('jobSet', { id: id('save'), text: t, due: day, remind: at }); if (day && at) call('notify'); $('dg').close(); load(); toast(late ? 'Kaydettim ama o saat geçti, haber gelmez' : 'Kaydedildi') }
  else if (d.jdel) { const i = id('jdel'); call('jobDelete', { id: i, deleted: true }); $('dg').close(); load(); toast('İş silindi', () => call('jobDelete', { id: i, deleted: false })) }
  else if (d.del) { const i = id('del'); call('thoughtDelete', { id: i, deleted: true }); $('dg').close(); load(); toast('Düşünce silindi', () => call('thoughtDelete', { id: i, deleted: false })) }
  else if (d.retry) { call('retry', { id: id('retry') }); if ($('dg').open) { $('dg').close(); toast('ChatGPT yeniden okuyor') } load() }
  else if ('older' in d) { limit += 200; find() }
  else if ('mean' in d) { found = { q: $('q').value.trim(), busy: true }; $('q').blur(); call('search', { q: found.q }); find() }
  else if ('about' in d) about();
  else if ('ask' in d) { call('copy', { text: ASK }); b.querySelector('small').textContent = 'Kopyalandı. ChatGPT’de yeni sohbete yapıştır.' }
  else if ('asave' in d) {
    const t = $('ab').value.trim(), err = m => { $('ae').textContent = m; $('ae').hidden = false };
    if (t.length > 10000) { err('Bu çok uzun, bir iki sayfaya kısalt.'); return }
    try { call('about', { text: t }) } catch (e) { err('Kaydedemedim, yeniden dene.'); return }
    load(); settings();
  }
  else if ('login' in d) login();
  else if ('paste' in d) { loginError = call('loginPaste', { url: $('pa').value }).ok ? '' : 'Bu adres bu girişe ait değil. Adresin tamamını kopyala.'; if (loginError) settings(); else b.disabled = true }
  else if ('cancel' in d) { call('loginCancel'); load(); settings() }
  else if ('logout' in d) { call('logout'); load(); settings() }
  else if ('remind' in d) { if (!S.remind) call('notify'); call('remind', { time: S.remind ? '' : '09:00' }); load(); settings() }
  else if ('backup' in d) call('backup');
  else if ('update' in d) call('update');
  else if ('restore' in d) call('restore');
  else if (d.add || d.no) {
    const c = b.closest('.sg'), i = +(d.add || d.no); if (c.dataset.out) return; c.dataset.out = 1;
    const act = () => { call('suggestion', { id: i, state: d.add ? 'accepted' : 'rejected' }); load(); toast(d.add ? 'Yapılacaklara eklendi' : 'Öneri kaldırıldı', () => call('suggestion', { id: i, state: 'open' })) };
    if (calm) act(); else c.animate([{ transform: 'none', opacity: 1 }, { transform: `translateX(${d.add ? 40 : -40}px)`, opacity: 0 }], { duration: 170, easing: 'cubic-bezier(.23,1,.32,1)', fill: 'forwards' }).onfinish = act;
  }
});

// Kotlin'den gelen haberler
window.onNative = (n, o) => {
  if (n === 'changed') load();
  else if (n === 'login') { load(); loginError = o.error || ''; if (loginError) settings(); else { if (dlg === 'set') $('dg').close(); toast('ChatGPT’ye bağlandın') } }
  else if (n === 'models' || n === 'update') { load(); if (dlg === 'model') model(); else if (dlg === 'set' && !dirty && !$('dg').querySelector('input:focus')) settings() }
  else if (n === 'search') { if (found && found.q === o.q) { found = o; find() } }
  else if (n === 'answer') {
    if (!asked || asked.id !== o.id || asked.text !== undefined || asked.error) return;
    Object.assign(asked, o); if (o.text !== undefined && S.draft.trim() === asked.q) { S.draft = ''; call('draft', { text: '' }); $('tx').value = '' } // cevaplanan soru taslakta kalmaz
    told();
  }
  else if (n === 'toast') { load(); if (dlg === 'set') settings(); $('dg').open && $('dg').close(); toast(o.text) }
  else if (n === 'fresh') { if (asked && asked.text === undefined && !asked.error) { load(); return } if (document.activeElement?.dataset?.ry && document.activeElement.value.trim()) return; if ($('dg').open && dlg !== 'set' && dlg !== 'hak' && dlg !== 'model') $('dg').close(); load(); blank(); show('yaz', 1) }
  else if (n === 'tab') { if ($('dg').open) $('dg').close(); if (o.write) blank(); show(o.tab, 1) }
  else if (n === 'insets') { st.style.setProperty('--st', o.top + 'px'); st.style.setProperty('--sb', o.bottom + 'px') }
};
/** Geri tuşu: önce pencereyi kapatır, sonra açılışa döner. Yapacak bir şey yoksa false. */
window.onBack = () => { if ($('dg').open) { $('dg').close(); return true } if (tab !== 'yaz') { show('yaz'); return true } if (cur || asked) { blank(); return true } return false };

load(); blank(); show('yaz', 1);
