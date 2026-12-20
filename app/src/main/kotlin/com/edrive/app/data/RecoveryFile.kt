package com.edrive.app.data

import com.edrive.crypto.VaultHeader
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject

/**
 * Maşın üçün bərpa faylı (JSON). İçində vault başlığının (`vault.json`) nüsxəsi və istəyə görə Təhlükəsizlik açarı
 * açıq mətnlə olur: faylı əldə edən və Drive-dakı şifrəli fayllara çatan şəxs hamısını aça bilər — onu çap olunmuş
 * sənəd kimi təhlükəsiz saxlamaq istifadəçinin məsuliyyətidir. Tətbiq faylı etibar etmir, bərpada yoxlayır
 * ([DriveConnectionService.restoreFromFile]).
 *
 * ```
 * { "format": "edrive-recovery", "version": 1, "securityKey": "...", "vault": { ...vault.json... } }
 * ```
 */
@Serializable
data class RecoveryFile(
    val format: String = FORMAT,
    val version: Int = VERSION,
    val securityKey: String? = null,
    val vault: VaultHeader,
) {
    fun toJson(): String = json.encodeToString(serializer(), this)

    companion object {
        const val FORMAT = "edrive-recovery"
        const val VERSION = 1

        private val json = Json { ignoreUnknownKeys = true; prettyPrint = true; encodeDefaults = true }

        /**
         * Bərpa faylını oxuyur. Çılpaq `vault.json` da qəbul olunur (açarsız fayl kimi).
         * @throws IllegalArgumentException format tanınmırsa və ya JSON zədəlidirsə
         */
        fun parse(text: String): RecoveryFile {
            val clean = text.trim().removePrefix("\uFEFF")
            try {
                val obj = json.parseToJsonElement(clean).jsonObject
                if ("vault" !in obj) return RecoveryFile(vault = VaultHeader.fromJson(clean))
                val file = json.decodeFromJsonElement(serializer(), obj)
                require(file.format == FORMAT) { "Tanınmayan format" }
                require(file.version == VERSION) { "Dəstəklənməyən versiya ${file.version}" }
                return file
            } catch (e: IllegalArgumentException) {
                throw e
            } catch (e: Exception) { // SerializationException və s.
                throw IllegalArgumentException("Bərpa faylı oxunmadı", e)
            }
        }
    }
}
