package io.github.yure_ks.kscash.nucleo;

/** O tempo do jogo, usado nos limites diários. */
@FunctionalInterface
public interface Relogio {
    long TICKS_POR_DIA = 24_000;

    /** Ticks desde a criação do mundo (não a hora do dia, que o comando /time altera). */
    long tick();

    default long dia() {
        return tick() / TICKS_POR_DIA;
    }
}
