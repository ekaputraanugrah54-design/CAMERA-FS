package com.camerafs.app

import android.Manifest
import android.content.ContentValues
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {
    private lateinit var previewView: PreviewView
    private lateinit var status: TextView
    private lateinit var shutter: Button
    private lateinit var executor: ExecutorService
    private var imageCapture: ImageCapture? = null
    private var videoCapture: VideoCapture<Recorder>? = null
    private var recording: androidx.camera.video.Recording? = null
    private var selector = CameraSelector.DEFAULT_BACK_CAMERA
    private var mode = "FOTO"
    private var flashOn = false
    private var recordingNow = false
    private val handler = Handler(Looper.getMainLooper())

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { if (hasCameraPermission()) startCamera() else toast("Izin kamera diperlukan") }

    private val ludPicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try {
                contentResolver.openInputStream(uri)?.bufferedReader()?.use { reader ->
                    val raw = reader.readText()
                    JSONObject(raw) // Validasi: LUD versi awal hanya menerima JSON valid.
                    getSharedPreferences("camera_fs", MODE_PRIVATE).edit()
                        .putString("lud_config", raw).apply()
                    toast("File LUD berhasil diimpor dan divalidasi")
                }
            } catch (_: Exception) { toast("File LUD tidak valid atau tidak dapat dibaca") }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        executor = Executors.newSingleThreadExecutor()
        buildUi()
        if (hasCameraPermission()) startCamera()
        else permissionLauncher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
    }

    private fun buildUi() {
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(5, 5, 8))
            setPadding(14, 12, 14, 12)
        }
        status = TextView(this).apply {
            text = "● camera.fs  •  SIAP"
            textSize = 13f; setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setBackgroundColor(Color.rgb(35, 29, 65))
            setPadding(18, 10, 18, 10)
        }
        page.addView(status, LinearLayout.LayoutParams(-1, -2))
        previewView = PreviewView(this).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
        val previewParams = LinearLayout.LayoutParams(-1, 0, 1f).apply {
            topMargin = 12; bottomMargin = 12
        }
        page.addView(previewView, previewParams)

        val modes = row()
        listOf("SINEMATIK", "VIDEO", "FOTO", "LIVE").forEach { label ->
            modes.addView(makeButton(label) {
                mode = label
                status.text = "● camera.fs  •  $mode"
                shutter.text = if (mode == "VIDEO" || mode == "SINEMATIK") "●" else "◉"
            }, LinearLayout.LayoutParams(0, 48, 1f))
        }
        page.addView(modes)

        val controls = row()
        shutter = makeButton("◉") { onShutter() }
        shutter.textSize = 25f
        controls.addView(shutter, LinearLayout.LayoutParams(0, 62, 2f))
        controls.addView(makeButton("↻") {
            selector = if (selector == CameraSelector.DEFAULT_BACK_CAMERA)
                CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
            startCamera()
        }, LinearLayout.LayoutParams(0, 62, 1f))
        controls.addView(makeButton("⚡") {
            flashOn = !flashOn
            imageCapture?.flashMode = if (flashOn) ImageCapture.FLASH_MODE_ON else ImageCapture.FLASH_MODE_OFF
            toast(if (flashOn) "Flash aktif" else "Flash nonaktif")
        }, LinearLayout.LayoutParams(0, 62, 1f))
        page.addView(controls)

        val extra = row()
        extra.addView(makeButton("TIMER 3s") { takePhotoWithTimer() }, LinearLayout.LayoutParams(0, 48, 1f))
        extra.addView(makeButton("IMPOR LUD") { ludPicker.launch(arrayOf("application/json", "text/*", "*/*")) },
            LinearLayout.LayoutParams(0, 48, 1f))
        page.addView(extra)
        val note = TextView(this).apply {
            text = "LIVE = foto + klip gerak pendek • Simpan lokal di perangkat"
            textSize = 10f; setTextColor(Color.LTGRAY); gravity = Gravity.CENTER
            setPadding(4, 8, 4, 2)
        }
        page.addView(note)
        setContentView(page)
    }

    private fun row() = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER
        setPadding(0, 4, 0, 4)
    }

    private fun makeButton(label: String, action: () -> Unit) = Button(this).apply {
        text = label; textSize = 11f; isAllCaps = false
        setTextColor(Color.WHITE)
        backgroundTintList = android.content.res.ColorStateList.valueOf(Color.rgb(40, 34, 66))
        setOnClickListener { action() }
    }

    private fun hasCameraPermission() =
        ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

    private fun startCamera() {
        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({
            try {
                val provider = future.get()
                val preview = Preview.Builder().build().also { it.setSurfaceProvider(previewView.surfaceProvider) }
                imageCapture = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                    .setFlashMode(if (flashOn) ImageCapture.FLASH_MODE_ON else ImageCapture.FLASH_MODE_OFF)
                    .build()
                val recorder = Recorder.Builder()
                    .setQualitySelector(QualitySelector.from(Quality.HD, androidx.camera.video.FallbackStrategy.lowerQualityOrHigherThan(Quality.SD)))
                    .build()
                videoCapture = VideoCapture.withOutput(recorder)
                provider.unbindAll()
                provider.bindToLifecycle(this, selector, preview, imageCapture, videoCapture)
            } catch (e: Exception) { toast("Kamera gagal dibuka: ${e.message ?: "kesalahan perangkat"}") }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun takePhotoWithTimer() {
        status.text = "● TIMER 3"
        handler.postDelayed({ status.text = "● TIMER 2" }, 1000)
        handler.postDelayed({ status.text = "● TIMER 1" }, 2000)
        handler.postDelayed({ capturePhoto() }, 3000)
    }

    private fun onShutter() {
        if (recordingNow) { recording?.stop(); return }
        when (mode) {
            "FOTO" -> capturePhoto()
            "LIVE" -> {
                capturePhoto()
                handler.postDelayed({ startVideo(autoStopMs = 2500L) }, 250)
            }
            "VIDEO", "SINEMATIK" -> startVideo()
        }
    }

    private fun capturePhoto() {
        val capture = imageCapture ?: return toast("Kamera belum siap")
        val name = "camera_fs_${stamp()}.jpg"
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/camera.fs")
        }
        val output = ImageCapture.OutputFileOptions.Builder(
            contentResolver, MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values
        ).build()
        capture.takePicture(output, ContextCompat.getMainExecutor(this),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(result: ImageCapture.OutputFileResults) = toast("Foto tersimpan")
                override fun onError(exception: ImageCaptureException) = toast("Gagal mengambil foto")
            })
    }

    private fun startVideo(autoStopMs: Long? = null) {
        val capture = videoCapture ?: return toast("Video belum siap")
        val dir = externalMediaDirs.firstOrNull() ?: filesDir
        val file = File(dir, "camera_fs_${stamp()}.mp4")
        val options = FileOutputOptions.Builder(file).build()
        try {
            recordingNow = true
            shutter.text = "■"
            status.text = "● MEREKAM"
            recording = capture.output.prepareRecording(this, options).start(ContextCompat.getMainExecutor(this)) { event ->
                if (event is VideoRecordEvent.Finalize) {
                    recordingNow = false; recording = null
                    shutter.text = "●"
                    status.text = "● camera.fs  •  $mode"
                    if (!event.hasError()) toast("Video tersimpan")
                    else toast("Rekaman gagal disimpan")
                }
            }
            if (autoStopMs != null) handler.postDelayed({ if (recordingNow) recording?.stop() }, autoStopMs)
        } catch (_: Exception) {
            recordingNow = false; shutter.text = "●"; toast("Tidak dapat memulai video")
        }
    }

    private fun stamp() = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()

    override fun onDestroy() {
        recording?.stop()
        executor.shutdown()
        super.onDestroy()
    }
}
