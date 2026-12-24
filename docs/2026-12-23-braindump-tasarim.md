# BrainDump tasarımı

Durum: kullanıcı 23 Aralık 2026'da onayladı ve yapıma başlanmasını istedi.
"Benim kararım" yazan maddeleri kullanıcı söylemedi, Claude önerdi.

## Amaç

Kullanıcı aklına geleni düzenlemeden yazar. Yapay zekâ okur, işleri ayırır, eski düşüncelerle bağ kurar ve öneri verir.
Kullanıcının sözü: "Ben düşünürüm ve kaydederim; uygulama anlamlandırır, düzenler ve ilişkilendirir."
Normal bir not uygulamasından farkı, kullanıcının kendisinin görmediği bağlantıları göstermesidir.

## Kullanıcının kararları

- Yalnızca kendisi kullanacak, %99 telefonda (S23 Ultra).
- Bilgisayar ve Tailscale sistemde yok.
- Yapay zekâ ChatGPT, kendi Plus hesabıyla. Ayarlarda sıra: ChatGPT, Claude, sonra belki ücretsiz modeller.
- Uygulama boş bir yazma ekranıyla açılır. Eski oturumlarda yazılanlar burada görünmez.
- Yapılacaklar ve yapay zekânın önerileri ayrı sekmelerde durur.
- Görünüm koyu.
- Onaylanan önizleme: `docs/cam-karo/index.html`. Cam'ın arka planı, Karolar'ın düzeni (altta sayılı üç kutu), Odak'ın animasyonları (parmakla sayfa kaydırma). Üstteki çubuk ve "Örnek yaz" uygulamada olmayacak.

## Yapmayacaklarımız

Başka kullanıcılar, bilgisayar sürümü, cihazlar arası eşitleme, sesli kayıt. İlk sürümde Claude ve ücretsiz modeller de çalışmaz.

Şunlar olursa uygulama başarısız sayılır: yazılan bir düşüncenin kaybolması, açılışın yavaş ya da kalabalık olması, yapay zekânın dayanağı olmayan öneriler vermesi.

## Yaklaşımlar

1. **Gerçek Android uygulaması (seçilen, benim kararım).** ChatGPT girişi telefonda bu yolla denendi ve çalıştı. İnternetsiz kayıt, bildirim ve şifreli saklama mümkün.
2. **Tarayıcıda çalışan uygulama.** Yapması daha kısa, ama denediğimiz giriş yolu (telefonun içinde yanıt bekleyen küçük sunucu) tarayıcıda kurulamaz. Elendi.
3. **Arada bir sunucu.** Hesap anahtarı ve düşünceler başka bir makinede durur, bakım ister. Tek kişilik uygulama için gereksiz. Elendi.

Yapay zekâ eski düşünceleri nasıl bilecek?

1. **Her gönderimde eski düşünceleri de vermek (seçilen, benim kararım).** Basit ve en iyi bağlantıyı verir. Toplam metin yaklaşık 60.000 karakteri geçince hepsi yerine son 100 düşünce ve ortak kelimesi ya da konusu olanlar gönderilir.
2. **Telefonda anlam araması kurmak.** Binlerce düşüncede daha verimli, ama Türkçede kalitesi belirsiz ve uygulamayı büyütür. Gerekirse sonra eklenir.

## Ekranlar

**Yaz.** Üstte selamlama ve ayarlar düğmesi, ortada boş alan ("Aklında ne var?"), altta Gönder.
Gönderince metin üstte küçülür, altında yapay zekânın bir cümlelik cevabı ve ne yaptığı çıkar. Satıra dokununca ilgili sekme açılır. "Yeni düşünce" ekranı boşaltır.
Uygulama kapanıp açıldığında ya da 5 dakika arka planda kaldığında ekran boş gelir. Gönderilmemiş yazı ise silinmez, durur (benim kararım).

**Yapılacaklar.** Tarihi olanlar yakından uzağa, sonra tarihi olmayanlar. İşaretlenen iş, ertesi gün listeden kalkar. Dokununca işin çıktığı düşünce açılır. İşin metni ve tarihi düzeltilebilir.

**Öneriler.** Her öneri bir cümle ve nedeninden oluşur. "Yapılacaklara ekle" ya da "Gerek yok" denir. Yeni öneri sayısı sekmede görünür.

**Düşünceler.** Yeniden eskiye liste ve arama. Dokununca düşünce, bağlı olduğu eski düşünceler ve bağın nedeni görünür. Düşünce silinebilir; ondan çıkan işler kalır.

**Hakkımda.** Ayarlardan açılır. Kullanıcının kendini anlattığı yazıdır (en çok 10.000 karakter), her istekle ChatGPT'ye arka plan bilgisi olarak gider ve yedeğe girer. İçinden iş ya da bağ çıkarılmaz. Önizleme: `docs/hakkimda/onizleme.png`.

**Karşılık.** ChatGPT'nin cevabının altındaki alandan ona karşılık verilir; eski bir düşüncenin penceresinden de olur. ChatGPT yeniden cevap verir ve yalnızca o düşünceden çıkan açık işleri düzeltir, kaldırır ya da ekler. Karşılık da düşünce gibi önce telefona yazılır, internet ya da kota yoksa sırada bekler, yedeğe girer. Yarım karşılık saklanır.

**Paylaş.** Başka bir uygulamada Paylaş'tan BrainDump seçilince widget'ınkine benzer kutu açılır: paylaşılan yazı, isteğe bağlı not, Gönder. Kişi olduğu uygulamada kalır. ChatGPT bağlantıyı açmaz, yalnızca başlığı, adresi ve notu görür. Uygulamadaki yarım yazıya dokunulmaz.

**Haftalık özet.** Pazartesi sabahı, geçen hafta (pazartesi-pazar) en az 5 düşünce yazıldıysa Öneriler'in üstünde bir kart çıkar ve bir hafta durur. Konu sayıları gerçek düşüncelerden hesaplanır; ertelenen iş en az bir haftadır listede olan açık işlerden seçilir. Üçünün önizlemesi: `docs/uc-ozellik/`.

**Güncelleme.** Uygulama günde iki kez ve açılınca depodaki en yeni sürüme bakar (istekte kişisel bilgi yoktur). Uygulama kullanılmıyorken ve kaydedilmemiş yazı yokken sormadan bir kez kurmayı dener; Android onay isterse Ayarlar'ın altında "Güncelle" düğmesi ve ayarlar düğmesinde işaret durur. İlk seferde Android'in "bu kaynağa izin ver" onayı gerekir. Önizleme: `docs/guncelleme/onizleme.png`.

**Widget.** Ana ekranda "Aklında ne var?" satırı ve üç sayı durur; küçültünce yalnızca satır kalır. Satıra dokununca uygulama değil, widget'ın yerinde küçük bir yazma kutusu açılır; Gönder kaydeder ve kapatır, okuma arka planda sürer. Yarım yazı uygulamayla ortaktır. Sayılar kendi sekmesini açar. Düşüncelerin yazısı ana ekranda görünmez. Önizleme: `docs/model-widget/`.

**Model.** Ayarlardan açılır. Hesapta açık her model ailesinin en yenisi ve düşünme seviyesi (Düşük, Orta, Yüksek) seçilir. Başlangıç: en yeni Sol, Orta. Hesap seviyeyi kabul etmezse seviye gönderilmez ve ekran bunu söyler. Önizleme: `docs/model-widget/model.png`.

**Ayarlar.** Yapay zekâ seçimi, ChatGPT girişi ve çıkışı, yedek al, yedeği geri yükle, hatırlatma saati.

## Nasıl çalışır

1. Gönder'e basınca düşünce önce telefona yazılır. Metin sonradan hiç değiştirilmez.
2. ChatGPT'ye yeni düşünce, eski düşünceler, açık işler, açık ve reddedilmiş öneriler, bugünün tarihi gider. İstekler `store: false` ile yapılır.
3. Sabit biçimde cevap gelir: kısa cevap, konular, işler (metin, varsa tarih), bağlar (eski düşünce, neden), en fazla bir öneri (metin, neden, dayandığı düşünceler).
4. Uygulama cevabı denetler. Var olmayan bir düşünceye dayanan bağ ve öneri atılır. Aynı iş ikinci kez eklenmez.

**Örüntüler.** Günün ilk açılışında, son bakıştan beri en az 3 yeni düşünce varsa arka planda bütününe bakılır ve en fazla 2 öneri eklenir. Unutulmuş fikirler de böyle geri gelir. Kota böylece az harcanır (benim kararım).

**Aynı kutu.** Yazma alanındaki yazı soruya benziyorsa Gönder'in yanında "Bana cevapla" çıkar. ChatGPT yalnızca yazılmış düşüncelere, açık işlere ve Hakkımda yazısına bakarak cevaplar, dayandığı düşünceleri altında gösterir. Soru düşünce olarak kaydedilmez; saklamak isteyen Gönder'e basar. Cevap gelmezse soru yazma alanında kalır.

**Arama.** Yazdıkça kelimeye göre, internetsiz. Altındaki "Anlamına göre ara" ChatGPT'ye sorar (benim kararım).

**Hatırlatma.** Günü belli olan her iş için ChatGPT üç saat önerir, uygulama cevabın altında tek tek sorar: öneri, başka saat ya da haber verme. Seçilmeyenler Yapılacaklar'daki kartta bekler ve günü gelince olağan saatte (09.00, ayarlardan değişir ya da kapatılır) haber verir. Her iş ayrı bildirimdir; düğmeleri Bitti, 1 saat sonra ve Yarın. Kişi düşüncesinde saat söylediyse sorulmaz. Telefon kapalıyken kaçan bildirim açılınca gelir (kullanıcı 2026-12-24'te istedi, önizlemesi `docs/bildirim`).

## Ters giden durumlar

- **İnternet yok ya da ChatGPT kotası doldu:** Düşünce kayıtlıdır, "Kaydettim, ChatGPT sonra okuyacak" yazar. Uygun olunca kendiliğinden okunur.
- **Giriş süresi doldu:** Kendiliğinden yenilenir. Yenilenemezse "ChatGPT'ye yeniden bağlan" düğmesi çıkar, yazmaya engel olmaz.
- **Cevap bozuk geldi:** Bir kez daha denenir, sonra sırada bekler ve elle yeniden denenebilir.

## Güvenlik ve yedek

- Düşünceler yalnızca telefonda ve yapay zekâya giden isteklerde bulunur.
- Giriş anahtarları Android'in güvenli deposuyla şifrelenir, yedeğe ve kayıtlara yazılmaz. Giriş belgesinin imzası, `state` ve PKCE denetlenir.
- Yedek, kullanıcının seçtiği yere kaydedilen tek bir dosyadır. Android'in otomatik yedeği kapalıdır. Dosya şifresizdir, ekranda bu söylenir. Son yedek 30 günden eskiyse ayarlar düğmesinde küçük bir işaret çıkar.
- Gerçek düşünceler girilmeden önce ChatGPT hesabındaki veri kullanımı ayarına kullanıcıyla birlikte bakılır.
- Kod herkese açık GitHub deposunda durur (kullanıcı 23 Aralık 2026'da izin verdi). Gerçek düşünce, anahtar ve kişisel bilgi depoya konmaz.

## Yapana bırakılanlar

Teknik seçimler yapım planındadır (`2026-12-23-braindump-yapim-plani.md`). Yapay zekâ kısmı tek bir arayüzün arkasında durur; Claude ve diğerleri sonra buraya eklenir. İlk sürümde ayarlarda görünürler ama "sonraki sürümde" yazar. Yazı tipi ve renkler onaylanan önizlemeden.
Deneme uygulamasının (`braindump-deneme`) kodu örnek alınır, olduğu gibi taşınmaz.

## Bitti sayılması için

- Uygulama telefonda açılır, doğrudan yazılabilir ve eski düşünce görünmez.
- Uçak modunda yazılan düşünce kaybolmaz, bağlantı gelince okunur.
- Giriş, 1 saat sonra kendiliğinden yenilenir (telefonda denenir, henüz denenmedi).
- Uydurma 300 düşünceyle bağların ve önerilerin gerçekten bir dayanağı olduğu elle kontrol edilir.
- Yedek alınıp geri yüklendiğinde hiçbir şey eksilmez.
