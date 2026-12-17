package com.workspace.scanner.imaging

import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.PointF
import com.workspace.scanner.core.ScanFilter
import org.opencv.android.OpenCVLoader
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.Mat
import org.opencv.core.MatOfPoint
import org.opencv.core.MatOfPoint2f
import org.opencv.core.Point
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Document detection, perspective correction and scan filters, built on OpenCV.
 * Corners are always normalised (0..1) in the order top-left, top-right, bottom-right, bottom-left,
 * so they stay valid at any bitmap resolution.
 */
object DocumentProcessor {

    @Volatile private var ready = false

    private fun ensureInit(): Boolean {
        if (!ready) synchronized(this) { if (!ready) ready = OpenCVLoader.initLocal() }
        return ready
    }

    fun defaultCorners(): List<PointF> =
        listOf(PointF(0.05f, 0.05f), PointF(0.95f, 0.05f), PointF(0.95f, 0.95f), PointF(0.05f, 0.95f))

    /** Finds the largest convex quadrilateral (the sheet of paper); falls back to an inset rectangle. */
    fun detectCorners(src: Bitmap): List<PointF> {
        if (!ensureInit()) return defaultCorners()
        val mats = ArrayList<Mat>()
        try {
            val full = Mat().also { mats.add(it) }
            Utils.bitmapToMat(src, full)
            val scale = min(1.0, 600.0 / max(full.cols(), full.rows()))
            val small = Mat().also { mats.add(it) }
            Imgproc.resize(full, small, Size(), scale, scale, Imgproc.INTER_AREA)
            val gray = Mat().also { mats.add(it) }
            Imgproc.cvtColor(small, gray, Imgproc.COLOR_RGBA2GRAY)
            Imgproc.GaussianBlur(gray, gray, Size(5.0, 5.0), 0.0)
            val edges = Mat().also { mats.add(it) }
            Imgproc.Canny(gray, edges, 50.0, 150.0)
            val kernel = Imgproc.getStructuringElement(Imgproc.MORPH_RECT, Size(5.0, 5.0)).also { mats.add(it) }
            Imgproc.dilate(edges, edges, kernel)
            Imgproc.morphologyEx(edges, edges, Imgproc.MORPH_CLOSE, kernel)

            val contours = ArrayList<MatOfPoint>()
            val hierarchy = Mat().also { mats.add(it) }
            Imgproc.findContours(edges, contours, hierarchy, Imgproc.RETR_LIST, Imgproc.CHAIN_APPROX_SIMPLE)

            val imgArea = small.cols().toDouble() * small.rows()
            var best: List<Point>? = null
            var bestArea = 0.0
            for (c in contours) {
                val area = Imgproc.contourArea(c)
                if (area < imgArea * 0.15 || area > imgArea * 0.98 || area <= bestArea) { c.release(); continue }
                val c2f = MatOfPoint2f(*c.toArray())
                val peri = Imgproc.arcLength(c2f, true)
                val approx = MatOfPoint2f()
                Imgproc.approxPolyDP(c2f, approx, 0.02 * peri, true)
                if (approx.total() == 4L && Imgproc.isContourConvex(MatOfPoint(*approx.toArray()))) {
                    best = approx.toList(); bestArea = area
                }
                c2f.release(); approx.release(); c.release()
            }
            val quad = best ?: return defaultCorners()
            val norm = quad.map { PointF((it.x / small.cols()).toFloat().coerceIn(0f, 1f), (it.y / small.rows()).toFloat().coerceIn(0f, 1f)) }
            return order(norm) ?: defaultCorners()
        } catch (t: Throwable) {
            return defaultCorners()
        } finally {
            mats.forEach { it.release() }
        }
    }

    /** Orders four points as TL, TR, BR, BL; null if they are degenerate. */
    internal fun order(p: List<PointF>): List<PointF>? {
        if (p.size != 4) return null
        val tl = p.minBy { it.x + it.y }
        val br = p.maxBy { it.x + it.y }
        val tr = p.minBy { it.y - it.x }
        val bl = p.maxBy { it.y - it.x }
        val result = listOf(tl, tr, br, bl)
        return if (result.toSet().size == 4) result else null
    }

    /**
     * Crops [original] to [corners] with perspective correction, applies [filter], then rotates by
     * [rotation] degrees (multiple of 90). The result's longest side is at most [maxSide].
     */
    fun render(original: Bitmap, corners: List<PointF>, rotation: Int, filter: ScanFilter, maxSide: Int): Bitmap {
        if (!ensureInit()) return rotate(original, rotation)
        val mats = ArrayList<Mat>()
        try {
            val src = Mat().also { mats.add(it) }
            Utils.bitmapToMat(original, src)
            val w = src.cols().toDouble()
            val h = src.rows().toDouble()
            val pts = corners.map { Point(it.x * w, it.y * h) }

            val outW = max(dist(pts[0], pts[1]), dist(pts[3], pts[2]))
            val outH = max(dist(pts[0], pts[3]), dist(pts[1], pts[2]))
            val k = min(1.0, maxSide / max(outW, outH))
            val dw = max(1, (outW * k).roundToInt())
            val dh = max(1, (outH * k).roundToInt())

            val srcPts = MatOfPoint2f(pts[0], pts[1], pts[2], pts[3]).also { mats.add(it) }
            val dstPts = MatOfPoint2f(
                Point(0.0, 0.0), Point(dw - 1.0, 0.0), Point(dw - 1.0, dh - 1.0), Point(0.0, dh - 1.0),
            ).also { mats.add(it) }
            val transform = Imgproc.getPerspectiveTransform(srcPts, dstPts).also { mats.add(it) }
            val warped = Mat().also { mats.add(it) }
            Imgproc.warpPerspective(src, warped, transform, Size(dw.toDouble(), dh.toDouble()), Imgproc.INTER_LINEAR)
            val rgb = Mat().also { mats.add(it) }
            Imgproc.cvtColor(warped, rgb, Imgproc.COLOR_RGBA2RGB)

            val filtered = when (filter) {
                ScanFilter.ORIGINAL -> rgb
                ScanFilter.MAGIC -> magic(rgb).also { mats.add(it) }
                ScanFilter.GRAYSCALE -> Mat().also { mats.add(it); Imgproc.cvtColor(rgb, it, Imgproc.COLOR_RGB2GRAY) }
                ScanFilter.BW -> blackAndWhite(rgb).also { mats.add(it) }
            }
            val bmp = Bitmap.createBitmap(filtered.cols(), filtered.rows(), Bitmap.Config.ARGB_8888)
            Utils.matToBitmap(filtered, bmp) // accepts 1-, 3- and 4-channel 8-bit mats
            return rotate(bmp, rotation)
        } catch (t: Throwable) {
            return rotate(original, rotation)
        } finally {
            mats.forEach { it.release() }
        }
    }

    /** "Magic Color": flattens uneven lighting/shadows by dividing by an estimate of the paper colour. */
    private fun magic(rgb: Mat): Mat {
        val small = Mat()
        val kernel = Imgproc.getStructuringElement(Imgproc.MORPH_RECT, Size(9.0, 9.0))
        val bg = Mat()
        val norm = Mat()
        try {
            Imgproc.resize(rgb, small, Size(), 0.125, 0.125, Imgproc.INTER_AREA)
            Imgproc.dilate(small, small, kernel) // dark text disappears, leaving the paper colour
            Imgproc.GaussianBlur(small, small, Size(11.0, 11.0), 0.0)
            Imgproc.resize(small, bg, rgb.size(), 0.0, 0.0, Imgproc.INTER_LINEAR)
            Core.divide(rgb, bg, norm, 255.0)
            val out = Mat()
            norm.convertTo(out, -1, 1.1, -8.0)
            return out
        } finally {
            small.release(); kernel.release(); bg.release(); norm.release()
        }
    }

    private fun blackAndWhite(rgb: Mat): Mat {
        val gray = Mat()
        try {
            Imgproc.cvtColor(rgb, gray, Imgproc.COLOR_RGB2GRAY)
            Imgproc.GaussianBlur(gray, gray, Size(3.0, 3.0), 0.0)
            var block = (max(gray.cols(), gray.rows()) / 40).coerceIn(15, 101)
            if (block % 2 == 0) block++
            val out = Mat()
            Imgproc.adaptiveThreshold(gray, out, 255.0, Imgproc.ADAPTIVE_THRESH_GAUSSIAN_C, Imgproc.THRESH_BINARY, block, 12.0)
            return out
        } finally {
            gray.release()
        }
    }

    fun rotate(bmp: Bitmap, degrees: Int): Bitmap {
        val d = ((degrees % 360) + 360) % 360
        if (d == 0) return bmp
        val m = Matrix().apply { postRotate(d.toFloat()) }
        return Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
    }

    private fun dist(a: Point, b: Point) = hypot(a.x - b.x, a.y - b.y)
}
