<div align="center">

<img src="docs/logo.png" alt="eDrive logosu" width="120">

# eDrive

**Fayllarınız telefonunuzda şifrələnir, yalnız öz Google Drive-ınıza yüklənir.**
Ayrıca server yoxdur. Açar yalnız sizdə qalır.

[![Download APK](https://img.shields.io/badge/Download-APK-3DDC84?style=for-the-badge&logo=android&logoColor=white)](https://github.com/abdullaevz/eDrive/releases/latest)

![Android 8+](https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?logo=kotlin&logoColor=white)
![Şifrələmə](https://img.shields.io/badge/AES--256--GCM-Argon2id-0A7B83)
![Zero knowledge](https://img.shields.io/badge/zero--knowledge-server%20yoxdur-1F6FEB)
![License](https://img.shields.io/badge/license-MIT-blue)

[Necə işləyir](#how) ·
[Təhlükəsizlik](#security) ·
[İstifadəçi məsuliyyəti](#responsibility) ·
[Məxfilik](#privacy) ·
[Məlum problemlər](#issues) ·
[Dəyişikliklər](#changes) ·
[Yığmaq](#build)

</div>

---

## 📌 Nə üçündür

Buludda saxlanan fayllar adətən xidmət tərəfindən oxuna bilir. **eDrive** faylları göndərməzdən əvvəl telefonun özündə şifrələyir. Drive-a yalnız oxunmaz məlumat çatır: məzmun, fayl adları və miniatürlər şifrəlidir. Onları yalnız **Təhlükəsizlik açarını** bilən aça bilir. Bu açarı nə Google, nə də tərtibatçı bilir.

| | |
|---|---|
| ☁️ **Sizin Drive-ınız** | Fayllar öz Google Drive-ınızdadır. Tətbiqin serveri, hesab sistemi, analitikası yoxdur. |
| 🖼️ **Tam qalereya** | Qalereya, qovluqlar, şəkil və video baxışı tətbiqin içindədir. Açılan fayl yaddaşda deşifrə olunur, diskə açıq yazılmır. |
| 📱 **Bir neçə telefon** | Eyni Drive-a qoşulub açarı yazanda bütün fayllar və qovluqlar geri gəlir. |
| 🧰 **Bərpa** | Açar sənədi (PDF) və bərpa faylı (JSON) ilə `vault.json` itsə də vault bərpa olunur. |
| 🔓 **Açıq mənbə** | Kod açıqdır. Təhlükəsizlik gizlilikdən yox, açardan asılıdır. |

## ✨ İmkanlar

- **Şifrəli yükləmə:** şəkil, video və sənədlər arxa fonda yüklənir, uğursuz olanlar üçün "problemli fayllar" siyahısı var.
- **Qovluqlar:** `eDrive Storage` daxilində real Drive qovluqları (5 səviyyəyə qədər). Fayl və qovluqları seçib köçürmək, adını dəyişmək, silmək olar.
- **Baxış:** tətbiqdaxili şəkil və video pleyer (şifrəli mənbədən), süzgəc (şəkil/video, format, yönəliş, sıralama), toplu seçim, endirmə.
- **Giriş:** 4 rəqəmli PIN və ya barmaq izi. PIN yalnız bu telefondakı qapıdır.
- **Qoruma:** ekran görüntüsü bloklanır, 60 saniyədən çox fonda qalan tətbiq kilidlənir, Android ehtiyat nüsxəsi söndürülüb.
- **Açar idarəsi:** Təhlükəsizlik açarını dəyişmək, bərpa fayllarını yenidən saxlamaq (hesab menyusu).

---

<a id="how"></a>

## 🔐 Necə işləyir

### Açarlar

```mermaid
flowchart LR
    K["🔑 Təhlükəsizlik açarı<br/>(yalnız sizin yadda)"] -- Argon2id --> KEK["KEK<br/>açarı sarıyan açar"]
    KEK -- "AES-256-GCM ilə sarır" --> DEK["DEK<br/>əsas açar (təsadüfi)"]
    DEK -- sarır --> FK["hər faylın öz açarı"]
    FK -- "AES-256-GCM" --> F["📄 fayl məzmunu (.edrv)"]
    DEK -- şifrələyir --> M["📝 ad və miniatür (.meta)"]
    PIN["PIN / barmaq izi"] -. "yalnız proqram qapısı" .-> APP["📱 tətbiq"]
```

- **DEK** (Data Encryption Key) vault yaranan anda təsadüfi yaranır və **heç vaxt dəyişmir**. Paroldan hesablanmır.
- **Təhlükəsizlik açarı** (ən azı 12 simvol) Argon2id (64 MiB, 3 iterasiya) ilə **KEK**-ə (Key Encryption Key) çevrilir. KEK yalnız DEK-i kilidləyir.
- Kilidli DEK Drive-da `eDrive Storage/vault.json` faylındadır (özündə sirr yoxdur). Açarın özü heç yerə yazılmır.
- Gündəlik istifadədə DEK telefonun **Android Keystore**-u ilə sarılı saxlanılır, ona görə açarı hər dəfə yazmaq lazım deyil.
- Açarı dəyişəndə fayllar yenidən şifrələnmir: yalnız eyni DEK yeni açarla sarılır.

### Fayl yolu

```mermaid
sequenceDiagram
    participant U as 👤 Siz
    participant P as 📱 Telefon
    participant D as ☁️ Google Drive
    U->>P: Fayl seç
    P->>P: Fayl öz təsadüfi açarı ilə şifrələnir (64 KiB hissələrlə, AES-256-GCM)
    P->>P: Fayl açarı DEK ilə sarılıb başlığa yazılır
    P->>P: Ad, ölçü və miniatür .meta-da DEK ilə şifrələnir
    P->>D: Arxa fonda id.edrv + id.meta (yalnız şifrəli)
    Note over D: Google yalnız oxunmaz baytlar görür
    U->>P: Faylı aç
    P->>D: Şifrəli nüsxə endirilir
    P->>P: DEK ilə yaddaşda deşifrə olunur
```

### Addım-addım

1. **Hesab.** İstifadəçi adı və 4 rəqəmli PIN. PIN yalnız bu telefondakı qapıdır. 5 yanlış cəhddən sonra gözləmə artır (1 dəq → 5 dəq → 15 dəq → 1 saat).
2. **Drive-a qoşulma.** İlk qoşulanda Təhlükəsizlik açarı təyin edilir. Dərhal **açar sənədi (PDF)** və **bərpa faylı (JSON)** saxlamaq məcburidir.
3. **Yükləmə.** Fayl telefonda şifrələnir, sonra `<id>.edrv` və `<id>.meta` kimi Drive-a gedir.
4. **Baxış.** Drive ilə lokal indeks sinxronlaşır. Miniatür və fayl DEK ilə yaddaşda deşifrə olunur.
5. **Yeni telefon.** Eyni Drive-a qoşulub açarı yazırsınız: `vault.json`-dan DEK açılır, bütün fayllar və qovluqlar qayıdır.
6. **Ayrılma.** Drive-dan ayrılanda telefondakı bütün izlər silinir. Drive-dakı fayllara və qalereya orijinallarına toxunulmur.

### Bir neçə telefon

Hər telefonun `vault.json` nüsxəsi var, Drive-dakı isə əsasdır. Tətbiq onları `keyId` ilə müqayisə edir:

| Vəziyyət | Nə olur |
|---|---|
| Açar başqa telefonda dəyişib | Bu telefon **bağlanır**, yeni açar soruşulur (PIN ilə girişdə də). Yükləmə növbəsi davam edir. |
| Köhnə açarla dəyişməyə cəhd | Rədd olunur, ən son açar tələb olunur. |
| Drive-da `vault.json` silinib | Vault bağlanır, "vault.json tapılmadı" pəncərəsi açılır. Açarla yerli nüsxədən və ya bərpa faylından bərpa olunur. |
| `vault.json` yoxdur, amma şifrəli fayllar var | Yeni vault **yaradılmır** (köhnə fayllar açılmaz olardı), bərpa təklif olunur. |
| Drive-da başqa vault və ya iki `vault.json` | Heç nə yazılmır, izah göstərilir. |
| `vault.json` korlanıb | Kilid pəncərəsində **"Bərpa faylından"** düzəldir. |

> Aşkarlama yalnız internetlə işləyir. Oflayn telefon dəyişikliyi görmür.

---

<a id="security"></a>

## 🛡️ Təhlükəsizlik modeli

**Qorunur:** fayl məzmunu, fayl adları, miniatürlər, ölçü və növ (`.meta`-da). Hər fayl öz təsadüfi açarı ilə, GCM ilə həm şifrələnir, həm də dəyişdirilməyə qarşı yoxlanılır.

**Drive-da kənardan görünür:**
- Sizin yaratdığınız **qovluq adları** (açıq mətn, tətbiq xəbərdarlıq edir);
- fayl sayı, təxmini ölçü (`.edrv` ölçüsü açıq mətn ölçüsünə yaxındır), yükləmə və silmə vaxtları.

**Hücum səthləri və həddlər:**
- PIN yalnız telefon qapısıdır. Root olunmuş və ya zərərli proqramlı telefonda DEK Keystore-dan çıxarıla bilər.
- **Açarı dəyişmək DEK-i dəyişmir.** Köhnə açar + köhnə `vault.json` nüsxəsi (köhnə PDF, Drive-ın köhnə versiyası, köhnə bərpa faylı) bütün faylları açır. Tam qoruma DEK-i dəyişib faylları yenidən şifrələməkdir. Bu hələ yoxdur.
- Drive-a yazma çıxışı olan şəxs faylları silə və ya `vault.json`-u korlayıb telefonları kilidləyə bilər (bərpa ilə düzəlir). Oxuya bilməz.
- Bərpa sənədləri açarı **açıq mətnlə** saxlayır. Bu bilərəkdən belədir: bərpa mümkün olsun deyə. Saxlamaq sizin məsuliyyətinizdir.

Tam siyahı: [KNOWN_ISSUES.md](KNOWN_ISSUES.md).

---

<a id="responsibility"></a>

## 👤 İstifadəçi məsuliyyəti

eDrive-ın serveri yoxdur və **zero knowledge** ilə işləyir. Bunun qaçılmaz qarşılığı: **itirilmiş açarı bərpa edəcək üçüncü tərəf yoxdur.**

| Nə | Niyə |
|---|---|
| Təhlükəsizlik açarını yadda saxlayın | Onu bərpa edən yoxdur |
| Açar sənədini (PDF) çap edib təhlükəsiz saxlayın | Açar orada açıq mətnlədir |
| Bərpa faylını (JSON) buluda sinxronlaşmayan yerdə saxlayın | Bəzi telefonlar `Downloads`-u avtomatik buluda göndərir |
| Drive-da `vault.json`-a toxunmayın | Onsuz yeni telefonda fayllar açılmaz |
| Açarı dəyişəndən sonra köhnə sənədləri məhv edin | Köhnə sənəd köhnə açarı qaytarır |
| Yeganə nüsxəni yalnız eDrive-da saxlamayın | Tətbiq hələ inkişaf mərhələsindədir |

<details>
<summary><b>İtirmə halları: nə bərpa olunur</b></summary>

| Vəziyyət | Nəticə |
|---|---|
| Açarı unutdunuz, PDF və ya JSON var | Bərpa olunur |
| Açarı unutdunuz, sənəd yoxdur, qoşulu telefon var | Telefon işləyir, açarı dərhal sənədə yazın. Yeni telefonda qoşula bilməzsiniz |
| `vault.json` silinib, bərpa faylı və ya PDF var | Bərpa olunur |
| `vault.json` silinib, Drive-ın zibil qutusundadır | Zibil qutusundan qaytarın (adətən 30 gün) |
| `vault.json`, telefon və sənəd yoxdur | **Bərpa mümkün deyil**, DEK yalnız orada idi |
| Açar + PDF + JSON itdi | Fayllar həmişəlik bağlıdır |

</details>

Ətraflı: **[USER_RESPONSIBILITY.md](USER_RESPONSIBILITY.md)**

---

<a id="privacy"></a>

## 🔒 Məxfilik

- Tərtibatçı **heç bir məlumat toplamır**, saxlamır, ötürmür. Analitika, reklam və izləmə kitabxanası yoxdur.
- Telefonda: istifadəçi adı, PIN-in yoxlama dəyəri (PIN-in özü yox), vault başlığı nüsxəsi, Keystore ilə qorunan DEK, şifrəli fayllar. Android ehtiyat nüsxəsinə düşmür.
- Drive-da: `eDrive Storage` qovluğu, `vault.json` və yalnız **şifrəli** fayllar.
- Yalnız `drive.file` icazəsi istənilir: tətbiq yalnız **özünün yaratdığı** fayllara çatır, digər Drive fayllarınıza yox.
- "Ayır" düyməsi girişi ləğv edir və telefondakı bütün izləri silir.

Tam mətn: **[PRIVACY.md](PRIVACY.md)**

## 📜 İstifadə şərtləri

Tətbiq "olduğu kimi" verilir. Açarı və sənədləri itirsəniz, fayllara çıxış olmayacaq. Yüklədiyiniz məzmuna görə siz cavabdehsiniz. Mühüm faylların yeganə nüsxəsini yalnız eDrive-da saxlamayın.

Tam mətn: **[TERMS.md](TERMS.md)**

---

<a id="issues"></a>

## ⚠️ Məlum problemlər

Açıq olanların ən vacibləri (həll olunanlar [KNOWN_ISSUES.md](KNOWN_ISSUES.md)-də üstündən xətt çəkilib):

| | Problem |
|---|---|
| 🔴 | Drive-da `eDrive Storage` qovluğu zibilə atılsa, tətbiq xəbər tutmur (yükləmə "uğurlu" görünür) |
| 🔴 | `vault.json`-dakı KDF parametrləri yoxlanılmır (zərərli fayl yaddaşı tükəndirə bilər) |
| 🔴 | Təkrar yükləmədə dublikat, 403 xətası təsnifatı |
| 🟡 | Köhnə açar + köhnə nüsxə hələ də açır (DEK dəyişmir) |
| 🟡 | İki telefon eyni anda açarı dəyişsə, son yazan qalır |
| 🟡 | Avtomatik kilid yalnız tətbiqə qayıdanda yoxlanılır |
| 🟡 | Video oynamazdan əvvəl tam endirilir, PDF kənar tətbiqdə açılır |

🔴 yüksək · 🟡 orta · 🟢 aşağı. Hamısı: **[KNOWN_ISSUES.md](KNOWN_ISSUES.md)**

<a id="changes"></a>

## 📝 Dəyişikliklər

**Hazırkı buraxılış: 1.3.0 (önizləmə).** 1.2.0-ın üstünə quraşdırılır, məlumatlar qalır. Bu versiyada:

- Yeni logo və tətbiq ikonu.
- Açar başqa telefonda dəyişəndə bu telefon bağlanır və yeni açar tələb edir.
- Bərpa faylı (JSON) və tətbiqdə bərpa. Açar sənədi və bərpa faylı birlikdə, məcburi saxlanılır.
- Drive-da `vault.json` itəndə vault bağlanır, iki yolla bərpa olunur.
- Açarı dəyişməzdən əvvəl Drive-dakı `vault.json` oxunur: köhnə telefon yenisinin üstünə yazmır.

Tarixçə: **[CHANGELOG.md](CHANGELOG.md)**

---

## 🧰 Texnologiyalar

| Sahə | İstifadə olunan |
|---|---|
| Dil və UI | Kotlin, Jetpack Compose (Material 3), Navigation |
| Arxitektura | MVVM, Hilt (DI), Kotlin Coroutines / Flow |
| Lokal baza | Room (miqrasiyalarla), WorkManager (arxa fonda yükləmə) |
| Şifrələmə | AES-256-GCM (JCA), STREAM chunk şifrəsi, Argon2id (argon2kt, native) |
| Cihaz qoruması | Android Keystore (PIN yoxlaması, cihazda açar), BiometricPrompt |
| Bulud | Google Drive REST API v3 (`drive.file`), Google Identity AuthorizationClient, OkHttp |
| Media | Media3 ExoPlayer (şifrəli mənbədən video), ExifInterface |
| Digər | kotlinx.serialization, Android PDF (açar və PIN sənədləri) |
| Test | JUnit 4, Robolectric, Roborazzi, kotlinx-coroutines-test, Bouncy Castle (JVM-də Argon2id) |
| Yığım | Gradle (Kotlin DSL, version catalog), AGP, KSP, R8; minSdk 26, Java 17 |

Şifrələmə formatı Spring Boot `eDrive` layihəsi ilə bayt-bayt eynidir (`.edrv` v1).

## 🏗️ Struktur

<details>
<summary><b>Qovluqlar və siniflər</b></summary>

```
crypto/                       saf Kotlin: AES-GCM, STREAM şifrə, ixtiyari mövqedən deşifrə (RandomAccessDecryptor), vault başlığı, manifest (+ JVM testləri)
app/src/main/kotlin/com/edrive/app/
 ├─ EDriveApp.kt              @HiltAndroidApp; di/ qovluğunda Hilt modulları
 ├─ data/
 │   ├─ AccountRepository.kt  qeydiyyat, PIN/barmaq izi ilə giriş, 1.x keçidi
 │   ├─ VaultService.kt       vault açarı: yaratma, götürmə, cihazda saxlama, açar dəyişmə, kilid
 │   ├─ RecoveryFile.kt       bərpa faylı formatı (JSON)
 │   ├─ PinPolicy, SecurityKeyPolicy   PIN və açar qaydaları
 │   ├─ Session.kt            açıq profil + DEK (yalnız RAM-da)
 │   ├─ db/                   Room: AppDatabase + entity/ + dao/ + Migrations
 │   └─ vault/                hər xidmət bir iş görür:
 │       ├─ DriveConnectionService   qoşulma/ayrılma, vault yaratma/götürmə, açar dəyişmə, bərpa
 │       ├─ RemoteVaultMonitor       Drive-dakı vault.json-un yerli nüsxə ilə müqayisəsi (keyId)
 │       ├─ FolderService            alt qovluqlar
 │       ├─ SyncService              Drive ↔ lokal indeks
 │       ├─ ImportService            faylı şifrələyib növbəyə qoymaq
 │       ├─ UploadService            növbəni Drive-a yükləmək (arxa fon)
 │       ├─ FileAccessService        miniatür, baxış, export, silmə
 │       └─ LocalVaultStore, ThumbnailCache, UploadScheduler
 ├─ drive/                    DriveClient interfeysi + Google implementasiyası, OAuth
 ├─ media/                    EncryptedDataSource: ExoPlayer üçün şifrəli mənbə
 ├─ security/                 Argon2id (native), PinHasher, DeviceKeyStore, BiometricGate
 ├─ ui/                       Compose: auth, home, drive (açar və bərpa dialoqları), folders, viewer
 ├─ util/                     media, PDF sənədlər və bərpa ixracı (pdf/), çökmə hesabatı
 └─ work/                     UploadWorker
```

Biznes məntiqi `DriveClient`, `DriveAuthorizer`, `PinHasher`, `DeviceKeyStore`, `BiometricGate`, `UploadScheduler` interfeyslərindən asılıdır, testlərdə saxta implementasiyalar istifadə olunur (`FakeDrive`, `TestPhone`). `DriveFlowTest` bütün Drive axınını (qoşulma → yükləmə → yeni telefonda bərpa → açar dəyişmə → ayrılma), `VaultSafetyTest` çox cihazlı və bərpa hallarını, `FolderFlowTest` qovluqları, `MigrationTest` Room miqrasiyasını internet olmadan yoxlayır.

</details>

## 📥 Yüklə

Hazır APK [Releases](https://github.com/abdullaevz/eDrive/releases/latest) bölməsindədir. Tətbiq Play Store-dan olmadığı üçün ilk dəfə "naməlum mənbələrdən quraşdırma" icazəsi soruşulacaq.

<a id="build"></a>

## 🛠️ Özünüz yığmaq

Android SDK lazımdır (Android Studio və ya IntelliJ IDEA).

```bash
./gradlew assembleDebug   # → app/build/outputs/apk/debug/app-debug.apk
./gradlew test            # bütün testlər
```

Windows-da `gradlew.bat` istifadə edin.

<details>
<summary><b>Google Drive girişini qurmaq (öz Google Cloud layihəniz)</b></summary>

Öz yığımınızda "Google ilə qoşul" düyməsinin işləməsi üçün öz Google Cloud layihənizi yaratmalısınız.

1. **Paket adını dəyişin.** `app/build.gradle.kts`-də `applicationId`-ni özünüzə məxsus adla əvəz edin (məsələn, `com.sizinadınız.edrive`). Google eyni paket adı və SHA-1 cütünü yalnız bir OAuth client-ə bağlamağa icazə verir.
2. **SHA-1-i öyrənin:**
   ```bash
   ./gradlew signingReport
   ```
3. [console.cloud.google.com](https://console.cloud.google.com) saytında:
   1. Yeni layihə yaradın.
   2. **APIs & Services → Library → Google Drive API → Enable**.
   3. **Google Auth Platform / OAuth consent screen**: Audience **External**; test rejimində **Test users**-ə öz Gmail ünvanınızı əlavə edin; scope: `https://www.googleapis.com/auth/drive.file`.
   4. **Credentials → Create credentials → OAuth client ID → Android**: paket adı (debug yığımı üçün sonuna `.debug` əlavə olunur) və 2-ci addımdakı SHA-1.

Web client ID və ya API key **lazım deyil**.

</details>

<details>
<summary><b>Yeni versiya necə çıxarılır</b></summary>

1. `app/build.gradle.kts`-də `versionCode` artırılır (heç vaxt azaldılmır), `versionName` dəyişdirilir.
2. `CHANGELOG.md` yenilənir. Room entity dəyişibsə migration yazılır.
3. `gradlew.bat test`, sonra `gradlew.bat assembleRelease`.
4. Əvvəlki release-in üstünə quraşdırıb məlumatların qaldığını yoxlayın.
5. `mapping.txt` repodan kənarda saxlanılır. Tag: `git tag vX.Y.Z`, `git push origin vX.Y.Z`.
6. GitHub Releases-də APK `eDrive.apk` adı ilə əlavə olunur.

**Heç vaxt dəyişməməlidir:** release keystore, paket adı `com.edrive.app`, `versionCode`-un azalması, `.edrv` formatı.

Tam təlimat: [RELEASING.md](RELEASING.md)

</details>

---

## 📚 Sənədlər

| Sənəd | Kimin üçün | Nə var |
|---|---|---|
| [README.md](README.md) | hamı | bu səhifə: ümumi baxış |
| [USER_RESPONSIBILITY.md](USER_RESPONSIBILITY.md) | **istifadəçi** | açarlar, bərpa sənədləri, itirmə halları, yoxlama siyahısı |
| [PRIVACY.md](PRIVACY.md) | istifadəçi | hansı məlumat harada saxlanılır |
| [TERMS.md](TERMS.md) | istifadəçi | istifadə şərtləri |
| [CHANGELOG.md](CHANGELOG.md) | hamı | versiyalar üzrə dəyişikliklər |
| [KNOWN_ISSUES.md](KNOWN_ISSUES.md) | tərtibatçı | risklər, açıq problemlər, plan |
| [RELEASING.md](RELEASING.md) | tərtibatçı | yeni versiyanın çıxarılması |

## 📄 Lisenziya

[MIT](LICENSE) © 2026 abdullaevz
