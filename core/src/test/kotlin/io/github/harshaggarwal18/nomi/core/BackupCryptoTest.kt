package io.github.harshaggarwal18.nomi.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class BackupCryptoTest {
    private val plain = """{"app":"Nomi","thoughts":[{"text":"Pay Aman ₹500"}]}"""
    private val key = BackupCrypto.newKey("correct horse", rounds = 1_000)

    @Test fun sealedBackupHidesTheWords() {
        val sealed = BackupCrypto.seal(plain, key)
        assertTrue(BackupCrypto.isSealed(sealed))
        assertFalse(BackupCrypto.isSealed(plain))
        assertFalse("no words in the clear", sealed.contains("Aman"))
    }

    @Test fun rightPasswordOpensIt() {
        val sealed = BackupCrypto.seal(plain, key)
        assertEquals(plain, BackupCrypto.open(sealed, "correct horse"))
        assertEquals(plain, BackupCrypto.open(sealed, key.bytes))
    }

    @Test fun wrongPasswordIsRefused() {
        val sealed = BackupCrypto.seal(plain, key)
        try {
            BackupCrypto.open(sealed, "wrong horse")
            fail("opened with the wrong password")
        } catch (e: BackupCrypto.WrongPassword) {
            // expected
        }
    }

    @Test fun aChangedFileIsRefused() {
        val sealed = BackupCrypto.seal(plain, key)
        val data = org.json.JSONObject(sealed).getString("data")
        val flipped = (if (data[5] == 'A') 'B' else 'A').toString()
        val tampered = sealed.replace(data, data.substring(0, 5) + flipped + data.substring(6))
        try {
            BackupCrypto.open(tampered, key.bytes)
            fail("a changed backup was accepted")
        } catch (e: BackupCrypto.WrongPassword) {
            // expected: GCM notices
        }
    }

    @Test fun eachSealIsDifferent() {
        assertFalse(BackupCrypto.seal(plain, key) == BackupCrypto.seal(plain, key))
    }
}
