package com.goodbrainrot.app.ui.shmup

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.goodbrainrot.app.R
import com.goodbrainrot.app.ui.ArtDecoder
import com.goodbrainrot.app.ui.ArtList
import com.goodbrainrot.app.ui.decodeArt
import com.goodbrainrot.app.ui.drawableId
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll

// Crimson Sky : images (sprites, fonds, illustrations) et leur chargement hors du fil principal.

// --- Sprites PNG (assets CC0 Kenney « Pixel Shmup ») ---
internal class ShSprites(
    val red: ImageBitmap, val green: ImageBitmap, val blue: ImageBitmap, val bee: ImageBitmap,
    val enemyA: ImageBitmap, val enemyB: ImageBitmap,
    // Boss : sprites générés (assortis aux illustrations d'inter-stage)
    val mini: ImageBitmap,
    val b1: ImageBitmap, val b2: ImageBitmap, val b3: ImageBitmap,
    val b4: ImageBitmap, val b5: ImageBitmap,
    val stageBg: ArtList,
    // Items IA validés (nullable) : power-up, tourbillon (trou noir), pièce, gemme
    val itemPu: ImageBitmap? = null, val itemBh: ImageBitmap? = null,
    val coin: ImageBitmap? = null, val gem: ImageBitmap? = null,
    // Trésors par valeur (1/5/10/20/50/100) : sprite dédié si dispo
    val treasures: Map<Int, ImageBitmap> = emptyMap(),
    // Item géant (grossissement) et bombe : sprites IA validés (nullable)
    val itemGiant: ImageBitmap? = null, val itemBomb: ImageBitmap? = null,
    // Texte « POWER UP » (sprite IA flottant au ramassage d'un power-up)
    val putext: ImageBitmap? = null,
    // Croc de serpent (projectile du boss serpent) : sprite oriente vers la droite (est) par defaut,
    // pivote en jeu selon la direction de tir.
    val fang: ImageBitmap? = null,
    // Power-up MAX (full power) : sprite IA valide.
    val itemMega: ImageBitmap? = null,
    // Explosions IA (petites -> grosses) : tirees au sort a chaque explosion.
    // Police des montants de pieces : glyphes 0..9 puis $ (indices 0..10).
    val coinFont: List<ImageBitmap> = emptyList(),
    // Projectiles ennemis (sprites IA) : assignés aléatoirement aux ennemis pour la variété
    val projSprites: List<ImageBitmap> = emptyList(),
    // Vague C : variantes de phase des boss (index 0..4 = stage 1..5), nullables.
    // p2 = abîmé (33-66 % PV), p3 = monstrueux (< 33 % PV).
    val bossP2: List<ImageBitmap?> = emptyList(),
    val bossP3: List<ImageBitmap?> = emptyList()
)

/** Sprites propres à un stage. */
internal class ShStageArt(val midBoss: List<ImageBitmap>, val enemies: List<ImageBitmap>, val cannons: List<ImageBitmap>)

/** Fonds de stage, dans l'ordre des niveaux. */
internal val SH_BGS = listOf(R.drawable.cs_bg1, R.drawable.cs_bg2, R.drawable.cs_bg3, R.drawable.cs_bg4, R.drawable.cs_bg5, R.drawable.cs_bg6)

/** Illustrations plein écran (5 Mo chacune) : décodées un peu avant leur écran, puis libérées. */
internal val SH_ARTS = listOf(
    R.drawable.cs_mascot, R.drawable.cs_intro, R.drawable.cs_menu, R.drawable.cs_gameover, R.drawable.cs_victory,
    R.drawable.cs_stage1, R.drawable.cs_stage2, R.drawable.cs_stage3, R.drawable.cs_stage4, R.drawable.cs_stage5, R.drawable.cs_stage6,
    R.drawable.cs_win1, R.drawable.cs_win2, R.drawable.cs_win3, R.drawable.cs_win4, R.drawable.cs_win5, R.drawable.cs_win6
)
internal fun shArt(id: Int): Int = SH_ARTS.indexOf(id)
internal fun shStageArt(level: Int): Int = shArt(R.drawable.cs_stage1) + level.coerceIn(1, 6) - 1
internal fun shWinArt(level: Int): Int = shArt(R.drawable.cs_win1) + level.coerceIn(1, 6) - 1
internal val LocalShArts = androidx.compose.runtime.staticCompositionLocalOf<ArtList?> { null }

/** L'illustration n° [i] si elle est prête (sinon null, et elle apparaîtra en fondu). */
@Composable
internal fun shArtOrNull(i: Int): ImageBitmap? = LocalShArts.current?.getOrNull(i)

/** L'illustration n° [i], tout de suite : préparée d'avance, ou à défaut décodée sur place. */
@Composable
internal fun shArtNow(i: Int): ImageBitmap {
    val arts = LocalShArts.current
    val res = LocalContext.current.resources
    return remember(i) { arts?.getOrNull(i) ?: ImageBitmap.imageResource(res, SH_ARTS[i]) }
}

/** Décode [ids] en parallèle, hors du fil principal. */
private suspend fun decodeAll(ctx: android.content.Context, ids: Collection<Int>): Map<Int, ImageBitmap> = kotlinx.coroutines.coroutineScope {
    val res = ctx.resources
    ids.distinct().map { id -> async(ArtDecoder) { id to (decodeArt(res, id) ?: ImageBitmap.imageResource(res, id)) } }.awaitAll().toMap()
}

internal suspend fun loadShStage(ctx: android.content.Context, level: Int): ShStageArt {
    fun ids(prefix: String, maxN: Int) = (1..maxN).map { ctx.drawableId("$prefix${level}_$it") }.filter { it != 0 }
    val mid = ids("cs_mb_s", 8); val en = ids("cs_en_s", 16); val ds = ids("cs_ds_s", 6)
    val m = decodeAll(ctx, mid + en + ds)
    return ShStageArt(mid.map { m.getValue(it) }, en.map { m.getValue(it) }, ds.map { m.getValue(it) })
}

/** Sprites communs à tous les stages. */
internal suspend fun loadShSprites(ctx: android.content.Context, stageBg: ArtList): ShSprites {
    // projectiles ennemis (cs_proj_1..24), police des pièces (cs_pf_0..10), phases des boss (boss_s{n}_p2 / _p3) : ceux qui existent
    val proj = (1..24).map { ctx.drawableId("cs_proj_$it") }.filter { it != 0 }
    val font = (0..10).map { ctx.drawableId("cs_pf_$it") }.filter { it != 0 }
    val p2 = (1..5).map { ctx.drawableId("boss_s${it}_p2") }
    val p3 = (1..5).map { ctx.drawableId("boss_s${it}_p3") }
    val treasures = mapOf(1 to R.drawable.cs_tres1, 5 to R.drawable.cs_tres5, 10 to R.drawable.cs_tres10,
        20 to R.drawable.cs_tres20, 50 to R.drawable.cs_tres50, 100 to R.drawable.cs_tres100)
    val single = listOf(
        R.drawable.ship_red, R.drawable.ship_green, R.drawable.ship_blue, R.drawable.ship_bee, R.drawable.enemy_a, R.drawable.enemy_b,
        R.drawable.miniboss_s, R.drawable.boss_s1, R.drawable.boss_s2, R.drawable.boss_s3, R.drawable.boss_s4, R.drawable.boss_s5,
        R.drawable.cs_item_pu, R.drawable.cs_item_bh, R.drawable.cs_coin, R.drawable.cs_gem, R.drawable.cs_geant, R.drawable.cs_bomb,
        R.drawable.cs_putext, R.drawable.cs_fang, R.drawable.cs_mpu
    )
    val m = decodeAll(ctx, single + treasures.values + (proj + font + p2 + p3).filter { it != 0 })
    fun img(id: Int) = m.getValue(id)
    return ShSprites(
        img(R.drawable.ship_red), img(R.drawable.ship_green), img(R.drawable.ship_blue), img(R.drawable.ship_bee),
        img(R.drawable.enemy_a), img(R.drawable.enemy_b), img(R.drawable.miniboss_s),
        img(R.drawable.boss_s1), img(R.drawable.boss_s2), img(R.drawable.boss_s3), img(R.drawable.boss_s4), img(R.drawable.boss_s5),
        stageBg,
        itemPu = img(R.drawable.cs_item_pu), itemBh = img(R.drawable.cs_item_bh), coin = img(R.drawable.cs_coin), gem = img(R.drawable.cs_gem),
        treasures = treasures.mapValues { img(it.value) },
        itemGiant = img(R.drawable.cs_geant), itemBomb = img(R.drawable.cs_bomb), putext = img(R.drawable.cs_putext),
        fang = img(R.drawable.cs_fang), itemMega = img(R.drawable.cs_mpu),
        coinFont = font.map { img(it) }, projSprites = proj.map { img(it) },
        bossP2 = p2.map { m[it] }, bossP3 = p3.map { m[it] }
    )
}

internal fun playerDrawableRes(ship: ShShip): Int = when (ship) {
    ShShip.VULCAN -> R.drawable.ship_red
    ShShip.SPREAD -> R.drawable.ship_green
    ShShip.BEE -> R.drawable.ship_bee
    else -> R.drawable.ship_blue
}

internal fun playerImg(s: ShSprites, ship: ShShip): ImageBitmap = when (ship) {
    ShShip.VULCAN -> s.red
    ShShip.SPREAD -> s.green
    ShShip.BEE -> s.bee
    else -> s.blue
}

/** Dessine un sprite PNG (pixel net) centré, avec rotation 180° optionnelle et teinte. */
internal fun DrawScope.drawSpriteImg(img: ImageBitmap, cx: Float, cy: Float, dst: Float,
                                    rot180: Boolean, tint: Color?, flash: Boolean) {
    val half = dst / 2f
    val filter = when {
        flash -> ColorFilter.tint(Color.White, BlendMode.SrcAtop)
        tint != null -> ColorFilter.tint(tint, BlendMode.Modulate)
        else -> null
    }
    val body = {
        drawImage(
            image = img,
            srcOffset = IntOffset.Zero, srcSize = IntSize(img.width, img.height),
            dstOffset = IntOffset((cx - half).toInt(), (cy - half).toInt()),
            dstSize = IntSize(dst.toInt(), dst.toInt()),
            colorFilter = filter, filterQuality = FilterQuality.None
        )
    }
    if (rot180) rotate(180f, pivot = Offset(cx, cy)) { body() } else body()
}
