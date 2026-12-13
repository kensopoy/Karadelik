package com.dkajan.blackhole

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.MediaStore
import android.util.Log
import android.widget.Toast
import androidx.core.app.NotificationCompat
import com.google.gson.Gson
import com.google.gson.JsonObject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

class ShareDownloadService : Service() {

    companion object {
        const val EXTRA_URL = "extra_url"
        const val EXTRA_IS_AUDIO = "extra_is_audio"
        private const val CHANNEL_ID = "video_indirici_channel"
        private const val NOTIF_ID = 1001
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val gson = Gson()
    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        createNotificationChannel()
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Video İndirici")
            .setContentText("Bağlantı hazırlanıyor...")
            .setSmallIcon(R.drawable.download)
            .setOngoing(true)
            .build()
        startForeground(NOTIF_ID, notification)

        val url = intent?.getStringExtra(EXTRA_URL)
        val isAudioOnly = intent?.getBooleanExtra(EXTRA_IS_AUDIO, false) ?: false

        if (url.isNullOrBlank()) {
            stopSelf()
            return START_NOT_STICKY
        }

        serviceScope.launch {
            try {
                val resolvedUrl = if (url.contains("pinterest.com/i/")) resolveRedirect(url) else url
                val prefs = getSharedPreferences("blackhole_prefs", Context.MODE_PRIVATE)
                val apiUrl = prefs.getString("api_url", "https://api.cobalt.liubquanti.click/")
                    ?: "https://api.cobalt.liubquanti.click/"

                val jsonBody = JsonObject().apply {
                    addProperty("url", resolvedUrl)
                    if (isAudioOnly) {
                        addProperty("downloadMode", "audio")
                        addProperty("audioFormat", "mp3")
                    } else {
                        addProperty("videoQuality", "max")
                    }
                }.toString().toRequestBody("application/json".toMediaType())

                val apiReq = Request.Builder()
                    .url(apiUrl)
                    .addHeader("Accept", "application/json")
                    .post(jsonBody)
                    .build()

                val apiResp = client.newCall(apiReq).execute()
                if (!apiResp.isSuccessful) {
                    showToast("Bağlantı alınamadı (${apiResp.code}).")
                    stopSelf()
                    return@launch
                }

                val cobaltResp = gson.fromJson(apiResp.body?.string(), JsonObject::class.java)
                val downloadUrl = cobaltResp?.get("url")?.asString
                val rawFilename = cobaltResp?.get("filename")?.asString
                if (downloadUrl.isNullOrBlank()) {
                    showToast("İndirme bağlantısı alınamadı.")
                    stopSelf()
                    return@launch
                }

                val filename = if (rawFilename.isNullOrBlank()) {
                    if (isAudioOnly) "Video İndirici_${System.currentTimeMillis()}.mp3"
                    else "Video İndirici_${System.currentTimeMillis()}.mp4"
                } else {
                    val base = "Video İndirici - $rawFilename"
                    if (isAudioOnly && !base.endsWith(".mp3", ignoreCase = true)) {
                        base.substringBeforeLast(".") + ".mp3"
                    } else base
                }

                updateNotification("İndiriliyor...")
                val dlReq = Request.Builder().url(downloadUrl).build()
                val dlResp = client.newCall(dlReq).execute()
                if (!dlResp.isSuccessful) throw IOException("Code ${dlResp.code}")
                val body = dlResp.body ?: throw IOException("Empty body")

                val mediaCollection = if (isAudioOnly) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                    } else MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
                } else {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                    } else MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                }

                val values = if (isAudioOnly) {
                    ContentValues().apply {
                        put(MediaStore.Audio.Media.DISPLAY_NAME, filename)
                        put(MediaStore.Audio.Media.MIME_TYPE, "audio/mpeg")
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            put(MediaStore.Audio.Media.RELATIVE_PATH, Environment.DIRECTORY_MUSIC + File.separator + "Video İndirici")
                        }
                    }
                } else {
                    ContentValues().apply {
                        put(MediaStore.Video.Media.DISPLAY_NAME, filename)
                        put(MediaStore.Video.Media.MIME_TYPE, body.contentType()?.toString() ?: "video/mp4")
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + File.separator + "Video İndirici")
                        }
                    }
                }

                val uri = contentResolver.insert(mediaCollection, values)
                    ?: throw IOException("MediaStore insert failed")

                contentResolver.openOutputStream(uri)?.use { out ->
                    body.byteStream().use { inp ->
                        inp.copyTo(out)
                    }
                }

                showToast("İndirme tamamlandı!")
                showCompletionNotification(filename)
            } catch (e: Exception) {
                Log.e("ShareDownloadService", "Error: ${e.message}")
                showToast("İndirme başarısız oldu.")
            } finally {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }

        return START_NOT_STICKY
    }

    private fun resolveRedirect(url: String): String {
        return try {
            val req = Request.Builder().url(url).head().build()
            client.newCall(req).execute().use { resp ->
                if (resp.isRedirect) {
                    val loc = resp.header("Location")
                    if (loc != null) return resolveRedirect(loc)
                }
                resp.request.url.toString()
            }
        } catch (e: Exception) {
            url
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Video İndirici",
                NotificationManager.IMPORTANCE_LOW
            )
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }

    private fun updateNotification(text: String) {
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Video İndirici")
            .setContentText(text)
            .setSmallIcon(R.drawable.download)
            .setOngoing(true)
            .build()
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(NOTIF_ID, notification)
    }

    private fun showCompletionNotification(filename: String) {
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("İndirme tamamlandı!")
            .setContentText(filename)
            .setSmallIcon(R.drawable.ic_check_circle)
            .setAutoCancel(true)
            .build()
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(NOTIF_ID + 1, notification)
    }

    private fun showToast(msg: String) {
        mainHandler.post {
            Toast.makeText(applicationContext, msg, Toast.LENGTH_SHORT).show()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
    }
}
