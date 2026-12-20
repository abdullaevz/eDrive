package com.edrive.app.data.vault

import com.edrive.app.data.AccountException
import com.edrive.app.data.SecurityKeyPolicy
import com.edrive.app.data.Session
import com.edrive.app.data.VaultService
import com.edrive.app.data.db.dao.FileDao
import com.edrive.app.data.db.dao.FolderDao
import com.edrive.app.data.db.dao.UserDao
import com.edrive.app.data.db.entity.FileStatus
import com.edrive.app.drive.AuthResult
import com.edrive.app.drive.DriveAuthorizer
import com.edrive.app.drive.DriveClientProvider
import com.edrive.app.drive.DriveConsentRequired
import com.edrive.app.drive.DriveLayout
import com.edrive.app.util.AppLog
import com.edrive.crypto.VaultHeader
import com.edrive.crypto.wipe
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Google Drive-a qoşulma və ayrılma. Vault Drive-a bağlıdır: `eDrive Storage/vault.json`.
 *
 * Qoşulanda (Google hesabı seçildikdən sonra):
 *  - Drive-da vault yoxdur, profildə də yoxdur → yeni Təhlükəsizlik açarı təyin edilir ([createVault]);
 *  - Drive-da vault var → onun Təhlükəsizlik açarı soruşulur ([adoptVault]);
 *  - profildə vault var (1.x hesabı), Drive-da yoxdur → yerli vault Drive-a yazılır.
 * Vault həll olunana qədər profilə heç nə yazılmır — istifadəçi imtina etsə, iz qalmır.
 * Bağlandıqdan sonra fayllar [restore] ilə gətirilir (UI gedişi göstərir).
 */
@Singleton
class DriveConnectionService @Inject constructor(
    private val session: Session,
    private val users: UserDao,
    private val files: FileDao,
    private val folders: FolderDao,
    private val vaults: VaultService,
    private val monitor: RemoteVaultMonitor,
    private val store: LocalVaultStore,
    private val auth: DriveAuthorizer,
    private val drives: DriveClientProvider,
    private val sync: SyncService,
    private val uploads: UploadScheduler,
) {
    /** Seçilmiş, amma hələ profilə yazılmamış Drive. */
    data class PendingDrive(val email: String, val rootId: String)

    sealed interface ConnectOutcome {
        /** Drive bu profilə bağlandı — faylları gətirmək üçün [restore] çağırılır. */
        data class Connected(val email: String) : ConnectOutcome
        /** Drive-da vault yoxdur — yeni Təhlükəsizlik açarı təyin edilməlidir. */
        data class NeedsNewKey(val drive: PendingDrive) : ConnectOutcome
        /** Drive-da vault var — onun Təhlükəsizlik açarı tələb olunur. */
        data class NeedsKey(val drive: PendingDrive, val remote: VaultHeader) : ConnectOutcome
    }

    /** 1-ci addım: istifadəçinin seçdiyi Google hesabı üçün icazə. Token hazırdırsa birbaşa davam edir. */
    suspend fun startConnect(email: String): ConnectOutcome = when (val r = auth.authorize(email)) {
        is AuthResult.NeedsConsent -> throw DriveConsentRequired(r.pendingIntent)
        is AuthResult.Token -> finishConnect(r.accessToken)
    }

    /** 2-ci addım: token alındıqdan sonra kök qovluğu hazırlayır və vault-u müəyyənləşdirir. */
    suspend fun finishConnect(token: String): ConnectOutcome = withContext(Dispatchers.IO) {
        val userId = session.requireUser().userId
        val email = drives.withToken(token).about().user.emailAddress
        val api = drives.forAccount(email)
        val drive = PendingDrive(email, api.ensureFolder(DriveLayout.ROOT_FOLDER, null))
        val local = vaults.header(userId)
        val remote = monitor.locate(api, drive.rootId, local?.keyId)
        when {
            remote == null && local == null -> {
                // vault.json yoxdur, amma şifrəli fayllar var: yeni vault onları həmişəlik açılmaz edərdi
                if (monitor.hasEncryptedFiles(api, drive.rootId)) throw AccountException(VAULT_LOST)
                ConnectOutcome.NeedsNewKey(drive)
            }
            remote == null -> {
                api.uploadSmall(DriveLayout.VAULT_FILE, drive.rootId, local!!.toJson().toByteArray(), RemoteVaultMonitor.JSON)
                complete(userId, drive)
            }
            local != null && remote.keyId == local.keyId -> {
                if (remote != local) vaults.saveHeader(userId, remote) // açar başqa cihazda dəyişib
                complete(userId, drive)
            }
            local != null && files.count(userId) > 0 -> throw AccountException(
                "Bu Google Drive-dakı vault başqa açarla yaradılıb, bu hesabda isə başqa vault-un faylları var. " +
                    "Bu Drive üçün yeni hesab yaradın.",
            )
            else -> ConnectOutcome.NeedsKey(drive, remote)
        }
    }

    /**
     * Qoşulmadan sonra Drive-dakı faylları (qovluqlarla birlikdə) gətirir və gözləyən yükləmələri başladır.
     * @return bərpa olunan faylların sayı
     */
    suspend fun restore(onProgress: (SyncService.Progress) -> Unit = {}): Int {
        val imported = sync.sync(onProgress)
        uploads.schedule()
        AppLog.i("drive", "Bərpa olunan fayl: $imported")
        return imported
    }

    /** Drive-da vault yoxdur: yeni vault yaradılır, `vault.json` Drive-a yazılır. */
    suspend fun createVault(drive: PendingDrive, securityKey: CharArray, confirm: CharArray): VaultHeader = withContext(Dispatchers.IO) {
        try {
            SecurityKeyPolicy.validate(securityKey, confirm)
        } catch (e: AccountException) {
            securityKey.wipe()
            throw e
        } finally {
            confirm.wipe()
        }
        val userId = session.requireUser().userId
        val header = vaults.create(userId, securityKey)
        drives.forAccount(drive.email).uploadSmall(DriveLayout.VAULT_FILE, drive.rootId, header.toJson().toByteArray(), RemoteVaultMonitor.JSON)
        complete(userId, drive)
        header
    }

    /** Drive-dakı vault-u Təhlükəsizlik açarı ilə açıb bu profilə bağlayır (yeni telefon, ikinci hesab). */
    suspend fun adoptVault(drive: PendingDrive, remote: VaultHeader, securityKey: CharArray): ConnectOutcome = withContext(Dispatchers.IO) {
        val userId = session.requireUser().userId
        vaults.adopt(userId, remote, securityKey)
        complete(userId, drive)
    }

    /**
     * Təhlükəsizlik açarının dəyişdirilməsi: eyni DEK yeni açarla sarılır (fayllar dəyişmir).
     *
     * Əvvəl Drive-dakı `vault.json` oxunur: başqa cihazda artıq dəyişibsə, köhnə açar Drive-dakı ən son başlıqla
     * yoxlanılır (köhnə nüsxəli cihaz başqa cihazın dəyişikliyini silə bilməz; yerli nüsxə yalnız uğurdan sonra
     * yenilənir). Drive-dakı vault başqadırsa və ya bir neçə `vault.json` varsa, dəyişmə dayandırılır.
     * Sonra Drive-dakı `vault.json` yenilənir, yalnız sonra yerli nüsxə — Drive həmişə ən yeni başlığı saxlayır.
     */
    suspend fun changeKey(oldKey: CharArray, newKey: CharArray, confirm: CharArray): VaultHeader = withContext(Dispatchers.IO) {
        try {
            SecurityKeyPolicy.validate(newKey, confirm)
        } catch (e: AccountException) {
            oldKey.wipe()
            newKey.wipe()
            throw e
        } finally {
            confirm.wipe()
        }
        val userId = session.requireUser().userId
        val user = users.byId(userId)?.takeIf { it.isDriveReady } ?: throw AccountException("Əvvəlcə Google Drive-a qoşulun")
        val api = drives.forAccount(user.driveEmail!!)
        val rootId = user.driveRootFolderId!!

        var changedElsewhere: VaultHeader? = null
        val existingId = try {
            val found = monitor.vaultFiles(api, rootId)
            if (found.size > 1) throw AccountException(DUPLICATE_VAULT)
            val remote = found.singleOrNull()?.let { monitor.parse(api, it.id) }
            val local = vaults.header(userId)
            if (remote != null && local != null) {
                if (remote.keyId != local.keyId) throw AccountException(DIFFERENT_VAULT)
                if (remote != local) changedElsewhere = remote // açar başqa cihazda dəyişib
            }
            found.singleOrNull()?.id
        } catch (e: Exception) {
            oldKey.wipe()
            newKey.wipe()
            throw e
        }

        val header = try {
            vaults.rewrap(userId, oldKey, newKey, base = changedElsewhere)
        } catch (e: AccountException) {
            if (changedElsewhere != null) throw AccountException(KEY_CHANGED_ELSEWHERE) else throw e
        }
        api.uploadSmall(DriveLayout.VAULT_FILE, rootId, header.toJson().toByteArray(), RemoteVaultMonitor.JSON, existingId)
        vaults.saveHeader(userId, header)
        AppLog.i("vault", "Təhlükəsizlik açarı dəyişdirildi")
        header
    }

    /**
     * Vault bağlıdır (cihaz açarı itib və ya açar başqa cihazda dəyişib): Təhlükəsizlik açarı soruşulur.
     * Şəbəkə varsa açar Drive-dakı başlığa qarşı yoxlanılır və uğurlu olarsa yerli nüsxə onunla əvəz olunur —
     * köhnə açar qəbul olunmur. Şəbəkə yoxdursa (və ya Drive-da başqa vault varsa) yerli nüsxə ilə açılır.
     */
    suspend fun unlockLocal(securityKey: CharArray) = withContext(Dispatchers.IO) {
        val userId = session.requireUser().userId
        val user = users.byId(userId)
        val local = vaults.header(userId)
        var remote: VaultHeader? = null
        if (user != null && user.isDriveReady && user.hasVault) {
            try {
                remote = monitor.readRemote(user)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLog.w("vault", "Drive-dakı vault oxunmadı, yerli nüsxə ilə açılır", e)
            }
        }
        if (remote != null && local != null && remote.keyId == local.keyId) {
            vaults.adopt(userId, remote, securityKey)
        } else {
            vaults.unlockWithKey(userId, securityKey)
        }
    }

    /** Ayrılma zamanı itəcək fayllar: hələ Drive-a çatmamış olanlar (LOCAL-lar bilərəkdən sayılmır). */
    suspend fun unsyncedCount(): Int {
        val userId = session.requireUser().userId
        return files.all(userId).count { it.status in UNSYNCED }
    }

    /**
     * Drive-dan ayrılma: icazə geri alınır və bu profildəki bütün lokal izlər silinir —
     * şifrəli nüsxələr, miniatürlər, fayl və qovluq indeksi, vault başlığı və cihaz açarı.
     * Drive-dakı fayllara və telefonun qalereyasındakı orijinallara toxunulmur.
     */
    suspend fun disconnect() = withContext(Dispatchers.IO) {
        val userId = session.requireUser().userId
        val user = users.byId(userId) ?: return@withContext
        user.driveEmail?.let { email ->
            runCatching { (auth.authorize(email) as? AuthResult.Token)?.let { auth.revoke(it.accessToken) } }
            auth.forgetAccount(email)
        }
        files.all(userId).forEach { store.removeLocal(it) }
        folders.deleteAll(userId)
        vaults.clear(userId)
        users.byId(userId)?.let { users.update(it.copy(driveEmail = null, driveRootFolderId = null)) }
        AppLog.i("drive", "Drive ayrıldı, lokal keş təmizləndi")
    }

    /** Vault həll olundu — Drive profilə yazılır. Fayllar [restore] ilə ayrıca gətirilir (gedişi göstərmək üçün). */
    private suspend fun complete(userId: Long, drive: PendingDrive): ConnectOutcome.Connected {
        val user = users.byId(userId) ?: throw AccountException("İstifadəçi tapılmadı")
        users.update(user.copy(driveEmail = drive.email, driveRootFolderId = drive.rootId))
        AppLog.i("drive", "Drive qoşuldu")
        return ConnectOutcome.Connected(drive.email)
    }

    companion object {
        private val UNSYNCED = setOf(FileStatus.ENCRYPTING, FileStatus.PENDING, FileStatus.UPLOADING, FileStatus.FAILED)

        const val VAULT_LOST = "Bu Google Drive-dakı \"${DriveLayout.ROOT_FOLDER}\" qovluğunda şifrəli fayllar var, amma vault.json yoxdur. " +
            "Yeni vault yaradılsa, köhnə fayllar həmişəlik açılmaz ola bilər. Əvvəlcə vault.json-u Drive-ın zibil qutusundan bərpa edin " +
            "(30 gün saxlanılır) və ya başqa qoşulu telefondan istifadə edin."
        const val DUPLICATE_VAULT = "Drive-da bir neçə vault.json faylı var, hansının düzgün olduğu bilinmir. " +
            "Əlavə nüsxələri Drive-da silib yenidən cəhd edin."
        const val DIFFERENT_VAULT = "Drive-dakı vault bu telefondakından fərqlidir (başqa açar). Təhlükəsizlik üçün açar dəyişdirilmədi."
        const val KEY_CHANGED_ELSEWHERE = "Təhlükəsizlik açarı başqa cihazda dəyişdirilib. Köhnə açar xanasına ən son açarı daxil edin."
    }
}
