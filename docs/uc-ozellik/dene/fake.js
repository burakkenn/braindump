// Telefon tarafının yerine geçen sahte köprü. Her şey temsilî, hiçbir yere gönderilmez.
const gun = n => { const d = new Date(Date.now() + n * 864e5); return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}` };
const cuma = () => { const g = (5 - new Date().getDay() + 7) % 7 || 7; return gun(g) };
const T1 = 'Spor salonuna yazılsam mı, ama okuldan sonra hep yorgunum. Cumaya kadar fiyatları bi sorayım.';
const D = { busy: false, wait: '', signedIn: true, wasSignedIn: true, email: '', waiting: false, remind: '09:00', backupAt: Date.now(), draft: '', about: 'x', models: [], model: '', effort: '', effortOff: false, n: 100 };
const by = (l, i) => D[l].find(x => x.id === i);
function kur() {
  D.thoughts = [{ id: 9, text: T1, at: Date.now() - 6e4, state: 'done', reply: 'Okuldan sonra yorgunsan sabahı dene. Sabahları kafanın daha açık olduğunu yazmıştın.' }, { id: 3, text: 'Gitarı yine bıraktım, akşam elim gitmiyor.', at: Date.now() - 4 * 864e5, state: 'done', reply: 'Akşam yerine sabah kısa bir süre dene.' }, { id: 1, text: 'Sabahları kafam daha açık oluyor.', at: Date.now() - 6 * 864e5, state: 'done', reply: 'Bunu aklımda tutuyorum.' }];
  D.jobs = [{ id: 20, text: 'Spor salonu fiyatlarını sor', due: cuma(), done: false, thought: 9 }, { id: 22, text: 'Dişçiden randevu al', due: null, done: false, thought: null }];
  D.links = [{ a: 9, b: 1, reason: 'İkisi de sabahla ilgili.' }]; D.suggestions = [{ id: 31, text: 'Gitarı sabah 15 dakika dene.', reason: 'Akşam elinin gitmediğini yazmıştın.', seen: true, sources: [3] }]; D.talk = {};
}
kur();
const F = {
  state: () => { const { n, talk, ...s } = D; return s }, draft: o => { D.draft = o.text }, jobDone: o => { by('jobs', o.id).done = o.done }, jobSet: o => Object.assign(by('jobs', o.id), { text: o.text, due: o.due }),
  jobDelete: o => { if (o.deleted) D.jobs = D.jobs.filter(j => j.id !== o.id) }, thoughtDelete: o => { if (o.deleted) D.thoughts = D.thoughts.filter(t => t.id !== o.id) }, suggestion: o => { if (o.state !== 'open') D.suggestions = D.suggestions.filter(s => s.id !== o.id) },
  send: o => { const id = ++D.n; D.draft = ''; D.thoughts.unshift({ id, text: o.text, at: Date.now(), state: 'pending', reply: null }); D.busy = true; setTimeout(() => { const t = by('thoughts', id); if (t) Object.assign(t, { state: 'done', reply: 'Tamam, aldım. (Temsilî cevap)' }); D.busy = false; onNative('changed', {}) }, 1200); return { id } },
};
window.Native = { call: (n, j) => JSON.stringify((F[n] && F[n](JSON.parse(j))) || {}) };
