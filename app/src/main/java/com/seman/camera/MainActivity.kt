package com.seman.camera

import android.Manifest
import android.content.ContentValues
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.Space
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.MediaStoreOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executor
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {
    private lateinit var previewView: PreviewView
    private lateinit var flashButton: TextView
    private lateinit var lampButton: TextView
    private lateinit var flipButton: TextView
    private lateinit var photoModeButton: TextView
    private lateinit var videoModeButton: TextView
    private lateinit var shutterOuter: FrameLayout
    private lateinit var shutterInner: View
    private lateinit var statusText: TextView
    private lateinit var liveButton: TextView
    private lateinit var timerButton: TextView
    private lateinit var gridButton: TextView
    private lateinit var zoomText: TextView
    private lateinit var gridOverlay: GridOverlayView
    private lateinit var permissionLauncher: ActivityResultLauncher<Array<String>>

    private var cameraProvider: ProcessCameraProvider? = null
    private var camera: Camera? = null
    private var imageCapture: ImageCapture? = null
    private var videoCapture: VideoCapture<Recorder>? = null
    private var recording: Recording? = null
    private var isFrontCamera = false
    private var isVideoMode = false
    private var isRecording = false
    private var isLiveClip = false
    private var torchEnabled = false
    private var livePhotoEnabled = false
    private var gridEnabled = false
    private var isCountingDown = false
    private var pendingVideoMode = false
    private var flashMode = ImageCapture.FLASH_MODE_AUTO
    private var timerSeconds = 0
    private var zoomRatio = 1f
    private var selectedFilter = CameraFilter.NATURAL
    private val filterButtons = mutableListOf<TextView>()

    private val mainExecutor: Executor by lazy { ContextCompat.getMainExecutor(this) }
    private val imageExecutor = Executors.newSingleThreadExecutor()
    private val timerHandler = Handler(Looper.getMainLooper())
    private var countdownRunnable: Runnable? = null

    private enum class CameraFilter(val label: String) {
        NATURAL("ASLI"), WARM("HANGAT"), MONO("B&W"), VINTAGE("VINTAGE"), COOL("DINGIN")
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.rgb(8, 11, 16)
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
            View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN

        buildInterface()
        permissionLauncher = registerForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions()
        ) { result ->
            val cameraGranted = result[Manifest.permission.CAMERA] == true || hasPermission(Manifest.permission.CAMERA)
            if (cameraGranted) {
                startCamera()
            } else {
                statusText.text = "Izin kamera diperlukan untuk menggunakan MultCam."
                Toast.makeText(this, "Izin kamera belum diberikan", Toast.LENGTH_LONG).show()
            }
            if (pendingVideoMode) {
                pendingVideoMode = false
                setMode(video = true)
            }
        }

        if (hasPermission(Manifest.permission.CAMERA)) {
            startCamera()
        } else {
            permissionLauncher.launch(arrayOf(Manifest.permission.CAMERA))
        }
    }

    private fun buildInterface() {
        val root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        previewView = PreviewView(this).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
            setLayerType(View.LAYER_TYPE_HARDWARE, Paint())
        }
        root.addView(previewView, FrameLayout.LayoutParams(-1, -1))

        gridOverlay = GridOverlayView(this).apply { visibility = View.GONE }
        root.addView(gridOverlay, FrameLayout.LayoutParams(-1, -1))

        val overlay = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(34), dp(14), dp(18))
        }
        root.addView(overlay, FrameLayout.LayoutParams(-1, -1))

        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val titleColumn = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        titleColumn.addView(text("MULTCAM", 18f, Color.WHITE, true))
        titleColumn.addView(text("Kamera foto & video", 10f, 0xFFB8C1C9.toInt(), false).apply {
            setPadding(0, dp(2), 0, 0)
        })
        topBar.addView(titleColumn, LinearLayout.LayoutParams(0, -2, 1f))

        flashButton = pill("FLASH AUTO", 9f)
        lampButton = pill("LAMPU OFF", 9f)
        flipButton = pill("BALIK", 9f)
        topBar.addView(flashButton, LinearLayout.LayoutParams(-2, dp(38)).apply { marginEnd = dp(5) })
        topBar.addView(lampButton, LinearLayout.LayoutParams(-2, dp(38)).apply { marginEnd = dp(5) })
        topBar.addView(flipButton, LinearLayout.LayoutParams(-2, dp(38)))
        overlay.addView(topBar)

        overlay.addView(Space(this), LinearLayout.LayoutParams(1, 0, 1f))

        val bottomPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = rounded(0xDD080B10.toInt(), 24)
            setPadding(dp(12), dp(12), dp(12), dp(10))
        }

        val filterScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
        }
        val filterRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        CameraFilter.values().forEach { filter ->
            val button = pill(filter.label, 10f)
            button.setPadding(dp(14), 0, dp(14), 0)
            button.setOnClickListener { selectFilter(filter) }
            filterButtons.add(button)
            filterRow.addView(button, LinearLayout.LayoutParams(-2, dp(36)).apply {
                marginEnd = dp(7)
            })
        }
        filterScroll.addView(filterRow)
        bottomPanel.addView(filterScroll, LinearLayout.LayoutParams(-1, dp(40)))

        val featureRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, dp(4), 0, dp(2))
        }
        liveButton = pill("LIVE OFF", 9f)
        timerButton = pill("TIMER OFF", 9f)
        gridButton = pill("GRID OFF", 9f)
        featureRow.addView(liveButton, LinearLayout.LayoutParams(0, dp(36), 1f).apply { marginEnd = dp(6) })
        featureRow.addView(timerButton, LinearLayout.LayoutParams(0, dp(36), 1f).apply { marginEnd = dp(6) })
        featureRow.addView(gridButton, LinearLayout.LayoutParams(0, dp(36), 1f))
        bottomPanel.addView(featureRow)

        val zoomRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, dp(4), 0, dp(3))
        }
        val zoomOut = pill("−", 18f).apply { setPadding(dp(17), 0, dp(17), 0) }
        zoomText = text("1.0×", 12f, Color.WHITE, true).apply {
            gravity = Gravity.CENTER
            setPadding(dp(15), 0, dp(15), 0)
        }
        val zoomIn = pill("+", 18f).apply { setPadding(dp(17), 0, dp(17), 0) }
        zoomRow.addView(zoomOut, LinearLayout.LayoutParams(-2, dp(32)))
        zoomRow.addView(zoomText, LinearLayout.LayoutParams(-2, dp(32)))
        zoomRow.addView(zoomIn, LinearLayout.LayoutParams(-2, dp(32)))
        bottomPanel.addView(zoomRow)
        zoomOut.setOnClickListener { changeZoom(-0.5f) }
        zoomIn.setOnClickListener { changeZoom(0.5f) }

        val modeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        photoModeButton = modePill("FOTO")
        videoModeButton = modePill("VIDEO")
        modeRow.addView(photoModeButton, LinearLayout.LayoutParams(dp(112), dp(36)).apply { marginEnd = dp(8) })
        modeRow.addView(videoModeButton, LinearLayout.LayoutParams(dp(112), dp(36)))
        bottomPanel.addView(modeRow)

        val captureRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(7), dp(4), dp(1))
        }
        val galleryButton = text("GALERI", 10f, Color.WHITE, true).apply {
            gravity = Gravity.CENTER
            background = rounded(0x553C4650, 18)
            setOnClickListener { openGallery() }
        }
        captureRow.addView(galleryButton, LinearLayout.LayoutParams(dp(70), dp(42)))
        captureRow.addView(Space(this), LinearLayout.LayoutParams(0, 1, 1f))

        shutterOuter = FrameLayout(this).apply {
            background = oval(0x00FFFFFF, 4, Color.WHITE)
            isClickable = true
            isFocusable = true
            setOnClickListener { onShutterPressed() }
        }
        shutterInner = View(this).apply { background = oval(Color.WHITE, 0, Color.TRANSPARENT) }
        shutterOuter.addView(shutterInner, FrameLayout.LayoutParams(dp(54), dp(54), Gravity.CENTER))
        captureRow.addView(shutterOuter, LinearLayout.LayoutParams(dp(70), dp(70)))
        captureRow.addView(Space(this), LinearLayout.LayoutParams(0, 1, 1f))
        captureRow.addView(View(this), LinearLayout.LayoutParams(dp(70), dp(42)))
        bottomPanel.addView(captureRow)

        statusText = text("Arahkan kamera, pilih efek, lalu tekan tombol foto.", 10f, 0xFFD4D9DE.toInt(), false).apply {
            gravity = Gravity.CENTER
            setPadding(dp(4), dp(5), dp(4), 0)
        }
        bottomPanel.addView(statusText)
        overlay.addView(bottomPanel, LinearLayout.LayoutParams(-1, -2))
        setContentView(root)

        flashButton.setOnClickListener { cycleFlashMode() }
        lampButton.setOnClickListener { toggleTorch() }
        flipButton.setOnClickListener { switchCamera() }
        liveButton.setOnClickListener { toggleLivePhoto() }
        timerButton.setOnClickListener { cycleTimer() }
        gridButton.setOnClickListener { toggleGrid() }
        photoModeButton.setOnClickListener { setMode(video = false) }
        videoModeButton.setOnClickListener {
            if (!hasPermission(Manifest.permission.RECORD_AUDIO)) {
                pendingVideoMode = true
                permissionLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
            } else {
                setMode(video = true)
            }
        }
        selectFilter(CameraFilter.NATURAL)
        updateModeUi()
        updateFlashUi()
    }

    private fun startCamera() {
        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({
            try {
                cameraProvider = future.get()
                bindCameraUseCases()
                statusText.text = "MultCam siap. Foto tersimpan di Pictures/MultCam."
            } catch (error: Exception) {
                statusText.text = "Kamera tidak dapat dimulai. Periksa izin atau tutup aplikasi kamera lain."
                Toast.makeText(this, "Gagal membuka kamera: ${error.localizedMessage ?: "kesalahan"}", Toast.LENGTH_LONG).show()
            }
        }, mainExecutor)
    }

    private fun bindCameraUseCases() {
        val provider = cameraProvider ?: return
        val selector = CameraSelector.Builder()
            .requireLensFacing(if (isFrontCamera) CameraSelector.LENS_FACING_FRONT else CameraSelector.LENS_FACING_BACK)
            .build()

        val preview = Preview.Builder().build().also {
            it.setSurfaceProvider(previewView.surfaceProvider)
        }
        imageCapture = ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
            .setFlashMode(flashMode)
            .build()

        val recorder = Recorder.Builder()
            .setQualitySelector(
                QualitySelector.from(
                    Quality.FHD,
                    FallbackStrategy.higherQualityOrLowerThan(Quality.HD)
                )
            )
            .build()
        videoCapture = VideoCapture.withOutput(recorder)

        try {
            provider.unbindAll()
            camera = provider.bindToLifecycle(this, selector, preview, imageCapture, videoCapture)
            torchEnabled = false
            zoomRatio = 1f
            camera?.cameraControl?.setZoomRatio(zoomRatio)
            updateFlashUi()
            updateLampUi()
            updateZoomUi()
            applyPreviewFilter()
        } catch (error: Exception) {
            camera = null
            Toast.makeText(this, "Kamera ini tidak mendukung pengaturan tersebut.", Toast.LENGTH_LONG).show()
        }
    }

    private fun takePhoto() {
        val capture = imageCapture ?: run {
            Toast.makeText(this, "Kamera belum siap", Toast.LENGTH_SHORT).show()
            return
        }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val filterAtCapture = selectedFilter
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "MULTCAM_$stamp.jpg")
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/MultCam")
        }
        }
        val output = ImageCapture.OutputFileOptions.Builder(
            contentResolver,
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            values
        ).build()

        capture.takePicture(output, mainExecutor, object : ImageCapture.OnImageSavedCallback {
            override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                val uri = outputFileResults.savedUri
                if (uri != null && filterAtCapture != CameraFilter.NATURAL) {
                    statusText.text = "Foto disimpan. Sedang menerapkan efek ${filterAtCapture.label}..."
                    applyFilterToSavedImage(uri, filterAtCapture)
                } else {
                    statusText.text = if (livePhotoEnabled) "Foto tersimpan. Klip Foto Hidup sedang dibuat..." else "Foto berhasil disimpan ke Galeri."
                    Toast.makeText(this@MainActivity, "Foto tersimpan", Toast.LENGTH_SHORT).show()
                }
            }

            override fun onError(exception: ImageCaptureException) {
                Toast.makeText(this@MainActivity, "Gagal mengambil foto: ${exception.message}", Toast.LENGTH_LONG).show()
            }
        })
    }

    private fun applyFilterToSavedImage(uri: Uri, filter: CameraFilter) {
        imageExecutor.execute {
            var source: Bitmap? = null
            var result: Bitmap? = null
            try {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                var sample = 1
                while (bounds.outWidth / sample > 2600 || bounds.outHeight / sample > 2600) sample *= 2
                val options = BitmapFactory.Options().apply { inSampleSize = sample.coerceAtLeast(1) }
                val decoded = contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
                    ?: throw IllegalStateException("File foto tidak dapat dibaca")
                source = decoded
                val filteredBitmap = Bitmap.createBitmap(decoded.width, decoded.height, Bitmap.Config.ARGB_8888)
                result = filteredBitmap
                val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                    colorFilter = ColorMatrixColorFilter(colorMatrixFor(filter))
                }
                Canvas(filteredBitmap).drawBitmap(decoded, 0f, 0f, paint)
                contentResolver.openOutputStream(uri, "w")?.use { output ->
                    if (!filteredBitmap.compress(Bitmap.CompressFormat.JPEG, 94, output)) {
                        throw IllegalStateException("Foto gagal disimpan ulang")
                    }
                } ?: throw IllegalStateException("File foto tidak dapat ditulis")
                runOnUiThread {
                    statusText.text = "Foto tersimpan dengan efek ${filter.label}."
                    Toast.makeText(this, "Efek ${filter.label} diterapkan", Toast.LENGTH_SHORT).show()
                }
            } catch (error: Exception) {
                runOnUiThread {
                    statusText.text = "Foto tersimpan, tetapi efek gagal diterapkan."
                    Toast.makeText(this, "Efek foto gagal: ${error.localizedMessage ?: "kesalahan"}", Toast.LENGTH_LONG).show()
                }
            } finally {
                if (result != null && result !== source && !result.isRecycled) result.recycle()
                if (source != null && !source.isRecycled) source.recycle()
            }
        }
    }

    private fun startVideoRecording(liveClip: Boolean = false) {
        val capture = videoCapture ?: run {
            Toast.makeText(this, "Perekam video belum siap", Toast.LENGTH_SHORT).show()
            return
        }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, if (liveClip) "MULTCAM_LIVE_$stamp.mp4" else "MULTCAM_VIDEO_$stamp.mp4")
            put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val folder = if (liveClip) "${Environment.DIRECTORY_MOVIES}/MultCam/LivePhotos" else "${Environment.DIRECTORY_MOVIES}/MultCam"
                put(MediaStore.MediaColumns.RELATIVE_PATH, folder)
            }
        }
        val output = MediaStoreOutputOptions.Builder(
            contentResolver,
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        ).setContentValues(values).build()

        try {
            var pending = capture.output.prepareRecording(this, output)
            if (!liveClip && hasPermission(Manifest.permission.RECORD_AUDIO)) {
                pending = pending.withAudioEnabled()
            }
            isLiveClip = liveClip
            recording = pending.start(mainExecutor) { event ->
                when (event) {
                    is VideoRecordEvent.Start -> {
                        isRecording = true
                        statusText.text = if (liveClip) "Membuat Foto Hidup..." else "Sedang merekam video... tekan tombol merah untuk berhenti."
                        updateModeUi()
                        if (liveClip) {
                            timerHandler.postDelayed({
                                if (isLiveClip && isRecording) recording?.stop()
                            }, 1800)
                        }
                    }
                    is VideoRecordEvent.Finalize -> {
                        isRecording = false
                        recording = null
                        isLiveClip = false
                        updateModeUi()
                        if (!event.hasError()) {
                            statusText.text = if (liveClip) "Foto Hidup tersimpan: foto + klip pendek." else "Video berhasil disimpan ke Galeri."
                            Toast.makeText(this, if (liveClip) "Foto Hidup tersimpan" else "Video tersimpan", Toast.LENGTH_SHORT).show()
                        } else {
                            statusText.text = if (liveClip) "Foto tersimpan, tetapi klip Live gagal." else "Perekaman gagal. Coba lagi."
                            Toast.makeText(this, "Gagal menyimpan video", Toast.LENGTH_LONG).show()
                        }
                    }
                }
            }
        } catch (error: Exception) {
            isRecording = false
            isLiveClip = false
            recording = null
            updateModeUi()
            Toast.makeText(this, "Tidak dapat merekam: ${error.localizedMessage ?: "kesalahan"}", Toast.LENGTH_LONG).show()
        }
    }

    private fun onShutterPressed() {
        if (isCountingDown) return
        if (isLiveClip) return
        if (isRecording) {
            if (isVideoMode) recording?.stop()
            return
        }
        if (isVideoMode) {
            startVideoRecording()
        } else {
            beginPhotoCapture()
        }
    }

    private fun beginPhotoCapture() {
        if (timerSeconds <= 0) {
            capturePhotoOrLive()
            return
        }
        isCountingDown = true
        var remaining = timerSeconds
        val task = object : Runnable {
            override fun run() {
                if (remaining <= 0) {
                    isCountingDown = false
                    statusText.text = "Mengambil foto..."
                    capturePhotoOrLive()
                } else {
                    statusText.text = "Timer: $remaining..."
                    remaining -= 1
                    timerHandler.postDelayed(this, 1000)
                }
            }
        }
        countdownRunnable = task
        task.run()
    }

    private fun capturePhotoOrLive() {
        if (livePhotoEnabled) {
            startVideoRecording(liveClip = true)
        }
        takePhoto()
    }

    private fun setMode(video: Boolean) {
        if (isRecording || isCountingDown) return
        isVideoMode = video
        updateModeUi()
        statusText.text = if (video) {
            if (hasPermission(Manifest.permission.RECORD_AUDIO)) "Mode video aktif. Suara ikut direkam." else "Mode video aktif tanpa suara."
        } else {
            "Mode foto aktif. Tekan tombol untuk mengambil gambar."
        }
    }

    private fun updateModeUi() {
        if (!::photoModeButton.isInitialized) return
        photoModeButton.background = rounded(if (!isVideoMode) 0xFFB8F2D0.toInt() else 0x333C4650, 20)
        photoModeButton.setTextColor(if (!isVideoMode) 0xFF08130D.toInt() else Color.WHITE)
        videoModeButton.background = rounded(if (isVideoMode) 0xFFB8F2D0.toInt() else 0x333C4650, 20)
        videoModeButton.setTextColor(if (isVideoMode) 0xFF08130D.toInt() else Color.WHITE)
        shutterInner.background = oval(if (isVideoMode) 0xFFFF5555.toInt() else Color.WHITE, 0, Color.TRANSPARENT)
        val size = if (isVideoMode) 30 else 54
        val params = shutterInner.layoutParams as FrameLayout.LayoutParams
        params.width = dp(size)
        params.height = dp(size)
        shutterInner.layoutParams = params
        if (::statusText.isInitialized && isRecording) {
            statusText.text = if (isLiveClip) "Membuat Foto Hidup..." else "Sedang merekam video... tekan tombol merah untuk berhenti."
        }
    }

    private fun cycleFlashMode() {
        if (isFrontCamera || camera?.cameraInfo?.hasFlashUnit() != true) {
            Toast.makeText(this, "Flash foto tidak tersedia pada kamera ini", Toast.LENGTH_SHORT).show()
            return
        }
        flashMode = when (flashMode) {
            ImageCapture.FLASH_MODE_OFF -> ImageCapture.FLASH_MODE_AUTO
            ImageCapture.FLASH_MODE_AUTO -> ImageCapture.FLASH_MODE_ON
            else -> ImageCapture.FLASH_MODE_OFF
        }
        imageCapture?.flashMode = flashMode
        updateFlashUi()
    }

    private fun updateFlashUi() {
        if (!::flashButton.isInitialized) return
        val available = !isFrontCamera && camera?.cameraInfo?.hasFlashUnit() == true
        val label = when (flashMode) {
            ImageCapture.FLASH_MODE_ON -> "FLASH ON"
            ImageCapture.FLASH_MODE_OFF -> "FLASH OFF"
            else -> "FLASH AUTO"
        }
        flashButton.text = if (available || camera == null) label else "FLASH N/A"
        flashButton.background = rounded(if (flashMode == ImageCapture.FLASH_MODE_ON && available) 0xFFB8F2D0.toInt() else 0x553C4650, 20)
        flashButton.setTextColor(if (flashMode == ImageCapture.FLASH_MODE_ON && available) 0xFF08130D.toInt() else Color.WHITE)
    }

    private fun toggleTorch() {
        val activeCamera = camera
        if (activeCamera == null || isFrontCamera || !activeCamera.cameraInfo.hasFlashUnit()) {
            Toast.makeText(this, "Lampu flash tidak tersedia pada kamera ini", Toast.LENGTH_SHORT).show()
            return
        }
        torchEnabled = !torchEnabled
        activeCamera.cameraControl.enableTorch(torchEnabled)
        updateLampUi()
    }

    private fun updateLampUi() {
        if (!::lampButton.isInitialized) return
        lampButton.text = if (torchEnabled) "LAMPU ON" else "LAMPU OFF"
        lampButton.background = rounded(if (torchEnabled) 0xFFB8F2D0.toInt() else 0x553C4650, 20)
        lampButton.setTextColor(if (torchEnabled) 0xFF08130D.toInt() else Color.WHITE)
    }

    private fun switchCamera() {
        if (isRecording || isCountingDown) return
        isFrontCamera = !isFrontCamera
        torchEnabled = false
        if (cameraProvider != null) bindCameraUseCases()
        statusText.text = if (isFrontCamera) "Kamera depan aktif." else "Kamera belakang aktif."
    }

    private fun selectFilter(filter: CameraFilter) {
        selectedFilter = filter
        filterButtons.forEachIndexed { index, button ->
            val active = CameraFilter.values()[index] == filter
            button.background = rounded(if (active) 0xFFB8F2D0.toInt() else 0x553C4650, 20)
            button.setTextColor(if (active) 0xFF08130D.toInt() else Color.WHITE)
        }
        applyPreviewFilter()
        if (::statusText.isInitialized) statusText.text = "Efek ${filter.label} dipilih. Efek diterapkan pada hasil foto."
    }

    private fun applyPreviewFilter() {
        if (!::previewView.isInitialized) return
        val paint = Paint().apply {
            colorFilter = if (selectedFilter == CameraFilter.NATURAL) null else ColorMatrixColorFilter(colorMatrixFor(selectedFilter))
        }
        previewView.setLayerType(View.LAYER_TYPE_HARDWARE, paint)
        previewView.setLayerPaint(paint)
    }

    private fun colorMatrixFor(filter: CameraFilter): ColorMatrix = when (filter) {
        CameraFilter.NATURAL -> ColorMatrix()
        CameraFilter.MONO -> ColorMatrix().apply { setSaturation(0f) }
        CameraFilter.WARM -> ColorMatrix(floatArrayOf(
            1.08f, 0f, 0f, 0f, 13f,
            0f, 1.02f, 0f, 0f, 4f,
            0f, 0f, 0.88f, 0f, -8f,
            0f, 0f, 0f, 1f, 0f
        ))
        CameraFilter.COOL -> ColorMatrix(floatArrayOf(
            0.91f, 0f, 0f, 0f, -4f,
            0f, 1.01f, 0f, 0f, 1f,
            0f, 0f, 1.12f, 0f, 9f,
            0f, 0f, 0f, 1f, 0f
        ))
        CameraFilter.VINTAGE -> ColorMatrix().apply {
            setSaturation(0.72f)
            postConcat(ColorMatrix(floatArrayOf(
                1.04f, 0f, 0f, 0f, 12f,
                0f, 0.98f, 0f, 0f, 5f,
                0f, 0f, 0.86f, 0f, -4f,
                0f, 0f, 0f, 1f, 0f
            )))
        }
    }

    private fun toggleLivePhoto() {
        if (isVideoMode) {
            Toast.makeText(this, "Foto Hidup hanya tersedia dalam mode foto", Toast.LENGTH_SHORT).show()
            return
        }
        livePhotoEnabled = !livePhotoEnabled
        liveButton.text = if (livePhotoEnabled) "LIVE ON" else "LIVE OFF"
        liveButton.background = rounded(if (livePhotoEnabled) 0xFFB8F2D0.toInt() else 0x553C4650, 20)
        liveButton.setTextColor(if (livePhotoEnabled) 0xFF08130D.toInt() else Color.WHITE)
        statusText.text = if (livePhotoEnabled) "Foto Hidup aktif: foto disertai klip video pendek tanpa suara." else "Foto Hidup dinonaktifkan."
    }

    private fun cycleTimer() {
        if (isVideoMode) {
            Toast.makeText(this, "Timer hanya tersedia dalam mode foto", Toast.LENGTH_SHORT).show()
            return
        }
        timerSeconds = when (timerSeconds) {
            0 -> 3
            3 -> 10
            else -> 0
        }
        timerButton.text = when (timerSeconds) {
            0 -> "TIMER OFF"
            else -> "TIMER ${timerSeconds}S"
        }
        timerButton.background = rounded(if (timerSeconds > 0) 0xFFB8F2D0.toInt() else 0x553C4650, 20)
        timerButton.setTextColor(if (timerSeconds > 0) 0xFF08130D.toInt() else Color.WHITE)
        statusText.text = if (timerSeconds == 0) "Timer foto mati." else "Timer foto ${timerSeconds} detik aktif."
    }

    private fun toggleGrid() {
        gridEnabled = !gridEnabled
        gridOverlay.visibility = if (gridEnabled) View.VISIBLE else View.GONE
        gridButton.text = if (gridEnabled) "GRID ON" else "GRID OFF"
        gridButton.background = rounded(if (gridEnabled) 0xFFB8F2D0.toInt() else 0x553C4650, 20)
        gridButton.setTextColor(if (gridEnabled) 0xFF08130D.toInt() else Color.WHITE)
    }

    private fun changeZoom(step: Float) {
        val state = camera?.cameraInfo?.zoomState?.value ?: return
        val max = state.maxZoomRatio
        val min = state.minZoomRatio
        zoomRatio = (zoomRatio + step).coerceIn(min, max)
        camera?.cameraControl?.setZoomRatio(zoomRatio)
        updateZoomUi()
    }

    private fun updateZoomUi() {
        if (::zoomText.isInitialized) zoomText.text = String.format(Locale.US, "%.1f×", zoomRatio)
    }

    private fun openGallery() {
        try {
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, "image/*")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(intent)
        } catch (_: Exception) {
            try {
                startActivity(Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI))
            } catch (_: Exception) {
                Toast.makeText(this, "Aplikasi galeri tidak ditemukan", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun hasPermission(permission: String): Boolean =
        ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

    private fun text(value: String, size: Float, color: Int, bold: Boolean): TextView = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(color)
        if (bold) setTypeface(typeface, Typeface.BOLD)
    }

    private fun pill(value: String, size: Float = 10f): TextView = text(value, size, Color.WHITE, true).apply {
        gravity = Gravity.CENTER
        setPadding(dp(10), 0, dp(10), 0)
        background = rounded(0x553C4650, 20)
        isClickable = true
        isFocusable = true
    }

    private fun modePill(value: String): TextView = text(value, 12f, Color.WHITE, true).apply {
        gravity = Gravity.CENTER
        isClickable = true
        isFocusable = true
    }

    private fun rounded(color: Int, radius: Int): GradientDrawable = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
    }

    private fun oval(color: Int, strokeWidth: Int, strokeColor: Int): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(color)
        if (strokeWidth > 0) setStroke(dp(strokeWidth), strokeColor)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        countdownRunnable?.let { timerHandler.removeCallbacks(it) }
        recording?.stop()
        imageExecutor.shutdown()
        super.onDestroy()
    }

    private inner class GridOverlayView(context: android.content.Context) : View(context) {
        private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x88FFFFFF.toInt()
            strokeWidth = dp(1).toFloat()
            style = Paint.Style.STROKE
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val thirdWidth = width / 3f
            val thirdHeight = height / 3f
            canvas.drawLine(thirdWidth, 0f, thirdWidth, height.toFloat(), gridPaint)
            canvas.drawLine(thirdWidth * 2f, 0f, thirdWidth * 2f, height.toFloat(), gridPaint)
            canvas.drawLine(0f, thirdHeight, width.toFloat(), thirdHeight, gridPaint)
            canvas.drawLine(0f, thirdHeight * 2f, width.toFloat(), thirdHeight * 2f, gridPaint)
        }
    }
}
