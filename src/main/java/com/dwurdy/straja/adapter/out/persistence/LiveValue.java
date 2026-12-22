package com.dwurdy.straja.adapter.out.persistence;

/**
 * The object form of a store's payload, kept next to its raw text. A value
 * that was changed is written back as text only when someone needs the text:
 * the world save, a backup or a raw read. Without this every read and write
 * parses or prints the store's whole history, which grows with the server's age.
 */
public final class LiveValue {
    private Object value;
    private Runnable writeBack;
    private boolean writing;

    /** Null when only the raw text is known. */
    public Object get() {
        return value;
    }

    /** @param writeBack stores {@code value} as text, or null when the text already matches */
    public void set(Object value, Runnable writeBack) {
        this.value = value;
        this.writeBack = writeBack;
    }

    /** Call before the raw text is read. */
    public void flush() {
        if (writeBack == null || writing) return;
        writing = true;
        try {
            writeBack.run();
            writeBack = null;
        } finally {
            writing = false;
        }
    }

    /** Call before the raw text is changed by anything but {@link #flush()}. */
    public void rawChange() {
        if (writing) return;
        flush();
        value = null;
    }
}
