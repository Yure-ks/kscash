package io.github.yure_ks.kscash.servidor;

import io.github.yure_ks.kscash.api.Cobranca;
import io.github.yure_ks.kscash.api.Credito;
import io.github.yure_ks.kscash.api.EstadoCobranca;
import io.github.yure_ks.kscash.api.Estorno;
import io.github.yure_ks.kscash.api.IdConta;
import io.github.yure_ks.kscash.api.Indicadores;
import io.github.yure_ks.kscash.api.KSCashApi;
import io.github.yure_ks.kscash.api.Movimento;
import io.github.yure_ks.kscash.api.Resposta;
import io.github.yure_ks.kscash.api.Transferencia;
import io.github.yure_ks.kscash.api.Venda;
import io.github.yure_ks.kscash.nucleo.Economia;

import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.UUID;
import java.util.function.BooleanSupplier;

/**
 * O que os outros mods enxergam da {@link Economia}: sem abrir contas, sem ajustes de
 * administrador e sem as contas do sistema.
 */
public final class ApiKSCash implements KSCashApi {
    private final Economia economia;
    private final BooleanSupplier naThreadDoServidor;

    public ApiKSCash(Economia economia, BooleanSupplier naThreadDoServidor) {
        this.economia = economia;
        this.naThreadDoServidor = naThreadDoServidor;
    }

    @Override
    public OptionalLong saldo(IdConta conta) {
        return visivel(conta) ? economia().saldo(conta) : OptionalLong.empty();
    }

    @Override
    public Resposta cobrar(Cobranca cobranca) {
        return economia().cobrar(cobranca);
    }

    @Override
    public Resposta criarCobranca(Cobranca cobranca) {
        return economia().criarCobranca(cobranca);
    }

    @Override
    public Resposta cancelarCobranca(String modId, UUID cobranca) {
        return economia().cancelarCobranca(modId, cobranca);
    }

    @Override
    public Optional<EstadoCobranca> consultarCobranca(String modId, UUID cobranca) {
        return economia().consultarCobranca(modId, cobranca);
    }

    @Override
    public Resposta creditar(Credito credito) {
        return economia().creditar(credito);
    }

    @Override
    public Resposta transferir(Transferencia transferencia) {
        return economia().transferir(transferencia);
    }

    @Override
    public Resposta estornar(Estorno estorno) {
        return economia().estornar(estorno);
    }

    @Override
    public Resposta registrarVenda(Venda venda) {
        return economia().registrarVenda(venda);
    }

    @Override
    public List<Movimento> historico(IdConta conta, int maximo) {
        return visivel(conta) ? economia().historico(conta, maximo) : List.of();
    }

    @Override
    public Indicadores indicadores(long dia) {
        return economia().indicadores(dia);
    }

    @Override
    public Indicadores indicadoresDeHoje() {
        return economia().indicadoresDeHoje();
    }

    private static boolean visivel(IdConta conta) {
        return conta != null && !conta.doSistema();
    }

    private Economia economia() {
        if (!naThreadDoServidor.getAsBoolean()) {
            throw new IllegalStateException("Chame o KScash a partir da thread do servidor");
        }
        return economia;
    }
}
