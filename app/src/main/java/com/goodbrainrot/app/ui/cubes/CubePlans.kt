package com.goodbrainrot.app.ui.cubes

import com.goodbrainrot.app.R

// ===========================================================================
// « Cubidou » — les plans à refaire : un petit modèle, sa forme, ses couleurs. Rien d'obligatoire, rien à perdre.
// Du calcul pur (voir CubePlansTest).
// ===========================================================================

internal enum class PlanKind { BUILD, MIRROR, COUNT }

/**
 * [cells] : ce qu'il faut poser (ou compter) ; [given] : ce qui est déjà là ; [level] : 0 pour les petits, 2 pour les grands.
 * Le milieu de l'île est entre les cases 9 et 10.
 */
internal class CubePlan(val id: String, val level: Int, val kind: PlanKind, val title: Int, val cells: Map<Int, Cube>, val given: Map<Int, Cube> = emptyMap()) {
    /** Les matières utiles, dans l'ordre où on les rencontre. */
    val tools: List<Cube> = if (kind == PlanKind.COUNT) emptyList() else cells.values.distinct()
    val size get() = cells.size
    val all: Map<Int, Cube> get() = given + cells

    /** Trois réponses pour compter, dont la bonne ; toujours les mêmes pour un plan donné. */
    val answers: List<Int> by lazy { val n = size; val off = if (id.last().code % 2 == 0) listOf(-1, 0, 1) else listOf(0, 1, 2); off.map { it + n } }

    fun world(): CubeWorld { val w = CubeWorld(Land.PLAN).start(); for ((i, k) in if (kind == PlanKind.COUNT) all else given) w.c[i] = k.code.toByte(); w.touch(); return w }
    /** Ce qui manque ou n'est pas de la bonne couleur. */
    fun missing(w: CubeWorld): List<Int> = cells.keys.filter { w.at(it) != cells[it] }
    fun done(w: CubeWorld) = cells.all { (i, k) -> w.at(i) == k }

    /** L'ordre dans lequel on compte : du bas vers le haut, de gauche à droite. */
    val order: List<Int> by lazy { cells.keys.sortedWith(compareBy({ CubeWorld.y(it) }, { CubeWorld.z(it) }, { CubeWorld.x(it) })) }
}

internal object CubePlans {
    private const val G = CubeWorld.GROUND + 1; private const val X = 10; private const val Z = 10
    private class B { val m = LinkedHashMap<Int, Cube>(); fun at(x: Int, y: Int, z: Int, k: Cube) { m[CubeWorld.ix(X + x, G + y, Z + z)] = k } }
    private fun b(f: B.() -> Unit): Map<Int, Cube> = B().apply(f).m

    val ALL: List<CubePlan> = listOf(
        CubePlan("tower", 0, PlanKind.BUILD, R.string.cube_plan_tower, b { for (y in 0..2) at(0, y, 0, Cube.RED) }),
        CubePlan("row", 0, PlanKind.BUILD, R.string.cube_plan_row, b { for (x in 0..3) at(x - 2, 0, 0, if (x % 2 == 0) Cube.YELLOW else Cube.BLUE) }),
        CubePlan("wall", 0, PlanKind.BUILD, R.string.cube_plan_wall, b { for (y in 0..1) for (x in -1..1) at(x, y, 0, Cube.RED) }),
        CubePlan("count1", 0, PlanKind.COUNT, R.string.cube_plan_count, b { at(-1, 0, 0, Cube.BLUE); at(0, 0, 0, Cube.YELLOW); at(1, 0, 0, Cube.RED); at(0, 1, 0, Cube.BLUE) }),
        CubePlan("stairs", 1, PlanKind.BUILD, R.string.cube_plan_stairs, b { for (x in 0..2) for (y in 0..x) at(x - 1, y, 0, if (x == 0) Cube.YELLOW else if (x == 1) Cube.RED else Cube.BLUE) }),
        CubePlan("arch", 1, PlanKind.BUILD, R.string.cube_plan_arch, b { for (y in 0..1) { at(-1, y, 0, Cube.STONE); at(1, y, 0, Cube.STONE) }; for (x in -1..1) at(x, 2, 0, Cube.WOOD) }),
        CubePlan("mirror1", 1, PlanKind.MIRROR, R.string.cube_plan_mirror, b { at(0, 0, 0, Cube.RED); at(1, 0, 0, Cube.YELLOW); at(0, 1, 0, Cube.BLUE) }, b { at(-1, 0, 0, Cube.RED); at(-2, 0, 0, Cube.YELLOW); at(-1, 1, 0, Cube.BLUE) }),
        CubePlan("count2", 1, PlanKind.COUNT, R.string.cube_plan_count, b { for (x in -1..1) for (z in 0..1) at(x, 0, z, if ((x + z) % 2 == 0) Cube.WHITE else Cube.GREEN); at(-1, 1, 0, Cube.RED); at(1, 1, 0, Cube.RED) }),
        CubePlan("house", 1, PlanKind.BUILD, R.string.cube_plan_house, b { at(-1, 0, 0, Cube.WHITE); at(0, 0, 0, Cube.DOOR); at(1, 0, 0, Cube.WHITE); for (x in -1..1) at(x, 1, 0, Cube.ROOF) }),
        CubePlan("pyramid", 2, PlanKind.BUILD, R.string.cube_plan_pyramid, b { for (x in -1..1) for (z in -1..1) at(x, 0, z, Cube.SAND); at(0, 1, 0, Cube.YELLOW) }),
        CubePlan("castle", 2, PlanKind.BUILD, R.string.cube_plan_castle, b { for (y in 0..1) for (x in -2..2) at(x, y, 0, Cube.STONE); for (x in intArrayOf(-2, 0, 2)) at(x, 2, 0, Cube.RED) }),
        CubePlan("mirror2", 2, PlanKind.MIRROR, R.string.cube_plan_mirror, b { at(0, 0, 0, Cube.WOOD); at(1, 0, 0, Cube.GREEN); at(2, 0, 0, Cube.PINK); at(0, 1, 0, Cube.PINK); at(1, 1, 0, Cube.WOOD); at(0, 2, 0, Cube.GREEN) }, b { at(-1, 0, 0, Cube.WOOD); at(-2, 0, 0, Cube.GREEN); at(-3, 0, 0, Cube.PINK); at(-1, 1, 0, Cube.PINK); at(-2, 1, 0, Cube.WOOD); at(-1, 2, 0, Cube.GREEN) }),
        CubePlan("steps", 2, PlanKind.BUILD, R.string.cube_plan_steps, b { for (x in 0..3) for (y in 0..x) at(x - 2, y, 0, if (y % 2 == 0) Cube.BLUE else Cube.WHITE) }),
        CubePlan("count3", 2, PlanKind.COUNT, R.string.cube_plan_hidden, b { for (x in -1..1) for (z in -1..0) at(x, 0, z, Cube.ORANGE); for (x in -1..0) at(x, 1, -1, Cube.BLUE); at(-1, 2, -1, Cube.RED) })
    )
    fun byId(id: String) = ALL.firstOrNull { it.id == id }
    /** Les plans d'un âge : jusqu'au niveau [top]. */
    fun upTo(top: Int) = ALL.filter { it.level <= top }
}

/** Les boîtes de matières, selon l'âge. */
internal object CubeKits {
    private val LITTLE = listOf(Cube.RED, Cube.YELLOW, Cube.BLUE, Cube.TREE, Cube.FLOWER, Cube.WATER)
    private val MIDDLE = listOf(Cube.RED, Cube.YELLOW, Cube.BLUE, Cube.GREEN, Cube.WHITE, Cube.WOOD, Cube.STONE, Cube.ROOF, Cube.DOOR, Cube.LAMP, Cube.TREE, Cube.FLOWER, Cube.WATER, Cube.GRASS)
    private val BIG = listOf(
        Cube.RED, Cube.ORANGE, Cube.YELLOW, Cube.GREEN, Cube.BLUE, Cube.PINK, Cube.WHITE,
        Cube.GRASS, Cube.SAND, Cube.STONE, Cube.WOOD, Cube.BRICK, Cube.GLASS, Cube.ROOF,
        Cube.DOOR, Cube.FENCE, Cube.LAMP, Cube.TREE, Cube.FIR, Cube.FLOWER, Cube.WATER
    )
    fun of(kit: Int) = when (kit) { 0 -> LITTLE; 1 -> MIDDLE; else -> BIG }
}
