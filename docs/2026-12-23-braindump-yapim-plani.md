# BrainDump yapım planı

> **For agentic workers:** REQUIRED SUB-SKILL: superpowers:executing-plans. Adımlar kutucuklarla izlenir.

**Goal:** Kullanıcının telefonunda çalışan, düşünceleri kaydeden ve ChatGPT Plus ile düzenleyen kişisel Android uygulaması.

**Architecture:** Onaylanan ekran (`docs/cam-karo`) uygulamanın içindeki yerel bir web görünümünde çalışır; internete çıkmaz. Kayıt, giriş, ChatGPT istekleri, bildirim ve yedek Kotlin tarafındadır. İkisi tek bir köprüyle konuşur (`Native.call(ad, json)` ve `window.onNative(ad, json)`).

**Neden web görünümü:** Onaylanan tasarım birebir korunur ve bilgisayarda aynı tarayıcı motoruyla gerçekten sınanır; bu bilgisayarda Android öykünücüsü yok. Tasarım belgesindeki Compose, Room ve WorkManager'ın yerini bu, SQLite ve JobScheduler alır (belgede bu seçimler yapana bırakılmıştı).

**Tech Stack:** Kotlin (AGP 9.5.3), yalnızca Android'in kendi kitaplıkları; sınama için JUnit, Robolectric, Playwright.

**Spec:** `docs/2026-12-23-braindump-tasarim.md`

## Global Constraints

- `applicationId = dev.braindump.app`, minSdk 33, targetSdk 36, compileSdk 37.
- Düşünce metni kaydedildikten sonra hiç değiştirilmez. Önce telefona yazılır, sonra gönderilir.
- İstekler `store: false`. Eski düşüncelerin toplamı 60.000 karakteri geçerse son 100 ve ortak kelimesi ya da konusu olanlar gider.
- Gönderi başına en fazla 1 öneri, günlük bakışta en fazla 2. Dayanağı olmayan bağ ve öneri atılır.
- Anahtarlar Android güvenli deposuyla şifrelenir; yedeğe, kayıtlara ve ekrana yazılmaz.
- Bütün yazılar Türkçe ve sade. Uygulamada uydurma örnek veri bulunmaz.
- Kod herkese açık GitHub deposunda; içine kişisel bilgi konmaz.

## Review Focus

1. Cevap beklerken uygulama kapanırsa düşünce kaybolmamalı, sonra bir kez okunmalı (Görev 1, 3).
2. ChatGPT silinmiş ya da var olmayan bir düşünceye bağ kurarsa o bağ görünmemeli (Görev 1).
3. Geçersiz ya da geçmiş tarih gelirse iş tarihsiz kaydedilmeli, uygulama çökmemeli (Görev 1).
4. Aynı yedek iki kez yüklenirse hiçbir şey çiftlenmemeli (Görev 1).
5. Düşünceye `<b>` gibi işaretler yazılırsa ekranda olduğu gibi görünmeli (Görev 4).

## Dosyalar (`app/src/main/java/dev/braindump/app/`)

| Dosya | Sorumluluk |
|---|---|
| `Db.kt` | SQLite: düşünce, iş, bağ, öneri, yedek |
| `Prompt.kt` | ChatGPT'ye giden metin ve biçim, gelen cevabın denetimi |
| `Auth.kt` | Giriş, imza denetimi, şifreli anahtar deposu, yenileme |
| `OpenAi.kt` | Ağ istekleri ve akış okuma |
| `Organizer.kt` | Sıradaki düşünceleri okutma, günlük bakış, anlam araması, hata durumları |
| `Jobs.kt` | Arka plan işi, sabah hatırlatması, açılış alıcısı, giriş hizmeti |
| `MainActivity.kt` | Web görünümü, köprü, dosya seçme, geri tuşu |
| `assets/ui/` | `index.html`, `app.css`, `app.js`, `outfit.ttf`, `OFL.txt` |

### Görev 1: Kayıt ve cevap denetimi

**Produces:** `Db.addThought(text): Long`, `pending(): List<Thought>`, `apply(id, Answer): Boolean`, `state(today): JSONObject`, `setJob(id, text, due)`, `jobDone(id, done, now)`, `suggestion(id, state): Long?`, `deleteThought(id, deleted)`, `export(): JSONObject`, `import(o): Int`; `Prompt.context(all, new): List<Thought>`, `Prompt.organize(...)`, `Prompt.parse(raw, knownIds, today): Answer`.

- [x] Sınamaları yaz (`DbTest`, `PromptTest`): `appliesOnlyOnce`, `dropsUnknownLinks`, `dropsSuggestionWithoutOldThought`, `badOrPastDateBecomesNull`, `sameOpenJobNotAddedTwice`, `rejectedSuggestionNotRepeated`, `importTwiceAddsNothing`, `exportHasNoTokens`, `deleteKeepsJobs`, `contextOver60000Shrinks`
- [x] Başarısız olduklarını gör, `Db.kt` ve `Prompt.kt`'yi yaz, `gradlew testReleaseUnitTest` geçsin, kaydet

### Görev 2: Giriş

**Produces:** `Auth.access(): String` (süresi dolmak üzereyse yeniler), `Auth.begin(): String` (açılacak adres), `Auth.logout()`, `verifyIdToken(jwt, jwks, clientId, nonce, nowSec)`.

- [x] Sınamalar: denemedeki PKCE, `state` ve dönüş adresi sınamaları; ek olarak `rejectsBadSignature`, `rejectsUnknownKey`, `refreshRotatesToken`, `invalidGrantNeedsLogin`
- [x] Yaz, sınamalar geçsin, kaydet

### Görev 3: Okutma

**Consumes:** Görev 1 ve 2. **Produces:** `Organizer.run(): Outcome` (`Done`, `Later`, `NeedLogin`), `review(today)`, `search(q): List<Long>`.

- [x] Sahte sunucuyla sınamalar: `offlineKeepsPending`, `quotaKeepsPending`, `badAnswerRetriedOnceThenFailed`, `reviewOnlyAfterThreeNewAndOncePerDay`, `needLoginKeepsPending`
- [x] Yaz, sınamalar geçsin, kaydet

### Görev 4: Ekranlar

- [x] `docs/cam-karo`'dan `assets/ui`'ye taşı; örnek veriyi çıkar, köprüye bağla; giriş, ayarlar, iş düzeltme, bağlar, anlam araması ve hata durumlarını ekle
- [x] Playwright (`tests/ui.cjs`) sahte köprüyle: boş açılış, gönderme, bekleyen/başarısız durum, işaretli metin, kaydırma, geri tuşu, 5 dakika sonra boş ekran, taslak korunur, taşma ve kontrast; 412×860 ve 360×640
- [x] Kaydet

### Görev 5: Android kabuğu

- [x] `MainActivity.kt`, `Jobs.kt`, manifest: köprü, klavye ve kenar boşlukları, yedek dosyası, sabah bildirimi, ağ gelince okutma
- [x] Robolectric: `reminderListsOnlyTodaysOpenJobs`, `nextReminderIsTomorrowWhenPassed`; imzalı paket derlensin, kaydet

### Görev 6: Son kontrol

- [x] Bütün sınamalar, gerçek paketin içeriği (izinler, anahtar yok), Codex'e kod kontrolü, gerçek bulguların düzeltilmesi
- [x] Özel depoya gönder, APK'yı kullanıcıya ver
- [ ] Telefonda denenecekler: giriş, 1 saat sonra yenileme, uçak modu, bildirim, yedek
