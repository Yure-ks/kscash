package io.github.yure_ks.kscash.nucleo;

import io.github.yure_ks.kscash.api.Cobranca;
import io.github.yure_ks.kscash.api.IdConta;
import io.github.yure_ks.kscash.api.Pedido;
import io.github.yure_ks.kscash.api.Resposta;
import io.github.yure_ks.kscash.api.SituacaoCobranca;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Tudo o que precisa ser gravado. Os nomes dos campos são o formato do arquivo:
 * mudar um deles exige uma nova versão e a conversão dos arquivos antigos.
 */
public record Estado(List<Conta> contas, List<Transacao> transacoes, List<PedidoFeito> pedidos,
                     List<CobrancaFeita> cobrancas, Map<UUID, Long> estornado,
                     List<CreditoFeito> creditado, List<ResumoDoDia> dias, long proximoNumero,
                     List<SerieDeCedulas> series, List<SaqueDoDia> saques) {

    /**
     * @param substituidaPor preenchido quando a conta foi migrada e não vale mais
     * @param saldoInicial   quanto do saldo inicial esta conta recebeu
     */
    public record Conta(IdConta id, long saldo, String nome, boolean teste,
                        IdConta substituidaPor, long saldoInicial) {
    }

    public record PedidoFeito(Pedido pedido, String assinatura, Resposta resposta, long dia) {
    }

    public record CobrancaFeita(UUID id, Cobranca cobranca, long diaCriada,
                                SituacaoCobranca situacao, UUID transacao) {
    }

    public record CreditoFeito(long dia, String modId, long valor) {
    }

    public record ResumoDoDia(long dia, long criado, long removido, long vendas,
                              long saldoInicial) {
    }

    /**
     * Um saque e quantas notas dele ainda podem ser depositadas.
     *
     * @param conta quem sacou; as notas podem ser depositadas por qualquer pessoa
     */
    public record SerieDeCedulas(UUID id, IdConta conta, long dia, int de100, int de50,
                                 int de20, int de1) {
    }

    /** Quanto uma conta já sacou num dia de Minecraft, para o limite diário. */
    public record SaqueDoDia(long dia, IdConta conta, long valor) {
    }
}
