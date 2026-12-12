package com.cuffcl.arcade.storage;

/** Checked failure of a persistence operation. */
public final class StorageException extends Exception {

    private static final long serialVersionUID = 1L;

    public StorageException(String message, Throwable cause) {
        super(message, cause);
    }

    public StorageException(String message) {
        super(message);
    }
}
