package com.goodbrainrot.app.ui.pinball

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// ===========================================================================
// Flipper — le plan d'une table, sans aucune image : des chiffres seulement. x vers la droite (-5 à 5), y vers le haut de
// la table (0 au bord du joueur, 19 au fond) ; la bille fait 0,6 de large. Les trois tables partagent le même moteur
// ([PinWorld]) ; elles ne diffèrent que par ces chiffres et par leurs modèles.
// ===========================================================================

/** Le thème choisi avant de jouer ; [key] est la clé des records et ne change jamais. */
internal enum class PinTheme(val key: String) { LAGOON("lagoon"), GREENHOUSE("greenhouse"), WORKSHOP("workshop") }

/** Ce que fait une pièce quand la bille la touche. */
internal enum class Role {
    WALL,
    /** Bois tendre des rails : amortit. */
    RAIL,
    /** Petit poteau à bague de caoutchouc. */
    POST,
    /** Repousse fort la bille (coraux, fleurs, engrenages). */
    BUMPER,
    /** Le côté élastique au-dessus des batteurs. */
    SLING,
    /** Cible à allumer ; toutes allumées, la coupe s'ouvre. */
    TARGET,
    /** La coupe (coquillage, dôme, pendule) : fermée, elle renvoie la bille ; ouverte, elle l'avale et rend des billes. */
    BOWL,
    /** Le gros dormeur du fond. */
    SLEEPER,
    /** Le clapet du couloir de lancement : ne laisse passer que vers la table. */
    GATE
}

/** Un bâton arrondi de (x1, y1) à (x2, y2), épais de deux fois [r] ; un rond quand les deux bouts se confondent. */
internal class Bar(val role: Role, val x1: Float, val y1: Float, val x2: Float, val y2: Float, val r: Float, val id: Int = 0) {
    val cx get() = (x1 + x2) / 2f
    val cy get() = (y1 + y2) / 2f
}

/** L'intérieur d'un arc de cercle, de [from] à [to] radians (0 à droite, sens inverse des aiguilles). */
internal class Arch(val x: Float, val y: Float, val r: Float, val from: Float, val to: Float)

/** Un endroit que la bille survole sans le toucher. */
internal class Spot(val x: Float, val y: Float, val r: Float, val id: Int)

internal class PinTable(
    val theme: PinTheme,
    val bars: List<Bar>, val arches: List<Arch>,
    /** Les bulles du haut : les allumer toutes augmente le multiplicateur. */
    val lanes: List<Spot>,
    /** Derrière le dormeur : y passer trois fois en jouant le réveille. */
    val behind: Spot,
    /** Les couloirs perdus, à gauche et à droite : une bulle de secours y attend. */
    val outs: List<Spot>,
    val center: Float, val pivotY: Float,
    /** Combien de billes rend la coupe, en plus de rien : celle qu'elle avale est comprise. */
    val pearls: Int = 3, val wakes: Int = 3
) {
    val targets = bars.filter { it.role == Role.TARGET }
    val bowl = bars.first { it.role == Role.BOWL }
    val sleeper = bars.filter { it.role == Role.SLEEPER }

    companion object {
        const val LEFT = -5f; const val RIGHT = 5f; const val TOP = 19f
        /** Le couloir de lancement, à droite de cette cloison. */
        const val LANE = 4.1f; const val LANE_TOP = 13f
        const val LANE_X = 4.58f; const val LANE_Y = 1.6f

        fun of(t: PinTheme, rules: PinRules): PinTable = when (t) { PinTheme.LAGOON -> lagoon(rules.gap); PinTheme.GREENHOUSE -> greenhouse(rules.gap); PinTheme.WORKSHOP -> workshop(rules.gap) }

        /** De l'axe de la table à l'axe d'un batteur, pour un écart [gap] entre les deux bouts. */
        fun reach(gap: Float) = gap / 2f + Flipper.TIP + Flipper.LEN * cos(Flipper.REST)
        const val PIVOT_Y = 3.05f

        /** Le cadre commun : bords, voûte, couloir de lancement, et le bas de table autour des batteurs. */
        private fun frame(c: Float, half: Float, gap: Float): List<Bar> {
            val b = ArrayList<Bar>(); val end = reach(gap) - 0.04f
            fun wall(x1: Float, y1: Float, x2: Float, y2: Float, r: Float = 0.10f) { b.add(Bar(Role.WALL, x1, y1, x2, y2, r)) }
            wall(LEFT - 0.5f, -1.5f, LEFT - 0.5f, 14.2f, 0.5f); wall(RIGHT + 0.5f, -1.5f, RIGHT + 0.5f, 14.2f, 0.5f)
            wall(LANE, -1.5f, LANE, LANE_TOP); b.add(Bar(Role.WALL, LANE_X - 0.5f, LANE_Y - 0.6f, LANE_X + 0.5f, LANE_Y - 0.6f, 0.30f))
            b.add(Bar(Role.GATE, LANE, LANE_TOP + 0.05f, RIGHT, LANE_TOP + 1.0f, 0.06f))
            for (s in intArrayOf(-1, 1)) {
                // le rail qui sépare le couloir perdu du couloir de retour, puis qui mène au batteur
                b.add(Bar(Role.RAIL, c + s * (half - 0.86f), 6.0f, c + s * (half - 0.86f), 4.35f, 0.07f))
                b.add(Bar(Role.RAIL, c + s * (half - 0.86f), 4.35f, c + s * end, PIVOT_Y + 0.22f, 0.07f))
                // l'élastique : sa grande face renvoie, son dos est mort
                b.add(Bar(Role.SLING, c + s * 2.72f, 6.35f, c + s * 1.98f, 4.62f, 0.13f, if (s < 0) 0 else 1))
                b.add(Bar(Role.RAIL, c + s * 2.76f, 6.35f, c + s * 2.76f, 4.95f, 0.11f)); b.add(Bar(Role.RAIL, c + s * 2.76f, 4.95f, c + s * 1.98f, 4.62f, 0.11f))
            }
            return b
        }

        private const val C = -0.45f; private const val HALF = 4.45f
        private fun round(role: Role, x: Float, y: Float, r: Float, id: Int = 0) = Bar(role, x, y, x, y, r, id)
        /** Une cible debout contre le bord de gauche, ou contre la cloison de droite. */
        private fun target(id: Int, right: Boolean, y: Float): Bar { val x = if (right) 3.95f else -4.92f; return Bar(Role.TARGET, x, y - 0.30f, x, y + 0.30f, 0.22f, id) }
        /** Les trois passages du haut, entre quatre petits poteaux ; un guide y ramène la bille qui a fait le tour de la voûte. */
        private fun crown(b: MutableList<Bar>) {
            b.add(Bar(Role.RAIL, -5.05f, 16.0f, -2.92f, 14.42f, 0.12f)); b.add(Bar(Role.POST, -2.92f, 13.95f, -2.92f, 14.42f, 0.12f))
            for (x in floatArrayOf(-1.05f, 0.85f, 2.65f)) b.add(Bar(Role.POST, x, 13.95f, x, 14.45f, 0.13f))
        }
        private fun table(theme: PinTheme, bars: List<Bar>, behindX: Float) = PinTable(
            theme, bars, listOf(Arch(0f, 14f, 5f, 0f, PI.toFloat())),
            lanes = listOf(Spot(-2.0f, 14.2f, 0.45f, 0), Spot(-0.1f, 14.2f, 0.45f, 1), Spot(1.75f, 14.2f, 0.45f, 2)),
            behind = Spot(behindX, 18.2f, 0.75f, 0),
            outs = listOf(Spot(C - HALF + 0.40f, 4.6f, 0.45f, 0), Spot(C + HALF - 0.40f, 4.6f, 0.45f, 1)),
            center = C, pivotY = PIVOT_Y
        )

        /** « Le fond du lagon » : coraux, étoiles de mer, le coquillage aux perles et la baleine endormie. */
        fun lagoon(gap: Float): PinTable {
            val b = ArrayList(frame(C, HALF, gap))
            b.add(round(Role.BUMPER, -2.35f, 12.0f, 0.70f, 0)); b.add(round(Role.BUMPER, 1.35f, 12.25f, 0.70f, 1)); b.add(round(Role.BUMPER, -0.45f, 11.0f, 0.62f, 2))
            b.add(round(Role.BOWL, -0.45f, 8.3f, 1.02f))
            // cinq étoiles de mer : trois sur le bord gauche, deux sur la cloison de droite
            for ((k, y) in floatArrayOf(7.7f, 8.8f, 9.9f).withIndex()) b.add(target(k, false, y))
            for ((k, y) in floatArrayOf(8.2f, 9.4f).withIndex()) b.add(target(3 + k, true, y))
            crown(b)
            // la baleine : un gros ventre, un dos, une queue ; un peu penchée, pour qu'aucune bille ne s'endorme dessus
            b.add(Bar(Role.SLEEPER, -1.15f, 16.30f, 0.35f, 16.55f, 0.95f)); b.add(Bar(Role.SLEEPER, 0.35f, 16.55f, 1.75f, 16.0f, 0.42f))
            return table(PinTheme.LAGOON, b, -0.4f)
        }

        /** « La serre aux lucioles » : quatre fleurs en carré autour de la cloche, quatre lanternes, la grande fleur de lune. */
        fun greenhouse(gap: Float): PinTable {
            val b = ArrayList(frame(C, HALF, gap))
            b.add(round(Role.BUMPER, -2.75f, 12.35f, 0.70f, 0)); b.add(round(Role.BUMPER, 1.85f, 12.35f, 0.70f, 1)); b.add(round(Role.BUMPER, -2.80f, 8.75f, 0.64f, 2)); b.add(round(Role.BUMPER, 1.90f, 8.75f, 0.64f, 3))
            b.add(round(Role.BOWL, -0.45f, 10.45f, 1.0f))
            for ((k, y) in floatArrayOf(9.9f, 11.1f).withIndex()) { b.add(target(k, false, y)); b.add(target(2 + k, true, y)) }
            crown(b)
            b.add(round(Role.SLEEPER, -0.10f, 16.40f, 0.98f))
            return table(PinTheme.GREENHOUSE, b, -0.1f)
        }

        /** « L'atelier de l'horloger » : trois engrenages, la grosse montre décalée, cinq timbres, la pendule et sa petite porte. */
        fun workshop(gap: Float): PinTable {
            val b = ArrayList(frame(C, HALF, gap))
            b.add(round(Role.BUMPER, -2.45f, 11.7f, 0.64f, 0)); b.add(round(Role.BUMPER, -2.05f, 9.0f, 0.60f, 1)); b.add(round(Role.BUMPER, 2.25f, 8.7f, 0.62f, 2))
            b.add(round(Role.BOWL, 0.55f, 11.2f, 1.05f))
            for ((k, y) in floatArrayOf(7.7f, 8.9f, 10.1f).withIndex()) b.add(target(k, false, y))
            for ((k, y) in floatArrayOf(10.4f, 11.6f).withIndex()) b.add(target(3 + k, true, y))
            crown(b)
            b.add(Bar(Role.SLEEPER, -0.75f, 16.25f, 0.55f, 16.55f, 0.80f))
            return table(PinTheme.WORKSHOP, b, -0.1f)
        }
        /** Un point du bord d'un arc, pour les modèles. */
        fun Arch.at(k: Float): Pair<Float, Float> { val a = from + (to - from) * k; return x + r * cos(a) to y + r * sin(a) }
    }
}
