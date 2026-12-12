package app.tapclicker

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class MainActivity : Activity() {

    private lateinit var status: TextView
    private lateinit var enableButton: Button
    private lateinit var panelButton: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = (20 * resources.displayMetrics.density).toInt()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad * 2, pad, pad)
        }
        root.addView(TextView(this).apply {
            text = getString(R.string.app_name)
            textSize = 26f
            setTypeface(typeface, Typeface.BOLD)
        })
        status = TextView(this).apply { textSize = 16f; setPadding(0, pad, 0, pad) }
        root.addView(status)

        enableButton = Button(this).apply {
            text = "1. I-on sa Accessibility settings"
            setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        }
        panelButton = Button(this).apply {
            text = "2. Ipakita ang floating panel"
            setOnClickListener {
                ClickerService.instance?.let {
                    it.showPanel()
                    moveTaskToBack(true) // go back to the game
                }
            }
        }
        root.addView(enableButton)
        root.addView(panelButton)

        root.addView(TextView(this).apply {
            textSize = 15f
            setPadding(0, pad, 0, 0)
            text = """
                Paano gamitin:
                • ＋  magdagdag ng target. Hilahin ang bilog sa puwestong ita-tap.
                • I-tap ang bilog para itakda kung gaano kadalas ito pipindutin
                  (hal. bawat 1 segundo, o bawat 5 minuto) at tagal ng pindot.
                • ▶  simulan. May sariling oras ang bawat target: kapag oras na ng
                  isa, sisingit siya, tapos tuloy ulit ang iba.  ■  ihinto.
                • Para sa skill: sa settings ng target, itakda kung ilang beses
                  pipindutin at ang casting time (hihinto muna ang iba).
                • ⚙  kailan titigil (tuloy-tuloy, ilang tap, o ilang minuto).
                • ⠿  hilahin para ilipat ang panel.  ✕  isara.

                Kung naka-gray ang switch sa Accessibility (Android 13+): pumunta sa
                App info → ⋮ → "Allow restricted settings", tapos subukan ulit.

                Paalala: may mga online game na nagba-ban ng auto clicker. Basahin muna
                ang rules ng laro.
            """.trimIndent()
        })
        setContentView(ScrollView(this).apply { addView(root) })
    }

    override fun onResume() {
        super.onResume()
        val on = ClickerService.instance != null
        status.text = if (on) "✅ Naka-on ang serbisyo" else "⚠️ Naka-off pa. I-on ang \"Tap Clicker\" sa Accessibility."
        status.setTextColor(if (on) Color.parseColor("#2E7D32") else Color.parseColor("#E65100"))
        status.gravity = Gravity.START
        enableButton.isEnabled = !on
        panelButton.isEnabled = on
    }
}
