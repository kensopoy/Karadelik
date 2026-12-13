package com.dkajan.blackhole

import android.annotation.SuppressLint
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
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
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.Observer
import androidx.lifecycle.lifecycleScope
import com.bumptech.glide.Glide
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.snackbar.Snackbar
import com.jetradarmobile.snowfall.SnowfallView
import kotlinx.coroutines.launch
import java.util.Calendar

class MainActivity : AppCompatActivity() {

    private val viewModel: DownloadViewModel by viewModels()

    private lateinit var chipMp3: Chip
    private lateinit var qualityChipGroup: ChipGroup

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        val snowView = findViewById<SnowfallView>(R.id.snowfallView)

        val today = Calendar.getInstance()
        val month = today.get(Calendar.MONTH)
        val day = today.get(Calendar.DAY_OF_MONTH)

        val showSnow = (month == Calendar.NOVEMBER && day >= 15) ||
                month == Calendar.DECEMBER ||
                (month == Calendar.JANUARY && day <= 6)

        snowView.visibility = if (showSnow) View.VISIBLE else View.GONE

        val isDarkTheme = (resources.configuration.uiMode and
                android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
                android.content.res.Configuration.UI_MODE_NIGHT_YES

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            if (!isDarkTheme) {
                window.decorView.systemUiVisibility = 0
            } else {
                window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            if (!isDarkTheme) {
                window.decorView.systemUiVisibility =
                    window.decorView.systemUiVisibility and View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR.inv()
            } else {
                window.decorView.systemUiVisibility =
                    window.decorView.systemUiVisibility or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
            }
        }

        val downloadButton: Button = findViewById(R.id.downloadButton)
        val progressBar: ProgressBar = findViewById(R.id.progressBar)
        val percentText: TextView = findViewById(R.id.percentText)
        val statusText: TextView = findViewById(R.id.statusText)
        val downloadInfoText: TextView = findViewById(R.id.downloadInfoText)
        val loadingGif: ImageView = findViewById(R.id.loadingGif)
        val formatChipGroup: ChipGroup = findViewById(R.id.formatChipGroup)
        chipMp3 = findViewById(R.id.chipMp3)
        qualityChipGroup = findViewById(R.id.qualityChipGroup)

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

        val isDarkTheme = (resources.configuration.uiMode and
                android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
                android.content.res.Configuration.UI_MODE_NIGHT_YES

        val backgroundColor = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (!isDarkTheme) {
                ContextCompat.getColor(this, android.R.color.system_accent1_500)
            } else {
                ContextCompat.getColor(this, android.R.color.system_accent1_200)
            }
        } else {
            if (!isDarkTheme) android.graphics.Color.parseColor("#6750A4")
            else android.graphics.Color.parseColor("#D0BCFF")
        }

        val actionTextColor = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (!isDarkTheme) {
                ContextCompat.getColor(this, android.R.color.system_accent1_200)
            } else {
                ContextCompat.getColor(this, android.R.color.system_accent1_500)
            }
        } else {
            if (!isDarkTheme) android.graphics.Color.WHITE
            else android.graphics.Color.parseColor("#381E72")
        }

        val snackbarView = snackbar.view

        val params = snackbarView.layoutParams as FrameLayout.LayoutParams
        params.gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
        params.bottomMargin = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            10f,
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