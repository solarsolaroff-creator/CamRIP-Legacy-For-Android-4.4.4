package com.vandal.camrip.legacy

import android.app.Activity
import android.content.ContentValues
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.view.View
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import com.vandal.camrip.legacy.data.Project
import com.vandal.camrip.legacy.data.ProjectRepository
import jp.co.cyberagent.android.gpuimage.GPUImage
import jp.co.cyberagent.android.gpuimage.filter.*
import java.io.File
import java.io.FileOutputStream

class EditorActivity : AppCompatActivity() {
    private lateinit var repo: ProjectRepository
    private var project: Project? = null

    private lateinit var imagePreview: ImageView
    private lateinit var videoPreview: VideoView
    private lateinit var previewHint: TextView
    private lateinit var filterSpinner: Spinner
    private lateinit var intensitySeek: SeekBar
    private lateinit var intensityLabel: TextView
    private lateinit var trimBlock: View
    private lateinit var startSeek: SeekBar
    private lateinit var endSeek: SeekBar
    private lateinit var trimLabel: TextView
    private lateinit var statusText: TextView
    private lateinit var titleText: TextView

    private val filters = listOf(
        "none" to "Без фильтра",
        "grayscale" to "Ч/Б",
        "sepia" to "Сепия",
        "contrast" to "Контраст",
        "brightness" to "Яркость",
        "saturation" to "Насыщенность",
        "vignette" to "Виньетка",
        "blur" to "Блюр",
        "posterize" to "Постеризация",
        "sharpen" to "Резкость"
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_editor)
        repo = ProjectRepository(this)
        val id = intent.getLongExtra("projectId", -1L)
        project = repo.getProject(id) ?: run { finish(); return }

        imagePreview = findViewById(R.id.imagePreview)
        videoPreview = findViewById(R.id.videoPreview)
        previewHint = findViewById(R.id.previewHint)
        filterSpinner = findViewById(R.id.filterSpinner)
        intensitySeek = findViewById(R.id.intensitySeek)
        intensityLabel = findViewById(R.id.intensityLabel)
        trimBlock = findViewById(R.id.trimBlock)
        startSeek = findViewById(R.id.startSeek)
        endSeek = findViewById(R.id.endSeek)
        trimLabel = findViewById(R.id.trimLabel)
        statusText = findViewById(R.id.statusText)
        titleText = findViewById(R.id.titleText)

        titleText.text = project?.name ?: "Редактор"
        findViewById<Button>(R.id.btnBack).setOnClickListener { finish() }
        findViewById<Button>(R.id.btnSave).setOnClickListener { saveProject() }
        findViewById<Button>(R.id.btnPick).setOnClickListener { pickMedia() }
        findViewById<Button>(R.id.btnExport).setOnClickListener { export() }

        filterSpinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, filters.map { it.second })
        val filterIndex = filters.indexOfFirst { it.first == project?.filter }.coerceAtLeast(0)
        filterSpinner.setSelection(filterIndex)
        intensitySeek.progress = ((project?.filterIntensity ?: 0.7f) * 100).toInt().coerceIn(0, 100)
        updateIntensityLabel()

        filterSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) { renderPreview() }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }
        intensitySeek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) { updateIntensityLabel(); if (fromUser) renderPreview() }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })
        startSeek.setOnSeekBarChangeListener(simpleSeek { updateTrimLabel() })
        endSeek.setOnSeekBarChangeListener(simpleSeek { updateTrimLabel() })

        renderPreview()
    }

    private fun simpleSeek(onChange: () -> Unit) = object : SeekBar.OnSeekBarChangeListener {
        override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) { if (fromUser) onChange() }
        override fun onStartTrackingTouch(seekBar: SeekBar?) {}
        override fun onStopTrackingTouch(seekBar: SeekBar?) {}
    }

    private fun updateIntensityLabel() {
        intensityLabel.text = "Интенсивность: ${intensitySeek.progress}%"
    }

    private fun pickMedia() {
        val intent = Intent(Intent.ACTION_GET_CONTENT).apply {
            type = "*/*"
            putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("image/*", "video/*"))
            addCategory(Intent.CATEGORY_OPENABLE)
        }
        startActivityForResult(Intent.createChooser(intent, "Выберите медиа"), 1001)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 1001 && resultCode == Activity.RESULT_OK) {
            val uri = data?.data ?: return
            val mime = contentResolver.getType(uri) ?: ""
            val isImage = mime.startsWith("image")
            val duration = if (isImage) 5000L else getVideoDuration(uri)
            project = project?.copy(
                clipUri = uri.toString(),
                clipType = if (isImage) "image" else "video",
                durationMs = duration,
                startMs = 0L,
                endMs = duration
            )
            saveProject()
            statusText.text = "Медиа импортировано"
            renderPreview()
        }
    }

    private fun getVideoDuration(uri: Uri): Long {
        return try {
            val mmr = android.media.MediaMetadataRetriever()
            mmr.setDataSource(this, uri)
            val d = mmr.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            mmr.release()
            d
        } catch (_: Exception) { 0L }
    }

    private fun currentFilter(): String = filters.getOrNull(filterSpinner.selectedItemPosition)?.first ?: "none"
    private fun currentIntensity(): Float = intensitySeek.progress / 100f

    private fun buildFilter(): GPUImageFilter? {
        val i = currentIntensity()
        return when (currentFilter()) {
            "grayscale" -> GPUImageGrayscaleFilter()
            "sepia" -> GPUImageSepiaToneFilter(i.coerceIn(0f, 2f))
            "contrast" -> GPUImageContrastFilter((i * 4f).coerceIn(0f, 4f))
            "brightness" -> GPUImageBrightnessFilter((i - 0.5f).coerceIn(-1f, 1f))
            "saturation" -> GPUImageSaturationFilter((i * 2f).coerceIn(0f, 2f))
            "vignette" -> GPUImageVignetteFilter()
            "blur" -> GPUImageGaussianBlurFilter((i * 3f).coerceIn(0f, 3f))
            "posterize" -> GPUImagePosterizeFilter((2 + (i * 20f).toInt()).coerceIn(1, 256))
            "sharpen" -> GPUImageSharpenFilter((i - 0.5f) * 4f)
            else -> null
        }
    }

    private fun renderPreview() {
        val p = project ?: return
        if (p.clipUri.isBlank()) {
            previewHint.visibility = View.VISIBLE
            imagePreview.visibility = View.GONE
            videoPreview.visibility = View.GONE
            trimBlock.visibility = View.GONE
            return
        }
        previewHint.visibility = View.GONE
        val uri = Uri.parse(p.clipUri)
        if (p.clipType == "image") {
            imagePreview.visibility = View.VISIBLE
            videoPreview.visibility = View.GONE
            trimBlock.visibility = View.GONE
            try {
                val input = contentResolver.openInputStream(uri)
                val bmp = input.use { BitmapFactory.decodeStream(it) }
                if (bmp != null) {
                    val f = buildFilter()
                    val out = if (f != null) GPUImage(this).apply { setFilter(f) }.getBitmapWithFilterApplied(bmp) else bmp
                    imagePreview.setImageBitmap(out)
                }
            } catch (_: Exception) {
                statusText.text = "Ошибка загрузки изображения"
            }
        } else {
            imagePreview.visibility = View.GONE
            videoPreview.visibility = View.VISIBLE
            trimBlock.visibility = View.VISIBLE
            startSeek.max = p.durationMs.coerceAtLeast(1L).toInt()
            endSeek.max = p.durationMs.coerceAtLeast(1L).toInt()
            if (endSeek.progress == 0) endSeek.progress = p.endMs.coerceAtLeast(p.durationMs).toInt()
            if (startSeek.progress == 0) startSeek.progress = p.startMs.toInt()
            updateTrimLabel()
            try {
                videoPreview.setVideoURI(uri)
                videoPreview.setOnPreparedListener { mp ->
                    mp.isLooping = true
                    videoPreview.seekTo(startSeek.progress)
                    videoPreview.start()
                }
            } catch (_: Exception) {
                statusText.text = "Ошибка загрузки видео"
            }
        }
    }

    private fun updateTrimLabel() {
        val s = startSeek.progress / 1000
        val e = endSeek.progress / 1000
        trimLabel.text = "Обрезка: ${s}s - ${e}s"
    }

    private fun saveProject() {
        val p = project ?: return
        val updated = p.copy(
            filter = currentFilter(),
            filterIntensity = currentIntensity(),
            startMs = if (p.clipType == "video") startSeek.progress.toLong() else p.startMs,
            endMs = if (p.clipType == "video") endSeek.progress.toLong() else p.endMs
        )
        project = updated
        repo.saveProject(updated)
        statusText.text = "Проект сохранён"
    }

    private fun export() {
        val p = project ?: return
        if (p.clipUri.isBlank()) { statusText.text = "Сначала импортируйте медиа"; return }
        if (p.clipType == "image") exportImage() else exportVideo()
    }

    private fun exportImage() {
        val p = project ?: return
        try {
            val uri = Uri.parse(p.clipUri)
            val input = contentResolver.openInputStream(uri)
            val bmp = input.use { BitmapFactory.decodeStream(it) } ?: run { statusText.text = "Не удалось открыть изображение"; return }
            val f = buildFilter()
            val outBmp = if (f != null) GPUImage(this).apply { setFilter(f) }.getBitmapWithFilterApplied(bmp) ?: bmp else bmp
            val file = File(cacheDir, "camrip_legacy_${System.currentTimeMillis()}.jpg")
            FileOutputStream(file).use { outBmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 95, it) }
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, "CamRIP_Legacy_${System.currentTimeMillis()}.jpg")
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                if (Build.VERSION.SDK_INT >= 29) put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/CamRIP-Legacy")
            }
            val outUri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            if (outUri != null) {
                contentResolver.openOutputStream(outUri)?.use { os -> file.inputStream().use { it.copyTo(os) } }
                statusText.text = "Фото сохранено в галерею"
            } else {
                statusText.text = "Не удалось сохранить фото"
            }
            file.delete()
        } catch (e: Exception) {
            statusText.text = "Ошибка экспорта: ${e.message}"
        }
    }

    private fun exportVideo() {
        val p = project ?: return
        val srcUri = Uri.parse(p.clipUri)
        val startUs = (startSeek.progress.coerceAtLeast(0)).toLong() * 1000L
        val endUs = (endSeek.progress.coerceAtLeast(startSeek.progress + 1000)).toLong() * 1000L
        val outFile = File(cacheDir, "camrip_legacy_${System.currentTimeMillis()}.mp4")
        try {
            trimVideoWithMuxer(srcUri, outFile, startUs, endUs)
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, "CamRIP_Legacy_${System.currentTimeMillis()}.mp4")
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                if (Build.VERSION.SDK_INT >= 29) put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/CamRIP-Legacy")
            }
            val outUri = contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
            if (outUri != null) {
                contentResolver.openOutputStream(outUri)?.use { os -> outFile.inputStream().use { it.copyTo(os) } }
                statusText.text = "Видео сохранено в галерею (обрезка без перекодирования)"
            } else {
                statusText.text = "Не удалось сохранить видео"
            }
        } catch (e: Exception) {
            statusText.text = "Ошибка экспорта видео: ${e.message}"
        } finally {
            outFile.delete()
        }
    }

    private fun trimVideoWithMuxer(srcUri: Uri, outFile: File, startUs: Long, endUs: Long) {
        val extractor = android.media.MediaExtractor()
        extractor.setDataSource(this, srcUri, null)
        val muxer = android.media.MediaMuxer(outFile.absolutePath, android.media.MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        val trackIndexMap = HashMap<Int, Int>()
        var bufferSize = 1024 * 1024
        for (i in 0 until extractor.trackCount) {
            val format = extractor.getTrackFormat(i)
            val mime = format.getString(android.media.MediaFormat.KEY_MIME) ?: ""
            if (mime.startsWith("video/") || mime.startsWith("audio/")) {
                if (format.containsKey(android.media.MediaFormat.KEY_MAX_INPUT_SIZE)) {
                    bufferSize = maxOf(bufferSize, format.getInteger(android.media.MediaFormat.KEY_MAX_INPUT_SIZE))
                }
                extractor.selectTrack(i)
                trackIndexMap[i] = muxer.addTrack(format)
            }
        }
        if (trackIndexMap.isEmpty()) { extractor.release(); muxer.release(); throw IllegalStateException("Нет аудио/видео дорожек") }
        muxer.start()
        val buffer = java.nio.ByteBuffer.allocate(bufferSize)
        val info = android.media.MediaCodec.BufferInfo()
        extractor.seekTo(startUs, android.media.MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
        while (true) {
            info.offset = 0
            info.size = extractor.readSampleData(buffer, 0)
            if (info.size < 0) break
            val sampleTime = extractor.sampleTime
            if (sampleTime < 0) break
            if (sampleTime > endUs) break
            info.presentationTimeUs = maxOf(0L, sampleTime - startUs)
            info.flags = extractor.sampleFlags
            val trackIndex = extractor.sampleTrackIndex
            val muxTrack = trackIndexMap[trackIndex]
            if (muxTrack != null && sampleTime >= startUs) {
                muxer.writeSampleData(muxTrack, buffer, info)
            }
            extractor.advance()
        }
        muxer.stop()
        muxer.release()
        extractor.release()
    }
}
