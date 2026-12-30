package io.github.yure_ks.kscash.servidor;

import io.github.yure_ks.kscash.api.Cobranca;
import io.github.yure_ks.kscash.api.EstadoCobranca;
import io.github.yure_ks.kscash.api.IdConta;
import io.github.yure_ks.kscash.api.Pedido;
import io.github.yure_ks.kscash.api.Resposta;
import io.github.yure_ks.kscash.api.Resultado;
import io.github.yure_ks.kscash.api.Transferencia;
import io.github.yure_ks.kscash.nucleo.Economia;
import io.github.yure_ks.kscash.nucleo.Senhas;
import io.github.yure_ks.kscash.rede.ContaDoBanco;
import io.github.yure_ks.kscash.rede.Destinatarios;
import io.github.yure_ks.kscash.rede.PedidoDoBanco;
import io.github.yure_ks.kscash.rede.RedeKSCash;
import io.github.yure_ks.kscash.rede.ResultadoDoBanco;
import net.minecraft.SharedConstants;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.fml.ModList;

import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * As operações do KSbank. Tudo é conferido aqui: se o jogador entrou na conta, se a senha
 * está certa e se o dinheiro pode sair.
 */
public final class ServicoBanco {
    /** Motivo gravado quando a pessoa não escreve mensagem. */
    public static final String SEM_MENSAGEM = "Transferência";
    private static final String MOD = "kscash";
    /** O menor tempo entre dois pedidos iguais que não usam senha, do mesmo jogador. */
    private static final long INTERVALO_ENTRE_CONSULTAS = 150;

    private final MinecraftServer servidor;
    private final Economia economia;
    private final ServicoTelefone telefone;
    /** Jogador → quando ele fez cada tipo de pedido pela última vez. */
    private final Map<UUID, Map<PedidoDoBanco.Acao, Long>> ultimas = new HashMap<>();

    ServicoBanco(MinecraftServer servidor, Economia economia, ServicoTelefone telefone) {
        this.servidor = servidor;
        this.economia = economia;
        this.telefone = telefone;
    }

    public void atender(ServerPlayer jogador, PedidoDoBanco p) {
        boolean usaSenha = p.acao() == PedidoDoBanco.Acao.TRANSFERIR
                || p.acao() == PedidoDoBanco.Acao.PAGAR
                || p.acao() == PedidoDoBanco.Acao.TROCAR_SENHA;
        if (usaSenha && !telefone.permitirTentativa(jogador.getUUID())) {
            RedeKSCash.enviar(jogador, falha(p.pedido(), "kscash.senha.erro.aguarde"));
            return;
        }
        // Um jogo modificado não pode pesar o servidor repetindo pedidos sem parar.
        if (!usaSenha && !permitirConsulta(jogador.getUUID(), p.acao())) {
            if (p.acao() == PedidoDoBanco.Acao.RECUSAR) {
                RedeKSCash.enviar(jogador, falha(p.pedido(), "kscash.senha.erro.aguarde"));
            }
            return;
        }
        switch (p.acao()) {
            case ATUALIZAR -> conta(jogador).ifPresentOrElse(
                    dados -> RedeKSCash.enviar(jogador, dados),
                    () -> telefone.reenviarEstado(jogador));
            case DESTINATARIOS -> destinatarios(jogador).ifPresentOrElse(
                    lista -> RedeKSCash.enviar(jogador, lista),
                    () -> telefone.reenviarEstado(jogador));
            case TRANSFERIR -> responder(jogador, p.pedido(), transferir(jogador, p.pedido(),
                    p.alvo(), p.valor(), p.texto(), p.senha()));
            case PAGAR -> responder(jogador, p.pedido(),
                    pagar(jogador, p.pedido(), p.alvo(), p.senha()));
            case RECUSAR -> responder(jogador, p.pedido(), recusar(jogador, p.pedido(), p.alvo()));
            case TROCAR_SENHA -> responder(jogador, p.pedido(),
                    trocarSenha(jogador, p.pedido(), p.senha(), p.novaSenha()));
        }
    }

    public boolean permitirConsulta(UUID jogador, PedidoDoBanco.Acao acao) {
        long agora = System.currentTimeMillis();
        Map<PedidoDoBanco.Acao, Long> feitas =
                ultimas.computeIfAbsent(jogador, j -> new EnumMap<>(PedidoDoBanco.Acao.class));
        Long anterior = feitas.get(acao);
        if (anterior != null && agora - anterior < INTERVALO_ENTRE_CONSULTAS) {
            return false;
        }
        feitas.put(acao, agora);
        return true;
    }

    void jogadorSaiu(UUID jogador) {
        ultimas.remove(jogador);
    }

    private void responder(ServerPlayer jogador, UUID pedido, Optional<ResultadoDoBanco> resultado) {
        RedeKSCash.enviar(jogador,
                resultado.orElseGet(() -> falha(pedido, "kscash.banco.erro.sem_acesso")));
        // Depois de um bloqueio, ou sem acesso, o telefone volta para a tela de senha.
        if (resultado.map(r -> !r.ok()).orElse(true)) {
            telefone.reenviarEstado(jogador);
        }
    }

    /** Saldo, extrato e cobranças; vazio se o jogador não entrou na conta. */
    public Optional<ContaDoBanco> conta(ServerPlayer jogador) {
        return telefone.contaLiberada(jogador).map(uuid -> {
            IdConta conta = IdConta.jogador(uuid);
            List<ContaDoBanco.Linha> extrato =
                    economia.historico(conta, ContaDoBanco.MAXIMO_DE_LINHAS).stream()
                            .map(m -> new ContaDoBanco.Linha(m.tipo(), m.tick(), m.valor(),
                                    nome(m.contraparte()), m.motivo(), codigo(m.transacao())))
                            .toList();
            List<ContaDoBanco.Pendente> cobrancas = economia.cobrancasPendentes(conta).stream()
                    .limit(ContaDoBanco.MAXIMO_DE_COBRANCAS)
                    .map(this::pendente)
                    .toList();
            return new ContaDoBanco(nome(conta), codigo(uuid), economia.saldo(conta).orElse(0),
                    extrato, cobrancas);
        });
    }

    private ContaDoBanco.Pendente pendente(EstadoCobranca estado) {
        Cobranca cobranca = estado.cobranca();
        return new ContaDoBanco.Pendente(estado.id(), cobranca.valor(), cobranca.motivo(),
                cortado(nomeDoMod(cobranca.pedido().modId()), 128), nome(cobranca.recebedor()),
                economia.venceNoDia(estado.id()).orElse(0));
    }

    public Optional<Destinatarios> destinatarios(ServerPlayer jogador) {
        return telefone.contaLiberada(jogador).map(conta -> new Destinatarios(
                economia.contasAtivas().stream()
                        .filter(c -> !c.conta().uuid().equals(conta))
                        .map(c -> new Destinatarios.Pessoa(c.conta().uuid(), c.nome(),
                                servidor.getPlayerList().getPlayer(c.conta().uuid()) != null,
                                c.teste()))
                        .sorted(Comparator.comparing((Destinatarios.Pessoa p) -> !p.conectado()))
                        .limit(Destinatarios.MAXIMO)
                        .toList()));
    }

    public Optional<ResultadoDoBanco> transferir(ServerPlayer jogador, UUID pedido, UUID destino,
                                                 long valor, String mensagem, String senha) {
        return telefone.contaLiberada(jogador).map(conta -> {
            String texto = mensagem.strip();
            IdConta para = IdConta.jogador(destino);
            // Dados errados são recusados antes de gastar uma tentativa de senha.
            if (!mensagemValida(texto)) {
                return falha(pedido, "kscash.banco.erro.mensagem");
            }
            if (destino.equals(conta) || !economia.existe(para)) {
                return falha(pedido, chave(Resultado.CONTA_INEXISTENTE));
            }
            if (valor <= 0) {
                return falha(pedido, chave(Resultado.VALOR_INVALIDO));
            }
            Optional<ResultadoDoBanco> recusa = semSenha(pedido, conta,
                    telefone.conferirSenha(jogador, conta, senha));
            if (recusa.isPresent()) {
                return recusa.get();
            }
            return doResultado(pedido, economia.transferir(new Transferencia(
                    new Pedido(MOD, conta + ":" + pedido), IdConta.jogador(conta), para, valor,
                    texto.isEmpty() ? SEM_MENSAGEM : texto)));
        });
    }

    public Optional<ResultadoDoBanco> pagar(ServerPlayer jogador, UUID pedido, UUID cobranca,
                                            String senha) {
        return telefone.contaLiberada(jogador).map(conta -> {
            Optional<ResultadoDoBanco> recusa = semSenha(pedido, conta,
                    telefone.conferirSenha(jogador, conta, senha));
            return recusa.orElseGet(() -> doResultado(pedido,
                    economia.aprovarCobranca(IdConta.jogador(conta), cobranca)));
        });
    }

    /** Recusar não move dinheiro, por isso não pede a senha de novo. */
    public Optional<ResultadoDoBanco> recusar(ServerPlayer jogador, UUID pedido, UUID cobranca) {
        return telefone.contaLiberada(jogador).map(conta -> {
            Resposta resposta = economia.recusarCobranca(IdConta.jogador(conta), cobranca);
            telefone.atualizarQuemEstaVendo(conta);
            return resposta.sucesso()
                    ? new ResultadoDoBanco(pedido, true, "", 0, "", agora())
                    : falha(pedido, chave(resposta.resultado()));
        });
    }

    public Optional<ResultadoDoBanco> trocarSenha(ServerPlayer jogador, UUID pedido,
                                                  String atual, String nova) {
        return telefone.contaLiberada(jogador).map(conta -> {
            // Como na criação, só o dono mexe na própria senha.
            if (!conta.equals(jogador.getUUID())) {
                return falha(pedido, chave(Resultado.SEM_PERMISSAO));
            }
            Optional<ResultadoDoBanco> recusa = semSenha(pedido, conta,
                    telefone.trocarSenha(jogador, conta, atual, nova));
            return recusa.orElseGet(
                    () -> new ResultadoDoBanco(pedido, true, "", 0, "", agora()));
        });
    }

    private Optional<ResultadoDoBanco> semSenha(UUID pedido, UUID conta, Senhas.Resultado senha) {
        String erro = switch (senha) {
            case OK -> null;
            case ERRADA -> "kscash.senha.erro.errada";
            case BLOQUEOU, BLOQUEADA -> "kscash.senha.erro.bloqueada";
            case FORMATO_INVALIDO -> "kscash.senha.erro.formato";
            case JA_EXISTE, SEM_SENHA, INDISPONIVEL -> "kscash.senha.indisponivel";
        };
        return erro == null ? Optional.empty() : Optional.of(new ResultadoDoBanco(pedido, false,
                erro, telefone.tentativasRestantes(conta), "", 0));
    }

    private ResultadoDoBanco doResultado(UUID pedido, Resposta resposta) {
        return resposta.sucesso()
                ? new ResultadoDoBanco(pedido, true, "", 0, codigo(resposta.id()), agora())
                : falha(pedido, chave(resposta.resultado()));
    }

    private static ResultadoDoBanco falha(UUID pedido, String erro) {
        return new ResultadoDoBanco(pedido, false, erro, 0, "", 0);
    }

    private static String chave(Resultado resultado) {
        return "kscash.resultado." + resultado.name().toLowerCase(Locale.ROOT);
    }

    /** Sem códigos de cor (§) nem caracteres de controle. */
    private static boolean mensagemValida(String texto) {
        return texto.length() <= PedidoDoBanco.TAMANHO_DA_MENSAGEM
                && texto.chars().allMatch(c -> SharedConstants.isAllowedChatCharacter((char) c));
    }

    private String nome(IdConta conta) {
        return conta == null ? "" : economia.nomeDe(conta).orElse("?");
    }

    private static String nomeDoMod(String modId) {
        if (modId.startsWith(MOD)) {
            return "KScash";
        }
        return ModList.get().getModContainerById(modId)
                .map(mod -> mod.getModInfo().getDisplayName())
                .orElse(modId);
    }

    /** Um nome de mod comprido demais não pode impedir o envio da lista. */
    private static String cortado(String texto, int maximo) {
        return texto.length() <= maximo ? texto : texto.substring(0, maximo);
    }

    /** Os primeiros 8 caracteres, para o comprovante. */
    private static String codigo(UUID id) {
        return id.toString().substring(0, 8).toUpperCase(Locale.ROOT);
    }

    private long agora() {
        return servidor.overworld().getGameTime();
    }
}
