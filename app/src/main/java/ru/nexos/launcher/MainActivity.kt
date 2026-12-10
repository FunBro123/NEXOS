package ru.nexos.launcher

import android.content.Intent
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.foundation.lazy.LazyRow
import androidx.activity.result.contract.ActivityResultContracts
import android.view.ViewGroup
import android.content.ComponentName
import android.appwidget.AppWidgetProviderInfo
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetHost
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

private data class LauncherApp(val label: String, val packageName: String, val icon: Bitmap)
private data class HomeFolder(val id: String, val title: String, val packages: List<String>)

class MainActivity : ComponentActivity() {
    private val appsState = mutableStateOf<List<LauncherApp>>(emptyList())
    private val widgetIdsState = mutableStateOf<List<Int>>(emptyList())
    private val prefs by lazy { getSharedPreferences("nexos_settings", MODE_PRIVATE) }
    private val appWidgetHost by lazy { AppWidgetHost(this, 1024) }
    private var pendingWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID
    private val widgetPicker = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val returnedId = result.data?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, pendingWidgetId)
            ?: pendingWidgetId
        if (result.resultCode == RESULT_OK && returnedId != AppWidgetManager.INVALID_APPWIDGET_ID) {
            val ids = (widgetIdsState.value + returnedId).distinct()
            widgetIdsState.value = ids
            prefs.edit().putStringSet("android_widget_ids", ids.map { it.toString() }.toSet()).apply()
        } else if (pendingWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
            appWidgetHost.deleteAppWidgetId(pendingWidgetId)
        }
        pendingWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)
        setContent {
            NexosTheme {
                NexosHome(
                    apps = appsState.value,
                    prefs = prefs,
                    widgetHost = appWidgetHost,
                    widgetIds = widgetIdsState.value,
                    onAddWidget = ::pickWidget,
                    onRemoveWidget = ::removeWidget,
                    onLaunch = ::launchApp,
                    onSettings = { openSettings(it) }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        loadApps()
    }

    private fun loadApps() {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val activities = if (Build.VERSION.SDK_INT >= 33) {
            packageManager.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            packageManager.queryIntentActivities(intent, 0)
        }
        appsState.value = activities.mapNotNull { info ->
            runCatching {
                val ai = info.activityInfo ?: return@mapNotNull null
                LauncherApp(info.loadLabel(packageManager).toString(), ai.packageName,
                    drawableToBitmap(info.loadIcon(packageManager)))
            }.getOrNull()
        }.distinctBy { it.packageName }.sortedBy { it.label.lowercase(Locale.getDefault()) }
    }

    private fun drawableToBitmap(drawable: Drawable): Bitmap {
        val bitmap = Bitmap.createBitmap(144, 144, Bitmap.Config.ARGB_8888)
        drawable.setBounds(0, 0, 144, 144)
        drawable.draw(Canvas(bitmap))
        return bitmap
    }

    private fun launchApp(packageName: String) {
        packageManager.getLaunchIntentForPackage(packageName)?.let { runCatching { startActivity(it) } }
    }

    private fun openSettings(kind: String) {
        val action = when (kind) {
            "wifi" -> Settings.ACTION_WIFI_SETTINGS
            "bluetooth" -> Settings.ACTION_BLUETOOTH_SETTINGS
            "display" -> Settings.ACTION_DISPLAY_SETTINGS
            "sound" -> Settings.ACTION_SOUND_SETTINGS
            "all" -> Settings.ACTION_SETTINGS
            else -> Settings.ACTION_SETTINGS
        }
        runCatching { startActivity(Intent(action)) }
    }
}

@Composable
private fun NexosTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val scheme = if (dark) darkColorScheme(
        primary = Color(0xFFC7CEFF), secondary = Color(0xFFB7C7FF),
        background = Color(0xFF080B14), surface = Color(0xFF202638),
        onBackground = Color.White, onSurface = Color.White
    ) else lightColorScheme(
        primary = Color(0xFF5268B8), secondary = Color(0xFF7385C6),
        background = Color(0xFFEAF0FC), surface = Color.White,
        onBackground = Color(0xFF172033), onSurface = Color(0xFF172033)
    )
    MaterialTheme(colorScheme = scheme, content = content)
}

@Composable
private fun NexosHome(
    apps: List<LauncherApp>,
    prefs: android.content.SharedPreferences,
    widgetHost: AppWidgetHost,
    widgetIds: List<Int>,
    onAddWidget: () -> Unit,
    onRemoveWidget: (Int) -> Unit,
    onLaunch: (String) -> Unit,
    onSettings: (String) -> Unit
) {
    val dark = isSystemInDarkTheme()
    var search by remember { mutableStateOf("") }
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    var controlOpen by remember { mutableStateOf(false) }
    var settingsOpen by remember { mutableStateOf(false) }
    var wallpaperIndex by remember { mutableIntStateOf(prefs.getInt("wallpaper", 0)) }
    var pageEditor by remember { mutableStateOf(false) }
    var dockEditor by remember { mutableStateOf(false) }
    var folderEditor by remember { mutableStateOf(false) }
    var folderOpen by remember { mutableStateOf<HomeFolder?>(null) }
    var folderEdit by remember { mutableStateOf<HomeFolder?>(null) }
    var editingFolderPackages by remember { mutableStateOf<Set<String>>(emptySet()) }
    var editingFolderName by remember { mutableStateOf("") }
    var selectedForFolder by remember { mutableStateOf<Set<String>>(emptySet()) }
    var folderName by remember { mutableStateOf("Новая папка") }
    var showWidgets by remember { mutableStateOf(prefs.getBoolean("widgets", true)) }
    var dockPackages by remember { mutableStateOf(prefs.getString("dock", "")!!.split("|").filter { it.isNotBlank() }) }
    var folders by remember { mutableStateOf(readFolders(prefs)) }
    var pageAssignments by remember { mutableStateOf(readPages(prefs)) }
    var appOrder by remember { mutableStateOf(prefs.getString("app_order", "")!!.split("|").filter { it.isNotBlank() }) }
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { 3 })
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        while (true) { now = LocalDateTime.now(); delay(1000) }
    }

    val time = now.format(DateTimeFormatter.ofPattern("HH:mm"))
    val date = now.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.getDefault()))
        .replaceFirstChar { it.titlecase(Locale.getDefault()) }
    val hiddenPackages = folders.flatMap { it.packages }.toSet()
    val orderMap = appOrder.withIndex().associate { it.value to it.index }
    val visibleApps = apps.filter { it.packageName !in hiddenPackages }.sortedWith(compareBy<LauncherApp> { orderMap[it.packageName] ?: Int.MAX_VALUE }.thenBy { it.label.lowercase() })
    val filteredApps = visibleApps.filter { it.label.contains(search.trim(), true) }
    val pageApps = filteredApps.filter { (pageAssignments[it.packageName] ?: 0) == pagerState.currentPage }
    val wallpaperColors = when (wallpaperIndex) {
        1 -> if (dark) listOf(Color(0xFF38245D), Color(0xFF17112F), Color(0xFF090713)) else listOf(Color(0xFFE8D9FF), Color(0xFFF2EAFE), Color(0xFFFBF8FF))
        2 -> if (dark) listOf(Color(0xFF164B4B), Color(0xFF102C35), Color(0xFF07151D)) else listOf(Color(0xFFD4F5EB), Color(0xFFE8F8F3), Color(0xFFF7FFFC))
        3 -> if (dark) listOf(Color(0xFF59302A), Color(0xFF301C25), Color(0xFF120D17)) else listOf(Color(0xFFFFE0D5), Color(0xFFFFF0E9), Color(0xFFFFFAF7))
        else -> if (dark) listOf(Color(0xFF24365D), Color(0xFF111B32), Color(0xFF080B14)) else listOf(Color(0xFFD8E6FF), Color(0xFFEAF0FC), Color(0xFFF7F8FC))
    }
    val wallpaper = Brush.verticalGradient(wallpaperColors)

    Box(Modifier.fillMaxSize().background(wallpaper)) {
        Column(
            Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 20.dp)
        ) {
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(time, fontSize = 58.sp, fontWeight = FontWeight.Light, color = MaterialTheme.colorScheme.onBackground)
                    Text(date, fontSize = 15.sp, color = MaterialTheme.colorScheme.onBackground.copy(alpha = .75f))
                }
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = if (dark) Color.White.copy(.12f) else Color.White.copy(.58f),
                    modifier = Modifier.clickable { controlOpen = true }
                ) { Text("☷", Modifier.padding(horizontal = 16.dp, vertical = 12.dp), fontSize = 25.sp) }
            }
            if (showWidgets && search.isBlank()) {
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Виджеты", Modifier.weight(1f), fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onBackground)
                    TextButton(onClick = onAddWidget) { Text("＋ Добавить") }
                }
                if (widgetIds.isNotEmpty()) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(end = 4.dp),
                        modifier = Modifier.fillMaxWidth().height(170.dp)
                    ) {
                        items(widgetIds, key = { it }) { widgetId ->
                            val provider = remember(widgetId) {
                                AppWidgetManager.getInstance(androidx.compose.ui.platform.LocalContext.current)
                                    .getAppWidgetInfo(widgetId)
                            }
                            if (provider != null) {
                                Column(Modifier.width(270.dp).fillMaxHeight()) {
                                    AndroidView(
                                        factory = { context ->
                                            widgetHost.createView(context, widgetId, provider).apply {
                                                setAppWidget(widgetId, provider)
                                                layoutParams = ViewGroup.LayoutParams(
                                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                                    ViewGroup.LayoutParams.MATCH_PARENT
                                                )
                                            }
                                        },
                                        modifier = Modifier.weight(1f).fillMaxWidth()
                                    )
                                    TextButton(onClick = { onRemoveWidget(widgetId) }, modifier = Modifier.align(Alignment.End)) {
                                        Text("Убрать")
                                    }
                                }
                            }
                        }
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        WidgetCard("КАЛЕНДАРЬ", now.format(DateTimeFormatter.ofPattern("d MMM", Locale.getDefault())), Modifier.weight(1f), dark)
                        WidgetCard("ДЕНЬ НЕДЕЛИ", now.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, Locale.getDefault()).replaceFirstChar { it.titlecase() }, Modifier.weight(1f), dark)
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            SearchField(value = search, onValueChange = { search = it }, dark = dark)
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (search.isBlank()) "Приложения" else "Результаты", Modifier.weight(1f),
                    fontSize = 19.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onBackground)
                Text("Папка +", Modifier.clip(RoundedCornerShape(12.dp)).clickable {
                    selectedForFolder = emptySet(); folderEditor = true
                }.background(Color.White.copy(if (dark) .13f else .45f)).padding(horizontal = 10.dp, vertical = 7.dp),
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onBackground)
            }
            Spacer(Modifier.height(8.dp))
            if (search.isBlank()) {
                HorizontalPager(state = pagerState, modifier = Modifier.weight(1f), userScrollEnabled = true) { page ->
                    val itemsForPage = visibleApps.filter { (pageAssignments[it.packageName] ?: 0) == page }
                    Column(Modifier.fillMaxSize()) {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(4),
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(top = 8.dp, bottom = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(itemsForPage, key = { it.packageName }) { app ->
                                val itemIndex = itemsForPage.indexOfFirst { it.packageName == app.packageName }
                            AppTile(app, true, 76.dp, 100.dp, { onLaunch(app.packageName) }, itemIndex, itemsForPage.size) { from, to ->
                                val reordered = itemsForPage.toMutableList()
                                if (from in reordered.indices && to in reordered.indices) {
                                    val moved = reordered.removeAt(from)
                                    reordered.add(to, moved)
                                    val pagePackages = itemsForPage.map { it.packageName }.toSet()
                                    val reorderedPage = reordered.map { it.packageName }
                                    var pagePosition = 0
                                    appOrder = visibleApps.map { app ->
                                        if (app.packageName in pagePackages) reorderedPage[pagePosition++]
                                        else app.packageName
                                    }
                                    prefs.edit().putString("app_order", appOrder.joinToString("|")).apply()
                                }
                            }
                            }
                            if (page == 0) {
                                items(folders, key = { "folder_" + it.id }) { folder ->
                                    FolderTile(folder, dark) { folderOpen = folder }
                                }
                            }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), horizontalArrangement = Arrangement.Center) {
                    repeat(3) { page ->
                        Box(Modifier.padding(horizontal = 4.dp).size(if (pagerState.currentPage == page) 8.dp else 6.dp)
                            .clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.onBackground.copy(if (pagerState.currentPage == page) .9f else .35f)))
                    }
                }
            } else {
                LazyVerticalGrid(columns = GridCells.Fixed(4), modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(filteredApps, key = { it.packageName }) { app ->
                        AppTile(app, false, 76.dp, 100.dp, { onLaunch(app.packageName) }, 0, 1) { _, _ -> }
                    }
                }
            }
            if (search.isBlank()) {
                val dockApps = dockPackages.mapNotNull { p -> apps.find { it.packageName == p } }.take(4)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Spacer(Modifier.weight(1f))
                    Text("Настроить Dock", Modifier.clickable { dockEditor = true }.padding(6.dp),
                        fontSize = 11.sp, color = MaterialTheme.colorScheme.onBackground.copy(.65f))
                }
                GlassDock(dockApps, dark, onLaunch)
                Spacer(Modifier.height(8.dp))
            }
        }

        if (controlOpen) {
            ControlCenter(
                dark = dark, widgets = showWidgets,
                onWidgets = {
                    showWidgets = !showWidgets
                    prefs.edit().putBoolean("widgets", showWidgets).apply()
                },
                onClose = { controlOpen = false }, onSettings = onSettings
            )
        }
    }


    if (settingsOpen) {
        AlertDialog(
            onDismissRequest = { settingsOpen = false },
            title = { Text("Настройки NEXOS") },
            text = {
                Column(Modifier.heightIn(max = 440.dp)) {
                    Text("Обои", fontWeight = FontWeight.SemiBold)
                    listOf("Океан", "Фиолетовый", "Мята", "Закат").forEachIndexed { index, name ->
                        Row(Modifier.fillMaxWidth().clickable {
                            wallpaperIndex = index
                            prefs.edit().putInt("wallpaper", index).apply()
                        }.padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = wallpaperIndex == index, onClick = {
                                wallpaperIndex = index
                                prefs.edit().putInt("wallpaper", index).apply()
                            })
                            Text(name)
                        }
                    }
                    Divider()
                    TextButton(onClick = { settingsOpen = false; pageEditor = true }) {
                        Text("Распределить приложения по страницам")
                    }
                    TextButton(onClick = { settingsOpen = false; dockEditor = true }) {
                        Text("Настроить Dock")
                    }
                    TextButton(onClick = { showWidgets = !showWidgets; prefs.edit().putBoolean("widgets", showWidgets).apply() }) {
                        Text(if (showWidgets) "Скрыть карточки главного экрана" else "Показать карточки главного экрана")
                    }
                    TextButton(onClick = { settingsOpen = false; onSettings("all") }) {
                        Text("Открыть настройки Android")
                    }
                }
            },
            confirmButton = { TextButton(onClick = { settingsOpen = false }) { Text("Готово") } }
        )
    }

    if (pageEditor) {
        AlertDialog(
            onDismissRequest = { pageEditor = false },
            title = { Text("Страницы приложений") },
            text = {
                androidx.compose.foundation.lazy.LazyColumn(Modifier.heightIn(max = 440.dp)) {
                    items(apps.filter { it.packageName !in hiddenPackages }, key = { it.packageName }) { app ->
                        val currentPage = (pageAssignments[app.packageName] ?: 0) + 1
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Image(app.icon.asImageBitmap(), app.label, Modifier.size(30.dp))
                            Text(app.label, Modifier.weight(1f).padding(start = 8.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            TextButton(onClick = {
                                val next = currentPage % 3
                                pageAssignments = pageAssignments + (app.packageName to next)
                                val obj = JSONObject()
                                pageAssignments.forEach { (pkg, page) -> obj.put(pkg, page) }
                                prefs.edit().putString("pages_json", obj.toString()).apply()
                            }) { Text("Стр. $currentPage") }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { pageEditor = false }) { Text("Готово") } }
        )
    }


    folderEdit?.let { folder ->
        AlertDialog(
            onDismissRequest = { folderEdit = null },
            title = { Text("Изменить папку") },
            text = {
                Column(Modifier.heightIn(max = 440.dp)) {
                    OutlinedTextField(
                        value = editingFolderName,
                        onValueChange = { editingFolderName = it },
                        label = { Text("Название") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("Состав папки", Modifier.padding(top = 10.dp, bottom = 4.dp), fontWeight = FontWeight.SemiBold)
                    androidx.compose.foundation.lazy.LazyColumn {
                        items(apps, key = { it.packageName }) { app ->
                            val checked = app.packageName in editingFolderPackages
                            Row(
                                Modifier.fillMaxWidth().clickable {
                                    editingFolderPackages = if (checked) editingFolderPackages - app.packageName
                                    else editingFolderPackages + app.packageName
                                }.padding(vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Image(app.icon.asImageBitmap(), app.label, Modifier.size(28.dp))
                                Text(app.label, Modifier.weight(1f).padding(start = 9.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Checkbox(checked, onCheckedChange = {
                                    editingFolderPackages = if (it) editingFolderPackages + app.packageName
                                    else editingFolderPackages - app.packageName
                                })
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = editingFolderName.isNotBlank() && editingFolderPackages.size >= 2,
                    onClick = {
                        folders = folders.map {
                            if (it.id == folder.id) folder.copy(
                                title = editingFolderName.trim(),
                                packages = editingFolderPackages.toList()
                            ) else it
                        }
                        saveFolders(prefs, folders)
                        folderEdit = null
                    }
                ) { Text("Сохранить") }
            },
            dismissButton = { TextButton(onClick = { folderEdit = null }) { Text("Отмена") } }
        )
    }

    if (dockEditor) {
        AlertDialog(
            onDismissRequest = { dockEditor = false },
            title = { Text("Настроить Dock") },
            text = {
                Column {
                    Text("Выбери до четырёх приложений. Повторное нажатие убирает приложение из Dock.",
                        fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(8.dp))
                    apps.forEach { app ->
                        Row(Modifier.fillMaxWidth().clickable {
                            dockPackages = if (app.packageName in dockPackages) dockPackages - app.packageName
                                else if (dockPackages.size < 4) dockPackages + app.packageName else dockPackages
                            prefs.edit().putString("dock", dockPackages.joinToString("|")).apply()
                        }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Image(app.icon.asImageBitmap(), app.label, Modifier.size(28.dp))
                            Text(app.label, Modifier.weight(1f).padding(start = 10.dp), maxLines = 1)
                            Checkbox(app.packageName in dockPackages, onCheckedChange = null)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { dockEditor = false }) { Text("Готово") } }
        )
    }

    if (folderEditor) {
        AlertDialog(
            onDismissRequest = { folderEditor = false },
            title = { Text("Создать папку") },
            text = {
                Column(Modifier.heightIn(max = 420.dp)) {
                    OutlinedTextField(folderName, { folderName = it }, label = { Text("Название папки") }, singleLine = true)
                    Text("Выбери минимум два приложения", Modifier.padding(top = 8.dp), fontSize = 12.sp)
                    androidx.compose.foundation.lazy.LazyColumn {
                        items(apps.filter { it.packageName !in hiddenPackages }, key = { it.packageName }) { app ->
                            Row(Modifier.fillMaxWidth().clickable {
                                selectedForFolder = if (app.packageName in selectedForFolder) selectedForFolder - app.packageName
                                    else selectedForFolder + app.packageName
                            }.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                                Image(app.icon.asImageBitmap(), app.label, Modifier.size(28.dp))
                                Text(app.label, Modifier.weight(1f).padding(start = 10.dp))
                                Checkbox(app.packageName in selectedForFolder, onCheckedChange = null)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(enabled = selectedForFolder.size >= 2 && folderName.isNotBlank(), onClick = {
                    val folder = HomeFolder(System.currentTimeMillis().toString(), folderName.trim(), selectedForFolder.toList())
                    folders = folders + folder
                    saveFolders(prefs, folders)
                    folderEditor = false
                }) { Text("Создать") }
            },
            dismissButton = { TextButton(onClick = { folderEditor = false }) { Text("Отмена") } }
        )
    }

    folderOpen?.let { folder ->
        AlertDialog(
            onDismissRequest = { folderOpen = null },
            title = { Text(folder.title) },
            text = {
                Column {
                    folder.packages.mapNotNull { p -> apps.find { it.packageName == p } }.forEach { app ->
                        Row(Modifier.fillMaxWidth().clickable { onLaunch(app.packageName); folderOpen = null }.padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Image(app.icon.asImageBitmap(), app.label, Modifier.size(36.dp))
                            Text(app.label, Modifier.padding(start = 12.dp))
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = {
                            editingFolderName = folder.title
                            editingFolderPackages = folder.packages.toSet()
                            folderOpen = null
                            folderEdit = folder
                        }) { Text("Изменить") }
                        TextButton(onClick = {
                            folders = folders.filterNot { it.id == folder.id }
                            saveFolders(prefs, folders)
                            folderOpen = null
                        }) { Text("Удалить папку") }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { folderOpen = null }) { Text("Закрыть") } }
        )
    }
}

@Composable
private fun WidgetCard(title: String, value: String, modifier: Modifier, dark: Boolean) {
    Column(modifier.clip(RoundedCornerShape(20.dp))
        .background(if (dark) Color.White.copy(.13f) else Color.White.copy(.58f))
        .border(1.dp, Color.White.copy(.25f), RoundedCornerShape(20.dp)).padding(12.dp)) {
        Text(title, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground.copy(.6f))
        Spacer(Modifier.height(5.dp))
        Text(value, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onBackground, maxLines = 1)
    }
}

@Composable
private fun ControlCenter(
    dark: Boolean, widgets: Boolean, onWidgets: () -> Unit, onClose: () -> Unit,
    onSettings: (String) -> Unit
) {
    Box(Modifier.fillMaxSize().background(Color.Black.copy(.35f)).clickable { onClose() },
        contentAlignment = Alignment.TopEnd) {
        Column(Modifier.fillMaxWidth(.88f).padding(top = 12.dp, end = 12.dp)
            .clip(RoundedCornerShape(30.dp))
            .background(if (dark) Color(0xFF202638).copy(.97f) else Color(0xFFF8FAFF).copy(.98f))
            .border(1.dp, Color.White.copy(.25f), RoundedCornerShape(30.dp))
            .clickable(enabled = false) {}.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Центр управления", Modifier.weight(1f), fontSize = 20.sp, fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface)
                Text("×", Modifier.clickable { onClose() }, fontSize = 26.sp, color = MaterialTheme.colorScheme.onSurface)
            }
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ControlButton("Wi-Fi", "wifi", Modifier.weight(1f), onSettings)
                ControlButton("Bluetooth", "bluetooth", Modifier.weight(1f), onSettings)
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ControlButton("Экран", "display", Modifier.weight(1f), onSettings)
                ControlButton("Звук", "sound", Modifier.weight(1f), onSettings)
            }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Виджеты на главном экране", Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurface)
                Switch(checked = widgets, onCheckedChange = { onWidgets() })
            }
            Button(onClick = { onSettings("all") }, Modifier.fillMaxWidth()) { Text("Системные настройки") }
        }
    }
}

@Composable
private fun ControlButton(label: String, kind: String, modifier: Modifier, onSettings: (String) -> Unit) {
    Surface(modifier = modifier.height(76.dp).clickable { onSettings(kind) },
        shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.primary.copy(.18f)) {
        Box(contentAlignment = Alignment.Center) {
            Text(label, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun FolderTile(folder: HomeFolder, dark: Boolean, onClick: () -> Unit) {
    Column(Modifier.width(76.dp).height(100.dp).clip(RoundedCornerShape(16.dp))
        .background(if (dark) Color.White.copy(.12f) else Color.White.copy(.45f))
        .clickable { onClick() }.padding(5.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center) {
        Text("▦", fontSize = 34.sp, color = MaterialTheme.colorScheme.onBackground)
        Text(folder.title, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onBackground)
    }
}

@Composable
private fun SearchField(value: String, onValueChange: (String) -> Unit, dark: Boolean) {
    val glass = if (dark) Color.White.copy(.13f) else Color.White.copy(.58f)
    Row(Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(18.dp)).background(glass)
        .border(1.dp, Color.White.copy(.28f), RoundedCornerShape(18.dp)).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text("⌕", fontSize = 25.sp, color = MaterialTheme.colorScheme.onBackground.copy(.7f))
        Spacer(Modifier.width(10.dp))
        BasicTextField(value, onValueChange, singleLine = true, modifier = Modifier.weight(1f),
            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 16.sp, color = MaterialTheme.colorScheme.onBackground),
            decorationBox = { inner ->
                Box {
                    if (value.isEmpty()) Text("Поиск приложений", color = MaterialTheme.colorScheme.onBackground.copy(.48f))
                    inner()
                }
            })
        if (value.isNotEmpty()) Text("×", Modifier.clickable { onValueChange("") }, fontSize = 22.sp)
    }
}

@Composable
private fun AppTile(
    app: LauncherApp, dragEnabled: Boolean, cellWidth: Dp, cellHeight: Dp,
    onClick: () -> Unit, index: Int, itemCount: Int, onMove: (Int, Int) -> Unit
) {
    var dragOffset by remember(app.packageName) { mutableStateOf(Offset.Zero) }
    var dragging by remember(app.packageName) { mutableStateOf(false) }
    val density = LocalDensity.current
    val widthPx = with(density) { cellWidth.toPx() }
    val heightPx = with(density) { cellHeight.toPx() }
    Column(Modifier.width(76.dp).height(cellHeight).graphicsLayer {
        translationX = dragOffset.x; translationY = dragOffset.y
        scaleX = if (dragging) 1.1f else 1f; scaleY = if (dragging) 1.1f else 1f
        alpha = if (dragging) .8f else 1f
    }.pointerInput(dragEnabled, widthPx, heightPx) {
        if (dragEnabled) detectDragGesturesAfterLongPress(
            onDragStart = { dragging = true },
            onDragEnd = {
                val colShift = (dragOffset.x / widthPx).roundToInt()
                val rowShift = (dragOffset.y / heightPx).roundToInt()
                val startRow = index / 4
                val startCol = index % 4
                val targetRow = (startRow + rowShift).coerceAtLeast(0)
                val targetCol = (startCol + colShift).coerceIn(0, 3)
                val target = (targetRow * 4 + targetCol).coerceIn(0, (itemCount - 1).coerceAtLeast(0))
                if (target != index) onMove(index, target)
                dragOffset = Offset.Zero
                dragging = false
            },
            onDragCancel = { dragOffset = Offset.Zero; dragging = false },
            onDrag = { change, amount -> change.consume(); dragOffset += amount }
        )
    }.clickable(onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Image(app.icon.asImageBitmap(), app.label, Modifier.size(54.dp))
        Spacer(Modifier.height(5.dp))
        Text(app.label, fontSize = 10.sp, lineHeight = 12.sp, color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun GlassDock(apps: List<LauncherApp>, dark: Boolean, onLaunch: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().height(76.dp).clip(RoundedCornerShape(27.dp))
        .background(if (dark) Color.White.copy(.16f) else Color.White.copy(.52f))
        .border(1.dp, Color.White.copy(.3f), RoundedCornerShape(27.dp)).padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
        apps.forEach { app ->
            Image(app.icon.asImageBitmap(), app.label, Modifier.size(48.dp).clip(RoundedCornerShape(13.dp))
                .clickable { onLaunch(app.packageName) })
        }
        if (apps.isEmpty()) Text("NEXOS", color = MaterialTheme.colorScheme.onBackground, fontWeight = FontWeight.Bold)
    }
}

private fun readFolders(prefs: android.content.SharedPreferences): List<HomeFolder> = runCatching {
    val array = JSONArray(prefs.getString("folders_json", "[]"))
    (0 until array.length()).map { i ->
        val obj = array.getJSONObject(i)
        val items = obj.getJSONArray("packages")
        HomeFolder(obj.getString("id"), obj.getString("title"),
            (0 until items.length()).map { items.getString(it) })
    }
}.getOrDefault(emptyList())

private fun saveFolders(prefs: android.content.SharedPreferences, folders: List<HomeFolder>) {
    val array = JSONArray()
    folders.forEach { folder ->
        val packages = JSONArray()
        folder.packages.forEach { packages.put(it) }
        array.put(JSONObject().put("id", folder.id).put("title", folder.title).put("packages", packages))
    }
    prefs.edit().putString("folders_json", array.toString()).apply()
}

private fun readPages(prefs: android.content.SharedPreferences): Map<String, Int> = runCatching {
    val obj = JSONObject(prefs.getString("pages_json", "{}"))
    obj.keys().asSequence().associateWith { obj.getInt(it).coerceIn(0, 2) }
}.getOrDefault(emptyMap())
