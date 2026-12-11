package app.nastolki.prototype.data.lookup

internal data class CameraLaunchGuard(
    val mayBind: Boolean = false,
    val awaitingPermission: Boolean = false,
    val denied: Boolean = false,
) {
    fun request(available: Boolean, alreadyGranted: Boolean) = when {
        !available -> CameraLaunchGuard()
        alreadyGranted -> CameraLaunchGuard(mayBind = true)
        else -> CameraLaunchGuard(awaitingPermission = true)
    }

    fun permission(granted: Boolean) =
        if (!awaitingPermission) this else CameraLaunchGuard(mayBind = granted, denied = !granted)
}

internal enum class RetailCodeFormat { EAN_13, EAN_8, UPC_A, UPC_E }

internal fun cameraLookupBarcode(raw: String, format: RetailCodeFormat): String? {
    val code = raw.trim()
    val length = when (format) {
        RetailCodeFormat.EAN_13 -> 13
        RetailCodeFormat.EAN_8, RetailCodeFormat.UPC_E -> 8
        RetailCodeFormat.UPC_A -> 12
    }
    if (code.length != length || code.any { it !in '0'..'9' }) return null
    val expanded = if (format == RetailCodeFormat.UPC_E) {
        if (code[0] != '0' && code[0] != '1') return null
        val n = code.first()
        val end = code[6]
        val payload = when (end) {
            '0', '1', '2' -> code.substring(1, 3) + end + "0000" + code.substring(3, 6)
            '3' -> code.substring(1, 4) + "00000" + code.substring(4, 6)
            '4' -> code.substring(1, 5) + "00000" + code[5]
            else -> code.substring(1, 6) + "0000" + end
        }
        n + payload + code.last()
    } else code
    val sum = expanded.dropLast(1).reversed().mapIndexed { i, digit -> digit.digitToInt() * if (i % 2 == 0) 3 else 1 }.sum()
    if ((10 - sum % 10) % 10 != expanded.last().digitToInt()) return null
    return canonicalLookupBarcode(expanded)
}

/** Only called on the UI dispatcher. Keeps repeated camera frames out of the network/database path. */
internal class ScanAdmission(private val cooldownMs: Long = 3_000L, private val maxBatchPending: Int = 12) {
    private var onePending = false
    private val oneSeen = mutableMapOf<String, Long>()
    private val batchSeen = mutableSetOf<String>()
    private var batchPending = 0

    fun admit(raw: String, now: Long, batch: Boolean, manual: Boolean = false): String? {
        val code = canonicalLookupBarcode(raw) ?: return null
        if (batch) {
            if (batchPending >= maxBatchPending || !batchSeen.add(code)) return null
            batchPending++
        } else {
            if (onePending) return null
            oneSeen.entries.removeAll { (_, time) -> now - time >= cooldownMs }
            if (!manual && code in oneSeen) return null
            oneSeen[code] = now
            onePending = true
        }
        return code
    }

    fun completeSingle() { onePending = false }
    fun completeBatch() { if (batchPending > 0) batchPending-- }
}
