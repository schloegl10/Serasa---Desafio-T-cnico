package com.serasa.grain.security;

public final class ScaleAuthContext {

    private static final ThreadLocal<Long> SCALE_ID = new ThreadLocal<>();
    private static final ThreadLocal<String> SCALE_EXTERNAL_ID = new ThreadLocal<>();

    private ScaleAuthContext() {
    }

    public static void set(Long scaleId, String externalId) {
        SCALE_ID.set(scaleId);
        SCALE_EXTERNAL_ID.set(externalId);
    }

    public static Long getScaleId() {
        return SCALE_ID.get();
    }

    public static String getScaleExternalId() {
        return SCALE_EXTERNAL_ID.get();
    }

    public static void clear() {
        SCALE_ID.remove();
        SCALE_EXTERNAL_ID.remove();
    }
}
