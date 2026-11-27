package net.dvmn2.placeablemodelplugin.manager;

/**
 * Outcome of trying an item action.
 */
public enum ItemActionResult {
    /** The action ran. */
    PERFORMED,
    /** No action applies; the click continues as if the plugin did not look at it. */
    NOT_APPLICABLE,
    /** The player may not use item actions. */
    NO_PERMISSION,
    /** Another plugin cancelled {@code PlaceableModelItemActionEvent}. */
    CANCELLED
}
