package com.Yunmeng.love.feature.bookshelf

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.HideImage
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuGroup
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenuPopup
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import coil3.compose.AsyncImage
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import com.Yunmeng.love.R
import com.Yunmeng.love.YunmengApplication
import com.Yunmeng.love.core.database.entity.NovelEntity
import com.Yunmeng.love.core.image.YunmengImageLoader
import com.Yunmeng.love.core.startup.StartupGate
import com.Yunmeng.love.feature.kakuyomu.KakuyomuCompactTopBar
import com.Yunmeng.love.ui.ExpressiveMenuSheet
import com.Yunmeng.love.ui.ExpressiveFloatingDialog
import com.Yunmeng.love.ui.ExpressiveAlertDialog
import com.Yunmeng.love.ui.ExpressiveMenuGroup
import com.Yunmeng.love.ui.ExpressiveMenuGroupGap
import com.Yunmeng.love.ui.ExpressiveMenuItem
import com.Yunmeng.love.ui.ExpressiveMenuItemShape
import java.io.InputStream
import kotlin.math.floor
import kotlin.math.max
import androidx.compose.material3.FloatingActionButtonMenu
import androidx.compose.material3.FloatingActionButtonMenuItem
import androidx.compose.material3.ToggleFloatingActionButton
import androidx.compose.material3.ButtonGroup
import androidx.compose.material.icons.filled.MoreVert



/** 新建作品对话框里选中的封面，用 0 与真实作品 id 区分。 */
private const val NewNovelCoverTarget = 0L

/** 网格理想卡片宽度，与旧版 _mobileIdealItemWidth 一致。 */
private val IdealItemWidth = 132.dp

/** 网格纵横间距。 */
private val GridSpacing = 12.dp

/** 卡片书名区高度。 */
private val GridTitleAreaHeight = 46.dp

/** 网格底部留白，给悬浮按钮组让位。 */
private val GridBottomPadding = 88.dp

/** 网格左右留白。 */
private val GridSidePadding = 24.dp

/**
 * 书架页。
 *
 * 布局来自旧版 BookshelfPage：右上角两个快捷入口（统计、设置），
 * 内容区为按可用宽度自适应的封面网格，右下角悬浮按钮组收纳新建与批量操作，
 * 书架为空时展示居中的空态引导。
 */
@Composable
fun BookshelfScreen(
    onOpenNovel: (Long) -> Unit,
    onOpenStats: () -> Unit,
    onOpenRecycle: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val application = LocalContext.current.applicationContext as YunmengApplication
    val viewModel: BookshelfViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                BookshelfViewModel(
                    novelDao = application.container.novelDao,
                    chapterDao = application.container.chapterDao,
                    coverStore = application.container.coverStore,
                )
            }
        },
    )
    val novels by viewModel.novels.collectAsStateWithLifecycle()
    val bookshelfLoaded by viewModel.loaded.collectAsStateWithLifecycle()

    // 冷启动遮罩的就绪信号：书架首批数据到位、能真正画出内容时才撤，早撤会先闪一屏留白
    LaunchedEffect(bookshelfLoaded) {
        if (bookshelfLoaded) StartupGate.markContentReady()
    }

    var showCreateDialog by rememberSaveable { mutableStateOf(false) }
    var batchMode by rememberSaveable { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf(setOf<Long>()) }
    var fabExpanded by rememberSaveable { mutableStateOf(false) }

    val context = LocalContext.current
    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val name = queryDisplayName(context, uri)
        val text = runCatching {
            context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
        }.getOrNull()
        if (!text.isNullOrBlank()) {
            viewModel.importNovel(fileName = name, content = text)
        }
    }

    // 封面选择走系统照片选择器：13 起是系统组件，13 以下由 Google Play 服务提供同样界面，
    // 全程零权限，且原样返回用户选中的文件，动图不会被中转压成静态图。
    var coverTargetNovelId by remember { mutableStateOf<Long?>(null) }
    var dialogCoverUri by remember { mutableStateOf<android.net.Uri?>(null) }
    val coverPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        val target = coverTargetNovelId
        coverTargetNovelId = null
        if (uri == null || target == null) return@rememberLauncherForActivityResult
        if (target == NewNovelCoverTarget) {
            dialogCoverUri = uri
        } else {
            viewModel.attachCover(novelId = target) { context.contentResolver.openInputStream(uri) }
        }
    }
    LaunchedEffect(viewModel) {
        viewModel.coverResult.collect { applied ->
            val message = if (applied) R.string.bookshelf_cover_applied else R.string.bookshelf_cover_failed
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        BookshelfTopBar(
            batchMode = batchMode,
            selectedCount = selectedIds.size,
            allSelected = selectedIds.size == novels.size && novels.isNotEmpty(),
            onOpenStats = onOpenStats,
            onOpenRecycle = onOpenRecycle,
            onOpenSettings = onOpenSettings,
            onSelectAll = {
                selectedIds = if (selectedIds.size == novels.size) emptySet() else novels.map { it.id }.toSet()
            },
            onDelete = {
                viewModel.deleteNovels(selectedIds)
                selectedIds = emptySet()
                batchMode = false
            },
            onExit = {
                batchMode = false
                selectedIds = emptySet()
                fabExpanded = false
            },
        )

        if (!bookshelfLoaded) {
            // 首次查询还没回来：留白等待，避免空态引导页一闪而过。
            Box(modifier = Modifier.fillMaxSize())
        } else if (novels.isEmpty()) {
            EmptyBookshelf(
                onCreateNovel = { showCreateDialog = true },
                onImportNovel = { importLauncher.launch(arrayOf("text/plain", "text/markdown", "*/*")) },
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Box(modifier = Modifier.fillMaxSize()) {
                BookGrid(
                    novels = novels,
                    batchMode = batchMode,
                    selectedIds = selectedIds,
                    onOpenNovel = onOpenNovel,
                    onTogglePin = viewModel::togglePinned,
                    onDeleteNovel = viewModel::deleteNovel,
                    onPickCover = { novel ->
                        coverTargetNovelId = novel.id
                        coverPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                        )
                    },
                    onClearCover = viewModel::clearCover,
                    onToggleSelect = { id ->
                        selectedIds = if (selectedIds.contains(id)) selectedIds - id else selectedIds + id
                    },
                )
                if (!batchMode) {
                    FloatingActionGroup(
                        expanded = fabExpanded,
                        onExpandedChange = { fabExpanded = it },
                        onCreateNovel = { showCreateDialog = true; fabExpanded = false },
                        onImportNovel = {
                            fabExpanded = false
                            importLauncher.launch(arrayOf("text/plain", "text/markdown", "*/*"))
                        },
                        onBatchMode = {
                            fabExpanded = false
                            batchMode = true
                        },
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 16.dp, bottom = 16.dp),
                    )
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateNovelDialog(
            coverUri = dialogCoverUri,
            onPickCover = {
                coverTargetNovelId = NewNovelCoverTarget
                coverPicker.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                )
            },
            onDismiss = {
                showCreateDialog = false
                dialogCoverUri = null
            },
            onConfirm = { title, author ->
                val picked = dialogCoverUri
                val coverProvider: (() -> InputStream?)? = if (picked == null) {
                    null
                } else {
                    val open: () -> InputStream? = { context.contentResolver.openInputStream(picked) }
                    open
                }
                viewModel.createNovel(title = title, author = author, cover = coverProvider)
                dialogCoverUri = null
                showCreateDialog = false
            },
        )
    }
}

/** 书架顶栏：与轻小说页共用同一套紧凑固定头，标题在左、入口图标在右。 */
@Composable
private fun BookshelfTopBar(
    batchMode: Boolean,
    selectedCount: Int,
    allSelected: Boolean,
    onOpenStats: () -> Unit,
    onOpenRecycle: () -> Unit,
    onOpenSettings: () -> Unit,
    onSelectAll: () -> Unit,
    onDelete: () -> Unit,
    onExit: () -> Unit,
) {
    // ButtonGroup 的 content 不在组合上下文中执行，标签与颜色必须先在组合里取好。
    val selectAllLabel = stringResource(
        if (allSelected) R.string.bookshelf_unselect_all else R.string.bookshelf_select_all,
    )
    val deleteLabel = stringResource(R.string.action_delete)
    val exitLabel = stringResource(R.string.bookshelf_exit_batch)
    val recycleLabel = stringResource(R.string.recycle_title)
    val statsLabel = stringResource(R.string.stats_title)
    val settingsLabel = stringResource(R.string.settings_title)
    val errorColor = MaterialTheme.colorScheme.error
    val mutedColor = MaterialTheme.colorScheme.onSurfaceVariant

    KakuyomuCompactTopBar(
        title = if (batchMode) stringResource(R.string.bookshelf_selected_count, selectedCount) else stringResource(R.string.bookshelf_title),
        actions = {
            // 横排放不下时，多余的入口自动折叠进溢出菜单，避免窄屏挤压标题。
            ButtonGroup(
                overflowIndicator = { menuState ->
                    IconButton(onClick = { menuState.show() }, modifier = Modifier.size(34.dp)) {
                        Icon(
                            imageVector = Icons.Filled.MoreVert,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                            tint = mutedColor,
                        )
                    }
                },
            ) {
                if (batchMode) {
                    clickableItem(
                        onClick = onSelectAll,
                        label = selectAllLabel,
                        icon = {
                            Icon(
                                imageVector = Icons.Filled.Checklist,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                            )
                        },
                    )
                    clickableItem(
                        onClick = onDelete,
                        label = deleteLabel,
                        enabled = selectedCount > 0,
                        icon = {
                            Icon(
                                imageVector = Icons.Filled.Delete,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                                tint = if (selectedCount > 0) errorColor else mutedColor,
                            )
                        },
                    )
                    clickableItem(
                        onClick = onExit,
                        label = exitLabel,
                        icon = {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                                tint = mutedColor,
                            )
                        },
                    )
                } else {
                    clickableItem(
                        onClick = onOpenRecycle,
                        label = recycleLabel,
                        icon = {
                            Icon(
                                imageVector = Icons.Filled.DeleteOutline,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                            )
                        },
                    )
                    clickableItem(
                        onClick = onOpenStats,
                        label = statsLabel,
                        icon = {
                            Icon(
                                imageVector = Icons.Filled.BarChart,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                            )
                        },
                    )
                    clickableItem(
                        onClick = onOpenSettings,
                        label = settingsLabel,
                        icon = {
                            Icon(
                                imageVector = Icons.Filled.Settings,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                            )
                        },
                    )
                }
            }
        },
    )
}

/** 封面网格：列数按可用宽度除以理想卡片宽度取整，最少三列。 */
@Composable
private fun BookGrid(
    novels: List<NovelEntity>,
    batchMode: Boolean,
    selectedIds: Set<Long>,
    onOpenNovel: (Long) -> Unit,
    onTogglePin: (NovelEntity) -> Unit,
    onDeleteNovel: (NovelEntity) -> Unit,
    onPickCover: (NovelEntity) -> Unit,
    onClearCover: (NovelEntity) -> Unit,
    onToggleSelect: (Long) -> Unit,
) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val available: Dp = maxWidth - GridSidePadding * 2
        val columns = max(3, floor(available / IdealItemWidth).toInt())
        val itemWidth = (available - GridSpacing * (columns - 1)) / columns
        val itemHeight = itemWidth * 4f / 3f + GridSpacing + GridTitleAreaHeight

        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = GridSidePadding,
                end = GridSidePadding,
                top = 8.dp,
                bottom = if (batchMode) 24.dp else GridBottomPadding,
            ),
            horizontalArrangement = Arrangement.spacedBy(GridSpacing),
            verticalArrangement = Arrangement.spacedBy(GridSpacing),
        ) {
            items(items = novels, key = { it.id }) { novel ->
                BookCoverItem(
                    novel = novel,
                    width = itemWidth,
                    height = itemHeight,
                    batchMode = batchMode,
                    selected = selectedIds.contains(novel.id),
                    onClick = {
                        if (batchMode) onToggleSelect(novel.id) else onOpenNovel(novel.id)
                    },
                    onTogglePin = { onTogglePin(novel) },
                    onDelete = { onDeleteNovel(novel) },
                    onPickCover = { onPickCover(novel) },
                    onClearCover = { onClearCover(novel) },
                )
            }
        }
    }
}

/** 单个作品卡片：3:4 封面 + 两行书名，长按弹出置顶与删除。 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BookCoverItem(
    novel: NovelEntity,
    width: Dp,
    height: Dp,
    batchMode: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onTogglePin: () -> Unit,
    onDelete: () -> Unit,
    onPickCover: () -> Unit,
    onClearCover: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    val context = LocalContext.current
    val coverStore = remember(context) {
        (context.applicationContext as YunmengApplication).container.coverStore
    }
    val imageLoader = remember(context) { YunmengImageLoader.get(context) }
    // 封面文件名带写入时间戳，换封面即换路径，这里跟着文件名重建即可刷新。
    val coverFile = remember(novel.coverUrl) { coverStore.locate(novel.coverUrl) }
    // 图就在应用私有目录里，再进 Coil 磁盘缓存等于每张封面存两份，这里显式关掉。
    val coverRequest = remember(coverFile) {
        coverFile?.let { file ->
            ImageRequest.Builder(context)
                .data(file)
                .diskCachePolicy(CachePolicy.DISABLED)
                .build()
        }
    }

    Box {
        Column(
            modifier = Modifier
                .width(width)
                .height(height)
                .clip(RoundedCornerShape(8.dp))
                .combinedClickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = onClick,
                    onLongClick = { if (!batchMode) menuExpanded = true },
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(3f / 4f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(defaultCoverBrush()),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = novel.title.take(2),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White.copy(alpha = 0.92f),
                    textAlign = TextAlign.Center,
                )
                if (coverFile != null) {
                    // 原始字节交给解码器按卡片尺寸采样；GIF 与动图 WebP 由动图解码器逐帧播放。
                    AsyncImage(
                        model = coverRequest,
                        imageLoader = imageLoader,
                        contentDescription = novel.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                if (novel.isPinned && !batchMode) {
                    Icon(
                        imageVector = Icons.Filled.PushPin,
                        contentDescription = null,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(4.dp)
                            .size(14.dp),
                        tint = Color.White.copy(alpha = 0.9f),
                    )
                }
                if (batchMode && selected) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primary) {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = null,
                                modifier = Modifier.padding(2.dp).size(20.dp),
                                tint = MaterialTheme.colorScheme.onPrimary,
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = novel.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.5.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                color = if (batchMode && selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        // Expressive 菜单：封面与置顶同组，删除单独成组，组内按位置取圆角。
        val coverItemCount = if (novel.coverUrl != null) 2 else 1
        val primaryItemCount = coverItemCount + 1
        ExpressiveMenuSheet(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
            ExpressiveMenuGroup(shapes = MenuDefaults.groupShape(0, 2)) {
                ExpressiveMenuItem(
                    onClick = {
                        menuExpanded = false
                        onPickCover()
                    },
                    text = {
                        Text(
                            stringResource(
                                if (novel.coverUrl == null) R.string.bookshelf_cover_add else R.string.bookshelf_cover_change,
                            ),
                        )
                    },
                    shape = ExpressiveMenuItemShape(0, primaryItemCount),
                    leadingIcon = { Icon(imageVector = Icons.Filled.Image, contentDescription = null) },
                )
                if (novel.coverUrl != null) {
                    ExpressiveMenuItem(
                        onClick = {
                            menuExpanded = false
                            onClearCover()
                        },
                        text = { Text(stringResource(R.string.bookshelf_cover_clear)) },
                        shape = ExpressiveMenuItemShape(1, primaryItemCount),
                        leadingIcon = { Icon(imageVector = Icons.Filled.HideImage, contentDescription = null) },
                    )
                }
                ExpressiveMenuItem(
                    onClick = {
                        menuExpanded = false
                        onTogglePin()
                    },
                    text = { Text(stringResource(if (novel.isPinned) R.string.bookshelf_unpin else R.string.bookshelf_pin)) },
                    shape = ExpressiveMenuItemShape(primaryItemCount - 1, primaryItemCount),
                    leadingIcon = {
                        Icon(
                            imageVector = if (novel.isPinned) Icons.Outlined.PushPin else Icons.Filled.PushPin,
                            contentDescription = null,
                        )
                    },
                )
            }
            ExpressiveMenuGroupGap()
            ExpressiveMenuGroup(shapes = MenuDefaults.groupShape(1, 2)) {
                ExpressiveMenuItem(
                    onClick = {
                        menuExpanded = false
                        onDelete()
                    },
                    text = {
                        Text(
                            text = stringResource(R.string.bookshelf_delete),
                            color = MaterialTheme.colorScheme.error,
                        )
                    },
                    shape = ExpressiveMenuItemShape(0, 1),
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Delete,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                        )
                    },
                )
            }
        }
    }
}

/** 默认封面渐变，旧版对无封面作品使用主色系渐变占位。 */
private fun defaultCoverBrush(): Brush {
    return Brush.linearGradient(
        listOf(
            Color(0xFF4B5C8F),
            Color(0xFF6E7FB8),
            Color(0xFF9AA7D4),
        ),
    )
}

/** 空书架引导：图标、标题、副标题与两个主行动按钮。 */
@Composable
private fun EmptyBookshelf(
    onCreateNovel: () -> Unit,
    onImportNovel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.MenuBook,
                contentDescription = null,
                modifier = Modifier.size(120.dp),
                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
            )
            Spacer(modifier = Modifier.height(24.dp))
            Text(
                text = stringResource(R.string.bookshelf_empty_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.bookshelf_empty_desc),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f),
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(48.dp))
            Button(
                onClick = onCreateNovel,
                modifier = Modifier.width(260.dp).height(48.dp),
                shape = RoundedCornerShape(12.dp),
            ) {
                Text(
                    text = stringResource(R.string.bookshelf_empty_create),
                    fontSize = 18.sp,
                    letterSpacing = 1.sp,
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            OutlinedButton(
                onClick = onImportNovel,
                modifier = Modifier.width(260.dp).height(48.dp),
                shape = RoundedCornerShape(12.dp),
            ) {
                Text(
                    text = stringResource(R.string.bookshelf_import_book),
                    fontSize = 18.sp,
                    letterSpacing = 1.sp,
                )
            }
        }
    }
}

/**
 * 悬浮按钮组：Material3 Expressive 的 FAB Menu。
 * 收起时只有一个主按钮，点击后主按钮自身在主色与关闭图标之间动画过渡，三个操作项依次向上弹出。
 */
@Composable
private fun FloatingActionGroup(
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onCreateNovel: () -> Unit,
    onImportNovel: () -> Unit,
    onBatchMode: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // containerColor 是 (Float) -> Color 的动画取值函数，不在组合上下文中执行，颜色需先取出。
    val fabContainerColor = MaterialTheme.colorScheme.primary
    FloatingActionButtonMenu(
        expanded = expanded,
        modifier = modifier,
        button = {
            ToggleFloatingActionButton(
                checked = expanded,
                onCheckedChange = onExpandedChange,
                containerColor = { fabContainerColor },
            ) {
                Icon(
                    imageVector = if (expanded) Icons.Filled.Close else Icons.Filled.Add,
                    contentDescription = stringResource(R.string.bookshelf_new_novel),
                )
            }
        },
    ) {
        FloatingActionButtonMenuItem(
            onClick = onBatchMode,
            text = { Text(stringResource(R.string.bookshelf_batch)) },
            icon = {
                Icon(
                    imageVector = Icons.Filled.Checklist,
                    contentDescription = stringResource(R.string.bookshelf_batch),
                )
            },
        )
        FloatingActionButtonMenuItem(
            onClick = onImportNovel,
            text = { Text(stringResource(R.string.bookshelf_import_book)) },
            icon = {
                Icon(
                    imageVector = Icons.Filled.FileDownload,
                    contentDescription = stringResource(R.string.bookshelf_import_book),
                )
            },
        )
        FloatingActionButtonMenuItem(
            onClick = onCreateNovel,
            text = { Text(stringResource(R.string.bookshelf_new_novel)) },
            icon = {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = stringResource(R.string.bookshelf_new_novel),
                )
            },
        )
    }
}

/** 新建作品弹窗。 */
@Composable
private fun CreateNovelDialog(
    coverUri: android.net.Uri?,
    onPickCover: () -> Unit,
    onDismiss: () -> Unit,
    onConfirm: (title: String, author: String) -> Unit,
) {
    var title by rememberSaveable { mutableStateOf("") }
    var author by rememberSaveable { mutableStateOf("") }
    val context = LocalContext.current
    ExpressiveFloatingDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.dialog_new_novel_title)) },
        text = {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .width(54.dp)
                            .aspectRatio(3f / 4f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(defaultCoverBrush()),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (coverUri == null) {
                            Icon(
                                imageVector = Icons.Filled.Image,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                                tint = Color.White.copy(alpha = 0.9f),
                            )
                        } else {
                            AsyncImage(
                                model = remember(coverUri) {
                                    ImageRequest.Builder(context)
                                        .data(coverUri)
                                        .diskCachePolicy(CachePolicy.DISABLED)
                                        .build()
                                },
                                imageLoader = remember(context) { YunmengImageLoader.get(context) },
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    TextButton(onClick = onPickCover) {
                        Text(
                            stringResource(
                                if (coverUri == null) R.string.bookshelf_cover_add else R.string.bookshelf_cover_change,
                            ),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(stringResource(R.string.dialog_new_novel_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = author,
                    onValueChange = { author = it },
                    label = { Text(stringResource(R.string.dialog_new_novel_author_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(title, author) },
                enabled = title.isNotBlank(),
            ) {
                Text(stringResource(R.string.action_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

/** 取导入文件的显示名，失败时回退为时间戳名称。 */
private fun queryDisplayName(context: android.content.Context, uri: android.net.Uri): String {
    val projection = arrayOf(android.provider.OpenableColumns.DISPLAY_NAME)
    return runCatching {
        context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                if (index >= 0) cursor.getString(index) else null
            } else {
                null
            }
        }
    }.getOrNull() ?: "导入作品.txt"
}