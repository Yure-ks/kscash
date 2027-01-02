package io.github.yure_ks.kscash.teste;

import io.github.yure_ks.kscash.KSCash;
import io.github.yure_ks.kscash.api.IdConta;
import io.github.yure_ks.kscash.nucleo.Economia;
import io.github.yure_ks.kscash.nucleo.Mercado;
import io.github.yure_ks.kscash.nucleo.RegrasBolsa;
import io.github.yure_ks.kscash.rede.PainelDaBolsa;
import io.github.yure_ks.kscash.rede.PedidoDaBolsa;
import io.github.yure_ks.kscash.rede.ResultadoDoBanco;
import io.github.yure_ks.kscash.servidor.ConfiguracaoDaBolsa;
import io.github.yure_ks.kscash.servidor.ServicoEconomia;
import io.github.yure_ks.kscash.servidor.ServicoTelefone;
import io.netty.buffer.Unpooled;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.UUID;

import static io.github.yure_ks.kscash.teste.KSCashTestes.conferirErro;
import static io.github.yure_ks.kscash.teste.KSCashTestes.exigir;
import static io.github.yure_ks.kscash.teste.KSCashTestes.jogadorComSenha;
import static io.github.yure_ks.kscash.teste.KSCashTestes.jogadorFalso;
import static io.github.yure_ks.kscash.teste.KSCashTestes.rodar;

/** A KS Bolsa dentro de um servidor Minecraft. */
@GameTestHolder(KSCash.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KSCashTestesDaBolsa {
    private static final String SENHA = "4321";

    /** Comprar e vender pelo telefone: senha, saldo, pedido repetido e comandos. */
    @GameTest(template = "vazio")
    public static void bolsaPeloTelefone(GameTestHelper ajudante) {
        ServicoEconomia servico = ServicoEconomia.atual().orElseThrow();
        ServicoTelefone telefone = ServicoTelefone.atual().orElseThrow();
        Economia economia = servico.economia();

        ServerPlayer curioso = jogadorFalso(ajudante, servico, "curioso");
        exigir(ajudante, telefone.bolsa().painel(curioso).isEmpty(),
                "A bolsa abriu sem a senha");
        exigir(ajudante, telefone.bolsa()
                        .negociar(curioso, compra(UUID.randomUUID(), 1, SENHA)).isEmpty(),
                "Deu para comprar sem entrar na conta");

        ServerPlayer jogador = jogadorComSenha(ajudante, servico, telefone, "acionista", SENHA);
        IdConta conta = IdConta.jogador(jogador.getUUID());
        exigir(ajudante, telefone.bolsa().painel(jogador).isPresent(), "A bolsa não abriu");

        conferirErro(ajudante, telefone.bolsa()
                        .negociar(jogador, compra(UUID.randomUUID(), 2, "0000")),
                "kscash.senha.erro.errada");
        conferirErro(ajudante, telefone.bolsa().negociar(jogador,
                        PedidoDaBolsa.comprar(UUID.randomUUID(), "TRGD", 2, 1, SENHA)),
                "kscash.resultado.preco_mudou");
        exigir(ajudante, saldo(economia, conta) == 10_000, "Uma recusa mexeu no saldo");

        PedidoDaBolsa pedido = compra(UUID.randomUUID(), 2, SENHA);
        ResultadoDoBanco comprado = telefone.bolsa().negociar(jogador, pedido).orElseThrow();
        exigir(ajudante, comprado.ok(), "A compra falhou: " + comprado);
        long depois = saldo(economia, conta);
        exigir(ajudante, comprado.valor() == 10_000 - depois,
                "O comprovante diz " + comprado.valor() + " e saiu " + (10_000 - depois));

        ResultadoDoBanco repetido = telefone.bolsa().negociar(jogador, pedido).orElseThrow();
        exigir(ajudante, repetido.ok() && repetido.codigo().equals(comprado.codigo())
                        && repetido.valor() == comprado.valor()
                        && saldo(economia, conta) == depois,
                "O pedido repetido comprou de novo: " + repetido);

        ResultadoDoBanco vendido = telefone.bolsa().negociar(jogador,
                        PedidoDaBolsa.vender(UUID.randomUUID(), "TRGD", 2, 0, SENHA))
                .orElseThrow();
        exigir(ajudante, vendido.ok()
                        && vendido.valor() == saldo(economia, conta) - depois,
                "A venda falhou: " + vendido);
        // O comprovante da compra repetida continua sendo o da compra.
        exigir(ajudante, telefone.bolsa().negociar(jogador, pedido).orElseThrow().valor()
                == comprado.valor(), "O pedido repetido mostrou o valor de outro negócio");

        rodar(ajudante, "kscash mercado", 1);
        rodar(ajudante, "kscash mercado pausar", 1);
        conferirErro(ajudante, telefone.bolsa()
                        .negociar(jogador, compra(UUID.randomUUID(), 1, SENHA)),
                "kscash.resultado.bolsa_fechada");
        rodar(ajudante, "kscash mercado pausar", 0);
        rodar(ajudante, "kscash mercado retomar", 1);
        rodar(ajudante, "kscash mercado noticia trgd boa", 1);
        rodar(ajudante, "kscash mercado noticia xxxx ruim", 0);
        exigir(ajudante, economia.conferir(), "As contas não fecharam");

        mensagens(ajudante, telefone.bolsa().painel(jogador), pedido);
        ajudante.succeed();
    }

    /** O que vai pela rede chega igual. */
    private static void mensagens(GameTestHelper ajudante, Optional<Mercado.Painel> painel,
                                  PedidoDaBolsa pedido) {
        FriendlyByteBuf dados = new FriendlyByteBuf(Unpooled.buffer());
        pedido.escrever(dados);
        exigir(ajudante, PedidoDaBolsa.ler(dados).equals(pedido), "O pedido mudou no caminho");

        PainelDaBolsa enviado = new PainelDaBolsa(painel.orElseThrow());
        enviado.escrever(dados);
        exigir(ajudante, PainelDaBolsa.ler(dados).equals(enviado)
                && dados.readableBytes() == 0, "O painel mudou no caminho");
    }

    /** O bolsa.json é criado, lido de novo, e um arquivo com erro não é apagado. */
    @GameTest(template = "vazio")
    public static void configuracaoDaBolsa(GameTestHelper ajudante) {
        try {
            Path pasta = Files.createTempDirectory("kscash-bolsa");
            ConfiguracaoDaBolsa.Leitura criada = ConfiguracaoDaBolsa.carregar(pasta);
            ConfiguracaoDaBolsa.Leitura lida = ConfiguracaoDaBolsa.carregar(pasta);
            exigir(ajudante, criada.problema() == null && lida.problema() == null
                            && lida.regras().equals(RegrasBolsa.padrao()),
                    "O bolsa.json padrão não voltou igual: " + lida);

            Path arquivo = pasta.resolve("bolsa.json");
            Files.writeString(arquivo, "{ errado");
            ConfiguracaoDaBolsa.Leitura comErro = ConfiguracaoDaBolsa.carregar(pasta);
            exigir(ajudante, comErro.problema() != null
                            && comErro.regras().equals(RegrasBolsa.padrao())
                            && Files.readString(arquivo).equals("{ errado"),
                    "O arquivo com erro não foi tratado: " + comErro);
            Files.delete(arquivo);
            Files.delete(pasta);
        } catch (IOException erro) {
            ajudante.fail("Erro de arquivo: " + erro);
        }
        ajudante.succeed();
    }

    private static PedidoDaBolsa compra(UUID pedido, int quantidade, String senha) {
        return PedidoDaBolsa.comprar(pedido, "TRGD", quantidade, Long.MAX_VALUE, senha);
    }

    private static long saldo(Economia economia, IdConta conta) {
        return economia.saldo(conta).orElse(-1);
    }
}
