package dk.rpix.launcher.helpers

import dk.rpix.launcher.models.HomeScreenGridItem

/**
 * Decides what the widget views on the home screen must do to match the stored items: one view
 * per widget ID, created once, moved when the layout changes, removed when its widget is gone.
 *
 * Kept free of Android views so it can be tested on the JVM; [WidgetController] carries it out.
 * Step 3.2 of the plan.
 */
object WidgetSync {
    data class Plan(
        /** Bound to their provider, but without a view yet. */
        val create: List<HomeScreenGridItem>,
        /** Shown already: their views only need to follow position and size. */
        val move: List<HomeScreenGridItem>,
        /**
         * Their stored ID is not bound to their provider, e.g. after restoring a backup (#146):
         * they need a new ID, bound again. At most once per item until it is placed.
         */
        val rebind: List<HomeScreenGridItem>,
        /** Views whose widget is gone, not placeable or without a provider now. */
        val remove: Set<Int>,
    )

    /**
     * @param shownIds the widget IDs that have a view now
     * @param items the home screen items, of any type
     * @param isPlaceable false for widgets that do not fit the current grid
     * @param hasProvider false while the app that provides the widget is missing, e.g. during an
     * update or on an unmounted SD card. Such a widget keeps its row and its ID; it is deleted
     * only when the app is really uninstalled ([AppSync.packageRemoved]).
     * @param isBound true if the item's widget ID is bound to the item's provider
     * @param rebinding IDs of items whose rebinding has started and not ended yet
     */
    fun plan(
        shownIds: Set<Int>,
        items: List<HomeScreenGridItem>,
        isPlaceable: (HomeScreenGridItem) -> Boolean,
        hasProvider: (HomeScreenGridItem) -> Boolean,
        isBound: (HomeScreenGridItem) -> Boolean,
        rebinding: Set<Long>,
    ): Plan {
        val create = ArrayList<HomeScreenGridItem>()
        val move = ArrayList<HomeScreenGridItem>()
        val rebind = ArrayList<HomeScreenGridItem>()
        val keep = HashSet<Int>()

        items
            .filter { it.type == ITEM_TYPE_WIDGET && it.id != null }
            .filter { isPlaceable(it) && hasProvider(it) }
            .forEach { item ->
                when {
                    item.widgetId in shownIds && item.widgetId !in keep -> {
                        keep += item.widgetId
                        move += item
                    }

                    item.widgetId != -1 && item.widgetId !in keep && isBound(item) -> {
                        keep += item.widgetId
                        create += item
                    }

                    item.id !in rebinding -> rebind += item
                }
            }

        return Plan(create = create, move = move, rebind = rebind, remove = shownIds - keep)
    }
}
