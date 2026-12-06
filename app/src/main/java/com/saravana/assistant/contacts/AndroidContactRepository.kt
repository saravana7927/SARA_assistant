package com.saravana.assistant.contacts

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract
import androidx.core.content.ContextCompat

class AndroidContactRepository(
    context: Context,
    private val aliasStore: AliasStore
) : ContactRepository {

    private val appContext = context.applicationContext

    @Volatile
    private var cachedDisplayNames: List<String>? = null

    @Volatile
    private var contactsDirty: Boolean = true

    private val contactsObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            contactsDirty = true
        }
    }

    init {
        try {
            appContext.contentResolver.registerContentObserver(
                ContactsContract.Contacts.CONTENT_URI,
                true,
                contactsObserver
            )
        } catch (_: Throwable) {
            // Ignore observer registration failures in restricted environments.
        }
    }

    override fun search(query: String): List<ContactMatch> {
        val trimmed = query.trim()
        if (trimmed.isEmpty() || !hasReadContactsPermission()) return emptyList()

        val aliasIds = aliasStore.getContactIds(trimmed).toSet()
        val bestByContactId = LinkedHashMap<Long, ContactMatch>()

        val projection = arrayOf(
            ContactsContract.Contacts._ID,
            ContactsContract.Contacts.DISPLAY_NAME_PRIMARY
        )
        val selection = "${ContactsContract.Contacts.DISPLAY_NAME_PRIMARY} IS NOT NULL"

        appContext.contentResolver.query(
            ContactsContract.Contacts.CONTENT_URI,
            projection,
            selection,
            null,
            null
        )?.use { cursor ->
            val idIndex = cursor.getColumnIndex(ContactsContract.Contacts._ID)
            val nameIndex = cursor.getColumnIndex(ContactsContract.Contacts.DISPLAY_NAME_PRIMARY)
            if (idIndex < 0 || nameIndex < 0) return emptyList()

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idIndex)
                val name = cursor.getString(nameIndex)?.trim().orEmpty()
                if (name.isEmpty()) continue

                val aliasScore = if (id in aliasIds) 1.0 else 0.0
                val nameScore = scoreDisplayName(name, trimmed)
                val score = maxOf(aliasScore, nameScore)
                if (score <= 0.0) continue

                val existing = bestByContactId[id]
                if (existing == null || score > existing.score) {
                    bestByContactId[id] = ContactMatch(id = id, name = name, score = score)
                }
            }
        }

        return bestByContactId.values.sortedWith(
            compareByDescending<ContactMatch> { it.score }.thenBy { it.name.lowercase() }
        )
    }

    override fun getPhoneNumbers(contactId: Long): List<PhoneNumber> {
        if (!hasReadContactsPermission()) return emptyList()

        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone._ID,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
            ContactsContract.CommonDataKinds.Phone.TYPE,
            ContactsContract.CommonDataKinds.Phone.LABEL
        )
        val selection = "${ContactsContract.CommonDataKinds.Phone.CONTACT_ID} = ?"
        val selectionArgs = arrayOf(contactId.toString())

        val seenNormalized = HashSet<String>()
        val numbers = mutableListOf<PhoneNumber>()

        appContext.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            projection,
            selection,
            selectionArgs,
            null
        )?.use { cursor ->
            val idIndex = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone._ID)
            val numberIndex = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
            val typeIndex = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.TYPE)
            val labelIndex = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.LABEL)
            if (idIndex < 0 || numberIndex < 0) return emptyList()

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idIndex)
                val rawNumber = cursor.getString(numberIndex)?.trim().orEmpty()
                if (rawNumber.isEmpty()) continue

                val normalized = rawNumber.replace(Regex("[\\s()-]"), "")
                if (!seenNormalized.add(normalized)) continue

                val typeLabel = if (typeIndex >= 0) {
                    val type = cursor.getInt(typeIndex)
                    val customLabel = if (labelIndex >= 0) cursor.getString(labelIndex) else null
                    ContactsContract.CommonDataKinds.Phone
                        .getTypeLabel(appContext.resources, type, customLabel)
                        ?.toString()
                } else {
                    null
                }

                numbers.add(PhoneNumber(id = id, number = rawNumber, label = typeLabel))
            }
        }

        return numbers
    }

    override fun getBiasingStrings(maxStrings: Int): List<String> {
        val displayNames = if (!hasReadContactsPermission()) {
            emptyList()
        } else if (!contactsDirty && cachedDisplayNames != null) {
            cachedDisplayNames.orEmpty()
        } else {
            queryAllDisplayNames().also {
                cachedDisplayNames = it
                contactsDirty = false
            }
        }
        return buildBiasingStrings(
            displayNames = displayNames,
            aliases = aliasStore.getAll().keys,
            maxCount = maxStrings
        )
    }

    private fun queryAllDisplayNames(): List<String> {
        val names = mutableListOf<String>()
        val projection = arrayOf(ContactsContract.Contacts.DISPLAY_NAME_PRIMARY)
        val selection = "${ContactsContract.Contacts.DISPLAY_NAME_PRIMARY} IS NOT NULL"

        appContext.contentResolver.query(
            ContactsContract.Contacts.CONTENT_URI,
            projection,
            selection,
            null,
            null
        )?.use { cursor ->
            val nameIndex = cursor.getColumnIndex(ContactsContract.Contacts.DISPLAY_NAME_PRIMARY)
            if (nameIndex < 0) return emptyList()
            while (cursor.moveToNext()) {
                val name = cursor.getString(nameIndex)?.trim().orEmpty()
                if (name.isNotEmpty()) {
                    names.add(name)
                }
            }
        }
        return names
    }

    private fun hasReadContactsPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
    }
}
