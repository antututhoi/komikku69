package com.gor69.aquarium

import android.content.Context
import android.content.SharedPreferences
import kotlin.random.Random

/** All settings, read from one place. Every change is saved at once and shows live. */
data class AquaSettings(
    // fish
    val count: Int,
    /** smallest / biggest fish, as a factor of the normal size */
    val sizeMin: Float,
    val sizeMax: Float,
    val species: List<Species>,
    val eyes: Boolean,
    val mouth: Boolean,
    /** dp, 0 = no outline */
    val fishOutline: Float,
    /** 0 = automatic (a darker shade of the fish) */
    val fishOutlineColor: Int,
    /** 0 = even mix (every chosen group and type shows up), 1 = natural (common types more often) */
    val mix: Int,
    /** 0 = real sizes (small fish are small), 1 = similar sizes */
    val sizeStyle: Int,
    /** seed for the fish only (Randomize changes it) */
    val fishSeed: Long,
    /** Randomize also gave each group a random share of the fish */
    val randomShares: Boolean,
    val plantSeed: Long,
    val floorSeed: Long,
    /** see-through per kind: 0.1..1 */
    val fishOpacity: Float,
    val plantOpacity: Float,
    val floorOpacity: Float,
    /** deep water look on the fish too (much lighter than on the floor) */
    val fishFx: Boolean,
    /** the water color used by the deep water look */
    val waterColor: Int,
    /** 0 = top view (pond), 1 = side view (tank) */
    val viewMode: Int,
    /** side view: where the water surface is, % from the top of the area */
    val waterLevel: Int,
    /** side view: water color over the whole tank, 0..10 */
    val tankTint: Int,
    // behaviour
    val reactTouch: Boolean,
    val chase: Boolean,
    val surface: Boolean,
    val nibble: Boolean,
    val rest: Boolean,
    // touch
    /** 0 mixed (curious fish come, shy fish flee), 1 all flee, 2 all come */
    val touchStyle: Int,
    val touchRipple: Boolean,
    val plantPush: Boolean,
    /** 1..10 */
    val plantPushPower: Int,
    /** exact touches over other apps through Shizuku */
    val shizukuTouch: Boolean,
    /** play mode: the aquarium area takes the touches (apps under it can't be touched) */
    val touchMode: Boolean,
    /** seconds until play mode turns itself off (always on, at most 5 min) */
    val touchModeAuto: Int,
    /** ms between touch effects (ripple, scare, push) */
    val touchCooldown: Int,
    // colors
    val palette: String,
    val custom: List<Int>,
    // plants
    val plantCount: Int,
    val plantSize: Float,
    val plantTypes: List<PlantType>,
    /** 0 off (full size), 1 slow, 2 normal, 3 fast */
    val growth: Int,
    val plantOutline: Float,
    val plantOutlineColor: Int,
    /** 0 still .. 10 fast */
    val plantDrift: Int,
    /** 0 natural (floating plants roam, rooted ones stay near their spot), 1 all stay, 2 all roam, 3 random */
    val driftStyle: Int,
    // pond floor
    val decorCount: Int,
    val decorSize: Float,
    val decorTypes: List<DecorType>,
    /** 0 = along the edges, 1 = anywhere */
    val decorPlace: Int,
    /** along the edges: how much of each thing goes past the edge (0..60 %) */
    val decorHang: Int,
    /** deep water look: 0..10 each (0 = off) */
    val floorTint: Int,
    val floorBlur: Int,
    val floorWobble: Int,
    val caustics: Int,
    val bubbles: Int,
    // water
    val ripples: Boolean,
    /** random ripples per minute */
    val rippleRate: Int,
    /** 1 slow .. 10 fast */
    val rippleSpeed: Int,
    val fishToRipple: Boolean,
    // area (fractions of the screen kept free)
    val areaTop: Float,
    val areaBottom: Float,
    val areaLeft: Float,
    val areaRight: Float,
    /** fish swim in a frame along the screen edges */
    val edgeRing: Boolean,
    /** frame thickness, % of the screen width */
    val edgeThick: Int,
    val edgeTop: Boolean,
    val edgeBottom: Boolean,
    val edgeLeft: Boolean,
    val edgeRight: Boolean,
    // shadow (fish and plants)
    val shadowOn: Boolean,
    val shadowDist: Float,
    val shadowBlur: Float,
    val shadowDark: Float,
    /** where the shadow falls, degrees (0 = right, 90 = down) */
    val shadowAngle: Int,
    /** plants on the surface shade the fish and the floor */
    val plantShade: Boolean,
    /** side view shadow: 0 = drop shadow like the top view, 1 = on the tank bottom under each fish */
    val sideShadow: Int,
    // display
    /** 0.2..1. Normal mode is held at 0.8 (Android blocks touches through more solid layers). */
    val opacity: Float,
    val fullMode: Boolean,
    /** pixel size, 0 = smooth */
    val pixel: Int,
    /** 0 = pixel filter, 1 = real pixels */
    val pixelMode: Int,
    // battery
    val fps: Int,
    val pauseInSaver: Boolean,
    // app
    val theme: String,
    /** preview height, part of the screen */
    val previewFrac: Float,
    /** preview background */
    val previewBg: Int,
    /** hide the fish layer while the settings screen is open */
    val hideInApp: Boolean,
    val running: Boolean,
    val popSeed: Long,
    // ---- v8
    /** fish use the floor's deep water look (true) or their own (below) */
    val fishLink: Boolean = true,
    val fishTint: Int = 3,
    val fishBlur: Int = 1,
    val fishLight: Int = 0,
    val fishWater: Int = 0xFF1E5A64.toInt(),
    /** Full visibility: keep swimming on the Always On Display / charging screen */
    val aodShow: Boolean = false,
    /** % brightness of the fish on the AOD */
    val aodDim: Int = 60,
    /** background of the live wallpaper and the screen saver */
    val sceneBg: Int = 0xFF0A1C22.toInt(),
    /** colors follow the real time of day (dawn, day, dusk, night) */
    val dayCycle: Boolean = true,
    /** 0 auto (from the date), 1 spring, 2 summer, 3 autumn, 4 winter, 5 off */
    val season: Int = 0,
    /** how many petals, leaves or snowflakes */
    val seasonAmount: Int = 4,
    /** dragonflies, butterflies, a frog on the lily pads, fireflies at night */
    val visitors: Boolean = true,
    /** koi sometimes jump out of the water */
    val koiJump: Boolean = true,
    /** a rare fish comes to visit sometimes */
    val rareVisitor: Boolean = true,
    /** tilting the phone moves the water a little */
    val tilt: Boolean = false,
    /** a new notification drops food */
    val notifFood: Boolean = false,
    /** pause while an app is full screen (videos, games) */
    val pauseFullscreen: Boolean = true,
    /** 2.5D: deeper fish smaller, fish lean into turns, layers shift a little with tilt */
    val depth25: Boolean = true,
    /** how strong the 3D look is, 1..10 */
    val persp: Int = 6,
    /** how things are drawn: 0 = detailed (light, shade, shine), 1 = minimal flat colors. They move in 3D both ways. */
    val style: Int = 0,
    /** sunbeams going down through the water, 0..10 */
    val rays: Int = 3,
    /** sunlight glints sliding on the water surface */
    val glints: Boolean = true,
    // ---- v9: how the fish move
    val motPersonality: Boolean = true,
    val motStyle: Boolean = true,
    val motCurves: Boolean = true,
    val motIdle: Boolean = true,
    val motSocial: Boolean = true,
    val motHome: Boolean = true,
    val motEnergy: Boolean = true,
    // ---- v12: battery
    /** fewer frames while you don't touch the phone */
    val smartFps: Boolean = true,
    /** simpler and slower under 30% battery, pause under 15% (not while charging) */
    val lowBattery: Boolean = true,
    // ---- v14
    /** schools of tiny fish: how many schools (0 = none), fish in each, their size, their colors */
    val schools: Int = 2,
    val schoolSize: Int = 16,
    val schoolScale: Float = 1f,
    val schoolColors: List<Int> = listOf(0, 1, 2, 3),
    /** ripples bend the picture under them */
    val rippleBend: Boolean = true,
    /** calm slow waves through the body, turns on the spot, real rests and quick bursts */
    val motLively: Boolean = true,
    /** calm fish near the surface make tiny gulps */
    val kiss: Boolean = true,
    /** a tap calls the fish: they come one by one and swim round it */
    val tapCall: Boolean = true,
    // ---- v15 / v16
    /** 0 clear, 1 sunny, 2 golden, 3 cloudy, 4 misty, 5 rain, 6 storm, 7 changes by itself */
    val weather: Int = 0,
    /** how many drops, 1..10 */
    val rainAmount: Int = 5,
    /** gusts push the floating plants, 0..10 (rain and storm add their own) */
    val wind: Int = 2,
    /** moving light lines over all the water, 0..10 */
    val waterLight: Int = 0,
    /** deep fish wobble like seen through moving water */
    val deepWobble: Boolean = true,
    /** wallpaper and screen saver: real pond water instead of one plain color */
    val sceneWater: Boolean = true,
    /** 0 = plants anywhere, 1 = along the edges, the middle stays free */
    val plantPlace: Int = 0,
    /** butterflies that live at the pond and sit on the flowers */
    val butterflies: Int = 2,
    /** the tiny fish steal food pellets */
    val foodThief: Boolean = true,
    /** a bird flies over now and then, the fish follow it */
    val bird: Boolean = true,
    val sound: Boolean = false,
    val soundVol: Int = 5,
    /** own colors per fish type: body, first spots, second spots, fins (0 = its natural color) */
    val typeColors: Map<String, List<Int>> = emptyMap(),
    /** test only: jump every few seconds */
    val jumpTest: Boolean = false,
) {
    /** colors for tinted color sets (null = natural colors) */
    val colors: IntArray?
        get() = when (palette) {
            "Natural" -> null
            "Custom" -> custom.toIntArray().takeIf { it.isNotEmpty() } ?: Palettes.colors("Ocean")
            else -> Palettes.colors(palette)
        }

    val minimal get() = style == 1

    /** the same pond made as cheap as possible (battery is getting low) */
    fun light() = copy(style = 1, shadowOn = false, rays = 0, glints = false, caustics = 0, fishLight = 0, fishBlur = 0, waterLight = 0, weather = 0, fps = minOf(fps, 12))

    val side get() = viewMode == 1
    /** the edge frame (top view only: the side view uses the whole screen instead) */
    val frame get() = edgeRing && viewMode == 0
    val fullArea get() = (edgeRing && viewMode == 1) || (!edgeRing && areaTop + areaBottom + areaLeft + areaRight < 0.001f)
    val pixelArt get() = pixel > 1 && pixelMode == 1

    companion object {
        const val PREFS = "aquarium69"
        const val NORMAL_MAX_OPACITY = 0.8f
        val FPS_STEPS = listOf(10, 15, 20, 24, 30, 45, 60)
        val PIXEL_STEPS = listOf(0, 2, 3, 4, 5, 6, 8)
        val AUTO_OFF_STEPS = listOf(15, 30, 60, 120, 300)

        val DEFAULT_CUSTOM = listOf(0xFF7FD8E6.toInt(), 0xFFFFB37A.toInt(), 0xFFF2F2F2.toInt())
        val DEFAULT_SPECIES = listOf("koi_kohaku", "koi_sanke", "koi_showa", "koi_tancho", "koi_ogon", "koi_butterfly", "gold_common", "gold_fantail", "betta", "neon", "guppy", "clown", "cory")
        val DEFAULT_PLANTS = listOf(PlantType.LILY, PlantType.LOTUS, PlantType.DUCKWEED, PlantType.REEDS, PlantType.HYACINTH, PlantType.CATTAIL)
        val DEFAULT_DECOR = listOf(DecorType.ROCK, DecorType.MOSS, DecorType.PEBBLES, DecorType.SHELL)

        fun encode(c: List<Int>) = c.joinToString(",") { Integer.toHexString(it) }

        fun decode(s: String?): List<Int> =
            s?.split(',')?.mapNotNull { it.trim().takeIf { t -> t.isNotEmpty() }?.toLongOrNull(16)?.toInt() }
                ?.take(8) ?: emptyList()

        /** "koi_kohaku:ffaa0000.0.0.0;..." */
        fun decodeTypes(s: String?): Map<String, List<Int>> = (s ?: "").split(';').mapNotNull { e ->
            val k = e.substringBefore(':', "")
            val v = e.substringAfter(':', "").split('.').map { it.toLongOrNull(16)?.toInt() ?: 0 }
            if (k.isEmpty() || v.size != 4 || v.all { it == 0 }) null else k to v
        }.toMap()
        fun encodeTypes(m: Map<String, List<Int>>) = m.filterValues { v -> v.any { it != 0 } }.entries
            .joinToString(";") { e -> e.key + ":" + e.value.joinToString(".") { Integer.toHexString(it) } }

        fun prefs(c: Context): SharedPreferences = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

        /** when each plant appeared (they grow from then on); new ones are added as needed */
        @Synchronized
        fun plantBirths(c: Context, n: Int): List<Long> {
            val p = prefs(c)
            val list = (p.getString("plantBorn", "") ?: "").split(',').mapNotNull { it.toLongOrNull() }.toMutableList()
            if (list.size < n) {
                val now = System.currentTimeMillis()
                val first = list.isEmpty()
                val r = Random(now)
                // the first plants start at different stages, later ones start as sprouts
                while (list.size < n) list.add(if (first) now - (r.nextFloat() * 14 * 3600_000L).toLong() else now)
                p.edit().putString("plantBorn", list.joinToString(",")).apply()
            }
            return list
        }

        fun load(c: Context): AquaSettings {
            val p = prefs(c)
            if (!p.contains("popSeed")) p.edit().putLong("popSeed", Random.nextLong()).apply()
            return from(p)
        }

        /** settings from any preferences file (presets are read this way too) */
        fun from(p: SharedPreferences): AquaSettings {
            val sp = (p.getString("species2", null)?.split(',') ?: DEFAULT_SPECIES)
                .mapNotNull { Fishes.byId(it.trim()) }
            val pt = (p.getString("plantTypes", null)?.split(',')?.mapNotNull { n -> PlantType.entries.firstOrNull { it.name == n.trim() } }
                ?: DEFAULT_PLANTS)
            val dt = (p.getString("decorTypes", null)?.split(',')?.mapNotNull { n -> DecorType.entries.firstOrNull { it.name == n.trim() } }
                ?: DEFAULT_DECOR)
            val fps = p.getInt("fps", 20)
            val sizeMin = p.getFloat("sizeMin", 0.7f).coerceIn(0.2f, 3f)
            return AquaSettings(
                count = p.getInt("count", 12).coerceIn(1, 60),
                sizeMin = sizeMin,
                sizeMax = p.getFloat("sizeMax", 1.3f).coerceIn(sizeMin, 3f),
                species = sp.ifEmpty { Fishes.all.take(1) },
                eyes = p.getBoolean("eyes", true),
                mouth = p.getBoolean("mouth", true),
                fishOutline = p.getFloat("fishOutline", 0f).coerceIn(0f, 4f),
                fishOutlineColor = p.getInt("fishOutlineColor", 0),
                mix = p.getInt("mix", 0).coerceIn(0, 1),
                sizeStyle = p.getInt("sizeStyle", 1).coerceIn(0, 1),
                fishSeed = p.getLong("fishSeed", p.getLong("popSeed", 69L)),
                randomShares = p.getBoolean("randomShares", false),
                plantSeed = p.getLong("plantSeed", p.getLong("popSeed", 69L)),
                floorSeed = p.getLong("floorSeed", p.getLong("popSeed", 69L)),
                fishOpacity = p.getFloat("fishOpacity", 1f).coerceIn(0.1f, 1f),
                plantOpacity = p.getFloat("plantOpacity", 1f).coerceIn(0.1f, 1f),
                floorOpacity = p.getFloat("floorOpacity", 1f).coerceIn(0.1f, 1f),
                fishFx = p.getBoolean("fishFx", true),
                waterColor = p.getInt("waterColor", 0xFF1E5A64.toInt()),
                viewMode = p.getInt("viewMode", 0).coerceIn(0, 1),
                waterLevel = p.getInt("waterLevel", 12).coerceIn(0, 60),
                tankTint = p.getInt("tankTint", 2).coerceIn(0, 10),
                reactTouch = p.getBoolean("reactTouch", true),
                chase = p.getBoolean("chase", true),
                surface = p.getBoolean("surface", true),
                nibble = p.getBoolean("nibble", true),
                rest = p.getBoolean("rest", true),
                touchStyle = p.getInt("touchStyle", 0).coerceIn(0, 2),
                touchRipple = p.getBoolean("touchRipple", true),
                plantPush = p.getBoolean("plantPush", true),
                plantPushPower = p.getInt("plantPushPower", 5).coerceIn(1, 10),
                shizukuTouch = p.getBoolean("shizukuTouch", false),
                touchMode = p.getBoolean("touchMode", false),
                touchModeAuto = p.getInt("touchModeAuto", 60).let { if (it in AUTO_OFF_STEPS) it else 60 },
                touchCooldown = p.getInt("touchCooldown", 150).coerceIn(0, 1000),
                palette = p.getString("palette", "Natural") ?: "Natural",
                custom = decode(p.getString("custom", null)).ifEmpty { DEFAULT_CUSTOM },
                plantCount = p.getInt("plantCount", 8).coerceIn(0, 40),
                plantSize = p.getFloat("plantSize", 1f).coerceIn(0.3f, 3f),
                plantTypes = pt,
                growth = p.getInt("growth", 2).coerceIn(0, 3),
                plantOutline = p.getFloat("plantOutline", 0f).coerceIn(0f, 4f),
                plantOutlineColor = p.getInt("plantOutlineColor", 0),
                plantDrift = p.getInt("plantDrift", 3).coerceIn(0, 10),
                driftStyle = p.getInt("driftStyle", 0).coerceIn(0, 3),
                decorCount = p.getInt("decorCount", 6).coerceIn(0, 30),
                decorSize = p.getFloat("decorSize", 1f).coerceIn(0.3f, 3f),
                decorTypes = dt,
                decorPlace = p.getInt("decorPlace", 0).coerceIn(0, 1),
                decorHang = p.getInt("decorHang", 15).coerceIn(0, 50),
                floorTint = p.getInt("floorTint", 4).coerceIn(0, 10),
                floorBlur = p.getInt("floorBlur", 2).coerceIn(0, 10),
                floorWobble = p.getInt("floorWobble", 3).coerceIn(0, 10),
                caustics = p.getInt("caustics", 0).coerceIn(0, 10),
                bubbles = p.getInt("bubbles", 3).coerceIn(0, 10),
                ripples = p.getBoolean("ripples", true),
                rippleRate = p.getInt("rippleRate", 6).coerceIn(0, 60),
                rippleSpeed = p.getInt("rippleSpeed", 5).coerceIn(1, 10),
                fishToRipple = p.getBoolean("fishToRipple", true),
                areaTop = p.getFloat("areaTop", 0f).coerceIn(0f, 0.9f),
                areaBottom = p.getFloat("areaBottom", 0f).coerceIn(0f, 0.9f),
                areaLeft = p.getFloat("areaLeft", 0f).coerceIn(0f, 0.9f),
                areaRight = p.getFloat("areaRight", 0f).coerceIn(0f, 0.9f),
                edgeRing = p.getBoolean("edgeRing", false),
                edgeThick = p.getInt("edgeThick", 18).coerceIn(5, 45),
                edgeTop = p.getBoolean("edgeTop", true),
                edgeBottom = p.getBoolean("edgeBottom", true),
                edgeLeft = p.getBoolean("edgeLeft", true),
                edgeRight = p.getBoolean("edgeRight", true),
                shadowOn = p.getBoolean("shadowOn", true),
                shadowDist = p.getFloat("shadowDist", 10f).coerceIn(0f, 40f),
                shadowBlur = p.getFloat("shadowBlur", 4f).coerceIn(0f, 20f),
                shadowDark = p.getFloat("shadowDark", 0.3f).coerceIn(0f, 0.9f),
                shadowAngle = ((p.getInt("shadowAngle", 59) % 360) + 360) % 360,
                plantShade = p.getBoolean("plantShade", true),
                sideShadow = p.getInt("sideShadow", 0).coerceIn(0, 1),
                opacity = p.getFloat("opacity", 0.8f).coerceIn(0.2f, 1f),
                fullMode = p.getBoolean("fullMode", false),
                pixel = p.getInt("pixel", 0).let { if (it in PIXEL_STEPS) it else 0 },
                pixelMode = p.getInt("pixelMode", 0).coerceIn(0, 1),
                fps = if (fps in FPS_STEPS) fps else 20,
                pauseInSaver = p.getBoolean("pauseInSaver", true),
                theme = p.getString("theme", "System") ?: "System",
                previewFrac = p.getFloat("previewFrac", 0.333f).coerceIn(0.25f, 0.5f),
                previewBg = p.getInt("previewBg", 0xFF0B1A22.toInt()),
                hideInApp = p.getBoolean("hideInApp", false),
                running = p.getBoolean("running", false),
                popSeed = p.getLong("popSeed", 69L),
                fishLink = p.getBoolean("fishLink", true),
                fishTint = p.getInt("fishTint", 3).coerceIn(0, 10),
                fishBlur = p.getInt("fishBlur", 1).coerceIn(0, 10),
                fishLight = p.getInt("fishLight", 0).coerceIn(0, 10),
                fishWater = p.getInt("fishWater", 0xFF1E5A64.toInt()),
                aodShow = p.getBoolean("aodShow", false),
                aodDim = p.getInt("aodDim", 60).coerceIn(10, 100),
                sceneBg = p.getInt("sceneBg", 0xFF0A1C22.toInt()),
                dayCycle = p.getBoolean("dayCycle", true),
                season = p.getInt("season", 0).coerceIn(0, 5),
                seasonAmount = p.getInt("seasonAmount", 4).coerceIn(1, 10),
                visitors = p.getBoolean("visitors", true),
                koiJump = p.getBoolean("koiJump", true),
                rareVisitor = p.getBoolean("rareVisitor", true),
                tilt = p.getBoolean("tilt", false),
                notifFood = p.getBoolean("notifFood", false),
                pauseFullscreen = p.getBoolean("pauseFullscreen", true),
                smartFps = p.getBoolean("smartFps", true),
                lowBattery = p.getBoolean("lowBattery", true),
                weather = p.getInt("weather", 0).coerceIn(0, Weather.AUTO),
                rainAmount = p.getInt("rainAmount", 5).coerceIn(1, 10),
                wind = p.getInt("wind", 2).coerceIn(0, 10),
                waterLight = p.getInt("waterLight", 0).coerceIn(0, 10),
                deepWobble = p.getBoolean("deepWobble", true),
                sceneWater = p.getBoolean("sceneWater", true),
                plantPlace = p.getInt("plantPlace", 0).coerceIn(0, 1),
                butterflies = p.getInt("butterflies", 2).coerceIn(0, 6),
                foodThief = p.getBoolean("foodThief", true),
                bird = p.getBoolean("bird", true),
                sound = p.getBoolean("sound", false),
                soundVol = p.getInt("soundVol", 5).coerceIn(1, 10),
                typeColors = decodeTypes(p.getString("typeColors", null)),
                jumpTest = p.getBoolean("dbgJump", false),
                schools = p.getInt("schools", 2).coerceIn(0, Schools.SCHOOLS),
                schoolSize = p.getInt("schoolSize", 16).coerceIn(5, Schools.PER_SCHOOL),
                schoolScale = p.getFloat("schoolScale", 1f).coerceIn(0.5f, 2f),
                schoolColors = (p.getString("schoolColors", null) ?: "0,1,2,3").split(',').mapNotNull { it.trim().toIntOrNull() }.filter { it in Schools.COLORS.indices },
                rippleBend = p.getBoolean("rippleBend", true),
                motLively = p.getBoolean("motLively", true),
                kiss = p.getBoolean("kiss", true),
                tapCall = p.getBoolean("tapCall", true),
                motPersonality = p.getBoolean("motPersonality", true),
                depth25 = p.getBoolean("depth25", true),
                persp = p.getInt("persp", 6).coerceIn(1, 10),
                style = p.getInt("style", 0).coerceIn(0, 1),
                rays = p.getInt("rays", 3).coerceIn(0, 10),
                glints = p.getBoolean("glints", true),
                motStyle = p.getBoolean("motStyle", true),
                motCurves = p.getBoolean("motCurves", true),
                motIdle = p.getBoolean("motIdle", true),
                motSocial = p.getBoolean("motSocial", true),
                motHome = p.getBoolean("motHome", true),
                motEnergy = p.getBoolean("motEnergy", true),
            )
        }
    }
}
