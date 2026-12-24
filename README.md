# BrainDump

Kişisel düşünce defteri. Aklındakini yazarsın; ChatGPT okur, işleri ayırır, eski düşüncelerinle bağ kurar ve öneri verir. Aynı kutuya soru yazarsan cevabı kendi yazdıklarından bulur.
Düşünceler telefonda durur, okunması için OpenAI'a gönderilir. ChatGPT kısmı kendi hesabınla giriş yaparak çalışır.

- Tasarım: `docs/2026-12-23-braindump-tasarim.md`
- Yapım planı: `docs/2026-12-23-braindump-yapim-plani.md`

## Derleme ve sınama

```
gradlew testReleaseUnitTest assembleRelease
node tests/ui.cjs
```

## Yeni sürüm çıkarma

Uygulama kendini bu deponun sürümlerinden günceller. `app/build.gradle.kts` içinde `versionCode` ve `versionName` artırılır, derlenen dosya `BrainDump.apk` adıyla yüklenir:

```
gh release create v<versionName> BrainDump.apk --title "BrainDump 1.7" --notes "..."
```

Etiket `v` + `versionName` olmalıdır. İmza değişirse telefondaki uygulama güncellenemez.

Yazı tipi: Outfit (SIL Open Font License, `app/src/main/assets/ui/OFL.txt`).
