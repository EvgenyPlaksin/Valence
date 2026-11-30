package com.lnight.valence.core.crypto

import org.signal.libsignal.protocol.IdentityKey
import org.signal.libsignal.protocol.IdentityKeyPair
import org.signal.libsignal.protocol.InvalidKeyIdException
import org.signal.libsignal.protocol.NoSessionException
import org.signal.libsignal.protocol.SignalProtocolAddress
import org.signal.libsignal.protocol.ecc.ECPublicKey
import org.signal.libsignal.protocol.groups.state.InMemorySenderKeyStore
import org.signal.libsignal.protocol.groups.state.SenderKeyRecord
import org.signal.libsignal.protocol.groups.state.SenderKeyStore
import org.signal.libsignal.protocol.state.IdentityKeyStore
import org.signal.libsignal.protocol.state.KyberPreKeyRecord
import org.signal.libsignal.protocol.state.KyberPreKeyStore
import org.signal.libsignal.protocol.state.PreKeyRecord
import org.signal.libsignal.protocol.state.PreKeyStore
import org.signal.libsignal.protocol.state.SessionRecord
import org.signal.libsignal.protocol.state.SessionStore
import org.signal.libsignal.protocol.state.SignalProtocolStore
import org.signal.libsignal.protocol.state.SignedPreKeyRecord
import org.signal.libsignal.protocol.state.SignedPreKeyStore
import org.signal.libsignal.protocol.state.impl.InMemoryKyberPreKeyStore
import java.util.UUID

@Suppress("TooManyFunctions")
internal class LibsignalProtocolStoreAdapter(
    private val store: SignalStateStore,
) : SignalProtocolStore,
    IdentityKeyStore,
    SessionStore,
    PreKeyStore,
    SignedPreKeyStore,
    KyberPreKeyStore,
    SenderKeyStore {
    private val senderKeys = InMemorySenderKeyStore()
    private val kyberUsage = InMemoryKyberPreKeyStore()

    override fun getIdentityKeyPair(): IdentityKeyPair =
        store.getIdentityKeyPair()?.copyBytes()?.let(::IdentityKeyPair)
            ?: throw IllegalStateException("Local identity key is missing")

    override fun getLocalRegistrationId(): Int =
        store.getRegistrationId() ?: throw IllegalStateException("Local registration id is missing")

    override fun saveIdentity(
        address: SignalProtocolAddress,
        identityKey: IdentityKey,
    ): IdentityKeyStore.IdentityChange {
        val changed =
            store.saveRemoteIdentity(address.name, CryptoBytes(identityKey.serialize()))
        return if (changed) {
            IdentityKeyStore.IdentityChange.REPLACED_EXISTING
        } else {
            IdentityKeyStore.IdentityChange.NEW_OR_UNCHANGED
        }
    }

    override fun isTrustedIdentity(
        address: SignalProtocolAddress,
        identityKey: IdentityKey,
        direction: IdentityKeyStore.Direction,
    ): Boolean = store.getRemoteIdentity(address.name)?.copyBytes()?.contentEquals(identityKey.serialize()) ?: true

    override fun getIdentity(address: SignalProtocolAddress): IdentityKey? =
        store.getRemoteIdentity(address.name)?.copyBytes()?.let(::IdentityKey)

    override fun loadSession(address: SignalProtocolAddress): SessionRecord =
        store.getSession(address.name)?.copyBytes()?.let(::SessionRecord) ?: SessionRecord()

    override fun loadExistingSessions(addresses: MutableList<SignalProtocolAddress>): MutableList<SessionRecord> =
        addresses
            .map { address ->
                if (!containsSession(address)) throw NoSessionException(address, "No session is stored")
                loadSession(address)
            }.toMutableList()

    override fun getSubDeviceSessions(name: String): MutableList<Int> =
        if (store.getSession(name) == null) mutableListOf() else mutableListOf(1)

    override fun storeSession(
        address: SignalProtocolAddress,
        record: SessionRecord,
    ) {
        store.putSession(address.name, CryptoBytes(record.serialize()))
    }

    override fun containsSession(address: SignalProtocolAddress): Boolean = store.getSession(address.name) != null

    override fun deleteSession(address: SignalProtocolAddress) {
        store.deleteSession(address.name)
    }

    override fun deleteAllSessions(name: String) {
        store.deleteSession(name)
    }

    override fun loadPreKey(preKeyId: Int): PreKeyRecord =
        store.getPreKey(preKeyId)?.copyBytes()?.let(::PreKeyRecord)
            ?: throw InvalidKeyIdException("Missing prekey $preKeyId")

    override fun storePreKey(
        preKeyId: Int,
        record: PreKeyRecord,
    ) {
        store.putPreKey(preKeyId, CryptoBytes(record.serialize()))
    }

    override fun containsPreKey(preKeyId: Int): Boolean = store.getPreKey(preKeyId) != null

    override fun removePreKey(preKeyId: Int) {
        store.removePreKey(preKeyId)
    }

    override fun loadSignedPreKey(signedPreKeyId: Int): SignedPreKeyRecord =
        store.getSignedPreKey(signedPreKeyId)?.copyBytes()?.let(::SignedPreKeyRecord)
            ?: throw InvalidKeyIdException("Missing signed prekey $signedPreKeyId")

    override fun loadSignedPreKeys(): MutableList<SignedPreKeyRecord> =
        store.getSignedPreKeys().map { SignedPreKeyRecord(it.copyBytes()) }.toMutableList()

    override fun storeSignedPreKey(
        signedPreKeyId: Int,
        record: SignedPreKeyRecord,
    ) {
        store.putSignedPreKey(signedPreKeyId, CryptoBytes(record.serialize()))
    }

    override fun containsSignedPreKey(signedPreKeyId: Int): Boolean = store.getSignedPreKey(signedPreKeyId) != null

    override fun removeSignedPreKey(signedPreKeyId: Int) {
        store.removeSignedPreKey(signedPreKeyId)
    }

    override fun loadKyberPreKey(kyberPreKeyId: Int): KyberPreKeyRecord =
        store.getKyberPreKey(kyberPreKeyId)?.copyBytes()?.let(::KyberPreKeyRecord)
            ?: throw InvalidKeyIdException("Missing Kyber prekey $kyberPreKeyId")

    override fun loadKyberPreKeys(): MutableList<KyberPreKeyRecord> =
        store.getKyberPreKeys().map { KyberPreKeyRecord(it.copyBytes()) }.toMutableList()

    override fun storeKyberPreKey(
        kyberPreKeyId: Int,
        record: KyberPreKeyRecord,
    ) {
        store.putKyberPreKey(kyberPreKeyId, CryptoBytes(record.serialize()))
        kyberUsage.storeKyberPreKey(kyberPreKeyId, record)
    }

    override fun containsKyberPreKey(kyberPreKeyId: Int): Boolean = store.getKyberPreKey(kyberPreKeyId) != null

    override fun markKyberPreKeyUsed(
        kyberPreKeyId: Int,
        signedPreKeyId: Int,
        baseKey: ECPublicKey,
    ) {
        kyberUsage.markKyberPreKeyUsed(kyberPreKeyId, signedPreKeyId, baseKey)
        store.markKyberPreKeyUsed(kyberPreKeyId, signedPreKeyId, CryptoBytes(baseKey.serialize()))
    }

    override fun storeSenderKey(
        sender: SignalProtocolAddress,
        distributionId: UUID,
        record: SenderKeyRecord,
    ) {
        senderKeys.storeSenderKey(sender, distributionId, record)
    }

    override fun loadSenderKey(
        sender: SignalProtocolAddress,
        distributionId: UUID,
    ): SenderKeyRecord? = senderKeys.loadSenderKey(sender, distributionId)
}
