package io.github.yure_ks.kscash.servidor;

import com.mojang.logging.LogUtils;
import io.github.yure_ks.kscash.api.Cobranca;
import io.github.yure_ks.kscash.api.IdConta;
import io.github.yure_ks.kscash.api.KSCashAcesso;
import io.github.yure_ks.kscash.api.Operacao;
import io.github.yure_ks.kscash.nucleo.Economia;
import io.github.yure_ks.kscash.nucleo.RegrasEconomia;
import io.github.yure_ks.kscash.nucleo.Vigia;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import org.slf4j.Logger;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;

/** A economia do mundo aberto. Existe do início ao fim do servidor. */
public final class ServicoEconomia {
    private static final Logger LOG = LogUtils.getLogger();

    private static ServicoEconomia atual;

    private final MinecraftServer servidor;
    private final Path pasta;
    private final Armazenamento armazenamento;
    private final Persistencia persistencia;
    /** Por que o bolsa.json não foi usado, ou null. */
    private final String problemaDaBolsa;
    private final int ticksPorCotacao;
    private int ticksSemCotacao;
    /** Notas entraram ou saíram de um inventário desde a última gravação do mundo. */
    private boolean notasPendentes;

    private ServicoEconomia(MinecraftServer servidor) {
        this.servidor = servidor;
        this.pasta = servidor.getWorldPath(LevelResource.ROOT).resolve("kscash");
        ConfiguracaoDaBolsa.Leitura bolsa = ConfiguracaoDaBolsa.carregar(pasta);
        if (bolsa.problema() != null) {
            LOG.error("KScash: bolsa.json ignorado: {}", bolsa.problema());
        }
        this.problemaDaBolsa = bolsa.problema();
        this.ticksPorCotacao = bolsa.regras().segundosDeAtualizacao() * 20;
        Economia economia = new Economia(RegrasEconomia.padrao(),
                () -> servidor.overworld().getGameTime(), new Avisador(), bolsa.regras(),
                new Random());
        this.armazenamento = new Armazenamento(pasta);
        this.persistencia = new Persistencia(economia, armazenamento);
    }

    /** Publica os eventos do Forge e, depois, leva o aviso ao telefone dos envolvidos. */
    private static final class Avisador implements Vigia {
        private final AvisosForge forge = new AvisosForge();

        @Override
        public boolean permitir(Operacao operacao) {
            return forge.permitir(operacao);
        }

        @Override
        public void concluida(Operacao operacao, UUID transacao) {
            try {
                forge.concluida(operacao, transacao);
            } finally {
                // Um mod com defeito no evento não deixa o jogador sem o aviso.
                ServicoTelefone.atual().ifPresent(t -> t.operacaoConcluida(operacao));
            }
        }

        @Override
        public void cobrancaCriada(Cobranca cobranca) {
            ServicoTelefone.atual().ifPresent(t -> t.cobrancaCriada(cobranca));
        }
    }

    public static Optional<ServicoEconomia> atual() {
        return Optional.ofNullable(atual);
    }

    static void iniciar(MinecraftServer servidor) {
        ServicoEconomia servico = new ServicoEconomia(servidor);
        servico.persistencia.carregar();
        atual = servico;
        KSCashAcesso.instalar(new ApiKSCash(servico.economia(), servidor::isSameThread));
    }

    static void parar() {
        if (atual != null) {
            atual.salvar();
            KSCashAcesso.instalar(null);
            atual = null;
        }
    }

    /** A cada tick com alguém conectado; sem jogadores, o mercado fica parado. */
    void tique() {
        if (!servidor.getPlayerList().getPlayers().isEmpty()
                && ++ticksSemCotacao >= ticksPorCotacao) {
            ticksSemCotacao = 0;
            economia().atualizarMercado();
        }
    }

    Optional<String> problemaDaBolsa() {
        return Optional.ofNullable(problemaDaBolsa);
    }

    public Economia economia() {
        return persistencia.economia();
    }

    public Path pasta() {
        return pasta;
    }

    /** Abre a conta na primeira entrada do jogador e atualiza o nome. */
    void registrar(ServerPlayer jogador) {
        economia().registrarJogador(IdConta.jogador(jogador.getUUID()),
                jogador.getGameProfile().getName());
    }

    public boolean temNotasPendentes() {
        return notasPendentes;
    }

    void notasMudaram() {
        notasPendentes = true;
    }

    /**
     * Grava fora da gravação do mundo (alguém saiu, conta migrada). Se o saldo fosse
     * gravado sem o inventário de quem sacou, uma queda do servidor faria o dinheiro
     * sumir; por isso, se notas se mexeram, o mundo inteiro é gravado junto.
     */
    public boolean salvarComInventarios() {
        if (notasPendentes) {
            // O mesmo que a gravação automática: jogadores primeiro, depois o mundo.
            servidor.saveEverything(true, false, false);
        }
        return salvar();
    }

    /** Na gravação do mundo, que grava os inventários antes. */
    void gravarComOMundo() {
        if (salvar()) {
            notasPendentes = false;
        }
    }

    /** Devolve false se a gravação falhou; o servidor continua e tenta de novo depois. */
    public boolean salvar() {
        boolean estavaBloqueada = economia().motivoDoBloqueio().isPresent();
        try {
            persistencia.salvar();
        } catch (IOException | RuntimeException erro) {
            LOG.error("Falha ao gravar os dados do KScash", erro);
            avisarAdministradores(Component.translatable("kscash.gravacao_falhou",
                    String.valueOf(erro.getMessage())));
            return false;
        }
        if (!estavaBloqueada) {
            economia().motivoDoBloqueio().ifPresent(motivo -> avisarAdministradores(
                    Component.translatable("kscash.bloqueado", motivo)));
        }
        return true;
    }

    /** Registra quem usou um comando que muda a economia, inclusive os recusados. */
    void anotar(String administrador, String comando, boolean feito) {
        LOG.info("KScash: {} usou /{} ({})", administrador, comando,
                feito ? "feito" : "recusado");
        try {
            armazenamento.anotarAdministracao(administrador, comando, feito);
        } catch (IOException erro) {
            LOG.error("Falha ao anotar a ação do administrador", erro);
            avisarAdministradores(Component.translatable("kscash.gravacao_falhou",
                    String.valueOf(erro.getMessage())));
        }
    }

    List<Armazenamento.Copia> copias() {
        return persistencia.copias();
    }

    /** Devolve null se deu certo, ou o motivo da recusa. */
    String restaurar(int numero) {
        try {
            String recusa = persistencia.restaurar(numero);
            if (recusa == null) {
                servidor.getPlayerList().getPlayers().forEach(this::registrar);
            }
            return recusa;
        } catch (IOException erro) {
            LOG.error("Falha ao restaurar uma cópia do KScash", erro);
            return String.valueOf(erro.getMessage());
        }
    }

    private void avisarAdministradores(Component aviso) {
        servidor.getPlayerList().getPlayers().stream()
                .filter(jogador -> jogador.hasPermissions(2))
                .forEach(jogador -> jogador.sendSystemMessage(aviso));
    }
}
