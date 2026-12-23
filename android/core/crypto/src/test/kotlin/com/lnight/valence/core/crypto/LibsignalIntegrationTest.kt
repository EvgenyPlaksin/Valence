package com.lnight.valence.core.crypto

import com.lnight.valence.core.model.MailboxId
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.signal.libsignal.metadata.ProtocolDuplicateMessageException
import org.signal.libsignal.metadata.SealedSessionCipher
import org.signal.libsignal.metadata.certificate.CertificateValidator
import org.signal.libsignal.metadata.certificate.InvalidCertificateException
import org.signal.libsignal.metadata.certificate.SenderCertificate
import org.signal.libsignal.metadata.certificate.ServerCertificate
import org.signal.libsignal.protocol.IdentityKeyPair
import org.signal.libsignal.protocol.SessionBuilder
import org.signal.libsignal.protocol.SignalProtocolAddress
import org.signal.libsignal.protocol.ecc.ECKeyPair
import org.signal.libsignal.protocol.ecc.ECPublicKey
import org.signal.libsignal.protocol.fingerprint.NumericFingerprintGenerator
import org.signal.libsignal.protocol.kem.KEMKeyPair
import org.signal.libsignal.protocol.kem.KEMKeyType
import org.signal.libsignal.protocol.message.PreKeySignalMessage
import org.signal.libsignal.protocol.state.KyberPreKeyRecord
import org.signal.libsignal.protocol.state.PreKeyBundle
import org.signal.libsignal.protocol.state.PreKeyRecord
import org.signal.libsignal.protocol.state.SignedPreKeyRecord
import org.signal.libsignal.protocol.state.impl.InMemorySignalProtocolStore
import java.time.Instant
import java.util.Optional
import java.util.UUID
import org.signal.libsignal.protocol.SessionCipher as SignalSessionCipher

@Suppress("LargeClass")
class LibsignalIntegrationTest {
    private val now = 1_800_000_000_000L
    private val aliceMailbox = MailboxId("mbx_aaaaaaaaaaaaaaaaaaaaaaaaaa")
    private val bobMailbox = MailboxId("mbx_aaaaaaaaaaaaaaaaaaaaaaaaae")
    private val aliceUuid = UUID(0L, 0L)
    private val bobUuid = UUID(0L, 1L)

    @Test
    fun `PQXDH sealed messages decrypt out of order and reject replay`() {
        val aliceIdentity = IdentityKeyPair.generate()
        val bobIdentity = IdentityKeyPair.generate()
        val aliceStore = InMemorySignalProtocolStore(aliceIdentity, 1001)
        val bobStore = InMemorySignalProtocolStore(bobIdentity, 1002)
        val bobKeys = createBobKeys(bobStore, bobIdentity, includeOneTimeKeys = true)
        val aliceAddress = SignalProtocolAddress(aliceUuid.toString(), 1)
        val bobAddress = SignalProtocolAddress(bobUuid.toString(), 1)

        SessionBuilder(aliceStore, bobAddress, aliceAddress).process(bobKeys.bundle, Instant.ofEpochMilli(now))

        val trustRoot = IdentityKeyPair.generate()
        val serverSigner = IdentityKeyPair.generate()
        val serverCertificate = ServerCertificate(trustRoot.privateKey, 1, serverSigner.publicKey.publicKey)
        val senderCertificate =
            serverCertificate
                .issue(
                    serverSigner.privateKey,
                    aliceUuid.toString(),
                    Optional.empty(),
                    1,
                    aliceIdentity.publicKey.publicKey,
                    now + CERTIFICATE_LIFETIME_MILLIS,
                )
        val aliceSealed = SealedSessionCipher(aliceStore, aliceUuid, null, 1)
        val bobSealed = SealedSessionCipher(bobStore, bobUuid, null, 1)
        val validator = CertificateValidator(trustRoot.publicKey.publicKey)
        val first =
            aliceSealed.encrypt(
                bobAddress,
                senderCertificate,
                byteArrayOf(1, 2, 3),
            )
        assertArrayEquals(byteArrayOf(1, 2, 3), bobSealed.decrypt(validator, first, now).paddedMessage)
        assertFalse(bobStore.containsPreKey(bobKeys.oneTimeEcId))
        assertTrue(bobStore.hasKyberPreKeyBeenUsed(bobKeys.oneTimeKyberId))

        val second = aliceSealed.encrypt(bobAddress, senderCertificate, byteArrayOf(4, 5))
        val third = aliceSealed.encrypt(bobAddress, senderCertificate, byteArrayOf(6, 7))
        assertArrayEquals(byteArrayOf(6, 7), bobSealed.decrypt(validator, third, now).paddedMessage)
        assertArrayEquals(byteArrayOf(4, 5), bobSealed.decrypt(validator, second, now).paddedMessage)
        org.junit.Assert.assertThrows(ProtocolDuplicateMessageException::class.java) {
            bobSealed.decrypt(validator, second, now)
        }
    }

    @Test
    fun `PQXDH falls back to retained last resort Kyber key`() {
        val aliceIdentity = IdentityKeyPair.generate()
        val bobIdentity = IdentityKeyPair.generate()
        val aliceStore = InMemorySignalProtocolStore(aliceIdentity, 1001)
        val bobStore = InMemorySignalProtocolStore(bobIdentity, 1002)
        val bobKeys = createBobKeys(bobStore, bobIdentity, includeOneTimeKeys = false)
        val aliceAddress = SignalProtocolAddress(aliceUuid.toString(), 1)
        val bobAddress = SignalProtocolAddress(bobUuid.toString(), 1)

        SessionBuilder(aliceStore, bobAddress, aliceAddress).process(bobKeys.bundle, Instant.ofEpochMilli(now))
        val encrypted =
            SignalSessionCipher(aliceStore, aliceAddress, bobAddress)
                .encrypt(byteArrayOf(8, 9), Instant.ofEpochMilli(now))
        val decrypted =
            SignalSessionCipher(bobStore, bobAddress, aliceAddress)
                .decrypt(PreKeySignalMessage(encrypted.serialize()))

        assertArrayEquals(byteArrayOf(8, 9), decrypted)
        assertTrue(bobStore.containsKyberPreKey(bobKeys.lastResortKyberId))
        assertEquals(PreKeyBundle.NULL_PRE_KEY_ID, bobKeys.bundle.preKeyId)
    }

    @Test
    fun `invalid and expired sender certificates are rejected`() {
        val sender = IdentityKeyPair.generate()
        val root = IdentityKeyPair.generate()
        val otherRoot = IdentityKeyPair.generate()
        val signer = IdentityKeyPair.generate()
        val serverCertificate = ServerCertificate(root.privateKey, 1, signer.publicKey.publicKey)
        val valid =
            serverCertificate.issue(
                signer.privateKey,
                aliceUuid.toString(),
                Optional.empty(),
                1,
                sender.publicKey.publicKey,
                now + CERTIFICATE_LIFETIME_MILLIS,
            )
        val expired =
            serverCertificate.issue(
                signer.privateKey,
                aliceUuid.toString(),
                Optional.empty(),
                1,
                sender.publicKey.publicKey,
                now - 1,
            )

        val validParsed = SenderCertificate(valid.serialized)
        val expiredParsed = SenderCertificate(expired.serialized)
        val wrongRootValidator = CertificateValidator(otherRoot.publicKey.publicKey)
        val rightRootValidator = CertificateValidator(root.publicKey.publicKey)

        org.junit.Assert.assertThrows(InvalidCertificateException::class.java) {
            wrongRootValidator.validate(validParsed, now)
        }
        org.junit.Assert.assertThrows(InvalidCertificateException::class.java) {
            rightRootValidator.validate(expiredParsed, now)
        }

        val result =
            LibsignalSenderCertificateValidator(
                object : TrustRootProvider {
                    override fun publicKey(): CryptoBytes = CryptoBytes(otherRoot.publicKey.publicKey.serialize())
                },
                MailboxUuidMapper(),
            ).validate(valid.serialized, now)
        assertEquals(CryptoResult.Failure(CryptoFailure.InvalidCertificate), result)
        assertEquals(
            CryptoResult.Failure(CryptoFailure.ExpiredCertificate),
            LibsignalSenderCertificateValidator(
                object : TrustRootProvider {
                    override fun publicKey(): CryptoBytes = CryptoBytes(root.publicKey.publicKey.serialize())
                },
                MailboxUuidMapper(),
            ).validate(expired.serialized, now),
        )
    }

    @Test
    fun `zero bundle registration id establishes a session for a distinct local registration id`() {
        val aliceStore = TestSignalStateStore()
        val bobStore = TestSignalStateStore()
        val aliceKeys = LibsignalKeyStore()
        val bobKeys = LibsignalKeyStore()
        assertTrue(aliceKeys.createIdentityKeyPair(aliceStore) is CryptoResult.Success)
        assertTrue(bobKeys.createIdentityKeyPair(bobStore) is CryptoResult.Success)
        val bobRegistration =
            LibsignalPreKeyProvider()
                .createRegistrationMaterial(bobStore, 1, 100, listOf(10), listOf(20), now)
        assertTrue(bobRegistration is CryptoResult.Success)
        val material = (bobRegistration as CryptoResult.Success).value
        assertNotEquals(0, material.registrationId)
        val bundle =
            RemotePreKeyBundle(
                registrationId = 0,
                deviceId = 1,
                oneTimePreKey = material.oneTimePreKeys.single(),
                signedPreKey = material.signedPreKey,
                identityKey = material.identityKey,
                kyberPreKey = material.oneTimeKyberPreKeys.single(),
            )
        val cipher = LibsignalSessionCipher(MailboxUuidMapper())

        assertEquals(
            CryptoResult.Success(Unit),
            cipher.processPreKeyBundle(aliceStore, aliceMailbox, bobMailbox, bundle, now),
        )
        val encrypted =
            cipher.encrypt(aliceStore, aliceMailbox, bobMailbox, byteArrayOf(31, 32, 33), now)
        assertTrue(encrypted is CryptoResult.Success)
        val decrypted =
            cipher.decrypt(
                bobStore,
                bobMailbox,
                aliceMailbox,
                (encrypted as CryptoResult.Success).value,
                now,
            )

        assertTrue(decrypted is CryptoResult.Success)
        assertArrayEquals(byteArrayOf(31, 32, 33), (decrypted as CryptoResult.Success).value)
    }

    @Test
    fun `invalid signatures under a differing identity key fail bundle validation`() {
        val bobStore = TestSignalStateStore()
        val bobIdentity = LibsignalKeyStore()
        assertTrue(bobIdentity.createIdentityKeyPair(bobStore) is CryptoResult.Success)
        val registration =
            LibsignalPreKeyProvider()
                .createRegistrationMaterial(bobStore, 1, 100, listOf(10), listOf(20), now)
        assertTrue(registration is CryptoResult.Success)
        val material = (registration as CryptoResult.Success).value
        val changedIdentityStore = TestSignalStateStore()
        assertTrue(LibsignalKeyStore().createIdentityKeyPair(changedIdentityStore) is CryptoResult.Success)
        val changedIdentity =
            LibsignalKeyStore().identityPublicKey(changedIdentityStore) as CryptoResult.Success
        val bundle =
            RemotePreKeyBundle(
                registrationId = 0,
                deviceId = 1,
                oneTimePreKey = material.oneTimePreKeys.single(),
                signedPreKey = material.signedPreKey,
                identityKey = changedIdentity.value,
                kyberPreKey = material.oneTimeKyberPreKeys.single(),
            )

        assertEquals(
            CryptoResult.Failure(CryptoFailure.InvalidSignature),
            LibsignalPreKeyBundleValidator().validate(bundle),
        )
    }

    @Test
    fun `safety numbers and QR fingerprints match for both parties`() {
        val alice = IdentityKeyPair.generate()
        val bob = IdentityKeyPair.generate()
        val aliceStableId = aliceMailbox.value.encodeToByteArray()
        val bobStableId = bobMailbox.value.encodeToByteArray()
        val generator = NumericFingerprintGenerator(5200)
        val aliceView =
            generator
                .createFor(1, aliceStableId, alice.publicKey, bobStableId, bob.publicKey)
        val bobView =
            generator
                .createFor(1, bobStableId, bob.publicKey, aliceStableId, alice.publicKey)
        val port = LibsignalSafetyNumberGenerator()
        val aliceResult =
            port.generate(
                aliceStableId,
                alice.publicKey.serialize(),
                bobStableId,
                bob.publicKey.serialize(),
            )
        val bobResult =
            port.generate(
                bobStableId,
                bob.publicKey.serialize(),
                aliceStableId,
                alice.publicKey.serialize(),
            )
        assertTrue(aliceResult is CryptoResult.Success)
        assertTrue(bobResult is CryptoResult.Success)
        val aliceSafetyNumber = (aliceResult as CryptoResult.Success).value
        val bobSafetyNumber = (bobResult as CryptoResult.Success).value

        assertEquals(
            60,
            aliceSafetyNumber.digits.filter(Char::isDigit).length,
        )
        assertEquals(aliceView.displayableFingerprint.displayText, aliceSafetyNumber.digits)
        assertEquals(aliceSafetyNumber.digits, bobSafetyNumber.digits)
        assertTrue(aliceView.scannableFingerprint.compareTo(bobView.scannableFingerprint.serialized))
        assertTrue(bobView.scannableFingerprint.compareTo(aliceView.scannableFingerprint.serialized))
        assertTrue(aliceView.scannableFingerprint.compareTo(bobSafetyNumber.qrPayload.copyBytes()))
        assertTrue(bobView.scannableFingerprint.compareTo(aliceSafetyNumber.qrPayload.copyBytes()))
    }

    @Test
    @Suppress("LongMethod")
    fun `scanned safety QR matches bidirectionally and rejects unrelated or invalid data`() {
        val alice = IdentityKeyPair.generate()
        val bob = IdentityKeyPair.generate()
        val thirdParty = IdentityKeyPair.generate()
        val port = LibsignalSafetyNumberGenerator()
        val aliceToBob =
            port.generate(
                aliceMailbox.value.encodeToByteArray(),
                alice.publicKey.serialize(),
                bobMailbox.value.encodeToByteArray(),
                bob.publicKey.serialize(),
            ) as CryptoResult.Success
        val bobToAlice =
            port.generate(
                bobMailbox.value.encodeToByteArray(),
                bob.publicKey.serialize(),
                aliceMailbox.value.encodeToByteArray(),
                alice.publicKey.serialize(),
            ) as CryptoResult.Success
        val aliceToThirdParty =
            port.generate(
                aliceMailbox.value.encodeToByteArray(),
                alice.publicKey.serialize(),
                bobMailbox.value.encodeToByteArray(),
                thirdParty.publicKey.serialize(),
            ) as CryptoResult.Success

        fun payload(bytes: ByteArray): String =
            "VALENCE-SN:v1:" +
                java.util.Base64
                    .getEncoder()
                    .withoutPadding()
                    .encodeToString(bytes)

        val alicePayload = payload(aliceToBob.value.qrPayload.copyBytes())
        val bobPayload = payload(bobToAlice.value.qrPayload.copyBytes())
        val aliceView =
            port.verifyScanned(
                aliceMailbox.value.encodeToByteArray(),
                alice.publicKey.serialize(),
                bobMailbox.value.encodeToByteArray(),
                bob.publicKey.serialize(),
                bobPayload,
            )
        val bobView =
            port.verifyScanned(
                bobMailbox.value.encodeToByteArray(),
                bob.publicKey.serialize(),
                aliceMailbox.value.encodeToByteArray(),
                alice.publicKey.serialize(),
                alicePayload,
            )
        assertTrue(
            (aliceView as CryptoResult.Success).value
                is ScannedSafetyNumberMatch.Match,
        )
        assertTrue(
            (bobView as CryptoResult.Success).value
                is ScannedSafetyNumberMatch.Match,
        )

        val thirdPartyPayload = payload(aliceToThirdParty.value.qrPayload.copyBytes())
        val mismatch =
            port.verifyScanned(
                aliceMailbox.value.encodeToByteArray(),
                alice.publicKey.serialize(),
                bobMailbox.value.encodeToByteArray(),
                bob.publicKey.serialize(),
                thirdPartyPayload,
            )
        assertEquals(
            ScannedSafetyNumberMatch.Mismatch,
            (mismatch as CryptoResult.Success).value,
        )

        listOf(
            "valence://invite/v1?m=mbx_test",
            "VALENCE-SN:v1:",
            "VALENCE-SN:v2:AAAA",
            "VALENCE-SN:v1:not-base64",
        ).forEach { invalid ->
            assertEquals(
                ScannedSafetyNumberMatch.InvalidFormat,
                (
                    port.verifyScanned(
                        aliceMailbox.value.encodeToByteArray(),
                        alice.publicKey.serialize(),
                        bobMailbox.value.encodeToByteArray(),
                        bob.publicKey.serialize(),
                        invalid,
                    ) as CryptoResult.Success
                ).value,
            )
        }
    }

    @Test
    fun `changed identity QR verifies against replacement identity`() {
        val alice = IdentityKeyPair.generate()
        val originalBob = IdentityKeyPair.generate()
        val replacementBob = IdentityKeyPair.generate()
        val port = LibsignalSafetyNumberGenerator()
        val replacement =
            port.generate(
                bobMailbox.value.encodeToByteArray(),
                replacementBob.publicKey.serialize(),
                aliceMailbox.value.encodeToByteArray(),
                alice.publicKey.serialize(),
            ) as CryptoResult.Success
        val replacementPayload =
            "VALENCE-SN:v1:" +
                java.util.Base64
                    .getEncoder()
                    .withoutPadding()
                    .encodeToString(replacement.value.qrPayload.copyBytes())
        val result =
            port.verifyScanned(
                aliceMailbox.value.encodeToByteArray(),
                alice.publicKey.serialize(),
                bobMailbox.value.encodeToByteArray(),
                replacementBob.publicKey.serialize(),
                replacementPayload,
            )
        assertTrue(
            (result as CryptoResult.Success).value
                is ScannedSafetyNumberMatch.Match,
        )
        val wrongPayload =
            port.generate(
                aliceMailbox.value.encodeToByteArray(),
                alice.publicKey.serialize(),
                bobMailbox.value.encodeToByteArray(),
                originalBob.publicKey.serialize(),
            ) as CryptoResult.Success
        val mismatch =
            port.verifyScanned(
                aliceMailbox.value.encodeToByteArray(),
                alice.publicKey.serialize(),
                bobMailbox.value.encodeToByteArray(),
                replacementBob.publicKey.serialize(),
                "VALENCE-SN:v1:" +
                    java.util.Base64
                        .getEncoder()
                        .withoutPadding()
                        .encodeToString(wrongPayload.value.qrPayload.copyBytes()),
            )
        assertEquals(
            ScannedSafetyNumberMatch.Mismatch,
            (mismatch as CryptoResult.Success).value,
        )
    }

    @Test
    fun `safety fingerprint hash is sha256 of libsignal scannable bytes`() {
        val alice = IdentityKeyPair.generate()
        val bob = IdentityKeyPair.generate()
        val safety =
            LibsignalSafetyNumberGenerator()
                .generate(
                    aliceMailbox.value.encodeToByteArray(),
                    alice.publicKey.serialize(),
                    bobMailbox.value.encodeToByteArray(),
                    bob.publicKey.serialize(),
                ) as CryptoResult.Success
        val hash =
            LibsignalSafetyNumberFingerprintHasher()
                .sha256(safety.value.qrPayload.copyBytes()) as CryptoResult.Success

        assertArrayEquals(
            java.security.MessageDigest
                .getInstance("SHA-256")
                .digest(safety.value.qrPayload.copyBytes()),
            hash.value.copyBytes(),
        )
    }

    @Test
    fun `changed identity is distinguishable from first use`() {
        val remote = IdentityKeyPair.generate()
        val replacement = IdentityKeyPair.generate()
        val store = LibsignalProtocolStoreAdapter(TestSignalStateStore())
        val address = SignalProtocolAddress(bobUuid.toString(), 1)

        assertEquals(
            org.signal.libsignal.protocol.state.IdentityKeyStore.IdentityChange.NEW_OR_UNCHANGED,
            store.saveIdentity(address, remote.publicKey),
        )
        assertEquals(
            org.signal.libsignal.protocol.state.IdentityKeyStore.IdentityChange.REPLACED_EXISTING,
            store.saveIdentity(address, replacement.publicKey),
        )
    }

    @Test
    fun `mailbox id round trips its canonical UUID without accepting noncanonical padding`() {
        val mapper = MailboxUuidMapper()

        assertEquals(aliceUuid, mapper.toUuid(aliceMailbox))
        assertEquals(aliceMailbox, mapper.fromUuid(aliceUuid.toString()))
        assertEquals(null, mapper.toUuid(MailboxId("mbx_aaaaaaaaaaaaaaaaaaaaaaaaab")))
        assertEquals(null, mapper.fromUuid("ABCDEF00-0000-0000-0000-000000000000"))
    }

    @Test
    fun `delivery key hash verifies only the matching fixed length key`() {
        val generator = LibsignalDeliveryKeyGenerator()
        val generated = generator.generate()
        assertTrue(generated is CryptoResult.Success)
        val material = (generated as CryptoResult.Success).value

        assertEquals(16, material.key.copyBytes().size)
        assertEquals(32, material.sha256.copyBytes().size)
        assertTrue(generator.verify(material.key.copyBytes(), material.sha256.copyBytes()))
        assertFalse(generator.verify(material.key.copyBytes(), ByteArray(32)))
        assertFalse(generator.verify(material.key.copyBytes(), ByteArray(31)))
    }

    @Test
    fun `registration material signatures cover exact serialized public keys`() {
        val store = TestSignalStateStore()
        val identityStore = LibsignalKeyStore()
        val provider = LibsignalPreKeyProvider()
        val createdIdentity = identityStore.createIdentityKeyPair(store)
        assertTrue(createdIdentity is CryptoResult.Success)

        val result = provider.createRegistrationMaterial(store, 1, 100, listOf(10), listOf(20), now)
        assertTrue(result is CryptoResult.Success)
        val registration = (result as CryptoResult.Success).value
        val identityPair = IdentityKeyPair(requireNotNull(store.getIdentityKeyPair()).copyBytes())
        val signed = registration.signedPreKey
        val kyber = registration.oneTimeKyberPreKeys.single()

        assertTrue(
            identityPair.publicKey.publicKey.verifySignature(
                signed.publicKey.copyBytes(),
                requireNotNull(signed.signature).copyBytes(),
            ),
        )
        assertTrue(
            identityPair.publicKey.publicKey.verifySignature(
                kyber.publicKey.copyBytes(),
                requireNotNull(kyber.signature).copyBytes(),
            ),
        )
        assertNotEquals(signed.publicKey, kyber.publicKey)
    }

    @Test
    fun `registration rejects a last resort id reused by a one time kyber prekey`() {
        val result =
            LibsignalPreKeyProvider()
                .createRegistrationMaterial(TestSignalStateStore(), 1, 30, listOf(30), listOf(30), now)

        assertEquals(CryptoResult.Failure(CryptoFailure.InvalidInput), result)
    }

    @Test
    fun `session bundle without required signatures returns invalid input`() {
        val bundle =
            RemotePreKeyBundle(
                registrationId = 1,
                deviceId = 1,
                oneTimePreKey = null,
                signedPreKey = PublicPreKey(1, CryptoBytes(byteArrayOf(1)), null),
                identityKey = CryptoBytes(byteArrayOf(1)),
                kyberPreKey = PublicPreKey(2, CryptoBytes(byteArrayOf(1)), null),
            )

        assertEquals(
            CryptoResult.Failure(CryptoFailure.InvalidInput),
            LibsignalSessionCipher(MailboxUuidMapper())
                .processPreKeyBundle(TestSignalStateStore(), aliceMailbox, bobMailbox, bundle, now),
        )
    }

    @Test
    @Suppress("LongMethod")
    fun `crypto ports establish a pqxdh session and seal a first message`() {
        val aliceStore = TestSignalStateStore()
        val bobStore = TestSignalStateStore()
        val aliceKeys = LibsignalKeyStore()
        val bobKeys = LibsignalKeyStore()
        assertTrue(aliceKeys.createIdentityKeyPair(aliceStore) is CryptoResult.Success)
        assertTrue(bobKeys.createIdentityKeyPair(bobStore) is CryptoResult.Success)

        val bobRegistration =
            LibsignalPreKeyProvider()
                .createRegistrationMaterial(bobStore, 1, 100, listOf(10), listOf(20), now)
        assertTrue(bobRegistration is CryptoResult.Success)
        val bobMaterial = (bobRegistration as CryptoResult.Success).value
        val bundle =
            RemotePreKeyBundle(
                registrationId = bobMaterial.registrationId,
                deviceId = 1,
                oneTimePreKey = bobMaterial.oneTimePreKeys.single(),
                signedPreKey = bobMaterial.signedPreKey,
                identityKey = bobMaterial.identityKey,
                kyberPreKey = bobMaterial.oneTimeKyberPreKeys.single(),
            )
        val sessions = LibsignalSessionCipher(MailboxUuidMapper())
        assertEquals(
            CryptoResult.Success(Unit),
            sessions.processPreKeyBundle(aliceStore, aliceMailbox, bobMailbox, bundle, now),
        )

        val aliceIdentity = IdentityKeyPair(requireNotNull(aliceStore.getIdentityKeyPair()).copyBytes())
        val trustRoot = IdentityKeyPair.generate()
        val serverSigner = IdentityKeyPair.generate()
        val serverCertificate = ServerCertificate(trustRoot.privateKey, 1, serverSigner.publicKey.publicKey)
        val senderCertificate =
            serverCertificate.issue(
                serverSigner.privateKey,
                aliceUuid.toString(),
                Optional.empty(),
                1,
                aliceIdentity.publicKey.publicKey,
                now + CERTIFICATE_LIFETIME_MILLIS,
            )
        val validator =
            LibsignalSenderCertificateValidator(
                object : TrustRootProvider {
                    override fun publicKey(): CryptoBytes = CryptoBytes(trustRoot.publicKey.publicKey.serialize())
                },
                MailboxUuidMapper(),
            )
        val sender = LibsignalSealedSender(validator, MailboxUuidMapper())
        val recipient = LibsignalSealedSender(validator, MailboxUuidMapper())
        val plaintext = byteArrayOf(21, 22, 23)

        val sealed = sender.seal(aliceStore, aliceMailbox, bobMailbox, senderCertificate.serialized, plaintext)
        assertTrue(sealed is CryptoResult.Success)
        val serverTs = now + 60 * 60 * 1000L
        val envelope = (sealed as CryptoResult.Success).value
        val unsealed = recipient.unseal(bobStore, bobMailbox, envelope, serverTs)

        assertTrue(unsealed is SealedUnsealResult.Decrypted)
        val message = (unsealed as SealedUnsealResult.Decrypted).message
        assertEquals(aliceMailbox, message.senderMailboxId)
        assertEquals(CryptoBytes(aliceIdentity.publicKey.serialize()), message.senderIdentityKey)
        assertArrayEquals(plaintext, message.plaintext.copyBytes())

        val controlPayload = "control:delivery_receipt:receipt-1".encodeToByteArray()
        val sealedControl =
            sender.seal(
                aliceStore,
                aliceMailbox,
                bobMailbox,
                senderCertificate.serialized,
                controlPayload,
            )
        assertTrue(sealedControl is CryptoResult.Success)
        val unsealedControl = recipient.unseal(bobStore, bobMailbox, sealedControl.successValue(), serverTs)
        assertTrue(unsealedControl is SealedUnsealResult.Decrypted)
        assertArrayEquals(
            controlPayload,
            (unsealedControl as SealedUnsealResult.Decrypted).message.plaintext.copyBytes(),
        )

        val second =
            sender.seal(
                aliceStore,
                aliceMailbox,
                bobMailbox,
                senderCertificate.serialized,
                byteArrayOf(24, 25),
            )
        val third = sender.seal(aliceStore, aliceMailbox, bobMailbox, senderCertificate.serialized, byteArrayOf(26, 27))
        assertTrue(second is CryptoResult.Success)
        assertTrue(third is CryptoResult.Success)
        val thirdMessage = recipient.unseal(bobStore, bobMailbox, third.successValue(), serverTs)
        val secondEnvelope = second.successValue()
        val secondMessage = recipient.unseal(bobStore, bobMailbox, secondEnvelope, serverTs)
        assertTrue(thirdMessage is SealedUnsealResult.Decrypted)
        assertTrue(secondMessage is SealedUnsealResult.Decrypted)
        assertArrayEquals(
            byteArrayOf(26, 27),
            (thirdMessage as SealedUnsealResult.Decrypted).message.plaintext.copyBytes(),
        )
        assertArrayEquals(
            byteArrayOf(24, 25),
            (secondMessage as SealedUnsealResult.Decrypted).message.plaintext.copyBytes(),
        )
        assertEquals(
            SealedUnsealResult.Duplicate,
            recipient.unseal(bobStore, bobMailbox, secondEnvelope, serverTs),
        )
    }

    @Test
    fun `protocol invalid sealed message maps to a rejected inbound result`() {
        val failure =
            org.signal.libsignal.metadata.ProtocolInvalidMessageException(
                org.signal.libsignal.protocol
                    .InvalidMessageException("invalid Whisper message"),
                "sender",
                1,
            )

        assertEquals(
            SealedUnsealResult.Rejected(CryptoFailure.InvalidInput),
            LibsignalSealedSender.rejectedInvalidMessage(failure),
        )
    }

    private fun createBobKeys(
        store: InMemorySignalProtocolStore,
        identity: IdentityKeyPair,
        includeOneTimeKeys: Boolean,
    ): BobKeys {
        val signedId = 1
        val lastResortKyberId = 100
        val signedPair = ECKeyPair.generate()
        val signedSignature = identity.privateKey.calculateSignature(signedPair.publicKey.serialize())
        store.storeSignedPreKey(signedId, SignedPreKeyRecord(signedId, now, signedPair, signedSignature))

        val lastResortPair = KEMKeyPair.generate(KEMKeyType.KYBER_1024)
        val lastResortSignature = identity.privateKey.calculateSignature(lastResortPair.publicKey.serialize())
        store.storeKyberPreKey(
            lastResortKyberId,
            KyberPreKeyRecord(lastResortKyberId, now, lastResortPair, lastResortSignature),
        )

        val ecId = if (includeOneTimeKeys) 10 else PreKeyBundle.NULL_PRE_KEY_ID
        val ecRecord =
            if (includeOneTimeKeys) {
                PreKeyRecord(ecId, ECKeyPair.generate()).also { store.storePreKey(ecId, it) }
            } else {
                null
            }
        val kyberId = if (includeOneTimeKeys) 20 else lastResortKyberId
        val kyberPair = if (includeOneTimeKeys) KEMKeyPair.generate(KEMKeyType.KYBER_1024) else lastResortPair
        val kyberSignature =
            if (includeOneTimeKeys) {
                identity.privateKey.calculateSignature(kyberPair.publicKey.serialize())
            } else {
                lastResortSignature
            }
        if (includeOneTimeKeys) {
            store.storeKyberPreKey(
                kyberId,
                KyberPreKeyRecord(kyberId, now, kyberPair, kyberSignature),
            )
        }
        val bundle =
            PreKeyBundle(
                store.localRegistrationId,
                1,
                ecId,
                ecRecord?.keyPair?.publicKey,
                signedId,
                signedPair.publicKey,
                signedSignature,
                identity.publicKey,
                kyberId,
                kyberPair.publicKey,
                kyberSignature,
            )
        return BobKeys(bundle, ecId, kyberId, lastResortKyberId)
    }

    private data class BobKeys(
        val bundle: PreKeyBundle,
        val oneTimeEcId: Int,
        val oneTimeKyberId: Int,
        val lastResortKyberId: Int,
    )

    private fun <T> CryptoResult<T>.successValue(): T =
        when (this) {
            is CryptoResult.Success -> value
            is CryptoResult.Failure -> throw AssertionError(reason)
        }

    private class TestSignalStateStore : SignalStateStore {
        private val sessions = mutableMapOf<String, CryptoBytes>()
        private val preKeys = mutableMapOf<Int, CryptoBytes>()
        private val signedPreKeys = mutableMapOf<Int, CryptoBytes>()
        private val kyberPreKeys = mutableMapOf<Int, CryptoBytes>()
        private val remoteIdentities = mutableMapOf<String, CryptoBytes>()
        private var identityKeyPair: CryptoBytes? = null
        private var registrationId: Int? = null

        override fun getIdentityKeyPair(): CryptoBytes? = identityKeyPair

        override fun putIdentityKeyPair(serialized: CryptoBytes) {
            identityKeyPair = serialized
        }

        override fun getRegistrationId(): Int? = registrationId

        override fun putRegistrationId(registrationId: Int) {
            this.registrationId = registrationId
        }

        override fun getRemoteIdentity(address: String): CryptoBytes? = remoteIdentities[address]

        override fun saveRemoteIdentity(
            address: String,
            identityKey: CryptoBytes,
        ): Boolean {
            val previous = remoteIdentities.put(address, identityKey)
            return previous != null && previous != identityKey
        }

        override fun getSession(address: String): CryptoBytes? = sessions[address]

        override fun putSession(
            address: String,
            serialized: CryptoBytes,
        ) {
            sessions[address] = serialized
        }

        override fun deleteSession(address: String) {
            sessions.remove(address)
        }

        override fun getPreKey(id: Int): CryptoBytes? = preKeys[id]

        override fun putPreKey(
            id: Int,
            serialized: CryptoBytes,
        ) {
            preKeys[id] = serialized
        }

        override fun removePreKey(id: Int) {
            preKeys.remove(id)
        }

        override fun getSignedPreKey(id: Int): CryptoBytes? = signedPreKeys[id]

        override fun getSignedPreKeys(): List<CryptoBytes> = signedPreKeys.values.toList()

        override fun putSignedPreKey(
            id: Int,
            serialized: CryptoBytes,
        ) {
            signedPreKeys[id] = serialized
        }

        override fun removeSignedPreKey(id: Int) {
            signedPreKeys.remove(id)
        }

        override fun getKyberPreKey(id: Int): CryptoBytes? = kyberPreKeys[id]

        override fun getKyberPreKeys(): List<CryptoBytes> = kyberPreKeys.values.toList()

        override fun putKyberPreKey(
            id: Int,
            serialized: CryptoBytes,
        ) {
            kyberPreKeys[id] = serialized
        }

        override fun markKyberPreKeyUsed(
            id: Int,
            signedPreKeyId: Int,
            baseKey: CryptoBytes,
        ) = Unit
    }

    private companion object {
        const val CERTIFICATE_LIFETIME_MILLIS = 24 * 60 * 60 * 1000L
    }
}
