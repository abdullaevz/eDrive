package com.edrive.app.ui.drive

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.edrive.app.data.SecurityKeyPolicy
import com.edrive.app.data.vault.SyncService
import com.edrive.app.drive.DriveLayout
import com.edrive.app.ui.auth.InfoBox
import com.edrive.app.ui.components.EField
import com.edrive.app.ui.components.VaultMark
import com.edrive.app.ui.theme.EColors
import com.edrive.app.util.pdf.RecoveryExport
import kotlin.math.roundToInt

/** Təhlükəsizlik açarı dialoqu — yaratma, daxil etmə, lokal açma və dəyişmə üçün eyni forma. */
@Composable
fun SecurityKeyDialog(
    prompt: VaultPrompt,
    busy: Boolean,
    error: String?,
    onSubmit: (key: String, confirm: String, old: String) -> Unit,
    onCancel: () -> Unit,
    onRestore: (() -> Unit)? = null,
) {
    var old by remember { mutableStateOf("") }
    var key by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    val newKey = prompt is VaultPrompt.CreateKey || prompt is VaultPrompt.ChangeKey
    val ready = when {
        prompt is VaultPrompt.ChangeKey -> old.isNotEmpty() && key.length >= SecurityKeyPolicy.MIN_LENGTH && confirm == key
        newKey -> key.length >= SecurityKeyPolicy.MIN_LENGTH && confirm == key
        else -> key.isNotEmpty()
    }
    val (title, text) = when (prompt) {
        is VaultPrompt.CreateKey -> "Təhlükəsizlik açarı yaradın" to
            "Bu açar \"${DriveLayout.ROOT_FOLDER}\" qovluğundakı bütün faylları şifrələyir və heç yerdə saxlanılmır. " +
            "Yeni cihazdan qoşulanda soruşulacaq. Unutsanız, fayllar bərpa olunmur."
        is VaultPrompt.EnterKey -> "Drive-da vault tapıldı" to
            "Bu Google Drive-da əvvəllər yaradılmış şifrəli fayllar var. Onları açmaq üçün Təhlükəsizlik açarını daxil edin."
        VaultPrompt.UnlockLocal -> "Vault-u açın" to
            "Vault bağlıdır: bu cihazda saxlanılan açar əlçatan deyil (məs. telefonun təhlükəsizlik ayarları dəyişib) və ya " +
            "Təhlükəsizlik açarı başqa cihazda dəyişdirilib. Ən son Təhlükəsizlik açarını daxil edin. " +
            "Açar düzgündür, amma açılmırsa, Drive-dakı vault.json korlanıb ola bilər — bərpa faylından istifadə edin."
        VaultPrompt.VaultMissing -> "Drive-da vault.json tapılmadı" to
            "Google Drive-dakı vault.json faylı silinib və ya yoxdur, ona görə vault bağlandı. Təhlükəsizlik açarını daxil etsəniz, " +
            "bu telefondakı nüsxə Drive-a yenidən yazılacaq. Başqa nüsxə (məs. köhnə açarla) lazımdırsa, bərpa faylından istifadə edin."
        VaultPrompt.ChangeKey -> "Təhlükəsizlik açarını dəyiş" to
            "Fayllar yenidən şifrələnmir — yalnız açar dəyişir. Digər cihazlar dəyişikliyi görəndə yeni açarı soruşacaq. " +
            "Köhnə açar sənədini məhv edin."
        VaultPrompt.ExportRecovery -> "Bərpa fayllarını saxla" to
            "Cari Təhlükəsizlik açarını daxil edin. Açar və vault.json-un nüsxəsi açar sənədinə (PDF) və bərpa faylına (JSON) yazılacaq."
        is VaultPrompt.RestoreFile -> "" to "" // ayrıca dialoq: RestoreFileDialog
    }
    AlertDialog(
        onDismissRequest = {},
        containerColor = EColors.Bg2,
        icon = { Icon(Icons.Outlined.Key, null, tint = EColors.Accent) },
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(text, color = EColors.Muted, fontSize = 14.sp)
                if (prompt is VaultPrompt.ChangeKey) {
                    EField(old, { old = it }, "Köhnə açar", Icons.Outlined.Lock, password = true, enabled = !busy)
                }
                EField(
                    key, { key = it }, if (newKey) "Yeni Təhlükəsizlik açarı" else "Təhlükəsizlik açarı", Icons.Outlined.Key,
                    password = true, enabled = !busy, isError = error != null && !newKey,
                    imeAction = if (newKey) ImeAction.Next else ImeAction.Done,
                    supporting = if (newKey) "Ən azı ${SecurityKeyPolicy.MIN_LENGTH} simvol (${key.length}/${SecurityKeyPolicy.MIN_LENGTH})" else null,
                )
                if (newKey) {
                    StrengthBar(SecurityKeyPolicy.strength(key.toCharArray()), visible = key.isNotEmpty())
                    EField(
                        confirm, { confirm = it }, "Açarı təkrarlayın", Icons.Outlined.Lock, password = true, enabled = !busy,
                        imeAction = ImeAction.Done, isError = confirm.isNotEmpty() && confirm != key,
                    )
                    InfoBox(
                        Icons.Outlined.WarningAmber, EColors.Amber,
                        "Bir neçə sözdən ibarət uzun ifadə (məs. 4–5 təsadüfi söz) qısa mürəkkəb paroldan daha güclü və yadda qalandır.",
                    )
                }
                if (error != null) Text(error, color = EColors.Danger, fontSize = 13.sp)
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth(), color = EColors.Accent)
            }
        },
        confirmButton = {
            TextButton(onClick = { onSubmit(key, confirm, old) }, enabled = !busy && ready) {
                Text(if (newKey) "Təsdiqlə" else "Aç", color = EColors.Accent)
            }
        },
        dismissButton = {
            if (prompt != VaultPrompt.UnlockLocal && prompt != VaultPrompt.VaultMissing) TextButton(onClick = onCancel, enabled = !busy) { Text("Ləğv et", color = EColors.Muted) }
            else if (onRestore != null) TextButton(onClick = onRestore, enabled = !busy) { Text("Bərpa faylından", color = EColors.Muted) }
        },
    )
}

/**
 * Bərpa faylından vault-un bərpası. Fayl açarı ehtiva edirsə, açar xanası boş qalır.
 * [VaultPrompt.RestoreFile.drive] `null` — vault bağlıdır; əks halda Drive-da vault.json yoxdur.
 */
@Composable
fun RestoreFileDialog(
    prompt: VaultPrompt.RestoreFile,
    fileName: String?,
    busy: Boolean,
    error: String?,
    onPick: () -> Unit,
    onSubmit: (key: String) -> Unit,
    onCancel: () -> Unit,
) {
    var key by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = {},
        containerColor = EColors.Bg2,
        icon = { Icon(Icons.Outlined.Key, null, tint = EColors.Accent) },
        title = { Text("Bərpa faylından bərpa") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    if (prompt.drive != null) {
                        "Bu Google Drive-da şifrəli fayllar var, amma vault.json yoxdur. Yeni vault yaradılsa, köhnə fayllar həmişəlik açılmaz ola bilər. " +
                            "Əvvəl saxladığınız bərpa faylını (eDrive-berpa.json) seçin."
                    } else {
                        "Vault.json Drive-da korlanıb ola bilər. Əvvəl saxladığınız bərpa faylını (eDrive-berpa.json) seçin — vault.json yenidən yazılacaq."
                    },
                    color = EColors.Muted, fontSize = 14.sp,
                )
                TextButton(onClick = onPick, enabled = !busy) {
                    Text(fileName?.let { "Seçildi: $it (dəyiş)" } ?: "Bərpa faylını seç", color = EColors.Accent)
                }
                EField(
                    key, { key = it }, "Təhlükəsizlik açarı (fayl açarı ehtiva edirsə boş saxlayın)", Icons.Outlined.Key,
                    password = true, enabled = !busy, imeAction = ImeAction.Done,
                )
                InfoBox(
                    Icons.Outlined.WarningAmber, EColors.Amber,
                    "Fayl köhnə açara aiddirsə, Drive-dakı açar da köhnəyə qayıdacaq.",
                )
                if (error != null) Text(error, color = EColors.Danger, fontSize = 13.sp)
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth(), color = EColors.Accent)
            }
        },
        confirmButton = { TextButton(onClick = { onSubmit(key) }, enabled = !busy && fileName != null) { Text("Bərpa et", color = EColors.Accent) } },
        dismissButton = { TextButton(onClick = onCancel, enabled = !busy) { Text("Ləğv et", color = EColors.Muted) } },
    )
}

@Composable
private fun StrengthBar(strength: SecurityKeyPolicy.Strength, visible: Boolean) {
    if (!visible) return
    val (fraction, color) = when (strength) {
        SecurityKeyPolicy.Strength.WEAK -> 0.33f to EColors.Danger
        SecurityKeyPolicy.Strength.FAIR -> 0.66f to EColors.Amber
        SecurityKeyPolicy.Strength.STRONG -> 1f to EColors.Accent
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(EColors.Surface3)) {
            Box(Modifier.fillMaxWidth(fraction).height(6.dp).clip(RoundedCornerShape(3.dp)).background(color))
        }
        Text("Güc: ${strength.label}", color = color, fontSize = 12.sp)
    }
}

/**
 * Açar sənədi (PDF) və bərpa faylı (JSON) birlikdə saxlanılır. Saxlanana qədər pəncərə bağlanmır ("sonra" yoxdur).
 * [downloadsAvailable] — `Download/eDrive-berpa/`-ya birbaşa (Android 10+); əks halda qovluq seçilir.
 * Bağlananda açar yaddaşdan silinir.
 */
@Composable
fun KeyDocumentDialog(
    savedAs: String?,
    busy: Boolean,
    downloadsAvailable: Boolean,
    onSaveDownloads: () -> Unit,
    onPickFolder: () -> Unit,
    onClose: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = {},
        containerColor = EColors.Bg2,
        icon = { Icon(Icons.Outlined.Download, null, tint = EColors.Accent) },
        title = { Text("Bərpa fayllarını saxlayın") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "İki fayl birlikdə saxlanılır: açar sənədi (PDF) və bərpa faylı (JSON). İkisində də Təhlükəsizlik açarı və vault.json-un nüsxəsi var — " +
                        "Drive-dakı faylları tək başına aça bilərlər. Drive-dakı vault.json itsə və ya korlansa, tətbiq onu bərpa faylından bərpa edir.",
                    color = EColors.Muted, fontSize = 14.sp,
                )
                Text(
                    "Onları təhlükəsiz yerdə saxlayın (PDF-i çap edin). Telefonun buludla sinxronlaşdırdığı qovluqda (Google Şəkillər, Drive, OneDrive və s.) saxlamayın.",
                    color = EColors.Muted, fontSize = 14.sp,
                )
                if (savedAs != null) InfoBox(Icons.Outlined.CheckCircle, EColors.Accent, "Saxlanıldı: $savedAs (PDF və JSON)")
                else InfoBox(Icons.Outlined.WarningAmber, EColors.Amber, "Saxlamadan davam etmək olmaz: açarı unutsanız və fayllar olmasa, fayllarınız bərpa olunmayacaq.")
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth(), color = EColors.Accent)
            }
        },
        confirmButton = {
            if (savedAs == null) {
                TextButton(onClick = if (downloadsAvailable) onSaveDownloads else onPickFolder, enabled = !busy) {
                    Text(if (downloadsAvailable) "Saxla: Download/${RecoveryExport.FOLDER}" else "Qovluq seç və saxla", color = EColors.Accent)
                }
            } else {
                TextButton(onClick = onClose, enabled = !busy) { Text("Bağla", color = EColors.Accent) }
            }
        },
        dismissButton = {
            if (savedAs != null) TextButton(onClick = onPickFolder, enabled = !busy) { Text("Başqa yerə də saxla", color = EColors.Muted) }
            else if (downloadsAvailable) TextButton(onClick = onPickFolder, enabled = !busy) { Text("Başqa qovluq seç", color = EColors.Muted) }
        },
    )
}

/** Ayrılma təsdiqi. [unsynced] > 0 olarsa, itəcək fayllar barədə xəbərdarlıq. */
@Composable
fun DisconnectDialog(unsynced: Int, onConfirm: () -> Unit, onCancel: () -> Unit) {
    AlertDialog(
        onDismissRequest = onCancel,
        containerColor = EColors.Bg2,
        icon = { Icon(Icons.Outlined.CloudOff, null, tint = EColors.Danger) },
        title = { Text("Google Drive-dan ayrılsın?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "Bu telefondakı şifrəli nüsxələr, miniatürlər və vault silinəcək. Drive-dakı fayllara və telefonun qalereyasındakı " +
                        "orijinallara toxunulmur — yenidən qoşulanda Təhlükəsizlik açarı ilə hamısı qayıdır.",
                    color = EColors.Muted, fontSize = 14.sp,
                )
                if (unsynced > 0) {
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0x1FFF5A5A)).padding(12.dp)) {
                        Text("$unsynced fayl hələ Drive-a yüklənməyib — ayrılsanız itəcək.", color = EColors.Danger, fontSize = 13.sp)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onConfirm) { Text("Ayrıl", color = EColors.Danger) } },
        dismissButton = { TextButton(onClick = onCancel) { Text("Ləğv et", color = EColors.Muted) } },
    )
}

/**
 * Qoşulmadan sonra faylların Drive-dan bərpası. Bağlanmır — bərpa bitəndə özü yox olur.
 * Əvvəl Drive oxunur (qeyri-müəyyən zolaq), sonra gətirilən fayl sayı ilə dəqiq irəliləyiş.
 */
@Composable
fun RestoreProgressDialog(progress: SyncService.Progress) {
    Dialog(onDismissRequest = {}, properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false)) {
        RestoreProgressCard(progress)
    }
}

/** [RestoreProgressDialog]-un məzmunu (ayrıca — ekran testində dialoq pəncərəsi çəkilmir). */
@Composable
fun RestoreProgressCard(progress: SyncService.Progress) {
    val total = progress.total
    val fraction = if (total == null || total == 0) 0f else progress.done.toFloat() / total
    val animated by animateFloatAsState(fraction, animationSpec = tween(400), label = "restore")
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(EColors.Bg2)
            .border(1.dp, EColors.Line, RoundedCornerShape(24.dp)).padding(horizontal = 24.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        VaultMark(56.dp, animated = true)
        Text("Fayllar bərpa olunur", style = MaterialTheme.typography.titleMedium)
        when {
            total == null -> {
                Text("Google Drive yoxlanılır…", color = EColors.Muted, fontSize = 14.sp)
                LinearProgressIndicator(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)), color = EColors.Accent, trackColor = EColors.Surface3)
            }
            total == 0 -> Text("Gətiriləcək yeni fayl yoxdur", color = EColors.Muted, fontSize = 14.sp)
            else -> {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text("${progress.done}", fontSize = 34.sp, fontWeight = FontWeight.SemiBold, color = EColors.Text)
                    Text(" / $total fayl", fontSize = 16.sp, color = EColors.Muted, modifier = Modifier.padding(bottom = 6.dp))
                }
                LinearProgressIndicator(
                    progress = { animated },
                    modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                    color = EColors.Accent, trackColor = EColors.Surface3, gapSize = 0.dp, drawStopIndicator = {},
                )
                Text("${(animated * 100).roundToInt()}% · şifrəli adlar və miniatürlər deşifrə olunur", color = EColors.Faint, fontSize = 12.sp)
            }
        }
    }
}
