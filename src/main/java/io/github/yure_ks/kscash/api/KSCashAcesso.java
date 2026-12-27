package io.github.yure_ks.kscash.api;

import java.util.Optional;

/**
 * Onde outros mods encontram o KScash. A economia só existe enquanto há um mundo aberto;
 * por isso {@link #obter()} pode devolver vazio.
 */
public final class KSCashAcesso {
    private static volatile KSCashApi api;

    public static Optional<KSCashApi> obter() {
        return Optional.ofNullable(api);
    }

    /** Uso interno do KScash: não chame a partir de outros mods. */
    public static void instalar(KSCashApi nova) {
        api = nova;
    }

    private KSCashAcesso() {
    }
}
