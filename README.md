# Big Rig Outrun

A low-poly highway pursuit game for Android, written in Kotlin with a custom
Canvas renderer. Drive a heavy American rig through six counties, outrun the
police, and reach the State Line gate.

This is a complete Android Studio / Gradle project. The game uses no game
engine and no third-party libraries.

## Download

- Ready-to-install debug APK (Android 7.0 and newer):
  [`artifacts/BigRigOutrun-v2.0-debug.apk`](artifacts/BigRigOutrun-v2.0-debug.apk)
- Source ZIP: use the green **Code** button on the GitHub repository page,
  then choose **Download ZIP**.

To install the APK, copy it to your Android device, open it, and allow install
from this source when Android asks.

## What changed in version 2.0

The old version drew a flat, boxy world. Version 2.0 keeps the low-poly look
but applies the things that make low-poly games look good:

- **One light direction for the whole scene.** Every face is shaded by a warm
  sun and a cool sky fill. Car paint, chrome and glass also get highlights.
- **Clear silhouettes.** The rig, police cars, trees, houses and roadside
  props are built from stronger shapes with layered details and real shadows.
- **Atmosphere that matches the horizon.** Fog, haze and water reflections use
  the sky colour. The sky, sunlight and fog change through the six counties:
  morning town, bright highway, golden farmland, sunset bridge, dusk town and
  night forest.
- **A limited, consistent palette.** Most surfaces use flat colour and light
  instead of noisy textures. Lane wear, asphalt patches, field strips and
  grain add small breaks without hiding the road.
- **Clear road language.** Fresh lane paint, raised reflectors, shoulder rumble
  strips, guard rails and a lit headlight pool make speed and position easy to
  read.
- **Night and weather cues.** Headlights and tail lamps glow, town windows and
  the gas station light up, and the bridge has a sun path on the water.
- **A cleaner display.** The grip, boost, damage, speed, wanted level and
  county progress are shown in one compact display.

The game is still a 2D Canvas game. It does not use a 3D engine, photo textures
or real-time ray tracing. The goal is a sharper, more believable low-poly look.

## Controls

- **LEFT / RIGHT:** steer the rig.
- **GAS:** accelerate.
- **BRAKE:** slow down.
- **BOOST:** use the boost tank for extra speed and ramming power.
- **HONK:** sound the horn.
- **LIGHT:** switch the headlights.
- **FIX:** repair damage and blown tires. You have four kits per run.
- **II:** pause.

Wreck police cars by ramming them while boosting, or lure them onto spike
strips and roadblocks. If police pin you while your rig is almost stopped for
five seconds, you are busted. Reach the State Line gate to win.

## Project layout

```
app/src/main/AndroidManifest.xml
app/src/main/java/com/bigrig/run/MainActivity.kt
app/src/main/java/com/bigrig/run/GameView.kt   # game loop, physics, renderer, UI
app/src/main/res/values/strings.xml
app/src/main/res/values/styles.xml
```

## Build

Requirements: JDK 17 and the Android SDK with platform 35 and build-tools
35.0.0.

```bash
export JAVA_HOME=/path/to/jdk-17
export ANDROID_HOME=/path/to/android-sdk
./gradlew assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`.
Open the project in Android Studio, or run `./gradlew installDebug` with a
connected device, to play it.

## Graphics notes

The visual changes follow common low-poly art guidance: flat facets with a
controlled light direction, readable silhouettes, a small colour palette,
limited texture noise, strong sky and fog, and shadows that anchor objects to
the ground. Useful references:

- Shedworks on readability in *Sable*: lighting, fog and layered depth in a
  flat-shaded world (Game Developer, 2022).
- "How To Make Low Poly Look Good" (Game Developer, 2018): silhouettes,
  material choices and restrained saturation.
- Low-poly art guides on faceted shading, colour and consistent form.
