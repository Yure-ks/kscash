package io.github.yure_ks.kscash.teste;

import com.mojang.authlib.GameProfile;
import io.github.yure_ks.kscash.KSCash;
import io.github.yure_ks.kscash.api.Cobranca;
import io.github.yure_ks.kscash.api.IdConta;
import io.github.yure_ks.kscash.api.KSCashAcesso;
import io.github.yure_ks.kscash.api.KSCashApi;
import io.github.yure_ks.kscash.api.Pedido;
import io.github.yure_ks.kscash.api.Resultado;
import io.github.yure_ks.kscash.api.evento.KSCashEvento;
import io.github.yure_ks.kscash.conteudo.KSCashItens;
import io.github.yure_ks.kscash.conteudo.TelefoneKSItem;
import io.github.yure_ks.kscash.nucleo.CaixaDeAvisos;
import io.github.yure_ks.kscash.nucleo.Economia;
import io.github.yure_ks.kscash.nucleo.RegrasEconomia;
import io.github.yure_ks.kscash.nucleo.Vigia;
import io.github.yure_ks.kscash.rede.AvisoNovo;
import io.github.yure_ks.kscash.rede.EstadoDoTelefone;
import io.github.yure_ks.kscash.rede.PedidoDoTelefone;
import io.github.yure_ks.kscash.rede.RespostaDoTelefone;
import io.github.yure_ks.kscash.servidor.ApiKSCash;
import io.github.yure_ks.kscash.servidor.Armazenamento;
import io.github.yure_ks.kscash.servidor.ArquivoDoTelefone;
import io.github.yure_ks.kscash.servidor.AvisosForge;
import io.github.yure_ks.kscash.servidor.Persistencia;
import io.github.yure_ks.kscash.servidor.ServicoEconomia;
import io.github.yure_ks.kscash.servidor.ServicoTelefone;
import io.netty.buffer.Unpooled;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

/** Testes executados dentro de um servidor Minecraft, na compilação automática. */
@GameTestHolder(KSCash.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KSCashTestes {

    @GameTest(template = "vazio")
    public static void telefoneRegistrado(GameTestHelper ajudante) {
        ResourceLocation telefone = ResourceLocation.fromNamespaceAndPath(KSCash.MOD_ID, "telefone_ks");
        if (!ForgeRegistries.ITEMS.containsKey(telefone)) {
            ajudante.fail("O item Ks phone não foi registrado");
        }
        ajudante.succeed();
    }

    /** A API dentro do jogo: os avisos do Forge chegam e conseguem cancelar. */
    @GameTest(template = "vazio")
    public static void apiAvisaECancela(GameTestHelper ajudante) {
        MinecraftServer servidor = ajudante.getLevel().getServer();
        Economia economia = new Economia(RegrasEconomia.padrao(),
                () -> servidor.overworld().getGameTime(), new AvisosForge());
        KSCashApi api = new ApiKSCash(economia, servidor::isSameThread);
        IdConta jogador = IdConta.jogador(UUID.randomUUID());

        List<KSCashEvento.Depois> recebidos = new ArrayList<>();
        Consumer<KSCashEvento.Antes> barrar = aviso -> {
            if (jogador.equals(aviso.operacao().origem()) && aviso.operacao().valor() == 500) {
                aviso.setCanceled(true);
            }
        };
        Consumer<KSCashEvento.Depois> anotar = aviso -> {
            if (jogador.equals(aviso.operacao().origem())
                    || jogador.equals(aviso.operacao().destino())) {
                recebidos.add(aviso);
            }
        };
        MinecraftForge.EVENT_BUS.addListener(EventPriority.NORMAL, false,
                KSCashEvento.Antes.class, barrar);
        MinecraftForge.EVENT_BUS.addListener(EventPriority.NORMAL, false,
                KSCashEvento.Depois.class, anotar);
        try {
            economia.abrirConta(jogador);
            Resultado barrada = api.cobrar(new Cobranca(new Pedido("kscash_teste", "1"),
                    jogador, 500, null, "Teste")).resultado();
            if (barrada != Resultado.CANCELADA) {
                ajudante.fail("O aviso não cancelou a cobrança: " + barrada);
            }
            Resultado aceita = api.cobrar(new Cobranca(new Pedido("kscash_teste", "2"),
                    jogador, 700, null, "Teste")).resultado();
            if (aceita != Resultado.SUCESSO) {
                ajudante.fail("A cobrança falhou: " + aceita);
            }
            if (api.saldo(jogador).orElse(-1) != 9_300) {
                ajudante.fail("Saldo errado: " + api.saldo(jogador));
            }
            // Um aviso do saldo inicial e um da cobrança aceita.
            if (recebidos.size() != 2) {
                ajudante.fail("Avisos recebidos: " + recebidos.size());
            }
        } finally {
            MinecraftForge.EVENT_BUS.unregister(barrar);
            MinecraftForge.EVENT_BUS.unregister(anotar);
        }
        ajudante.succeed();
    }

    /** Os comandos mudam os saldos, e o que foi gravado no mundo pode ser lido de novo. */
    @GameTest(template = "vazio")
    public static void comandosEGravacao(GameTestHelper ajudante) {
        MinecraftServer servidor = ajudante.getLevel().getServer();
        ServicoEconomia servico = ServicoEconomia.atual().orElse(null);
        if (servico == null || KSCashAcesso.obter().isEmpty()) {
            ajudante.fail("O KScash não iniciou junto com o servidor");
            return;
        }
        String sufixo = UUID.randomUUID().toString().substring(0, 8);
        String a = "A_" + sufixo;
        String b = "B_" + sufixo;

        rodar(ajudante, "kscash teste criar " + a, 1);
        rodar(ajudante, "kscash teste criar " + b, 1);
        rodar(ajudante, "kscash adicionar " + a + " 50,00", 1);
        rodar(ajudante, "kscash retirar " + a + " 20", 1);
        rodar(ajudante, "kscash teste transferir " + a + " " + b + " K$ 30", 1);
        rodar(ajudante, "kscash retirar " + a + " 100000", 0);
        rodar(ajudante, "kscash adicionar " + a + " dez", 0);
        rodar(ajudante, "kscash saldo " + a, 1);
        rodar(ajudante, "kscash extrato " + a, 1);
        rodar(ajudante, "kscash economia", 1);
        rodar(ajudante, "kscash copias", 1);
        rodar(ajudante, "kscash restaurar 1", 0);

        conferirSaldo(ajudante, servico.economia(), a, 10_000);
        conferirSaldo(ajudante, servico.economia(), b, 13_000);

        if (!servico.salvar()) {
            ajudante.fail("A gravação falhou");
        }
        Economia relida = new Economia(RegrasEconomia.padrao(),
                () -> servidor.overworld().getGameTime(), Vigia.NENHUM);
        new Persistencia(relida, new Armazenamento(servico.pasta())).carregar();
        if (relida.motivoDoBloqueio().isPresent()) {
            ajudante.fail("Não leu o que gravou: " + relida.motivoDoBloqueio().get());
        }
        conferirSaldo(ajudante, relida, a, 10_000);
        conferirSaldo(ajudante, relida, b, 13_000);
        try {
            String registro = Files.readString(servico.pasta().resolve("administracao.log"));
            if (!registro.contains("| /kscash adicionar " + a + " 50,00 | feito")
                    || !registro.contains("| /kscash retirar " + a + " 100000 | recusado")) {
                ajudante.fail("Ação de administrador sem registro: " + registro);
            }
        } catch (IOException erro) {
            ajudante.fail("Sem o registro de administração: " + erro);
        }
        ajudante.succeed();
    }

    /** O telefone no servidor: entrega, dono, senha, bloqueio e redefinição. */
    @GameTest(template = "vazio")
    public static void telefoneContaESenha(GameTestHelper ajudante) {
        ServicoEconomia servico = ServicoEconomia.atual().orElse(null);
        ServicoTelefone telefone = ServicoTelefone.atual().orElse(null);
        if (servico == null || telefone == null) {
            ajudante.fail("O telefone não iniciou junto com o servidor");
            return;
        }
        ServerPlayer dono = jogadorFalso(ajudante, servico, "D_");
        ServerPlayer outro = jogadorFalso(ajudante, servico, "O_");

        telefone.entregarTelefone(dono);
        telefone.entregarTelefone(dono);
        List<ItemStack> entregues = telefonesNoInventario(dono);
        exigir(ajudante, entregues.size() == 1, "Telefones entregues: " + entregues.size());
        ItemStack doDono = entregues.get(0);
        exigir(ajudante, TelefoneKSItem.dono(doDono).filter(dono.getUUID()::equals).isPresent(),
                "O telefone entregue não ficou com o nome de quem recebeu");

        EstadoDoTelefone estado = telefone.abrirPeloAtalho(dono).orElseThrow();
        exigir(ajudante, estado.acesso() == EstadoDoTelefone.Acesso.CRIAR_SENHA && estado.ehDono(),
                "Primeira abertura: " + estado.acesso());
        exigir(ajudante, temAviso(estado, "boas_vindas"), "Faltou o aviso de boas-vindas");
        estado = telefone.criarSenha(dono, "12").orElseThrow();
        exigir(ajudante, estado.erro().equals("kscash.senha.erro.formato"),
                "Senha curta aceita: " + estado.erro());
        estado = telefone.criarSenha(dono, "4821").orElseThrow();
        exigir(ajudante, estado.acesso() == EstadoDoTelefone.Acesso.LIBERADO,
                "Depois de criar a senha: " + estado.acesso());

        // Outra pessoa com o telefone: pede a senha e não mostra os avisos do dono.
        outro.getInventory().setItem(0, doDono.copy());
        estado = telefone.abrirPeloAtalho(outro).orElseThrow();
        exigir(ajudante, estado.acesso() == EstadoDoTelefone.Acesso.PEDIR_SENHA && !estado.ehDono()
                && estado.avisos().isEmpty() && estado.naoLidos() == 0,
                "Telefone de outra pessoa: " + estado);
        telefone.criarSenha(outro, "1111");
        for (int i = 0; i < 3; i++) {
            estado = telefone.entrar(outro, "0000").orElseThrow();
        }
        exigir(ajudante, estado.acesso() == EstadoDoTelefone.Acesso.BLOQUEADO,
                "Depois de três erros: " + estado.acesso());
        estado = telefone.entrar(outro, "4821").orElseThrow();
        exigir(ajudante, estado.acesso() == EstadoDoTelefone.Acesso.BLOQUEADO,
                "Entrou durante o bloqueio");
        estado = telefone.abrirPeloAtalho(dono).orElseThrow();
        exigir(ajudante, temAviso(estado, "senha_bloqueada"), "O dono não foi avisado do bloqueio");

        // Sem o telefone no inventário, o servidor não atende.
        ItemStack guardado = dono.getInventory().getItem(0).copy();
        dono.getInventory().setItem(0, ItemStack.EMPTY);
        exigir(ajudante, telefone.entrar(dono, "4821").isEmpty(), "Atendeu sem o telefone");
        dono.getInventory().setItem(0, guardado);

        try {
            exigir(ajudante, new ArquivoDoTelefone(servico.pasta()).carregarSenhas()
                    .containsKey(dono.getUUID()), "A senha não foi gravada no mundo");
        } catch (IOException erro) {
            ajudante.fail("Não leu as senhas gravadas: " + erro);
        }

        rodar(ajudante, "kscash conta redefinir " + dono.getGameProfile().getName(), 1);
        estado = telefone.abrirPeloAtalho(dono).orElseThrow();
        exigir(ajudante, estado.acesso() == EstadoDoTelefone.Acesso.CRIAR_SENHA,
                "Depois de redefinir: " + estado.acesso());
        exigir(ajudante, temAviso(estado, "senha_redefinida"), "O dono não soube da redefinição");

        // Um telefone fabricado fica com quem o usa primeiro.
        ServerPlayer terceiro = jogadorFalso(ajudante, servico, "T_");
        terceiro.getInventory().setItem(0, new ItemStack(KSCashItens.TELEFONE_KS.get()));
        estado = telefone.abrirPeloAtalho(terceiro).orElseThrow();
        exigir(ajudante, estado.ehDono() && TelefoneKSItem.dono(terceiro.getInventory().getItem(0))
                .filter(terceiro.getUUID()::equals).isPresent(), "Telefone novo sem dono");
        ajudante.succeed();
    }

    @GameTest(template = "vazio")
    public static void receitaDoTelefone(GameTestHelper ajudante) {
        MinecraftServer servidor = ajudante.getLevel().getServer();
        Recipe<?> receita = servidor.getRecipeManager()
                .byKey(ResourceLocation.fromNamespaceAndPath(KSCash.MOD_ID, "telefone_ks"))
                .orElse(null);
        if (receita == null) {
            ajudante.fail("A receita do Ks phone não carregou");
            return;
        }
        exigir(ajudante, receita.getResultItem(servidor.registryAccess())
                .is(KSCashItens.TELEFONE_KS.get()), "A receita não fabrica o Ks phone");
        exigir(ajudante, receita.getIngredients().size() == 9, "A receita não é 3x3");
        for (int i = 0; i < 9; i++) {
            Item esperado = i == 4 ? Items.GLASS : i == 7 ? Items.REDSTONE : Items.IRON_INGOT;
            exigir(ajudante, receita.getIngredients().get(i).test(new ItemStack(esperado)),
                    "Ingrediente errado na posição " + i);
        }
        ajudante.succeed();
    }

    /** O que o servidor escreve no pacote é o que o cliente lê. */
    @GameTest(template = "vazio")
    public static void mensagensDoTelefone(GameTestHelper ajudante) {
        CaixaDeAvisos.Aviso aviso =
                new CaixaDeAvisos.Aviso(48_000, "recebeu", 123_456, "Amigo", "Aluguel");
        EstadoDoTelefone estado = new EstadoDoTelefone(UUID.randomUUID(), "Jogador", true,
                EstadoDoTelefone.Acesso.BLOQUEADO, 599, 0, "kscash.senha.erro.errada",
                List.of(aviso), 1);
        FriendlyByteBuf dados = new FriendlyByteBuf(Unpooled.buffer());
        new RespostaDoTelefone(true, estado).escrever(dados);
        new AvisoNovo(aviso).escrever(dados);
        new PedidoDoTelefone(PedidoDoTelefone.Acao.ENTRAR, "123456").escrever(dados);
        exigir(ajudante, RespostaDoTelefone.ler(dados).equals(new RespostaDoTelefone(true, estado)),
                "A resposta mudou no caminho");
        exigir(ajudante, AvisoNovo.ler(dados).aviso().equals(aviso), "O aviso mudou no caminho");
        exigir(ajudante, PedidoDoTelefone.ler(dados)
                .equals(new PedidoDoTelefone(PedidoDoTelefone.Acao.ENTRAR, "123456")),
                "O pedido mudou no caminho");
        exigir(ajudante, dados.readableBytes() == 0, "Sobraram bytes no pacote");
        dados.release();
        ajudante.succeed();
    }

    private static ServerPlayer jogadorFalso(GameTestHelper ajudante, ServicoEconomia servico,
                                             String prefixo) {
        UUID id = UUID.randomUUID();
        String nome = prefixo + id.toString().substring(0, 8);
        ServerPlayer jogador =
                FakePlayerFactory.get(ajudante.getLevel(), new GameProfile(id, nome));
        servico.economia().registrarJogador(IdConta.jogador(id), nome);
        return jogador;
    }

    private static List<ItemStack> telefonesNoInventario(ServerPlayer jogador) {
        List<ItemStack> telefones = new ArrayList<>();
        for (int i = 0; i < jogador.getInventory().getContainerSize(); i++) {
            ItemStack item = jogador.getInventory().getItem(i);
            if (item.getItem() instanceof TelefoneKSItem) {
                telefones.add(item);
            }
        }
        return telefones;
    }

    private static boolean temAviso(EstadoDoTelefone estado, String tipo) {
        return estado.avisos().stream().anyMatch(a -> a.tipo().equals(tipo));
    }

    private static void exigir(GameTestHelper ajudante, boolean condicao, String problema) {
        if (!condicao) {
            ajudante.fail(problema);
        }
    }

    private static void rodar(GameTestHelper ajudante, String comando, int esperado) {
        MinecraftServer servidor = ajudante.getLevel().getServer();
        int resultado = servidor.getCommands()
                .performPrefixedCommand(servidor.createCommandSourceStack(), comando);
        if (resultado != esperado) {
            ajudante.fail("/" + comando + " devolveu " + resultado);
        }
    }

    private static void conferirSaldo(GameTestHelper ajudante, Economia economia, String nome,
                                      long esperado) {
        long saldo = economia.procurarPorNome(nome)
                .map(conta -> economia.saldo(conta).orElse(-1))
                .orElse(-1L);
        if (saldo != esperado) {
            ajudante.fail("Saldo de " + nome + ": " + saldo + " em vez de " + esperado);
        }
    }
}
