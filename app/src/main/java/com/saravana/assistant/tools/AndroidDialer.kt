package com.saravana.assistant.tools

import android.content.Context
import android.content.Intent
import android.net.Uri

class AndroidDialer(context: Context) : Dialer {
    private val appContext = context.applicationContext

    override fun dial(phoneNumber: String) {
        val intent = Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", phoneNumber, null)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        appContext.startActivity(intent)
    }
}
