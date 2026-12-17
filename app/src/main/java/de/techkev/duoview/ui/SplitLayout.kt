package de.techkev.duoview.ui

import android.content.Context
import android.view.View
import android.view.ViewGroup
import de.techkev.duoview.logic.SplitMath

/**
 * Zwei Panes nebeneinander, getrennt durch eine Linie der Breite [lineWidthPx].
 * Der [DividerView] liegt als breitere Touch-Fläche mittig über der Linie und überlappt die Panes.
 *
 * Ziehen: Bei [liveDrag] wird sofort neu gelayoutet, sonst verschiebt sich nur der Balken (Vorschau)
 * und das Layout wird beim Loslassen angewandt. Das schont die schwache Fire-HD-CPU.
 */
class SplitLayout(
    context: Context,
    private val left: View,
    private val right: View,
    private val divider: DividerView,
) : ViewGroup(context) {

    /** Wird mit dem neuen Prozentwert aufgerufen, wenn der Nutzer das Verhältnis geändert hat. */
    var onRatioCommitted: ((Int) -> Unit)? = null

    var liveDrag = false
    var touchWidthPx = dp(24)

    var lineWidthPx = dp(4)
        set(value) {
            if (field == value) return
            field = value
            divider.lineWidthPx = value
            requestLayout()
        }

    var ratio = 0.5f
        private set

    private var dividerCenterPx = 0

    init {
        addView(left)
        addView(right)
        addView(divider)
        divider.listener = object : DividerView.Listener {
            override fun onDragStart() = Unit

            override fun onDrag(rawX: Float) {
                val r = ratioAt(rawX)
                if (liveDrag) {
                    setRatioInternal(r)
                } else {
                    divider.translationX = r * width - dividerCenterPx
                }
            }

            override fun onDragEnd(rawX: Float) {
                divider.translationX = 0f
                val percent = SplitMath.toPercent(ratioAt(rawX))
                setRatioInternal(percent / 100f)
                onRatioCommitted?.invoke(percent)
            }

            override fun onDragCancel() {
                divider.translationX = 0f
                requestLayout()
            }

            override fun onDoubleTap() {
                divider.translationX = 0f
                setRatioInternal(SplitMath.DEFAULT_PERCENT / 100f)
                onRatioCommitted?.invoke(SplitMath.DEFAULT_PERCENT)
            }
        }
    }

    fun setPercent(percent: Int) = setRatioInternal(SplitMath.clampPercent(percent) / 100f)

    private fun setRatioInternal(r: Float) {
        val clamped = SplitMath.clampRatio(r)
        if (clamped == ratio) return
        ratio = clamped
        requestLayout()
    }

    private fun ratioAt(rawX: Float): Float {
        val loc = IntArray(2)
        getLocationOnScreen(loc)
        return SplitMath.ratioFromX(rawX - loc[0], width)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val h = MeasureSpec.getSize(heightMeasureSpec)
        setMeasuredDimension(w, h)
        val leftW = SplitMath.leftWidth(w, ratio, lineWidthPx)
        val rightW = SplitMath.rightWidth(w, ratio, lineWidthPx)
        val exactH = MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY)
        left.measure(MeasureSpec.makeMeasureSpec(leftW, MeasureSpec.EXACTLY), exactH)
        right.measure(MeasureSpec.makeMeasureSpec(rightW, MeasureSpec.EXACTLY), exactH)
        divider.measure(MeasureSpec.makeMeasureSpec(touchWidthPx, MeasureSpec.EXACTLY), exactH)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val w = r - l
        val h = b - t
        val leftW = SplitMath.leftWidth(w, ratio, lineWidthPx)
        left.layout(0, 0, leftW, h)
        right.layout(leftW + lineWidthPx, 0, w, h)
        dividerCenterPx = leftW + lineWidthPx / 2
        val dl = dividerCenterPx - touchWidthPx / 2
        divider.layout(dl, 0, dl + touchWidthPx, h)
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
}
