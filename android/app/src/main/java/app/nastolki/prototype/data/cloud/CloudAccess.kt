package app.nastolki.prototype.data.cloud

import org.json.JSONArray
import org.json.JSONObject

/*
 * Sign-in help (server: src/server/access.ts): people I trust give me a one-hour code, with it I set a new password.
 * Same screens and rules as on the site.
 */

/** Someone I can pick: from my shared libraries, or trusted earlier and gone from them since ([libraries] is empty). */
internal data class AccessPerson(val id: String, val name: String, val libraries: List<String> = emptyList())

/** The last reset not yet acknowledged on this phone; [canDeny] only where the profile was open before it. */
internal data class AccessReset(val at: Long, val by: String, val canDeny: Boolean)

/** [owner] is the owner of the app: he may give a code by login to those who trust nobody. */
internal data class CloudAccess(
    val owner: Boolean = false, val trusted: List<AccessPerson> = emptyList(), val trustedBy: List<AccessPerson> = emptyList(),
    val people: List<AccessPerson> = emptyList(), val reset: AccessReset? = null,
)

internal data class HelpCode(val code: String, val expiresAt: Long, val name: String) {
    override fun toString() = "HelpCode(code=***)"
}

internal const val MAX_TRUSTED = 2

internal suspend fun CloudSyncEngine.access(): CloudAccess =
    withToken { access("", fields(it), ::readAccess) }

internal suspend fun CloudSyncEngine.trust(helpers: Collection<String>): CloudAccess =
    withToken { access("/trust", fields(it, "helpers" to JSONArray(helpers)), ::readAccess) }

internal suspend fun CloudSyncEngine.helpCode(account: String): HelpCode =
    withToken { access("/code", fields(it, "account" to account), ::readCode) }

internal suspend fun CloudSyncEngine.helpCodeByLogin(login: String): HelpCode =
    withToken { access("/code", fields(it, "login" to normalizeCloudLogin(login)), ::readCode) }

internal suspend fun CloudSyncEngine.changePassword(old: String, password: String): Unit =
    withToken { access("/password", fields(it, "old" to old, "password" to password)) {} }

internal suspend fun CloudSyncEngine.resetSeen(): Unit = withToken { access("/seen", fields(it)) {} }

/** «Это не я»: a new password without the old one; every other phone is signed out. */
internal suspend fun CloudSyncEngine.denyReset(password: String): Unit =
    withToken { access("/deny", fields(it, "password" to password)) {} }

/** Forgotten password: signs this phone in with the code and the new password. */
internal suspend fun CloudSyncEngine.recover(login: String, code: String, password: String): CloudSyncCount = enter(login) {
    access("/recover", JSONObject().put("login", it).put("code", code).put("password", password), ::readSession)
}

private fun fields(token: String, vararg more: Pair<String, Any>) =
    JSONObject().put("token", token).apply { for ((key, value) in more) put(key, value) }

private fun readCode(j: JSONObject) = HelpCode(j.getString("code"), j.getLong("expiresAt"), j.getString("name"))

private fun readAccess(j: JSONObject): CloudAccess {
    fun people(key: String) = j.getJSONArray(key).let { all -> (0 until all.length()).map { all.getJSONObject(it) } }.map { p ->
        val libraries = p.optJSONArray("libraries")
        AccessPerson(p.getString("id"), p.getString("name"),
            if (libraries == null) emptyList() else (0 until libraries.length()).map(libraries::getString))
    }
    return CloudAccess(j.getBoolean("owner"), people("trusted"), people("trustedBy"), people("people"),
        j.optJSONObject("reset")?.let { AccessReset(it.getLong("at"), it.getString("by"), it.getBoolean("canDeny")) })
}
