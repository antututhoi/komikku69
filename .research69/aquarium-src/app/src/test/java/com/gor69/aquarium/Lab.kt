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
    @Test fun jumpKoi() = jumpSheet("koi_kohaku")
    @Test fun jumpGold() = jumpSheet("gold_fantail")
    @Test fun jumpBetta() = jumpSheet("betta")
    @Test fun jumpButterfly() = jumpSheet("koi_butterfly")
    @Test fun breathe() {
        val v = view(one("koi_sanke").copy(koiJump = false)); val f = v.pond.fish[0]
        repeat(100) { v.step(0.05f) }
        var t = 0; while (f.z > 0.35f && t < 3000) { v.step(0.05f); t++ }
        while (!f.goSurfaceAt(f.x + 200f, f.y) && t < 6000) { v.step(0.05f); t++ }
        val l = ArrayList<Bitmap>(); val lab = ArrayList<String>()
        for (i in 0 until 32) { repeat(4) { v.step(0.05f) }; l.add(shot(v, f.x, f.y, 360, 360, 0.8f)); lab.add("z%.2f m%d".format(f.z, f.mode)) }
        sheet(l, 8, "breathe", lab)
    }
    @Test fun plants() {
        val l = ArrayList<Bitmap>(); val lab = ArrayList<String>()
        for (pt in PlantType.entries) {
            val v = view(base().copy(count = 1, plantCount = 5, plantTypes = listOf(pt), plantSize = 1.5f, decorCount = 0, growth = 0))
            repeat(60) { v.step(0.05f) }
            l.add(shot(v, W / 2f, H / 2f, 432, 960, 0.4f)); lab.add(pt.name)
        }
        sheet(l, 6, "plants", lab)
    }
    @Test fun pond() {
        val l = ArrayList<Bitmap>()
        for (k in 0..2) { val v = view(base().copy(rays = listOf(0, 3, 8)[k], plantTypes = PlantType.entries.toList(), plantCount = 14)); repeat(300) { v.step(0.05f) }; l.add(shot(v, W / 2f, H / 2f, W * 3 / 5, H * 3 / 5, 0.6f)) }
        sheet(l, 3, "pond")
    }
    @Test fun minimal() {
        val l = ArrayList<Bitmap>()
        for (k in 0..3) { val v = view(base().copy(style = k % 2, viewMode = k / 2, rays = 0, glints = false, plantTypes = PlantType.entries.toList(), plantCount = 14)); repeat(300) { v.step(0.05f) }; l.add(shot(v, W / 2f, H / 2f, W * 3 / 5, H * 3 / 5, 0.6f)) }
        sheet(l, 4, "minimal")
        val m = ArrayList<Bitmap>(); val v = view(one("koi_sanke").copy(jumpTest = true, style = 1, rays = 0, glints = false)); val f = v.pond.fish[0]
        var t = 0; while (f.runUp <= 0f && t < 6000) { v.step(0.05f); t++ }
        for (i in 0 until 32) { v.step(0.1f); m.add(shot(v, f.x, f.y, 360, 360, 0.8f)) }
        sheet(m, 8, "jump_minimal")
    }
    @Test fun side() {
        val l = ArrayList<Bitmap>()
        for (k in 0..2) { val v = view(base().copy(viewMode = 1, rays = 3 + 2 * k, plantTypes = if (k == 0) PlantType.entries.toList() else PlantType.entries.takeLast(6), plantCount = 14)); repeat(300 + k * 47) { v.step(0.05f) }; l.add(shot(v, W / 2f, H / 2f, W * 3 / 5, H * 3 / 5, 0.6f)) }
        sheet(l, 3, "side")
    }
    @Test fun sideTurn() {
        val v = view(one("koi_kohaku").copy(viewMode = 1)); val l = ArrayList<Bitmap>()
        for (i in 0 until 24) { repeat(8) { v.step(0.05f) }; l.add(shot(v, W / 2f, H / 2f, 270, 600, 0.25f)) }
        sheet(l, 12, "sideturn")
    }
    @Test fun flatAll() {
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
}

private fun AquariumView.sf(): SideFish { val f = Tank::class.java.getDeclaredField("fish"); f.isAccessible = true; return (f.get(tank) as List<*>)[0] as SideFish }
fun AquariumView.labX() = sf().x
fun AquariumView.labY() = sf().y
