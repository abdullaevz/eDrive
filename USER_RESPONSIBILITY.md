# eDrive — istifadəçi məsuliyyəti

> 🏠 [README](README.md) · 👤 [İstifadəçi məsuliyyəti](USER_RESPONSIBILITY.md) · 🔒 [Məxfilik](PRIVACY.md) · 📜 [Şərtlər](TERMS.md) · 📝 [Dəyişikliklər](CHANGELOG.md) · ⚠️ [Məlum problemlər](KNOWN_ISSUES.md) · 🚀 [Release](RELEASING.md)

Son yenilənmə: 2026-12-21. Hüquqi şərtlər üçün [TERMS.md](TERMS.md), məlumatların necə işləndiyi üçün [PRIVACY.md](PRIVACY.md).

## Əsas prinsip

eDrive-ın öz serveri yoxdur və **zero knowledge** (heç kim, tərtibatçı da Google da, məzmunu oxuya bilməz) prinsipi ilə işləyir. Faylları açan açar yalnız sizdədir. Bunun qaçılmaz qarşılığı: **itirilmiş açarı bərpa edə biləcək üçüncü tərəf yoxdur.** Açarın, bərpa sənədlərinin və onların saxlanması sizin məsuliyyətinizdir.

## Necə işləyir (qısa)

- **DEK** (Data Encryption Key, məlumat şifrələmə açarı): vault yaranan anda təsadüfi yaranan əsas açar. Faylların açarları və adları onunla qorunur. Heç vaxt dəyişmir və paroldan hesablanmır.
- **Təhlükəsizlik açarı:** sizin yadda saxladığınız parol (ən azı 12 simvol). Ondan alınan KEK (Key Encryption Key) DEK-i kilidləyir. Nəticə Drive-dakı `eDrive Storage/vault.json` faylındadır. Açarın özü heç yerə yazılmır.
- **PIN** (Personal Identification Number): yalnız bu telefonda tətbiqin ekran kilididir. Faylları şifrələmir.
- Gündəlik istifadədə DEK telefonun Keystore-unda saxlanılır, açar soruşulmur.

## Sizin məsuliyyətiniz

| Nə | Niyə |
|---|---|
| Təhlükəsizlik açarını yadda saxlamaq | Onu bərpa edən yoxdur |
| Açar sənədini (PDF) və bərpa faylını (JSON) təhlükəsiz yerdə saxlamaq | Onlar açarı **açıq mətnlə** ehtiva edir |
| `vault.json`-u Drive-dan silməmək | Onsuz fayllar açılmır (aşağıya bax) |
| Yükləmədən əvvəl faylların yeganə nüsxəsini yalnız eDrive-da saxlamamaq | Tətbiq hələ inkişaf mərhələsindədir |
| Açar dəyişəndən sonra yeni sənədləri saxlamaq və köhnələri məhv etmək | Köhnə sənəd köhnə açarı geri qaytarır |
| Endirilən (şifrəsiz) faylların qorunması | Qalereyaya və ya qovluğa çıxarılan fayl artıq şifrəli deyil |
| Google hesabınızın təhlükəsizliyi | Drive-a çıxışı olan şəxs şifrəli faylları və `vault.json`-u əldə edir |

## Bərpa sənədləri

Vault yaranan və ya açar dəyişən anda tətbiq iki fayl saxlamağı **məcburi** edir (saxlamadan pəncərəni bağlamaq olmur):

- **Açar sənədi (PDF):** e-poçt, Təhlükəsizlik açarı (açıq mətnlə), `keyId` və `vault.json`-un nüsxəsi.
- **Bərpa faylı (`eDrive-berpa-….json`):** eyni məlumat maşın üçün: `{ "format": "edrive-recovery", "securityKey": "...", "vault": { ... } }`.

Android 10+ cihazlarda hər ikisi bir düymə ilə `Download/eDrive-berpa/` qovluğuna yazılır, istənilən halda başqa qovluq seçmək olar (Android 8–9-da yeganə yol). Hesab menyusundakı **"Bərpa fayllarını saxla"** ilə cari açarı təsdiqləyib istənilən vaxt yenidən saxlamaq olar.

**Diqqət:** bu fayllardan birini əldə edən və Drive-dakı şifrəli fayllara çata bilən şəxs **hamısını aça bilər.**
- PDF-i çap edib təhlükəsiz yerdə saxlayın.
- JSON-u buludla sinxronlaşan qovluqda saxlamayın. Bəzi telefonlar `Downloads`-u avtomatik buluda (Google Şəkillər, Drive, OneDrive və s.) göndərir.
- Faylları mesajlaşma tətbiqi ilə göndərməyin.
- Açarı yaddaşda saxladığınız sənədi paylaşmayın.

Bu qərar bilərəkdən verilib: zero knowledge olduğuna görə bərpa sənədlərini saxlamaq istifadəçi məsuliyyətidir, açarın fayla yazılması isə parolu unudan üçün bərpanı mümkün edir.

## Bərpa necə işləyir

Bərpa faylı etibar olunmur, tətbiq onu yoxlayır:

1. Fayldakı (və ya əl ilə yazılan) açar faylın başlığını açmalıdır.
2. Bu cihazda vault varsa, başlıq eyni vault-a (`keyId`) aid olmalıdır.
3. Yeni cihazda isə açar Drive-dakı şifrəli faylları açmalıdır.

Yalnız bundan sonra tətbiq `vault.json`-u Drive-a və cihaza yazır. Bərpa iki yerdən başlayır:
- **Kilid pəncərəsində** "Bərpa faylından" (Drive-dakı `vault.json` korlanıb və ya açar açılmır).
- **Drive-a qoşulanda**, `vault.json` yoxdur, amma şifrəli fayllar var. Belə halda tətbiq yeni vault yaratmır, çünki yeni açar köhnə faylları həmişəlik açılmaz edər.

**Köhnə fayl köhnə açarı qaytarır.** Hər fayl yarandığı anki açara aiddir. Açarı dəyişdikdən sonra köhnə fayldan bərpa etsəniz, Drive-dakı açar da köhnəyə qayıdır.

## Açarı dəyişmək və bir neçə cihaz

- Açarı dəyişəndə tətbiq əvvəl Drive-dakı `vault.json`-u oxuyur. Başqa cihazda artıq dəyişibsə, köhnə açarla dəyişmək **rədd olunur**, ən son açar tələb olunur.
- Digər cihaz açılışda və ya yükləmə zamanı dəyişikliyi görəndə **vault bağlanır** və yeni açar soruşulur (PIN ilə yenidən girişdə də). Cihazdakı şifrəli fayllar yükləməyə davam edir.
- Aşkarlama **yalnız internetlə** işləyir. Oflayn cihaz dəyişikliyi görmür və köhnə açarla işləyə bilər.
- Eyni anda iki cihazda açar dəyişsəniz, son yazan qalır.

## Açarı dəyişmək nəyi **etmir**

DEK dəyişmir. Ona görə:
- Köhnə açar + köhnə `vault.json` nüsxəsi (köhnə PDF, Drive-ın köhnə versiyası, köhnə bərpa faylı) **bütün faylları, yeni yüklənənləri də, açır.**
- Açar dəyişmək artıq çıxarılmış DEK-ə sahib cihazı və ya sızmış sənədi ləğv etmir.
- Sızmış sənədə qarşı yeganə tam qoruma DEK-i dəyişib faylları yenidən şifrələməkdir. Bu hələ yoxdur (KNOWN_ISSUES-da qeyd olunub).

## İtirmə halları

| Vəziyyət | Nəticə |
|---|---|
| Açarı unutdunuz, PDF və ya JSON var | Bərpa olunur (açar sənəddədir) |
| Açarı unutdunuz, sənəd yoxdur, qoşulu telefon var | Telefon işləməyə davam edir, açarı sənədə yazın. Yeni telefonda qoşula bilməzsiniz |
| `vault.json` Drive-dan silinib, qoşulu telefon var | Telefon bağlanır, "vault.json tapılmadı" pəncərəsi açılır. Açarı yazsanız, telefondakı nüsxə Drive-a qayıdır; açar yoxdursa bərpa faylı lazımdır |
| `vault.json` silinib, qoşulu telefon yoxdur, bərpa faylı və ya PDF var | Bərpa olunur |
| `vault.json` silinib, Drive-ın zibil qutusunda qalır | Zibil qutusundan qaytarın (adətən 30 gün) |
| `vault.json` silinib, telefon, bərpa faylı və PDF yoxdur | Parolu bilsəniz də **bərpa mümkün deyil**, DEK yalnız orada idi |
| Açar + PDF + bərpa faylı itdi | Fayllar həmişəlik bağlıdır |

## Məlum məhdudiyyətlər

- Drive-a yazma çıxışı olan şəxs `vault.json`-u korlasa, telefonlar kilidlənir. Bərpa faylından düzəldilir.
- Drive-da `vault.json` silinsə, vault bağlanır; açarla yerli nüsxədən və ya bərpa faylından bərpa olunur.
- Açar dəyişdiyini aşkarlama mexanizmi sadədir (başlıq fərqi), sayğac gələcəkdə əlavə olunacaq.
- Bərpa və ixrac ekranlarının bir hissəsi real cihazda yoxlanılıb (açar dəyişməsi, "vault.json tapılmadı"); fayl yazması testlərlə örtülməyib. Tətbiq “olduğu kimi” verilir.

Tam siyahı: [KNOWN_ISSUES.md](KNOWN_ISSUES.md). Ümumi baxış: [README.md](README.md).

## Qısa yoxlama siyahısı

- [ ] Təhlükəsizlik açarını yadda saxlayıram.
- [ ] Açar sənədini (PDF) çap edib təhlükəsiz yerdə saxlamışam.
- [ ] Bərpa faylını (JSON) buluda getməyən yerdə saxlamışam.
- [ ] Açarı dəyişəndə yeni sənədləri saxlayıb köhnələri məhv edirəm.
- [ ] Drive-dakı `eDrive Storage/vault.json` faylına toxunmuram.
