package com.dkajan.blackhole

import android.annotation.SuppressLint
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import android.util.Patterns
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.animation.AnticipateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.viewModels
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.Observer
import androidx.lifecycle.lifecycleScope
import com.bumptech.glide.Glide
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private val viewModel: DownloadViewModel by viewModels()

    private lateinit var chipMp3: Chip
    private lateinit var qualityChipGroup: ChipGroup

    private data class SavedMediaItem(
        val title: String,
        val uri: Uri,
        val isAudio: Boolean
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        window.statusBarColor = Color.parseColor("#030804")
        window.navigationBarColor = Color.parseColor("#030804")

        val downloadButton: Button = findViewById(R.id.downloadButton)
        val backButton: Button = findViewById(R.id.backButton)
        val exitButton: Button = findViewById(R.id.exitButton)
        val videosButton: Button = findViewById(R.id.videosButton)
        val progressBar: ProgressBar = findViewById(R.id.progressBar)
        val percentText: TextView = findViewById(R.id.percentText)
        val statusText: TextView = findViewById(R.id.statusText)
        val downloadInfoText: TextView = findViewById(R.id.downloadInfoText)
        val loadingGif: ImageView = findViewById(R.id.loadingGif)
        val formatChipGroup: ChipGroup = findViewById(R.id.formatChipGroup)
        chipMp3 = findViewById(R.id.chipMp3)
        qualityChipGroup = findViewById(R.id.qualityChipGroup)

        backButton.setOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }

        exitButton.setOnClickListener {
            finishAffinity()
        }

        videosButton.setOnClickListener {
            showDownloadedMediaDialog()
        }

        formatChipGroup.setOnCheckedStateChangeListener { _, checkedIds ->
            val isMp3 = checkedIds.contains(R.id.chipMp3)
            qualityChipGroup.visibility = if (isMp3) View.GONE else View.VISIBLE
        }

        Glide.with(this)
            .asGif()
            .load(R.drawable.blackhole)
            .into(loadingGif)

        progressBar.visibility = View.GONE
        percentText.visibility = View.GONE
        downloadInfoText.visibility = View.GONE
        loadingGif.visibility = View.GONE

        viewModel.downloadStatus.observe(this, Observer { status ->
            statusText.text = status
        })

        viewModel.downloadProgress.observe(this, Observer { progress ->
            if (progress >= 0) {
                progressBar.isIndeterminate = false
                progressBar.progress = progress
                percentText.text = "%$progress"
            } else {
                progressBar.isIndeterminate = true
                percentText.text = ""
            }
        })

        viewModel.downloadInfo.observe(this, Observer { info ->
            downloadInfoText.text = info
        })

        viewModel.isDownloading.observe(this, Observer { isDownloading ->
            downloadButton.isEnabled = !isDownloading

            val viewsToAnimateIn = listOf(loadingGif, progressBar, percentText, downloadInfoText)
            if (isDownloading) {
                downloadButton.animate()
                    .scaleX(0f)
                    .scaleY(0f)
                    .alpha(0f)
                    .setDuration(300)
                    .withEndAction {
                        downloadButton.visibility = View.GONE
                    }
                    .start()

                viewsToAnimateIn.forEach { view ->
                    view.apply {
                        visibility = View.VISIBLE
                        scaleX = 0f
                        scaleY = 0f
                        alpha = 0f
                        animate()
                            .scaleX(1f)
                            .scaleY(1f)
                            .alpha(1f)
                            .setDuration(500)
                            .start()
                    }
                }
            } else {
                viewsToAnimateIn.forEach { view ->
                    view.animate()
                        .scaleX(0f)
                        .scaleY(0f)
                        .alpha(0f)
                        .setDuration(400)
                        .withEndAction {
                            view.visibility = View.GONE
                        }
                        .start()
                }

                downloadButton.apply {
                    visibility = View.VISIBLE
                    scaleX = 0f
                    scaleY = 0f
                    alpha = 0f
                    animate()
                        .scaleX(1f)
                        .scaleY(1f)
                        .alpha(1f)
                        .setDuration(400)
                        .start()
                }
            }
        })

        downloadButton.setOnClickListener {
            val clipboardManager = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            if (clipboardManager.hasPrimaryClip() &&
                clipboardManager.primaryClipDescription?.hasMimeType(ClipDescription.MIMETYPE_TEXT_PLAIN) == true
            ) {
                val clipText = clipboardManager.primaryClip?.getItemAt(0)?.text.toString()

                if (clipText.isNotEmpty()) {
                    val matcher = Patterns.WEB_URL.matcher(clipText)

                    if (matcher.find()) {
                        val foundUrl = matcher.group()

                        lifecycleScope.launch {
                            try {
                                val finalUrl = if (foundUrl.contains("pinterest.com/i/")) {
                                    viewModel.resolveRedirect(foundUrl)
                                } else {
                                    foundUrl
                                }
                                viewModel.downloadVideo(
                                    videoUrl = finalUrl,
                                    videoQuality = getSelectedQuality(),
                                    isAudioOnly = chipMp3.isChecked
                                )
                            } catch (e: Exception) {
                                Log.e("MainActivity", "Error resolving redirect: ${e.message}")
                                Toast.makeText(this@MainActivity, "Bağlantı çözümlenemedi.", Toast.LENGTH_SHORT).show()
                            }
                        }
                    } else {
                        Toast.makeText(this, "Panoda geçerli bir bağlantı bulunamadı.", Toast.LENGTH_SHORT).show()
                    }
                } else {
                    Toast.makeText(this, "Pano boş.", Toast.LENGTH_SHORT).show()
                }
            } else {
                Toast.makeText(this, "Panoda metin bulunmuyor.", Toast.LENGTH_SHORT).show()
            }
        }

        viewModel.isButtonEnabled.observe(this) { enabled ->
            downloadButton.isEnabled = enabled
            for (i in 0 until formatChipGroup.childCount) {
                formatChipGroup.getChildAt(i).isEnabled = enabled
            }
            for (i in 0 until qualityChipGroup.childCount) {
                qualityChipGroup.getChildAt(i).isEnabled = enabled
            }
        }

        handleIncomingShare(intent)

        viewModel.downloadedMedia.observe(this) { media ->
            media?.let { (mediaUri, isAudio) ->
                showMediaSnackbar(mediaUri, isAudio)
            }
        }
    }

    private fun queryDownloadedMedia(): List<SavedMediaItem> {
        val items = mutableListOf<SavedMediaItem>()
        val resolver = contentResolver

        val videoUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        } else {
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        }

        val audioUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        } else {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }

        val projection = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME
        )

        val selection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?"
        } else {
            "${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ?"
        }
        val selectionArgs = arrayOf("%Video İndirici%")

        try {
            resolver.query(
                videoUri,
                projection,
                selection,
                selectionArgs,
                "${MediaStore.MediaColumns.DATE_ADDED} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val name = cursor.getString(nameCol) ?: "Video"
                    items.add(SavedMediaItem("🎬 $name", ContentUris.withAppendedId(videoUri, id), false))
                }
            }
        } catch (e: Exception) {
            Log.e("MainActivity", "Video query error: ${e.message}")
        }

        try {
            resolver.query(
                audioUri,
                projection,
                selection,
                selectionArgs,
                "${MediaStore.MediaColumns.DATE_ADDED} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val name = cursor.getString(nameCol) ?: "Ses (MP3)"
                    items.add(SavedMediaItem("🎵 $name", ContentUris.withAppendedId(audioUri, id), true))
                }
            }
        } catch (e: Exception) {
            Log.e("MainActivity", "Audio query error: ${e.message}")
        }

        return items
    }

    private fun showDownloadedMediaDialog() {
        val items = queryDownloadedMedia()
        val builder = AlertDialog.Builder(this)
            .setTitle("Videolar & İndirilenler")

        if (items.isEmpty()) {
            builder.setMessage("Henüz indirilen video veya MP3 bulunamadı.\n\nKayıt klasörleri:\n• Movies/Video İndirici\n• Music/Video İndirici")
        } else {
            val labels = items.map { it.title }.toTypedArray()
            builder.setItems(labels) { _, which ->
                val selected = items[which]
                val openIntent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(selected.uri, if (selected.isAudio) "audio/*" else "video/*")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                try {
                    startActivity(openIntent)
                } catch (e: Exception) {
                    Toast.makeText(this, "Dosya açılamadı.", Toast.LENGTH_SHORT).show()
                }
            }
        }

        builder.setNeutralButton("Klasörü Aç") { _, _ ->
            openDownloadFolder()
        }
        builder.setPositiveButton("Kapat", null)
        builder.show()
    }

    private fun openDownloadFolder() {
        try {
            val moviesUri = Uri.parse(
                "content://com.android.externalstorage.documents/document/primary:" +
                    Uri.encode("${Environment.DIRECTORY_MOVIES}/Video İndirici")
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(moviesUri, "vnd.android.document/directory")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(intent)
        } catch (e: Exception) {
            try {
                val galleryIntent = Intent(Intent.ACTION_VIEW).apply {
                    type = "video/*"
                }
                startActivity(galleryIntent)
            } catch (ex: Exception) {
                Toast.makeText(
                    this,
                    "Kayıt yeri: Movies/Video İndirici",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun getSelectedQuality(): String {
        return when (qualityChipGroup.checkedChipId) {
            R.id.chip1080 -> "1080"
            R.id.chip720 -> "720"
            R.id.chip480 -> "480"
            else -> "max"
        }
    }

    @SuppressLint("ResourceType")
    private fun showMediaSnackbar(mediaUri: Uri, isAudio: Boolean) {
        val rootView = findViewById<View>(android.R.id.content)
        val message = if (isAudio) {
            "İndirilen MP3 dosyasını açmak için dokunun."
        } else {
            "İndirilen videoyu görüntülemek için dokunun."
        }

        val snackbar = Snackbar.make(rootView, message, Snackbar.LENGTH_INDEFINITE)

        val backgroundColor = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.getColor(this, android.R.color.system_accent1_500)
        } else {
            Color.parseColor("#0D2614")
        }

        val actionTextColor = Color.parseColor("#00FF66")

        val snackbarView = snackbar.view

        val params = snackbarView.layoutParams as FrameLayout.LayoutParams
        params.gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
        params.bottomMargin = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            76f,
            resources.displayMetrics
        ).toInt()
        snackbarView.layoutParams = params

        val backgroundDrawable = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 40f
        }

        snackbarView.background = backgroundDrawable
        snackbar.setBackgroundTint(backgroundColor)
        snackbar.setActionTextColor(actionTextColor)

        val closeAnimation = {
            snackbarView.animate()
                .alpha(0f)
                .translationY(100f)
                .scaleX(0.8f)
                .scaleY(0.8f)
                .setDuration(300)
                .setInterpolator(AnticipateInterpolator())
                .withEndAction { (snackbarView.parent as? ViewGroup)?.removeView(snackbarView) }
                .start()
        }

        snackbar.setAction("Aç") {
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(mediaUri, if (isAudio) "audio/*" else "video/*")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(intent)
            closeAnimation()
        }

        snackbarView.alpha = 0f
        snackbarView.translationY = 100f
        snackbarView.scaleX = 0.8f
        snackbarView.scaleY = 0.8f
        snackbar.show()
        snackbarView.animate()
            .alpha(1f)
            .translationY(0f)
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(300)
            .setInterpolator(OvershootInterpolator())
            .start()

        snackbarView.postDelayed({
            closeAnimation()
        }, 5000)
    }

    private fun handleIncomingShare(intent: Intent?) {
        if (intent?.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)
            if (!sharedText.isNullOrEmpty()) {
                val matcher = Patterns.WEB_URL.matcher(sharedText)
                if (matcher.find()) {
                    val foundUrl = matcher.group()
                    lifecycleScope.launch {
                        try {
                            val finalUrl = if (foundUrl.contains("pinterest.com/i/")) {
                                viewModel.resolveRedirect(foundUrl)
                            } else foundUrl

                            viewModel.downloadVideo(
                                videoUrl = finalUrl,
                                videoQuality = getSelectedQuality(),
                                isAudioOnly = chipMp3.isChecked
                            )
                        } catch (e: Exception) {
                            Log.e("MainActivity", "Error resolving redirect: ${e.message}")
                            Toast.makeText(this@MainActivity, "Bağlantı çözümlenemedi.", Toast.LENGTH_SHORT).show()
                        }
                    }
                } else {
                    Toast.makeText(this, "Paylaşılan metin geçerli bir bağlantı içermiyor.", Toast.LENGTH_SHORT).show()
                }
            } else {
                Toast.makeText(this, "Paylaşılan metin boş.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        handleIncomingShare(intent)
    }
}