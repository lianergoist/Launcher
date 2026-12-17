package dk.rpix.launcher.views

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.util.Size
import android.view.ViewGroup
import dk.rpix.launcher.helpers.WIDGET_HOST_ID
import dk.rpix.launcher.helpers.WidgetProviders
import dk.rpix.launcher.helpers.WidgetSync
import dk.rpix.launcher.models.HomeScreenGridItem

/**
 * Owns the widget views of the home screen: one view per widget ID, created once, moved and
 * resized when the layout changes, removed when its widget is gone. A widget ID is released only
 * when the user removes the widget ([release]).
 *
 * Before, the views were created in the draw pass behind one isFirstDraw flag, so a missed or
 * repeated pass could stack duplicates (#320), leave a widget behind (#64) or lose it (#146).
 * Step 3.2 of the plan.
 *
 * @param container the view the widget views are added to
 * @param placeView moves and sizes a view to its item's cells, and returns the size
 * @param isPlaceable false for widgets that do not fit the current grid
 * @param rebind gives an item a new widget ID and binds it again; it calls [place] or
 * [rebindEnded] when done
 * @param onLongPress called when a widget view is long pressed, with the item shown now
 * @param onIgnoredTouch called when a view swallows a touch, e.g. to hide the resize frame
 */
class WidgetController(
    context: Context,
    private val container: ViewGroup,
    private val placeView: (MyAppWidgetHostView, HomeScreenGridItem) -> Size,
    private val isPlaceable: (HomeScreenGridItem) -> Boolean,
    private val rebind: (HomeScreenGridItem) -> Unit,
    private val onLongPress: (HomeScreenGridItem, Float, Float) -> Unit,
    private val onIgnoredTouch: () -> Unit,
) {
    val host = MyAppWidgetHost(context, WIDGET_HOST_ID)
    val manager: AppWidgetManager = AppWidgetManager.getInstance(context)

    private val views = LinkedHashMap<Int, MyAppWidgetHostView>()
    private val items = HashMap<Int, HomeScreenGridItem>()
    private val rebinding = HashSet<Long>()

    val allViews: Collection<MyAppWidgetHostView>
        get() = views.values

    fun viewFor(widgetId: Int): MyAppWidgetHostView? = views[widgetId]

    private val context = context.applicationContext

    fun providerOf(item: HomeScreenGridItem): AppWidgetProviderInfo? =
        item.providerInfo ?: WidgetProviders.find(context, WidgetProviders.all(context), item)

    /** Makes the views match [allItems]: the items shown now, of any type. */
    fun sync(allItems: List<HomeScreenGridItem>) {
        val providers = WidgetProviders.all(context)
        fun providerFor(item: HomeScreenGridItem) =
            item.providerInfo ?: WidgetProviders.find(context, providers, item)

        val plan = WidgetSync.plan(
            shownIds = views.keys.toSet(),
            items = allItems,
            isPlaceable = isPlaceable,
            hasProvider = { providerFor(it) != null },
            isBound = { WidgetProviders.isSame(manager.getAppWidgetInfo(it.widgetId), providerFor(it)) },
            rebinding = rebinding,
        )

        plan.remove.forEach(::removeView)
        plan.move.forEach { item ->
            items[item.widgetId] = item
            views[item.widgetId]?.let { placeView(it, item) }
        }
        plan.create.forEach { item -> place(item, providerFor(item)!!) }
        plan.rebind.forEach { item ->
            rebinding += item.id!!
            rebind(item)
        }
    }

    /** Moves every view to its item's cells, e.g. while the pages are swiped. */
    fun layout() {
        views.forEach { (widgetId, view) -> items[widgetId]?.let { placeView(view, it) } }
    }

    /** Marks [item] as being bound, so [sync] does not start a second binding meanwhile. */
    fun rebindStarted(item: HomeScreenGridItem) {
        item.id?.let { rebinding += it }
    }

    fun rebindEnded(item: HomeScreenGridItem) {
        item.id?.let { rebinding -= it }
    }

    /** Shows the bound widget of [item], or moves its view if it has one already. */
    fun place(item: HomeScreenGridItem, provider: AppWidgetProviderInfo) {
        rebindEnded(item)
        items[item.widgetId] = item
        views[item.widgetId]?.let { view ->
            placeView(view, item)
            return
        }

        // the base context, else the widget's themes fail
        val baseContext = (container.context as? android.content.ContextWrapper)?.baseContext ?: container.context
        val view = host.createView(baseContext, item.widgetId, provider) as MyAppWidgetHostView
        view.tag = item.widgetId
        view.setAppWidget(item.widgetId, provider)
        view.longPressListener = { x, y -> onLongPress(items[item.widgetId] ?: item, x, view.y) }
        view.onIgnoreInterceptedListener = onIgnoredTouch

        val size = placeView(view, item)
        container.addView(view, size.width, size.height)
        views[item.widgetId] = view
    }

    /** Removes the view of [widgetId]; its ID stays allocated. */
    fun removeView(widgetId: Int) {
        views.remove(widgetId)?.let { container.removeView(it) }
        items.remove(widgetId)
    }

    /** Removes the view and gives the ID back to the system: only when the user removes the widget. */
    fun release(widgetId: Int) {
        removeView(widgetId)
        if (widgetId != -1) {
            host.deleteAppWidgetId(widgetId)
        }
    }

    /** Removes every view, e.g. when the grid size changes; the IDs stay, and [sync] shows them again. */
    fun clear() {
        views.values.forEach { container.removeView(it) }
        views.clear()
        items.clear()
    }
}
