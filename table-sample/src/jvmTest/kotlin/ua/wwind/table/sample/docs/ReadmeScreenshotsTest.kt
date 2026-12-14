package ua.wwind.table.sample.docs

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import java.awt.image.BufferedImage
import java.io.File
import java.nio.file.Files
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertFalse

/**
 * Renders the README image ([ReadmeShowcase]) headlessly, light and dark.
 *
 * A normal test run renders both frames into a temp directory and checks they differ. To regenerate
 * the images the README and the docs site show, run from the repository root:
 *
 * ```
 * ./gradlew :table-sample:jvmTest --tests '*ReadmeScreenshotsTest' \
 *   -PreadmeScreenshotsDir=$PWD/docs/content/images
 * ```
 *
 * The path must be absolute: tests run with `table-sample` as their working directory. The task then
 * writes `readme-demo-light.png` and `readme-demo-dark.png` there.
 */
@OptIn(ExperimentalTestApi::class)
class ReadmeScreenshotsTest {
    @Test
    fun rendersLightAndDarkFrames() {
        val outDir =
            System.getProperty(OUT_DIR_PROPERTY)?.let(::File)
                ?: Files.createTempDirectory("readme-screenshots").toFile()
        outDir.mkdirs()

        val light = render(dark = false)
        val dark = render(dark = true)
        assertFalse(light.samePixels(dark), "The light and dark frames came out identical")

        write(light, File(outDir, "readme-demo-light.png"))
        write(dark, File(outDir, "readme-demo-dark.png"))
    }

    private fun render(dark: Boolean): BufferedImage {
        var image: BufferedImage? = null
        runSkikoComposeUiTest(
            size = Size(WIDTH_DP * DENSITY, HEIGHT_DP * DENSITY),
            density = Density(DENSITY),
        ) {
            setContent { ReadmeShowcase(dark = dark) }
            waitForIdle()
            image = captureToImage().toAwtImage()
        }
        return checkNotNull(image)
    }

    private fun write(
        image: BufferedImage,
        file: File,
    ) {
        check(ImageIO.write(image, "png", file)) { "No PNG writer for $file" }
    }

    private fun BufferedImage.samePixels(other: BufferedImage): Boolean =
        width == other.width &&
            height == other.height &&
            getRGB(0, 0, width, height, null, 0, width).contentEquals(
                other.getRGB(0, 0, width, height, null, 0, width),
            )

    private companion object {
        /** Set by `-PreadmeScreenshotsDir`, see `table-sample/build.gradle.kts`. */
        const val OUT_DIR_PROPERTY = "readme.screenshots.dir"
        const val WIDTH_DP = 1280f
        const val HEIGHT_DP = 720f
        const val DENSITY = 2f
    }
}
