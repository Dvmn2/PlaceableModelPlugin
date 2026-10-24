package net.dvmn2.placeablemodelplugin.manager;

/**
 * Outcome of placing a model.
 */
public enum PlaceResult {
    /** The model was placed; the caller consumes the item. */
    SUCCESS,
    /** Another plugin cancelled the placement event. */
    CANCELLED,
    /** The target location has no loaded world. */
    INVALID_LOCATION,
    /** The definition does not allow the clicked surface. */
    SURFACE_NOT_ALLOWED,
    /** There is no free space on top of the stack. */
    NO_ROOM,
    /** The stack already has the maximum height. */
    STACK_LIMIT
}
