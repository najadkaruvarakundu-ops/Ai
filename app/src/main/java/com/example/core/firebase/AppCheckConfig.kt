package com.example.core.firebase

import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory

private const val TAG = "AppCheckInit"

// Firebase App Check SDK & AI Studio harness contract keys — do not rename.
private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"

// Marks whether a registered debug token was explicitly delivered via launch Intent so a
// standalone debug APK on a physical device does not get stuck using an unregistered random UUID.
private const val META_PREFS_NAME = "sonu_appcheck_meta"
private const val META_KEY_INJECTED_DEBUG_TOKEN = "has_injected_debug_token"

private val appCheckLock = Any()

@Volatile
private var appCheckInitialized = false

@Volatile
private var lastInstalledDebugTokenHash: Int? = null

internal enum class AppCheckProviderStrategy {
    DEBUG_WITH_INTENT_TOKEN,
    DEBUG_WITH_PERSISTED_TOKEN,
    RECAPTCHA,
    DEBUG_FALLBACK,
    UNAVAILABLE
}

internal fun resolveAppCheckStrategy(
    isDebugBuild: Boolean,
    intentDebugToken: String?,
    hasExplicitlyInjectedDebugToken: Boolean,
    hasPersistedDebugSecret: Boolean,
    recaptchaSiteKey: String?
): AppCheckProviderStrategy {
    if (isDebugBuild) {
        if (!intentDebugToken.isNullOrBlank()) {
            return AppCheckProviderStrategy.DEBUG_WITH_INTENT_TOKEN
        }
        if (hasExplicitlyInjectedDebugToken && hasPersistedDebugSecret) {
            return AppCheckProviderStrategy.DEBUG_WITH_PERSISTED_TOKEN
        }
        if (!recaptchaSiteKey.isNullOrBlank()) {
            return AppCheckProviderStrategy.RECAPTCHA
        }
        return AppCheckProviderStrategy.DEBUG_FALLBACK
    }
    return if (!recaptchaSiteKey.isNullOrBlank()) {
        AppCheckProviderStrategy.RECAPTCHA
    } else {
        AppCheckProviderStrategy.UNAVAILABLE
    }
}

private fun resolveRecaptchaSiteKey(context: Context): String? {
    val resId = context.resources.getIdentifier(
        RECAPTCHA_SITE_KEY_RES,
        "string",
        context.packageName
    )
    if (resId == 0) return null
    return context.getString(resId).trim().takeIf { it.isNotEmpty() }
}

/**
 * Initializes FirebaseApp (once) and installs the appropriate Firebase App Check provider
 * synchronously before Firestore, Auth, or Firebase AI Logic are accessed.
 *
 * - Debug build with launch Intent extra (`FIREBASE_APPCHECK_DEBUG_TOKEN`): persists the debug
 *   token synchronously via `.commit()` and installs [DebugAppCheckProviderFactory].
 * - Standalone debug APK on a real device without an injected debug token: uses the provisioned
 *   Android reCAPTCHA Enterprise provider (`recaptcha_site_key`) so App Check does not fail with
 *   an unregistered auto-generated debug UUID.
 * - Release build: always uses [RecaptchaAppCheckProviderFactory].
 */
fun configureAppCheck(context: Context, intent: Intent?) {
    val appContext = context.applicationContext ?: context
    synchronized(appCheckLock) {
        try {
            val firebaseApp = FirebaseApp.getApps(appContext).firstOrNull()
                ?: FirebaseApp.initializeApp(appContext)
            if (firebaseApp == null) {
                Log.e(TAG, "FirebaseApp could not be initialized. Verify app/google-services.json.")
                return
            }

            val intentDebugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)
                ?.trim()
                ?.takeIf { it.isNotEmpty() }

            if (appCheckInitialized) {
                val incomingHash = if (BuildConfig.DEBUG && intentDebugToken != null) {
                    intentDebugToken.hashCode()
                } else {
                    null
                }
                if (incomingHash == null || incomingHash == lastInstalledDebugTokenHash) {
                    return
                }
            }

            val persistenceKey = firebaseApp.persistenceKey
            val debugStorePrefs = appContext.getSharedPreferences(
                "$DEBUG_STORE_PREFIX$persistenceKey",
                Context.MODE_PRIVATE
            )
            val metaPrefs = appContext.getSharedPreferences(
                META_PREFS_NAME,
                Context.MODE_PRIVATE
            )
            val hasPersistedSecret = !debugStorePrefs.getString(DEBUG_SECRET_KEY, null).isNullOrBlank()
            val hasExplicitlyInjectedToken = metaPrefs.getBoolean(META_KEY_INJECTED_DEBUG_TOKEN, false)
            val recaptchaSiteKey = resolveRecaptchaSiteKey(appContext)

            val strategy = resolveAppCheckStrategy(
                isDebugBuild = BuildConfig.DEBUG,
                intentDebugToken = intentDebugToken,
                hasExplicitlyInjectedDebugToken = hasExplicitlyInjectedToken,
                hasPersistedDebugSecret = hasPersistedSecret,
                recaptchaSiteKey = recaptchaSiteKey
            )

            val appCheck = FirebaseAppCheck.getInstance(firebaseApp)

            when (strategy) {
                AppCheckProviderStrategy.DEBUG_WITH_INTENT_TOKEN -> {
                    // CRITICAL: Use synchronous commit() so DebugAppCheckProviderFactory reads
                    // the injected debug secret immediately without a background write race.
                    debugStorePrefs.edit()
                        .putString(DEBUG_SECRET_KEY, intentDebugToken)
                        .commit()
                    metaPrefs.edit()
                        .putBoolean(META_KEY_INJECTED_DEBUG_TOKEN, true)
                        .commit()
                    appCheck.installAppCheckProviderFactory(
                        DebugAppCheckProviderFactory.getInstance()
                    )
                    lastInstalledDebugTokenHash = intentDebugToken!!.hashCode()
                    appCheckInitialized = true
                    Log.d(TAG, "App Check debug secret persisted and DebugAppCheckProviderFactory installed.")
                }

                AppCheckProviderStrategy.DEBUG_WITH_PERSISTED_TOKEN -> {
                    appCheck.installAppCheckProviderFactory(
                        DebugAppCheckProviderFactory.getInstance()
                    )
                    appCheckInitialized = true
                    Log.d(TAG, "DebugAppCheckProviderFactory installed with persisted debug secret.")
                }

                AppCheckProviderStrategy.RECAPTCHA -> {
                    appCheck.installAppCheckProviderFactory(
                        RecaptchaAppCheckProviderFactory.getInstance(recaptchaSiteKey!!)
                    )
                    appCheckInitialized = true
                    if (BuildConfig.DEBUG) {
                        Log.d(
                            TAG,
                            "No FIREBASE_APPCHECK_DEBUG_TOKEN intent extra; installed RecaptchaAppCheckProviderFactory for device attestation."
                        )
                    } else {
                        Log.d(TAG, "RecaptchaAppCheckProviderFactory installed.")
                    }
                }

                AppCheckProviderStrategy.DEBUG_FALLBACK -> {
                    appCheck.installAppCheckProviderFactory(
                        DebugAppCheckProviderFactory.getInstance()
                    )
                    appCheckInitialized = true
                    Log.w(
                        TAG,
                        "No FIREBASE_APPCHECK_DEBUG_TOKEN or recaptcha_site_key found; installed DebugAppCheckProviderFactory. Register the Logcat debug secret in Firebase Console -> App Check -> Manage debug tokens."
                    )
                }

                AppCheckProviderStrategy.UNAVAILABLE -> {
                    Log.e(TAG, "recaptcha_site_key string resource is missing or blank; App Check not installed.")
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize Firebase App Check", e)
        }
    }
}
