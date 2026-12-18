package com.skytouch.ui

import android.app.AlertDialog
import android.content.Context
import android.view.WindowManager

class ConfirmDialogOverlay(private val context: Context) {
    fun show(
        proposedAction: String,
        target: String,
        reason: String,
        onAllow: () -> Unit,
        onCancel: () -> Unit
    ) {
        AlertDialog.Builder(context)
            .setTitle("Confirm action")
            .setMessage("$proposedAction\nTarget: $target\nReason: $reason")
            .setPositiveButton("Allow") { _, _ -> onAllow() }
            .setNegativeButton("Cancel") { _, _ -> onCancel() }
            .create()
            .also { dialog ->
                dialog.window?.setType(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY)
                dialog.show()
            }
    }
}
