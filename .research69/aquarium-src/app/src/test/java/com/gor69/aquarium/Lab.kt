package com.gor69.aquarium
import android.content.Context
import android.graphics.*
import android.view.View.MeasureSpec
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h914dp-420dpi")
class Lab {
    val W = 1080; val H = 2400
    val ctx: Context get() = RuntimeEnvironment.getApplication()
    fun view(s: AquaSettings): AquariumView {
        val v = AquariumView(ctx)
        v.settings = s
        v.measure(MeasureSpec.makeMeasureSpec(W, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(H, MeasureSpec.EXACTLY))
        v.layout(0, 0, W, H)
        v.place(0, W, H, 0, 0, 0f, 0f, W.toFloat(), H.toFloat(), 0f)
        return v
    }
    fun base() = AquaSettings.load(ctx).copy(dayCycle = false, visitors = false, rareVisitor = false, seasonAmount = 0, popSeed = 5L, fishSeed = 5L, plantSeed = 5L, floorSeed = 5L, sceneBg = 0xFF16414A.toInt())
    val bg = 0xFF1E5A64.toInt()
    fun shot(v: AquariumView, cx: Float, cy: Float, w: Int, h: Int, k: Float = 1f): Bitmap {
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); val c = Canvas(b)
        c.drawColor(bg); c.scale(k, k); c.translate(w / k / 2 - cx, h / k / 2 - cy); v.draw(c); return b
    }
    fun save(b: Bitmap, n: String) { File("/tmp/lab").mkdirs(); File("/tmp/lab/$n.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
    fun sheet(l: List<Bitmap>, cols: Int, n: String, lab: List<String> = emptyList()) {
        val w = l[0].width; val h = l[0].height
        val o = Bitmap.createBitmap(w * cols, h * ((l.size + cols - 1) / cols), Bitmap.Config.ARGB_8888); val c = Canvas(o)
        val p = Paint().apply { color = Color.WHITE; textSize = 26f; isAntiAlias = true }
        l.forEachIndexed { i, b -> val x = (i % cols) * w; val y = i / cols * h
            c.drawBitmap(b, x.toFloat(), y.toFloat(), null); if (i < lab.size) c.drawText(lab[i], x + 8f, y + 28f, p) }
        save(o, n)
    }
    fun one(id: String) = base().copy(species = listOf(Fishes.byId(id)!!), count = 1, plantCount = 0, decorCount = 0, sizeMin = 2f, sizeMax = 2f)

    fun jumpSheet(id: String) {
        val v = view(one(id).copy(jumpTest = true)); val f = v.pond.fish[0]
        var t = 0; while (f.runUp <= 0f && t < 6000) { v.step(0.05f); t++ }
        val l = ArrayList<Bitmap>(); val lab = ArrayList<String>()
        for (i in 0 until 40) { v.step(0.1f); l.add(shot(v, f.x, f.y, 360, 360, 0.8f)); lab.add("z%.2f j%.2f r%.1f".format(f.z, f.jumpT, f.runUp)) }
        sheet(l.take(32), 8, "jump_$id", lab)
    }
    fun jumpKoi() = jumpSheet("koi_kohaku")
    fun jumpGold() = jumpSheet("gold_fantail")
    fun jumpBetta() = jumpSheet("betta")
    fun jumpButterfly() = jumpSheet("koi_butterfly")
    fun breathe() {
        val v = view(one("koi_sanke").copy(koiJump = false)); val f = v.pond.fish[0]
        repeat(100) { v.step(0.05f) }
        var t = 0; while (f.z > 0.35f && t < 3000) { v.step(0.05f); t++ }
        while (!f.goSurfaceAt(f.x + 200f, f.y) && t < 6000) { v.step(0.05f); t++ }
        val l = ArrayList<Bitmap>(); val lab = ArrayList<String>()
        for (i in 0 until 32) { repeat(4) { v.step(0.05f) }; l.add(shot(v, f.x, f.y, 360, 360, 0.8f)); lab.add("z%.2f m%d".format(f.z, f.mode)) }
        sheet(l, 8, "breathe", lab)
    }
    fun plants() {
        val l = ArrayList<Bitmap>(); val lab = ArrayList<String>()
        for (pt in PlantType.entries) {
            val v = view(base().copy(count = 1, plantCount = 5, plantTypes = listOf(pt), plantSize = 1.5f, decorCount = 0, growth = 0))
            repeat(60) { v.step(0.05f) }
            l.add(shot(v, W / 2f, H / 2f, 432, 960, 0.4f)); lab.add(pt.name)
        }
        sheet(l, 6, "plants", lab)
    }
    fun pond() {
        val l = ArrayList<Bitmap>()
        for (k in 0..2) { val v = view(base().copy(rays = listOf(0, 3, 8)[k], plantTypes = PlantType.entries.toList(), plantCount = 14)); repeat(300) { v.step(0.05f) }; l.add(shot(v, W / 2f, H / 2f, W * 3 / 5, H * 3 / 5, 0.6f)) }
        sheet(l, 3, "pond")
    }
    fun minimal() {
        val l = ArrayList<Bitmap>()
        for (k in 0..3) { val v = view(base().copy(style = k % 2, viewMode = k / 2, rays = 0, glints = false, plantTypes = PlantType.entries.toList(), plantCount = 14)); repeat(300) { v.step(0.05f) }; l.add(shot(v, W / 2f, H / 2f, W * 3 / 5, H * 3 / 5, 0.6f)) }
        sheet(l, 4, "minimal")
        val m = ArrayList<Bitmap>(); val v = view(one("koi_sanke").copy(jumpTest = true, style = 1, rays = 0, glints = false)); val f = v.pond.fish[0]
        var t = 0; while (f.runUp <= 0f && t < 6000) { v.step(0.05f); t++ }
        for (i in 0 until 32) { v.step(0.1f); m.add(shot(v, f.x, f.y, 360, 360, 0.8f)) }
        sheet(m, 8, "jump_minimal")
    }
    fun side() {
        val l = ArrayList<Bitmap>()
        for (k in 0..2) { val v = view(base().copy(viewMode = 1, rays = 3 + 2 * k, plantTypes = if (k == 0) PlantType.entries.toList() else PlantType.entries.takeLast(6), plantCount = 14)); repeat(300 + k * 47) { v.step(0.05f) }; l.add(shot(v, W / 2f, H / 2f, W * 3 / 5, H * 3 / 5, 0.6f)) }
        sheet(l, 3, "side")
    }
    fun sideTurn() {
        val v = view(one("koi_kohaku").copy(viewMode = 1)); val l = ArrayList<Bitmap>()
        for (i in 0 until 24) { repeat(8) { v.step(0.05f) }; l.add(shot(v, W / 2f, H / 2f, 270, 600, 0.25f)) }
        sheet(l, 12, "sideturn")
    }
    fun flatAll() {
        val sea = listOf("crab_red","crab_hermit","crab_spider","shrimp","lobster","octopus","turtle","squid","seahorse","slug","snail","jelly","jelly_moon","jelly_box","jelly_lion","koi_ogon")
        val l = ArrayList<Bitmap>(); val lab = ArrayList<String>()
        for (side in 0..1) for (st in 0..1) for (id in sea) {
            val v = view(one(id).copy(viewMode = side, style = st, rays = 0, glints = false, sizeMin = 2.4f, sizeMax = 2.4f, bubbles = 0))
            repeat(40) { v.step(0.05f) }
            val f = v.pond.fish[0]
            val x = if (side == 1) v.labX() else f.x; val y = if (side == 1) v.labY() else f.y
            l.add(shot(v, x, y, 240, 240, 0.8f)); lab.add(id)
        }
        sheet(l, 16, "flat_sea", lab)
        val m = ArrayList<Bitmap>(); val ml = ArrayList<String>()
        for (side in 0..1) for (st in 0..1) for (dt in DecorType.entries) {
            val v = view(base().copy(count = 1, viewMode = side, style = st, plantCount = 0, decorCount = 3, decorTypes = listOf(dt), decorSize = 1.6f, floorBlur = 0, floorTint = 0, rays = 0, glints = false))
            repeat(10) { v.step(0.05f) }
            m.add(shot(v, W / 2f, if (side == 1) H * 0.8f else H / 2f, 360, if (side == 1) 720 else 720, 0.33f)); ml.add(dt.name)
        }
        sheet(m, 8, "flat_floor", ml)
        val w = ArrayList<Bitmap>(); val wl = ArrayList<String>()
        for (st in 0..1) for (pt in PlantType.entries) {
            val v = view(base().copy(count = 1, viewMode = 1, style = st, plantCount = 3, plantTypes = listOf(pt), plantSize = 1.8f, decorCount = 0, growth = 0, rays = 0))
            repeat(10) { v.step(0.05f) }
            w.add(shot(v, W / 2f, H * 0.13f, 300, 240, 0.28f)); wl.add(pt.name)
        }
        sheet(w, 13, "flat_sideplants", wl)
    }
    // ---- v14
    fun LOG(t: String) { File("/tmp/lab").mkdirs(); File("/tmp/lab/log.txt").appendText(t + "\n") }
    fun pixBase() = base().copy(touchCooldown = 0, pixel = 4, pixelMode = 1, count = 10, plantCount = 9, schools = 3, schoolSize = 20, growth = 0, decorCount = 6, rays = 0, glints = false,
        plantTypes = listOf(PlantType.LILY, PlantType.BUDS, PlantType.LOTUS, PlantType.DUCKWEED, PlantType.LILY, PlantType.DUCKWEED))
    fun on(v: AquariumView, bg: Int): Bitmap { val b = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888); val c = Canvas(b); c.drawColor(bg); v.draw(c); return b }
    fun small(b: Bitmap, k: Float): Bitmap = Bitmap.createScaledBitmap(b, (b.width * k).toInt(), (b.height * k).toInt(), false)
    @Test fun p1_pond() {
        val koi = listOf("koi_kohaku", "koi_sanke", "koi_showa", "koi_ogon", "koi_tancho", "neon", "gold_common").map { Fishes.byId(it)!! }
        for ((n, col) in listOf("green" to 0xFF3E8268.toInt(), "white" to 0xFFF4F6F8.toInt())) {
            val v = view(pixBase().copy(species = koi)); repeat(240) { v.step(0.05f) }
            v.pond.touchDown(W * 0.5f, H * 0.45f); v.step(0.05f); v.pond.touchUp(); repeat(14) { v.step(0.05f) }
            save(on(v, col), "p1_$n")
        }
        val v = view(pixBase().copy(species = koi, pixel = 0)); repeat(240) { v.step(0.05f) }
        v.pond.touchDown(W * 0.5f, H * 0.45f); v.step(0.05f); v.pond.touchUp(); repeat(14) { v.step(0.05f) }
        save(on(v, 0xFF3E8268.toInt()), "p1_smooth")
    }
    @Test fun p2_species() {
        val l = ArrayList<Bitmap>(); val lab = ArrayList<String>()
        for (sp in Fishes.all) {
            val v = view(pixBase().copy(species = listOf(sp), count = 1, plantCount = 0, decorCount = 0, schools = 0, sizeMin = 1.1f, sizeMax = 1.1f, sizeStyle = 1))
            repeat(60) { v.step(0.05f) }; val f = v.pond.fish[0]
            l.add(shot(v, f.x, f.y, 260, 260, 1f)); lab.add(sp.id)
        }
        sheet(l, 8, "p2_species", lab)
    }
    @Test fun p3_plants() {
        val l = ArrayList<Bitmap>(); val lab = ArrayList<String>()
        for (pt in PlantType.entries) {
            val v = view(pixBase().copy(count = 1, plantCount = 3, plantTypes = listOf(pt), plantSize = 1.2f, decorCount = 0, schools = 0)); repeat(40) { v.step(0.05f) }
            val p = v.pond.plantList()[0]
            l.add(shot(v, p.x, p.y, 360, 360, 1f)); lab.add(pt.name)
        }
        for (dt in DecorType.entries) {
            val v = view(pixBase().copy(count = 1, plantCount = 0, decorCount = 3, decorTypes = listOf(dt), decorPlace = 1, schools = 0)); repeat(10) { v.step(0.05f) }
            val p = v.pond.decorList()[0]
            l.add(shot(v, p.x, p.y, 360, 360, 1f)); lab.add(dt.name)
        }
        sheet(l, 7, "p3_plants", lab)
    }
    @Test fun p4_move() {
        for (px in listOf(0, 4)) {
            val v = view(one("koi_kohaku").copy(pixel = px, pixelMode = 1, sizeMin = 1.2f, sizeMax = 1.2f, schools = 0, koiJump = false, rays = 0, glints = false)); val f = v.pond.fish[0]
            val l = ArrayList<Bitmap>(); val lab = ArrayList<String>(); var x = 0f; var y = 0f
            for (i in 0 until 60) { if (i % 10 == 0) { x = f.x; y = f.y }; repeat(4) { v.step(0.05f) }; l.add(shot(v, x, y, 300, 300, 0.7f)); lab.add("m${f.mode} z%.1f".format(f.z)) }
            sheet(l, 10, "p4_move_$px", lab)
        }
    }
    @Test fun p5_ripple() {
        for (px in listOf(0, 4)) {
            val v = view(pixBase().copy(pixel = px, species = listOf(Fishes.byId("koi_kohaku")!!), count = 1, plantTypes = listOf(PlantType.DUCKWEED), plantCount = 2, plantSize = 1.6f, schools = 1, decorCount = 0, tapCall = false, reactTouch = false, sizeMin = 1.3f, sizeMax = 1.3f, koiJump = false))
            repeat(60) { v.step(0.05f) }
            val f = v.pond.fish[0]; val p = v.pond.plantList()[0]
            val l = ArrayList<Bitmap>()
            v.pond.ripple(f.x + 30f, f.y + 20f, 120f, false); for (i in 0 until 8) { repeat(3) { v.step(0.05f) }; l.add(shot(v, f.x, f.y, 400, 400, 1f)) }
            v.pond.ripple(p.x, p.y, 120f, false); for (i in 0 until 8) { l.add(shot(v, p.x, p.y, 400, 400, 1f)); repeat(4) { v.step(0.05f) } }
            sheet(l, 8, "p5_ripple_$px")
        }
    }
    @Test fun p6_school() {
        for (side in 0..1) {
            val v = view(pixBase().copy(pixel = if (side == 1) 0 else 4, viewMode = side, count = 5, plantCount = 0, decorCount = 0, schools = 4, schoolSize = 24)); v.pond.schools.count
            val l = ArrayList<Bitmap>()
            for (i in 0 until 14) { repeat(if (i < 7) 40 else 8) { v.step(0.05f) }; if (i == 6) v.pond.schools.scare(W / 2f, H / 2f); l.add(small(on(v, 0xFF3E8268.toInt()), 0.25f)) }
            sheet(l, 7, "p6_school_$side")
        }
    }
    @Test fun p8_modes() {
        for (l in listOf(true, false)) {
            val v = view(base().copy(count = 12, motLively = l, plantCount = 6)); val h = IntArray(20); var sp = 0f; var n = 0; var kisses = 0
            repeat(6000) { v.step(0.05f); for (f in v.pond.fish) { h[f.mode]++; sp += f.speed / f.length; n++ } }
            LOG("LABTIME lively=$l modes=" + h.map { (it * 1000L / n) / 10f } + " speed=%.2f".format(sp / n))
        }
        val v = view(pixBase().copy(count = 8, touchStyle = 2)); repeat(200) { v.step(0.05f) }; v.pond.touchDown(W / 2f, H / 2f); v.step(0.05f); v.pond.touchUp()
        for (k in 0 until 12) { repeat(8) { v.step(0.05f) }; LOG("LABTIME call t=%.1f ".format(k * 0.4f + 0.4f) + v.pond.fish.map { "%d:%.1f".format(it.mode, Math.hypot((it.x - W / 2f).toDouble(), (it.y - H / 2f).toDouble()) / it.length) }) }
    }
    @Test fun p7_time() {
        for (px in listOf(0, 4)) for (sc in listOf(0, 3)) {
            val v = view(pixBase().copy(pixel = px, schools = sc, count = 12)); repeat(60) { v.step(0.05f) }
            val b = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888); val c = Canvas(b)
            repeat(40) { v.step(0.05f); v.draw(c) }
            val t0 = System.nanoTime(); repeat(100) { v.step(0.05f) }; val t1 = System.nanoTime(); repeat(100) { v.draw(c) }; val t2 = System.nanoTime()
            LOG("LABTIME px=$px schools=$sc step=%.2fms draw=%.2fms".format((t1 - t0) / 1e8, (t2 - t1) / 1e8))
        }
    }
}

private fun AquariumView.sf(): SideFish { val f = Tank::class.java.getDeclaredField("fish"); f.isAccessible = true; return (f.get(tank) as List<*>)[0] as SideFish }
fun AquariumView.labX() = sf().x
fun AquariumView.labY() = sf().y
