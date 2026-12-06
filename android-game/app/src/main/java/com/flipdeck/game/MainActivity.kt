package com.flipdeck.game

import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.random.Random

class MainActivity : Activity(), SensorEventListener {
    private lateinit var sensorManager: SensorManager
    private var gyro: Sensor? = null
    private lateinit var gameView: FlipdeckView
    private var armed = false
    private var lastGyroAt = 0L
    private var rotationX = 0f
    private var rotationY = 0f
    private var rotationZ = 0f
    private var boardAngle = 0f
    private var currentTrick = "Ready when you are"
    private var helper = "Keep your phone securely in your hand."
    private var combo = 0
    private var bestCombo = 0
    private var landed = 0
    private var totalPoints = 0
    private var lastRotationDegrees = 0
    private var lastPoints = 0
    private var playerScore = 0
    private var botScore = 0
    private var gameOver = false
    private var coins = 120
    private var selectedSkin = 0
    private var screen = Screen.HOME
    private var mode = Mode.PRACTICE
    private var sessionMessage = "Wrist rolls, clean landings."
    private var discovered = mutableSetOf<String>()
    private val tricks = listOf("Kickflip", "Heelflip", "Pop Shuvit", "FS Shuvit", "Varial Flip", "Hardflip", "360 Flip", "Impossible")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(15, 22, 27)
        window.navigationBarColor = Color.rgb(15, 22, 27)
        window.decorView.systemUiVisibility = 0
        val prefs = getSharedPreferences("flipdeck", Context.MODE_PRIVATE)
        coins = prefs.getInt("coins", 120)
        landed = prefs.getInt("landed", 0)
        totalPoints = prefs.getInt("points", 0)
        bestCombo = prefs.getInt("best", 0)
        selectedSkin = prefs.getInt("skin", 0)
        discovered = prefs.getStringSet("tricks", emptySet())?.toMutableSet() ?: mutableSetOf()
        sensorManager = getSystemService(SENSOR_SERVICE) as SensorManager
        gyro = sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
        gameView = FlipdeckView(this)
        setContentView(gameView)
    }

    override fun onResume() {
        super.onResume()
        gyro?.let { sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
    }

    override fun onPause() {
        super.onPause()
        sensorManager.unregisterListener(this)
        if (armed) finishTrick()
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (!armed || event.sensor.type != Sensor.TYPE_GYROSCOPE) return
        val now = event.timestamp
        if (lastGyroAt != 0L) {
            val dt = ((now - lastGyroAt) / 1_000_000_000f).coerceIn(0f, 0.08f)
            rotationX += event.values[0] * dt
            rotationY += event.values[1] * dt
            rotationZ += event.values[2] * dt
            boardAngle += (event.values[0] + event.values[1]) * dt * 48f
        }
        lastGyroAt = now
        gameView.invalidate()
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private fun armTrick() {
        armed = true
        rotationX = 0f; rotationY = 0f; rotationZ = 0f; boardAngle = 0f; lastGyroAt = 0L
        currentTrick = "Board is in motion"
        helper = "Roll your wrist, then tap CATCH IT. Don't throw your phone."
        gameView.invalidate()
    }

    private fun finishTrick() {
        if (!armed) return
        armed = false
        lastGyroAt = 0L
        val flip = abs(rotationX) + abs(rotationY)
        val spin = abs(rotationZ)
        lastRotationDegrees = ((flip + spin) * 180f / Math.PI.toFloat()).roundToInt()
        val turns = when {
            flip > 8.0f -> 3
            flip > 5.1f -> 2
            flip > 2.1f -> 1
            else -> 0
        }
        val spinTurns = when {
            spin > 8.0f -> 3
            spin > 5.0f -> 2
            spin > 2.1f -> 1
            else -> 0
        }
        val name = when {
            turns == 0 && spinTurns == 0 -> "Nollie Pop"
            turns > 0 && spinTurns > 0 -> listOf("Varial Flip", "Hardflip", "360 Flip")[((turns + spinTurns) % 3)]
            spinTurns > 0 -> listOf("Pop Shuvit", "FS Shuvit", "360 Shuvit")[(spinTurns - 1).coerceIn(0, 2)]
            else -> listOf("Kickflip", "Double Kickflip", "Triple Kickflip")[(turns - 1).coerceIn(0, 2)]
        }
        val clean = gyro == null || flip + spin > 0.65f
        if (clean) {
            currentTrick = name
            landed++
            combo++
            bestCombo = maxOf(combo, bestCombo)
            lastPoints = 100 + ((lastRotationDegrees - 180).coerceAtLeast(0) / 180) * 50 + ((combo - 1) * 25)
            totalPoints += lastPoints
            val coinsEarned = if (turns + spinTurns >= 2) 18 else 8
            coins += coinsEarned
            discovered.add(name)
            helper = "Giro aprox.: ${lastRotationDegrees}° · aterrizaje limpio"
            sessionMessage = "+$lastPoints PUNTOS  ·  +$coinsEarned monedas"
            if (mode == Mode.SKATE && !gameOver) {
                playerScore++
                if (Random.nextInt(100) < 65) botScore++
            }
            haptic(true)
            persist()
        } else {
            currentTrick = "Missed the catch"
            lastPoints = 0
            helper = "Giro aprox.: ${lastRotationDegrees}° · vuelve a intentarlo"
            combo = 0
            sessionMessage = "0 PUNTOS  ·  combo reiniciado"
            if (mode == Mode.SKATE && !gameOver) botScore++
            haptic(false)
        }
        if (mode == Mode.SKATE && maxOf(playerScore, botScore) >= 5) {
            gameOver = true
            helper = if (playerScore > botScore) "You win the battle! Tap REMATCH to play again." else "Bot takes this round. Tap REMATCH to skate again."
            currentTrick = if (playerScore > botScore) "YOU WIN" else "BOT WINS"
        }
        gameView.invalidate()
    }

    @Suppress("DEPRECATION")
    private fun haptic(success: Boolean) {
        try {
            val vibrator = if (android.os.Build.VERSION.SDK_INT >= 31) {
                (getSystemService(VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
            } else {
                getSystemService(VIBRATOR_SERVICE) as Vibrator
            }
            if (android.os.Build.VERSION.SDK_INT >= 26) {
                vibrator.vibrate(VibrationEffect.createOneShot(if (success) 35 else 80, if (success) 90 else 45))
            } else {
                vibrator.vibrate(if (success) 35 else 80)
            }
        } catch (_: Exception) { }
    }

    private fun persist() {
        getSharedPreferences("flipdeck", Context.MODE_PRIVATE).edit()
            .putInt("coins", coins).putInt("landed", landed).putInt("points", totalPoints).putInt("best", bestCombo)
            .putInt("skin", selectedSkin).putStringSet("tricks", discovered).apply()
    }

    private fun play(selected: Mode) {
        mode = selected
        screen = Screen.PLAY
        playerScore = 0
        botScore = 0
        gameOver = false
        currentTrick = "Ready when you are"
        lastRotationDegrees = 0
        lastPoints = 0
        sessionMessage = "Wrist rolls, clean landings."
        helper = if (gyro == null) "Gyroscope unavailable — tap to demo a landing." else "Keep a secure grip. Roll your wrist, then catch."
        combo = 0
        gameView.invalidate()
    }

    private fun hit(x: Float, y: Float) {
        when (screen) {
            Screen.HOME -> when {
                y in 340f..455f -> play(Mode.PRACTICE)
                y in 475f..590f -> play(Mode.SKATE)
                y > 735f && x < 210f -> screen = Screen.BOOK
                y > 735f -> screen = Screen.GARAGE
            }
            Screen.PLAY -> when {
                y < 100f -> { armed = false; screen = Screen.HOME }
                y in 620f..735f -> if (gameOver) play(mode) else if (armed) finishTrick() else armTrick()
            }
            Screen.BOOK -> if (y < 110f || y > 790f) screen = Screen.HOME
            Screen.GARAGE -> when {
                y < 110f || y > 790f -> screen = Screen.HOME
                y in 650f..750f -> {
                    val next = (selectedSkin + 1) % 4
                    val price = if (next == 0) 0 else 80 * next
                    if (next == 0 || coins >= price) {
                        coins -= price; selectedSkin = next; persist()
                    } else sessionMessage = "Play a few rounds to earn more coins."
                }
            }
        }
        gameView.invalidate()
    }

    private enum class Screen { HOME, PLAY, BOOK, GARAGE }
    private enum class Mode { PRACTICE, SKATE }

    private inner class FlipdeckView(context: Context) : View(context) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        private val viewScaleX get() = width / 420f
        private val viewScaleY get() = height / 900f
        private val ink = Color.rgb(15, 22, 27)
        private val panel = Color.rgb(27, 38, 44)
        private val muted = Color.rgb(154, 169, 170)
        private val lime = Color.rgb(210, 255, 89)
        private val orange = Color.rgb(255, 132, 81)
        private val skinColors = intArrayOf(Color.rgb(210, 255, 89), Color.rgb(255, 132, 81), Color.rgb(116, 170, 255), Color.rgb(224, 130, 255))

        override fun onTouchEvent(event: MotionEvent): Boolean {
            if (event.action == MotionEvent.ACTION_UP) {
                hit(event.x / viewScaleX, event.y / viewScaleY)
                performClick()
            }
            return true
        }

        override fun performClick(): Boolean {
            super.performClick()
            return true
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            canvas.save()
            canvas.scale(viewScaleX, viewScaleY)
            p.shader = LinearGradient(0f, 0f, 420f, 900f, ink, Color.rgb(22, 33, 37), Shader.TileMode.CLAMP)
            canvas.drawRect(0f, 0f, 420f, 900f, p)
            p.shader = null
            when (screen) {
                Screen.HOME -> drawHome(canvas)
                Screen.PLAY -> drawPlay(canvas)
                Screen.BOOK -> drawBook(canvas)
                Screen.GARAGE -> drawGarage(canvas)
            }
            canvas.restore()
        }

        private fun text(c: Canvas, value: String, x: Float, y: Float, size: Float, color: Int, bold: Boolean = false, align: Paint.Align = Paint.Align.LEFT) {
            p.color = color; p.textSize = size; p.typeface = if (bold) android.graphics.Typeface.create("sans-serif-black", 0) else android.graphics.Typeface.create("sans-serif", 0); p.textAlign = align; p.style = Paint.Style.FILL; p.shader = null
            canvasDrawText(c, value, x, y)
        }
        private fun canvasDrawText(c: Canvas, value: String, x: Float, y: Float) { c.drawText(value, x, y, p) }
        private fun rr(c: Canvas, l: Float, t: Float, r: Float, b: Float, radius: Float, color: Int) {
            p.shader = null; p.color = color; p.style = Paint.Style.FILL; c.drawRoundRect(RectF(l,t,r,b),radius,radius,p)
        }
        private fun outline(c: Canvas, l: Float, t: Float, r: Float, b: Float, radius: Float, color: Int) {
            p.shader = null; p.color = color; p.style = Paint.Style.STROKE; p.strokeWidth = 1.4f; c.drawRoundRect(RectF(l,t,r,b),radius,radius,p); p.style = Paint.Style.FILL
        }
        private fun line(c: Canvas, x1: Float, y1: Float, x2: Float, y2: Float, color: Int, sw: Float = 1f) { p.color=color; p.strokeWidth=sw; p.style=Paint.Style.STROKE; c.drawLine(x1,y1,x2,y2,p); p.style=Paint.Style.FILL }
        private fun header(c: Canvas, label: String, showCoin: Boolean = true) {
            text(c,"FLIPDECK",24f,47f,17f,lime,true)
            text(c,label.uppercase(),396f,46f,10f,muted,true,Paint.Align.RIGHT)
            line(c,24f,65f,396f,65f,Color.rgb(52,67,70))
            if (showCoin) { text(c,"◈  $coins",396f,92f,12f,lime,true,Paint.Align.RIGHT) }
        }
        private fun button(c: Canvas, title: String, sub: String, y: Float, icon: String, accent: Int) {
            rr(c,22f,y,398f,y+98f,18f,panel); rr(c,36f,y+16f,82f,y+82f,16f,Color.rgb(38,52,55))
            text(c,icon,59f,y+56f,22f,accent,true,Paint.Align.CENTER)
            text(c,title,101f,y+40f,18f,Color.WHITE,true); text(c,sub,101f,y+65f,11f,muted)
            text(c,"↗",370f,y+56f,20f,accent,true,Paint.Align.CENTER)
        }
        private fun drawHome(c: Canvas) {
            header(c,"STREET SESSION")
            text(c,"YOUR POCKET.",24f,148f,34f,Color.WHITE,true)
            text(c,"YOUR NEXT TRICK.",24f,185f,34f,lime,true)
            text(c,"A tiny skate session, wherever you are.",24f,214f,13f,muted)
            rr(c,22f,236f,398f,322f,20f,Color.rgb(35,49,51))
            // Original vector skate deck; no borrowed game art.
            board(c,212f,282f,0.13f,1.0f)
            text(c,"WRIST ROLL  ·  CLEAN CATCH",210f,306f,9f,Color.rgb(183,198,187),true,Paint.Align.CENTER)
            text(c,"PICK YOUR SESSION",24f,329f,11f,muted,true)
            button(c,"FREE SKATE","Practice flips & build a combo",344f,"✳",lime)
            button(c,"S.K.A.T.E. CHALLENGE","First to five landings vs the bot",456f,"VS",orange)
            rr(c,22f,582f,398f,653f,16f,Color.rgb(42,53,43))
            text(c,"SESSION RECORD",40f,609f,10f,muted,true)
            text(c,"$landed",40f,634f,21f,Color.WHITE,true)
            text(c,"TRICKS",40f,649f,8f,muted)
            line(c,148f,597f,148f,638f,Color.rgb(73,88,71))
            text(c,"$totalPoints",210f,634f,19f,lime,true,Paint.Align.CENTER)
            text(c,"TOTAL PUNTOS",210f,649f,8f,muted,false,Paint.Align.CENTER)
            line(c,272f,597f,272f,638f,Color.rgb(73,88,71))
            text(c,"$bestCombo",380f,634f,21f,Color.WHITE,true,Paint.Align.RIGHT)
            text(c,"MEJOR COMBO",380f,649f,8f,muted,false,Paint.Align.RIGHT)
            text(c,"Hold on tight — no tossing needed.",210f,690f,11f,muted,false,Paint.Align.CENTER)
            bottomNav(c, "HOME")
        }
        private fun board(c: Canvas, cx: Float, cy: Float, angle: Float, scale: Float) {
            c.save(); c.rotate(angle, cx, cy); c.scale(scale,scale,cx,cy)
            // soft shadow
            p.color=Color.argb(75,0,0,0); c.drawOval(RectF(cx-88,cy+47,cx+88,cy+70),p)
            rr(c,cx-35,cy-95,cx+35,cy+95,34f,Color.rgb(225,226,207))
            rr(c,cx-31,cy-89,cx+31,cy+89,30f,skinColors[selectedSkin.coerceIn(0,3)])
            rr(c,cx-21,cy-69,cx+21,cy+69,20f,Color.rgb(33,45,46))
            p.color=Color.WHITE; p.alpha=70; c.drawCircle(cx,cy,15f,p); p.alpha=255
            text(c,"F",cx,cy+9f,24f,Color.WHITE,true,Paint.Align.CENTER)
            rr(c,cx-44,cy-63,cx-34,cy-35,4f,Color.rgb(173,181,176)); rr(c,cx+34,cy+35,cx+44,cy+63,4f,Color.rgb(173,181,176))
            c.restore()
        }
        private fun bottomNav(c: Canvas, active: String) {
            line(c,22f,748f,398f,748f,Color.rgb(52,67,70))
            val homeColor = if (active=="HOME") lime else muted
            val bookColor = if (active=="BOOK") lime else muted
            val garageColor = if (active=="GARAGE") lime else muted
            text(c,"⌂",76f,790f,22f,homeColor,true,Paint.Align.CENTER); text(c,"HOME",76f,814f,9f,homeColor,true,Paint.Align.CENTER)
            text(c,"▤",210f,790f,20f,bookColor,true,Paint.Align.CENTER); text(c,"TRICKBOOK",210f,814f,9f,bookColor,true,Paint.Align.CENTER)
            text(c,"◇",344f,790f,22f,garageColor,true,Paint.Align.CENTER); text(c,"GARAGE",344f,814f,9f,garageColor,true,Paint.Align.CENTER)
            text(c,"FLIPDECK  •  MADE FOR YOUR ANDROID",210f,866f,9f,Color.rgb(100,119,119),true,Paint.Align.CENTER)
        }
        private fun drawPlay(c: Canvas) {
            header(c, if (mode==Mode.PRACTICE) "FREE SKATE" else "VS THE BOT")
            text(c,"‹  BACK",24f,94f,12f,muted,true)
            rr(c,22f,114f,398f,180f,17f,panel)
            text(c,if (mode==Mode.SKATE) "YOU" else "COMBO",43f,145f,10f,muted,true)
            text(c,if (mode==Mode.SKATE) "$playerScore" else "x${combo.coerceAtLeast(1)}",43f,172f,22f,lime,true)
            text(c,if (mode==Mode.SKATE) "BOT  $botScore" else "SESSION",210f,145f,10f,muted,true,Paint.Align.CENTER)
            text(c,if (mode==Mode.SKATE) "FIRST TO FIVE" else "$landed LANDED",210f,171f,15f,Color.WHITE,true,Paint.Align.CENTER)
            text(c,"COINS  ◈ $coins",375f,155f,10f,lime,true,Paint.Align.RIGHT)
            text(c,if (gyro==null) "TOUCH DEMO" else "MOTION READY",375f,174f,9f,muted,true,Paint.Align.RIGHT)
            rr(c,22f,196f,398f,516f,20f,Color.rgb(33,47,48))
            p.color=Color.rgb(46,66,63); c.drawCircle(210f,342f,113f,p)
            p.color=Color.rgb(59,80,71); p.style=Paint.Style.STROKE; p.strokeWidth=1f; c.drawCircle(210f,342f,90f,p); p.style=Paint.Style.FILL
            board(c,210f,338f,if(armed) boardAngle else 0f,0.78f)
            val accent=if (currentTrick.contains("Missed")) orange else lime
            text(c,currentTrick,210f,490f,25f,if(currentTrick=="Ready when you are") Color.WHITE else accent,true,Paint.Align.CENTER)
            text(c,helper.take(55),210f,516f,10f,muted,false,Paint.Align.CENTER)
            rr(c,44f,539f,376f,590f,11f,Color.rgb(27,39,41))
            val motionLabel = if (armed) {
                "GIRO ACTUAL: ${((abs(rotationX)+abs(rotationY)+abs(rotationZ))*180f/Math.PI.toFloat()).roundToInt()}°"
            } else {
                "ÚLTIMO GIRO: ${lastRotationDegrees}°  ·  $totalPoints PTS"
            }
            text(c,motionLabel,210f,570f,10f,muted,true,Paint.Align.CENTER)
            rr(c,22f,620f,398f,702f,17f,if(armed) orange else lime)
            text(c,when { gameOver -> "REMATCH"; armed -> "CATCH IT"; else -> "ARM TRICK" },210f,670f,16f,ink,true,Paint.Align.CENTER)
            text(c,when { gameOver -> "Play another first-to-five battle"; armed -> "Tap when the board comes back around"; else -> "Keep a secure grip • wrist roll only" },210f,730f,10f,muted,false,Paint.Align.CENTER)
            text(c,sessionMessage,210f,775f,11f,Color.rgb(177,196,180),true,Paint.Align.CENTER)
            text(c,"Tap ARM, roll your wrist, tap CATCH. Never throw your phone.",210f,843f,10f,Color.rgb(100,119,119),false,Paint.Align.CENTER)
        }
        private fun drawBook(c: Canvas) {
            header(c,"TRICKBOOK",false)
            text(c,"TRICKS FOUND",24f,124f,11f,muted,true)
            text(c,"${discovered.size} / ${tricks.size}",24f,164f,33f,lime,true)
            text(c,"Every landing goes in your pocket index.",24f,188f,12f,muted)
            var y=225f
            tricks.forEachIndexed { i, trick ->
                rr(c,22f,y,398f,y+58f,14f,panel)
                rr(c,36f,y+12f,70f,y+46f,10f,if(discovered.contains(trick)) Color.rgb(48,64,48) else Color.rgb(37,47,50))
                text(c,if(discovered.contains(trick)) "✓" else "${(i+1).toString().padStart(2,'0')}",53f,y+35f,12f,if(discovered.contains(trick)) lime else muted,true,Paint.Align.CENTER)
                text(c,if(discovered.contains(trick)) trick else "???",88f,y+36f,14f,if(discovered.contains(trick)) Color.WHITE else muted,true)
                text(c,if(discovered.contains(trick)) "LANDED" else "NOT FOUND",379f,y+35f,8f,muted,true,Paint.Align.RIGHT)
                y+=66f
            }
            bottomNav(c,"BOOK")
        }
        private fun drawGarage(c: Canvas) {
            header(c,"THE GARAGE")
            text(c,"MAKE IT YOURS.",24f,143f,30f,Color.WHITE,true)
            text(c,"Earn coins from every clean landing.",24f,172f,12f,muted)
            rr(c,22f,200f,398f,518f,20f,Color.rgb(34,48,49))
            board(c,210f,349f,0f,1.0f)
            text(c,"${listOf("LIME CIRCUIT","EMBER","BLUE HOUR","VIOLET STATIC")[selectedSkin]}",210f,477f,14f,Color.WHITE,true,Paint.Align.CENTER)
            text(c,"STYLE ${selectedSkin+1}  /  4",210f,496f,9f,muted,true,Paint.Align.CENTER)
            val next=(selectedSkin+1)%4; val price=if(next==0) 0 else 80*next
            rr(c,22f,650f,398f,714f,16f,lime)
            text(c,if(next==selectedSkin) "SELECTED" else "UNLOCK NEXT  ·  ◈ $price",210f,690f,13f,ink,true,Paint.Align.CENTER)
            text(c,"Your coins: $coins",210f,746f,11f,muted,false,Paint.Align.CENTER)
            bottomNav(c,"GARAGE")
        }
    }

}
