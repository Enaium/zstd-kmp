package cn.enaium.zstd.example.android

import android.app.Activity
import android.os.Bundle
import android.util.TypedValue
import android.widget.ScrollView
import android.widget.TextView
import cn.enaium.zstd.example.demoReport

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val text = TextView(this).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding(32, 32, 32, 32)
            typeface = android.graphics.Typeface.MONOSPACE
            text = "Running zstd demos..."
        }
        setContentView(ScrollView(this).apply { addView(text) })
        Thread {
            val report = demoReport()
            runOnUiThread { text.text = report }
        }.start()
    }
}
