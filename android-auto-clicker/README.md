# Tap Clicker (Android)

Auto clicker para sa Android, kagaya ng mga nasa Play Store: may **floating panel** na nakapatong sa laro, at mga **target** na ikaw ang naglalagay sa puwesto at nagtatakda ng oras.

## Paano gumagana

| Button | Gawa |
|--------|------|
| ⠿ | Hilahin para ilipat ang panel |
| ▶ / ■ | Simulan / ihinto ang pag-tap. Ang maliit na numero sa ilalim ay ang kabuuang bilang ng tap |
| ＋ | Magdagdag ng target (pulang bilog na may numero). Hilahin ito sa puwestong ita-tap |
| － | Burahin ang huling target |
| ⚙ | Kailan titigil: tuloy-tuloy, ilang tap, o ilang minuto. Puwede ring itakda ang oras ng lahat ng target nang sabay |
| ✕ | Isara ang panel |

- **I-tap ang isang target** para itakda ang sarili nitong:
  - **Pindutin bawat**: gaano kadalas, sa ms, segundo o minuto. Makikita ito sa ilalim ng numero ng bilog, hal. `5m`.
  - **Tagal ng pindot (ms)**: taasan ito, hal. 800, para sa long-press
  - **Para sa skill na may casting time:**
    - **Ilang beses pipindutin**: hal. 3, para siguradong pumasok ang skill. Sunud-sunod ang mga pindot at walang sisingit na ibang target. Makikita ito sa bilog, hal. `5m×3`.
    - **Pagitan ng bawat pindot (segundo)**: hal. 0.3
    - **Casting time (segundo)**: pagkatapos ng huling pindot, hihinto muna ang lahat ng ibang target para hindi maputol ang cast. 0 = wala.
- **May sariling oras ang bawat target.** Halimbawa:
  - #1 bawat 1 segundo: pindot nang pindot
  - #2 bawat 5 minuto
  - #3 bawat 4 na minuto

  Tuloy-tuloy si #1. Kapag oras na ni #2 o #3, sisingit sila nang isang tap, tapos tuloy ulit si #1. Hindi naghihintayan ang mga target.
- Pagka-start, isang beses munang pipindutin ang lahat, at nauuna ang pinakamadalang.
- Kapag sabay na umabot sa oras ang dalawang target, ang mas madalang ang mauuna.
- Kapag na-cancel ng Android ang isang tap (hal. nahawakan mo ang screen), uulitin ito pagkalipas ng 0.1 segundo.
- Hihinto ang ■ sa unang dampi pa lang ng daliri.
- Habang tumatakbo, lumalabo ang mga bilog at lumulusot ang tap sa laro sa ilalim nito.
- Naaalala ang puwesto at settings kahit isara ang app.

## I-install sa phone

1. Kopyahin ang `app-debug.apk` sa phone at buksan ito. Payagan ang "Install unknown apps" kapag hiningi.
2. Buksan ang **Tap Clicker**, at pindutin ang **"1. I-on sa Accessibility settings"**. Hanapin ang Tap Clicker at i-on.
   - Kung naka-gray ang switch (Android 13+): *Settings → Apps → Tap Clicker → ⋮ → Allow restricted settings*, tapos subukan ulit.
3. Bumalik sa app at pindutin ang **"2. Ipakita ang floating panel"**. Lilipat ka sa home screen, buksan ang laro.

Kailangan ang Android 8.0 o mas bago. Ang Accessibility Service ang paraan ng Android para makapag-tap ang isang app sa ibang app. Hindi nito binabasa ang laman ng screen.

## I-build mula sa source

Kailangan ang JDK 17 at Android SDK (o buksan lang sa Android Studio).

```bash
cd android-auto-clicker
./gradlew assembleDebug        # APK: app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest    # unit tests
```

## Mga file

- `ClickerService.kt`: floating panel, mga target, editor, at ang mismong pag-tap (`dispatchGesture`)
- `SequenceRunner.kt`: sariling oras ng bawat target, kung sino ang susunod, at kailan titigil
- `Model.kt`: mga target at settings, at kung paano sine-save
- `MainActivity.kt`: setup screen

## Paalala

- May mga online game na may anti-cheat at nagba-ban ng auto clicker. Basahin muna ang rules ng laro.
- Huwag ilagay ang target sa ilalim mismo ng floating panel, dahil ang panel ang matatamaan ng tap.
