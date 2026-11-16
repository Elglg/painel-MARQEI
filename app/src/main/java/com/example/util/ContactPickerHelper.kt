package com.example.util

import android.content.Context
import android.net.Uri
import android.provider.ContactsContract

object ContactPickerHelper {
    /**
     * Extracts name and phone number from a Contact or Phone URI returned by the Android system picker.
     * Supports both ContactsContract.CommonDataKinds.Phone.CONTENT_URI and ContactsContract.Contacts.CONTENT_URI.
     */
    fun extractContactInfo(context: Context, contactUri: Uri): Pair<String, String>? {
        var name = ""
        var phone = ""
        val contentResolver = context.contentResolver

        try {
            // First attempt: Check if the URI directly points to CommonDataKinds.Phone (from ACTION_PICK with Phone.CONTENT_URI)
            contentResolver.query(
                contactUri,
                null,
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val phoneIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                    val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                    
                    if (nameIdx != -1) {
                        name = cursor.getString(nameIdx) ?: ""
                    }
                    if (phoneIdx != -1) {
                        phone = cursor.getString(phoneIdx) ?: ""
                    }

                    // Fallback to Contacts column names if Phone columns weren't found
                    if (name.isEmpty()) {
                        val cNameIdx = cursor.getColumnIndex(ContactsContract.Contacts.DISPLAY_NAME)
                        if (cNameIdx != -1) {
                            name = cursor.getString(cNameIdx) ?: ""
                        }
                    }

                    // If phone is still empty, look up the contact's phone numbers using contact ID
                    if (phone.isEmpty()) {
                        val idIdx = cursor.getColumnIndex(ContactsContract.Contacts._ID)
                        val contactId = if (idIdx != -1) cursor.getString(idIdx) else null

                        if (contactId != null) {
                            contentResolver.query(
                                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                                arrayOf(
                                    ContactsContract.CommonDataKinds.Phone.NUMBER,
                                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME
                                ),
                                "${ContactsContract.CommonDataKinds.Phone.CONTACT_ID} = ?",
                                arrayOf(contactId),
                                null
                            )?.use { phoneCursor ->
                                if (phoneCursor.moveToFirst()) {
                                    val pIdx = phoneCursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                                    val nIdx = phoneCursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                                    if (pIdx != -1) phone = phoneCursor.getString(pIdx) ?: ""
                                    if (name.isEmpty() && nIdx != -1) name = phoneCursor.getString(nIdx) ?: ""
                                }
                            }
                        }
                    }
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }

        // Clean up extracted contact values
        val cleanedName = name.trim()
        val cleanedPhone = phone.trim()

        return if (cleanedName.isNotEmpty() || cleanedPhone.isNotEmpty()) {
            Pair(cleanedName, cleanedPhone)
        } else {
            null
        }
    }
}
