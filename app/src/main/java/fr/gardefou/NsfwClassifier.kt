package fr.gardefou

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import org.tensorflow.lite.Interpreter
import java.io.Closeable
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel

/**
 * Détection de nudité 100 % sur le téléphone (modèle Yahoo open_nsfw, TensorFlow Lite).
 * Voir assets/nsfw-model-LICENSE.txt.
 */
class NsfwClassifier(context: Context) : Closeable {

    private val interpreter: Interpreter
    private val input = ByteBuffer.allocateDirect(SIZE * SIZE * 3 * 4).order(ByteOrder.nativeOrder())
    private val pixels = IntArray(SIZE * SIZE)
    private val output = Array(1) { FloatArray(2) }

    init {
        val fd = context.assets.openFd("nsfw.tflite")
        val model = FileInputStream(fd.fileDescriptor).channel
            .map(FileChannel.MapMode.READ_ONLY, fd.startOffset, fd.declaredLength)
        interpreter = Interpreter(model, Interpreter.Options().setNumThreads(2))
    }

    /** Probabilité (0 à 1) que la zone carrée [left, top, side] de l'image soit à caractère sexuel. */
    fun score(bitmap: Bitmap, left: Int, top: Int, side: Int): Float {
        val square = Bitmap.createBitmap(bitmap, left, top, side, side)
        // Comme le modèle d'origine : redimensionner en 256×256 puis garder le centre 224×224.
        val scaled = Bitmap.createScaledBitmap(square, RESIZE, RESIZE, true)
        val offset = (RESIZE - SIZE) / 2
        scaled.getPixels(pixels, 0, SIZE, offset, offset, SIZE, SIZE)
        if (scaled !== square) scaled.recycle()
        if (square !== bitmap) square.recycle()

        input.rewind()
        for (c in pixels) {
            input.putFloat(Color.blue(c) - MEAN_B)
            input.putFloat(Color.green(c) - MEAN_G)
            input.putFloat(Color.red(c) - MEAN_R)
        }
        input.rewind()
        interpreter.run(input, output)
        return output[0][1]
    }

    /**
     * Analyse une capture d'écran : on ignore les barres du haut et du bas (barre d'état,
     * en-tête de l'appli, clavier), puis on teste un carré en haut et un en bas de la zone restante.
     */
    fun scoreScreen(screen: Bitmap): Float {
        val top = (screen.height * 0.10f).toInt()
        val bottom = (screen.height * 0.88f).toInt()
        val height = bottom - top
        val side = minOf(screen.width, height)
        val left = (screen.width - side) / 2
        val first = score(screen, left, top, side)
        if (height <= side) return first
        val second = score(screen, left, bottom - side, side)
        return maxOf(first, second)
    }

    override fun close() = interpreter.close()

    companion object {
        private const val SIZE = 224
        private const val RESIZE = 256
        private const val MEAN_B = 103.939f
        private const val MEAN_G = 116.779f
        private const val MEAN_R = 123.68f
    }
}
