package com.personal.gamelauncher.updater

/**
 * Pure Kotlin parser for update.json (no Android org.json dependency so JVM unit tests work cleanly).
 */
object UpdateManifestParser {
    fun parse(jsonText: String): UpdateManifest {
        val cleaned = jsonText.removePrefix("\uFEFF")
        val root = MiniJson.parseObject(cleaned)
            ?: throw IllegalArgumentException("update.json không hợp lệ (không phải JSON object).")

        val pcObj = root["pcruntime"] as? Map<*, *>
        val launcherObj = root["launcher"] as? Map<*, *>

        val pcInfo = pcObj?.let { parseEntry(it, "pcruntime") }
        val launcherInfo = launcherObj?.let { parseEntry(it, "launcher") }

        if (pcInfo == null && launcherInfo == null) {
            throw IllegalArgumentException("update.json thiếu cả mục 'pcruntime' và 'launcher'.")
        }
        return UpdateManifest(pcruntime = pcInfo, launcher = launcherInfo)
    }

    fun computeUpdatePlan(
        manifest: UpdateManifest,
        installedPcRuntimeCode: Long,
        installedLauncherCode: Long
    ): UpdatePlan {
        val pcUpdate = manifest.pcruntime?.takeIf { it.versionCode > installedPcRuntimeCode }
        val launcherUpdate = manifest.launcher?.takeIf { it.versionCode > installedLauncherCode }
        return UpdatePlan(pcruntimeUpdate = pcUpdate, launcherUpdate = launcherUpdate)
    }

    private fun parseEntry(map: Map<*, *>, name: String): ApkReleaseInfo {
        val versionCode = (map["versionCode"] as? Number)?.toLong()
            ?: throw IllegalArgumentException("Thiếu versionCode ở mục $name")
        val versionName = (map["versionName"] as? String)?.trim().orEmpty()
        val url = (map["url"] as? String)?.trim().orEmpty()
        val size = (map["size"] as? Number)?.toLong()
            ?: throw IllegalArgumentException("Thiếu size ở mục $name")
        val sha256 = (map["sha256"] as? String)?.trim()?.lowercase().orEmpty()
        val notes = (map["notes"] as? String)?.trim().orEmpty()

        require(url.startsWith("https://")) { "URL cập nhật của $name phải dùng HTTPS." }
        require(size > 0L) { "size của $name phải > 0." }
        require(sha256.length == 64 && sha256.all { it in '0'..'9' || it in 'a'..'f' }) {
            "sha256 của $name không hợp lệ (cần 64 ký tự hex)."
        }
        return ApkReleaseInfo(
            versionCode = versionCode,
            versionName = versionName.ifEmpty { versionCode.toString() },
            url = url,
            size = size,
            sha256 = sha256,
            notes = notes
        )
    }

    /** Tiny strict recursive-descent JSON parser supporting objects, strings, numbers, booleans, null. */
    private class MiniJson(private val src: String) {
        private var pos = 0

        companion object {
            @Suppress("UNCHECKED_CAST")
            fun parseObject(text: String): Map<String, Any?>? {
                val p = MiniJson(text)
                p.skipWs()
                return p.readObject()
            }
        }

        private fun skipWs() {
            while (pos < src.length && src[pos].isWhitespace()) pos++
        }

        private fun readValue(): Any? {
            skipWs()
            if (pos >= src.length) throw IllegalArgumentException("Unexpected end of JSON")
            return when (src[pos]) {
                '{' -> readObject()
                '[' -> readArray()
                '"' -> readString()
                't' -> readLiteral("true", true)
                'f' -> readLiteral("false", false)
                'n' -> readLiteral("null", null)
                else -> readNumber()
            }
        }

        private fun readObject(): Map<String, Any?> {
            if (pos >= src.length || src[pos] != '{') throw IllegalArgumentException("Expected '{' at $pos")
            pos++
            val map = LinkedHashMap<String, Any?>()
            skipWs()
            if (pos < src.length && src[pos] == '}') {
                pos++
                return map
            }
            while (true) {
                skipWs()
                val key = readString()
                skipWs()
                if (pos >= src.length || src[pos] != ':') throw IllegalArgumentException("Expected ':' at $pos")
                pos++
                val value = readValue()
                map[key] = value
                skipWs()
                if (pos >= src.length) throw IllegalArgumentException("Unterminated object")
                when (src[pos]) {
                    ',' -> pos++
                    '}' -> {
                        pos++
                        return map
                    }
                    else -> throw IllegalArgumentException("Expected ',' or '}' at $pos")
                }
            }
        }

        private fun readArray(): List<Any?> {
            pos++ // skip '['
            val list = ArrayList<Any?>()
            skipWs()
            if (pos < src.length && src[pos] == ']') {
                pos++
                return list
            }
            while (true) {
                list.add(readValue())
                skipWs()
                if (pos >= src.length) throw IllegalArgumentException("Unterminated array")
                when (src[pos]) {
                    ',' -> pos++
                    ']' -> {
                        pos++
                        return list
                    }
                    else -> throw IllegalArgumentException("Expected ',' or ']' at $pos")
                }
            }
        }

        private fun readString(): String {
            if (pos >= src.length || src[pos] != '"') throw IllegalArgumentException("Expected '\"' at $pos")
            pos++
            val sb = StringBuilder()
            while (pos < src.length) {
                val c = src[pos++]
                when (c) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (pos >= src.length) throw IllegalArgumentException("Unterminated escape")
                        when (val esc = src[pos++]) {
                            '"', '\\', '/' -> sb.append(esc)
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                if (pos + 4 > src.length) throw IllegalArgumentException("Bad unicode escape")
                                val hex = src.substring(pos, pos + 4)
                                sb.append(hex.toInt(16).toChar())
                                pos += 4
                            }
                            else -> throw IllegalArgumentException("Unknown escape: \\$esc")
                        }
                    }
                    else -> sb.append(c)
                }
            }
            throw IllegalArgumentException("Unterminated string")
        }

        private fun readLiteral(literal: String, value: Any?): Any? {
            if (!src.startsWith(literal, pos)) throw IllegalArgumentException("Expected '$literal' at $pos")
            pos += literal.length
            return value
        }

        private fun readNumber(): Number {
            val start = pos
            if (pos < src.length && src[pos] == '-') pos++
            while (pos < src.length && src[pos].isDigit()) pos++
            var isDouble = false
            if (pos < src.length && src[pos] == '.') {
                isDouble = true
                pos++
                while (pos < src.length && src[pos].isDigit()) pos++
            }
            if (pos < src.length && (src[pos] == 'e' || src[pos] == 'E')) {
                isDouble = true
                pos++
                if (pos < src.length && (src[pos] == '+' || src[pos] == '-')) pos++
                while (pos < src.length && src[pos].isDigit()) pos++
            }
            val token = src.substring(start, pos)
            if (token.isEmpty()) throw IllegalArgumentException("Invalid number at $start")
            return if (isDouble) token.toDouble() else token.toLong()
        }
    }
}
