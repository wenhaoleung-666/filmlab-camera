package com.filmlab.camera

import android.Manifest
import android.content.ContentValues
import android.content.pm.PackageManager
import android.graphics.*
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.view.Gravity
import android.view.View
import android.widget.*
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.*
import androidx.camera.core.Camera
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

private data class Film(val id: String, val title: String, val subtitle: String, val tint: Int, val contrast: Float, val saturation: Float, val warmth: Float, val mono: Boolean = false)

class MainActivity : ComponentActivity() {
    private val films = listOf(
        Film("portra", "PORTRA 400", "柔和肤色 / 低反差", Color.rgb(205, 151, 103), .93f, .88f, .10f),
        Film("gold", "GOLD 200", "阳光金调 / 怀旧", Color.rgb(221, 164, 75), .98f, 1.12f, .24f),
        Film("fuji", "FUJI 400", "青绿 / 清透", Color.rgb(108, 151, 123), 1.00f, .91f, -.08f),
        Film("cine", "CINE 800T", "钨丝灯 / 电影夜色", Color.rgb(83, 116, 165), 1.10f, 1.18f, -.18f),
        Film("ektar", "EKTAR 100", "高饱和 / 高反差", Color.rgb(183, 90, 56), 1.13f, 1.32f, .06f),
        Film("hp5", "ILFORD HP5", "黑白银盐", Color.GRAY, 1.18f, 0f, 0f, true)
    )
    private var selectedFilm = films[0]
    private var grainAmount = 65
    private var proMode = true
    private var currentZoom = 1f
    private var camera: Camera? = null
    private var imageCapture: ImageCapture? = null
    private var cameraProvider: ProcessCameraProvider? = null
    private lateinit var previewView: PreviewView
    private lateinit var previewTint: View
    private lateinit var status: TextView
    private lateinit var executor: ExecutorService
    private lateinit var filmRow: LinearLayout
    private lateinit var grainLabel: TextView

    private val permission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startCamera() else Toast.makeText(this, "需要相机权限才能拍摄", Toast.LENGTH_LONG).show()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        executor = Executors.newSingleThreadExecutor()
        buildUi()
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) startCamera()
        else permission.launch(Manifest.permission.CAMERA)
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun text(value: String, size: Float, color: Int = CREAM, bold: Boolean = false): TextView = TextView(this).apply {
        this.text = value; textSize = size; setTextColor(color); if (bold) setTypeface(typeface, Typeface.BOLD)
    }
    private fun buildUi() {
        window.statusBarColor = BG; window.navigationBarColor = BG
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(BG); setPadding(dp(14), dp(8), dp(14), dp(8)) }
        setContentView(root)
        val header = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(5), 0, dp(10)) }
        val logo = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        logo.addView(text("FILM LAB", 21f, CREAM, true)); logo.addView(text("ANALOG FEEL  /  DIGITAL CAMERA", 9f, MUTED))
        header.addView(logo, LinearLayout.LayoutParams(0, -2, 1f)); header.addView(text("KODAK EDITION  ·  01", 10f, YELLOW, true)); root.addView(header)

        val viewFrame = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        previewView = PreviewView(this).apply { implementationMode = PreviewView.ImplementationMode.COMPATIBLE; scaleType = PreviewView.ScaleType.FILL_CENTER }
        viewFrame.addView(previewView, FrameLayout.LayoutParams(-1, -1))
        previewTint = object : View(this) { private val p = Paint(); override fun onDraw(canvas: Canvas) { super.onDraw(canvas); p.color = selectedFilm.tint; p.alpha = if (proMode) 15 else 28; canvas.drawRect(0f,0f,width.toFloat(),height.toFloat(),p); p.shader = RadialGradient(width/2f,height/2f,width*.72f,intArrayOf(Color.TRANSPARENT,0x55000000),null,Shader.TileMode.CLAMP); canvas.drawRect(0f,0f,width.toFloat(),height.toFloat(),p); p.shader=null } }
        viewFrame.addView(previewTint, FrameLayout.LayoutParams(-1, -1))
        val frame = text("FILM LAB                                      35MM  ·  ISO 400", 10f, Color.WHITE, true).apply { setPadding(dp(12),dp(12),dp(12),0); setShadowLayer(3f,1f,1f,Color.BLACK) }
        viewFrame.addView(frame, FrameLayout.LayoutParams(-1, -2, Gravity.TOP))
        status = text("READY  ·  REAR CAMERA", 10f, Color.WHITE).apply { setPadding(dp(12),0,dp(12),dp(12)); setShadowLayer(3f,1f,1f,Color.BLACK) }
        viewFrame.addView(status, FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM))
        root.addView(viewFrame, LinearLayout.LayoutParams(-1, 0, 1f).apply { weight = 1.0f; topMargin=dp(8); bottomMargin=dp(8) })

        val lensRow = LinearLayout(this).apply { gravity=Gravity.CENTER; orientation=LinearLayout.HORIZONTAL }
        listOf("0.6×  ·  14mm" to .6f, "1×  ·  35mm" to 1f, "3.7×  ·  85mm" to 3.7f).forEach { (label, zoom) ->
            val b = Button(this).apply { text=label; textSize=10f; isAllCaps=false; setTextColor(YELLOW); setBackgroundTintList(android.content.res.ColorStateList.valueOf(PANEL)); setOnClickListener { currentZoom=zoom; applyZoom(zoom); status.text="LENS PRESET  ·  $label" } }
            lensRow.addView(b, LinearLayout.LayoutParams(0,dp(42),1f).apply { setMargins(dp(3),0,dp(3),0) })
        }
        root.addView(lensRow)

        val modeRow=LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL; gravity=Gravity.CENTER_VERTICAL; setPadding(0,dp(8),0,dp(5)) }
        val modeText=text("COLOR SCIENCE",12f,CREAM,true); modeRow.addView(modeText,LinearLayout.LayoutParams(0,-2,1f))
        val modeButton=Button(this).apply { text="专业模式"; textSize=10f; isAllCaps=false; setTextColor(BG); setBackgroundTintList(android.content.res.ColorStateList.valueOf(YELLOW)); setOnClickListener { proMode=!proMode; text=if(proMode) "专业模式" else "复古模式"; previewTint.invalidate() } }
        modeRow.addView(modeButton); root.addView(modeRow)
        filmRow=LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL }
        films.forEach { film ->
            val b=TextView(this).apply { text=film.title.replace(" ","\n"); textSize=9f; gravity=Gravity.CENTER; setTextColor(if(film.id==selectedFilm.id) BG else CREAM); setPadding(dp(3),dp(8),dp(3),dp(8)); setBackgroundColor(if(film.id==selectedFilm.id) YELLOW else PANEL); setOnClickListener { selectedFilm=film; refreshFilms(); previewTint.invalidate(); status.text="FILM  ·  ${film.title}" } }
            filmRow.addView(b,LinearLayout.LayoutParams(0,dp(48),1f).apply { setMargins(dp(2),0,dp(2),0) })
        }
        root.addView(filmRow)
        val grainRow=LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL; gravity=Gravity.CENTER_VERTICAL; setPadding(0,dp(5),0,0) }
        grainLabel=text("GRAIN  65%",10f,MUTED,true); grainRow.addView(grainLabel)
        val seek=SeekBar(this).apply { max=100; progress=65; progressTintList=android.content.res.ColorStateList.valueOf(YELLOW); thumbTintList=android.content.res.ColorStateList.valueOf(YELLOW); setOnSeekBarChangeListener(object:SeekBar.OnSeekBarChangeListener{override fun onProgressChanged(s:SeekBar?,p:Int,u:Boolean){grainAmount=p;grainLabel.text="GRAIN  ${p}%"};override fun onStartTrackingTouch(s:SeekBar?){};override fun onStopTrackingTouch(s:SeekBar?){}}) }
        grainRow.addView(seek,LinearLayout.LayoutParams(0,dp(34),1f)); root.addView(grainRow)

        val actions=LinearLayout(this).apply { gravity=Gravity.CENTER; orientation=LinearLayout.HORIZONTAL; setPadding(0,dp(5),0,dp(3)) }
        val shoot=Button(this).apply { text="●   SHUTTER"; textSize=15f; isAllCaps=false; setTextColor(BG); setBackgroundTintList(android.content.res.ColorStateList.valueOf(YELLOW)); setOnClickListener { capture() } }
        actions.addView(shoot,LinearLayout.LayoutParams(0,dp(54),1f).apply { setMargins(dp(4),0,dp(4),0) })
        val flash=Button(this).apply { text="⚡"; isAllCaps=false; setTextColor(CREAM); setBackgroundTintList(android.content.res.ColorStateList.valueOf(PANEL)); setOnClickListener { val c=camera?.cameraInfo?.hasFlashUnit() ?: false; if(c) { val torch=camera?.cameraInfo?.torchState?.value==TorchState.ON; camera?.cameraControl?.enableTorch(!torch) } else Toast.makeText(this@MainActivity,"设备未开放闪光灯控制",Toast.LENGTH_SHORT).show() } }
        actions.addView(flash,LinearLayout.LayoutParams(dp(62),dp(54)).apply { setMargins(dp(4),0,dp(4),0) }); root.addView(actions)
        root.addView(text("LOCAL PROCESSING  ·  NO CLOUD UPLOAD",9f,MUTED).apply { gravity=Gravity.CENTER; setPadding(0,dp(2),0,dp(2)) })
    }

    private fun refreshFilms() {
        for (i in 0 until filmRow.childCount) { val v=filmRow.getChildAt(i) as TextView; val f=films[i]; val active=f.id==selectedFilm.id; v.setTextColor(if(active) BG else CREAM); v.setBackgroundColor(if(active) YELLOW else PANEL) }
    }

    private fun startCamera() {
        val future=ProcessCameraProvider.getInstance(this)
        future.addListener({
            cameraProvider=future.get()
            val preview=Preview.Builder().build().also { it.setSurfaceProvider(previewView.surfaceProvider) }
            imageCapture=ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY).build()
            try {
                cameraProvider?.unbindAll()
                camera=cameraProvider?.bindToLifecycle(this,CameraSelector.DEFAULT_BACK_CAMERA,preview,imageCapture)
                applyZoom(currentZoom)
                status.text="READY  ·  REAR CAMERA"
            } catch(e:Exception) { status.text="CAMERA ERROR  ·  ${e.localizedMessage}" }
        },ContextCompat.getMainExecutor(this))
    }

    private fun applyZoom(requested: Float) {
        val state = camera?.cameraInfo?.zoomState?.value ?: return
        val safe = requested.coerceIn(state.minZoomRatio, state.maxZoomRatio)
        camera?.cameraControl?.setZoomRatio(safe)
    }

    private fun capture() {
        val capture=imageCapture ?: run { Toast.makeText(this,"相机尚未就绪",Toast.LENGTH_SHORT).show(); return }
        val file=File(cacheDir,"film_${System.currentTimeMillis()}.jpg")
        status.text="PROCESSING FILM…"
        capture.takePicture(ImageCapture.OutputFileOptions.Builder(file).build(),executor,object:ImageCapture.OnImageSavedCallback {
            override fun onImageSaved(output:ImageCapture.OutputFileResults) {
                try {
                    val opts=BitmapFactory.Options().apply { inJustDecodeBounds=true }; BitmapFactory.decodeFile(file.absolutePath,opts)
                    val maxSide=3200; var sample=1; while(max(opts.outWidth,opts.outHeight)/sample>maxSide) sample*=2
                    val bitmap=BitmapFactory.decodeFile(file.absolutePath,BitmapFactory.Options().apply { inSampleSize=sample; inPreferredConfig=Bitmap.Config.ARGB_8888 }) ?: throw IllegalStateException("Image decode failed")
                    val processed=FilmProcessor.apply(bitmap,selectedFilm,grainAmount,proMode)
                    saveToGallery(processed)
                    file.delete(); bitmap.recycle(); processed.recycle()
                    runOnUiThread { status.text="SAVED  ·  FILM LAB"; Toast.makeText(this@MainActivity,"胶片照片已保存到相册",Toast.LENGTH_LONG).show() }
                } catch(e:Exception) { runOnUiThread { status.text="SAVE FAILED"; Toast.makeText(this@MainActivity,"处理失败：${e.localizedMessage}",Toast.LENGTH_LONG).show() } }
            }
            override fun onError(exception:ImageCaptureException) { runOnUiThread { status.text="CAPTURE FAILED"; Toast.makeText(this@MainActivity,exception.message,Toast.LENGTH_LONG).show() } }
        })
    }

    private fun saveToGallery(bitmap:Bitmap) {
        val name="FILMLAB_${SimpleDateFormat("yyyyMMdd_HHmmss",Locale.US).format(Date())}.jpg"
        val values=ContentValues().apply { put(MediaStore.Images.Media.DISPLAY_NAME,name); put(MediaStore.Images.Media.MIME_TYPE,"image/jpeg"); if(Build.VERSION.SDK_INT>=29) put(MediaStore.Images.Media.RELATIVE_PATH,"Pictures/FILM LAB") }
        val uri=contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,values) ?: throw IllegalStateException("Gallery insert failed")
        contentResolver.openOutputStream(uri)?.use { if(!bitmap.compress(Bitmap.CompressFormat.JPEG,94,it)) throw IllegalStateException("JPEG encode failed") }
    }

    override fun onDestroy() { super.onDestroy(); executor.shutdown(); cameraProvider?.unbindAll() }
    companion object { private val BG=0xFF171714.toInt(); private val PANEL=0xFF292923.toInt(); private val CREAM=0xFFEEE9DC.toInt(); private val MUTED=0xFF99978D.toInt(); private val YELLOW=0xFFD6B77B.toInt() }
}

private object FilmProcessor {
    fun apply(input:Bitmap, film:Film, grain:Int, pro:Boolean):Bitmap {
        val w=input.width; val h=input.height; val pixels=IntArray(w*h); input.getPixels(pixels,0,w,0,0,w,h)
        val rnd=Random(System.nanoTime()); val grainScale=if(pro) grain/100f*.10f else grain/100f*.22f
        for(i in pixels.indices) {
            val c=pixels[i]; var r=Color.red(c)/255f; var g=Color.green(c)/255f; var b=Color.blue(c)/255f
            val y=.2126f*r+.7152f*g+.0722f*b
            if(film.mono) { r=y;g=y;b=y } else {
                val sat=film.saturation; r=y+(r-y)*sat;g=y+(g-y)*sat;b=y+(b-y)*sat
                val warm=film.warmth; r+=warm*.16f; b-=warm*.13f; g+=if(film.id=="fuji") .012f else 0f
            }
            val contrast=if(pro) (film.contrast+1f)/2f else (film.contrast+1.12f)/2f
            r=(r-.5f)*contrast+.5f;g=(g-.5f)*contrast+.5f;b=(b-.5f)*contrast+.5f
            val n=(rnd.nextFloat()-.5f)*grainScale
            r=(r+n).coerceIn(0f,1f);g=(g+n).coerceIn(0f,1f);b=(b+n).coerceIn(0f,1f)
            pixels[i]=Color.rgb((r*255).toInt(),(g*255).toInt(),(b*255).toInt())
        }
        val out=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888); out.setPixels(pixels,0,w,0,0,w,h); return out
    }
}
