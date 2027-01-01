package com.phonequest.vr
import android.Manifest
import android.content.pm.PackageManager
import android.graphics.*
import android.os.Bundle
import android.view.View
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
class MainActivity:AppCompatActivity(){
 private val worker=Executors.newSingleThreadExecutor(); private val image=AtomicReference<Bitmap?>(); private val pinched=AtomicReference(false)
 private var hands:HandLandmarker?=null; private lateinit var screen:StereoView
 override fun onCreate(savedInstanceState:Bundle?){super.onCreate(savedInstanceState)
 window.decorView.systemUiVisibility=5894 or 1024 or 512 or 4096
 screen=StereoView(); setContentView(screen)
 try { hands=HandLandmarker.createFromOptions(this,HandLandmarker.HandLandmarkerOptions.builder().setBaseOptions(BaseOptions.builder().setModelAssetPath("hand_landmarker.task").build()).setRunningMode(RunningMode.IMAGE).setNumHands(1).build()) } catch(e:Exception){Toast.makeText(this,"Hand model not ready",Toast.LENGTH_LONG).show()}
 if(ContextCompat.checkSelfPermission(this,Manifest.permission.CAMERA)==PackageManager.PERMISSION_GRANTED) camera() else ActivityCompat.requestPermissions(this,arrayOf(Manifest.permission.CAMERA),9)
 }
 override fun onRequestPermissionsResult(r:Int,p:Array<out String>,g:IntArray){super.onRequestPermissionsResult(r,p,g);if(r==9&&g.firstOrNull()==PackageManager.PERMISSION_GRANTED)camera()}
 private fun camera(){val f=ProcessCameraProvider.getInstance(this);f.addListener({val provider=f.get();val a=ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888).build()
 a.setAnalyzer(worker){proxy->try{val buf=proxy.planes[0].buffer;buf.rewind();val bmp=Bitmap.createBitmap(proxy.width,proxy.height,Bitmap.Config.ARGB_8888);bmp.copyPixelsFromBuffer(buf);val m=Matrix().apply{postRotate(proxy.imageInfo.rotationDegrees.toFloat())};val b=Bitmap.createBitmap(bmp,0,0,bmp.width,bmp.height,m,true);image.set(b)
 hands?.let{val lm=it.detect(BitmapImageBuilder(b).build()).landmarks().firstOrNull();pinched.set(lm!=null&&lm.size>8&&hypot((lm[4].x()-lm[8].x()).toDouble(),(lm[4].y()-lm[8].y()).toDouble())<0.055)}
 screen.postInvalidate()}catch(_:Exception){}finally{proxy.close()}}
 provider.unbindAll();provider.bindToLifecycle(this,CameraSelector.DEFAULT_BACK_CAMERA,a)},ContextCompat.getMainExecutor(this))}
 override fun onDestroy(){super.onDestroy();worker.shutdown();hands?.close()}
 inner class StereoView:View(this@MainActivity){private val p=Paint(3);private val t=Paint(3).apply{color=Color.WHITE;textSize=27f;typeface=Typeface.DEFAULT_BOLD}
 override fun onDraw(c:Canvas){super.onDraw(c);c.drawColor(Color.BLACK);val b=image.get();if(b!=null){val s=Rect(0,0,b.width,b.height);for(i in 0..1){val l=i*width/2f;val r=(i+1)*width/2f;val scale=minOf((r-l)/b.width,height.toFloat()/b.height);val w=b.width*scale;val h=b.height*scale;c.save();c.clipRect(l,0f,r,height.toFloat());c.drawBitmap(b,s,RectF((l+r-w)/2,(height-h)/2,(l+r+w)/2,(height+h)/2),p);c.restore()}}else c.drawText("Starting rear camera…",30f,height/2f,t)
 p.color=if(pinched.get())Color.GREEN else Color.WHITE;p.style=Paint.Style.STROKE;p.strokeWidth=5f;c.drawCircle(width/2f,height/2f,35f,p);p.style=Paint.Style.FILL;c.drawLine(width/2f,0f,width/2f,height.toFloat(),p);c.drawText(if(pinched.get())"PINCH DETECTED" else "THUMB + INDEX: PINCH",24f,height-28f,t)}
 }
}