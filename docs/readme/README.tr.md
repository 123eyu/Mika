<!-- translated-from: README.md @ 15bd2a2f2744 -->
<div align="center">

<img src="../media/logo.png" alt="Mika" width="88" />

# Mika

**Telefonunda yaşayan yapay zekâ asistanı: tek bir cümle söyle, işi arka planda halletsin.**

Uygulamaları kullanır, web'de gezinir, kod çalıştırır, görsel ve video üretir, aramaları yanıtlar ve arama yapar, telefonundaki verileri okur ve yazar. İşi gizli bir arka plan ekranında yapar, böylece sen telefonunu her zamanki gibi kullanmaya devam edersin.

<a href="https://github.com/wangzan101/Mika/releases/latest"><img src="https://img.shields.io/badge/Download%20APK-Android%2010%2B-2ea043?style=for-the-badge&logo=android&logoColor=white" alt="APK'yı indir" /></a> <a href="#üç-adımda-başla"><img src="https://img.shields.io/badge/Hemen%20başla-↓-555?style=for-the-badge" alt="Hemen başla" /></a> <a href="../README.en.md"><img src="https://img.shields.io/badge/Belgeler-Rehber-555?style=for-the-badge" alt="Belgeler" /></a>

<a href="https://github.com/wangzan101/Mika"><img src="https://img.shields.io/github/stars/wangzan101/Mika?style=flat&logo=github&label=Star&color=FFD700" alt="Star" /></a> <a href="https://github.com/wangzan101/Mika/releases"><img src="https://img.shields.io/github/downloads/wangzan101/Mika/total?label=downloads&color=2ea043" alt="indirmeler" /></a> <a href="https://github.com/wangzan101/Mika/releases/latest"><img src="https://img.shields.io/github/v/release/wangzan101/Mika?include_prereleases&label=version" alt="sürüm" /></a> <a href="https://trendshift.io/repositories/326940#achievements"><img src="https://img.shields.io/badge/Trendshift-%231%20Kotlin%20daily%20%26%20weekly-555" alt="Trendshift: günün ve haftanın 1 numaralı Kotlin reposu" /></a>

<sub>Açık kaynak ve ücretsiz · Sunucu yok · Root yok</sub>

<img src="../media/readme/hero.webp" width="100%" alt="Mika tanıtım animasyonu: Mika logosu ve &quot;telefonunda yaşayan yapay zekâ asistanı&quot; sözüyle açılır; ardından &quot;yakındaki üç bubble tea dükkânını karşılaştır ve tablo yap&quot; de, sen telefonunda gezinmeye devam ederken Mika arka plan ekranında bir yemek siparişi uygulaması açar, dükkânları tek tek karşılaştırır ve bir tablo teslim eder; ardından üç gerçek ekran kaydı: web'de iki telefonu tablo hâlinde karşılaştırmak, Xiaohongshu'da görülen üç kafeyi Dianping'e kaydetmek ve bir faturanın grafiğini çizmek; son olarak yapabildiği sekiz tür iş" />

[English](../../README.md) · [简体中文](README.zh-CN.md) · [繁體中文](README.zh-Hant.md) · [日本語](README.ja.md) · [한국어](README.ko.md) · [Español](README.es.md) · Türkçe · [Tiếng Việt](README.vi.md) · [Português](README.pt.md) · [Русский](README.ru.md) · [Bahasa Indonesia](README.id.md) · [العربية](README.ar.md) · [فارسی](README.fa.md)

</div>

<table>
<tr>
<td align="center" width="20%" valign="top">📱<br/><b>Ekranına dokunmaz</b><br/><sub>Sen telefonunu kullanırken ayrı bir arka plan ekranında çalışır</sub></td>
<td align="center" width="20%" valign="top">🧩<br/><b>Her uygulamayla çalışır</b><br/><sub>Ekranı okur ve butonları bir insan gibi bulur, uygulama başına entegrasyon gerekmez</sub></td>
<td align="center" width="20%" valign="top">📲<br/><b>Kur ve kullan</b><br/><sub>Tek bir APK: root yok, sürekli takılı duran bir bilgisayar yok</sub></td>
<td align="center" width="20%" valign="top">🔒<br/><b>Verilerin telefonunda kalır</b><br/><sub>Mika sunucusu yok; yalnızca seçtiğin modelle konuşur</sub></td>
<td align="center" width="20%" valign="top">🧠<br/><b>Kullandıkça gelişir</b><br/><sub>Tercihlerini hatırlar ve bitirdiği görevleri becerilere (skill) dönüştürür</sub></td>
</tr>
</table>

## Senin için neler yapabilir

Söylemen yeterli. Aşağıdakilerin hepsi bir test telefonundan gerçek ekran kaydı ya da ekran görüntüsü; sağda söyleyebileceğin başka şeyler var.

<sub>Demoların bazıları Çin'de yaygın uygulamaları kullanıyor: WeChat oradaki ana mesajlaşma uygulaması, Meituan yemek siparişi için, Xiaohongshu (RED) ve Dianping ise gidilecek yer bulmak için kullanılıyor. Mika onlara bağlı değil; telefonundaki her uygulama ve web sitesiyle çalışır.</sub>

<table>
<tr>
<td width="38%" align="center"><img src="../media/readme/app-capsule-order.webp" width="150" alt="Video izlerken kapsüle dokunup &quot;Meituan'dan geçen seferki yemeğin aynısını sipariş et&quot; demek; Mika Meituan'ı kapsülün küçük canlı görünümünde açar, o restoranı bulur ve ödemeden önce durup seni bekler; video hiç durmaz" /> <img src="../media/readme/app-ask-screen-save.webp" width="150" alt="Xiaohongshu'da bir kafe listesine bakarken kapsüle dokunup bu ekran hakkında sormak ve &quot;ilk üçünü Dianping'e kaydet&quot; demek; Mika arka planda Dianping'i açar ve onları tek tek kaydeder" /></td>
<td width="62%">
<h3>📱 Her uygulamayı kullanır</h3>
<p><b>Video izlerken kapsüle dokun: "Meituan'dan geçen seferki yemeğin aynısını sipariş et"</b><br/>Video oynamaya devam eder. Arka plan ekranında o restoranı bulur, siparişi seçer ve ödemeden önce onayın için durur; kapsül panelinde küçük bir canlı görünüm vardır.</p>
<p><b>Xiaohongshu'da bir kafe listesine bakarken kapsüle dokun, "Bu ekran hakkında sor": "İlk üçünü Dianping'e kaydet"</b><br/>Baktığın ekranı Dianping'e götürür, her yeri bulup kaydeder, aynı adlı dükkânları ve zincir şubelerini birbirinden ayırır, sonra hangilerini kaydettiğini söyler.</p>
<p>Şunları da söyleyebilirsin:</p>
<ul><li>"Grupta bugün neler konuşulduğunu özetle"</li><li>Mika'yı varsayılan dijital asistan yap ve o anki ekranla çağırmak için güç düğmesine uzun bas</li></ul>
<p><sub>Her uygulamayla çalışır, root ve uygulama başına entegrasyon gerekmez; girişler, doğrulama kodları ve ödemeler sana bırakılır.</sub></p>
</td>
</tr>
<tr>
<td width="38%" align="center"><img src="../media/readme/web-compare-phones.webp" width="150" alt="Arka plandaki tarayıcı web sayfalarını geziyor ve sohbette iki telefonun karşılaştırma tablosu beliriyor" /></td>
<td width="62%">
<h3>🌐 Web'de gezinir</h3>
<p><b>"iPhone 17 Pro ile Xiaomi 17 Pro'nun fiyatını, pilini ve ekranını internette karşılaştır, bana tablo gönder"</b><br/>Arka plandaki tarayıcıda resmî siteleri ve incelemeleri okur, sohbete kaynakları ve sayıların ölçülme biçimindeki farkları da içeren bir karşılaştırma tablosu koyar.</p>
<p>Şunları da söyleyebilirsin:</p>
<ul><li>"İnsanların bu kulaklıklar hakkında ne dediğine bak, artılarını, eksilerini ve sık görülen sorunları özetle"</li><li>"Bu makalenin PDF'ini indir ve Türkçeye çevir"</li><li>"Üç robot süpürgenin fiyatlarını ve kötü yorumlarını bir Excel tablosunda karşılaştır"</li></ul>
<p><sub>Yerleşik, masaüstü sınıfı bir tarayıcı: giriş yaptığın sitelerde oturumunu açık tutar, indirir ve yükler; bot kontrollerini sana bırakır.</sub></p>
</td>
</tr>
<tr>
<td width="38%" align="center"><img src="../media/readme/files-bill-chart.webp" width="150" alt="Bir fatura gönder, Mika Python çalıştırıp bir harcama grafiği çizsin" /> <img src="../media/readme/files-receipts-pdf.webp" width="150" alt="Galeriden bu ayın fiş fotoğraflarını seçip sohbette tek bir PDF'te topluyor" /></td>
<td width="62%">
<h3>🧮 Dosyalar ve hesaplama</h3>
<p><b>Bir fatura gönder: "Geçen ay param nereye gitti? Bir grafik çiz"</b><br/>Telefonda Python çalıştırır ve bir grafikle birkaç çıkarım içeren bir cevap verir.</p>
<p><b>"Galerimde bu ayın fiş fotoğraflarını bul ve hepsini tek bir PDF'te topla"</b><br/>Fişleri doğrudan galeriden seçer, bir PDF hazırlar ve göz atmaya hazır hâlde sohbete gönderir.</p>
<p>Şunları da söyleyebilirsin:</p>
<ul><li>"Bu kaydı yazıya dök ve toplantı notuna çevir"</li><li>"Bu ekran görüntülerindeki tabloları tek bir Excel tablosunda birleştir"</li></ul>
<p><sub>Her sohbetin Python, Node ve shell çalıştıran bir Linux sandbox'ı var; sonuçlar telefonun Download/Mika klasörüne kaydedilir.</sub></p>
</td>
</tr>
</table>

<table>
<tr>
<td align="center" width="25%" valign="top"><img src="../media/readme/gen-poster.webp" width="180" alt="Sohbette bir kitap kulübü için bej renkli, davetiye tarzı bir afiş beliriyor; telefonlar için bir PNG ve baskı için A4 bir PDF ile birlikte" /><br/><b>🎨 Görseller ve videolar</b><br/><sub>"Bu hafta sonunun kitap kulübü için bir afiş yap"<br/>Üstüne baskıya hazır A4 bir PDF</sub></td>
<td align="center" width="25%" valign="top"><img src="../media/readme/phone-auto-answer.webp" width="180" alt="AI aramalarının yanıtlama sekmesi: otomatik yanıtlama beklemede; kime yanıt verileceği, ne kadar bekleneceği, her zaman kendin yanıtlayacağın kişiler, karşılama mesajı ve yapay zekâ için talimat ayarları" /><br/><b>📞 Aramaları yanıtla ve arama yap</b><br/><sub>Senin yerine aramaları yanıtlar, iş halletmek için arama yapar<br/>Kapattıktan sonra bir özet ve yapılacaklar listesi gelir</sub></td>
<td align="center" width="25%" valign="top"><img src="../media/readme/data-app-usage.webp" width="180" alt="Son 7 günde en çok hangi uygulamaların kullanıldığı sorulunca Mika telefonun kullanım istatistiklerini doğrudan okur ve saniyeler içinde sıralar" /><br/><b>🗂️ Telefon verileri</b><br/><sub>"Son 7 günde en çok hangi uygulamaları kullandım?"<br/>Hiçbir uygulama açılmadan, saniyeler içinde sıralanır</sub></td>
<td align="center" width="25%" valign="top"><img src="../media/readme/auto-daily-issues.webp" width="180" alt="&quot;Her sabah 8'de GitHub'da wangzan101/Mika'daki yeni issue'lara bak, hataları ayıkla ve sırala&quot; de; Mika sıralama kurallarında seninle anlaşır ve her gün 08:00'de çalışan zamanlanmış bir görevi onaylar" /><br/><b>⏰ Otomasyon</b><br/><sub>"Her gün 8'de yeni issue'lara bak ve hataları sırala"<br/>Zamanında çalışan bir zamanlanmış görev kurar</sub></td>
</tr>
</table>

Şunları da söyleyebilirsin:

- **Üret**: bir fotoğraf gönder, "arka planı bir plajla değiştir"; "bu fotoğraftan 5 saniyelik bir video yap" <sub>(görseller OpenAI veya Gemini ile, videolar Volcengine Ark Seedance ile, hepsi kendi anahtarınla)</sub>
- **Aramalar**: "Tamirciyi ara ve yarın klimayı tamire saat kaçta gelebileceğini sor"; bir aramadan sonra takip mesajı taslağı hazırla <sub>(OpenAI Realtime veya Volcengine Ark Doubao ile gerçek zamanlı ses)</sub>
- **Telefon verileri**: "Yarınki toplantıyı 4'e al ve davet edilen herkese mesaj at", "Az önceki doğrulama kodu neydi?", "Rahatsız Etmeyin'i aç ve yarın 7'de kapat" <sub>(SMS, arama kaydı, kişiler, takvim, fotoğraflar, sağlık verileri, sistem ayarları; silmeden ya da mesaj atmadan önce sana sorar)</sub>
- **Otomasyon**: "Bu alışveriş uygulamalarında günlük girişlerimi yap, bundan sonra da her gün 8'de", "Bunun fiyatı 50 dolardan fazla düşünce bana haber ver", "Her sabah hava durumuna bak, sadece yağmur yağacaksa bana hatırlat"

## Her yerden çağır

<table>
<tr>
<td align="center" width="26%"><img src="../media/readme/remote-wechat.webp" width="180" alt="WeChat'te Mika'ya &quot;GitHub'da wangzan101/Mika'nın kaç yıldızı olduğuna bak ve bana ekran görüntüsü gönder&quot; yazmak; Mika arka planda bakar ve metni ve ekran görüntüsünü WeChat'e geri gönderir" /><br/><b>Dışarıda mısın? WeChat'ten tek satır gönder</b><br/><sub>Sonuçlar WeChat'e geri gelir; Feishu da olur</sub></td>
<td align="center" width="74%"><img src="../media/readme/remote-computer.webp" width="700" alt="Solda bilgisayardaki Claude bir görevi tek cümleyle devrediyor; sağda telefondaki Mika arka plan ekranında bir SUV satış grafiği açıyor ve sonuç bilgisayara geri dönüyor" /><br/><b>Bilgisayarındaki AI ajanları ona görev verebilir</b><br/><sub>Claude Code veya Codex'te tek cümle, iş telefonda yapılır (<a href="../computer.en.md">Mika'yı bilgisayardan kullanmak</a>)</sub></td>
</tr>
</table>

| Nereden | Nasıl |
|---|---|
| **Yüzen kapsül** | Herhangi bir uygulamada kapsüle dokun ve baktığın şeyi göndermek için **Bu ekran hakkında sor**'u seç: "nasıl cevap vereyim?", "bu yerleri kaydet"; yazarak ya da konuşarak da kullanabilirsin |
| **Güç düğmesine uzun basma** | Mika varsayılan dijital asistan olduğunda, uzun basınca o anki ekran ekli olarak çağrılır |
| **Telefon aramaları** | Senin yerine aramaları yanıtlar ve arama yapar, sonra bir özet ve takip mesajları yazar |

## Üç adımda başla

1. **Kur**: APK'yı [Releases](https://github.com/wangzan101/Mika/releases/latest) sayfasından indir.
2. **Bir model bağla**: Settings › Model (Ayarlar › Model) bölümünde bir API anahtarı gir ya da bir ChatGPT, xAI veya OpenRouter hesabıyla giriş yap ([modeller ve giriş](../models.en.md)). Modeller sağlayıcının fiyatlarıyla ücretlendirilir; Mika'nın kendisi ücretsizdir.
3. **Telefon uygulamalarını kullandırmak için**: Ayarlar'daki "Set up phone control" (Telefon kontrolünü kur) sihirbazını izle ve telefonda kablosuz hata ayıklamayı (wireless debugging) bir kez eşleştir ([kurulum rehberi](../setup-guide.en.md)). Yalnızca sohbet, web ve dosyalar istiyorsan bu adımı atla.

Sonra şunu söylemeyi dene: "Yarın sabah 9:40 ve 10:00 için alarm kur".

> 💡 Yanında bir bilgisayar mı var? Bunu bilgisayardaki AI ajanına gönder, her şeyi senin için kursun:<br/>
> `Follow https://github.com/wangzan101/Mika/blob/main/docs/install-with-agent.en.md to install Mika on the Android phone connected over USB.`

## Dahası

<table>
<tr>
<td align="center" width="25%"><img src="../media/readme/skip-splash-ad.webp" width="150" alt="Açılış reklamı otomatik olarak geçiliyor" /><br/><sub>Açılış reklamları göz açıp kapayıncaya kadar geçilir</sub></td>
<td align="center" width="25%"><img src="../media/readme/ask-screen-reply.webp" width="150" alt="Bir kısa mesaj geliyor; kapsüle dokunup bu ekran hakkında &quot;nasıl cevap vereyim?&quot; diye soruluyor ve Mika birkaç durum için cevap önerileri sunuyor" /><br/><sub>Bu ekran hakkında sor: "nasıl cevap vereyim?"</sub></td>
<td align="center" width="25%"><img src="../media/readme/teach-skill.webp" width="150" alt="Mika'ya bir araba uygulamasında SUV satış sıralamasına bakmayı öğretmek; tek bir gösterimden sonra adımları bir beceriye dönüştürüyor" /><br/><sub>Bir kez göster, öğrensin</sub></td>
<td align="center" width="25%"><img src="../media/readme/memory-preference.webp" width="150" alt="&quot;Bundan sonra kahvem hep az buzlu olsun&quot; de, hafıza sayfasında yeni bir tercih belirir" /><br/><sub>Bir kez söyle, hep hatırlasın</sub></td>
</tr>
</table>

- **Çalışırken konuş**: görev sürerken istediğin an ekleme yap, düzelt ya da durdur; durdurduktan sonra "devam et" dersen kaldığı yerden sürdürür.
- **Kayıtlı ve çok adımlı görevler**: sık söylediğin şeyleri boşlukları olan şablonlar olarak kaydet; birkaç adımı zincirle, sırayla yapsın.
- **Basılı tutup konuş**: telefonun yerleşik konuşma tanıması, bir düzineden fazla konuşma sağlayıcısı ya da çevrimdışı bir ses paketi.
- **Genişletmeler**: MCP sunucuları (Notion, GitHub ve daha fazlası, rehberli kurulumla) ve eklentiler; bir Feishu botu ([Feishu](../feishu.en.md)).
- **Her adımı gör**: her adımda neye dokunduğunu ve ne yazdığını yeniden oynat; güne ve sağlayıcıya göre token kullanımı.

Mika varsayılan olarak **Sorma modunda (Ask mode)** çalışır: yalnızca para harcamadan önce (sipariş verme, ödeme) sana sorar, diğer her şeyi doğrudan yapar. İstersen **Otonom moda (Autonomous mode)** geçebilirsin ([Sorma ve Otonom modlar](../modes.en.md)). Her özelliğin ayrıntıları için [ayrıntılı özelliklere](../features.en.md) bak.

<details>
<summary>Yerleşik kullanım bilgisi olan uygulamalar ve web siteleri (listede olmayanlar da çalışır)</summary>

Tam liste, İngilizce README'deki [And more](../../README.md#and-more) bölümünde ve yerleşik bilgiyle birlikte otomatik olarak güncelleniyor.

</details>

<details>
<summary>Desteklenen model sağlayıcıları</summary>

Yerleşik sağlayıcı ön ayarlarının ve "Custom" (Özel) ile bağlanabilen API türlerinin tam listesi İngilizce README'deki [And more](../../README.md#and-more) bölümünde ve kodla birlikte otomatik olarak güncelleniyor.

Anahtar kullanmadan bir ChatGPT (Plus / Pro), xAI / Grok veya OpenRouter hesabıyla da giriş yapabilirsin. Model ekleme adımları ve her girişle ilgili bilinmesi gerekenler [modeller ve giriş](../models.en.md) sayfasında.

</details>

## Hangi telefonlar

Sohbet, web ve dosyalar Android 10'dan itibaren çalışır; uygulamaları kullanmak için Android 12 gerekir ve **Android 14+ önerilir**. Telefonunun yeterli olup olmadığından emin değil misin? Settings › Recovery & repair › **Compatibility self-check** (Ayarlar › Kurtarma ve onarım › Uyumluluk öz kontrolü) çalıştır: yaklaşık bir dakika sürer ve sonuçları tek dokunuşla [bize gönderebilirsin](https://github.com/wangzan101/Mika/issues/new?template=device-report.yml).

<details>
<summary>Ayrıntılı gereksinimler</summary>

| | Gereksinim |
|---|---|
| Sohbet, web, dosyalar | Android 10 veya üzeri |
| Telefon uygulamalarını kullanma | Android 12 veya üzeri; **Android 14+ önerilir** (arka plan ekranının kendi odağı olduğu için ana ekranda yazmana engel olmaz ve farklı sohbetlerdeki görevler aynı anda çalışabilir) |
| Linux sandbox | arm64 cihazlar |
| AI aramaları | Telefonun arama sesine bağlıdır; birkaç modelde karşı taraf yapay zekâyı duyamaz |

</details>

## Gizlilik ve güvenlik

- **Mika sunucusu yok**: söylediklerin ve ekranındakiler yalnızca kurduğun model sağlayıcısına gider; API anahtarları ve anılar telefonda şifreli saklanır, sohbetler ve çalışma kayıtları cihazda kalır, güncelleme kontrolleri yalnızca GitHub'a bağlanır.
- Hafıza yalnızca açıkça söylediğin tercihleri ve iş yapma biçimlerini tutar; bunları görebilir, düzenleyebilir ya da silebilirsin. Şifreler, doğrulama kodları ve kart numaraları asla saklanmaz.
- Üçüncü taraf uygulamaları ve web sitelerini otomatik olarak kullanmak onların kullanım koşullarına aykırı olabilir, bu yüzden kendi muhakemeni kullan. Önemli işler için Sorma modunu kullan ve sonuçları kontrol et ([sorumluluk reddi](../disclaimer.en.md)).

<details>
<summary><b>SSS</b></summary>

**Kablosuz hata ayıklama kendiliğinden mi kapandı?** Android, Wi-Fi değiştirdiğinde ya da telefonu yeniden başlattığında onu kapatır. İzin verirsen Mika onu kendisi yeniden açar; yine de bağlanamazsa "Set up phone control" bölümüne dönüp tekrar eşleştir.

**Telefonumda kablosuz hata ayıklamayı bulamıyorum?** Bazı telefon sistemlerinde bu özellik yoktur. Telefon yardımcısını bunun yerine USB ile bir bilgisayardan başlatabilirsin; bkz. [kurulum rehberi](../setup-guide.en.md).

**Bazı ekranlar okunamıyor ya da görüntüsü alınamıyor mu?** Ödeme ve şifre girişi gibi sayfalar ekran görüntüsünü engeller, bu yüzden Mika orada işi sana bırakır.

**Kendi bilgisayarımda çalışan bir modeli kullanabilir miyim?** Evet: sağlayıcı olarak "Custom" seç ve yerel ağındaki adresini gir.

**Uygulama Türkçe mi?** Evet. Uygulama arayüzü Türkçe, İngilizce, Arapça, Farsça, Basitleştirilmiş Çince, Geleneksel Çince, Japonca, Korece, İspanyolca, Portekizce, Rusça, Endonezce ve Vietnamca dillerinde; sistem dilini izler ve Settings › Language (Ayarlar › Dil) bölümünden değiştirilebilir. Yerleşik uygulama ve web sitesi bilgisi Çince yazılmış, ama bu seni sınırlamaz: model onu rahatça okur ve sen Mika ile Türkçe konuşabilirsin.

**Güncellemeler nereden geliyor?** Yalnızca bu reponun [Releases](https://github.com/wangzan101/Mika/releases) sayfasından; uygulama içinde About › Check for updates (Hakkında › Güncellemeleri kontrol et) bölümünden de yükseltebilirsin.

Daha fazla cevap [SSS](../faq.en.md) sayfasında.

</details>

## Nasıl çalışır

Telefon yardımcısı kablosuz hata ayıklama üzerinden başlatılır (bir kez eşleştirmek yeter) ve uygulamaları ayrı bir sanal ekranda açar; Mika arayüz yapısını okur, bu yetmediğinde bir ekran görüntüsüne bakar ve sonra neye dokunacağına karar verir. Tasarımın tamamı [mimari notlarında](../dev/architecture.md).

<details>
<summary>Diyagram</summary>

```mermaid
flowchart LR
    you["Söylediğin şey"] --> mika["Mika<br/>(telefonunda)"]
    mika <--> model["Seçtiğin model sağlayıcısı"]
    mika --> screen["Arka plan ekranı<br/>telefon yardımcısı + erişilebilirlik"] --> apps["Telefondaki uygulamalar"]
    mika --> web["Yerleşik tarayıcı"] --> sites["Web siteleri"]
    mika --> data["Telefon verileri<br/>SMS, takvim, kişiler…"]
    mika --> box["Linux sandbox"]
    mika --> call["Aramalar<br/>gerçek zamanlı ses"]
```
</details>

## Topluluk ve katkı

- **Belgeler**: tüm belgeler ve önerilen okuma sırası [belge dizininde](../README.en.md)
- **Topluluk**: [X grup sohbetine](https://x.com/i/chat/group_join/g2116926829198246025/48B52j5svL) katıl; yazara WeChat'ten ulaşmak için uygulamada About › Contact the author (Hakkında › Yazarla iletişim) altındaki QR kodu okut (isteğinde Mika'dan bahset)
- **Yazarı takip et**: X [@wangzan101](https://x.com/wangzan101)
- **Sorun bildir**: [bir issue aç](https://github.com/wangzan101/Mika/issues/new/choose); uygulamadaki About › Send feedback (Hakkında › Geri bildirim gönder) tanılama bilgisi ekleyebilir
- **Katkıda bulun**: başlamanın en kolay yolu bir uygulama ya da web sitesi için kullanım bilgisi eklemek (düz metin, kod gerekmez); kod katkıları da memnuniyetle karşılanır, bkz. [katkı rehberi](../../.github/CONTRIBUTING.md)

<p align="center">⭐ Mika sana zaman kazandırıyorsa ona bir yıldız ver; daha fazla insanın onu bulmasına yardımcı olur.</p>

## Yıldız geçmişi

<a href="https://star-history.com/#wangzan101/Mika&Date">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="https://api.star-history.com/svg?repos=wangzan101/Mika&type=Date&theme=dark&v=20261125-2135" />
    <img alt="Yıldız geçmişi grafiği" src="https://api.star-history.com/svg?repos=wangzan101/Mika&type=Date&v=20261125-2135" width="600" />
  </picture>
</a>

## Katkıda bulunanlar

Mika'yı geliştirmeye yardım eden herkese teşekkürler:

<a href="https://github.com/wangzan101/Mika/graphs/contributors">
  <img src="https://contrib.rocks/image?repo=wangzan101/Mika&max=100&columns=12" alt="Katkıda bulunanlar" />
</a>

## Lisans

[Apache-2.0](../../LICENSE) · [NOTICE](../../NOTICE) · [Üçüncü taraf bileşenler](../../licenses/THIRD_PARTY_NOTICES.md)
