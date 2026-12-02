package com.naghiya.koleksibacaan

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View

class DonutView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var nilai = floatArrayOf(0f, 0f, 0f)
    private val warna = intArrayOf(
        0xFFE8A0B4.toInt(), // Ingin Dibaca
        0xFFC2185B.toInt(), // Sedang Dibaca
        0xFF6D1A36.toInt()  // Selesai
    )
    private val cat = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.BUTT
    }
    private val kotak = RectF()

    fun setData(ingin: Int, sedang: Int, selesai: Int) {
        nilai = floatArrayOf(ingin.toFloat(), sedang.toFloat(), selesai.toFloat())
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val tebal = width * 0.16f
        cat.strokeWidth = tebal
        val sisi = tebal / 2
        kotak.set(sisi, sisi, width - sisi, height - sisi)

        val total = nilai.sum()
        if (total <= 0f) {
            cat.color = 0xFFF3D5DD.toInt()
            canvas.drawArc(kotak, 0f, 360f, false, cat)
            return
        }

        var awal = -90f
        for (i in nilai.indices) {
            if (nilai[i] <= 0f) continue
            val sapuan = nilai[i] / total * 360f
            cat.color = warna[i]
            canvas.drawArc(kotak, awal, sapuan, false, cat)
            awal += sapuan
        }
    }
}