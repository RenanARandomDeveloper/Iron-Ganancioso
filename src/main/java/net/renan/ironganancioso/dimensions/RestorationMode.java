package net.renan.ironganancioso.dimensions;

enum RestorationMode {
    EMPTY_DIMENSION("Quando vazia"),
    PROXIMITY("Por proximidade");

    final String label;

    RestorationMode(String label) {
        this.label = label;
    }

    static RestorationMode byId(int id) {
        return id == PROXIMITY.ordinal() ? PROXIMITY : EMPTY_DIMENSION;
    }
}
