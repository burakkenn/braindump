// Telefon tarafının yerine geçen sahte köprü. Her şey temsilî, hiçbir yere gönderilmez.
const gun = n => { const d = new Date(Date.now() + n * 864e5); return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}` };
const HAFTA = new Date(Date.now() + 4 * 864e5).toLocaleDateString('tr', { weekday: 'long' });
const T1 = `Yarın 15:00'te dişçi var, çıkınca kargoyu da alayım. ${HAFTA} günü kira yatacak.`;
const D = { busy: false, wait: '', signedIn: true, wasSignedIn: true, email: '', waiting: false, remind: '09:00', backupAt: Date.now(), draft: '', about: 'x', models: [], model: '', effort: '', effortOff: false, week: null, version: '1.6', latest: true, update: '', n: 100 };
const by = (l, i) => D[l].find(x => x.id === i);
// at: seçilen saat, null: henüz sorulmadı, '': haber verme. sor: ChatGPT'nin önerdiği saatler
const ISLER = () => [
  { id: 20, text: 'Dişçiye git', due: gun(1), at: null, done: false, thought: 9, sor: [['14:00', '1 saat önce'], ['13:00', '2 saat önce'], ['09:00', 'sabahtan']] },
  { id: 21, text: 'Kargoyu al', due: gun(1), at: null, done: false, thought: 9, sor: [['16:00', 'dişçiden sonra'], ['18:00', 'akşamüstü'], ['12:30', 'öğlen']] },
  { id: 22, text: 'Kirayı yatır', due: gun(4), at: null, done: false, thought: 9, sor: [['10:00', 'sabah'], ['12:30', 'öğle arası'], ['20:00', 'akşam']] }];
function kur() {
  D.thoughts = [{ id: 9, text: T1, at: Date.now() - 6e4, state: 'done', reply: 'Üçünü de not aldım. Kargo için dişçiden çıkışı düşündüm.' }];
  D.jobs = ISLER(); D.links = []; D.suggestions = []; D.talk = []; D.half = {}; D.remind = '09:00';
}
kur();
const F = {
  state: () => { const { n, ...s } = D; return s }, draft: o => { D.draft = o.text }, half: o => { D.half[o.id] = o.text }, remind: o => { D.remind = o.time },
  jobDone: o => { by('jobs', o.id).done = o.done }, jobSet: o => Object.assign(by('jobs', o.id), { text: o.text, due: o.due }), jobAt: o => { by('jobs', o.id).at = o.at },
  jobDelete: o => { if (o.deleted) D.jobs = D.jobs.filter(j => j.id !== o.id) }, thoughtDelete: o => { if (o.deleted) D.thoughts = D.thoughts.filter(t => t.id !== o.id) },
  send: o => { const id = ++D.n; D.draft = ''; D.thoughts.unshift({ id, text: o.text, at: Date.now(), state: 'pending', reply: null }); D.busy = true; setTimeout(() => { const t = by('thoughts', id); if (t) Object.assign(t, { state: 'done', reply: 'Tamam, aldım. (Temsilî cevap)' }); D.busy = false; onNative('changed', {}) }, 1200); return { id } },
  reply: o => { const m = { id: ++D.n, thought: o.id, me: o.text, ai: null, did: [], state: 'pending' }; delete D.half[o.id]; D.talk.push(m); D.busy = true; setTimeout(() => { Object.assign(m, { ai: 'Anladım. (Temsilî cevap)', state: 'done' }); D.busy = false; onNative('changed', {}) }, 1000); return { id: m.id } },
};
window.Native = { call: (n, j) => JSON.stringify((F[n] && F[n](JSON.parse(j))) || {}) };
