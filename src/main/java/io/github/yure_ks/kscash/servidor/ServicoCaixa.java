package io.github.yure_ks.kscash.servidor;

import io.github.yure_ks.kscash.api.IdConta;
import io.github.yure_ks.kscash.api.Pedido;
import io.github.yure_ks.kscash.api.Resultado;
import io.github.yure_ks.kscash.conteudo.CaixaEletronicoBlock;
import io.github.yure_ks.kscash.conteudo.CartaoKSItem;
import io.github.yure_ks.kscash.conteudo.NotaItem;
import io.github.yure_ks.kscash.conteudo.TelefoneKSItem;
import io.github.yure_ks.kscash.nucleo.Cartoes;
import io.github.yure_ks.kscash.nucleo.Cedulas;
import io.github.yure_ks.kscash.nucleo.Economia;
import io.github.yure_ks.kscash.nucleo.Senhas;
import io.github.yure_ks.kscash.rede.EstadoDoTelefone;
import io.github.yure_ks.kscash.rede.PedidoDoCaixa;
import io.github.yure_ks.kscash.rede.RedeKSCash;
import io.github.yure_ks.kscash.rede.RespostaDoCaixa;
import io.github.yure_ks.kscash.rede.ResultadoDoBanco;
import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.slf4j.Logger;

import java.io.IOException;
import java.security.SecureRandom;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * O que o caixa eletrônico decide: quem está usando qual caixa, se entrou na conta, o
 * cartão, e a troca entre saldo e notas. O caixa abre a conta de quem o usa, e pede a senha
 * toda vez. Quem já recebeu o cartão precisa estar com ele, ou com o Ks phone, na mão.
 */
public final class ServicoCaixa {
    /** A distância, em blocos, até onde o caixa responde. */
    private static final double ALCANCE = 8;
    private static final String MOD = "kscash";
    private static final Logger LOG = LogUtils.getLogger();

    private final MinecraftServer servidor;
    private final Economia economia;
    private final ServicoTelefone telefone;
    private final ArquivoDoTelefone arquivo;
    private final Cartoes cartoes = new Cartoes(new SecureRandom());
    /** Jogador → o caixa que ele está usando. */
    private final Map<UUID, Sessao> sessoes = new HashMap<>();

    private record Sessao(ResourceKey<Level> mundo, BlockPos posicao, UUID conta,
                          boolean liberada) {
        private Sessao com(boolean entrou) {
            return new Sessao(mundo, posicao, conta, entrou);
        }
    }

    ServicoCaixa(MinecraftServer servidor, Economia economia, ServicoTelefone telefone,
                 ArquivoDoTelefone arquivo) {
        this.servidor = servidor;
        this.economia = economia;
        this.telefone = telefone;
        this.arquivo = arquivo;
    }

    void carregar() {
        try {
            cartoes.restaurar(arquivo.carregarCartoes());
        } catch (IOException erro) {
            LOG.warn("Cartões do KScash com problema", erro);
        }
    }

    // ----- Entrar e sair -----

    /** Botão direito no bloco. */
    public void usar(ServerPlayer jogador, BlockPos posicao) {
        abrir(jogador, posicao).ifPresent(estado -> RedeKSCash.enviar(jogador,
                new RespostaDoCaixa(RespostaDoCaixa.Tipo.ABRIR, estado)));
    }

    /**
     * Começa de novo, sem acesso: a senha é pedida a cada vez que o caixa é aberto. Vazio, com
     * o motivo na tela do jogador, se ele não apresentou o cartão ou o telefone.
     */
    public Optional<EstadoDoTelefone> abrir(ServerPlayer jogador, BlockPos posicao) {
        UUID conta = economia.contaAtual(IdConta.jogador(jogador.getUUID())).uuid();
        sessoes.remove(jogador.getUUID());
        Optional<String> recusa = recusaNaEntrada(jogador, conta);
        if (recusa.isPresent()) {
            jogador.displayClientMessage(Component.translatable(recusa.get()), true);
            return Optional.empty();
        }
        sessoes.put(jogador.getUUID(), new Sessao(jogador.level().dimension(),
                posicao.immutable(), conta, false));
        return sessaoValida(jogador).map(s -> telefone.estadoNoCaixa(s.conta(), false, ""));
    }

    public void atender(ServerPlayer jogador, PedidoDoCaixa pedido) {
        if (pedido.acao() == PedidoDoCaixa.Acao.FECHAR) {
            sessoes.remove(jogador.getUUID());
            return;
        }
        if (!telefone.permitirTentativa(jogador.getUUID())) {
            enviarEstado(jogador, "kscash.senha.erro.aguarde");
            return;
        }
        Optional<EstadoDoTelefone> estado = pedido.acao() == PedidoDoCaixa.Acao.ENTRAR
                ? entrar(jogador, pedido.senha()) : criarSenha(jogador, pedido.senha());
        estado.ifPresentOrElse(
                e -> RedeKSCash.enviar(jogador,
                        new RespostaDoCaixa(RespostaDoCaixa.Tipo.ATUALIZAR, e)),
                () -> enviarEstado(jogador, ""));
    }

    public Optional<EstadoDoTelefone> entrar(ServerPlayer jogador, String senha) {
        return sessaoValida(jogador).map(sessao -> {
            Senhas.Resultado resultado = telefone.conferirSenha(jogador, sessao.conta(), senha);
            boolean entrou = resultado == Senhas.Resultado.OK;
            sessoes.put(jogador.getUUID(), sessao.com(entrou));
            if (entrou) {
                entregarPrimeiroCartao(jogador, sessao.conta());
            }
            return telefone.estadoNoCaixa(sessao.conta(), entrou,
                    ServicoTelefone.chaveDoErro(resultado));
        });
    }

    /** Para quem ainda não tem senha do banco. */
    public Optional<EstadoDoTelefone> criarSenha(ServerPlayer jogador, String senha) {
        return sessaoValida(jogador).map(sessao -> {
            // Só o dono cria a própria senha.
            if (!sessao.conta().equals(jogador.getUUID())) {
                return telefone.estadoNoCaixa(sessao.conta(), false, "");
            }
            Senhas.Resultado resultado = telefone.criarSenhaDoBanco(sessao.conta(), senha);
            boolean entrou = resultado == Senhas.Resultado.OK;
            sessoes.put(jogador.getUUID(), sessao.com(entrou));
            if (entrou) {
                entregarPrimeiroCartao(jogador, sessao.conta());
            }
            return telefone.estadoNoCaixa(sessao.conta(), entrou,
                    ServicoTelefone.chaveDoErro(resultado));
        });
    }

    // ----- Cartão -----

    /**
     * O que falta para este jogador usar o caixa, como chave de tradução; vazio se pode.
     * Vale o que está nas mãos. Cartão e telefone só servem para o próprio dono. Quem ainda
     * não recebeu o cartão não precisa apresentar nada.
     */
    private Optional<String> recusaNaEntrada(ServerPlayer jogador, UUID conta) {
        boolean deOutro = false;
        boolean cancelado = false;
        for (ItemStack item : List.of(jogador.getMainHandItem(), jogador.getOffhandItem())) {
            if (item.getItem() instanceof CartaoKSItem) {
                Optional<UUID> dono = CartaoKSItem.dono(item);
                if (dono.isEmpty()) {
                    continue;
                }
                if (!contaDe(dono.get()).equals(conta)) {
                    deOutro = true;
                } else if (cartoes.vale(conta, CartaoKSItem.numero(item))) {
                    return Optional.empty();
                } else {
                    cancelado = true;
                }
            } else if (item.getItem() instanceof TelefoneKSItem) {
                Optional<UUID> dono = TelefoneKSItem.dono(item);
                // Como ao abrir o telefone: um sem dono fica com quem usar primeiro.
                if (dono.isEmpty()) {
                    TelefoneKSItem.definirDono(item, jogador.getUUID(),
                            jogador.getGameProfile().getName());
                    return Optional.empty();
                }
                if (contaDe(dono.get()).equals(conta)) {
                    return Optional.empty();
                }
                deOutro = true;
            }
        }
        if (deOutro) {
            return Optional.of("kscash.caixa.erro.de_outro");
        }
        if (cartoes.numeroDe(conta).isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(cancelado
                ? "kscash.caixa.erro.cartao_cancelado" : "kscash.caixa.erro.sem_cartao");
    }

    private UUID contaDe(UUID dono) {
        return economia.contaAtual(IdConta.jogador(dono)).uuid();
    }

    /** No primeiro uso do caixa, depois da senha. Sem espaço, fica para a próxima vez. */
    private void entregarPrimeiroCartao(ServerPlayer jogador, UUID conta) {
        if (!conta.equals(jogador.getUUID()) || cartoes.numeroDe(conta).isPresent()) {
            return;
        }
        if (jogador.getInventory().getFreeSlot() < 0) {
            jogador.sendSystemMessage(Component.translatable("kscash.cartao.sem_espaco"));
            return;
        }
        entregarCartao(jogador, conta);
        jogador.sendSystemMessage(Component.translatable("kscash.cartao.entregue"));
    }

    /** Um cartão novo no inventário, que precisa ter um espaço livre; o anterior é cancelado. */
    private void entregarCartao(ServerPlayer jogador, UUID conta) {
        String numero = cartoes.emitir(conta);
        jogador.getInventory().add(CartaoKSItem.criar(jogador.getUUID(),
                jogador.getGameProfile().getName(), numero));
        salvarCartoes();
    }

    /** Vazio se o jogador não entrou na conta. */
    public Optional<ResultadoDoBanco> segundaVia(ServerPlayer jogador, UUID pedido,
                                                 String senha) {
        return contaLiberada(jogador).map(conta -> {
            if (!conta.equals(jogador.getUUID())) {
                return ResultadoDoBanco.falha(pedido,
                        ServicoBanco.chave(Resultado.SEM_PERMISSAO));
            }
            Optional<ResultadoDoBanco> recusa = telefone.banco().semSenha(pedido, conta,
                    telefone.conferirSenha(jogador, conta, senha));
            if (recusa.isPresent()) {
                return recusa.get();
            }
            if (jogador.getInventory().getFreeSlot() < 0) {
                return ResultadoDoBanco.falha(pedido, "kscash.caixa.erro.cartao_sem_espaco");
            }
            entregarCartao(jogador, conta);
            return ResultadoDoBanco.feito(pedido, "", agora(), 0, 0);
        });
    }

    /** Na migração de conta: o cartão do nome antigo deixa de valer. */
    void cancelarCartao(UUID conta) {
        if (cartoes.cancelar(conta)) {
            salvarCartoes();
        }
    }

    /** Gravado na hora, como as senhas. */
    private void salvarCartoes() {
        try {
            arquivo.salvarCartoes(cartoes.exportar());
        } catch (IOException erro) {
            LOG.error("Falha ao gravar os cartões do KScash", erro);
            servidor.getPlayerList().getPlayers().stream()
                    .filter(j -> j.hasPermissions(2))
                    .forEach(j -> j.sendSystemMessage(Component.translatable(
                            "kscash.gravacao_falhou", String.valueOf(erro.getMessage()))));
        }
    }

    /** A conta, só se o jogador digitou a senha neste caixa e continua junto dele. */
    Optional<UUID> contaLiberada(ServerPlayer jogador) {
        return sessaoValida(jogador).filter(Sessao::liberada).map(Sessao::conta);
    }

    private Optional<Sessao> sessaoValida(ServerPlayer jogador) {
        Sessao sessao = sessoes.get(jogador.getUUID());
        if (sessao == null) {
            return Optional.empty();
        }
        BlockPos posicao = sessao.posicao();
        boolean junto = jogador.isAlive()
                && jogador.level().dimension() == sessao.mundo()
                && jogador.distanceToSqr(posicao.getX() + 0.5, posicao.getY() + 0.5,
                posicao.getZ() + 0.5) <= ALCANCE * ALCANCE
                && jogador.level().isLoaded(posicao)
                && jogador.level().getBlockState(posicao).getBlock() instanceof CaixaEletronicoBlock
                && economia.contaAtual(IdConta.jogador(sessao.conta())).uuid()
                .equals(sessao.conta());
        if (!junto) {
            sessoes.remove(jogador.getUUID());
            return Optional.empty();
        }
        return Optional.of(sessao);
    }

    /** Manda o que o caixa deve mostrar agora, ou manda fechar. */
    void enviarEstado(ServerPlayer jogador, String erro) {
        sessaoValida(jogador).ifPresentOrElse(
                s -> RedeKSCash.enviar(jogador, new RespostaDoCaixa(RespostaDoCaixa.Tipo.ATUALIZAR,
                        telefone.estadoNoCaixa(s.conta(), s.liberada(), erro))),
                () -> RedeKSCash.enviar(jogador, new RespostaDoCaixa(RespostaDoCaixa.Tipo.FECHAR,
                        telefone.estadoNoCaixa(jogador.getUUID(), false, ""))));
    }

    /** Tira o acesso aos caixas abertos nesta conta, menos o de quem pediu a mudança. */
    void revogar(UUID conta, UUID menos) {
        sessoes.replaceAll((jogador, sessao) ->
                sessao.conta().equals(conta) && !jogador.equals(menos)
                        ? sessao.com(false) : sessao);
    }

    void jogadorSaiu(UUID jogador) {
        sessoes.remove(jogador);
    }

    /** Atualiza o saldo de quem está dentro desta conta num caixa. */
    void atualizarQuemEstaVendo(UUID conta) {
        for (ServerPlayer jogador : servidor.getPlayerList().getPlayers()) {
            Sessao sessao = sessoes.get(jogador.getUUID());
            if (sessao != null && sessao.liberada() && sessao.conta().equals(conta)) {
                telefone.banco().conta(jogador, true)
                        .ifPresent(dados -> RedeKSCash.enviar(jogador, dados));
            }
        }
    }

    // ----- Notas -----

    /** Vazio se o jogador não entrou na conta. */
    public Optional<ResultadoDoBanco> sacar(ServerPlayer jogador, UUID pedido, long valor,
                                            String senha) {
        return contaLiberada(jogador).map(conta -> {
            if (valor <= 0 || valor % 100 != 0) {
                return ResultadoDoBanco.falha(pedido, "kscash.resultado.valor_invalido");
            }
            Optional<ResultadoDoBanco> recusa = telefone.banco().semSenha(pedido, conta,
                    telefone.conferirSenha(jogador, conta, senha));
            if (recusa.isPresent()) {
                return recusa.get();
            }
            IdConta id = IdConta.jogador(conta);
            Pedido chave = new Pedido(MOD, conta + ":saque:" + pedido);
            // Sem espaço para as notas, nada é debitado.
            if (!economia.pedidoAtendido(chave) && valor <= economia.disponivelParaSaque(id)
                    && valor <= economia.saldo(id).orElse(0) && !cabem(jogador, valor)) {
                return ResultadoDoBanco.falha(pedido, "kscash.caixa.erro.inventario_cheio");
            }
            Economia.Saque saque = economia.sacar(chave, id, valor);
            if (!saque.notas().isEmpty()) {
                ServicoEconomia.atual().ifPresent(ServicoEconomia::notasMudaram);
            }
            saque.notas().forEach(maco -> entregar(jogador,
                    NotaItem.criar(maco.valor(), maco.serie(), 1), maco.quantidade()));
            return saque.resposta().sucesso()
                    ? ResultadoDoBanco.feito(pedido, ServicoBanco.codigo(saque.resposta().id()),
                    agora(), valor, 0)
                    : ResultadoDoBanco.falha(pedido,
                    ServicoBanco.chave(saque.resposta().resultado()));
        });
    }

    /**
     * Tira do inventário as notas pedidas que o banco reconhece e credita o valor. As
     * cópias, as sem série e as de outros valores ficam onde estão.
     *
     * @param quantas quantas notas de cada valor, na ordem de {@link Cedulas#VALORES}
     */
    public Optional<ResultadoDoBanco> depositar(ServerPlayer jogador, UUID pedido,
                                                List<Integer> quantas) {
        return contaLiberada(jogador).map(conta -> {
            if (quantas.size() != Cedulas.VALORES.size()
                    || quantas.stream().anyMatch(q -> q == null || q < 0)) {
                return ResultadoDoBanco.falha(pedido, "kscash.resultado.pedido_invalido");
            }
            Pedido chave = new Pedido(MOD, conta + ":deposito:" + pedido);
            if (economia.pedidoAtendido(chave)) {
                return ResultadoDoBanco.falha(pedido, "kscash.caixa.erro.repetido");
            }
            int[] tem = new int[quantas.size()];
            int[] tiradas = new int[quantas.size()];
            Map<Cedulas.Maco, Integer> porSerie = new HashMap<>();
            List<ItemStack> retiradas = new ArrayList<>();
            for (ItemStack item : inventario(jogador)) {
                if (!(item.getItem() instanceof NotaItem nota)) {
                    continue;
                }
                int i = Cedulas.VALORES.indexOf(nota.valor());
                tem[i] += item.getCount();
                Optional<UUID> serie = NotaItem.serie(item);
                if (serie.isEmpty()) {
                    continue;
                }
                Cedulas.Maco tipo = new Cedulas.Maco(serie.get(), nota.valor(), 0);
                int restam = economia.restantes(serie.get(), nota.valor())
                        - porSerie.getOrDefault(tipo, 0);
                int leva = Math.min(item.getCount(),
                        Math.min(quantas.get(i) - tiradas[i], restam));
                if (leva <= 0) {
                    continue;
                }
                retiradas.add(item.copyWithCount(leva));
                item.shrink(leva);
                tiradas[i] += leva;
                porSerie.merge(tipo, leva, Integer::sum);
            }
            int recusadas = 0;
            for (int i = 0; i < tem.length; i++) {
                recusadas += Math.max(0, Math.min(quantas.get(i), tem[i]) - tiradas[i]);
            }
            if (retiradas.isEmpty()) {
                return new ResultadoDoBanco(pedido, false, "kscash.caixa.erro.nada_aceito", 0, "",
                        0, 0, recusadas, 0);
            }
            List<Cedulas.Maco> macos = porSerie.entrySet().stream()
                    .map(e -> new Cedulas.Maco(e.getKey().serie(), e.getKey().valor(),
                            e.getValue()))
                    .toList();
            Economia.Deposito deposito = null;
            try {
                deposito = economia.depositar(chave, IdConta.jogador(conta), macos);
            } finally {
                // Recusado, ou um erro de outro mod: as notas voltam. Devolver nunca cria
                // dinheiro, porque o banco sabe quais notas ainda valem.
                if (deposito == null || !deposito.resposta().sucesso()) {
                    retiradas.forEach(item -> entregar(jogador, item, item.getCount()));
                }
            }
            if (!deposito.resposta().sucesso()) {
                return ResultadoDoBanco.falha(pedido,
                        ServicoBanco.chave(deposito.resposta().resultado()));
            }
            ServicoEconomia.atual().ifPresent(ServicoEconomia::notasMudaram);
            return ResultadoDoBanco.feito(pedido, ServicoBanco.codigo(deposito.resposta().id()),
                    agora(), deposito.total(), recusadas);
        });
    }

    /** O inventário principal e a segunda mão. */
    private static List<ItemStack> inventario(ServerPlayer jogador) {
        List<ItemStack> itens = new ArrayList<>(jogador.getInventory().items);
        itens.addAll(jogador.getInventory().offhand);
        return itens;
    }

    /** Notas de uma série nova não se juntam a nenhuma pilha: cada uma pede um espaço. */
    private static boolean cabem(ServerPlayer jogador, long valor) {
        long livres = jogador.getInventory().items.stream().filter(ItemStack::isEmpty).count();
        long precisa = 0;
        for (int quantidade : Cedulas.distribuir(valor / 100)) {
            precisa += (quantidade + 63L) / 64;
        }
        return precisa <= livres;
    }

    /** Em pilhas de até 64; o que não couber cai no chão, aos pés do jogador. */
    private static void entregar(ServerPlayer jogador, ItemStack modelo, int quantidade) {
        while (quantidade > 0) {
            ItemStack pilha = modelo.copyWithCount(
                    Math.min(quantidade, modelo.getMaxStackSize()));
            quantidade -= pilha.getCount();
            jogador.getInventory().add(pilha);
            if (!pilha.isEmpty()) {
                jogador.drop(pilha, false);
            }
        }
    }

    private long agora() {
        return servidor.overworld().getGameTime();
    }
}
