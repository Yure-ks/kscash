package io.github.yure_ks.kscash.cliente;

import io.github.yure_ks.kscash.rede.ResultadoDoBanco;

/** Uma tela que mandou um pedido ao banco e espera a resposta. */
interface EsperaResultado {
    void resultado(TelaDoTelefone tela, ResultadoDoBanco resultado);
}
