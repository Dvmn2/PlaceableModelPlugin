package net.dvmn2.placeablemodelplugin.manager;

/**
 * Outcome of picking up a model.
 */
public enum PickupResult {
    /** The model(s) were removed and the items returned to the player. */
    SUCCESS,
    /** Another plugin cancelled the pickup event. */
    CANCELLED,
    /** Something is stacked above and the pickup mode only allows the top model. */
    BLOCKED_BY_STACK
}
