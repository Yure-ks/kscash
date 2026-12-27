package io.github.yure_ks.kscash.nucleo;

import io.github.yure_ks.kscash.api.IdConta;
import io.github.yure_ks.kscash.api.Resultado;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Saldos e transações. Só a conta de emissão pode ficar negativa.
 * Não é seguro para várias threads: quem sincroniza é a {@link Economia}.
 */
final class LivroCaixa {
    private final Map<IdConta, Long> saldos = new HashMap<>();
    private final Map<IdConta, List<Transacao>> extratos = new HashMap<>();
    private final Map<UUID, Transacao> transacoes = new HashMap<>();

    LivroCaixa() {
        abrir(IdConta.EMISSAO);
        abrir(IdConta.NOTAS);
        abrir(IdConta.INVESTIMENTOS);
    }

    void abrir(IdConta conta) {
        saldos.putIfAbsent(conta, 0L);
        extratos.putIfAbsent(conta, new ArrayList<>());
    }

    boolean existe(IdConta conta) {
        return saldos.containsKey(conta);
    }

    long saldo(IdConta conta) {
        return saldos.get(conta);
    }

    Transacao transacao(UUID id) {
        return transacoes.get(id);
    }

    /** As transações da conta, da mais antiga para a mais nova. */
    List<Transacao> extrato(IdConta conta) {
        return extratos.getOrDefault(conta, List.of());
    }

    /** Aplica a transação inteira ou não aplica nada. */
    Resultado registrar(Transacao t) {
        if (t.valor() <= 0 || t.de().equals(t.para())) {
            return Resultado.PEDIDO_INVALIDO;
        }
        if (!existe(t.de()) || !existe(t.para())) {
            return Resultado.CONTA_INEXISTENTE;
        }
        long novoDe;
        long novoPara;
        try {
            novoDe = Math.subtractExact(saldo(t.de()), t.valor());
            novoPara = Math.addExact(saldo(t.para()), t.valor());
        } catch (ArithmeticException estouro) {
            return Resultado.LIMITE_EXCEDIDO;
        }
        if (novoDe < 0 && !t.de().equals(IdConta.EMISSAO)) {
            return Resultado.SALDO_INSUFICIENTE;
        }
        saldos.put(t.de(), novoDe);
        saldos.put(t.para(), novoPara);
        extratos.get(t.de()).add(t);
        extratos.get(t.para()).add(t);
        transacoes.put(t.id(), t);
        return Resultado.SUCESSO;
    }

    /** Confere se a soma é zero e se nenhuma conta comum está negativa. */
    boolean integro() {
        long soma = 0;
        for (Map.Entry<IdConta, Long> conta : saldos.entrySet()) {
            if (conta.getValue() < 0 && !conta.getKey().equals(IdConta.EMISSAO)) {
                return false;
            }
            soma += conta.getValue();
        }
        return soma == 0;
    }

    /** Define um saldo sem transação. Reservado para carregar dados salvos (Etapa 4). */
    void restaurarSaldo(IdConta conta, long valor) {
        abrir(conta);
        saldos.put(conta, valor);
    }
}
