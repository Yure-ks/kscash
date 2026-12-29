package io.github.yure_ks.kscash.nucleo;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Os avisos do telefone de cada conta, do mais novo para o mais antigo. */
public final class CaixaDeAvisos {
    public static final int MAXIMO = 30;

    /**
     * @param tick  quando aconteceu, em ticks do mundo
     * @param tipo  qual é o aviso; o texto é montado na tela, no idioma do jogador
     * @param valor em centavos, ou zero
     * @param outro nome da outra conta, ou vazio
     * @param motivo texto informado por quem fez a operação, ou vazio
     */
    public record Aviso(long tick, String tipo, long valor, String outro, String motivo) {
    }

    /**
     * @param naoLidos     quantos dos mais novos ainda não foram vistos no telefone
     * @param naoEntregues quantos dos mais novos chegaram com o jogador fora do jogo
     */
    public record Caixa(List<Aviso> avisos, int naoLidos, int naoEntregues) {
    }

    private final Map<UUID, Caixa> caixas = new LinkedHashMap<>();
    private long modificacoes;

    public synchronized void adicionar(UUID conta, Aviso aviso, boolean entregue) {
        Caixa caixa = caixa(conta);
        List<Aviso> avisos = new ArrayList<>(caixa.avisos().size() + 1);
        avisos.add(aviso);
        avisos.addAll(caixa.avisos());
        while (avisos.size() > MAXIMO) {
            avisos.remove(avisos.size() - 1);
        }
        int naoEntregues = entregue ? caixa.naoEntregues()
                : Math.min(avisos.size(), caixa.naoEntregues() + 1);
        caixas.put(conta, new Caixa(List.copyOf(avisos),
                Math.min(avisos.size(), caixa.naoLidos() + 1), naoEntregues));
        modificacoes++;
    }

    public synchronized List<Aviso> de(UUID conta) {
        return caixa(conta).avisos();
    }

    public synchronized int naoLidos(UUID conta) {
        return caixa(conta).naoLidos();
    }

    /** Devolve quantos avisos chegaram com o jogador fora e os dá como entregues. */
    public synchronized int entregar(UUID conta) {
        Caixa caixa = caixa(conta);
        if (caixa.naoEntregues() > 0) {
            caixas.put(conta, new Caixa(caixa.avisos(), caixa.naoLidos(), 0));
            modificacoes++;
        }
        return caixa.naoEntregues();
    }

    public synchronized void marcarLidos(UUID conta) {
        Caixa caixa = caixa(conta);
        if (caixa.naoLidos() > 0 || caixa.naoEntregues() > 0) {
            caixas.put(conta, new Caixa(caixa.avisos(), 0, 0));
            modificacoes++;
        }
    }

    /** Na migração de conta: os avisos da conta antiga passam para a nova. */
    public synchronized void mover(UUID de, UUID para) {
        Caixa antiga = caixas.remove(de);
        if (antiga == null) {
            return;
        }
        List<Aviso> juntos = new ArrayList<>(caixa(para).avisos());
        juntos.addAll(antiga.avisos());
        juntos.sort((a, b) -> Long.compare(b.tick(), a.tick()));
        List<Aviso> recentes = List.copyOf(juntos.subList(0, Math.min(MAXIMO, juntos.size())));
        caixas.put(para, new Caixa(recentes, caixa(para).naoLidos(), caixa(para).naoEntregues()));
        modificacoes++;
    }

    public synchronized long modificacoes() {
        return modificacoes;
    }

    public synchronized Map<UUID, Caixa> exportar() {
        return new LinkedHashMap<>(caixas);
    }

    public synchronized void restaurar(Map<UUID, Caixa> gravadas) {
        caixas.clear();
        caixas.putAll(gravadas);
    }

    private Caixa caixa(UUID conta) {
        return caixas.getOrDefault(conta, new Caixa(List.of(), 0, 0));
    }
}
