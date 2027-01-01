package com.phonequest.vr

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.*
import android.os.Bundle
import android.view.View
import android.widget.FrameLayout
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarker
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.hypot

class MainActivity : AppCompatActivity() {
    private val executor = Executors.newSingleThreadExecutor()
    private val frame = AtomicReference<Bitmap?>()
    private val pinch = AtomicReference(false)
    private var landmarker: HandLandmarker? = null
    private lateinit var display: StereoView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.decorView.systemUiVisibility = (View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY)
        display = StereoView()
        setContentView(FrameLayout(this).apply { addView(display) })
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) startCamera()
        else ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.CAMERA), 7)
        try {
            val base = BaseOptions.builder().setModelAssetPath("hand_landmarker.task").build()
            landmarker = HandLandmarker.createFromOptions(this, HandLandmarker.HandLandmarkerOptions.builder()
                .setBaseOptions(base).setRunningMode(RunningMode.IMAGE).setNumHands(1).build())
        } catch (e: Exception) { Toast.makeText(this, "Hand tracking model unavailable", Toast.LENGTH_LONG).show() }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, results)
        if (requestCode == 7 && results.firstOrNull() == PackageManager.PERMISSION_GRANTED) startCamera()
        else Toast.makeText(this, "Camera permission is needed for VR view", Toast.LENGTH_LONG).show()
    }

    private fun startCamera() {
        val providerFuture = ProcessCameraProvider.getInstance(this)
        providerFuture.addListener({
            val provider = providerFuture.get()
            val analysis = ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888).build()
            analysis.setAnalyzer(executor) { image ->
                try {
                    val bmp = image.toBitmap()
                    val rotated = rotate(bmp, image.imageInfo.rotationDegrees)
                    frame.set(rotated)
                    landmarker?.let { detector ->
                        val result = detector.detect(BitmapImageBuilder(rotated).build())
                        val hand = result.landmarks().firstOrNull()
                        if (hand != null && hand.size > 8) {
                            val a = hand[4]; val b = hand[8]
                            val d = hypot((a.x()-b.x()).toDouble(), (a.y()-b.y()).toDouble())
                            pinch.set(d < 0.055)
                        } else pinch.set(false)
                    }
                    display.postInvalidate()
                } catch (_: Exception) { }
                finally { image.close() }
            }
            provider.unbindAll()
            provider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, analysis)
        }, ContextCompat.getMainExecutor(this))
    }

    private fun ImageProxy.toBitmap(): Bitmap {
        val plane = planes[0]
        val buffer = plane.buffer
        buffer.rewind()
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        bmp.copyPixelsFromBuffer(buffer)
        return bmp
    }
    private fun rotate(src: Bitmap, degrees: Int): Bitmap {
        if (degrees == 0) return src
        val matrix = Matrix().apply { postRotate(degrees.toFloat()) }
        return Bitmap.createBitmap(src, 0, 0, src.width, src.height, matrix, true)
    }

    override fun onDestroy() { super.onDestroy(); executor.shutdown(); landmarker?.close() }

    inner class StereoView : View(this@MainActivity) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 32f; typeface = Typeface.DEFAULT_BOLD }
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            canvas.drawColor(Color.BLACK)
            val bmp = frame.get()
            if (bmp != null) {
                val half = width / 2f
                val src = Rect(0, 0, bmp.width, bmp.height)
                val dstL = fit(bmp, RectF(0f, 0f, half, height.toFloat()))
                val dstR = fit(bmp, RectF(half, 0f, width.toFloat(), height.toFloat()))
                canvas.save(); canvas.clipRect(0f, 0f, half, height.toFloat()); canvas.drawBitmap(bmp, src, dstL, paint); canvas.restore()
                canvas.save(); canvas.clipRect(half, 0f, width.toFloat(), height.toFloat()); canvas.drawBitmap(bmp, src, dstR, paint); canvas.restore()
            } else {
                canvas.drawText("Starting rear camera…", 40f, height/2f, textPaint)
            }
            val isPinch = pinch.get()
            paint.color = if (isPinch) Color.GREEN else Color.WHITE
            paint.style = Paint.Style.STROKE; paint.strokeWidth = 5f
            canvas.drawCircle(width*0.5f, height*0.5f, 32f, paint)
            paint.style = Paint.Style.FILL
            textPaint.textSize = 25f
            canvas.drawText(if (isPinch) "PINCH DETECTED" else "THUMB + INDEX PINCH TO SELECT", 24f, height-28f, textPaint)
            canvas.drawLine(width/2f, 0f, width/2f, height.toFloat(), paint)
        }
        private fun fit(bitmap: Bitmap, bounds: RectF): RectF {
            val scale = minOf(bounds.width()/bitmap.width, bounds.height()/bitmap.height)
            val w=bitmap.width*scale; val h=bitmap.height*scale
            return RectF(bounds.centerX()-w/2, bounds.centerY()-h/2, bounds.centerX()+w/2, bounds.centerY()+h/2)
        }
    }
}
