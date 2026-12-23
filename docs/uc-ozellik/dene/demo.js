// Üç yeni özelliğin temsilî davranışı, uygulamanın gerçek app.js dosyasının üstüne eklenir.
const hint = s => { $('say').textContent = s }, OK = '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M9 5l7 7-7 7"/></svg>';
const READY = 'Yok, spor salonu değil, yüzme kursunu kastettim.';

// 1. Karşılık verme
const talkHtml = id => (D.talk[id] || []).map(m => m.me ? `<p class="me">${esc(m.me)}</p>` : `<p class="ans in">${esc(m.ai)}</p>`).join('');
const answer0 = answer;
answer = function () {
  answer0(); const f = $('r').querySelector('.foot'); if (!cur || !f || f.classList.contains('rp')) return;
  const t = D.talk[cur.id] || [], scr = $('r').querySelector('.scr');
  if (t.length) {
    scr.querySelector('.ans').className = 'old'; const did = scr.querySelector('.did'); did?.remove();
    scr.insertAdjacentHTML('beforeend', talkHtml(cur.id) + (t.at(-1).me ? '<p class="ans wait" role="status">ChatGPT okuyor…</p>' : cur.fix ? `<div class="did in"><button data-tab="is">${ic('is')}<span><b>İşi düzelttim</b><small>${esc(cur.fix)}</small></span></button></div>` : ''));
    const m = [...scr.querySelectorAll('.me')].at(-1); scr.scrollTop = m.offsetTop - scr.offsetTop - 14; // son karşılık üstte, cevabı altında
  }
  f.className = 'foot rp' + (t.length ? '' : ' in'); f.innerHTML = `<textarea id="rt2" class="yeni" rows="1" aria-label="Karşılık yaz" placeholder="Karşılık yaz"></textarea><button class="go" id="new">Yeni düşünce</button>`;
  const x = $('rt2'), b = f.lastChild; if (cur.ready) { x.value = cur.ready; cur.ready = '' }
  const s = () => { b.id = x.value.trim() ? 'rsend' : 'new'; b.textContent = x.value.trim() ? 'Gönder' : 'Yeni düşünce' }; x.oninput = s; s();
};
function say2(id, s, then) {
  (D.talk[id] ||= []).push({ me: s }); then();
  setTimeout(() => {
    const j = D.jobs.find(j => j.thought === id), first = id === 9 && j && !/Yüzme/.test(j.text);
    if (first) j.text = 'Yüzme kursu fiyatlarını sor';
    D.talk[id].push({ ai: first ? 'Tamam, yüzme kursu olarak düzelttim. Sorarken sabah seansı var mı diye de sor.' : 'Anladım. (Burada gerçek cevap olacak.)' });
    if (cur?.id === id) cur.fix = first ? j.text + ' · ' + due(j.due) : ''; load(); then();
    hint(first ? 'Hem cevap verdi hem Yapılacaklar’daki işi düzeltti.' : 'Bu deneme olduğu için cevap temsilî.');
  }, 1300);
}
document.addEventListener('click', e => { const b = e.target.closest('#rsend'); if (!b) return; e.stopImmediatePropagation(); const s = $('rt2').value.trim(); $('rt2').blur(); say2(cur.id, s, () => { shown = ''; answer() }) }, true);
const thought0 = thought;
thought = function (id) {
  thought0(id); const box = $('dg').firstChild, del = box.querySelector('.ac:last-child'), t = S.thoughts.find(t => t.id === id); if (!t || t.state !== 'done') return;
  const p = [...box.querySelectorAll('h2')].find(h => h.textContent === 'ChatGPT')?.nextElementSibling;
  p?.insertAdjacentHTML('afterend', (D.talk[id] || []).map(m => m.me ? `<p class="me">${esc(m.me)}</p>` : `<p>${esc(m.ai)}</p>`).join('') + (D.talk[id]?.at(-1)?.me ? '<p class="wait">ChatGPT okuyor…</p>' : '') + '<div class="rq"><textarea class="yeni" rows="1" aria-label="Karşılık yaz" placeholder="Karşılık yaz"></textarea><button class="go" data-rq disabled>Gönder</button></div>');
  const x = box.querySelector('.rq textarea'), b = box.querySelector('[data-rq]'); if (D.talk[id]) x.scrollIntoView({ block: 'center' }); x.oninput = () => { b.disabled = !x.value.trim() };
  b.onclick = () => say2(id, x.value.trim(), () => { if (dlg === 'th') thought(id) });
};

// 3. Haftalık özet
const lists0 = lists;
lists = function () { lists0(); if (D.week) $('on').querySelector('h1').insertAdjacentHTML('afterend', `<button class="wk yeni" id="wk"><span><b>Haftalık özetin hazır</b><small>${WEEK}</small></span>${OK}</button>`) };
const mon = new Date(); mon.setDate(mon.getDate() - (mon.getDay() + 6) % 7 - 7); const sun = new Date(mon); sun.setDate(mon.getDate() + 6);
const WEEK = (mon.getMonth() === sun.getMonth() ? mon.getDate() : mon.toLocaleDateString('tr', { day: 'numeric', month: 'long' })) + ' – ' + sun.toLocaleDateString('tr', { day: 'numeric', month: 'long' });
function week() {
  open('week', `<h1>Haftalık özet</h1><p class="sub" style="margin-top:4px">${WEEK}, 11 düşünce</p><p class="big" style="margin-top:16px">Bu hafta aklın en çok enerjindeydi. Sabahları iyi, akşamları yorgunsun.</p>
<h2>En çok bunları düşündün</h2><div class="top3">${[['Spor ve enerji', 5], ['Okul', 4], ['Gitar', 2]].map(([a, n]) => `<div><b>${a}<em>${n} düşünce</em></b><i style="width:${n * 20}%"></i></div>`).join('')}</div>
<h2>Ertelenen iş</h2><button class="lk" data-job="22"><span>Dişçiden randevu al<small>3 haftadır listede</small></span></button>
<h2>Bu hafta için</h2><p>Önemli işi sabaha koy. Dişçiyi yarın kahvaltıdan sonra ara.</p>`);
  hint('Bu haftadan değil, geçen haftanın yazdıklarından çıkar. İçindekiler temsilî.');
}

// 2. Paylaş
const sh = $('sh'), on = (i, v) => $(i).classList.toggle('on', v); let st2;
$('share').onclick = () => { on('dk', 1); on('ss', 1); hint('Telefonunun paylaş menüsü. BrainDump’a dokun.') };
$('dk').onclick = () => { ['dk', 'ss', 'sb'].forEach(i => on(i, 0)); hint('Kapandı, hiçbir şey kaydedilmedi. Paylaş’a tekrar bas.') };
$('bd').onclick = () => { on('ss', 0); on('sb', 1); hint('Uygulama açılmadı. İstersen not yaz, istersen boş bırak, Gönder’e bas.') };
$('sx').onclick = $('dk').onclick;
$('sg').onclick = () => { const n = $('sn').value.trim(); $('sn').value = ''; $('sn').blur(); D.thoughts.unshift({ id: ++D.n, text: (n ? n + '\n\n' : '') + 'Sabah sporu yapanlar güne nasıl başlıyor?\nhttps://ornek.com/sabah-sporu', at: Date.now(), state: 'done', reply: 'Spora sabah başlama fikrinle ilgili, onunla bağladım.' }); D.links.push({ a: D.n, b: 9, reason: 'İkisi de sabah sporuyla ilgili.' }); load();
  ['dk', 'sb'].forEach(i => on(i, 0)); on('sk', 1); clearTimeout(st2); st2 = setTimeout(() => on('sk', 0), 2600); hint('Bitti, okuduğun sayfadasın.'); $('see').hidden = false };
$('see').onclick = () => { sh.hidden = true; show('du', 1); hint('Paylaştığın burada. Dokunup ChatGPT’nin dediğine bak.') };

// Şerit
function scene(k) {
  if ($('dg').open) $('dg').close(); [...$('pick').children].forEach(b => b.setAttribute('aria-pressed', b.dataset.k === k)); kur(); D.week = k === 'c'; D.draft = ''; sh.hidden = k !== 'b'; $('see').hidden = true; ['dk', 'ss', 'sb', 'sk'].forEach(i => on(i, 0)); cur = null; shown = '';
  load(); blank();
  if (k === 'a') { cur = { id: 9, text: T1, top: 99, ready: READY }; $('w').hidden = true; $('r').hidden = false; shown = ''; answer(); show('yaz', 1); hint('ChatGPT yanlış anlamış. Hazır karşılık yazdım, Gönder’e bas.') }
  else if (k === 'b') { show('yaz', 1); hint('İnternette bir yazı okuyorsun. Üstteki Paylaş’a bas.') }
  else { show('on', 1); hint('Pazartesi sabahı Öneriler’de bu kart çıkar. Dokun.') }
}
$('pick').onclick = e => { const b = e.target.closest('button'); if (b) scene(b.dataset.k) };
document.addEventListener('click', e => { if (e.target.closest('#wk')) week() });
scene('a');
