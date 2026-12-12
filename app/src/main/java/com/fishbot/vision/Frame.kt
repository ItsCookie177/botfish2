package com.fishbot.vision

/** One captured frame in upright screen coordinates, ARGB_8888. */
class Frame(
    val width: Int,
    val height: Int,
    val argb: IntArray,
) {
    init {
        require(width > 0 && height > 0) { "frame size harus > 0" }
        require(argb.size >= width * height) { "buffer terlalu kecil" }
    }

    fun pixel(x: Int, y: Int): Int = argb[y * width + x]

    fun copy(): Frame = Frame(width, height, argb.copyOf())
}
