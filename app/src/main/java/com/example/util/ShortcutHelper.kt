package com.example.util

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.example.MainActivity
import com.example.R

object ShortcutHelper {

    /**
     * Creates a pinned launcher shortcut on the Android home screen for waking the specified PC,
     * and copies the deep-link URL (wol://wake?pcName=...) to the clipboard for external automation
     * apps (Tasker, MacroDroid, Automate, Nova Launcher, etc.).
     */
    fun createPcWakeShortcut(context: Context, pcName: String, pcId: String? = null) {
        val cleanName = pcName.trim()
        if (cleanName.isBlank()) {
            Toast.makeText(context, "Nome de computador inválido", Toast.LENGTH_SHORT).show()
            return
        }

        val deepLinkUri = Uri.parse("wol://wake?pcName=${Uri.encode(cleanName)}")

        // Shortcut Intent that works for both Launcher Shortcuts and external apps
        val shortcutIntent = Intent(context, MainActivity::class.java).apply {
            action = "com.example.ACTION_WAKE_PC"
            data = deepLinkUri
            putExtra("pcName", cleanName)
            if (pcId != null) {
                putExtra("pcId", pcId)
            }
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }

        val pinSupported = ShortcutManagerCompat.isRequestPinShortcutSupported(context)
        if (pinSupported) {
            val shortcutInfo = ShortcutInfoCompat.Builder(context, "wol_pc_${cleanName.lowercase().replace("[^a-z0-9]".toRegex(), "_")}")
                .setShortLabel(cleanName)
                .setLongLabel("Acordar $cleanName")
                .setIcon(IconCompat.createWithResource(context, R.mipmap.ic_launcher))
                .setIntent(shortcutIntent)
                .build()

            ShortcutManagerCompat.requestPinShortcut(context, shortcutInfo, null)
        }

        // Copy the deep-link URL so the user can easily paste it into external automation apps
        try {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            val clip = ClipData.newPlainText("WoL Shortcut Link", deepLinkUri.toString())
            clipboard?.setPrimaryClip(clip)
        } catch (_: Exception) {}

        val toastText = if (pinSupported) {
            "Atalho criado para '$cleanName'! Link copiado: $deepLinkUri"
        } else {
            "Launcher não suporta atalho fixado. Link copiado: $deepLinkUri"
        }
        Toast.makeText(context, toastText, Toast.LENGTH_LONG).show()
    }
}
