package eu.kanade.tachiyomi.ui.reader

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

// KMK -->
class Mod69SamePictureTest {

    private fun look(shape: Float = 0.7f, change: (Int, Int) -> Int = { _, grey -> grey }) =
        Mod69SamePicture.Look(IntArray(32 * 32) { change(it, if (it / 3 % 2 == 0) 240 else 30) }, shape)

    @Test
    fun `the same picture saved again is recognised`() {
        Mod69SamePicture.isSame(look(), look(0.705f) { i, grey -> grey + i % 9 - 4 }) shouldBe true
    }

    @Test
    fun `a page with another speech bubble is not the same`() {
        Mod69SamePicture.isSame(look(), look { i, grey -> if (i in 100..110) 255 - grey else grey }) shouldBe false
    }

    @Test
    fun `another shape is not the same`() {
        Mod69SamePicture.isSame(look(), look(0.9f)) shouldBe false
    }

    @Test
    fun `a blank page has no detail`() {
        Mod69SamePicture.detail(look { _, _ -> 250 }) shouldBe 0
    }
}
// KMK <--
