package com.lexnicholls.purephone

import android.app.Application
import android.content.ComponentName
import android.provider.ContactsContract
import android.service.quicksettings.TileService
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.firestore.FirebaseFirestore
import com.google.gson.Gson
import com.lexnicholls.purephone.data.AppSettings
import com.lexnicholls.purephone.data.BlockedCallEntity
import com.lexnicholls.purephone.data.Contact
import com.lexnicholls.purephone.data.PurePhoneDatabase
import com.lexnicholls.purephone.data.WhitelistEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val appSettings = AppSettings(application)
    private val database = PurePhoneDatabase.getInstance(application)
    private val firestore = FirebaseFirestore.getInstance()
    private val gson = Gson()

    init {
        viewModelScope.launch(Dispatchers.IO) {
            appSettings.migrateToRoom(database)
        }
    }

    val isActive: StateFlow<Boolean> = appSettings.isActive.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), true
    )
    val showNotifications: StateFlow<Boolean> = appSettings.showNotifications.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), true
    )
    val pausedUntilTimestamp: StateFlow<Long> = appSettings.pausedUntilTimestamp.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), 0L
    )
    val allowRepeatedCalls: StateFlow<Boolean> = appSettings.allowRepeatedCalls.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), false
    )
    val blockedCallsCount: StateFlow<Int> = database.blockedCallDao().getCount().stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), 0
    )
    val whitelistCount: StateFlow<Int> = database.whitelistDao().getCount().stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), 0
    )

    val blockedCallsLog: StateFlow<List<BlockedCallEntity>> = database.blockedCallDao().getAll().stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )

    val whitelist: StateFlow<List<WhitelistEntity>> = database.whitelistDao().getAll().stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )

    private val _syncStatus = MutableStateFlow<String?>(null)
    val syncStatus = _syncStatus.asStateFlow()

    private var hasSyncedThisSession = false

    fun resetSyncStatus() {
        _syncStatus.value = null
    }

    fun setIsActive(active: Boolean) {
        viewModelScope.launch {
            appSettings.setIsActive(active)
            if (!active) {
                appSettings.setPausedUntilTimestamp(0L)
                appSettings.setPauseDurationMinutes(0)
            }
            requestTileUpdate()
        }
    }

    fun setShowNotifications(show: Boolean) {
        viewModelScope.launch { appSettings.setShowNotifications(show) }
    }

    fun setPauseDuration(minutes: Long) {
        viewModelScope.launch {
            val futureTime = System.currentTimeMillis() + (minutes * 60 * 1000L)
            appSettings.setIsActive(true)
            appSettings.setPausedUntilTimestamp(futureTime)
            appSettings.setPauseDurationMinutes(minutes.toInt())
            requestTileUpdate()
        }
    }

    fun resumeProtectionNow() {
        viewModelScope.launch {
            appSettings.setPausedUntilTimestamp(0L)
            appSettings.setPauseDurationMinutes(0)
            requestTileUpdate()
        }
    }

    fun setAllowRepeatedCalls(allow: Boolean) {
        viewModelScope.launch {
            appSettings.setAllowRepeatedCalls(allow)
        }
    }

    private fun requestTileUpdate() {
        try {
            val context = getApplication<Application>()
            TileService.requestListeningState(
                context,
                ComponentName(context, PurePhoneTileService::class.java)
            )
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun addToWhitelist(number: String, name: String = "") {
        if (number.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            val normalized = PhoneNumberNormalizer.normalizeToE164(number, getApplication())
            val entity = WhitelistEntity(
                phoneNumber = number,
                normalizedNumber = normalized,
                name = name.ifBlank { null },
                createdAt = System.currentTimeMillis()
            )
            database.whitelistDao().insert(entity)
        }
    }

    fun removeFromWhitelist(entity: WhitelistEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            database.whitelistDao().delete(entity)
        }
    }

    fun removeFromWhitelist(number: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val normalized = PhoneNumberNormalizer.normalizeToE164(number, getApplication())
            database.whitelistDao().deleteByNumber(number, normalized)
        }
    }

    fun deleteBlockedCall(log: BlockedCallEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            database.blockedCallDao().delete(log)
        }
    }

    fun moveToWhitelist(log: BlockedCallEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            val normalized = PhoneNumberNormalizer.normalizeToE164(log.phoneNumber, getApplication())
            val entity = WhitelistEntity(
                phoneNumber = log.phoneNumber,
                normalizedNumber = normalized,
                name = null,
                createdAt = System.currentTimeMillis()
            )
            database.whitelistDao().insert(entity)
            database.blockedCallDao().delete(log)
        }
    }

    fun syncContacts(email: String, userName: String?) {
        if (hasSyncedThisSession) return

        viewModelScope.launch {
            try {
                val contacts = fetchContacts()
                val jsonContacts = gson.toJson(contacts)
                val encryptedData = EncryptionHelper.encrypt(jsonContacts, email)

                val encryptedName = userName?.let { EncryptionHelper.encrypt(it, email) }

                val data = hashMapOf(
                    "contacts" to encryptedData,
                    "userName" to encryptedName,
                    "updatedAt" to System.currentTimeMillis()
                )

                firestore.collection("users").document(email)
                    .set(data)
                    .await()

                Log.d("Sync", "Contacts synced successfully for $email")
                _syncStatus.value = "Sincronización completada"
                hasSyncedThisSession = true
            } catch (e: Exception) {
                Log.e("Sync", "Error syncing contacts", e)
                _syncStatus.value = "Error en la sincronización"
            }
        }
    }

    private suspend fun fetchContacts(): List<Contact> = withContext(Dispatchers.IO) {
        val contactList = mutableListOf<Contact>()
        val contentResolver = getApplication<Application>().contentResolver
        val cursor = contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            null, null, null, null
        )

        cursor?.use {
            val nameIndex = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
            val numberIndex = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)

            while (it.moveToNext()) {
                val name = it.getString(nameIndex) ?: ""
                val number = it.getString(numberIndex) ?: ""
                val normalizedNumber = PhoneNumberNormalizer.normalizeToE164(number, getApplication())
                contactList.add(Contact(name, if (normalizedNumber.isNotBlank()) normalizedNumber else number))
            }
        }
        contactList
    }
}
