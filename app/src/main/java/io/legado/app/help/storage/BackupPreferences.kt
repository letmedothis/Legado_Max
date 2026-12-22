package io.legado.app.help.storage

import android.util.Xml
import io.legado.app.constant.PreferKey
import io.legado.app.utils.writeExport
import java.io.File

/** 按 Restore.readBackupPrefs 的旧格式写独立文件，避免修改应用的偏好目录或复用旧缓存。 */
internal fun writeBackupPreferences(
    target: File,
    values: Map<String, *>,
    encrypt: (String) -> String,
) {
    val dir = checkNotNull(target.parentFile)
    check(dir.isDirectory || dir.mkdirs())
    writeExport(target) { output ->
        val xml = Xml.newSerializer()
        xml.setOutput(output, "utf-8")
        xml.startDocument("utf-8", true)
        xml.startTag(null, "map")
        for ((key, raw) in values.toSortedMap()) {
            if (key == PreferKey.webServiceToken || key == PreferKey.backupPassword) continue
            val value = if (key == PreferKey.webDavPassword) {
                protectBackupField { encrypt(raw.toString()) }
            } else raw
            val type = when (value) {
                is String -> "string"
                is Boolean -> "boolean"
                is Int -> "int"
                is Long -> "long"
                is Float -> "float"
                else -> continue
            }
            xml.startTag(null, type).attribute(null, "name", key)
            if (value is String) xml.text(value) else xml.attribute(null, "value", value.toString())
            xml.endTag(null, type)
        }
        xml.endTag(null, "map")
        xml.endDocument()
    }
}
