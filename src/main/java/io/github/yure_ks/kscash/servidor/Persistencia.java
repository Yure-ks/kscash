package io.github.yure_ks.kscash.servidor;

import io.github.yure_ks.kscash.nucleo.Economia;
import io.github.yure_ks.kscash.nucleo.Transacao;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Liga uma {@link Economia} aos seus arquivos. Se os dados não puderem ser lidos, a
 * economia fica bloqueada e nada é gravado por cima, até um administrador restaurar
 * uma cópia.
 */
public final class Persistencia {
    private final Economia economia;
    private final Armazenamento armazenamento;
    private final List<Transacao> semHistorico = new ArrayList<>();
    private long gravado;

    public Persistencia(Economia economia, Armazenamento armazenamento) {
        this.economia = economia;
        this.armazenamento = armazenamento;
    }

    public Economia economia() {
        return economia;
    }

    public void carregar() {
        Armazenamento.Leitura leitura = armazenamento.carregar();
        if (leitura.situacao() == Armazenamento.Situacao.OK) {
            try {
                economia.restaurar(leitura.estado());
            } catch (RuntimeException erro) {
                economia.bloquear("dados inválidos (" + erro + ")");
            }
        } else if (leitura.situacao() == Armazenamento.Situacao.DANIFICADO) {
            economia.bloquear(leitura.problema());
        }
        gravado = economia.modificacoes();
    }

    /** Grava se algo mudou. Com a economia bloqueada, os arquivos ficam como estão. */
    public void salvar() throws IOException {
        if (!economia.conferir()) {
            return;
        }
        long agora = economia.modificacoes();
        if (agora == gravado) {
            return;
        }
        economia.podar();
        semHistorico.addAll(economia.drenarNovas());
        IOException semRegistro = null;
        try {
            armazenamento.anotarHistorico(semHistorico);
            semHistorico.clear();
        } catch (IOException erro) {
            // Os saldos são gravados mesmo assim: sem isso, os inventários ficariam à
            // frente deles. As linhas do histórico ficam para a próxima vez.
            semRegistro = erro;
        }
        armazenamento.salvar(economia.exportar());
        if (semRegistro != null) {
            throw semRegistro;
        }
        gravado = agora;
    }

    public List<Armazenamento.Copia> copias() {
        return armazenamento.copias();
    }

    /**
     * Volta a uma cópia. Só é permitido com a economia bloqueada, para que ninguém
     * desfaça operações por engano.
     *
     * @return null se deu certo, ou o motivo da recusa
     */
    public String restaurar(int numero) throws IOException {
        if (economia.motivoDoBloqueio().isEmpty()) {
            return "a economia não está bloqueada";
        }
        Armazenamento.Leitura leitura = armazenamento.lerCopia(numero);
        if (leitura.situacao() != Armazenamento.Situacao.OK) {
            return leitura.problema();
        }
        armazenamento.guardarDanificado();
        economia.restaurar(leitura.estado());
        semHistorico.clear();
        armazenamento.salvar(economia.exportar());
        gravado = economia.modificacoes();
        return null;
    }
}
