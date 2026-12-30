package com.example.minishizuku

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import android.os.IBinder

class ServerBridgeProvider : ContentProvider() {

    companion object {
        @Volatile
        var shellService: IShellService? = null
        var onConnectedListener: (() -> Unit)? = null
        var onDisconnectedListener: (() -> Unit)? = null
    }

    override fun onCreate(): Boolean = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        if (method == "send_binder" && extras != null) {
            val binder: IBinder? = extras.getBinder("binder")
            if (binder != null) {
                // Link death recipient so app knows if server crashes/stops
                binder.linkToDeath({
                    shellService = null
                    onDisconnectedListener?.invoke()
                }, 0)

                shellService = IShellService.Stub.asInterface(binder)
                onConnectedListener?.invoke()
            }
        }
        return Bundle()
    }

    override fun query(u: Uri, p: Array<String>?, s: String?, a: Array<String>?, o: String?): Cursor? = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, s: String?, a: Array<String>?): Int = 0
    override fun update(uri: Uri, v: ContentValues?, s: String?, a: Array<String>?): Int = 0
}
