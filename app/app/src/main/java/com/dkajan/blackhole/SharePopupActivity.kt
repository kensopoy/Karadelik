package com.dkajan.blackhole

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.Patterns
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity

class SharePopupActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (intent?.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)
            if (!sharedText.isNullOrEmpty()) {
                val matcher = Patterns.WEB_URL.matcher(sharedText)
                if (matcher.find()) {
                    val foundUrl = matcher.group()
                    showShareDownloadPopup(foundUrl)
                    return
                }
            }
            Toast.makeText(this, "Paylaşılan metin geçerli bir bağlantı içermiyor.", Toast.LENGTH_SHORT).show()
        }
        finish()
    }

    private fun showShareDownloadPopup(url: String) {
        val options = arrayOf("Video (Maksimum Kalite)", "MP3 (Sadece Ses)")
        var selectedIndex = 0

        AlertDialog.Builder(this)
            .setTitle("Video İndirici")
            .setSingleChoiceItems(options, 0) { _, which ->
                selectedIndex = which
            }
            .setPositiveButton("İNDİR") { _, _ ->
                val isAudioOnly = (selectedIndex == 1)
                val serviceIntent = Intent(this, ShareDownloadService::class.java).apply {
                    putExtra(ShareDownloadService.EXTRA_URL, url)
                    putExtra(ShareDownloadService.EXTRA_IS_AUDIO, isAudioOnly)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    startForegroundService(serviceIntent)
                } else {
                    startService(serviceIntent)
                }
                Toast.makeText(this, "Arka planda indirme başlatıldı.", Toast.LENGTH_SHORT).show()
                finish()
            }
            .setNegativeButton("İPTAL") { _, _ ->
                finish()
            }
            .setOnCancelListener {
                finish()
            }
            .show()
    }
}
