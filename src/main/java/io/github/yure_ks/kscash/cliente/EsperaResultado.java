package io.github.yure_ks.kscash.cliente;

import io.github.yure_ks.kscash.rede.ResultadoDoBanco;

/** Uma tela que mandou um pedido ao banco e espera a resposta. */
interface EsperaResultado {
    /** Verdadeiro enquanto o pedido está no caminho; aí não dá para sair da tela. */
    boolean esperando();

    void resultado(TelaDoTelefone tela, ResultadoDoBanco resultado);
}
