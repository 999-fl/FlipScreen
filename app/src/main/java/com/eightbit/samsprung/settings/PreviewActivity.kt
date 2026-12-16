package com.eightbit.samsprung.settings

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.eightbit.samsprung.R
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * A local, interactive mock-up of the cover launcher. Changes are written to
 * the same preferences used by the launcher, so the preview responds instantly.
 */
class PreviewActivity : AppCompatActivity() {
    private val prefs by lazy { getSharedPreferences(Preferences.prefsValue, MODE_PRIVATE) }
    private lateinit var preview: CoverPreviewView
    private lateinit var columnsLabel: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(18), dp(20), dp(20))
            setBackgroundColor(if (isDark()) Color.rgb(15, 17, 22) else Color.rgb(245, 246, 250))
        }
        root.addView(TextView(this).apply {
            text = "Cover screen preview"
            textSize = 24f
            setTextColor(if (isDark()) Color.WHITE else Color.rgb(25, 28, 35))
            setPadding(0, 0, 0, dp(4))
        })
        root.addView(TextView(this).apply {
            text = "Changes appear here immediately and are saved to your launcher settings."
            textSize = 13f
            setTextColor(if (isDark()) 0xFFB8BEC9.toInt() else 0xFF626B78.toInt())
        })
        preview = CoverPreviewView()
        val previewFrame = LinearLayout(this).apply {
            gravity = android.view.Gravity.CENTER
            setPadding(0, dp(18), 0, dp(18))
            addView(preview, LinearLayout.LayoutParams(dp(220), dp(300)))
        }
        root.addView(previewFrame)
        columnsLabel = TextView(this).apply {
            textSize = 15f
            setTextColor(if (isDark()) Color.WHITE else Color.DKGRAY)
        }
        root.addView(columnsLabel)
        root.addView(SeekBar(this).apply {
            max = 4
            progress = (prefs.getInt(Preferences.prefLength, 4) - 2).coerceIn(0, 4)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, value: Int, fromUser: Boolean) {
                    if (fromUser) {
                        val count = value + 2
                        prefs.edit().putInt(Preferences.prefLength, count).apply()
                        updatePreview()
                    }
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
                override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
            })
        })
        root.addView(TextView(this).apply {
            text = "Accent colour"
            textSize = 15f
            setTextColor(if (isDark()) Color.WHITE else Color.DKGRAY)
            setPadding(0, dp(12), 0, 0)
        })
        root.addView(SeekBar(this).apply {
            max = 360
            progress = run {
                val hsv = FloatArray(3)
                Color.colorToHSV(prefs.getInt(Preferences.prefColors, Color.WHITE), hsv)
                hsv[0].toInt()
            }
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, value: Int, fromUser: Boolean) {
                    if (fromUser) {
                        val hsv = floatArrayOf(value.toFloat(), 0.72f, 0.95f)
                        prefs.edit().putInt(Preferences.prefColors, Color.HSVToColor(hsv)).apply()
                        updatePreview()
                    }
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
                override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
            })
        })
        root.addView(android.widget.Button(this).apply {
            text = "Toggle light / dark preview"
            setOnClickListener {
                val next = if (isDark()) 2 else 1
                prefs.edit().putInt(Preferences.prefThemes, next).apply()
                recreate()
            }
        })
        setContentView(root)
        updatePreview()
    }

    private fun updatePreview() {
        val count = prefs.getInt(Preferences.prefLength, 4).coerceIn(2, 6)
        columnsLabel.text = "Apps per row: $count"
        preview.invalidate()
    }

    private fun isDark() = prefs.getInt(Preferences.prefThemes, 0) != 2
    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    private inner class CoverPreviewView : View(this@PreviewActivity) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val apps by lazy {
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            packageManager.queryIntentActivities(intent, 0)
                .sortedBy { it.loadLabel(packageManager).toString().lowercase(Locale.ROOT) }
                .take(18)
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val dark = isDark()
            val accent = prefs.getInt(Preferences.prefColors, Color.rgb(90, 145, 255))
            val bg = if (dark) Color.rgb(20, 23, 30) else Color.rgb(250, 250, 252)
            val fg = if (dark) Color.WHITE else Color.rgb(35, 39, 48)
            val muted = if (dark) 0xFF9AA3B2.toInt() else 0xFF687181.toInt()
            val w = width.toFloat()
            val h = height.toFloat()
            paint.color = Color.rgb(5, 6, 9)
            canvas.drawRoundRect(RectF(0f, 0f, w, h), 28f, 28f, paint)
            val inset = dp(7).toFloat()
            paint.color = bg
            canvas.drawRoundRect(RectF(inset, inset, w-inset, h-inset), 23f, 23f, paint)
            paint.color = fg
            paint.textSize = dp(13).toFloat()
            canvas.drawText(SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date()), inset+dp(12), inset+dp(24), paint)
            paint.color = muted
            paint.textSize = dp(8).toFloat()
            canvas.drawText("Cover screen", inset+dp(12), inset+dp(40), paint)
            paint.color = accent
            canvas.drawRoundRect(RectF(inset+dp(12), inset+dp(50), w-inset-dp(12), inset+dp(54)), 4f, 4f, paint)

            val columns = prefs.getInt(Preferences.prefLength, 4).coerceIn(2, 6)
            val rows = 3
            val left = inset + dp(12)
            val right = w - inset - dp(12)
            val top = inset + dp(72)
            val cellW = (right-left) / columns
            val cellH = (h-inset-dp(22)-top) / rows
            val sampleApps = apps
            for (index in 0 until minOf(columns*rows, sampleApps.size)) {
                val row = index / columns
                val col = index % columns
                val cx = left + cellW*(col+0.5f)
                val cy = top + cellH*(row+0.5f)
                val iconSize = minOf(cellW*0.56f, dp(29).toFloat())
                val icon: Drawable = sampleApps[index].loadIcon(packageManager)
                val bounds = android.graphics.Rect(
                    (cx-iconSize/2).toInt(), (cy-iconSize/2-dp(4)).toInt(),
                    (cx+iconSize/2).toInt(), (cy+iconSize/2-dp(4)).toInt()
                )
                icon.bounds = bounds
                icon.draw(canvas)
                paint.color = fg
                paint.textSize = dp(7).toFloat()
                paint.textAlign = Paint.Align.CENTER
                val label = sampleApps[index].loadLabel(packageManager).toString()
                canvas.drawText(if (label.length > 10) label.take(9)+"…" else label, cx, cy+iconSize/2+dp(7), paint)
                paint.textAlign = Paint.Align.LEFT
            }
        }
    }
}