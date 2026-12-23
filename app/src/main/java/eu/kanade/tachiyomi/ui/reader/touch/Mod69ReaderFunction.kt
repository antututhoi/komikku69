package eu.kanade.tachiyomi.ui.reader.touch

import dev.icerock.moko.resources.StringResource
import tachiyomi.i18n.kmk.KMR

// KMK -->
/** 69 mod P2: everything a touch zone (tap, long press, double tap) can do. [id] is saved, so never change it. */
enum class Mod69ReaderFunction(val id: String, val titleRes: StringResource, val group: Group) {
    NOTHING("nothing", KMR.strings.mod69_fn_nothing, Group.PAGES),
    MENU("menu", KMR.strings.mod69_fn_menu, Group.MENUS),
    NEXT("next", KMR.strings.mod69_fn_next, Group.PAGES),
    PREV("prev", KMR.strings.mod69_fn_prev, Group.PAGES),
    LEFT("left", KMR.strings.mod69_fn_left, Group.PAGES),
    RIGHT("right", KMR.strings.mod69_fn_right, Group.PAGES),
    FIRST("first", KMR.strings.mod69_fn_first, Group.PAGES),
    LAST("last", KMR.strings.mod69_fn_last, Group.PAGES),
    BACK_2("back2", KMR.strings.mod69_fn_back2, Group.PAGES),
    FORWARD_2("fwd2", KMR.strings.mod69_fn_fwd2, Group.PAGES),
    BACK_5("back5", KMR.strings.mod69_fn_back5, Group.PAGES),
    FORWARD_5("fwd5", KMR.strings.mod69_fn_fwd5, Group.PAGES),
    BACK_10("back10", KMR.strings.mod69_fn_back10, Group.PAGES),
    FORWARD_10("fwd10", KMR.strings.mod69_fn_fwd10, Group.PAGES),
    RETURN("return", KMR.strings.mod69_fn_return, Group.PAGES),
    GOTO("goto", KMR.strings.mod69_fn_goto, Group.PAGES),
    NEXT_CHAPTER("nextch", KMR.strings.mod69_fn_nextch, Group.CHAPTERS),
    PREV_CHAPTER("prevch", KMR.strings.mod69_fn_prevch, Group.CHAPTERS),
    CHAPTER_LIST("chlist", KMR.strings.mod69_fn_chlist, Group.CHAPTERS),
    BOOKMARK_CHAPTER("bmch", KMR.strings.mod69_fn_bmch, Group.CHAPTERS),
    SHARE_CHAPTER("sharech", KMR.strings.mod69_fn_sharech, Group.CHAPTERS),
    SETTINGS("settings", KMR.strings.mod69_fn_settings, Group.MENUS),
    ALL_PAGES("allpages", KMR.strings.mod69_fn_allpages, Group.MENUS),
    PAGE_MENU("pagemenu", KMR.strings.mod69_fn_pagemenu, Group.MENUS),
    TOUCH_EDITOR("touch", KMR.strings.mod69_fn_touch, Group.MENUS),
    SHOW_ZONES("zones", KMR.strings.mod69_fn_zones, Group.MENUS),
    ENTRY("entry", KMR.strings.mod69_fn_entry, Group.MENUS),
    WEBVIEW("webview", KMR.strings.mod69_fn_webview, Group.MENUS),
    BROWSER("browser", KMR.strings.mod69_fn_browser, Group.MENUS),
    EXIT("exit", KMR.strings.mod69_fn_exit, Group.MENUS),
    BOOKMARK_EXIT("bmexit", KMR.strings.mod69_fn_bmexit, Group.MENUS),
    ZOOM_IN("zoomin", KMR.strings.mod69_fn_zoomin, Group.ZOOM),
    ZOOM_OUT("zoomout", KMR.strings.mod69_fn_zoomout, Group.ZOOM),
    FIT_SCREEN("fitscreen", KMR.strings.mod69_fn_fitscreen, Group.ZOOM),
    FIT_STRETCH("fitstretch", KMR.strings.mod69_fn_fitstretch, Group.ZOOM),
    FIT_WIDTH("fitwidth", KMR.strings.mod69_fn_fitwidth, Group.ZOOM),
    FIT_HEIGHT("fitheight", KMR.strings.mod69_fn_fitheight, Group.ZOOM),
    FIT_ORIGINAL("fitoriginal", KMR.strings.mod69_fn_fitoriginal, Group.ZOOM),
    FIT_SMART("fitsmart", KMR.strings.mod69_fn_fitsmart, Group.ZOOM),
    DIRECTION("direction", KMR.strings.mod69_fn_direction, Group.VIEW),
    STRIP("strip", KMR.strings.mod69_fn_strip, Group.VIEW),
    MODE_LTR("modeltr", KMR.strings.mod69_fn_modeltr, Group.VIEW),
    MODE_RTL("modertl", KMR.strings.mod69_fn_modertl, Group.VIEW),
    MODE_VERTICAL("modevert", KMR.strings.mod69_fn_modevert, Group.VIEW),
    MODE_WEBTOON("modeweb", KMR.strings.mod69_fn_modeweb, Group.VIEW),
    MODE_GAPS("modegaps", KMR.strings.mod69_fn_modegaps, Group.VIEW),
    LAYOUT_SINGLE("single", KMR.strings.mod69_fn_single, Group.VIEW),
    LAYOUT_DOUBLE("double", KMR.strings.mod69_fn_double, Group.VIEW),
    LAYOUT_AUTO("autolayout", KMR.strings.mod69_fn_autolayout, Group.VIEW),
    SHIFT("shift", KMR.strings.mod69_fn_shift, Group.VIEW),
    CROP("crop", KMR.strings.mod69_fn_crop, Group.VIEW),
    PANELS("panels", KMR.strings.mod69_fn_panels, Group.VIEW),
    AUTOSCROLL("autoscroll", KMR.strings.mod69_fn_autoscroll, Group.VIEW),
    ROTATE_FREE("rotfree", KMR.strings.mod69_fn_rotfree, Group.SCREEN),
    ROTATE_PORTRAIT("rotport", KMR.strings.mod69_fn_rotport, Group.SCREEN),
    ROTATE_LANDSCAPE("rotland", KMR.strings.mod69_fn_rotland, Group.SCREEN),
    BRIGHTER("brighter", KMR.strings.mod69_fn_brighter, Group.SCREEN),
    DARKER("darker", KMR.strings.mod69_fn_darker, Group.SCREEN),
    BRIGHTNESS_AUTO("brauto", KMR.strings.mod69_fn_brauto, Group.SCREEN),
    GREY("grey", KMR.strings.mod69_fn_grey, Group.SCREEN),
    INVERT("invert", KMR.strings.mod69_fn_invert, Group.SCREEN),
    COLOR_FILTER("colorfilter", KMR.strings.mod69_fn_colorfilter, Group.SCREEN),
    BACKGROUND("background", KMR.strings.mod69_fn_background, Group.SCREEN),
    FULLSCREEN("fullscreen", KMR.strings.mod69_fn_fullscreen, Group.SCREEN),
    SHARPEN("sharpen", KMR.strings.mod69_fn_sharpen, Group.SCREEN),
    BOOKMARK_PAGE("bmpage", KMR.strings.mod69_fn_bmpage, Group.PAGE),
    SAVE_PAGE("savepage", KMR.strings.mod69_fn_savepage, Group.PAGE),
    SHARE_PAGE("sharepage", KMR.strings.mod69_fn_sharepage, Group.PAGE),
    COPY_PAGE("copypage", KMR.strings.mod69_fn_copypage, Group.PAGE),
    COVER("cover", KMR.strings.mod69_fn_cover, Group.PAGE),
    TRANSLATE("translate", KMR.strings.mod69_fn_translate, Group.PAGE),
    AI_SHARPEN("aisharpen", KMR.strings.mod69_fn_aisharpen, Group.PAGE),
    HIDE_PAGE("hidepage", KMR.strings.mod69_fn_hidepage, Group.PAGE),
    RETRY("retry", KMR.strings.mod69_fn_retry, Group.PAGE),
    ;

    enum class Group(val titleRes: StringResource, val color: Long) {
        PAGES(KMR.strings.mod69_fn_group_pages, 0xCC2E7D32),
        CHAPTERS(KMR.strings.mod69_fn_group_chapters, 0xCCEF6C00),
        MENUS(KMR.strings.mod69_fn_group_menus, 0xCC95818D),
        ZOOM(KMR.strings.mod69_fn_group_zoom, 0xCC1565C0),
        VIEW(KMR.strings.mod69_fn_group_view, 0xCC6A1B9A),
        SCREEN(KMR.strings.mod69_fn_group_screen, 0xCC8D6E00),
        PAGE(KMR.strings.mod69_fn_group_page, 0xCCAD1457),
    }

    companion object {
        private val byId = entries.associateBy { it.id }

        fun of(id: String?): Mod69ReaderFunction? = id?.let(byId::get)
    }
}
// KMK <--
