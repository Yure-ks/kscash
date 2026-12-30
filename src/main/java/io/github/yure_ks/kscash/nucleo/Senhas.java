package io.github.yure_ks.kscash.nucleo;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.LongSupplier;
import java.util.regex.Pattern;

/**
 * As senhas do banco. A senha em si nunca é guardada, só o resultado do embaralhamento
 * (PBKDF2). Três erros seguidos bloqueiam a conta por 10 minutos.
 */
public final class Senhas {
    public static final int TENTATIVAS = 3;
    public static final long BLOQUEIO_MILIS = 10 * 60_000L;
    private static final Pattern FORMATO = Pattern.compile("[0-9]{4,6}");
    private static final int VOLTAS = 60_000;

    public enum Resultado {
        OK, ERRADA, BLOQUEOU, BLOQUEADA, SEM_SENHA, JA_EXISTE, FORMATO_INVALIDO, INDISPONIVEL
    }

    /** O que fica gravado de cada senha. Os nomes dos campos são o formato do arquivo. */
    public record Guardada(String sal, String hash, int erros, long bloqueadaAte) {
    }

    private final Map<UUID, Guardada> guardadas = new LinkedHashMap<>();
    private final LongSupplier agora;
    private final SecureRandom sorteio = new SecureRandom();
    private boolean disponivel = true;
    private long modificacoes;

    /** @param agora relógio real, em milissegundos */
    public Senhas(LongSupplier agora) {
        this.agora = agora;
    }

    public synchronized boolean existe(UUID conta) {
        return guardadas.containsKey(conta);
    }

    public synchronized Resultado criar(UUID conta, String senha) {
        if (!disponivel) {
            return Resultado.INDISPONIVEL;
        }
        if (guardadas.containsKey(conta)) {
            return Resultado.JA_EXISTE;
        }
        if (senha == null || !FORMATO.matcher(senha).matches()) {
            return Resultado.FORMATO_INVALIDO;
        }
        byte[] sal = new byte[16];
        sorteio.nextBytes(sal);
        guardadas.put(conta, new Guardada(Base64.getEncoder().encodeToString(sal),
                Base64.getEncoder().encodeToString(embaralhar(senha, sal)), 0, 0));
        modificacoes++;
        return Resultado.OK;
    }

    public synchronized Resultado conferir(UUID conta, String senha) {
        if (!disponivel) {
            return Resultado.INDISPONIVEL;
        }
        Guardada guardada = guardadas.get(conta);
        if (guardada == null) {
            return Resultado.SEM_SENHA;
        }
        if (bloqueioRestante(conta) > 0) {
            return Resultado.BLOQUEADA;
        }
        if (senha == null || !FORMATO.matcher(senha).matches()) {
            return Resultado.FORMATO_INVALIDO;
        }
        byte[] esperado = Base64.getDecoder().decode(guardada.hash());
        byte[] digitado = embaralhar(senha, Base64.getDecoder().decode(guardada.sal()));
        if (MessageDigest.isEqual(esperado, digitado)) {
            if (guardada.erros() != 0 || guardada.bloqueadaAte() != 0) {
                guardadas.put(conta, new Guardada(guardada.sal(), guardada.hash(), 0, 0));
                modificacoes++;
            }
            return Resultado.OK;
        }
        modificacoes++;
        int erros = guardada.erros() + 1;
        if (erros >= TENTATIVAS) {
            guardadas.put(conta, new Guardada(guardada.sal(), guardada.hash(), 0,
                    agora.getAsLong() + BLOQUEIO_MILIS));
            return Resultado.BLOQUEOU;
        }
        guardadas.put(conta, new Guardada(guardada.sal(), guardada.hash(), erros, 0));
        return Resultado.ERRADA;
    }

    /** Troca a senha. Errar a atual conta como tentativa errada. */
    public synchronized Resultado trocar(UUID conta, String atual, String nova) {
        if (!disponivel) {
            return Resultado.INDISPONIVEL;
        }
        if (!guardadas.containsKey(conta)) {
            return Resultado.SEM_SENHA;
        }
        // Uma nova senha mal escrita não gasta tentativa.
        if (nova == null || !FORMATO.matcher(nova).matches()) {
            return Resultado.FORMATO_INVALIDO;
        }
        Resultado conferida = conferir(conta, atual);
        if (conferida != Resultado.OK) {
            return conferida;
        }
        guardadas.remove(conta);
        return criar(conta, nova);
    }

    /** Milissegundos que faltam para a conta aceitar tentativas de novo. */
    public synchronized long bloqueioRestante(UUID conta) {
        Guardada guardada = guardadas.get(conta);
        if (guardada == null) {
            return 0;
        }
        return Math.max(0, Math.min(BLOQUEIO_MILIS, guardada.bloqueadaAte() - agora.getAsLong()));
    }

    public synchronized int tentativasRestantes(UUID conta) {
        Guardada guardada = guardadas.get(conta);
        return guardada == null ? TENTATIVAS : TENTATIVAS - guardada.erros();
    }

    /** Apaga a senha, para o dono criar outra. Devolve false se não havia. */
    public synchronized boolean remover(UUID conta) {
        if (!disponivel || guardadas.remove(conta) == null) {
            return false;
        }
        modificacoes++;
        return true;
    }

    /** Na migração de conta: a senha acompanha, se a conta de destino não tiver uma. */
    public synchronized void mover(UUID de, UUID para) {
        if (!disponivel) {
            return;
        }
        Guardada guardada = guardadas.remove(de);
        if (guardada != null) {
            guardadas.putIfAbsent(para, guardada);
            modificacoes++;
        }
    }

    /** Com o arquivo danificado, ninguém cria nem usa senha. */
    public synchronized void tornarIndisponivel() {
        disponivel = false;
        guardadas.clear();
    }

    public synchronized boolean disponivel() {
        return disponivel;
    }

    public synchronized long modificacoes() {
        return modificacoes;
    }

    public synchronized Map<UUID, Guardada> exportar() {
        return new LinkedHashMap<>(guardadas);
    }

    public synchronized void restaurar(Map<UUID, Guardada> gravadas) {
        guardadas.clear();
        guardadas.putAll(gravadas);
        disponivel = true;
    }

    private static byte[] embaralhar(String senha, byte[] sal) {
        try {
            PBEKeySpec pedido = new PBEKeySpec(senha.toCharArray(), sal, VOLTAS, 256);
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                    .generateSecret(pedido).getEncoded();
        } catch (GeneralSecurityException erro) {
            throw new IllegalStateException("PBKDF2 indisponível neste Java", erro);
        }
    }
}
