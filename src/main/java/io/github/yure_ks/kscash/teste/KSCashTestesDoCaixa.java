package io.github.yure_ks.kscash.teste;

import io.github.yure_ks.kscash.KSCash;
import io.github.yure_ks.kscash.api.IdConta;
import io.github.yure_ks.kscash.api.TipoMovimento;
import io.github.yure_ks.kscash.conteudo.CaixaEletronicoBlock;
import io.github.yure_ks.kscash.conteudo.CartaoKSItem;
import io.github.yure_ks.kscash.conteudo.KSCashBlocos;
import io.github.yure_ks.kscash.conteudo.KSCashItens;
import io.github.yure_ks.kscash.conteudo.NotaItem;
import io.github.yure_ks.kscash.conteudo.TelefoneKSItem;
import io.github.yure_ks.kscash.nucleo.Cedulas;
import io.github.yure_ks.kscash.rede.ContaDoBanco;
import io.github.yure_ks.kscash.rede.EstadoDoTelefone;
import io.github.yure_ks.kscash.rede.PedidoDoBanco;
import io.github.yure_ks.kscash.rede.PedidoDoCaixa;
import io.github.yure_ks.kscash.rede.RespostaDoCaixa;
import io.github.yure_ks.kscash.rede.ResultadoDoBanco;
import io.github.yure_ks.kscash.servidor.ArquivoDoTelefone;
import io.github.yure_ks.kscash.servidor.ServicoBanco;
import io.github.yure_ks.kscash.servidor.ServicoCaixa;
import io.github.yure_ks.kscash.servidor.ServicoEconomia;
import io.github.yure_ks.kscash.servidor.ServicoTelefone;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static io.github.yure_ks.kscash.teste.KSCashTestes.conferirErro;
import static io.github.yure_ks.kscash.teste.KSCashTestes.conferirSaldo;
import static io.github.yure_ks.kscash.teste.KSCashTestes.exigir;
import static io.github.yure_ks.kscash.teste.KSCashTestes.jogadorComSenha;
import static io.github.yure_ks.kscash.teste.KSCashTestes.jogadorFalso;
import static io.github.yure_ks.kscash.teste.KSCashTestes.jogadorSemDinheiro;
import static io.github.yure_ks.kscash.teste.KSCashTestes.rodar;

/** O Caixa Eletrônico KS e as notas, dentro de um servidor Minecraft. */
@GameTestHolder(KSCash.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KSCashTestesDoCaixa {

    /** Colocar, as duas metades, e nada de quebrar, explodir ou fabricar. */
    @GameTest(template = "vazio")
    public static void caixaNoMundo(GameTestHelper ajudante) {
        ServicoEconomia servico = ServicoEconomia.atual().orElse(null);
        if (servico == null) {
            ajudante.fail("O KScash não iniciou junto com o servidor");
            return;
        }
        ServerLevel mundo = ajudante.getLevel();
        BlockPos chao = ajudante.absolutePos(new BlockPos(1, 1, 1));
        mundo.setBlockAndUpdate(chao, Blocks.STONE.defaultBlockState());
        mundo.setBlockAndUpdate(chao.above(), Blocks.AIR.defaultBlockState());
        mundo.setBlockAndUpdate(chao.above(2), Blocks.AIR.defaultBlockState());

        ServerPlayer jogador = jogadorFalso(ajudante, servico, "P_");
        jogador.setPos(chao.getX() + 0.5, chao.getY() + 1, chao.getZ() + 2.5);
        BlockState base = colocar(jogador, chao);
        BlockState topo = mundo.getBlockState(chao.above(2));
        exigir(ajudante, base.getBlock() instanceof CaixaEletronicoBlock
                && base.getValue(CaixaEletronicoBlock.METADE) == DoubleBlockHalf.LOWER
                && topo.getBlock() instanceof CaixaEletronicoBlock
                && topo.getValue(CaixaEletronicoBlock.METADE) == DoubleBlockHalf.UPPER,
                "O caixa não ficou com duas metades: " + base + " / " + topo);
        exigir(ajudante, base.getDestroySpeed(mundo, chao.above()) < 0
                && KSCashBlocos.CAIXA_ELETRONICO.get().getExplosionResistance() >= 3_600_000
                && base.is(BlockTags.WITHER_IMMUNE) && base.is(BlockTags.DRAGON_IMMUNE),
                "O caixa pode ser destruído");

        // Tirar uma metade tira a outra.
        mundo.removeBlock(chao.above(), false);
        exigir(ajudante, mundo.getBlockState(chao.above(2)).isAir(), "Sobrou a metade de cima");
        colocar(jogador, chao);
        mundo.removeBlock(chao.above(2), false);
        exigir(ajudante, mundo.getBlockState(chao.above()).isAir(), "Sobrou a metade de baixo");

        // Sem espaço em cima, não dá para colocar.
        mundo.setBlockAndUpdate(chao.above(2), Blocks.STONE.defaultBlockState());
        exigir(ajudante, colocar(jogador, chao).isAir(), "Colocou sem espaço para a parte de cima");
        mundo.setBlockAndUpdate(chao.above(2), Blocks.AIR.defaultBlockState());

        exigir(ajudante, mundo.getServer().getRecipeManager()
                .byKey(ResourceLocation.fromNamespaceAndPath(KSCash.MOD_ID, "caixa_eletronico"))
                .isEmpty(), "O caixa ganhou uma receita");
        ajudante.succeed();
    }

    /** Sacar e depositar: senha, cópias, notas falsas, repetição, distância e limites. */
    @GameTest(template = "vazio")
    public static void caixaSaqueEDeposito(GameTestHelper ajudante) {
        ServicoEconomia servico = ServicoEconomia.atual().orElse(null);
        ServicoTelefone telefone = ServicoTelefone.atual().orElse(null);
        if (servico == null || telefone == null) {
            ajudante.fail("O caixa não iniciou junto com o servidor");
            return;
        }
        ServicoCaixa caixa = telefone.caixa();
        ServerPlayer jogador = jogadorFalso(ajudante, servico, "Q_");
        String nome = jogador.getGameProfile().getName();
        BlockPos posicao = instalar(ajudante, jogador);

        EstadoDoTelefone estado = caixa.abrir(jogador, posicao).orElseThrow();
        exigir(ajudante, estado.acesso() == EstadoDoTelefone.Acesso.CRIAR_SENHA,
                "Primeira vez no caixa: " + estado.acesso());
        exigir(ajudante, caixa.sacar(jogador, UUID.randomUUID(), 100, "1234").isEmpty(),
                "Sacou sem entrar");
        exigir(ajudante, caixa.criarSenha(jogador, "1234").orElseThrow().acesso()
                == EstadoDoTelefone.Acesso.LIBERADO, "Não entrou depois de criar a senha");
        // Toda vez que abre, pede a senha de novo.
        estado = caixa.abrir(jogador, posicao).orElseThrow();
        exigir(ajudante, estado.acesso() == EstadoDoTelefone.Acesso.PEDIR_SENHA,
                "Abriu sem pedir a senha: " + estado.acesso());
        exigir(ajudante, caixa.depositar(jogador, UUID.randomUUID(), tudo()).isEmpty(),
                "Depositou sem entrar");
        estado = caixa.entrar(jogador, "0000").orElseThrow();
        exigir(ajudante, estado.acesso() == EstadoDoTelefone.Acesso.PEDIR_SENHA
                && estado.erro().equals("kscash.senha.erro.errada"), "Senha errada: " + estado);
        estado = caixa.entrar(jogador, "1234").orElseThrow();
        exigir(ajudante, estado.acesso() == EstadoDoTelefone.Acesso.LIBERADO,
                "Senha certa: " + estado.acesso());

        // Sacar: a senha outra vez, o menor número de notas, sem repetir.
        conferirErro(ajudante, caixa.sacar(jogador, UUID.randomUUID(), 6_000, "0000"),
                "kscash.senha.erro.errada");
        conferirErro(ajudante, caixa.sacar(jogador, UUID.randomUUID(), 150, "1234"),
                "kscash.resultado.valor_invalido");
        conferirErro(ajudante, caixa.sacar(jogador, UUID.randomUUID(), 20_000, "1234"),
                "kscash.resultado.saldo_insuficiente");
        exigir(ajudante, notas(jogador, 20) == 0, "Saíram notas de um saque recusado");
        UUID saque = UUID.randomUUID();
        ResultadoDoBanco r = caixa.sacar(jogador, saque, 6_000, "1234").orElseThrow();
        exigir(ajudante, r.ok() && r.valor() == 6_000 && r.codigo().length() == 8,
                "Saque: " + r);
        exigir(ajudante, notas(jogador, 20) == 3 && notas(jogador, 50) == 0,
                "K$ 60 deveriam ser 3 notas de 20");
        caixa.sacar(jogador, saque, 6_000, "1234");
        exigir(ajudante, notas(jogador, 20) == 3, "O mesmo saque entregou notas duas vezes");
        conferirSaldo(ajudante, servico.economia(), nome, 4_000);
        // Gravar fora da hora, depois de um saque, grava o mundo junto.
        exigir(ajudante, servico.temNotasPendentes(), "O saque não marcou o inventário");
        exigir(ajudante, servico.salvarComInventarios() && !servico.temNotasPendentes(),
                "O mundo não foi gravado junto com o saldo");

        // Uma cópia das notas não vale dinheiro a mais.
        ItemStack original = primeiraNota(jogador);
        exigir(ajudante, NotaItem.serie(original).isPresent(), "Nota sem série");
        jogador.getInventory().setItem(20, original.copy());
        // Notas fabricadas: sem série, ou com uma série que o banco nunca emitiu.
        jogador.getInventory().setItem(21, new ItemStack(KSCashItens.nota(100), 5));
        jogador.getInventory().setItem(22, NotaItem.criar(100, UUID.randomUUID(), 5));
        UUID deposito = UUID.randomUUID();
        r = caixa.depositar(jogador, deposito, tudo()).orElseThrow();
        exigir(ajudante, r.ok() && r.valor() == 6_000 && r.recusadas() == 13,
                "Depósito com cópias e falsas: " + r);
        conferirSaldo(ajudante, servico.economia(), nome, 10_000);
        exigir(ajudante, notas(jogador, 20) == 3 && notas(jogador, 100) == 10,
                "As notas recusadas sumiram");
        conferirErro(ajudante, caixa.depositar(jogador, deposito, tudo()),
                "kscash.caixa.erro.repetido");
        conferirErro(ajudante, caixa.depositar(jogador, UUID.randomUUID(), tudo()),
                "kscash.caixa.erro.nada_aceito");
        conferirSaldo(ajudante, servico.economia(), nome, 10_000);
        jogador.getInventory().clearContent();

        // Depositar só uma parte deixa o resto no inventário.
        caixa.sacar(jogador, UUID.randomUUID(), 7_100, "1234");
        r = caixa.depositar(jogador, UUID.randomUUID(), List.of(0, 0, 1, 1)).orElseThrow();
        exigir(ajudante, r.ok() && r.valor() == 2_100, "Depósito escolhido: " + r);
        exigir(ajudante, notas(jogador, 50) == 1 && notas(jogador, 20) == 0
                && notas(jogador, 1) == 0, "Ficaram as notas erradas");
        caixa.depositar(jogador, UUID.randomUUID(), tudo());
        conferirSaldo(ajudante, servico.economia(), nome, 10_000);

        ContaDoBanco conta = telefone.banco().conta(jogador, true).orElseThrow();
        exigir(ajudante, conta.disponivelParaSaque() == 500_000 - 13_100
                && conta.extrato().stream().anyMatch(l -> l.tipo() == TipoMovimento.SAQUE
                && l.valor() == -6_000)
                && conta.extrato().stream().anyMatch(l -> l.tipo() == TipoMovimento.DEPOSITO
                && l.valor() == 6_000), "Extrato do caixa: " + conta);

        // Inventário cheio: nada sai da conta.
        for (int i = 0; i < jogador.getInventory().items.size(); i++) {
            jogador.getInventory().items.set(i, new ItemStack(Items.COBBLESTONE, 64));
        }
        conferirErro(ajudante, caixa.sacar(jogador, UUID.randomUUID(), 100, "1234"),
                "kscash.caixa.erro.inventario_cheio");
        conferirSaldo(ajudante, servico.economia(), nome, 10_000);
        jogador.getInventory().clearContent();

        // O limite do dia.
        rodar(ajudante, "kscash adicionar " + nome + " 10000", 1);
        conferirErro(ajudante, caixa.sacar(jogador, UUID.randomUUID(), 500_000, "1234"),
                "kscash.resultado.limite_excedido");
        exigir(ajudante, caixa.sacar(jogador, UUID.randomUUID(), 500_000 - 13_100, "1234")
                .orElseThrow().ok(), "Recusou dentro do limite");
        conferirErro(ajudante, caixa.sacar(jogador, UUID.randomUUID(), 100, "1234"),
                "kscash.resultado.limite_excedido");
        exigir(ajudante, servico.economia().conferir(), "As contas não fecham");

        // O cartão saiu com o inventário limpo; o telefone também serve.
        jogador.setItemInHand(InteractionHand.MAIN_HAND, telefoneDe(jogador));

        // Longe do caixa, ou sem o caixa, o servidor não atende.
        jogador.setPos(posicao.getX() + 20, posicao.getY(), posicao.getZ());
        exigir(ajudante, caixa.depositar(jogador, UUID.randomUUID(), tudo()).isEmpty(),
                "Atendeu de longe");
        jogador.setPos(posicao.getX() + 0.5, posicao.getY(), posicao.getZ() + 1.5);
        exigir(ajudante, caixa.depositar(jogador, UUID.randomUUID(), tudo()).isEmpty(),
                "Voltou a atender sem pedir a senha");
        caixa.abrir(jogador, posicao);
        caixa.entrar(jogador, "1234");
        ajudante.getLevel().removeBlock(posicao, false);
        exigir(ajudante, caixa.depositar(jogador, UUID.randomUUID(), tudo()).isEmpty(),
                "Atendeu sem o caixa no lugar");
        ajudante.succeed();
    }

    /** Cinco envios em 30 segundos: o sexto espera dois minutos, no telefone e no caixa. */
    @GameTest(template = "vazio")
    public static void muitosEnviosSeguidos(GameTestHelper ajudante) {
        ServicoEconomia servico = ServicoEconomia.atual().orElse(null);
        ServicoTelefone telefone = ServicoTelefone.atual().orElse(null);
        if (servico == null || telefone == null) {
            ajudante.fail("O telefone não iniciou junto com o servidor");
            return;
        }
        ServicoBanco banco = telefone.banco();
        ServerPlayer ana = jogadorComSenha(ajudante, servico, telefone, "G_", "1234");
        ServerPlayer bia = jogadorComSenha(ajudante, servico, telefone, "H_", "5678");
        String nome = ana.getGameProfile().getName();

        UUID ultimo = null;
        for (int i = 0; i < 5; i++) {
            ultimo = UUID.randomUUID();
            exigir(ajudante, banco.transferir(ana, ultimo, bia.getUUID(), 100, "", "1234")
                    .orElseThrow().ok(), "Recusou o envio " + (i + 1));
        }
        conferirErro(ajudante, banco.transferir(ana, UUID.randomUUID(), bia.getUUID(), 100, "",
                "1234"), "kscash.banco.erro.muitos_envios");
        long espera = banco.transferir(ana, UUID.randomUUID(), bia.getUUID(), 100, "", "1234")
                .orElseThrow().espera();
        exigir(ajudante, espera > 100 && espera <= 120, "Espera: " + espera);
        // O que já foi feito continua respondendo com o comprovante, e olhar é permitido.
        exigir(ajudante, banco.transferir(ana, ultimo, bia.getUUID(), 100, "", "1234")
                .orElseThrow().ok(), "Perdeu o comprovante de um envio feito");
        exigir(ajudante, banco.conta(ana).isPresent(), "O bloqueio tirou o acesso ao saldo");

        BlockPos posicao = instalar(ajudante, ana);
        telefone.caixa().abrir(ana, posicao);
        telefone.caixa().entrar(ana, "1234");
        conferirErro(ajudante, banco.transferir(ana, true, UUID.randomUUID(), bia.getUUID(), 100,
                "", "1234"), "kscash.banco.erro.muitos_envios");
        // Sacar e pagar cobranças não são envios.
        exigir(ajudante, telefone.caixa().sacar(ana, UUID.randomUUID(), 100, "1234")
                .orElseThrow().ok(), "O bloqueio segurou um saque");
        rodar(ajudante, "kscash teste cobrar " + nome + " 1,00", 1);
        exigir(ajudante, banco.pagar(ana, UUID.randomUUID(),
                banco.conta(ana).orElseThrow().cobrancas().get(0).id(), "1234")
                .orElseThrow().ok(), "O bloqueio segurou um pagamento");
        conferirSaldo(ajudante, servico.economia(), nome, 10_000 - 500 - 100 - 100);
        exigir(ajudante, servico.economia().saldo(IdConta.jogador(bia.getUUID())).orElse(0)
                == 10_500, "A outra conta recebeu errado");
        ajudante.succeed();
    }

    /** Conta nova sem dinheiro, cartão no primeiro uso, e o que abre o caixa depois. */
    @GameTest(template = "vazio")
    public static void cartaoNoCaixa(GameTestHelper ajudante) {
        ServicoEconomia servico = ServicoEconomia.atual().orElse(null);
        ServicoTelefone telefone = ServicoTelefone.atual().orElse(null);
        if (servico == null || telefone == null) {
            ajudante.fail("O caixa não iniciou junto com o servidor");
            return;
        }
        ServicoCaixa caixa = telefone.caixa();
        ServerPlayer ana = jogadorSemDinheiro(ajudante, servico, "V_");
        ServerPlayer bia = jogadorSemDinheiro(ajudante, servico, "W_");
        BlockPos posicao = instalar(ajudante, ana);
        bia.setPos(ana.getX(), ana.getY(), ana.getZ());
        conferirSaldo(ajudante, servico.economia(), ana.getGameProfile().getName(), 0);

        // Primeiro uso: sem nada na mão, e o cartão vem depois da senha.
        exigir(ajudante, caixa.abrir(ana, posicao).isPresent(), "Não abriu no primeiro uso");
        exigir(ajudante, cartoes(ana).isEmpty(), "Cartão antes da senha");
        caixa.criarSenha(ana, "1234");
        exigir(ajudante, cartoes(ana).size() == 1, "Cartões: " + cartoes(ana).size());
        ItemStack cartao = cartoes(ana).get(0).copy();
        String numero = CartaoKSItem.numero(cartao);
        exigir(ajudante, numero.matches("9057[0-9]{12}")
                && CartaoKSItem.dono(cartao).filter(ana.getUUID()::equals).isPresent()
                && CartaoKSItem.nomeDoDono(cartao).equals(ana.getGameProfile().getName()),
                "Cartão errado: " + cartao.getTag());
        try {
            exigir(ajudante, numero.equals(new ArquivoDoTelefone(servico.pasta())
                    .carregarCartoes().get(ana.getUUID())), "O cartão não foi gravado");
        } catch (IOException erro) {
            ajudante.fail("Não leu os cartões gravados: " + erro);
        }
        caixa.abrir(ana, posicao);
        caixa.entrar(ana, "1234");
        exigir(ajudante, cartoes(ana).size() == 1, "Ganhou um segundo cartão sozinho");

        // Depois do cartão, mãos vazias não abrem.
        ana.getInventory().clearContent();
        exigir(ajudante, caixa.abrir(ana, posicao).isEmpty(), "Abriu sem cartão nem telefone");
        exigir(ajudante, caixa.entrar(ana, "1234").isEmpty(), "Entrou sem cartão nem telefone");
        ana.setItemInHand(InteractionHand.MAIN_HAND, cartao.copy());
        exigir(ajudante, caixa.abrir(ana, posicao).isPresent(), "Não abriu com o cartão");
        ana.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        ana.setItemInHand(InteractionHand.OFF_HAND, cartao.copy());
        exigir(ajudante, caixa.abrir(ana, posicao).isPresent(), "Não abriu com a outra mão");
        ana.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        ana.setItemInHand(InteractionHand.MAIN_HAND,
                new ItemStack(KSCashItens.TELEFONE_KS.get()));
        exigir(ajudante, caixa.abrir(ana, posicao).isPresent()
                && TelefoneKSItem.dono(ana.getMainHandItem()).filter(ana.getUUID()::equals)
                .isPresent(), "Não abriu com o telefone");
        ItemStack telefoneDaAna = ana.getMainHandItem().copy();

        // De outra pessoa não serve, nem para quem ainda não tem cartão.
        for (ItemStack deOutro : List.of(cartao, telefoneDaAna)) {
            bia.setItemInHand(InteractionHand.MAIN_HAND, deOutro.copy());
            exigir(ajudante, caixa.abrir(bia, posicao).isEmpty(),
                    "Abriu com o que é de outra pessoa: " + deOutro);
        }
        bia.getInventory().clearContent();
        exigir(ajudante, caixa.abrir(bia, posicao).isPresent(), "Não abriu para a segunda conta");
        caixa.criarSenha(bia, "5678");
        bia.getInventory().clearContent();
        bia.setItemInHand(InteractionHand.MAIN_HAND, cartao.copy());
        exigir(ajudante, caixa.abrir(bia, posicao).isEmpty(), "O cartão da Ana abriu para a Bia");

        // Cartão fabricado, com o dono certo e outro número.
        ana.setItemInHand(InteractionHand.MAIN_HAND, CartaoKSItem.criar(ana.getUUID(),
                ana.getGameProfile().getName(), "9057000000000000"));
        exigir(ajudante, caixa.abrir(ana, posicao).isEmpty(), "Abriu com cartão inventado");
        ana.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(KSCashItens.CARTAO_KS.get()));
        exigir(ajudante, caixa.abrir(ana, posicao).isEmpty(), "Abriu com cartão sem dono");

        // 2ª via: pede a senha, e o cartão anterior deixa de valer.
        exigir(ajudante, caixa.segundaVia(ana, UUID.randomUUID(), "1234").isEmpty(),
                "2ª via sem entrar na conta");
        ana.getInventory().clearContent();
        ana.setItemInHand(InteractionHand.MAIN_HAND, cartao.copy());
        caixa.abrir(ana, posicao);
        caixa.entrar(ana, "1234");
        conferirErro(ajudante, caixa.segundaVia(ana, UUID.randomUUID(), "0000"),
                "kscash.senha.erro.errada");
        exigir(ajudante, cartoes(ana).size() == 1, "Senha errada deu cartão");
        for (int i = 1; i < ana.getInventory().items.size(); i++) {
            ana.getInventory().items.set(i, new ItemStack(Items.COBBLESTONE, 64));
        }
        conferirErro(ajudante, caixa.segundaVia(ana, UUID.randomUUID(), "1234"),
                "kscash.caixa.erro.cartao_sem_espaco");
        exigir(ajudante, caixa.abrir(ana, posicao).isPresent(),
                "Sem espaço, o cartão antigo deveria continuar valendo");
        caixa.entrar(ana, "1234");
        ana.getInventory().items.set(1, ItemStack.EMPTY);
        exigir(ajudante, caixa.segundaVia(ana, UUID.randomUUID(), "1234").orElseThrow().ok(),
                "Não deu a 2ª via");
        ItemStack novo = cartoes(ana).stream()
                .filter(item -> !CartaoKSItem.numero(item).equals(numero))
                .findFirst().orElse(ItemStack.EMPTY).copy();
        exigir(ajudante, !novo.isEmpty(), "A 2ª via veio com o mesmo número");
        ana.getInventory().clearContent();
        ana.setItemInHand(InteractionHand.MAIN_HAND, cartao.copy());
        exigir(ajudante, caixa.abrir(ana, posicao).isEmpty(), "O cartão cancelado abriu");
        ana.setItemInHand(InteractionHand.MAIN_HAND, novo);
        exigir(ajudante, caixa.abrir(ana, posicao).isPresent(), "O cartão novo não abriu");

        // Inventário cheio no primeiro uso: entra, e o cartão fica para a próxima vez.
        ServerPlayer caio = jogadorSemDinheiro(ajudante, servico, "X_");
        caio.setPos(ana.getX(), ana.getY(), ana.getZ());
        for (int i = 0; i < caio.getInventory().items.size(); i++) {
            caio.getInventory().items.set(i, new ItemStack(Items.COBBLESTONE, 64));
        }
        caixa.abrir(caio, posicao);
        exigir(ajudante, caixa.criarSenha(caio, "1234").orElseThrow().acesso()
                == EstadoDoTelefone.Acesso.LIBERADO && cartoes(caio).isEmpty(),
                "Com o inventário cheio");
        caio.getInventory().clearContent();
        exigir(ajudante, caixa.abrir(caio, posicao).isPresent(),
                "Sem cartão entregue, não pode exigir cartão");
        caixa.entrar(caio, "1234");
        exigir(ajudante, cartoes(caio).size() == 1, "O cartão não veio depois");

        // Migração de conta: o cartão do nome antigo é cancelado.
        rodar(ajudante, "kscash conta migrar " + ana.getGameProfile().getName() + " "
                + bia.getGameProfile().getName() + " confirmar", 1);
        try {
            exigir(ajudante, !new ArquivoDoTelefone(servico.pasta()).carregarCartoes()
                    .containsKey(ana.getUUID()), "O cartão antigo continuou gravado");
        } catch (IOException erro) {
            ajudante.fail("Não leu os cartões gravados: " + erro);
        }
        ajudante.succeed();
    }

    @GameTest(template = "vazio")
    public static void mensagensDoCaixa(GameTestHelper ajudante) {
        EstadoDoTelefone estado = new EstadoDoTelefone(UUID.randomUUID(), "Jogador", true,
                EstadoDoTelefone.Acesso.PEDIR_SENHA, 0, 3, "", List.of(), 0);
        PedidoDoCaixa entrar = new PedidoDoCaixa(PedidoDoCaixa.Acao.ENTRAR, "1234");
        RespostaDoCaixa abrir = new RespostaDoCaixa(RespostaDoCaixa.Tipo.ABRIR, estado);
        PedidoDoBanco sacar = PedidoDoBanco.sacar(UUID.randomUUID(), 12_300, "1234");
        PedidoDoBanco depositar = PedidoDoBanco.depositar(UUID.randomUUID(),
                List.of(Integer.MAX_VALUE, 0, 2, 3));
        PedidoDoBanco peloCaixa = PedidoDoBanco.atualizar().peloCaixa();
        ResultadoDoBanco resultado = new ResultadoDoBanco(UUID.randomUUID(), true, "", 0,
                "1A2B3C4D", 48_000, 12_300, 4, 90);
        PedidoDoBanco segundaVia = PedidoDoBanco.segundaVia(UUID.randomUUID(), "1234");
        FriendlyByteBuf dados = new FriendlyByteBuf(Unpooled.buffer());
        entrar.escrever(dados);
        abrir.escrever(dados);
        sacar.escrever(dados);
        depositar.escrever(dados);
        peloCaixa.escrever(dados);
        resultado.escrever(dados);
        segundaVia.escrever(dados);
        exigir(ajudante, PedidoDoCaixa.ler(dados).equals(entrar), "O pedido do caixa mudou");
        exigir(ajudante, RespostaDoCaixa.ler(dados).equals(abrir), "A resposta mudou");
        exigir(ajudante, PedidoDoBanco.ler(dados).equals(sacar), "O saque mudou no caminho");
        exigir(ajudante, PedidoDoBanco.ler(dados).equals(depositar), "O depósito mudou");
        exigir(ajudante, PedidoDoBanco.ler(dados).equals(peloCaixa) && peloCaixa.noCaixa(),
                "O pedido pelo caixa mudou");
        exigir(ajudante, ResultadoDoBanco.ler(dados).equals(resultado), "O resultado mudou");
        exigir(ajudante, PedidoDoBanco.ler(dados).equals(segundaVia) && segundaVia.noCaixa(),
                "O pedido de 2ª via mudou");
        exigir(ajudante, dados.readableBytes() == 0, "Sobraram bytes no pacote");
        dados.release();
        ajudante.succeed();
    }

    /** Usa o item do caixa em cima do bloco dado e devolve o que ficou no lugar. */
    private static BlockState colocar(ServerPlayer jogador, BlockPos chao) {
        ItemStack item = new ItemStack(KSCashItens.CAIXA_ELETRONICO.get());
        jogador.setItemInHand(InteractionHand.MAIN_HAND, item);
        item.useOn(new UseOnContext(jogador, InteractionHand.MAIN_HAND, new BlockHitResult(
                Vec3.atCenterOf(chao).add(0, 0.5, 0), Direction.UP, chao, false)));
        jogador.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        return jogador.level().getBlockState(chao.above());
    }

    /** Um caixa ao lado do jogador; devolve a posição da parte de baixo. */
    private static BlockPos instalar(GameTestHelper ajudante, ServerPlayer jogador) {
        BlockPos posicao = ajudante.absolutePos(new BlockPos(1, 1, 1));
        BlockState caixa = KSCashBlocos.CAIXA_ELETRONICO.get().defaultBlockState();
        ajudante.getLevel().setBlockAndUpdate(posicao, caixa);
        ajudante.getLevel().setBlockAndUpdate(posicao.above(),
                caixa.setValue(CaixaEletronicoBlock.METADE, DoubleBlockHalf.UPPER));
        jogador.setPos(posicao.getX() + 0.5, posicao.getY(), posicao.getZ() + 1.5);
        return posicao;
    }

    private static List<Integer> tudo() {
        return new ArrayList<>(java.util.Collections.nCopies(Cedulas.VALORES.size(),
                Integer.MAX_VALUE));
    }

    private static int notas(ServerPlayer jogador, int valor) {
        return jogador.getInventory().items.stream()
                .filter(item -> item.is(KSCashItens.nota(valor)))
                .mapToInt(ItemStack::getCount).sum();
    }

    private static List<ItemStack> cartoes(ServerPlayer jogador) {
        return jogador.getInventory().items.stream()
                .filter(item -> item.getItem() instanceof CartaoKSItem).toList();
    }

    private static ItemStack telefoneDe(ServerPlayer jogador) {
        ItemStack telefone = new ItemStack(KSCashItens.TELEFONE_KS.get());
        TelefoneKSItem.definirDono(telefone, jogador.getUUID(),
                jogador.getGameProfile().getName());
        return telefone;
    }

    private static ItemStack primeiraNota(ServerPlayer jogador) {
        Optional<ItemStack> nota = jogador.getInventory().items.stream()
                .filter(item -> item.getItem() instanceof NotaItem).findFirst();
        return nota.orElseThrow();
    }
}
