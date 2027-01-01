package io.github.yure_ks.kscash.teste;

import com.mojang.authlib.GameProfile;
import io.github.yure_ks.kscash.KSCash;
import io.github.yure_ks.kscash.api.Cobranca;
import io.github.yure_ks.kscash.api.IdConta;
import io.github.yure_ks.kscash.api.KSCashAcesso;
import io.github.yure_ks.kscash.api.KSCashApi;
import io.github.yure_ks.kscash.api.Pedido;
import io.github.yure_ks.kscash.api.Resultado;
import io.github.yure_ks.kscash.api.TipoMovimento;
import io.github.yure_ks.kscash.api.evento.KSCashEvento;
import io.github.yure_ks.kscash.conteudo.KSCashItens;
import io.github.yure_ks.kscash.conteudo.TelefoneKSItem;
import io.github.yure_ks.kscash.nucleo.CaixaDeAvisos;
import io.github.yure_ks.kscash.nucleo.Economia;
import io.github.yure_ks.kscash.nucleo.RegrasEconomia;
import io.github.yure_ks.kscash.nucleo.Vigia;
import io.github.yure_ks.kscash.rede.AvisoNovo;
import io.github.yure_ks.kscash.rede.ContaDoBanco;
import io.github.yure_ks.kscash.rede.Destinatarios;
import io.github.yure_ks.kscash.rede.EstadoDoTelefone;
import io.github.yure_ks.kscash.rede.PedidoDoBanco;
import io.github.yure_ks.kscash.rede.PedidoDoTelefone;
import io.github.yure_ks.kscash.rede.RespostaDoTelefone;
import io.github.yure_ks.kscash.rede.ResultadoDoBanco;
import io.github.yure_ks.kscash.servidor.ApiKSCash;
import io.github.yure_ks.kscash.servidor.Armazenamento;
import io.github.yure_ks.kscash.servidor.ArquivoDoTelefone;
import io.github.yure_ks.kscash.servidor.AvisosForge;
import io.github.yure_ks.kscash.servidor.Persistencia;
import io.github.yure_ks.kscash.servidor.ServicoBanco;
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
import java.util.Optional;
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
        Economia economia = new Economia(RegrasEconomia.padrao().comSaldoInicial(10_000),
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
        // Conta nova começa sem nada; o dinheiro do teste vem do administrador.
        conferirSaldo(ajudante, servico.economia(), a, 0);
        rodar(ajudante, "kscash adicionar " + a + " 100", 1);
        rodar(ajudante, "kscash adicionar " + b + " 100", 1);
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
        exigir(ajudante, !temAviso(estado, "boas_vindas"),
                "Conta nova ainda ganha dinheiro ao entrar");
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

    /** Enviar dinheiro pelo KSbank: senha a cada envio, nada em dobro, bloqueio. */
    @GameTest(template = "vazio")
    public static void ksbankTransferencias(GameTestHelper ajudante) {
        ServicoEconomia servico = ServicoEconomia.atual().orElse(null);
        ServicoTelefone telefone = ServicoTelefone.atual().orElse(null);
        if (servico == null || telefone == null) {
            ajudante.fail("O telefone não iniciou junto com o servidor");
            return;
        }
        ServicoBanco banco = telefone.banco();
        ServerPlayer ana = jogadorComSenha(ajudante, servico, telefone, "A_", "1234");
        ServerPlayer bia = jogadorComSenha(ajudante, servico, telefone, "B_", "5678");
        String nomeDaAna = ana.getGameProfile().getName();
        String nomeDaBia = bia.getGameProfile().getName();

        // Com o telefone aberto mas sem a senha, o servidor não mostra nem move nada.
        ServerPlayer semSenha = jogadorFalso(ajudante, servico, "S_");
        telefone.entregarTelefone(semSenha);
        telefone.abrirPeloAtalho(semSenha);
        exigir(ajudante, banco.conta(semSenha).isEmpty()
                && banco.destinatarios(semSenha).isEmpty()
                && banco.transferir(semSenha, UUID.randomUUID(), bia.getUUID(), 100, "", "1234")
                        .isEmpty(), "Atendeu sem a senha");

        exigir(ajudante, banco.permitirConsulta(ana.getUUID(), PedidoDoBanco.Acao.ATUALIZAR)
                && !banco.permitirConsulta(ana.getUUID(), PedidoDoBanco.Acao.ATUALIZAR)
                && banco.permitirConsulta(ana.getUUID(), PedidoDoBanco.Acao.DESTINATARIOS),
                "O limite de pedidos repetidos está errado");

        List<Destinatarios.Pessoa> pessoas = banco.destinatarios(ana).orElseThrow().pessoas();
        exigir(ajudante, pessoas.stream().anyMatch(p -> p.conta().equals(bia.getUUID()))
                && pessoas.stream().noneMatch(p -> p.conta().equals(ana.getUUID())),
                "A lista de quem recebe está errada");

        UUID pedido = UUID.randomUUID();
        ResultadoDoBanco r = banco.transferir(ana, pedido, bia.getUUID(), 2_000, "Pizza", "0000")
                .orElseThrow();
        exigir(ajudante, !r.ok() && r.erro().equals("kscash.senha.erro.errada")
                && r.tentativas() == 2, "Senha errada: " + r);
        conferirSaldo(ajudante, servico.economia(), nomeDaAna, 10_000);

        r = banco.transferir(ana, pedido, bia.getUUID(), 2_000, " Pizza ", "1234").orElseThrow();
        exigir(ajudante, r.ok() && r.codigo().length() == 8, "Transferência: " + r);
        ResultadoDoBanco repetido = banco
                .transferir(ana, pedido, bia.getUUID(), 2_000, "Pizza", "1234").orElseThrow();
        exigir(ajudante, repetido.ok() && repetido.codigo().equals(r.codigo()),
                "Pedido repetido: " + repetido);
        conferirSaldo(ajudante, servico.economia(), nomeDaAna, 8_000);
        conferirSaldo(ajudante, servico.economia(), nomeDaBia, 12_000);
        r = banco.transferir(ana, pedido, bia.getUUID(), 3_000, "Pizza", "1234").orElseThrow();
        exigir(ajudante, !r.ok(), "O mesmo código pagou um valor diferente");

        ContaDoBanco conta = banco.conta(ana).orElseThrow();
        exigir(ajudante, conta.saldo() == 8_000 && conta.nome().equals(nomeDaAna),
                "Dados da conta: " + conta.nome() + " " + conta.saldo());
        exigir(ajudante, conta.extrato().stream().anyMatch(l -> l.valor() == -2_000
                && l.tipo() == TipoMovimento.TRANSFERENCIA && l.outro().equals(nomeDaBia)
                && l.motivo().equals("Pizza") && l.codigo().equals(repetido.codigo())),
                "Extrato: " + conta.extrato());

        // Dados errados são recusados sem mexer no dinheiro.
        conferirErro(ajudante, banco.transferir(ana, UUID.randomUUID(), bia.getUUID(),
                1_000_000, "", "1234"), "kscash.resultado.saldo_insuficiente");
        conferirErro(ajudante, banco.transferir(ana, UUID.randomUUID(), ana.getUUID(), 100, "",
                "1234"), "kscash.resultado.conta_inexistente");
        conferirErro(ajudante, banco.transferir(ana, UUID.randomUUID(), UUID.randomUUID(), 100,
                "", "1234"), "kscash.resultado.conta_inexistente");
        conferirErro(ajudante, banco.transferir(ana, UUID.randomUUID(), bia.getUUID(), 0, "",
                "1234"), "kscash.resultado.valor_invalido");
        conferirErro(ajudante, banco.transferir(ana, UUID.randomUUID(), bia.getUUID(), -500, "",
                "1234"), "kscash.resultado.valor_invalido");
        conferirErro(ajudante, banco.transferir(ana, UUID.randomUUID(), bia.getUUID(), 100,
                "\u00a7cvermelho", "1234"), "kscash.banco.erro.mensagem");
        conferirSaldo(ajudante, servico.economia(), nomeDaAna, 8_000);

        // Um envio já feito devolve o mesmo comprovante, mesmo que o saldo não desse mais.
        UUID grande = UUID.randomUUID();
        ResultadoDoBanco enviado = banco
                .transferir(ana, grande, bia.getUUID(), 5_000, "", "1234").orElseThrow();
        r = banco.transferir(ana, grande, bia.getUUID(), 5_000, "", "1234").orElseThrow();
        exigir(ajudante, enviado.ok() && r.ok() && r.codigo().equals(enviado.codigo()),
                "Repetição sem saldo: " + enviado + " / " + r);
        conferirSaldo(ajudante, servico.economia(), nomeDaAna, 3_000);

        // Três erros num pagamento bloqueiam e tiram a pessoa da conta.
        for (int i = 0; i < 2; i++) {
            conferirErro(ajudante, banco.transferir(bia, UUID.randomUUID(), ana.getUUID(), 100,
                    "", "0000"), "kscash.senha.erro.errada");
        }
        conferirErro(ajudante, banco.transferir(bia, UUID.randomUUID(), ana.getUUID(), 100, "",
                "0000"), "kscash.senha.erro.bloqueada");
        exigir(ajudante, banco.conta(bia).isEmpty()
                && banco.transferir(bia, UUID.randomUUID(), ana.getUUID(), 100, "", "5678")
                        .isEmpty(), "Continuou com acesso depois do bloqueio");
        exigir(ajudante, telefone.entrar(bia, "5678").orElseThrow().acesso()
                == EstadoDoTelefone.Acesso.BLOQUEADO, "Entrou durante o bloqueio");
        conferirSaldo(ajudante, servico.economia(), nomeDaBia, 17_000);
        ajudante.succeed();
    }

    /** Cobranças para aprovar ou recusar, e a troca de senha. */
    @GameTest(template = "vazio")
    public static void ksbankCobrancasESenha(GameTestHelper ajudante) {
        ServicoEconomia servico = ServicoEconomia.atual().orElse(null);
        ServicoTelefone telefone = ServicoTelefone.atual().orElse(null);
        if (servico == null || telefone == null) {
            ajudante.fail("O telefone não iniciou junto com o servidor");
            return;
        }
        ServicoBanco banco = telefone.banco();
        ServerPlayer ana = jogadorComSenha(ajudante, servico, telefone, "C_", "1234");
        ServerPlayer bia = jogadorComSenha(ajudante, servico, telefone, "E_", "5678");
        String nome = ana.getGameProfile().getName();

        rodar(ajudante, "kscash teste cobrar " + nome + " 15,00", 1);
        List<ContaDoBanco.Pendente> pendentes = banco.conta(ana).orElseThrow().cobrancas();
        exigir(ajudante, pendentes.size() == 1 && pendentes.get(0).valor() == 1_500
                && pendentes.get(0).origem().equals("KScash")
                && pendentes.get(0).venceNoDia() > 0, "Cobrança recebida: " + pendentes);
        UUID cobranca = pendentes.get(0).id();

        conferirErro(ajudante, banco.pagar(ana, UUID.randomUUID(), cobranca, "0000"),
                "kscash.senha.erro.errada");
        // Outra pessoa não paga a cobrança de ninguém.
        ResultadoDoBanco r = banco.pagar(bia, UUID.randomUUID(), cobranca, "5678").orElseThrow();
        exigir(ajudante, !r.ok(), "Outra conta pagou a cobrança");
        conferirSaldo(ajudante, servico.economia(), nome, 10_000);
        ResultadoDoBanco paga = banco.pagar(ana, UUID.randomUUID(), cobranca, "1234")
                .orElseThrow();
        exigir(ajudante, paga.ok(), "Pagar a cobrança: " + paga);
        // Pedir de novo devolve o mesmo comprovante, sem tirar dinheiro outra vez.
        r = banco.pagar(ana, UUID.randomUUID(), cobranca, "1234").orElseThrow();
        exigir(ajudante, r.ok() && r.codigo().equals(paga.codigo()),
                "Segundo pagamento: " + r);
        conferirSaldo(ajudante, servico.economia(), nome, 8_500);

        rodar(ajudante, "kscash teste cobrar " + nome + " 500,00", 1);
        cobranca = banco.conta(ana).orElseThrow().cobrancas().get(0).id();
        conferirErro(ajudante, banco.pagar(ana, UUID.randomUUID(), cobranca, "1234"),
                "kscash.resultado.saldo_insuficiente");
        exigir(ajudante, banco.conta(ana).orElseThrow().cobrancas().size() == 1,
                "Sem saldo, a cobrança deve continuar pendente");
        r = banco.recusar(ana, UUID.randomUUID(), cobranca).orElseThrow();
        exigir(ajudante, r.ok() && banco.conta(ana).orElseThrow().cobrancas().isEmpty(),
                "Recusar: " + r);
        r = banco.pagar(ana, UUID.randomUUID(), cobranca, "1234").orElseThrow();
        exigir(ajudante, !r.ok(), "Pagou uma cobrança recusada");
        conferirSaldo(ajudante, servico.economia(), nome, 8_500);

        // Outra pessoa entra com o telefone da Ana: vê a conta, mas não troca a senha dela.
        ServerPlayer outro = jogadorFalso(ajudante, servico, "F_");
        outro.getInventory().setItem(0, telefonesNoInventario(ana).get(0).copy());
        telefone.abrirPeloAtalho(outro);
        telefone.entrar(outro, "1234");
        exigir(ajudante, banco.conta(outro).isPresent(), "Não entrou com a senha certa");
        conferirErro(ajudante, banco.trocarSenha(outro, UUID.randomUUID(), "1234", "7777"),
                "kscash.resultado.sem_permissao");

        conferirErro(ajudante, banco.trocarSenha(ana, UUID.randomUUID(), "1234", "12"),
                "kscash.senha.erro.formato");
        conferirErro(ajudante, banco.trocarSenha(ana, UUID.randomUUID(), "0000", "9999"),
                "kscash.senha.erro.errada");
        r = banco.trocarSenha(ana, UUID.randomUUID(), "1234", "9999").orElseThrow();
        exigir(ajudante, r.ok(), "Trocar a senha: " + r);
        exigir(ajudante, banco.conta(outro).isEmpty(),
                "Quem entrou com a senha antiga continuou com acesso");
        exigir(ajudante, banco.conta(ana).isPresent(), "O dono perdeu o acesso ao trocar");
        conferirErro(ajudante, banco.transferir(ana, UUID.randomUUID(), bia.getUUID(), 100, "",
                "1234"), "kscash.senha.erro.errada");
        r = banco.transferir(ana, UUID.randomUUID(), bia.getUUID(), 100, "", "9999")
                .orElseThrow();
        exigir(ajudante, r.ok(), "A senha nova não funcionou: " + r);
        exigir(ajudante, temAviso(telefone.abrirPeloAtalho(ana).orElseThrow(), "senha_trocada"),
                "Faltou o aviso de senha trocada");
        ajudante.succeed();
    }

    @GameTest(template = "vazio")
    public static void mensagensDoBanco(GameTestHelper ajudante) {
        PedidoDoBanco pedido = PedidoDoBanco.transferir(UUID.randomUUID(), UUID.randomUUID(),
                12_345, "Aluguel", "123456");
        ContaDoBanco conta = new ContaDoBanco("Jogador", "ABCD1234", 5_000, 3_000,
                List.of(new ContaDoBanco.Linha(TipoMovimento.TRANSFERENCIA, 48_000, -2_000,
                        "Amigo", "Pizza", "1A2B3C4D")),
                List.of(new ContaDoBanco.Pendente(UUID.randomUUID(), 1_500, "Compra", "KScash",
                        "", 9)));
        Destinatarios lista = new Destinatarios(
                List.of(new Destinatarios.Pessoa(UUID.randomUUID(), "Amigo", true, false)));
        ResultadoDoBanco resultado = new ResultadoDoBanco(UUID.randomUUID(), false,
                "kscash.senha.erro.errada", 2, "", 0, 0, 0, 0);
        FriendlyByteBuf dados = new FriendlyByteBuf(Unpooled.buffer());
        pedido.escrever(dados);
        conta.escrever(dados);
        lista.escrever(dados);
        resultado.escrever(dados);
        exigir(ajudante, PedidoDoBanco.ler(dados).equals(pedido), "O pedido mudou no caminho");
        exigir(ajudante, ContaDoBanco.ler(dados).equals(conta), "A conta mudou no caminho");
        exigir(ajudante, Destinatarios.ler(dados).equals(lista), "A lista mudou no caminho");
        exigir(ajudante, ResultadoDoBanco.ler(dados).equals(resultado),
                "O resultado mudou no caminho");
        exigir(ajudante, dados.readableBytes() == 0, "Sobraram bytes no pacote");
        dados.release();
        ajudante.succeed();
    }

    /** Um jogador com o telefone aberto e a senha recém-criada. */
    static ServerPlayer jogadorComSenha(GameTestHelper ajudante, ServicoEconomia servico,
                                                ServicoTelefone telefone, String prefixo,
                                                String senha) {
        ServerPlayer jogador = jogadorFalso(ajudante, servico, prefixo);
        telefone.entregarTelefone(jogador);
        telefone.abrirPeloAtalho(jogador);
        telefone.criarSenha(jogador, senha);
        return jogador;
    }

    static void conferirErro(GameTestHelper ajudante,
                                     Optional<ResultadoDoBanco> resultado, String erro) {
        if (resultado.isEmpty() || resultado.get().ok() || !resultado.get().erro().equals(erro)) {
            ajudante.fail("Esperava " + erro + " e veio " + resultado);
        }
    }

    /** Um jogador novo a quem o administrador deu K$ 100. */
    static ServerPlayer jogadorFalso(GameTestHelper ajudante, ServicoEconomia servico,
                                             String prefixo) {
        ServerPlayer jogador = jogadorSemDinheiro(ajudante, servico, prefixo);
        servico.economia().ajustar(IdConta.jogador(jogador.getUUID()), 10_000, "teste",
                "Dinheiro do teste");
        return jogador;
    }

    static ServerPlayer jogadorSemDinheiro(GameTestHelper ajudante, ServicoEconomia servico,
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

    static void exigir(GameTestHelper ajudante, boolean condicao, String problema) {
        if (!condicao) {
            ajudante.fail(problema);
        }
    }

    static void rodar(GameTestHelper ajudante, String comando, int esperado) {
        MinecraftServer servidor = ajudante.getLevel().getServer();
        int resultado = servidor.getCommands()
                .performPrefixedCommand(servidor.createCommandSourceStack(), comando);
        if (resultado != esperado) {
            ajudante.fail("/" + comando + " devolveu " + resultado);
        }
    }

    static void conferirSaldo(GameTestHelper ajudante, Economia economia, String nome,
                                      long esperado) {
        long saldo = economia.procurarPorNome(nome)
                .map(conta -> economia.saldo(conta).orElse(-1))
                .orElse(-1L);
        if (saldo != esperado) {
            ajudante.fail("Saldo de " + nome + ": " + saldo + " em vez de " + esperado);
        }
    }
}
