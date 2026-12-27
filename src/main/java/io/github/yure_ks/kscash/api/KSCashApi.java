package io.github.yure_ks.kscash.api;

import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.UUID;

/**
 * A porta de entrada do KScash para outros mods. Obtenha com {@link KSCashAcesso#obter()}
 * e chame sempre a partir da thread do servidor.
 */
public interface KSCashApi {
    /** Aumenta quando a API ganha funções. Consulte em tempo de execução com {@link #versao()}. */
    int VERSAO = 1;

    default int versao() {
        return VERSAO;
    }

    /** Saldo em centavos, ou vazio se a conta não existe. */
    OptionalLong saldo(IdConta conta);

    /** Débito imediato. Chame só depois que o jogador clicar em comprar. */
    Resposta cobrar(Cobranca cobranca);

    /** Cobrança à distância: o dinheiro só se move quando o jogador aprovar no telefone. */
    Resposta criarCobranca(Cobranca cobranca);

    Resposta cancelarCobranca(String modId, UUID cobranca);

    Optional<EstadoCobranca> consultarCobranca(String modId, UUID cobranca);

    /** Cria dinheiro (salário, prêmio), com limite diário por mod. */
    Resposta creditar(Credito credito);

    Resposta transferir(Transferencia transferencia);

    /** Devolve uma cobrança, por exemplo se a entrega falhar. */
    Resposta estornar(Estorno estorno);

    Resposta registrarVenda(Venda venda);

    /** Os movimentos mais recentes primeiro. */
    List<Movimento> historico(IdConta conta, int maximo);

    Indicadores indicadores(long dia);

    Indicadores indicadoresDeHoje();
}
