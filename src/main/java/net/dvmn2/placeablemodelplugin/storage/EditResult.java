package net.dvmn2.placeablemodelplugin.storage;

/**
 * Outcome of an edit of {@code models.yml}.
 */
public enum EditResult {
    /** The change was applied and written to disk. */
    SUCCESS,
    /** An entry with this match already exists. */
    ALREADY_EXISTS,
    /** No command-managed entry with this match exists. */
    NOT_FOUND,
    /** The parameter to remove is not set on the entry. */
    PARAMETER_NOT_SET,
    /** The change would produce an invalid entry; nothing was changed. */
    INVALID_VALUE,
    /** {@code models.yml} could not be read, so edits are refused to avoid overwriting it. */
    STORE_UNAVAILABLE,
    /** The change was rolled back because the file could not be written. */
    SAVE_FAILED
}
