package com.oscar.lens.core.vision

import org.opencv.core.Mat

inline fun <R> Mat.useMat(block: (Mat) -> R): R {
    return try {
        block(this)
    } finally {
        release()
    }
}

class MatPool : AutoCloseable {
    private val mats = mutableListOf<Mat>()

    fun track(mat: Mat): Mat {
        mats += mat
        return mat
    }

    fun newMat(): Mat = track(Mat())

    override fun close() {
        for (i in mats.lastIndex downTo 0) {
            try {
                mats[i].release()
            } catch (_: Throwable) {
            }
        }
        mats.clear()
    }
}
