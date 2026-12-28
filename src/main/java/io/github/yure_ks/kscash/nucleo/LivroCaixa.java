package io.github.yure_ks.kscash.nucleo;

import io.github.yure_ks.kscash.api.IdConta;
import io.github.yure_ks.kscash.api.Resultado;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Saldos e transações. Só a conta de emissão pode ficar negativa.
 * Não é seguro para várias threads: quem sincroniza é a {@link Economia}.
 */
final class LivroCaixa {
    private final Map<IdConta, Long> saldos = new HashMap<>();
    private final Map<IdConta, List<Transacao>> extratos = new HashMap<>();
    private final Map<UUID, Transacao> transacoes = new LinkedHashMap<>();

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

    Map<IdConta, Long> saldos() {
        return saldos;
    }

    /** As transações guardadas, na ordem em que aconteceram. */
    List<Transacao> todas() {
        List<Transacao> todas = new ArrayList<>(transacoes.values());
        todas.sort(Comparator.comparingLong(Transacao::numero));
        return todas;
    }

    /** Recoloca uma transação já aplicada, sem mexer nos saldos. */
    void recolocar(Transacao t) {
        abrir(t.de());
        abrir(t.para());
        extratos.get(t.de()).add(t);
        extratos.get(t.para()).add(t);
        transacoes.put(t.id(), t);
    }

    /**
     * Esquece transações antigas. Ficam as {@code porConta} mais recentes de cada conta e
     * as que {@code manter} indicar. Os saldos não mudam.
     */
    void podar(int porConta, Predicate<Transacao> manter) {
        Set<UUID> ficam = new HashSet<>();
        for (List<Transacao> extrato : extratos.values()) {
            for (int i = Math.max(0, extrato.size() - porConta); i < extrato.size(); i++) {
                ficam.add(extrato.get(i).id());
            }
        }
        transacoes.values().removeIf(t -> !ficam.contains(t.id()) && !manter.test(t));
        for (List<Transacao> extrato : extratos.values()) {
            extrato.removeIf(t -> !transacoes.containsKey(t.id()));
        }
    }

    void limpar() {
        saldos.clear();
        extratos.clear();
        transacoes.clear();
    }

    /** Define um saldo sem transação. Usado ao carregar dados salvos. */
    void restaurarSaldo(IdConta conta, long valor) {
        abrir(conta);
        saldos.put(conta, valor);
    }
}
