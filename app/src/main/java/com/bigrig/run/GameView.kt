package com.bigrig.run

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.media.AudioManager
import android.media.ToneGenerator
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import java.util.Locale
import kotlin.random.Random

/**
 * Big Rig Outrun, version 2.0.
 *
 * The game is a 2D Canvas view with a pseudo-3D road, low-poly models and a
 * custom lighting model. All art is drawn in code; there are no bitmap assets.
 */
class GameView(context: Context) : View(context) {

    private enum class Screen { MENU, HOWTO, PLAY, PAUSED, END }

    private class Button(val id: String, var label: String, val color: Int) {
        val r = RectF()
    }

    private class Particle(
        var x: Float, var y: Float, var z: Float,
        var vx: Float, var vy: Float, var vz: Float,
        var life: Float, var maxLife: Float, var size: Float, var kind: Int
    )

    private class Cop(
        val kind: Int, var x: Float, var s: Float, var speed: Float, var side: Float
    ) {
        var vx = 0f
        var attack = 4f
        var cooldown = 0f
        var hp = if (kind == 0) 2 else if (kind == 1) 3 else 5
        var leaving = false
        var wrecked = false
        var wreckTime = 0f
        var spin = 0f
        var spinSpeed = 0f
        var hop = 0f
        var hopSpeed = 0f
    }

    private class Strip(val s: Float, val lane: Int)

    private class Block(val s: Float, val gap: Int) {
        val hit = BooleanArray(4)
    }

    /** A lighting and atmosphere setup for one part of the trip. */
    private class Palette(
        val skyTop: Int, val skyMid: Int, val skyLow: Int,
        val sun: Int, val sunHalo: Int, val fog: Int,
        val ambient: Float, val ambientTint: Int, val sunPower: Float,
        val land: Int, val gravel: Int, val road: Int, val rail: Int,
        val mountainFar: Int, val mountainNear: Int,
        val cloudLit: Int, val cloudShade: Int, val night: Float,
        val sunX: Float, val sunY: Float,
        val lightX: Float, val lightY: Float, val lightZ: Float
    )

    private val palettes = arrayOf(
        // 0 - town, clear morning
        Palette(
            0xFF3E77B8.toInt(), 0xFF86B6DA.toInt(), 0xFFF8DDB8.toInt(),
            0xFFFFF3C4.toInt(), 0xFFFFD08A.toInt(), 0xFFE5D9C5.toInt(),
            0.46f, 0xFFBCD7F2.toInt(), 0.58f,
            0xFF7F925C.toInt(), 0xFFB1A287.toInt(), 0xFF44474D.toInt(), 0xFFC7D0D7.toInt(),
            0xFF91A8BC.toInt(), 0xFF698480.toInt(),
            0xFFFFF2DE.toInt(), 0xFFA8B9CD.toInt(), 0f,
            0.74f, 0.42f, 0.42f, 0.78f, -0.42f
        ),
        // 1 - open highway, strong midday sun
        Palette(
            0xFF2D6CB5.toInt(), 0xFF76B4E6.toInt(), 0xFFD8EDF8.toInt(),
            0xFFFFFBE8.toInt(), 0xFFFFE7A8.toInt(), 0xFFD5E6EF.toInt(),
            0.52f, 0xFFBBD9F5.toInt(), 0.62f,
            0xFF5E904D.toInt(), 0xFFAFA58F.toInt(), 0xFF3F4248.toInt(), 0xFFC5CED6.toInt(),
            0xFF8CA8BC.toInt(), 0xFF557A64.toInt(),
            0xFFFFFFFF.toInt(), 0xFFB0C3D6.toInt(), 0f,
            0.78f, 0.78f, 0.35f, 0.85f, -0.32f
        ),
        // 2 - farmland, low golden light
        Palette(
            0xFF4E79B5.toInt(), 0xFFF0BC7B.toInt(), 0xFFFFE0A6.toInt(),
            0xFFFFE3A0.toInt(), 0xFFFFA94A.toInt(), 0xFFF0D4A8.toInt(),
            0.44f, 0xFFCCD4EA.toInt(), 0.62f,
            0xFFB79A4F.toInt(), 0xFFC2AF8C.toInt(), 0xFF484544.toInt(), 0xFFD2C9B8.toInt(),
            0xFFC0A88C.toInt(), 0xFF8E806A.toInt(),
            0xFFFFE6BE.toInt(), 0xFFC19D8C.toInt(), 0.04f,
            0.23f, 0.30f, -0.48f, 0.70f, -0.38f
        ),
        // 3 - bridge, sunset over water
        Palette(
            0xFF293B73.toInt(), 0xFFD86D70.toInt(), 0xFFFFC17A.toInt(),
            0xFFFFE2A8.toInt(), 0xFFFF7A3D.toInt(), 0xFFE7A783.toInt(),
            0.46f, 0xFF9CACDD.toInt(), 0.54f,
            0xFF265C8A.toInt(), 0xFF5E636B.toInt(), 0xFF3D3F45.toInt(), 0xFFB75142.toInt(),
            0xFF786F91.toInt(), 0xFF474A67.toInt(),
            0xFFFFC79A.toInt(), 0xFF7F5D86.toInt(), 0.28f,
            0.68f, 0.10f, 0.55f, 0.42f, -0.48f
        ),
        // 4 - small town at dusk
        Palette(
            0xFF172349.toInt(), 0xFF554A87.toInt(), 0xFFE08D7E.toInt(),
            0xFFFFC18F.toInt(), 0xFFD5696C.toInt(), 0xFF9A7E93.toInt(),
            0.40f, 0xFF8EA4D6.toInt(), 0.38f,
            0xFF536558.toInt(), 0xFF77716B.toInt(), 0xFF35373E.toInt(), 0xFF9B9DA8.toInt(),
            0xFF5B5D84.toInt(), 0xFF343C57.toInt(),
            0xFFE79D8F.toInt(), 0xFF554F7D.toInt(), 0.58f,
            0.18f, -0.04f, -0.35f, 0.42f, -0.45f
        ),
        // 5 - forest at night, moonlight and headlights
        Palette(
            0xFF060D21.toInt(), 0xFF112146.toInt(), 0xFF263C66.toInt(),
            0xFFE6EEFF.toInt(), 0xFF90A8DA.toInt(), 0xFF172846.toInt(),
            0.27f, 0xFF7E96D0.toInt(), 0.30f,
            0xFF22382D.toInt(), 0xFF45474C.toInt(), 0xFF2A2D36.toInt(), 0xFF8A95A5.toInt(),
            0xFF1A2A49.toInt(), 0xFF0D192C.toInt(),
            0xFF4C6088.toInt(), 0xFF1B2A4A.toInt(), 1f,
            0.76f, 0.72f, 0.35f, 0.55f, -0.45f
        )
    )

    // ---------- world constants (metres) ----------
    private val countyNames = arrayOf("TOWN", "HIGHWAY", "FARMLAND", "BRIDGE", "SMALL TOWN", "STATE LINE")
    private val countyLength = 2300f
    private val totalDistance = countyLength * 6
    private val roadHalf = 7.6f
    private val railX = 8.6f
    private val truckHalfW = 1.3f
    private val lanes = floatArrayOf(-5.7f, -1.9f, 1.9f, 5.7f)

    // ---------- camera (virtual screen is 720 high) ----------
    private val viewH = 720f
    private var viewW = 1280f
    private var unit = 1f
    private val horizon = 112f
    private val focal = 560f
    private val camBack = 14f
    private val camHeight = 14f
    private var camX = 0f

    // ---------- game state ----------
    private var screen = Screen.MENU
    private var truckX = 1.9f
    private var sideSpeed = 0f
    private var steer = 0f
    private var speed = 0f
    private var distance = 0f
    private var runTime = 0f
    private var topSpeed = 0f
    private var damage = 0f
    private var boost = 100f
    private var repairKits = 4
    private var headlights = false
    private var boosting = false
    private var braking = false
    private var county = 0
    private var bannerTime = 0f
    private var bannerText = ""
    private var shake = 0f
    private var won = false
    private var lastNanos = 0L
    private var honkTime = 0f
    private var particles = ArrayList<Particle>()

    // ---------- police state ----------
    private val cops = ArrayList<Cop>()
    private val strips = ArrayList<Strip>()
    private val blocks = ArrayList<Block>()
    private val popped = BooleanArray(4)
    private var wanted = 1
    private var topWanted = 1
    private var cleanTime = 0f
    private var pinTime = 0f
    private var spinTime = 0f
    private var spinSide = 1f
    private var wrecks = 0
    private var spawnTimer = 3f
    private var stripTimer = 6f
    private var blockTimer = 8f
    private var heliX = 0f
    private var heliZ = 30f
    private var busted = false
    private var rams = 0
    private var heave = 0f
    private var heaveSpeed = 0f
    private var roll = 0f
    private var lastSlope = 0f

    // ---------- drawing tools ----------
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val rect = RectF()
    private val skyPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val vignettePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val typeDisplay = Typeface.create("sans-serif-condensed", Typeface.BOLD)
    private val typeBlack = Typeface.create("sans-serif-black", Typeface.BOLD)
    private val typeMono = Typeface.create("monospace", Typeface.BOLD)
    private var pal: Palette = palettes[0]
    private var tone: ToneGenerator? = null

    // ---------- controls ----------
    private val held = HashSet<String>()
    private val bLeft = Button("left", "◀", 0xFF28323D.toInt())
    private val bRight = Button("right", "▶", 0xFF28323D.toInt())
    private val bGas = Button("gas", "GAS", 0xFF1F6B45.toInt())
    private val bBrake = Button("brake", "BRAKE", 0xFF9E2D2D.toInt())
    private val bBoost = Button("boost", "BOOST", 0xFFB85B16.toInt())
    private val bHonk = Button("honk", "HONK", 0xFF514037.toInt())
    private val bLight = Button("light", "LIGHT", 0xFF344A59.toInt())
    private val bRepair = Button("repair", "FIX x4", 0xFF1B4F86.toInt())
    private val bPause = Button("pause", "II", 0xFF1F2933.toInt())
    private val playButtons = listOf(bLeft, bRight, bGas, bBrake, bBoost, bHonk, bLight, bRepair, bPause)

    private val bPlay = Button("play", "START RUN", 0xFF1F7A4C.toInt())
    private val bHow = Button("how", "HOW TO PLAY", 0xFF1B4F86.toInt())
    private val bBack = Button("back", "BACK", 0xFF34424F.toInt())
    private val bResume = Button("resume", "RESUME", 0xFF1F7A4C.toInt())
    private val bRestart = Button("restart", "RESTART", 0xFFB85B16.toInt())
    private val bMenu = Button("menu", "MAIN MENU", 0xFF34424F.toInt())

    init {
        isFocusable = true
        tone = try {
            ToneGenerator(AudioManager.STREAM_MUSIC, 70)
        } catch (e: RuntimeException) {
            null
        }
    }

    fun release() {
        tone?.release()
        tone = null
    }

    fun pauseGame() {
        held.clear()
        if (screen == Screen.PLAY) screen = Screen.PAUSED
        invalidate()
    }

    fun handleBack(): Boolean {
        held.clear()
        when (screen) {
            Screen.PLAY -> screen = Screen.PAUSED
            Screen.PAUSED -> screen = Screen.PLAY
            Screen.HOWTO, Screen.END -> goMenu()
            Screen.MENU -> return false
        }
        invalidate()
        return true
    }

    private fun goMenu() {
        resetPolice()
        distance = 0f
        runTime = 0f
        bannerTime = 0f
        speed = 0f
        sideSpeed = 0f
        boost = 100f
        damage = 0f
        screen = Screen.MENU
    }

    private fun startRun() {
        truckX = 1.9f
        camX = 0f
        sideSpeed = 0f
        steer = 0f
        speed = 0f
        distance = 0f
        runTime = 0f
        topSpeed = 0f
        damage = 0f
        boost = 100f
        repairKits = 4
        headlights = false
        resetPolice()
        county = 0
        won = false
        shake = 0f
        particles.clear()
        held.clear()
        showBanner("COUNTY 1: TOWN")
        screen = Screen.PLAY
    }

    private fun showBanner(text: String) {
        bannerText = text
        bannerTime = 2.5f
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        unit = h / viewH
        viewW = w / unit
        layoutButtons()
        vignettePaint.shader = RadialGradient(
            viewW / 2f, viewH * 0.5f, max(viewW, viewH) * 0.74f,
            intArrayOf(0x00000000, 0x00000000, 0x99040810.toInt()),
            floatArrayOf(0f, 0.54f, 1f), Shader.TileMode.CLAMP
        )
    }

    private fun layoutButtons() {
        val w = viewW
        bLeft.r.set(40f, 566f, 176f, 694f)
        bRight.r.set(188f, 566f, 324f, 694f)
        bHonk.r.set(40f, 466f, 176f, 550f)
        bLight.r.set(188f, 466f, 324f, 550f)
        bGas.r.set(w - 176f, 520f, w - 40f, 694f)
        bBrake.r.set(w - 324f, 566f, w - 188f, 694f)
        bBoost.r.set(w - 176f, 406f, w - 40f, 506f)
        bRepair.r.set(w - 324f, 450f, w - 188f, 550f)
        bPause.r.set(w - 104f, 100f, w - 32f, 170f)

        val cx = w / 2f
        bPlay.r.set(cx - 240f, 468f, cx + 240f, 560f)
        bHow.r.set(cx - 240f, 580f, cx + 240f, 652f)
        bBack.r.set(cx - 155f, 614f, cx + 155f, 692f)
        bResume.r.set(cx - 195f, 280f, cx + 195f, 370f)
        bRestart.r.set(cx - 195f, 520f, cx - 10f, 610f)
        bMenu.r.set(cx + 10f, 520f, cx + 195f, 610f)
    }

    // ================= INPUT =================
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val action = event.actionMasked
        val index = event.actionIndex
        if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_POINTER_DOWN) {
            tap(event.getX(index) / unit, event.getY(index) / unit)
        }
        held.clear()
        if (screen == Screen.PLAY && action != MotionEvent.ACTION_UP && action != MotionEvent.ACTION_CANCEL) {
            for (i in 0 until event.pointerCount) {
                if (action == MotionEvent.ACTION_POINTER_UP && i == index) continue
                val x = event.getX(i) / unit
                val y = event.getY(i) / unit
                for (b in playButtons) if (b.r.contains(x, y)) held.add(b.id)
            }
        }
        invalidate()
        return true
    }

    private fun tap(x: Float, y: Float) {
        when (screen) {
            Screen.MENU -> {
                if (bPlay.r.contains(x, y)) startRun()
                else if (bHow.r.contains(x, y)) screen = Screen.HOWTO
            }
            Screen.HOWTO -> if (bBack.r.contains(x, y)) goMenu()
            Screen.PLAY -> {
                if (bPause.r.contains(x, y)) screen = Screen.PAUSED
                else if (bHonk.r.contains(x, y)) honk()
                else if (bLight.r.contains(x, y)) headlights = !headlights
                else if (bRepair.r.contains(x, y)) repair()
            }
            Screen.PAUSED -> {
                if (bResume.r.contains(x, y)) screen = Screen.PLAY
                else if (bRestart.r.contains(x, y)) startRun()
                else if (bMenu.r.contains(x, y)) goMenu()
            }
            Screen.END -> {
                if (bRestart.r.contains(x, y)) startRun()
                else if (bMenu.r.contains(x, y)) goMenu()
            }
        }
    }

    private fun honk() {
        honkTime = 0.45f
        tone?.startTone(ToneGenerator.TONE_SUP_DIAL, 420)
    }

    private fun repair() {
        if (repairKits > 0 && (damage > 0f || popped.any { it })) {
            popped.fill(false)
            repairKits--
            damage = max(0f, damage - 40f)
            showBanner("REPAIRED")
            tone?.startTone(ToneGenerator.TONE_PROP_ACK, 160)
        }
    }

    // ================= UPDATE =================
    private fun update(dt: Float) {
        runTime += dt
        bannerTime -= dt
        honkTime -= dt
        shake = max(0f, shake - dt * 3f)

        val gas = "gas" in held
        braking = "brake" in held
        boosting = "boost" in held && boost > 0f

        val wear = 1f - damage * 0.003f
        var flats = 0
        for (t in popped) if (t) flats++
        val top = (if (boosting) 55f else 42f) * wear * (1f - flats * 0.11f)
        if (boosting) {
            boost = max(0f, boost - 25f * dt)
            speed += 14f * dt
        } else {
            boost = min(100f, boost + 7f * dt)
            if (gas && speed < top) speed += (9.5f - 6f * speed / top) * dt
        }
        if (braking) speed -= 17f * dt
        else if (!gas && !boosting) speed -= (1.2f + speed * speed * 0.0016f) * dt
        val grade = hillSlope(distance)
        speed -= grade * 9.8f * 0.7f * dt
        speed -= abs(sideSpeed) * 0.12f * dt
        val onShoulder = abs(truckX) > roadHalf - 0.35f
        if (onShoulder) speed -= (3f + speed * 0.05f) * dt
        if (speed > top + 6f) speed = max(top + 6f, speed - 8f * dt)
        else if (speed > top) speed -= 1.5f * dt
        speed = max(0f, speed)
        topSpeed = max(topSpeed, speed)

        // Heavy steering: the wheel turns slowly, then the body follows.
        var target = 0f
        if ("left" in held) target -= 1f
        if ("right" in held) target += 1f
        steer += (target - steer) * min(1f, dt * 3.2f)
        val grip = min(1f, speed / 14f)
        var pull = 0f
        if (popped[0]) pull -= 2.2f
        if (popped[1]) pull += 2.2f
        if (popped[0] || popped[1]) pull += sin(runTime * 11f) * 1.6f
        if (popped[2] || popped[3]) pull += sin(runTime * 6f) * 0.9f
        val wantSide = (steer * 9.5f + pull) * grip
        sideSpeed += ((wantSide - sideSpeed) * 2.8f).coerceIn(-15f, 15f) * dt

        // Suspension and body roll.
        heaveSpeed -= (grade - lastSlope) * speed * 0.9f
        lastSlope = grade
        heaveSpeed += (-55f * heave - 7f * heaveSpeed) * dt
        heave = (heave + heaveSpeed * dt).coerceIn(-0.25f, 0.3f)
        val lean = curvatureAt(distance) * speed * speed * 0.009f - steer * grip * 0.05f
        roll += (lean.coerceIn(-0.1f, 0.1f) - roll) * min(1f, dt * 4f)
        truckX += (sideSpeed - curvatureAt(distance + 4f) * speed * speed * 0.42f) * dt

        // Particles from tires, shoulders, damage and hard cornering.
        if (speed > 8f) {
            for (t in 0 until 4) {
                if (popped[t] && Random.nextFloat() < dt * 20f) {
                    val side = if (t % 2 == 0) -1f else 1f
                    val axle = if (t < 2) 6.5f else 0.5f
                    addSmoke(truckX + side * 1.15f, 0.2f, axle, 0.28f, 1)
                    if (Random.nextFloat() < 0.5f) addSparks(truckX + side * 1.2f, 0.15f, axle, 2)
                }
            }
        }
        if (onShoulder && speed > 6f && Random.nextFloat() < dt * 24f) {
            addDust(truckX - sign(sideSpeed) * 1f, 0.15f, 1.5f, 1)
        }
        if (abs(sideSpeed) > 5f && speed > 13f && Random.nextFloat() < dt * 14f) {
            addSmoke(truckX - sign(sideSpeed) * 1.25f, 0.12f, 0.4f, 0.24f, 1)
        }

        val limit = railX - truckHalfW
        if (abs(truckX) > limit) {
            val side = if (truckX > 0f) 1f else -1f
            truckX = limit * side
            val impact = abs(sideSpeed)
            if (impact > 1.5f) hurt(impact * 0.5f)
            damage += speed * 0.025f * dt
            speed = max(0f, speed - speed * 0.25f * dt)
            sideSpeed = -sideSpeed * 0.3f
            if (speed > 4f) addSparks(truckX + side * truckHalfW, 0.55f, Random.nextFloat() * 6f, 3)
        }

        distance += speed * dt
        camX += (truckX * 0.6f - camX) * min(1f, dt * 4f)

        val now = min(5, (distance / countyLength).toInt())
        if (now != county) {
            county = now
            showBanner("COUNTY " + (county + 1) + ": " + countyNames[county])
            if (county >= 4) headlights = true
            val heat = intArrayOf(1, 2, 2, 3, 4, 4)[county]
            if (wanted < heat) {
                wanted = heat
                topWanted = max(topWanted, wanted)
                cleanTime = 0f
            }
        }
        updatePolice(dt)

        if (damage >= 45f && Random.nextFloat() < dt * 16f) {
            addSmoke(truckX + (Random.nextFloat() - 0.5f) * 0.6f, 2.2f, 5.7f, 0.36f, 1)
        }
        if (damage >= 78f && Random.nextFloat() < dt * 20f) addSparks(truckX, 0.75f, 5.2f, 2)
        updateParticles(dt)

        if (damage >= 100f) {
            damage = 100f
            busted = false
            finish(false)
        } else if (busted) {
            finish(false)
        } else if (distance >= totalDistance) {
            finish(true)
        }
    }

    private fun sign(v: Float): Float = if (v >= 0f) 1f else -1f

    private fun addSparks(x: Float, y: Float, z: Float, count: Int) {
        for (i in 0 until count) {
            if (particles.size > 130) return
            particles.add(Particle(
                x, y, z, Random.nextFloat() * 4f - 2f, Random.nextFloat() * 4f,
                -speed * 0.35f * Random.nextFloat(), 0.28f + Random.nextFloat() * 0.25f,
                0.5f, 0.085f, 0
            ))
        }
    }

    private fun addSmoke(x: Float, y: Float, z: Float, size: Float, count: Int) {
        for (i in 0 until count) {
            if (particles.size > 130) return
            val life = 0.75f + Random.nextFloat() * 0.55f
            particles.add(Particle(
                x + (Random.nextFloat() - 0.5f) * 0.35f, y, z,
                (Random.nextFloat() - 0.5f) * 0.8f, 0.8f + Random.nextFloat() * 1.2f,
                -speed * 0.22f, life, life, size * (0.7f + Random.nextFloat() * 0.6f), 1
            ))
        }
    }

    private fun addDust(x: Float, y: Float, z: Float, count: Int) {
        for (i in 0 until count) {
            if (particles.size > 130) return
            val life = 0.55f + Random.nextFloat() * 0.4f
            particles.add(Particle(
                x + (Random.nextFloat() - 0.5f) * 0.6f, y, z,
                (Random.nextFloat() - 0.5f) * 1.6f, 0.4f + Random.nextFloat() * 0.8f,
                -speed * 0.16f, life, life, 0.24f + Random.nextFloat() * 0.2f, 2
            ))
        }
    }

    // Particles 0 = spark, 1 = smoke, 2 = dust.
    private fun updateParticles(dt: Float) {
        var i = particles.size - 1
        while (i >= 0) {
            val p = particles[i]
            p.x += p.vx * dt
            if (p.kind == 0) {
                p.y += p.vy * dt
                p.vy -= 12f * dt
                p.vz += 4f * dt
            } else {
                p.y += p.vy * dt
                p.vx *= max(0f, 1f - dt * 1.4f)
                p.size += dt * (if (p.kind == 1) 0.55f else 0.3f)
            }
            p.z += p.vz * dt
            p.vz *= max(0f, 1f - dt * 0.5f)
            p.life -= dt
            if (p.life <= 0f || p.z < -9f) particles.removeAt(i)
            i--
        }
    }

    private fun finish(success: Boolean) {
        won = success
        held.clear()
        screen = Screen.END
    }

    // ================= ROAD CURVES =================
    private var viewDist = 0f
    private var curve0 = 0f
    private var slope0 = 0f

    private fun curveAt(s: Float): Float = 60f * sin(s / 170f) + 35f * sin(s / 97f + 1.3f)
    private fun slopeAt(s: Float): Float = 60f / 170f * cos(s / 170f) + 35f / 97f * cos(s / 97f + 1.3f)
    private fun curvatureAt(s: Float): Float =
        -60f / (170f * 170f) * sin(s / 170f) - 35f / (97f * 97f) * sin(s / 97f + 1.3f)

    /** Sideways shift of the road at depth z, as seen from the truck. */
    private fun bend(z: Float): Float = curveAt(viewDist + z) - curve0 - slope0 * z

    /** Hills and valleys; the bridge stays level over the water. */
    private fun hillAt(s: Float): Float {
        val from = countyLength * 3
        val to = countyLength * 4
        val away = if (s < from) from - s else if (s > to) s - to else 0f
        return (away / 160f).coerceIn(0f, 1f) * (9.5f * sin(s / 80f) + 3.5f * sin(s / 43f + 2f))
    }

    private fun hillSlope(s: Float): Float = (hillAt(s + 2f) - hillAt(s - 2f)) / 4f

    private var height0 = 0f
    private var pitch0 = 0f

    /** Height of the road at depth z, as seen from the truck. */
    private fun rise(z: Float): Float = hillAt(viewDist + z) - height0 - pitch0 * z

    private fun setView(d: Float) {
        height0 = hillAt(d)
        pitch0 = hillSlope(d)
        viewDist = d
        curve0 = curveAt(d)
        slope0 = slopeAt(d)
    }

    private fun zoneAt(d: Float): Int = min(5, (d / countyLength).toInt().coerceAtLeast(0))

    private fun blendPalette(a: Palette, b: Palette, t: Float): Palette {
        fun l(x: Float, y: Float) = x + (y - x) * t
        return Palette(
            mix(a.skyTop, b.skyTop, t), mix(a.skyMid, b.skyMid, t), mix(a.skyLow, b.skyLow, t),
            mix(a.sun, b.sun, t), mix(a.sunHalo, b.sunHalo, t), mix(a.fog, b.fog, t),
            l(a.ambient, b.ambient), mix(a.ambientTint, b.ambientTint, t), l(a.sunPower, b.sunPower),
            mix(a.land, b.land, t), mix(a.gravel, b.gravel, t), mix(a.road, b.road, t), mix(a.rail, b.rail, t),
            mix(a.mountainFar, b.mountainFar, t), mix(a.mountainNear, b.mountainNear, t),
            mix(a.cloudLit, b.cloudLit, t), mix(a.cloudShade, b.cloudShade, t), l(a.night, b.night),
            l(a.sunX, b.sunX), l(a.sunY, b.sunY), l(a.lightX, b.lightX), l(a.lightY, b.lightY), l(a.lightZ, b.lightZ)
        )
    }

    /** The current palette, with a smooth blend near each county line. */
    private fun paletteFor(d: Float): Palette {
        val z = zoneAt(d)
        val f = ((d - z * countyLength) / countyLength).coerceIn(0f, 1f)
        return if (z < 5 && f > 0.92f) blendPalette(palettes[z], palettes[z + 1], (f - 0.92f) / 0.08f)
        else palettes[z]
    }

    // ================= POLICE =================
    private fun resetPolice() {
        cops.clear()
        strips.clear()
        blocks.clear()
        popped.fill(false)
        wanted = 1
        topWanted = 1
        cleanTime = 0f
        pinTime = 0f
        spinTime = 0f
        wrecks = 0
        spawnTimer = 3f
        stripTimer = 6f
        blockTimer = 8f
        heliX = 0f
        heliZ = 30f
        busted = false
        rams = 0
        heave = 0f
        heaveSpeed = 0f
        roll = 0f
        lastSlope = hillSlope(0f)
    }

    private fun raiseWanted() {
        cleanTime = 0f
        if (wanted < 5) {
            wanted++
            topWanted = max(topWanted, wanted)
            showBanner("WANTED " + wanted + (if (wanted == 2) ": TIRE BUSTERS"
                else if (wanted == 3) ": FAST INTERCEPTORS"
                else if (wanted == 4) ": ROADBLOCKS + CHOPPER" else ": ARMORED UNIT"))
        }
    }

    private fun hurt(amount: Float) {
        damage += amount
        cleanTime = 0f
        shake = max(shake, 0.7f)
    }

    private fun updatePolice(dt: Float) {
        cleanTime += dt
        if (cleanTime >= 15f && wanted > intArrayOf(1, 1, 2, 2, 3, 3)[county]) {
            wanted--
            cleanTime = 0f
            showBanner("LOSING THEM... WANTED " + wanted)
        }
        spinTime = max(0f, spinTime - dt)

        val base = intArrayOf(1, 2, 2, 3, 3)[wanted - 1]
        val limit = min(4, base + county / 4)
        spawnTimer -= dt
        var active = 0
        for (k in cops) if (!k.leaving && !k.wrecked) active++
        if (active < limit && spawnTimer <= 0f) {
            val kind = if (wanted >= 5 && cops.none { it.kind == 2 }) 2
                else if (wanted >= 3 && cops.count { it.kind == 1 } < 2) 1 else 0
            val side = if (Random.nextBoolean()) 1f else -1f
            cops.add(Cop(kind, side * 3.8f, distance - 20f, speed + 4f, side))
            spawnTimer = 3f
        } else if (active > limit) {
            cops.lastOrNull { !it.leaving && !it.wrecked }?.leaving = true
        }

        var pinnedBy = false
        var i = cops.size - 1
        while (i >= 0) {
            val k = cops[i]
            val before = k.s
            if (k.wrecked) tumble(k, dt) else driveCop(k, dt)
            if (!k.wrecked) copHazards(k, before)
            collideCop(k)
            val z = k.s - distance
            if (!k.leaving && !k.wrecked && abs(z - 3.9f) < 8f && abs(k.x - truckX) < 4.5f) pinnedBy = true
            if ((k.leaving && z < -25f) || (k.wrecked && (z < -25f || k.wreckTime > 5f))) cops.removeAt(i)
            i--
        }

        if (pinnedBy && speed < 4f && runTime > 8f) pinTime += dt else pinTime = max(0f, pinTime - dt * 2f)
        if (pinTime >= 5f) busted = true

        updateStrips(dt)
        updateBlocks(dt)

        if (wanted >= 4) {
            heliX += (truckX + sin(runTime * 0.9f) * 2.5f - heliX) * min(1f, dt * 1.4f)
            heliZ += (6f + sin(runTime * 0.6f) * 6f - heliZ) * min(1f, dt * 1.4f)
        }
    }

    private fun driveCop(k: Cop, dt: Float) {
        val z = k.s - distance
        k.cooldown -= dt
        k.attack -= dt
        if (k.attack < -0.6f) k.attack = 7f + Random.nextFloat() * 6f
        val lunge = k.attack < 0f

        var side = k.side
        if (abs(truckX + side * 3.3f) > 6.6f) {
            side = -side
            k.side = side
        }
        var tx = truckX + side * 3.3f
        var tz = when (k.kind) {
            1 -> 0.9f
            2 -> 14f
            else -> if (cops.indexOf(k) % 2 == 0) 3.2f else -2.8f
        }
        if (k.kind == 2) tx = truckX
        if (lunge) tx = truckX
        if (speed < 8f && k.kind != 2) tz = 3.9f
        if (k.leaving) {
            tz = -60f
            tx = k.x
        }

        val top = if (k.kind == 0) 45f else if (k.kind == 1) 43f else 41f
        var want = speed + ((tz - z) * 0.8f).coerceIn(-12f, 7f)
        if (k.kind == 2 && lunge) want = speed - 4f
        if (!k.leaving && z < -20f) want = speed + 6f
        want = want.coerceIn(0f, top)
        k.speed += (want - k.speed).coerceIn(-16f * dt, 9f * dt)
        k.s += k.speed * dt
        if (!k.leaving && k.s - distance < -24f) {
            k.s = distance - 24f
            k.speed = min(top, speed)
        }

        val quick = if (lunge) 5.5f else 3.5f
        val wantX = ((tx - k.x) * 1.8f).coerceIn(-quick, quick)
        k.vx += ((wantX - k.vx) * 3f).coerceIn(-18f, 18f) * dt
        k.x = (k.x + k.vx * dt).coerceIn(-6.9f, 6.9f)

        for (o in cops) {
            if (o === k || o.wrecked) continue
            if (abs(o.s - k.s) < 5.6f && abs(o.x - k.x) < 2.4f) {
                k.x = (k.x + (if (k.x >= o.x) 2.5f else -2.5f) * dt).coerceIn(-6.9f, 6.9f)
                if (k.s < o.s) k.s -= 3f * dt
            }
        }
    }

    /** A wrecked car spins, hops and slides to a stop. */
    private fun tumble(k: Cop, dt: Float) {
        k.wreckTime += dt
        k.speed = max(0f, k.speed - 16f * dt)
        k.s += k.speed * dt
        k.x += k.vx * dt
        if (abs(k.x) > 7.3f) {
            k.x = if (k.x > 0f) 7.3f else -7.3f
            k.vx = -k.vx * 0.5f
        }
        k.vx *= max(0f, 1f - 1.4f * dt)
        k.spin += k.spinSpeed * dt
        k.spinSpeed *= max(0f, 1f - 0.9f * dt)
        k.hopSpeed -= 14f * dt
        k.hop = max(0f, k.hop + k.hopSpeed * dt)
        if (Random.nextFloat() < dt * 12f) {
            addSmoke(k.x, 1.5f, k.s - distance, 0.34f, 1)
            addSparks(k.x, 1.3f, k.s - distance, 1)
        }
    }

    private fun wreck(k: Cop, shove: Float, message: String) {
        k.wrecked = true
        k.vx = shove
        k.spinSpeed = (if (shove >= 0f) 1f else -1f) * (5f + Random.nextFloat() * 4f)
        k.hopSpeed = 4.5f
        wrecks++
        spawnTimer = 9f
        addSparks(k.x, 1.3f, (k.s - distance).coerceIn(-2f, 30f), 16)
        addSmoke(k.x, 1.3f, (k.s - distance).coerceIn(-2f, 30f), 0.4f, 4)
        showBanner(message)
    }

    /** Police run over their own spikes and crash into their own roadblocks. */
    private fun copHazards(k: Cop, before: Float) {
        val front = if (k.kind == 2) 2.1f else 1.7f
        for (st in strips) {
            if (before + front < st.s && k.s + front >= st.s && abs(k.x - lanes[st.lane]) < 2.6f) {
                wreck(k, (k.x - truckX).coerceIn(-1f, 1f) * 3f, "COP HIT THE SPIKES!")
                return
            }
        }
        for (b in blocks) {
            if (before + front >= b.s || k.s + front < b.s) continue
            for (n in 0 until 4) {
                if (n == b.gap || b.hit[n]) continue
                if (abs(k.x - blockCarX(b, n)) < 3.4f) {
                    b.hit[n] = true
                    wreck(k, (k.x - blockCarX(b, n) + 0.1f) * 2f, "COP HIT THEIR OWN ROADBLOCK!")
                    return
                }
            }
        }
    }

    /** Contact with a police car. The rig is far heavier, so the police come off worse. */
    private fun collideCop(k: Cop) {
        if (k.leaving) return
        val halfW = if (k.kind == 2) 1.3f else 1.1f
        val halfL = if (k.kind == 2) 3f else 2.6f
        val dx = k.x - truckX
        val dz = (k.s - distance) - 3.9f
        val overX = truckHalfW + halfW - abs(dx)
        val overZ = 4f + halfL - abs(dz)
        if (overX <= 0f || overZ <= 0f || k.hop > 1.5f) return

        val side = if (dx >= 0f) 1f else -1f
        val strength = if (k.kind == 0) 1.1f else if (k.kind == 1) 1.7f else 2.6f
        val sideways = overX < overZ
        val closing: Float
        val ramming: Boolean
        if (sideways) {
            closing = max(abs(sideSpeed - k.vx), 3f)
            ramming = sideSpeed * side > 1.8f
            k.x = (truckX + side * (truckHalfW + halfW + 0.02f)).coerceIn(-6.9f, 6.9f)
            if (!k.wrecked) k.vx = side * (3f + closing * 0.7f) else k.vx = side * closing
            if (!k.wrecked && ramming && abs(k.x) >= 6.85f) {
                rammed(k, 5, side)
                return
            }
        } else {
            val ahead = dz > 0f
            closing = abs(speed - k.speed)
            ramming = if (ahead) speed - k.speed > 3f || boosting else braking && k.speed - speed > 3f
            k.s = distance + 3.9f + (if (ahead) 1f else -1f) * (4f + halfL)
            k.speed = if (ahead) speed + 3f + closing * 0.4f else max(0f, speed - 4f)
        }
        if (k.wrecked) return

        addSparks(truckX + side * truckHalfW, 1.05f, (k.s - distance).coerceIn(0f, 7f), 6)
        if (k.cooldown > 0f) return
        k.attack = 8f
        if (ramming) {
            k.cooldown = 0.45f
            shake = 0.75f
            damage += 0.4f
            rammed(k, if (boosting) 3 else if (closing > 8f) 2 else 1, side)
        } else {
            k.cooldown = 2.5f
            hurt(strength)
            if (sideways) sideSpeed -= side * (if (k.kind == 1) 3.5f else 1.2f)
            if (k.kind == 1 && sideways) {
                spinTime = 0.9f
                spinSide = -side
                speed *= 0.92f
                showBanner("PIT MANEUVER!")
            }
            if (!sideways && dz > 0f) speed *= 0.93f
        }
    }

    private fun rammed(k: Cop, force: Int, side: Float) {
        k.hp -= force
        k.cooldown = 0.45f
        heaveSpeed += 0.8f
        if (k.hp > 0) {
            showBanner("SLAM!")
            return
        }
        wreck(k, side * 7f, "POLICE CAR TAKEN OUT!")
        rams++
        if (rams % 3 == 0) raiseWanted()
    }

    private fun laneOf(x: Float): Int = ((x + 7.6f) / 3.8f).toInt().coerceIn(0, 3)

    private fun updateStrips(dt: Float) {
        stripTimer -= dt
        if (wanted >= 2 && stripTimer <= 0f && blocks.isEmpty() && cleanTime >= 0f && distance < totalDistance - 300f) {
            val at = distance + max(110f, speed * 2.6f)
            val lane = if (Random.nextFloat() < 0.7f) laneOf(truckX) else Random.nextInt(4)
            strips.add(Strip(at, lane))
            if (wanted >= 3) strips.add(Strip(at + 26f, (lane + 1 + Random.nextInt(3)) % 4))
            stripTimer = 17f - wanted * 1.4f + Random.nextFloat() * 5f
        }
        var i = strips.size - 1
        while (i >= 0) {
            val st = strips[i]
            val now = st.s - distance
            val before = now + speed * dt
            val centre = lanes[st.lane]
            for (t in 0 until 4) {
                val axle = if (t < 2) 6.55f else 0.7f
                val wheelX = truckX + if (t % 2 == 0) -1.13f else 1.13f
                if (before > axle && now <= axle && abs(wheelX - centre) < 1.75f && !popped[t]) {
                    popped[t] = true
                    hurt(3f)
                    addSparks(wheelX, 0.45f, axle, 12)
                    addSmoke(wheelX, 0.4f, axle, 0.3f, 2)
                    showBanner("TIRE BLOWN!")
                }
            }
            if (now < -35f) strips.removeAt(i)
            i--
        }
    }

    private fun updateBlocks(dt: Float) {
        blockTimer -= dt
        if (wanted >= 4 && blockTimer <= 0f && strips.none { it.s > distance } && distance < totalDistance - 350f) {
            blocks.add(Block(distance + max(170f, speed * 4f), Random.nextInt(4)))
            blockTimer = 30f - wanted * 2f
            showBanner("ROADBLOCK AHEAD - FIND THE GAP!")
        }
        var i = blocks.size - 1
        while (i >= 0) {
            val b = blocks[i]
            val z = b.s - distance
            for (n in 0 until 4) {
                if (n == b.gap || b.hit[n]) continue
                if (z < 8.8f && z > -1f && abs(blockCarX(b, n) - truckX) < 2.6f + truckHalfW) {
                    b.hit[n] = true
                    hurt(7f + speed * 0.12f)
                    speed *= 0.45f
                    addSparks(truckX, 1.05f, 7.5f, 25)
                    addSmoke(truckX, 1.1f, 7.5f, 0.45f, 4)
                }
            }
            if (z < -35f) blocks.removeAt(i)
            i--
        }
    }

    /** Cars next to the gap are pulled back to leave just enough room for the rig. */
    private fun blockCarX(b: Block, n: Int): Float =
        lanes[n] + if (n == b.gap - 1) -0.8f else if (n == b.gap + 1) 0.8f else 0f

    // ================= LOW-POLY MODEL RENDERER =================
    private fun shade(color: Int, f: Float): Int = Color.rgb(
        min(255, (Color.red(color) * f).toInt()),
        min(255, (Color.green(color) * f).toInt()),
        min(255, (Color.blue(color) * f).toInt())
    )

    private fun mix(a: Int, b: Int, t: Float): Int = Color.rgb(
        (Color.red(a) + (Color.red(b) - Color.red(a)) * t).toInt(),
        (Color.green(a) + (Color.green(b) - Color.green(a)) * t).toInt(),
        (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t).toInt()
    )

    private fun fog(color: Int, z: Float): Int =
        mix(color, pal.fog, ((z - 35f) / 210f).coerceIn(0f, 0.9f))

    // Model space: vertices are given in local metres, then turned and moved.
    private var ox = 0f
    private var oz = 0f
    private var ocs = 1f
    private var osn = 0f
    private var pivot = 0f
    private val mx = FloatArray(64)
    private val my = FloatArray(64)
    private val mz = FloatArray(64)
    private var vn = 0
    private val face = IntArray(16)
    private var midX = 0f
    private var midY = 0f
    private var midZ = 0f
    private var bodyRoll = 0f
    private var bodyLift = 0f
    private var liftAll = false

    private fun at(x: Float, z: Float, yaw: Float = 0f, pivotZ: Float = 0f) {
        ox = x
        oz = z
        ocs = cos(yaw)
        osn = sin(yaw)
        pivot = pivotZ
        bodyRoll = 0f
        bodyLift = 0f
        liftAll = false
    }

    private fun wx(lx: Float, lz: Float): Float = ox + lx * ocs + (lz - pivot) * osn
    private fun wz(lx: Float, lz: Float): Float = oz + pivot - lx * osn + (lz - pivot) * ocs

    private fun v(lx: Float, y: Float, lz: Float) {
        val sprung = liftAll || y > 0.95f
        val x = if (sprung) lx + bodyRoll * (y - 0.9f) else lx
        mx[vn] = wx(x, lz)
        my[vn] = if (sprung) y + bodyLift else y
        mz[vn] = wz(x, lz)
        vn++
    }

    private fun setV(worldX: Float, y: Float, worldZ: Float) {
        mx[vn] = worldX
        my[vn] = y
        mz[vn] = worldZ
        vn++
    }

    private fun centre() {
        midX = 0f
        midY = 0f
        midZ = 0f
        for (i in 0 until vn) {
            midX += mx[i]
            midY += my[i]
            midZ += mz[i]
        }
        midX /= vn
        midY /= vn
        midZ /= vn
    }

    /**
     * Draws one face if it points toward the camera. The face is lit by a
     * warm key light and a cool sky fill. Materials may add a highlight or
     * glow. This is the core of the low-poly look.
     */
    private fun drawFace(
        c: Canvas, n: Int, color: Int, gloss: Float = 8f, spec: Float = 0f, emit: Float = 0f
    ) {
        val a = face[0]
        val b = face[1]
        val d = face[2]
        val ux = mx[b] - mx[a]
        val uy = my[b] - my[a]
        val uz = mz[b] - mz[a]
        val tx = mx[d] - mx[a]
        val ty = my[d] - my[a]
        val tz = mz[d] - mz[a]
        var nx = uy * tz - uz * ty
        var ny = uz * tx - ux * tz
        var nz = ux * ty - uy * tx
        var fx = 0f
        var fy = 0f
        var fz = 0f
        for (i in 0 until n) {
            fx += mx[face[i]]
            fy += my[face[i]]
            fz += mz[face[i]]
        }
        fx /= n
        fy /= n
        fz /= n
        if (nx * (fx - midX) + ny * (fy - midY) + nz * (fz - midZ) < 0f) {
            nx = -nx
            ny = -ny
            nz = -nz
        }
        val viewX = camX - fx
        val viewY = camHeight - fy - rise(fz)
        val viewZ = -camBack - fz
        if (nx * viewX + ny * viewY + nz * viewZ <= 0f) return
        val len = sqrt(nx * nx + ny * ny + nz * nz)
        if (len < 0.00001f) return
        val inv = 1f / len
        val lnx = nx * inv
        val lny = ny * inv
        val lnz = nz * inv
        val ll = sqrt(pal.lightX * pal.lightX + pal.lightY * pal.lightY + pal.lightZ * pal.lightZ)
        val ndl = max(0f, (lnx * pal.lightX + lny * pal.lightY + lnz * pal.lightZ) / ll)
        val k = pal.ambient + pal.sunPower * ndl
        var r = Color.red(color) * k + Color.red(pal.ambientTint) * 0.10f
        var g = Color.green(color) * k + Color.green(pal.ambientTint) * 0.10f
        var bl = Color.blue(color) * k + Color.blue(pal.ambientTint) * 0.10f
        if (spec > 0f) {
            val vl = sqrt(viewX * viewX + viewY * viewY + viewZ * viewZ)
            if (vl > 0.0001f) {
                var hx = pal.lightX / ll + viewX / vl
                var hy = pal.lightY / ll + viewY / vl
                var hz = pal.lightZ / ll + viewZ / vl
                val hl = sqrt(hx * hx + hy * hy + hz * hz)
                if (hl > 0.0001f) {
                    hx /= hl
                    hy /= hl
                    hz /= hl
                    val dot = max(0f, lnx * hx + lny * hy + lnz * hz)
                    val s = dot.pow(gloss).coerceIn(0f, 1f) * spec
                    r += (255f - r) * s
                    g += (246f - g) * s
                    bl += (228f - bl) * s
                }
            }
        }
        var col = Color.rgb(min(255, r.toInt()), min(255, g.toInt()), min(255, bl.toInt()))
        if (emit > 0f) col = mix(col, color, emit.coerceIn(0f, 1f))
        val hazeAmt = ((fz - 35f) / 210f).coerceIn(0f, 0.9f) * (1f - emit.coerceIn(0f, 1f) * 0.75f)
        paint.color = mix(col, pal.fog, hazeAmt)
        path.reset()
        for (i in 0 until n) {
            val k2 = face[i]
            val z = max(mz[k2], -12.5f)
            if (i == 0) path.moveTo(sx(mx[k2], z), sy(my[k2], z))
            else path.lineTo(sx(mx[k2], z), sy(my[k2], z))
        }
        path.close()
        c.drawPath(path, paint)
    }

    /** Eight-corner solid: a bottom rectangle and a top that may be smaller or sloped. */
    private fun hexa(
        c: Canvas, color: Int,
        x0: Float, x1: Float, z0: Float, z1: Float, y0: Float,
        tx0: Float, tx1: Float, tz0: Float, tz1: Float, yRear: Float, yFront: Float,
        gloss: Float = 6f, spec: Float = 0f, emit: Float = 0f
    ) {
        if (wz(x0, z1) < -12f) return
        vn = 0
        v(x0, y0, z0); v(x1, y0, z0); v(x1, y0, z1); v(x0, y0, z1)
        v(tx0, yRear, tz0); v(tx1, yRear, tz0); v(tx1, yFront, tz1); v(tx0, yFront, tz1)
        centre()
        for (i in 0 until 4) {
            val j = (i + 1) % 4
            face[0] = i; face[1] = j; face[2] = j + 4; face[3] = i + 4
            drawFace(c, 4, color, gloss, spec, emit)
        }
        for (i in 0 until 4) face[i] = i + 4
        drawFace(c, 4, color, gloss, spec, emit)
    }

    private fun box(
        c: Canvas, color: Int, x0: Float, x1: Float, y0: Float, y1: Float, z0: Float, z1: Float,
        gloss: Float = 6f, spec: Float = 0f, emit: Float = 0f
    ) = hexa(c, color, x0, x1, z0, z1, y0, x0, x1, z0, z1, y1, y1, gloss, spec, emit)

    /** Cone or pyramid. A value of y1 below y0 makes an upside-down shape. */
    private fun cone(
        c: Canvas, color: Int, x: Float, z: Float, r: Float, y0: Float, y1: Float, sides: Int,
        gloss: Float = 5f, spec: Float = 0f, emit: Float = 0f
    ) {
        vn = 0
        for (i in 0 until sides) {
            val a = i * 6.2832f / sides
            v(x + cos(a) * r, y0, z + sin(a) * r)
        }
        v(x, y1, z)
        centre()
        for (i in 0 until sides) {
            face[0] = i; face[1] = (i + 1) % sides; face[2] = sides
            drawFace(c, 3, color, gloss, spec, emit)
        }
    }

    /** Upright faceted column: exhaust stacks, silos, trunks, poles. */
    private fun column(
        c: Canvas, color: Int, x: Float, z: Float, r: Float, y0: Float, y1: Float,
        sides: Int = 10, gloss: Float = 10f, spec: Float = 0.15f, emit: Float = 0f
    ) {
        val n = sides
        vn = 0
        for (k in 0..1) for (i in 0 until n) {
            val a = i * 6.2832f / n
            v(x + cos(a) * r, if (k == 0) y0 else y1, z + sin(a) * r)
        }
        centre()
        for (i in 0 until n) {
            val j = (i + 1) % n
            face[0] = i; face[1] = j; face[2] = j + n; face[3] = i + n
            drawFace(c, 4, color, gloss, spec, emit)
        }
        for (i in 0 until n) face[i] = i + n
        drawFace(c, n, color, gloss, spec, emit)
    }

    /** Cylinder along X (axles) or Z (tanks, horns). */
    private fun drum(
        c: Canvas, color: Int, a0: Float, a1: Float, m: Float, y: Float, r: Float, alongX: Boolean,
        sides: Int = 10, gloss: Float = 10f, spec: Float = 0.15f, emit: Float = 0f
    ) {
        val n = sides
        vn = 0
        for (k in 0..1) for (i in 0 until n) {
            val a = (i + 0.5f) * 6.2832f / n
            val along = if (k == 0) a0 else a1
            if (alongX) v(along, y + sin(a) * r, m + cos(a) * r)
            else v(m + cos(a) * r, y + sin(a) * r, along)
        }
        centre()
        for (i in 0 until n) {
            val j = (i + 1) % n
            face[0] = i; face[1] = j; face[2] = j + n; face[3] = i + n
            drawFace(c, 4, color, gloss, spec, emit)
        }
        for (i in 0 until n) face[i] = i
        drawFace(c, n, color, gloss, spec, emit)
        for (i in 0 until n) face[i] = i + n
        drawFace(c, n, color, gloss, spec, emit)
    }

    /** Tire with a sidewall and a faceted metal rim. */
    private fun wheel(c: Canvas, x0: Float, x1: Float, z: Float, r: Float = 0.58f, rim: Boolean = true) {
        drum(c, 0xFF171A1F.toInt(), x0, x1, z, r, r, true, 12, 5f, 0f)
        val tread = r - 0.07f
        drum(c, 0xFF22262C.toInt(), x0 + 0.02f, x1 - 0.02f, z, r, tread, true, 12, 4f, 0f)
        if (!rim) return
        val onLeft = x0 < 0f
        val outer = if (onLeft) x0 else x1
        val dir = if (onLeft) -1f else 1f
        val r0 = outer - 0.04f * dir
        val r1 = outer + 0.025f * dir
        val lo = min(r0, r1)
        val hi = max(r0, r1)
        drum(c, 0xFFBFC9D2.toInt(), lo, hi, z, r, r * 0.56f, true, 12, 26f, 0.55f)
        drum(c, 0xFF6F7B86.toInt(), lo - 0.018f * dir, hi + 0.018f * dir, z, r, r * 0.24f, true, 10, 20f, 0.4f)
        for (k in 0 until 5) {
            val a = k * 1.2566f
            val lx = outer + 0.018f * dir
            val ly = r + sin(a) * r * 0.36f
            val lz = z + cos(a) * r * 0.36f
            cylinderDot(c, 0xFF303943.toInt(), lx, ly, lz, dir * 0.02f, 0.045f)
        }
    }

    /** Tiny faceted lug nut on a wheel face. */
    private fun cylinderDot(c: Canvas, color: Int, x: Float, y: Float, z: Float, dirX: Float, r: Float) {
        drum(c, color, x, x + dirX, z, y, r, true, 6, 14f, 0.3f)
    }

    /** Square prism between any two local points. Used for cables, blades and braces. */
    private fun beam(
        c: Canvas, color: Int, x1: Float, y1: Float, z1: Float, x2: Float, y2: Float, z2: Float,
        thick: Float, gloss: Float = 6f, spec: Float = 0f, emit: Float = 0f
    ) {
        val ax = wx(x1, z1); val ay = y1; val az = wz(x1, z1)
        val bx = wx(x2, z2); val by = y2; val bz = wz(x2, z2)
        var dx = bx - ax; var dy = by - ay; var dz = bz - az
        val len = sqrt(dx * dx + dy * dy + dz * dz)
        if (len < 0.0001f) return
        dx /= len; dy /= len; dz /= len
        val refX = if (abs(dy) > 0.92f) 1f else 0f
        val refY = if (abs(dy) > 0.92f) 0f else 1f
        // u = d x ref
        var ux = dy * 0f - dz * refY
        var uy = dz * refX - dx * 0f
        var uz = dx * refY - dy * refX
        val ul = sqrt(ux * ux + uy * uy + uz * uz).coerceAtLeast(0.0001f)
        ux /= ul; uy /= ul; uz /= ul
        // v = d x u
        val vx2 = dy * uz - dz * uy
        val vy2 = dz * ux - dx * uz
        val vz2 = dx * uy - dy * ux
        vn = 0
        for (end in 0..1) {
            val px = if (end == 0) ax else bx
            val py = if (end == 0) ay else by
            val pz = if (end == 0) az else bz
            setV(px - ux * thick - vx2 * thick, py - uy * thick - vy2 * thick, pz - uz * thick - vz2 * thick)
            setV(px + ux * thick - vx2 * thick, py + uy * thick - vy2 * thick, pz + uz * thick - vz2 * thick)
            setV(px + ux * thick + vx2 * thick, py + uy * thick + vy2 * thick, pz + uz * thick + vz2 * thick)
            setV(px - ux * thick + vx2 * thick, py - uy * thick + vy2 * thick, pz - uz * thick + vz2 * thick)
        }
        centre()
        for (i in 0 until 4) {
            val j = (i + 1) % 4
            face[0] = i; face[1] = j; face[2] = j + 4; face[3] = i + 4
            drawFace(c, 4, color, gloss, spec, emit)
        }
        for (i in 0 until 4) face[i] = i
        drawFace(c, 4, color, gloss, spec, emit)
        for (i in 0 until 4) face[i] = i + 4
        drawFace(c, 4, color, gloss, spec, emit)
    }

    /** A gable roof: the top ridge runs along Z at the middle of the footprint. */
    private fun gable(c: Canvas, color: Int, x0: Float, x1: Float, z0: Float, z1: Float, y0: Float, y1: Float) {
        val m = (z0 + z1) / 2f
        hexa(c, color, x0, x1, z0, z1, y0, x0, x1, m - 0.05f, m + 0.05f, y1, y1, 8f, 0.05f)
    }

    /** Soft halo around a local model point. */
    private fun glowLocal(c: Canvas, lx: Float, y: Float, lz: Float, radius: Float, color: Int, alpha: Int) {
        val z = wz(lx, lz)
        if (z < -10f) return
        val px = sx(wx(lx, lz), z)
        val py = sy(y, z)
        val r = radius * focal / (max(z, -8f) + camBack)
        paint.color = Color.argb(alpha / 4, Color.red(color), Color.green(color), Color.blue(color))
        c.drawCircle(px, py, r * 2.2f, paint)
        paint.color = Color.argb(alpha / 2, Color.red(color), Color.green(color), Color.blue(color))
        c.drawCircle(px, py, r * 1.3f, paint)
        paint.color = Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color))
        c.drawCircle(px, py, r * 0.62f, paint)
    }

    private fun glowAt(c: Canvas, worldX: Float, y: Float, z: Float, radius: Float, color: Int, alpha: Int) {
        if (z < -10f) return
        val px = sx(worldX, z)
        val py = sy(y, z)
        val r = radius * focal / (max(z, -8f) + camBack)
        paint.color = Color.argb(alpha / 4, Color.red(color), Color.green(color), Color.blue(color))
        c.drawCircle(px, py, r * 2.2f, paint)
        paint.color = Color.argb(alpha / 2, Color.red(color), Color.green(color), Color.blue(color))
        c.drawCircle(px, py, r * 1.3f, paint)
        paint.color = Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color))
        c.drawCircle(px, py, r * 0.62f, paint)
    }

    private fun glowScreen(c: Canvas, x: Float, y: Float, radius: Float, color: Int, alpha: Int) {
        paint.color = Color.argb(alpha / 4, Color.red(color), Color.green(color), Color.blue(color))
        c.drawCircle(x, y, radius * 2.2f, paint)
        paint.color = Color.argb(alpha / 2, Color.red(color), Color.green(color), Color.blue(color))
        c.drawCircle(x, y, radius * 1.3f, paint)
        paint.color = Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color))
        c.drawCircle(x, y, radius * 0.62f, paint)
    }

    /** Dark soft shape on the ground. Points are local x,z pairs. */
    private fun shadowPoly(c: Canvas, pts: FloatArray, color: Int) {
        paint.color = color
        path.reset()
        var i = 0
        while (i < pts.size) {
            val x = wx(pts[i], pts[i + 1])
            val z = wz(pts[i], pts[i + 1])
            if (i == 0) path.moveTo(sx(x, max(z, -5f)), sy(0f, max(z, -5f)))
            else path.lineTo(sx(x, max(z, -5f)), sy(0f, max(z, -5f)))
            i += 2
        }
        path.close()
        c.drawPath(path, paint)
    }

    private fun shadow(c: Canvas, x0: Float, x1: Float, z0: Float, z1: Float) {
        ground(c, 0x22000000, x0 - 0.35f, x1 + 0.35f, z0 - 0.35f, z1 + 0.35f)
        ground(c, 0x42000000, x0, x1, z0, z1)
    }

    // ================= VEHICLES =================
    private fun drawTruck(c: Canvas) {
        val yaw = sideSpeed * 0.022f + spinSide * sin(spinTime * 2.85f) * 0.42f
        at(truckX, 0f, yaw, 3.5f)
        bodyRoll = roll
        bodyLift = heave

        val blue = 0xFF1B5FC4.toInt()
        val blueHi = 0xFF3E86EA.toInt()
        val deep = 0xFF0F377E.toInt()
        val dark = 0xFF191D24.toInt()
        val black = 0xFF0C0F14.toInt()
        val chrome = 0xFFD8E1E8.toInt()
        val glass = 0xFF12304A.toInt()
        val amber = 0xFFFFB225.toInt()
        val lamp = 0xFFFFF1C4.toInt()

        // Layered shadow anchors the long rig to the road.
        shadowPoly(c, floatArrayOf(
            -1.7f, -0.75f, 1.7f, -0.75f, 2.02f, 1.6f, 1.72f, 7.2f,
            1.0f, 7.85f, -1.0f, 7.85f, -1.72f, 7.2f, -2.02f, 1.6f
        ), 0x26000000)
        shadowPoly(c, floatArrayOf(
            -1.25f, -0.62f, 1.32f, -0.62f, 1.58f, 1.55f, 1.36f, 7.25f,
            0.86f, 7.62f, -0.9f, 7.62f, -1.38f, 7.25f, -1.58f, 1.55f
        ), 0x5A000000)

        // Chassis rails, front axle and front wheels.
        box(c, dark, -0.72f, 0.72f, 0.62f, 1.0f, -0.35f, 7.3f, 8f)
        box(c, black, -1.26f, 1.26f, 0.46f, 0.58f, 6.46f, 6.64f, 8f)
        wheel(c, -1.38f, -0.88f, 6.55f, 0.58f, true)
        wheel(c, 0.88f, 1.38f, 6.55f, 0.58f, true)

        // Front bumper, air dam and fog lamps.
        box(c, chrome, -1.38f, 1.38f, 0.46f, 0.9f, 7.46f, 7.88f, 30f, 0.62f)
        box(c, deep, -1.28f, 1.28f, 0.28f, 0.46f, 7.55f, 7.82f, 14f, 0.2f)
        box(c, black, -1.4f, 1.4f, 0.34f, 0.44f, 7.86f, 7.92f, 10f)
        for (s in floatArrayOf(-1f, 1f)) {
            val lo = min(s * 0.94f, s * 1.14f)
            val hi = max(s * 0.94f, s * 1.14f)
            box(c, lamp, lo, hi, 0.58f, 0.76f, 7.87f, 7.93f, 24f, 0.35f, 0.75f)
        }

        // Chrome grille with horizontal bars.
        box(c, chrome, -0.72f, 0.72f, 1.02f, 2.08f, 7.04f, 7.34f, 24f, 0.45f)
        box(c, black, -0.62f, 0.62f, 1.1f, 2.0f, 7.33f, 7.42f, 10f)
        for (k in 0 until 5) {
            val y = 1.17f + k * 0.16f
            box(c, chrome, -0.58f, 0.58f, y, y + 0.055f, 7.41f, 7.47f, 28f, 0.55f)
        }

        // Long faceted hood, side vents and chrome ornament.
        hexa(c, blue, -0.94f, 0.94f, 4.78f, 7.26f, 1.0f,
            -0.7f, 0.7f, 4.78f, 7.18f, 2.24f, 2.05f, 24f, 0.4f)
        for (s in floatArrayOf(-1f, 1f)) {
            box(c, black, min(s * 0.77f, s * 0.84f), max(s * 0.77f, s * 0.84f),
                1.45f, 1.72f, 5.95f, 6.9f, 8f)
            for (k in 0 until 3) {
                val y = 1.51f + k * 0.06f
                box(c, chrome, min(s * 0.82f, s * 0.86f), max(s * 0.82f, s * 0.86f),
                    y, y + 0.035f, 6.02f, 6.82f, 24f, 0.4f)
            }
        }
        box(c, chrome, -0.07f, 0.07f, 2.0f, 2.22f, 7.04f, 7.3f, 30f, 0.6f)
        box(c, chrome, -0.18f, 0.18f, 2.14f, 2.2f, 7.2f, 7.36f, 30f, 0.6f)

        // Wide front fenders and stacked headlamp clusters.
        for (s in floatArrayOf(-1f, 1f)) {
            val lo = min(s * 0.78f, s * 1.34f)
            val hi = max(s * 0.78f, s * 1.34f)
            hexa(c, blue, lo, hi, 5.62f, 7.38f, 1.0f, lo, hi, 5.88f, 7.12f,
                1.62f, 1.36f, 24f, 0.4f)
            val lx0 = min(s * 0.84f, s * 1.22f)
            val lx1 = max(s * 0.84f, s * 1.22f)
            box(c, chrome, lx0, lx1, 1.0f, 1.33f, 7.35f, 7.44f, 24f, 0.5f)
            box(c, lamp, lx0 + 0.04f, lx1 - 0.04f, 1.04f, 1.29f, 7.42f, 7.47f,
                36f, 0.55f, if (headlights) 0.88f else 0.32f)
        }

        // Cab, sloped roof, panoramic windscreen and visor.
        box(c, blue, -1.22f, 1.22f, 1.0f, 2.2f, 3.25f, 4.86f, 24f, 0.4f)
        hexa(c, blueHi, -1.22f, 1.22f, 3.25f, 4.86f, 2.2f,
            -1.02f, 1.02f, 3.36f, 4.42f, 2.86f, 2.86f, 24f, 0.42f)
        hexa(c, glass, -1.1f, 1.1f, 4.78f, 4.88f, 2.23f,
            -0.92f, 0.92f, 4.4f, 4.49f, 2.83f, 2.83f, 54f, 0.6f, 0.06f)
        beam(c, black, 0f, 2.26f, 4.91f, 0f, 2.82f, 4.5f, 0.035f, 8f)
        box(c, deep, -1.27f, 1.27f, 2.8f, 2.9f, 4.36f, 4.98f, 20f, 0.25f)
        for (lx in floatArrayOf(-0.88f, -0.44f, 0f, 0.44f, 0.88f)) {
            box(c, amber, lx - 0.045f, lx + 0.045f, 2.9f, 2.97f, 4.42f, 4.52f, 20f, 0.2f, 0.8f)
        }
        for (s in floatArrayOf(-1f, 1f)) {
            box(c, black, min(s * 1.215f, s * 1.245f), max(s * 1.215f, s * 1.245f),
                1.98f, 2.72f, 3.95f, 4.74f, 8f)
            box(c, glass, min(s * 1.24f, s * 1.26f), max(s * 1.24f, s * 1.26f),
                2.03f, 2.67f, 4.02f, 4.68f, 44f, 0.55f, 0.05f)
            box(c, deep, min(s * 1.215f, s * 1.235f), max(s * 1.215f, s * 1.235f),
                1.0f, 2.08f, 3.6f, 3.66f, 10f)
            box(c, chrome, min(s * 1.22f, s * 1.27f), max(s * 1.22f, s * 1.27f),
                1.92f, 1.99f, 3.78f, 4.0f, 24f, 0.5f)
            // Chrome mirror arms and dark mirror housings.
            beam(c, chrome, s * 1.2f, 2.52f, 4.6f, s * 1.7f, 2.48f, 4.74f, 0.035f, 26f, 0.5f)
            beam(c, chrome, s * 1.2f, 2.12f, 4.62f, s * 1.7f, 2.16f, 4.74f, 0.03f, 26f, 0.5f)
            box(c, dark, min(s * 1.68f, s * 1.86f), max(s * 1.68f, s * 1.86f),
                2.08f, 2.6f, 4.68f, 4.82f, 12f, 0.2f)
        }

        // Raised sleeper with an aero roof fairing.
        box(c, deep, -1.25f, 1.25f, 1.0f, 3.06f, 1.92f, 3.3f, 22f, 0.3f)
        box(c, blue, -1.02f, 1.02f, 1.2f, 2.96f, 1.87f, 1.94f, 24f, 0.35f)
        box(c, chrome, -1.25f, 1.25f, 1.48f, 1.6f, 1.87f, 1.95f, 28f, 0.5f)
        box(c, black, -0.68f, 0.68f, 2.04f, 2.78f, 1.84f, 1.92f, 8f)
        box(c, glass, -0.6f, 0.6f, 2.1f, 2.72f, 1.82f, 1.89f, 48f, 0.55f, 0.05f)
        for (s in floatArrayOf(-1f, 1f)) {
            box(c, glass, min(s * 1.24f, s * 1.28f), max(s * 1.24f, s * 1.28f),
                2.1f, 2.68f, 2.15f, 2.95f, 42f, 0.5f, 0.04f)
        }
        hexa(c, blueHi, -1.25f, 1.25f, 1.92f, 3.3f, 3.06f,
            -0.92f, 0.92f, 2.25f, 3.3f, 3.44f, 3.44f, 24f, 0.42f)
        for (lx in floatArrayOf(-0.72f, -0.36f, 0f, 0.36f, 0.72f)) {
            box(c, amber, lx - 0.045f, lx + 0.045f, 3.44f, 3.51f, 3.0f, 3.24f, 20f, 0.2f, 0.8f)
        }

        // Chrome fuel tanks, straps and cab steps.
        for (s in floatArrayOf(-1f, 1f)) {
            drum(c, chrome, 2.35f, 4.25f, s * 1.12f, 0.82f, 0.38f, false, 12, 30f, 0.62f)
            for (z in floatArrayOf(2.66f, 3.86f)) {
                drum(c, dark, z, z + 0.09f, s * 1.13f, 0.82f, 0.397f, false, 12, 10f, 0.15f)
            }
            box(c, dark, min(s * 1.02f, s * 1.5f), max(s * 1.02f, s * 1.5f),
                0.34f, 0.46f, 4.28f, 4.85f, 10f)
        }

        // Tall chrome exhaust stacks with heat shields.
        for (s in floatArrayOf(-1f, 1f)) {
            column(c, chrome, s * 1.36f, 2.05f, 0.145f, 1.0f, 4.2f, 10, 30f, 0.65f)
            column(c, dark, s * 1.36f, 2.05f, 0.175f, 1.85f, 2.9f, 10, 10f, 0.2f)
            column(c, chrome, s * 1.36f, 2.05f, 0.172f, 4.14f, 4.23f, 10, 30f, 0.65f)
            column(c, black, s * 1.36f, 2.05f, 0.11f, 4.23f, 4.25f, 8, 4f, 0f)
        }

        // Rear axle, dual wheels, fenders, flaps and lamps.
        box(c, black, -1.28f, 1.28f, 0.46f, 0.58f, 1.26f, 1.44f, 8f)
        for (z in floatArrayOf(1.35f, 0.05f)) {
            wheel(c, -1.08f, -0.64f, z, 0.58f, false)
            wheel(c, 0.64f, 1.08f, z, 0.58f, false)
            wheel(c, -1.44f, -0.96f, z, 0.58f, true)
            wheel(c, 0.96f, 1.44f, z, 0.58f, true)
        }
        box(c, 0xFF353C45.toInt(), -0.72f, 0.72f, 1.0f, 1.1f, -0.35f, 1.92f, 16f, 0.25f)
        hexa(c, dark, -0.64f, 0.64f, -0.5f, 0.86f, 1.1f,
            -0.42f, 0.42f, -0.36f, 0.7f, 1.21f, 1.21f, 20f, 0.3f)
        box(c, chrome, -0.12f, 0.12f, 1.21f, 1.26f, 0.05f, 0.3f, 26f, 0.55f)
        val tail = if (braking) 0xFFFF3D4B.toInt() else 0xFFC4232D.toInt()
        val tailEmit = if (braking) 1f else 0.55f
        for (s in floatArrayOf(-1f, 1f)) {
            val fx0 = min(s * 0.72f, s * 1.5f)
            val fx1 = max(s * 0.72f, s * 1.5f)
            hexa(c, blue, fx0, fx1, -0.55f, 1.95f, 1.26f,
                min(s * 0.72f, s * 1.42f), max(s * 0.72f, s * 1.42f), -0.35f, 1.75f,
                1.46f, 1.46f, 22f, 0.35f)
            box(c, black, min(s * 0.84f, s * 1.37f), max(s * 0.84f, s * 1.37f),
                0.25f, 0.92f, -0.86f, -0.79f, 5f)
            box(c, 0xFFE5DED0.toInt(), min(s * 0.86f, s * 1.35f), max(s * 0.86f, s * 1.35f),
                0.27f, 0.35f, -0.88f, -0.83f, 6f)
            box(c, black, min(s * 0.82f, s * 1.25f), max(s * 0.82f, s * 1.25f),
                0.98f, 1.24f, -0.83f, -0.72f, 12f)
            box(c, tail, min(s * 0.86f, s * 1.2f), max(s * 0.86f, s * 1.2f),
                1.02f, 1.2f, -0.86f, -0.8f, 30f, 0.4f, tailEmit)
        }
        box(c, 0xFFE8E2D4.toInt(), -0.23f, 0.23f, 0.84f, 1.06f, -0.81f, -0.77f, 12f, 0.2f, 0.15f)

        // Damage becomes visible as the run goes on.
        if (damage > 15f) {
            box(c, deep, -0.5f, -0.1f, 2.09f, 2.17f, 5.55f, 6.05f, 14f, 0.2f)
        }
        if (damage > 35f) {
            beam(c, 0xFFDDE7EF.toInt(), -0.72f, 2.36f, 4.84f, -0.34f, 2.62f, 4.64f, 0.02f, 20f, 0.4f, 0.2f)
            beam(c, 0xFFDDE7EF.toInt(), -0.34f, 2.62f, 4.64f, -0.08f, 2.48f, 4.76f, 0.016f, 20f, 0.4f, 0.2f)
        }
        if (damage > 65f) {
            box(c, 0xFF24262A.toInt(), -0.55f, 0.35f, 2.86f, 2.9f, 3.5f, 4.0f, 6f)
            box(c, 0xFF24262A.toInt(), 0.15f, 0.62f, 2.13f, 2.2f, 5.0f, 5.5f, 10f)
        }

        if (boosting && screen == Screen.PLAY) {
            for (s in floatArrayOf(-1f, 1f)) {
                val top = 4.75f + Random.nextFloat() * 0.95f
                cone(c, 0xFFFF6A00.toInt(), s * 1.36f, 2.05f, 0.22f, 4.26f, top, 6, 4f, 0f, 0.95f)
                cone(c, 0xFFFFE082.toInt(), s * 1.36f, 2.05f, 0.11f, 4.26f, top - 0.35f, 6, 4f, 0f, 0.95f)
            }
        }

        // Emissive glows: tail lamps, headlamps and clearance markers.
        val night = pal.night
        val tailAlpha = ((0.34f + night * 0.5f + if (braking) 0.25f else 0f) * 255f).toInt().coerceIn(60, 245)
        for (s in floatArrayOf(-1f, 1f)) {
            box(c, lamp, min(s * 0.88f, s * 1.18f), max(s * 0.88f, s * 1.18f),
                1.59f, 1.67f, 7.52f, 7.8f, 30f, 0.4f, if (headlights) 0.95f else 0.25f)
            glowLocal(c, s * 1.02f, 1.62f, 7.55f, 0.42f, lamp,
                if (headlights) (160 + night * 80).toInt().coerceAtMost(245) else 70)
            glowLocal(c, s * 1.04f, 1.1f, -0.89f, 0.42f, if (braking) 0xFFFF4650.toInt() else 0xFFFF3038.toInt(), tailAlpha)
        }
        if (night > 0.15f) {
            glowLocal(c, 0f, 3.56f, 3.12f, 0.85f, amber, (night * 75).toInt())
        }
        if (honkTime > 0f) text(c, "HONK!", sx(truckX, 3f), sy(6f, 3f), 34f, Color.WHITE)
    }

    /** Flashing red/blue roof bar with real light halos. */
    private fun policeLightBar(c: Canvas, roofY: Float, halfW: Float, zMid: Float, wrecked: Boolean) {
        val bw = min(0.78f, halfW * 0.72f)
        val z0 = zMid - 0.23f
        val z1 = zMid + 0.23f
        val barY = roofY + 0.02f
        val redActive = ((runTime * 6f).toInt() % 2) == 0
        box(c, 0xFF181C22.toInt(), -bw, bw, barY, barY + 0.08f, z0, z1, 12f, 0.2f)
        val red = when { wrecked -> 0xFF571A1A.toInt(); redActive -> 0xFFFF3030.toInt(); else -> 0xFF7A1717.toInt() }
        val blue = when { wrecked -> 0xFF1A2A58.toInt(); !redActive -> 0xFF2F6BFF.toInt(); else -> 0xFF1A2A7A.toInt() }
        box(c, red, -bw + 0.04f, -0.07f, barY + 0.08f, barY + 0.21f, z0 + 0.04f, z1 - 0.04f,
            28f, 0.45f, if (wrecked || !redActive) 0.55f else 1f)
        box(c, blue, 0.07f, bw - 0.04f, barY + 0.08f, barY + 0.21f, z0 + 0.04f, z1 - 0.04f,
            28f, 0.45f, if (wrecked || redActive) 0.55f else 1f)
        box(c, 0xFFE7EDF2.toInt(), -0.06f, 0.06f, barY + 0.08f, barY + 0.16f, z0 + 0.06f, z1 - 0.06f,
            26f, 0.35f, if (wrecked) 0.1f else 0.7f)
        if (!wrecked) {
            val base = (0.45f + pal.night * 0.55f) * 220f
            val glowX = bw * 0.52f
            glowLocal(c, -glowX, barY + 0.15f, zMid, 0.52f, 0xFFFF3030.toInt(),
                (if (redActive) base else base * 0.35f).toInt().coerceIn(40, 235))
            glowLocal(c, glowX, barY + 0.15f, zMid, 0.52f, 0xFF3A78FF.toInt(),
                (if (!redActive) base else base * 0.35f).toInt().coerceIn(40, 235))
        }
    }

    private fun drawPoliceCar(
        c: Canvas, x: Float, z: Float, yaw: Float, kind: Int, wrecked: Boolean, hop: Float = 0f
    ) {
        at(x, z, yaw)
        val black = 0xFF141920.toInt()
        val white = 0xFFE9EDF0.toInt()
        val blueStripe = 0xFF2050A8.toInt()
        val glass = 0xFF12304A.toInt()
        val dark = 0xFF1B212A.toInt()
        val steel = 0xFF55616E.toInt()
        val lamp = 0xFFFFF1C4.toInt()
        val redLamp = 0xFFFF3038.toInt()
        val hw = if (kind == 2) 1.3f else 1.1f
        val hl = if (kind == 2) 3f else 2.6f
        val wr = if (kind == 2) 0.52f else 0.4f

        shadowPoly(c, floatArrayOf(
            -hw - 0.35f, -hl - 0.25f, hw + 0.55f, -hl - 0.25f,
            hw + 0.75f, hl + 0.15f, -hw - 0.15f, hl + 0.45f
        ), 0x24000000)
        shadowPoly(c, floatArrayOf(-hw, -hl, hw + 0.15f, -hl, hw + 0.25f, hl, -hw, hl), 0x5A000000)

        bodyLift = hop
        liftAll = true
        val wzRear = -hl + 0.86f
        val wzFront = hl - 0.86f

        // Wheels first: bodywork covers their inner edges.
        wheel(c, -hw - 0.1f, -hw + 0.26f, wzFront, wr, true)
        wheel(c, hw - 0.26f, hw + 0.1f, wzFront, wr, true)

        if (kind == 0) {
            // ---- Interceptor sedan ----
            box(c, steel, -0.62f, 0.62f, 0.42f, 0.62f, hl + 0.02f, hl + 0.17f, 16f, 0.3f)
            for (sx2 in floatArrayOf(-0.52f, 0.52f)) {
                box(c, dark, sx2 - 0.055f, sx2 + 0.055f, 0.42f, 1.0f, hl + 0.07f, hl + 0.16f, 12f, 0.25f)
            }
            box(c, dark, -hw + 0.05f, hw - 0.05f, 0.36f, 0.55f, -hl - 0.1f, -hl + 0.06f, 10f, 0.25f)
            // Low body, front hood and rear deck.
            box(c, black, -hw, hw, 0.42f, 0.95f, -hl, hl, 22f, 0.36f)
            for (s in floatArrayOf(-1f, 1f)) {
                box(c, white, min(s * (hw - 0.02f), s * (hw + 0.022f)), max(s * (hw - 0.02f), s * (hw + 0.022f)),
                    0.48f, 0.93f, -0.98f, 0.92f, 22f, 0.32f)
                box(c, blueStripe, min(s * (hw + 0.015f), s * (hw + 0.032f)), max(s * (hw + 0.015f), s * (hw + 0.032f)),
                    0.57f, 0.65f, -hl + 0.15f, hl - 0.12f, 18f, 0.25f)
                box(c, blueStripe, min(s * (hw + 0.016f), s * (hw + 0.03f)), max(s * (hw + 0.016f), s * (hw + 0.03f)),
                    0.85f, 0.89f, -0.6f, 0.3f, 18f, 0.25f)
                box(c, lamp, min(s * 0.6f, s * 0.86f), max(s * 0.6f, s * 0.86f), 0.7f, 0.85f, hl, hl + 0.035f,
                    30f, 0.5f, if (wrecked) 0.12f else 0.85f)
                box(c, if (wrecked) 0xFF5A2020.toInt() else redLamp, min(s * 0.58f, s * 0.86f), max(s * 0.58f, s * 0.86f),
                    0.7f, 0.86f, -hl - 0.04f, -hl, 30f, 0.4f, if (wrecked) 0.2f else 0.8f)
                // Mirrors and a pillar spotlight.
                box(c, dark, min(s * (hw + 0.03f), s * (hw + 0.19f)), max(s * (hw + 0.03f), s * (hw + 0.19f)),
                    0.99f, 1.09f, 0.58f, 0.74f, 12f, 0.2f)
                box(c, 0xFFBFC9D2.toInt(), min(s * (hw + 0.1f), s * (hw + 0.17f)), max(s * (hw + 0.1f), s * (hw + 0.17f)),
                    0.94f, 1.09f, 0.98f, 1.06f, 26f, 0.5f)
            }
            // Rear wheels over the body edge, then the cabin.
            wheel(c, -hw - 0.1f, -hw + 0.26f, wzRear, wr, true)
            wheel(c, hw - 0.26f, hw + 0.1f, wzRear, wr, true)
            hexa(c, glass, -0.94f, 0.94f, -1.36f, 1.06f, 0.94f,
                -0.8f, 0.8f, -0.95f, 0.45f, 1.6f, 1.6f, 44f, 0.55f, 0.04f)
            for (s in floatArrayOf(-1f, 1f)) {
                beam(c, white, s * 0.925f, 0.97f, -0.28f, s * 0.805f, 1.6f, -0.25f, 0.055f, 20f, 0.25f)
                beam(c, white, s * 0.925f, 0.97f, 0.72f, s * 0.805f, 1.6f, 0.42f, 0.055f, 20f, 0.25f)
            }
            box(c, white, -0.82f, 0.82f, 1.56f, 1.66f, -1.0f, 0.5f, 22f, 0.28f)
            policeLightBar(c, 1.67f, hw, -0.12f, wrecked)
        } else if (kind == 1) {
            // ---- Heavy SUV ----
            box(c, steel, -0.64f, 0.64f, 0.48f, 0.68f, hl + 0.02f, hl + 0.16f, 16f, 0.3f)
            for (sx2 in floatArrayOf(-0.54f, 0.54f)) {
                box(c, dark, sx2 - 0.06f, sx2 + 0.06f, 0.46f, 1.14f, hl + 0.07f, hl + 0.17f, 12f, 0.25f)
            }
            box(c, dark, -hw + 0.04f, hw - 0.04f, 0.42f, 0.62f, -hl - 0.1f, -hl + 0.06f, 10f, 0.25f)
            box(c, black, -hw, hw, 0.48f, 1.24f, -hl, hl, 22f, 0.36f)
            hexa(c, black, -0.88f, 0.88f, 1.3f, hl, 1.24f,
                -0.82f, 0.82f, 1.55f, hl - 0.12f, 1.34f, 1.3f, 20f, 0.32f)
            for (s in floatArrayOf(-1f, 1f)) {
                box(c, white, min(s * (hw - 0.02f), s * (hw + 0.022f)), max(s * (hw - 0.02f), s * (hw + 0.022f)),
                    0.54f, 1.2f, -1.4f, 1.2f, 22f, 0.32f)
                box(c, blueStripe, min(s * (hw + 0.015f), s * (hw + 0.032f)), max(s * (hw + 0.015f), s * (hw + 0.032f)),
                    0.64f, 0.73f, -hl + 0.15f, hl - 0.12f, 18f, 0.25f)
                box(c, lamp, min(s * 0.66f, s * 0.9f), max(s * 0.66f, s * 0.9f), 0.8f, 0.98f, hl, hl + 0.035f,
                    30f, 0.5f, if (wrecked) 0.12f else 0.85f)
                box(c, if (wrecked) 0xFF5A2020.toInt() else redLamp, min(s * 0.7f, s * 0.94f), max(s * 0.7f, s * 0.94f),
                    0.82f, 1.02f, -hl - 0.04f, -hl, 30f, 0.4f, if (wrecked) 0.2f else 0.8f)
                box(c, dark, min(s * (hw + 0.03f), s * (hw + 0.2f)), max(s * (hw + 0.03f), s * (hw + 0.2f)),
                    1.28f, 1.4f, 0.72f, 0.9f, 12f, 0.2f)
                box(c, 0xFFBFC9D2.toInt(), min(s * (hw + 0.1f), s * (hw + 0.18f)), max(s * (hw + 0.1f), s * (hw + 0.18f)),
                    1.24f, 1.42f, 1.16f, 1.24f, 26f, 0.5f)
            }
            wheel(c, -hw - 0.1f, -hw + 0.26f, wzRear, wr, true)
            wheel(c, hw - 0.26f, hw + 0.1f, wzRear, wr, true)
            // Tall glasshouse, white roof and roof rails.
            hexa(c, glass, -0.98f, 0.98f, -2.05f, 1.34f, 1.24f,
                -0.88f, 0.88f, -1.72f, 0.96f, 2.0f, 2.0f, 44f, 0.55f, 0.04f)
            for (s in floatArrayOf(-1f, 1f)) {
                beam(c, white, s * 0.99f, 1.27f, -1.55f, s * 0.885f, 2.0f, -1.52f, 0.06f, 20f, 0.25f)
                beam(c, white, s * 0.99f, 1.27f, -0.3f, s * 0.885f, 2.0f, -0.27f, 0.06f, 20f, 0.25f)
                beam(c, white, s * 0.99f, 1.27f, 0.95f, s * 0.885f, 2.0f, 0.82f, 0.06f, 20f, 0.25f)
                box(c, dark, min(s * 0.72f, s * 0.79f), max(s * 0.72f, s * 0.79f), 2.06f, 2.12f, -1.62f, 0.84f, 14f, 0.2f)
            }
            box(c, white, -0.9f, 0.9f, 1.96f, 2.07f, -1.8f, 0.98f, 22f, 0.28f)
            // Tailgate-mounted spare wheel.
            drum(c, 0xFF171A1F.toInt(), -hl - 0.14f, -hl - 0.02f, 0f, 1.16f, 0.43f, false, 12, 6f, 0f)
            drum(c, 0xFFBFC9D2.toInt(), -hl - 0.17f, -hl - 0.13f, 0f, 1.16f, 0.24f, false, 10, 24f, 0.5f)
            policeLightBar(c, 2.07f, hw, -0.3f, wrecked)
        } else {
            // ---- Armored response vehicle ----
            box(c, steel, -1.12f, 1.12f, 0.46f, 0.9f, hl - 0.06f, hl + 0.32f, 18f, 0.3f)
            hexa(c, 0xFF677684.toInt(), -1.26f, 1.26f, hl, hl + 0.24f, 0.46f,
                -1.08f, 1.08f, hl + 0.04f, hl + 0.5f, 1.25f, 0.58f, 20f, 0.3f)
            box(c, 0xFF2A323B.toInt(), -hw - 0.03f, hw + 0.03f, 0.32f, 0.72f, -hl + 0.15f, hl - 0.15f, 10f, 0.15f)
            box(c, 0xFF313C47.toInt(), -hw, hw, 0.52f, 1.64f, -hl, hl, 20f, 0.28f)
            wheel(c, -hw - 0.12f, -hw + 0.26f, wzRear, wr, true)
            wheel(c, hw - 0.26f, hw + 0.12f, wzRear, wr, true)
            hexa(c, 0xFF3A4652.toInt(), -1.25f, 1.25f, -2.25f, 1.72f, 1.64f,
                -0.95f, 0.95f, -1.7f, 0.9f, 2.5f, 2.5f, 22f, 0.3f)
            // Side armor panels, rivet lines and livery stripe.
            for (s in floatArrayOf(-1f, 1f)) {
                box(c, 0xFF424E5A.toInt(), min(s * (hw - 0.02f), s * (hw + 0.03f)), max(s * (hw - 0.02f), s * (hw + 0.03f)),
                    0.86f, 1.56f, -1.6f, 1.3f, 18f, 0.22f)
                box(c, blueStripe, min(s * (hw + 0.02f), s * (hw + 0.04f)), max(s * (hw + 0.02f), s * (hw + 0.04f)),
                    1.02f, 1.12f, -hl + 0.25f, hl - 0.3f, 18f, 0.25f)
                box(c, if (wrecked) 0xFF4A1C1C.toInt() else redLamp, min(s * 0.98f, s * 1.2f), max(s * 0.98f, s * 1.2f),
                    0.98f, 1.2f, -hl - 0.04f, -hl, 28f, 0.4f, if (wrecked) 0.2f else 0.8f)
                box(c, if (wrecked) 0xFF4D4325.toInt() else lamp, min(s * 0.88f, s * 1.08f), max(s * 0.88f, s * 1.08f),
                    0.98f, 1.14f, hl + 0.5f, hl + 0.54f, 28f, 0.4f, if (wrecked) 0.12f else 0.8f)
            }
            // Rear door seam and narrow firing slit.
            box(c, 0xFF1E262E.toInt(), -0.04f, 0.04f, 0.58f, 1.6f, -hl - 0.03f, -hl + 0.02f, 10f, 0.2f)
            box(c, 0xFF0D1822.toInt(), -0.72f, 0.72f, 1.98f, 2.16f, -2.02f, -1.86f, 36f, 0.5f, 0.04f)
            box(c, 0xFF0D1822.toInt(), -0.72f, 0.72f, 1.95f, 2.14f, 1.4f, 1.62f, 36f, 0.5f, 0.04f)
            for (sx2 in floatArrayOf(-0.45f, 0f, 0.45f)) {
                box(c, 0xFF202830.toInt(), sx2 - 0.225f, sx2 + 0.225f, 2.5f, 2.58f, -0.56f, 0.04f, 14f, 0.2f)
            }
            policeLightBar(c, 2.5f, hw, -0.28f, wrecked)
        }

        if (!wrecked) {
            val night = pal.night
            val tailAlpha = ((0.3f + night * 0.5f) * 255f).toInt().coerceIn(60, 220)
            val lx = if (kind == 2) 1.05f else 0.76f
            glowLocal(c, -lx, if (kind == 2) 1.09f else 0.8f, -hl - 0.06f, 0.32f, redLamp, tailAlpha)
            glowLocal(c, lx, if (kind == 2) 1.09f else 0.8f, -hl - 0.06f, 0.32f, redLamp, tailAlpha)
        }
        liftAll = false
    }

    // ----- hazard drawing -----
    private fun drawStrip(c: Canvas, st: Strip) {
        val z = st.s - viewDist
        val x = lanes[st.lane]
        val flash = ((runTime * 8f).toInt() % 2) == 0
        val lamp = if (flash) 0xFFFF2626.toInt() else 0xFF701313.toInt()
        ground(c, 0x26000000, x - 2.05f, x + 2.05f, z - 0.85f, z + 0.85f)
        ground(c, 0xFF181A1E.toInt(), x - 1.84f, x + 1.84f, z - 0.52f, z + 0.52f)
        ground(c, 0xFFE0B22E.toInt(), x - 1.72f, x + 1.72f, z - 0.48f, z - 0.38f)
        ground(c, 0xFFE0B22E.toInt(), x - 1.72f, x + 1.72f, z + 0.38f, z + 0.48f)
        at(x, z)
        box(c, 0xFF30343A.toInt(), -1.72f, 1.72f, 0.02f, 0.11f, -0.46f, 0.46f, 8f)
        for (n in -3..3) {
            cone(c, 0xFFE7ECF0.toInt(), n * 0.5f, 0f, 0.17f, 0.1f, 0.54f, 4, 28f, 0.5f)
            cone(c, 0xFF7D8994.toInt(), n * 0.5f, 0f, 0.2f, 0.1f, 0.2f, 4, 18f, 0.3f)
        }
        for (s in floatArrayOf(-1f, 1f)) {
            box(c, 0xFF252A31.toInt(), min(s * 1.84f, s * 2.14f), max(s * 1.84f, s * 2.14f),
                0.05f, 0.36f, -0.19f, 0.19f, 12f, 0.2f)
            box(c, lamp, min(s * 1.86f, s * 2.1f), max(s * 1.86f, s * 2.1f),
                0.36f, 0.62f, -0.15f, 0.15f, 30f, 0.4f, if (flash) 0.95f else 0.35f)
            if (flash) glowLocal(c, s * 1.98f, 0.5f, 0f, 0.34f, 0xFFFF2626.toInt(), 190)
        }
    }

    private fun drawSpotlight(c: Canvas) {
        if (wanted < 4) return
        for (ring in 0..1) {
            val r = if (ring == 0) 5.2f else 3f
            paint.color = if (ring == 0) 0x20FFF2C8 else 0x36FFF2C8
            path.reset()
            for (i in 0 until 14) {
                val a = i * 6.2832f / 14
                val x = heliX + cos(a) * r
                val z = max(-4f, heliZ + sin(a) * r * 1.4f)
                if (i == 0) path.moveTo(sx(x, z), sy(0f, z)) else path.lineTo(sx(x, z), sy(0f, z))
            }
            path.close()
            c.drawPath(path, paint)
        }
    }

    /** Police helicopter with a visible search beam, tail rotor and nav lights. */
    private fun drawChopper(c: Canvas) {
        if (wanted < 4) return
        val x = viewW * 0.75f + sin(runTime * 0.7f) * 55f
        val y = 112f + sin(runTime * 1.9f) * 6f
        val night = pal.night
        // Search beam, from the cabin floor to the road.
        val roadY = sy(0f, max(2f, heliZ))
        val beamColor = if (night > 0.3f) 0x22DFF1FF else 0x16FFF4D2
        quad(c, beamColor, x - 4f, y + 13f, x + 8f, y + 13f,
            sx(heliX, max(2f, heliZ)) + 85f, roadY, sx(heliX, max(2f, heliZ)) - 85f, roadY)
        // Tail boom and fin.
        quad(c, 0xFF1B222B.toInt(), x + 24f, y - 7f, x + 86f, y - 16f, x + 86f, y - 9f, x + 28f, y + 8f)
        quad(c, 0xFF2C3743.toInt(), x + 76f, y - 22f, x + 90f, y - 24f, x + 86f, y - 6f, x + 76f, y - 8f)
        // Cabin, lower hull, glass.
        quad(c, 0xFF242C36.toInt(), x - 36f, y - 2f, x - 16f, y - 20f, x + 28f, y - 15f, x + 34f, y + 8f)
        quad(c, 0xFF161C24.toInt(), x - 36f, y - 2f, x + 34f, y + 8f, x + 10f, y + 18f, x - 22f, y + 14f)
        quad(c, 0xFF374554.toInt(), x - 14f, y - 19f, x + 28f, y - 15f, x + 26f, y - 10f, x - 10f, y - 12f)
        quad(c, 0xFF8FC5E8.toInt(), x - 31f, y - 1f, x - 14f, y - 15f, x - 3f, y - 12f, x - 6f, y + 6f)
        quad(c, 0xFF5E93B8.toInt(), x - 1f, y - 12f, x + 9f, y - 11f, x + 11f, y + 2f, x + 1f, y + 4f)
        // Skids.
        quad(c, 0xFF11161C.toInt(), x - 26f, y + 21f, x + 16f, y + 24f, x + 16f, y + 27f, x - 26f, y + 24f)
        // Main rotor with motion blur.
        val w = 74f * abs(cos(runTime * 19f)) + 14f
        quad(c, 0x9910151B.toInt(), x - w, y - 27f, x + w, y - 23f, x + w, y - 20f, x - w, y - 24f)
        quad(c, 0x5510151B.toInt(), x - w * 0.7f, y - 31f, x + w * 0.7f, y - 27f, x + w * 0.7f, y - 25f, x - w * 0.7f, y - 29f)
        quad(c, 0xFF303A46.toInt(), x - 2f, y - 33f, x + 2f, y - 33f, x + 2f, y - 18f, x - 2f, y - 18f)
        // Tail rotor blur and lights.
        val tr = 9f * abs(sin(runTime * 23f)) + 3f
        quad(c, 0xAA0F141A.toInt(), x + 84f - tr, y - 16f, x + 84f + tr, y - 16f, x + 84f + tr, y - 12f, x + 84f - tr, y - 12f)
        val blink = ((runTime * 1.7f).toInt() % 2) == 0
        if (blink) {
            glowScreen(c, x + 86f, y - 21f, 7f, 0xFFFF3030.toInt(), 200)
            glowScreen(c, x - 34f, y + 6f, 6f, 0xFFFFF1C4.toInt(), 150)
        }
        glowScreen(c, x, y + 14f, 8f, 0xFFB8DCFF.toInt(), 35 + (night * 45).toInt())
    }

    /** Police, spikes, roadblocks, gate and your rig, keyed by nearest edge. */
    private fun addVehicles(c: Canvas, items: ArrayList<Pair<Float, () -> Unit>>) {
        items.add(Pair(-0.9f, {
            drawSpotlight(c)
            drawTruck(c)
        }))
        for (st in strips) {
            val z = st.s - viewDist
            if (z > -4f && z < 225f) items.add(Pair(z - 0.5f, { drawStrip(c, st) }))
        }
        for (k in cops) {
            val z = k.s - viewDist
            if (z > -9f && z < 200f) {
                val yaw = if (k.wrecked) k.spin else if (k.leaving) k.side * 0.5f else k.vx * 0.03f
                items.add(Pair(z - 2.8f, { drawPoliceCar(c, k.x, z, yaw, k.kind, k.wrecked, k.hop) }))
            }
        }
        for (b in blocks) {
            val z = b.s - viewDist
            if (z < -9f || z > 220f) continue
            for (n in 0 until 4) {
                if (n == b.gap) continue
                val pushed = b.hit[n]
                val x = blockCarX(b, n) + if (pushed) (if (n < b.gap) -1.6f else 1.6f) else 0f
                items.add(Pair(z - 1.3f, { drawPoliceCar(c, x, z, if (pushed) 0.5f else 1.5708f, 0, pushed) }))
            }
        }
        val gateZ = totalDistance - viewDist
        if (gateZ > -5f && gateZ < 225f) items.add(Pair(gateZ - 0.5f, { drawGate(c, gateZ) }))
    }

    // ================= WORLD =================
    private fun sx(x: Float, z: Float): Float = viewW / 2f + (x + bend(z) - camX) * focal / (z + camBack)
    private fun sy(y: Float, z: Float): Float = horizon + (camHeight - y - rise(z)) * focal / (z + camBack)

    private fun quad(c: Canvas, color: Int,
                     x1: Float, y1: Float, x2: Float, y2: Float,
                     x3: Float, y3: Float, x4: Float, y4: Float) {
        paint.color = color
        path.reset()
        path.moveTo(x1, y1)
        path.lineTo(x2, y2)
        path.lineTo(x3, y3)
        path.lineTo(x4, y4)
        path.close()
        c.drawPath(path, paint)
    }

    private fun tri(c: Canvas, color: Int, x1: Float, y1: Float, x2: Float, y2: Float, x3: Float, y3: Float) {
        paint.color = color
        path.reset()
        path.moveTo(x1, y1)
        path.lineTo(x2, y2)
        path.lineTo(x3, y3)
        path.close()
        c.drawPath(path, paint)
    }

    /** Flat strip on the ground between x0..x1 and depth z0..z1. */
    private fun ground(c: Canvas, color: Int, x0: Float, x1: Float, z0: Float, z1: Float) {
        val a = max(z0, -5f)
        if (z1 <= a) return
        quad(c, color,
            sx(x0, a), sy(0f, a), sx(x1, a), sy(0f, a),
            sx(x1, z1), sy(0f, z1), sx(x0, z1), sy(0f, z1))
    }

    private fun groundTri(c: Canvas, color: Int, x1: Float, z1: Float, x2: Float, z2: Float, x3: Float, z3: Float) {
        val a1 = max(z1, -5f); val a2 = max(z2, -5f); val a3 = max(z3, -5f)
        tri(c, color, sx(x1, a1), sy(0f, a1), sx(x2, a2), sy(0f, a2), sx(x3, a3), sy(0f, a3))
    }

    private fun withAlpha(color: Int, alpha: Int): Int =
        Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))

    // ----- sky, sun, clouds and layered ridges -----
    private fun ridgeHeight(wx: Float, layer: Int): Float {
        return if (layer == 0) {
            42f + 22f * sin(wx * 0.011f + 1.2f) + 12f * sin(wx * 0.027f + 0.4f) + 5f * sin(wx * 0.061f + 2f)
        } else {
            28f + 16f * sin(wx * 0.017f + 2.4f) + 9f * sin(wx * 0.041f + 1.1f) + 4f * sin(wx * 0.083f)
        }
    }

    private fun cloud(c: Canvas, cx: Float, cy: Float, s: Float, lit: Int, shade: Int, alpha: Int) {
        quad(c, withAlpha(shade, alpha), cx - 50f * s, cy + 4f * s, cx - 38f * s, cy - 10f * s, cx - 8f * s, cy - 5f * s, cx - 10f * s, cy + 8f * s)
        quad(c, withAlpha(shade, alpha), cx - 8f * s, cy - 5f * s, cx + 12f * s, cy - 16f * s, cx + 34f * s, cy - 8f * s, cx + 26f * s, cy + 8f * s)
        quad(c, withAlpha(shade, alpha), cx - 10f * s, cy + 8f * s, cx + 26f * s, cy + 8f * s, cx + 44f * s, cy + 5f * s, cx - 34f * s, cy + 7f * s)
        quad(c, withAlpha(lit, alpha), cx - 42f * s, cy - 2f * s, cx - 30f * s, cy - 14f * s, cx - 10f * s, cy - 11f * s, cx - 14f * s, cy - 2f * s)
        quad(c, withAlpha(lit, alpha), cx - 6f * s, cy - 8f * s, cx + 10f * s, cy - 21f * s, cx + 30f * s, cy - 13f * s, cx + 22f * s, cy - 2f * s)
    }

    private fun drawSky(c: Canvas) {
        skyPaint.shader = LinearGradient(
            0f, -12f, 0f, horizon + 36f,
            intArrayOf(pal.skyTop, pal.skyMid, pal.skyLow),
            floatArrayOf(0f, 0.56f, 1f), Shader.TileMode.CLAMP
        )
        c.drawRect(-30f, -30f, viewW + 30f, horizon + 42f, skyPaint)

        // Stars on the night side of the trip.
        if (pal.night > 0.3f) {
            for (i in 0 until 54) {
                val sx2 = ((i * 197 + 31) % 997) / 997f * viewW
                val sy2 = ((i * 113 + 17) % 991) / 991f * horizon * 0.78f
                val tw = 0.65f + 0.35f * sin(runTime * 1.8f + i * 1.7f)
                paint.color = Color.argb((pal.night * 190f * tw).toInt().coerceIn(0, 220), 226, 236, 255)
                c.drawCircle(sx2 - camX * 2f, sy2, 0.9f + (i % 3) * 0.35f, paint)
            }
        }

        // Low-poly clouds drift slowly at different heights.
        val cloudAlpha = (150f - pal.night * 75f).toInt().coerceIn(55, 160)
        for (i in 0 until 5) {
            val span = viewW + 460f
            val cx = ((i * viewW * 0.27f + runTime * (2.5f + i * 0.7f) + 4600f) % span) - 230f - camX * 5f
            val cy = 18f + (i * 29 % 46) + 4f * sin(runTime * 0.08f + i)
            cloud(c, cx, cy, 0.7f + (i % 3) * 0.24f, pal.cloudLit, pal.cloudShade, cloudAlpha)
        }

        // Sun or moon, with layered glow.
        val sunX = viewW * pal.sunX - camX * 1.5f - slope0 * 24f + sin(runTime * 0.06f) * 2f
        val sunY = if (pal.sunY < 0f) horizon + 6f else horizon * (1f - pal.sunY * 0.92f)
        val disc = if (pal.night > 0.7f) 18f else 23f
        glowScreen(c, sunX, sunY, 96f, pal.sunHalo, 44)
        glowScreen(c, sunX, sunY, 51f, pal.sunHalo, 82)
        paint.color = withAlpha(pal.sun, if (pal.night > 0.7f) 235 else 250)
        c.drawCircle(sunX, sunY, disc, paint)
        if (pal.night < 0.5f) {
            paint.color = withAlpha(0xFFFFFFFF.toInt(), 170)
            c.drawCircle(sunX - disc * 0.2f, sunY - disc * 0.2f, disc * 0.48f, paint)
        }

        // Three flat-shaded ridge layers. Far layers melt into the sky colour.
        val step = 64f
        val n = ((viewW + 340f) / step).toInt() + 1
        val xs = FloatArray(n + 1)
        val ys = FloatArray(n + 1)
        for (layer in 0..1) {
            val base = if (layer == 0) mix(pal.mountainFar, pal.skyLow, 0.46f) else mix(pal.mountainNear, pal.skyLow, 0.17f)
            val light = mix(base, pal.sun, if (layer == 0) 0.15f else 0.12f)
            val dark = shade(base, if (layer == 0) 0.88f else 0.8f)
            val shift = viewDist * (0.028f + layer * 0.03f) + camX * (2.2f + layer * 3f) + slope0 * (180f + layer * 125f)
            path.reset()
            path.moveTo(-170f, horizon + 30f)
            for (i in 0..n) {
                val x = -170f + i * step
                xs[i] = x
                ys[i] = horizon + 5f - ridgeHeight(x + shift, layer).coerceIn(8f, if (layer == 0) 87f else 55f)
                path.lineTo(x, ys[i])
            }
            path.lineTo(viewW + 170f, horizon + 30f)
            path.close()
            paint.color = shade(base, 0.92f)
            c.drawPath(path, paint)
            for (i in 0 until n) {
                if (ys[i] <= ys[i + 1]) {
                    tri(c, light, xs[i], ys[i], xs[i + 1], ys[i + 1], xs[i + 1], horizon + 20f)
                } else {
                    tri(c, dark, xs[i], ys[i], xs[i + 1], ys[i + 1], xs[i], horizon + 20f)
                }
            }
            if (pal.night < 0.62f) {
                val snow = withAlpha(mix(0xFFF4F8FC.toInt(), pal.fog, 0.25f), (180f - pal.night * 150f).toInt().coerceIn(40, 190))
                for (i in 1 until n) {
                    if (ys[i] < ys[i - 1] && ys[i] < ys[i + 1] && ys[i] < horizon - (if (layer == 0) 38f else 24f)) {
                        tri(c, snow, xs[i], ys[i], xs[i] - 8f, ys[i] + 11f, xs[i] + 7f, ys[i] + 13f)
                    }
                }
            }
        }

        // Warm haze band softens the join between land and sky.
        skyPaint.shader = LinearGradient(
            0f, horizon - 24f, 0f, horizon + 44f,
            intArrayOf(withAlpha(pal.fog, 0), withAlpha(pal.fog, (120f + pal.night * 35f).toInt()), withAlpha(pal.fog, 0)),
            floatArrayOf(0f, 0.44f, 1f), Shader.TileMode.CLAMP
        )
        c.drawRect(-30f, horizon - 24f, viewW + 30f, horizon + 44f, skyPaint)

        // A few birds on bright days.
        if (pal.night < 0.15f) {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 2.2f
            paint.color = 0x55303A40
            for (i in 0 until 3) {
                val bx = ((runTime * (8f + i * 2f) + i * 230f + 170f) % (viewW + 240f)) - 120f
                val by = 48f + i * 16f + sin(runTime * 1.4f + i) * 5f
                path.reset()
                path.moveTo(bx - 9f, by - 3f)
                path.lineTo(bx, by + 1f)
                path.lineTo(bx + 9f, by - 3f)
                c.drawPath(path, paint)
            }
            paint.style = Paint.Style.FILL
        }
    }

    private fun dashes(c: Canvas, color: Int, x0: Float, x1: Float, a: Float, b: Float, period: Float, length: Float) {
        var start = floor((viewDist + a) / period) * period - viewDist
        while (start < b) {
            val from = max(a, start)
            val to = min(b, start + length)
            if (to > from) ground(c, color, x0, x1, from, to)
            start += period
        }
    }

    /** One lit slice of land and road between depths a and b. */
    private fun drawSlice(c: Canvas, a: Float, b: Float, zone: Int) {
        val end = b + 0.25f
        val mid = (a + b) / 2f
        val grade = hillSlope(viewDist + mid)
        val index = floor((viewDist + a) / 5f + 0.5f).toInt()
        val tone = 1f + grade * 1.25f + if (index % 2 == 0) 0.012f else -0.012f
        val seed = abs(index * 7919) % 997
        val bridge = zone == 3

        ground(c, fog(shade(pal.land, tone), mid), -420f, 420f, a, end)

        if (bridge) {
            // Faceted sun path and short glitter lines on the water.
            val sunX = viewW * pal.sunX - camX * 1.5f
            val zc = max(mid, 0.5f)
            val worldX = (sunX - viewW / 2f) * (zc + camBack) / focal - bend(zc) + camX
            if (index % 2 == 0) {
                val w = 0.6f + zc * 0.06f
                ground(c, mix(pal.sunHalo, pal.land, 0.26f), worldX - w, worldX + w * (0.6f + (seed % 4) * 0.2f), a + 0.5f, end - 0.5f)
            }
            if (a < 120f && seed % 3 == 0) {
                val side = if (seed % 2 == 0) -1f else 1f
                val gx = side * (14f + seed % 26) + 1.8f * sin(mid * 0.4f + seed)
                ground(c, mix(pal.sunHalo, pal.land, 0.42f), gx, gx + 2.4f + seed % 5, mid - 0.65f, mid + 0.65f)
            }
        } else {
            // Large field facets break up the flat ground.
            if (seed % 3 == 0) {
                val field = fog(shade(pal.land, tone * (if ((seed / 3) % 2 == 0) 0.9f else 1.1f)), mid)
                if (seed % 6 == 0) groundTri(c, field, -12f, a, -64f, a, -45f, end)
                else groundTri(c, field, -12f, end, -64f, end, -46f, a)
            }
            if (seed % 4 == 0) {
                val field = fog(shade(pal.land, tone * (if ((seed / 4) % 2 == 0) 1.09f else 0.9f)), mid)
                if (seed % 8 == 0) groundTri(c, field, 12f, end, 62f, end, 45f, a)
                else groundTri(c, field, 12f, a, 62f, a, 47f, end)
            }
        }

        // Concrete shoulder, then asphalt.
        val shoulder = fog(shade(pal.gravel, 1f + grade * 0.65f), mid)
        ground(c, shoulder, -railX - 0.65f, railX + 0.65f, a, end)
        val road = fog(shade(pal.road, 1f + grade * 0.8f), mid)
        ground(c, road, -roadHalf, roadHalf, a, end)

        if (a < 150f) {
            // Darker wheel tracks and a faint polished centre in each lane.
            for (lane in lanes) {
                ground(c, shade(road, 0.91f), lane - 1.16f, lane - 0.5f, a, end)
                ground(c, shade(road, 0.91f), lane + 0.5f, lane + 1.16f, a, end)
                if (a < 75f) ground(c, shade(road, 1.055f), lane - 0.12f, lane + 0.12f, a, end)
            }
            if (seed % 7 == 0) {
                val px = lanes[seed % 4] + ((seed % 9) - 4) * 0.12f
                ground(c, shade(road, 0.83f), px - 0.65f, px + 0.55f, a + 0.7f, end - 0.5f)
            }
            if (seed % 11 == 0 && a < 70f) {
                val cx = lanes[seed % 4] + 0.6f
                ground(c, shade(road, 0.68f), cx, cx + 0.1f, mid - 0.9f, mid + 0.9f)
            }
        }

        // Paint: white edge lines, double yellow centre, dashed lane lines.
        val paintWhite = fog(mix(0xFFF1EEE4.toInt(), pal.sun, 0.12f), mid)
        val paintYellow = fog(0xFFF2B62D.toInt(), mid)
        ground(c, paintWhite, -roadHalf + 0.1f, -roadHalf + 0.3f, a, end)
        ground(c, paintWhite, roadHalf - 0.3f, roadHalf - 0.1f, a, end)
        ground(c, paintYellow, -0.27f, -0.09f, a, end)
        ground(c, paintYellow, 0.09f, 0.27f, a, end)
        if (a < 160f) {
            dashes(c, paintWhite, -3.9f, -3.72f, a, b, 12f, 5.5f)
            dashes(c, paintWhite, 3.72f, 3.9f, a, b, 12f, 5.5f)
        }
        if (a < 45f) {
            dashes(c, shade(pal.gravel, 0.68f), -7.5f, -7.22f, a, b, 2.4f, 0.8f)
            dashes(c, shade(pal.gravel, 0.68f), 7.22f, 7.5f, a, b, 2.4f, 0.8f)
        }
        // Raised reflectors flash past at speed.
        if (a < 170f) {
            val stud = fog(if (headlights) 0xFFFFF1B8.toInt() else 0xFFD8E0E4.toInt(), mid)
            dashes(c, stud, -7.12f, -6.94f, a, b, 24f, 0.42f)
            dashes(c, stud, 6.94f, 7.12f, a, b, 24f, 0.42f)
            dashes(c, stud, -0.08f, 0.08f, a, b, 24f, 0.34f)
        }

        // Pulsing red warning lane before a spike strip.
        if (((runTime * 8f).toInt() % 2) == 0) {
            for (st in strips) {
                val z = st.s - viewDist
                val from = max(a, max(0f, z - 52f))
                val to = min(b, z + 0.3f)
                if (to > from) {
                    ground(c, 0x36FF2222, lanes[st.lane] - 1.78f, lanes[st.lane] + 1.78f, from, to)
                }
            }
        }

        // Warm headlight pool. Two soft layers read as a real beam on asphalt.
        if (headlights && pal.night > 0.14f) {
            val from = max(a, 7.4f)
            val to = min(b, 64f)
            if (to > from) {
                val center = truckX + 0.35f * steer
                val outer = Color.argb(20, 255, 232, 168)
                val inner = Color.argb(34, 255, 238, 186)
                quad(c, outer,
                    sx(center - 1.2f, from), sy(0f, from), sx(center + 1.2f, from), sy(0f, from),
                    sx(center + 4.2f, to), sy(0f, to), sx(center - 4.2f, to), sy(0f, to))
                quad(c, inner,
                    sx(center - 0.75f, from), sy(0f, from), sx(center + 0.75f, from), sy(0f, from),
                    sx(center + 2.4f, to), sy(0f, to), sx(center - 2.4f, to), sy(0f, to))
            }
        }

        // Guard rail or bridge barrier with regular posts and reflectors.
        if (a < 185f) {
            for (side in floatArrayOf(-1f, 1f)) {
                at(side * railX, 0f)
                if (bridge) {
                    box(c, pal.rail, -0.1f, 0.1f, 0.68f, 1.04f, max(a, -6f), b, 16f, 0.2f)
                    box(c, shade(pal.rail, 0.72f), -0.11f, 0.11f, 0.86f, 0.92f, max(a, -6f), b, 14f, 0.2f)
                    if (index % 3 == 0) box(c, shade(pal.rail, 0.62f), -0.09f, 0.09f, 0f, 1.04f, a, a + 0.3f, 12f, 0.15f)
                    if (index % 6 == 0) box(c, 0xFFFFE6A0.toInt(), -0.07f, 0.07f, 1.04f, 1.12f, a + 0.02f, a + 0.2f, 22f, 0.3f, 0.9f)
                } else {
                    box(c, pal.rail, -0.055f, 0.055f, 0.6f, 0.86f, max(a, -6f), b, 20f, 0.32f)
                    box(c, shade(pal.rail, 0.76f), -0.068f, 0.068f, 0.66f, 0.71f, max(a, -6f), b, 14f, 0.2f)
                    if (index % 2 == 0) box(c, shade(pal.rail, 0.55f), -0.095f, 0.095f, 0f, 0.9f, a, a + 0.24f, 10f, 0.12f)
                    if (index % 6 == 0) box(c, 0xFFFFE6A0.toInt(), -0.07f, 0.07f, 0.86f, 0.94f, a + 0.02f, a + 0.2f, 22f, 0.3f, 0.85f)
                }
            }
        }
    }

    private fun drawWorld(c: Canvas) {
        val dist = if (screen == Screen.MENU || screen == Screen.HOWTO) 0f else distance
        val zone = zoneAt(dist)
        setView(dist)
        pal = paletteFor(dist)

        drawSky(c)

        val items = ArrayList<Pair<Float, () -> Unit>>()
        addScenery(c, items, zone)
        addVehicles(c, items)
        items.sortByDescending { it.first }

        // Slice boundaries stay fixed to the road so nothing shimmers.
        val cuts = ArrayList<Float>()
        var z = -(dist % 5f) - 5f
        while (z < 240f) {
            cuts.add(z)
            z += if (z < 60f) 5f else 10f
        }
        var next = 0
        for (i in cuts.size - 2 downTo 0) {
            drawSlice(c, cuts[i], cuts[i + 1], zone)
            while (next < items.size && (items[next].first >= cuts[i] || i == 0)) {
                items[next].second()
                next++
            }
        }
        drawParticles(c)
        drawChopper(c)
    }

    private fun addScenery(c: Canvas, items: ArrayList<Pair<Float, () -> Unit>>, zone: Int) {
        val cell = 12f
        val first = (viewDist / cell).toInt()
        for (i in first - 1..first + 17) {
            val z = i * cell - viewDist
            if (zone == 3) {
                if (i % 4 == 0 && z > -5f) items.add(Pair(z - 0.6f, { drawBridgeTower(c, z) }))
                if (i % 6 == 3) {
                    val shipZ = z + 45f
                    if (shipZ > 28f && shipZ < 195f) {
                        val side = if ((i / 6) % 2 == 0) -1f else 1f
                        items.add(Pair(shipZ - 9f, { drawShip(c, side, shipZ, i) }))
                    }
                }
            } else {
                items.add(Pair(z - 3.2f, {
                    drawScenery(c, i, -1f, z, zone)
                    drawScenery(c, i, 1f, z, zone)
                }))
                if (i % 6 == 2) {
                    items.add(Pair(z - 0.35f, {
                        drawHighwaySign(c, 1f, z, i)
                        drawHighwaySign(c, -1f, z, i + 3)
                    }))
                }
            }
        }
    }

    private fun drawHighwaySign(c: Canvas, side: Float, z: Float, i: Int) {
        at(side * 10.55f, z)
        val green = if (i % 3 == 0) 0xFF1A4F8A.toInt() else 0xFF17633F.toInt()
        val white = 0xFFF0F2EE.toInt()
        val post = 0xFF7D8790.toInt()
        for (lx in floatArrayOf(-0.62f, 0.62f)) {
            box(c, post, lx - 0.06f, lx + 0.06f, 0f, 3.15f, -0.06f, 0.06f, 18f, 0.3f)
        }
        box(c, shade(post, 0.7f), -0.95f, 0.95f, 3.05f, 3.15f, -0.08f, 0.06f, 12f, 0.2f)
        box(c, green, -0.95f, 0.95f, 3.15f, 4.55f, -0.1f, 0.04f, 14f, 0.18f)
        box(c, white, -0.86f, 0.86f, 4.4f, 4.47f, -0.13f, -0.08f, 16f, 0.25f)
        box(c, white, -0.86f, 0.86f, 3.23f, 3.3f, -0.13f, -0.08f, 16f, 0.25f)
        box(c, white, -0.62f, 0.25f, 3.98f, 4.1f, -0.13f, -0.085f, 16f, 0.25f)
        box(c, white, -0.62f, 0.02f, 3.62f, 3.74f, -0.13f, -0.085f, 16f, 0.25f)
        beam(c, white, -0.6f, 3.74f, -0.115f, -0.26f, 4.14f, -0.115f, 0.035f, 16f, 0.2f)
        beam(c, white, -0.6f, 4.22f, -0.115f, -0.26f, 3.86f, -0.115f, 0.035f, 16f, 0.2f)
        box(c, 0xFFFFE6A0.toInt(), -0.07f, 0.07f, 4.55f, 4.65f, -0.11f, -0.02f, 22f, 0.3f, 0.8f)
        glowLocal(c, 0f, 4.6f, -0.14f, 0.3f, 0xFFFFE6A0.toInt(), (40f + pal.night * 170f).toInt().coerceIn(40, 210))
    }

    private fun drawScenery(c: Canvas, i: Int, side: Float, z: Float, zone: Int) {
        if (z < -3f) return
        val seed = abs((i * 7349 + if (side > 0f) 911 else 37)) % 1000
        val x = side * (13.5f + (seed % 68) / 10f + if (zone == 2) 4f else 0f)
        val town = zone == 0 || zone == 4

        // A timber power line with sagging wires on the left verge.
        if (side < 0f && i % 4 == 0) {
            at(x, z)
            val p = -10.3f - x
            box(c, 0xFF5E4634.toInt(), p - 0.14f, p + 0.14f, 0f, 7.25f, -0.14f, 0.14f, 8f)
            box(c, 0xFF4A3729.toInt(), p - 1.05f, p + 1.05f, 6.55f, 6.75f, -0.11f, 0.11f, 8f)
            for (dx in floatArrayOf(-0.9f, 0f, 0.9f)) {
                cone(c, 0xFFD8D2C4.toInt(), p + dx, 0f, 0.07f, 6.75f, 6.98f, 4, 12f, 0.2f)
                beam(c, 0xFF25282B.toInt(), p + dx, 6.96f, 0f, p + dx, 6.5f, 24f, 0.022f, 6f)
                beam(c, 0xFF25282B.toInt(), p + dx, 6.5f, 24f, p + dx, 6.96f, 48f, 0.022f, 6f)
            }
        }

        if (seed % 29 == 0) {
            drawGasStation(c, x, z, side)
        } else if ((town && seed % 3 != 0) || seed % 17 == 0) {
            drawHouse(c, x, z, side, seed)
        } else if (zone == 2 && seed % 4 == 0) {
            if (seed % 2 == 0) drawBarnSilo(c, x, z, side, seed)
            else drawWindTurbine(c, x + side * 9f, z, seed)
        } else if (zone == 2 && seed % 7 == 0) {
            drawHayBales(c, x, z, seed)
        } else if (seed % 23 == 0) {
            drawBillboard(c, x, z, side, seed)
        } else {
            drawTree(c, x, z, seed, zone == 5 || zone == 0 && seed % 2 == 0 || zone == 1 && seed % 3 == 0 || seed % 4 == 0)
            if (seed % 5 == 0) drawTree(c, x + side * 4.2f, z + 4f, seed + 13, true)
            if (seed % 11 == 0) drawBush(c, x - side * 2.8f, z + 2.2f, seed)
        }
    }

    private fun drawTree(c: Canvas, x: Float, z: Float, seed: Int, pine: Boolean) {
        at(x, z)
        val s = 0.85f + (seed % 45) / 100f
        shadow(c, x - 0.7f * s, x + 1.9f * s, z - 1.6f * s, z + 0.9f * s)
        column(c, 0xFF5A3D2B.toInt(), 0f, 0f, 0.2f * s, 0f, 1.9f * s, 7, 8f, 0.04f)
        if (pine) {
            val leaf = if (seed % 3 == 0) 0xFF285D48.toInt() else 0xFF2D6A4D.toInt()
            cone(c, shade(leaf, 0.76f), 0f, 0f, 1.9f * s, 2.2f * s, 0.9f * s, 7)
            cone(c, leaf, 0f, 0f, 1.95f * s, 1.2f * s, 3.5f * s, 8, 7f, 0.04f)
            cone(c, shade(leaf, 1.12f), 0f, 0f, 1.5f * s, 2.55f * s, 4.85f * s, 8, 7f, 0.04f)
            cone(c, shade(leaf, 1.22f), 0.22f * s, 0.15f * s, 0.98f * s, 3.85f * s, 6.15f * s, 7)
        } else {
            val leaf = when (seed % 4) {
                0 -> 0xFF588A34.toInt()
                1 -> 0xFF3F7D3B.toInt()
                2 -> 0xFF6B8E3A.toInt()
                else -> 0xFF477A3A.toInt()
            }
            cone(c, shade(leaf, 0.76f), 0f, 0f, 1.92f * s, 3.15f * s, 1.75f * s, 6)
            cone(c, leaf, 0f, 0f, 1.98f * s, 2.55f * s, 4.85f * s, 7, 7f, 0.04f)
            cone(c, shade(leaf, 1.12f), 0.7f * s, -0.35f * s, 1.18f * s, 3.05f * s, 4.95f * s, 6)
            cone(c, shade(leaf, 1.2f), -0.65f * s, 0.3f * s, 0.98f * s, 3.45f * s, 5.45f * s, 5)
        }
    }

    private fun drawBush(c: Canvas, x: Float, z: Float, seed: Int) {
        at(x, z)
        val s = 0.65f + (seed % 20) / 40f
        val leaf = if (seed % 2 == 0) 0xFF4B7C3C.toInt() else 0xFF707B42.toInt()
        shadow(c, x - s, x + 1.8f * s, z - 1.1f * s, z + 0.8f * s)
        cone(c, leaf, 0f, 0f, 1.05f * s, 0f, 0.95f * s, 6)
        cone(c, shade(leaf, 1.15f), 0.55f * s, -0.1f * s, 0.7f * s, 0f, 0.75f * s, 5)
        cone(c, 0xFF7A7C76.toInt(), -0.75f * s, 0.25f * s, 0.55f * s, 0f, 0.55f * s, 6)
        cone(c, 0xFF676B68.toInt(), -0.38f * s, -0.18f * s, 0.38f * s, 0.3f * s, 0.86f * s, 5)
    }

    private fun drawHouse(c: Canvas, x: Float, z: Float, side: Float, seed: Int) {
        at(x, z)
        val wall = when (seed % 5) {
            0 -> 0xFFE1C8A2.toInt()
            1 -> 0xFFB8C7D0.toInt()
            2 -> 0xFFD08B78.toInt()
            3 -> 0xFFA8C6AC.toInt()
            else -> 0xFFD8D0B8.toInt()
        }
        val roof = when (seed % 3) {
            0 -> 0xFF8B4034.toInt()
            1 -> 0xFF515D6A.toInt()
            else -> 0xFF6F5848.toInt()
        }
        val trim = 0xFFE9E1D2.toInt()
        val stone = 0xFF7B766E.toInt()
        val h = 2.7f + (seed % 24) / 10f
        val lit = pal.night > 0.25f
        val winColor = if (lit) 0xFFFFD489.toInt() else 0xFF26425B.toInt()
        val winEmit = if (lit) 0.55f + pal.night * 0.35f else 0.05f
        val glassGloss = if (lit) 12f else 42f

        shadow(c, x - 2.7f, x + 3.0f, z - 3.1f, z + 2.9f)
        box(c, stone, -2.5f, 2.5f, 0f, 0.28f, -2.9f, 2.9f, 8f)
        box(c, wall, -2.4f, 2.4f, 0.25f, h, -2.8f, 2.8f, 8f, 0.03f)
        for (s in floatArrayOf(-1f, 1f)) {
            box(c, trim, min(s * 2.38f, s * 2.48f), max(s * 2.38f, s * 2.48f), 0.25f, h, -2.88f, -2.77f, 8f)
        }
        gable(c, roof, -2.7f, 2.7f, -3.1f, 3.1f, h, h + 1.65f)
        box(c, shade(roof, 0.68f), -2.74f, 2.74f, h - 0.08f, h + 0.08f, -3.13f, -3.02f, 10f)
        box(c, 0xFF7A4E40.toInt(), 0.95f, 1.4f, h + 0.35f, h + 2f, 0.35f, 1.0f, 8f)
        box(c, shade(roof, 0.55f), 0.87f, 1.48f, h + 1.94f, h + 2.08f, 0.27f, 1.08f, 8f)

        // Rear windows and door face the camera.
        for (wx0 in floatArrayOf(-1.78f, 0.98f)) {
            val wx1 = wx0 + 0.8f
            box(c, trim, wx0 - 0.1f, wx1 + 0.1f, 1.05f, 2.35f, -2.88f, -2.78f, 8f)
            box(c, winColor, wx0, wx1, 1.15f, 2.25f, -2.91f, -2.83f, glassGloss, 0.5f, winEmit)
            box(c, trim, (wx0 + wx1) / 2f - 0.035f, (wx0 + wx1) / 2f + 0.035f, 1.15f, 2.25f, -2.94f, -2.88f, 8f)
            box(c, trim, wx0 - 0.04f, wx1 + 0.04f, 1.67f, 1.73f, -2.94f, -2.88f, 8f)
            if (lit) glowLocal(c, (wx0 + wx1) / 2f, 1.7f, -2.95f, 0.55f, 0xFFFFD489.toInt(), (pal.night * 70f).toInt())
        }
        box(c, trim, -0.62f, 0.62f, 0.25f, 2.2f, -2.89f, -2.78f, 8f)
        box(c, 0xFF5E3D2A.toInt(), -0.5f, 0.5f, 0.28f, 2.08f, -2.93f, -2.84f, 10f, 0.12f)
        box(c, 0xFFD9B45A.toInt(), 0.27f, 0.37f, 1.0f, 1.12f, -2.97f, -2.92f, 24f, 0.5f)

        if (seed % 3 == 0) {
            box(c, shade(roof, 0.8f), -1.95f, 1.95f, h - 0.32f, h - 0.16f, -3.65f, -2.8f, 10f)
            for (s in floatArrayOf(-1f, 1f)) {
                box(c, trim, s * 1.75f - 0.075f, s * 1.75f + 0.075f, 0.15f, h - 0.3f, -3.56f, -3.42f, 8f)
            }
            box(c, stone, -0.78f, 0.78f, 0f, 0.22f, -3.3f, -2.86f, 8f)
        } else {
            box(c, shade(roof, 0.82f), -0.72f, 0.72f, 2.12f, 2.24f, -3.14f, -2.8f, 10f)
        }

        // Side windows face the road.
        val face0 = -side * 2.4f
        val face1 = -side * 2.465f
        val fx0 = min(face0, face1)
        val fx1 = max(face0, face1)
        for ((z0, z1) in listOf(Pair(-1.9f, -1.05f), Pair(-0.35f, 0.5f), Pair(1.15f, 2.0f))) {
            box(c, trim, fx0 - side * 0.01f, fx1 + side * 0.01f, 1.05f, 2.35f, z0 - 0.1f, z1 + 0.1f, 8f)
            box(c, winColor, min(face0, face1), max(face0, face1), 1.15f, 2.25f, z0, z1, glassGloss, 0.5f, winEmit)
        }
    }

    private fun drawGasStation(c: Canvas, x: Float, z: Float, side: Float) {
        at(x, z)
        val red = 0xFFC9362D.toInt()
        val white = 0xFFECEFF1.toInt()
        val dark = 0xFF232930.toInt()
        val amber = 0xFFFFB52E.toInt()
        val back = side * 3.7f
        val pump = -side * 1.4f
        val lit = pal.night > 0.2f
        val glowWindow = if (lit) 0.55f + pal.night * 0.35f else 0.08f

        shadow(c, x - 2.7f, x + 6.3f, z - 3.5f, z + 3.3f)
        box(c, 0xFF7B7D80.toInt(), back - 2.05f, back + 2.05f, 0.12f, 3.25f, -3.05f, 3.05f, 8f)
        box(c, white, back - 2f, back + 2f, 0.25f, 3.05f, -3f, 3f, 8f, 0.04f)
        box(c, red, back - 2.15f, back + 2.15f, 3.05f, 3.55f, -3.15f, 3.15f, 14f, 0.2f)
        box(c, white, back - 2.18f, back + 2.18f, 3.35f, 3.43f, -3.18f, 3.18f, 14f, 0.25f)
        for (cx in floatArrayOf(back - 1.62f, back + 0.18f)) {
            box(c, dark, cx - 0.08f, cx + 1.52f, 0.88f, 2.58f, -3.04f, -2.94f, 10f, 0.2f)
            box(c, 0xFF9DD6D8.toInt(), cx, cx + 1.44f, 0.98f, 2.48f, -3.07f, -2.99f, 46f, 0.5f, glowWindow)
            box(c, white, cx + 0.68f, cx + 0.76f, 0.98f, 2.48f, -3.1f, -3.03f, 10f)
        }
        box(c, dark, back - 0.52f, back + 0.52f, 0.25f, 2.46f, -3.05f, -2.95f, 10f, 0.2f)
        box(c, 0xFF8EC7CE.toInt(), back - 0.43f, back + 0.43f, 0.36f, 2.35f, -3.08f, -3.0f, 42f, 0.45f, glowWindow)

        // Canopy and sign post.
        box(c, white, pump - 0.12f, pump + 0.12f, 0f, 4.15f, -0.12f, 0.12f, 12f, 0.2f)
        box(c, red, pump - 0.15f, pump + 0.15f, 0.12f, 0.45f, -0.15f, 0.15f, 12f, 0.2f)
        box(c, white, pump - 2.35f, pump + 2.35f, 3.95f, 4.3f, -2.65f, 2.65f, 16f, 0.25f)
        box(c, red, pump - 2.4f, pump + 2.4f, 4.0f, 4.18f, -2.7f, 2.7f, 16f, 0.25f)
        box(c, white, pump - 2.42f, pump + 2.42f, 4.28f, 4.38f, -2.72f, 2.72f, 16f, 0.3f)
        box(c, red, pump - 0.52f, pump + 0.52f, 4.4f, 5.3f, -0.14f, 0.14f, 14f, 0.2f)
        box(c, white, pump - 0.32f, pump + 0.32f, 4.58f, 4.92f, -0.19f, -0.11f, 14f, 0.25f, 0.35f)
        box(c, amber, pump - 0.34f, pump + 0.34f, 5.02f, 5.12f, -0.19f, -0.11f, 22f, 0.3f, 0.8f)

        // Two pumps with dark hoses and glowing displays.
        for (pz in floatArrayOf(1.25f, -1.25f)) {
            box(c, dark, pump - 0.32f, pump + 0.32f, 0.12f, 0.3f, pz - 0.4f, pz + 0.4f, 8f)
            box(c, red, pump - 0.28f, pump + 0.28f, 0.3f, 1.48f, pz - 0.34f, pz + 0.34f, 16f, 0.3f)
            box(c, 0xFF0D1015.toInt(), pump - 0.24f, pump + 0.24f, 0.92f, 1.27f, pz - 0.375f, pz + 0.375f, 20f, 0.35f)
            box(c, 0xFF9AD3C9.toInt(), pump - 0.2f, pump + 0.2f, 1.0f, 1.19f, pz - 0.4f, pz - 0.36f, 34f, 0.4f, 0.5f)
            box(c, dark, pump + 0.28f, pump + 0.35f, 0.55f, 1.22f, pz + 0.02f, pz + 0.1f, 8f)
        }

        val glowA = (60f + pal.night * 185f).toInt().coerceIn(60, 235)
        for (s in floatArrayOf(-1f, 1f)) {
            glowLocal(c, pump + s * 1.15f, 3.93f, 0f, 1.15f, 0xFFFFE6B0.toInt(), glowA)
        }
        glowLocal(c, pump, 4.9f, -0.2f, 0.7f, amber, glowA)
    }

    private fun drawBarnSilo(c: Canvas, x: Float, z: Float, side: Float, seed: Int) {
        at(x, z)
        val red = if (seed % 4 == 0) 0xFF9C332B.toInt() else 0xFF8F3A30.toInt()
        val roof = 0xFF565D66.toInt()
        val trim = 0xFFEDE6D8.toInt()
        shadow(c, x - 2.9f, x + 3.0f, z - 3.3f, z + 3.0f)
        box(c, 0xFF7B766E.toInt(), -2.5f, 2.5f, 0f, 0.2f, -3.05f, 3.05f, 8f)
        box(c, red, -2.4f, 2.4f, 0.15f, 3.25f, -3f, 3f, 10f, 0.04f)
        gable(c, roof, -2.68f, 2.68f, -3.28f, 3.28f, 3.25f, 5.35f)
        box(c, shade(roof, 0.7f), -2.72f, 2.72f, 3.17f, 3.32f, -3.31f, -3.2f, 10f)
        // Big X-braced rear doors.
        box(c, trim, -1.25f, 1.25f, 0.15f, 2.85f, -3.06f, -2.96f, 8f)
        box(c, 0xFF7A2822.toInt(), -1.12f, 1.12f, 0.22f, 2.72f, -3.1f, -3.0f, 10f)
        for (s in floatArrayOf(-1f, 1f)) {
            box(c, trim, s * 0.98f - 0.07f, s * 0.98f + 0.07f, 0.22f, 2.72f, -3.14f, -3.05f, 8f)
        }
        beam(c, trim, -1.0f, 0.3f, -3.13f, 0.96f, 2.58f, -3.13f, 0.065f, 8f)
        beam(c, trim, 1.0f, 0.3f, -3.13f, -0.96f, 2.58f, -3.13f, 0.065f, 8f)
        box(c, trim, -1.28f, 1.28f, 2.82f, 2.98f, -3.12f, -2.98f, 8f)
        val lit = pal.night > 0.25f
        box(c, 0xFF2A2D31.toInt(), -0.46f, 0.46f, 3.86f, 4.55f, -2.98f, -2.86f, 8f)
        box(c, if (lit) 0xFFFFD489.toInt() else 0xFF1E3448.toInt(), -0.36f, 0.36f, 3.95f, 4.46f, -3.02f, -2.92f,
            if (lit) 10f else 36f, 0.4f, if (lit) 0.6f + pal.night * 0.3f else 0.05f)

        // Round silo with metal bands and a low-poly dome.
        val siloX = side * 4.25f
        column(c, 0xFFC2C8CD.toInt(), siloX, 0f, 1.05f, 0.1f, 6.3f, 12, 20f, 0.22f)
        for (y in floatArrayOf(2.0f, 3.6f, 5.2f)) {
            column(c, 0xFFA5ADB5.toInt(), siloX, 0f, 1.075f, y, y + 0.14f, 12, 18f, 0.2f)
        }
        cone(c, 0xFFB8C0C7.toInt(), siloX, 0f, 1.18f, 6.3f, 7.3f, 12, 20f, 0.25f)
        cone(c, 0xFF7D8790.toInt(), siloX, 0f, 0.15f, 7.3f, 7.8f, 6, 12f, 0.2f)
    }

    private fun drawWindTurbine(c: Canvas, x: Float, z: Float, seed: Int) {
        at(x, z)
        val s = 0.8f + (seed % 28) / 100f
        val towerH = 12f * s
        shadow(c, x - 1.2f * s, x + 3.0f * s, z - 2.2f * s, z + 1.3f * s)
        column(c, 0xFFE2E7EA.toInt(), 0f, 0f, 0.24f * s, 0f, towerH, 8, 18f, 0.25f)
        column(c, 0xFFC2C9CE.toInt(), 0f, 0f, 0.33f * s, 0f, 0.6f * s, 8, 12f, 0.2f)
        val hubY = towerH + 0.18f * s
        val hubZ = -0.52f * s
        box(c, 0xFFDAE0E4.toInt(), -0.36f * s, 0.36f * s, towerH - 0.14f * s, towerH + 0.3f * s,
            -0.48f * s, 0.18f * s, 20f, 0.3f)
        drum(c, 0xFFC7D0D7.toInt(), hubZ - 0.14f * s, hubZ + 0.12f * s, 0f, hubY, 0.3f * s, false, 10, 24f, 0.4f)
        for (b in 0..2) {
            val a = runTime * 1.15f + b * 2.0944f
            val ex = sin(a) * 5.8f * s
            val ey = hubY + cos(a) * 5.8f * s
            val mx2 = ex * 0.38f
            val my2 = hubY + (ey - hubY) * 0.38f
            beam(c, 0xFFF0F3F5.toInt(), 0f, hubY, hubZ, mx2, my2, hubZ + 0.02f, 0.19f * s, 18f, 0.25f)
            beam(c, 0xFFF0F3F5.toInt(), mx2, my2, hubZ + 0.02f, ex, ey, hubZ + 0.04f, 0.085f * s, 18f, 0.25f)
        }
        glowLocal(c, 0f, towerH + 0.34f * s, 0f, 0.35f, 0xFFFF3030.toInt(), (30f + pal.night * 180f).toInt().coerceAtMost(220))
    }

    private fun drawHayBales(c: Canvas, x: Float, z: Float, seed: Int) {
        at(x, z)
        val gold = if (seed % 2 == 0) 0xFFC9A24B.toInt() else 0xFFB99243.toInt()
        val dark = 0xFF927334.toInt()
        for (k in 0..2) {
            val bz = k * 2.7f
            shadow(c, x - 0.95f, x + 2.2f, z + bz - 1f, z + bz + 1f)
            drum(c, gold, -0.85f, 0.85f, bz, 0.78f, 0.78f, true, 12, 8f, 0.02f)
            for (a in floatArrayOf(-0.55f, 0.55f)) {
                drum(c, dark, a - 0.03f, a + 0.03f, bz, 0.78f, 0.795f, true, 12, 6f, 0f)
            }
        }
    }

    private fun drawBillboard(c: Canvas, x: Float, z: Float, side: Float, seed: Int) {
        at(x, z)
        val frame = 0xFF1F2730.toInt()
        val post = 0xFF48515B.toInt()
        val amber = 0xFFFFB52E.toInt()
        val bg = when (seed % 4) {
            0 -> 0xFFB63B2F.toInt()
            1 -> 0xFF1F5D72.toInt()
            2 -> 0xFFD07A2C.toInt()
            else -> 0xFF334A86.toInt()
        }
        val accent = when (seed % 4) {
            0 -> 0xFFF2C14E.toInt()
            1 -> 0xFFF1E4C8.toInt()
            2 -> 0xFF203B5A.toInt()
            else -> 0xFFF2B843.toInt()
        }
        shadow(c, x - 2.5f, x + 3.2f, z - 1f, z + 1f)
        for (lx in floatArrayOf(-1.75f, 1.75f)) {
            box(c, post, lx - 0.12f, lx + 0.12f, 0f, 5.1f, -0.12f, 0.12f, 12f, 0.2f)
        }
        box(c, post, -2.3f, 2.3f, 2.6f, 2.78f, -0.1f, 0.1f, 10f)
        box(c, frame, -2.75f, 2.75f, 4.25f, 4.38f, -0.38f, -0.15f, 16f, 0.25f)
        box(c, frame, -2.7f, 2.7f, 4.38f, 6.95f, -0.3f, 0.06f, 12f, 0.2f)
        box(c, bg, -2.55f, 2.55f, 4.5f, 6.83f, -0.35f, 0.03f, 18f, 0.25f)
        // Bold abstract advert: a badge, headline blocks and a side band.
        box(c, accent, -2.15f, -0.9f, 4.82f, 6.15f, -0.39f, -0.33f, 20f, 0.3f)
        box(c, bg, -1.92f, -1.13f, 5.05f, 5.92f, -0.42f, -0.38f, 18f, 0.25f)
        box(c, 0xFFFFF3DA.toInt(), -0.6f, 1.25f, 5.62f, 5.92f, -0.4f, -0.33f, 20f, 0.3f)
        box(c, 0xFFFFF3DA.toInt(), -0.6f, 0.85f, 5.1f, 5.36f, -0.4f, -0.33f, 20f, 0.3f)
        box(c, accent, 1.65f, 2.3f, 4.82f, 6.5f, -0.4f, -0.33f, 20f, 0.3f)
        for (lx in floatArrayOf(-1.8f, 0f, 1.8f)) {
            box(c, frame, lx - 0.22f, lx + 0.22f, 4.27f, 4.37f, -0.55f, -0.3f, 16f, 0.3f)
            glowLocal(c, lx, 4.24f, -0.6f, 0.5f, amber, (35f + pal.night * 190f).toInt().coerceIn(35, 225))
        }
    }

    /** Red suspension tower with a fan of stay cables over the bridge deck. */
    private fun drawBridgeTower(c: Canvas, z: Float) {
        at(0f, z)
        val red = 0xFFB44A3D.toInt()
        val deep = 0xFF7F312C.toInt()
        val cable = 0xFFD5D5D2.toInt()
        val blink = ((runTime * 1.6f).toInt() % 2) == 0
        for (side in floatArrayOf(-1f, 1f)) {
            val x = side * 10.15f
            hexa(c, red, x - 0.55f, x + 0.55f, -0.52f, 0.52f, 0f,
                x - 0.38f, x + 0.38f, -0.36f, 0.36f, 27f, 27f, 14f, 0.22f)
            box(c, deep, x - 0.64f, x + 0.64f, 0f, 1.5f, -0.62f, 0.62f, 12f, 0.15f)
            box(c, deep, x - 0.32f, x + 0.32f, 27f, 27.32f, -0.3f, 0.3f, 12f, 0.2f)
            if (blink) glowAt(c, x, 27.38f, z, 0.85f, 0xFFFF3030.toInt(), 225)
        }
        for (y in floatArrayOf(8.2f, 16.1f, 24f)) {
            box(c, red, -10.15f, 10.15f, y - 0.25f, y + 0.25f, -0.22f, 0.22f, 14f, 0.2f)
        }
        for (side in floatArrayOf(-1f, 1f)) {
            val tx = side * 10.15f
            for (k in 0..4) {
                val deckX = side * (railX + 0.45f)
                val dz = 8f + k * 7f
                val ty = 25.7f - k * 0.85f
                if (z + dz < 232f) beam(c, cable, tx, ty, 0f, deckX, 1.25f, dz, 0.045f, 26f, 0.32f)
                if (z - dz > -7f) beam(c, cable, tx, ty, 0f, deckX, 1.25f, -dz, 0.045f, 26f, 0.32f)
            }
        }
    }

    /** A faceted container ship far out on the water. */
    private fun drawShip(c: Canvas, side: Float, z: Float, i: Int) {
        at(side * 48f, z)
        val white = 0xFFE6E9EA.toInt()
        shadow(c, wx(-10f, 0f), wx(11f, 0f), z - 2.4f, z + 2.8f)
        hexa(c, 0xFF3A2B2C.toInt(), -10f, 10f, -2.4f, 2.4f, 0.2f,
            -9f, 11f, -2f, 2.8f, 2.2f, 2.2f, 10f, 0.08f)
        box(c, 0xFF212831.toInt(), -9.6f, 10.6f, 0.16f, 0.55f, -2.45f, 2.45f, 8f)
        val colors = intArrayOf(0xFFB64032.toInt(), 0xFF285B8D.toInt(), 0xFFD6A43B.toInt(), 0xFF3E7C59.toInt())
        for (col in 0..2) {
            for (row in 0..1) {
                val x0 = -1.4f + col * 2.75f
                val y0 = 2.2f + row * 1.25f
                box(c, colors[(col + row + i) and 3], x0, x0 + 2.42f, y0, y0 + 1.14f, -1.62f, 1.62f, 12f, 0.1f)
            }
        }
        box(c, white, -8.3f, -4.6f, 2.2f, 5.9f, -1.5f, 1.5f, 14f, 0.2f)
        box(c, 0xFF32506A.toInt(), -8.36f, -4.54f, 4.05f, 4.78f, -1.56f, 1.56f, 36f, 0.45f, 0.25f)
        box(c, 0xFF2B3440.toInt(), -6.6f, -5.5f, 5.9f, 7.2f, -0.9f, 0.9f, 10f, 0.15f)
        box(c, 0xFFB64032.toInt(), -6.55f, -5.55f, 6.45f, 6.85f, -0.95f, 0.95f, 12f, 0.2f)
        if (pal.night > 0.3f) glowLocal(c, -6.05f, 5.4f, -1.62f, 0.45f, 0xFFFFE6B0.toInt(), 100)
    }

    private fun drawGate(c: Canvas, z: Float) {
        at(0f, z)
        val green = 0xFF145C3C.toInt()
        val steel = 0xFF8E9BA6.toInt()
        val dark = 0xFF151A21.toInt()
        val white = 0xFFF1F2EE.toInt()
        val amber = 0xFFFFB52E.toInt()
        for (s in floatArrayOf(-1f, 1f)) {
            val x = s * (railX + 0.85f)
            box(c, dark, x - 0.66f, x + 0.66f, 0f, 0.55f, -0.66f, 0.66f, 10f, 0.2f)
            box(c, steel, x - 0.42f, x + 0.42f, 0.55f, 8.4f, -0.42f, 0.42f, 24f, 0.4f)
            box(c, steel, x - 0.52f, x + 0.52f, 8.4f, 8.68f, -0.52f, 0.52f, 24f, 0.4f)
            box(c, dark, x - 0.2f, x + 0.2f, 5.0f, 7.26f, -0.48f, -0.42f, 10f, 0.2f)
        }
        box(c, steel, -railX - 0.95f, railX + 0.95f, 8.32f, 8.68f, -0.38f, 0.38f, 24f, 0.4f)
        box(c, dark, -railX - 0.1f, railX + 0.1f, 4.68f, 7.36f, -0.52f, 0.05f, 12f, 0.2f)
        box(c, green, -railX + 0.16f, railX - 0.16f, 4.94f, 7.1f, -0.58f, -0.08f, 18f, 0.25f)
        val n = 14
        val step = (2f * railX - 0.5f) / n
        for (k in 0 until n) {
            if (k % 2 == 0) {
                val x0 = -railX + 0.25f + k * step
                box(c, white, x0, x0 + step - 0.08f, 6.82f, 7.08f, -0.63f, -0.57f, 14f, 0.2f, 0.15f)
                box(c, white, x0, x0 + step - 0.08f, 4.96f, 5.22f, -0.63f, -0.57f, 14f, 0.2f, 0.15f)
            }
        }
        val tz = z - 0.64f
        text(c, "STATE LINE", sx(0f, tz), sy(5.55f, tz), 1.3f * focal / (tz + camBack), white)
        val glowA = (40f + pal.night * 190f).toInt().coerceIn(40, 230)
        for (lx in floatArrayOf(-6.2f, -3.1f, 0f, 3.1f, 6.2f)) {
            box(c, amber, lx - 0.14f, lx + 0.14f, 8.68f, 8.82f, -0.2f, 0.1f, 22f, 0.3f, 0.9f)
            glowLocal(c, lx, 8.78f, -0.25f, 0.42f, amber, glowA)
        }
    }

    private fun drawParticles(c: Canvas) {
        for (p in particles) {
            if (p.z < -8f) continue
            val scale = focal / (max(p.z, -6f) + camBack)
            val px = sx(p.x, p.z)
            val py = sy(p.y, p.z)
            val t = (p.life / p.maxLife).coerceIn(0f, 1f)
            when (p.kind) {
                0 -> {
                    val a = (t * 255f).toInt().coerceIn(0, 255)
                    paint.color = Color.argb((a * 0.5f).toInt(), 255, 120, 30)
                    c.drawCircle(px - p.vx * 0.03f * scale, py + 0.04f * scale, max(2f, p.size * scale * 2.4f), paint)
                    paint.color = Color.argb(a, 255, (176 + 70 * t).toInt(), 74)
                    c.drawCircle(px, py, max(1f, p.size * scale * 1.3f), paint)
                }
                1 -> {
                    val a = (t * 118f * (1f - pal.night * 0.25f)).toInt().coerceIn(0, 125)
                    val col = mix(0xFF6A6660.toInt(), pal.fog, 0.32f)
                    paint.color = Color.argb(a, Color.red(col), Color.green(col), Color.blue(col))
                    val r = max(1f, p.size * scale)
                    c.drawCircle(px, py, r, paint)
                    c.drawCircle(px + r * 0.35f, py - r * 0.25f, r * 0.7f, paint)
                }
                else -> {
                    val a = (t * 92f).toInt().coerceIn(0, 100)
                    val col = mix(0xFFB7A27C.toInt(), pal.fog, 0.25f)
                    paint.color = Color.argb(a, Color.red(col), Color.green(col), Color.blue(col))
                    c.drawCircle(px, py, max(1f, p.size * scale), paint)
                }
            }
        }
    }

    // ================= DRAW LOOP =================
    override fun onDraw(canvas: Canvas) {
        val now = System.nanoTime()
        val dt = if (lastNanos == 0L) 0.016f else min(0.05f, (now - lastNanos) / 1_000_000_000f)
        lastNanos = now
        if (screen == Screen.PLAY) update(dt)

        canvas.save()
        canvas.scale(unit, unit)
        canvas.save()
        if (shake > 0f && screen == Screen.PLAY) {
            canvas.translate((Random.nextFloat() - 0.5f) * 14f * shake, (Random.nextFloat() - 0.5f) * 14f * shake)
        }
        drawWorld(canvas)
        canvas.restore()

        // Lens vignette, then boost streaks, then the interface.
        canvas.drawRect(0f, 0f, viewW, viewH, vignettePaint)
        if (screen == Screen.PLAY) drawSpeedFx(canvas)

        when (screen) {
            Screen.MENU -> drawMenu(canvas)
            Screen.HOWTO -> drawHowTo(canvas)
            Screen.PLAY -> drawHud(canvas)
            Screen.PAUSED -> drawPause(canvas)
            Screen.END -> drawEnd(canvas)
        }
        canvas.restore()
        postInvalidateOnAnimation()
    }

    /** Thin speed streaks rush in from the screen edges while boosting. */
    private fun drawSpeedFx(c: Canvas) {
        if (!boosting || screen != Screen.PLAY) return
        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeWidth = 1.6f
        for (i in 0 until 16) {
            val leftSide = i % 2 == 0
            val y = 150f + Random.nextFloat() * 470f
            val len = 50f + Random.nextFloat() * 135f
            val x = if (leftSide) 8f + Random.nextFloat() * 110f else viewW - 8f - Random.nextFloat() * 110f
            val dx = (if (leftSide) 1f else -1f) * len * (0.7f + speed / 95f)
            val dy = -8f - Random.nextFloat() * 16f
            paint.color = Color.argb(20 + Random.nextInt(28), 255, 244, 214)
            c.drawLine(x, y, x + dx, y + dy, paint)
        }
        paint.strokeCap = Paint.Cap.BUTT
        paint.style = Paint.Style.FILL
    }

    // ================= UI =================
    private val amber = 0xFFF6B83F.toInt()
    private val ice = 0xFFEAF1F7.toInt()
    private val muted = 0xFF9FB2C6.toInt()
    private val mint = 0xFF66D19B.toInt()

    private fun text(
        c: Canvas, s: String, x: Float, y: Float, size: Float, color: Int,
        align: Paint.Align = Paint.Align.CENTER, type: Typeface = typeDisplay, shadow: Boolean = true
    ) {
        paint.letterSpacing = 0f
        paint.textSize = size
        paint.textAlign = align
        paint.typeface = type
        if (shadow) {
            paint.color = withAlpha(0xFF000000.toInt(), (Color.alpha(color) * 0.62f).toInt())
            c.drawText(s, x + size * 0.05f, y + size * 0.06f, paint)
        }
        paint.color = color
        c.drawText(s, x, y, paint)
    }

    private fun textWidth(s: String, size: Float, type: Typeface = typeDisplay, spacing: Float = 0f): Float {
        paint.textSize = size
        paint.typeface = type
        paint.letterSpacing = spacing
        val w = paint.measureText(s)
        paint.letterSpacing = 0f
        return w
    }

    private fun textSpaced(
        c: Canvas, s: String, x: Float, y: Float, size: Float, color: Int, spacing: Float = 2.5f
    ) {
        paint.textSize = size
        paint.typeface = typeBlack
        paint.textAlign = Paint.Align.CENTER
        paint.letterSpacing = spacing
        paint.color = 0xC0000000.toInt()
        c.drawText(s, x + size * 0.045f, y + size * 0.05f, paint)
        paint.color = color
        c.drawText(s, x, y, paint)
        paint.letterSpacing = 0f
    }

    private fun panel(
        c: Canvas, l: Float, t: Float, r: Float, b: Float,
        color: Int = 0xC40B141F.toInt(), radius: Float = 18f, border: Int = 0x30FFFFFF
    ) {
        paint.style = Paint.Style.FILL
        paint.color = 0x66000000
        rect.set(l, t + 4f, r, b + 4f)
        c.drawRoundRect(rect, radius, radius, paint)
        paint.color = color
        rect.set(l, t, r, b)
        c.drawRoundRect(rect, radius, radius, paint)
        if (Color.alpha(border) > 0) {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 1.6f
            paint.color = border
            c.drawRoundRect(rect, radius, radius, paint)
            paint.style = Paint.Style.FILL
        }
    }

    private fun bar(c: Canvas, l: Float, t: Float, r: Float, b: Float, frac: Float, color: Int, bg: Int) {
        paint.color = bg
        rect.set(l, t, r, b)
        c.drawRoundRect(rect, (b - t) / 2f, (b - t) / 2f, paint)
        val f = frac.coerceIn(0f, 1f)
        if (f > 0.005f) {
            paint.color = color
            rect.set(l, t, l + (r - l) * f, b)
            c.drawRoundRect(rect, (b - t) / 2f, (b - t) / 2f, paint)
            if (f > 0.08f) {
                paint.color = 0x33FFFFFF
                rect.set(l + 2f, t + 1.5f, l + (r - l) * f - 2f, t + (b - t) * 0.42f)
                c.drawRoundRect(rect, 2f, 2f, paint)
            }
        }
    }

    private fun button(c: Canvas, b: Button, alpha: Int = 255) {
        val down = b.id in held
        paint.style = Paint.Style.FILL
        paint.color = withAlpha(0xFF000000.toInt(), (alpha * 0.42f).toInt())
        rect.set(b.r.left, b.r.top + 4f, b.r.right, b.r.bottom + 4f)
        c.drawRoundRect(rect, 18f, 18f, paint)
        paint.color = withAlpha(shade(b.color, if (down) 1.32f else 1.08f), alpha)
        c.drawRoundRect(b.r, 18f, 18f, paint)
        // Top light edge and a fine outline give each key a solid physical feel.
        paint.color = withAlpha(0x33FFFFFF, alpha)
        rect.set(b.r.left + 4f, b.r.top + 3f, b.r.right - 4f, min(b.r.bottom - 4f, b.r.top + 16f))
        c.drawRoundRect(rect, 9f, 9f, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.8f
        paint.color = withAlpha(0x52FFFFFF, alpha)
        c.drawRoundRect(b.r, 18f, 18f, paint)
        paint.style = Paint.Style.FILL
        val size = when {
            b.id == "pause" -> 40f
            b.label.length <= 2 -> 46f
            b.label.length > 8 -> 25f
            b.id == "gas" -> 34f
            else -> 29f
        }
        text(c, b.label, b.r.centerX(), b.r.centerY() + size * 0.35f, size, withAlpha(Color.WHITE, alpha))
    }

    private fun star(c: Canvas, x: Float, y: Float, r: Float, color: Int) {
        paint.color = color
        path.reset()
        for (i in 0 until 10) {
            val a = -1.5708f + i * 0.62832f
            val d = if (i % 2 == 0) r else r * 0.45f
            if (i == 0) path.moveTo(x + cos(a) * d, y + sin(a) * d)
            else path.lineTo(x + cos(a) * d, y + sin(a) * d)
        }
        path.close()
        c.drawPath(path, paint)
    }

    private fun drawHud(c: Canvas) {
        val night = pal.night

        // ---- Left instrument stack: speed, damage, boost, time, tires ----
        panel(c, 24f, 10f, 256f, 200f)
        text(c, countyNames[county] + "  " + (county + 1) + "/6", 40f, 34f, 15f, muted, Paint.Align.LEFT)
        val mph = (speed * 2.237f).toInt()
        text(c, "" + mph, 40f, 86f, 46f, ice, Paint.Align.LEFT, typeMono)
        text(c, "MPH", 136f, 86f, 16f, muted, Paint.Align.LEFT)
        if (boosting) {
            text(c, "BOOST", 236f, 86f, 14f, amber, Paint.Align.RIGHT)
        } else if (braking) {
            text(c, "BRAKE", 236f, 86f, 14f, 0xFFFF8585.toInt(), Paint.Align.RIGHT)
        }

        text(c, "DAMAGE", 40f, 117f, 14f, muted, Paint.Align.LEFT)
        text(c, "" + damage.toInt() + "%", 240f, 117f, 14f, ice, Paint.Align.RIGHT)
        val dmgColor = if (damage < 50f) mint else if (damage < 80f) 0xFFF6B83F.toInt() else 0xFFFF6B6B.toInt()
        bar(c, 40f, 124f, 240f, 134f, damage / 100f, dmgColor, 0xFF253343.toInt())

        text(c, "BOOST", 40f, 155f, 14f, muted, Paint.Align.LEFT)
        text(c, "" + boost.toInt() + "%", 240f, 155f, 14f, ice, Paint.Align.RIGHT)
        val boostColor = if (boosting) 0xFFFFD36A.toInt() else amber
        bar(c, 40f, 162f, 240f, 172f, boost / 100f, boostColor, 0xFF253343.toInt())

        val secs = runTime.toInt()
        text(c, "TIME " + secs / 60 + ":" + (secs % 60).toString().padStart(2, '0'), 40f, 190f, 18f, ice, Paint.Align.LEFT, typeMono)
        for (t in 0 until 4) {
            val tx = 176f + t * 16f
            paint.color = 0xFF0A111A.toInt()
            rect.set(tx - 1.5f, 170f, tx + 12.5f, 192f)
            c.drawRoundRect(rect, 4f, 4f, paint)
            paint.color = if (popped[t]) 0xFFFF5A5A.toInt() else mint
            rect.set(tx, 171.5f, tx + 11f, 190.5f)
            c.drawRoundRect(rect, 3f, 3f, paint)
            paint.color = if (popped[t]) 0xFF6D2020.toInt() else 0xFF1F5F4A.toInt()
            rect.set(tx + 3f, 175f, tx + 8f, 187f)
            c.drawRoundRect(rect, 2f, 2f, paint)
        }

        // ---- Top centre: county progress and wanted stars ----
        val left = viewW * 0.25f
        val right = viewW * 0.75f
        panel(c, left - 10f, 10f, right + 10f, 74f)
        val seg = (right - left) / 6f
        for (i in 0 until 6) {
            val sl = left + i * seg + 4f
            val sr = left + (i + 1) * seg - 4f
            paint.color = 0xFF223142.toInt()
            rect.set(sl, 22f, sr, 35f)
            c.drawRoundRect(rect, 6f, 6f, paint)
            val fill = ((distance - i * countyLength) / countyLength).coerceIn(0f, 1f)
            if (fill > 0.004f) {
                paint.color = if (i == county) amber else mint
                rect.set(sl, 22f, sl + (sr - sl) * fill, 35f)
                c.drawRoundRect(rect, 6f, 6f, paint)
            }
            if (i == county && fill > 0.02f) {
                val mx = sl + (sr - sl) * fill
                paint.color = ice
                c.drawCircle(mx.coerceIn(sl + 4f, sr - 4f), 28.5f, 3.2f, paint)
            }
            text(c, countyNames[i], (sl + sr) / 2f, 59f, 13f,
                if (i == county) amber else if (i < county) ice else muted, Paint.Align.CENTER)
        }

        val cx = viewW / 2f
        panel(c, cx - 128f, 82f, cx + 128f, 128f, 0xB80B141F.toInt(), 16f, 0x26FFFFFF)
        for (i in 0 until 5) {
            val sx2 = cx - 88f + i * 44f
            if (i < wanted) glowScreen(c, sx2, 105f, 9f, 0xFFFFC107.toInt(), 34)
            star(c, sx2, 105f, 16.5f, if (i < wanted) 0xFFFFC64A.toInt() else 0xFF465566.toInt())
        }

        // ---- Banner and warnings ----
        if (bannerTime > 0f) {
            val fade = (bannerTime.coerceIn(0f, 0.4f) / 0.4f)
            val bw = textWidth(bannerText, 32f)
            panel(c, cx - bw / 2f - 26f, 144f, cx + bw / 2f + 26f, 196f,
                withAlpha(0xB80A121C.toInt(), (fade * 190f).toInt()), 17f, withAlpha(0x99F6B83F.toInt(), (fade * 170f).toInt()))
            text(c, bannerText, cx, 180f, 32f, withAlpha(auroraBanner(), (fade * 255f).toInt()))
        }
        if (pinTime > 0.3f) {
            panel(c, cx - 152f, 214f, cx + 152f, 276f, 0xD42A0E13.toInt(), 18f, 0x99FF6B6B.toInt())
            text(c, "PINNED! " + (6 - pinTime.toInt()).coerceIn(1, 5), cx, 258f, 44f, 0xFFFF8585.toInt())
        }

        val flash = ((runTime * 8f).toInt() % 2) == 0
        for (st in strips) {
            val z = st.s - distance
            if (z > 8f) {
                val wx2 = sx(lanes[st.lane], 45f).coerceIn(150f, viewW - 150f)
                val bob = sin(runTime * 8f) * 3f
                val alpha = if (flash) 255 else 150
                tri(c, withAlpha(0xFFFF5A3A.toInt(), alpha), wx2, 248f + bob, wx2 + 22f, 282f + bob, wx2 - 22f, 282f + bob)
                text(c, "!", wx2, 278f + bob, 24f, withAlpha(Color.WHITE, alpha), Paint.Align.CENTER)
            }
        }

        // Police just behind the rig appear at the lower screen edge.
        for (k in cops) {
            val z = k.s - distance
            if (k.leaving || z > -3f) continue
            val mx = sx(k.x, 0f).coerceIn(360f, viewW - 360f)
            val col = if (flash) 0xFFFF3A3A.toInt() else 0xFF3A78FF.toInt()
            glowScreen(c, mx, 690f, 17f, col, 85)
            tri(c, col, mx, 680f, mx + 21f, 710f, mx - 21f, 710f)
            tri(c, withAlpha(Color.WHITE, 170), mx, 689f, mx + 10f, 706f, mx - 10f, 706f)
        }

        bRepair.label = "FIX x" + repairKits
        bLight.label = if (headlights) "LIGHT ON" else "LIGHT"
        for (b in playButtons) button(c, b, 242)
    }

    private fun auroraBanner(): Int = if (pal.night > 0.65f) 0xFFFFD36A.toInt() else 0xFFFFE08A.toInt()

    private fun dim(c: Canvas) {
        paint.style = Paint.Style.FILL
        paint.color = 0xB60A111B.toInt()
        c.drawRect(-8f, -8f, viewW + 8f, viewH + 8f, paint)
    }

    private fun drawMenu(c: Canvas) {
        val cx = viewW / 2f
        skyPaint.shader = LinearGradient(
            0f, 0f, 0f, viewH,
            intArrayOf(0xD208111D.toInt(), 0xB40C1623.toInt(), 0x8C0A111A.toInt()),
            floatArrayOf(0f, 0.52f, 1f), Shader.TileMode.CLAMP
        )
        c.drawRect(-8f, -8f, viewW + 8f, viewH + 8f, skyPaint)

        text(c, "v2.0", viewW - 36f, 38f, 16f, muted, Paint.Align.RIGHT)

        // Small kicker pill above the title.
        val kicker = "LOW-POLY HIGHWAY PURSUIT"
        val kw = textWidth(kicker, 18f, typeBlack, 3.2f)
        panel(c, cx - kw / 2f - 24f, 74f, cx + kw / 2f + 24f, 114f, 0xA80A121D.toInt(), 20f, 0x66F6B83F.toInt())
        textSpaced(c, kicker, cx, 102f, 18f, amber, 3.2f)

        // Warm glow and a two-tone poster title.
        glowScreen(c, cx, 290f, 130f, 0xFFFFB347.toInt(), 26)
        textSpaced(c, "BIG RIG", cx, 236f, 106f, ice, 2.5f)
        textSpaced(c, "OUTRUN", cx, 342f, 106f, amber, 2.5f)
        paint.color = amber
        rect.set(cx - 48f, 366f, cx + 48f, 370f)
        c.drawRoundRect(rect, 2f, 2f, paint)
        text(c, "SIX COUNTIES. ONE STATE LINE.", cx, 414f, 27f, ice)

        button(c, bPlay)
        button(c, bHow)
        text(c, "Ram police while boosting  •  Dodge spikes  •  Finish all six counties",
            cx, 696f, 18f, 0xFFB5C3D2.toInt())
    }

    private fun drawHowTo(c: Canvas) {
        val cx = viewW / 2f
        dim(c)
        panel(c, cx - 440f, 38f, cx + 440f, 700f, 0xD40B141F.toInt(), 22f, 0x38FFFFFF)
        text(c, "HOW TO PLAY", cx, 104f, 46f, amber)
        text(c, "Keep the rig alive for six counties.", cx, 140f, 21f, muted)
        paint.color = 0x30FFFFFF
        c.drawRect(cx - 390f, 158f, cx + 390f, 160f, paint)
        val lines = arrayOf(
            "Drive through all six counties. Cross the State Line gate to win.",
            "LEFT / RIGHT steer. The rig is heavy, so turn early.",
            "GAS speeds up. BRAKE slows down. BOOST gives a fast burst.",
            "Ram police while boosting, or lead them onto spikes and roadblocks.",
            "Stopped next to police for five seconds? You are busted.",
            "FIX repairs damage and blown tires. You carry four kits."
        )
        for (i in lines.indices) {
            paint.color = amber
            rect.set(cx - 398f, 199f + i * 54f, cx - 388f, 209f + i * 54f)
            c.drawRoundRect(rect, 2f, 2f, paint)
            text(c, lines[i], cx, 208f + i * 54f, 24f, ice)
        }
        button(c, bBack)
    }

    private fun drawPause(c: Canvas) {
        val cx = viewW / 2f
        dim(c)
        panel(c, cx - 320f, 78f, cx + 320f, 652f, 0xD40B141F.toInt(), 22f, 0x38FFFFFF)
        textSpaced(c, "PAUSED", cx, 166f, 58f, ice, 3f)
        text(c, "The chase will wait.", cx, 208f, 23f, muted)
        button(c, bResume)
        val secs = runTime.toInt()
        text(c, "SPEED " + (speed * 2.237f).toInt() + " MPH     COUNTY " + (county + 1) + "/6     DAMAGE " + damage.toInt() + "%",
            cx, 424f, 22f, ice)
        text(c, "BOOST " + boost.toInt() + "%     TIME " + secs / 60 + ":" + (secs % 60).toString().padStart(2, '0') +
            "     WANTED " + wanted + "/5", cx, 462f, 22f, ice)
        button(c, bRestart)
        button(c, bMenu)
    }

    private fun drawEnd(c: Canvas) {
        val cx = viewW / 2f
        dim(c)
        val accent = if (won) mint else 0xFFFF7A7A.toInt()
        panel(c, cx - 440f, 46f, cx + 440f, 654f, 0xD60B141F.toInt(), 22f, withAlpha(accent, 120))
        textSpaced(c, if (won) "RUN COMPLETE" else "RUN OVER", cx, 86f, 16f, withAlpha(accent, 235), 2.8f)
        val title = when {
            won -> "YOU CROSSED THE STATE LINE!"
            busted -> "BUSTED!"
            else -> "TRUCK WRECKED"
        }
        val subtitle = when {
            won -> "Six counties cleared. The rig made it."
            busted -> "The police boxed the rig in."
            else -> "The rig could not take more damage."
        }
        text(c, title, cx, 142f, if (busted) 54f else 46f, accent)
        text(c, subtitle, cx, 182f, 22f, muted)
        paint.color = 0x30FFFFFF
        c.drawRect(cx - 365f, 204f, cx + 365f, 206f, paint)

        val secs = runTime.toInt()
        val tenths = (distance / 160.934f).toInt()
        val miles = (tenths / 10).toString() + "." + (tenths % 10) + " miles"
        val rows = arrayOf(
            Pair("TIME", (secs / 60).toString() + ":" + (secs % 60).toString().padStart(2, '0')),
            Pair("DISTANCE", miles),
            Pair("TOP SPEED", (topSpeed * 2.237f).toInt().toString() + " MPH"),
            Pair("DAMAGE", damage.toInt().toString() + "%"),
            Pair("TOP WANTED", topWanted.toString() + " / 5"),
            Pair("POLICE WRECKED", wrecks.toString())
        )
        for (i in rows.indices) {
            val y = 246f + i * 44f
            text(c, rows[i].first, cx - 365f, y, 21f, muted, Paint.Align.LEFT)
            text(c, rows[i].second, cx + 365f, y, 23f, ice, Paint.Align.RIGHT, typeMono)
            paint.color = 0x14FFFFFF
            c.drawRect(cx - 365f, y + 14f, cx + 365f, y + 15f, paint)
        }
        button(c, bRestart)
        button(c, bMenu)
    }
}

