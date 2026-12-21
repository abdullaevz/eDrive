# eDrive — Məxfilik siyasəti

> 🏠 [README](README.md) · 👤 [İstifadəçi məsuliyyəti](USER_RESPONSIBILITY.md) · 🔒 [Məxfilik](PRIVACY.md) · 📜 [Şərtlər](TERMS.md) · 📝 [Dəyişikliklər](CHANGELOG.md) · ⚠️ [Məlum problemlər](KNOWN_ISSUES.md) · 🚀 [Release](RELEASING.md)

Son yenilənmə: 2026-12-21

eDrive istifadəçinin fayllarını telefonda şifrələyib yalnız **istifadəçinin öz Google Drive-ına** yükləyən açıq mənbəli Android tətbiqidir. Tətbiqin öz serveri yoxdur.

## Hansı məlumatlar toplanır?

Tətbiqin tərtibatçısı **heç bir məlumat toplamır, saxlamır və üçüncü tərəflərə ötürmür.** Heç bir analitika, reklam və ya izləmə kitabxanası istifadə olunmur.

## Məlumatlar harada saxlanılır?

- **Telefonda:** istifadəçi adı, PIN-in yoxlama dəyəri (PIN-in özü saxlanılmır), vault başlığının nüsxəsi, telefonun Keystore açarı ilə qorunan vault açarı, şifrələnmiş fayllar və miniatürlər. Hamısı tətbiqin qapalı yaddaşındadır və Android ehtiyat nüsxəsinə daxil edilmir.
- **İstifadəçinin Google Drive-ında:** `eDrive Storage` qovluğunda `vault.json` (sirr ehtiva etmir) və yalnız **şifrələnmiş** fayllar. Fayl adları və məzmunu Drive-da açıq görünmür. İstifadəçinin özü yaratdığı alt qovluqların **adları** Drive-da açıq mətndir. Kənardan həmçinin fayl sayı, təxmini ölçü və yükləmə/silmə vaxtları görünə bilər (məzmun, fayl adı və miniatür görünmür).

PIN, Təhlükəsizlik açarı və şifrələmə açarları telefondan kənara göndərilmir. Təhlükəsizlik açarı itirilərsə (və açar sənədi ilə bərpa faylı yoxdursa), faylları bərpa etmək mümkün deyil.

**Bərpa sənədləri.** Açar sənədi (PDF) və bərpa faylı (JSON) açarı açıq mətnlə ehtiva edir. Onları tətbiq yalnız telefonda, sizin seçdiyiniz yerə (`Download/eDrive-berpa/` və ya seçdiyiniz qovluq) yazır, heç yerə göndərmir. Bəzi telefonlar `Downloads`-u avtomatik buluda sinxronlaşdırır: bunu yoxlayın. Ətraflı: [USER_RESPONSIBILITY.md](USER_RESPONSIBILITY.md).

## Telefon icazələri (foto və video)

Tətbiqdaxili qalereya üçün Android-in "Foto və video" icazəsi istənilir (və şəkillərin GPS/EXIF məlumatı olduğu kimi qalsın deyə "şəkillərdəki yer məlumatı" icazəsi). İcazə yalnız siz seçdiyiniz fayllar üçün oxuma üçündür: seçmədiyiniz fayllar oxunmur və heç yerə göndərilmir, seçilənlər telefonda şifrələnib yalnız şifrəli halda yüklənir. İcazəyə istəmirsinizsə, Android-in standart seçicisi və "Fayllar" seçimi icazəsiz işləyir. İcazəni istənilən vaxt Android tənzimləmələrindən ləğv edə bilərsiniz.

## Google icazələri

Tətbiq yalnız `https://www.googleapis.com/auth/drive.file` icazəsini istəyir. Bu icazə tətbiqə yalnız **özünün yaratdığı** fayl və qovluqlara çıxış verir, istifadəçinin digər Drive fayllarına yox. İstifadəçinin e-poçt ünvanı yalnız hansı hesabın qoşulduğunu göstərmək üçün telefonda saxlanılır.

eDrive-ın Google API-lərindən aldığı məlumatı istifadəsi və başqasına ötürməsi [Google API Services User Data Policy](https://developers.google.com/terms/api-services-user-data-policy) qaydalarına, o cümlədən Limited Use tələblərinə uyğundur. Məlumat yalnız istifadəçiyə göstərilən funksiyaları (yükləmə, bərpa, silmə) yerinə yetirmək üçün istifadə olunur.

## Çökmə hesabatları

Tətbiq çöksə, texniki xəta jurnalı telefonda saxlanılır. Jurnalda PIN, açar, fayl və qovluq adı və ya fayl məzmunu olmur. Hesabatı yalnız istifadəçi özü paylaşmaq qərarına gələrsə kopyalayıb göndərə və ya fayl kimi saxlaya bilər.

## Hesabın ayrılması və məlumatların silinməsi

- Tətbiqdə **Ayır** düyməsi Drive girişini ləğv edir və telefondakı şifrəli nüsxələri, miniatürləri və vault açarını silir.
- Google hesabınızın [icazələr səhifəsindən](https://myaccount.google.com/permissions) eDrive-ın girişini istənilən vaxt ləğv edə bilərsiniz.
- Drive-dakı `eDrive Storage` qovluğunu özünüz silə bilərsiniz.
- Tətbiqi silsəniz, telefondakı bütün lokal məlumat silinir.

## Əlaqə

Suallar üçün: [github.com/abdullaevz/eDrive/issues](https://github.com/abdullaevz/eDrive/issues)
