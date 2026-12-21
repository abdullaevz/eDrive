package com.edrive.app.data.vault

import com.edrive.app.data.AccountException
import com.edrive.app.data.VaultService
import com.edrive.app.data.db.entity.UserEntity
import com.edrive.app.drive.DriveClient
import com.edrive.app.drive.DriveClientProvider
import com.edrive.app.drive.DriveFile
import com.edrive.app.drive.DriveLayout
import com.edrive.app.util.AppLog
import com.edrive.crypto.AuthenticationFailedException
import com.edrive.crypto.ItemManifest
import com.edrive.crypto.VaultHeader
import javax.inject.Inject
import javax.inject.Singleton

/** Drive-da 1.x quruluşu (`eDrive Storage/<ad>/vault.json`) tapıldı, amma bu profilin vault-u deyil. */
class LegacyLayoutException(folder: String) : Exception(
    "Drive-da köhnə quruluş tapıldı: \"${DriveLayout.ROOT_FOLDER}/$folder\". Həmin qovluğun vault-u bu hesaba aid deyil. " +
        "Ya köhnə hesabla daxil olun, ya da həmin qovluğun içindəkiləri Drive-da \"${DriveLayout.ROOT_FOLDER}\" kökünə köçürün.",
)

/**
 * Drive-da `vault.json` yoxdur, amma şifrəli fayllar var — vault itib. Yeni vault yaradılmır; istifadəçiyə bərpa
 * faylından bərpa təklif olunur ([DriveConnectionService.restoreFromFile], [drive] ilə).
 */
class VaultLostException(val drive: DriveConnectionService.PendingDrive) : Exception(DriveConnectionService.VAULT_LOST)

/**
 * Drive-dakı `vault.json`-un oxunması və yerli nüsxə ilə müqayisəsi (`keyId` ilə — vault-u açmadan):
 *  - eyni `keyId`, fərqli başlıq → açar başqa cihazda dəyişib: vault bağlanır, yeni açar tələb olunur;
 *  - fərqli `keyId` → Drive-dakı vault başqadır, bu cihaz ora yükləməməlidir;
 *  - `vault.json` yoxdur → vault bağlanır; açarla yerli nüsxədən və ya bərpa faylından bərpa olunur.
 */
@Singleton
class RemoteVaultMonitor @Inject constructor(
    private val drives: DriveClientProvider,
    private val vaults: VaultService,
) {
    enum class Status { SAME, KEY_CHANGED, DIFFERENT_VAULT, VAULT_MISSING }

    suspend fun read(api: DriveClient, rootId: String): VaultHeader? =
        api.findByName(DriveLayout.VAULT_FILE, rootId)?.let { parse(api, it.id) }

    /**
     * Kökdəki vault-u tapır. Kökdə yoxdursa, 1.x quruluşuna baxır: bu profilin vault-u alt qovluqdadırsa,
     * yalnız `vault.json` kökə köçürülür (fayllar həmin qovluqda qalır və proqramda adi qovluq kimi görünür).
     * @throws LegacyLayoutException köhnə quruluş başqa vault-a aiddirsə
     */
    suspend fun locate(api: DriveClient, rootId: String, localKeyId: String?): VaultHeader? {
        read(api, rootId)?.let { return it }
        val legacy = api.listChildren(rootId).filter { it.isFolder }.mapNotNull { folder ->
            api.findByName(DriveLayout.VAULT_FILE, folder.id)?.let { Triple(folder, it.id, parse(api, it.id)) }
        }
        legacy.firstOrNull { it.third.keyId == localKeyId }?.let { (folder, fileId, header) ->
            api.move(fileId, folder.id, rootId)
            AppLog.i("vault", "1.x quruluşu: vault.json kökə köçürüldü")
            return header
        }
        legacy.firstOrNull()?.let { throw LegacyLayoutException(it.first.name) }
        return null
    }

    /** Açıq profil üçün Drive-dakı vault-u yerli nüsxə ilə müqayisə edir. */
    suspend fun check(user: UserEntity): Status {
        val local = user.headerJson?.let(VaultHeader::fromJson) ?: error("Vault yoxdur")
        val api = drives.forAccount(checkNotNull(user.driveEmail))
        val rootId = checkNotNull(user.driveRootFolderId)
        val remote = read(api, rootId)
        return when {
            remote == null -> {
                // vault.json silinib: səssiz yenidən yazılmır (köhnə cihaz silinmiş faylı canlandırmasın). Vault bağlanır;
                // istifadəçi açarla yerli nüsxədən və ya bərpa faylından bərpa edir ([DriveConnectionService.unlockLocal]).
                vaults.lockUntilKeyEntered(user.id)
                AppLog.w("vault", "Drive-da vault.json tapılmadı — vault bağlandı, bərpa tələb olunur")
                Status.VAULT_MISSING
            }
            remote.keyId != local.keyId -> Status.DIFFERENT_VAULT
            remote == local -> Status.SAME
            else -> {
                // Açar başqa cihazda dəyişib: vault yeni açar daxil edilənə qədər bağlanır. Yerli başlıq dəyişmir —
                // Drive-dakı başlıq yalnız daxil edilən açarla açılsa əvəz olunur (korlanmış fayl hamını kilidləməsin).
                vaults.lockUntilKeyEntered(user.id)
                AppLog.w("vault", "Təhlükəsizlik açarı başqa cihazda dəyişib — yeni açar tələb olunur")
                Status.KEY_CHANGED
            }
        }
    }

    /** Profilin Drive-dakı `vault.json` başlığı (yoxdursa `null`). */
    suspend fun readRemote(user: UserEntity): VaultHeader? =
        read(drives.forAccount(checkNotNull(user.driveEmail)), checkNotNull(user.driveRootFolderId))

    /** Kökdəki bütün `vault.json` faylları. Normalda bir dənədir; birdən çox olması qeyri-müəyyənlik yaradır. */
    suspend fun vaultFiles(api: DriveClient, rootId: String): List<DriveFile> =
        api.listChildren(rootId).filter { it.name == DriveLayout.VAULT_FILE && !it.isFolder }

    /**
     * Drive-da şifrəli fayl (`.edrv` / `.meta`) varmı. `vault.json` yoxdur, amma fayllar var — vault itib;
     * belə halda yeni vault yaratmaq faylları həmişəlik açılmaz edə bilər.
     */
    suspend fun hasEncryptedFiles(api: DriveClient, rootId: String): Boolean =
        firstFile(api, rootId) { it.name.endsWith(".edrv") || it.name.endsWith(".meta") } != null

    /**
     * Bərpa faylındakı açarın Drive-dakı faylları həqiqətən açdığını yoxlayır (bir `.meta` açılır).
     * Drive-da şifrəli fayl yoxdursa, yoxlanacaq heç nə yoxdur.
     * @throws AccountException açar həmin faylları açmırsa
     */
    suspend fun verifyAgainstDrive(api: DriveClient, rootId: String, dek: ByteArray) {
        val meta = firstFile(api, rootId) { it.name.endsWith(".meta") } ?: return
        try {
            ItemManifest.open(dek, meta.name.removeSuffix(".meta"), api.downloadBytes(meta.id))
        } catch (e: AuthenticationFailedException) {
            throw AccountException("Bu bərpa faylı Drive-dakı fayllara uyğun deyil (başqa vault-un açarıdır)")
        }
    }

    /** Kökdən başlayıb enina gəzərək şərtə uyğun ilk fayl ([DriveLayout.MAX_DEPTH] səviyyəyə qədər). */
    private suspend fun firstFile(api: DriveClient, rootId: String, accept: (DriveFile) -> Boolean): DriveFile? {
        var level = listOf(rootId)
        var depth = 0
        while (level.isNotEmpty() && depth <= DriveLayout.MAX_DEPTH) {
            val next = mutableListOf<String>()
            for (folderId in level) {
                for (child in api.listChildren(folderId)) {
                    when {
                        child.isFolder -> next += child.id
                        accept(child) -> return child
                    }
                }
            }
            level = next
            depth++
        }
        return null
    }

    suspend fun parse(api: DriveClient, fileId: String) = VaultHeader.fromJson(api.downloadBytes(fileId).decodeToString())

    companion object {
        const val JSON = "application/json"
    }
}
