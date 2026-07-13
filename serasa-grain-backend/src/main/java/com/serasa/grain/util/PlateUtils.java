package com.serasa.grain.util;

public final class PlateUtils {

    private PlateUtils() {
    }

    public static String normalize(String plate) {
        if (plate == null || plate.isBlank()) {
            throw new IllegalArgumentException("Placa é obrigatória");
        }
        return plate.replace("-", "").replace(" ", "").toUpperCase();
    }
}
