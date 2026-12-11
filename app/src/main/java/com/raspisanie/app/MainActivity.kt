package com.raspisanie.app

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.Icon
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.text.Editable
import android.text.InputFilter
import android.text.TextWatcher
import android.view.MotionEvent
import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import java.io.File
import java.io.FileOutputStream

class MainActivity : Activity() {
    private lateinit var hueBar: SeekBar
    private lateinit var square: ColorSquare
    private lateinit var hexEt: EditText
    private lateinit var swatch: TextView
    private lateinit var pipeIv: ImageView
    private var pipeBmp: Bitmap? = null
    private var syncing = false

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun toast(t: String) = Toast.makeText(this, t, Toast.LENGTH_SHORT).show()

    private fun label(t: String, size: Float = 15f, color: Int = 0xFFCFD6EE.toInt()): TextView {
        val v = TextView(this)
        v.text = t
        v.textSize = size
        v.setTextColor(color)
        v.setPadding(0, dp(14), 0, dp(6))
        return v
    }

    private fun button(t: String, onClick: () -> Unit): Button {
        val b = Button(this)
        b.text = t
        b.setOnClickListener { onClick() }
        return b
    }

    private fun seek(max: Int, value: Int, onChange: (Int) -> Unit): SeekBar {
        val s = SeekBar(this)
        s.max = max
        s.progress = value
        s.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) { if (fromUser) onChange(p) }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })
        return s
    }

    private fun pick(code: Int) {
        val i = Intent(Intent.ACTION_GET_CONTENT)
        i.type = "image/*"
        startActivityForResult(i, code)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setPadding(dp(16), dp(28), dp(16), dp(32))

        root.addView(label("Виджет расписания", 26f, Color.WHITE))
        root.addView(label("Чтобы добавить виджет: долгое нажатие на главном экране, затем «Виджеты» и «Расписание».", 14f))

        // ---- внешний вид ----
        root.addView(label("Внешний вид", 20f, Color.WHITE))
        root.addView(button("Выбрать фото на фон") { pick(10) })
        root.addView(button("Убрать фото") {
            File(filesDir, "bg.jpg").delete()
            WidgetUi.update(this)
        })
        root.addView(label("Прозрачность фона (правее — фото ярче)"))
        root.addView(seek(100, Store.tr(this)) { p ->
            Store.setTr(this, p)
            WidgetUi.update(this)
        })
        root.addView(label("Цвет текста"))
        swatch = TextView(this)
        swatch.text = "Алгебра  Aa"
        swatch.textSize = 24f
        swatch.setBackgroundColor(0xFF141B30.toInt())
        swatch.setPadding(dp(16), dp(12), dp(16), dp(12))
        root.addView(swatch)

        square = ColorSquare(this)
        val sqLp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(180))
        sqLp.topMargin = dp(10)
        root.addView(square, sqLp)
        square.onPick = { s, v ->
            applyColor(Color.HSVToColor(floatArrayOf(hueBar.progress.toFloat(), s, v)))
        }

        hueBar = seek(360, 0) { p ->
            applyColor(Color.HSVToColor(floatArrayOf(p.toFloat(), square.sat, square.v)))
        }
        hueBar.background = GradientDrawable(
            GradientDrawable.Orientation.LEFT_RIGHT,
            intArrayOf(0xFFFF0000.toInt(), 0xFFFFFF00.toInt(), 0xFF00FF00.toInt(), 0xFF00FFFF.toInt(), 0xFF0000FF.toInt(), 0xFFFF00FF.toInt(), 0xFFFF0000.toInt())
        )
        root.addView(hueBar)

        hexEt = EditText(this)
        hexEt.hint = "#RRGGBB или #AARRGGBB"
        hexEt.setTextColor(Color.WHITE)
        hexEt.setHintTextColor(0xFF8B96B8.toInt())
        hexEt.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
        hexEt.filters = arrayOf(InputFilter.LengthFilter(9))
        hexEt.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(e: Editable?) {
                if (syncing) return
                val t = e.toString().trim()
                if ((t.length == 7 || t.length == 9) && t.startsWith("#")) {
                    try {
                        applyColor(Color.parseColor(t), true, false)
                    } catch (ex: IllegalArgumentException) {
                    }
                }
            }
            override fun beforeTextChanged(t: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(t: CharSequence?, a: Int, b: Int, c: Int) {}
        })
        root.addView(hexEt)

        root.addView(button("✎ Взять цвет с фона виджета") {
            val f = File(filesDir, "bg.jpg")
            val b = if (f.exists()) BitmapFactory.decodeFile(f.path) else null
            if (b == null) toast("Сначала выбери фото на фон") else showPipe(b)
        })
        root.addView(button("✎ Взять цвет с другой картинки") { pick(12) })
        root.addView(label("Для цвета с обоев выбери скриншот обоев или любую картинку. Потом нажимай на картинку пальцем.", 13f))
        pipeIv = ImageView(this)
        pipeIv.visibility = View.GONE
        pipeIv.scaleType = ImageView.ScaleType.FIT_CENTER
        pipeIv.setOnTouchListener { _, e ->
            val b = pipeBmp
            if (b != null && (e.action == MotionEvent.ACTION_DOWN || e.action == MotionEvent.ACTION_MOVE)) {
                val inv = Matrix()
                if (pipeIv.imageMatrix.invert(inv)) {
                    val pts = floatArrayOf(e.x, e.y)
                    inv.mapPoints(pts)
                    val x = pts[0].toInt()
                    val y = pts[1].toInt()
                    if (x in 0 until b.width && y in 0 until b.height) {
                        applyColor(b.getPixel(x, y) or 0xFF000000.toInt())
                    }
                }
                pipeIv.parent.requestDisallowInterceptTouchEvent(true)
            }
            true
        }
        root.addView(pipeIv, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(260)))
        root.addView(button("Сбросить цвет") {
            Store.setColor(this, 0)
            WidgetUi.update(this)
            toast("Цвет сброшен")
        })
        applyColor(if (Store.color(this) != 0) Store.color(this) else 0xFFFFFFFF.toInt(), false, true)

        root.addView(label("Иконка приложения"))
        root.addView(button("Сделать иконку из фото") { pick(11) })
        root.addView(label("Android не даёт поменять иконку самого приложения, поэтому на главный экран добавится ярлык с твоей фотографией. Старую иконку можно убрать с экрана.", 13f))

        // ---- расписание ----
        root.addView(label("Расписание", 20f, Color.WHITE))
        root.addView(label("Одна строка — один урок: время, название, кабинет. Например: 08:30-09:10 Алгебра 201. Суббота и воскресенье всегда выходные.", 14f))
        val fields = Array(5) { d ->
            val e = EditText(this)
            e.setText(Store.text(this, d))
            e.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            e.minLines = 5
            e.gravity = Gravity.TOP or Gravity.START
            e.setTextColor(Color.WHITE)
            e
        }
        for (d in 0..4) {
            root.addView(label(Store.DAYS[d], 17f, Color.WHITE))
            root.addView(fields[d])
        }

        // ---- уведомления ----
        root.addView(label("Напоминание", 20f, Color.WHITE))
        root.addView(label("За сколько минут до урока напомнить (0 — выключить)", 14f))
        val rem = EditText(this)
        rem.inputType = InputType.TYPE_CLASS_NUMBER
        rem.setText(Store.remind(this).toString())
        rem.setTextColor(Color.WHITE)
        root.addView(rem)

        root.addView(button("Сохранить расписание и напоминание") {
            for (d in 0..4) Store.setText(this, d, fields[d].text.toString())
            Store.setRemind(this, (rem.text.toString().toIntOrNull() ?: 2).coerceIn(0, 60))
            Planner.refresh(this)
            toast("Сохранено")
        })
        root.addView(button("Разрешить уведомления") {
            if (Build.VERSION.SDK_INT >= 33) {
                requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
            } else {
                toast("Уведомления уже разрешены")
            }
        })
        root.addView(button("Проверить уведомление") {
            val l = Store.lessons(this, 0).firstOrNull()
            val m = Store.remind(this)
            Notifier.show(this, l?.name ?: "Алгебра", l?.room ?: "201", if (m > 0) m else 2)
        })
        root.addView(label("Если напоминания не приходят, в настройках телефона разреши приложению работать в фоне без ограничений батареи.", 13f))

        val scroll = ScrollView(this)
        scroll.setBackgroundColor(0xFF0B1020.toInt())
        scroll.isFillViewport = true
        scroll.addView(root)
        setContentView(scroll)

        Planner.refresh(this)
    }

    private fun hexOf(c: Int): String =
        if (Color.alpha(c) == 255) String.format("#%06X", c and 0xFFFFFF) else String.format("#%08X", c)

    private fun applyColor(col: Int, save: Boolean = true, setHex: Boolean = true) {
        val hsv = FloatArray(3)
        Color.colorToHSV(col, hsv)
        syncing = true
        square.hue = hsv[0]
        square.sat = hsv[1]
        square.v = hsv[2]
        square.invalidate()
        hueBar.progress = hsv[0].toInt()
        if (setHex) hexEt.setText(hexOf(col))
        swatch.setTextColor(col)
        syncing = false
        if (save) {
            Store.setColor(this, col)
            WidgetUi.update(this)
        }
    }

    private fun showPipe(b: Bitmap) {
        pipeBmp = b
        pipeIv.setImageBitmap(b)
        pipeIv.visibility = View.VISIBLE
    }

    override fun onActivityResult(req: Int, res: Int, data: Intent?) {
        super.onActivityResult(req, res, data)
        val uri = data?.data
        if (res != RESULT_OK || uri == null) return
        val bmp = load(uri, if (req == 10) 800 else if (req == 11) 400 else 900)
        if (bmp == null) {
            toast("Не получилось открыть фото")
            return
        }
        if (req == 10) {
            FileOutputStream(File(filesDir, "bg.jpg")).use { bmp.compress(Bitmap.CompressFormat.JPEG, 85, it) }
            WidgetUi.update(this)
            toast("Фон поставлен")
        } else if (req == 11) {
            pinIcon(bmp)
        } else {
            showPipe(bmp)
        }
    }

    private fun load(uri: Uri, max: Int): Bitmap? {
        try {
            val o = BitmapFactory.Options()
            o.inJustDecodeBounds = true
            contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o) }
            var s = 1
            while (maxOf(o.outWidth, o.outHeight) / s > max * 2) s *= 2
            val o2 = BitmapFactory.Options()
            o2.inSampleSize = s
            val b = contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o2) } ?: return null
            val ori = contentResolver.openInputStream(uri)?.use {
                ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)
            } ?: 1
            val deg = when (ori) {
                6 -> 90
                3 -> 180
                8 -> 270
                else -> 0
            }
            val k = max.toFloat() / maxOf(b.width, b.height)
            val m = Matrix()
            if (k < 1f) m.postScale(k, k)
            m.postRotate(deg.toFloat())
            return Bitmap.createBitmap(b, 0, 0, b.width, b.height, m, true)
        } catch (e: Exception) {
            return null
        }
    }

    private fun pinIcon(src: Bitmap) {
        val size = 192
        val side = minOf(src.width, src.height)
        val sq = Bitmap.createBitmap(src, (src.width - side) / 2, (src.height - side) / 2, side, side)
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val cv = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        cv.drawCircle(size / 2f, size / 2f, size / 2f, paint)
        paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        cv.drawBitmap(Bitmap.createScaledBitmap(sq, size, size, true), 0f, 0f, paint)
        val sm = getSystemService(ShortcutManager::class.java)
        if (sm != null && sm.isRequestPinShortcutSupported) {
            val info = ShortcutInfo.Builder(this, "app")
                .setShortLabel("Расписание")
                .setIcon(Icon.createWithBitmap(out))
                .setIntent(Intent(this, MainActivity::class.java).setAction(Intent.ACTION_MAIN))
                .build()
            sm.requestPinShortcut(info, null)
        } else {
            toast("Этот телефон не умеет добавлять ярлыки")
        }
    }
}
