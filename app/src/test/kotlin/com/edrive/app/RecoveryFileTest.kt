package com.edrive.app

import com.edrive.app.data.RecoveryFile
import com.edrive.crypto.VaultKeys
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.Instant

class RecoveryFileTest {

    private val header = VaultKeys(bcKdf).create("test təhlükəsizlik açarı".toCharArray(), Instant.now().toString()).header

    @Test fun roundTripKeepsHeaderAndKey() {
        val file = RecoveryFile(securityKey = "test təhlükəsizlik açarı", vault = header)
        val parsed = RecoveryFile.parse(file.toJson())
        assertEquals(file, parsed)
        assertEquals(header, parsed.vault)
    }

    @Test fun fileWithoutKeyIsAllowed() {
        val parsed = RecoveryFile.parse(RecoveryFile(vault = header).toJson())
        assertNull(parsed.securityKey)
        assertEquals(header, parsed.vault)
    }

    @Test fun bareVaultJsonIsAcceptedAsKeylessFile() {
        val parsed = RecoveryFile.parse(header.toJson())
        assertNull(parsed.securityKey)
        assertEquals(header, parsed.vault)
    }

    @Test fun byteOrderMarkAndWhitespaceAreIgnored() {
        val parsed = RecoveryFile.parse("\uFEFF\n  " + RecoveryFile(vault = header).toJson() + "\n")
        assertEquals(header, parsed.vault)
    }

    @Test fun exportFileNamesAreStampedAndDistinct() {
        val (pdf, json) = com.edrive.app.util.pdf.RecoveryExport.fileNames(java.util.Date(0))
        assertEquals(true, pdf.startsWith("eDrive-tehlukesizlik-acari-") && pdf.endsWith(".pdf"))
        assertEquals(true, json.startsWith("eDrive-berpa-") && json.endsWith(".json"))
    }

    @Test fun garbageIsRejected() {
        assertThrows(IllegalArgumentException::class.java) { RecoveryFile.parse("bu json deyil") }
        assertThrows(IllegalArgumentException::class.java) { RecoveryFile.parse("{}") }
        assertThrows(IllegalArgumentException::class.java) { RecoveryFile.parse("""{"vault": {"x": 1}}""") }
    }

    @Test fun unknownFormatOrVersionIsRejected() {
        val json = RecoveryFile(vault = header).toJson()
        assertThrows(IllegalArgumentException::class.java) { RecoveryFile.parse(json.replace("edrive-recovery", "başqa")) }
        assertThrows(IllegalArgumentException::class.java) { RecoveryFile.parse(json.replace("\"version\": 1,", "\"version\": 2,")) }
    }
}
