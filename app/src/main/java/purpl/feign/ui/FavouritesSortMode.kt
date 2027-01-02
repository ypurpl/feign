package purpl.feign.ui

/**
 * Sort mode for the favourites list.
 */
enum class FavouritesSortMode(val label: String) {
    CUSTOM("Custom (drag order)"),
    NAME("Name (A–Z)"),
    LAST_USED("Last used"),
    DATE_ADDED("Date added (newest)"),
}