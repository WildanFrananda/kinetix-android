package com.kinetix.shop.services.storage

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.kinetix.shop.core.failure.StorageFailure
import com.kinetix.shop.core.failure.StorageFailureReason
import com.kinetix.shop.core.result.Err
import com.kinetix.shop.core.result.Ok
import com.kinetix.shop.models.auth.StoredSession
import com.kinetix.shop.models.ids.AccountId
import com.kinetix.shop.models.ids.PrincipalId
import java.io.File
import java.security.GeneralSecurityException
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class KeyStoreAndTokenStoreInstrumentedTest {
    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        encodeDefaults = true
    }

    @Test
    fun keyStoreCipherEncryptsAndDecryptsWithDistinctIvsAndRejectsTampering() {
        val cipher = KeyStoreSessionCipher()
        val plaintext = """{"accessToken":"acc-live-123","refreshToken":"ref-live-456"}""".encodeToByteArray()

        val firstCiphertext = cipher.encrypt(plaintext)
        val secondCiphertext = cipher.encrypt(plaintext)

        assertTrue(firstCiphertext.size > 12 + plaintext.size)
        assertFalse(firstCiphertext.contentEquals(secondCiphertext))
        assertFalse(firstCiphertext.copyOfRange(0, 12).contentEquals(secondCiphertext.copyOfRange(0, 12)))

        assertArrayEquals(plaintext, cipher.decrypt(firstCiphertext))
        assertArrayEquals(plaintext, cipher.decrypt(secondCiphertext))

        val tampered = firstCiphertext.copyOf()
        tampered[tampered.lastIndex] = (tampered[tampered.lastIndex].toInt() xor 0xFF).toByte()
        var tamperedRejected = false
        try {
            cipher.decrypt(tampered)
        } catch (_: GeneralSecurityException) {
            tamperedRejected = true
        }
        assertTrue(tamperedRejected)

        var shortRejected = false
        try {
            cipher.decrypt(ByteArray(12))
        } catch (_: IllegalArgumentException) {
            shortRejected = true
        }
        assertTrue(shortRejected)
    }

    @Test
    fun encryptedFileTokenStoreRoundTripsRealKeyStoreHandlesCorruptionAndClears() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val storageDir = File(context.cacheDir, "keystore-token-store-${UUID.randomUUID()}")
        val store = EncryptedFileTokenStore(
            storageDirectory = storageDir,
            cipher = KeyStoreSessionCipher(),
            json = json,
            ioDispatcher = Dispatchers.IO,
        )
        val expectedSession = StoredSession(
            accessToken = "jwt-access-token-secret",
            refreshToken = "jwt-refresh-token-secret",
            expiresAtEpochSeconds = 1_800_000_000L,
            accountId = AccountId(42L),
            principalId = PrincipalId("buyer-principal-42"),
            email = "buyer@kinetix.shop",
            role = "customer",
        )

        try {
            runBlocking {
                val emptyRead = store.read()
                assertTrue(emptyRead is Ok)
                assertNull((emptyRead as Ok).value)

                val writeResult = store.write(expectedSession)
                assertTrue(writeResult is Ok)

                val encryptedFile = File(storageDir, "kinetix_session.enc")
                assertTrue(encryptedFile.exists())
                val rawDiskText = encryptedFile.readBytes().decodeToString()
                assertFalse(rawDiskText.contains("jwt-access-token-secret"))
                assertFalse(rawDiskText.contains("jwt-refresh-token-secret"))

                val readBack = store.read()
                assertTrue(readBack is Ok)
                assertEquals(expectedSession, (readBack as Ok).value)

                val corrupted = encryptedFile.readBytes()
                corrupted[corrupted.lastIndex] = (corrupted[corrupted.lastIndex].toInt() xor 0x5A).toByte()
                encryptedFile.writeBytes(corrupted)

                val corruptRead = store.read()
                assertTrue(corruptRead is Err)
                assertEquals(
                    StorageFailure(StorageFailureReason.READ_FAILED),
                    (corruptRead as Err).failure,
                )

                val clearResult = store.clear()
                assertTrue(clearResult is Ok)
                assertFalse(encryptedFile.exists())

                val afterClear = store.read()
                assertTrue(afterClear is Ok)
                assertNull((afterClear as Ok).value)
            }
        } finally {
            storageDir.deleteRecursively()
        }
    }
}
