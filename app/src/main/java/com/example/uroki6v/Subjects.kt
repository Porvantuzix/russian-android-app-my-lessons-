package com.example.uroki6v

import android.graphics.Color as AColor
import kotlin.math.abs

/**
 * Цвета предметов.
 *
 * У каждого предмета один основной цвет (c1) — чёрный, слегка тронутый оттенком.
 * В списках он плавно перетекает в обычный чёрный (см. [gradient]).
 * Если цвет не выбран вручную, берётся [base]: по названию предмета (математика — синий,
 * биология — зелёный и т.д.), а для незнакомых названий — стабильный цвет из названия.
 */
object SubjectColors {

    private val END = 0xFF111113.toInt()

    /** Ключ предмета: регистр и лишние пробелы не важны ("История" = "история "). */
    fun key(name: String): String = name.trim().lowercase()

    private class Rule(val words: List<String>, val exact: List<String>, val color: Int)

    private fun rule(color: Long, vararg words: String, exact: List<String> = emptyList()): Rule =
        Rule(words.toList(), exact, color.toInt())

    private val rules: List<Rule> = listOf(
        rule(0xFF6C6D75, "классн", "разговор"),               // классный час — серый
        rule(0xFF48484C, "горизонт"),                         // Россия — мои горизонты — тёмно-серый
        rule(0xFF75171E, "русск", "родной язык"),             // русский — тёмно-красный
        rule(0xFF175E36, "литер", "чтени"),                   // литература — тёмно-зелёный
        rule(0xFF540D2A, "англ"),                             // английский — красный, темнее русского
        rule(0xFF61351B, "немец"),                            // немецкий — коричневый
        rule(0xFF302585, "француз", "франц"),                 // французский — индиго
        rule(0xFF801C3A, "испан"),                            // испанский — малиновый
        rule(0xFF194D8A, "матем", "алгебр", "геометр"),       // математика — синий
        rule(0xFF156B65, "информат"),                         // информатика — бирюзовый
        rule(0xFF8F4B0B, "физическ", "физкульт", "физра"),    // физкультура — оранжевый
        rule(0xFF472680, "физик"),                            // физика — фиолетовый
        rule(0xFF6A2175, "хими"),                             // химия — пурпурный
        rule(0xFF0B3823, "биолог"),                           // биология — очень тёмно-зелёный
        rule(0xFF217D94, "географ"),                          // география — голубой
        rule(0xFFA32E0D, "истор"),                            // история — алый
        rule(0xFF802653, "обществ"),                          // обществознание — розово-малиновый
        rule(0xFF306B1B, "окружающ"),                         // окружающий мир — травяной
        rule(0xFF1F134C, "астроном"),                         // астрономия — ночной индиго
        rule(0xFF4F5C1D, "безопасност", exact = listOf("обж")), // ОБЖ — хаки
        rule(0xFF151B6B, "музык"),                            // музыка — тёмно-синий
        rule(0xFF8F7C11, "изобраз", "рисован", exact = listOf("изо")), // ИЗО — жёлтый
        rule(0xFF57451D, "труд", "технолог", "черчен"),       // труд — тусклый жёлтый
    )

    /** Цвета для выбора вручную (по 5 в ряд). */
    val presets: List<Int> = listOf(
        0xFF75171E, 0xFFA32E0D, 0xFF8F4B0B, 0xFF8F7C11, 0xFF4F5C1D,
        0xFF306B1B, 0xFF175E36, 0xFF0B3823, 0xFF156B65, 0xFF217D94,
        0xFF194D8A, 0xFF151B6B, 0xFF302585, 0xFF472680, 0xFF6A2175,
        0xFF802653, 0xFF801C3A, 0xFF61351B, 0xFF6C6D75, 0xFF48484C,
    ).map { it.toInt() }

    private fun ruleFor(n: String): Rule? {
        val tokens = n.split(Regex("[^\\p{L}\\p{N}]+"))
        return rules.firstOrNull { r ->
            r.words.any { n.contains(it) } || r.exact.any { tokens.contains(it) }
        }
    }

    /** Цвет по умолчанию для предмета с таким названием. */
    fun base(name: String): Int {
        val n = key(name)
        val r = ruleFor(n)
        return r?.color ?: hashColor(n)
    }

    /**
     * Подбор цвета "как будет выглядеть": сначала тот цвет, который первым приходит в голову
     * при этом предмете, а если он слишком похож на уже занятые цвета других предметов —
     * сдвигаем оттенок туда, где свободнее. Для незнакомых названий берём самый "свободный" оттенок.
     * Яркость подбирается под оттенок, чтобы синий и жёлтый одинаково приятно смотрелись на чёрном.
     */
    fun suggest(name: String, used: Collection<Int>): Int {
        val n = key(name)
        val r = ruleFor(n)
        val usedHues = used.filter { satOf(it) > 0.25f }.map { hueOf(it) }

        fun minDist(h: Float): Float =
            if (usedHues.isEmpty()) 180f else usedHues.minOf { circDist(it, h) }

        if (r != null) {
            if (satOf(r.color) <= 0.25f) return r.color        // серые не спорят по оттенку
            val h0 = hueOf(r.color)
            if (minDist(h0) >= 14f) return r.color
            var bestH = h0
            var bestD = minDist(h0)
            for (step in floatArrayOf(14f, -14f, 28f, -28f, 42f, -42f)) {
                val h = h0 + step
                val dd = minDist(h)
                if (dd > bestD) {
                    bestD = dd
                    bestH = h
                }
                if (dd >= 14f) break
            }
            return hsv(bestH, satOf(r.color), valOf(r.color))
        }

        val own = ((n.hashCode() % 360) + 360) % 360
        var bestH = own.toFloat()
        var bestScore = -1f
        for (i in 0 until 36) {
            val h = i * 10f
            val score = minDist(h) - circDist(h, own.toFloat()) * 0.02f
            if (score > bestScore) {
                bestScore = score
                bestH = h
            }
        }
        return hsv(bestH, 0.78f, valueFor(bestH))
    }

    /**
     * Сдвоенные уроки (труд, труд / русский, русский) выглядят одинаково: тот же цвет, те же карточки.
     * Единственная подправка — у второго урока цвет в начале градиента чуть светлее (PAIR_STEP),
     * чтобы при взгляде на пару был едва заметный переход. Поставь PAIR_STEP = 1f — и они будут абсолютно одинаковые.
     */
    private const val PAIR_STEP = 1.08f

    fun variant(c1: Int): Int {
        val h = hsvOf(c1)
        return hsv(h[0], h[1], minOf(0.85f, h[2] * PAIR_STEP))
    }

    /** Один и тот же предмет (названия сравниваются без учёта регистра и пробелов). */
    fun same(a: String, b: String): Boolean = key(a) == key(b)

    /** Три цвета градиента слева направо: c1 → середина с лёгким сдвигом оттенка ("переливание") → чёрный. */
    fun gradient(c1: Int): IntArray {
        val start = c1 or (0xFF shl 24)
        val mid = mix(start, END, 0.5f)
        val hsv = FloatArray(3)
        AColor.colorToHSV(mid, hsv)
        hsv[0] = (hsv[0] + 10f) % 360f
        hsv[1] = (hsv[1] * 1.1f).coerceAtMost(1f)
        return intArrayOf(start, AColor.HSVToColor(hsv), END)
    }

    // ---------- цветовая математика ----------

    fun hsv(h: Float, s: Float, v: Float): Int =
        AColor.HSVToColor(floatArrayOf(((h % 360f) + 360f) % 360f, s.coerceIn(0f, 1f), v.coerceIn(0f, 1f)))

    fun hueOf(c: Int): Float = hsvOf(c)[0]

    fun satOf(c: Int): Float = hsvOf(c)[1]

    fun valOf(c: Int): Float = hsvOf(c)[2]

    fun hsvOf(c: Int): FloatArray {
        val out = FloatArray(3)
        AColor.colorToHSV(c, out)
        return out
    }

    private fun circDist(a: Float, b: Float): Float {
        val d = abs(a - b) % 360f
        return if (d > 180f) 360f - d else d
    }

    private fun hashColor(n: String): Int {
        val h = (((n.hashCode() % 360) + 360) % 360).toFloat()
        return hsv(h, 0.78f, valueFor(h))
    }

    private fun valueFor(h: Float): Float = when {
        h < 20f || h >= 340f -> 0.52f   // красные
        h < 70f -> 0.50f                // оранжевые, жёлтые
        h < 170f -> 0.40f               // зелёные (на чёрном кажутся ярче)
        h < 260f -> 0.54f               // голубые, синие (кажутся темнее)
        else -> 0.50f                   // фиолетовые, розовые
    }

    private fun mix(a: Int, b: Int, t: Float): Int {
        val r = (AColor.red(a) + (AColor.red(b) - AColor.red(a)) * t).toInt()
        val g = (AColor.green(a) + (AColor.green(b) - AColor.green(a)) * t).toInt()
        val bl = (AColor.blue(a) + (AColor.blue(b) - AColor.blue(a)) * t).toInt()
        return AColor.rgb(r, g, bl)
    }
}
