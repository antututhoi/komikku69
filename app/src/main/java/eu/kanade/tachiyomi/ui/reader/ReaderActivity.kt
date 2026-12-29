package eu.kanade.tachiyomi.ui.reader

import android.Manifest
import android.annotation.SuppressLint
import android.app.assist.AssistContent
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.View.LAYER_TYPE_HARDWARE
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.getSystemService
import androidx.core.graphics.Insets
import androidx.core.net.toUri
import androidx.core.transition.doOnEnd
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.davemorrissey.labs.subscaleview.SubsamplingScaleImageView
import com.google.android.material.transition.platform.MaterialContainerTransform
import com.hippo.unifile.UniFile
import eu.kanade.core.util.ifSourcesLoaded
import eu.kanade.domain.base.BasePreferences
import eu.kanade.domain.chapter.mod69Name
import eu.kanade.domain.connections.service.ConnectionsPreferences
import eu.kanade.domain.manga.model.readingMode
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.presentation.reader.ChapterListDialog
import eu.kanade.presentation.reader.DisplayRefreshHost
import eu.kanade.presentation.reader.Mod69PageBookmarks
import eu.kanade.presentation.reader.OrientationSelectDialog
import eu.kanade.presentation.reader.ReaderContentOverlay
import eu.kanade.presentation.reader.ReaderPageActionsDialog
import eu.kanade.presentation.reader.ReaderPageIndicator
import eu.kanade.presentation.reader.ReadingModeSelectDialog
import eu.kanade.presentation.reader.appbars.NavBarType
import eu.kanade.presentation.reader.appbars.ReaderAppBars
import eu.kanade.presentation.reader.settings.ReaderSettingsDialog
import eu.kanade.presentation.theme.TachiyomiTheme
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.coil.TachiyomiImageDecoder
import eu.kanade.tachiyomi.data.connections.discord.DiscordRPCService
import eu.kanade.tachiyomi.data.connections.discord.ReaderData
import eu.kanade.tachiyomi.data.notification.NotificationReceiver
import eu.kanade.tachiyomi.data.notification.Notifications
import eu.kanade.tachiyomi.databinding.ReaderActivityBinding
import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.source.online.HttpSource
import eu.kanade.tachiyomi.ui.base.activity.BaseActivity
import eu.kanade.tachiyomi.ui.main.MainActivity
import eu.kanade.tachiyomi.ui.reader.ReaderViewModel.SetAsCoverResult.AddToLibraryFirst
import eu.kanade.tachiyomi.ui.reader.ReaderViewModel.SetAsCoverResult.Error
import eu.kanade.tachiyomi.ui.reader.ReaderViewModel.SetAsCoverResult.Success
import eu.kanade.tachiyomi.ui.reader.loader.HttpPageLoader
import eu.kanade.tachiyomi.ui.reader.model.ReaderChapter
import eu.kanade.tachiyomi.ui.reader.model.ReaderPage
import eu.kanade.tachiyomi.ui.reader.model.ViewerChapters
import eu.kanade.tachiyomi.ui.reader.setting.ReaderOrientation
import eu.kanade.tachiyomi.ui.reader.setting.ReaderPreferences
import eu.kanade.tachiyomi.ui.reader.setting.ReaderSettingsScreenModel
import eu.kanade.tachiyomi.ui.reader.setting.ReadingMode
import eu.kanade.tachiyomi.ui.reader.touch.Mod69Keys
import eu.kanade.tachiyomi.ui.reader.touch.Mod69ReaderFunction
import eu.kanade.tachiyomi.ui.reader.touch.Mod69TouchHelper
import eu.kanade.tachiyomi.ui.reader.viewer.Mod69ColorTools
import eu.kanade.tachiyomi.ui.reader.viewer.ReaderProgressIndicator
import eu.kanade.tachiyomi.ui.reader.viewer.pager.PagerConfig
import eu.kanade.tachiyomi.ui.reader.viewer.pager.PagerViewer
import eu.kanade.tachiyomi.ui.reader.viewer.pager.VerticalPagerViewer
import eu.kanade.tachiyomi.ui.reader.viewer.webtoon.WebtoonViewer
import eu.kanade.tachiyomi.ui.webview.WebViewActivity
import eu.kanade.tachiyomi.util.system.isNightMode
import eu.kanade.tachiyomi.util.system.openInBrowser
import eu.kanade.tachiyomi.util.system.toShareIntent
import eu.kanade.tachiyomi.util.system.toast
import eu.kanade.tachiyomi.util.view.setComposeContent
import exh.source.isEhBasedSource
import exh.util.defaultReaderType
import exh.util.mangaType
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableSet
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.sample
import kotlinx.coroutines.launch
import logcat.LogPriority
import tachiyomi.core.common.Constants
import tachiyomi.core.common.i18n.pluralStringResource
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.core.common.util.lang.launchIO
import tachiyomi.core.common.util.lang.launchNonCancellable
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.core.common.util.lang.withUIContext
import tachiyomi.core.common.util.system.UrlUtils
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.manga.model.MangaCover
import tachiyomi.domain.manga.model.asMangaCover
import tachiyomi.domain.source.service.SourceManager
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.i18n.sy.SYMR
import tachiyomi.presentation.core.util.collectAsState
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.io.ByteArrayOutputStream
import kotlin.time.Duration.Companion.seconds
import androidx.compose.ui.graphics.Color as ComposeColor

// KMK: open so Mod69ReaderWindowActivity can reuse it
open class ReaderActivity : BaseActivity() {

    companion object {

        fun newIntent(
            context: Context,
            mangaId: Long?,
            chapterId: Long?/* SY --> */,
            page: Int? = null, /* SY <-- */
        ): Intent {
            // KMK -->
            // 69 mod CMP-OT-2: chapters of novels from novel plugins open in the text reader
            if (mangaId != null && eu.kanade.tachiyomi.ui.mod69.novel.Mod69NovelChapterActivity.isNovel(mangaId)) {
                return eu.kanade.tachiyomi.ui.mod69.novel.Mod69NovelChapterActivity.newIntent(context, mangaId, chapterId)
            }
            // R20: a separate activity so it gets its own task (the main one is singleTask)
            val mod69OwnWindow = Injekt.get<ReaderPreferences>().mod69ReaderOwnWindow().get()
            val mod69Target = if (mod69OwnWindow) Mod69WindowStartActivity::class.java else ReaderActivity::class.java
            // KMK <--
            return Intent(context, /* KMK --> */ mod69Target /* KMK <-- */).apply {
                putExtra("manga", mangaId)
                putExtra("chapter", chapterId)
                // SY -->
                putExtra("page", page)
                // SY <--
                // KMK -->
                // R20: the reader as its own window in the recent apps list
                if (mod69OwnWindow) {
                    // the starter gives the new window its flags
                } else {
                    // KMK <--
                    addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    // KMK -->
                }
                // KMK <--
            }
        }
    }

    private val readerPreferences = Injekt.get<ReaderPreferences>()
    private val preferences = Injekt.get<BasePreferences>()

    // KMK -->
    val themeCoverBased = Injekt.get<UiPreferences>().themeCoverBased.get()
    // KMK <--

    // AM (CONNECTIONS) -->
    private val connectionsPreferences: ConnectionsPreferences = Injekt.get()
    // <-- AM (CONNECTIONS)

    lateinit var binding: ReaderActivityBinding

    val viewModel by viewModels<ReaderViewModel>()
    private var assistUrl: String? = null

    // SY -->
    private val sourceManager = Injekt.get<SourceManager>()
    // SY <--

    /**
     * Configuration at reader level, like background color or forced orientation.
     */
    private var config: ReaderConfig? = null

    private var menuToggleToast: Toast? = null
    private var readingModeToast: Toast? = null
    private val displayRefreshHost = DisplayRefreshHost()

    private val windowInsetsController by lazy { WindowInsetsControllerCompat(window, window.decorView) }

    private var loadingIndicator: ReaderProgressIndicator? = null

    var isScrollingThroughPages = false
        private set

    /**
     * Called when the activity is created. Initializes the presenter and configuration.
     */
    override fun onCreate(savedInstanceState: Bundle?) {
        registerSecureActivity(this)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(
                OVERRIDE_TRANSITION_OPEN,
                R.anim.shared_axis_x_push_enter,
                R.anim.shared_axis_x_push_exit,
            )
        } else {
            @Suppress("DEPRECATION")
            overridePendingTransition(R.anim.shared_axis_x_push_enter, R.anim.shared_axis_x_push_exit)
        }

        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        windowInsetsController.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE

        super.onCreate(savedInstanceState)

        binding = ReaderActivityBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.setComposeOverlay()
        // KMK -->
        if (this is Mod69ReaderWindowActivity) {
            Mod69Windows.closeOldest(this, readerPreferences.mod69ReaderWindowLimit().get())
        }
        // KMK <--

        if (viewModel.needsInit()) {
            val manga = intent.extras?.getLong("manga", -1) ?: -1L
            val chapter = intent.extras?.getLong("chapter", -1) ?: -1L
            // SY -->
            val page = intent.extras?.getInt("page", -1).takeUnless { it == -1 }
            // SY <--
            if (manga == -1L || chapter == -1L) {
                finish()
                return
            }
            NotificationReceiver.dismissNotification(this, manga.hashCode(), Notifications.ID_NEW_CHAPTERS)

            lifecycleScope.launchNonCancellable {
                val initResult = viewModel.init(manga, chapter/* SY --> */, page/* SY <-- */)
                if (!initResult.getOrDefault(false)) {
                    val exception = initResult.exceptionOrNull() ?: IllegalStateException("Unknown err")
                    withUIContext {
                        setInitialChapterError(exception)
                    }
                }
            }
        }

        config = ReaderConfig()
        setMenuVisibility(viewModel.state.value.menuVisible)

        // EXH -->
        enableExhAutoScroll()
        // EXH <--
        // KMK -->
        mod69WatchViewerSettings()
        // KMK <--

        // Finish when incognito mode is disabled
        preferences.incognitoMode.changes()
            .drop(1)
            .onEach { if (!it) finish() }
            .launchIn(lifecycleScope)

        viewModel.state
            .map { it.isLoadingAdjacentChapter }
            .distinctUntilChanged()
            .onEach(::setProgressDialog)
            .launchIn(lifecycleScope)

        viewModel.state
            .map { it.manga }
            .distinctUntilChanged()
            .filterNotNull()
            .onEach { updateViewer() }
            .launchIn(lifecycleScope)

        viewModel.state
            .map { it.viewerChapters }
            .distinctUntilChanged()
            .filterNotNull()
            .onEach(::setChapters)
            // KMK -->
            .onEach(::mod69FindHiddenPictures)
            // KMK <--
            .launchIn(lifecycleScope)

        viewModel.eventFlow
            .onEach { event ->
                when (event) {
                    ReaderViewModel.Event.ReloadViewerChapters -> {
                        viewModel.state.value.viewerChapters?.let(::setChapters)
                    }
                    ReaderViewModel.Event.PageChanged -> {
                        displayRefreshHost.flash()
                    }
                    is ReaderViewModel.Event.SetOrientation -> {
                        setOrientation(event.orientation)
                    }
                    is ReaderViewModel.Event.SavedImage -> {
                        onSaveImageResult(event.result)
                    }
                    is ReaderViewModel.Event.ShareImage -> {
                        onShareImageResult(event.uri, event.page /* SY --> */, event.secondPage /* SY <-- */)
                    }
                    is ReaderViewModel.Event.CopyImage -> {
                        onCopyImageResult(event.uri)
                    }
                    is ReaderViewModel.Event.SetCoverResult -> {
                        onSetAsCoverResult(event.result)
                    }
                }
            }
            .launchIn(lifecycleScope)
    }

    private fun ReaderActivityBinding.setComposeOverlay(): Unit = composeOverlay.setComposeContent {
        // KMK -->
        TachiyomiTheme(
            seedColor = seedColorState().takeIf { themeCoverBased },
            typography = MaterialTheme.typography.copy(
                bodyLarge = MaterialTheme.typography.bodySmall,
            ),
        ) {
            val context = LocalContext.current
            // KMK <--
            val state by viewModel.state.collectAsState()
            val showPageNumber by readerPreferences.showPageNumber.collectAsState()
            val settingsScreenModel = remember {
                ReaderSettingsScreenModel(
                    readerState = viewModel.state,
                    onChangeReadingMode = viewModel::setMangaReadingMode,
                    onChangeOrientation = viewModel::setMangaOrientationType,
                )
            }

            Box(modifier = Modifier.fillMaxSize()) {
                if (!state.menuVisible && showPageNumber) {
                    ReaderPageIndicator(
                        // SY -->
                        currentPage = state.currentPageText,
                        // SY <--
                        totalPages = state.totalPages,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding(),
                    )
                }

                // KMK --> 69 mod R12 / R14
                if (!state.menuVisible) {
                    eu.kanade.presentation.reader.Mod69ReadLine(
                        preferences = readerPreferences,
                        page = state.currentPage,
                        pages = state.totalPages,
                        isRightToLeft = state.viewer is eu.kanade.tachiyomi.ui.reader.viewer.pager.R2LPagerViewer,
                        modifier = Modifier.align(Alignment.BottomCenter),
                    )
                    eu.kanade.presentation.reader.Mod69ReaderInfoBar(
                        readerPreferences = readerPreferences,
                        mangaTitle = state.manga?.title,
                        chapterName = state.currentChapter?.chapter?.mod69Name,
                        chapterPosition = remember(state.currentChapter) { viewModel.mod69ChapterPosition() },
                        page = state.currentPage,
                        pages = state.totalPages,
                    )
                    eu.kanade.presentation.reader.Mod69ZoomButtons(
                        readerPreferences = readerPreferences,
                        onZoom = { factor ->
                            when (val v = state.viewer) {
                                is PagerViewer -> v.mod69ZoomBy(factor)
                                is WebtoonViewer -> v.mod69ZoomBy(factor)
                                else -> Unit
                            }
                        },
                    )
                }
                // KMK <--

                // KMK --> 69 mod R15 / N23
                if (!state.menuVisible) {
                    eu.kanade.presentation.reader.Mod69FloatingMenuButton(
                        readerPreferences = readerPreferences,
                        onClick = { toggleMenu() },
                        onLongClick = { mod69ThumbsOpen = true },
                        onDoubleClick = { mod69RunFunction(Mod69ReaderFunction.SHOW_ZONES) },
                    )
                }
                val mod69Preview by readerPreferences.mod69SliderPreview().collectAsState()
                if (mod69Preview && state.menuVisible && eu.kanade.presentation.reader.Mod69SliderDrag.dragging) {
                    state.currentChapter?.pages?.getOrNull(state.currentPage - 1)?.let { page ->
                        eu.kanade.presentation.reader.Mod69PageThumb(
                            page = page,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .size(width = 150.dp, height = 214.dp)
                                .clip(androidx.compose.foundation.shape.RoundedCornerShape(8.dp)),
                        )
                    }
                }
                if (mod69ThumbsOpen) {
                    eu.kanade.presentation.reader.Mod69PageThumbnailsDialog(
                        pages = state.currentChapter?.pages.orEmpty(),
                        currentIndex = state.currentPage - 1,
                        onPick = { index ->
                            mod69ThumbsOpen = false
                            moveToPageIndex(index)
                        },
                        onDismissRequest = { mod69ThumbsOpen = false },
                    )
                }
                // KMK <--

                ContentOverlay(state = state)

                // KMK -->
                if (!state.menuVisible && !mod69EditorOpen && !mod69AssignOpen) {
                    eu.kanade.presentation.reader.Mod69ZonesOverlay(readerPreferences, mod69ZoneRects, mod69Tapped)
                }
                // KMK <--

                AppBars(state = state)

                // KMK --> 69 mod P2
                // the zone names over the page show for a moment only while the panel is open, never under the editor
                val mod69PanelOpen = state.dialog is ReaderViewModel.Dialog.Settings
                val mod69Zones by readerPreferences.navigationModePager.collectAsState()
                val mod69ZonesStrip by readerPreferences.navigationModeWebtoon.collectAsState()
                LaunchedEffect(mod69PanelOpen, state.viewer, mod69Zones, mod69ZonesStrip, mod69EditorOpen) {
                    if (mod69PanelOpen) {
                        delay(1800)
                        binding.navigationOverlay.mod69Hide()
                    }
                }
                if (mod69EditorOpen || mod69AssignOpen) {
                    androidx.activity.compose.BackHandler { mod69CloseEditor() }
                    eu.kanade.presentation.reader.Mod69TouchEditorOverlay(
                        isAssigning = mod69AssignOpen,
                        onSwitch = { mod69OpenEditor(isAssigning = !mod69AssignOpen) },
                        preferences = readerPreferences,
                        navigationMode = if (state.viewer is WebtoonViewer) {
                            readerPreferences.navigationModeWebtoon
                        } else {
                            readerPreferences.navigationModePager
                        },
                        rightToLeft = state.viewer is eu.kanade.tachiyomi.ui.reader.viewer.pager.R2LPagerViewer,
                        onDone = ::mod69CloseEditor,
                    )
                }
                eu.kanade.presentation.reader.Mod69TouchOverlays(mod69Touch)
                eu.kanade.presentation.reader.Mod69LookUpOverlay(mod69LookUp, title = state.manga?.title.orEmpty())
                if (mod69PresetsOpen) {
                    eu.kanade.presentation.reader.Mod69PresetsDialog(readerPreferences) { mod69PresetsOpen = false }
                }
                mod69WallpaperPage?.let { page ->
                    eu.kanade.presentation.reader.Mod69WallpaperDialog(
                        onPick = {
                            mod69WallpaperPage = null
                            mod69SetWallpaper(page, it)
                        },
                        onDismissRequest = { mod69WallpaperPage = null },
                    )
                }
                if (mod69GotoOpen) {
                    eu.kanade.presentation.reader.Mod69GotoPageDialog(
                        pages = state.totalPages,
                        onPick = {
                            mod69GotoOpen = false
                            moveToPageIndex(it - 1)
                        },
                        onDismissRequest = { mod69GotoOpen = false },
                    )
                }
                // KMK <--
            }

            // KMK -->
            val externalStoragePermissionNotGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
                context.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) ==
                PackageManager.PERMISSION_DENIED
            val permissionRequester = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission(),
                onResult = {
                    toast(KMR.strings.permission_writing_external_storage_succeed)
                },
            )
            // KMK <--

            val onDismissRequest = viewModel::closeDialog
            when (state.dialog) {
                is ReaderViewModel.Dialog.Loading -> {
                    AlertDialog(
                        onDismissRequest = {},
                        confirmButton = {},
                        text = {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                CircularProgressIndicator(
                                    // KMK -->
                                    color = MaterialTheme.colorScheme.primary,
                                    // KMK <--
                                )
                                Text(stringResource(MR.strings.loading))
                            }
                        },
                    )
                }

                is ReaderViewModel.Dialog.Settings -> {
                    ReaderSettingsDialog(
                        onDismissRequest = onDismissRequest,
                        onShowMenus = { setMenuVisibility(true) },
                        onHideMenus = { setMenuVisibility(false) },
                        screenModel = settingsScreenModel,
                        // KMK --> 69 mod P1
                        onMod69Function = {
                            onDismissRequest()
                            mod69RunFunction(it)
                        },
                        onMod69OpenPage = { chapterId, pageIndex ->
                            onDismissRequest()
                            mod69OpenPage(chapterId, pageIndex)
                        },
                        onMod69OpenEntry = { mangaId, chapterId ->
                            startActivity(newIntent(this@ReaderActivity, mangaId, chapterId))
                            finish()
                        },
                        // KMK <--
                    )
                }

                is ReaderViewModel.Dialog.ReadingModeSelect -> {
                    ReadingModeSelectDialog(
                        onDismissRequest = onDismissRequest,
                        screenModel = settingsScreenModel,
                        onChange = { stringRes ->
                            menuToggleToast?.cancel()
                            if (!readerPreferences.showReadingMode.get()) {
                                menuToggleToast = toast(stringRes)
                            }
                        },
                    )
                }

                is ReaderViewModel.Dialog.OrientationModeSelect -> {
                    OrientationSelectDialog(
                        onDismissRequest = onDismissRequest,
                        screenModel = settingsScreenModel,
                        onChange = { stringRes ->
                            menuToggleToast?.cancel()
                            menuToggleToast = toast(stringRes)
                        },
                    )
                }

                is ReaderViewModel.Dialog.PageActions -> {
                    ReaderPageActionsDialog(
                        onDismissRequest = onDismissRequest,
                        onSetAsCover = viewModel::setAsCover,
                        onShare = viewModel::shareImage,
                        // SY -->
                        onSave = { extra ->
                            // KMK -->
                            if (externalStoragePermissionNotGranted) {
                                permissionRequester.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                            } else {
                                // KMK <--
                                // KMK -->
                                mod69Save { viewModel.saveImage(extra) }
                                // KMK <--
                            }
                        },
                        onShareCombined = viewModel::shareImages,
                        onSaveCombined = {
                            // KMK -->
                            if (externalStoragePermissionNotGranted) {
                                permissionRequester.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                            } else {
                                // KMK <--
                                // KMK -->
                                mod69Save { viewModel.saveImages() }
                                // KMK <--
                            }
                        },
                        hasExtraPage = (state.dialog as? ReaderViewModel.Dialog.PageActions)?.extraPage != null,
                        // KMK --> 69 mod R17
                        mod69MangaId = viewModel.manga?.id ?: -1L,
                        mod69ChapterId = state.currentChapter?.chapter?.id ?: -1L,
                        mod69ChapterName = state.currentChapter?.chapter?.mod69Name.orEmpty(),
                        mod69PageIndex = (state.dialog as? ReaderViewModel.Dialog.PageActions)?.page?.index ?: 0,
                        onMod69AllPages = { mod69ThumbsOpen = true },
                        onMod69Japanese = { mod69RunFunction(Mod69ReaderFunction.JAPANESE) },
                        // S5: hide a page for good
                        onMod69HidePage = {
                            (state.dialog as? ReaderViewModel.Dialog.PageActions)?.page?.let { page ->
                                Mod69HiddenPages.hide(page)
                                toast(KMR.strings.mod69_page_hidden)
                                mod69RefreshPages(page.index)
                            }
                        },
                        onMod69HidePicture = {
                            (state.dialog as? ReaderViewModel.Dialog.PageActions)?.page?.let(::mod69HidePicture)
                        },
                        mod69HiddenHere = Mod69HiddenPages.hiddenIn(state.currentChapter?.chapter?.id),
                        onMod69ShowPage = { index ->
                            state.currentChapter?.chapter?.id?.let { Mod69HiddenPages.show(it, index) }
                            mod69RefreshPages(index)
                        },
                        onMod69Translate = {
                            (state.dialog as? ReaderViewModel.Dialog.PageActions)?.page?.let { page ->
                                toast(KMR.strings.mod69_translate_started)
                                val lang = viewModel.manga?.source?.let { sourceManager.getOrStub(it).lang }.orEmpty()
                                lifecycleScope.launch {
                                    eu.kanade.tachiyomi.ui.reader.viewer.Mod69Translate.run(applicationContext, page, lang)
                                }
                            }
                        },
                        onMod69AiSharpen = {
                            (state.dialog as? ReaderViewModel.Dialog.PageActions)?.page?.let { page ->
                                toast(KMR.strings.mod69_ai_started)
                                lifecycleScope.launch {
                                    eu.kanade.tachiyomi.ui.reader.viewer.Mod69AiUpscale.run(applicationContext, page)
                                }
                            }
                        },
                        onMod69Jump = ::mod69OpenPage,
                        // KMK <--
                    )
                }

                is ReaderViewModel.Dialog.ChapterList -> {
                    var chapters by remember {
                        mutableStateOf(viewModel.getChapters().toImmutableList())
                    }
                    ChapterListDialog(
                        onDismissRequest = onDismissRequest,
                        screenModel = settingsScreenModel,
                        chapters = chapters,
                        onClickChapter = {
                            viewModel.loadNewChapterFromDialog(it)
                            onDismissRequest()
                        },
                        onBookmark = { chapter ->
                            viewModel.toggleBookmark(chapter.id, !chapter.bookmark)
                            chapters = chapters.map {
                                if (it.chapter.id == chapter.id) {
                                    it.copy(chapter = chapter.copy(bookmark = !chapter.bookmark))
                                } else {
                                    it
                                }
                            }.toImmutableList()
                        },
                        state.dateRelativeTime,
                        // KMK -->
                        onDownloadAction = { chapter, action ->
                            viewModel.handleDownloadAction(chapter, action)
                        },
                        // KMK <--
                    )
                }

                ReaderViewModel.Dialog.AutoScrollHelp -> AlertDialog(
                    onDismissRequest = onDismissRequest,
                    confirmButton = {
                        TextButton(onClick = onDismissRequest) {
                            Text(text = stringResource(MR.strings.action_ok))
                        }
                    },
                    title = { Text(text = stringResource(SYMR.strings.eh_autoscroll_help)) },
                    text = { Text(text = stringResource(SYMR.strings.eh_autoscroll_help_message)) },
                )

                ReaderViewModel.Dialog.BoostPageHelp -> AlertDialog(
                    onDismissRequest = onDismissRequest,
                    confirmButton = {
                        TextButton(onClick = onDismissRequest) {
                            Text(text = stringResource(MR.strings.action_ok))
                        }
                    },
                    title = { Text(text = stringResource(SYMR.strings.eh_boost_page_help)) },
                    text = { Text(text = stringResource(SYMR.strings.eh_boost_page_help_message)) },
                )

                ReaderViewModel.Dialog.RetryAllHelp -> AlertDialog(
                    onDismissRequest = onDismissRequest,
                    confirmButton = {
                        TextButton(onClick = onDismissRequest) {
                            Text(text = stringResource(MR.strings.action_ok))
                        }
                    },
                    title = { Text(text = stringResource(SYMR.strings.eh_retry_all_help)) },
                    text = { Text(text = stringResource(SYMR.strings.eh_retry_all_help_message)) },
                )
                // SY <--
                null -> {}
            }
        }
    }

    /**
     * Called when the activity is destroyed. Cleans up the viewer, configuration and any view.
     */
    override fun onDestroy() {
        super.onDestroy()
        // KMK -->
        if (isFinishing) eu.kanade.presentation.reader.Mod69BookmarkPictures.findPage = null
        // KMK <--
        viewModel.state.value.viewer?.destroy()
        config = null
        menuToggleToast?.cancel()
        readingModeToast?.cancel()
    }

    // KMK --> 69 mod: the name of this window on its picture in the recent apps
    private var mod69Strip: View? = null

    // next to another app on the screen the reader stays visible, so it never gets the name there
    private fun mod69ShowStrip(isLeaving: Boolean) {
        val isPicked = readerPreferences.mod69ReaderOwnWindow().get()
        val isShown = isLeaving && isPicked && !isFinishing && !isInMultiWindowMode && !isInPictureInPictureMode
        mod69Strip?.visibility = if (isShown) View.VISIBLE else View.INVISIBLE
    }

    override fun onTopResumedActivityChanged(isTopResumedActivity: Boolean) {
        super.onTopResumedActivityChanged(isTopResumedActivity)
        mod69ShowStrip(!isTopResumedActivity)
    }
    // KMK <--

    override fun onPause() {
        lifecycleScope.launchNonCancellable {
            viewModel.updateHistory()
        }
        // KMK -->
        mod69ShowStrip(true)
        // KMK <--

        // AM (DISCORD) -->
        // KMK -->
        isShown = false
        // KMK <--
        updateDiscordRPC(exitingReader = true)
        // <-- AM (DISCORD)

        super.onPause()
    }

    /**
     * Set menu visibility again on activity resume to apply immersive mode again if needed.
     * Helps with rotations.
     */
    override fun onResume() {
        super.onResume()
        // KMK -->
        eu.kanade.presentation.reader.Mod69BookmarkPictures.findPage = { chapterId, index ->
            viewModel.state.value.currentChapter?.takeIf { it.chapter.id == chapterId }?.pages?.getOrNull(index)
        }
        mod69Strip?.visibility = View.INVISIBLE
        // KMK <--
        viewModel.restartReadTimer()

        // AM (DISCORD) -->
        // KMK -->
        isShown = true
        // KMK <--
        updateDiscordRPC(exitingReader = false)
        // <-- AM (DISCORD)

        setMenuVisibility(viewModel.state.value.menuVisible)
    }

    /**
     * Called when the window focus changes. It sets the menu visibility to the last known state
     * to apply immersive mode again if needed.
     */
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            setMenuVisibility(viewModel.state.value.menuVisible)
        }
        // KMK --> 69 mod: some phones take the picture for the recent apps before they say that you left the reader,
        // but the focus is always gone by then. A dialog of the reader itself takes the focus too.
        if (hasFocus) {
            mod69ShowStrip(false)
        } else {
            window.decorView.post { if (!Mod69Windows.hasOwnFocus()) mod69ShowStrip(true) }
        }
        // KMK <--
    }

    override fun onProvideAssistContent(outContent: AssistContent) {
        super.onProvideAssistContent(outContent)
        assistUrl?.let { outContent.webUri = it.toUri() }
    }

    /**
     * Called when the user clicks the back key or the button on the toolbar. The call is
     * delegated to the presenter.
     */
    override fun finish() {
        viewModel.onActivityFinish()
        super.finish()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(
                OVERRIDE_TRANSITION_CLOSE,
                R.anim.shared_axis_x_pop_enter,
                R.anim.shared_axis_x_pop_exit,
            )
        } else {
            @Suppress("DEPRECATION")
            overridePendingTransition(R.anim.shared_axis_x_pop_enter, R.anim.shared_axis_x_pop_exit)
        }
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_N) {
            loadNextChapter()
            return true
        } else if (keyCode == KeyEvent.KEYCODE_P) {
            loadPreviousChapter()
            return true
        }
        return super.onKeyUp(keyCode, event)
    }

    /**
     * Dispatches a key event. If the viewer doesn't handle it, call the default implementation.
     */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        // KMK --> 69 mod P3: keys with a function of their own come first
        if (!viewModel.state.value.menuVisible && !mod69EditorOpen && !mod69AssignOpen) {
            Mod69Keys.parse(readerPreferences.mod69Keys().get())[event.keyCode]?.let { function ->
                val turnsPages = function == Mod69ReaderFunction.NEXT || function == Mod69ReaderFunction.PREV
                if (event.action == KeyEvent.ACTION_DOWN && (event.repeatCount == 0 || turnsPages)) mod69RunFunction(function)
                return true
            }
        }
        // KMK <--
        // KMK --> 69 mod N11: game controller buttons turn pages (R1 / A next, L1 / B previous, Start menu)
        val mapped = when (event.keyCode) {
            KeyEvent.KEYCODE_BUTTON_R1, KeyEvent.KEYCODE_BUTTON_A -> KeyEvent.KEYCODE_PAGE_DOWN
            KeyEvent.KEYCODE_BUTTON_L1, KeyEvent.KEYCODE_BUTTON_B -> KeyEvent.KEYCODE_PAGE_UP
            KeyEvent.KEYCODE_BUTTON_START -> KeyEvent.KEYCODE_MENU
            else -> null
        }
        if (mapped != null) {
            val handledPad = viewModel.state.value.viewer?.handleKeyEvent(KeyEvent(event.action, mapped)) ?: false
            if (handledPad) return true
        }
        // KMK <--
        val handled = viewModel.state.value.viewer?.handleKeyEvent(event) ?: false
        return handled || super.dispatchKeyEvent(event)
    }

    // KMK --> 69 mod P3 / P6
    val mod69Touch by lazy { eu.kanade.tachiyomi.ui.reader.touch.Mod69TouchHelper(this, readerPreferences) }

    fun mod69StartHold(region: eu.kanade.tachiyomi.ui.reader.viewer.ViewerNavigation.NavigationRegion): Boolean =
        !viewModel.state.value.menuVisible && mod69Touch.startHold(region)

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        val isFree = !viewModel.state.value.menuVisible && viewModel.state.value.dialog == null && !mod69EditorOpen && !mod69AssignOpen &&
            !mod69LookUp.isOpen
        return when (mod69Touch.onTouch(ev, isFree)) {
            Mod69TouchHelper.Result.PASS -> super.dispatchTouchEvent(ev)
            Mod69TouchHelper.Result.TAKE -> true
            Mod69TouchHelper.Result.TAKE_AND_CANCEL -> {
                val cancel = MotionEvent.obtain(ev)
                cancel.action = MotionEvent.ACTION_CANCEL
                super.dispatchTouchEvent(cancel)
                cancel.recycle()
                true
            }
        }
    }
    // KMK <--

    /**
     * Dispatches a generic motion event. If the viewer doesn't handle it, call the default
     * implementation.
     */
    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
        val handled = viewModel.state.value.viewer?.handleGenericMotionEvent(event) ?: false
        return handled || super.dispatchGenericMotionEvent(event)
    }

    @Composable
    private fun ContentOverlay(state: ReaderViewModel.State) {
        val flashOnPageChange by readerPreferences.flashOnPageChange.collectAsState()

        val colorOverlayEnabled by readerPreferences.colorFilter.collectAsState()
        val colorOverlay by readerPreferences.colorFilterValue.collectAsState()
        val colorOverlayMode by readerPreferences.colorFilterMode.collectAsState()
        val colorOverlayBlendMode = remember(colorOverlayMode) {
            ReaderPreferences.ColorFilterMode.getOrNull(colorOverlayMode)?.second
        }

        ReaderContentOverlay(
            brightness = state.brightnessOverlayValue,
            color = colorOverlay.takeIf { colorOverlayEnabled },
            colorBlendMode = colorOverlayBlendMode,
        )

        if (flashOnPageChange) {
            DisplayRefreshHost(hostState = displayRefreshHost)
        }
    }

    @Composable
    fun AppBars(state: ReaderViewModel.State) {
        if (!ifSourcesLoaded()) {
            return
        }

        val isHttpSource = viewModel.getSource() is HttpSource

        val cropBorderPaged by readerPreferences.cropBorders.collectAsState()
        val cropBorderWebtoon by readerPreferences.cropBordersWebtoon.collectAsState()
        // SY -->
        val readingMode = viewModel.getMangaReadingMode()
        val isPagerType = ReadingMode.isPagerType(readingMode)
        val isWebtoon = ReadingMode.WEBTOON.flagValue == readingMode
        val cropBorderContinuousVertical by readerPreferences.cropBordersContinuousVertical.collectAsState()
        val cropEnabled = if (isPagerType) {
            cropBorderPaged
        } else if (isWebtoon) {
            cropBorderWebtoon
        } else {
            cropBorderContinuousVertical
        }
        val readerBottomButtons by readerPreferences.readerBottomButtons.changes().map { it.toImmutableSet() }
            .collectAsState(persistentSetOf())
        val dualPageSplitPaged by readerPreferences.dualPageSplitPaged.collectAsState()

        val forceHorizontalSeekbar by readerPreferences.forceHorizontalSeekbar.collectAsState()
        val landscapeVerticalSeekbar by readerPreferences.landscapeVerticalSeekbar.collectAsState()
        val leftHandedVerticalSeekbar by readerPreferences.leftVerticalSeekbar.collectAsState()
        val configuration = LocalConfiguration.current
        val verticalSeekbarLandscape =
            configuration.orientation == Configuration.ORIENTATION_LANDSCAPE && landscapeVerticalSeekbar
        val verticalSeekbarHorizontal = configuration.orientation == Configuration.ORIENTATION_PORTRAIT
        val viewerIsVertical = (state.viewer is WebtoonViewer || state.viewer is VerticalPagerViewer)
        val showVerticalSeekbar =
            !forceHorizontalSeekbar && (verticalSeekbarLandscape || verticalSeekbarHorizontal) && viewerIsVertical
        val navBarType = when {
            !showVerticalSeekbar -> NavBarType.Bottom
            leftHandedVerticalSeekbar -> NavBarType.VerticalLeft
            else -> NavBarType.VerticalRight
        }
        // SY <--

        ReaderAppBars(
            visible = state.menuVisible,

            mangaTitle = state.manga?.title,
            chapterTitle = /* KMK --> */ state.currentChapter?.chapter?.mod69Name, /* KMK <-- */
            navigateUp = onBackPressedDispatcher::onBackPressed,
            onClickTopAppBar = ::openMangaScreen,
            bookmarked = state.bookmarked,
            onToggleBookmarked = viewModel::toggleChapterBookmark,
            onOpenInWebView = ::openChapterInWebView.takeIf { isHttpSource },
            onOpenInBrowser = ::openChapterInBrowser.takeIf { isHttpSource },
            onShare = ::shareChapter.takeIf { isHttpSource },

            viewer = state.viewer,
            onNextChapter = ::loadNextChapter,
            enabledNext = state.viewerChapters?.nextChapter != null,
            onPreviousChapter = ::loadPreviousChapter,
            enabledPrevious = state.viewerChapters?.prevChapter != null,
            currentPage = state.currentPage,
            totalPages = state.totalPages,
            onPageIndexChange = {
                isScrollingThroughPages = true
                moveToPageIndex(it)
            },

            readingMode = ReadingMode.fromPreference(
                viewModel.getMangaReadingMode(resolveDefault = false),
            ),
            onClickReadingMode = viewModel::openReadingModeSelectDialog,
            orientation = ReaderOrientation.fromPreference(
                viewModel.getMangaOrientation(resolveDefault = false),
            ),
            onClickOrientation = viewModel::openOrientationModeSelectDialog,
            cropEnabled = cropEnabled,
            onClickCropBorder = {
                val enabled = viewModel.toggleCropBorders()
                menuToggleToast?.cancel()
                menuToggleToast = toast(if (enabled) MR.strings.on else MR.strings.off)
            },
            onClickSettings = viewModel::openSettingsDialog,
            // SY -->
            isExhToolsVisible = state.ehUtilsVisible,
            onSetExhUtilsVisibility = viewModel::showEhUtils,
            isAutoScroll = state.autoScroll,
            isAutoScrollEnabled = state.isAutoScrollEnabled,
            onToggleAutoscroll = viewModel::toggleAutoScroll,
            autoScrollFrequency = state.ehAutoscrollFreq,
            onSetAutoScrollFrequency = viewModel::setAutoScrollFrequency,
            onClickAutoScrollHelp = viewModel::openAutoScrollHelpDialog,
            onClickRetryAll = ::exhRetryAll,
            onClickRetryAllHelp = viewModel::openRetryAllHelp,
            onClickBoostPage = ::exhBoostPage,
            onClickBoostPageHelp = viewModel::openBoostPageHelp,
            currentPageText = state.currentPageText,
            navBarType = navBarType,
            enabledButtons = readerBottomButtons,
            currentReadingMode = ReadingMode.fromPreference(
                viewModel.getMangaReadingMode(resolveDefault = true),
            ),
            dualPageSplitEnabled = dualPageSplitPaged,
            doublePages = state.doublePages,
            onClickChapterList = viewModel::openChapterListDialog,
            onClickPageLayout = {
                if (readerPreferences.pageLayout.get() == PagerConfig.PageLayout.AUTOMATIC) {
                    (viewModel.state.value.viewer as? PagerViewer)?.config?.let { config ->
                        config.doublePages = !config.doublePages
                        reloadChapters(config.doublePages, true)
                    }
                } else {
                    readerPreferences.pageLayout.set(1 - readerPreferences.pageLayout.get())
                }
            },
            onClickShiftPage = ::shiftDoublePages,
            // SY <--
        )
    }

    // KMK -->
    @Composable
    private fun seedColorState(): ComposeColor? {
        val state by viewModel.state.collectAsState()
        return state.manga?.asMangaCover()?.vibrantCoverColor?.let { ComposeColor(it) }
            ?: seedColorStatic()
    }

    private fun seedColorStatic(): ComposeColor? {
        return viewModel.manga?.asMangaCover()?.vibrantCoverColor?.let { ComposeColor(it) }
            ?: intent.extras?.getLong("manga")?.takeIf { it > 0 }
                ?.let { MangaCover.vibrantCoverColorMap[it] }
                ?.let { ComposeColor(it) }
    }
    // KMK <--

    // EXH -->
    private fun enableExhAutoScroll() {
        readerPreferences.autoscrollInterval.changes()
            .combine(viewModel.state.map { it.autoScroll }.distinctUntilChanged()) { interval, enabled ->
                interval.toDouble() to enabled
            }.mapLatest { (intervalFloat, enabled) ->
                if (enabled) {
                    repeatOnLifecycle(Lifecycle.State.STARTED) {
                        val interval = intervalFloat.seconds
                        while (true) {
                            if (!viewModel.state.value.menuVisible /* KMK --> */ &&
                                !eu.kanade.tachiyomi.ui.reader.viewer.webtoon.Mod69AutoscrollState.paused /* KMK <-- */
                            ) {
                                viewModel.state.value.viewer.let { v ->
                                    when (v) {
                                        // KMK --> 69 mod P7: random order / start again at the end
                                        is PagerViewer -> if (!mod69SlideJump()) v.moveToNext()
                                        // KMK <--
                                        is WebtoonViewer -> {
                                            if (readerPreferences.smoothAutoScroll.get()) {
                                                v.linearScroll(interval)
                                            } else {
                                                v.scrollDown()
                                            }
                                        }
                                    }
                                }
                                delay(interval)
                            } else {
                                delay(100)
                            }
                        }
                    }
                }
            }
            .launchIn(lifecycleScope)
    }

    private fun exhRetryAll() {
        var retried = 0

        viewModel.state.value.viewerChapters
            ?.currChapter
            ?.pages
            ?.forEachIndexed { _, page ->
                var shouldQueuePage = false
                if (page.status is Page.State.Error) {
                    shouldQueuePage = true
                } /*else if (page.status == Page.State.LoadPage ||
                                    page.status == Page.State.DownloadImage) {
                                // Do nothing
                            }*/

                if (shouldQueuePage) {
                    // KMK -->
                    // HttpPageLoader.retryPage marks the page as loading itself, so only the boosted current page
                    // needs Queue. Setting it before retryPage would let a queue worker take a leftover entry for the
                    // page in between and download it once more before the retry does.
                    if (page.chapter.pageLoader !is HttpPageLoader || page.index == exhCurrentpage()?.index) {
                        // KMK <--
                        page.status = Page.State.Queue
                        // KMK -->
                    }
                    // KMK <--
                } else {
                    return@forEachIndexed
                }

                // If we are using EHentai/ExHentai, get a new image URL
                viewModel.manga?.let { m ->
                    val src = sourceManager.get(m.source)
                    if (src?.isEhBasedSource() == true) {
                        page.imageUrl = null
                    }
                }

                val loader = page.chapter.pageLoader
                if (page.index == exhCurrentpage()?.index && loader is HttpPageLoader) {
                    loader.boostPage(page)
                } else {
                    loader?.retryPage(page)
                }

                retried++
            }

        toast(pluralStringResource(SYMR.plurals.eh_retry_toast, retried, retried))
    }

    private fun exhBoostPage() {
        viewModel.state.value.viewer ?: return
        val curPage = exhCurrentpage() ?: run {
            toast(SYMR.strings.eh_boost_page_invalid)
            return
        }

        if (curPage.status is Page.State.Error) {
            toast(SYMR.strings.eh_boost_page_errored)
        } else if (curPage.status == Page.State.LoadPage || curPage.status == Page.State.DownloadImage) {
            toast(SYMR.strings.eh_boost_page_downloading)
        } else if (curPage.status == Page.State.Ready) {
            toast(SYMR.strings.eh_boost_page_downloaded)
        } else {
            val loader = (viewModel.state.value.viewerChapters?.currChapter?.pageLoader as? HttpPageLoader)
            if (loader != null) {
                loader.boostPage(curPage)
                toast(SYMR.strings.eh_boost_boosted)
            } else {
                toast(SYMR.strings.eh_boost_invalid_loader)
            }
        }
    }

    private fun exhCurrentpage(): ReaderPage? {
        val viewer = viewModel.state.value.viewer
        val currentPage = (((viewer as? PagerViewer)?.currentPage ?: (viewer as? WebtoonViewer)?.currentPage) as? ReaderPage)?.index
        return currentPage?.let { viewModel.state.value.viewerChapters?.currChapter?.pages?.getOrNull(it) }
    }

    fun reloadChapters(doublePages: Boolean, force: Boolean = false) {
        val viewer = viewModel.state.value.viewer as? PagerViewer ?: return
        // KMK -->
        val wasDouble = viewModel.state.value.doublePages
        // KMK <--
        viewer.updateShifting()
        if (!force && viewer.config.autoDoublePages) {
            setDoublePageMode(viewer)
        } else {
            viewer.config.doublePages = doublePages
            viewModel.setDoublePages(viewer.config.doublePages)
        }
        val currentChapter = viewModel.state.value.currentChapter
        if (doublePages /* KMK --> */ && !wasDouble /* KMK <-- */) {
            // If we're moving from singe to double, we want the current page to be the first page
            // KMK --> the page number starts at 1, but the pages are counted from 0 here
            val currentPage = (viewModel.state.value.currentPage - 1).coerceAtLeast(0)
            // KMK <--
            viewer.config.shiftDoublePage = (
                currentPage + (currentChapter?.pages?.take(currentPage)?.count { it.fullPage || it.isolatedPage } ?: 0)
                ) % 2 != 0
        }
        viewModel.state.value.viewerChapters?.let {
            viewer.setChaptersInternal(it)
        }
    }

    private fun setDoublePageMode(viewer: PagerViewer) {
        val currentOrientation = resources.configuration.orientation
        // A paired holder renders only its first page in split mode, dropping the sibling.
        viewer.config.doublePages = currentOrientation == Configuration.ORIENTATION_LANDSCAPE &&
            !viewer.config.dualPageSplit
        viewModel.setDoublePages(viewer.config.doublePages)
    }

    private fun shiftDoublePages() {
        val viewer = viewModel.state.value.viewer as? PagerViewer ?: return
        viewer.config.let { config ->
            config.shiftDoublePage = !config.shiftDoublePage
            // KMK -->
            viewModel.state.value.manga?.id?.let { id ->
                val store = mod69ShiftStore().toMutableSet()
                if (config.shiftDoublePage) store.add(id.toString()) else store.remove(id.toString())
                getSharedPreferences("mod69_shift_double_page", MODE_PRIVATE).edit().putStringSet("ids", store).apply()
            }
            // KMK <--
            viewModel.state.value.viewerChapters?.let {
                viewer.updateShifting()
                viewer.setChaptersInternal(it)
                invalidateOptionsMenu()
            }
        }
    }
    // EXH <--

    /**
     * Sets the visibility of the menu according to [visible].
     */
    private fun setMenuVisibility(visible: Boolean) {
        viewModel.showMenus(visible)
        // KMK -->
        mod69StatusBarColour(visible)
        // KMK <--
        if (visible) {
            windowInsetsController.show(WindowInsetsCompat.Type.systemBars())
        } else if (readerPreferences.fullscreen.get()) {
            // KMK -->
            windowInsetsController.hide(mod69HiddenBars())
            // KMK <--
        }
    }

    /**
     * Called from the presenter when a manga is ready. Used to instantiate the appropriate viewer.
     */
    private fun updateViewer() {
        val prevViewer = viewModel.state.value.viewer
        val newViewer = ReadingMode.toViewer(
            viewModel.getMangaReadingMode(),
            this,
            // KMK -->
            seedColor = seedColorStatic()?.toArgb(),
            // KMK <--
        )

        if (window.sharedElementEnterTransition is MaterialContainerTransform) {
            // Wait until transition is complete to avoid crash on API 26
            window.sharedElementEnterTransition.doOnEnd {
                setOrientation(viewModel.getMangaOrientation())
            }
        } else {
            setOrientation(viewModel.getMangaOrientation())
        }

        // Destroy previous viewer if there was one
        if (prevViewer != null) {
            prevViewer.destroy()
            binding.viewerContainer.removeAllViews()
        }
        viewModel.onViewerLoaded(newViewer)
        updateViewerInset(readerPreferences.fullscreen.get(), readerPreferences.drawUnderCutout.get())
        binding.viewerContainer.addView(newViewer.getView())

        // SY -->
        if (newViewer is PagerViewer) {
            if (readerPreferences.pageLayout.get() == PagerConfig.PageLayout.AUTOMATIC) {
                setDoublePageMode(newViewer)
            }
            viewModel.state.value.lastShiftDoubleState?.let { newViewer.config.shiftDoublePage = it }
                // KMK --> 69 mod N28: the shift is remembered for each entry
                ?: run {
                    val mangaId = viewModel.state.value.manga?.id
                    if (mangaId != null && newViewer.config.doublePages && mod69ShiftStore().contains(mangaId.toString())) {
                        newViewer.config.shiftDoublePage = true
                    }
                }
            // already double from the start, so the first loading doesn't shift the pages
            viewModel.setDoublePages(newViewer.config.doublePages)
            // KMK <--
        }

        val manga = viewModel.state.value.manga
        val defaultReaderType = manga?.defaultReaderType(
            manga.mangaType(sourceName = sourceManager.get(manga.source)?.name),
        )
        if (
            readerPreferences.useAutoWebtoon.get() &&
            (manga?.readingMode?.toInt() ?: ReadingMode.DEFAULT.flagValue) == ReadingMode.DEFAULT.flagValue &&
            defaultReaderType != null &&
            defaultReaderType == ReadingMode.WEBTOON.flagValue
        ) {
            readingModeToast?.cancel()
            readingModeToast = toast(SYMR.strings.eh_auto_webtoon_snack)
        } else if (readerPreferences.showReadingMode.get()) {
            // SY <--
            showReadingModeToast(viewModel.getMangaReadingMode())
        }

        loadingIndicator = ReaderProgressIndicator(
            context = this,
            // KMK -->
            seedColor = seedColorStatic()?.toArgb(),
            // KMK <--
        )
        binding.readerContainer.addView(loadingIndicator)

        startPostponedEnterTransition()
    }

    private fun openMangaScreen() {
        viewModel.manga?.id?.let { id ->
            startActivity(
                Intent(this, MainActivity::class.java).apply {
                    action = Constants.SHORTCUT_MANGA
                    putExtra(Constants.MANGA_EXTRA, id)
                    addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
                },
            )
        }
    }

    private fun openChapterInWebView() {
        val manga = viewModel.manga ?: return
        val source = viewModel.getSource() ?: return
        assistUrl?.let {
            val intent = WebViewActivity.newIntent(this@ReaderActivity, it, source.id, manga.title)
            startActivity(intent)
        }
    }

    private fun openChapterInBrowser() {
        assistUrl?.let {
            openInBrowser(it.toUri(), forceDefaultBrowser = false)
        }
    }

    private fun shareChapter() {
        assistUrl?.let {
            val intent = it.toUri().toShareIntent(this, type = "text/plain")
            startActivity(intent)
        }
    }

    private fun showReadingModeToast(mode: Int) {
        try {
            readingModeToast?.cancel()
            readingModeToast = toast(ReadingMode.fromPreference(mode).stringRes)
        } catch (_: ArrayIndexOutOfBoundsException) {
            logcat(LogPriority.ERROR) { "Unknown reading mode: $mode" }
        }
    }

    /**
     * Called from the presenter whenever a new [viewerChapters] have been set. It delegates the
     * method to the current viewer, but also set the subtitle on the toolbar, and
     * hides or disables the reader prev/next buttons if there's a prev or next chapter
     */
    // KMK --> 69 mod FRK-03: look for hidden pictures in the chapters that are open
    private var mod69PictureRefresh: kotlinx.coroutines.Job? = null
    private val mod69PictureJobs = mutableMapOf<Long, kotlinx.coroutines.Job>()

    private fun mod69FindHiddenPictures(chapters: ViewerChapters) {
        val open = listOfNotNull(chapters.currChapter, chapters.nextChapter, chapters.prevChapter)
        val ids = open.mapNotNull { it.chapter.id }.toSet()
        mod69PictureJobs.keys.filter { it !in ids }.forEach { mod69PictureJobs.remove(it)?.cancel() }
        open.forEach { chapter ->
            val id = chapter.chapter.id ?: return@forEach
            if (mod69PictureJobs[id]?.isActive == true) return@forEach
            mod69PictureJobs[id] = lifecycleScope.launch {
                Mod69SamePicture.scan(chapter) {
                    // Several pages are often found shortly after each other: change the list once for all of them
                    mod69PictureRefresh?.cancel()
                    mod69PictureRefresh = lifecycleScope.launch {
                        kotlinx.coroutines.delay(150)
                        val shown = viewModel.state.value.viewerChapters ?: return@launch
                        val index = viewModel.state.value.currentPage - 1
                        val isOnScreenHidden = shown.currChapter.pages?.getOrNull(index)?.let(Mod69HiddenPages::isHidden) == true
                        if (isOnScreenHidden) mod69RefreshPages(index) else viewModel.state.value.viewer?.setChapters(shown)
                    }
                }
            }
        }
    }

    private fun mod69HidePicture(page: ReaderPage) {
        lifecycleScope.launch {
            when (Mod69SamePicture.hide(page, viewModel.manga?.title.orEmpty())) {
                Mod69SamePicture.Result.DONE -> {
                    toast(KMR.strings.mod69_picture_hidden)
                    mod69RefreshPages(page.index)
                    mod69PictureJobs.values.forEach { it.cancel() }
                    mod69PictureJobs.clear()
                    viewModel.state.value.viewerChapters?.let(::mod69FindHiddenPictures)
                }
                Mod69SamePicture.Result.TOO_EMPTY -> toast(KMR.strings.mod69_picture_too_empty)
                Mod69SamePicture.Result.FAILED -> toast(KMR.strings.mod69_picture_failed)
            }
        }
    }
    // KMK <--

    // KMK --> 69 mod S5: rebuild the page list after hiding / showing a page, then go to [index] or the next shown page
    private fun mod69RefreshPages(index: Int) {
        val chapters = viewModel.state.value.viewerChapters ?: return
        viewModel.state.value.viewer?.setChapters(chapters)
        val pages = chapters.currChapter.pages ?: return
        if (pages.isEmpty()) return
        moveToPageIndex(Mod69HiddenPages.nearestShown(pages, index))
    }
    // KMK <--

    @SuppressLint("RestrictedApi")
    private fun setChapters(viewerChapters: ViewerChapters) {
        binding.readerContainer.removeView(loadingIndicator)
        // SY -->
        val state = viewModel.state.value
        if (state.indexChapterToShift != null && state.indexPageToShift != null) {
            viewerChapters.currChapter.pages?.find {
                it.index == state.indexPageToShift && it.chapter.chapter.id == state.indexChapterToShift
            }?.let {
                (viewModel.state.value.viewer as? PagerViewer)?.updateShifting(it)
            }
            viewModel.setIndexChapterToShift(null)
            viewModel.setIndexPageToShift(null)
        } else if (state.lastShiftDoubleState != null) {
            val currentChapter = viewerChapters.currChapter
            (viewModel.state.value.viewer as? PagerViewer)?.config?.shiftDoublePage = (
                currentChapter.requestedPage +
                    (
                        currentChapter.pages?.take(currentChapter.requestedPage)
                            ?.count { it.fullPage || it.isolatedPage } ?: 0
                        )
                ) % 2 != 0
        }
        // SY <--

        viewModel.state.value.viewer?.setChapters(viewerChapters)

        // KMK --> 69 mod: chapter and title as the name of this window
        viewModel.manga?.let { manga ->
            val chapter = viewerChapters.currChapter.chapter
            if (mod69NamedChapter != chapter.id && !viewModel.incognitoMode) {
                mod69NamedChapter = chapter.id
                val label = Mod69Windows.chapterLabel(this, chapter.mod69Name, chapter.chapter_number.toDouble(), manga.title)
                lifecycleScope.launch { Mod69Windows.name(this@ReaderActivity, label, manga) }
                val strip = mod69Strip ?: Mod69Windows.strip(this, label).also { mod69Strip = it }
                (strip as? android.widget.TextView)?.text = label
            }
        }
        // KMK <--

        lifecycleScope.launchIO {
            viewModel.getChapterUrl()?.let { url ->
                assistUrl = url
            }
        }

        // AM (DISCORD) -->
        updateDiscordRPC(exitingReader = false)
        // <-- AM (DISCORD)
    }

    /**
     * Called from the presenter if the initial load couldn't load the pages of the chapter. In
     * this case the activity is closed and a toast is shown to the user.
     */
    private fun setInitialChapterError(error: Throwable) {
        logcat(LogPriority.ERROR, error)
        finish()
        toast(error.message)
    }

    /**
     * Called from the presenter whenever it's loading the next or previous chapter. It shows or
     * dismisses a non-cancellable dialog to prevent user interaction according to the value of
     * [show]. This is only used when the next/previous buttons on the toolbar are clicked; the
     * other cases are handled with chapter transitions on the viewers and chapter preloading.
     */
    private fun setProgressDialog(show: Boolean) {
        if (show) {
            viewModel.showLoadingDialog()
        } else {
            viewModel.closeDialog()
        }
    }

    /**
     * Moves the viewer to the given page [index]. It does nothing if the viewer is null or the
     * page is not found.
     */
    fun moveToPageIndex(index: Int) {
        val viewer = viewModel.state.value.viewer ?: return
        val currentChapter = viewModel.state.value.currentChapter ?: return
        val page = currentChapter.pages?.getOrNull(index) ?: return
        // KMK --> 69 mod P2: remember where a jump started, for "Go back to where I was"
        val now = android.os.SystemClock.elapsedRealtime()
        if (now - mod69LastJumpAt > 2000) {
            mod69ReturnTo = currentChapter.chapter.id to viewModel.state.value.currentPage - 1
        }
        mod69LastJumpAt = now
        // KMK <--
        viewer.moveToPage(page)
    }

    // KMK --> 69 mod D1: "ask every time" for saved pages
    private var mod69SaveThen: (() -> Unit)? = null
    private val mod69SavePicker = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        val save = mod69SaveThen
        mod69SaveThen = null
        if (uri != null && save != null) {
            eu.kanade.tachiyomi.data.saver.ImageSaver.mod69OnceFolder.set(uri.toString())
            save()
        }
    }

    private fun mod69Save(save: () -> Unit) {
        if (!readerPreferences.mod69SaveAsk().get()) return save()
        // saving needs the page this window was opened for, which is gone once the window closes
        val dialog = viewModel.state.value.dialog
        mod69SaveThen = {
            viewModel.mod69WithDialog(dialog, save)
        }
        mod69SavePicker.launch(null)
    }
    // KMK <--

    // KMK --> 69 mod P1 / P2
    private var mod69ReturnTo: Pair<Long?, Int>? = null
    private var mod69LastJumpAt = 0L
    private var mod69NamedChapter: Long? = null
    private val mod69LookUp by lazy { eu.kanade.presentation.reader.Mod69LookUpState(this) }
    private var mod69EditorOpen by mutableStateOf(false)
    private var mod69AssignOpen by mutableStateOf(false)

    /** The touch zones in use, 0 to 1 across the reader. The first one that contains the finger counts. */
    var mod69ZoneRects by mutableStateOf<List<android.graphics.RectF>>(emptyList())
    private var mod69Tapped by mutableStateOf<Pair<android.graphics.PointF, Long>?>(null)
    private var mod69GotoOpen by mutableStateOf(false)
    private var mod69PresetsOpen by mutableStateOf(false)
    private var mod69WallpaperPage by mutableStateOf<ReaderPage?>(null)

    /** The system bars that full screen hides. */
    private fun mod69HiddenBars() = when (readerPreferences.mod69FullKind().get()) {
        "status" -> WindowInsetsCompat.Type.statusBars()
        "nav" -> WindowInsetsCompat.Type.navigationBars()
        else -> WindowInsetsCompat.Type.systemBars()
    }

    private val mod69UsualLightBar by lazy { windowInsetsController.isAppearanceLightStatusBars }

    /** With a visible status bar over the page, its icons must stand out from the reader background. */
    private fun mod69StatusBarColour(menuVisible: Boolean) {
        val usual = mod69UsualLightBar
        val overPage = !menuVisible && readerPreferences.fullscreen.get() && readerPreferences.mod69FullKind().get() == "nav"
        windowInsetsController.isAppearanceLightStatusBars = if (overPage) {
            when (readerPreferences.readerTheme.get()) {
                0 -> true
                3 -> !isNightMode()
                4 -> androidx.core.graphics.ColorUtils.calculateLuminance(readerPreferences.mod69Background().get()) > 0.4
                else -> false
            }
        } else {
            usual
        }
    }

    /** One step of the automatic page turning. False = just turn to the next page. */
    private fun mod69SlideJump(): Boolean {
        val state = viewModel.state.value
        val last = state.currentChapter?.pages?.lastIndex ?: return false
        val now = state.currentPage - 1
        if (last < 1) return false
        if (readerPreferences.mod69SlideRandom().get()) {
            moveToPageIndex((0..last).filter { it != now }.random())
            return true
        }
        if (readerPreferences.mod69SlideRepeat().get() && now >= last) {
            moveToPageIndex(0)
            return true
        }
        return false
    }

    private fun mod69SetWallpaper(page: ReaderPage, where: Int) {
        val stream = page.stream ?: return
        lifecycleScope.launch {
            val done = withIOContext {
                runCatching {
                    stream().use { android.app.WallpaperManager.getInstance(applicationContext).setStream(it, null, true, where) }
                }.isSuccess
            }
            toast(if (done) KMR.strings.mod69_wall_done else KMR.strings.mod69_wall_failed)
        }
    }

    private fun mod69CloseEditor() {
        mod69EditorOpen = false
        mod69AssignOpen = false
        // the last choice reaches the reader a moment later and would show the zone names again
        binding.root.postDelayed({ if (!mod69EditorOpen && !mod69AssignOpen) binding.navigationOverlay.mod69IsBlocked = false }, 400)
    }

    private fun mod69OpenEditor(isAssigning: Boolean) {
        setMenuVisibility(false)
        binding.navigationOverlay.mod69IsBlocked = true
        mod69AssignOpen = isAssigning
        mod69EditorOpen = !isAssigning
    }

    /** 69 mod FRK-32: the finger is so near to the edge that it only holds the phone. */
    fun mod69IsAtEdge(event: MotionEvent): Boolean {
        val guard = readerPreferences.mod69EdgeGuard().get() * resources.displayMetrics.density
        if (guard <= 0f || viewModel.state.value.menuVisible) return false
        val room = window.decorView
        return event.x < guard || event.y < guard || event.x > room.width - guard || event.y > room.height - guard
    }

    /** The zone at [place] (0 to 1 across the reader) lights up. */
    fun mod69Flash(place: android.graphics.PointF) {
        if (readerPreferences.mod69ZonesFlash().get()) mod69Tapped = place to android.os.SystemClock.uptimeMillis()
    }

    private fun mod69OpenPage(chapterId: Long, pageIndex: Int) {
        if (chapterId == viewModel.state.value.currentChapter?.chapter?.id) {
            moveToPageIndex(pageIndex)
        } else {
            viewModel.getChapters().firstOrNull { it.chapter.id == chapterId }?.let {
                viewModel.loadNewChapterFromDialog(it.chapter)
                toast(stringResource(KMR.strings.mod69_go_to_page, pageIndex + 1))
            }
        }
    }

    /** These settings are only read when the reader pages are built, so build them again when one changes. */
    private fun mod69WatchViewerSettings() {
        val p = readerPreferences
        kotlinx.coroutines.flow.merge(
            p.mod69PageTransition().changes().drop(1),
            p.mod69SidewaysStrip().changes().drop(1),
            p.mod69PageFilter().changes().drop(1),
            p.mod69MaxZoom().changes().drop(1),
            p.mod69FilterStrength().changes().drop(1),
            p.mod69Levels().changes().drop(1),
            p.mod69ManualCrop().changes().drop(1),
            p.mod69CropOffset().changes().drop(1),
            p.mod69TurnSpeed().changes().drop(1),
            p.mod69WalkDistance().changes().drop(1),
            p.mod69StripGap().changes().drop(1),
            p.mod69PageShadow().changes().drop(1),
            p.mod69Background().changes().drop(1).filter { p.readerTheme.get() == 4 },
            p.mod69ProgressivePages().changes().drop(1),
            p.mod69LowMemory().changes().drop(1),
            p.longStripGapSmartScale.changes().drop(1),
            p.readerHideThreshold.changes().drop(1),
        )
            // sliders and presets change many times in a row, build the pages once
            .mapLatest { delay(120) }
            .onEach {
                val chapters = viewModel.state.value.viewerChapters ?: return@onEach
                chapters.currChapter.requestedPage = (viewModel.state.value.currentPage - 1).coerceAtLeast(0)
                updateViewer()
                setChapters(chapters)
            }
            .launchIn(lifecycleScope)
        p.mod69CutoutAvoidSideways().changes().drop(1)
            .onEach { updateViewerInset(p.fullscreen.get(), p.drawUnderCutout.get()) }
            .launchIn(lifecycleScope)
        p.mod69FullKind().changes().drop(1)
            .onEach {
                updateViewerInset(p.fullscreen.get(), p.drawUnderCutout.get())
                windowInsetsController.show(WindowInsetsCompat.Type.systemBars())
                if (p.fullscreen.get() && !viewModel.state.value.menuVisible) windowInsetsController.hide(mod69HiddenBars())
                mod69StatusBarColour(viewModel.state.value.menuVisible)
            }
            .launchIn(lifecycleScope)
        combine(p.mod69Gesture().changes(), p.mod69SwipeDistance().changes()) { _, _ -> }
            .onEach { (viewModel.state.value.viewer as? PagerViewer)?.mod69ReadGestures() }
            .launchIn(lifecycleScope)
    }

    private fun mod69Say(name: dev.icerock.moko.resources.StringResource, on: Boolean) {
        menuToggleToast?.cancel()
        val state = stringResource(if (on) MR.strings.on else MR.strings.off)
        menuToggleToast = toast("${stringResource(name)}: $state")
    }

    /** 69 mod P2: runs what the user chose for a touch zone (or a tile in the reader panel). */
    fun mod69RunFunction(function: Mod69ReaderFunction) {
        val state = viewModel.state.value
        val viewer = state.viewer ?: return
        val pager = viewer as? PagerViewer
        val strip = viewer as? WebtoonViewer
        val page = exhCurrentpage()
        val pages = state.currentChapter?.pages.orEmpty()
        val name = function.titleRes

        fun jump(steps: Int) {
            if (pages.isEmpty()) return
            val target = (state.currentPage - 1 + steps).coerceIn(0, pages.lastIndex)
            moveToPageIndex(Mod69HiddenPages.nearestShown(pages, target))
        }
        fun mode(mode: ReadingMode) {
            viewModel.setMangaReadingMode(mode)
            menuToggleToast?.cancel()
            menuToggleToast = toast(mode.stringRes)
        }
        fun scale(value: Int) {
            if (pager == null) {
                // in a strip on an upright phone "stretch" is the same as "fit height", and "smart" the same as "fit width"
                val fit = when (value) {
                    1 -> 1
                    2, 4 -> 4
                    5 -> 5
                    else -> 3
                }
                // chosen again: put the page back to that size after zooming by hand
                if (readerPreferences.mod69StripFit().get() == fit) strip?.mod69ApplyFit()
                readerPreferences.mod69StripFit().set(fit)
                menuToggleToast?.cancel()
                menuToggleToast = toast(ReaderPreferences.Mod69StripFits.first { it.first == fit }.second)
            } else {
                readerPreferences.imageScaleType.set(value)
                menuToggleToast?.cancel()
                menuToggleToast = toast(name)
            }
        }
        fun layout(value: Int) {
            if (pager == null) {
                toast(KMR.strings.mod69_only_paged)
            } else {
                readerPreferences.pageLayout.set(value)
                menuToggleToast?.cancel()
                menuToggleToast = toast(name)
            }
        }
        fun zoom(factor: Float) {
            pager?.mod69ZoomBy(factor)
            strip?.mod69ZoomBy(factor)
        }
        fun brightness(step: Int) {
            val start = if (readerPreferences.customBrightness.get()) readerPreferences.customBrightnessValue.get() else 40
            readerPreferences.customBrightnessValue.set((start + step).coerceIn(-75, 100))
            readerPreferences.customBrightness.set(true)
        }
        fun switch(preference: tachiyomi.core.common.preference.Preference<Boolean>) {
            preference.set(!preference.get())
            mod69Say(name, preference.get())
        }
        // the save / share / cover code works on the page of the open page menu
        fun onPage(action: () -> Unit) {
            page ?: return
            viewModel.openPageDialog(page)
            action()
            viewModel.closeDialog()
        }
        fun bookmarkPage(onlyAdd: Boolean) {
            val chapterId = page?.chapter?.chapter?.id ?: return
            val mangaId = viewModel.manga?.id ?: return
            val marks = Mod69PageBookmarks
            if (onlyAdd && marks.isBookmarked(mangaId, chapterId, page.index)) return
            val added = marks.toggle(Mod69PageBookmarks.Item(mangaId, chapterId, page.index, page.chapter.chapter.name))
            toast(if (added) KMR.strings.mod69_page_bookmark_added else KMR.strings.mod69_page_bookmark_removed)
        }

        when (function) {
            Mod69ReaderFunction.NOTHING -> Unit
            Mod69ReaderFunction.MENU -> toggleMenu()
            Mod69ReaderFunction.NEXT -> pager?.mod69Next() ?: strip?.scrollDown()
            Mod69ReaderFunction.PREV -> pager?.mod69Previous() ?: strip?.scrollUp()
            Mod69ReaderFunction.LEFT -> pager?.mod69MoveLeft() ?: strip?.scrollUp()
            Mod69ReaderFunction.RIGHT -> pager?.mod69MoveRight() ?: strip?.scrollDown()
            Mod69ReaderFunction.FIRST -> jump(-pages.size)
            Mod69ReaderFunction.LAST -> jump(pages.size)
            Mod69ReaderFunction.BACK_2 -> jump(-2)
            Mod69ReaderFunction.FORWARD_2 -> jump(2)
            Mod69ReaderFunction.BACK_5 -> jump(-5)
            Mod69ReaderFunction.FORWARD_5 -> jump(5)
            Mod69ReaderFunction.BACK_10 -> jump(-10)
            Mod69ReaderFunction.FORWARD_10 -> jump(10)
            Mod69ReaderFunction.RETURN -> {
                val target = mod69ReturnTo?.takeIf { it.first == state.currentChapter?.chapter?.id }
                if (target == null) {
                    toast(KMR.strings.mod69_nothing_to_return)
                } else {
                    mod69LastJumpAt = 0L
                    moveToPageIndex(target.second)
                }
            }
            Mod69ReaderFunction.GOTO -> mod69GotoOpen = true
            Mod69ReaderFunction.NEXT_CHAPTER -> if (state.viewerChapters?.nextChapter != null) loadNextChapter()
            Mod69ReaderFunction.PREV_CHAPTER -> if (state.viewerChapters?.prevChapter != null) loadPreviousChapter()
            Mod69ReaderFunction.CHAPTER_LIST -> viewModel.openChapterListDialog()
            Mod69ReaderFunction.BOOKMARK_CHAPTER -> {
                viewModel.toggleChapterBookmark()
                mod69Say(name, viewModel.state.value.bookmarked)
            }
            Mod69ReaderFunction.SHARE_CHAPTER -> shareChapter()
            Mod69ReaderFunction.SETTINGS -> viewModel.openSettingsDialog()
            Mod69ReaderFunction.ALL_PAGES -> mod69ThumbsOpen = true
            Mod69ReaderFunction.PAGE_MENU -> page?.let { onPageLongTap(it) }
            Mod69ReaderFunction.TOUCH_EDITOR -> {
                mod69OpenEditor(isAssigning = false)
            }
            Mod69ReaderFunction.TOUCH_ASSIGN -> mod69OpenEditor(isAssigning = true)
            Mod69ReaderFunction.SHOW_ZONES ->
                (pager?.config?.navigator ?: strip?.config?.navigator)?.let { binding.navigationOverlay.setNavigation(it, true) }
            Mod69ReaderFunction.ENTRY -> openMangaScreen()
            Mod69ReaderFunction.WEBVIEW -> openChapterInWebView()
            Mod69ReaderFunction.BROWSER -> openChapterInBrowser()
            Mod69ReaderFunction.EXIT -> finish()
            Mod69ReaderFunction.BOOKMARK_EXIT -> {
                bookmarkPage(onlyAdd = true)
                finish()
            }
            Mod69ReaderFunction.ZOOM_IN -> zoom(readerPreferences.mod69ZoomStep().get() / 100f)
            Mod69ReaderFunction.ZOOM_OUT -> zoom(100f / readerPreferences.mod69ZoomStep().get())
            Mod69ReaderFunction.FIT_SCREEN -> scale(1)
            Mod69ReaderFunction.FIT_STRETCH -> scale(2)
            Mod69ReaderFunction.FIT_WIDTH -> scale(3)
            Mod69ReaderFunction.FIT_HEIGHT -> scale(4)
            Mod69ReaderFunction.FIT_ORIGINAL -> scale(5)
            Mod69ReaderFunction.FIT_SMART -> scale(6)
            Mod69ReaderFunction.DIRECTION -> when (ReadingMode.fromPreference(viewModel.getMangaReadingMode())) {
                ReadingMode.LEFT_TO_RIGHT -> mode(ReadingMode.RIGHT_TO_LEFT)
                ReadingMode.RIGHT_TO_LEFT -> mode(ReadingMode.LEFT_TO_RIGHT)
                else -> toast(KMR.strings.mod69_only_paged)
            }
            Mod69ReaderFunction.STRIP -> if (pager != null) {
                mode(ReadingMode.WEBTOON)
            } else {
                val usual = readerPreferences.defaultReadingMode.get()
                mode(if (ReadingMode.isPagerType(usual)) ReadingMode.fromPreference(usual) else ReadingMode.RIGHT_TO_LEFT)
            }
            Mod69ReaderFunction.MODE_LTR -> mode(ReadingMode.LEFT_TO_RIGHT)
            Mod69ReaderFunction.MODE_RTL -> mode(ReadingMode.RIGHT_TO_LEFT)
            Mod69ReaderFunction.MODE_VERTICAL -> mode(ReadingMode.VERTICAL)
            Mod69ReaderFunction.MODE_WEBTOON -> mode(ReadingMode.WEBTOON)
            Mod69ReaderFunction.MODE_GAPS -> mode(ReadingMode.CONTINUOUS_VERTICAL)
            Mod69ReaderFunction.LAYOUT_SINGLE -> layout(PagerConfig.PageLayout.SINGLE_PAGE)
            Mod69ReaderFunction.LAYOUT_DOUBLE -> layout(PagerConfig.PageLayout.DOUBLE_PAGES)
            Mod69ReaderFunction.LAYOUT_AUTO -> layout(PagerConfig.PageLayout.AUTOMATIC)
            Mod69ReaderFunction.SHIFT -> shiftDoublePages()
            Mod69ReaderFunction.CROP -> mod69Say(name, viewModel.toggleCropBorders())
            Mod69ReaderFunction.PANELS -> switch(readerPreferences.mod69PanelMode())
            Mod69ReaderFunction.AUTOSCROLL -> {
                viewModel.toggleAutoScroll(!state.autoScroll)
                mod69Say(name, !state.autoScroll)
            }
            Mod69ReaderFunction.ROTATE_FREE -> viewModel.setMangaOrientationType(ReaderOrientation.FREE)
            Mod69ReaderFunction.ROTATE_PORTRAIT -> viewModel.setMangaOrientationType(ReaderOrientation.PORTRAIT)
            Mod69ReaderFunction.ROTATE_LANDSCAPE -> viewModel.setMangaOrientationType(ReaderOrientation.LANDSCAPE)
            Mod69ReaderFunction.BRIGHTER -> brightness(10)
            Mod69ReaderFunction.DARKER -> brightness(-10)
            Mod69ReaderFunction.BRIGHTNESS_AUTO -> readerPreferences.customBrightness.set(false)
            Mod69ReaderFunction.GREY -> switch(readerPreferences.grayscale)
            Mod69ReaderFunction.INVERT -> switch(readerPreferences.invertedColors)
            Mod69ReaderFunction.COLOR_FILTER -> switch(readerPreferences.colorFilter)
            Mod69ReaderFunction.BACKGROUND ->
                readerPreferences.readerTheme.set(if (readerPreferences.readerTheme.get() == 1) 0 else 1)
            Mod69ReaderFunction.FULLSCREEN -> switch(readerPreferences.fullscreen)
            Mod69ReaderFunction.SHARPEN -> {
                val filter = readerPreferences.mod69PageFilter()
                filter.set(if (filter.get() == "none") "sharpen" else "none")
                mod69Say(name, filter.get() != "none")
            }
            Mod69ReaderFunction.BOOKMARK_PAGE -> bookmarkPage(onlyAdd = false)
            Mod69ReaderFunction.SAVE_PAGE -> onPage { mod69Save { viewModel.saveImage(false) } }
            Mod69ReaderFunction.SHARE_PAGE -> onPage { viewModel.shareImage(false, false) }
            Mod69ReaderFunction.COPY_PAGE -> onPage { viewModel.shareImage(true, false) }
            Mod69ReaderFunction.COVER -> onPage { viewModel.setAsCover(false) }
            Mod69ReaderFunction.TRANSLATE -> page?.let {
                toast(KMR.strings.mod69_translate_started)
                val lang = viewModel.manga?.source?.let { id -> sourceManager.getOrStub(id).lang }.orEmpty()
                lifecycleScope.launch {
                    eu.kanade.tachiyomi.ui.reader.viewer.Mod69Translate.run(applicationContext, it, lang)
                }
            }
            Mod69ReaderFunction.AI_SHARPEN -> page?.let {
                toast(KMR.strings.mod69_ai_started)
                lifecycleScope.launch {
                    eu.kanade.tachiyomi.ui.reader.viewer.Mod69AiUpscale.run(applicationContext, it)
                }
            }
            Mod69ReaderFunction.HIDE_PAGE -> page?.let {
                Mod69HiddenPages.hide(it)
                toast(KMR.strings.mod69_page_hidden)
                mod69RefreshPages(it.index)
            }
            Mod69ReaderFunction.RETRY -> exhRetryAll()
            Mod69ReaderFunction.MAGNIFIER -> {
                setMenuVisibility(false)
                mod69Touch.startMagnifier()
            }
            Mod69ReaderFunction.BALLOON -> mod69Touch.findBalloon()
            Mod69ReaderFunction.JAPANESE -> {
                setMenuVisibility(false)
                mod69LookUp.open()
            }
            Mod69ReaderFunction.ROTATE_PAGE,
            Mod69ReaderFunction.FLIP_H,
            Mod69ReaderFunction.FLIP_V,
            -> if (pager == null || page == null) {
                toast(KMR.strings.mod69_only_paged)
            } else {
                val adjust = eu.kanade.tachiyomi.ui.reader.viewer.Mod69PageAdjust
                when (function) {
                    Mod69ReaderFunction.ROTATE_PAGE -> adjust.rotate(page)
                    Mod69ReaderFunction.FLIP_H -> adjust.mirror(page)
                    else -> adjust.flip(page)
                }
                pager.mod69ReloadPage(page)
            }
            Mod69ReaderFunction.WALLPAPER -> mod69WallpaperPage = page
            Mod69ReaderFunction.DAY_NIGHT -> {
                val dark = !isNightMode()
                val theme = if (dark) eu.kanade.domain.ui.model.ThemeMode.DARK else eu.kanade.domain.ui.model.ThemeMode.LIGHT
                uy.kohesive.injekt.Injekt.get<eu.kanade.domain.ui.UiPreferences>().themeMode.set(theme)
                eu.kanade.domain.ui.model.setAppCompatDelegateThemeMode(theme)
            }
            Mod69ReaderFunction.COLOR_TOOLS -> switch(readerPreferences.mod69ColorOn())
            Mod69ReaderFunction.PRESETS -> mod69PresetsOpen = true
        }
    }
    // KMK <--

    /**
     * Tells the presenter to load the next chapter and mark it as active. The progress dialog
     * should be automatically shown.
     */
    private fun loadNextChapter() {
        lifecycleScope.launch {
            viewModel.loadNextChapter()
            moveToPageIndex(0)
        }
    }

    /**
     * Tells the presenter to load the previous chapter and mark it as active. The progress dialog
     * should be automatically shown.
     */
    private fun loadPreviousChapter() {
        lifecycleScope.launch {
            viewModel.loadPreviousChapter()
            moveToPageIndex(0)
        }
    }

    /**
     * Called from the viewer whenever a [page] is marked as active. It updates the values of the
     * bottom menu and delegates the change to the presenter.
     */
    fun onPageSelected(page: ReaderPage, hasExtraPage: Boolean = false) {
        // SY -->
        val currentPageText = if (hasExtraPage) {
            val invertDoublePage = (viewModel.state.value.viewer as? PagerViewer)?.config?.invertDoublePages ?: false
            if ((resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_LTR) xor
                invertDoublePage
            ) {
                "${page.number}-${page.number + 1}"
            } else {
                "${page.number + 1}-${page.number}"
            }
        } else {
            "${page.number}"
        }
        // SY <--
        viewModel.onPageSelected(page, /* SY --> */ currentPageText, hasExtraPage /* SY <-- */)
    }

    /**
     * Called from the viewer whenever a [page] is long clicked. A bottom sheet with a list of
     * actions to perform is shown.
     */
    fun onPageLongTap(page: ReaderPage, /* SY --> */ extraPage: ReaderPage? = null /* SY <-- */) {
        viewModel.openPageDialog(page, /* SY --> */ extraPage /* SY <-- */)
    }

    /**
     * Called from the viewer when the given [chapter] should be preloaded. It should be called when
     * the viewer is reaching the beginning or end of a chapter or the transition page is active.
     */
    fun requestPreloadChapter(chapter: ReaderChapter) {
        lifecycleScope.launchIO { viewModel.preload(chapter) }
    }

    /**
     * Called from the viewer to toggle the visibility of the menu. It's implemented on the
     * viewer because each one implements its own touch and key events.
     */
    fun toggleMenu() {
        setMenuVisibility(!viewModel.state.value.menuVisible)
    }

    /**
     * Called from the viewer to show the menu.
     */
    fun showMenu() {
        if (!viewModel.state.value.menuVisible) {
            setMenuVisibility(true)
        }
    }

    /**
     * Called from the viewer to hide the menu.
     */
    fun hideMenu() {
        if (viewModel.state.value.menuVisible) {
            setMenuVisibility(false)
        }
    }

    /**
     * Called from the presenter when a page is ready to be shared. It shows Android's default
     * sharing tool.
     */
    fun onShareImageResult(uri: Uri, page: ReaderPage /* SY --> */, secondPage: ReaderPage? = null /* SY <-- */) {
        val manga = viewModel.manga ?: return
        val chapter = page.chapter.chapter

        val intent = uri.toShareIntent(
            context = applicationContext,
            message = // SY -->
            if (secondPage != null) {
                stringResource(
                    SYMR.strings.share_pages_info,
                    manga.title,
                    chapter.name,
                    if (resources.configuration.layoutDirection ==
                        View.LAYOUT_DIRECTION_LTR
                    ) {
                        "${page.number}-${page.number + 1}"
                    } else {
                        "${page.number + 1}-${page.number}"
                    },
                )
            } else {
                // SY <--
                stringResource(MR.strings.share_page_info, manga.title, chapter.name, page.number)
            },
        )
        startActivity(intent)
    }

    private fun onCopyImageResult(uri: Uri) {
        val clipboardManager = applicationContext.getSystemService<ClipboardManager>() ?: return
        val clipData = ClipData.newUri(applicationContext.contentResolver, "", uri)
        clipboardManager.setPrimaryClip(clipData)
    }

    /**
     * Called from the presenter when a page is saved or fails. It shows a message or logs the
     * event depending on the [result].
     */
    private fun onSaveImageResult(result: ReaderViewModel.SaveImageResult) {
        when (result) {
            is ReaderViewModel.SaveImageResult.Success -> {
                toast(MR.strings.picture_saved)
            }
            is ReaderViewModel.SaveImageResult.Error -> {
                logcat(LogPriority.ERROR, result.error)
            }
        }
    }

    /**
     * Called from the presenter when a page is set as cover or fails. It shows a different message
     * depending on the [result].
     */
    private fun onSetAsCoverResult(result: ReaderViewModel.SetAsCoverResult) {
        toast(
            when (result) {
                Success -> MR.strings.cover_updated
                AddToLibraryFirst -> MR.strings.notification_first_add_to_library
                Error -> MR.strings.notification_cover_update_failed
            },
        )
    }

    /**
     * Forces the user preferred [orientation] on the activity.
     */
    private fun setOrientation(orientation: Int) {
        val newOrientation = ReaderOrientation.fromPreference(orientation)
        if (newOrientation.flag != requestedOrientation) {
            requestedOrientation = newOrientation.flag
        }
    }

    // KMK -->
    // KMK --> 69 mod R18: the "All pages" picture grid
    private var mod69ThumbsOpen by mutableStateOf(false)
    // KMK <--

    private fun mod69ShiftStore(): Set<String> =
        getSharedPreferences("mod69_shift_double_page", MODE_PRIVATE).getStringSet("ids", emptySet()).orEmpty()

    // KMK <--

    /**
     * Updates viewer inset depending on fullscreen reader preferences.
     */
    private fun updateViewerInset(fullscreen: Boolean, drawUnderCutout: Boolean) {
        if (!::binding.isInitialized) return
        val view = binding.viewerContainer

        view.applyInsetsPadding(ViewCompat.getRootWindowInsets(view), fullscreen, drawUnderCutout)
        ViewCompat.setOnApplyWindowInsetsListener(view) { view, windowInsets ->
            view.applyInsetsPadding(windowInsets, fullscreen, drawUnderCutout)
            windowInsets
        }
    }

    private fun View.applyInsetsPadding(
        windowInsets: WindowInsetsCompat?,
        fullscreen: Boolean,
        drawUnderCutout: Boolean,
    ) {
        val insets = when {
            !fullscreen -> windowInsets?.getInsets(WindowInsetsCompat.Type.systemBars())
            !drawUnderCutout -> windowInsets?.getInsets(WindowInsetsCompat.Type.displayCutout())
            // KMK --> 69 mod R5: avoid the notch only when the phone is sideways
            readerPreferences.mod69CutoutAvoidSideways().get() &&
                resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE ->
                windowInsets?.getInsets(WindowInsetsCompat.Type.displayCutout())
            // KMK <--
            else -> null
        }
            ?: Insets.NONE

        // KMK --> 69 mod P7: a bar that stays visible in full screen must not cover the page
        val shown = when (readerPreferences.mod69FullKind().get()) {
            "status" -> WindowInsetsCompat.Type.navigationBars()
            "nav" -> WindowInsetsCompat.Type.statusBars()
            else -> null
        }
        if (fullscreen && shown != null) {
            val bar = Insets.max(insets, windowInsets?.getInsets(shown) ?: Insets.NONE)
            setPadding(bar.left, bar.top, bar.right, bar.bottom)
            return
        }
        // KMK <--
        setPadding(insets.left, insets.top, insets.right, insets.bottom)
    }

    /**
     * Class that handles the user preferences of the reader.
     */
    private inner class ReaderConfig {

        private fun getCombinedPaint(grayscale: Boolean, invertedColors: Boolean): Paint {
            return Paint().apply {
                colorFilter = ColorMatrixColorFilter(
                    ColorMatrix().apply {
                        if (grayscale) {
                            setSaturation(0f)
                        }
                        // KMK --> 69 mod P4
                        Mod69ColorTools.matrix(readerPreferences)?.let(::postConcat)
                        // KMK <--
                        if (invertedColors) {
                            postConcat(
                                ColorMatrix(
                                    floatArrayOf(
                                        -1f, 0f, 0f, 0f, 255f,
                                        0f, -1f, 0f, 0f, 255f,
                                        0f, 0f, -1f, 0f, 255f,
                                        0f, 0f, 0f, 1f, 0f,
                                    ),
                                ),
                            )
                        }
                    },
                )
            }
        }

        private val grayBackgroundColor = Color.rgb(0x20, 0x21, 0x25)

        /*
         * Initializes the reader subscriptions.
         */
        init {
            // KMK -->
            combine(readerPreferences.readerTheme.changes(), readerPreferences.mod69Background().changes()) { theme, _ -> theme }
                // KMK <--
                .onEach { theme ->
                    binding.readerContainer.setBackgroundColor(
                        when (theme) {
                            0 -> Color.WHITE
                            2 -> grayBackgroundColor
                            3 -> automaticBackgroundColor()
                            // KMK -->
                            4 -> readerPreferences.mod69Background().get()
                            // KMK <--
                            else -> Color.BLACK
                        },
                    )
                }
                .launchIn(lifecycleScope)

            preferences.displayProfile.changes()
                .onEach { setDisplayProfile(it) }
                .launchIn(lifecycleScope)

            // KMK --> 69 mod FRK-02
            readerPreferences.mod69ScreenHz().changes()
                .onEach { eu.kanade.tachiyomi.util.system.Mod69ScreenHz.apply(this@ReaderActivity, it) }
                .launchIn(lifecycleScope)
            // KMK <--

            readerPreferences.keepScreenOn.changes()
                .onEach(::setKeepScreenOn)
                .launchIn(lifecycleScope)

            readerPreferences.customBrightness.changes()
                .onEach(::setCustomBrightness)
                .launchIn(lifecycleScope)

            combine(
                readerPreferences.grayscale.changes(),
                readerPreferences.invertedColors.changes(),
                // KMK -->
                Mod69ColorTools.changes(readerPreferences),
            ) { grayscale, invertedColors, _ -> grayscale to invertedColors }
                // KMK <--
                .onEach { (grayscale, invertedColors) ->
                    setLayerPaint(grayscale, invertedColors)
                }
                .launchIn(lifecycleScope)

            combine(
                readerPreferences.fullscreen.changes(),
                readerPreferences.drawUnderCutout.changes(),
            ) { fullscreen, drawUnderCutout -> fullscreen to drawUnderCutout }
                .onEach { (fullscreen, drawUnderCutout) ->
                    updateViewerInset(fullscreen, drawUnderCutout)
                }
                .launchIn(lifecycleScope)

            // SY -->
            readerPreferences.pageLayout.changes()
                .drop(1)
                .onEach {
                    viewModel.setDoublePages(
                        (viewModel.state.value.viewer as? PagerViewer)
                            ?.config
                            ?.doublePages
                            ?: false,
                    )
                }
                .launchIn(lifecycleScope)

            readerPreferences.dualPageSplitPaged.changes()
                .drop(1)
                .onEach {
                    if (viewModel.state.value.viewer !is PagerViewer) return@onEach
                    reloadChapters(
                        !it &&
                            when (readerPreferences.pageLayout.get()) {
                                PagerConfig.PageLayout.DOUBLE_PAGES -> true
                                PagerConfig.PageLayout.AUTOMATIC ->
                                    resources.configuration.orientation ==
                                        Configuration.ORIENTATION_LANDSCAPE
                                else -> false
                            },
                        true,
                    )
                }
                .launchIn(lifecycleScope)
            // SY <--
        }

        /**
         * Picks background color for [ReaderActivity] based on light/dark theme preference
         */
        private fun automaticBackgroundColor(): Int {
            return if (baseContext.isNightMode()) {
                grayBackgroundColor
            } else {
                Color.WHITE
            }
        }

        /**
         * Sets the display profile to [path].
         */
        private fun setDisplayProfile(path: String) {
            val file = UniFile.fromUri(baseContext, path.toUri())
            if (file != null && file.exists()) {
                val inputStream = file.openInputStream()
                val outputStream = ByteArrayOutputStream()
                inputStream.use { input ->
                    outputStream.use { output ->
                        input.copyTo(output)
                    }
                }
                val data = outputStream.toByteArray()
                SubsamplingScaleImageView.setDisplayProfile(data)
                TachiyomiImageDecoder.displayProfile = data
            }
        }

        /**
         * Sets the keep screen on mode according to [enabled].
         */
        private fun setKeepScreenOn(enabled: Boolean) {
            if (enabled) {
                window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            } else {
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }

        /**
         * Sets the custom brightness overlay according to [enabled].
         */
        private fun setCustomBrightness(enabled: Boolean) {
            if (enabled) {
                readerPreferences.customBrightnessValue.changes()
                    .sample(100)
                    .onEach(::setCustomBrightnessValue)
                    .launchIn(lifecycleScope)
            } else {
                setCustomBrightnessValue(0)
            }
        }

        /**
         * Sets the brightness of the screen. Range is [-75, 100].
         * From -75 to -1 a semi-transparent black view is overlaid with the minimum brightness.
         * From 1 to 100 it sets that value as brightness.
         * 0 sets system brightness and hides the overlay.
         */
        private fun setCustomBrightnessValue(value: Int) {
            // Calculate and set reader brightness.
            val readerBrightness = when {
                value > 0 -> {
                    value / 100f
                }
                value < 0 -> {
                    0.01f
                }
                else -> WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
            }
            window.attributes = window.attributes.apply { screenBrightness = readerBrightness }

            viewModel.setBrightnessOverlayValue(value)
        }
        private fun setLayerPaint(grayscale: Boolean, invertedColors: Boolean) {
            // KMK -->
            val mod69Colours = Mod69ColorTools.matrix(readerPreferences) != null
            Mod69ColorTools.applyShader(binding.viewerContainer, readerPreferences)
            val paint = if (grayscale || invertedColors || mod69Colours) getCombinedPaint(grayscale, invertedColors) else null
            // KMK <--
            binding.viewerContainer.setLayerType(LAYER_TYPE_HARDWARE, paint)
        }
    }

    // KMK -->
    /** Between onResume and onPause. The lifecycle's own state only becomes resumed after onResume returns. */
    private var isShown = false

    /**
     * Updates the Discord Rich Presence (RPC) status based on the current reader activity.
     *
     * @param exitingReader A boolean flag indicating whether the user is exiting the reader.
     * If true, the Discord RPC status is set to the last used screen.
     * If false, the Discord RPC status is set to the current reader activity, displaying details such as the manga title, chapter number, and chapter title.
     */
    private fun updateDiscordRPC(exitingReader: Boolean) {
        // Recreated by Android, for example when the screen rotates: the new reader shows the chapter again,
        // and the app screen would flash on the profile in between
        if (exitingReader && isChangingConfigurations) return
        // A chapter can still load after the reader was left. Showing it then would replace the update sent on leaving,
        // and it would be remembered as still open. onResume shows it when the user comes back.
        if (!exitingReader && !isShown) return

        val enabled = connectionsPreferences.enableDiscordRPC.get()
        // Built here, not in the coroutine, so it's numbered and remembered at once, see RememberedReader.
        // Nothing to show until the chapter is loaded.
        val readerData = if (!exitingReader && enabled) discordReaderData() ?: return else null
        // Must be called before launching, or leaving could be overtaken by an earlier update. Also forgotten while
        // Rich Presence is off, so turning it on doesn't bring back a chapter that was left or read before another one.
        val update = DiscordRPCService.newReaderUpdate(readerData)

        if (!enabled) return

        DiscordRPCService.discordScope.launchIO {
            try {
                if (readerData != null) {
                    DiscordRPCService.setReaderActivity(this@ReaderActivity, readerData, update = update)
                } else {
                    with(DiscordRPCService) {
                        setScreen(this@ReaderActivity, update = update)
                    }
                }
            } catch (e: Exception) {
                logcat(LogPriority.ERROR) { "Error updating Discord RPC: ${e.message}" }
            }
        }
    }

    /** What Rich Presence shows for the chapter being read, or null while it isn't loaded yet. */
    private fun discordReaderData(): ReaderData? {
        val manga = viewModel.manga ?: return null
        val chapter = viewModel.currentChapter ?: return null

        return ReaderData(
            incognitoMode = viewModel.incognitoMode || viewModel.isNsfwForDiscord(manga.id),
            mangaId = manga.id,
            mangaTitle = manga.ogTitle,
            thumbnailUrl = manga.thumbnailUrl.takeIf { UrlUtils.isOnlineUrl(it) } ?: manga.ogThumbnailUrl,
            chapterNumber = if (connectionsPreferences.useChapterTitles.get()) {
                chapter.name
            } else {
                chapter.chapterNumber.toString()
            },
            startTimestamp = System.currentTimeMillis(),
        )
    }
    // KMK <--
}
