package io.github.yure_ks.kscash.nucleo;

/** Quanto o preço de uma ação costuma mexer. Os números foram medidos nas simulações. */
public enum Oscilacao {
    BAIXA(0.008, 0.6),
    MEDIA(0.015, 1.0),
    ALTA(0.025, 1.5);

    /** Tamanho típico da variação ao acaso em uma atualização. */
    final double passo;
    /** Quanto uma notícia pesa nesta empresa. */
    final double pesoDaNoticia;

    Oscilacao(double passo, double pesoDaNoticia) {
        this.passo = passo;
        this.pesoDaNoticia = pesoDaNoticia;
    }
}
