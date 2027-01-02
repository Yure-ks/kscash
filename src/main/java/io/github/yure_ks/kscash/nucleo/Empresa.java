package io.github.yure_ks.kscash.nucleo;

/**
 * Uma empresa fictícia com ações na KS Bolsa.
 *
 * @param id           código curto, como RFND
 * @param precoInicial preço da ação no começo, em centavos
 */
public record Empresa(String id, String nome, String setor, Oscilacao oscilacao,
                      long precoInicial) {
    public static final int TAMANHO_DO_ID = 8;
    public static final int TAMANHO_DO_NOME = 32;
    public static final long PRECO_MAXIMO = 100_000_000L;

    public boolean valida() {
        return id != null && id.matches("[A-Z0-9]{2," + TAMANHO_DO_ID + "}")
                && texto(nome) && texto(setor) && oscilacao != null
                && precoInicial >= 100 && precoInicial <= PRECO_MAXIMO;
    }

    private static boolean texto(String texto) {
        return texto != null && !texto.isBlank() && texto.length() <= TAMANHO_DO_NOME
                && texto.indexOf('§') < 0;
    }
}
