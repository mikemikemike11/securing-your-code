# Tap Clicker (Android)

Auto clicker para sa Android, kagaya ng mga nasa Play Store: may **floating panel** na nakapatong sa laro, at mga **target** na ikaw ang naglalagay sa puwesto at nagtatakda ng oras.

## Paano gumagana

| Button | Gawa |
|--------|------|
| ⠿ | Hilahin para ilipat ang panel |
| ▶ / ■ | Simulan / ihinto ang pag-tap. Ang maliit na numero sa ilalim ay ang kasalukuyang ikot |
| ＋ | Magdagdag ng target (pulang bilog na may numero). Hilahin ito sa puwestong ita-tap |
| － | Burahin ang huling target |
| ⚙ | Kailan titigil: tuloy-tuloy, ilang ikot, o ilang minuto. Puwede ring itakda ang hintay ng lahat ng target nang sabay |
| ✕ | Isara ang panel |

- **I-tap ang isang target** para itakda ang sarili nitong:
  - **Hintay (ms)**: ilang millisecond bago lumipat sa susunod na target
  - **Tagal ng pindot (ms)**: taasan ito, hal. 800, para sa long-press
- Sunud-sunod ang pag-tap: 1 → 2 → 3 → balik sa 1. Isang ikot ang isang buong pasada sa lahat.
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
- `SequenceRunner.kt`: pagkakasunod-sunod at timing ng mga tap, at kailan titigil
- `Model.kt`: mga target at settings, at kung paano sine-save
- `MainActivity.kt`: setup screen

## Paalala

- May mga online game na may anti-cheat at nagba-ban ng auto clicker. Basahin muna ang rules ng laro.
- Huwag ilagay ang target sa ilalim mismo ng floating panel, dahil ang panel ang matatamaan ng tap.
