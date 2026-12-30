package net.renan.ironganancioso.dimensions;

enum ResetResult {
    OK(""),
    NOT_MANAGED("não está na lista de restauração."),
    NOT_FOUND("não existe neste servidor."),
    BUSY("já está reiniciando. Espere terminar."),
    DISABLED("a restauração está desligada.");

    final String message;

    ResetResult(String message) {
        this.message = message;
    }
}
