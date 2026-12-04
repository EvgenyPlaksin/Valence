package com.lnight.valence.navigation

internal enum class AppLockAuthenticatorPolicy {
    StrongBiometricWithDeviceCredential,
    DeviceCredentialCompatible,
}

internal fun appLockAuthenticatorPolicy(apiLevel: Int): AppLockAuthenticatorPolicy =
    if (apiLevel >= DEVICE_CREDENTIAL_AUTHENTICATOR_API) {
        AppLockAuthenticatorPolicy.StrongBiometricWithDeviceCredential
    } else {
        AppLockAuthenticatorPolicy.DeviceCredentialCompatible
    }

private const val DEVICE_CREDENTIAL_AUTHENTICATOR_API = 30
