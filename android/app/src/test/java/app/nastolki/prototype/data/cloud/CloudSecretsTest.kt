package app.nastolki.prototype.data.cloud

import app.nastolki.prototype.data.catalog.CatalogCircleRow
import app.nastolki.prototype.data.catalog.CatalogProfileRow
import org.junit.Assert.*
import org.junit.Test
import javax.crypto.spec.SecretKeySpec

class CloudSecretsTest {
    private fun codec(seed: Byte) = CloudSecretCodec { SecretKeySpec(ByteArray(32) { seed }, "AES") }

    @Test fun randomizedEncryptionRejectsWrongKeyPurposeAndTampering() {
        val secret = "server-token-do-not-write-plaintext"
        val current = codec(1)
        val sealed = current.seal("session", secret)!!
        assertFalse(sealed.contains(secret))
        assertNotEquals(sealed, current.seal("session", secret))
        assertEquals(secret, current.open("session", sealed))
        assertNull(current.open("admin:1", sealed))
        assertNull(codec(2).open("session", sealed))
        val split = sealed.split(':')
        val body = (if (split[2][0] == 'A') "B" else "A") + split[2].drop(1)
        assertNull(current.open("session", "v1:${split[1]}:$body"))
    }

    @Test fun profileAndAdminAreCiphertextsAndClearingTokenDoesNotReuseCipher() {
        val key = codec(1)
        val profile = CloudLocalProfile("mine", "account", "Я", "name", "test-session")
        val encrypted = CatalogProfileRow.of(profile, key, null)
        assertNotEquals(profile.token, encrypted.tokenCipher)
        assertTrue(encrypted.display(key).signedIn)
        assertFalse(encrypted.display(codec(2)).signedIn)
        assertEquals(encrypted.tokenCipher, CatalogProfileRow.of(profile.copy(seq = 1), key, encrypted).tokenCipher)
        assertNull(CatalogProfileRow.of(profile.copy(token = null), codec(2), encrypted).tokenCipher)
        val family = CloudLocalCircle("a", "Семья", "ABCDEFGHJK", admin = "test-admin")
        val familyRow = CatalogCircleRow.of(family, key, null)
        assertNotEquals(family.admin, familyRow.adminCipher)
        assertTrue(familyRow.display(key).canAdminister)
        assertFalse(familyRow.copy(id = "b").display(key).canAdminister)
    }
}
