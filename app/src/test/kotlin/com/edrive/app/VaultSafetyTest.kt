package com.edrive.app

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.test.core.app.ApplicationProvider
import com.edrive.app.data.AccountException
import com.edrive.app.data.vault.DriveConnectionService
import com.edrive.app.data.vault.DriveConnectionService.ConnectOutcome
import com.edrive.app.data.RecoveryFile
import com.edrive.app.data.vault.RemoteVaultMonitor
import com.edrive.app.data.vault.VaultLostException
import com.edrive.app.drive.DriveLayout
import com.edrive.crypto.AuthenticationFailedException
import com.edrive.crypto.VaultHeader
import com.edrive.crypto.VaultKeys
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Instant

/**
 * `vault.json`-un Drive ilə uyğunluğu: köhnə nüsxəli cihaz başqa cihazın açar dəyişikliyini silə bilməz,
 * başqa vault və ya təkrar `vault.json` üstünə yazılmaz, itmiş `vault.json` yeni vault yaratmağa səbəb olmur.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class VaultSafetyTest {

    private val ctx: Application = ApplicationProvider.getApplicationContext()
    private val key1 = "birinci təhlükəsizlik açarı"
    private val key2 = "ikinci təhlükəsizlik açarı"
    private val key3 = "üçüncü təhlükəsizlik açarı"

    @Before fun setUp() {
        shadowOf(MimeTypeMap.getSingleton()).addExtensionMimeTypeMapping("jpg", "image/jpeg")
        shadowOf(MimeTypeMap.getSingleton()).addExtensionMimeTypeMapping("txt", "text/plain")
        File(ctx.filesDir, "vault").deleteRecursively()
        File(ctx.cacheDir, "blobs").deleteRecursively()
    }

    private fun connectNew(phone: TestPhone, key: String) = runBlocking {
        val outcome = phone.connection.finishConnect("token") as ConnectOutcome.NeedsNewKey
        phone.connection.createVault(outcome.drive, key.toCharArray(), key.toCharArray())
    }

    private fun connectExisting(phone: TestPhone, key: String) = runBlocking {
        val outcome = phone.connection.finishConnect("token") as ConnectOutcome.NeedsKey
        phone.connection.adoptVault(outcome.drive, outcome.remote, key.toCharArray())
        phone.connection.restore()
    }

    private fun changeKey(phone: TestPhone, old: String, new: String) = runBlocking {
        phone.connection.changeKey(old.toCharArray(), new.toCharArray(), new.toCharArray())
    }

    private fun root(drive: FakeDrive) = drive.nodes.values.single { it.name == DriveLayout.ROOT_FOLDER && it.folder }

    private fun vaultNode(drive: FakeDrive) =
        drive.nodes.values.single { it.name == DriveLayout.VAULT_FILE && it.parent == root(drive).id }

    private fun remoteHeader(drive: FakeDrive) = VaultHeader.fromJson(vaultNode(drive).bytes.decodeToString())

    /** Drive-dakı başlıq bu açarla açılır; digərləri ilə yox. */
    private fun assertOpensOnly(drive: FakeDrive, good: String, vararg bad: String) {
        val header = remoteHeader(drive)
        VaultKeys(bcKdf).unlock(header, good.toCharArray())
        bad.forEach { b ->
            assertThrows(b, AuthenticationFailedException::class.java) { VaultKeys(bcKdf).unlock(header, b.toCharArray()) }
        }
    }

    private fun twoPhones(drive: FakeDrive): Pair<TestPhone, TestPhone> {
        val a = TestPhone(ctx, drive).also { it.register("natiq") }
        connectNew(a, key1)
        val b = TestPhone(ctx, drive).also { it.register("ali", "5937") }
        connectExisting(b, key1)
        return a to b
    }

    @Test fun stalePhoneCannotOverwriteNewerKey() {
        val drive = FakeDrive()
        val (a, b) = twoPhones(drive)

        changeKey(a, key1, key2)
        val afterA = remoteHeader(drive)

        // B hələ köhnə nüsxəni saxlayır və açarın dəyişdiyini bilmir
        val thrown = assertThrows(AccountException::class.java) { changeKey(b, key1, key3) }
        assertEquals(DriveConnectionService.KEY_CHANGED_ELSEWHERE, thrown.message)
        assertEquals("Drive toxunulmaz qalır", afterA, remoteHeader(drive))
        assertOpensOnly(drive, key2, key1, key3)

        // uğursuz cəhd B-nin yerli nüsxəsini dəyişmir; ən son açarla dəyişmək işləyir və nüsxəni yeniləyir
        val userB = b.db.users().let { runBlocking { it.byUsername("ali")!! } }
        assertNotEquals(afterA, runBlocking { b.vaults.header(userB.id) })
        changeKey(b, key2, key3)
        assertOpensOnly(drive, key3, key1, key2)
        assertEquals(remoteHeader(drive), runBlocking { b.vaults.header(userB.id) })
    }

    @Test fun phoneLocksWhenKeyChangedElsewhereButQueuedUploadsContinue() {
        val drive = FakeDrive()
        val (a, b) = twoPhones(drive)
        val userB = runBlocking { b.db.users().byUsername("ali")!! }
        val note = File(ctx.cacheDir, "gozleyen.txt").apply { writeText("gözləyən fayl") }
        runBlocking { b.importer.import(listOf(Uri.fromFile(note))) } // şifrələnib, hələ yüklənməyib

        changeKey(a, key1, key2)

        // yükləmə növbəsi yoxlamanı işə salır: vault bağlanır, amma şifrəli fayl yenə də yüklənir (DEK tələb etmir)
        assertTrue(runBlocking { b.uploads.processQueue() })
        assertEquals(1, drive.filesNamed(".edrv").size)
        assertFalse(b.session.current!!.hasVault)
        val locked = runBlocking { b.db.users().byId(userB.id)!! }
        assertNull("cihaz açarı silinib", locked.deviceWrappedDek)
        assertNotNull("yerli başlıq saxlanılıb", locked.headerJson)

        // PIN ilə yenidən giriş vaultu açmır; yalnız yeni açar açır
        b.session.lock()
        runBlocking { b.accounts.login("ali", "5937".toCharArray()) }
        assertFalse(b.session.current!!.hasVault)
        assertThrows(AccountException::class.java) { runBlocking { b.connection.unlockLocal(key1.toCharArray()) } }
        runBlocking { b.connection.unlockLocal(key2.toCharArray()) }
        assertTrue(b.session.current!!.hasVault)
    }

    @Test fun corruptedRemoteHeaderNeverReplacesTheLocalCopy() {
        val drive = FakeDrive()
        val (_, b) = twoPhones(drive)
        val userB = runBlocking { b.db.users().byUsername("ali")!! }
        val localBefore = runBlocking { b.vaults.header(userB.id) }!!

        // Drive-dakı başlıq eyni keyId ilə, amma kilidli açarı korlanıb
        val broken = remoteHeader(drive).copy(wrappedDek = java.util.Base64.getEncoder().encodeToString(ByteArray(60) { 1 }))
        vaultNode(drive).bytes = broken.toJson().toByteArray()

        assertEquals(RemoteVaultMonitor.Status.KEY_CHANGED, runBlocking { b.monitor.check(userB) })
        assertThrows(AccountException::class.java) { runBlocking { b.connection.unlockLocal(key1.toCharArray()) } }
        assertEquals("yerli nüsxə toxunulmazdır", localBefore, runBlocking { b.vaults.header(userB.id) })
    }

    @Test fun keyChangeIsRefusedWhenDriveHoldsAnotherVault() {
        val drive = FakeDrive()
        val a = TestPhone(ctx, drive).also { it.register("natiq") }
        connectNew(a, key1)
        val foreign = VaultKeys(bcKdf).create(key1.toCharArray(), Instant.now().toString()).header
        vaultNode(drive).bytes = foreign.toJson().toByteArray()
        val before = vaultNode(drive).bytes.copyOf()

        val thrown = assertThrows(AccountException::class.java) { changeKey(a, key1, key2) }
        assertEquals(DriveConnectionService.DIFFERENT_VAULT, thrown.message)
        assertArrayEquals("başqa vault-un üstünə yazılmır", before, vaultNode(drive).bytes)
    }

    @Test fun keyChangeIsRefusedWhenDriveHasTwoVaultFiles() {
        val drive = FakeDrive()
        val a = TestPhone(ctx, drive).also { it.register("natiq") }
        connectNew(a, key1)
        val original = vaultNode(drive).bytes.copyOf()
        drive.file(DriveLayout.VAULT_FILE, root(drive).id, original)

        val thrown = assertThrows(AccountException::class.java) { changeKey(a, key1, key2) }
        assertEquals(DriveConnectionService.DUPLICATE_VAULT, thrown.message)
        drive.nodes.values.filter { it.name == DriveLayout.VAULT_FILE }.forEach { assertArrayEquals(original, it.bytes) }
    }

    @Test fun lostVaultJsonDoesNotOfferNewVaultWhileFilesExist() {
        val drive = FakeDrive()
        val a = TestPhone(ctx, drive).also { it.register("natiq") }
        connectNew(a, key1)
        val photo = File(ctx.cacheDir, "deniz.jpg")
        Bitmap.createBitmap(200, 100, Bitmap.Config.ARGB_8888).also { b ->
            Canvas(b).drawColor(Color.rgb(20, 90, 160))
            photo.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        }
        runBlocking {
            a.importer.import(listOf(Uri.fromFile(photo)))
            assertTrue(a.uploads.processQueue())
            a.connection.disconnect()
        }
        runBlocking { drive.trash(vaultNode(drive).id) } // vault.json Drive-dan itdi

        val newPhone = TestPhone(ctx, drive).also { it.register("ali", "5937") }
        val thrown = assertThrows(VaultLostException::class.java) { runBlocking { newPhone.connection.finishConnect("token") } }
        assertEquals(DriveConnectionService.VAULT_LOST, thrown.message)
        assertNull(runBlocking { newPhone.db.users().byUsername("ali")!!.driveEmail })
        assertTrue("yeni vault.json yaranmayıb", drive.nodes.values.none { it.name == DriveLayout.VAULT_FILE })
    }

    @Test fun encryptedFilesInSubfolderAlsoCount() {
        val drive = FakeDrive()
        val root = drive.folder(DriveLayout.ROOT_FOLDER, null)
        val sub = drive.folder("səyahət", root.id)
        drive.file("abc123.meta", sub.id, ByteArray(40))

        val phone = TestPhone(ctx, drive).also { it.register("natiq") }
        val thrown = assertThrows(VaultLostException::class.java) { runBlocking { phone.connection.finishConnect("token") } }
        assertEquals(DriveConnectionService.VAULT_LOST, thrown.message)
    }

    @Test fun emptyDriveOrEmptyFoldersStillGetNewVault() {
        val drive = FakeDrive()
        val root = drive.folder(DriveLayout.ROOT_FOLDER, null)
        drive.folder("boş qovluq", root.id)

        val phone = TestPhone(ctx, drive).also { it.register("natiq") }
        assertTrue(runBlocking { phone.connection.finishConnect("token") } is ConnectOutcome.NeedsNewKey)
    }

    // ---------------------------------------------------------------- bərpa faylından bərpa

    private fun recoveryJson(header: VaultHeader, key: String?) = RecoveryFile(securityKey = key, vault = header).toJson()

    private fun restore(phone: TestPhone, text: String, typed: String = "", pending: DriveConnectionService.PendingDrive? = null) =
        runBlocking { phone.connection.restoreFromFile(text, typed.toCharArray(), pending) }

    private fun corrupt(drive: FakeDrive, original: VaultHeader): ByteArray {
        val broken = original.copy(wrappedDek = java.util.Base64.getEncoder().encodeToString(ByteArray(60) { 1 }))
        vaultNode(drive).bytes = broken.toJson().toByteArray()
        return vaultNode(drive).bytes.copyOf()
    }

    private fun samplePhoto(name: String): File {
        val f = File(ctx.cacheDir, name)
        Bitmap.createBitmap(200, 100, Bitmap.Config.ARGB_8888).also { b ->
            Canvas(b).drawColor(Color.rgb(20, 90, 160))
            f.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        }
        return f
    }

    @Test fun recoveryFileRepairsCorruptedDriveHeader() {
        val drive = FakeDrive()
        val (a, b) = twoPhones(drive)
        val original = remoteHeader(drive)
        corrupt(drive, original)
        val userA = runBlocking { a.db.users().byUsername("natiq")!! }
        val userB = runBlocking { b.db.users().byUsername("ali")!! }
        assertEquals(RemoteVaultMonitor.Status.KEY_CHANGED, runBlocking { b.monitor.check(userB) })
        assertFalse(b.session.current!!.hasVault)

        restore(b, recoveryJson(original, key1)) // açar fayldadır, yazılmır

        assertEquals(original, remoteHeader(drive))
        assertTrue(b.session.current!!.hasVault)
        assertEquals(RemoteVaultMonitor.Status.SAME, runBlocking { b.monitor.check(userB) })
        assertEquals(RemoteVaultMonitor.Status.SAME, runBlocking { a.monitor.check(userA) })
    }

    @Test fun keylessRecoveryFileNeedsTheRightTypedKey() {
        val drive = FakeDrive()
        val (_, b) = twoPhones(drive)
        val original = remoteHeader(drive)
        val brokenBytes = corrupt(drive, original)
        val file = recoveryJson(original, null)

        assertThrows("fayl açarsızdır, açar yazılmayıb", AccountException::class.java) { restore(b, file) }
        assertThrows("yanlış açar", AccountException::class.java) { restore(b, file, "yanlış açar 123456") }
        assertArrayEquals("Drive toxunulmaz qalır", brokenBytes, vaultNode(drive).bytes)

        restore(b, file, key1)
        assertEquals(original, remoteHeader(drive))
    }

    @Test fun recoveryFileOfAnotherVaultIsRejected() {
        val drive = FakeDrive()
        val (_, b) = twoPhones(drive)
        val before = vaultNode(drive).bytes.copyOf()
        val foreign = VaultKeys(bcKdf).create(key1.toCharArray(), Instant.now().toString()).header

        val thrown = assertThrows(AccountException::class.java) { restore(b, recoveryJson(foreign, key1)) }
        assertEquals(DriveConnectionService.FILE_OTHER_VAULT, thrown.message)
        assertArrayEquals(before, vaultNode(drive).bytes)
    }

    @Test fun invalidRecoveryFileIsRejected() {
        val drive = FakeDrive()
        val (_, b) = twoPhones(drive)
        val before = vaultNode(drive).bytes.copyOf()
        assertThrows(AccountException::class.java) { restore(b, "bu bərpa faylı deyil", key1) }
        assertArrayEquals(before, vaultNode(drive).bytes)
    }

    @Test fun lostVaultIsRestoredOnANewPhoneFromTheRecoveryFile() {
        val drive = FakeDrive()
        val a = TestPhone(ctx, drive).also { it.register("natiq") }
        connectNew(a, key1)
        val header = remoteHeader(drive)
        val photo = samplePhoto("berpa.jpg")
        runBlocking {
            a.importer.import(listOf(Uri.fromFile(photo)))
            assertTrue(a.uploads.processQueue())
            a.connection.disconnect()
            drive.trash(vaultNode(drive).id) // vault.json itdi, şifrəli fayllar qalır
        }

        val c = TestPhone(ctx, drive).also { it.register("ali", "5937") }
        val lost = assertThrows(VaultLostException::class.java) { runBlocking { c.connection.finishConnect("token") } }
        restore(c, recoveryJson(header, key1), pending = lost.drive)

        assertEquals(header, remoteHeader(drive))
        assertTrue(c.session.current!!.hasVault)
        assertTrue(runBlocking { c.db.users().byUsername("ali")!!.isDriveReady })
        assertEquals(1, runBlocking { c.connection.restore() })
        assertArrayEquals(photo.readBytes(), runBlocking { c.fileAccess.decryptToMemory(c.files().single().id) })
    }

    @Test fun recoveryFileThatDoesNotOpenTheDriveFilesIsRejected() {
        val drive = FakeDrive()
        val a = TestPhone(ctx, drive).also { it.register("natiq") }
        connectNew(a, key1)
        runBlocking {
            a.importer.import(listOf(Uri.fromFile(samplePhoto("basqa.jpg"))))
            assertTrue(a.uploads.processQueue())
            a.connection.disconnect()
            drive.trash(vaultNode(drive).id)
        }
        val foreign = VaultKeys(bcKdf).create(key1.toCharArray(), Instant.now().toString()).header // başqa DEK

        val c = TestPhone(ctx, drive).also { it.register("ali", "5937") }
        val lost = assertThrows(VaultLostException::class.java) { runBlocking { c.connection.finishConnect("token") } }
        assertThrows(AccountException::class.java) { restore(c, recoveryJson(foreign, key1), pending = lost.drive) }
        assertTrue("başqa vault-un başlığı Drive-a yazılmayıb", drive.nodes.values.none { it.name == DriveLayout.VAULT_FILE })
        assertNull(runBlocking { c.db.users().byUsername("ali")!!.driveEmail })
    }

    @Test fun recoveryExportNeedsTheCurrentKey() {
        val drive = FakeDrive()
        val (a, b) = twoPhones(drive)
        changeKey(a, key1, key2)

        assertThrows("köhnə açar", AccountException::class.java) { runBlocking { a.connection.prepareRecoveryExport(key1.toCharArray()) } }
        val header = runBlocking { a.connection.prepareRecoveryExport(key2.toCharArray()) }
        assertEquals(remoteHeader(drive), header)

        // B hələ köhnə nüsxəni saxlayır, amma sənəd Drive-dakı ən son başlığa görə hazırlanır
        assertThrows("köhnə açar B-də də keçmir", AccountException::class.java) {
            runBlocking { b.connection.prepareRecoveryExport(key1.toCharArray()) }
        }
        assertEquals(remoteHeader(drive), runBlocking { b.connection.prepareRecoveryExport(key2.toCharArray()) })
    }

    @Test fun lostDeviceKeyUnlockUsesTheKeyCurrentOnDrive() {
        val drive = FakeDrive()
        val (a, b) = twoPhones(drive)
        val userId = runBlocking { b.db.users().byUsername("ali")!!.id }

        changeKey(a, key1, key2)
        b.deviceKeys.lose(userId) // B-nin Keystore açarı itdi
        b.session.lock()
        runBlocking { b.accounts.login("ali", "5937".toCharArray()) }
        assertEquals(false, b.session.current!!.hasVault)

        // köhnə nüsxə köhnə açarı qəbul etməməlidir
        assertThrows(AccountException::class.java) { runBlocking { b.connection.unlockLocal(key1.toCharArray()) } }
        assertEquals(false, b.session.current!!.hasVault)
        runBlocking { b.connection.unlockLocal(key2.toCharArray()) }
        assertEquals(true, b.session.current!!.hasVault)
    }
}
