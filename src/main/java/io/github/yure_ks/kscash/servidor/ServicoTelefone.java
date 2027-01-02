package io.github.yure_ks.kscash.servidor;

import com.mojang.logging.LogUtils;
import io.github.yure_ks.kscash.api.Cobranca;
import io.github.yure_ks.kscash.api.IdConta;
import io.github.yure_ks.kscash.api.Operacao;
import io.github.yure_ks.kscash.api.TipoMovimento;
import io.github.yure_ks.kscash.conteudo.KSCashItens;
import io.github.yure_ks.kscash.conteudo.TelefoneKSItem;
import io.github.yure_ks.kscash.nucleo.CaixaDeAvisos;
import io.github.yure_ks.kscash.nucleo.Economia;
import io.github.yure_ks.kscash.nucleo.Senhas;
import io.github.yure_ks.kscash.rede.AvisoNovo;
import io.github.yure_ks.kscash.rede.EstadoDoTelefone;
import io.github.yure_ks.kscash.rede.PedidoDoTelefone;
import io.github.yure_ks.kscash.rede.RedeKSCash;
import io.github.yure_ks.kscash.rede.RespostaDoTelefone;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Tudo o que o telefone decide acontece aqui, no servidor: de quem é a conta aberta,
 * se a senha confere e quem recebe cada aviso. Existe do início ao fim do servidor.
 */
public final class ServicoTelefone {
    private static final Logger LOG = LogUtils.getLogger();
    private static final long INTERVALO_ENTRE_TENTATIVAS = 500;
    private static final String ENTREGUE = "kscashTelefoneEntregue";

    private static ServicoTelefone atual;

    private final MinecraftServer servidor;
    private final Economia economia;
    private final ArquivoDoTelefone arquivo;
    private final ServicoBanco banco;
    private final ServicoCaixa caixa;
    private final ServicoBolsa bolsa;
    private final Senhas senhas = new Senhas(System::currentTimeMillis);
    private final CaixaDeAvisos avisos = new CaixaDeAvisos();
    /** Jogador → conta do telefone que ele abriu por último. */
    private final Map<UUID, UUID> abertos = new HashMap<>();
    /** Jogador → contas em que ele já digitou a senha nesta entrada no servidor. */
    private final Map<UUID, Set<UUID>> liberados = new HashMap<>();
    private final Map<UUID, Long> ultimaTentativa = new HashMap<>();
    private final Frequencia pedidos = new Frequencia();
    private long avisosGravados;
    private String problemaDasSenhas;

    private ServicoTelefone(MinecraftServer servidor, ServicoEconomia economia) {
        this.servidor = servidor;
        this.economia = economia.economia();
        this.arquivo = new ArquivoDoTelefone(economia.pasta());
        this.banco = new ServicoBanco(servidor, this.economia, this);
        this.caixa = new ServicoCaixa(servidor, this.economia, this, arquivo);
        this.bolsa = new ServicoBolsa(servidor, this.economia, this);
    }

    public static Optional<ServicoTelefone> atual() {
        return Optional.ofNullable(atual);
    }

    public ServicoBanco banco() {
        return banco;
    }

    public ServicoBolsa bolsa() {
        return bolsa;
    }

    public ServicoCaixa caixa() {
        return caixa;
    }

    static void iniciar(MinecraftServer servidor, ServicoEconomia economia) {
        ServicoTelefone servico = new ServicoTelefone(servidor, economia);
        servico.carregar();
        atual = servico;
    }

    static void parar() {
        if (atual != null) {
            atual.salvar();
            atual = null;
        }
    }

    private void carregar() {
        try {
            senhas.restaurar(arquivo.carregarSenhas());
        } catch (IOException erro) {
            LOG.error("Senhas do KScash com problema", erro);
            senhas.tornarIndisponivel();
            problemaDasSenhas = erro.getMessage();
        }
        try {
            avisos.restaurar(arquivo.carregarAvisos());
        } catch (IOException erro) {
            LOG.warn("Avisos do KScash com problema", erro);
        }
        avisosGravados = avisos.modificacoes();
        caixa.carregar();
    }

    public void salvar() {
        long agora = avisos.modificacoes();
        if (agora == avisosGravados) {
            return;
        }
        try {
            arquivo.salvarAvisos(avisos.exportar());
            avisosGravados = agora;
        } catch (IOException erro) {
            LOG.error("Falha ao gravar os avisos do KScash", erro);
        }
    }

    /** Senhas são gravadas na hora, para um erro não sumir se o servidor cair. */
    private void salvarSenhas() {
        if (!senhas.disponivel()) {
            return;
        }
        try {
            arquivo.salvarSenhas(senhas.exportar());
        } catch (IOException erro) {
            LOG.error("Falha ao gravar as senhas do KScash", erro);
            servidor.getPlayerList().getPlayers().stream()
                    .filter(j -> j.hasPermissions(2))
                    .forEach(j -> j.sendSystemMessage(Component.translatable(
                            "kscash.gravacao_falhou", String.valueOf(erro.getMessage()))));
        }
    }

    // ----- Entrada e saída -----

    void jogadorEntrou(ServerPlayer jogador) {
        entregarTelefone(jogador);
        int pendentes = avisos.entregar(jogador.getUUID());
        if (pendentes > 0) {
            RedeKSCash.enviar(jogador, new AvisoNovo(
                    new CaixaDeAvisos.Aviso(agora(), "pendentes", pendentes, "", "")));
        }
        if (problemaDasSenhas != null && jogador.hasPermissions(2)) {
            jogador.sendSystemMessage(
                    Component.translatable("kscash.senhas.danificadas", problemaDasSenhas));
        }
    }

    void jogadorSaiu(UUID jogador) {
        abertos.remove(jogador);
        liberados.remove(jogador);
        ultimaTentativa.remove(jogador);
        banco.jogadorSaiu(jogador);
        caixa.jogadorSaiu(jogador);
        bolsa.jogadorSaiu(jogador);
        pedidos.esquecer(jogador);
    }

    /** O primeiro telefone de cada jogador é de graça. */
    public void entregarTelefone(ServerPlayer jogador) {
        CompoundTag raiz = jogador.getPersistentData();
        CompoundTag permanentes = raiz.getCompound(Player.PERSISTED_NBT_TAG);
        if (permanentes.getBoolean(ENTREGUE)) {
            return;
        }
        ItemStack telefone = new ItemStack(KSCashItens.TELEFONE_KS.get());
        TelefoneKSItem.definirDono(telefone, jogador.getUUID(),
                jogador.getGameProfile().getName());
        if (!jogador.getInventory().add(telefone)) {
            jogador.drop(telefone, false);
        }
        permanentes.putBoolean(ENTREGUE, true);
        raiz.put(Player.PERSISTED_NBT_TAG, permanentes);
        jogador.sendSystemMessage(Component.translatable("kscash.telefone.entregue",
                Component.keybind("key.kscash.telefone")));
    }

    // ----- Pedidos do telefone -----

    public void atender(ServerPlayer jogador, PedidoDoTelefone pedido) {
        // Fechar é barato e não pode se perder; o resto tem intervalo mínimo.
        if (pedido.acao() != PedidoDoTelefone.Acao.FECHAR
                && !pedidos.permitir(jogador.getUUID(), pedido.acao())) {
            return;
        }
        switch (pedido.acao()) {
            case ABRIR_PELO_ATALHO -> abrirPeloAtalho(jogador).ifPresentOrElse(
                    estado -> RedeKSCash.enviar(jogador, new RespostaDoTelefone(true, estado)),
                    () -> jogador.displayClientMessage(
                            Component.translatable("kscash.telefone.sem_telefone"), true));
            case CRIAR_SENHA -> responder(jogador, criarSenha(jogador, pedido.senha()));
            case ENTRAR -> {
                if (permitirTentativa(jogador.getUUID())) {
                    responder(jogador, entrar(jogador, pedido.senha()));
                } else {
                    responder(jogador, contaAberta(jogador)
                            .map(c -> estado(jogador, c, "kscash.senha.erro.aguarde")));
                }
            }
            case MARCAR_LIDOS -> marcarLidos(jogador);
            case FECHAR -> abertos.remove(jogador.getUUID());
        }
    }

    public void usarNaMao(ServerPlayer jogador, ItemStack telefone) {
        RedeKSCash.enviar(jogador, new RespostaDoTelefone(true, abrir(jogador, telefone)));
    }

    /** Abre este telefone. Um sem dono passa a ser de quem o abriu. */
    public EstadoDoTelefone abrir(ServerPlayer jogador, ItemStack telefone) {
        if (TelefoneKSItem.dono(telefone).isEmpty()) {
            TelefoneKSItem.definirDono(telefone, jogador.getUUID(),
                    jogador.getGameProfile().getName());
        }
        UUID conta = contaDo(telefone).orElseThrow();
        abertos.put(jogador.getUUID(), conta);
        return estado(jogador, conta, "");
    }

    /**
     * A tecla do telefone: usa o da mão; senão o do próprio jogador; senão um sem dono;
     * senão o de outra pessoa.
     */
    public Optional<EstadoDoTelefone> abrirPeloAtalho(ServerPlayer jogador) {
        List<ItemStack> candidatos = new ArrayList<>();
        candidatos.add(jogador.getMainHandItem());
        candidatos.add(jogador.getOffhandItem());
        List<ItemStack> guardados = telefonesDe(jogador);
        guardados.stream().filter(t -> contaDo(t).filter(jogador.getUUID()::equals).isPresent())
                .forEach(candidatos::add);
        guardados.stream().filter(t -> TelefoneKSItem.dono(t).isEmpty()).forEach(candidatos::add);
        candidatos.addAll(guardados);
        return candidatos.stream()
                .filter(t -> t.getItem() instanceof TelefoneKSItem)
                .findFirst()
                .map(t -> abrir(jogador, t));
    }

    public Optional<EstadoDoTelefone> criarSenha(ServerPlayer jogador, String senha) {
        return contaAberta(jogador).map(conta -> {
            // Só o dono cria a própria senha, mesmo que outro esteja com o telefone.
            if (!conta.equals(jogador.getUUID())) {
                return estado(jogador, conta, "");
            }
            Senhas.Resultado resultado = senhas.criar(conta, senha);
            if (resultado == Senhas.Resultado.OK) {
                liberar(jogador.getUUID(), conta);
                salvarSenhas();
                return estado(jogador, conta, "");
            }
            return estado(jogador, conta, chaveDoErro(resultado));
        });
    }

    public Optional<EstadoDoTelefone> entrar(ServerPlayer jogador, String senha) {
        return contaAberta(jogador).map(conta -> {
            Senhas.Resultado resultado = conferirSenha(jogador, conta, senha);
            if (resultado == Senhas.Resultado.OK) {
                liberar(jogador.getUUID(), conta);
                return estado(jogador, conta, "");
            }
            return estado(jogador, conta, chaveDoErro(resultado));
        });
    }

    /** A conta aberta, só se este jogador já digitou a senha dela. */
    Optional<UUID> contaLiberada(ServerPlayer jogador) {
        return contaAberta(jogador).filter(conta ->
                liberados.getOrDefault(jogador.getUUID(), Set.of()).contains(conta));
    }

    /** Confere a senha, contando os erros. Vale para entrar e para cada pagamento. */
    Senhas.Resultado conferirSenha(ServerPlayer jogador, UUID conta, String senha) {
        long antes = senhas.modificacoes();
        Senhas.Resultado resultado = senhas.conferir(conta, senha);
        depoisDaTentativa(jogador, conta, antes, resultado);
        return resultado;
    }

    Senhas.Resultado trocarSenha(ServerPlayer jogador, UUID conta, String atual, String nova) {
        long antes = senhas.modificacoes();
        Senhas.Resultado resultado = senhas.trocar(conta, atual, nova);
        depoisDaTentativa(jogador, conta, antes, resultado);
        if (resultado == Senhas.Resultado.OK) {
            // Quem entrou com a senha antiga (em outro telefone) perde o acesso.
            liberados.forEach((quem, contas) -> {
                if (!quem.equals(jogador.getUUID())) {
                    contas.remove(conta);
                }
            });
            caixa.revogar(conta, jogador.getUUID());
            notificar(conta, new CaixaDeAvisos.Aviso(agora(), "senha_trocada", 0, "", ""));
        }
        return resultado;
    }

    private void depoisDaTentativa(ServerPlayer jogador, UUID conta, long antes,
                                   Senhas.Resultado resultado) {
        if (senhas.modificacoes() != antes) {
            salvarSenhas();
        }
        if (resultado == Senhas.Resultado.BLOQUEOU) {
            // Quem errou três vezes sai da conta, mesmo que já tivesse entrado.
            liberados.getOrDefault(jogador.getUUID(), new HashSet<>()).remove(conta);
            caixa.revogar(conta, null);
            notificar(conta, new CaixaDeAvisos.Aviso(agora(), "senha_bloqueada", 0, "", ""));
        }
    }

    int tentativasRestantes(UUID conta) {
        return senhas.tentativasRestantes(conta);
    }

    /** Manda de novo o que o telefone aberto deve mostrar. */
    void reenviarEstado(ServerPlayer jogador) {
        responder(jogador, contaAberta(jogador).map(conta -> estado(jogador, conta, "")));
    }

    /** Atualiza o saldo e o extrato de quem está com o KSbank dessas contas aberto. */
    void atualizarQuemEstaVendo(UUID... contas) {
        for (UUID conta : contas) {
            caixa.atualizarQuemEstaVendo(conta);
        }
        for (ServerPlayer jogador : servidor.getPlayerList().getPlayers()) {
            UUID aberta = abertos.get(jogador.getUUID());
            for (UUID conta : contas) {
                if (conta.equals(aberta)) {
                    banco.conta(jogador).ifPresent(dados -> RedeKSCash.enviar(jogador, dados));
                    break;
                }
            }
        }
    }

    public void marcarLidos(ServerPlayer jogador) {
        contaAberta(jogador).filter(jogador.getUUID()::equals).ifPresent(avisos::marcarLidos);
    }

    public boolean permitirTentativa(UUID jogador) {
        long agora = System.currentTimeMillis();
        Long anterior = ultimaTentativa.get(jogador);
        if (anterior != null && agora - anterior < INTERVALO_ENTRE_TENTATIVAS) {
            return false;
        }
        ultimaTentativa.put(jogador, agora);
        return true;
    }

    private void responder(ServerPlayer jogador, Optional<EstadoDoTelefone> estado) {
        estado.ifPresent(e -> RedeKSCash.enviar(jogador, new RespostaDoTelefone(false, e)));
    }

    /** A conta do telefone aberto, desde que o jogador ainda esteja com ele. */
    private Optional<UUID> contaAberta(ServerPlayer jogador) {
        UUID conta = abertos.get(jogador.getUUID());
        if (conta == null || telefonesDe(jogador).stream()
                .noneMatch(t -> contaDo(t).filter(conta::equals).isPresent())) {
            return Optional.empty();
        }
        return Optional.of(conta);
    }

    private static List<ItemStack> telefonesDe(ServerPlayer jogador) {
        List<ItemStack> telefones = new ArrayList<>();
        for (int i = 0; i < jogador.getInventory().getContainerSize(); i++) {
            ItemStack item = jogador.getInventory().getItem(i);
            if (item.getItem() instanceof TelefoneKSItem) {
                telefones.add(item);
            }
        }
        return telefones;
    }

    /** Segue a migração de conta: o telefone antigo abre a conta nova. */
    private Optional<UUID> contaDo(ItemStack telefone) {
        return TelefoneKSItem.dono(telefone)
                .map(dono -> economia.contaAtual(IdConta.jogador(dono)).uuid());
    }

    private EstadoDoTelefone estado(ServerPlayer jogador, UUID conta, String erro) {
        boolean ehDono = conta.equals(jogador.getUUID());
        EstadoDoTelefone.Acesso acesso;
        if (!senhas.disponivel()) {
            acesso = EstadoDoTelefone.Acesso.INDISPONIVEL;
        } else if (!senhas.existe(conta)) {
            acesso = ehDono ? EstadoDoTelefone.Acesso.CRIAR_SENHA
                    : EstadoDoTelefone.Acesso.DONO_SEM_SENHA;
        } else if (liberados.getOrDefault(jogador.getUUID(), Set.of()).contains(conta)) {
            acesso = EstadoDoTelefone.Acesso.LIBERADO;
        } else if (senhas.bloqueioRestante(conta) > 0) {
            acesso = EstadoDoTelefone.Acesso.BLOQUEADO;
        } else {
            acesso = EstadoDoTelefone.Acesso.PEDIR_SENHA;
        }
        return new EstadoDoTelefone(conta, nomeDa(conta), ehDono, acesso,
                (int) Math.ceil(senhas.bloqueioRestante(conta) / 1000.0),
                senhas.tentativasRestantes(conta), erro,
                ehDono ? avisos.de(conta) : List.of(), ehDono ? avisos.naoLidos(conta) : 0);
    }

    /** O que o caixa mostra: a conta de quem o usa, sempre com a senha pedida de novo. */
    EstadoDoTelefone estadoNoCaixa(UUID conta, boolean entrou, String erro) {
        EstadoDoTelefone.Acesso acesso;
        if (!senhas.disponivel()) {
            acesso = EstadoDoTelefone.Acesso.INDISPONIVEL;
        } else if (!senhas.existe(conta)) {
            acesso = EstadoDoTelefone.Acesso.CRIAR_SENHA;
        } else if (entrou) {
            acesso = EstadoDoTelefone.Acesso.LIBERADO;
        } else if (senhas.bloqueioRestante(conta) > 0) {
            acesso = EstadoDoTelefone.Acesso.BLOQUEADO;
        } else {
            acesso = EstadoDoTelefone.Acesso.PEDIR_SENHA;
        }
        return new EstadoDoTelefone(conta, nomeDa(conta), true, acesso,
                (int) Math.ceil(senhas.bloqueioRestante(conta) / 1000.0),
                senhas.tentativasRestantes(conta), erro, List.of(), 0);
    }

    Senhas.Resultado criarSenhaDoBanco(UUID conta, String senha) {
        Senhas.Resultado resultado = senhas.criar(conta, senha);
        if (resultado == Senhas.Resultado.OK) {
            salvarSenhas();
        }
        return resultado;
    }

    private String nomeDa(UUID conta) {
        return economia.nomeDe(IdConta.jogador(conta)).orElse("?");
    }

    static String chaveDoErro(Senhas.Resultado resultado) {
        return switch (resultado) {
            case ERRADA -> "kscash.senha.erro.errada";
            case FORMATO_INVALIDO -> "kscash.senha.erro.formato";
            case JA_EXISTE -> "kscash.senha.erro.ja_existe";
            default -> "";
        };
    }

    private void liberar(UUID jogador, UUID conta) {
        liberados.computeIfAbsent(jogador, chave -> new HashSet<>()).add(conta);
    }

    // ----- Administração -----

    /** Apaga a senha; o dono cria outra na próxima vez. Devolve false se não havia. */
    public boolean redefinirSenha(UUID conta) {
        if (!senhas.remover(conta)) {
            return false;
        }
        liberados.values().forEach(contas -> contas.remove(conta));
        caixa.revogar(conta, null);
        salvarSenhas();
        notificar(conta, new CaixaDeAvisos.Aviso(agora(), "senha_redefinida", 0, "", ""));
        return true;
    }

    void migrar(UUID antiga, UUID nova) {
        senhas.mover(antiga, nova);
        avisos.mover(antiga, nova);
        liberados.values().forEach(contas -> {
            contas.remove(antiga);
            contas.remove(nova);
        });
        caixa.revogar(antiga, null);
        caixa.revogar(nova, null);
        caixa.cancelarCartao(antiga);
        salvarSenhas();
        salvar();
    }

    /** Devolve null se deu certo, ou o motivo da recusa. */
    String restaurarSenhas() {
        if (senhas.disponivel()) {
            return "as senhas não estão com problema";
        }
        try {
            senhas.restaurar(arquivo.restaurarSenhas());
            problemaDasSenhas = null;
            return null;
        } catch (IOException erro) {
            LOG.error("Falha ao restaurar as senhas do KScash", erro);
            return String.valueOf(erro.getMessage());
        }
    }

    // ----- Avisos -----

    void operacaoConcluida(Operacao operacao) {
        atualizarQuemEstaVendo(operacao.origem().uuid(), operacao.destino().uuid());
        // Quem saca, deposita ou negocia ações está olhando a tela: não precisa de aviso.
        switch (operacao.tipo()) {
            case MIGRACAO, SAQUE, DEPOSITO, COMPRA_DE_ACOES, VENDA_DE_ACOES, CORRETAGEM,
                 RESULTADO_DE_ACOES -> {
                return;
            }
            default -> {
            }
        }
        String entrada = switch (operacao.tipo()) {
            case SALDO_INICIAL -> "boas_vindas";
            case TRANSFERENCIA -> "recebeu";
            case COBRANCA -> "venda";
            case CREDITO -> "credito";
            case ESTORNO -> "estorno_entrada";
            case AJUSTE_ADMINISTRATIVO -> "admin_mais";
            case MIGRACAO, SAQUE, DEPOSITO, COMPRA_DE_ACOES, VENDA_DE_ACOES, CORRETAGEM,
                 RESULTADO_DE_ACOES -> null;
        };
        String saida = switch (operacao.tipo()) {
            case TRANSFERENCIA -> "enviou";
            case COBRANCA -> "pagamento";
            case ESTORNO -> "estorno_saida";
            case AJUSTE_ADMINISTRATIVO -> "admin_menos";
            case SALDO_INICIAL, CREDITO, MIGRACAO, SAQUE, DEPOSITO, COMPRA_DE_ACOES,
                 VENDA_DE_ACOES, CORRETAGEM, RESULTADO_DE_ACOES -> null;
        };
        avisarDaOperacao(operacao, operacao.destino(), operacao.origem(), entrada);
        avisarDaOperacao(operacao, operacao.origem(), operacao.destino(), saida);
    }

    private void avisarDaOperacao(Operacao operacao, IdConta conta, IdConta outra, String tipo) {
        if (conta.doSistema() || tipo == null) {
            return;
        }
        String outro = outra.doSistema() ? "" : nomeDa(outra.uuid());
        notificar(conta.uuid(), new CaixaDeAvisos.Aviso(agora(), tipo, operacao.valor(), outro,
                curto(operacao.motivo())));
    }

    void cobrancaCriada(Cobranca cobranca) {
        atualizarQuemEstaVendo(cobranca.pagador().uuid());
        notificar(cobranca.pagador().uuid(), new CaixaDeAvisos.Aviso(agora(), "cobranca_nova",
                cobranca.valor(), "", curto(cobranca.motivo())));
    }

    private void notificar(UUID conta, CaixaDeAvisos.Aviso aviso) {
        ServerPlayer conectado = servidor.getPlayerList().getPlayer(conta);
        avisos.adicionar(conta, aviso, conectado != null);
        if (conectado != null) {
            RedeKSCash.enviar(conectado, new AvisoNovo(aviso));
        }
    }

    private long agora() {
        return servidor.overworld().getGameTime();
    }

    private static String curto(String texto) {
        return texto == null ? "" : texto.length() <= 200 ? texto : texto.substring(0, 200);
    }
}
