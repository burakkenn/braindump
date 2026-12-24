// Ekranları gerçek tarayıcı motorunda sınar. Kotlin tarafının yerine aşağıdaki sahte köprü geçer.
// Çalıştırma: node tests/ui.cjs
const { chromium } = require(process.env.PLAYWRIGHT || 'C:/claude_code/simlink/web/node_modules/playwright');
const fs = require('fs'), path = require('path');
const UI = path.join(__dirname, '../app/src/main/assets/ui'), OUT = path.join(__dirname, 'out'); fs.mkdirSync(OUT, { recursive: true });
const TYPES = { html: 'text/html', css: 'text/css', js: 'text/javascript', ttf: 'font/ttf' };

function fake() {
  const D = window.D = { thoughts: [], jobs: [], links: [], suggestions: [], signedIn: true, wasSignedIn: true, email: 'ornek@example.com', waiting: false, busy: false, wait: '', remind: '09:00', backupAt: 0, draft: '', models: [], model: '', effort: '', effortOff: false, talk: [], half: {}, week: null, version: '1.4', latest: true, update: '', updating: false, updateError: '', calls: [], n: 100 };
  const by = (l, id) => D[l].find(x => x.id === id), gone = {};
  const del = (l, o) => { if (o.deleted) { gone[o.id] = by(l, o.id); D[l] = D[l].filter(x => x.id !== o.id) } else D[l].unshift(gone[o.id]) };
  const F = {
    state: () => { const { calls, n, ...s } = D; return { ...s, jobs: s.jobs.map(j => ({ remind: null, times: [], ...j })) } }, seen: () => { D.suggestions.forEach(s => s.seen = true); if (D.week) D.week.seen = true }, half: o => { D.half[o.id] = o.text },
    reply: o => { if (D.full) return { error: 'disk' }; delete D.half[o.id]; D.talk.push({ id: ++D.n, thought: o.id, me: o.text, ai: null, did: [], state: 'pending' }); D.busy = true; return { id: D.n } }, replyRetry: o => { by('talk', o.id).state = 'pending'; D.busy = true }, draft: o => { D.draft = o.text },
    send: o => { if (D.full) return { error: 'disk' }; D.draft = ''; D.thoughts.unshift({ id: ++D.n, text: o.text, at: Date.now(), state: 'pending', reply: null }); D.busy = true; return { id: D.n } },
    retry: o => { by('thoughts', o.id).state = 'pending'; D.busy = true }, jobDone: o => { by('jobs', o.id).done = o.done }, jobSet: o => Object.assign(by('jobs', o.id), { text: o.text, due: o.due, remind: o.remind }), jobRemind: o => { by('jobs', o.id).remind = o.remind },
    jobDelete: o => del('jobs', o), thoughtDelete: o => del('thoughts', o), remind: o => { D.remind = o.time },
    suggestion: o => { if (o.state === 'open') { D.suggestions.unshift(gone['s' + o.id]); D.jobs = D.jobs.filter(j => j.from !== o.id) } else { const s = gone['s' + o.id] = by('suggestions', o.id); D.suggestions = D.suggestions.filter(x => x !== s); if (o.state === 'accepted') D.jobs.push({ id: ++D.n, from: o.id, text: 'Öneriden iş', due: null, done: false, thought: null }) } },
    model: o => { D.model = o.id; D.effort = D.models.find(m => m.id === o.id).levels.includes(D.effort) ? D.effort : 'medium' }, effort: o => { D.effort = o.level }, about: o => { D.about = o.text }, login: () => { D.waiting = true }, loginCancel: () => { D.waiting = false }, loginPaste: o => ({ ok: o.url.includes('127.0.0.1') }), logout: () => { D.signedIn = false },
  };
  window.Native = { call: (n, j) => { const o = JSON.parse(j); D.calls.push([n, o]); return JSON.stringify((F[n] && F[n](o)) || {}) } };
}
const iso = n => { const d = new Date(Date.now() + n * 864e5); return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}` };
const T = 'Spor salonuna yazılsam mı, ama işten sonra hep yorgunum. Cumaya kadar fiyatları bi sorayım.';

async function run(b, w, h) {
  const bad = [], ok = (c, m) => { if (!c) bad.push(m) };
  const ctx = await b.newContext({ viewport: { width: w, height: h }, deviceScaleFactor: 2, hasTouch: true, isMobile: true, locale: 'tr-TR' }), p = await ctx.newPage();
  p.setDefaultTimeout(5000);
  p.on('pageerror', e => bad.push('hata: ' + e.message)); p.on('console', m => m.type() === 'error' && bad.push('konsol: ' + m.text()));
  await p.route('**/*', r => { const f = path.join(UI, new URL(r.request().url()).pathname.slice(1)); return fs.existsSync(f) ? r.fulfill({ body: fs.readFileSync(f), contentType: TYPES[f.split('.').pop()] }) : r.fulfill({ status: 404 }) });
  await p.addInitScript(fake);
  const start = async seed => { await p.goto('https://braindump.invalid/index.html'); if (seed) { await p.evaluate(seed, { d1: iso(-1), d2: iso(2) }); } await p.evaluate(() => { onNative('insets', { top: 36, bottom: 20 }); onNative('changed', {}) }); await p.waitForTimeout(150) };
  const shot = n => p.screenshot({ path: path.join(OUT, `${w}x${h}-${n}.png`) });
  const text = s => p.locator(s).innerText(), see = async (s, x, m) => ok((await text(s)).includes(x), `${m}: "${x}" yok`);
  const tell = (n, o) => p.evaluate(([n, o]) => onNative(n, o), [n, o || {}]);
  const go = async k => { await tell('tab', { tab: k }); await p.waitForTimeout(120) };
  const last = n => p.evaluate(n => { const c = D.calls.filter(c => c[0] === n).pop(); return c && c[1] }, n);
  const fits = async n => { const r = await p.evaluate(() => { const o = [], W = innerWidth, root = document.querySelector('dialog[open]') || document.querySelector('section.on'); for (const e of root.querySelectorAll('button,p,b,small,h1,h2,input,textarea')) { const r = e.getBoundingClientRect(); if (!r.width || e.closest('[hidden]')) continue; if (r.left < -1 || r.right > W + 1) o.push('yandan taşıyor ' + e.textContent.slice(0, 20)); if (e.scrollWidth > e.clientWidth + 1 && !/INPUT|TEXTAREA/.test(e.tagName) && getComputedStyle(e).display !== 'inline') o.push('kesik ' + e.textContent.slice(0, 20)); if (e.tagName === 'BUTTON' && r.height < 44) o.push('küçük düğme ' + e.textContent.slice(0, 20)) } return o }); r.forEach(x => bad.push(n + ' ' + x)) };

  // Boş açılış, giriş yokken
  await start(() => { D.signedIn = D.wasSignedIn = false });
  ok(await p.locator('#tx').inputValue() === '', 'açılış boş değil'); ok(!(await p.locator('#go').isEnabled()), 'boşken Gönder açık'); ok(await p.locator('#note').isVisible(), 'bağlan düğmesi yok');
  ok(await p.evaluate(() => document.fonts.check('16px Outfit') && [...document.fonts].some(f => f.status === 'loaded')), 'yazı tipi yüklenmedi');
  await fits('açılış'); await shot('a-bos'); for (const k of ['is', 'on', 'du']) { await go(k); await fits('boş ' + k) } await go('yaz');
  await p.locator('#note').tap(); await see('dialog', 'Tarayıcıda girişi tamamla', 'giriş'); await fits('giriş');
  await p.locator('#pa').fill('http://yanlis'); await p.locator('[data-paste]').tap(); await see('dialog', 'ait değil', 'yanlış adres');
  await p.evaluate(() => { D.waiting = false }); await tell('login', { error: 'İnternete ulaşılamadı.' }); await see('dialog', 'İnternete ulaşılamadı.', 'giriş hatası');
  await p.evaluate(() => { D.signedIn = true }); await tell('login', {}); ok(!(await p.locator('dialog').isVisible()), 'girişten sonra pencere kapanmadı'); ok(!(await p.locator('#note').isVisible()), 'bağlan düğmesi kaldı');

  // Dolu defter
  const seed = ({ d1, d2 }) => {
    const at = Date.now() - 40 * 864e5; D.thoughts = [{ id: 9, text: 'Bugünkü eski not', at: Date.now() - 1000, state: 'done', reply: 'Tamam.' }, { id: 2, text: 'Gitarı yine bıraktım <b>kalın</b> & "tırnak"', at: at + 5, state: 'failed', reply: null }, { id: 1, text: 'Sabahları kafam daha açık.', at, state: 'done', reply: 'Sabahların iyi.' }];
    D.jobs = [{ id: 20, text: 'Hediye bak', due: d1, done: false, thought: 9 }, { id: 21, text: 'Çokuzunbirkelimeçokuzunbirkelimeçokuzunbirkelimeçokuzunbirkelime', due: d2, done: false, thought: null }, { id: 22, text: 'Aboneliklere bak', due: null, done: false, thought: 9 }];
    D.links = [{ a: 9, b: 1, reason: 'İkisi de sabahla ilgili.' }]; D.suggestions = [{ id: 31, text: 'Gitarı sabah 15 dakika dene.', reason: 'Akşam elinin gitmediğini yazmıştın.', seen: false, sources: [1] }, { id: 30, text: 'Yürürken konu düşün.', reason: 'İyi fikirler yürürken geliyor.', seen: true, sources: [1] }];
  };
  await start(seed);
  ok(!(await text('#yaz .card')).includes('Bugünkü eski not'), 'eski düşünce açılışta görünüyor'); ok(/3[\s\S]*2[\s\S]*3/.test(await text('#tiles')), 'kutulardaki sayılar yanlış'); ok(await p.locator('#gear.due').count() === 1, 'yedek işareti yok');

  // Gönder, oku, sonuç
  await p.locator('#tx').fill(T); ok((await last('draft')).text === T, 'taslak kaydedilmedi'); await p.waitForTimeout(250); ok(await p.evaluate(() => { const c = getComputedStyle($('go')); return c.opacity === '1' && c.backgroundColor === 'rgb(255, 255, 255)' }), 'Gönder soluk'); await shot('b-yazili');
  await p.locator('#go').tap(); await see('#r', 'ChatGPT okuyor', 'bekleme'); ok((await last('send')).text === T, 'metin değişmiş');
  await p.evaluate(({ d2 }) => { const t = D.thoughts[0]; t.state = 'done'; t.reply = 'Karar vermeden önce fiyatı netleştirmek istiyorsun.'; D.busy = false; D.jobs.unshift({ id: 50, text: 'Salon fiyatlarını sor', due: d2, done: false, thought: t.id }); D.links.push({ a: t.id, b: 1, reason: 'Sabah açık olman spora da uyar.' }); D.suggestions.unshift({ id: 51, text: 'Sporu sabaha al.', reason: 'Sabahları kafan açık.', seen: false, sources: [1] }) }, { d2: iso(2) });
  await tell('changed'); for (const x of ['netleştirmek', 'Salon fiyatlarını sor', 'Sabah açık olman', 'Sporu sabaha al']) await see('#r', x, 'cevap'); await p.waitForTimeout(350); await fits('cevap'); await shot('c-cevap');
  // Karşılık: aynı düğme, düzelen iş, aksilikler
  const done = (ai, did) => p.evaluate(([ai, did]) => { const m = D.talk.at(-1); m.ai = ai; m.did = did; m.state = 'done'; D.busy = false }, [ai, did]);
  const R = '#r [data-ry]', send = '#r .foot .go'; ok(await text(send) === 'Yeni düşünce', 'boşken düğme'); await p.locator(R).fill('Yok, <b>yüzme</b> kursu.'); ok(await text(send) === 'Gönder' && (await last('half')).text.includes('yüzme'), 'yazınca Gönder olmadı'); await fits('karşılık yazarken');
  await tell('changed'); ok((await p.locator(R).inputValue()).includes('yüzme'), 'karşılık yenilenince silindi'); await tell('fresh'); ok(await p.locator(R).isVisible(), '5 dakika sonra karşılık gitti');
  await p.evaluate(() => { D.full = 1 }); await p.locator(send).tap(); ok((await p.locator(R).inputValue()).includes('yüzme'), 'kaydedilemeyen karşılık silindi'); await p.evaluate(() => { D.full = 0 });
  await p.locator(send).tap(); await see('#r', 'ChatGPT okuyor', 'karşılık bekleme'); await see('#r .me', '<b>yüzme</b>', 'karşılık balonu'); ok(await p.locator(R).inputValue() === '', 'karşılık alanı boşalmadı');
  await done('Tamam, yüzme kursu olarak düzelttim.', [{ k: 'fix', text: 'Yüzme kursu fiyatlarını sor', due: iso(2) }]); await p.evaluate(() => { D.jobs[0].text = 'Yüzme kursu fiyatlarını sor' }); await tell('changed'); await see('#r', 'İşi düzelttim', 'düzelen iş'); await see('#r', 'olarak düzelttim', 'karşılığın cevabı'); await p.waitForTimeout(350); await fits('karşılık'); await shot('m-karsilik');
  ok(await p.evaluate(() => { const s = document.querySelector('#r .scr').getBoundingClientRect(), a = [...document.querySelectorAll('#r .ans')].at(-1).getBoundingClientRect(); return a.top >= s.top && a.top + 20 < s.bottom }), 'son cevap görünmüyor');
  await p.locator(R).fill('Bir de sabah olsun'); await p.locator(send).tap(); for (const [k, x] of [['OFFLINE', 'bağlantı gelince'], ['QUOTA', 'sınırın dolmuş']]) { await p.evaluate(k => { D.busy = false; D.wait = k }, k); await tell('changed'); await see('#r', x, 'karşılık ' + k); await fits('karşılık ' + k) }
  await p.evaluate(() => { D.wait = ''; D.talk.at(-1).state = 'failed' }); await tell('changed'); await p.locator('#r [data-rretry]').tap(); await see('#r', 'ChatGPT okuyor', 'karşılığı yeniden deneme'); await done('Olur.', []); await tell('changed'); ok(await p.locator('#r .did').count() === 0, 'boş iş satırı');
  await p.locator('#new').tap(); ok(await p.locator('#w').isVisible(), 'karşılıktan sonra yeni düşünce'); await p.evaluate(() => { cur = { id: D.thoughts[0].id, text: D.thoughts[0].text, top: 0 }; $('w').hidden = true; $('r').hidden = false; D.talk = []; shown = '' }); await tell('changed');
  await p.evaluate(() => show('is')); await p.waitForTimeout(700);
  ok(await p.evaluate(() => onBack()) === true, 'geri tuşu'); await p.waitForTimeout(700); ok(await p.evaluate(() => tab) === 'yaz', 'geri tuşu açılışa dönmedi');
  await p.locator('#new').tap(); ok(await p.locator('#tx').inputValue() === '' && await p.locator('#w').isVisible(), 'yeni düşünce boş değil'); ok(await p.evaluate(() => onBack()) === false, 'geri tuşu çıkışa izin vermiyor');

  // Aksilikler
  for (const [k, x] of [['OFFLINE', 'bağlantı gelince'], ['QUOTA', 'sınırın dolmuş'], ['LOGIN', 'bağlanınca okunacak']]) {
    await p.locator('#tx').fill('deneme ' + k); await p.locator('#go').tap(); await p.evaluate(k => { D.busy = false; D.wait = k }, k); await tell('changed'); await see('#r', x, k); await fits(k); await p.locator('#new').tap(); await p.evaluate(() => { D.wait = '' });
  }
  await p.locator('#tx').fill('okunamayan'); await p.locator('#go').tap(); await p.evaluate(() => { D.busy = false; D.thoughts[0].state = 'failed' }); await tell('changed'); await p.locator('#r [data-retry]').tap(); await see('#r', 'ChatGPT okuyor', 'yeniden deneme'); await p.evaluate(() => { D.busy = false; D.thoughts[0].state = 'done' }); await tell('changed'); await p.locator('#new').tap();
  await p.evaluate(() => { D.full = 1 }); await p.locator('#tx').fill('kaybolmasın'); await p.locator('#go').tap(); ok(await p.locator('#tx').inputValue() === 'kaybolmasın', 'kaydedilemeyen yazı silindi'); await p.evaluate(() => { D.full = 0 });
  await tell('fresh'); ok(await p.locator('#tx').inputValue() === 'kaybolmasın', 'taslak 5 dakika sonra silindi'); await p.locator('#tx').fill('');
  await p.locator('#tx').fill('kısa'); await p.locator('#go').tap(); await tell('fresh'); ok(await p.locator('#w').isVisible() && await p.locator('#tx').inputValue() === '', '5 dakika sonra boş değil');

  // Aynı kutu: soru sorulur, düşünce olarak kaydedilmez
  await start(seed); const n0 = await p.evaluate(() => D.thoughts.length), A = async o => tell('answer', { id: (await last('ask')).id, ...o });
  for (const [s, y] of [['Annem için ne almayı düşünmüştüm?', 1], ['doktora gitmem gerekiyor muydu', 1], ['Gözlüğüm neredeydi', 1], ['hangi kitabı okuyacaktım', 1], ['ne zaman gidecektim', 1], ['Ne güzel bir gündü', 0], ['Ekmek al', 0], ['Hangi yola girsem kayboluyorum', 0], ['Mi', 0], ['', 0]]) { await p.locator('#tx').fill(s); ok(await p.locator('#ask').isVisible() === !!y, 'soru sanma: ' + s) }
  const Qs = 'Sabah <b>nasıl</b> oluyorum?'; await p.locator('#tx').fill(Qs); await p.waitForTimeout(250); await fits('soru'); await shot('s-soru'); ok(await p.locator('#go').isEnabled(), 'soru varken Gönder kapalı');
  await p.locator('#ask').tap(); ok((await last('ask')).text === Qs, 'soru gitmedi'); await see('#r', 'Yazdıklarına bakıyorum', 'soru bekleme'); await tell('changed'); await tell('fresh'); await see('#r', 'Yazdıklarına bakıyorum', '5 dakika sonra bekleyen soru gitti'); await tell('answer', { id: 5, text: 'Eski cevap', ids: [] }); await see('#r', 'bakıyorum', 'eski cevap karıştı');
  await A({ error: 'İnternete ulaşamadım.' }); await see('#r', 'İnternete ulaşamadım.', 'soru hatası'); await fits('soru hatası'); await p.locator('#new').tap(); ok(await p.locator('#tx').inputValue() === Qs, 'hatada soru kayboldu');
  await p.locator('#ask').tap(); await A({ error: 'x' }); await p.locator('[data-again]').tap(); await A({ text: 'Sabahları <i>kafan</i> açık oluyor.', ids: [1, 2, 777] }); await see('#r', '<i>kafan</i>', 'soru cevabı'); await see('#r', '<b>kalın</b>', 'kaynak'); ok(await p.locator('#r .src button').count() === 2, 'kaynak sayısı'); ok(await p.evaluate(() => D.draft) === '', 'cevaplanan soru taslakta kaldı'); await p.waitForTimeout(350); await fits('soru cevabı'); await shot('t-soru-cevap');
  await p.locator('#r [data-th="2"]').tap(); await p.locator('[data-del]').tap(); ok(await p.locator('#r .src button').count() === 1, 'silinen kaynak duruyor'); await see('#r', 'açık oluyor', 'cevap gitti');
  ok(await p.evaluate(() => onBack()) === true && await p.locator('#w').isVisible() && await p.locator('#tx').inputValue() === '', 'cevaptan geri'); ok(await p.evaluate(() => D.thoughts.length) === n0 - 1, 'soru kaydedildi');
  await p.locator('#tx').fill('Kim?'); await p.locator('#ask').tap(); await p.evaluate(() => onBack()); await A({ text: 'Geç cevap', ids: [] }); ok(await p.locator('#w').isVisible() && await p.locator('#tx').inputValue() === 'Kim?', 'vazgeçilen soru geri geldi');
  await p.evaluate(() => { D.signedIn = false }); await tell('changed'); await p.locator('#ask').tap(); await A({ error: 'Bunun için önce ChatGPT’ye bağlan.' }); ok(await p.locator('#r [data-login]').isVisible(), 'bağlan düğmesi'); await p.evaluate(() => { D.signedIn = true; onBack() }); await p.locator('#tx').fill('');

  // Yapılacaklar
  // Haber saatleri: cevabın altında tek tek sorulur
  const inView = (s, m) => p.evaluate(s => { const e = document.querySelector(s).getBoundingClientRect(), c = document.querySelector('#r .scr').getBoundingClientRect(); return e.bottom <= c.bottom + 1 && e.top >= c.top - 1 }, s).then(v => ok(v, m + ' görünmüyor'));
  await start(seed); await p.locator('#tx').fill('Dişçi var, kargo ve kira da'); await p.locator('#go').tap();
  await p.evaluate(({ d, t }) => { Object.assign(D.thoughts[0], { state: 'done', reply: 'Üçünü de not aldım.' }); D.busy = false; const id = D.thoughts[0].id; D.jobs.push({ id: 60, text: 'Dişçiye <b>git</b>', due: d, done: false, thought: id, times: [['14:00', '1 saat önce'], ['13:00', '2 saat önce'], ['09:00', 'sabahtan']] }, { id: 61, text: 'Kargoyu al', due: d, done: false, thought: id }, { id: 62, text: 'Kirayı yatır', due: t, done: false, thought: id, times: [['00:00', 'geçmiş'], ['23:59', 'gece']] }, { id: 63, text: 'Tarihsiz iş', due: null, done: false, thought: id }) }, { d: iso(1), t: iso(0) }); await tell('changed'); await p.waitForTimeout(350);
  await see('#r .soru', 'Dişçiye <b>git</b> · Yarın', 'saat sorusu'); await see('#r .soru', '1/3', 'sıra'); await see('#r', 'Tarihsiz iş', 'günü belli olmayan iş'); await inView('.sec3', 'saatler'); await fits('saat sorusu'); await shot('s-soru');
  await p.locator('.sec3 button').first().tap(); const r1 = await last('jobRemind'); ok(r1.id === 60 && r1.remind === '14:00', 'saat gitmedi'); ok(await last('notify') !== undefined, 'izin istenmedi'); await see('#r .soru', 'Kargoyu al', 'ikinci soru'); await see('#r .soru', '09:00', 'öneri yoksa olağan saatler'); await see('#r .sonuc', 'Yarın · 14:00', 'seçilen saat'); await inView('.sec3', 'ikinci saatler');
  await p.locator('[data-hand]').tap(); await p.locator('#ks').fill('17:15'); await tell('changed'); ok(await p.locator('#ks').inputValue() === '17:15', 'yazılan saat silindi'); await fits('başka saat'); await p.locator('[data-own]').tap(); ok((await last('jobRemind')).remind === '17:15', 'yazılan saat gitmedi');
  await see('#r .soru', 'Kirayı yatır', 'üçüncü soru'); ok(!(await text('#r .soru')).includes('00:00'), 'geçmiş saat öneriliyor'); await p.locator('[data-hand]').tap(); const nr = await p.evaluate(() => D.calls.filter(c => c[0] === 'jobRemind').length); await p.locator('#ks').fill('00:00'); await p.locator('[data-own]').tap(); await see('#toast', 'saat geçti', 'geçmiş saat'); ok(await p.evaluate(() => D.calls.filter(c => c[0] === 'jobRemind').length) === nr, 'geçmiş saat kaydedildi');
  await p.locator('.alt2 [data-pick]').tap(); ok((await last('jobRemind')).remind === '', 'haber verme gitmedi'); ok(await p.locator('#r .soru').count() === 0, 'soru kaldı'); await see('#r .sonuc', 'haber yok', 'haber yok'); await fits('saatler seçildi'); await shot('s-secildi');
  await p.locator('#r .sonuc [data-job="60"]').tap(); ok(await p.locator('#ja').inputValue() === '14:00', 'düzeltmede saat yok'); await fits('iş saati'); await p.locator('#ja').fill('11:20'); await p.locator('[data-save]').tap(); ok((await last('jobSet')).remind === '11:20', 'düzeltilen saat gitmedi'); await see('#r .sonuc', '11:20', 'düzeltilen saat');
  await p.locator('#r .sonuc [data-job="60"]').tap(); await p.locator('[data-noat]').tap(); await p.locator('[data-save]').tap(); ok((await last('jobSet')).remind === '', 'haber kapatma gitmedi');
  await p.locator('#r [data-tab=is]').first().tap(); await p.waitForTimeout(700); ok(await p.evaluate(() => tab) === 'is', 'satır sekmeyi açmadı');
  await go('is'); await see('#is .ask', '1 işin saatini', 'bekleyen saat kartı'); await see('#is .ask', '09:00 geçerli', 'olağan saat'); await fits('saat kartı'); await p.locator('[data-line]').tap(); await p.waitForTimeout(350); await see('dialog', 'Ne zaman haber vereyim?', 'karttan soru'); await fits('karttan soru'); await p.locator('dialog .sec3 button').first().tap(); ok(!(await p.locator('dialog').isVisible()), 'son sorudan sonra kapanmadı'); ok(await p.locator('#is .ask').count() === 0, 'kart kaldı');
  await p.evaluate(() => { D.jobs.push({ id: 70, text: 'Bugünkü', due: null, done: false, thought: null }); D.remind = '00:00' }); await p.evaluate(d => { D.jobs.at(-1).due = d }, iso(0)); await tell('changed'); await see('#is .ask', 'haber vermem', 'geçmiş olağan saat');
  // Açık kalmış başka bir saat alanı, penceredekiyle karışmasın
  await p.evaluate(d => { $('r').insertAdjacentHTML('beforeend', '<input id="ks" value="10:00">'); D.jobs.at(-1).due = d }, iso(1)); await tell('changed'); await p.locator('[data-line]').tap(); await p.locator('dialog [data-hand]').tap(); await p.locator('dialog #ks').fill('16:00'); await p.locator('dialog [data-own]').tap(); ok((await last('jobRemind')).remind === '16:00', 'yanlış alandaki saat gitti');

  await start(seed); await go('is'); await see('#is', 'Günü geçti', 'geçmiş tarih'); await fits('işler'); await shot('d-isler');
  await p.evaluate(() => { const e = document.querySelector('[data-ck="22"]'); e.scrollIntoView({ block: 'center' }); const r = e.getBoundingClientRect(); window.clear = r.bottom < $('nav').getBoundingClientRect().top }); ok(await p.evaluate(() => window.clear), 'satır menünün altında kalıyor');
  await p.locator('[data-ck="22"]').tap(); ok((await last('jobDone')).done === true, 'iş bitmedi'); await p.waitForTimeout(250); await p.locator('#toast button').tap(); ok((await last('jobDone')).done === false, 'geri alınmadı');
  await p.locator('[data-job="22"]').tap(); await p.waitForTimeout(350); await fits('iş düzelt'); await shot('e-is-duzelt'); ok(await p.evaluate(() => document.activeElement.id) !== 'jt', 'klavye kendiliğinden açılır');
  await p.locator('#jt').fill('Yeni ad'); await p.locator('#jd').fill('2027-03-04'); await p.locator('[data-save]').tap(); const js = await last('jobSet'); ok(js.text === 'Yeni ad' && js.due === '2027-03-04', 'iş düzeltilmedi'); await see('#is', '4 Mart 2027', 'yeni tarih');
  await p.locator('[data-job="22"]').tap(); await p.locator('[data-nodate]').tap(); await p.locator('[data-save]').tap(); ok((await last('jobSet')).due === null, 'tarih kalkmadı');
  await p.locator('[data-job="22"]').tap(); await p.locator('[data-jdel]').tap(); ok(!(await text('#is')).includes('Yeni ad'), 'iş silinmedi');

  // Öneriler
  await go('on'); ok(!!(await last('seen')), 'öneri görüldü sayılmadı'); ok(await p.evaluate(() => $('on').scrollTop) === 0, 'öneriler başlığı kaymış'); await fits('öneriler'); await shot('f-oneriler');
  await p.locator('[data-add="31"]').tap(); await p.waitForTimeout(400); ok((await last('suggestion')).state === 'accepted', 'öneri eklenmedi'); await p.locator('#toast button').tap(); ok((await last('suggestion')).state === 'open', 'öneri geri gelmedi');
  await p.locator('[data-no="31"]').tap(); await p.waitForTimeout(400); ok((await last('suggestion')).state === 'rejected', 'öneri kalkmadı');

  // Haftalık özet
  await go('yaz'); await p.evaluate(({ a, b }) => { D.week = { from: a, to: b, n: 11, text: 'Aklın en çok <i>enerjindeydi</i>.', next: 'Önemli işi sabaha koy.', topics: [{ name: 'Spor ve enerji', n: 5 }, { name: 'Çokuzunbirkonuçokuzunbirkonuçokuzunbirkonu', n: 2 }], late: [20, 999], seen: false }; D.jobs.find(j => j.id === 20).at = Date.now() - 22 * 864e5 }, { a: '2026-12-28', b: '2027-01-03' }); await tell('changed');
  await see('#tiles', 'yeni', 'özet işareti'); await go('on'); await see('#on', '28 Aralık – 3 Ocak', 'özet kartı'); await fits('özet kartı'); await shot('n-ozet-karti'); await p.locator('[data-week]').tap(); await p.waitForTimeout(350);
  for (const x of ['11 düşünce', '<i>enerjindeydi</i>', '5 düşünce', '3 haftadır listede', 'Önemli işi sabaha koy']) await see('dialog', x, 'özet'); await fits('özet'); await shot('o-ozet'); await p.locator('dialog [data-job="20"]').tap(); ok(await p.locator('#jt').inputValue() === 'Hediye bak', 'ertelenen iş açılmadı'); await p.locator('[data-shut]').tap();

  // Düşünceler, arama, bağlar
  await go('du'); await see('#tl', '<b>kalın</b> & "tırnak"', 'işaretli metin'); ok(await p.locator('#tl b').count() === 0, 'metin sayfaya karıştı'); await see('#tl', 'ChatGPT okuyamadı', 'okunamadı notu'); await fits('düşünceler'); await shot('g-dusunceler');
  await p.locator('#q').fill('SABAHLARI'); ok(await p.locator('#tl .th').count() === 1, 'arama'); await p.locator('[data-mean]').tap(); await see('#tl', 'arıyor', 'anlam araması'); await tell('search', { q: 'SABAHLARI', ids: [9, 777, 1] }); ok(await p.locator('#tl .th').count() === 2, 'anlam sonucu');
  await p.locator('#q').fill('yokbu'); await p.locator('[data-mean]').tap(); await tell('search', { q: 'yokbu', error: 'İnternete ulaşamadım.' }); await see('#tl', 'İnternete ulaşamadım.', 'arama hatası'); await p.locator('#q').fill('');
  await p.locator('[data-th="9"]').first().tap(); await see('dialog', 'İkisi de sabahla ilgili.', 'bağ'); await p.waitForTimeout(350); await fits('ayrıntı'); await shot('h-ayrinti'); 
  const Q = 'dialog [data-ry]'; ok(!(await p.locator('dialog [data-say]').isEnabled()), 'boş karşılık gidiyor'); await p.locator(Q).fill('Eskiye karşılık'); await p.locator('.shut').tap(); await p.locator('[data-th="9"]').first().tap(); ok(await p.locator(Q).inputValue() === 'Eskiye karşılık', 'yarım karşılık kayboldu');
  await p.locator('dialog [data-say]').tap(); ok((await last('reply')).id === 9, 'eski düşünceye karşılık'); await see('dialog', 'ChatGPT okuyor', 'pencerede bekleme'); await p.locator(Q).fill('\nyazarken'); await done('Eskiyi anladım.', []); await tell('changed'); await see('dialog', 'Eskiyi anladım.', 'pencerede cevap'); ok(await p.locator(Q).inputValue() === '\nyazarken' && await p.evaluate(() => 'ry' in document.activeElement.dataset), 'cevap gelince yazı gitti'); await p.locator(Q).fill(''); await p.waitForTimeout(100); await fits('pencerede karşılık'); await shot('p-pencere-karsilik');
  await p.locator('dialog [data-th="1"]').tap(); await see('dialog', 'Bugünkü eski not', 'ters bağ');
  await p.locator('[data-del]').tap(); ok(await p.locator('#tl .th').count() === 2, 'silinmedi'); await p.waitForTimeout(250); await p.locator('#toast button').tap(); ok(await p.locator('#tl .th').count() === 3, 'silme geri alınmadı');

  // Widget kutusunda yazılan taslak uygulamaya gelir
  await p.evaluate(() => { D.draft = 'Kutuda yarım' }); await tell('changed'); await tell('tab', { tab: 'yaz', write: true }); await p.waitForTimeout(120); ok(await p.locator('#tx').isVisible() && await p.locator('#tx').inputValue() === 'Kutuda yarım', 'kutu taslağı gelmedi'); await p.locator('#tx').fill('');

  // Ayarlar
  await go('yaz'); await p.locator('#gear').tap(); await p.waitForTimeout(350); await see('dialog', 'ornek@example.com', 'hesap'); ok(await p.evaluate(() => $('dg').scrollTop) === 0, 'ayarlar kaymış açılıyor'); await fits('ayarlar'); await shot('i-ayarlar');
  await p.locator('[data-models]').tap(); await see('dialog', 'Modelleri ChatGPT’den alıyorum', 'liste yokken'); ok(!!(await last('models')), 'model listesi istenmedi');
  await p.evaluate(() => { D.models = [['gpt-6.3-astra', 'Astra 6.3', 'astra', ['low', 'medium']], ['gpt-6.2-sol', 'Sol 6.2', 'sol'], ['gpt-6.1-terra', 'Terra 6.1', 'terra'], ['gpt-6-luna', 'Luna 6', 'luna']].map(([id, name, family, levels = ['low', 'medium', 'high']]) => ({ id, name, family, levels })); D.model = 'gpt-6.2-sol'; D.effort = 'medium' }); await tell('models');
  await p.waitForTimeout(100); await fits('model'); await shot('l-model'); ok(await p.locator('[data-model][aria-checked=true]').innerText().then(t => t.startsWith('Sol 6.2')), 'seçili model');
  await p.locator('[data-level=high]').tap(); ok((await last('effort')).level === 'high' && await p.locator('[data-level=high]').getAttribute('aria-checked') === 'true', 'seviye seçilmedi');
  await p.locator('[data-model="gpt-6.3-astra"]').tap(); ok((await last('model')).id === 'gpt-6.3-astra' && await p.locator('[data-level]').count() === 2, 'model seçilmedi'); await p.evaluate(() => { D.effortOff = true }); await tell('models'); await see('dialog', 'kabul etmedi', 'reddedilen seviye'); await fits('model uyarı');
  await p.evaluate(() => { D.effortOff = false }); await tell('models'); await p.locator('.shut').tap(); await see('dialog', 'Astra 6.3', 'ayarlarda model'); await see('dialog', 'Orta düşünme', 'ayarlarda seviye'); await fits('ayarlar model');
  await see('dialog', 'Henüz boş', 'hakkımda'); await p.locator('[data-about]').tap(); await p.waitForTimeout(100); await fits('hakkımda'); await shot('k-hakkimda'); ok(await p.evaluate(() => document.activeElement.id) !== 'ab', 'hakkımda klavyeyi açıyor');
  await p.locator('[data-ask]').tap(); ok((await last('copy')).text.startsWith('Hafızandaki'), 'soru kopyalanmadı'); await p.locator('#ab').fill('Ben <i>öğrenciyim</i>'); ok((await last('dirty')).on === true, 'yarım yazı bildirilmedi');
  await p.evaluate(() => $('dg').dispatchEvent(new MouseEvent('click', { bubbles: true }))); ok(await p.locator('#ab').isVisible(), 'dışarı dokununca yazı gitti'); await tell('fresh'); ok(await p.locator('#ab').inputValue() === 'Ben <i>öğrenciyim</i>', '5 dakika sonra yazı gitti');
  await p.locator('[data-asave]').tap(); ok((await last('about')).text === 'Ben <i>öğrenciyim</i>', 'hakkımda kaydedilmedi'); await see('dialog', 'Yazılı', 'hakkımda durumu'); await p.locator('[data-about]').tap(); ok(await p.locator('#ab').inputValue() === 'Ben <i>öğrenciyim</i>', 'hakkımda geri gelmedi');
  await p.locator('#ab').fill('x'.repeat(10001)); await p.locator('[data-asave]').tap(); await see('dialog', 'çok uzun', 'uzun yazı'); await p.locator('.shut').tap(); await p.locator('#gear').tap();
  await p.locator('#rt').fill('08:30'); await p.locator('#rt').dispatchEvent('change'); ok((await last('remind')).time === '08:30', 'saat'); await p.locator('[data-remind]').tap(); ok((await last('remind')).time === '', 'hatırlatma kapanmadı'); await p.locator('[data-backup]').tap(); ok(!!(await last('backup')), 'yedek');
  await see('dialog', '1.4, en yenisi', 'sürüm'); ok((await last('dirty')).on === false, 'yarım yazı kaldı'); ok(!!(await last('updateCheck')), 'yeni sürüme bakılmadı'); await p.evaluate(() => { D.update = '1.5' }); await tell('update'); await see('dialog', '1.5 hazır, sende 1.4 var', 'yeni sürüm'); ok(await p.locator('#gear.due').count() === 1, 'güncelleme işareti');
  await p.locator('[data-update]').tap(); ok(!!(await last('update')), 'güncelle'); await p.evaluate(() => { D.updating = true }); await tell('update'); ok(!(await p.locator('[data-update]').isEnabled()), 'güncellenirken düğme açık'); await p.evaluate(() => { D.updating = false; D.updateError = 'İndiremedim. İnternetine bakıp yeniden dene.' }); await tell('update'); await see('dialog', 'İndiremedim', 'güncelleme hatası'); await p.evaluate(() => { $('dg').scrollTop = 1e5 }); await fits('güncelleme'); await shot('r-guncelleme');
  ok(await p.evaluate(() => onBack()) === true && !(await p.locator('dialog').isVisible()), 'geri tuşu pencereyi kapatmadı');

  // Parmakla kaydırma
  const c = await ctx.newCDPSession(p), y = h * .45; const swipe = async (a, z) => { await c.send('Input.dispatchTouchEvent', { type: 'touchStart', touchPoints: [{ x: a, y, id: 1 }] }); for (let i = 1; i <= 8; i++) { await c.send('Input.dispatchTouchEvent', { type: 'touchMove', touchPoints: [{ x: a + (z - a) * i / 8, y, id: 1 }] }); await p.waitForTimeout(16) } await c.send('Input.dispatchTouchEvent', { type: 'touchEnd', touchPoints: [] }); await p.waitForTimeout(700) };
  await swipe(w * .85, w * .1); ok(await p.evaluate(() => tab) === 'is', 'sola kaydırma'); await swipe(w * .1, w * .85); ok(await p.evaluate(() => tab) === 'yaz', 'sağa kaydırma');
  // Klavye açıkken
  await p.setViewportSize({ width: w, height: Math.round(h * .6) }); await p.locator('#tx').fill(T + ' ' + T); const g = await p.locator('#go').boundingBox(); ok(g && g.y + g.height <= h * .6, 'klavye açıkken Gönder görünmüyor'); await shot('j-klavye');
  await ctx.close(); console.log(`${w}x${h}: ${bad.length ? '\n  ' + bad.join('\n  ') : 'tamam'}`); return bad.length;
}
(async () => {
  const b = await chromium.launch({ channel: 'msedge' });
  const r = await Promise.all([[412, 860], [384, 824], [360, 640]].map(([w, h]) => run(b, w, h).catch(e => { console.log(`${w}x${h}: ${e.message.split('\n').slice(0, 9).join(' ') + (e.stack.match(/ui.cjs:\d+:\d+/g) || []).join()}`); return 1 })));
  await b.close(); process.exit(r.some(Boolean) ? 1 : 0);
})();
