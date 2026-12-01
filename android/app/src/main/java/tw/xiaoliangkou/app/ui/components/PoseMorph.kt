package tw.xiaoliangkou.app.ui.components

import androidx.compose.ui.geometry.Offset

/**
 * 對齊圖集裡的同一隻貓。座標是每個圖格的比例；左右耳和腳掌依畫面順序排列，
 * 讓朝右撲與朝左撲都能從正面的坐姿起跳。圖格的腳掌共用同一條地面基線。
 */
private class Landmarks(
    leftEar: Offset, rightEar: Offset, eyes: Offset, chin: Offset,
    shoulder: Offset, rump: Offset, leftPaw: Offset, rightPaw: Offset,
) {
    val points = arrayOf(leftEar, rightEar, eyes, chin, shoulder, rump, leftPaw, rightPaw)

    fun mirrored(): Landmarks {
        fun flip(i: Int) = Offset(1f - points[i].x, points[i].y)
        return Landmarks(flip(1), flip(0), flip(2), flip(3), flip(4), flip(5), flip(7), flip(6))
    }
}

internal object PoseMorph {
    const val GRID = 32

    private val sitting = Landmarks(
        Offset(.26f,.10f), Offset(.63f,.10f), Offset(.45f,.36f), Offset(.45f,.49f),
        Offset(.45f,.55f), Offset(.55f,.71f), Offset(.38f,.85f), Offset(.52f,.85f),
    )
    private val eating = Landmarks(
        Offset(.12f,.47f), Offset(.48f,.47f), Offset(.32f,.79f), Offset(.32f,.88f),
        Offset(.46f,.50f), Offset(.63f,.39f), Offset(.43f,.81f), Offset(.56f,.81f),
    )
    private val grooming = Landmarks(
        Offset(.40f,.14f), Offset(.74f,.28f), Offset(.48f,.43f), Offset(.46f,.54f),
        Offset(.51f,.58f), Offset(.53f,.73f), Offset(.42f,.59f), Offset(.59f,.86f),
    )
    private val playing = Landmarks(
        Offset(.32f,.27f), Offset(.39f,.30f), Offset(.24f,.42f), Offset(.24f,.51f),
        Offset(.40f,.54f), Offset(.68f,.54f), Offset(.10f,.60f), Offset(.33f,.69f),
    )
    private val playingRight = playing.mirrored()
    private val sleeping = Landmarks(
        Offset(.13f,.62f), Offset(.27f,.44f), Offset(.33f,.71f), Offset(.39f,.79f),
        Offset(.41f,.65f), Offset(.63f,.60f), Offset(.24f,.83f), Offset(.46f,.82f),
    )

    private fun marks(drawing: CatDrawing, right: Boolean) = when (drawing) {
        CatDrawing.SITTING -> sitting
        CatDrawing.EATING -> eating
        CatDrawing.GROOMING -> grooming
        CatDrawing.PLAYING -> if (right) playingRight else playing
        CatDrawing.SLEEPING -> sleeping
    }

    private data class Key(val from: CatDrawing, val to: CatDrawing, val right: Boolean)
    private val cache = mutableMapOf<Key, FloatArray>()

    /** 每一對姿勢的位移場共用於所有毛色，只在第一次遇到時算一次。 */
    @Synchronized
    fun shifts(from: CatDrawing, to: CatDrawing, right: Boolean): FloatArray {
        val mirrored = right && (from == CatDrawing.PLAYING || to == CatDrawing.PLAYING)
        return cache.getOrPut(Key(from, to, mirrored)) {
            val a = marks(from, mirrored).points
            val b = marks(to, mirrored).points
            val shifts = FloatArray((GRID + 1) * (GRID + 1) * 2)
            var i = 0
            for (row in 0..GRID) for (column in 0..GRID) {
                val x = (if (mirrored && from == CatDrawing.PLAYING) GRID - column else column).toFloat() / GRID
                val y = row.toFloat() / GRID
                var dx = 0f
                var dy = 0f
                var total = 0f
                for (j in a.indices) {
                    val ox = x - a[j].x
                    val oy = y - a[j].y
                    // 平滑範圍涵蓋相鄰格點，毛皮不會在單一錨點周圍被拉成尖角。
                    val distance = ox * ox + oy * oy + .004f
                    val w = 1f / (distance * distance)
                    dx += (b[j].x - a[j].x) * w
                    dy += (b[j].y - a[j].y) * w
                    total += w
                }
                shifts[i++] = dx / total
                shifts[i++] = dy / total
            }
            shifts
        }
    }
}
