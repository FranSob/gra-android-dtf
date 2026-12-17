package org.decodethefuture.osada.game.ui

import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.delay
import org.decodethefuture.osada.game.GameController
import org.decodethefuture.osada.game.ToastKind
import org.decodethefuture.osada.game.state.BuildingType
import org.decodethefuture.osada.game.state.Category
import org.decodethefuture.osada.game.state.Cost
import org.decodethefuture.osada.game.state.Placed
import org.decodethefuture.osada.game.state.Resource
import org.decodethefuture.osada.game.state.towerRadius
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
private fun T(
    text: String,
    size: TextUnit,
    color: Color = Ui.Text,
    weight: FontWeight = FontWeight.Bold,
    modifier: Modifier = Modifier,
    align: TextAlign = TextAlign.Start,
    maxLines: Int = Int.MAX_VALUE,
) {
    BasicText(
        text,
        modifier,
        style = TextStyle(color = color, fontSize = size, fontWeight = weight, fontFamily = Ui.Manrope, textAlign = align, lineHeight = size * 1.2f),
        maxLines = maxLines,
    )
}

/** AnimatedVisibility outside any Row/Column scope. */
@Composable
private fun Fade(
    visible: Boolean,
    enter: androidx.compose.animation.EnterTransition,
    exit: androidx.compose.animation.ExitTransition,
    content: @Composable androidx.compose.animation.AnimatedVisibilityScope.() -> Unit,
) = AnimatedVisibility(visible = visible, enter = enter, exit = exit, content = content)

private fun Modifier.tap(onClick: () -> Unit) = clickable(interactionSource = null, indication = null, onClick = onClick)

@Composable
fun GameScreen(controller: GameController) {
    val state = controller.state
    var expanded by rememberSaveable { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    val bumps = remember { Array(4) { mutableIntStateOf(0) } }

    // Production ticks along in real time.
    LaunchedEffect(Unit) {
        var last = SystemClock.elapsedRealtime()
        var sinceSave = 0.0
        while (true) {
            delay(250)
            val now = SystemClock.elapsedRealtime()
            val dt = (now - last) / 1000.0
            last = now
            val g = state.tick(dt)
            if (g.points > 0) bumps[0].intValue++
            if (g.wood > 0) bumps[1].intValue++
            if (g.stone > 0) bumps[2].intValue++
            if (g.crystal > 0) bumps[3].intValue++
            sinceSave += dt
            if (sinceSave > 10) { sinceSave = 0.0; state.save() }
        }
    }

    Box(Modifier.fillMaxSize()) {
        AndroidView(factory = { controller.createView(it) }, modifier = Modifier.fillMaxSize())

        // Taps pick a spot or a building; drags turn the camera; pinches zoom.
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures(onTap = { o ->
                        if (expanded) expanded = false
                        menuOpen = false
                        controller.tap(o.x / size.width, o.y / size.height)
                    })
                }
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        controller.renderer.rotateBy(-pan.x * 0.006f)
                        controller.renderer.zoomBy(zoom)
                    }
                },
        )

        Column(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            TopBar(controller, bumps.map { it.intValue }, onAvatar = { menuOpen = !menuOpen })
            Spacer(Modifier.height(10.dp))
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                val placing = controller.placing
                when {
                    placing != null -> PlacingHint(placing)
                    else -> {
                        Fade(
                            visible = !expanded,
                            enter = fadeIn(tween(160)) + scaleIn(initialScale = 0.9f),
                            exit = fadeOut(tween(100)),
                        ) {
                            BuildToggle { expanded = true; menuOpen = false; controller.selected = null }
                        }
                        Fade(
                            visible = expanded,
                            enter = fadeIn(tween(180)) + expandVertically(expandFrom = Alignment.Top),
                            exit = fadeOut(tween(140)) + shrinkVertically(shrinkTowards = Alignment.Top),
                        ) {
                            BuildPanel(controller, onClose = { expanded = false }, onPlace = { expanded = false })
                        }
                    }
                }
                if (menuOpen) GameMenu(controller, onClose = { menuOpen = false })
            }
            Spacer(Modifier.height(8.dp))
            ToastView(controller)
        }

        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(start = 14.dp, end = 14.dp, bottom = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val placing = controller.placing
            val sel = controller.selected
            AnimatedVisibility(placing != null, enter = fadeIn() + slideInVertically { it / 2 }, exit = fadeOut()) {
                PlacementButtons(controller)
            }
            AnimatedVisibility(placing == null && sel != null, enter = fadeIn() + slideInVertically { it / 2 }, exit = fadeOut()) {
                sel?.let { BuildingInfo(controller, it) }
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
                Joystick("Ruch", listOf(Ui.LavenderLight, Ui.Lavender, Ui.LavenderDeep), cameraRing = false) { x, y ->
                    controller.renderer.moveX = x; controller.renderer.moveY = y
                }
                Joystick("Kamera", listOf(Color(0xFF8FF5E3), Ui.Teal, Ui.TealDeep), cameraRing = true) { x, y ->
                    controller.renderer.camX = x; controller.renderer.camY = y
                }
            }
        }
    }
}

// ==================================================================== top bar

@Composable
private fun TopBar(controller: GameController, bumps: List<Int>, onAvatar: () -> Unit) {
    val s = controller.state
    Row(
        Modifier
            .fillMaxWidth()
            .shadow(10.dp, RoundedCornerShape(18.dp))
            .clip(RoundedCornerShape(18.dp))
            .background(Ui.Panel)
            .border(1.dp, Ui.Line, RoundedCornerShape(18.dp))
            .padding(horizontal = 8.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .clip(RoundedCornerShape(10.dp))
                .pointerInput(Unit) { detectTapGestures(onTap = { onAvatar() }, onLongPress = { controller.cheat() }) },
        ) { Avatar(40.dp) }
        Spacer(Modifier.width(10.dp))
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                FootstepsIcon(20.dp)
                Spacer(Modifier.width(4.dp))
                Bumping(bumps[0]) { T("${s.points}", 22.sp, weight = FontWeight.ExtraBold) }
                Spacer(Modifier.width(4.dp))
                T("pkt", 12.sp, Ui.TextDim, FontWeight.SemiBold, Modifier.padding(top = 5.dp))
            }
            Spacer(Modifier.height(3.dp))
            Box(Modifier.width(78.dp).height(5.dp).clip(CircleShape).background(Color(0xFF33374C))) {
                Box(
                    Modifier
                        .fillMaxWidth(s.pointProgress.coerceIn(0.02f, 1f))
                        .height(5.dp)
                        .clip(CircleShape)
                        .background(Brush.horizontalGradient(listOf(Ui.LavenderDeep, Ui.LavenderLight))),
                )
            }
        }
        Spacer(Modifier.weight(1f))
        ResourcePill(Resource.WOOD, s.wood, bumps[1])
        Spacer(Modifier.width(6.dp))
        ResourcePill(Resource.STONE, s.stone, bumps[2])
        Spacer(Modifier.width(6.dp))
        ResourcePill(Resource.CRYSTAL, s.crystal, bumps[3])
    }
}

/** Gives its content a little hop whenever [key] changes. */
@Composable
private fun Bumping(key: Int, content: @Composable () -> Unit) {
    val scale = remember { Animatable(1f) }
    LaunchedEffect(key) {
        if (key == 0) return@LaunchedEffect
        scale.snapTo(1.28f)
        scale.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMediumLow))
    }
    Box(Modifier.scale(scale.value)) { content() }
}

@Composable
private fun ResourcePill(r: Resource, value: Int, bump: Int) {
    Row(
        Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF23273A))
            .border(1.dp, Ui.Line, RoundedCornerShape(12.dp))
            .padding(start = 6.dp, end = 9.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Bumping(bump) { ResourceIcon(r, 20.dp) }
        Spacer(Modifier.width(4.dp))
        T("$value", 14.sp, weight = FontWeight.ExtraBold)
    }
}

@Composable
private fun GameMenu(controller: GameController, onClose: () -> Unit) {
    var confirmReset by remember { mutableStateOf(false) }
    Column(
        Modifier
            .fillMaxWidth()
            .shadow(14.dp, RoundedCornerShape(18.dp))
            .clip(RoundedCornerShape(18.dp))
            .background(Ui.PanelSolid)
            .border(1.dp, Ui.Line, RoundedCornerShape(18.dp))
            .padding(14.dp),
    ) {
        T("Osada", 18.sp, weight = FontWeight.ExtraBold)
        Spacer(Modifier.height(2.dp))
        T("Wersja testowa. Postęp zapisuje się na tym telefonie.", 12.sp, Ui.TextDim, FontWeight.Medium)
        Spacer(Modifier.height(12.dp))
        MenuButton("Dodaj surowce do testów", Ui.Lavender, Ui.Ink) { controller.cheat(); onClose() }
        Spacer(Modifier.height(8.dp))
        if (!confirmReset) {
            MenuButton("Zacznij od nowa", Ui.Chip, Ui.Text) { confirmReset = true }
        } else {
            MenuButton("Na pewno? Dotknij, żeby skasować osadę", Ui.Danger, Ui.Ink) { controller.resetGame(); onClose() }
        }
        Spacer(Modifier.height(8.dp))
        MenuButton("Zamknij", Ui.Chip, Ui.Text, onClose)
    }
}

@Composable
private fun MenuButton(text: String, bg: Color, fg: Color, onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(bg).tap(onClick).padding(vertical = 11.dp),
        contentAlignment = Alignment.Center,
    ) { T(text, 14.sp, fg, FontWeight.ExtraBold) }
}

// ==================================================================== build menu

@Composable
private fun BuildToggle(onClick: () -> Unit) {
    Row(
        Modifier
            .shadow(12.dp, CircleShape, ambientColor = Ui.Lavender, spotColor = Ui.LavenderDeep)
            .clip(CircleShape)
            .background(Brush.verticalGradient(listOf(Color(0xFFA9A7FF), Ui.Lavender)))
            .border(1.dp, Color(0x55FFFFFF), CircleShape)
            .tap(onClick)
            .padding(start = 18.dp, end = 14.dp, top = 9.dp, bottom = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HammerIcon(18.dp, Ui.Ink)
        Spacer(Modifier.width(7.dp))
        T("Buduj", 16.sp, Ui.Ink, FontWeight.ExtraBold)
        Spacer(Modifier.width(6.dp))
        Chevron(16.dp, Ui.Ink, up = false)
    }
}

@Composable
private fun BuildPanel(controller: GameController, onClose: () -> Unit, onPlace: () -> Unit) {
    var category by rememberSaveable { mutableStateOf(Category.ALL) }
    BoxWithConstraints {
        val maxH = maxHeight
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = maxH * 0.62f)
                .shadow(16.dp, RoundedCornerShape(20.dp))
                .clip(RoundedCornerShape(20.dp))
                .background(Ui.Panel)
                .border(1.dp, Ui.Line, RoundedCornerShape(20.dp))
                .padding(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                HammerIcon(20.dp, Ui.LavenderLight)
                Spacer(Modifier.width(8.dp))
                T("Buduj", 20.sp, weight = FontWeight.ExtraBold)
                Spacer(Modifier.weight(1f))
                Row(
                    Modifier.clip(RoundedCornerShape(12.dp)).background(Ui.Chip).border(1.dp, Ui.Line, RoundedCornerShape(12.dp))
                        .tap(onClose).padding(start = 12.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    T("Zwiń", 13.sp, weight = FontWeight.Bold)
                    Spacer(Modifier.width(3.dp))
                    Chevron(14.dp, Ui.Text, up = true)
                }
            }
            Spacer(Modifier.height(4.dp))
            T("Wydaj punkty ruchu i surowce na budynki osady.", 12.sp, Ui.TextDim, FontWeight.Medium)
            Spacer(Modifier.height(10.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (c in listOf(Category.ALL, Category.RESOURCES, Category.SCIENCE, Category.DISCOVERY)) {
                    val on = c == category
                    Box(
                        Modifier.clip(RoundedCornerShape(14.dp))
                            .background(if (on) Ui.Lavender else Ui.Chip)
                            .tap { category = c }
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                    ) { T(c.label, 12.sp, if (on) Ui.Ink else Color(0xFFC9CDDD), FontWeight.ExtraBold) }
                }
            }
            Spacer(Modifier.height(10.dp))
            val types = BuildingType.entries.filter { it.inMenu && (category == Category.ALL || it.category == category) }
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (row in types.chunked(3)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (t in row) Box(Modifier.weight(1f)) { BuildingCard(controller, t, onPlace) }
                        repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun BuildingCard(controller: GameController, type: BuildingType, onPlace: () -> Unit) {
    val s = controller.state
    val level = s.level(type)
    val cost = s.nextCost(type)
    val affordable = cost != null && s.canAfford(cost)
    val shake = remember { Animatable(0f) }
    var shakeKey by remember { mutableIntStateOf(0) }
    LaunchedEffect(shakeKey) {
        if (shakeKey == 0) return@LaunchedEffect
        for (x in listOf(8f, -7f, 5f, -3f, 0f)) shake.animateTo(x, tween(45))
    }
    val shape = RoundedCornerShape(14.dp)
    Column(
        Modifier
            .graphicsLayer { translationX = shake.value }
            .clip(shape)
            .background(Ui.Card)
            .border(if (affordable) 1.5.dp else 1.dp, if (affordable) Ui.Lavender else Color(0x14FFFFFF), shape)
            .tap {
                when {
                    cost == null -> controller.toast("${type.title} ma już najwyższy poziom")
                    !affordable -> { shakeKey++; controller.toast(controller.missingText(type) ?: "", ToastKind.WARN) }
                    level == 0 -> { onPlace(); controller.startPlacing(type) }
                    else -> controller.upgrade(type)
                }
            }
            .padding(6.dp),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1.35f)
                .clip(RoundedCornerShape(10.dp))
                .background(
                    if (affordable || cost == null) Brush.verticalGradient(listOf(Color(0xFF86C760), Color(0xFF5E9E45)))
                    else Brush.verticalGradient(listOf(Color(0xFF9DA2AC), Color(0xFF747984))),
                ),
            contentAlignment = Alignment.Center,
        ) {
            GridLines(if (affordable || cost == null) Color(0x22000000) else Color(0x1A000000))
            controller.thumbs[type]?.let {
                Image(
                    it, type.title, Modifier.fillMaxSize().padding(2.dp), contentScale = ContentScale.Fit,
                    colorFilter = if (affordable || cost == null) null else ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0.15f) }),
                )
            }
            if (level > 0) {
                Box(
                    Modifier.align(Alignment.TopStart).padding(4.dp).clip(RoundedCornerShape(6.dp))
                        .background(Color(0xCC1A1D2B)).padding(horizontal = 5.dp, vertical = 1.dp),
                ) { T("poz. $level", 9.sp, Ui.Text, FontWeight.ExtraBold) }
            }
        }
        Spacer(Modifier.height(6.dp))
        T(type.title, 14.sp, if (affordable || cost == null) Ui.Text else Ui.TextDim, FontWeight.ExtraBold, maxLines = 1)
        Spacer(Modifier.height(3.dp))
        if (cost != null) CostRow(cost, s.missing(cost).map { it.first }.toSet())
        Spacer(Modifier.height(5.dp))
        val (status, color) = when {
            cost == null -> "Najwyższy poziom" to Ui.TextDim
            !affordable -> (controller.missingText(type) ?: "") to Ui.Warn
            level == 0 -> "Dotknij, żeby postawić" to Ui.Good
            else -> "Ulepsz do poz. ${level + 1}" to Ui.Warn
        }
        T(status, 10.sp, color, FontWeight.Bold)
    }
}

@Composable
private fun GridLines(color: Color) {
    Canvas(Modifier.fillMaxSize()) {
        // An isometric grid, like the meadow under the buildings.
        val step = size.width / 6f
        var k = -size.height * 2
        while (k < size.width + size.height * 2) {
            drawLine(color, Offset(k, 0f), Offset(k + size.height * 1.4f, size.height), 1f)
            drawLine(color, Offset(k, size.height), Offset(k + size.height * 1.4f, 0f), 1f)
            k += step
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CostRow(cost: Cost, short: Set<Resource>) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        for ((r, n) in listOf(Resource.POINTS to cost.points, Resource.WOOD to cost.wood, Resource.STONE to cost.stone, Resource.CRYSTAL to cost.crystal)) {
            if (n == 0) continue
            Row(verticalAlignment = Alignment.CenterVertically) {
                ResourceIcon(r, 13.dp)
                Spacer(Modifier.width(2.dp))
                T("$n", 11.sp, if (r in short) Ui.Warn else Ui.Text, FontWeight.ExtraBold)
            }
        }
    }
}

// ==================================================================== placing

@Composable
private fun PlacingHint(type: BuildingType) {
    Row(
        Modifier
            .shadow(10.dp, CircleShape)
            .clip(CircleShape)
            .background(Ui.Panel)
            .border(1.dp, Ui.Line, CircleShape)
            .padding(horizontal = 16.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HammerIcon(16.dp, Ui.LavenderLight)
        Spacer(Modifier.width(8.dp))
        T("Stawiasz: ${type.title}", 14.sp, weight = FontWeight.ExtraBold)
        Spacer(Modifier.width(8.dp))
        T("dotknij mapy, żeby przesunąć", 12.sp, Ui.TextDim, FontWeight.SemiBold)
    }
}

@Composable
private fun PlacementButtons(controller: GameController) {
    val valid = controller.placeValid
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        if (controller.placing == BuildingType.TOWER) {
            T("Zielone chmury rozwieją się po zbudowaniu wieży", 12.sp, Ui.Text, FontWeight.Bold,
                Modifier.clip(CircleShape).background(Color(0xCC1A1D2B)).padding(horizontal = 12.dp, vertical = 5.dp))
            Spacer(Modifier.height(8.dp))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                Modifier.shadow(8.dp, CircleShape).clip(CircleShape).background(Ui.PanelSolid).border(1.dp, Ui.Line, CircleShape)
                    .tap { controller.cancelPlacing() }.padding(horizontal = 22.dp, vertical = 12.dp),
            ) { T("Anuluj", 15.sp, weight = FontWeight.ExtraBold) }
            Box(
                Modifier.shadow(8.dp, CircleShape).clip(CircleShape)
                    .background(if (valid) Brush.verticalGradient(listOf(Color(0xFF7EEBC0), Ui.Good)) else Brush.verticalGradient(listOf(Color(0xFF555A6E), Color(0xFF454A5C))))
                    .tap { controller.confirmPlacing() }.padding(horizontal = 26.dp, vertical = 12.dp),
            ) { T(if (valid) "Postaw tutaj" else "Zajęte miejsce", 15.sp, if (valid) Ui.Ink else Ui.TextDim, FontWeight.ExtraBold) }
        }
    }
}

// ==================================================================== a tapped building

@Composable
private fun BuildingInfo(controller: GameController, b: Placed) {
    val s = controller.state
    val pl = Locale.forLanguageTag("pl")
    fun f(v: Double) = String.format(pl, "%.1f", v)
    val what = when (b.type) {
        BuildingType.SAWMILL -> "Drewno: +${f(s.woodPerMinute)} na minutę"
        BuildingType.QUARRY -> "Kamień: +${f(s.stonePerMinute)} na minutę"
        BuildingType.LIBRARY -> "Kryształy: +${f(s.crystalPerMinute)} na minutę"
        BuildingType.WORKSHOP -> "Cała produkcja +${20 * b.level}%"
        BuildingType.HUT -> "Punkty ruchu: +${f(s.pointsPerMinute)} na minutę"
        BuildingType.TOWER -> "Widzi na ${towerRadius(b.level).toInt()} pól wokół"
        BuildingType.TOWN_HALL -> "Drewno +${f(s.woodPerMinute)}, kamień +${f(s.stonePerMinute)} na minutę (razem)"
    }
    val cost = s.nextCost(b.type)
    Column(
        Modifier
            .fillMaxWidth()
            .shadow(12.dp, RoundedCornerShape(18.dp))
            .clip(RoundedCornerShape(18.dp))
            .background(Ui.Panel)
            .border(1.dp, Ui.Line, RoundedCornerShape(18.dp))
            .padding(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(54.dp, 42.dp).clip(RoundedCornerShape(10.dp))
                    .background(Brush.verticalGradient(listOf(Color(0xFF86C760), Color(0xFF5E9E45)))),
            ) {
                controller.thumbs[b.type]?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                T("${b.type.title} · poz. ${b.level}", 16.sp, weight = FontWeight.ExtraBold)
                T(b.type.blurb, 12.sp, Ui.TextDim, FontWeight.Medium)
            }
            Box(Modifier.clip(CircleShape).background(Ui.Chip).tap { controller.selected = null }.padding(8.dp)) {
                Canvas(Modifier.size(12.dp)) {
                    drawLine(Ui.Text, Offset(0f, 0f), Offset(size.width, size.height), 4f, StrokeCap.Round)
                    drawLine(Ui.Text, Offset(size.width, 0f), Offset(0f, size.height), 4f, StrokeCap.Round)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        T(what, 13.sp, Ui.Good, FontWeight.Bold)
        if (cost != null && b.type.inMenu) {
            Spacer(Modifier.height(10.dp))
            val ok = s.canAfford(cost)
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                    .background(if (ok) Ui.Lavender else Ui.Chip)
                    .tap { controller.upgrade(b.type) }
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                T("Ulepsz do poz. ${b.level + 1}", 14.sp, if (ok) Ui.Ink else Ui.TextDim, FontWeight.ExtraBold)
                Spacer(Modifier.weight(1f))
                Row(Modifier.clip(RoundedCornerShape(8.dp)).background(Color(0xCC1A1D2B)).padding(horizontal = 6.dp, vertical = 3.dp)) {
                    CostRow(cost, s.missing(cost).map { it.first }.toSet())
                }
            }
        }
    }
}

// ==================================================================== toasts

@Composable
private fun ToastView(controller: GameController) {
    val t = controller.toast
    LaunchedEffect(t?.id) {
        val id = t?.id ?: return@LaunchedEffect
        delay(2300)
        controller.clearToast(id)
    }
    AnimatedVisibility(
        visible = t != null,
        enter = fadeIn() + slideInVertically { -it / 2 },
        exit = fadeOut() + slideOutVertically { -it / 2 },
    ) {
        val last = remember { mutableStateOf(t) }
        if (t != null) last.value = t
        val shown = last.value ?: return@AnimatedVisibility
        val accent = when (shown.kind) {
            ToastKind.GOOD -> Ui.Good
            ToastKind.WARN -> Ui.Warn
            ToastKind.INFO -> Ui.LavenderLight
        }
        Row(
            Modifier.shadow(10.dp, CircleShape).clip(CircleShape).background(Ui.PanelSolid)
                .border(1.dp, accent.copy(alpha = 0.5f), CircleShape)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(accent))
            Spacer(Modifier.width(8.dp))
            T(shown.text, 13.sp, Ui.Text, FontWeight.Bold)
        }
    }
}

// ==================================================================== joysticks

@Composable
private fun Joystick(label: String, knobColors: List<Color>, cameraRing: Boolean, onMove: (Float, Float) -> Unit) {
    var knob by remember { mutableStateOf(Offset.Zero) }
    var active by remember { mutableStateOf(false) }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .size(128.dp)
                .pointerInput(Unit) {
                    val radius = size.width * 0.3f
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val c = Offset(size.width / 2f, size.height / 2f)
                        fun update(p: Offset) {
                            var d = p - c
                            val len = d.getDistance()
                            if (len > radius) d *= radius / len
                            knob = d
                            onMove(d.x / radius, -d.y / radius)
                        }
                        active = true
                        update(down.position)
                        down.consume()
                        while (true) {
                            val ev = awaitPointerEvent()
                            val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                            if (!ch.pressed) break
                            update(ch.position)
                            ch.consume()
                        }
                        active = false
                        knob = Offset.Zero
                        onMove(0f, 0f)
                    }
                },
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val c = center
                val r = size.minDimension / 2f
                drawCircle(Color(0x55000000), r * 0.98f, c + Offset(0f, r * 0.04f))
                drawCircle(Brush.verticalGradient(listOf(Color(0xF0262A3C), Color(0xF0141724))), r * 0.95f, c)
                drawCircle(Color(0x26FFFFFF), r * 0.95f, c, style = Stroke(r * 0.02f))
                drawCircle(Color(0x1FFFFFFF), r * 0.62f, c, style = Stroke(r * 0.025f))
                if (cameraRing) {
                    // Turning arrows around the ring.
                    val ar = r * 0.8f
                    val col = Color(0x8CFFFFFF)
                    for (side in listOf(0f, 180f)) {
                        drawArc(col, side + 205f, 50f, false, topLeft = c - Offset(ar, ar), size = Size(ar * 2, ar * 2), style = Stroke(r * 0.05f, cap = StrokeCap.Round))
                        val a = Math.toRadians((side + 255.0)).toFloat()
                        val tip = c + Offset(cos(a) * ar, sin(a) * ar)
                        val tangent = Offset(-sin(a), cos(a))
                        val normal = Offset(cos(a), sin(a))
                        val p = Path().apply {
                            moveTo(tip.x + tangent.x * r * 0.12f, tip.y + tangent.y * r * 0.12f)
                            lineTo(tip.x + normal.x * r * 0.08f, tip.y + normal.y * r * 0.08f)
                            lineTo(tip.x - normal.x * r * 0.08f, tip.y - normal.y * r * 0.08f)
                            close()
                        }
                        drawPath(p, col)
                    }
                    for (a in listOf(0.0, PI)) {
                        val dir = Offset(cos(a).toFloat(), sin(a).toFloat())
                        val tip = c + dir * (r * 0.9f)
                        val back = c + dir * (r * 0.78f)
                        val perp = Offset(-dir.y, dir.x) * (r * 0.07f)
                        drawPath(Path().apply { moveTo(tip.x, tip.y); lineTo(back.x + perp.x, back.y + perp.y); lineTo(back.x - perp.x, back.y - perp.y); close() }, Color(0x59FFFFFF))
                    }
                }
                val k = c + knob
                val kr = r * (if (active) 0.4f else 0.38f)
                drawCircle(Color(0x66000000), kr, k + Offset(0f, kr * 0.16f))
                drawCircle(Brush.radialGradient(knobColors, center = k - Offset(kr * 0.35f, kr * 0.45f), radius = kr * 1.5f), kr, k)
                drawCircle(Color(0x59FFFFFF), kr * 0.36f, k - Offset(kr * 0.3f, kr * 0.38f))
                drawCircle(Color(0x33FFFFFF), kr, k, style = Stroke(kr * 0.06f))
            }
        }
        Spacer(Modifier.height(4.dp))
        T(
            label, 12.sp, Ui.Text, FontWeight.ExtraBold,
            Modifier.clip(CircleShape).background(Color(0xE61A1D2B)).padding(horizontal = 12.dp, vertical = 4.dp),
        )
    }
}
