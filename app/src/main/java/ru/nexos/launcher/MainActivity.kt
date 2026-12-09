package ru.nexos.launcher

import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.round
import androidx.compose.ui.unit.toOffset
import androidx.compose.ui.unit.toIntSize
import androidx.compose.ui.unit.toIntRect
import androidx.compose.ui.unit.toRect
import androidx.compose.ui.unit.toDp
import androidx.compose.ui.unit.toPx
import androidx.compose.ui.unit.roundToInt
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.isUnspecified
import androidx.compose.ui.unit.takeOrElse
import androidx.compose.ui.unit.width
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.max
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.roundToPx
import androidx.compose.ui.unit.toIntSize
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.unit.toOffset
import androidx.compose.ui.unit.toRect
import androidx.compose.ui.unit.toIntRect
import androidx.compose.ui.unit.toDp
import androidx.compose.ui.unit.toSp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.roundToInt
import androidx.compose.ui.unit.toPx
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.TextUnitType
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.isUnspecified
import androidx.compose.ui.unit.takeOrElse
import androidx.compose.ui.unit.Unspecified
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.value
import androidx.compose.ui.unit.type
import androidx.compose.ui.unit.times
import androidx.compose.ui.unit.div
import androidx.compose.ui.unit.plus
import androidx.compose.ui.unit.minus
import androidx.compose.ui.unit.unaryMinus
import androidx.compose.ui.unit.round
import androidx.compose.ui.unit.toIntSize
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.unit.toOffset
import androidx.compose.ui.unit.toRect
import androidx.compose.ui.unit.toIntRect
import androidx.compose.ui.unit.toDp
import androidx.compose.ui.unit.toSp
import androidx.compose.ui.unit.toPx
import androidx.compose.ui.unit.roundToPx
import androidx.compose.ui.unit.roundToInt
import kotlinx.coroutines.delay
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

private data class LauncherApp(
    val label: String,
    val packageName: String,
    val icon: Bitmap
)

class MainActivity : ComponentActivity() {

    private val appsState = mutableStateOf<List<LauncherApp>>(emptyList())
    private val appOrder = mutableStateOf<List<String>>(emptyList())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        appOrder.value = getSharedPreferences("nexos_settings", MODE_PRIVATE)
            .getString("app_order", "")
            .orEmpty()
            .split("|")
            .filter { it.isNotBlank() }

        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)

        setContent {
            NexosTheme {
                NexosHome(
                    apps = appsState.value,
                    onLaunch = ::launchApp,
                    onReorder = ::saveAppOrder
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        loadApps()
    }

    private fun loadApps() {
        val launcherIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }

        val activities = if (Build.VERSION.SDK_INT >= 33) {
            packageManager.queryIntentActivities(
                launcherIntent,
                PackageManager.ResolveInfoFlags.of(0)
            )
        } else {
            @Suppress("DEPRECATION")
            packageManager.queryIntentActivities(launcherIntent, 0)
        }

        val savedPositions = appOrder.value.withIndex().associate { it.value to it.index }

        appsState.value = activities.mapNotNull { resolveInfo ->
            runCatching {
                val activityInfo = resolveInfo.activityInfo ?: return@mapNotNull null
                LauncherApp(
                    label = resolveInfo.loadLabel(packageManager).toString(),
                    packageName = activityInfo.packageName,
                    icon = drawableToBitmap(resolveInfo.loadIcon(packageManager))
                )
            }.getOrNull()
        }
            .distinctBy { it.packageName }
            .sortedWith(
                compareBy<LauncherApp> { savedPositions[it.packageName] ?: Int.MAX_VALUE }
                    .thenBy { it.label.lowercase(Locale.getDefault()) }
            )
    }

    private fun saveAppOrder(packages: List<String>) {
        appOrder.value = packages
        getSharedPreferences("nexos_settings", MODE_PRIVATE)
            .edit()
            .putString("app_order", packages.joinToString("|"))
            .apply()

        val positions = packages.withIndex().associate { it.value to it.index }
        appsState.value = appsState.value.sortedWith(
            compareBy<LauncherApp> { positions[it.packageName] ?: Int.MAX_VALUE }
                .thenBy { it.label.lowercase(Locale.getDefault()) }
        )
    }

    private fun drawableToBitmap(drawable: Drawable): Bitmap {
        val size = 144
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, size, size)
        drawable.draw(canvas)
        return bitmap
    }

    private fun launchApp(packageName: String) {
        val launchIntent = packageManager.getLaunchIntentForPackage(packageName)
        if (launchIntent != null) {
            runCatching { startActivity(launchIntent) }
        }
    }
}

@Composable
private fun NexosTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val scheme = if (dark) {
        darkColorScheme(
            primary = Color(0xFFC7CEFF),
            secondary = Color(0xFFB7C7FF),
            background = Color(0xFF080B14),
            surface = Color(0xFF202638),
            onBackground = Color.White,
            onSurface = Color.White
        )
    } else {
        lightColorScheme(
            primary = Color(0xFF5268B8),
            secondary = Color(0xFF7385C6),
            background = Color(0xFFEAF0FC),
            surface = Color.White,
            onBackground = Color(0xFF172033),
            onSurface = Color(0xFF172033)
        )
    }
    MaterialTheme(colorScheme = scheme, content = content)
}

@Composable
private fun NexosHome(
    apps: List<LauncherApp>,
    onLaunch: (String) -> Unit,
    onReorder: (List<String>) -> Unit
) {
    val dark = isSystemInDarkTheme()
    var search by remember { mutableStateOf("") }
    var now by remember { mutableStateOf(LocalDateTime.now()) }

    LaunchedEffect(Unit) {
        while (true) {
            now = LocalDateTime.now()
            delay(1000)
        }
    }

    val time = now.format(DateTimeFormatter.ofPattern("HH:mm"))
    val date = now.format(
        DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.getDefault())
    ).replaceFirstChar { it.titlecase(Locale.getDefault()) }

    val filteredApps = apps.filter {
        it.label.contains(search.trim(), ignoreCase = true)
    }

    val wallpaper = if (dark) {
        Brush.verticalGradient(
            listOf(Color(0xFF24365D), Color(0xFF111B32), Color(0xFF080B14))
        )
    } else {
        Brush.verticalGradient(
            listOf(Color(0xFFD8E6FF), Color(0xFFEAF0FC), Color(0xFFF7F8FC))
        )
    }

    Box(
        modifier = Modifier.fillMaxSize().background(wallpaper)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 20.dp)
        ) {
            Spacer(Modifier.height(18.dp))

            androidx.compose.material3.Text(
                text = time,
                fontSize = 66.sp,
                fontWeight = FontWeight.Light,
                color = MaterialTheme.colorScheme.onBackground
            )
            androidx.compose.material3.Text(
                text = date,
                fontSize = 16.sp,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.75f)
            )

            Spacer(Modifier.height(26.dp))
            SearchField(
                value = search,
                onValueChange = { search = it },
                dark = dark
            )
            Spacer(Modifier.height(22.dp))

            androidx.compose.material3.Text(
                text = if (search.isBlank()) "Приложения" else "Результаты",
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onBackground
            )
            if (search.isBlank()) {
                androidx.compose.material3.Text(
                    text = "Зажмите и перетащите значок, чтобы изменить порядок",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.58f),
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            Spacer(Modifier.height(12.dp))

            when {
                apps.isEmpty() -> {
                    Box(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }
                filteredApps.isEmpty() -> {
                    Box(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        androidx.compose.material3.Text(
                            "Ничего не найдено",
                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
                        )
                    }
                }
                else -> {
                    BoxWithConstraints(
                        modifier = Modifier.weight(1f).fillMaxWidth()
                    ) {
                        val cellWidth = maxWidth / 4
                        val cellHeight = 104.dp
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(4),
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(top = 8.dp, bottom = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            itemsIndexed(filteredApps, key = { _, app -> app.packageName }) { index, app ->
                                AppTile(
                                    app = app,
                                    dragEnabled = search.isBlank(),
                                    cellWidth = cellWidth,
                                    cellHeight = cellHeight,
                                    onClick = { onLaunch(app.packageName) },
                                    onMove = { from, to ->
                                        if (search.isBlank() && from != to &&
                                            from in apps.indices && to in apps.indices
                                        ) {
                                            val reordered = apps.toMutableList()
                                            val moved = reordered.removeAt(from)
                                            reordered.add(to.coerceIn(0, reordered.size), moved)
                                            onReorder(reordered.map { it.packageName })
                                        }
                                    },
                                    index = index,
                                    itemCount = filteredApps.size
                                )
                            }
                        }
                    }
                }
            }

            if (search.isBlank()) {
                GlassDock(
                    apps = apps.take(4),
                    dark = dark,
                    onLaunch = onLaunch
                )
                Spacer(Modifier.height(10.dp))
            }
        }
    }
}

@Composable
private fun SearchField(
    value: String,
    onValueChange: (String) -> Unit,
    dark: Boolean
) {
    val glass = if (dark) Color.White.copy(alpha = 0.13f)
    else Color.White.copy(alpha = 0.58f)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(glass)
            .border(1.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(18.dp))
            .padding(horizontal = 15.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        androidx.compose.material3.Text(
            text = "⌕",
            fontSize = 26.sp,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
        )
        Spacer(Modifier.width(10.dp))
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            modifier = Modifier.weight(1f),
            textStyle = androidx.compose.ui.text.TextStyle(
                fontSize = 16.sp,
                color = MaterialTheme.colorScheme.onBackground
            ),
            decorationBox = { inner ->
                Box {
                    if (value.isEmpty()) {
                        androidx.compose.material3.Text(
                            "Поиск приложений",
                            fontSize = 16.sp,
                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.48f)
                        )
                    }
                    inner()
                }
            }
        )
        if (value.isNotEmpty()) {
            androidx.compose.material3.Text(
                text = "×",
                fontSize = 23.sp,
                modifier = Modifier.clickable { onValueChange("") },
                color = MaterialTheme.colorScheme.onBackground
            )
        }
    }
}

@Composable
private fun AppTile(
    app: LauncherApp,
    dragEnabled: Boolean,
    cellWidth: Dp,
    cellHeight: Dp,
    onClick: () -> Unit,
    onMove: (Int, Int) -> Unit,
    index: Int,
    itemCount: Int
) {
    val density = LocalDensity.current
    var dragOffset by remember(app.packageName) { mutableStateOf(Offset.Zero) }
    var isDragging by remember(app.packageName) { mutableStateOf(false) }
    val cellWidthPx = with(density) { cellWidth.toPx() }
    val cellHeightPx = with(density) { cellHeight.toPx() }

    Column(
        modifier = Modifier
            .width(72.dp)
            .height(cellHeight)
            .graphicsLayer {
                translationX = dragOffset.x
                translationY = dragOffset.y
                scaleX = if (isDragging) 1.12f else 1f
                scaleY = if (isDragging) 1.12f else 1f
                alpha = if (isDragging) 0.82f else 1f
            }
            .pointerInput(dragEnabled, index, itemCount, cellWidthPx, cellHeightPx) {
                if (dragEnabled) {
                    detectDragGesturesAfterLongPress(
                        onDragStart = { isDragging = true },
                        onDragEnd = {
                            val columnShift = (dragOffset.x / cellWidthPx).roundToInt()
                            val rowShift = (dragOffset.y / cellHeightPx).roundToInt()
                            val columns = 4
                            val startRow = index / columns
                            val startColumn = index % columns
                            val targetRow = (startRow + rowShift).coerceAtLeast(0)
                            val targetColumn = (startColumn + columnShift).coerceIn(0, columns - 1)
                            val target = (targetRow * columns + targetColumn)
                                .coerceIn(0, itemCount - 1)
                            if (target != index) onMove(index, target)
                            dragOffset = Offset.Zero
                            isDragging = false
                        },
                        onDragCancel = {
                            dragOffset = Offset.Zero
                            isDragging = false
                        },
                        onDrag = { change, amount ->
                            change.consume()
                            dragOffset += amount
                        }
                    )
                }
            }
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Image(
            bitmap = app.icon.asImageBitmap(),
            contentDescription = app.label,
            modifier = Modifier.size(56.dp)
        )
        Spacer(Modifier.height(5.dp))
        androidx.compose.material3.Text(
            text = app.label,
            fontSize = 11.sp,
            lineHeight = 13.sp,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun GlassDock(
    apps: List<LauncherApp>,
    dark: Boolean,
    onLaunch: (String) -> Unit
) {
    val glass = if (dark) Color.White.copy(alpha = 0.16f)
    else Color.White.copy(alpha = 0.52f)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(82.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(glass)
            .border(1.dp, Color.White.copy(alpha = 0.30f), RoundedCornerShape(28.dp))
            .padding(horizontal = 10.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        apps.forEach { app ->
            Image(
                bitmap = app.icon.asImageBitmap(),
                contentDescription = app.label,
                modifier = Modifier
                    .size(49.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .clickable { onLaunch(app.packageName) }
            )
        }
        if (apps.isEmpty()) {
            androidx.compose.material3.Text(
                "NEXOS",
                color = MaterialTheme.colorScheme.onBackground,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
