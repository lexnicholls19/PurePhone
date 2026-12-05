package com.lexnicholls.purephone

import android.net.Uri
import android.provider.ContactsContract
import android.telecom.Call
import android.telecom.CallScreeningService
import com.lexnicholls.purephone.data.AppSettings
import com.lexnicholls.purephone.data.BlockedCallEntity
import com.lexnicholls.purephone.data.PurePhoneDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Servicio para filtrar llamadas entrantes.
 * Verifica si el número está en la lista de contactos o en la lista blanca mediante normalización E.164.
 */
class PureCallScreeningService : CallScreeningService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var appSettings: AppSettings
    private lateinit var database: PurePhoneDatabase
    private lateinit var notificationHelper: NotificationHelper

    override fun onCreate() {
        super.onCreate()
        appSettings = AppSettings(this)
        database = PurePhoneDatabase.getInstance(this)
        notificationHelper = NotificationHelper(this)
        serviceScope.launch(Dispatchers.IO) {
            appSettings.migrateToRoom(database)
        }
    }

    override fun onScreenCall(callDetails: Call.Details) {
        val incomingNumber = callDetails.handle?.schemeSpecificPart ?: return

        serviceScope.launch {
            val pausedUntil = appSettings.pausedUntilTimestamp.first()
            val now = System.currentTimeMillis()
            if (pausedUntil > 0L) {
                if (now < pausedUntil) {
                    respondToCall(callDetails, CallResponse.Builder().build())
                    return@launch
                } else {
                    appSettings.setPausedUntilTimestamp(0L)
                }
            }

            val isActive = appSettings.isActive.first()
            if (!isActive) {
                respondToCall(callDetails, CallResponse.Builder().build())
                return@launch
            }

            val allowRepeated = appSettings.allowRepeatedCalls.first()
            if (allowRepeated) {
                val fiveMinutesAgo = now - (5 * 60 * 1000L)
                val isRepeatedEmergencyCall = withContext(Dispatchers.IO) {
                    val recentBlocked = database.blockedCallDao().getRecentBlockedCalls(fiveMinutesAgo)
                    recentBlocked.any { blockedCall ->
                        PhoneNumberNormalizer.areEqual(this@PureCallScreeningService, incomingNumber, blockedCall.phoneNumber)
                    }
                }
                if (isRepeatedEmergencyCall) {
                    respondToCall(callDetails, CallResponse.Builder().build())
                    return@launch
                }
            }

            val isInContacts = withContext(Dispatchers.IO) {
                isNumberInContacts(incomingNumber)
            }

            val isWhitelisted = withContext(Dispatchers.IO) {
                val whitelistEntities = database.whitelistDao().getAllList()
                whitelistEntities.any { entity ->
                    PhoneNumberNormalizer.areEqual(this@PureCallScreeningService, incomingNumber, entity.phoneNumber) ||
                            (entity.normalizedNumber.isNotBlank() && PhoneNumberNormalizer.areEqual(this@PureCallScreeningService, incomingNumber, entity.normalizedNumber))
                }
            }

            val shouldAllow = isInContacts || isWhitelisted

            val response = CallResponse.Builder().apply {
                if (!shouldAllow) {
                    setDisallowCall(true)
                    setRejectCall(true)
                    setSkipNotification(true)
                    setSkipCallLog(true)
                }
            }.build()

            if (!shouldAllow) {
                withContext(Dispatchers.IO) {
                    database.blockedCallDao().insert(
                        BlockedCallEntity(
                            phoneNumber = incomingNumber,
                            timestamp = System.currentTimeMillis()
                        )
                    )
                }
                val showNotif = appSettings.showNotifications.first()
                if (showNotif) {
                    notificationHelper.showCallBlockedNotification(incomingNumber)
                }
            }

            respondToCall(callDetails, response)
        }
    }

    private fun isNumberInContacts(rawNumber: String): Boolean {
        if (rawNumber.isBlank()) return false
        val cleaned = PhoneNumberNormalizer.clean(rawNumber)
        val normalized = PhoneNumberNormalizer.normalizeToE164(rawNumber, this)

        val numbersToTry = listOf(rawNumber, cleaned, normalized).filter { it.isNotBlank() }.distinct()
        val projection = arrayOf(ContactsContract.PhoneLookup._ID)

        for (num in numbersToTry) {
            val uri = Uri.withAppendedPath(
                ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
                Uri.encode(num)
            )
            try {
                val found = contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
                    cursor.count > 0
                } ?: false
                if (found) return true
            } catch (_: Exception) {
            }
        }
        return false
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
    }
}
